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
        var end = relativePath.length
        while (end > 0 && isPathSeparator(relativePath[end - 1])) {
            end--
        }

        var isSent = false
        var hasStatuses = false
        var hasVoiceNotes = false
        var hasAnimatedGifs = false
        var hasStickers = false
        var hasImages = false
        var hasVideo = false
        var hasDocuments = false
        var hasAudio = false

        var lastStart = 0
        var lastEnd = 0
        var index = 0
        while (index < end) {
            while (index < end && isPathSeparator(relativePath[index])) index++
            if (index >= end) break
            val segStart = index
            while (index < end && !isPathSeparator(relativePath[index])) index++
            val segEnd = index

            lastStart = segStart
            lastEnd = segEnd

            if (!isSent && equalsIgnoreCase(relativePath, segStart, segEnd, "sent")) isSent = true
            if (!hasStatuses && equalsIgnoreCase(relativePath, segStart, segEnd, ".statuses")) hasStatuses = true
            if (!hasVoiceNotes && containsIgnoreCase(relativePath, segStart, segEnd, "voice notes")) hasVoiceNotes = true
            if (!hasAnimatedGifs && containsIgnoreCase(relativePath, segStart, segEnd, "animated gifs")) hasAnimatedGifs = true
            if (!hasStickers && containsIgnoreCase(relativePath, segStart, segEnd, "stickers")) hasStickers = true
            if (!hasImages && containsIgnoreCase(relativePath, segStart, segEnd, "images")) hasImages = true
            if (!hasVideo && containsIgnoreCase(relativePath, segStart, segEnd, "video")) hasVideo = true
            if (!hasDocuments && containsIgnoreCase(relativePath, segStart, segEnd, "documents")) hasDocuments = true
            if (!hasAudio && containsIgnoreCase(relativePath, segStart, segEnd, "audio")) hasAudio = true
        }

        val category = when {
            hasStatuses -> MediaCategory.STATUSES
            hasVoiceNotes -> MediaCategory.VOICE_NOTES
            hasAnimatedGifs -> MediaCategory.ANIMATED_GIFS
            hasStickers -> MediaCategory.STICKERS
            hasImages -> MediaCategory.IMAGES
            hasVideo -> MediaCategory.VIDEO
            hasDocuments -> MediaCategory.DOCUMENTS
            hasAudio -> MediaCategory.AUDIO
            else -> classifyByExtension(relativePath, lastStart, lastEnd)
        }

        return ClassificationResult(
            account = account,
            category = category,
            isSent = isSent,
        )
    }

    private fun isPathSeparator(ch: Char): Boolean = ch == '/' || ch == '\\'

    private fun equalsIgnoreCase(source: String, start: Int, end: Int, target: String): Boolean {
        return end - start == target.length && source.regionMatches(start, target, 0, target.length, ignoreCase = true)
    }

    private fun containsIgnoreCase(source: String, start: Int, end: Int, needle: String): Boolean {
        val limit = end - needle.length
        for (offset in start..limit) {
            if (source.regionMatches(offset, needle, 0, needle.length, ignoreCase = true)) {
                return true
            }
        }
        return false
    }

    private fun classifyByExtension(source: String, nameStart: Int, nameEnd: Int): MediaCategory {
        var dotIndex = -1
        for (i in (nameEnd - 1) downTo nameStart) {
            if (source[i] == '.') {
                dotIndex = i
                break
            }
        }
        if (dotIndex < nameStart) return MediaCategory.OTHER
        val ext = source.substring(dotIndex + 1, nameEnd).lowercase()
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
