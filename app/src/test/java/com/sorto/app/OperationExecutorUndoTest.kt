package com.sorto.app

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sorto.app.core.data.SortoDatabase
import com.sorto.app.core.data.toEntity
import com.sorto.app.core.model.MediaCategory
import com.sorto.app.core.model.MovePlan
import com.sorto.app.core.model.OrganizationRuleConfig
import com.sorto.app.core.model.PlannedAction
import com.sorto.app.core.model.PlannedMove
import com.sorto.app.core.model.ScanEntry
import com.sorto.app.core.model.WhatsAppAccount
import com.sorto.app.core.storage.DirectFileStorageEngine
import com.sorto.app.core.undo.OperationExecutor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OperationExecutorUndoTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var db: SortoDatabase
    private lateinit var engine: DirectFileStorageEngine
    private lateinit var executor: OperationExecutor

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SortoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        engine = DirectFileStorageEngine(
            context = context,
            externalRootProvider = { tempFolder.root },
            permissionChecker = { true },
        )
        executor = OperationExecutor(
            storageEngine = engine,
            journalDao = db.operationJournalDao(),
            scanEntryDao = db.scanEntryDao(),
            trashDao = db.trashDao(),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `executePlan records journal undo reverses moves and emptyTrash purges staged files`() = runTest {
        val waRoot = File(tempFolder.root, "Android/media/com.whatsapp/WhatsApp/Media").apply { mkdirs() }
        val photoFile = File(waRoot, "WhatsApp Images/IMG_1.jpg").apply {
            parentFile!!.mkdirs()
            writeBytes(ByteArray(32) { 1 })
        }
        val dupFile = File(waRoot, "WhatsApp Images/Sent/IMG_1.jpg").apply {
            parentFile!!.mkdirs()
            writeBytes(ByteArray(32) { 1 })
        }
        val statusFile = File(waRoot, ".Statuses/ST_1.jpg").apply {
            parentFile!!.mkdirs()
            writeBytes(ByteArray(16) { 2 })
        }

        val entry1 = ScanEntry(
            id = "e1",
            account = WhatsAppAccount.STANDARD,
            category = MediaCategory.IMAGES,
            name = "IMG_1.jpg",
            relativePath = "Media/WhatsApp Images/IMG_1.jpg",
            sourceRef = photoFile.absolutePath,
            isSafUri = false,
            sizeBytes = photoFile.length(),
            lastModifiedMillis = 1_700_000_000_000L,
            isSent = false,
            mimeType = "image/jpeg",
        )
        val entry2 = ScanEntry(
            id = "e2",
            account = WhatsAppAccount.STANDARD,
            category = MediaCategory.IMAGES,
            name = "IMG_1.jpg",
            relativePath = "Media/WhatsApp Images/Sent/IMG_1.jpg",
            sourceRef = dupFile.absolutePath,
            isSafUri = false,
            sizeBytes = dupFile.length(),
            lastModifiedMillis = 1_700_000_000_000L,
            isSent = true,
            mimeType = "image/jpeg",
            duplicateGroupId = "dup1",
            isPrimaryCopy = false,
        )
        val entry3 = ScanEntry(
            id = "e3",
            account = WhatsAppAccount.STANDARD,
            category = MediaCategory.STATUSES,
            name = "ST_1.jpg",
            relativePath = "Media/.Statuses/ST_1.jpg",
            sourceRef = statusFile.absolutePath,
            isSafUri = false,
            sizeBytes = statusFile.length(),
            lastModifiedMillis = 1_700_000_000_000L,
            isSent = false,
            mimeType = "image/jpeg",
        )
        db.scanEntryDao().replaceAll(listOf(entry1.toEntity(), entry2.toEntity(), entry3.toEntity()))

        val plan = MovePlan(
            listOf(
                PlannedMove("p1", entry1, "Images/2023-11", "IMG_1.jpg", PlannedAction.MOVE),
                PlannedMove("p2", entry2, ".trash", "IMG_1.jpg", PlannedAction.STAGE_TRASH),
                PlannedMove("p3", entry3, "Statuses/2023-11", "ST_1.jpg", PlannedAction.COPY_STATUS),
            )
        )
        val config = OrganizationRuleConfig(destinationFolderName = "Sorto")
        val summary = executor.executePlan(plan, config, title = "Unit test run")
        assertEquals(3, summary.succeededCount)
        assertEquals(0, summary.failedCount)

        assertFalse(photoFile.exists())
        assertFalse(dupFile.exists())
        assertTrue(statusFile.exists())
        assertTrue(File(tempFolder.root, "Sorto/Images/2023-11/IMG_1.jpg").exists())
        assertTrue(File(tempFolder.root, "Sorto/Statuses/2023-11/ST_1.jpg").exists())
        assertEquals(1, executor.observeTrash().first().size)
        assertEquals(1, db.scanEntryDao().getAll().size) // only copied status stays indexed

        val restoredCount = executor.undoBatch(summary.batchId)
        assertEquals(3, restoredCount)
        assertTrue(photoFile.exists())
        assertTrue(dupFile.exists())
        assertTrue(statusFile.exists())
        assertFalse(File(tempFolder.root, "Sorto/Statuses/2023-11/ST_1.jpg").exists())
        assertTrue(executor.observeTrash().first().isEmpty())
        assertTrue(executor.observeBatches().first().single().isUndone)

        // Now stage duplicate to Trash and permanently purge via emptyTrash().
        executor.stageToTrash(listOf(entry2), config)
        val stagedTrash = executor.observeTrash().first()
        assertEquals(1, stagedTrash.size)
        val trashFile = File(stagedTrash.single().trashFilePath)
        assertTrue(trashFile.exists())

        val purged = executor.emptyTrash()
        assertEquals(1, purged)
        assertFalse(trashFile.exists())
        assertTrue(executor.observeTrash().first().isEmpty())
    }
}
