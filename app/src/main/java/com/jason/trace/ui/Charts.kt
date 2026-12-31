package com.jason.trace.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jason.trace.core.CategorySpend
import com.jason.trace.core.Money
import java.util.Calendar

/**
 * Summary charts (rc8), modelled on what good expense apps show:
 * Spendee's category donut, Copilot's budget pace, AwesomeUI-style
 * bar chart. Hand-drawn Canvas — no chart dependency, works offline
 * on minSdk 26, colours come from CategoryColors so donut, bars and
 * list dots always agree.
 */

@Composable
fun CategoryDonutCard(byCategory: List<CategorySpend>, totalPaise: Long) {
    if (byCategory.isEmpty() || totalPaise <= 0) return
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(128.dp)) {
                    val stroke = 20.dp.toPx()
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    val topLeft = Offset(stroke / 2, stroke / 2)
                    var start = -90f
                    byCategory.forEach { spend ->
                        val sweep = (spend.shareOfTotal * 360f).toFloat()
                        if (sweep > 0.5f) {
                            drawArc(
                                color = CategoryColors.forCategory(spend.category),
                                startAngle = start,
                                sweepAngle = sweep - 2f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Butt)
                            )
                        }
                        start += sweep
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        Money.formatPaise(totalPaise),
                        fontWeight = FontWeight.ExtraBold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "spent",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            Spacer(Modifier.width(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                byCategory.take(5).forEach { spend ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(10.dp).clip(CircleShape)
                                .background(CategoryColors.forCategory(spend.category))
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            spend.category,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "${(spend.shareOfTotal * 100).toInt()}%",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
}

/** Daily spend bars for the current month up to today. */
@Composable
fun DailySpendBarsCard(dailyPaise: List<Long>) {
    if (dailyPaise.isEmpty() || dailyPaise.all { it <= 0 }) return
    val max = dailyPaise.max().coerceAtLeast(1)
    val todayIndex = dailyPaise.lastIndex
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Daily spend", fontWeight = FontWeight.SemiBold)
                Text(
                    "peak ${Money.formatPaise(max)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(96.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                dailyPaise.forEachIndexed { index, amount ->
                    val fraction = amount.toFloat() / max
                    Box(
                        Modifier.weight(1f)
                            .height((8 + fraction * 88).dp)
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            .background(
                                when {
                                    amount <= 0 ->
                                        MaterialTheme.colorScheme.surfaceVariant
                                    index == todayIndex -> TraceLime
                                    else -> MaterialTheme.colorScheme.onSurface
                                        .copy(alpha = 0.75f)
                                }
                            )
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "1",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "today",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

/** Net spend per day of the current month, day 1..today. */
fun dailySpendThisMonth(
    transactions: List<com.jason.trace.data.TransactionEntity>
): List<Long> {
    val now = Calendar.getInstance()
    val year = now.get(Calendar.YEAR)
    val month = now.get(Calendar.MONTH)
    val today = now.get(Calendar.DAY_OF_MONTH)
    val days = LongArray(today)
    transactions.forEach { tx ->
        val cal = Calendar.getInstance().apply { timeInMillis = tx.timestampMillis }
        if (cal.get(Calendar.YEAR) == year && cal.get(Calendar.MONTH) == month) {
            val day = cal.get(Calendar.DAY_OF_MONTH)
            if (day in 1..today) {
                days[day - 1] += when (tx.direction) {
                    "DEBIT" -> tx.amountPaise
                    "REFUND" -> -tx.amountPaise
                    else -> 0
                }
            }
        }
    }
    return days.map { it.coerceAtLeast(0) }
}

/**
 * Semicircular budget gauge (Jason's ask, 2026-12-29): half-circle
 * arc fills with percent of budget used, amount left in the centre,
 * colour shifts lime -> amber (80%) -> red (100%+).
 */
@Composable
fun BudgetGauge(
    percentUsed: Double,
    centreText: String,
    subText: String,
    arcColor: Color
) {
    val animated by androidx.compose.animation.core.animateFloatAsState(
        targetValue = (percentUsed.coerceIn(0.0, 100.0) / 100.0).toFloat(),
        animationSpec = androidx.compose.animation.core.spring(),
        label = "budgetGauge"
    )
    Box(
        modifier = Modifier.fillMaxWidth().height(158.dp).padding(top = 8.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Canvas(Modifier.size(width = 240.dp, height = 130.dp)) {
            val stroke = 22.dp.toPx()
            val arcSize = Size(size.width - stroke, (size.height - stroke) * 2)
            val topLeft = Offset(stroke / 2, stroke / 2)
            drawArc(
                color = Color.Gray.copy(alpha = 0.18f),
                startAngle = 180f, sweepAngle = 180f, useCenter = false,
                topLeft = topLeft, size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            if (animated > 0f) {
                drawArc(
                    color = arcColor,
                    startAngle = 180f, sweepAngle = 180f * animated,
                    useCenter = false,
                    topLeft = topLeft, size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(bottom = 6.dp)
        ) {
            Text(
                centreText,
                style = MaterialTheme.typography.displayMedium
            )
            Text(
                subText,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}
