package com.jason.trace.core

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Slice 3 pure logic: search/filter, monthly summary, CSV export and
 * budget alert thresholds.
 *
 * Everything here is plain Kotlin with no Android dependency, operating
 * on [TxSnapshot] instead of the Room entity, so it can be unit-tested
 * on any computer (same approach as the SMS parser).
 *
 * Spending semantics are NOT new here — they match the dashboard since
 * slice 1: net spend = debits minus refunds. Credits and self-transfers
 * never count as spending (spec: refunds reduce the category's
 * spending, they are not income; self-transfers are excluded).
 */

/** A transaction flattened for pure logic (UI maps the Room entity to this). */
data class TxSnapshot(
    val amountPaise: Long,
    val merchant: String,
    val category: String,
    val direction: Direction,
    val timestampMillis: Long,
    val note: String = "",
    val source: String = "MANUAL",
    /** Payment app/mode when known: Google Pay, UPI, CARD... */
    val mode: String? = null
) {
    /** How much this transaction adds to net spend (see file header). */
    val spendContributionPaise: Long
        get() = when (direction) {
            Direction.DEBIT -> amountPaise
            Direction.REFUND -> -amountPaise
            Direction.CREDIT, Direction.SELF_TRANSFER -> 0L
        }
}

// ---------------------------------------------------------------- Search / filter

object TransactionFilter {

    /**
     * Filter by free text and/or category.
     *
     * Text search is case-insensitive over merchant, note and category.
     * Multiple words must ALL match (each word may match a different
     * field), so "swiggy food" finds Swiggy in Food. A blank query
     * matches everything. [category] null means "All categories";
     * otherwise the category must match exactly.
     * Input order is preserved (the UI passes newest-first).
     */
    enum class DatePreset(val label: String) {
        ALL("All time"),
        THIS_MONTH("This month"),
        LAST_MONTH("Last month"),
        LAST_90_DAYS("Last 90 days")
    }

    /** [from, to) millis for a preset; nulls mean unbounded. */
    fun dateRange(preset: DatePreset, nowMillis: Long): Pair<Long?, Long?> {
        val cal = java.util.Calendar.getInstance()
        cal.timeInMillis = nowMillis
        fun startOfMonth(offset: Int): Long {
            val c = cal.clone() as java.util.Calendar
            c.add(java.util.Calendar.MONTH, offset)
            c.set(java.util.Calendar.DAY_OF_MONTH, 1)
            c.set(java.util.Calendar.HOUR_OF_DAY, 0)
            c.set(java.util.Calendar.MINUTE, 0)
            c.set(java.util.Calendar.SECOND, 0)
            c.set(java.util.Calendar.MILLISECOND, 0)
            return c.timeInMillis
        }
        return when (preset) {
            DatePreset.ALL -> null to null
            DatePreset.THIS_MONTH -> startOfMonth(0) to null
            DatePreset.LAST_MONTH -> startOfMonth(-1) to startOfMonth(0)
            DatePreset.LAST_90_DAYS ->
                (nowMillis - 90L * 24 * 60 * 60 * 1000) to null
        }
    }

    fun filter(
        transactions: List<TxSnapshot>,
        query: String,
        category: String?,
        fromMillis: Long? = null,
        toMillis: Long? = null,
        minPaise: Long? = null,
        maxPaise: Long? = null,
        mode: String? = null,
        source: String? = null
    ): List<TxSnapshot> {
        val words = query.trim().lowercase().split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
        return transactions.filter { tx ->
            (category == null || tx.category == category) &&
                (fromMillis == null || tx.timestampMillis >= fromMillis) &&
                (toMillis == null || tx.timestampMillis < toMillis) &&
                (minPaise == null || tx.amountPaise >= minPaise) &&
                (maxPaise == null || tx.amountPaise <= maxPaise) &&
                (mode == null || tx.mode == mode) &&
                (source == null || tx.source == source) &&
                words.all { word ->
                    tx.merchant.lowercase().contains(word) ||
                        tx.note.lowercase().contains(word) ||
                        tx.category.lowercase().contains(word)
                }
        }
    }

    /** Payment modes present, for the filter chips. */
    fun modesPresent(transactions: List<TxSnapshot>): List<String> =
        transactions.mapNotNull { it.mode }.distinct().sorted()

    /**
     * Categories actually present in [transactions], for the filter
     * chips: built-in categories in their spec order first, then any
     * custom categories alphabetically.
     */
    fun categoriesPresent(transactions: List<TxSnapshot>): List<String> {
        val present = transactions.map { it.category }.toSet()
        val builtInPresent = Categories.builtIn.filter { it in present }
        val customPresent = (present - Categories.builtIn.toSet()).sorted()
        return builtInPresent + customPresent
    }

    data class YearMonthKey(val year: Int, val month: Int) : Comparable<YearMonthKey> {
        override fun compareTo(other: YearMonthKey): Int =
            if (year != other.year) year.compareTo(other.year) else month.compareTo(other.month)
    }

    /** Exact [startInclusive, endExclusive) millis for a calendar month (1..12). */
    fun monthBounds(
        year: Int,
        month: Int,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Pair<Long, Long> {
        val start = Calendar.getInstance(timeZone).apply {
            set(year, month - 1, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val end = (start.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
        return start.timeInMillis to end.timeInMillis
    }

    /**
     * All calendar months present in [transactions], always including the
     * current month, ordered newest first (e.g. Jan 2027, Dec 2026, Nov 2026).
     */
    fun monthsPresent(
        transactions: List<TxSnapshot>,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<YearMonthKey> {
        val set = linkedSetOf<YearMonthKey>()
        val nowCal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        set += YearMonthKey(nowCal.get(Calendar.YEAR), nowCal.get(Calendar.MONTH) + 1)
        val cal = Calendar.getInstance(timeZone)
        for (tx in transactions) {
            cal.timeInMillis = tx.timestampMillis
            set += YearMonthKey(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
        }
        return set.sortedDescending()
    }
}

// ---------------------------------------------------------------- Monthly summary

/** One category's net spend for the month (debits minus refunds). */
data class CategorySpend(
    val category: String,
    val netPaise: Long,
    /** netPaise / total spent; 0 when the total is not positive. */
    val shareOfTotal: Double
)

data class MonthSummary(
    /** Net spend for the month: debits minus refunds. */
    val totalSpentPaise: Long,
    /** All visible transactions in the month, any direction. */
    val transactionCount: Int,
    /** totalSpentPaise / days elapsed so far this month. */
    val averagePerDayPaise: Long,
    /** Category with the highest positive net spend, or null if none. */
    val topCategory: CategorySpend?,
    /** Per-category net spend, highest first; zero-net categories omitted. */
    val byCategory: List<CategorySpend>
)

object MonthlySummary {

    /**
     * Summarise one calendar month.
     *
     * [month] is 1-12. [daysElapsed] is how many days of the month have
     * passed so far (today's day-of-month for the current month); it is
     * clamped to at least 1 so the average never divides by zero.
     * [timeZone] decides which month a timestamp falls in — the phone's
     * own zone in the app, a fixed zone in tests.
     */
    fun summarise(
        transactions: List<TxSnapshot>,
        year: Int,
        month: Int,
        daysElapsed: Int,
        timeZone: TimeZone = TimeZone.getDefault()
    ): MonthSummary {
        val inMonth = transactions.filter { tx ->
            val cal = Calendar.getInstance(timeZone).apply {
                timeInMillis = tx.timestampMillis
            }
            cal.get(Calendar.YEAR) == year &&
                cal.get(Calendar.MONTH) == month - 1
        }

        val total = inMonth.sumOf { it.spendContributionPaise }

        val byCategory = inMonth
            .groupBy { it.category }
            .map { (category, txs) ->
                val net = txs.sumOf { it.spendContributionPaise }
                CategorySpend(
                    category = category,
                    netPaise = net,
                    shareOfTotal = if (total > 0) net.toDouble() / total else 0.0
                )
            }
            .filter { it.netPaise != 0L }
            .sortedByDescending { it.netPaise }

        return MonthSummary(
            totalSpentPaise = total,
            transactionCount = inMonth.size,
            averagePerDayPaise = total / daysElapsed.coerceAtLeast(1),
            topCategory = byCategory.firstOrNull { it.netPaise > 0 },
            byCategory = byCategory
        )
    }
}

// ---------------------------------------------------------------- Budget alerts

enum class BudgetAlert { NONE, WARNING, OVER }

data class BudgetStatus(
    val alert: BudgetAlert,
    /**
     * Percent of budget used to one decimal place, truncated toward
     * zero (2.5% stays 2.5, 79.99% shows 79.9 — never a rounded-up
     * 80.0 before the warning threshold actually fires). Null when
     * no budget is set.
     */
    val percentUsed: Double?,
    /** Budget minus spent; negative when over. Null when no budget. */
    val leftPaise: Long?
)

object BudgetAlerts {

    const val WARNING_PERCENT = 80
    const val OVER_PERCENT = 100

    /**
     * In-app budget state (spec: alerts at 80% and 100%).
     * No budget (null or non-positive) means no alert, ever.
     * Thresholds use integer arithmetic, so exactly 80% warns and
     * exactly 100% is over — no floating-point wobble at the boundary.
     */
    fun evaluate(spentPaise: Long, budgetPaise: Long?): BudgetStatus {
        if (budgetPaise == null || budgetPaise <= 0L) {
            return BudgetStatus(BudgetAlert.NONE, null, null)
        }
        val alert = when {
            spentPaise * 100 >= OVER_PERCENT * budgetPaise -> BudgetAlert.OVER
            spentPaise * 100 >= WARNING_PERCENT * budgetPaise -> BudgetAlert.WARNING
            else -> BudgetAlert.NONE
        }
        return BudgetStatus(
            alert = alert,
            percentUsed = (spentPaise * 1000 / budgetPaise) / 10.0,
            leftPaise = budgetPaise - spentPaise
        )
    }
}

// ---------------------------------------------------------------- CSV export

object CsvExport {

    const val HEADER = "date,merchant,category,amount,type,note,source"

    /**
     * All given transactions as CSV text, in the order given
     * (the UI passes newest-first, same as the list on screen).
     *
     * Amount is plain decimal rupees with two places ("250.00"),
     * unsigned — the type column (Spent / Received / Refund /
     * Self-transfer) says which way the money went, so the file
     * opens cleanly in a spreadsheet without ₹ symbols or commas
     * inside numbers. Date is local time, "yyyy-MM-dd HH:mm:ss".
     */
    fun toCsv(
        transactions: List<TxSnapshot>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
            .apply { this.timeZone = timeZone }
        val builder = StringBuilder()
        builder.append(HEADER).append('\n')
        for (tx in transactions) {
            builder.append(
                listOf(
                    dateFormat.format(Date(tx.timestampMillis)),
                    tx.merchant,
                    tx.category,
                    paiseToDecimal(tx.amountPaise),
                    tx.direction.label,
                    tx.note,
                    tx.source
                ).joinToString(",") { escape(it) }
            ).append('\n')
        }
        return builder.toString()
    }

    /** 25000 -> "250.00", 49950 -> "499.50", 5 -> "0.05". */
    fun paiseToDecimal(paise: Long): String {
        val sign = if (paise < 0) "-" else ""
        val abs = kotlin.math.abs(paise)
        return "%s%d.%02d".format(Locale.US, sign, abs / 100, abs % 100)
    }

    /**
     * RFC 4180 escaping: a field containing a comma, quote or newline
     * is wrapped in double quotes, and quotes inside are doubled.
     */
    fun escape(field: String): String {
        // Formula injection: = + - @ at start executes in
        // Excel/Sheets; leading apostrophe neutralises.
        val safe = if (field.firstOrNull() in listOf('=', '+', '-', '@', '\t', '\r'))
            "'" + field else field
        return escapeRaw(safe)
    }

    private fun escapeRaw(field: String): String =
        if (field.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + field.replace("\"", "\"\"") + "\""
        } else {
            field
        }
}
