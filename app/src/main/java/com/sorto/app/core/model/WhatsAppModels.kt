package com.sorto.app.core.model

enum class WhatsAppAccount(
    val packageName: String,
    val displayName: String,
) {
    STANDARD("com.whatsapp", "WhatsApp"),
    BUSINESS("com.whatsapp.w4b", "WA Business"),
}

enum class MediaCategory(
    val displayName: String,
    val destinationFolderName: String,
) {
    IMAGES("Images", "Images"),
    VIDEO("Video", "Video"),
    DOCUMENTS("Documents", "Documents"),
    AUDIO("Audio", "Audio"),
    VOICE_NOTES("Voice Notes", "Voice Notes"),
    ANIMATED_GIFS("GIFs", "GIFs"),
    STICKERS("Stickers", "Stickers"),
    STATUSES(".Statuses", "Statuses"),
    OTHER("Other", "Other"),
}

enum class StorageAccessMode {
    DIRECT_ALL_FILES,
    SAF_TREE,
    MEDIASTORE_ONLY,
    UNAVAILABLE,
}

enum class ThemePreference {
    SYSTEM,
    LIGHT,
    DARK,
}

data class ScanEntry(
    val id: String,
    val account: WhatsAppAccount,
    val category: MediaCategory,
    val name: String,
    val relativePath: String,
    val sourceRef: String,
    val isSafUri: Boolean,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val isSent: Boolean,
    val mimeType: String,
    val sha256: String? = null,
    val duplicateGroupId: String? = null,
    val isPrimaryCopy: Boolean = true,
)

data class DuplicateGroup(
    val groupId: String,
    val sha256: String,
    val sizeBytes: Long,
    val primary: ScanEntry,
    val duplicates: List<ScanEntry>,
) {
    val reclaimableBytes: Long
        get() = duplicates.sumOf { it.sizeBytes }
}

data class OrganizationRuleConfig(
    val groupByMonth: Boolean = true,
    val isolateSent: Boolean = true,
    val archiveStatuses: Boolean = false,
    val flagDuplicates: Boolean = true,
    val enableBackgroundSchedule: Boolean = false,
    val destinationFolderName: String = "Sorto",
    val safDestinationTreeUri: String? = null,
)

enum class PlannedAction {
    MOVE,
    COPY_STATUS,
    STAGE_TRASH,
}

data class PlannedMove(
    val id: String,
    val entry: ScanEntry,
    val targetRelativeDir: String,
    val targetFileName: String,
    val action: PlannedAction,
)

data class MovePlan(
    val items: List<PlannedMove>,
) {
    val totalBytes: Long
        get() = items.sumOf { it.entry.sizeBytes }
}

data class OperationBatchSummary(
    val batchId: String,
    val title: String,
    val timestampMillis: Long,
    val itemCount: Int,
    val totalBytes: Long,
    val isUndone: Boolean,
)

data class StagedTrashItem(
    val id: String,
    val originalSourceRef: String,
    val isSafOrigin: Boolean,
    val trashFilePath: String,
    val displayName: String,
    val sizeBytes: Long,
    val trashedAtMillis: Long,
)
