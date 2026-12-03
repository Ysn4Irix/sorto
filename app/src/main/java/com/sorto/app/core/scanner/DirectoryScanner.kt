package com.sorto.app.core.scanner

import com.sorto.app.core.data.ScanEntryDao
import com.sorto.app.core.data.toDomain
import com.sorto.app.core.data.toEntity
import com.sorto.app.core.model.DuplicateGroup
import com.sorto.app.core.model.ScanEntry
import com.sorto.app.core.storage.StorageEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ScanStage {
    SCANNING_FILES,
    CHECKING_DUPLICATES,
    SAVING_INDEX,
}

data class ScanProgress(
    val visitedCount: Int,
    val currentFolder: String,
    val stage: ScanStage = ScanStage.SCANNING_FILES,
    val totalCount: Int = 0,
)

data class ScanSnapshot(
    val entries: List<ScanEntry>,
    val duplicateGroups: List<DuplicateGroup>,
)

class DirectoryScanner(
    private val storageEngine: StorageEngine,
    private val scanEntryDao: ScanEntryDao,
) {
    fun observeCachedEntries(): Flow<List<ScanEntry>> {
        return scanEntryDao.observeAll().map { entities -> entities.map { it.toDomain() } }
    }

    suspend fun runScan(
        detectDuplicates: Boolean,
        onProgress: suspend (ScanProgress) -> Unit = {},
    ): ScanSnapshot {
        val rawEntries = storageEngine.scanEntries { count, folder ->
            onProgress(
                ScanProgress(
                    visitedCount = count,
                    currentFolder = folder,
                    stage = ScanStage.SCANNING_FILES,
                )
            )
        }

        val analyzed = if (detectDuplicates && rawEntries.isNotEmpty()) {
            onProgress(
                ScanProgress(
                    visitedCount = 0,
                    currentFolder = "",
                    stage = ScanStage.CHECKING_DUPLICATES,
                    totalCount = rawEntries.size,
                )
            )
            DuplicateHasher.analyze(
                entries = rawEntries,
                onProgress = { processed, total ->
                    onProgress(
                        ScanProgress(
                            visitedCount = processed,
                            currentFolder = "",
                            stage = ScanStage.CHECKING_DUPLICATES,
                            totalCount = total,
                        )
                    )
                },
                openStream = { entry -> storageEngine.openInputStream(entry) },
            )
        } else {
            DuplicateAnalysisResult(rawEntries, emptyList())
        }

        onProgress(
            ScanProgress(
                visitedCount = analyzed.entries.size,
                currentFolder = "",
                stage = ScanStage.SAVING_INDEX,
                totalCount = analyzed.entries.size,
            )
        )
        scanEntryDao.replaceAll(analyzed.entries.map { it.toEntity() })
        return ScanSnapshot(
            entries = analyzed.entries,
            duplicateGroups = analyzed.groups,
        )
    }
}
