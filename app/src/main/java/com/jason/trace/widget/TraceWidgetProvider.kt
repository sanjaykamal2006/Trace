package com.jason.trace.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import com.jason.trace.MainActivity
import com.jason.trace.R
import com.jason.trace.core.BankDetector
import com.jason.trace.core.Categories
import com.jason.trace.core.Direction
import com.jason.trace.core.Money
import com.jason.trace.core.SeedColorEngine
import com.jason.trace.core.SurfaceStyle
import com.jason.trace.core.WidgetThemeStyle
import com.jason.trace.data.TraceDatabase
import com.jason.trace.data.TransactionEntity
import com.jason.trace.ui.TracePalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class TraceWidgetKind(
    val id: String,
    val title: String,
    val sizeHint: String,
    val layoutResId: Int,
    val hasAddButton: Boolean,
    val defaultRoute: String?
) {
    PULSE(
        id = "pulse",
        title = "Budget Pulse",
        sizeHint = "2×1 to 5×3",
        layoutResId = R.layout.widget_pulse,
        hasAddButton = true,
        defaultRoute = null
    ),
    LEDGER(
        id = "ledger",
        title = "Live Ledger",
        sizeHint = "3×2 to 5×4",
        layoutResId = R.layout.widget_ledger,
        hasAddButton = true,
        defaultRoute = null
    ),
    INSIGHTS(
        id = "insights",
        title = "7-Day Charts",
        sizeHint = "3×2 to 5×4",
        layoutResId = R.layout.widget_insights,
        hasAddButton = true,
        defaultRoute = MainActivity.ROUTE_SUMMARY
    ),
    COOKIE(
        id = "cookie",
        title = "Cookie Stamp",
        sizeHint = "1×1 to 3×3",
        layoutResId = R.layout.widget_cookie,
        hasAddButton = false,
        defaultRoute = null
    ),
    SPARK(
        id = "spark",
        title = "Spend Sparkline",
        sizeHint = "3×2 to 5×3",
        layoutResId = R.layout.widget_spark,
        hasAddButton = true,
        defaultRoute = MainActivity.ROUTE_SUMMARY
    ),
    QUICK(
        id = "quick",
        title = "Quick Log & Ring",
        sizeHint = "3×2 to 5×3",
        layoutResId = R.layout.widget_quick,
        hasAddButton = false,
        defaultRoute = null
    ),
    DUAL_PILL(
        id = "dual_pill",
        title = "Dual Pill",
        sizeHint = "2×1 to 4×1",
        layoutResId = R.layout.widget_dual_pill,
        hasAddButton = false,
        defaultRoute = null
    )
}

data class WidgetColors(
    val cardBg: Int,
    val cardElevated: Int,
    val accent: Int,
    val onAccent: Int,
    val accentContainer: Int,
    val onAccentContainer: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val track: Int,
    val positive: Int,
    val warn: Int,
    val over: Int
)

data class WidgetDataSnapshot(
    val monthLabel: String,
    val shortMonth: String,
    val spentPaise: Long,
    val receivedPaise: Long,
    val budgetPaise: Long?,
    val transactionCount: Int,
    val daysInMonth: Int,
    val dayOfMonth: Int,
    val todaySpentPaise: Long,
    val dailyTotalsLast7: List<Pair<String, Long>>,
    val dailyTotalsLast14: List<Long>,
    val topCategories: List<Pair<String, Long>>,
    val recentTransactions: List<TransactionEntity>,
    val hideAmounts: Boolean,
    val colors: WidgetColors
)

object TraceWidgetRenderer {

    suspend fun loadSamplePreviewSnapshot(context: Context): WidgetDataSnapshot {
        val appCtx = context.applicationContext
        val dao = TraceDatabase.create(appCtx).dao()
        val hideAmounts = dao.getSetting(TraceDatabase.KEY_WIDGET_PRIVACY_HIDE) == "true"
        val colors = resolveColorsFromDao(appCtx, dao)
        val now = Calendar.getInstance()
        val dateNow = now.time
        val dayFmt = SimpleDateFormat("EEE", Locale.ENGLISH)
        val sample14 = listOf(
            24000L, 48000L, 19000L, 76000L, 33000L, 52000L, 41000L,
            42000L, 18000L, 95000L, 31000L, 64000L, 28000L, 64000L
        )
        val daily7 = (0..6).map { offset ->
            val c = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset - 6) }
            dayFmt.format(c.time).take(2) to sample14[7 + offset]
        }
        val tsToday = now.timeInMillis
        val sampleTxns = listOf(
            TransactionEntity(
                id = 1,
                amountPaise = 24000L,
                merchant = "Morning Coffee",
                category = "Food",
                direction = Direction.DEBIT.name,
                timestampMillis = tsToday,
                accountLast4 = "4821",
                sourceSender = "AD-HDFCBK"
            ),
            TransactionEntity(
                id = 2,
                amountPaise = 85000L,
                merchant = "Supermarket",
                category = "Groceries",
                direction = Direction.DEBIT.name,
                timestampMillis = tsToday - 86_400_000L,
                accountLast4 = "9012",
                sourceSender = "VM-SBIN-S"
            ),
            TransactionEntity(
                id = 3,
                amountPaise = 18000L,
                merchant = "Metro Pass",
                category = "Travel",
                direction = Direction.DEBIT.name,
                timestampMillis = tsToday - 2 * 86_400_000L,
                accountLast4 = "1122",
                sourceSender = "AXISBK"
            ),
            TransactionEntity(
                id = 4,
                amountPaise = 45000L,
                merchant = "Bookstore",
                category = "Shopping",
                direction = Direction.DEBIT.name,
                timestampMillis = tsToday - 3 * 86_400_000L,
                mode = "UPI"
            )
        )
        return WidgetDataSnapshot(
            monthLabel = SimpleDateFormat("MMM yyyy", Locale.ENGLISH).format(dateNow),
            shortMonth = SimpleDateFormat("MMM", Locale.ENGLISH).format(dateNow),
            spentPaise = 342000L,
            receivedPaise = 50000L,
            budgetPaise = 1000000L,
            transactionCount = 12,
            daysInMonth = now.getActualMaximum(Calendar.DAY_OF_MONTH),
            dayOfMonth = now.get(Calendar.DAY_OF_MONTH),
            todaySpentPaise = 64000L,
            dailyTotalsLast7 = daily7,
            dailyTotalsLast14 = sample14,
            topCategories = listOf(
                "Food" to 145000L,
                "Groceries" to 112000L,
                "Travel" to 85000L
            ),
            recentTransactions = sampleTxns,
            hideAmounts = hideAmounts,
            colors = colors
        )
    }

    private suspend fun resolveColorsFromDao(
        appCtx: Context,
        dao: com.jason.trace.data.TraceDao
    ): WidgetColors {
        val themeMode = dao.getSetting(TraceDatabase.KEY_THEME_MODE)
        val sysNight = (appCtx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val appDark = when (themeMode) {
            "dark" -> true
            "light" -> false
            else -> sysNight
        }
        val dynamicEnabled = dao.getSetting(TraceDatabase.KEY_DYNAMIC_COLOR) != "false"
        val paletteId = dao.getSetting(TraceDatabase.KEY_COLOR_PALETTE)
        val customHex = dao.getSetting(TraceDatabase.KEY_CUSTOM_ACCENT_HEX)
        val surfaceStyle = SurfaceStyle.fromId(dao.getSetting(TraceDatabase.KEY_SURFACE_STYLE))
        val widgetTheme = WidgetThemeStyle.fromId(dao.getSetting(TraceDatabase.KEY_WIDGET_THEME))

        return resolveWidgetColors(
            context = appCtx,
            appDark = appDark,
            dynamicEnabled = dynamicEnabled,
            paletteId = paletteId,
            customHex = customHex,
            surfaceStyle = surfaceStyle,
            widgetTheme = widgetTheme
        )
    }

    suspend fun loadSnapshot(context: Context): WidgetDataSnapshot {
        val appCtx = context.applicationContext
        val dao = TraceDatabase.create(appCtx).dao()
        val now = Calendar.getInstance()
        val monthStart = (now.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val monthTxns = dao.getVisibleTransactionsSince(monthStart.timeInMillis)
            .sortedByDescending { it.timestampMillis }

        var spent = 0L
        var received = 0L
        val catTotals = LinkedHashMap<String, Long>()
        for (tx in monthTxns) {
            when (Direction.fromName(tx.direction)) {
                Direction.DEBIT -> {
                    spent += tx.amountPaise
                    catTotals[tx.category] = (catTotals[tx.category] ?: 0L) + tx.amountPaise
                }
                Direction.REFUND -> {
                    spent -= tx.amountPaise
                    catTotals[tx.category] = ((catTotals[tx.category] ?: 0L) - tx.amountPaise).coerceAtLeast(0L)
                }
                Direction.CREDIT -> received += tx.amountPaise
                Direction.SELF_TRANSFER -> Unit
            }
        }
        spent = spent.coerceAtLeast(0L)

        // Last 14 days ending today
        val fourteenDaysAgo = (now.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -13)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val twoWeekTxns = if (fourteenDaysAgo.timeInMillis < monthStart.timeInMillis) {
            dao.getVisibleTransactionsSince(fourteenDaysAgo.timeInMillis)
        } else {
            monthTxns
        }
        val dayFmt = SimpleDateFormat("EEE", Locale.ENGLISH)
        val dayKeyFmt = SimpleDateFormat("yyyyMMdd", Locale.US)
        val byDayKey = LinkedHashMap<String, Long>()
        for (tx in twoWeekTxns) {
            val k = dayKeyFmt.format(Date(tx.timestampMillis))
            when (Direction.fromName(tx.direction)) {
                Direction.DEBIT -> byDayKey[k] = (byDayKey[k] ?: 0L) + tx.amountPaise
                Direction.REFUND -> byDayKey[k] = ((byDayKey[k] ?: 0L) - tx.amountPaise).coerceAtLeast(0L)
                else -> Unit
            }
        }
        val daily14 = (0..13).map { offset ->
            val c = (fourteenDaysAgo.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
            byDayKey[dayKeyFmt.format(c.time)] ?: 0L
        }
        val daily7 = (7..13).map { offset ->
            val c = (fourteenDaysAgo.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
            dayFmt.format(c.time).take(2) to daily14[offset]
        }

        val budget = dao.getSetting(TraceDatabase.KEY_MONTHLY_BUDGET_PAISE)
            ?.toLongOrNull()?.takeIf { it > 0L }
        val hideAmounts = dao.getSetting(TraceDatabase.KEY_WIDGET_PRIVACY_HIDE) == "true"
        val colors = resolveColorsFromDao(appCtx, dao)

        val dateNow = Date()
        return WidgetDataSnapshot(
            monthLabel = SimpleDateFormat("MMM yyyy", Locale.ENGLISH).format(dateNow),
            shortMonth = SimpleDateFormat("MMM", Locale.ENGLISH).format(dateNow),
            spentPaise = spent,
            receivedPaise = received,
            budgetPaise = budget,
            transactionCount = monthTxns.size,
            daysInMonth = now.getActualMaximum(Calendar.DAY_OF_MONTH),
            dayOfMonth = now.get(Calendar.DAY_OF_MONTH),
            todaySpentPaise = daily14.lastOrNull() ?: 0L,
            dailyTotalsLast7 = daily7,
            dailyTotalsLast14 = daily14,
            topCategories = catTotals.entries
                .filter { it.value > 0L }
                .sortedByDescending { it.value }
                .take(4)
                .map { it.key to it.value },
            recentTransactions = monthTxns.take(5),
            hideAmounts = hideAmounts,
            colors = colors
        )
    }

    fun resolveWidgetColors(
        context: Context,
        appDark: Boolean,
        dynamicEnabled: Boolean,
        paletteId: String?,
        customHex: String?,
        surfaceStyle: SurfaceStyle,
        widgetTheme: WidgetThemeStyle
    ): WidgetColors {
        val targetDark = when (widgetTheme) {
            WidgetThemeStyle.MATCH_APP -> appDark
            WidgetThemeStyle.OLED -> true
            WidgetThemeStyle.LIGHT -> false
            WidgetThemeStyle.ACCENT -> appDark
        }
        val oledBlack = widgetTheme == WidgetThemeStyle.OLED ||
            (widgetTheme == WidgetThemeStyle.MATCH_APP && surfaceStyle == SurfaceStyle.OLED)

        val useCustom = paletteId == "custom" && SeedColorEngine.parseHexColor(customHex) != null
        val seedRgb = when {
            useCustom -> SeedColorEngine.parseHexColor(customHex)!!
            dynamicEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                val resId = if (targetDark) android.R.color.system_accent1_200 else android.R.color.system_accent1_600
                runCatching { context.getColor(resId) }.getOrDefault(TracePalette.fromId(paletteId).seedArgb)
            }
            else -> TracePalette.fromId(paletteId).seedArgb
        }
        val scheme = SeedColorEngine.buildTonalScheme(seedRgb, targetDark, oledBlack)
        val useAccentSurface = widgetTheme == WidgetThemeStyle.ACCENT

        return WidgetColors(
            cardBg = if (useAccentSurface) scheme.primaryContainer else scheme.surfaceContainerLow,
            cardElevated = if (useAccentSurface) scheme.secondaryContainer else scheme.surfaceContainerHigh,
            accent = if (useAccentSurface) scheme.onPrimaryContainer else scheme.primary,
            onAccent = if (useAccentSurface) scheme.primaryContainer else scheme.onPrimary,
            accentContainer = if (useAccentSurface) scheme.primary else scheme.primaryContainer,
            onAccentContainer = if (useAccentSurface) scheme.onPrimary else scheme.onPrimaryContainer,
            textPrimary = if (useAccentSurface) scheme.onPrimaryContainer else scheme.onSurface,
            textSecondary = if (useAccentSurface) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
            track = if (useAccentSurface) adjustAlpha(scheme.onPrimaryContainer, 0.22f) else scheme.surfaceContainerHighest,
            positive = if (targetDark) 0xFF6EE7B7.toInt() else 0xFF15803D.toInt(),
            warn = if (targetDark) 0xFFFBBF24.toInt() else 0xFFB45309.toInt(),
            over = if (targetDark) 0xFFFFB4AB.toInt() else 0xFFBA1A1A.toInt()
        )
    }

    /**
     * Hybrid 4K RemoteViews builder for real Android Home Screen widgets:
     * - All card backgrounds, rounded badges, pills, transaction rows & typography use native Android XML Views (∞ DPI crisp).
     * - Custom curved geometry (arc gauge, sine wave, 8-lobe cookie, 7-day bars, 14-day sparkline, donut ring)
     *   uses compact, 3.2x–4x native-DPI bitmaps strictly for those graphical boxes.
     */
    fun buildRemoteViews(
        context: Context,
        kind: TraceWidgetKind,
        snap: WidgetDataSnapshot,
        widthDp: Float,
        heightDp: Float,
        openAppPending: PendingIntent?,
        addPending: PendingIntent?,
        quickPendingFactory: ((String?) -> PendingIntent)? = null
    ): RemoteViews {
        val views = RemoteViews(context.packageName, kind.layoutResId)
        val col = snap.colors
        val dpiScale = context.resources.displayMetrics.density.coerceIn(2.6f, 4.0f)

        openAppPending?.let { views.setOnClickPendingIntent(R.id.widget_root, it) }

        if (kind == TraceWidgetKind.COOKIE) {
            bindCookieRemoteViews(views, snap, widthDp, heightDp, dpiScale)
            return views
        }
        if (kind == TraceWidgetKind.DUAL_PILL) {
            bindDualPillRemoteViews(views, snap, addPending)
            return views
        }

        // Shared 4K native header & card surface
        views.setInt(R.id.w_bg, "setColorFilter", col.cardBg)
        views.setTextColor(R.id.w_brand_trace, col.textPrimary)
        views.setTextColor(R.id.w_brand_dot, col.accent)

        val monthText = when (kind) {
            TraceWidgetKind.INSIGHTS -> "Last 7 days"
            TraceWidgetKind.SPARK -> "14d pace"
            TraceWidgetKind.QUICK -> "Quick log"
            else -> snap.monthLabel
        }
        val showMonth = widthDp >= 200f
        views.setViewVisibility(R.id.w_month_pill, if (showMonth) View.VISIBLE else View.GONE)
        if (showMonth) {
            views.setInt(R.id.w_month_bg, "setColorFilter", col.cardElevated)
            views.setTextColor(R.id.w_month_text, col.textSecondary)
            views.setTextViewText(R.id.w_month_text, monthText)
        }
        if (kind.hasAddButton) {
            views.setInt(R.id.w_add_bg, "setColorFilter", col.accentContainer)
            views.setTextColor(R.id.w_add_text, col.onAccentContainer)
            addPending?.let { views.setOnClickPendingIntent(R.id.widget_action_add, it) }
        }

        when (kind) {
            TraceWidgetKind.PULSE -> bindPulseRemoteViews(views, snap, widthDp, heightDp, dpiScale)
            TraceWidgetKind.LEDGER -> bindLedgerRemoteViews(views, snap, widthDp, heightDp)
            TraceWidgetKind.INSIGHTS -> bindInsightsRemoteViews(views, snap, widthDp, dpiScale)
            TraceWidgetKind.SPARK -> bindSparkRemoteViews(views, snap, dpiScale)
            TraceWidgetKind.QUICK -> bindQuickRemoteViews(views, snap, dpiScale, quickPendingFactory, addPending)
            TraceWidgetKind.COOKIE, TraceWidgetKind.DUAL_PILL -> Unit
        }
        return views
    }

    private fun bindPulseRemoteViews(
        views: RemoteViews,
        s: WidgetDataSnapshot,
        wDp: Float,
        hDp: Float,
        scale: Float
    ) {
        val col = s.colors
        val budget = s.budgetPaise
        val pct = if (budget != null && budget > 0L) (s.spentPaise.toFloat() / budget.toFloat()) * 100f else 0f
        val statusColor = statusColorFor(s, pct)

        val compactHeight = hDp < 122f
        val showGauge = !compactHeight && wDp >= 215f
        views.setViewVisibility(R.id.w_pulse_gauge_box, if (showGauge) View.VISIBLE else View.GONE)
        if (showGauge) {
            views.setImageViewBitmap(
                R.id.w_pulse_gauge_img,
                drawGraphicBitmap(112f, 72f, scale) { c, w, h ->
                    val r = min(w * 0.39f, h * 0.72f)
                    val cx = w / 2f
                    val cy = h - 8f
                    val rect = RectF(cx - r, cy - r, cx + r, cy + r)
                    val bgP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE; strokeWidth = 10f; strokeCap = Paint.Cap.ROUND; color = col.track
                    }
                    c.drawArc(rect, 180f, 180f, false, bgP)
                    val sweep = if (budget != null && budget > 0L) (pct.coerceIn(0f, 100f) / 100f) * 180f else 110f
                    val fgP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE; strokeWidth = 10f; strokeCap = Paint.Cap.ROUND; color = statusColor
                    }
                    if (sweep > 1f) c.drawArc(rect, 180f, sweep, false, fgP)
                }
            )
            views.setTextViewText(R.id.w_pulse_pct, if (budget != null && budget > 0L) "${pct.toInt()}%" else "${s.transactionCount}")
            views.setTextColor(R.id.w_pulse_pct, col.textPrimary)
            views.setTextViewText(R.id.w_pulse_pct_sub, if (budget != null && budget > 0L) "used" else "entries")
            views.setTextColor(R.id.w_pulse_pct_sub, col.textSecondary)
        }

        views.setViewVisibility(R.id.w_pulse_label, if (compactHeight) View.GONE else View.VISIBLE)
        views.setTextColor(R.id.w_pulse_label, col.textSecondary)
        views.setTextViewText(R.id.w_pulse_hero, maskAmount(Money.formatPaise(s.spentPaise), s.hideAmounts))
        views.setTextColor(R.id.w_pulse_hero, col.textPrimary)
        views.setTextViewTextSize(R.id.w_pulse_hero, TypedValue.COMPLEX_UNIT_SP, if (wDp < 220f) 18f else 22f)

        if (budget != null && budget > 0L) {
            val left = budget - s.spentPaise
            val daysLeft = (s.daysInMonth - s.dayOfMonth + 1).coerceAtLeast(1)
            val safePerDay = (left / daysLeft).coerceAtLeast(0L)
            val pillText = if (left >= 0L) {
                "${maskAmount(formatShortInr(safePerDay), s.hideAmounts)}/day safe · ${daysLeft}d"
            } else {
                "${maskAmount(formatShortInr(-left), s.hideAmounts)} over budget"
            }
            views.setInt(R.id.w_pulse_pill_bg, "setColorFilter", if (left >= 0L) col.accentContainer else adjustAlpha(col.over, 0.24f))
            views.setTextColor(R.id.w_pulse_pill_text, if (left >= 0L) col.onAccentContainer else col.over)
            views.setTextViewText(R.id.w_pulse_pill_text, pillText)
        } else {
            val avg = s.spentPaise / s.dayOfMonth.coerceAtLeast(1)
            views.setInt(R.id.w_pulse_pill_bg, "setColorFilter", col.cardElevated)
            views.setTextColor(R.id.w_pulse_pill_text, col.textSecondary)
            views.setTextViewText(R.id.w_pulse_pill_text, "${maskAmount(formatShortInr(avg), s.hideAmounts)}/day avg")
        }

        val progressFrac = if (budget != null && budget > 0L) (pct / 100f).coerceIn(0f, 1f) else 0.35f
        val waveW = (wDp - 32f).coerceIn(140f, 440f)
        views.setImageViewBitmap(
            R.id.w_pulse_wave_img,
            drawGraphicBitmap(waveW, 12f, scale) { c, w, h ->
                drawWavyOrFlatBar(c, 2f, 2f, w - 4f, h - 4f, progressFrac, statusColor, col.track, wavy = true)
            }
        )
    }

    private fun bindLedgerRemoteViews(
        views: RemoteViews,
        s: WidgetDataSnapshot,
        wDp: Float,
        hDp: Float
    ) {
        val col = s.colors
        views.setTextViewText(R.id.w_ledger_hero, maskAmount(Money.formatPaise(s.spentPaise), s.hideAmounts))
        views.setTextColor(R.id.w_ledger_hero, col.textPrimary)

        val showIn = s.receivedPaise > 0L && wDp >= 210f
        views.setViewVisibility(R.id.w_ledger_in_pill, if (showIn) View.VISIBLE else View.GONE)
        if (showIn) {
            views.setInt(R.id.w_ledger_in_bg, "setColorFilter", adjustAlpha(col.positive, 0.18f))
            views.setTextColor(R.id.w_ledger_in_text, col.positive)
            views.setTextViewText(R.id.w_ledger_in_text, "+${maskAmount(formatShortInr(s.receivedPaise), s.hideAmounts)} in")
        }

        val maxRows = when {
            hDp >= 245f -> 4
            hDp >= 185f -> 3
            hDp >= 135f -> 2
            else -> 1
        }
        val rows = s.recentTransactions.take(maxRows)
        if (rows.isEmpty()) {
            views.setViewVisibility(R.id.w_ledger_rows, View.GONE)
            views.setViewVisibility(R.id.w_ledger_empty, View.VISIBLE)
            views.setTextColor(R.id.w_ledger_empty, col.textSecondary)
            return
        }
        views.setViewVisibility(R.id.w_ledger_empty, View.GONE)
        views.setViewVisibility(R.id.w_ledger_rows, View.VISIBLE)

        val slotIds = listOf(
            RowViewIds(R.id.w_row_1, R.id.w_row_1_bg, R.id.w_row_1_badge_bg, R.id.w_row_1_initial, R.id.w_row_1_title, R.id.w_row_1_sub, R.id.w_row_1_amt),
            RowViewIds(R.id.w_row_2, R.id.w_row_2_bg, R.id.w_row_2_badge_bg, R.id.w_row_2_initial, R.id.w_row_2_title, R.id.w_row_2_sub, R.id.w_row_2_amt),
            RowViewIds(R.id.w_row_3, R.id.w_row_3_bg, R.id.w_row_3_badge_bg, R.id.w_row_3_initial, R.id.w_row_3_title, R.id.w_row_3_sub, R.id.w_row_3_amt),
            RowViewIds(R.id.w_row_4, R.id.w_row_4_bg, R.id.w_row_4_badge_bg, R.id.w_row_4_initial, R.id.w_row_4_title, R.id.w_row_4_sub, R.id.w_row_4_amt)
        )
        val timeFmt = SimpleDateFormat("d MMM", Locale.ENGLISH)
        slotIds.forEachIndexed { idx, ids ->
            val tx = rows.getOrNull(idx)
            if (tx == null) {
                views.setViewVisibility(ids.container, View.GONE)
            } else {
                views.setViewVisibility(ids.container, View.VISIBLE)
                views.setInt(ids.bg, "setColorFilter", col.cardElevated)
                val catInt = categoryColorInt(tx.category)
                views.setInt(ids.badgeBg, "setColorFilter", adjustAlpha(catInt, 0.22f))
                views.setTextColor(ids.initial, catInt)
                views.setTextViewText(ids.initial, tx.merchant.trim().firstOrNull()?.uppercase() ?: "?")

                views.setTextViewText(ids.title, tx.merchant.ifBlank { "(unknown)" })
                views.setTextColor(ids.title, col.textPrimary)

                val acctBadge = BankDetector.detectAccountLabel(tx.sourceSender, tx.sourceBody, tx.accountLast4, tx.mode)
                val meta = listOfNotNull(tx.category, acctBadge, timeFmt.format(Date(tx.timestampMillis))).joinToString(" · ")
                views.setTextViewText(ids.sub, meta)
                views.setTextColor(ids.sub, col.textSecondary)

                val dir = Direction.fromName(tx.direction)
                val amtColor = when (dir) {
                    Direction.CREDIT, Direction.REFUND -> col.positive
                    Direction.SELF_TRANSFER -> col.textSecondary
                    Direction.DEBIT -> col.textPrimary
                }
                val sign = when (dir) {
                    Direction.CREDIT, Direction.REFUND -> "+"
                    Direction.DEBIT -> "-"
                    Direction.SELF_TRANSFER -> ""
                }
                views.setTextViewText(ids.amt, maskAmount("$sign${formatShortInr(tx.amountPaise)}", s.hideAmounts))
                views.setTextColor(ids.amt, amtColor)
            }
        }
    }

    private fun bindInsightsRemoteViews(
        views: RemoteViews,
        s: WidgetDataSnapshot,
        wDp: Float,
        scale: Float
    ) {
        val col = s.colors
        val showCats = wDp >= 245f && s.topCategories.isNotEmpty()
        views.setViewVisibility(R.id.w_insights_cats_panel, if (showCats) View.VISIBLE else View.GONE)

        val barsW = if (showCats) (wDp * 0.48f).coerceIn(130f, 220f) else (wDp - 32f).coerceIn(140f, 340f)
        views.setImageViewBitmap(
            R.id.w_insights_bars_img,
            drawGraphicBitmap(barsW, 108f, scale) { c, w, h ->
                draw7DayBarsCanvas(c, s, 0f, 0f, w, h, Typeface.SANS_SERIF)
            }
        )

        if (showCats) {
            views.setTextColor(R.id.w_insights_cats_header, col.textSecondary)
            val catMax = s.topCategories.maxOfOrNull { it.second }?.coerceAtLeast(1L) ?: 1L
            val slots = listOf(
                CatViewIds(R.id.w_cat_1, R.id.w_cat_1_name, R.id.w_cat_1_amt, R.id.w_cat_1_bar),
                CatViewIds(R.id.w_cat_2, R.id.w_cat_2_name, R.id.w_cat_2_amt, R.id.w_cat_2_bar),
                CatViewIds(R.id.w_cat_3, R.id.w_cat_3_name, R.id.w_cat_3_amt, R.id.w_cat_3_bar)
            )
            slots.forEachIndexed { idx, ids ->
                val entry = s.topCategories.getOrNull(idx)
                if (entry == null) {
                    views.setViewVisibility(ids.container, View.GONE)
                } else {
                    views.setViewVisibility(ids.container, View.VISIBLE)
                    val (catName, amt) = entry
                    val cInt = categoryColorInt(catName)
                    views.setTextViewText(ids.name, catName)
                    views.setTextColor(ids.name, col.textPrimary)
                    views.setTextViewText(ids.amt, maskAmount(formatShortInr(amt), s.hideAmounts))
                    views.setTextColor(ids.amt, col.textPrimary)
                    val frac = (amt.toFloat() / catMax.toFloat()).coerceIn(0.08f, 1f)
                    views.setImageViewBitmap(
                        ids.bar,
                        drawGraphicBitmap(130f, 6f, scale.coerceAtMost(2.5f)) { c, w, h ->
                            val bgP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col.track }
                            c.drawRoundRect(RectF(0f, 0f, w, h), h / 2f, h / 2f, bgP)
                            val fgP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cInt }
                            c.drawRoundRect(RectF(0f, 0f, w * frac, h), h / 2f, h / 2f, fgP)
                        }
                    )
                }
            }
        }
    }

    private fun bindCookieRemoteViews(
        views: RemoteViews,
        s: WidgetDataSnapshot,
        wDp: Float,
        hDp: Float,
        scale: Float
    ) {
        val col = s.colors
        val side = min(wDp, hDp).coerceIn(56f, 240f)
        val tinyAppIconMode = side < 88f

        views.setImageViewBitmap(
            R.id.w_cookie_bg_img,
            drawGraphicBitmap(side, side, scale) { c, w, h ->
                drawCookieShapeCanvas(c, col, w, h)
            }
        )

        val budget = s.budgetPaise
        val pct = if (budget != null && budget > 0L) (s.spentPaise.toFloat() / budget.toFloat()) * 100f else 0f
        val bigText = if (budget != null && budget > 0L) {
            val left = budget - s.spentPaise
            val fmt = if (tinyAppIconMode) formatCompactInr(left) else formatShortInr(left)
            if (left >= 0L) maskAmount(fmt, s.hideAmounts)
            else "-${maskAmount(if (tinyAppIconMode) formatCompactInr(-left) else formatShortInr(-left), s.hideAmounts)}"
        } else {
            val fmt = if (tinyAppIconMode) formatCompactInr(s.spentPaise) else formatShortInr(s.spentPaise)
            maskAmount(fmt, s.hideAmounts)
        }
        val subText = if (budget != null && budget > 0L) {
            if (tinyAppIconMode) {
                if (budget >= s.spentPaise) "${pct.toInt()}% used" else "Over"
            } else {
                if (budget >= s.spentPaise) "left · ${pct.toInt()}%" else "over budget"
            }
        } else {
            if (tinyAppIconMode) s.shortMonth else "${s.shortMonth} spent"
        }

        views.setViewVisibility(R.id.w_cookie_brand, if (tinyAppIconMode) View.GONE else View.VISIBLE)
        views.setTextColor(R.id.w_cookie_brand, col.onAccentContainer)
        views.setTextViewText(R.id.w_cookie_hero, bigText)
        views.setTextColor(R.id.w_cookie_hero, if (budget != null && pct >= 100f) col.over else col.onAccentContainer)
        views.setTextViewTextSize(
            R.id.w_cookie_hero,
            TypedValue.COMPLEX_UNIT_SP,
            if (tinyAppIconMode) 14f else if (side > 130f) 21f else 17f
        )
        views.setTextViewText(R.id.w_cookie_sub, subText)
        views.setTextColor(R.id.w_cookie_sub, adjustAlpha(col.onAccentContainer, 0.84f))
        views.setTextViewTextSize(R.id.w_cookie_sub, TypedValue.COMPLEX_UNIT_SP, if (tinyAppIconMode) 9.5f else 11f)
    }

    private fun bindSparkRemoteViews(
        views: RemoteViews,
        s: WidgetDataSnapshot,
        scale: Float
    ) {
        val col = s.colors
        val avg14 = if (s.dailyTotalsLast14.isNotEmpty()) {
            s.dailyTotalsLast14.sum() / s.dailyTotalsLast14.size
        } else 0L
        val diffPct = if (avg14 > 0L) (((s.todaySpentPaise - avg14).toFloat() / avg14) * 100f).roundToInt() else 0

        views.setTextColor(R.id.w_spark_today_label, col.textSecondary)
        views.setTextViewText(R.id.w_spark_today_val, maskAmount(formatShortInr(s.todaySpentPaise), s.hideAmounts))
        views.setTextColor(R.id.w_spark_today_val, col.textPrimary)

        val underAvg = diffPct <= 0
        val deltaText = when {
            avg14 <= 0L -> "${s.transactionCount} entries"
            underAvg -> "${-diffPct}% under avg"
            else -> "+$diffPct% vs avg"
        }
        views.setInt(
            R.id.w_spark_delta_bg,
            "setColorFilter",
            if (underAvg) adjustAlpha(col.positive, 0.2f) else adjustAlpha(col.warn, 0.22f)
        )
        views.setTextColor(R.id.w_spark_delta_text, if (underAvg) col.positive else col.warn)
        views.setTextViewText(R.id.w_spark_delta_text, deltaText)

        views.setTextColor(R.id.w_spark_avg_label, col.textSecondary)
        views.setTextViewText(R.id.w_spark_avg_val, maskAmount(formatShortInr(avg14), s.hideAmounts))
        views.setTextColor(R.id.w_spark_avg_val, col.textPrimary)

        views.setImageViewBitmap(
            R.id.w_spark_img,
            drawGraphicBitmap(260f, 68f, scale) { c, w, h ->
                drawSparklineCanvas(c, s.dailyTotalsLast14, avg14, col, 0f, 0f, w, h)
            }
        )
    }

    private fun bindQuickRemoteViews(
        views: RemoteViews,
        s: WidgetDataSnapshot,
        scale: Float,
        quickPendingFactory: ((String?) -> PendingIntent)?,
        fallbackAddPending: PendingIntent?
    ) {
        val col = s.colors
        views.setImageViewBitmap(
            R.id.w_quick_donut_img,
            drawGraphicBitmap(104f, 104f, scale) { c, w, h ->
                drawDonutRingCanvas(c, s.topCategories, col, w, h)
            }
        )
        views.setTextViewText(R.id.w_quick_center_val, maskAmount(formatCompactInr(s.spentPaise), s.hideAmounts))
        views.setTextColor(R.id.w_quick_center_val, col.textPrimary)
        views.setTextColor(R.id.w_quick_center_sub, col.textSecondary)

        val quickActions = listOf(
            QuickBtnSpec(R.id.w_q_btn_food, R.id.w_q_btn_food_bg, R.id.w_q_btn_food_txt, "Food", categoryColorInt("Food")),
            QuickBtnSpec(R.id.w_q_btn_travel, R.id.w_q_btn_travel_bg, R.id.w_q_btn_travel_txt, "Travel", categoryColorInt("Travel")),
            QuickBtnSpec(R.id.w_q_btn_shop, R.id.w_q_btn_shop_bg, R.id.w_q_btn_shop_txt, "Shopping", categoryColorInt("Shopping")),
            QuickBtnSpec(R.id.w_q_btn_any, R.id.w_q_btn_any_bg, R.id.w_q_btn_any_txt, null, col.accent)
        )
        quickActions.forEach { btn ->
            val isAny = btn.category == null
            views.setInt(btn.bg, "setColorFilter", if (isAny) col.accentContainer else col.cardElevated)
            views.setTextColor(btn.txt, if (isAny) col.onAccentContainer else btn.tintColor)
            val pi = quickPendingFactory?.invoke(btn.category) ?: fallbackAddPending
            pi?.let { views.setOnClickPendingIntent(btn.container, it) }
        }
    }

    private fun bindDualPillRemoteViews(
        views: RemoteViews,
        s: WidgetDataSnapshot,
        addPending: PendingIntent?
    ) {
        val col = s.colors
        views.setInt(R.id.w_bg, "setColorFilter", col.cardBg)
        views.setTextViewText(R.id.w_dual_left_val, maskAmount(formatCompactInr(s.spentPaise), s.hideAmounts))
        views.setTextColor(R.id.w_dual_left_val, col.textPrimary)
        views.setTextViewText(R.id.w_dual_left_sub, "${s.shortMonth} spent")
        views.setTextColor(R.id.w_dual_left_sub, col.textSecondary)

        val budget = s.budgetPaise
        val hasBudget = budget != null && budget > 0L
        val overBudget = hasBudget && s.spentPaise > budget!!
        val rightBg = if (overBudget) col.over else col.accentContainer
        val rightFg = if (overBudget) col.onAccent else col.onAccentContainer
        views.setInt(R.id.w_dual_right_bg, "setColorFilter", rightBg)

        if (hasBudget) {
            val left = budget!! - s.spentPaise
            val leftPct = if (budget > 0L) (((budget - s.spentPaise).coerceAtLeast(0L).toFloat() / budget) * 100f).roundToInt() else 0
            val valText = if (left >= 0L) maskAmount(formatCompactInr(left), s.hideAmounts)
            else "-${maskAmount(formatCompactInr(-left), s.hideAmounts)}"
            views.setTextViewText(R.id.w_dual_right_val, valText)
            views.setTextViewText(R.id.w_dual_right_sub, if (left >= 0L) "$leftPct% left" else "Over budget")
        } else {
            views.setTextViewText(R.id.w_dual_right_val, maskAmount(formatCompactInr(s.todaySpentPaise), s.hideAmounts))
            views.setTextViewText(R.id.w_dual_right_sub, "Today · + Log")
        }
        views.setTextColor(R.id.w_dual_right_val, rightFg)
        views.setTextColor(R.id.w_dual_right_sub, adjustAlpha(rightFg, 0.85f))
        addPending?.let { views.setOnClickPendingIntent(R.id.w_dual_right_box, it) }
    }

    /**
     * In-app high-resolution widget preview renderer (used in WidgetStudioSheet).
     * Renders at full device DPI (min 3.2x) cleanly without Binder IPC size limits.
     */
    fun renderBitmap(
        context: Context,
        kind: TraceWidgetKind,
        snap: WidgetDataSnapshot,
        widthDp: Float,
        heightDp: Float
    ): Bitmap {
        val safeW = widthDp.coerceIn(90f, 520f)
        val safeH = heightDp.coerceIn(48f, 480f)
        val scale = context.resources.displayMetrics.density.coerceIn(3.0f, 4.0f)
        val pxW = (safeW * scale).toInt().coerceAtLeast(240)
        val pxH = (safeH * scale).toInt().coerceAtLeast(140)

        val bmp = Bitmap.createBitmap(pxW, pxH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.scale(pxW / safeW, pxH / safeH)

        val baseTypeface = runCatching {
            ResourcesCompat.getFont(context, R.font.plus_jakarta_sans)
        }.getOrNull() ?: Typeface.SANS_SERIF

        when (kind) {
            TraceWidgetKind.PULSE -> drawPulseWidget(canvas, snap, safeW, safeH, baseTypeface)
            TraceWidgetKind.LEDGER -> drawLedgerWidget(canvas, snap, safeW, safeH, baseTypeface)
            TraceWidgetKind.INSIGHTS -> drawInsightsWidget(canvas, snap, safeW, safeH, baseTypeface)
            TraceWidgetKind.COOKIE -> drawCookieWidget(canvas, snap, safeW, safeH, baseTypeface)
            TraceWidgetKind.SPARK -> drawSparkWidget(canvas, snap, safeW, safeH, baseTypeface)
            TraceWidgetKind.QUICK -> drawQuickWidget(canvas, snap, safeW, safeH, baseTypeface)
            TraceWidgetKind.DUAL_PILL -> drawDualPillWidget(canvas, snap, safeW, safeH, baseTypeface)
        }
        return bmp
    }

    private fun drawGraphicBitmap(
        widthDp: Float,
        heightDp: Float,
        targetScale: Float,
        draw: (Canvas, Float, Float) -> Unit
    ): Bitmap {
        var pxW = (widthDp * targetScale).toInt().coerceAtLeast(24)
        var pxH = (heightDp * targetScale).toInt().coerceAtLeast(12)
        val maxPixels = 135_000.0
        val total = pxW.toDouble() * pxH.toDouble()
        if (total > maxPixels) {
            val down = sqrt(maxPixels / total)
            pxW = (pxW * down).toInt().coerceAtLeast(24)
            pxH = (pxH * down).toInt().coerceAtLeast(12)
        }
        val bmp = Bitmap.createBitmap(pxW, pxH, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(pxW / widthDp, pxH / heightDp)
        draw(c, widthDp, heightDp)
        return bmp
    }

    private fun statusColorFor(s: WidgetDataSnapshot, pct: Float): Int = when {
        s.budgetPaise == null || s.budgetPaise <= 0L -> s.colors.accent
        pct >= 100f -> s.colors.over
        pct >= 80f -> s.colors.warn
        else -> s.colors.accent
    }

    private fun drawPulseWidget(c: Canvas, s: WidgetDataSnapshot, w: Float, h: Float, tf: Typeface) {
        val pad = if (h < 105f) 12f else 16f
        val col = s.colors
        drawRoundedCard(c, w, h, 24f, col.cardBg)
        drawBrandHeader(c, col, tf, pad, pad, w, s.monthLabel, showAdd = true, showMonth = w >= 210f)

        val budget = s.budgetPaise
        val pct = if (budget != null && budget > 0L) (s.spentPaise.toFloat() / budget.toFloat()) * 100f else 0f
        val statusColor = statusColorFor(s, pct)
        val spentStr = maskAmount(Money.formatPaise(s.spentPaise), s.hideAmounts)

        val bodyTop = pad + 30f
        val bodyBottom = h - pad - 14f
        val gaugeR = min((w - pad * 2f) * 0.24f, (bodyBottom - bodyTop) * 0.65f).coerceIn(32f, 64f)
        val cx = pad + gaugeR + 6f
        val cy = bodyTop + gaugeR + 14f

        val arcRect = RectF(cx - gaugeR, cy - gaugeR, cx + gaugeR, cy + gaugeR)
        c.drawArc(arcRect, 180f, 180f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 10f; strokeCap = Paint.Cap.ROUND; color = col.track
        })
        val sweep = if (budget != null && budget > 0L) (pct.coerceIn(0f, 100f) / 100f) * 180f else 110f
        if (sweep > 1f) {
            c.drawArc(arcRect, 180f, sweep, false, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 10f; strokeCap = Paint.Cap.ROUND; color = statusColor
            })
        }

        val pGaugeVal = makePaint(col.textPrimary, if (gaugeR < 42f) 13f else 16f, tf, bold = true).apply { textAlign = Paint.Align.CENTER }
        c.drawText(if (budget != null && budget > 0L) "${pct.toInt()}%" else "${s.transactionCount}", cx, cy - 4f, pGaugeVal)
        val pGaugeSub = makePaint(col.textSecondary, 10f, tf, bold = true).apply { textAlign = Paint.Align.CENTER }
        c.drawText(if (budget != null && budget > 0L) "used" else "entries", cx, cy + 9f, pGaugeSub)

        val rightX = cx + gaugeR + 18f
        val heroSize = if (w - rightX > 155f) 24f else 19f
        c.drawText("Spent this month", rightX, bodyTop + 14f, makePaint(col.textSecondary, 11f, tf, bold = true))
        c.drawText(spentStr, rightX, bodyTop + 18f + heroSize, makePaint(col.textPrimary, heroSize, tf, bold = true))

        if (budget != null && budget > 0L) {
            val left = budget - s.spentPaise
            val daysLeft = (s.daysInMonth - s.dayOfMonth + 1).coerceAtLeast(1)
            val safePerDay = (left / daysLeft).coerceAtLeast(0L)
            val pillText = if (left >= 0L) "${maskAmount(formatShortInr(safePerDay), s.hideAmounts)}/day safe · ${daysLeft}d"
            else "${maskAmount(formatShortInr(-left), s.hideAmounts)} over budget"
            drawBadgePill(
                c, pillText, rightX, bodyTop + 28f + heroSize,
                if (left >= 0L) col.accentContainer else adjustAlpha(col.over, 0.22f),
                if (left >= 0L) col.onAccentContainer else col.over,
                tf, 10.5f, (w - pad - rightX).coerceAtLeast(60f)
            )
        }
        val progressFrac = if (budget != null && budget > 0L) (pct / 100f).coerceIn(0f, 1f) else 0.35f
        drawWavyOrFlatBar(c, pad, h - pad - 4f, w - pad * 2f, 8f, progressFrac, statusColor, col.track, wavy = true)
    }

    private fun drawLedgerWidget(c: Canvas, s: WidgetDataSnapshot, w: Float, h: Float, tf: Typeface) {
        val pad = 16f
        val col = s.colors
        drawRoundedCard(c, w, h, 24f, col.cardBg)
        drawBrandHeader(c, col, tf, pad, pad, w, s.monthLabel, showAdd = true, showMonth = w >= 220f)
        val heroY = pad + 52f
        val pHero = makePaint(col.textPrimary, 23f, tf, bold = true)
        c.drawText(maskAmount(Money.formatPaise(s.spentPaise), s.hideAmounts), pad, heroY, pHero)
        if (s.receivedPaise > 0L && w >= 210f) {
            val heroW = pHero.measureText(maskAmount(Money.formatPaise(s.spentPaise), s.hideAmounts))
            drawBadgePill(
                c, "+${maskAmount(formatShortInr(s.receivedPaise), s.hideAmounts)} in",
                pad + heroW + 10f, heroY - 17f,
                adjustAlpha(col.positive, 0.18f), col.positive, tf, 10.5f,
                (w - pad * 2f - heroW - 14f).coerceAtLeast(48f)
            )
        }
        val listTop = heroY + 12f
        val rowHeight = 42f
        val gap = 5f
        val maxRows = (((h - pad - listTop).coerceAtLeast(0f) + gap) / (rowHeight + gap)).toInt().coerceIn(0, 5)
        val rows = s.recentTransactions.take(maxRows)
        val rBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col.cardElevated }
        val timeFmt = SimpleDateFormat("d MMM", Locale.ENGLISH)
        rows.forEachIndexed { idx, tx ->
            val top = listTop + idx * (rowHeight + gap)
            c.drawRoundRect(RectF(pad, top, w - pad, top + rowHeight), 14f, 14f, rBgPaint)
            val catInt = categoryColorInt(tx.category)
            val avRect = RectF(pad + 8f, top + 7f, pad + 36f, top + 35f)
            c.drawRoundRect(avRect, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = adjustAlpha(catInt, 0.18f) })
            val pInit = makePaint(catInt, 12.5f, tf, bold = true).apply { textAlign = Paint.Align.CENTER }
            c.drawText(tx.merchant.trim().firstOrNull()?.uppercase() ?: "?", avRect.centerX(), avRect.centerY() + 4.5f, pInit)

            val dir = Direction.fromName(tx.direction)
            val amtColor = when (dir) {
                Direction.CREDIT, Direction.REFUND -> col.positive
                Direction.SELF_TRANSFER -> col.textSecondary
                Direction.DEBIT -> col.textPrimary
            }
            val sign = when (dir) {
                Direction.CREDIT, Direction.REFUND -> "+"
                Direction.DEBIT -> "-"
                Direction.SELF_TRANSFER -> ""
            }
            val amtStr = maskAmount("$sign${formatShortInr(tx.amountPaise)}", s.hideAmounts)
            val pAmt = makePaint(amtColor, 13f, tf, bold = true).apply { textAlign = Paint.Align.RIGHT }
            c.drawText(amtStr, w - pad - 10f, top + 25f, pAmt)
            val textX = pad + 44f
            val maxNameW = (w - pad - 18f - pAmt.measureText(amtStr) - textX).coerceAtLeast(40f)
            val pMerchant = makePaint(col.textPrimary, 12.5f, tf, bold = true)
            c.drawText(ellipsize(tx.merchant.ifBlank { "(unknown)" }, pMerchant, maxNameW), textX, top + 18f, pMerchant)
            val pMeta = makePaint(col.textSecondary, 10f, tf, bold = false)
            val acct = BankDetector.detectAccountLabel(tx.sourceSender, tx.sourceBody, tx.accountLast4, tx.mode)
            val meta = listOfNotNull(tx.category, acct, timeFmt.format(Date(tx.timestampMillis))).joinToString(" · ")
            c.drawText(ellipsize(meta, pMeta, maxNameW), textX, top + 32f, pMeta)
        }
    }

    private fun drawInsightsWidget(c: Canvas, s: WidgetDataSnapshot, w: Float, h: Float, tf: Typeface) {
        val pad = 16f
        val col = s.colors
        drawRoundedCard(c, w, h, 24f, col.cardBg)
        drawBrandHeader(c, col, tf, pad, pad, w, "Last 7 days", showAdd = true, showMonth = w >= 210f)
        val splitHorizontal = w >= 290f && s.topCategories.isNotEmpty()
        val chartTop = pad + 34f
        val chartBottom = h - pad
        val chartRight = if (splitHorizontal) w * 0.56f else w - pad
        draw7DayBarsCanvas(c, s, pad, chartTop, chartRight, chartBottom, tf)
        if (splitHorizontal) {
            val rightX = chartRight + 14f
            val panelW = (w - pad - rightX).coerceAtLeast(80f)
            c.drawText("Where it went", rightX, chartTop + 10f, makePaint(col.textSecondary, 11f, tf, bold = true))
            val top3 = s.topCategories.take(3)
            val catMax = top3.maxOfOrNull { it.second }?.coerceAtLeast(1L) ?: 1L
            val stepY = ((chartBottom - (chartTop + 18f)) / top3.size.coerceAtLeast(1)).coerceAtLeast(24f)
            top3.forEachIndexed { idx, (catName, amt) ->
                val y = chartTop + 26f + idx * stepY
                val cInt = categoryColorInt(catName)
                val amtStr = maskAmount(formatShortInr(amt), s.hideAmounts)
                val pVal = makePaint(col.textPrimary, 11f, tf, bold = true).apply { textAlign = Paint.Align.RIGHT }
                c.drawText(amtStr, w - pad, y, pVal)
                val pName = makePaint(col.textPrimary, 11f, tf, bold = true)
                c.drawText(ellipsize(catName, pName, (panelW - pVal.measureText(amtStr) - 8f).coerceAtLeast(36f)), rightX, y, pName)
                val barY = y + 5f
                c.drawRoundRect(RectF(rightX, barY, rightX + panelW, barY + 5f), 3f, 3f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col.track })
                val fillW = panelW * (amt.toFloat() / catMax.toFloat()).coerceIn(0.08f, 1f)
                c.drawRoundRect(RectF(rightX, barY, rightX + fillW, barY + 5f), 3f, 3f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cInt })
            }
        }
    }

    private fun draw7DayBarsCanvas(
        c: Canvas,
        s: WidgetDataSnapshot,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        tf: Typeface
    ) {
        val col = s.colors
        val bars = s.dailyTotalsLast7
        val maxVal = bars.maxOfOrNull { it.second }?.coerceAtLeast(1L) ?: 1L
        val slotW = (right - left) / 7f
        val barW = (slotW * 0.56f).coerceIn(10f, 26f)
        val labelH = 14f
        val topLabelH = 14f
        val availBarH = (bottom - top - labelH - topLabelH).coerceAtLeast(24f)

        bars.forEachIndexed { idx, (label, amount) ->
            val cx = left + idx * slotW + slotW / 2f
            val isToday = idx == bars.lastIndex
            val frac = if (amount > 0L) (amount.toFloat() / maxVal.toFloat()).coerceIn(0.08f, 1f) else 0f
            val bh = if (amount > 0L) (availBarH * frac).coerceAtLeast(6f) else 4f
            val barTop = bottom - labelH - bh
            val barBottom = bottom - labelH

            val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                if (isToday && amount > 0L) {
                    shader = LinearGradient(cx, barTop, cx, barBottom, col.accent, adjustAlpha(col.accent, 0.55f), Shader.TileMode.CLAMP)
                } else {
                    color = if (amount <= 0L) col.track else adjustAlpha(col.textSecondary, 0.45f)
                }
            }
            c.drawRoundRect(RectF(cx - barW / 2f, barTop, cx + barW / 2f, barBottom), 6f, 6f, barPaint)
            if (amount == maxVal && amount > 0L) {
                val pPeak = makePaint(col.accent, 9.5f, tf, bold = true).apply { textAlign = Paint.Align.CENTER }
                c.drawText(maskAmount(formatShortInr(amount), s.hideAmounts), cx, barTop - 3f, pPeak)
            }
            val pDay = makePaint(if (isToday) col.accent else col.textSecondary, 9.5f, tf, bold = isToday).apply { textAlign = Paint.Align.CENTER }
            c.drawText(label, cx, bottom - 2f, pDay)
        }
    }

    private fun drawCookieWidget(c: Canvas, s: WidgetDataSnapshot, w: Float, h: Float, tf: Typeface) {
        val col = s.colors
        drawCookieShapeCanvas(c, col, w, h)
        val side = min(w, h)
        val cx = w / 2f
        val cy = h / 2f
        val budget = s.budgetPaise
        val pct = if (budget != null && budget > 0L) (s.spentPaise.toFloat() / budget.toFloat()) * 100f else 0f
        val pLogo = makePaint(col.onAccentContainer, (side * 0.105f).coerceIn(11f, 16f), tf, bold = true).apply { textAlign = Paint.Align.CENTER }
        c.drawText("Trace.", cx, cy - side * 0.13f, pLogo)
        val bigText = if (budget != null && budget > 0L) {
            val left = budget - s.spentPaise
            if (left >= 0L) maskAmount(formatShortInr(left), s.hideAmounts)
            else "-${maskAmount(formatShortInr(-left), s.hideAmounts)}"
        } else {
            maskAmount(formatShortInr(s.spentPaise), s.hideAmounts)
        }
        val pVal = makePaint(if (budget != null && pct >= 100f) col.over else col.onAccentContainer, (side * 0.165f).coerceIn(14f, 24f), tf, bold = true).apply {
            textAlign = Paint.Align.CENTER
        }
        c.drawText(bigText, cx, cy + side * 0.06f, pVal)
        val subText = if (budget != null && budget > 0L) {
            if (budget >= s.spentPaise) "left · ${pct.toInt()}%" else "over budget"
        } else {
            "${s.shortMonth} spent"
        }
        val pSub = makePaint(adjustAlpha(col.onAccentContainer, 0.8f), (side * 0.088f).coerceIn(9.5f, 13f), tf, bold = true).apply { textAlign = Paint.Align.CENTER }
        c.drawText(subText, cx, cy + side * 0.21f, pSub)
    }

    private fun drawCookieShapeCanvas(c: Canvas, col: WidgetColors, w: Float, h: Float) {
        val side = min(w, h)
        val cx = w / 2f
        val cy = h / 2f
        val path = buildSmoothCookiePath(cx, cy, side * 0.495f, lobes = 8)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx - side * 0.35f, cy - side * 0.35f,
                cx + side * 0.35f, cy + side * 0.35f,
                col.accentContainer,
                ColorUtils.blendARGB(col.accentContainer, col.accent, 0.20f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawPath(path, bgPaint)
    }

    private fun drawSparkWidget(c: Canvas, s: WidgetDataSnapshot, w: Float, h: Float, tf: Typeface) {
        val pad = 16f
        val col = s.colors
        drawRoundedCard(c, w, h, 24f, col.cardBg)
        drawBrandHeader(c, col, tf, pad, pad, w, "14d pace", showAdd = true, showMonth = w >= 210f)
        val avg14 = if (s.dailyTotalsLast14.isNotEmpty()) s.dailyTotalsLast14.sum() / s.dailyTotalsLast14.size else 0L
        val yHero = pad + 50f
        c.drawText(
            "${maskAmount(formatShortInr(s.todaySpentPaise), s.hideAmounts)} today",
            pad, yHero, makePaint(col.textPrimary, 19f, tf, bold = true)
        )
        val diffPct = if (avg14 > 0L) (((s.todaySpentPaise - avg14).toFloat() / avg14) * 100f).roundToInt() else 0
        val underAvg = diffPct <= 0
        drawBadgePill(
            c,
            if (avg14 <= 0L) "${s.transactionCount} entries" else if (underAvg) "${-diffPct}% under avg" else "+$diffPct% vs avg",
            w - pad - 102f, yHero - 16f,
            if (underAvg) adjustAlpha(col.positive, 0.2f) else adjustAlpha(col.warn, 0.22f),
            if (underAvg) col.positive else col.warn,
            tf, 10.5f, 102f
        )
        drawSparklineCanvas(c, s.dailyTotalsLast14, avg14, col, pad, yHero + 10f, w - pad, h - pad)
    }

    private fun drawSparklineCanvas(
        c: Canvas,
        daily14: List<Long>,
        avg14: Long,
        col: WidgetColors,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float
    ) {
        if (daily14.size < 2) return
        val maxV = daily14.maxOfOrNull { it }?.coerceAtLeast(1L) ?: 1L
        val spanW = (right - left - 12f).coerceAtLeast(24f)
        val startX = left + 6f
        val plotTop = top + 8f
        val plotBottom = bottom - 6f
        val spanH = (plotBottom - plotTop).coerceAtLeast(16f)

        // Average dashed guideline
        if (avg14 > 0L) {
            val avgY = plotBottom - spanH * (avg14.toFloat() / maxV.toFloat()).coerceIn(0f, 1f)
            c.drawLine(
                startX, avgY, startX + spanW, avgY,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE; strokeWidth = 1.5f; color = col.track
                    pathEffect = DashPathEffect(floatArrayOf(6f, 6f), 0f)
                }
            )
        }

        val pts = daily14.mapIndexed { idx, v ->
            val x = startX + spanW * (idx.toFloat() / (daily14.size - 1).toFloat())
            val y = plotBottom - spanH * (v.toFloat() / maxV.toFloat()).coerceIn(0f, 1f)
            x to y
        }
        val linePath = Path().apply {
            moveTo(pts[0].first, pts[0].second)
            for (i in 0 until pts.lastIndex) {
                val (x0, y0) = pts[i]
                val (x1, y1) = pts[i + 1]
                val cx = (x0 + x1) / 2f
                cubicTo(cx, y0, cx, y1, x1, y1)
            }
        }
        val fillPath = Path(linePath).apply {
            lineTo(pts.last().first, plotBottom)
            lineTo(pts.first().first, plotBottom)
            close()
        }
        c.drawPath(
            fillPath,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                shader = LinearGradient(0f, plotTop, 0f, plotBottom, adjustAlpha(col.accent, 0.34f), adjustAlpha(col.accent, 0.02f), Shader.TileMode.CLAMP)
            }
        )
        c.drawPath(
            linePath,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 3.2f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = col.accent
            }
        )
        val (lx, ly) = pts.last()
        c.drawCircle(lx, ly, 6.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = adjustAlpha(col.accent, 0.28f) })
        c.drawCircle(lx, ly, 3.8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col.accent })
    }

    private fun drawQuickWidget(c: Canvas, s: WidgetDataSnapshot, w: Float, h: Float, tf: Typeface) {
        val pad = 16f
        val col = s.colors
        drawRoundedCard(c, w, h, 24f, col.cardBg)
        drawBrandHeader(c, col, tf, pad, pad, w, "Quick log", showAdd = false, showMonth = true)

        val donutSize = min(w * 0.36f, h - pad * 2f - 28f).coerceIn(64f, 102f)
        val dx = pad
        val dy = pad + 30f + ((h - pad * 2f - 30f - donutSize) / 2f).coerceAtLeast(0f)
        c.save()
        c.translate(dx, dy)
        drawDonutRingCanvas(c, s.topCategories, col, donutSize, donutSize)
        val pC = makePaint(col.textPrimary, 12.5f, tf, bold = true).apply { textAlign = Paint.Align.CENTER }
        c.drawText(maskAmount(formatCompactInr(s.spentPaise), s.hideAmounts), donutSize / 2f, donutSize / 2f + 4f, pC)
        c.restore()

        val rx = dx + donutSize + 12f
        val ry = pad + 32f
        val gridW = (w - pad - rx).coerceAtLeast(80f)
        val gridH = (h - pad - ry).coerceAtLeast(60f)
        val bw = (gridW - 6f) / 2f
        val bh = (gridH - 6f) / 2f
        val tiles = listOf(
            Triple(0, 0, "+ Food" to categoryColorInt("Food")),
            Triple(1, 0, "+ Travel" to categoryColorInt("Travel")),
            Triple(0, 1, "+ Shop" to categoryColorInt("Shopping")),
            Triple(1, 1, "+ Log" to col.onAccentContainer)
        )
        tiles.forEach { (colIdx, rowIdx, spec) ->
            val left = rx + colIdx * (bw + 6f)
            val top = ry + rowIdx * (bh + 6f)
            val bg = if (colIdx == 1 && rowIdx == 1) col.accentContainer else col.cardElevated
            c.drawRoundRect(RectF(left, top, left + bw, top + bh), 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg })
            val pTxt = makePaint(spec.second, 11.5f, tf, bold = true).apply { textAlign = Paint.Align.CENTER }
            c.drawText(spec.first, left + bw / 2f, top + bh / 2f + 4f, pTxt)
        }
    }

    private fun drawDualPillWidget(c: Canvas, s: WidgetDataSnapshot, w: Float, h: Float, tf: Typeface) {
        val col = s.colors
        val r = (h / 2f).coerceAtMost(28f)
        drawRoundedCard(c, w, h, r, col.cardBg)

        val pad = 6f
        val gap = 4f
        val halfW = (w - pad * 2f - gap) / 2f
        val cy = h / 2f

        val pSpent = makePaint(col.textPrimary, 18f, tf, bold = true).apply { textAlign = Paint.Align.CENTER }
        val pSubL = makePaint(col.textSecondary, 10.5f, tf, bold = true).apply { textAlign = Paint.Align.CENTER }
        val leftCx = pad + halfW / 2f
        c.drawText(maskAmount(formatCompactInr(s.spentPaise), s.hideAmounts), leftCx, cy + 2f, pSpent)
        c.drawText("${s.shortMonth} spent", leftCx, cy + 16f, pSubL)

        val rightLeft = pad + halfW + gap
        val budget = s.budgetPaise
        val hasBudget = budget != null && budget > 0L
        val over = hasBudget && s.spentPaise > budget!!
        val rBg = if (over) col.over else col.accentContainer
        val rFg = if (over) col.onAccent else col.onAccentContainer
        val rRect = RectF(rightLeft, pad, w - pad, h - pad)
        c.drawRoundRect(rRect, (h - pad * 2f) / 2f, (h - pad * 2f) / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = rBg })

        val valTxt: String
        val subTxt: String
        if (hasBudget) {
            val left = budget!! - s.spentPaise
            val leftPct = (((budget - s.spentPaise).coerceAtLeast(0L).toFloat() / budget) * 100f).roundToInt()
            valTxt = if (left >= 0L) maskAmount(formatCompactInr(left), s.hideAmounts)
            else "-${maskAmount(formatCompactInr(-left), s.hideAmounts)}"
            subTxt = if (left >= 0L) "$leftPct% left" else "Over budget"
        } else {
            valTxt = maskAmount(formatCompactInr(s.todaySpentPaise), s.hideAmounts)
            subTxt = "Today · + Log"
        }
        val pRight = makePaint(rFg, 18f, tf, bold = true).apply { textAlign = Paint.Align.CENTER }
        val pSubR = makePaint(adjustAlpha(rFg, 0.85f), 10.5f, tf, bold = true).apply { textAlign = Paint.Align.CENTER }
        c.drawText(valTxt, rRect.centerX(), cy + 2f, pRight)
        c.drawText(subTxt, rRect.centerX(), cy + 16f, pSubR)
    }

    private fun drawDonutRingCanvas(
        c: Canvas,
        categories: List<Pair<String, Long>>,
        col: WidgetColors,
        w: Float,
        h: Float
    ) {
        val side = min(w, h)
        val stroke = (side * 0.14f).coerceIn(8f, 16f)
        val pad = stroke / 2f + 4f
        val rect = RectF(pad, pad, w - pad, h - pad)
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = stroke; strokeCap = Paint.Cap.ROUND; color = col.track
        }
        val active = categories.filter { it.second > 0L }
        val total = active.sumOf { it.second }
        if (total <= 0L) {
            c.drawArc(rect, 0f, 360f, false, trackPaint)
            return
        }
        val gapDeg = if (active.size > 1) 12f else 0f
        val availDeg = (360f - gapDeg * active.size).coerceAtLeast(180f)
        var startAngle = -90f
        active.forEach { (catName, amt) ->
            val sweep = (amt.toFloat() / total.toFloat()) * availDeg
            if (sweep > 2f) {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE; strokeWidth = stroke; strokeCap = Paint.Cap.ROUND; color = categoryColorInt(catName)
                }
                c.drawArc(rect, startAngle, sweep, false, p)
            }
            startAngle += sweep + gapDeg
        }
    }

    private fun buildSmoothCookiePath(cx: Float, cy: Float, maxR: Float, lobes: Int): Path {
        val steps = lobes * 2
        val dt = PI / lobes
        val h = dt / 3.0
        val rBase = maxR * 0.88
        val amp = maxR * 0.115
        val pts = Array(steps) { k ->
            val t = k * dt
            val r = rBase + amp * cos(lobes * t)
            val dr = -amp * lobes * sin(lobes * t)
            val x = cx + r * cos(t)
            val y = cy + r * sin(t)
            val dx = dr * cos(t) - r * sin(t)
            val dy = dr * sin(t) + r * cos(t)
            doubleArrayOf(x, y, dx, dy)
        }
        return Path().apply {
            moveTo(pts[0][0].toFloat(), pts[0][1].toFloat())
            for (k in 0 until steps) {
                val p0 = pts[k]
                val p1 = pts[(k + 1) % steps]
                cubicTo(
                    (p0[0] + h * p0[2]).toFloat(), (p0[1] + h * p0[3]).toFloat(),
                    (p1[0] - h * p1[2]).toFloat(), (p1[1] - h * p1[3]).toFloat(),
                    p1[0].toFloat(), p1[1].toFloat()
                )
            }
            close()
        }
    }

    private fun drawRoundedCard(c: Canvas, w: Float, h: Float, radius: Float, bg: Int) {
        c.drawRoundRect(RectF(0f, 0f, w, h), radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg })
    }

    private fun drawBrandHeader(
        c: Canvas, col: WidgetColors, tf: Typeface, left: Float, top: Float, w: Float,
        badgeText: String, showAdd: Boolean, showMonth: Boolean
    ) {
        val baseline = top + 16f
        val pTrace = makePaint(col.textPrimary, 15.5f, tf, bold = true)
        c.drawText("Trace", left, baseline, pTrace)
        val traceW = pTrace.measureText("Trace")
        c.drawText(".", left + traceW, baseline, makePaint(col.accent, 17f, tf, bold = true))

        val addW = if (showAdd) 54f else 0f
        if (showAdd) {
            val addRect = RectF(w - left - addW, top - 1f, w - left, top + 23f)
            c.drawRoundRect(addRect, 99f, 99f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col.accentContainer })
            val pAdd = makePaint(col.onAccentContainer, 11f, tf, bold = true).apply { textAlign = Paint.Align.CENTER }
            c.drawText("+ Add", addRect.centerX(), addRect.centerY() + 4f, pAdd)
        }
        if (showMonth) {
            val avail = w - left - (left + traceW + 14f) - (if (showAdd) addW + 8f else 0f)
            if (avail >= 52f) {
                val pillPaint = makePaint(col.textSecondary, 10.5f, tf, bold = true)
                val pillW = (pillPaint.measureText(badgeText) + 16f).coerceAtMost(avail)
                val pillX = w - left - (if (showAdd) addW + 6f else 0f) - pillW
                val rect = RectF(pillX, top, pillX + pillW, top + 22f)
                c.drawRoundRect(rect, 99f, 99f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col.cardElevated })
                val pTxt = makePaint(col.textSecondary, 10.5f, tf, bold = true).apply { textAlign = Paint.Align.CENTER }
                c.drawText(ellipsize(badgeText, pTxt, pillW - 10f), rect.centerX(), rect.centerY() + 3.8f, pTxt)
            }
        }
    }

    private fun drawBadgePill(
        c: Canvas, text: String, x: Float, yTop: Float, bgColor: Int, fgColor: Int,
        tf: Typeface, fontSize: Float, maxW: Float
    ) {
        val p = makePaint(fgColor, fontSize, tf, bold = true)
        val clipped = ellipsize(text, p, (maxW - 16f).coerceAtLeast(32f))
        val pw = (p.measureText(clipped) + 16f).coerceAtMost(maxW)
        val rect = RectF(x, yTop, x + pw, yTop + 20f)
        c.drawRoundRect(rect, 99f, 99f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor })
        c.drawText(clipped, x + 8f, rect.centerY() + fontSize * 0.34f, p)
    }

    private fun drawWavyOrFlatBar(
        c: Canvas, x: Float, y: Float, width: Float, height: Float,
        progress: Float, activeColor: Int, trackColor: Int, wavy: Boolean
    ) {
        val p = progress.coerceIn(0f, 1f)
        val cy = y + height / 2f
        val stroke = height.coerceAtLeast(4f)
        val fillEnd = x + width * p
        val trackStart = if (p > 0.02f) (fillEnd + 5f).coerceAtMost(x + width) else x

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = (stroke * 0.72f).coerceAtLeast(3f)
            strokeCap = Paint.Cap.ROUND; color = trackColor
        }
        if (trackStart < x + width - 1f) c.drawLine(trackStart, cy, x + width, cy, trackPaint)
        if (p <= 0.01f) return

        val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = stroke * 0.78f
            strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = activeColor
        }
        if (!wavy || fillEnd - x < 16f) {
            c.drawLine(x, cy, fillEnd, cy, activePaint)
        } else {
            val wavePath = Path()
            val amp = (height * 0.32f).coerceIn(1.6f, 2.8f)
            var curX = x
            wavePath.moveTo(curX, cy)
            while (curX <= fillEnd) {
                wavePath.lineTo(curX, cy + amp * sin((curX - x) * 0.36f))
                curX += 2f
            }
            c.drawPath(wavePath, activePaint)
        }
    }

    private fun makePaint(color: Int, size: Float, tf: Typeface, bold: Boolean): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = if (bold) Typeface.create(tf, Typeface.BOLD) else tf
        }

    private fun ellipsize(text: String, paint: Paint, maxW: Float): String {
        if (paint.measureText(text) <= maxW) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxW) end--
        return text.substring(0, end) + "…"
    }

    private fun formatShortInr(paise: Long): String {
        val full = Money.formatPaise(paise)
        return if (full.endsWith(".00")) full.dropLast(3) else full
    }

    private fun formatCompactInr(paise: Long): String {
        val neg = paise < 0
        val rupees = kotlin.math.abs(paise) / 100.0
        val s = when {
            rupees >= 100_000 -> String.format(Locale.ENGLISH, "%.1fL", rupees / 100_000.0)
            rupees >= 1_000 -> String.format(Locale.ENGLISH, "%.1fk", rupees / 1_000.0)
            else -> rupees.roundToInt().toString()
        }
        return (if (neg) "-" else "") + "₹" + s
    }

    private fun maskAmount(raw: String, hide: Boolean): String = if (!hide) raw else "₹••••"

    private fun adjustAlpha(color: Int, factor: Float): Int {
        val alpha = (Color.alpha(color) * factor).toInt().coerceIn(0, 255)
        return (color and 0x00FFFFFF) or (alpha shl 24)
    }

    private fun categoryColorInt(category: String): Int = when (category) {
        "Food" -> 0xFFE97451.toInt()
        "Travel" -> 0xFF3B82F6.toInt()
        "Shopping" -> 0xFFA855F7.toInt()
        "Recharge & Bills" -> 0xFF06B6D4.toInt()
        "Groceries" -> 0xFF22C55E.toInt()
        "Entertainment" -> 0xFFEC4899.toInt()
        "Health" -> 0xFFEF4444.toInt()
        "Education" -> 0xFF6366F1.toInt()
        "Transfers", "Transfer" -> 0xFF64748B.toInt()
        "Other" -> 0xFF78716C.toInt()
        else -> 0xFF10B981.toInt()
    }

    private data class RowViewIds(
        val container: Int, val bg: Int, val badgeBg: Int,
        val initial: Int, val title: Int, val sub: Int, val amt: Int
    )

    private data class CatViewIds(
        val container: Int, val name: Int, val amt: Int, val bar: Int
    )

    private data class QuickBtnSpec(
        val container: Int, val bg: Int, val txt: Int, val category: String?, val tintColor: Int
    )
}

abstract class BaseTraceWidgetProvider(
    private val kind: TraceWidgetKind
) : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        renderWidgets(context, appWidgetManager, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle
    ) {
        renderWidgets(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    private fun renderWidgets(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val snap = TraceWidgetRenderer.loadSnapshot(context)
                val openAppPending = createOpenPending(context, kind)
                val addPending = createQuickAddPending(context, kind.ordinal * 20 + 2, null)
                val quickFactory: (String?) -> PendingIntent = { cat ->
                    val code = kind.ordinal * 20 + 3 + (cat?.hashCode()?.and(0xFFF) ?: 99)
                    createQuickAddPending(context, code, cat)
                }

                for (id in appWidgetIds) {
                    val opts = appWidgetManager.getAppWidgetOptions(id)
                    val (wDp, hDp) = resolveWidgetSizeDp(kind, opts, context)
                    val views = TraceWidgetRenderer.buildRemoteViews(
                        context = context,
                        kind = kind,
                        snap = snap,
                        widthDp = wDp,
                        heightDp = hDp,
                        openAppPending = openAppPending,
                        addPending = addPending,
                        quickPendingFactory = quickFactory
                    )
                    appWidgetManager.updateAppWidget(id, views)
                }
            } catch (_: Exception) {
                // Widget updates must never crash the launcher.
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun resolveWidgetSizeDp(kind: TraceWidgetKind, opts: Bundle?, context: Context): Pair<Float, Float> {
        val isPortrait = context.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
        val minW = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
        val maxW = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0) ?: 0
        val minH = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) ?: 0
        val maxH = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) ?: 0
        val (defaultW, defaultH) = defaultWidgetDimsDp(kind)
        val w = if (isPortrait) (if (minW > 0) minW.toFloat() else defaultW) else (if (maxW > 0) maxW.toFloat() else defaultW)
        val h = if (isPortrait) (if (maxH > 0) maxH.toFloat() else defaultH) else (if (minH > 0) minH.toFloat() else defaultH)
        return w to h
    }

    companion object {
        internal fun defaultWidgetDimsDp(kind: TraceWidgetKind): Pair<Float, Float> = when (kind) {
            TraceWidgetKind.PULSE -> 290f to 145f
            TraceWidgetKind.LEDGER -> 300f to 220f
            TraceWidgetKind.INSIGHTS -> 320f to 165f
            TraceWidgetKind.COOKIE -> 140f to 140f
            TraceWidgetKind.SPARK -> 300f to 165f
            TraceWidgetKind.QUICK -> 300f to 165f
            TraceWidgetKind.DUAL_PILL -> 210f to 68f
        }

        internal fun createOpenPending(context: Context, kind: TraceWidgetKind): PendingIntent =
            PendingIntent.getActivity(
                context,
                kind.ordinal * 20 + 1,
                Intent(context, MainActivity::class.java).apply {
                    kind.defaultRoute?.let { putExtra(MainActivity.EXTRA_OPEN_ROUTE, it) }
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

        internal fun createQuickAddPending(context: Context, requestCode: Int, category: String?): PendingIntent =
            PendingIntent.getActivity(
                context,
                requestCode,
                Intent(context, MainActivity::class.java).apply {
                    putExtra(MainActivity.EXTRA_OPEN_ROUTE, MainActivity.ROUTE_ADD_EXPENSE)
                    if (!category.isNullOrBlank()) {
                        putExtra(MainActivity.EXTRA_PRESELECT_CATEGORY, category)
                    }
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
    }
}

class TraceWidgetProvider : BaseTraceWidgetProvider(TraceWidgetKind.PULSE) {
    companion object {
        private val providerMappings: List<Pair<TraceWidgetKind, Class<out AppWidgetProvider>>> = listOf(
            TraceWidgetKind.PULSE to TraceWidgetProvider::class.java,
            TraceWidgetKind.LEDGER to TraceActivityWidgetProvider::class.java,
            TraceWidgetKind.INSIGHTS to TraceInsightsWidgetProvider::class.java,
            TraceWidgetKind.COOKIE to TraceCookieWidgetProvider::class.java,
            TraceWidgetKind.SPARK to TraceSparkWidgetProvider::class.java,
            TraceWidgetKind.QUICK to TraceQuickWidgetProvider::class.java,
            TraceWidgetKind.DUAL_PILL to TraceDualPillWidgetProvider::class.java
        )

        fun refreshAll(context: Context) {
            runCatching {
                val appContext = context.applicationContext
                val manager = AppWidgetManager.getInstance(appContext)
                for ((_, cls) in providerMappings) {
                    val component = ComponentName(appContext, cls)
                    val ids = manager.getAppWidgetIds(component)
                    if (ids.isNotEmpty()) {
                        appContext.sendBroadcast(
                            Intent(appContext, cls).apply {
                                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                            }
                        )
                    }
                }
                if (Build.VERSION.SDK_INT >= 35) {
                    CoroutineScope(Dispatchers.IO).launch {
                        runCatching {
                            val sampleSnap = TraceWidgetRenderer.loadSamplePreviewSnapshot(appContext)
                            for ((kind, cls) in providerMappings) {
                                val (wDp, hDp) = defaultWidgetDimsDp(kind)
                                val previewRv = TraceWidgetRenderer.buildRemoteViews(
                                    context = appContext,
                                    kind = kind,
                                    snap = sampleSnap,
                                    widthDp = wDp,
                                    heightDp = hDp,
                                    openAppPending = null,
                                    addPending = null
                                )
                                manager.setWidgetPreview(
                                    ComponentName(appContext, cls),
                                    AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN,
                                    previewRv
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

class TraceActivityWidgetProvider : BaseTraceWidgetProvider(TraceWidgetKind.LEDGER)

class TraceInsightsWidgetProvider : BaseTraceWidgetProvider(TraceWidgetKind.INSIGHTS)

class TraceCookieWidgetProvider : BaseTraceWidgetProvider(TraceWidgetKind.COOKIE)

class TraceSparkWidgetProvider : BaseTraceWidgetProvider(TraceWidgetKind.SPARK)

class TraceQuickWidgetProvider : BaseTraceWidgetProvider(TraceWidgetKind.QUICK)

class TraceDualPillWidgetProvider : BaseTraceWidgetProvider(TraceWidgetKind.DUAL_PILL)
