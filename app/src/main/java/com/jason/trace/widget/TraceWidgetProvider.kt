package com.jason.trace.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.widget.RemoteViews
import com.jason.trace.MainActivity
import com.jason.trace.R
import com.jason.trace.core.Direction
import com.jason.trace.core.Money
import com.jason.trace.data.TraceDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Home-screen widget: month spent, month badge, and budget left, refreshed live on data changes. */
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
                )?.toLongOrNull()?.takeIf { it > 0 }
                val detail = if (budget != null) {
                    val left = budget - spent
                    if (left >= 0) {
                        "${Money.formatPaise(left)} of budget left"
                    } else {
                        "${Money.formatPaise(-left)} over budget"
                    }
                } else {
                    "spent this month"
                }
                val titleSpannable = SpannableString("Trace.").apply {
                    setSpan(
                        ForegroundColorSpan(Color.parseColor("#9FE870")),
                        5, 6,
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
                val monthLabel = SimpleDateFormat("MMM yyyy", Locale.ENGLISH).format(Date())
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
                    views.setTextViewText(R.id.widget_title, titleSpannable)
                    views.setTextViewText(R.id.widget_month, monthLabel)
                    views.setTextViewText(R.id.widget_spent, Money.formatPaise(spent))
                    views.setTextViewText(R.id.widget_detail, detail)
                    views.setOnClickPendingIntent(R.id.widget_root, openApp)
                    appWidgetManager.updateAppWidget(id, views)
                }
            } catch (_: Exception) {
                // Widget must never crash the launcher.
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        fun refreshAll(context: Context) {
            runCatching {
                val appContext = context.applicationContext
                val manager = AppWidgetManager.getInstance(appContext)
                val component = ComponentName(appContext, TraceWidgetProvider::class.java)
                val ids = manager.getAppWidgetIds(component)
                if (ids.isNotEmpty()) {
                    appContext.sendBroadcast(
                        Intent(appContext, TraceWidgetProvider::class.java).apply {
                            action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                            putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                        }
                    )
                }
            }
        }
    }
}
