package com.sorto.app.core.scanner

import com.sorto.app.core.data.ScanEntryDao
import com.sorto.app.core.data.toDomain
import com.sorto.app.core.data.toEntity
import com.sorto.app.core.model.DuplicateGroup
import com.sorto.app.core.model.ScanEntry
import com.sorto.app.core.storage.StorageEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class ScanProgress(
    val visitedCount: Int,
    val currentFolder: String,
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
            onProgress(ScanProgress(visitedCount = count, currentFolder = folder))
        }

        val analyzed = if (detectDuplicates && rawEntries.isNotEmpty()) {
            onProgress(ScanProgress(rawEntries.size, "Checking duplicates"))
            DuplicateHasher.analyze(rawEntries) { entry ->
                storageEngine.openInputStream(entry)
            }
        } else {
            DuplicateAnalysisResult(rawEntries, emptyList())
        }

        scanEntryDao.replaceAll(analyzed.entries.map { it.toEntity() })
        return ScanSnapshot(
            entries = analyzed.entries,
            duplicateGroups = analyzed.groups,
        )
    }
}
