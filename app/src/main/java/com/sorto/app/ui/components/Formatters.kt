package com.sorto.app.ui.components

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.sorto.app.R
import com.sorto.app.core.model.MediaCategory
import com.sorto.app.core.model.StorageAccessMode
import com.sorto.app.core.model.ThemePreference
import com.sorto.app.core.model.WhatsAppAccount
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

@Composable
fun formatShortDate(millis: Long): String {
    if (millis <= 0L) return stringResource(R.string.label_unknown_date)
    return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(dateFormatter)
}

@StringRes
fun categoryLabelRes(category: MediaCategory): Int = when (category) {
    MediaCategory.IMAGES -> R.string.category_images
    MediaCategory.VIDEO -> R.string.category_video
    MediaCategory.DOCUMENTS -> R.string.category_documents
    MediaCategory.AUDIO -> R.string.category_audio
    MediaCategory.VOICE_NOTES -> R.string.category_voice_notes
    MediaCategory.ANIMATED_GIFS -> R.string.category_gifs
    MediaCategory.STICKERS -> R.string.category_stickers
    MediaCategory.STATUSES -> R.string.category_statuses
    MediaCategory.OTHER -> R.string.category_other
}

@StringRes
fun accountLabelRes(account: WhatsAppAccount): Int = when (account) {
    WhatsAppAccount.STANDARD -> R.string.account_whatsapp
    WhatsAppAccount.BUSINESS -> R.string.account_business
}

@StringRes
fun accessModeLabelRes(mode: StorageAccessMode): Int = when (mode) {
    StorageAccessMode.DIRECT_ALL_FILES -> R.string.access_mode_direct
    StorageAccessMode.SAF_TREE -> R.string.access_mode_saf
    StorageAccessMode.MEDIASTORE_ONLY -> R.string.access_mode_mediastore
    StorageAccessMode.UNAVAILABLE -> R.string.access_mode_unavailable
}

@StringRes
fun themeLabelRes(pref: ThemePreference): Int = when (pref) {
    ThemePreference.SYSTEM -> R.string.theme_system
    ThemePreference.LIGHT -> R.string.theme_light
    ThemePreference.DARK -> R.string.theme_dark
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
