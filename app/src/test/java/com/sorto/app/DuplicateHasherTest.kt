package com.sorto.app

import com.sorto.app.core.model.MediaCategory
import com.sorto.app.core.model.ScanEntry
import com.sorto.app.core.model.WhatsAppAccount
import com.sorto.app.core.scanner.DuplicateHasher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class DuplicateHasherTest {

    @Test
    fun `groups identical bytes keeps oldest received as primary and separates near-identical sizes`() = runTest {
        val sharedBytes = ByteArray(40 * 1024) { index -> (index % 251).toByte() }
        val nearDuplicateBytes = sharedBytes.copyOf().also { copy ->
            // Change a byte in the middle (outside the head/tail partial sample windows).
            copy[20 * 1024] = (copy[20 * 1024].toInt() xor 0xFF).toByte()
        }
        val uniqueSizeBytes = ByteArray(1024) { 7 }

        val payloads = mapOf(
            "sent_dup" to sharedBytes,
            "received_primary" to sharedBytes,
            "near_dup" to nearDuplicateBytes,
            "unique" to uniqueSizeBytes,
        )

        val entries = listOf(
            sampleEntry(
                id = "sent_dup",
                relativePath = "Media/WhatsApp Images/Sent/photo.jpg",
                sizeBytes = sharedBytes.size.toLong(),
                lastModifiedMillis = 1_000L,
                isSent = true,
            ),
            sampleEntry(
                id = "received_primary",
                relativePath = "Media/WhatsApp Images/photo.jpg",
                sizeBytes = sharedBytes.size.toLong(),
                lastModifiedMillis = 2_000L,
                isSent = false,
            ),
            sampleEntry(
                id = "near_dup",
                relativePath = "Media/WhatsApp Images/photo_edited.jpg",
                sizeBytes = nearDuplicateBytes.size.toLong(),
                lastModifiedMillis = 3_000L,
                isSent = false,
            ),
            sampleEntry(
                id = "unique",
                relativePath = "Media/WhatsApp Images/small.jpg",
                sizeBytes = uniqueSizeBytes.size.toLong(),
                lastModifiedMillis = 4_000L,
                isSent = false,
            ),
        )

        val result = DuplicateHasher.analyze(entries) { entry ->
            ByteArrayInputStream(payloads.getValue(entry.id))
        }

        assertEquals(1, result.groups.size)
        val group = result.groups.single()
        assertEquals("received_primary", group.primary.id)
        assertEquals(listOf("sent_dup"), group.duplicates.map { it.id })
        assertEquals(sharedBytes.size.toLong(), group.reclaimableBytes)

        val mapped = result.entries.associateBy { it.id }
        assertTrue(mapped.getValue("received_primary").isPrimaryCopy)
        assertNotNull(mapped.getValue("received_primary").duplicateGroupId)
        assertFalse(mapped.getValue("sent_dup").isPrimaryCopy)
        assertEquals(
            mapped.getValue("received_primary").sha256,
            mapped.getValue("sent_dup").sha256,
        )
        assertNull(mapped.getValue("near_dup").duplicateGroupId)
        assertNull(mapped.getValue("unique").duplicateGroupId)
    }

    @Test
    fun `hashes small identical-size files only once and reports progress`() = runTest {
        val stickerA = ByteArray(4 * 1024) { 11 }
        val stickerB = ByteArray(4 * 1024) { 11 }
        val stickerOther = ByteArray(4 * 1024) { 22 }
        val payloads = mapOf(
            "s1" to stickerA,
            "s2" to stickerB,
            "s3" to stickerOther,
        )
        val openCounts = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicInteger>()
        val progressEvents = mutableListOf<Pair<Int, Int>>()

        val entries = listOf(
            sampleEntry("s1", "Media/WhatsApp Stickers/a.webp", stickerA.size.toLong(), 1_000L, false),
            sampleEntry("s2", "Media/WhatsApp Stickers/b.webp", stickerB.size.toLong(), 2_000L, true),
            sampleEntry("s3", "Media/WhatsApp Stickers/c.webp", stickerOther.size.toLong(), 3_000L, false),
        )

        val result = DuplicateHasher.analyze(
            entries = entries,
            onProgress = { processed, total -> progressEvents += processed to total },
        ) { entry ->
            openCounts.getOrPut(entry.id) { java.util.concurrent.atomic.AtomicInteger(0) }.incrementAndGet()
            ByteArrayInputStream(payloads.getValue(entry.id))
        }

        assertEquals(1, result.groups.size)
        assertEquals(listOf("s2"), result.groups.single().duplicates.map { it.id })
        assertEquals(1, openCounts.getValue("s1").get())
        assertEquals(1, openCounts.getValue("s2").get())
        assertEquals(1, openCounts.getValue("s3").get())
        assertTrue(progressEvents.isNotEmpty())
        assertEquals(3 to 3, progressEvents.last())
    }

    private fun sampleEntry(
        id: String,
        relativePath: String,
        sizeBytes: Long,
        lastModifiedMillis: Long,
        isSent: Boolean,
    ): ScanEntry = ScanEntry(
        id = id,
        account = WhatsAppAccount.STANDARD,
        category = MediaCategory.IMAGES,
        name = relativePath.substringAfterLast('/'),
        relativePath = relativePath,
        sourceRef = "/mock/$relativePath",
        isSafUri = false,
        sizeBytes = sizeBytes,
        lastModifiedMillis = lastModifiedMillis,
        isSent = isSent,
        mimeType = "image/jpeg",
    )
}
