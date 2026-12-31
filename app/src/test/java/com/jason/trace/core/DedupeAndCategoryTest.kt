package com.jason.trace.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DedupeTest {

    private val t0 = 1_700_000_000_000L

    private fun candidate(
        amount: Long = 25000,
        merchant: String? = "SWIGGY",
        utr: String? = null,
        last4: String? = "1234",
        time: Long = t0,
        direction: Direction = Direction.DEBIT
    ) = DedupeCandidate(amount, merchant, utr, last4, time, direction)

    @Test
    fun `same UTR is duplicate even with different merchant text`() {
        val a = candidate(utr = "345612345678", merchant = "SWIGGY*BANGALORE")
        val b = candidate(utr = "345612345678", merchant = "Swiggy Ltd", time = t0 + 60_000)
        assertEquals(DedupeDecision.DUPLICATE_UTR, Dedupe.decide(a, b))
    }

    @Test
    fun `different UTRs are never duplicates`() {
        val a = candidate(utr = "111111111111")
        val b = candidate(utr = "222222222222", time = t0 + 60_000)
        assertEquals(DedupeDecision.NOT_DUPLICATE, Dedupe.decide(a, b))
    }

    @Test
    fun `same amount merchant within 10 minutes is duplicate`() {
        val a = candidate()
        val b = candidate(merchant = "Swiggy Ltd", time = t0 + 5 * 60_000)
        assertTrue(Dedupe.isDuplicate(a, b))
    }

    @Test
    fun `second coffee an hour later is not duplicate`() {
        val a = candidate()
        val b = candidate(time = t0 + 60 * 60_000)
        assertFalse(Dedupe.isDuplicate(a, b))
    }

    @Test
    fun `different amount is not duplicate`() {
        assertFalse(Dedupe.isDuplicate(candidate(), candidate(amount = 26000)))
    }

    @Test
    fun `different merchant is not duplicate`() {
        assertFalse(Dedupe.isDuplicate(candidate(), candidate(merchant = "ZOMATO")))
    }

    @Test
    fun `missing merchant falls back to account last4`() {
        val a = candidate(merchant = null)
        val b = candidate(merchant = "", time = t0 + 2 * 60_000)
        assertTrue(Dedupe.isDuplicate(a, b))
    }

    @Test
    fun `debit and credit of same amount are not duplicates`() {
        val a = candidate()
        val b = candidate(direction = Direction.CREDIT)
        assertFalse(Dedupe.isDuplicate(a, b))
    }
}

class CategoryTest {

    @Test
    fun `merchant normalisation collapses variants`() {
        assertEquals("Swiggy", Categories.normaliseMerchant("SWIGGY*BANGALORE"))
        assertEquals("Swiggy", Categories.normaliseMerchant("Swiggy Ltd"))
        assertEquals("Amazon", Categories.normaliseMerchant("AMAZON PAY INDIA"))
        assertEquals("Rahul Sharma", Categories.normaliseMerchant("rahul sharma"))
    }

    @Test
    fun `dictionary categorises known merchants`() {
        assertEquals("Food", Categories.categorise("Swiggy"))
        assertEquals("Food", Categories.categorise("ZOMATO"))
        assertEquals("Travel", Categories.categorise("Uber"))
        assertEquals("Shopping", Categories.categorise("Amazon"))
        assertEquals("Recharge & Bills", Categories.categorise("Jio Recharge"))
        assertEquals("Groceries", Categories.categorise("Blinkit"))
        assertEquals("Entertainment", Categories.categorise("Netflix"))
    }

    @Test
    fun `unknown merchant is uncategorised not hidden`() {
        assertEquals(Categories.UNCATEGORISED, Categories.categorise("Some Random Shop"))
        assertEquals(Categories.UNCATEGORISED, Categories.categorise(null))
        assertEquals(Categories.UNCATEGORISED, Categories.categorise(""))
    }

    @Test
    fun `money parsing and formatting`() {
        assertEquals(25000L, Money.parseRupeesToPaise("250"))
        assertEquals(100050L, Money.parseRupeesToPaise("1,000.50"))
        assertEquals(null, Money.parseRupeesToPaise("abc"))
        assertEquals(null, Money.parseRupeesToPaise("0"))
        assertEquals(null, Money.parseRupeesToPaise("-50"))
        assertEquals("499", Money.paiseToEditableText(49900))
        assertEquals("499.50", Money.paiseToEditableText(49950))
    }

    @Test
    fun `categorise from full narration text`() {
        assertEquals("Food", Categories.categoriseFromText("(unknown)", "UPI/123456789012/SWIGGY/order"))
        assertEquals("Groceries", Categories.categoriseFromText("Rahul", "POS BLINKIT BANGALORE"))
        assertEquals("Transfers", Categories.categoriseFromText("Rahul Sharma", "UPI payment to Rahul Sharma"))
        assertEquals("Transfers", Categories.categoriseFromText("(unknown)", "IMPS transfer ref 123456"))
        assertEquals("Other", Categories.categoriseFromText("(unknown)", "Interest credited"))
        assertEquals("Swiggy", Categories.merchantInText("debited UPI SWIGGY BANGALORE"))
    }
}
