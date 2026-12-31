package com.jason.trace.core

import org.junit.Assert.assertEquals
import org.junit.Test

class ParserPaidToTest {
    @Test fun `paid amount to merchant extracts`() {
        val parsed = SmsParser.parse("Paid Rs.95 to BMTC BUS PASS via UPI")
        assertEquals("Bmtc Bus Pass", parsed?.merchant)
        assertEquals("Travel", Categories.categorise(parsed?.merchant))
    }
}
