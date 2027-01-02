package com.jason.trace.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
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
 * Automatic encrypted backup (.tracebackup) saved in:
 * 1. App-private files/auto_backups/ (AES-256-GCM + Keystore-wrapped local key)
 * 2. Optional user-chosen Storage Access Framework (SAF) folder URI so backups
 *    land automatically in Downloads / Drive-synced / Syncthing folders with zero Trace servers.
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

        fun cadenceHours(cadence: String?): Long = when (cadence?.lowercase()) {
            "weekly" -> 24L * 7L
            "monthly" -> 24L * 30L
            else -> 24L
        }

        fun scheduleOrCancel(
            context: Context,
            enabled: Boolean,
            cadence: String = "daily",
            replaceExisting: Boolean = false
        ) {
            val wm = WorkManager.getInstance(context.applicationContext)
            if (!enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val hours = cadenceHours(cadence)
            val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(hours, TimeUnit.HOURS)
                .build()
            wm.enqueueUniquePeriodicWork(
                WORK_NAME,
                if (replaceExisting) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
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

            // Also mirror snapshot into optional user-chosen SAF folder (zero Trace backend).
            val folderUriStr = repo.getBackupFolderUriOnce()
            if (!folderUriStr.isNullOrBlank()) {
                val wroteSaf = writeSnapshotToSafFolder(
                    context = context,
                    treeUri = Uri.parse(folderUriStr),
                    fileName = "trace-backup-$stamp.tracebackup",
                    bytes = encrypted
                )
                if (wroteSaf) repo.markFolderBackupDone()
            }
            return true
        }

        fun writeSnapshotToSafFolder(
            context: Context,
            treeUri: Uri,
            fileName: String,
            bytes: ByteArray
        ): Boolean = runCatching {
            val resolver = context.contentResolver
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
            var existingDocUri: Uri? = null
            val allBackups = mutableListOf<Pair<String, Uri>>()
            resolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME
                ),
                null,
                null,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx) else continue
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    if (name == fileName) existingDocUri = docUri
                    if (name.startsWith("trace-backup-20") && name.endsWith(".tracebackup")) {
                        allBackups += name to docUri
                    }
                }
            }
            val targetUri = existingDocUri ?: DocumentsContract.createDocument(
                resolver,
                parentDocUri,
                "application/octet-stream",
                fileName
            ) ?: return@runCatching false

            resolver.openOutputStream(targetUri, "wt")?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: return@runCatching false

            // Keep newest 5 dated SAF snapshots cleanly so the user's folder stays tidy.
            allBackups
                .filter { it.first != fileName }
                .sortedByDescending { it.first }
                .drop(4)
                .forEach { (_, oldUri) ->
                    runCatching { DocumentsContract.deleteDocument(resolver, oldUri) }
                }
            true
        }.getOrDefault(false)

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
