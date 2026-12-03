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

    @Test
    fun `saf storage engine batch-queries child documents once per directory without per-file lookups`() = runTest {
        val context: android.content.Context = ApplicationProvider.getApplicationContext()
        val authority = "com.sorto.test.documents"
        val childQueriesByParent = mutableListOf<String>()
        var singleDocQueries = 0

        val provider = object : android.content.ContentProvider() {
            override fun onCreate(): Boolean = true

            override fun query(
                uri: android.net.Uri,
                projection: Array<out String>?,
                selection: String?,
                selectionArgs: Array<out String>?,
                sortOrder: String?,
            ): android.database.Cursor {
                val segs = uri.pathSegments
                if (segs.size >= 4 && segs.lastOrNull() == "children") {
                    val parentId = segs[segs.size - 2]
                    childQueriesByParent += parentId
                    val cols = arrayOf(
                        android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE,
                        android.provider.DocumentsContract.Document.COLUMN_SIZE,
                        android.provider.DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                    )
                    val cursor = android.database.MatrixCursor(cols)
                    when (parentId) {
                        "root" -> {
                            cursor.addRow(arrayOf<Any?>("dir_img", "WhatsApp Images", android.provider.DocumentsContract.Document.MIME_TYPE_DIR, 0L, 1_700_000_000_000L))
                            cursor.addRow(arrayOf<Any?>("dir_db", "Databases", android.provider.DocumentsContract.Document.MIME_TYPE_DIR, 0L, 1_700_000_000_000L))
                        }
                        "dir_img" -> {
                            cursor.addRow(arrayOf<Any?>("f1", "IMG_1.jpg", "image/jpeg", 2048L, 1_700_000_100_000L))
                            cursor.addRow(arrayOf<Any?>("f2", "IMG_2.jpg", "image/jpeg", 4096L, 1_700_000_200_000L))
                            cursor.addRow(arrayOf<Any?>("f_skip", ".nomedia", "application/octet-stream", 0L, 1_700_000_200_000L))
                        }
                        "dir_db" -> {
                            cursor.addRow(arrayOf<Any?>("db1", "msgstore.db", "application/octet-stream", 999L, 1_700_000_300_000L))
                        }
                    }
                    return cursor
                }

                // Document metadata query from DocumentFile.fromTreeUri exists()/canRead()/name
                singleDocQueries++
                val docId = android.provider.DocumentsContract.getDocumentId(uri)
                val cols = arrayOf(
                    android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE,
                    android.provider.DocumentsContract.Document.COLUMN_FLAGS,
                )
                return android.database.MatrixCursor(cols).apply {
                    addRow(
                        arrayOf<Any?>(
                            docId,
                            "WhatsApp",
                            android.provider.DocumentsContract.Document.MIME_TYPE_DIR,
                            android.provider.DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE,
                        )
                    )
                }
            }

            override fun getType(uri: android.net.Uri): String? = null
            override fun insert(uri: android.net.Uri, values: android.content.ContentValues?): android.net.Uri? = null
            override fun delete(uri: android.net.Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
            override fun update(uri: android.net.Uri, values: android.content.ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
        }

        val info = android.content.pm.ProviderInfo().apply {
            this.authority = authority
            exported = true
            grantUriPermissions = true
        }
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal(authority, provider)
        provider.attachInfo(context, info)

        val treeUri = android.provider.DocumentsContract.buildTreeDocumentUri(authority, "root")
        context.grantUriPermission(
            context.packageName,
            treeUri,
            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
        org.robolectric.Shadows.shadowOf(context as Application).grantPermissions(
            android.Manifest.permission.READ_EXTERNAL_STORAGE
        )

        val safEngine = com.sorto.app.core.storage.SafStorageEngine(
            context = context,
            safTreeUrisProvider = { listOf(treeUri.toString()) },
        )
        val entries = safEngine.scanEntries { _, _ -> }

        assertEquals(2, entries.size)
        assertEquals(listOf("IMG_1.jpg", "IMG_2.jpg"), entries.map { it.name })
        assertEquals(listOf("root", "dir_img"), childQueriesByParent)
        // Only the root DocumentFile check should query individual document metadata (zero per-child IPCs).
        assertTrue("Expected at most 3 root metadata queries, got $singleDocQueries", singleDocQueries <= 3)
    }
}
