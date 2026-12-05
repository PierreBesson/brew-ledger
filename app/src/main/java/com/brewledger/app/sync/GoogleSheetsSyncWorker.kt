package com.brewledger.app.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.brewledger.app.BrewLedgerApplication

/**
 * WorkManager worker that executes a two-way Google Sheets sync whenever connectivity
 * is available. Retries automatically with exponential backoff on transient failures
 * and stops cleanly if the user revokes OAuth consent or disables sync.
 */
class GoogleSheetsSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? BrewLedgerApplication ?: return Result.failure()
        return when (app.sheetsSyncEngine.sync()) {
            is SyncOutcome.Success,
            SyncOutcome.Disabled -> Result.success()
            is SyncOutcome.RetryLater -> Result.retry()
            SyncOutcome.ReauthRequired,
            SyncOutcome.SpreadsheetMissing,
            is SyncOutcome.PermanentError -> Result.failure()
        }
    }
}
