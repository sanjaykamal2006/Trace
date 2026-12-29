package com.jason.trace.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.jason.trace.data.IngestResult
import com.jason.trace.data.TraceRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * SMS history import (spec: last 90 days by default, on first launch
 * and from Settings). Reads the inbox through the SMS content
 * provider (needs READ_SMS) and feeds every message through the
 * same ingestSms pipeline as live SMS, so dedupe and the review
 * queue apply identically. Re-importing is safe: duplicates merge
 * instead of appearing twice.
 *
 * Runs newest-first and reports progress so the UI can show
 * "checked N messages so far" while it works.
 */
data class ImportResult(
    val checked: Int,
    val imported: Int,
    val merged: Int,
    val needsReview: Int,
    val ignored: Int,
    /** Top sender codes by ignored/review count, in-app only, so a
     *  silent-drop is diagnosable from the import result itself. */
    val topIgnoredSenders: List<Pair<String, Int>> = emptyList(),
    val topReviewSenders: List<Pair<String, Int>> = emptyList()
)

object SmsHistoryImporter {

    const val DEFAULT_DAYS_BACK = 90L

    suspend fun importFromInbox(
        context: Context,
        repository: TraceRepository,
        daysBack: Long = DEFAULT_DAYS_BACK,
        onProgress: (checked: Int) -> Unit = {}
    ): ImportResult = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return@withContext ImportResult(0, 0, 0, 0, 0)
        }
        val since = System.currentTimeMillis() - daysBack * 24 * 60 * 60 * 1000L
        var checked = 0
        var imported = 0
        var merged = 0
        var needsReview = 0
        var ignored = 0
        val ignoredBySender = mutableMapOf<String, Int>()
        val reviewBySender = mutableMapOf<String, Int>()

        val uri = Telephony.Sms.Inbox.CONTENT_URI
        val projection = arrayOf(
            Telephony.Sms.Inbox.ADDRESS,
            Telephony.Sms.Inbox.BODY,
            Telephony.Sms.Inbox.DATE
        )
        val cursor = context.contentResolver.query(
            uri,
            projection,
            "${Telephony.Sms.Inbox.DATE} >= ?",
            arrayOf(since.toString()),
            "${Telephony.Sms.Inbox.DATE} DESC"
        )
        cursor?.use {
            val addressIdx = it.getColumnIndexOrThrow(Telephony.Sms.Inbox.ADDRESS)
            val bodyIdx = it.getColumnIndexOrThrow(Telephony.Sms.Inbox.BODY)
            val dateIdx = it.getColumnIndexOrThrow(Telephony.Sms.Inbox.DATE)
            while (it.moveToNext()) {
                val sender = it.getString(addressIdx) ?: ""
                val body = it.getString(bodyIdx) ?: ""
                val date = it.getLong(dateIdx)
                when (repository.ingestSms(sender, body, date)) {
                    is IngestResult.Imported -> imported++
                    is IngestResult.Merged -> merged++
                    is IngestResult.NeedsReview -> {
                        needsReview++
                        reviewBySender.merge(sender, 1, Int::plus)
                    }
                    IngestResult.Ignored -> {
                        ignored++
                        ignoredBySender.merge(sender, 1, Int::plus)
                    }
                }
                checked++
                if (checked % 25 == 0) onProgress(checked)
            }
        }
        onProgress(checked)
        repository.cleanupExactDuplicates()
        repository.cleanupPromoAndActivationRows()
        repository.setHistoryImported()
        ImportResult(
            checked, imported, merged, needsReview, ignored,
            topIgnoredSenders = ignoredBySender.entries
                .sortedByDescending { it.value }.take(5)
                .map { it.key to it.value },
            topReviewSenders = reviewBySender.entries
                .sortedByDescending { it.value }.take(5)
                .map { it.key to it.value }
        )
    }
}
