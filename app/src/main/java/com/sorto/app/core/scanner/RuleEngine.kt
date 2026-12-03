package com.sorto.app.core.scanner

import com.sorto.app.core.model.MediaCategory
import com.sorto.app.core.model.MovePlan
import com.sorto.app.core.model.OrganizationRuleConfig
import com.sorto.app.core.model.PlannedAction
import com.sorto.app.core.model.PlannedMove
import com.sorto.app.core.model.ScanEntry
import com.sorto.app.core.model.WhatsAppAccount
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object RuleEngine {

    private val monthFormatter = DateTimeFormatter.ofPattern("yyyy-MM", Locale.US)

    private class MonthLabelCache(private val zoneId: ZoneId) {
        private data class MonthWindow(
            val startMillis: Long,
            val endExclusiveMillis: Long,
            val label: String,
        )

        private val windows = ArrayList<MonthWindow>(24)
        private var lastWindow: MonthWindow? = null

        fun labelFor(epochMillis: Long): String {
            lastWindow?.let { window ->
                if (epochMillis >= window.startMillis && epochMillis < window.endExclusiveMillis) {
                    return window.label
                }
            }
            for (i in windows.indices) {
                val window = windows[i]
                if (epochMillis >= window.startMillis && epochMillis < window.endExclusiveMillis) {
                    lastWindow = window
                    return window.label
                }
            }

            val zoned = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
            val label = zoned.format(monthFormatter)
            val yearMonth = YearMonth.from(zoned)
            val start = yearMonth.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            val end = yearMonth.plusMonths(1).atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            if (epochMillis >= start && epochMillis < end) {
                val window = MonthWindow(start, end, label)
                windows += window
                lastWindow = window
            }
            return label
        }
    }

    fun buildPlan(
        entries: List<ScanEntry>,
        config: OrganizationRuleConfig,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): MovePlan {
        val reservedNamesByDir = HashMap<String, HashSet<String>>()
        val planned = ArrayList<PlannedMove>(entries.size)
        val monthCache = if (config.groupByMonth) MonthLabelCache(zoneId) else null
        val fallbackMillis = System.currentTimeMillis()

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

            val targetDir = buildTargetDirectory(entry, config, zoneId, monthCache, fallbackMillis)
            val reservedInDir = reservedNamesByDir.getOrPut(targetDir.lowercase(Locale.ROOT)) { HashSet() }
            val targetName = deduplicateNameInDir(entry.name, reservedInDir)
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
    ): String = buildTargetDirectory(entry, config, zoneId, monthCache = null, fallbackMillis = System.currentTimeMillis())

    private fun buildTargetDirectory(
        entry: ScanEntry,
        config: OrganizationRuleConfig,
        zoneId: ZoneId,
        monthCache: MonthLabelCache?,
        fallbackMillis: Long,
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
            val epoch = if (entry.lastModifiedMillis > 0L) entry.lastModifiedMillis else fallbackMillis
            val monthFolder = monthCache?.labelFor(epoch)
                ?: Instant.ofEpochMilli(epoch).atZone(zoneId).format(monthFormatter)
            parts += monthFolder
        }
        return parts.joinToString("/")
    }

    private fun deduplicateNameInDir(
        desiredName: String,
        reservedInDir: MutableSet<String>,
    ): String {
        if (reservedInDir.add(desiredName.lowercase(Locale.ROOT))) return desiredName

        val dotIndex = desiredName.lastIndexOf('.')
        val base = if (dotIndex > 0) desiredName.substring(0, dotIndex) else desiredName
        val ext = if (dotIndex > 0) desiredName.substring(dotIndex) else ""
        var index = 1
        while (true) {
            val candidate = "$base ($index)$ext"
            if (reservedInDir.add(candidate.lowercase(Locale.ROOT))) return candidate
            index++
        }
    }
}
