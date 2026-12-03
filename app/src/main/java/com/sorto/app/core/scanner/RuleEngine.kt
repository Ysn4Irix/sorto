package com.sorto.app.core.scanner

import com.sorto.app.core.model.MediaCategory
import com.sorto.app.core.model.MovePlan
import com.sorto.app.core.model.OrganizationRuleConfig
import com.sorto.app.core.model.PlannedAction
import com.sorto.app.core.model.PlannedMove
import com.sorto.app.core.model.ScanEntry
import com.sorto.app.core.model.WhatsAppAccount
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object RuleEngine {

    private val monthFormatter = DateTimeFormatter.ofPattern("yyyy-MM", Locale.US)

    fun buildPlan(
        entries: List<ScanEntry>,
        config: OrganizationRuleConfig,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): MovePlan {
        val reservedTargetPaths = HashSet<String>()
        val planned = ArrayList<PlannedMove>(entries.size)

        for (entry in entries) {
            if (entry.category == MediaCategory.STATUSES && !config.archiveStatuses) {
                continue
            }
            if (entry.category == MediaCategory.OTHER) {
                continue
            }

            if (config.flagDuplicates && entry.duplicateGroupId != null && !entry.isPrimaryCopy) {
                planned += PlannedMove(
                    id = "plan:${entry.id}",
                    entry = entry,
                    targetRelativeDir = ".trash",
                    targetFileName = entry.name,
                    action = PlannedAction.STAGE_TRASH,
                )
                continue
            }

            val action = if (entry.category == MediaCategory.STATUSES) {
                // Copy statuses rather than moving so WhatsApp's active 24h cache stays intact.
                PlannedAction.COPY_STATUS
            } else {
                PlannedAction.MOVE
            }

            val targetDir = buildTargetDirectory(entry, config, zoneId)
            val targetName = deduplicateNameInPlan(targetDir, entry.name, reservedTargetPaths)
            planned += PlannedMove(
                id = "plan:${entry.id}",
                entry = entry,
                targetRelativeDir = targetDir,
                targetFileName = targetName,
                action = action,
            )
        }

        return MovePlan(planned)
    }

    fun buildTargetDirectory(
        entry: ScanEntry,
        config: OrganizationRuleConfig,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val parts = ArrayList<String>(4)
        if (entry.account == WhatsAppAccount.BUSINESS) {
            parts += "Business"
        }
        parts += entry.category.destinationFolderName
        if (config.isolateSent && entry.isSent) {
            parts += "Sent"
        }
        if (config.groupByMonth) {
            val epoch = if (entry.lastModifiedMillis > 0L) entry.lastModifiedMillis else System.currentTimeMillis()
            val monthFolder = Instant.ofEpochMilli(epoch).atZone(zoneId).format(monthFormatter)
            parts += monthFolder
        }
        return parts.joinToString("/")
    }

    private fun deduplicateNameInPlan(
        targetDir: String,
        desiredName: String,
        reserved: MutableSet<String>,
    ): String {
        val initialKey = "$targetDir/$desiredName".lowercase(Locale.ROOT)
        if (reserved.add(initialKey)) return desiredName

        val dotIndex = desiredName.lastIndexOf('.')
        val base = if (dotIndex > 0) desiredName.substring(0, dotIndex) else desiredName
        val ext = if (dotIndex > 0) desiredName.substring(dotIndex) else ""
        var index = 1
        while (true) {
            val candidate = "$base ($index)$ext"
            val key = "$targetDir/$candidate".lowercase(Locale.ROOT)
            if (reserved.add(key)) return candidate
            index++
        }
    }
}
