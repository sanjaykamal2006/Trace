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
 * Summary charts & BudgetGauge rebuilt with Material 3 Expressive:
 * tonal surfaceContainerLow cards, spring MotionScheme animations,
 * and consistent CategoryColors.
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
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(132.dp)) {
                    val stroke = 20.dp.toPx()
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
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                Modifier.size(10.dp).clip(CircleShape)
                                    .background(CategoryColors.forCategory(spend.category))
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                spend.category,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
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
            }
        }
    }
}

/** Daily spend bars for the current month up to today with spring bar transitions. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DailySpendBarsCard(dailyPaise: List<Long>) {
    if (dailyPaise.isEmpty() || dailyPaise.all { it <= 0 }) return
    val max = dailyPaise.max().coerceAtLeast(1)
    val todayIndex = dailyPaise.lastIndex
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Daily spend", style = MaterialTheme.typography.titleMedium)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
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
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(104.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                dailyPaise.forEachIndexed { index, amount ->
                    val targetFraction = (amount.toFloat() / max).coerceIn(0f, 1f)
                    val animatedFraction by animateFloatAsState(
                        targetValue = targetFraction,
                        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                        label = "dayBar_$index"
                    )
                    Box(
                        Modifier.weight(1f)
                            .height((8 + animatedFraction * 92).dp)
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                            .background(
                                when {
                                    amount <= 0 -> MaterialTheme.colorScheme.surfaceContainerHighest
                                    index == todayIndex -> TraceLime
                                    else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                                }
                            )
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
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
                    "Today",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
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
 * Semicircular budget gauge with Material 3 Expressive spring sweep.
 */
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
        modifier = Modifier.fillMaxWidth().height(162.dp).padding(top = 8.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Canvas(Modifier.size(width = 248.dp, height = 132.dp)) {
            val stroke = 22.dp.toPx()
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
