package com.jason.trace.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class FilterMemoryTest {

    private fun tx(
        merchant: String, amount: Long, ts: Long,
        mode: String? = null, source: String = "SMS",
        category: String = "Food"
    ) = TxSnapshot(amount, merchant, category, Direction.DEBIT, ts, "", source, mode)

    @Test
    fun `date amount and mode filters combine`() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 28, 12, 0, 0)
        }.timeInMillis
        val day = 24L * 60 * 60 * 1000
        val list = listOf(
            tx("Swiggy", 25000, now, mode = "Google Pay"),
            tx("Zomato", 90000, now - day, mode = "PhonePe"),
            tx("Old", 10000, now - 100 * day, mode = "Google Pay")
        )
        val (from, to) = TransactionFilter.dateRange(
            TransactionFilter.DatePreset.LAST_90_DAYS, now
        )
        val result = TransactionFilter.filter(
            list, "", null,
            fromMillis = from, toMillis = to,
            minPaise = 20000, maxPaise = 50000,
            mode = "Google Pay"
        )
        assertEquals(listOf("Swiggy"), result.map { it.merchant })
    }

    @Test
    fun `this month range starts on the first`() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 28, 12, 0, 0)
        }.timeInMillis
        val (from, _) = TransactionFilter.dateRange(
            TransactionFilter.DatePreset.THIS_MONTH, now
        )
        val cal = Calendar.getInstance().apply { timeInMillis = from!! }
        assertEquals(1, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(Calendar.DECEMBER, cal.get(Calendar.MONTH))
    }

    @Test
    fun `merchant memory key normalises names`() {
        assertEquals(
            MerchantMemory.keyFor("SWIGGY*ORDER"),
            MerchantMemory.keyFor("Swiggy Order")
        )
    }
}
