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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jason.trace.core.CategorySpend
import com.jason.trace.core.Insights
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
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(160.dp)) {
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
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        Money.formatPaise(totalPaise),
                        fontWeight = FontWeight.ExtraBold,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFeatureSettings = "tnum"
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        "spent",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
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
                                Modifier.size(8.dp).clip(CircleShape)
                                    .background(CategoryColors.forCategory(spend.category))
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                spend.category,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                "${(spend.shareOfTotal * 100).toInt()}%",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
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
    val activeDays = dailyPaise.count { it > 0L }
    val totalPeriodPaise = dailyPaise.filter { it > 0L }.sum()
    val avgActiveDayPaise = totalPeriodPaise / activeDays.coerceAtLeast(1)
    val peakDayNumber = dailyPaise.indexOfFirst { it == max }.takeIf { it >= 0 }?.plus(1) ?: 1

    if (activeDays < 3) {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionLabel("Daily pace")
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            "$activeDays ${if (activeDays == 1) "active day" else "active days"}",
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                "Peak · Day $peakDayNumber",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                Money.formatPaise(max),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFeatureSettings = "tnum"
                                ),
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                "Daily average",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                Money.formatPaise(avgActiveDayPaise),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFeatureSettings = "tnum"
                                ),
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                        }
                    }
                }
                Text(
                    "Daily bar chart unlocks automatically once 3 days have spending.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val displaySlots = dailyPaise
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        shape = RoundedCornerShape(24.dp),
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
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(96.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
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
                            .height(if (amount <= 0) 4.dp else (8 + animatedFraction * 88).dp)
                            .clip(
                                RoundedCornerShape(
                                    topStart = 8.dp, topEnd = 8.dp,
                                    bottomStart = 4.dp, bottomEnd = 4.dp
                                )
                            )
                            .background(
                                when {
                                    amount <= 0 -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.18f)
                                    index == highlightIndex -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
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
    arcColor: Color,
    gaugeWidth: Dp = 208.dp,
    gaugeHeight: Dp = 112.dp,
    modifier: Modifier = Modifier.fillMaxWidth()
) {
    val animated by animateFloatAsState(
        targetValue = (percentUsed.coerceIn(0.0, 100.0) / 100.0).toFloat(),
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "budgetGauge"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(
        modifier = modifier.height(gaugeHeight + 16.dp).padding(top = 8.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Canvas(Modifier.size(width = gaugeWidth, height = gaugeHeight)) {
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
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                centreText,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                subText,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MultiMonthTrendCard(
    points: List<Insights.MonthTrendPoint>,
    selectedRangeMonths: Int,
    onSelectRange: (Int) -> Unit
) {
    if (points.isEmpty()) return
    val maxVal = points.maxOf { maxOf(it.spentPaise, 1L) }.coerceAtLeast(1L)
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionLabel("Multi-month trend")
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(3 to "3M", 6 to "6M", 12 to "1Y").forEach { (months, label) ->
                        val selected = selectedRangeMonths == months
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectRange(months) },
                            label = {
                                Text(
                                    label,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                                )
                            },
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            border = null
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(96.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                points.forEachIndexed { idx, pt ->
                    val frac = (pt.spentPaise.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                    val animatedFrac by animateFloatAsState(
                        targetValue = frac,
                        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                        label = "trendBar_$idx"
                    )
                    val isLatest = idx == points.lastIndex
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (pt.spentPaise <= 0L) 4.dp else (8 + animatedFrac * 64).dp)
                                .clip(
                                    RoundedCornerShape(
                                        topStart = 8.dp, topEnd = 8.dp,
                                        bottomStart = 4.dp, bottomEnd = 4.dp
                                    )
                                )
                                .background(
                                    when {
                                        pt.spentPaise <= 0L -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.18f)
                                        isLatest -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                    }
                                )
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (selectedRangeMonths == 12 && idx % 2 == 1) "" else pt.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isLatest) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (isLatest) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
