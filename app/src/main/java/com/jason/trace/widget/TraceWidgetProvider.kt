package com.jason.trace.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.jason.trace.MainActivity
import com.jason.trace.R
import com.jason.trace.core.Direction
import com.jason.trace.core.Money
import com.jason.trace.data.TraceDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

/** Slice 10 extra: home-screen widget — month spent + budget left. */
class TraceWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = TraceDatabase.create(context.applicationContext).dao()
                val cal = Calendar.getInstance()
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val spent = dao.getVisibleTransactionsSince(cal.timeInMillis)
                    .sumOf { tx ->
                        when (Direction.fromName(tx.direction)) {
                            Direction.DEBIT -> tx.amountPaise
                            Direction.REFUND -> -tx.amountPaise
                            else -> 0L
                        }
                    }
                val budget = dao.getSetting(
                    TraceDatabase.KEY_MONTHLY_BUDGET_PAISE
                )?.toLongOrNull()
                val detail = if (budget != null && budget > 0) {
                    val left = budget - spent
                    if (left >= 0) {
                        "${Money.formatPaise(left)} of budget left"
                    } else {
                        "${Money.formatPaise(-left)} over budget"
                    }
                } else {
                    "spent this month"
                }
                val openApp = PendingIntent.getActivity(
                    context, 0,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or
                        PendingIntent.FLAG_IMMUTABLE
                )
                for (id in appWidgetIds) {
                    val views = RemoteViews(
                        context.packageName, R.layout.widget_trace
                    )
                    views.setTextViewText(
                        R.id.widget_spent, Money.formatPaise(spent)
                    )
                    views.setTextViewText(R.id.widget_detail, detail)
                    views.setOnClickPendingIntent(R.id.widget_title, openApp)
                    views.setOnClickPendingIntent(R.id.widget_spent, openApp)
                    appWidgetManager.updateAppWidget(id, views)
                }
            } catch (_: Exception) {
                // Widget must never crash the launcher.
            } finally {
                pendingResult.finish()
            }
        }
    }
}
