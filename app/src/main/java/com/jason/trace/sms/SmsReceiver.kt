package com.jason.trace.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.jason.trace.data.TraceDatabase
import com.jason.trace.data.TraceRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Receives new SMS (RECEIVE_SMS) and hands each one to the same
 * parser + dedupe pipeline as the history import (spec §2–§4).
 *
 * The receiver itself does no parsing: it builds a repository and
 * calls ingestSms, which classifies (OTPs / failed payments /
 * unknown senders ignored), parses, dedupes at insert time, or
 * files the message in the review queue.
 *
 * A crash here must never break SMS delivery, so failures are
 * swallowed — a missed message can be picked up later by the
 * 90-day history import in Settings.
 */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repository = TraceRepository(
                    TraceDatabase.create(context.applicationContext).dao(),
                    context.applicationContext
                )
                for (message in messages) {
                    repository.ingestSms(
                        sender = message.originatingAddress ?: "",
                        body = message.messageBody ?: "",
                        timestampMillis = message.timestampMillis
                    )
                }
            } catch (_: Exception) {
                // See class comment: never break SMS delivery.
            } finally {
                pendingResult.finish()
            }
        }
    }
}
