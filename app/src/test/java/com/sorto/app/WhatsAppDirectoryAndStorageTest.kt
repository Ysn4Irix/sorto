package com.sorto.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.sorto.app.core.model.MediaCategory
import com.sorto.app.core.model.StorageAccessMode
import com.sorto.app.core.model.WhatsAppAccount
import com.sorto.app.core.storage.DirectFileStorageEngine
import com.sorto.app.core.storage.WhatsAppDirectoryLocator
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class WhatsAppDirectoryAndStorageTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `discovers scoped and legacy roots skips hidden dirs and performs verified file operations`() = runTest {
        val root = tempFolder.root
        val stdScoped = File(root, "Android/media/com.whatsapp/WhatsApp/Media").apply { mkdirs() }
        val bizLegacy = File(root, "WhatsApp Business/Media").apply { mkdirs() }

        val imgFile = File(stdScoped, "WhatsApp Images/IMG_001.jpg").apply {
            parentFile!!.mkdirs()
            writeBytes(byteArrayOf(1, 2, 3, 4, 5))
        }
        val statusFile = File(stdScoped, ".Statuses/ST_001.jpg").apply {
            parentFile!!.mkdirs()
            writeBytes(byteArrayOf(9, 8, 7))
        }
        File(stdScoped, ".nomedia").createNewFile()
        File(stdScoped.parentFile, "Databases/msgstore.db.crypt15").apply {
            parentFile!!.mkdirs()
            writeText("encrypted")
        }
        val bizDoc = File(bizLegacy, "WhatsApp Business Documents/Sent/contract.pdf").apply {
            parentFile!!.mkdirs()
            writeText("pdf-body")
        }

        val discovered = WhatsAppDirectoryLocator.discoverDirectRoots(root)
        assertEquals(setOf(WhatsAppAccount.STANDARD, WhatsAppAccount.BUSINESS), discovered.map { it.account }.toSet())

        val engine = DirectFileStorageEngine(
            context = ApplicationProvider.getApplicationContext(),
            externalRootProvider = { root },
            permissionChecker = { true },
        )
        assertEquals(StorageAccessMode.DIRECT_ALL_FILES, engine.availableMode())

        val scanned = engine.scanEntries { _, _ -> }
        assertEquals(3, scanned.size)
        val byName = scanned.associateBy { it.name }
        assertEquals(MediaCategory.IMAGES, byName.getValue("IMG_001.jpg").category)
        assertEquals(MediaCategory.STATUSES, byName.getValue("ST_001.jpg").category)
        assertEquals(MediaCategory.DOCUMENTS, byName.getValue("contract.pdf").category)
        assertTrue(byName.getValue("contract.pdf").isSent)

        // Move verifies source removal and exact byte preservation.
        val moveOutcome = engine.moveOrCopyEntry(
            entry = byName.getValue("IMG_001.jpg"),
            destinationRootFolder = "Sorto",
            targetRelativeDir = "Images/2026-11",
            targetFileName = "IMG_001.jpg",
            copyOnly = false,
            safDestinationTreeUri = null,
        )
        assertFalse(imgFile.exists())
        assertTrue(File(moveOutcome.destRef).exists())
        assertEquals(5L, File(moveOutcome.destRef).length())

        // Restore brings moved file back to original sourceRef.
        val restored = engine.restoreFromLocation(
            currentRef = moveOutcome.destRef,
            originalSourceRef = imgFile.absolutePath,
            isOriginalSaf = false,
            originalName = "IMG_001.jpg",
        )
        assertTrue(restored)
        assertTrue(imgFile.exists())
        assertFalse(File(moveOutcome.destRef).exists())

        // Copy-only status keeps original status clip intact.
        val copyOutcome = engine.moveOrCopyEntry(
            entry = byName.getValue("ST_001.jpg"),
            destinationRootFolder = "Sorto",
            targetRelativeDir = "Statuses/2026-11",
            targetFileName = "ST_001.jpg",
            copyOnly = true,
            safDestinationTreeUri = null,
        )
        assertTrue(statusFile.exists())
        assertTrue(File(copyOutcome.destRef).exists())

        // Trash staging adds .nomedia and hides file cleanly until permanent delete.
        val trashOutcome = engine.stageToTrash(byName.getValue("contract.pdf"), "Sorto")
        assertFalse(bizDoc.exists())
        assertTrue(File(trashOutcome.destRef).exists())
        assertTrue(File(root, "Sorto/.trash/.nomedia").exists())
        assertTrue(engine.deletePermanently(trashOutcome.destRef, isSafUri = false))
        assertFalse(File(trashOutcome.destRef).exists())
    }
}
