package com.jason.trace.core

import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val IST: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

private fun tx(
    amountPaise: Long = 25000,
    merchant: String = "Swiggy",
    category: String = "Food",
    direction: Direction = Direction.DEBIT,
    year: Int = 2026,
    month: Int = 12,
    day: Int = 10,
    note: String = "",
    source: String = "MANUAL"
): TxSnapshot {
    val cal = Calendar.getInstance(IST).apply {
        set(year, month - 1, day, 12, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return TxSnapshot(
        amountPaise = amountPaise,
        merchant = merchant,
        category = category,
        direction = direction,
        timestampMillis = cal.timeInMillis,
        note = note,
        source = source
    )
}

class TransactionFilterTest {

    private val sample = listOf(
        tx(merchant = "Swiggy", category = "Food", note = "dinner with friends"),
        tx(merchant = "Uber", category = "Travel", note = "airport"),
        tx(merchant = "Amazon", category = "Shopping", note = "gift for mom"),
        tx(merchant = "Zomato", category = "Food")
    )

    @Test
    fun `blank query and no category returns everything in order`() {
        assertEquals(sample, TransactionFilter.filter(sample, "", null))
        assertEquals(sample, TransactionFilter.filter(sample, "   ", null))
    }

    @Test
    fun `search matches merchant case-insensitively`() {
        val result = TransactionFilter.filter(sample, "swig", null)
        assertEquals(listOf("Swiggy"), result.map { it.merchant })
    }

    @Test
    fun `search matches note and category too`() {
        assertEquals(
            listOf("Amazon"),
            TransactionFilter.filter(sample, "GIFT", null).map { it.merchant }
        )
        assertEquals(
            listOf("Swiggy", "Zomato"),
            TransactionFilter.filter(sample, "food", null).map { it.merchant }
        )
    }

    @Test
    fun `every search word must match somewhere`() {
        assertEquals(
            listOf("Swiggy"),
            TransactionFilter.filter(sample, "swiggy dinner", null).map { it.merchant }
        )
        assertTrue(TransactionFilter.filter(sample, "swiggy airport", null).isEmpty())
    }

    @Test
    fun `category filter is exact and combines with search`() {
        assertEquals(
            listOf("Swiggy", "Zomato"),
            TransactionFilter.filter(sample, "", "Food").map { it.merchant }
        )
        assertEquals(
            listOf("Zomato"),
            TransactionFilter.filter(sample, "zom", "Food").map { it.merchant }
        )
        assertTrue(TransactionFilter.filter(sample, "zom", "Travel").isEmpty())
    }

    @Test
    fun `categories present are built-ins in spec order then customs A to Z`() {
        val txs = listOf(
            tx(category = "Zebra club"),
            tx(category = "Travel"),
            tx(category = "Food"),
            tx(category = "Food"),
            tx(category = "Astro")
        )
        assertEquals(
            listOf("Food", "Travel", "Astro", "Zebra club"),
            TransactionFilter.categoriesPresent(txs)
        )
        assertTrue(TransactionFilter.categoriesPresent(emptyList()).isEmpty())
    }
}

class MonthlySummaryTest {

    @Test
    fun `total is debits minus refunds, credits and self-transfers excluded`() {
        val txs = listOf(
            tx(amountPaise = 50000, category = "Food"),
            tx(amountPaise = 10000, category = "Food", direction = Direction.REFUND),
            tx(amountPaise = 99900, category = "Other", direction = Direction.CREDIT),
            tx(amountPaise = 77700, category = "Transfer", direction = Direction.SELF_TRANSFER),
            tx(amountPaise = 20000, category = "Travel")
        )
        val summary = MonthlySummary.summarise(txs, 2026, 12, daysElapsed = 10, IST)
        assertEquals(60000L, summary.totalSpentPaise)
        // Count is every transaction in the month, any direction.
        assertEquals(5, summary.transactionCount)
        assertEquals(6000L, summary.averagePerDayPaise)
    }

    @Test
    fun `only the requested calendar month counts`() {
        val txs = listOf(
            tx(amountPaise = 10000, month = 12, day = 1),
            tx(amountPaise = 20000, month = 11, day = 30),
            tx(amountPaise = 40000, year = 2027, month = 1, day = 1)
        )
        val summary = MonthlySummary.summarise(txs, 2026, 12, daysElapsed = 28, IST)
        assertEquals(10000L, summary.totalSpentPaise)
        assertEquals(1, summary.transactionCount)
    }

    @Test
    fun `breakdown is net per category, highest first, with shares`() {
        val txs = listOf(
            tx(amountPaise = 30000, category = "Food"),
            tx(amountPaise = 10000, category = "Food", direction = Direction.REFUND),
            tx(amountPaise = 60000, category = "Travel"),
            // Fully refunded category nets to zero and is omitted.
            tx(amountPaise = 5000, category = "Shopping"),
            tx(amountPaise = 5000, category = "Shopping", direction = Direction.REFUND)
        )
        val summary = MonthlySummary.summarise(txs, 2026, 12, daysElapsed = 4, IST)
        assertEquals(80000L, summary.totalSpentPaise)
        assertEquals(listOf("Travel", "Food"), summary.byCategory.map { it.category })
        assertEquals(60000L, summary.byCategory[0].netPaise)
        assertEquals(0.75, summary.byCategory[0].shareOfTotal, 0.0001)
        assertEquals(0.25, summary.byCategory[1].shareOfTotal, 0.0001)
        assertEquals("Travel", summary.topCategory?.category)
    }

    @Test
    fun `empty month is all zeros with no top category`() {
        val summary = MonthlySummary.summarise(emptyList(), 2026, 12, daysElapsed = 28, IST)
        assertEquals(0L, summary.totalSpentPaise)
        assertEquals(0, summary.transactionCount)
        assertEquals(0L, summary.averagePerDayPaise)
        assertNull(summary.topCategory)
        assertTrue(summary.byCategory.isEmpty())
    }

    @Test
    fun `days elapsed is clamped so the average never divides by zero`() {
        val txs = listOf(tx(amountPaise = 10000))
        val summary = MonthlySummary.summarise(txs, 2026, 12, daysElapsed = 0, IST)
        assertEquals(10000L, summary.averagePerDayPaise)
    }

    @Test
    fun `refund bigger than spend gives a negative total and no top category`() {
        val txs = listOf(
            tx(amountPaise = 10000, category = "Food", direction = Direction.REFUND)
        )
        val summary = MonthlySummary.summarise(txs, 2026, 12, daysElapsed = 2, IST)
        assertEquals(-10000L, summary.totalSpentPaise)
        assertNull(summary.topCategory)
        assertEquals(-10000L, summary.byCategory.single().netPaise)
    }
}

class BudgetAlertsTest {

    @Test
    fun `no budget means no alert and no percent`() {
        val status = BudgetAlerts.evaluate(spentPaise = 999999, budgetPaise = null)
        assertEquals(BudgetAlert.NONE, status.alert)
        assertNull(status.percentUsed)
        assertNull(status.leftPaise)
        assertEquals(BudgetAlert.NONE, BudgetAlerts.evaluate(100, 0).alert)
    }

    @Test
    fun `below 80 percent is fine`() {
        val status = BudgetAlerts.evaluate(spentPaise = 7999, budgetPaise = 10000)
        assertEquals(BudgetAlert.NONE, status.alert)
        assertEquals(79.9, status.percentUsed!!, 0.0001)
        assertEquals(2001L, status.leftPaise)
    }

    @Test
    fun `exactly 80 percent warns`() {
        val status = BudgetAlerts.evaluate(spentPaise = 8000, budgetPaise = 10000)
        assertEquals(BudgetAlert.WARNING, status.alert)
        assertEquals(80.0, status.percentUsed!!, 0.0001)
        assertEquals(2000L, status.leftPaise)
    }

    @Test
    fun `exactly 100 percent is over, and beyond goes negative on left`() {
        assertEquals(
            BudgetAlert.OVER,
            BudgetAlerts.evaluate(spentPaise = 10000, budgetPaise = 10000).alert
        )
        val over = BudgetAlerts.evaluate(spentPaise = 12500, budgetPaise = 10000)
        assertEquals(BudgetAlert.OVER, over.alert)
        assertEquals(125.0, over.percentUsed!!, 0.0001)
        assertEquals(-2500L, over.leftPaise)
    }

    @Test
    fun `percent keeps one decimal instead of truncating to whole`() {
        // ₹250 of ₹10,000 is 2.5%, not 2% (found on ApkRunner).
        val status = BudgetAlerts.evaluate(spentPaise = 25000, budgetPaise = 1000000)
        assertEquals(2.5, status.percentUsed!!, 0.0001)
    }

    @Test
    fun `negative spend from refunds never alerts`() {
        val status = BudgetAlerts.evaluate(spentPaise = -5000, budgetPaise = 10000)
        assertEquals(BudgetAlert.NONE, status.alert)
        assertEquals(-50.0, status.percentUsed!!, 0.0001)
    }
}

class CsvExportTest {

    @Test
    fun `header plus one plain row`() {
        val csv = CsvExport.toCsv(
            listOf(tx(amountPaise = 25000, merchant = "Swiggy", category = "Food")),
            IST
        )
        assertEquals(
            "date,merchant,category,amount,type,note,source\n" +
                "2026-12-10 12:00:00,Swiggy,Food,250.00,Spent,,MANUAL\n",
            csv
        )
    }

    @Test
    fun `empty export is just the header`() {
        assertEquals(CsvExport.HEADER + "\n", CsvExport.toCsv(emptyList(), IST))
    }

    @Test
    fun `commas quotes and newlines are escaped RFC4180 style`() {
        val csv = CsvExport.toCsv(
            listOf(
                tx(
                    merchant = "Cafe, \"Best\" Coffee",
                    note = "line one\nline two",
                    category = "Food"
                )
            ),
            IST
        )
        val row = csv.lines()[1]
        assertTrue(row.contains("\"Cafe, \"\"Best\"\" Coffee\""))
        assertTrue(csv.contains("\"line one\nline two\""))
        assertEquals("plain", CsvExport.escape("plain"))
        assertEquals("\"a,b\"", CsvExport.escape("a,b"))
    }

    @Test
    fun `amount is decimal rupees and type carries the direction`() {
        val csv = CsvExport.toCsv(
            listOf(
                tx(amountPaise = 49950, direction = Direction.REFUND, source = "SMS"),
                tx(amountPaise = 5, direction = Direction.SELF_TRANSFER)
            ),
            IST
        )
        val lines = csv.trimEnd('\n').lines()
        assertTrue(lines[1].contains(",499.50,Refund,,SMS"))
        assertTrue(lines[2].contains(",0.05,Self-transfer,,MANUAL"))
        assertEquals("1000.00", CsvExport.paiseToDecimal(100000))
        assertEquals("0.00", CsvExport.paiseToDecimal(0))
    }

    @Test
    fun `row order is preserved as given`() {
        val csv = CsvExport.toCsv(
            listOf(tx(merchant = "Newest"), tx(merchant = "Oldest")),
            IST
        )
        val lines = csv.trimEnd('\n').lines()
        assertTrue(lines[1].contains("Newest"))
        assertTrue(lines[2].contains("Oldest"))
    }
}
