package com.jason.trace.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BillSplitTest {

    @Test
    fun `equal split adds up exactly including remainder paise`() {
        val (yours, shares) = BillSplit.equalSplit(10000, listOf("Aditya", "Priya"))
        assertEquals(10000L, yours + shares.sumOf { it.amountPaise })
        // 10000 / 3 = 3333 remainder 1 -> first share gets the extra paisa
        assertEquals(3334L, yours)
        assertEquals(listOf(3333L, 3333L), shares.map { it.amountPaise })
    }

    @Test
    fun `equal split of round amount is even`() {
        val (yours, shares) = BillSplit.equalSplit(90000, listOf("A", "B"))
        assertEquals(30000L, yours)
        assertEquals(listOf(30000L, 30000L), shares.map { it.amountPaise })
    }

    @Test
    fun `custom split leaves the rest as your share`() {
        val (yours, _) = BillSplit.customSplit(
            100000,
            listOf(BillSplit.Share("Aditya", 40000), BillSplit.Share("Priya", 25000))
        )
        assertEquals(35000L, yours)
    }

    @Test
    fun `custom split over total is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            BillSplit.customSplit(10000, listOf(BillSplit.Share("A", 10001)))
        }
    }

    @Test
    fun `balances net unsettled shares per person`() {
        val shares = listOf(
            BillSplit.Share("Aditya", 30000),
            BillSplit.Share("Priya", 20000),
            BillSplit.Share("Aditya", 10000)
        )
        val balances = BillSplit.balances(shares, listOf(false, true, false))
        assertEquals(mapOf("Aditya" to 40000L), balances)
    }

    @Test
    fun `blank names and empty people are rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            BillSplit.equalSplit(10000, emptyList())
        }
        assertThrows(IllegalArgumentException::class.java) {
            BillSplit.equalSplit(10000, listOf(" "))
        }
    }
}
