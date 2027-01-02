package com.jason.trace.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.widget.RemoteViews
import androidx.core.content.res.ResourcesCompat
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
        layoutResId = R.layout.widget_canvas_card,
        hasAddButton = true,
        defaultRoute = null
    ),
    LEDGER(
        id = "ledger",
        title = "Live Ledger",
        sizeHint = "3×2 to 5×4",
        layoutResId = R.layout.widget_canvas_card,
        hasAddButton = true,
        defaultRoute = null
    ),
    INSIGHTS(
        id = "insights",
        title = "7-Day Charts",
        sizeHint = "4×2 to 5×4",
        layoutResId = R.layout.widget_canvas_card,
        hasAddButton = true,
        defaultRoute = MainActivity.ROUTE_SUMMARY
    ),
    COOKIE(
        id = "cookie",
        title = "Cookie Stamp",
        sizeHint = "2×2 to 3×3",
        layoutResId = R.layout.widget_canvas_minimal,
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
    val dailyTotalsLast7: List<Pair<String, Long>>,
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
        val sampleAmounts = listOf(42000L, 18000L, 95000L, 31000L, 64000L, 28000L, 64000L)
        val daily7 = (0..6).map { offset ->
            val c = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset - 6) }
            dayFmt.format(c.time).take(2) to sampleAmounts[offset]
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
            dailyTotalsLast7 = daily7,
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

        // Last 7 days ending today
        val sevenDaysAgo = (now.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -6)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val weekTxns = if (sevenDaysAgo.timeInMillis < monthStart.timeInMillis) {
            dao.getVisibleTransactionsSince(sevenDaysAgo.timeInMillis)
        } else {
            monthTxns
        }
        val dayFmt = SimpleDateFormat("EEE", Locale.ENGLISH)
        val dayKeyFmt = SimpleDateFormat("yyyyMMdd", Locale.US)
        val byDayKey = LinkedHashMap<String, Long>()
        for (tx in weekTxns) {
            val k = dayKeyFmt.format(Date(tx.timestampMillis))
            when (Direction.fromName(tx.direction)) {
                Direction.DEBIT -> byDayKey[k] = (byDayKey[k] ?: 0L) + tx.amountPaise
                Direction.REFUND -> byDayKey[k] = ((byDayKey[k] ?: 0L) - tx.amountPaise).coerceAtLeast(0L)
                else -> Unit
            }
        }
        val daily7 = (0..6).map { offset ->
            val c = (sevenDaysAgo.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
            val label = dayFmt.format(c.time).take(2)
            val total = byDayKey[dayKeyFmt.format(c.time)] ?: 0L
            label to total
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
            dailyTotalsLast7 = daily7,
            topCategories = catTotals.entries
                .filter { it.value > 0L }
                .sortedByDescending { it.value }
                .take(3)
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

    fun renderBitmap(
        context: Context,
        kind: TraceWidgetKind,
        snap: WidgetDataSnapshot,
        widthDp: Float,
        heightDp: Float
    ): Bitmap {
        val safeW = widthDp.coerceIn(90f, 520f)
        val safeH = heightDp.coerceIn(48f, 480f)
        val targetScale = 1.9f
        var pxW = (safeW * targetScale).toInt().coerceAtLeast(180)
        var pxH = (safeH * targetScale).toInt().coerceAtLeast(96)
        val maxPixels = 160_000.0
        val total = pxW.toDouble() * pxH.toDouble()
        if (total > maxPixels) {
            val down = sqrt(maxPixels / total)
            pxW = (pxW * down).toInt().coerceAtLeast(140)
            pxH = (pxH * down).toInt().coerceAtLeast(72)
        }

        val bmp = Bitmap.createBitmap(pxW, pxH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val scale = pxW / safeW
        canvas.scale(scale, scale)

        val baseTypeface = runCatching {
            ResourcesCompat.getFont(context, R.font.plus_jakarta_sans)
        }.getOrNull() ?: Typeface.SANS_SERIF

        when (kind) {
            TraceWidgetKind.PULSE -> drawPulseWidget(canvas, snap, safeW, safeH, baseTypeface)
            TraceWidgetKind.LEDGER -> drawLedgerWidget(canvas, snap, safeW, safeH, baseTypeface)
            TraceWidgetKind.INSIGHTS -> drawInsightsWidget(canvas, snap, safeW, safeH, baseTypeface)
            TraceWidgetKind.COOKIE -> drawCookieWidget(canvas, snap, safeW, safeH, baseTypeface)
        }
        return bmp
    }

    private fun drawPulseWidget(
        c: Canvas,
        s: WidgetDataSnapshot,
        w: Float,
        h: Float,
        tf: Typeface
    ) {
        val pad = if (h < 105f) 12f else 16f
        val col = s.colors
        drawRoundedCard(c, w, h, 24f, col.cardBg)

        // Header: Trace. wordmark + month pill + quick + Add pill
        drawBrandHeader(c, col, tf, pad, pad, w, s.monthLabel, showAdd = true, showMonth = w >= 210f)

        val budget = s.budgetPaise
        val pct = if (budget != null && budget > 0L) (s.spentPaise.toFloat() / budget.toFloat()) * 100f else 0f
        val statusColor = when {
            budget == null || budget <= 0L -> col.accent
            pct >= 100f -> col.over
            pct >= 80f -> col.warn
            else -> col.accent
        }

        val spentStr = maskAmount(Money.formatPaise(s.spentPaise), s.hideAmounts)
        if (h < 130f) {
            // Compact resizable strip layout (2x1 / 3x1 / 4x1)
            val heroSize = if (w < 190f) 19f else 24f
            val pHero = makePaint(col.textPrimary, heroSize, tf, bold = true)
            val heroY = h - pad - if (budget != null) 20f else 6f
            c.drawText(spentStr, pad, heroY, pHero)

            if (budget != null && budget > 0L) {
                val left = budget - s.spentPaise
                val sub = if (left >= 0L) "${maskAmount(formatShortInr(left), s.hideAmounts)} left"
                else "${maskAmount(formatShortInr(-left), s.hideAmounts)} over"
                val pctStr = "${pct.toInt().coerceAtLeast(0)}%"
                val pSub = makePaint(col.textSecondary, 11f, tf, bold = true)
                c.drawText("$sub · $pctStr", pad, heroY + 13f, pSub)

                val barY = h - pad + 2f
                drawWavyOrFlatBar(
                    c, pad, barY - 3f, w - pad * 2f, 5f,
                    (pct / 100f).coerceIn(0f, 1f), statusColor, col.track,
                    wavy = pct >= 80f
                )
            } else {
                val pSub = makePaint(col.textSecondary, 11f, tf, bold = true)
                c.drawText("${s.transactionCount} entries this month", pad, h - pad + 2f, pSub)
            }
        } else {
            // Medium / Large Pixel Expressive Cockpit (speedometer arc + wavy bar + safe/day)
            val bodyTop = pad + 30f
            val bodyBottom = h - pad - 14f
            val gaugeR = min((w - pad * 2f) * 0.24f, (bodyBottom - bodyTop) * 0.65f).coerceIn(32f, 64f)
            val cx = pad + gaugeR + 6f
            val cy = bodyTop + gaugeR + 14f

            val arcRect = RectF(cx - gaugeR, cy - gaugeR, cx + gaugeR, cy + gaugeR)
            val bgArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 10f
                strokeCap = Paint.Cap.ROUND
                color = col.track
            }
            c.drawArc(arcRect, 180f, 180f, false, bgArcPaint)

            val sweep = if (budget != null && budget > 0L) (pct.coerceIn(0f, 100f) / 100f) * 180f else 110f
            val fgArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 10f
                strokeCap = Paint.Cap.ROUND
                color = statusColor
            }
            if (sweep > 1f) c.drawArc(arcRect, 180f, sweep, false, fgArcPaint)

            val pGaugeVal = makePaint(col.textPrimary, if (gaugeR < 42f) 13f else 16f, tf, bold = true).apply {
                textAlign = Paint.Align.CENTER
            }
            val gaugeCenterText = if (budget != null && budget > 0L) "${pct.toInt()}%" else "${s.transactionCount}"
            val gaugeSubText = if (budget != null && budget > 0L) "used" else "entries"
            c.drawText(gaugeCenterText, cx, cy - 4f, pGaugeVal)
            val pGaugeSub = makePaint(col.textSecondary, 10f, tf, bold = true).apply {
                textAlign = Paint.Align.CENTER
            }
            c.drawText(gaugeSubText, cx, cy + 9f, pGaugeSub)

            // Right column metrics
            val rightX = cx + gaugeR + 18f
            val heroSize = if (w - rightX > 155f) 24f else 19f
            val pLabel = makePaint(col.textSecondary, 11f, tf, bold = true)
            c.drawText("Spent this month", rightX, bodyTop + 14f, pLabel)
            val pHero = makePaint(col.textPrimary, heroSize, tf, bold = true)
            c.drawText(spentStr, rightX, bodyTop + 18f + heroSize, pHero)

            if (budget != null && budget > 0L) {
                val left = budget - s.spentPaise
                val daysLeft = (s.daysInMonth - s.dayOfMonth + 1).coerceAtLeast(1)
                val safePerDay = (left / daysLeft).coerceAtLeast(0L)
                val pillText = if (left >= 0L) {
                    "${maskAmount(formatShortInr(safePerDay), s.hideAmounts)}/day safe · ${daysLeft}d"
                } else {
                    "${maskAmount(formatShortInr(-left), s.hideAmounts)} over budget"
                }
                val pillY = bodyTop + 28f + heroSize
                drawBadgePill(
                    c, pillText, rightX, pillY,
                    if (left >= 0L) col.accentContainer else adjustAlpha(col.over, 0.22f),
                    if (left >= 0L) col.onAccentContainer else col.over,
                    tf, 10.5f, (w - pad - rightX).coerceAtLeast(60f)
                )
            } else {
                val avg = s.spentPaise / s.dayOfMonth.coerceAtLeast(1)
                val pAvg = makePaint(col.textSecondary, 11.5f, tf, bold = true)
                c.drawText("${maskAmount(formatShortInr(avg), s.hideAmounts)}/day avg", rightX, bodyTop + 42f + heroSize, pAvg)
            }

            // Bottom wavy M3 progress track
            val progressFrac = if (budget != null && budget > 0L) (pct / 100f).coerceIn(0f, 1f) else 0.35f
            drawWavyOrFlatBar(
                c, pad, h - pad - 4f, w - pad * 2f, 8f,
                progressFrac, statusColor, col.track, wavy = true
            )
        }
    }

    private fun drawLedgerWidget(
        c: Canvas,
        s: WidgetDataSnapshot,
        w: Float,
        h: Float,
        tf: Typeface
    ) {
        val pad = 16f
        val col = s.colors
        drawRoundedCard(c, w, h, 24f, col.cardBg)
        drawBrandHeader(c, col, tf, pad, pad, w, s.monthLabel, showAdd = true, showMonth = w >= 220f)

        // Hero strip
        val heroY = pad + 52f
        val pHero = makePaint(col.textPrimary, 23f, tf, bold = true)
        c.drawText(maskAmount(Money.formatPaise(s.spentPaise), s.hideAmounts), pad, heroY, pHero)
        if (s.receivedPaise > 0L && w >= 210f) {
            val badgeText = "+${maskAmount(formatShortInr(s.receivedPaise), s.hideAmounts)} in"
            val heroW = pHero.measureText(maskAmount(Money.formatPaise(s.spentPaise), s.hideAmounts))
            drawBadgePill(
                c, badgeText, pad + heroW + 10f, heroY - 17f,
                adjustAlpha(col.positive, 0.18f), col.positive, tf, 10.5f,
                (w - pad * 2f - heroW - 14f).coerceAtLeast(48f)
            )
        }

        // Dynamic rows fitting height
        val listTop = heroY + 12f
        val rowHeight = 42f
        val gap = 5f
        val availableH = (h - pad - listTop).coerceAtLeast(0f)
        val maxRows = ((availableH + gap) / (rowHeight + gap)).toInt().coerceIn(0, 5)
        val rows = s.recentTransactions.take(maxRows)

        if (rows.isEmpty()) {
            val box = RectF(pad, listTop, w - pad, (h - pad).coerceAtLeast(listTop + 36f))
            val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col.cardElevated }
            c.drawRoundRect(box, 16f, 16f, bp)
            val pEmpty = makePaint(col.textSecondary, 12.5f, tf, bold = true).apply { textAlign = Paint.Align.CENTER }
            c.drawText("No entries yet — tap + Add to log", w / 2f, box.centerY() + 4f, pEmpty)
            return
        }

        val rBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col.cardElevated }
        val timeFmt = SimpleDateFormat("d MMM", Locale.ENGLISH)
        rows.forEachIndexed { idx, tx ->
            val top = listTop + idx * (rowHeight + gap)
            val rect = RectF(pad, top, w - pad, top + rowHeight)
            c.drawRoundRect(rect, 14f, 14f, rBgPaint)

            val catInt = categoryColorInt(tx.category)
            val avBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = adjustAlpha(catInt, 0.18f) }
            val avRect = RectF(pad + 8f, top + 7f, pad + 36f, top + 35f)
            c.drawRoundRect(avRect, 10f, 10f, avBg)
            val initial = tx.merchant.trim().firstOrNull()?.uppercase() ?: "?"
            val pInit = makePaint(catInt, 12.5f, tf, bold = true).apply { textAlign = Paint.Align.CENTER }
            c.drawText(initial, avRect.centerX(), avRect.centerY() + 4.5f, pInit)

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
            val amtWidth = pAmt.measureText(amtStr)
            c.drawText(amtStr, w - pad - 10f, top + 25f, pAmt)

            val textX = pad + 44f
            val maxNameW = (w - pad - 18f - amtWidth - textX).coerceAtLeast(40f)
            val pMerchant = makePaint(col.textPrimary, 12.5f, tf, bold = true)
            c.drawText(ellipsize(tx.merchant.ifBlank { "(unknown)" }, pMerchant, maxNameW), textX, top + 18f, pMerchant)

            val pMeta = makePaint(col.textSecondary, 10f, tf, bold = false)
            val acctBadge = BankDetector.detectAccountLabel(
                tx.sourceSender, tx.sourceBody, tx.accountLast4, tx.mode
            )
            val meta = listOfNotNull(
                tx.category,
                acctBadge,
                timeFmt.format(Date(tx.timestampMillis))
            ).joinToString(" · ")
            c.drawText(ellipsize(meta, pMeta, maxNameW), textX, top + 32f, pMeta)
        }
    }

    private fun drawInsightsWidget(
        c: Canvas,
        s: WidgetDataSnapshot,
        w: Float,
        h: Float,
        tf: Typeface
    ) {
        val pad = 16f
        val col = s.colors
        drawRoundedCard(c, w, h, 24f, col.cardBg)
        drawBrandHeader(c, col, tf, pad, pad, w, "Last 7 days", showAdd = true, showMonth = w >= 210f)

        val splitHorizontal = w >= 310f && s.topCategories.isNotEmpty()
        val chartTop = pad + 34f
        val chartBottom = h - pad
        val chartRight = if (splitHorizontal) w * 0.56f else w - pad
        val chartLeft = pad

        // Draw 7-day bar chart
        val bars = s.dailyTotalsLast7
        val maxVal = bars.maxOfOrNull { it.second }?.coerceAtLeast(1L) ?: 1L
        val slotW = (chartRight - chartLeft) / 7f
        val barW = (slotW * 0.54f).coerceIn(10f, 26f)
        val labelH = 14f
        val topLabelH = 14f
        val availBarH = (chartBottom - chartTop - labelH - topLabelH).coerceAtLeast(24f)

        bars.forEachIndexed { idx, (label, amount) ->
            val cx = chartLeft + idx * slotW + slotW / 2f
            val isToday = idx == bars.lastIndex
            val frac = if (amount > 0L) (amount.toFloat() / maxVal.toFloat()).coerceIn(0.08f, 1f) else 0f
            val bh = if (amount > 0L) (availBarH * frac).coerceAtLeast(6f) else 4f
            val barTop = chartBottom - labelH - bh
            val barBottom = chartBottom - labelH

            val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = when {
                    amount <= 0L -> col.track
                    isToday -> col.accent
                    else -> adjustAlpha(col.textSecondary, 0.45f)
                }
            }
            c.drawRoundRect(
                RectF(cx - barW / 2f, barTop, cx + barW / 2f, barBottom),
                6f, 6f, barPaint
            )

            if (amount == maxVal && amount > 0L) {
                val pPeak = makePaint(col.accent, 9.5f, tf, bold = true).apply { textAlign = Paint.Align.CENTER }
                c.drawText(maskAmount(formatShortInr(amount), s.hideAmounts), cx, barTop - 3f, pPeak)
            }

            val pDay = makePaint(
                if (isToday) col.accent else col.textSecondary,
                9.5f, tf, bold = isToday
            ).apply { textAlign = Paint.Align.CENTER }
            c.drawText(label, cx, chartBottom - 2f, pDay)
        }

        // Right panel: top categories breakdown when wide enough
        if (splitHorizontal) {
            val rightX = chartRight + 14f
            val panelW = (w - pad - rightX).coerceAtLeast(80f)
            val pHead = makePaint(col.textSecondary, 11f, tf, bold = true)
            c.drawText("Where it went", rightX, chartTop + 10f, pHead)

            val catMax = s.topCategories.maxOfOrNull { it.second }?.coerceAtLeast(1L) ?: 1L
            val stepY = ((chartBottom - (chartTop + 18f)) / s.topCategories.size.coerceAtLeast(1)).coerceAtLeast(24f)
            s.topCategories.forEachIndexed { idx, (catName, amt) ->
                val y = chartTop + 26f + idx * stepY
                val cInt = categoryColorInt(catName)
                val amtStr = maskAmount(formatShortInr(amt), s.hideAmounts)
                val pVal = makePaint(col.textPrimary, 11f, tf, bold = true).apply { textAlign = Paint.Align.RIGHT }
                c.drawText(amtStr, w - pad, y, pVal)

                val nameW = (panelW - pVal.measureText(amtStr) - 8f).coerceAtLeast(36f)
                val pName = makePaint(col.textPrimary, 11f, tf, bold = true)
                c.drawText(ellipsize(catName, pName, nameW), rightX, y, pName)

                val barY = y + 5f
                val bgP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col.track }
                c.drawRoundRect(RectF(rightX, barY, rightX + panelW, barY + 5f), 3f, 3f, bgP)
                val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cInt }
                val fillW = (panelW * (amt.toFloat() / catMax.toFloat()).coerceIn(0.08f, 1f))
                c.drawRoundRect(RectF(rightX, barY, rightX + fillW, barY + 5f), 3f, 3f, fillP)
            }
        }
    }

    private fun drawCookieWidget(
        c: Canvas,
        s: WidgetDataSnapshot,
        w: Float,
        h: Float,
        tf: Typeface
    ) {
        val col = s.colors
        val side = min(w, h)
        val cx = w / 2f
        val cy = h / 2f
        val path = buildSmoothCookiePath(cx, cy, side * 0.46f, lobes = 8)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx - side * 0.35f, cy - side * 0.35f,
                cx + side * 0.35f, cy + side * 0.35f,
                col.accentContainer,
                androidx.core.graphics.ColorUtils.blendARGB(col.accentContainer, col.accent, 0.16f),
                Shader.TileMode.CLAMP
            )
            color = col.accentContainer
        }
        c.drawPath(path, bgPaint)

        // Subtle inner ring accent when budget warning or over
        val budget = s.budgetPaise
        val pct = if (budget != null && budget > 0L) (s.spentPaise.toFloat() / budget.toFloat()) * 100f else 0f

        val pLogo = makePaint(col.onAccentContainer, (side * 0.105f).coerceIn(11f, 16f), tf, bold = true).apply {
            textAlign = Paint.Align.CENTER
        }
        c.drawText("Trace.", cx, cy - side * 0.13f, pLogo)

        val bigText = if (budget != null && budget > 0L) {
            val left = budget - s.spentPaise
            if (left >= 0L) maskAmount(formatShortInr(left), s.hideAmounts)
            else "-${maskAmount(formatShortInr(-left), s.hideAmounts)}"
        } else {
            maskAmount(formatShortInr(s.spentPaise), s.hideAmounts)
        }
        val pVal = makePaint(
            if (budget != null && pct >= 100f) col.over else col.onAccentContainer,
            (side * 0.165f).coerceIn(14f, 24f), tf, bold = true
        ).apply { textAlign = Paint.Align.CENTER }
        c.drawText(bigText, cx, cy + side * 0.06f, pVal)

        val subText = if (budget != null && budget > 0L) {
            if (budget >= s.spentPaise) "left · ${pct.toInt()}%" else "over budget"
        } else {
            "${s.shortMonth} spent"
        }
        val pSub = makePaint(adjustAlpha(col.onAccentContainer, 0.8f), (side * 0.088f).coerceIn(9.5f, 13f), tf, bold = true).apply {
            textAlign = Paint.Align.CENTER
        }
        c.drawText(subText, cx, cy + side * 0.21f, pSub)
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
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg }
        c.drawRoundRect(RectF(0f, 0f, w, h), radius, radius, p)
    }

    private fun drawBrandHeader(
        c: Canvas,
        col: WidgetColors,
        tf: Typeface,
        left: Float,
        top: Float,
        w: Float,
        badgeText: String,
        showAdd: Boolean,
        showMonth: Boolean
    ) {
        val baseline = top + 16f
        val pTrace = makePaint(col.textPrimary, 15.5f, tf, bold = true)
        c.drawText("Trace", left, baseline, pTrace)
        val traceW = pTrace.measureText("Trace")
        val pDot = makePaint(col.accent, 17f, tf, bold = true)
        c.drawText(".", left + traceW, baseline, pDot)

        val addW = if (showAdd) 54f else 0f
        if (showAdd) {
            val addRect = RectF(w - left - addW, top - 1f, w - left, top + 23f)
            val addBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col.accentContainer }
            c.drawRoundRect(addRect, 99f, 99f, addBg)
            val pAdd = makePaint(col.onAccentContainer, 11f, tf, bold = true).apply {
                textAlign = Paint.Align.CENTER
            }
            c.drawText("+ Add", addRect.centerX(), addRect.centerY() + 4f, pAdd)
        }

        if (showMonth) {
            val avail = w - left - (left + traceW + 14f) - (if (showAdd) addW + 8f else 0f)
            if (avail >= 52f) {
                val pillPaint = makePaint(col.textSecondary, 10.5f, tf, bold = true)
                val pillW = (pillPaint.measureText(badgeText) + 16f).coerceAtMost(avail)
                val pillX = w - left - (if (showAdd) addW + 6f else 0f) - pillW
                val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col.cardElevated }
                val rect = RectF(pillX, top, pillX + pillW, top + 22f)
                c.drawRoundRect(rect, 99f, 99f, pillBg)
                val pTxt = makePaint(col.textSecondary, 10.5f, tf, bold = true).apply {
                    textAlign = Paint.Align.CENTER
                }
                c.drawText(ellipsize(badgeText, pTxt, pillW - 10f), rect.centerX(), rect.centerY() + 3.8f, pTxt)
            }
        }
    }

    private fun drawBadgePill(
        c: Canvas,
        text: String,
        x: Float,
        yTop: Float,
        bgColor: Int,
        fgColor: Int,
        tf: Typeface,
        fontSize: Float,
        maxW: Float
    ) {
        val p = makePaint(fgColor, fontSize, tf, bold = true)
        val clipped = ellipsize(text, p, (maxW - 16f).coerceAtLeast(32f))
        val pw = (p.measureText(clipped) + 16f).coerceAtMost(maxW)
        val rect = RectF(x, yTop, x + pw, yTop + 20f)
        c.drawRoundRect(rect, 99f, 99f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor })
        c.drawText(clipped, x + 8f, rect.centerY() + fontSize * 0.34f, p)
    }

    private fun drawWavyOrFlatBar(
        c: Canvas,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        progress: Float,
        activeColor: Int,
        trackColor: Int,
        wavy: Boolean
    ) {
        val p = progress.coerceIn(0f, 1f)
        val cy = y + height / 2f
        val stroke = height.coerceAtLeast(4f)
        val fillEnd = x + width * p
        val trackStart = if (p > 0.02f) (fillEnd + 5f).coerceAtMost(x + width) else x

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (stroke * 0.72f).coerceAtLeast(3f)
            strokeCap = Paint.Cap.ROUND
            color = trackColor
        }
        if (trackStart < x + width - 1f) {
            c.drawLine(trackStart, cy, x + width, cy, trackPaint)
        }
        if (p <= 0.01f) return

        val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke * 0.78f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = activeColor
        }
        if (!wavy || fillEnd - x < 16f) {
            c.drawLine(x, cy, fillEnd, cy, activePaint)
        } else {
            val wavePath = Path()
            val amp = (height * 0.32f).coerceIn(1.6f, 2.8f)
            var curX = x
            wavePath.moveTo(curX, cy)
            while (curX <= fillEnd) {
                val py = cy + amp * sin((curX - x) * 0.36f)
                wavePath.lineTo(curX, py)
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
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxW) {
            end--
        }
        return text.substring(0, end) + "…"
    }

    private fun formatShortInr(paise: Long): String {
        val full = Money.formatPaise(paise)
        return if (full.endsWith(".00")) full.dropLast(3) else full
    }

    private fun maskAmount(raw: String, hide: Boolean): String =
        if (!hide) raw else "₹••••"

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
}

abstract class BaseTraceWidgetProvider(
    private val kind: TraceWidgetKind
) : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        renderWidgets(context, appWidgetManager, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        renderWidgets(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    private fun renderWidgets(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val snap = TraceWidgetRenderer.loadSnapshot(context)
                val openAppIntent = Intent(context, MainActivity::class.java).apply {
                    kind.defaultRoute?.let { putExtra(MainActivity.EXTRA_OPEN_ROUTE, it) }
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val openAppPending = PendingIntent.getActivity(
                    context,
                    kind.ordinal * 10 + 1,
                    openAppIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val addPending = PendingIntent.getActivity(
                    context,
                    kind.ordinal * 10 + 2,
                    Intent(context, MainActivity::class.java).apply {
                        putExtra(MainActivity.EXTRA_OPEN_ROUTE, MainActivity.ROUTE_ADD_EXPENSE)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                for (id in appWidgetIds) {
                    val opts = appWidgetManager.getAppWidgetOptions(id)
                    val (wDp, hDp) = resolveWidgetSizeDp(kind, opts, context)
                    val bmp = TraceWidgetRenderer.renderBitmap(context, kind, snap, wDp, hDp)
                    val views = RemoteViews(context.packageName, kind.layoutResId)
                    views.setImageViewBitmap(R.id.widget_canvas, bmp)
                    views.setOnClickPendingIntent(R.id.widget_root, openAppPending)
                    if (kind.hasAddButton) {
                        views.setOnClickPendingIntent(R.id.widget_action_add, addPending)
                    }
                    appWidgetManager.updateAppWidget(id, views)
                }
            } catch (_: Exception) {
                // Widget updates must never crash the launcher.
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun resolveWidgetSizeDp(
        kind: TraceWidgetKind,
        opts: Bundle?,
        context: Context
    ): Pair<Float, Float> {
        val isPortrait = context.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
        val minW = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
        val maxW = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0) ?: 0
        val minH = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) ?: 0
        val maxH = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) ?: 0
        val defaultW = when (kind) {
            TraceWidgetKind.PULSE -> 290f
            TraceWidgetKind.LEDGER -> 300f
            TraceWidgetKind.INSIGHTS -> 320f
            TraceWidgetKind.COOKIE -> 165f
        }
        val defaultH = when (kind) {
            TraceWidgetKind.PULSE -> 145f
            TraceWidgetKind.LEDGER -> 220f
            TraceWidgetKind.INSIGHTS -> 165f
            TraceWidgetKind.COOKIE -> 165f
        }
        val w = if (isPortrait) (if (minW > 0) minW.toFloat() else defaultW)
        else (if (maxW > 0) maxW.toFloat() else defaultW)
        val h = if (isPortrait) (if (maxH > 0) maxH.toFloat() else defaultH)
        else (if (minH > 0) minH.toFloat() else defaultH)
        return w to h
    }
}

class TraceWidgetProvider : BaseTraceWidgetProvider(TraceWidgetKind.PULSE) {
    companion object {
        private val providerClasses: List<Class<out AppWidgetProvider>> = listOf(
            TraceWidgetProvider::class.java,
            TraceActivityWidgetProvider::class.java,
            TraceInsightsWidgetProvider::class.java,
            TraceCookieWidgetProvider::class.java
        )

        fun refreshAll(context: Context) {
            runCatching {
                val appContext = context.applicationContext
                val manager = AppWidgetManager.getInstance(appContext)
                for (cls in providerClasses) {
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
            }
        }
    }
}

class TraceActivityWidgetProvider : BaseTraceWidgetProvider(TraceWidgetKind.LEDGER)

class TraceInsightsWidgetProvider : BaseTraceWidgetProvider(TraceWidgetKind.INSIGHTS)

class TraceCookieWidgetProvider : BaseTraceWidgetProvider(TraceWidgetKind.COOKIE)
