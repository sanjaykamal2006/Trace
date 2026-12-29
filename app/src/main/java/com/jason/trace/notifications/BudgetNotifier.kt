package com.jason.trace.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.jason.trace.MainActivity
import com.jason.trace.R
import com.jason.trace.core.Money

/** Slice 10: local budget alert notifications (80% / 100%). */
object BudgetNotifier {

    private const val CHANNEL_ID = "trace_budget_alerts"

    fun notifyThreshold(
        context: Context,
        thresholdPercent: Int,
        spentPaise: Long,
        budgetPaise: Long
    ) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Budget alerts",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Alerts when spending nears your monthly budget"
                }
            )
        }
        val openApp = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = if (thresholdPercent >= 100) {
            "Monthly budget reached"
        } else {
            "80% of monthly budget used"
        }
        val text = "${Money.formatPaise(spentPaise)} of " +
            "${Money.formatPaise(budgetPaise)} spent this month."
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(1000 + thresholdPercent, notification)
        } catch (e: SecurityException) {
            // Notification permission not granted; in-app banner still shows.
        }
    }
}
