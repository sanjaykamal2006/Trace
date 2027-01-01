package com.jason.trace.core

import java.util.Calendar

/**
 * Slice 10 (recommended extra): insights from your own history.
 * Everything computed on-device from transactions already stored.
 */
object Insights {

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

    /** Net spend change vs previous month, percent. Null if no base.
     *  When [asOfDay] is provided, compares both months through that
     *  day-of-month so mid-month comparisons stay fair. */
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

    private fun dayOfMonth(millis: Long): Int {
        val cal = Calendar.getInstance()
        cal.timeInMillis = millis
        return cal.get(Calendar.DAY_OF_MONTH)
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
                    kotlin.math.abs(it.amountPaise - median) <= median / 10 + 100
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
