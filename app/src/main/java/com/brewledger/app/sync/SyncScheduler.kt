package com.brewledger.app.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

interface SyncWorkScheduler {
    fun enqueueImmediateSync()
    fun schedulePeriodicSync()
    fun cancelAllSyncWork()
}

/**
 * Schedules network-constrained WorkManager sync jobs so offline edits are queued
 * cleanly with zero battery drain and automatically pushed once connectivity returns.
 */
class SyncScheduler(
    private val context: Context
) : SyncWorkScheduler {

    private val workManager: WorkManager
        get() = WorkManager.getInstance(context.applicationContext)

    private val connectedConstraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    override fun enqueueImmediateSync() {
        val request = OneTimeWorkRequestBuilder<GoogleSheetsSyncWorker>()
            .setConstraints(connectedConstraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(
            UNIQUE_IMMEDIATE_WORK,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request
        )
    }

    override fun schedulePeriodicSync() {
        val request = PeriodicWorkRequestBuilder<GoogleSheetsSyncWorker>(1, TimeUnit.HOURS)
            .setConstraints(connectedConstraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
            .build()
        workManager.enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    override fun cancelAllSyncWork() {
        workManager.cancelUniqueWork(UNIQUE_IMMEDIATE_WORK)
        workManager.cancelUniqueWork(UNIQUE_PERIODIC_WORK)
    }

    companion object {
        private const val UNIQUE_IMMEDIATE_WORK = "brew_ledger_sheets_sync_immediate"
        private const val UNIQUE_PERIODIC_WORK = "brew_ledger_sheets_sync_periodic"
    }
}
