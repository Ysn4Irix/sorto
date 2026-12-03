package com.sorto.app.di

import android.content.Context
import com.sorto.app.core.data.SettingsRepository
import com.sorto.app.core.data.SortoDatabase
import com.sorto.app.core.scanner.DirectoryScanner
import com.sorto.app.core.storage.DirectFileStorageEngine
import com.sorto.app.core.storage.HybridStorageCoordinator
import com.sorto.app.core.storage.SafStorageEngine
import com.sorto.app.core.undo.OperationExecutor

class AppContainer(context: Context) {

    val settingsRepository = SettingsRepository(context)
    val database = SortoDatabase.build(context)

    private val directEngine = DirectFileStorageEngine(context)
    private val safEngine = SafStorageEngine(
        context = context,
        safTreeUrisProvider = { settingsRepository.currentSafTreeUris() },
    )

    val storageCoordinator = HybridStorageCoordinator(
        directEngine = directEngine,
        safEngine = safEngine,
    )

    val scanner = DirectoryScanner(
        storageEngine = storageCoordinator,
        scanEntryDao = database.scanEntryDao(),
    )

    val executor = OperationExecutor(
        storageEngine = storageCoordinator,
        journalDao = database.operationJournalDao(),
        scanEntryDao = database.scanEntryDao(),
        trashDao = database.trashDao(),
    )
}
