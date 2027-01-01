package com.jason.trace.ui

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jason.trace.core.CategorySpend
import com.jason.trace.core.Money
import java.util.Calendar

/**
 * Summary charts & BudgetGauge matching trace-pixel-preview.html:
 * borderless tonal surfaceContainerLow cards, spring MotionScheme animations,
 * and Pixel category palette.
 */

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CategoryDonutCard(byCategory: List<CategorySpend>, totalPaise: Long) {
    if (byCategory.isEmpty() || totalPaise <= 0) return
    val progressScale by animateFloatAsState(
        targetValue = 1f,
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "donutReveal"
    )
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(120.dp)) {
                    val stroke = 16.dp.toPx()
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    val topLeft = Offset(stroke / 2, stroke / 2)
                    var start = -90f
                    byCategory.forEach { spend ->
                        val sweep = (spend.shareOfTotal * 360f * progressScale).toFloat()
                        if (sweep > 1.5f) {
                            drawArc(
                                color = CategoryColors.forCategory(spend.category),
                                startAngle = start,
                                sweepAngle = (sweep - 3f).coerceAtLeast(1f),
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                        }
                        start += sweep
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        Money.formatPaise(totalPaise),
                        fontWeight = FontWeight.ExtraBold,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        "spent",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                byCategory.take(5).forEach { spend ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                Modifier.size(8.dp).clip(CircleShape)
                                    .background(CategoryColors.forCategory(spend.category))
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                spend.category,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                "${(spend.shareOfTotal * 100).toInt()}%",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                if (byCategory.size > 5) {
                    Text(
                        "+${byCategory.size - 5} more below",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DailySpendBarsCard(
    dailyPaise: List<Long>,
    highlightIndex: Int = dailyPaise.lastIndex,
    endLabel: String = "Today"
) {
    if (dailyPaise.isEmpty() || dailyPaise.all { it <= 0 }) return
    val max = dailyPaise.max().coerceAtLeast(1)
    // Ensure at least 7 bar slots so Day 1 does not stretch into a single full-width slab.
    val displaySlots = if (dailyPaise.size < 7) {
        dailyPaise + List(7 - dailyPaise.size) { 0L }
    } else {
        dailyPaise
    }
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionLabel("Daily spend")
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        "peak ${Money.formatPaise(max)}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(92.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                displaySlots.forEachIndexed { index, amount ->
                    val targetFraction = (amount.toFloat() / max).coerceIn(0f, 1f)
                    val animatedFraction by animateFloatAsState(
                        targetValue = targetFraction,
                        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                        label = "dayBar_$index"
                    )
                    Box(
                        Modifier.weight(1f)
                            .height(if (amount <= 0) 4.dp else (8 + animatedFraction * 80).dp)
                            .clip(
                                RoundedCornerShape(
                                    topStart = 6.dp, topEnd = 6.dp,
                                    bottomStart = 2.dp, bottomEnd = 2.dp
                                )
                            )
                            .background(
                                when {
                                    amount <= 0 -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.18f)
                                    index == highlightIndex -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.40f)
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
                    "Day 1",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    endLabel,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

/** Net spend per day for [year] / [month] (1-12). */
fun dailySpendForMonth(
    transactions: List<com.jason.trace.data.TransactionEntity>,
    year: Int,
    month: Int
): List<Long> {
    val now = Calendar.getInstance()
    val isCurrentMonth = now.get(Calendar.YEAR) == year && now.get(Calendar.MONTH) + 1 == month
    val calMonth = Calendar.getInstance().apply {
        set(year, month - 1, 1)
    }
    val dayCount = if (isCurrentMonth) {
        now.get(Calendar.DAY_OF_MONTH)
    } else {
        calMonth.getActualMaximum(Calendar.DAY_OF_MONTH)
    }
    val days = LongArray(dayCount.coerceAtLeast(1))
    transactions.forEach { tx ->
        val cal = Calendar.getInstance().apply { timeInMillis = tx.timestampMillis }
        if (cal.get(Calendar.YEAR) == year && cal.get(Calendar.MONTH) + 1 == month) {
            val day = cal.get(Calendar.DAY_OF_MONTH)
            if (day in 1..days.size) {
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

fun dailySpendThisMonth(
    transactions: List<com.jason.trace.data.TransactionEntity>
): List<Long> {
    val now = Calendar.getInstance()
    return dailySpendForMonth(transactions, now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BudgetGauge(
    percentUsed: Double,
    centreText: String,
    subText: String,
    arcColor: Color
) {
    val animated by animateFloatAsState(
        targetValue = (percentUsed.coerceIn(0.0, 100.0) / 100.0).toFloat(),
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "budgetGauge"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(
        modifier = Modifier.fillMaxWidth().height(126.dp).padding(top = 6.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Canvas(Modifier.size(width = 210.dp, height = 114.dp)) {
            val stroke = 16.dp.toPx()
            val arcSize = Size(size.width - stroke, (size.height - stroke) * 2)
            val topLeft = Offset(stroke / 2, stroke / 2)
            drawArc(
                color = trackColor,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            if (animated > 0f) {
                drawArc(
                    color = arcColor,
                    startAngle = 180f,
                    sweepAngle = 180f * animated,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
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
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                subText,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
