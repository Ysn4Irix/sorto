package com.sorto.app.core.storage

import android.annotation.SuppressLint
import android.content.ContentUris
import android.content.Context
import android.net.Uri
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
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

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

    override suspend fun scanEntries(
        onItemVisited: suspend (visitedCount: Int, currentFolder: String) -> Unit,
    ): List<ScanEntry> = withContext(Dispatchers.IO) {
        val treeUriStrings = safTreeUrisProvider()
        val results = ArrayList<ScanEntry>(128)
        var visited = 0

        if (treeUriStrings.isNotEmpty()) {
            for (uriStr in treeUriStrings) {
                val treeUri = uriStr.toUri()
                val rootDoc = DocumentFile.fromTreeUri(context, treeUri)
                    ?: throw StorageAccessException.PermissionRevoked(uriStr)
                if (!rootDoc.exists() || !rootDoc.canRead()) {
                    throw StorageAccessException.PermissionRevoked(rootDoc.name ?: uriStr)
                }
                val account = inferAccountFromUri(uriStr, rootDoc.name)
                traverseDocumentTree(
                    doc = rootDoc,
                    account = account,
                    prefix = "",
                    out = results,
                    onStep = { folder ->
                        visited++
                        if (visited % 25 == 0) onItemVisited(visited, folder)
                    }
                )
            }
            onItemVisited(visited, "Scan complete")
            return@withContext results
        }

        if (WhatsAppDirectoryLocator.hasMediaPermissions(context)) {
            scanMediaStoreFallback(results) { folder ->
                visited++
                if (visited % 40 == 0) onItemVisited(visited, folder)
            }
            onItemVisited(visited, "MediaStore scan complete")
            return@withContext results
        }

        throw StorageAccessException.PermissionRevoked("WhatsApp directory")
    }

    private suspend fun traverseDocumentTree(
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
                    traverseDocumentTree(child, account, nextPrefix, out, onStep)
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

        val targetDir = ensureSubDirectories(rootDoc, targetRelativeDir)
        val uniqueName = resolveCollisionFreeDocName(targetDir, targetFileName)
        val created = targetDir.createFile(entry.mimeType, uniqueName)
            ?: throw StorageAccessException.TransferFailed("Could not create $uniqueName in SAF destination")

        val copiedBytes = copyUriStreams(sourceUri, created.uri)
        if (entry.sizeBytes > 0 && copiedBytes != entry.sizeBytes) {
            created.delete()
            throw StorageAccessException.TransferFailed("Byte verification failed for $uniqueName")
        }

        if (!copyOnly) {
            val sourceDoc = DocumentFile.fromSingleUri(context, sourceUri)
            val deleted = sourceDoc?.delete() ?: false
            if (!deleted) {
                throw StorageAccessException.TransferFailed("Copied $uniqueName, but failed to delete SAF source")
            }
        }

        TransferOutcome(
            sourceRef = entry.sourceRef,
            destRef = created.uri.toString(),
            finalFileName = created.name ?: uniqueName,
            verifiedBytes = copiedBytes,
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
