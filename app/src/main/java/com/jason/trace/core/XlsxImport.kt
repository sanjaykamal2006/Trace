package com.jason.trace.core

import java.io.ByteArrayInputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.zip.ZipInputStream

/**
 * Bank-statement XLSX import (Jason, 2026-12-29: banks give
 * statements as .xlsx/.csv). An .xlsx is a zip of XML; this reads
 * shared strings + the first worksheet with plain string parsing
 * (no Apache POI dependency, works offline), converts rows to CSV
 * text and reuses CsvImport's flexible header/date/amount logic.
 * Excel serial dates become yyyy-MM-dd.
 */
object XlsxImport {

    fun isXlsx(bytes: ByteArray): Boolean =
        bytes.size > 4 && bytes[0] == 'P'.code.toByte() &&
            bytes[1] == 'K'.code.toByte()

    fun parse(bytes: ByteArray): CsvImport.Result {
        val entries = mutableMapOf<String, String>()
        var entryCount = 0
        var totalBytes = 0
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null && entryCount < 200 && totalBytes <= 40 * 1024 * 1024) {
                entryCount++
                val name = entry.name
                if (name == "xl/sharedStrings.xml" ||
                    name.startsWith("xl/worksheets/sheet")
                ) {
                    // Streamed 20MB decompressed cap per entry:
                    // a zip bomb drops oversized, never crashes.
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0
                    var n = zip.read(buf)
                    while (n > 0) {
                        total += n
                        if (total > 20 * 1024 * 1024) break
                        out.write(buf, 0, n)
                        n = zip.read(buf)
                    }
                    totalBytes += total
                    if (total <= 20 * 1024 * 1024 && totalBytes <= 40 * 1024 * 1024) {
                        entries[name] =
                            out.toByteArray().toString(Charsets.UTF_8)
                    }
                }
                entry = zip.nextEntry
            }
        }
        val shared = parseSharedStrings(entries["xl/sharedStrings.xml"] ?: "")
        val sheetNames = entries.keys
            .filter { it.startsWith("xl/worksheets/sheet") }
            .sorted()
        if (sheetNames.isEmpty()) return CsvImport.Result(emptyList(), 0)

        var fallback: CsvImport.Result? = null
        for (sheetName in sheetNames) {
            val rawRows = parseSheet(entries[sheetName] ?: "", shared)
            if (rawRows.isEmpty()) continue
            val headerIndex = rawRows.take(120).indexOfFirst { row ->
                row.any { it.contains("date", ignoreCase = true) } && row.any {
                    it.contains("debit", true) || it.contains("credit", true) ||
                        it.contains("amount", true) || it.contains("narration", true) ||
                        it.contains("description", true) || it.contains("particulars", true) ||
                        it.contains("withdrawal", true) || it.contains("deposit", true)
                }
            }
            val dateCol = if (headerIndex >= 0) {
                rawRows[headerIndex]
                    .indexOfFirst { it.contains("date", ignoreCase = true) }
            } else -1
            val rows = if (dateCol >= 0) {
                rawRows.mapIndexed { rowIndex, row ->
                    if (rowIndex <= headerIndex) row else row.mapIndexed { col, cell ->
                        if (col == dateCol) maybeExcelDate(cell) else cell
                    }
                }
            } else rawRows
            if (rows.isEmpty()) continue
            val csv = rows.joinToString("\n") { row ->
                row.joinToString(",") { cell ->
                    "\"" + cell.replace("\"", "\"\"") + "\""
                }
            }
            val parsed = CsvImport.parse(csv)
            if (parsed.rows.isNotEmpty()) return parsed
            if (fallback == null) fallback = parsed
        }
        return fallback ?: CsvImport.Result(emptyList(), 0)
    }

    private fun parseSharedStrings(xml: String): List<String> {
        if (xml.isEmpty()) return emptyList()
        val items = mutableListOf<String>()
        val siRegex = Regex("<si>(.*?)</si>", RegexOption.DOT_MATCHES_ALL)
        val tRegex = Regex("<t[^>]*>(.*?)</t>", RegexOption.DOT_MATCHES_ALL)
        siRegex.findAll(xml).forEach { si ->
            items.add(
                tRegex.findAll(si.groupValues[1])
                    .joinToString("") { unescape(it.groupValues[1]) }
            )
        }
        return items
    }

    private fun parseSheet(xml: String, shared: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val rowRegex = Regex("<row[^>]*>(.*?)</row>", RegexOption.DOT_MATCHES_ALL)
        val cellRegex = Regex(
            "<c\\s+r=\"([A-Z]+)[0-9]+\"([^>]*)>(.*?)</c>",
            RegexOption.DOT_MATCHES_ALL
        )
        val valueRegex = Regex("<v>(.*?)</v>", RegexOption.DOT_MATCHES_ALL)
        val inlineRegex = Regex("<t[^>]*>(.*?)</t>", RegexOption.DOT_MATCHES_ALL)
        rowRegex.findAll(xml).forEach { rowMatch ->
            val cells = sortedMapOf<Int, String>()
            cellRegex.findAll(rowMatch.groupValues[1]).forEach { cell ->
                val col = columnIndex(cell.groupValues[1])
                val attrs = cell.groupValues[2]
                val inner = cell.groupValues[3]
                val raw = valueRegex.find(inner)?.groupValues?.get(1)
                val value = when {
                    attrs.contains("t=\"s\"") ->
                        raw?.toIntOrNull()?.let { shared.getOrNull(it) } ?: ""
                    attrs.contains("t=\"inlineStr\"") ->
                        inlineRegex.findAll(inner)
                            .joinToString("") { unescape(it.groupValues[1]) }
                    raw == null -> ""
                    else -> raw
                }
                cells[col] = value
            }
            if (cells.isNotEmpty()) {
                val max = cells.keys.max()
                rows.add((0..max).map { cells[it] ?: "" })
            }
        }
        return rows
    }

    private fun columnIndex(letters: String): Int {
        var index = 0
        for (c in letters) index = index * 26 + (c - 'A' + 1)
        return index - 1
    }

    /** Excel serial dates (days since 1899-12-30) in a plausible
     *  statement range become yyyy-MM-dd; amounts stay as-is. The
     *  header row decides which column is the date, and CsvImport
     *  only parses dates from that column, so converting a large
     *  amount in another column is harmless. */
    private fun maybeExcelDate(raw: String): String {
        val number = raw.toDoubleOrNull() ?: return unescape(raw)
        if (number < 30000 || number > 60000) {
            return raw
        }
        val wholeDays = number.toInt()
        val fracMillis = ((number - wholeDays) * 86_400_000.0).toInt().coerceAtLeast(0)
        val cal = Calendar.getInstance().apply {
            set(1899, Calendar.DECEMBER, 30, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, wholeDays)
            if (fracMillis > 0) add(Calendar.MILLISECOND, fracMillis)
        }
        val fmt = if (fracMillis > 0) "yyyy-MM-dd HH:mm:ss" else "yyyy-MM-dd"
        return SimpleDateFormat(fmt, Locale.US).format(cal.time)
    }

    private fun unescape(text: String): String {
        var result = text
            .replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&apos;", "'")
        // Numeric entities: Slice statements write dates as
        // "01 Dec '26" with the apostrophe as &#39; in the XML.
        // Without decoding it, every date was unreadable and all
        // 94 rows were skipped.
        result = Regex("&#(\\d+);").replace(result) {
            it.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: it.value
        }
        result = Regex("&#[xX]([0-9A-Fa-f]+);").replace(result) {
            it.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: it.value
        }
        return result.replace("&amp;", "&")
    }
}
