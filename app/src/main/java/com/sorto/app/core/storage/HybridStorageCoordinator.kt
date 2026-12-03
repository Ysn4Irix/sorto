package com.sorto.app.core.storage

import com.sorto.app.core.model.ScanEntry
import com.sorto.app.core.model.StorageAccessMode
import java.io.InputStream

class HybridStorageCoordinator(
    private val directEngine: DirectFileStorageEngine,
    private val safEngine: SafStorageEngine,
) : StorageEngine {

    override fun availableMode(): StorageAccessMode {
        val direct = directEngine.availableMode()
        if (direct == StorageAccessMode.DIRECT_ALL_FILES) return direct
        return safEngine.availableMode()
    }

    override suspend fun scanEntries(
        onItemVisited: suspend (visitedCount: Int, currentFolder: String) -> Unit,
    ): List<ScanEntry> {
        return when (availableMode()) {
            StorageAccessMode.DIRECT_ALL_FILES -> directEngine.scanEntries(onItemVisited)
            StorageAccessMode.SAF_TREE, StorageAccessMode.MEDIASTORE_ONLY ->
                safEngine.scanEntries(onItemVisited)
            StorageAccessMode.UNAVAILABLE ->
                throw StorageAccessException.PermissionRevoked("WhatsApp directory")
        }
    }

    override suspend fun openInputStream(entry: ScanEntry): InputStream {
        return if (entry.isSafUri) safEngine.openInputStream(entry) else directEngine.openInputStream(entry)
    }

    override suspend fun <T> withBatchCache(block: suspend () -> T): T {
        return safEngine.withBatchCache(block)
    }

    override suspend fun moveOrCopyEntry(
        entry: ScanEntry,
        destinationRootFolder: String,
        targetRelativeDir: String,
        targetFileName: String,
        copyOnly: Boolean,
        safDestinationTreeUri: String?,
    ): TransferOutcome {
        return if (entry.isSafUri) {
            safEngine.moveOrCopyEntry(
                entry,
                destinationRootFolder,
                targetRelativeDir,
                targetFileName,
                copyOnly,
                safDestinationTreeUri,
            )
        } else {
            directEngine.moveOrCopyEntry(
                entry,
                destinationRootFolder,
                targetRelativeDir,
                targetFileName,
                copyOnly,
                safDestinationTreeUri,
            )
        }
    }

    override suspend fun stageToTrash(entry: ScanEntry, trashRootFolderName: String): TransferOutcome {
        return if (entry.isSafUri) {
            safEngine.stageToTrash(entry, trashRootFolderName)
        } else {
            directEngine.stageToTrash(entry, trashRootFolderName)
        }
    }

    override suspend fun restoreFromLocation(
        currentRef: String,
        originalSourceRef: String,
        isOriginalSaf: Boolean,
        originalName: String,
    ): Boolean {
        return if (isOriginalSaf) {
            safEngine.restoreFromLocation(currentRef, originalSourceRef, true, originalName)
        } else {
            directEngine.restoreFromLocation(currentRef, originalSourceRef, false, originalName)
        }
    }

    override suspend fun deletePermanently(ref: String, isSafUri: Boolean): Boolean {
        return if (isSafUri) {
            safEngine.deletePermanently(ref, true)
        } else {
            directEngine.deletePermanently(ref, false)
        }
    }
}
