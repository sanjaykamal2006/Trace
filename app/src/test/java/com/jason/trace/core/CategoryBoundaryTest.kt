package com.jason.trace.core

import org.junit.Assert.assertEquals
import org.junit.Test

class CategoryBoundaryTest {
    @Test fun `short keyword needs word boundary`() {
        assertEquals("Uncategorised", Categories.categorise("GOLAM TEA STALL"))
        assertEquals("Travel", Categories.categorise("OLA CABS"))
        assertEquals("Food", Categories.categorise("SWIGGYBANGALORE"))
    }
    @Test fun `ambiguous keywords narrowed`() {
        assertEquals("Shopping", Categories.categorise("APPLE STORE"))
        assertEquals("Entertainment", Categories.categorise("APPLE.COM/BILL"))
        assertEquals("Recharge & Bills", Categories.categorise("INDANE LPG"))
        assertEquals("Recharge & Bills", Categories.categorise("WATER BILL"))
        assertEquals("Travel", Categories.categorise("HOTEL BOOKING"))
        assertEquals("Uncategorised", Categories.categorise("FRESH"))
    }
}
// (parser case in SmsParserTest additions below)
