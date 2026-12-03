package com.sorto.app.core.undo

import com.sorto.app.core.data.OperationBatchEntity
import com.sorto.app.core.data.OperationItemEntity
import com.sorto.app.core.data.OperationJournalDao
import com.sorto.app.core.data.ScanEntryDao
import com.sorto.app.core.data.TrashDao
import com.sorto.app.core.data.TrashItemEntity
import com.sorto.app.core.data.toDomain
import com.sorto.app.core.model.MovePlan
import com.sorto.app.core.model.OperationBatchSummary
import com.sorto.app.core.model.OrganizationRuleConfig
import com.sorto.app.core.model.PlannedAction
import com.sorto.app.core.model.ScanEntry
import com.sorto.app.core.model.StagedTrashItem
import com.sorto.app.core.storage.StorageEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

data class ExecutionSummary(
    val batchId: String,
    val succeededCount: Int,
    val failedCount: Int,
    val movedBytes: Long,
)

class OperationExecutor(
    private val storageEngine: StorageEngine,
    private val journalDao: OperationJournalDao,
    private val scanEntryDao: ScanEntryDao,
    private val trashDao: TrashDao,
) {

    fun observeBatches(): Flow<List<OperationBatchSummary>> {
        return journalDao.observeBatches().map { list -> list.map { it.toDomain() } }
    }

    fun observeTrash(): Flow<List<StagedTrashItem>> {
        return trashDao.observeTrash().map { list -> list.map { it.toDomain() } }
    }

    suspend fun executePlan(
        plan: MovePlan,
        config: OrganizationRuleConfig,
        title: String = "Organized WhatsApp media",
    ): ExecutionSummary = withContext(Dispatchers.IO) {
        val batchId = UUID.randomUUID().toString()
        val journalItems = ArrayList<OperationItemEntity>(plan.items.size)
        val trashEntities = ArrayList<TrashItemEntity>()
        val removedScanIds = ArrayList<String>()
        var movedBytes = 0L
        var failedCount = 0
        val now = System.currentTimeMillis()

        storageEngine.withBatchCache {
            for (item in plan.items) {
                val outcome = runCatching {
                    when (item.action) {
                        PlannedAction.MOVE -> storageEngine.moveOrCopyEntry(
                            entry = item.entry,
                            destinationRootFolder = config.destinationFolderName,
                            targetRelativeDir = item.targetRelativeDir,
                            targetFileName = item.targetFileName,
                            copyOnly = false,
                            safDestinationTreeUri = config.safDestinationTreeUri,
                        )
                        PlannedAction.COPY_STATUS -> storageEngine.moveOrCopyEntry(
                            entry = item.entry,
                            destinationRootFolder = config.destinationFolderName,
                            targetRelativeDir = item.targetRelativeDir,
                            targetFileName = item.targetFileName,
                            copyOnly = true,
                            safDestinationTreeUri = config.safDestinationTreeUri,
                        )
                        PlannedAction.STAGE_TRASH -> storageEngine.stageToTrash(
                            entry = item.entry,
                            trashRootFolderName = config.destinationFolderName,
                        )
                    }
                }.getOrNull()

                if (outcome == null) {
                    failedCount++
                    continue
                }

                movedBytes += outcome.verifiedBytes
                val isDestSaf = outcome.destRef.startsWith("content://")
                journalItems += OperationItemEntity(
                    id = UUID.randomUUID().toString(),
                    batchId = batchId,
                    sourceRef = outcome.sourceRef,
                    destRef = outcome.destRef,
                    isSafOrigin = item.entry.isSafUri,
                    isSafDest = isDestSaf,
                    originalName = item.entry.name,
                    sizeBytes = outcome.verifiedBytes,
                    actionType = item.action.name,
                )

                if (item.action == PlannedAction.STAGE_TRASH) {
                    trashEntities += TrashItemEntity(
                        id = UUID.randomUUID().toString(),
                        originalSourceRef = outcome.sourceRef,
                        isSafOrigin = item.entry.isSafUri,
                        trashFilePath = outcome.destRef,
                        displayName = outcome.finalFileName,
                        sizeBytes = outcome.verifiedBytes,
                        trashedAtMillis = now,
                    )
                }

                if (item.action != PlannedAction.COPY_STATUS) {
                    removedScanIds += item.entry.id
                }
            }
        }

        if (journalItems.isNotEmpty()) {
            journalDao.recordBatch(
                batch = OperationBatchEntity(
                    batchId = batchId,
                    title = title,
                    timestampMillis = now,
                    itemCount = journalItems.size,
                    totalBytes = movedBytes,
                    isUndone = false,
                ),
                items = journalItems,
            )
        }
        if (trashEntities.isNotEmpty()) {
            trashDao.insertTrash(trashEntities)
        }
        if (removedScanIds.isNotEmpty()) {
            scanEntryDao.deleteByIdsBatched(removedScanIds)
        }

        ExecutionSummary(
            batchId = batchId,
            succeededCount = journalItems.size,
            failedCount = failedCount,
            movedBytes = movedBytes,
        )
    }

    suspend fun stageToTrash(
        entries: List<ScanEntry>,
        config: OrganizationRuleConfig,
        title: String = "Staged ${entries.size} files to Trash",
    ): ExecutionSummary {
        val plan = MovePlan(
            entries.map { entry ->
                com.sorto.app.core.model.PlannedMove(
                    id = "trash:${entry.id}",
                    entry = entry,
                    targetRelativeDir = ".trash",
                    targetFileName = entry.name,
                    action = PlannedAction.STAGE_TRASH,
                )
            }
        )
        return executePlan(plan, config, title = title)
    }

    suspend fun undoBatch(batchId: String): Int = withContext(Dispatchers.IO) {
        val items = journalDao.getItemsForBatch(batchId)
        if (items.isEmpty()) return@withContext 0

        val trashIdByPath = if (items.any { it.actionType == PlannedAction.STAGE_TRASH.name }) {
            trashDao.getAllTrash().associate { it.trashFilePath to it.id }
        } else {
            emptyMap()
        }

        val restoredTrashIds = ArrayList<String>()
        var restored = 0
        for (item in items) {
            val ok = when (item.actionType) {
                PlannedAction.COPY_STATUS.name ->
                    storageEngine.deletePermanently(item.destRef, item.isSafDest)
                else ->
                    storageEngine.restoreFromLocation(
                        currentRef = item.destRef,
                        originalSourceRef = item.sourceRef,
                        isOriginalSaf = item.isSafOrigin,
                        originalName = item.originalName,
                    )
            }
            if (ok) {
                restored++
                if (item.actionType == PlannedAction.STAGE_TRASH.name) {
                    trashIdByPath[item.destRef]?.let { restoredTrashIds += it }
                }
            }
        }
        if (restoredTrashIds.isNotEmpty()) {
            trashDao.deleteByIdsBatched(restoredTrashIds)
        }
        if (restored > 0) {
            journalDao.setBatchUndone(batchId, undone = true)
        }
        restored
    }

    suspend fun emptyTrash(): Int = withContext(Dispatchers.IO) {
        val items = trashDao.getAllTrash()
        val deletedIds = ArrayList<String>(items.size)
        for (item in items) {
            if (storageEngine.deletePermanently(item.trashFilePath, isSafUri = false)) {
                deletedIds += item.id
            }
        }
        if (deletedIds.isNotEmpty()) {
            trashDao.deleteByIdsBatched(deletedIds)
        }
        deletedIds.size
    }
}
