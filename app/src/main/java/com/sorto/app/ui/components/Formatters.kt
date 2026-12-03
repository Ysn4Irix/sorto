package com.sorto.app.ui.components

import com.sorto.app.R
import com.sorto.app.core.model.MediaCategory
import com.sorto.app.ui.SortoDestination
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy · HH:mm", Locale.US)

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unitIndex = 0
    while (value >= 1024.0 && unitIndex < units.lastIndex) {
        value /= 1024.0
        unitIndex++
    }
    return if (unitIndex == 0) {
        "${bytes} B"
    } else {
        String.format(Locale.US, "%.2f %s", value, units[unitIndex])
    }
}

fun formatShortDate(millis: Long): String {
    if (millis <= 0L) return "Unknown date"
    return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(dateFormatter)
}

fun categoryIconRes(category: MediaCategory): Int = when (category) {
    MediaCategory.IMAGES, MediaCategory.ANIMATED_GIFS, MediaCategory.STICKERS, MediaCategory.STATUSES ->
        R.drawable.ic_image
    MediaCategory.VIDEO -> R.drawable.ic_video
    MediaCategory.VOICE_NOTES, MediaCategory.AUDIO -> R.drawable.ic_voice
    MediaCategory.DOCUMENTS -> R.drawable.ic_doc
    MediaCategory.OTHER -> R.drawable.ic_folder
}

fun destinationIconRes(dest: SortoDestination): Int = when (dest) {
    SortoDestination.HOME -> R.drawable.ic_home_filled
    SortoDestination.GRID -> R.drawable.ic_grid_filled
    SortoDestination.RULES -> R.drawable.ic_rules
    SortoDestination.JOURNAL -> R.drawable.ic_history
}
