package com.sorto.app.core.storage

import android.content.Context
import android.webkit.MimeTypeMap
import com.sorto.app.core.model.ScanEntry
import com.sorto.app.core.model.StorageAccessMode
import com.sorto.app.core.scanner.CategoryClassifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream

class DirectFileStorageEngine(
    private val context: Context,
    private val externalRootProvider: () -> File = { WhatsAppDirectoryLocator.defaultExternalRoot() },
    private val permissionChecker: () -> Boolean = { WhatsAppDirectoryLocator.isAllFilesAccessGranted(context) },
) : StorageEngine {

    override fun availableMode(): StorageAccessMode {
        if (!permissionChecker()) return StorageAccessMode.UNAVAILABLE
        val roots = WhatsAppDirectoryLocator.discoverDirectRoots(externalRootProvider())
        return if (roots.isNotEmpty()) StorageAccessMode.DIRECT_ALL_FILES else StorageAccessMode.UNAVAILABLE
    }

    override suspend fun scanEntries(
        onItemVisited: suspend (visitedCount: Int, currentFolder: String) -> Unit,
    ): List<ScanEntry> = withContext(Dispatchers.IO) {
        if (!permissionChecker()) {
            throw StorageAccessException.PermissionRevoked("All Files Access")
        }
        val roots = WhatsAppDirectoryLocator.discoverDirectRoots(externalRootProvider())
        if (roots.isEmpty()) return@withContext emptyList()

        val results = ArrayList<ScanEntry>(256)
        var visited = 0
        var lastFolder = ""

        for (root in roots) {
            val baseLength = root.directory.absolutePath.length
            val mediaRoot = File(root.directory, "Media")
            val scanBase = if (mediaRoot.exists() && mediaRoot.isDirectory) mediaRoot else root.directory

            scanBase.walkTopDown()
                .onEnter { dir ->
                    !CategoryClassifier.shouldSkipDirectory(dir.name)
                }
                .forEach { file ->
                    currentCoroutineContext().ensureActive()
                    if (!file.isFile || CategoryClassifier.shouldSkipFile(file.name)) {
                        return@forEach
                    }
                    val rel = file.absolutePath
                        .drop(baseLength)
                        .trimStart(File.separatorChar, '/')
                        .replace(File.separatorChar, '/')
                    val classification = CategoryClassifier.classify(root.account, rel)
                    val mime = guessMimeType(file.name)
                    results += ScanEntry(
                        id = "${root.account.name}:${file.absolutePath}",
                        account = root.account,
                        category = classification.category,
                        name = file.name,
                        relativePath = rel,
                        sourceRef = file.absolutePath,
                        isSafUri = false,
                        sizeBytes = file.length(),
                        lastModifiedMillis = file.lastModified(),
                        isSent = classification.isSent,
                        mimeType = mime,
                    )
                    visited++
                    if (visited % 40 == 0) {
                        lastFolder = file.parentFile?.name.orEmpty()
                        onItemVisited(visited, lastFolder)
                    }
                }
        }
        onItemVisited(visited, lastFolder)
        results
    }

    override suspend fun openInputStream(entry: ScanEntry): InputStream = withContext(Dispatchers.IO) {
        val file = File(entry.sourceRef)
        if (!file.exists()) {
            throw StorageAccessException.TransferFailed("Source file missing: ${entry.name}")
        }
        FileInputStream(file)
    }

    override suspend fun moveOrCopyEntry(
        entry: ScanEntry,
        destinationRootFolder: String,
        targetRelativeDir: String,
        targetFileName: String,
        copyOnly: Boolean,
        safDestinationTreeUri: String?,
    ): TransferOutcome = withContext(Dispatchers.IO) {
        val source = File(entry.sourceRef)
        if (!source.exists()) {
            throw StorageAccessException.TransferFailed("Source missing: ${entry.sourceRef}")
        }
        val destBase = File(externalRootProvider(), destinationRootFolder)
        val destDir = if (targetRelativeDir.isBlank()) destBase else File(destBase, targetRelativeDir)
        if (!destDir.exists() && !destDir.mkdirs()) {
            val friendlyPath = if (targetRelativeDir.isBlank()) destinationRootFolder else "$destinationRootFolder/$targetRelativeDir"
            throw StorageAccessException.DestinationUnavailable("Cannot create $friendlyPath")
        }

        val targetFile = resolveCollisionFreeFile(destDir, targetFileName)
        transferFileVerified(source, targetFile, copyOnly = copyOnly)

        TransferOutcome(
            sourceRef = source.absolutePath,
            destRef = targetFile.absolutePath,
            finalFileName = targetFile.name,
            verifiedBytes = targetFile.length(),
        )
    }

    override suspend fun stageToTrash(
        entry: ScanEntry,
        trashRootFolderName: String,
    ): TransferOutcome = withContext(Dispatchers.IO) {
        val source = File(entry.sourceRef)
        if (!source.exists()) {
            throw StorageAccessException.TransferFailed("Source missing: ${entry.sourceRef}")
        }
        val trashDir = File(externalRootProvider(), "$trashRootFolderName/.trash")
        if (!trashDir.exists() && !trashDir.mkdirs()) {
            throw StorageAccessException.DestinationUnavailable("Cannot create trash folder")
        }
        // Keep a .nomedia marker so staged trash does not appear in system gallery apps.
        val nomedia = File(trashDir, ".nomedia")
        if (!nomedia.exists()) runCatching { nomedia.createNewFile() }

        val targetFile = resolveCollisionFreeFile(trashDir, entry.name)
        transferFileVerified(source, targetFile, copyOnly = false)
        TransferOutcome(
            sourceRef = source.absolutePath,
            destRef = targetFile.absolutePath,
            finalFileName = targetFile.name,
            verifiedBytes = targetFile.length(),
        )
    }

    override suspend fun restoreFromLocation(
        currentRef: String,
        originalSourceRef: String,
        isOriginalSaf: Boolean,
        originalName: String,
    ): Boolean = withContext(Dispatchers.IO) {
        if (isOriginalSaf) return@withContext false
        val currentFile = File(currentRef)
        if (!currentFile.exists()) return@withContext false
        val originalTarget = File(originalSourceRef)
        originalTarget.parentFile?.let { parent ->
            if (!parent.exists()) parent.mkdirs()
        }
        val finalDest = if (originalTarget.exists()) {
            resolveCollisionFreeFile(originalTarget.parentFile!!, originalTarget.name)
        } else {
            originalTarget
        }
        transferFileVerified(currentFile, finalDest, copyOnly = false)
        true
    }

    override suspend fun deletePermanently(ref: String, isSafUri: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            if (isSafUri) return@withContext false
            val file = File(ref)
            !file.exists() || file.delete()
        }

    private fun transferFileVerified(source: File, target: File, copyOnly: Boolean) {
        val expectedBytes = source.length()
        if (!copyOnly && source.renameTo(target)) {
            if (target.length() == expectedBytes) return
        }
        FileInputStream(source).use { input ->
            FileOutputStream(target).use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
                output.fd.sync()
            }
        }
        if (target.length() != expectedBytes) {
            target.delete()
            throw StorageAccessException.TransferFailed("Byte verification failed for ${target.name}")
        }
        if (!copyOnly && !source.delete()) {
            throw StorageAccessException.TransferFailed("Copied ${target.name}, but failed to remove source")
        }
    }

    companion object {
        fun resolveCollisionFreeFile(dir: File, desiredName: String): File {
            val initial = File(dir, desiredName)
            if (!initial.exists()) return initial
            val dotIndex = desiredName.lastIndexOf('.')
            val base = if (dotIndex > 0) desiredName.substring(0, dotIndex) else desiredName
            val ext = if (dotIndex > 0) desiredName.substring(dotIndex) else ""
            var index = 1
            while (true) {
                val candidate = File(dir, "$base ($index)$ext")
                if (!candidate.exists()) return candidate
                index++
            }
        }

        fun guessMimeType(fileName: String): String {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                ?: when (ext) {
                    "opus" -> "audio/ogg"
                    "webp" -> "image/webp"
                    "pdf" -> "application/pdf"
                    else -> "application/octet-stream"
                }
        }
    }
}
