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

    @Test
    fun `deleteByIdsBatched handles more than SQLite 999 bind variable limit and migration 1 to 2 indexes apply`() = runTest {
        val bulkEntries = (1..1200).map { index ->
            ScanEntry(
                id = "bulk-$index",
                account = WhatsAppAccount.STANDARD,
                category = MediaCategory.IMAGES,
                name = "IMG_$index.jpg",
                relativePath = "Media/WhatsApp Images/IMG_$index.jpg",
                sourceRef = "/mock/IMG_$index.jpg",
                isSafUri = false,
                sizeBytes = 100L,
                lastModifiedMillis = 1_700_000_000_000L + index,
                isSent = false,
                mimeType = "image/jpeg",
            ).toEntity()
        }
        db.scanEntryDao().replaceAll(bulkEntries)
        assertEquals(1200, db.scanEntryDao().getAll().size)

        db.scanEntryDao().deleteByIdsBatched(bulkEntries.map { it.id })
        assertTrue(db.scanEntryDao().getAll().isEmpty())

        // Verify v1 -> v2 schema migration creates indexes without data loss.
        val v1DbFile = tempFolder.newFile("legacy-v1.db")
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(v1DbFile, null).use { legacy ->
            legacy.execSQL(
                "CREATE TABLE scan_entries (id TEXT NOT NULL PRIMARY KEY, accountName TEXT NOT NULL, categoryName TEXT NOT NULL, name TEXT NOT NULL, relativePath TEXT NOT NULL, sourceRef TEXT NOT NULL, isSafUri INTEGER NOT NULL, sizeBytes INTEGER NOT NULL, lastModifiedMillis INTEGER NOT NULL, isSent INTEGER NOT NULL, mimeType TEXT NOT NULL, sha256 TEXT, duplicateGroupId TEXT, isPrimaryCopy INTEGER NOT NULL)"
            )
            legacy.execSQL(
                "CREATE TABLE operation_batches (batchId TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, timestampMillis INTEGER NOT NULL, itemCount INTEGER NOT NULL, totalBytes INTEGER NOT NULL, isUndone INTEGER NOT NULL)"
            )
            legacy.execSQL(
                "CREATE TABLE operation_items (id TEXT NOT NULL PRIMARY KEY, batchId TEXT NOT NULL, sourceRef TEXT NOT NULL, destRef TEXT NOT NULL, isSafOrigin INTEGER NOT NULL, isSafDest INTEGER NOT NULL, originalName TEXT NOT NULL, sizeBytes INTEGER NOT NULL, actionType TEXT NOT NULL)"
            )
            legacy.execSQL(
                "CREATE TABLE staged_trash (id TEXT NOT NULL PRIMARY KEY, originalSourceRef TEXT NOT NULL, isSafOrigin INTEGER NOT NULL, trashFilePath TEXT NOT NULL, displayName TEXT NOT NULL, sizeBytes INTEGER NOT NULL, trashedAtMillis INTEGER NOT NULL)"
            )
            legacy.execSQL("PRAGMA user_version = 1")
        }
        val context: Context = ApplicationProvider.getApplicationContext()
        val migratedDb = Room.databaseBuilder(context, SortoDatabase::class.java, v1DbFile.absolutePath)
            .allowMainThreadQueries()
            .addMigrations(SortoDatabase.MIGRATION_1_2)
            .build()
        try {
            assertTrue(migratedDb.scanEntryDao().getAll().isEmpty())
        } finally {
            migratedDb.close()
        }
    }
}
