package com.sorto.app.core.storage

import android.annotation.SuppressLint
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import com.sorto.app.core.model.ScanEntry
import com.sorto.app.core.model.StorageAccessMode
import com.sorto.app.core.model.WhatsAppAccount
import com.sorto.app.core.scanner.CategoryClassifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.util.Locale
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

private data class SafChildRow(
    val docId: String,
    val name: String,
    val mimeType: String?,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
) {
    val isDirectory: Boolean
        get() = mimeType == DocumentsContract.Document.MIME_TYPE_DIR
}

private class SafBatchCache : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<SafBatchCache>

    val mutex = Mutex()
    val pathToDocId = HashMap<String, String>()
    val dirExistingNames = HashMap<String, MutableSet<String>>()
}

class SafStorageEngine(
    private val context: Context,
    private val safTreeUrisProvider: suspend () -> List<String>,
) : StorageEngine {

    override fun availableMode(): StorageAccessMode {
        val persisted = context.contentResolver.persistedUriPermissions
        val hasReadTree = persisted.any { it.isReadPermission }
        if (hasReadTree) return StorageAccessMode.SAF_TREE
        return if (WhatsAppDirectoryLocator.hasMediaPermissions(context)) {
            StorageAccessMode.MEDIASTORE_ONLY
        } else {
            StorageAccessMode.UNAVAILABLE
        }
    }

    override suspend fun <T> withBatchCache(block: suspend () -> T): T {
        val existing = currentCoroutineContext()[SafBatchCache]
        return if (existing != null) block() else withContext(SafBatchCache()) { block() }
    }

    override suspend fun scanEntries(
        onItemVisited: suspend (visitedCount: Int, currentFolder: String) -> Unit,
    ): List<ScanEntry> = withContext(Dispatchers.IO) {
        val treeUriStrings = safTreeUrisProvider()
        val results = ArrayList<ScanEntry>(256)
        var visited = 0
        var lastFolder = ""

        if (treeUriStrings.isNotEmpty()) {
            for (uriStr in treeUriStrings) {
                val treeUri = uriStr.toUri()
                val rootDoc = DocumentFile.fromTreeUri(context, treeUri)
                    ?: throw StorageAccessException.PermissionRevoked(uriStr)
                if (!rootDoc.exists() || !rootDoc.canRead()) {
                    throw StorageAccessException.PermissionRevoked(rootDoc.name ?: uriStr)
                }
                val account = inferAccountFromUri(uriStr, rootDoc.name)
                val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
                traverseTreeViaContract(
                    treeUri = treeUri,
                    rootDoc = rootDoc,
                    rootDocId = rootDocId,
                    account = account,
                    out = results,
                    onFileAdded = { folder ->
                        visited++
                        if (visited % 40 == 0) {
                            lastFolder = folder
                            onItemVisited(visited, folder)
                        }
                    },
                )
            }
            onItemVisited(visited, lastFolder)
            return@withContext results
        }

        if (WhatsAppDirectoryLocator.hasMediaPermissions(context)) {
            scanMediaStoreFallback(results) { folder ->
                visited++
                if (visited % 40 == 0) {
                    lastFolder = folder
                    onItemVisited(visited, folder)
                }
            }
            onItemVisited(visited, lastFolder)
            return@withContext results
        }

        throw StorageAccessException.PermissionRevoked("WhatsApp directory")
    }

    private suspend fun traverseTreeViaContract(
        treeUri: Uri,
        rootDoc: DocumentFile,
        rootDocId: String?,
        account: WhatsAppAccount,
        out: MutableList<ScanEntry>,
        onFileAdded: suspend (String) -> Unit,
    ) {
        if (rootDocId == null) {
            traverseDocumentTreeFallback(rootDoc, account, "", out, onFileAdded)
            return
        }

        // Batch-query child documents per directory to avoid per-file Binder IPC calls in DocumentFile.
        val queue = ArrayDeque<Pair<String, String>>()
        val visitedDirIds = HashSet<String>()
        visitedDirIds.add(rootDocId)
        queue.addLast(rootDocId to "")

        while (queue.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val (dirDocId, prefix) = queue.removeFirst()
            val children = queryChildRows(treeUri, dirDocId) ?: run {
                if (prefix.isEmpty()) {
                    traverseDocumentTreeFallback(rootDoc, account, "", out, onFileAdded)
                }
                continue
            }

            val folderLabel = prefix.substringAfterLast('/', prefix)
            for (child in children) {
                currentCoroutineContext().ensureActive()
                if (child.isDirectory) {
                    if (!CategoryClassifier.shouldSkipDirectory(child.name) && visitedDirIds.add(child.docId)) {
                        val nextPrefix = if (prefix.isEmpty()) child.name else "$prefix/${child.name}"
                        queue.addLast(child.docId to nextPrefix)
                    }
                } else if (!CategoryClassifier.shouldSkipFile(child.name)) {
                    val relPath = if (prefix.isEmpty()) child.name else "$prefix/${child.name}"
                    val classification = CategoryClassifier.classify(account, relPath)
                    val childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, child.docId)
                    val mime = child.mimeType?.takeIf { it.isNotBlank() }
                        ?: DirectFileStorageEngine.guessMimeType(child.name)
                    out += ScanEntry(
                        id = "${account.name}:$childUri",
                        account = account,
                        category = classification.category,
                        name = child.name,
                        relativePath = relPath,
                        sourceRef = childUri.toString(),
                        isSafUri = true,
                        sizeBytes = child.sizeBytes,
                        lastModifiedMillis = child.lastModifiedMillis,
                        isSent = classification.isSent,
                        mimeType = mime,
                    )
                    onFileAdded(folderLabel.ifEmpty { child.name })
                }
            }
        }
    }

    private fun queryChildRows(treeUri: Uri, parentDocId: String): List<SafChildRow>? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val cursor = try {
            context.contentResolver.query(childrenUri, CHILD_PROJECTION, null, null, null)
        } catch (ex: SecurityException) {
            throw StorageAccessException.PermissionRevoked(treeUri.toString(), ex)
        } catch (_: UnsupportedOperationException) {
            return null
        } ?: return null

        return cursor.use { c ->
            val idCol = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeCol = c.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            val modCol = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            if (idCol < 0 || nameCol < 0 || mimeCol < 0) return@use null

            val rows = ArrayList<SafChildRow>(c.count.coerceAtLeast(0))
            while (c.moveToNext()) {
                val docId = c.getString(idCol) ?: continue
                val name = c.getString(nameCol) ?: continue
                val mime = c.getString(mimeCol)
                val size = if (sizeCol >= 0 && !c.isNull(sizeCol)) c.getLong(sizeCol) else 0L
                val lastMod = if (modCol >= 0 && !c.isNull(modCol)) c.getLong(modCol) else 0L
                rows += SafChildRow(
                    docId = docId,
                    name = name,
                    mimeType = mime,
                    sizeBytes = size,
                    lastModifiedMillis = lastMod,
                )
            }
            rows
        }
    }

    private suspend fun traverseDocumentTreeFallback(
        doc: DocumentFile,
        account: WhatsAppAccount,
        prefix: String,
        out: MutableList<ScanEntry>,
        onStep: suspend (String) -> Unit,
    ) {
        currentCoroutineContext().ensureActive()
        val children = doc.listFiles()
        for (child in children) {
            currentCoroutineContext().ensureActive()
            val name = child.name ?: continue
            if (child.isDirectory) {
                if (!CategoryClassifier.shouldSkipDirectory(name)) {
                    val nextPrefix = if (prefix.isEmpty()) name else "$prefix/$name"
                    traverseDocumentTreeFallback(child, account, nextPrefix, out, onStep)
                }
            } else if (child.isFile && !CategoryClassifier.shouldSkipFile(name)) {
                val relPath = if (prefix.isEmpty()) name else "$prefix/$name"
                val classification = CategoryClassifier.classify(account, relPath)
                out += ScanEntry(
                    id = "${account.name}:${child.uri}",
                    account = account,
                    category = classification.category,
                    name = name,
                    relativePath = relPath,
                    sourceRef = child.uri.toString(),
                    isSafUri = true,
                    sizeBytes = child.length(),
                    lastModifiedMillis = child.lastModified(),
                    isSent = classification.isSent,
                    mimeType = child.type ?: DirectFileStorageEngine.guessMimeType(name),
                )
                onStep(prefix.substringAfterLast('/', name))
            }
        }
    }

    private suspend fun scanMediaStoreFallback(
        out: MutableList<ScanEntry>,
        onStep: suspend (String) -> Unit,
    ) {
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.DATE_MODIFIED,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.Files.FileColumns.RELATIVE_PATH,
        )
        val selection = "${MediaStore.Files.FileColumns.RELATIVE_PATH} LIKE ?"
        val selectionArgs = arrayOf("%WhatsApp%")

        context.contentResolver.query(collection, projection, selection, selectionArgs, null)
            ?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
                val modCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_MODIFIED)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MIME_TYPE)
                val relCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.RELATIVE_PATH)

                while (cursor.moveToNext()) {
                    currentCoroutineContext().ensureActive()
                    val name = cursor.getString(nameCol) ?: continue
                    if (CategoryClassifier.shouldSkipFile(name)) continue
                    val rel = cursor.getString(relCol).orEmpty()
                    if (containsSkippedSegment(rel)) continue
                    val account = if (rel.contains("w4b", ignoreCase = true) ||
                        rel.contains("WhatsApp Business", ignoreCase = true)
                    ) {
                        WhatsAppAccount.BUSINESS
                    } else {
                        WhatsAppAccount.STANDARD
                    }
                    val fullRel = "$rel$name"
                    val classification = CategoryClassifier.classify(account, fullRel)
                    val uri = ContentUris.withAppendedId(collection, cursor.getLong(idCol))
                    out += ScanEntry(
                        id = "${account.name}:$uri",
                        account = account,
                        category = classification.category,
                        name = name,
                        relativePath = fullRel,
                        sourceRef = uri.toString(),
                        isSafUri = true,
                        sizeBytes = cursor.getLong(sizeCol),
                        lastModifiedMillis = cursor.getLong(modCol) * 1000L,
                        isSent = classification.isSent,
                        mimeType = cursor.getString(mimeCol) ?: DirectFileStorageEngine.guessMimeType(name),
                    )
                    onStep(rel.trimEnd('/').substringAfterLast('/'))
                }
            }
    }

    private fun containsSkippedSegment(relativePath: String): Boolean {
        return relativePath.split('/', '\\')
            .any { segment -> segment.isNotEmpty() && CategoryClassifier.shouldSkipDirectory(segment) }
    }

    // Callers own and close the returned InputStream with .use { ... }.
    @SuppressLint("Recycle")
    override suspend fun openInputStream(entry: ScanEntry): InputStream = withContext(Dispatchers.IO) {
        val uri = entry.sourceRef.toUri()
        context.contentResolver.openInputStream(uri)
            ?: throw StorageAccessException.PermissionRevoked(entry.name)
    }

    override suspend fun moveOrCopyEntry(
        entry: ScanEntry,
        destinationRootFolder: String,
        targetRelativeDir: String,
        targetFileName: String,
        copyOnly: Boolean,
        safDestinationTreeUri: String?,
    ): TransferOutcome = withContext(Dispatchers.IO) {
        val sourceUri = entry.sourceRef.toUri()
        val destTreeUri = safDestinationTreeUri?.toUri()
            ?: throw StorageAccessException.DestinationUnavailable(
                "Grant a destination folder via SAF or enable All Files Access to move files."
            )
        val rootDoc = DocumentFile.fromTreeUri(context, destTreeUri)
            ?: throw StorageAccessException.PermissionRevoked("Destination folder")
        if (!rootDoc.canWrite()) {
            throw StorageAccessException.PermissionRevoked("Destination folder")
        }

        val batchCache = currentCoroutineContext()[SafBatchCache]
        val rootDocId = DocumentsContract.getTreeDocumentId(destTreeUri)
        val createdUri: Uri
        val createdName: String

        if (batchCache != null && rootDocId != null) {
            val resolved = createUniqueDocWithCache(
                cache = batchCache,
                treeUri = destTreeUri,
                rootDocId = rootDocId,
                targetRelativeDir = targetRelativeDir,
                mimeType = entry.mimeType,
                desiredName = targetFileName,
            )
            createdUri = resolved.first
            createdName = resolved.second
        } else {
            val targetDir = ensureSubDirectories(rootDoc, targetRelativeDir)
            val uniqueName = resolveCollisionFreeDocName(targetDir, targetFileName)
            val created = targetDir.createFile(entry.mimeType, uniqueName)
                ?: throw StorageAccessException.TransferFailed("Could not create $uniqueName in SAF destination")
            createdUri = created.uri
            createdName = created.name ?: uniqueName
        }

        val copiedBytes = copyUriStreams(sourceUri, createdUri)
        if (entry.sizeBytes > 0 && copiedBytes != entry.sizeBytes) {
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, createdUri) }
            throw StorageAccessException.TransferFailed("Byte verification failed for $createdName")
        }

        if (!copyOnly) {
            val deleted = DocumentFile.fromSingleUri(context, sourceUri)?.delete() ?: false
            if (!deleted) {
                throw StorageAccessException.TransferFailed("Copied $createdName, but failed to delete SAF source")
            }
        }

        TransferOutcome(
            sourceRef = entry.sourceRef,
            destRef = createdUri.toString(),
            finalFileName = createdName,
            verifiedBytes = copiedBytes,
        )
    }

    private suspend fun createUniqueDocWithCache(
        cache: SafBatchCache,
        treeUri: Uri,
        rootDocId: String,
        targetRelativeDir: String,
        mimeType: String,
        desiredName: String,
    ): Pair<Uri, String> {
        val dirDocId = ensureSubDirectoriesCached(cache, treeUri, rootDocId, targetRelativeDir)
        val dirKey = "$treeUri|$dirDocId"
        val uniqueName = cache.mutex.withLock {
            val names = cache.dirExistingNames[dirKey] ?: run {
                val populated = HashSet<String>()
                queryChildRows(treeUri, dirDocId)?.forEach { row ->
                    populated += row.name.lowercase(Locale.ROOT)
                }
                cache.dirExistingNames[dirKey] = populated
                populated
            }
            val chosen = nextUniqueName(desiredName, names)
            names += chosen.lowercase(Locale.ROOT)
            chosen
        }
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, dirDocId)
        val createdUri = DocumentsContract.createDocument(context.contentResolver, parentUri, mimeType, uniqueName)
            ?: throw StorageAccessException.TransferFailed("Could not create $uniqueName in SAF destination")
        return createdUri to uniqueName
    }

    private suspend fun ensureSubDirectoriesCached(
        cache: SafBatchCache,
        treeUri: Uri,
        rootDocId: String,
        relativeDir: String,
    ): String {
        val segments = relativeDir.split('/').filter { it.isNotBlank() }
        if (segments.isEmpty()) return rootDocId

        return cache.mutex.withLock {
            var currentDocId = rootDocId
            var currentRel = ""
            for (segment in segments) {
                currentRel = if (currentRel.isEmpty()) segment else "$currentRel/$segment"
                val pathKey = "$treeUri|$currentRel"
                val cachedId = cache.pathToDocId[pathKey]
                if (cachedId != null) {
                    currentDocId = cachedId
                    continue
                }

                val children = queryChildRows(treeUri, currentDocId)
                val dirKey = "$treeUri|$currentDocId"
                if (children != null && dirKey !in cache.dirExistingNames) {
                    cache.dirExistingNames[dirKey] = children
                        .mapTo(HashSet(children.size)) { it.name.lowercase(Locale.ROOT) }
                }

                val existingDir = children?.firstOrNull {
                    it.isDirectory && it.name.equals(segment, ignoreCase = true)
                }
                val nextDocId = if (existingDir != null) {
                    existingDir.docId
                } else {
                    val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, currentDocId)
                    val createdDirUri = DocumentsContract.createDocument(
                        context.contentResolver,
                        parentUri,
                        DocumentsContract.Document.MIME_TYPE_DIR,
                        segment,
                    ) ?: throw StorageAccessException.DestinationUnavailable("Cannot create directory $segment")
                    cache.dirExistingNames[dirKey]?.add(segment.lowercase(Locale.ROOT))
                    DocumentsContract.getDocumentId(createdDirUri)
                }
                cache.pathToDocId[pathKey] = nextDocId
                currentDocId = nextDocId
            }
            currentDocId
        }
    }

    private fun nextUniqueName(desiredName: String, existingLowerNames: Set<String>): String {
        if (desiredName.lowercase(Locale.ROOT) !in existingLowerNames) return desiredName
        val dotIndex = desiredName.lastIndexOf('.')
        val base = if (dotIndex > 0) desiredName.substring(0, dotIndex) else desiredName
        val ext = if (dotIndex > 0) desiredName.substring(dotIndex) else ""
        var index = 1
        while (true) {
            val candidate = "$base ($index)$ext"
            if (candidate.lowercase(Locale.ROOT) !in existingLowerNames) return candidate
            index++
        }
    }

    private companion object {
        val CHILD_PROJECTION = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
    }

    override suspend fun stageToTrash(
        entry: ScanEntry,
        trashRootFolderName: String,
    ): TransferOutcome = withContext(Dispatchers.IO) {
        // Stage SAF trash inside app external files so it stays reversible without extra SAF grants.
        val appTrashDir = File(context.getExternalFilesDir(null), "$trashRootFolderName/.trash")
        if (!appTrashDir.exists() && !appTrashDir.mkdirs()) {
            throw StorageAccessException.DestinationUnavailable("Cannot create app trash folder")
        }
        val nomedia = File(appTrashDir, ".nomedia")
        if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
        val target = DirectFileStorageEngine.resolveCollisionFreeFile(appTrashDir, entry.name)
        val bytes = context.contentResolver.openInputStream(entry.sourceRef.toUri())?.use { input ->
            target.outputStream().use { output -> input.copyTo(output, 64 * 1024) }
        } ?: throw StorageAccessException.PermissionRevoked(entry.name)

        if (entry.sizeBytes > 0 && bytes != entry.sizeBytes) {
            target.delete()
            throw StorageAccessException.TransferFailed("Byte verification failed staging ${entry.name}")
        }
        val sourceDoc = DocumentFile.fromSingleUri(context, entry.sourceRef.toUri())
        if (sourceDoc?.delete() != true) {
            target.delete()
            throw StorageAccessException.TransferFailed("Failed to remove original SAF item ${entry.name}")
        }
        TransferOutcome(
            sourceRef = entry.sourceRef,
            destRef = target.absolutePath,
            finalFileName = target.name,
            verifiedBytes = bytes,
        )
    }

    override suspend fun restoreFromLocation(
        currentRef: String,
        originalSourceRef: String,
        isOriginalSaf: Boolean,
        originalName: String,
    ): Boolean = withContext(Dispatchers.IO) {
        if (!isOriginalSaf) return@withContext false
        // For SAF restores, recreate inside the persisted parent tree if accessible.
        val targetParentUri = context.contentResolver.persistedUriPermissions
            .firstOrNull { it.isWritePermission }?.uri ?: return@withContext false
        val parentDoc = DocumentFile.fromTreeUri(context, targetParentUri) ?: return@withContext false
        val mime = DirectFileStorageEngine.guessMimeType(originalName)
        val restoredDoc = parentDoc.createFile(mime, resolveCollisionFreeDocName(parentDoc, originalName))
            ?: return@withContext false

        val currentFile = File(currentRef)
        if (currentFile.exists()) {
            currentFile.inputStream().use { input ->
                context.contentResolver.openOutputStream(restoredDoc.uri)?.use { output ->
                    input.copyTo(output, 64 * 1024)
                } ?: return@withContext false
            }
            currentFile.delete()
            return@withContext true
        }

        val currentDocUri = currentRef.toUri()
        copyUriStreams(currentDocUri, restoredDoc.uri)
        DocumentFile.fromSingleUri(context, currentDocUri)?.delete()
        true
    }

    override suspend fun deletePermanently(ref: String, isSafUri: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            if (!isSafUri) {
                val f = File(ref)
                return@withContext !f.exists() || f.delete()
            }
            DocumentFile.fromSingleUri(context, ref.toUri())?.delete() ?: false
        }

    private fun copyUriStreams(source: Uri, target: Uri): Long {
        val input = context.contentResolver.openInputStream(source)
            ?: throw StorageAccessException.PermissionRevoked("source file")
        val output = context.contentResolver.openOutputStream(target)
            ?: run {
                input.close()
                throw StorageAccessException.DestinationUnavailable("Cannot write destination file")
            }
        return input.use { src ->
            output.use { dst ->
                src.copyTo(dst, bufferSize = 64 * 1024)
            }
        }
    }

    private fun ensureSubDirectories(root: DocumentFile, relativeDir: String): DocumentFile {
        var current = root
        relativeDir.split('/')
            .filter { it.isNotBlank() }
            .forEach { segment ->
                current = current.findFile(segment)?.takeIf { it.isDirectory }
                    ?: current.createDirectory(segment)
                    ?: throw StorageAccessException.DestinationUnavailable("Cannot create directory $segment")
            }
        return current
    }

    private fun resolveCollisionFreeDocName(dir: DocumentFile, desiredName: String): String {
        if (dir.findFile(desiredName) == null) return desiredName
        val dotIndex = desiredName.lastIndexOf('.')
        val base = if (dotIndex > 0) desiredName.substring(0, dotIndex) else desiredName
        val ext = if (dotIndex > 0) desiredName.substring(dotIndex) else ""
        var index = 1
        while (true) {
            val candidate = "$base ($index)$ext"
            if (dir.findFile(candidate) == null) return candidate
            index++
        }
    }

    private fun inferAccountFromUri(uriStr: String, rootName: String?): WhatsAppAccount {
        val combined = "$uriStr ${rootName.orEmpty()}"
        return if (combined.contains("w4b", ignoreCase = true) ||
            combined.contains("Business", ignoreCase = true)
        ) {
            WhatsAppAccount.BUSINESS
        } else {
            WhatsAppAccount.STANDARD
        }
    }
}
