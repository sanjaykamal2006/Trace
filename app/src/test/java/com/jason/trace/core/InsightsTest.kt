package com.jason.trace.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class InsightsTest {

    private fun ts(year: Int, month: Int, day: Int): Long =
        Calendar.getInstance().apply {
            set(year, month - 1, day, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun tx(merchant: String, amount: Long, at: Long) =
        TxSnapshot(amount, merchant, "Food", Direction.DEBIT, at)

    @Test
    fun `top merchants ranked by net spend`() {
        val list = listOf(
            tx("Swiggy", 25000, ts(2026, 12, 5)),
            tx("Swiggy", 30000, ts(2026, 12, 9)),
            tx("Zomato", 40000, ts(2026, 12, 10)),
            tx("Old", 99900, ts(2026, 11, 10))
        )
        val top = Insights.topMerchants(list, 2026, 12)
        assertEquals("Swiggy", top.first().merchant)
        assertEquals(55000L, top.first().netPaise)
        assertEquals(2, top.first().count)
    }

    @Test
    fun `month over month percent`() {
        val list = listOf(
            tx("A", 100000, ts(2026, 11, 5)),
            tx("A", 150000, ts(2026, 12, 5))
        )
        assertEquals(50.0, Insights.monthOverMonthPercent(list, 2026, 12)!!, 0.01)
        assertNull(Insights.monthOverMonthPercent(list, 2026, 11))
    }

    @Test
    fun `recurring subscription detected across three months`() {
        val list = listOf(
            tx("Netflix", 64900, ts(2026, 10, 3)),
            tx("Netflix", 64900, ts(2026, 11, 3)),
            tx("Netflix", 64900, ts(2026, 12, 3)),
            tx("Swiggy", 25000, ts(2026, 12, 4)),
            tx("Swiggy", 30000, ts(2026, 12, 5)),
            tx("Swiggy", 20000, ts(2026, 12, 6))
        )
        val recurring = Insights.recurring(list)
        assertEquals(1, recurring.size)
        assertEquals("Netflix", recurring.first().merchant)
        assertTrue(recurring.first().monthsSeen >= 3)
    }
}
