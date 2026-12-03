package com.sorto.app.core.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sorto.app.core.model.MediaCategory
import com.sorto.app.core.model.OperationBatchSummary
import com.sorto.app.core.model.ScanEntry
import com.sorto.app.core.model.StagedTrashItem
import com.sorto.app.core.model.WhatsAppAccount
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "scan_entries",
    indices = [Index(value = ["lastModifiedMillis"])],
)
data class ScanEntryEntity(
    @PrimaryKey val id: String,
    val accountName: String,
    val categoryName: String,
    val name: String,
    val relativePath: String,
    val sourceRef: String,
    val isSafUri: Boolean,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val isSent: Boolean,
    val mimeType: String,
    val sha256: String?,
    val duplicateGroupId: String?,
    val isPrimaryCopy: Boolean,
)

@Entity(tableName = "operation_batches")
data class OperationBatchEntity(
    @PrimaryKey val batchId: String,
    val title: String,
    val timestampMillis: Long,
    val itemCount: Int,
    val totalBytes: Long,
    val isUndone: Boolean,
)

@Entity(
    tableName = "operation_items",
    indices = [Index(value = ["batchId"])],
)
data class OperationItemEntity(
    @PrimaryKey val id: String,
    val batchId: String,
    val sourceRef: String,
    val destRef: String,
    val isSafOrigin: Boolean,
    val isSafDest: Boolean,
    val originalName: String,
    val sizeBytes: Long,
    val actionType: String,
)

@Entity(tableName = "staged_trash")
data class TrashItemEntity(
    @PrimaryKey val id: String,
    val originalSourceRef: String,
    val isSafOrigin: Boolean,
    val trashFilePath: String,
    val displayName: String,
    val sizeBytes: Long,
    val trashedAtMillis: Long,
)

@Dao
interface ScanEntryDao {
    @Query("SELECT * FROM scan_entries ORDER BY lastModifiedMillis DESC")
    fun observeAll(): Flow<List<ScanEntryEntity>>

    @Query("SELECT * FROM scan_entries")
    suspend fun getAll(): List<ScanEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<ScanEntryEntity>)

    @Query("DELETE FROM scan_entries")
    suspend fun clearAll()

    @Transaction
    suspend fun replaceAll(items: List<ScanEntryEntity>) {
        clearAll()
        if (items.isNotEmpty()) insertAll(items)
    }

    @Query("DELETE FROM scan_entries WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Transaction
    suspend fun deleteByIdsBatched(ids: List<String>) {
        if (ids.isEmpty()) return
        ids.chunked(500).forEach { chunk -> deleteByIds(chunk) }
    }
}

@Dao
interface OperationJournalDao {
    @Query("SELECT * FROM operation_batches ORDER BY timestampMillis DESC")
    fun observeBatches(): Flow<List<OperationBatchEntity>>

    @Query("SELECT * FROM operation_items WHERE batchId = :batchId")
    suspend fun getItemsForBatch(batchId: String): List<OperationItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBatch(batch: OperationBatchEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<OperationItemEntity>)

    @Transaction
    suspend fun recordBatch(batch: OperationBatchEntity, items: List<OperationItemEntity>) {
        insertBatch(batch)
        if (items.isNotEmpty()) insertItems(items)
    }

    @Query("UPDATE operation_batches SET isUndone = :undone WHERE batchId = :batchId")
    suspend fun setBatchUndone(batchId: String, undone: Boolean)
}

@Dao
interface TrashDao {
    @Query("SELECT * FROM staged_trash ORDER BY trashedAtMillis DESC")
    fun observeTrash(): Flow<List<TrashItemEntity>>

    @Query("SELECT * FROM staged_trash")
    suspend fun getAllTrash(): List<TrashItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrash(items: List<TrashItemEntity>)

    @Query("DELETE FROM staged_trash WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM staged_trash WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Transaction
    suspend fun deleteByIdsBatched(ids: List<String>) {
        if (ids.isEmpty()) return
        ids.chunked(500).forEach { chunk -> deleteByIds(chunk) }
    }

    @Query("DELETE FROM staged_trash")
    suspend fun clearAll()
}

@Database(
    entities = [
        ScanEntryEntity::class,
        OperationBatchEntity::class,
        OperationItemEntity::class,
        TrashItemEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class SortoDatabase : RoomDatabase() {
    abstract fun scanEntryDao(): ScanEntryDao
    abstract fun operationJournalDao(): OperationJournalDao
    abstract fun trashDao(): TrashDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_scan_entries_lastModifiedMillis` ON `scan_entries` (`lastModifiedMillis`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_operation_items_batchId` ON `operation_items` (`batchId`)"
                )
            }
        }

        fun build(context: Context): SortoDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                SortoDatabase::class.java,
                "sorto.db",
            )
                .addMigrations(MIGRATION_1_2)
                .build()
        }
    }
}

fun ScanEntry.toEntity(): ScanEntryEntity = ScanEntryEntity(
    id = id,
    accountName = account.name,
    categoryName = category.name,
    name = name,
    relativePath = relativePath,
    sourceRef = sourceRef,
    isSafUri = isSafUri,
    sizeBytes = sizeBytes,
    lastModifiedMillis = lastModifiedMillis,
    isSent = isSent,
    mimeType = mimeType,
    sha256 = sha256,
    duplicateGroupId = duplicateGroupId,
    isPrimaryCopy = isPrimaryCopy,
)

fun ScanEntryEntity.toDomain(): ScanEntry = ScanEntry(
    id = id,
    account = runCatching { WhatsAppAccount.valueOf(accountName) }.getOrDefault(WhatsAppAccount.STANDARD),
    category = runCatching { MediaCategory.valueOf(categoryName) }.getOrDefault(MediaCategory.OTHER),
    name = name,
    relativePath = relativePath,
    sourceRef = sourceRef,
    isSafUri = isSafUri,
    sizeBytes = sizeBytes,
    lastModifiedMillis = lastModifiedMillis,
    isSent = isSent,
    mimeType = mimeType,
    sha256 = sha256,
    duplicateGroupId = duplicateGroupId,
    isPrimaryCopy = isPrimaryCopy,
)

fun OperationBatchEntity.toDomain(): OperationBatchSummary = OperationBatchSummary(
    batchId = batchId,
    title = title,
    timestampMillis = timestampMillis,
    itemCount = itemCount,
    totalBytes = totalBytes,
    isUndone = isUndone,
)

fun TrashItemEntity.toDomain(): StagedTrashItem = StagedTrashItem(
    id = id,
    originalSourceRef = originalSourceRef,
    isSafOrigin = isSafOrigin,
    trashFilePath = trashFilePath,
    displayName = displayName,
    sizeBytes = sizeBytes,
    trashedAtMillis = trashedAtMillis,
)
