package com.jason.trace.core

import org.junit.Assert.assertEquals
import org.junit.Test

class StatementDirectionTest {
    @Test fun `accounting negative is debit`() {
        val csv = "Date,Description,Amount\n01/12/2026,SWIGGY,(250.00)\n02/12/2026,SALARY,5000.00 Cr\n03/12/2026,OLA,180.00 Dr"
        val rows = CsvImport.parse(csv).rows
        assertEquals(Direction.DEBIT, rows[0].direction)
        assertEquals(Direction.CREDIT, rows[1].direction)
        assertEquals(Direction.DEBIT, rows[2].direction)
    }
}
