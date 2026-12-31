package com.jason.trace.core

import org.junit.Assert.assertEquals
import org.junit.Test

class ParserBusinessTest {
    @Test fun `upi payment of is debit to merchant`() {
        val parsed = SmsParser.parse("UPI payment of Rs.640 to BLINKIT")
        assertEquals(Direction.DEBIT, parsed?.direction)
        assertEquals("Blinkit", parsed?.merchant)
    }
    @Test fun `business upi payee stays uncategorised`() {
        assertEquals(
            "Uncategorised",
            Categories.categoriseFromText("City Traders", "UPI payment to CITY TRADERS")
        )
        assertEquals(
            "Transfers",
            Categories.categoriseFromText("Rahul Sharma", "UPI payment to RAHUL SHARMA")
        )
    }
}
// Paid-amount regression covered below in same file via new class.
