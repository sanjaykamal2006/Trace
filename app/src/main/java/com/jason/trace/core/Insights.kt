package com.jason.trace.core

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Pure Kotlin on-device financial intelligence:
 * - Top merchants, Month-over-Month & Category MoM deltas
 * - Subscription & Recurring Bill Radar (weekly/monthly/yearly + silent hike alerts)
 * - True Safe-to-Spend (budget left minus upcoming unpaid bills this month)
 * - Weekend vs Weekday pace & 3M/6M/1Y multi-month trends
 * - Per-bank / Card / Cash wallet summary (with ATM & CC bill separation)
 */
object Insights {

    private const val DAY_MS = 86_400_000L

    data class MerchantTotal(
        val merchant: String,
        val netPaise: Long,
        val count: Int
    )

    data class Recurring(
        val merchant: String,
        val typicalPaise: Long,
        val occurrences: Int,
        val monthsSeen: Int
    )

    enum class RecurrenceCadence(val shortLabel: String) {
        WEEKLY("/wk"),
        MONTHLY("/mo"),
        YEARLY("/yr")
    }

    data class SubscriptionRadarItem(
        val merchant: String,
        val typicalPaise: Long,
        val latestPaise: Long,
        val previousPaise: Long,
        val cadence: RecurrenceCadence,
        val occurrences: Int,
        val monthsSeen: Int,
        val nextDueMillis: Long,
        val dueThisMonthMillis: Long?,
        val paidThisMonth: Boolean,
        val priceHikePercent: Double?,
        val manualRule: Boolean = false
    )

    data class TrueSafeSummary(
        val budgetPaise: Long,
        val spentPaise: Long,
        val budgetLeftPaise: Long,
        val upcomingBillsPaise: Long,
        val upcomingBillsCount: Int,
        val trueFreeLeftPaise: Long,
        val trueDailySafePaise: Long,
        val daysLeft: Int
    )

    data class WeekendPaceComparison(
        val weekdayDailyAvgPaise: Long,
        val weekendDailyAvgPaise: Long,
        val weekdayTotalPaise: Long,
        val weekendTotalPaise: Long,
        val weekdayTxCount: Int,
        val weekendTxCount: Int
    )

    data class MonthTrendPoint(
        val year: Int,
        val month: Int,
        val label: String,
        val spentPaise: Long,
        val incomePaise: Long
    )

    data class CategoryDelta(
        val category: String,
        val currentPaise: Long,
        val previousPaise: Long,
        val deltaPaise: Long
    )

    data class AccountTxInput(
        val accountLabel: String,
        val direction: Direction,
        val amountPaise: Long,
        val isAtm: Boolean = false,
        val isCardRepayment: Boolean = false
    )

    data class AccountWalletStats(
        val label: String,
        val netSpentPaise: Long,
        val creditPaise: Long,
        val atmWithdrawnPaise: Long,
        val cardRepaymentPaise: Long,
        val txCount: Int
    )

    /** Top merchants by net spend in the given month. */
    fun topMerchants(
        transactions: List<TxSnapshot>,
        year: Int,
        month: Int,
        limit: Int = 5
    ): List<MerchantTotal> {
        val inMonth = transactions.filter { inMonth(it, year, month) }
        return inMonth.filter { !MerchantMemory.isSentinel(it.merchant) }
            .groupBy { it.merchant }
            .map { (merchant, txs) ->
                MerchantTotal(
                    merchant,
                    txs.sumOf { it.spendContributionPaise },
                    txs.size
                )
            }
            .filter { it.netPaise > 0 }
            .sortedByDescending { it.netPaise }
            .take(limit)
    }

    /** Net spend change vs previous month, percent. Null if no base. */
    fun monthOverMonthPercent(
        transactions: List<TxSnapshot>,
        year: Int,
        month: Int,
        asOfDay: Int? = null
    ): Double? {
        val cal = Calendar.getInstance()
        cal.set(year, month - 1, 1)
        cal.add(Calendar.MONTH, -1)
        val prevYear = cal.get(Calendar.YEAR)
        val prevMonth = cal.get(Calendar.MONTH) + 1
        val current = transactions.filter {
            inMonth(it, year, month) && (asOfDay == null || dayOfMonth(it.timestampMillis) <= asOfDay)
        }.sumOf { it.spendContributionPaise }
        val previous = transactions.filter {
            inMonth(it, prevYear, prevMonth) && (asOfDay == null || dayOfMonth(it.timestampMillis) <= asOfDay)
        }.sumOf { it.spendContributionPaise }
        if (previous <= 0) return null
        return (current - previous) * 100.0 / previous
    }

    /**
     * Likely subscriptions/recurring bills: same merchant, similar
     * amount (within 10%), seen in at least 3 different months.
     */
    fun recurring(transactions: List<TxSnapshot>): List<Recurring> {
        val debits = transactions.filter { it.direction == Direction.DEBIT }
        return debits.filter { !MerchantMemory.isSentinel(it.merchant) }
            .groupBy { it.merchant.lowercase() }
            .mapNotNull { (_, txs) ->
                if (txs.size < 3) return@mapNotNull null
                val months = txs.map { monthKey(it.timestampMillis) }.distinct()
                if (months.size < 3) return@mapNotNull null
                val amounts = txs.map { it.amountPaise }.sorted()
                val median = amounts[amounts.size / 2]
                val similar = txs.count {
                    abs(it.amountPaise - median) <= median / 10 + 100
                }
                if (similar < 3) return@mapNotNull null
                Recurring(
                    merchant = txs.first().merchant,
                    typicalPaise = median,
                    occurrences = txs.size,
                    monthsSeen = months.size
                )
            }
            .sortedByDescending { it.typicalPaise }
    }

    /**
     * Full subscription & bill radar:
     * - Monthly bills seen across >= 2 distinct months (with ~22-39d cadence or >= 3 consistent months)
     * - Weekly bills seen >= 3 times ~5-9d apart
     * - Yearly bills or user-flagged recurring merchants (>= 1 debit)
     * Detects silent price hikes when latest debit exceeds prior typical debit by >= 5% and >= ₹10.
     */
    fun subscriptionRadar(
        transactions: List<TxSnapshot>,
        nowMillis: Long = System.currentTimeMillis(),
        manualRecurringMerchants: Set<String> = emptySet(),
        dismissedMerchants: Set<String> = emptySet()
    ): List<SubscriptionRadarItem> {
        val manualKeys = manualRecurringMerchants.map { normaliseKey(it) }.toSet()
        val dismissedKeys = dismissedMerchants.map { normaliseKey(it) }.toSet()
        val debits = transactions.filter {
            it.direction == Direction.DEBIT && !MerchantMemory.isSentinel(it.merchant)
        }
        val calNow = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val currentMonthKey = calNow.get(Calendar.YEAR) * 12 + calNow.get(Calendar.MONTH)
        val startOfToday = startOfDay(nowMillis)
        val endOfCurrentMonth = endOfMonth(calNow.get(Calendar.YEAR), calNow.get(Calendar.MONTH) + 1)

        return debits.groupBy { normaliseKey(it.merchant) }
            .mapNotNull { (key, rawList) ->
                if (key in dismissedKeys) return@mapNotNull null
                val sorted = rawList.sortedBy { it.timestampMillis }
                val isManual = key in manualKeys
                val months = sorted.map { monthKey(it.timestampMillis) }.distinct()
                val gapsDays = sorted.zipWithNext { a, b ->
                    (b.timestampMillis - a.timestampMillis).toDouble() / DAY_MS.toDouble()
                }.filter { it >= 0.5 }
                val avgGap = if (gapsDays.isNotEmpty()) gapsDays.average() else 30.0

                val amounts = sorted.map { it.amountPaise }.sorted()
                val median = amounts[amounts.size / 2]
                val withinBandCount = sorted.count {
                    abs(it.amountPaise - median) <= (median * 0.18).toLong() + 1000L
                }

                val cadence = when {
                    sorted.size >= 3 && avgGap in 5.0..9.5 && withinBandCount >= 3 ->
                        RecurrenceCadence.WEEKLY
                    months.size >= 2 && avgGap in 21.0..40.0 && withinBandCount >= 2 ->
                        RecurrenceCadence.MONTHLY
                    months.size >= 3 && withinBandCount >= 3 ->
                        RecurrenceCadence.MONTHLY
                    sorted.size >= 2 && avgGap in 340.0..390.0 ->
                        RecurrenceCadence.YEARLY
                    isManual -> RecurrenceCadence.MONTHLY
                    else -> return@mapNotNull null
                }

                val latest = sorted.last()
                val previous = if (sorted.size >= 2) sorted[sorted.size - 2].amountPaise else latest.amountPaise
                val priorHistory = if (sorted.size >= 2) sorted.dropLast(1).map { it.amountPaise }.sorted() else emptyList()
                val priorMedian = if (priorHistory.isNotEmpty()) priorHistory[priorHistory.size / 2] else latest.amountPaise
                val hikePercent = if (priorMedian > 0 &&
                    latest.amountPaise - priorMedian >= 1000L &&
                    (latest.amountPaise - priorMedian) * 100.0 / priorMedian >= 5.0
                ) {
                    (latest.amountPaise - priorMedian) * 100.0 / priorMedian
                } else null

                val paidThisMonth = sorted.any { monthKey(it.timestampMillis) == currentMonthKey }
                val nextDue = computeNextDueMillis(latest.timestampMillis, cadence, startOfToday)
                val dueThisMonthMillis = if (!paidThisMonth && nextDue <= endOfCurrentMonth) nextDue else null

                SubscriptionRadarItem(
                    merchant = latest.merchant,
                    typicalPaise = median,
                    latestPaise = latest.amountPaise,
                    previousPaise = previous,
                    cadence = cadence,
                    occurrences = sorted.size,
                    monthsSeen = months.size,
                    nextDueMillis = nextDue,
                    dueThisMonthMillis = dueThisMonthMillis,
                    paidThisMonth = paidThisMonth,
                    priceHikePercent = hikePercent,
                    manualRule = isManual
                )
            }
            .sortedWith(
                compareBy<SubscriptionRadarItem> { it.dueThisMonthMillis == null }
                    .thenBy { it.nextDueMillis }
                    .thenByDescending { it.typicalPaise }
            )
    }

    /**
     * Subtracts unpaid recurring bills due before month-end from the remaining monthly budget
     * to tell the user their true disposable safe-to-spend balance and daily cap.
     */
    fun trueSafeToSpend(
        budgetPaise: Long?,
        spentPaise: Long,
        subscriptions: List<SubscriptionRadarItem>,
        nowMillis: Long = System.currentTimeMillis()
    ): TrueSafeSummary? {
        if (budgetPaise == null || budgetPaise <= 0L) return null
        val calNow = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val daysInMonth = calNow.getActualMaximum(Calendar.DAY_OF_MONTH)
        val daysLeft = (daysInMonth - calNow.get(Calendar.DAY_OF_MONTH) + 1).coerceAtLeast(1)
        val budgetLeft = budgetPaise - spentPaise
        val upcoming = subscriptions.filter { it.dueThisMonthMillis != null }
        val upcomingPaise = upcoming.sumOf { it.typicalPaise }
        val trueFreeLeft = budgetLeft - upcomingPaise
        val trueDaily = (trueFreeLeft.coerceAtLeast(0L)) / daysLeft
        return TrueSafeSummary(
            budgetPaise = budgetPaise,
            spentPaise = spentPaise,
            budgetLeftPaise = budgetLeft,
            upcomingBillsPaise = upcomingPaise,
            upcomingBillsCount = upcoming.size,
            trueFreeLeftPaise = trueFreeLeft,
            trueDailySafePaise = trueDaily,
            daysLeft = daysLeft
        )
    }

    /** Compares average daily spend on Sat-Sun vs Mon-Fri during the target month. */
    fun weekendVsWeekdayPace(
        transactions: List<TxSnapshot>,
        year: Int,
        month: Int
    ): WeekendPaceComparison? {
        val monthTxs = transactions.filter {
            inMonth(it, year, month) && it.spendContributionPaise != 0L
        }
        if (monthTxs.isEmpty()) return null
        var wdTotal = 0L
        var weTotal = 0L
        var wdCount = 0
        var weCount = 0
        val wdDays = mutableSetOf<Int>()
        val weDays = mutableSetOf<Int>()
        val cal = Calendar.getInstance()
        for (tx in monthTxs) {
            cal.timeInMillis = tx.timestampMillis
            val dow = cal.get(Calendar.DAY_OF_WEEK)
            val dom = cal.get(Calendar.DAY_OF_MONTH)
            if (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY) {
                weTotal += tx.spendContributionPaise
                weCount++
                weDays += dom
            } else {
                wdTotal += tx.spendContributionPaise
                wdCount++
                wdDays += dom
            }
        }
        if (wdCount == 0 && weCount == 0) return null
        val wdAvg = if (wdDays.isNotEmpty()) wdTotal.coerceAtLeast(0L) / wdDays.size else 0L
        val weAvg = if (weDays.isNotEmpty()) weTotal.coerceAtLeast(0L) / weDays.size else 0L
        return WeekendPaceComparison(
            weekdayDailyAvgPaise = wdAvg,
            weekendDailyAvgPaise = weAvg,
            weekdayTotalPaise = wdTotal.coerceAtLeast(0L),
            weekendTotalPaise = weTotal.coerceAtLeast(0L),
            weekdayTxCount = wdCount,
            weekendTxCount = weCount
        )
    }

    /** Multi-month trend points ordered oldest -> newest (e.g., 3M, 6M, 12M). */
    fun multiMonthTrend(
        transactions: List<TxSnapshot>,
        monthsBack: Int,
        anchorYear: Int,
        anchorMonth: Int
    ): List<MonthTrendPoint> {
        val count = monthsBack.coerceIn(1, 24)
        val fmt = SimpleDateFormat("MMM", Locale.ENGLISH)
        val result = mutableListOf<MonthTrendPoint>()
        for (i in (count - 1) downTo 0) {
            val c = Calendar.getInstance().apply {
                set(anchorYear, anchorMonth - 1, 1, 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.MONTH, -i)
            }
            val y = c.get(Calendar.YEAR)
            val m = c.get(Calendar.MONTH) + 1
            val inM = transactions.filter { inMonth(it, y, m) }
            val spent = inM.sumOf { it.spendContributionPaise }.coerceAtLeast(0L)
            val income = inM.filter { it.direction == Direction.CREDIT }.sumOf { it.amountPaise }
            result += MonthTrendPoint(
                year = y,
                month = m,
                label = fmt.format(c.time),
                spentPaise = spent,
                incomePaise = income
            )
        }
        return result
    }

    /** Top category shifts vs the previous month (sorted by absolute change). */
    fun categoryDeltas(
        transactions: List<TxSnapshot>,
        year: Int,
        month: Int,
        limit: Int = 4
    ): List<CategoryDelta> {
        val cal = Calendar.getInstance().apply {
            set(year, month - 1, 1)
            add(Calendar.MONTH, -1)
        }
        val prevYear = cal.get(Calendar.YEAR)
        val prevMonth = cal.get(Calendar.MONTH) + 1
        val curByCat = transactions.filter { inMonth(it, year, month) }
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.spendContributionPaise }.coerceAtLeast(0L) }
        val prevByCat = transactions.filter { inMonth(it, prevYear, prevMonth) }
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.spendContributionPaise }.coerceAtLeast(0L) }
        val keys = (curByCat.keys + prevByCat.keys).distinct()
        return keys.mapNotNull { cat ->
            val cur = curByCat[cat] ?: 0L
            val prev = prevByCat[cat] ?: 0L
            val delta = cur - prev
            if (cur == 0L && prev == 0L) null
            else if (prev == 0L) null
            else CategoryDelta(cat, cur, prev, delta)
        }.sortedByDescending { abs(it.deltaPaise) }.take(limit)
    }

    /** Aggregates per-bank/wallet spend, inflows, ATM cash withdrawals & CC bill repayments. */
    fun accountWalletSummary(entries: List<AccountTxInput>): List<AccountWalletStats> {
        if (entries.isEmpty()) return emptyList()
        return entries.groupBy { it.accountLabel }
            .map { (label, list) ->
                var spent = 0L
                var credit = 0L
                var atm = 0L
                var ccBill = 0L
                for (e in list) {
                    when {
                        e.isCardRepayment -> ccBill += e.amountPaise
                        e.isAtm -> {
                            atm += e.amountPaise
                            if (e.direction == Direction.DEBIT) spent += e.amountPaise
                        }
                        e.direction == Direction.DEBIT -> spent += e.amountPaise
                        e.direction == Direction.REFUND -> spent -= e.amountPaise
                        e.direction == Direction.CREDIT -> credit += e.amountPaise
                        Direction.SELF_TRANSFER == e.direction -> Unit
                    }
                }
                AccountWalletStats(
                    label = label,
                    netSpentPaise = spent.coerceAtLeast(0L),
                    creditPaise = credit,
                    atmWithdrawnPaise = atm,
                    cardRepaymentPaise = ccBill,
                    txCount = list.size
                )
            }
            .sortedWith(
                compareByDescending<AccountWalletStats> { it.netSpentPaise }
                    .thenByDescending { it.creditPaise + it.atmWithdrawnPaise + it.cardRepaymentPaise }
            )
    }

    private fun computeNextDueMillis(
        latestMillis: Long,
        cadence: RecurrenceCadence,
        floorMillis: Long
    ): Long {
        val c = Calendar.getInstance().apply { timeInMillis = latestMillis }
        var guard = 0
        while (c.timeInMillis < floorMillis && guard < 48) {
            when (cadence) {
                RecurrenceCadence.WEEKLY -> c.add(Calendar.DAY_OF_YEAR, 7)
                RecurrenceCadence.MONTHLY -> c.add(Calendar.MONTH, 1)
                RecurrenceCadence.YEARLY -> c.add(Calendar.YEAR, 1)
            }
            guard++
        }
        return c.timeInMillis
    }

    private fun startOfDay(millis: Long): Long =
        Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun endOfMonth(year: Int, month: Int): Long =
        Calendar.getInstance().apply {
            set(year, month - 1, 1, 23, 59, 59)
            set(Calendar.MILLISECOND, 999)
            set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
        }.timeInMillis

    private fun normaliseKey(s: String): String =
        s.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

    private fun dayOfMonth(millis: Long): Int {
        val cal = Calendar.getInstance()
        cal.timeInMillis = millis
        return cal.get(Calendar.DAY_OF_MONTH)
    }

    private fun inMonth(tx: TxSnapshot, year: Int, month: Int): Boolean {
        val cal = Calendar.getInstance()
        cal.timeInMillis = tx.timestampMillis
        return cal.get(Calendar.YEAR) == year &&
            cal.get(Calendar.MONTH) + 1 == month
    }

    private fun monthKey(millis: Long): Int {
        val cal = Calendar.getInstance()
        cal.timeInMillis = millis
        return cal.get(Calendar.YEAR) * 12 + cal.get(Calendar.MONTH)
    }
}
