package com.sorto.app.core.storage

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import androidx.core.content.ContextCompat
import com.sorto.app.core.model.WhatsAppAccount
import java.io.File

data class DiscoveredRoot(
    val account: WhatsAppAccount,
    val directory: File,
    val isLegacyPath: Boolean,
)

object WhatsAppDirectoryLocator {

    private val candidateRelativePaths: List<Triple<WhatsAppAccount, String, Boolean>> = listOf(
        Triple(WhatsAppAccount.STANDARD, "Android/media/com.whatsapp/WhatsApp", false),
        Triple(WhatsAppAccount.STANDARD, "WhatsApp", true),
        Triple(WhatsAppAccount.BUSINESS, "Android/media/com.whatsapp.w4b/WhatsApp Business", false),
        Triple(WhatsAppAccount.BUSINESS, "WhatsApp Business", true),
    )

    fun discoverDirectRoots(externalStorageRoot: File): List<DiscoveredRoot> {
        if (!externalStorageRoot.exists()) return emptyList()
        val seenCanonical = HashSet<String>()
        return candidateRelativePaths.mapNotNull { (account, relativePath, isLegacy) ->
            val candidate = File(externalStorageRoot, relativePath)
            if (candidate.exists() && candidate.isDirectory) {
                val key = runCatching { candidate.canonicalPath }.getOrDefault(candidate.absolutePath)
                if (seenCanonical.add(key)) {
                    DiscoveredRoot(account = account, directory = candidate, isLegacyPath = isLegacy)
                } else {
                    null
                }
            } else {
                null
            }
        }
    }

    fun isAllFilesAccessGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            val readOk = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            val writeOk = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            readOk && writeOk
        }
    }

    fun hasMediaPermissions(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val img = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_IMAGES
            ) == PackageManager.PERMISSION_GRANTED
            val vid = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_VIDEO
            ) == PackageManager.PERMISSION_GRANTED
            val aud = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            img || vid || aud
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun detectInstalledAccounts(context: Context): Set<WhatsAppAccount> {
        val pm = context.packageManager
        return WhatsAppAccount.entries.filterTo(mutableSetOf()) { account ->
            runCatching {
                pm.getPackageInfo(account.packageName, 0)
                true
            }.getOrDefault(false)
        }
    }

    fun defaultExternalRoot(): File = Environment.getExternalStorageDirectory()
}
