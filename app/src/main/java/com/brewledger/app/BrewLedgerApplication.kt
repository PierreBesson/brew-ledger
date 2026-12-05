package com.brewledger.app

import android.app.Application
import com.brewledger.app.data.BrewLedgerDatabase
import com.brewledger.app.data.BrewRepository
import com.brewledger.app.data.SubstanceCatalogLoader
import com.brewledger.app.sync.GoogleAuthManager
import com.brewledger.app.sync.GoogleSheetsApiClient
import com.brewledger.app.sync.SecureSyncPreferences
import com.brewledger.app.sync.SheetsSyncEngine
import com.brewledger.app.sync.SyncScheduler
import com.brewledger.app.sync.SyncStatus

class BrewLedgerApplication : Application() {
    val database: BrewLedgerDatabase by lazy {
        BrewLedgerDatabase.getInstance(this)
    }

    val syncPreferences: SecureSyncPreferences by lazy {
        SecureSyncPreferences(this)
    }

    val googleAuthManager: GoogleAuthManager by lazy {
        GoogleAuthManager(this)
    }

    val sheetsApiClient: GoogleSheetsApiClient by lazy {
        GoogleSheetsApiClient()
    }

    val syncScheduler: SyncScheduler by lazy {
        SyncScheduler(this)
    }

    val sheetsSyncEngine: SheetsSyncEngine by lazy {
        SheetsSyncEngine(
            beanDao = database.coffeeBeanDao(),
            brewDao = database.brewEntryDao(),
            configStore = syncPreferences,
            tokenProvider = googleAuthManager,
            sheetsApi = sheetsApiClient
        )
    }

    val repository: BrewRepository by lazy {
        BrewRepository(
            beanDao = database.coffeeBeanDao(),
            equipmentDao = database.equipmentDao(),
            brewDao = database.brewEntryDao(),
            shotProfileDao = database.shotProfileDao(),
            substanceCatalogProvider = { SubstanceCatalogLoader.loadFromAssets(this) },
            onDataMutated = {
                if (syncPreferences.state.value.isAutoSyncEnabled) {
                    syncPreferences.update {
                        if (it.syncStatus == SyncStatus.IDLE) {
                            it.copy(syncStatus = SyncStatus.OFFLINE_QUEUED)
                        } else {
                            it
                        }
                    }
                    syncScheduler.enqueueImmediateSync()
                }
            }
        )
    }
}
