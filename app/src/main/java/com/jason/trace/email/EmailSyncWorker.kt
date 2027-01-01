package com.jason.trace.email

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.jason.trace.data.TraceDatabase
import com.jason.trace.data.TraceRepository
import java.util.concurrent.TimeUnit

/**
 * Periodic WorkManager worker (15-min interval when >=1 IMAP account
 * is added) to catch sub-₹500 email-only bank/UPI alerts across
 * multiple mailboxes directly on-device.
 */
class EmailSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            val db = TraceDatabase.create(applicationContext)
            val repo = TraceRepository(db.dao(), applicationContext)
            val (_, error) = repo.syncAllImapAccounts()
            if (error != null) Result.retry() else Result.success()
        }.getOrElse { Result.retry() }
    }

    companion object {
        private const val WORK_NAME = "trace_imap_email_sync"

        fun scheduleOrCancel(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context.applicationContext)
            if (!enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<EmailSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            wm.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
