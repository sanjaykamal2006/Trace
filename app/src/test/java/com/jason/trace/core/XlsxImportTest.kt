package com.jason.trace.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class XlsxImportTest {

    private fun xlsx(): ByteArray {
        val shared = """<?xml version="1.0"?><sst>
            <si><t>Date</t></si><si><t>Narration</t></si>
            <si><t>Debit</t></si><si><t>Credit</t></si>
            <si><t>UPI/SWIGGY</t></si><si><t>NEFT SALARY</t></si>
        </sst>"""
        // Excel serial 45658 = 2025-01-01
        val sheet = """<?xml version="1.0"?><worksheet><sheetData>
            <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c>
            <c r="C1" t="s"><v>2</v></c><c r="D1" t="s"><v>3</v></c></row>
            <row r="2"><c r="A2"><v>45658</v></c><c r="B2" t="s"><v>4</v></c>
            <c r="C2"><v>250.00</v></c></row>
            <row r="3"><c r="A3"><v>45659</v></c><c r="B3" t="s"><v>5</v></c>
            <c r="D3"><v>50000</v></c></row>
        </sheetData></worksheet>"""
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("xl/sharedStrings.xml"))
            zip.write(shared.toByteArray()); zip.closeEntry()
            zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            zip.write(sheet.toByteArray()); zip.closeEntry()
        }
        return out.toByteArray()
    }

    @Test
    fun parsesBankStatementXlsx() {
        val result = XlsxImport.parse(xlsx())
        assertEquals(2, result.rows.size)
        assertEquals(25000L, result.rows[0].amountPaise)
        assertEquals(Direction.DEBIT, result.rows[0].direction)
        assertEquals(5000000L, result.rows[1].amountPaise)
        assertEquals(Direction.CREDIT, result.rows[1].direction)
    }
}
