package com.sorto.app.core.storage

import com.sorto.app.core.model.ScanEntry
import com.sorto.app.core.model.StorageAccessMode
import com.sorto.app.core.model.WhatsAppAccount
import java.io.InputStream

sealed class StorageAccessException(message: String, cause: Throwable? = null) :
    Exception(message, cause) {
    class PermissionRevoked(val targetLabel: String, cause: Throwable? = null) :
        StorageAccessException("Storage permission revoked for $targetLabel", cause)

    class DestinationUnavailable(message: String, cause: Throwable? = null) :
        StorageAccessException(message, cause)

    class TransferFailed(message: String, cause: Throwable? = null) :
        StorageAccessException(message, cause)
}

data class TransferOutcome(
    val sourceRef: String,
    val destRef: String,
    val finalFileName: String,
    val verifiedBytes: Long,
)

interface StorageEngine {
    fun availableMode(): StorageAccessMode

    suspend fun scanEntries(
        onItemVisited: suspend (visitedCount: Int, currentFolder: String) -> Unit = { _, _ -> },
    ): List<ScanEntry>

    suspend fun openInputStream(entry: ScanEntry): InputStream

    suspend fun moveOrCopyEntry(
        entry: ScanEntry,
        destinationRootFolder: String,
        targetRelativeDir: String,
        targetFileName: String,
        copyOnly: Boolean,
        safDestinationTreeUri: String?,
    ): TransferOutcome

    suspend fun stageToTrash(
        entry: ScanEntry,
        trashRootFolderName: String,
    ): TransferOutcome

    suspend fun restoreFromLocation(
        currentRef: String,
        originalSourceRef: String,
        isOriginalSaf: Boolean,
        originalName: String,
    ): Boolean

    suspend fun deletePermanently(ref: String, isSafUri: Boolean): Boolean
}

data class RawScannedFile(
    val account: WhatsAppAccount,
    val name: String,
    val relativePath: String,
    val sourceRef: String,
    val isSafUri: Boolean,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val mimeType: String,
)
