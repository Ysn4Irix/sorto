package com.sorto.app.core.scanner

import com.sorto.app.core.model.MediaCategory
import com.sorto.app.core.model.WhatsAppAccount

data class ClassificationResult(
    val account: WhatsAppAccount,
    val category: MediaCategory,
    val isSent: Boolean,
)

object CategoryClassifier {

    private val skippedDirs = setOf(
        "backups",
        "databases",
        ".shared",
        ".thumbs",
        "sorto",
        ".trash",
        "cache",
    )

    private val skippedFiles = setOf(
        ".nomedia",
        "thumbs.db",
        ".ds_store",
    )

    fun shouldSkipDirectory(dirName: String): Boolean {
        return dirName.lowercase() in skippedDirs
    }

    fun shouldSkipFile(fileName: String): Boolean {
        val lower = fileName.lowercase()
        return lower in skippedFiles || lower.endsWith(".tmp") || lower.startsWith(".pending-")
    }

    fun classify(account: WhatsAppAccount, relativePath: String): ClassificationResult {
        val normalized = relativePath.replace('\\', '/')
        val segments = normalized.split('/').filter { it.isNotBlank() }
        val lowerSegments = segments.map { it.lowercase() }
        val isSent = lowerSegments.any { it == "sent" }
        val fileName = segments.lastOrNull().orEmpty().lowercase()

        val category = when {
            lowerSegments.any { it == ".statuses" } -> MediaCategory.STATUSES
            lowerSegments.any { it.contains("voice notes") } -> MediaCategory.VOICE_NOTES
            lowerSegments.any { it.contains("animated gifs") } -> MediaCategory.ANIMATED_GIFS
            lowerSegments.any { it.contains("stickers") } -> MediaCategory.STICKERS
            lowerSegments.any { it.contains("images") } -> MediaCategory.IMAGES
            lowerSegments.any { it.contains("video") } -> MediaCategory.VIDEO
            lowerSegments.any { it.contains("documents") } -> MediaCategory.DOCUMENTS
            lowerSegments.any { it.contains("audio") } -> MediaCategory.AUDIO
            else -> classifyByExtension(fileName)
        }

        return ClassificationResult(
            account = account,
            category = category,
            isSent = isSent,
        )
    }

    private fun classifyByExtension(fileName: String): MediaCategory {
        val ext = fileName.substringAfterLast('.', "")
        return when (ext) {
            "jpg", "jpeg", "png", "heic", "heif" -> MediaCategory.IMAGES
            "webp" -> MediaCategory.STICKERS
            "gif" -> MediaCategory.ANIMATED_GIFS
            "mp4", "mkv", "mov", "3gp", "webm" -> MediaCategory.VIDEO
            "opus" -> MediaCategory.VOICE_NOTES
            "mp3", "m4a", "aac", "wav", "ogg", "flac" -> MediaCategory.AUDIO
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "zip" ->
                MediaCategory.DOCUMENTS
            else -> MediaCategory.OTHER
        }
    }
}
