package com.jason.trace.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.jason.trace.core.BackupCodec
import com.jason.trace.core.BackupCrypto
import com.jason.trace.data.DbEncryption
import com.jason.trace.data.TraceDatabase
import com.jason.trace.data.TraceRepository
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Automatic daily local encrypted backup (.tracebackup) saved in app-private
 * files/auto_backups/ using AES-256-GCM + Keystore-wrapped local key.
 * Also marks lastBackupAt so users always have a fresh local recovery point.
 */
class AutoBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            val db = TraceDatabase.create(applicationContext)
            val repo = TraceRepository(db.dao(), applicationContext)
            val ok = runNow(applicationContext, repo)
            if (ok) Result.success() else Result.retry()
        }.getOrElse { Result.retry() }
    }

    companion object {
        private const val WORK_NAME = "trace_daily_auto_backup"

        fun scheduleOrCancel(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context.applicationContext)
            if (!enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(24, TimeUnit.HOURS)
                .build()
            wm.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        suspend fun runNow(context: Context, repo: TraceRepository): Boolean {
            val data = repo.exportBackupData()
            val dir = File(context.filesDir, "auto_backups").apply { mkdirs() }
            val passphrase = DbEncryption.passphrase(context).toCharArray()
            val encrypted = BackupCrypto.encrypt(
                BackupCodec.toJson(data).toByteArray(Charsets.UTF_8),
                passphrase
            )
            val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            File(dir, "trace-auto-$stamp.tracebackup").writeBytes(encrypted)
            File(dir, "trace-auto-latest.tracebackup").writeBytes(encrypted)
            // Keep at most the 5 newest daily snapshots + latest pointer.
            val dated = dir.listFiles { f ->
                f.name.startsWith("trace-auto-20") && f.name.endsWith(".tracebackup")
            }?.sortedByDescending { it.name }.orEmpty()
            dated.drop(5).forEach { it.delete() }
            repo.markAutoBackupDone()
            return true
        }

        fun latestSnapshotFile(context: Context): File? =
            File(context.filesDir, "auto_backups/trace-auto-latest.tracebackup")
                .takeIf { it.exists() && it.length() > 0 }

        suspend fun restoreLatestSnapshot(context: Context, repo: TraceRepository): Int {
            val file = latestSnapshotFile(context)
                ?: throw IllegalStateException("No local auto-backup snapshot found")
            val passphrase = DbEncryption.passphrase(context).toCharArray()
            val data = BackupCodec.fromJson(
                String(BackupCrypto.decrypt(file.readBytes(), passphrase), Charsets.UTF_8)
            )
            repo.restoreBackupData(data)
            return data.transactions.size
        }
    }
}
