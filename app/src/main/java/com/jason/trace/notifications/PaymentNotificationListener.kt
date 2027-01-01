package com.jason.trace.notifications

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.jason.trace.core.NotificationParser
import com.jason.trace.data.TraceDatabase
import com.jason.trace.data.TraceRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Slice 8: reads notifications ONLY from known payment/bank apps
 * (NotificationParser.PAYMENT_APPS), parses completed transactions
 * on-device, and feeds the same dedupe path as SMS so a payment
 * alerted by both is counted once. Everything else is ignored
 * without being stored.
 */
class PaymentNotificationListener : NotificationListenerService() {

    private val scope = CoroutineScope(Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        // Skip group summary container notifications — Android posts individual child
        // notifications separately with the full message body. Processing both causes
        // instant double-counting on Gmail / UPI digests.
        if ((sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val isPayment = NotificationParser.isPaymentApp(sbn.packageName)
        val isEmail = NotificationParser.isEmailApp(sbn.packageName)
        if (!isPayment && !isEmail) return
        // Avoid opening SQLCipher on personal email notifications unless
        // Mail app notifications are explicitly opted in.
        if (isEmail && !isEmailOptedInFast()) return

        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)
            ?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)
                ?.toString().orEmpty()
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
            .orEmpty()
        if (title.isBlank() && text.isBlank() && lines.isEmpty()) return

        val repository = TraceRepository(
            TraceDatabase.create(applicationContext).dao(), applicationContext
        )
        scope.launch {
            if (text.isNotBlank()) {
                repository.ingestNotification(
                    sbn.packageName, title, text, sbn.postTime
                )
            } else if (lines.size > 1) {
                for (line in lines) {
                    repository.ingestNotification(
                        sbn.packageName, title, line, sbn.postTime
                    )
                }
            } else {
                val resolvedText = lines.firstOrNull().orEmpty()
                repository.ingestNotification(
                    sbn.packageName, title, resolvedText, sbn.postTime
                )
            }
        }
    }

    private fun isEmailOptedInFast(): Boolean {
        val prefs = applicationContext.getSharedPreferences(
            PREFS_FAST_FLAGS, android.content.Context.MODE_PRIVATE
        )
        // Only short-circuit once the flag has been explicitly cached; on first run after
        // upgrade, let ingestNotification query DB once and populate the cache.
        if (!prefs.contains(KEY_EMAIL_NOTIF_CACHED)) return true
        return prefs.getBoolean(KEY_EMAIL_NOTIF_CACHED, false)
    }

    companion object {
        const val PREFS_FAST_FLAGS = "trace_fast_flags"
        const val KEY_EMAIL_NOTIF_CACHED = "email_notif_enabled"
    }
}
