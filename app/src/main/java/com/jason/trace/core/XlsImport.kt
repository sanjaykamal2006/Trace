package com.jason.trace.core

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TreeMap

/**
 * Pure-Kotlin importer for legacy `.xls` bank statements:
 * 1. Disguised HTML tables exported with `.xls` extension (HDFC, SBI, Canara, etc.)
 * 2. True binary OLE2 / BIFF8 `.xls` workbooks (without Apache POI dependency).
 */
object XlsImport {

    private val oleMagic = byteArrayOf(
        0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(),
        0xA1.toByte(), 0xB1.toByte(), 0x1A, 0xE1.toByte()
    )

    fun isBinaryXls(bytes: ByteArray): Boolean =
        bytes.size >= 512 && bytes.copyOfRange(0, 8).contentEquals(oleMagic)

    fun isHtmlTable(bytes: ByteArray): Boolean {
        val head = CsvImport.decodeText(bytes.copyOfRange(0, minOf(bytes.size, 4096))).lowercase()
        return head.contains("<html") || head.contains("<table") ||
            (head.contains("<tr") && head.contains("<td"))
    }

    fun parse(bytes: ByteArray): CsvImport.Result = when {
        isHtmlTable(bytes) -> parseHtmlTable(CsvImport.decodeText(bytes))
        isBinaryXls(bytes) -> parseBiff8(bytes)
        else -> CsvImport.parse(CsvImport.decodeText(bytes))
    }

    fun parseHtmlTable(html: String): CsvImport.Result {
        val trRegex = Regex("<tr\\b[^>]*>(.*?)</tr>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val tdRegex = Regex("<t[dh]\\b[^>]*>(.*?)</t[dh]>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val tagRegex = Regex("<[^>]+>")
        val rows = mutableListOf<List<String>>()
        for (tr in trRegex.findAll(html)) {
            val cells = tdRegex.findAll(tr.groupValues[1]).map { td ->
                decodeHtml(tagRegex.replace(td.groupValues[1], " "))
                    .replace(Regex("\\s+"), " ").trim()
            }.toList()
            if (cells.isNotEmpty() && cells.any { it.isNotBlank() }) rows += cells
        }
        if (rows.isEmpty()) return CsvImport.Result(emptyList(), 0, "no HTML table rows found")
        val csv = rows.joinToString("\n") { row ->
            row.joinToString(",") { cell -> "\"" + cell.replace("\"", "\"\"") + "\"" }
        }
        return CsvImport.parse(csv)
    }

    private fun decodeHtml(s: String): String {
        var r = s.replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
        r = Regex("&#(\\d+);").replace(r) {
            it.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: it.value
        }
        r = Regex("&#[xX]([0-9A-Fa-f]+);").replace(r) {
            it.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: it.value
        }
        return r
    }

    private fun parseBiff8(bytes: ByteArray): CsvImport.Result {
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val sectorShift = buf.getShort(0x1E).toInt() and 0xFFFF
        val sectorSize = if (sectorShift in 9..12) 1 shl sectorShift else 512
        val firstDirSector = buf.getInt(0x30)
        val difat = mutableListOf<Int>()
        for (i in 0 until 109) {
            val sec = buf.getInt(0x4C + i * 4)
            if (sec >= 0) difat += sec
        }
        fun sectorOffset(sec: Int): Int = 512 + sec * sectorSize
        val fat = mutableListOf<Int>()
        for (fatSec in difat) {
            val off = sectorOffset(fatSec)
            if (off < 0 || off + sectorSize > bytes.size) break
            for (i in 0 until sectorSize / 4) fat += buf.getInt(off + i * 4)
        }
        fun readStream(startSec: Int, maxSize: Int = 20 * 1024 * 1024): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            var cur = startSec
            val visited = HashSet<Int>()
            while (cur >= 0 && cur < fat.size && visited.add(cur) && out.size() < maxSize) {
                val off = sectorOffset(cur)
                if (off < 0 || off + sectorSize > bytes.size) break
                out.write(bytes, off, sectorSize)
                cur = fat[cur]
            }
            return out.toByteArray()
        }

        val dirBytes = readStream(firstDirSector)
        var workbookStart = -1
        var workbookSize = 0
        for (off in 0 until dirBytes.size - 127 step 128) {
            val nameLen = ((dirBytes[off + 64].toInt() and 0xFF) or ((dirBytes[off + 65].toInt() and 0xFF) shl 8))
            if (nameLen < 2 || nameLen > 64) continue
            val name = String(dirBytes, off, (nameLen - 2).coerceAtLeast(0), Charsets.UTF_16LE)
            if (name.equals("Workbook", ignoreCase = true) || name.equals("Book", ignoreCase = true)) {
                val dbuf = ByteBuffer.wrap(dirBytes, off, 128).order(ByteOrder.LITTLE_ENDIAN)
                workbookStart = dbuf.getInt(116)
                workbookSize = dbuf.getInt(120)
                break
            }
        }
        if (workbookStart < 0) return CsvImport.Result(emptyList(), 0, "no Excel workbook stream found")
        val wb = readStream(workbookStart).let {
            if (workbookSize in 1 until it.size) it.copyOfRange(0, workbookSize) else it
        }

        // Collect BIFF8 records; merge SST + immediate CONTINUE records.
        val sst = mutableListOf<String>()
        val cellRows = TreeMap<Int, TreeMap<Int, String>>()
        val wbuf = ByteBuffer.wrap(wb).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 0
        var bofDepth = 0
        while (pos + 4 <= wb.size) {
            val recType = wbuf.getShort(pos).toInt() and 0xFFFF
            val recLen = wbuf.getShort(pos + 2).toInt() and 0xFFFF
            pos += 4
            if (pos + recLen > wb.size) break

            when (recType) {
                0x0809 -> bofDepth++ // BOF
                0x000A -> if (bofDepth > 0) bofDepth-- // EOF
                0x00FC -> { // SST
                    // Collect any immediately following CONTINUE (0x003C) records
                    val chunks = mutableListOf<ByteArray>()
                    chunks += wb.copyOfRange(pos, pos + recLen)
                    var look = pos + recLen
                    while (look + 4 <= wb.size) {
                        val nextType = wbuf.getShort(look).toInt() and 0xFFFF
                        val nextLen = wbuf.getShort(look + 2).toInt() and 0xFFFF
                        if (nextType != 0x003C || look + 4 + nextLen > wb.size) break
                        chunks += wb.copyOfRange(look + 4, look + 4 + nextLen)
                        look += 4 + nextLen
                    }
                    parseSstChunks(chunks, sst)
                    pos = look
                    continue
                }
                0x00FD -> if (recLen >= 10) { // LABELSST
                    val r = wbuf.getShort(pos).toInt() and 0xFFFF
                    val c = wbuf.getShort(pos + 2).toInt() and 0xFFFF
                    val idx = wbuf.getInt(pos + 6)
                    cellRows.getOrPut(r) { TreeMap() }[c] = sst.getOrElse(idx) { "" }
                }
                0x0204 -> if (recLen >= 8) { // LABEL
                    val r = wbuf.getShort(pos).toInt() and 0xFFFF
                    val c = wbuf.getShort(pos + 2).toInt() and 0xFFFF
                    val len = wbuf.getShort(pos + 6).toInt() and 0xFFFF
                    val text = if (pos + 9 + len <= wb.size) {
                        String(wb, pos + 9, minOf(len, recLen - 9), Charsets.ISO_8859_1)
                    } else ""
                    cellRows.getOrPut(r) { TreeMap() }[c] = text
                }
                0x0203 -> if (recLen >= 14) { // NUMBER
                    val r = wbuf.getShort(pos).toInt() and 0xFFFF
                    val c = wbuf.getShort(pos + 2).toInt() and 0xFFFF
                    val v = wbuf.getDouble(pos + 6)
                    cellRows.getOrPut(r) { TreeMap() }[c] = formatDouble(v)
                }
                0x027E -> if (recLen >= 10) { // RK
                    val r = wbuf.getShort(pos).toInt() and 0xFFFF
                    val c = wbuf.getShort(pos + 2).toInt() and 0xFFFF
                    val rk = wbuf.getInt(pos + 6)
                    cellRows.getOrPut(r) { TreeMap() }[c] = formatDouble(decodeRk(rk))
                }
                0x00BD -> if (recLen >= 6) { // MULRK
                    val r = wbuf.getShort(pos).toInt() and 0xFFFF
                    val cFirst = wbuf.getShort(pos + 2).toInt() and 0xFFFF
                    val count = (recLen - 6) / 6
                    for (i in 0 until count) {
                        val rk = wbuf.getInt(pos + 4 + i * 6 + 2)
                        cellRows.getOrPut(r) { TreeMap() }[cFirst + i] = formatDouble(decodeRk(rk))
                    }
                }
            }
            pos += recLen
        }
        if (cellRows.isEmpty()) return CsvImport.Result(emptyList(), 0, "no rows decoded from .xls")
        val rawRows = cellRows.values.map { rowMap ->
            val maxCol = rowMap.keys.maxOrNull() ?: 0
            (0..maxCol).map { rowMap[it] ?: "" }
        }
        val headerIndex = rawRows.take(120).indexOfFirst { row ->
            row.any { it.contains("date", ignoreCase = true) } && row.any {
                it.contains("debit", true) || it.contains("credit", true) ||
                    it.contains("amount", true) || it.contains("narration", true) ||
                    it.contains("description", true) || it.contains("particulars", true) ||
                    it.contains("withdrawal", true) || it.contains("deposit", true)
            }
        }
        val dateCol = if (headerIndex >= 0) {
            rawRows[headerIndex].indexOfFirst { it.contains("date", ignoreCase = true) }
        } else -1
        val normalizedRows = if (dateCol >= 0) {
            rawRows.mapIndexed { ri, row ->
                if (ri <= headerIndex) row else row.mapIndexed { ci, cell ->
                    if (ci == dateCol) maybeExcelDate(cell) else cell
                }
            }
        } else rawRows

        val csv = normalizedRows.joinToString("\n") { row ->
            row.joinToString(",") { cell -> "\"" + cell.replace("\"", "\"\"") + "\"" }
        }
        return CsvImport.parse(csv)
    }

    private fun parseSstChunks(chunks: List<ByteArray>, out: MutableList<String>) {
        if (chunks.isEmpty() || chunks[0].size < 8) return
        val first = ByteBuffer.wrap(chunks[0]).order(ByteOrder.LITTLE_ENDIAN)
        val uniqueCount = first.getInt(4).coerceIn(0, 200_000)
        var chunkIdx = 0
        var off = 8

        fun ensureBytes(need: Int): Boolean {
            while (off >= chunks[chunkIdx].size) {
                chunkIdx++
                off = 0
                if (chunkIdx >= chunks.size) return false
            }
            return chunks[chunkIdx].size - off >= need
        }
        fun readU8(): Int {
            if (!ensureBytes(1)) return -1
            return chunks[chunkIdx][off++].toInt() and 0xFF
        }
        fun readU16(): Int {
            val b0 = readU8()
            val b1 = readU8()
            if (b0 < 0 || b1 < 0) return -1
            return b0 or (b1 shl 8)
        }
        fun readS32(): Int {
            val l = readU16()
            val h = readU16()
            if (l < 0 || h < 0) return 0
            return l or (h shl 16)
        }
        fun skip(count: Int) {
            var rem = count
            while (rem > 0 && chunkIdx < chunks.size) {
                val avail = chunks[chunkIdx].size - off
                if (avail <= 0) {
                    chunkIdx++
                    off = 0
                    continue
                }
                val take = minOf(rem, avail)
                off += take
                rem -= take
            }
        }

        for (i in 0 until uniqueCount) {
            val charCount = readU16()
            val flags = readU8()
            if (charCount < 0 || flags < 0) break
            var highByte = (flags and 0x01) != 0
            val hasExt = (flags and 0x04) != 0
            val hasRich = (flags and 0x08) != 0
            val richRuns = if (hasRich) readU16().coerceAtLeast(0) else 0
            val extLen = if (hasExt) readS32().coerceAtLeast(0) else 0

            val sb = StringBuilder(charCount)
            var remaining = charCount
            while (remaining > 0 && chunkIdx < chunks.size) {
                if (off >= chunks[chunkIdx].size) {
                    chunkIdx++
                    off = 0
                    if (chunkIdx >= chunks.size) break
                    val contFlag = chunks[chunkIdx][off++].toInt() and 0xFF
                    highByte = (contFlag and 0x01) != 0
                    continue
                }
                val avail = chunks[chunkIdx].size - off
                val charSize = if (highByte) 2 else 1
                val charsCanRead = minOf(remaining, avail / charSize)
                if (charsCanRead <= 0) {
                    chunkIdx++
                    off = 0
                    continue
                }
                val byteLen = charsCanRead * charSize
                sb.append(
                    String(
                        chunks[chunkIdx], off, byteLen,
                        if (highByte) Charsets.UTF_16LE else Charsets.ISO_8859_1
                    )
                )
                off += byteLen
                remaining -= charsCanRead
            }
            if (richRuns > 0) skip(richRuns * 4)
            if (extLen > 0) skip(extLen)
            out += sb.toString()
        }
    }

    private fun decodeRk(rk: Int): Double {
        val intValue = (rk and 0x02) != 0
        val div100 = (rk and 0x01) != 0
        val raw = if (intValue) {
            (rk shr 2).toDouble()
        } else {
            val bits = (rk.toLong() and 0xFFFFFFFCL) shl 32
            java.lang.Double.longBitsToDouble(bits)
        }
        return if (div100) raw / 100.0 else raw
    }

    private fun formatDouble(v: Double): String {
        val longVal = v.toLong()
        return if (v == longVal.toDouble()) longVal.toString()
        else String.format(Locale.US, "%.2f", v)
    }

    private fun maybeExcelDate(raw: String): String {
        val number = raw.toDoubleOrNull() ?: return raw
        if (number < 30000 || number > 60000) return raw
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
}
