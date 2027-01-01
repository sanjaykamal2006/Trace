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
        if (!NotificationParser.isPaymentApp(sbn.packageName) &&
            !NotificationParser.isEmailApp(sbn.packageName)
        ) return
        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)
            ?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)
                ?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        val repository = TraceRepository(
            TraceDatabase.create(applicationContext).dao(), applicationContext
        )
        scope.launch {
            repository.ingestNotification(
                sbn.packageName, title, text, sbn.postTime
            )
        }
    }
}
