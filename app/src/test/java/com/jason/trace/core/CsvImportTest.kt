package com.jason.trace.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvImportTest {

    @Test
    fun `trace style export imports back`() {
        val csv = """
            Date,Merchant,Category,Type,Amount (INR),Note
            2026-12-05,Swiggy,Food,Debit,250.00,Lunch
            2026-12-06,Amazon,Shopping,Refund,499.00,
        """.trimIndent()
        val result = CsvImport.parse(csv)
        assertEquals(2, result.rows.size)
        assertEquals(0, result.skipped)
        assertEquals(25000L, result.rows[0].amountPaise)
        assertEquals(Direction.DEBIT, result.rows[0].direction)
        assertEquals(Direction.REFUND, result.rows[1].direction)
    }

    @Test
    fun `bank statement debit credit columns`() {
        val csv = """
            Date,Narration,Debit,Credit
            05/12/2026,UPI/SWIGGY,250.00,
            06/12/2026,SALARY,,50000.00
        """.trimIndent()
        val result = CsvImport.parse(csv)
        assertEquals(2, result.rows.size)
        assertEquals(Direction.DEBIT, result.rows[0].direction)
        assertEquals(Direction.CREDIT, result.rows[1].direction)
        assertEquals(5000000L, result.rows[1].amountPaise)
    }

    @Test
    fun `quoted commas and bad rows`() {
        val csv = """
            Date,Merchant,Amount
            2026-12-05,"Cafe, MG Road",-350
            not-a-date,Swiggy,-250
            2026-12-07,Blinkit,abc
        """.trimIndent()
        val result = CsvImport.parse(csv)
        assertEquals(1, result.rows.size)
        assertEquals(2, result.skipped)
        assertEquals("Cafe Mg Road", result.rows[0].merchant)
        assertEquals(Direction.DEBIT, result.rows[0].direction)
    }

    @Test
    fun `bank statement with preamble rows maps columns correctly`() {
        val csv = """
            Account Statement
            Account Holder,JASON
            Account Number,XXXX1234
            Statement Period,01/12/2026 to 29/12/2026
            Date,Narration,Debit,Credit,Balance
            28/12/2026,Upi-debit-123456789012-SWIGGY,250.00,,4750.00
            28/12/2026,Upi-credit-123456789013-RAHUL,,500.00,5250.00
            29/12/2026,Interest Cr. For 28-dec-2026,,1.69,5251.69
            29/12/2026,Fund Transfer-credit-ref 631234567890,,2000.00,7251.69
        """.trimIndent()
        val result = CsvImport.parse(csv)
        assertEquals(4, result.rows.size)
        assertEquals(25000L, result.rows[0].amountPaise)
        assertEquals(Direction.DEBIT, result.rows[0].direction)
        assertEquals("Swiggy", result.rows[0].merchant)
        assertEquals(Direction.CREDIT, result.rows[1].direction)
        assertEquals(169L, result.rows[2].amountPaise)
        assertEquals(200000L, result.rows[3].amountPaise)
        // Real date, not epoch
        assertTrue(result.rows[0].timestampMillis > 946_684_800_000L)
    }

    @Test
    fun `garbage rows are skipped not imported`() {
        val csv = """
            Date,Narration,Debit,Credit
            0,Upi-debit-123456789012-OLA,2026122939967474200,
            28/12/2026,Upi-debit-123456789012-OLA,80.00,
        """.trimIndent()
        val result = CsvImport.parse(csv)
        assertEquals(1, result.rows.size)
        assertEquals(8000L, result.rows[0].amountPaise)
    }

    @Test
    fun `excel serial dates in date column import`() {
        // XLSX statements store dates as serials (46020 = 1 Jan
        // 2026, fractional = time). All 94 of Jason's rows were
        // skipped as unreadable date before this.
        val csv = """
            Account Statement
            Date,Narration,Debit,Credit
            46020,UPI/SWIGGY,250.00,
            46020.5,SALARY,,50000.00
        """.trimIndent()
        val result = CsvImport.parse(csv)
        assertEquals(2, result.rows.size)
        assertEquals(0, result.skipped)
        assertEquals(25000L, result.rows[0].amountPaise)
        assertTrue(result.rows[0].timestampMillis > 1_735_689_600_000L)
    }

    @Test
    fun `slice statement format imports`() {
        // Slice XLSX structure (synthetic values): preamble rows,
        // header DATE/DETAILS/REF NO./TRANSACTION TYPE/DEBIT/
        // CREDIT/BALANCE, dates like "01 Dec '26".
        val csv = """
            Customer ID,123456789012,Account,SAVINGS
            Phone,1234567890,A/C Number,123456789012345
            DATE,DETAILS,REF NO.,TRANSACTION TYPE,DEBIT,CREDIT,BALANCE
            01 Dec '26,Interest Cr. For 30-nov-2026,1234567890123456,CREDIT,,1.69,1001.69
            02 Dec '26,Upi-debit-123456789012-SWIGGY,12345678901234567,DEBIT,250.00,,751.69
        """.trimIndent()
        val result = CsvImport.parse(csv)
        assertEquals(2, result.rows.size)
        assertEquals(0, result.skipped)
        assertEquals(169L, result.rows[0].amountPaise)
        assertEquals(Direction.CREDIT, result.rows[0].direction)
        assertEquals(25000L, result.rows[1].amountPaise)
        assertEquals(Direction.DEBIT, result.rows[1].direction)
        assertEquals("Swiggy", result.rows[1].merchant)
    }

    @Test
    fun `slice style statement imports`() {
        val csv = """
            Customer ID,123,Account,SAVINGS
            DATE,DETAILS,REF NO.,TRANSACTION TYPE,DEBIT,CREDIT,BALANCE
            01 Dec '26,Interest Cr. for 30-Nov-2026,123,CREDIT,,0.15,1024.70
            01 Dec '26,UPI-Debit-111343133147-SWIGGY,124,DEBIT,80,,947.70
        """.trimIndent()
        val result = CsvImport.parse(csv)
        assertEquals(2, result.rows.size)
        assertEquals(Direction.CREDIT, result.rows[0].direction)
        assertEquals(8000L, result.rows[1].amountPaise)
        assertEquals(Direction.DEBIT, result.rows[1].direction)
    }

    @Test
    fun `generic narration shapes categorise`() {
        val csv = """
            Date,Narration,Debit,Credit
            01/12/2026,UPI/P2M/123456789012/SWIGGY,250,
            02/12/2026,NEFT-REF123456-RAHUL SHARMA,500,
            03/12/2026,POS 1234 DMART,700,
            04/12/2026,Interest Cr,,1.50
        """.trimIndent()
        val result = CsvImport.parse(csv)
        assertEquals(4, result.rows.size)
        assertEquals("Food", result.rows[0].category)
        assertEquals("Transfers", result.rows[1].category)
        assertEquals("Groceries", result.rows[2].category)
        assertEquals("Other", result.rows[3].category)
    }
}
