package com.sorto.app

import com.sorto.app.core.model.MediaCategory
import com.sorto.app.core.model.OrganizationRuleConfig
import com.sorto.app.core.model.PlannedAction
import com.sorto.app.core.model.ScanEntry
import com.sorto.app.core.model.WhatsAppAccount
import com.sorto.app.core.scanner.RuleEngine
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class RuleEngineTest {

    private val nov2026Millis = Instant.parse("2026-11-15T10:00:00Z").toEpochMilli()

    @Test
    fun `builds monthly isolated Sent copy-only status and staged duplicate plan`() {
        val entries = listOf(
            entry("1", WhatsAppAccount.STANDARD, MediaCategory.IMAGES, "a.jpg", isSent = false),
            entry("2", WhatsAppAccount.BUSINESS, MediaCategory.DOCUMENTS, "b.pdf", isSent = true),
            entry("3", WhatsAppAccount.STANDARD, MediaCategory.STATUSES, "s.mp4", isSent = false),
            entry("4", WhatsAppAccount.STANDARD, MediaCategory.IMAGES, "dup.jpg", isSent = true, duplicateGroupId = "abc", isPrimaryCopy = false),
            entry("5", WhatsAppAccount.STANDARD, MediaCategory.OTHER, "unknown.bin", isSent = false),
        )

        val defaultConfig = OrganizationRuleConfig(
            groupByMonth = true,
            isolateSent = true,
            archiveStatuses = false,
            flagDuplicates = true,
        )
        val defaultPlan = RuleEngine.buildPlan(entries, defaultConfig, ZoneOffset.UTC)
        assertEquals(3, defaultPlan.items.size)
        val byId = defaultPlan.items.associateBy { it.entry.id }

        assertEquals(PlannedAction.MOVE, byId.getValue("1").action)
        assertEquals("Images/2026-11", byId.getValue("1").targetRelativeDir)

        assertEquals(PlannedAction.MOVE, byId.getValue("2").action)
        assertEquals("Business/Documents/Sent/2026-11", byId.getValue("2").targetRelativeDir)

        assertEquals(PlannedAction.STAGE_TRASH, byId.getValue("4").action)
        assertEquals(".trash", byId.getValue("4").targetRelativeDir)

        val archiveStatusConfig = defaultConfig.copy(archiveStatuses = true)
        val archivePlan = RuleEngine.buildPlan(entries, archiveStatusConfig, ZoneOffset.UTC)
        assertEquals(4, archivePlan.items.size)
        val statusMove = archivePlan.items.single { it.entry.id == "3" }
        assertEquals(PlannedAction.COPY_STATUS, statusMove.action)
        assertEquals("Statuses/2026-11", statusMove.targetRelativeDir)
    }

    @Test
    fun `disambiguates colliding filenames within the same target folder`() {
        val entries = listOf(
            entry("1", WhatsAppAccount.STANDARD, MediaCategory.IMAGES, "photo.jpg", isSent = false),
            entry("2", WhatsAppAccount.STANDARD, MediaCategory.IMAGES, "photo.jpg", isSent = false),
        )
        val plan = RuleEngine.buildPlan(
            entries,
            OrganizationRuleConfig(groupByMonth = true, flagDuplicates = false),
            ZoneOffset.UTC,
        )
        assertEquals(listOf("photo.jpg", "photo (1).jpg"), plan.items.map { it.targetFileName })
    }

    private fun entry(
        id: String,
        account: WhatsAppAccount,
        category: MediaCategory,
        name: String,
        isSent: Boolean,
        duplicateGroupId: String? = null,
        isPrimaryCopy: Boolean = true,
    ): ScanEntry = ScanEntry(
        id = id,
        account = account,
        category = category,
        name = name,
        relativePath = "Media/$name",
        sourceRef = "/mock/$id/$name",
        isSafUri = false,
        sizeBytes = 512L,
        lastModifiedMillis = nov2026Millis,
        isSent = isSent,
        mimeType = "application/octet-stream",
        duplicateGroupId = duplicateGroupId,
        isPrimaryCopy = isPrimaryCopy,
    )
}
