package com.jason.trace.core

import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Slice 11 (recommended extra): CSV import, for bank-statement
 * exports and for moving from another tracker. Flexible headers:
 * date, merchant/description, amount (signed or debit/credit
 * columns), category, type. Bad rows are skipped and counted,
 * never guessed.
 */
object CsvImport {

    data class Row(
        val amountPaise: Long,
        val merchant: String,
        val category: String,
        val direction: Direction,
        val timestampMillis: Long,
        val note: String,
        val utr: String? = null
    )

    data class Result(val rows: List<Row>, val skipped: Int, val skipReason: String = "")

    private val dateFormats = listOf(
        "yyyy-MM-dd", "dd/MM/yyyy", "dd-MM-yyyy", "MM/dd/yyyy",
        "dd MMM yyyy", "yyyy/MM/dd", "dd-MMM-yy", "dd/MM/yy", "dd-MMM-yyyy", "dd.MM.yyyy",
        // Slice statement dates: "01 Dec '26"
        "dd MMM ''yy", "dd MMM yy", "dd-MMM-''yy",
        "dd MMM yyyy, hh:mm a", "dd MMM yyyy hh:mm a", "yyyy-MM-dd HH:mm:ss",
        "dd/MM/yyyy HH:mm", "dd-MM-yyyy HH:mm", "MMM dd, yyyy", "dd-MMM-yyyy HH:mm", "dd MMM ''yy", "dd-MMM-''yy", "MMM dd ''yy"
    )

    /** Decodes UTF-16LE/BE BOM, UTF-8, or Windows-1252 CSV bytes safely. */
    fun decodeText(bytes: ByteArray): String {
        if (bytes.size >= 2) {
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
                return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            }
            if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
                return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            }
        }
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        return try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
            decoder.decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        } catch (_: Exception) {
            String(bytes, java.nio.charset.Charset.forName("windows-1252"))
        }
    }

    fun parse(csv: String): Result {
        val cleanedCsv = csv.trimStart('\uFEFF')
        val lines = splitLines(cleanedCsv).filter { it.isNotBlank() }
        if (lines.isEmpty()) return Result(emptyList(), 0)
        val delimiter = detectDelimiter(lines)
        // Bank statements have preamble rows (account holder, account
        // number, period) before the real header. Find the header
        // row: contains a date column plus a money/narration column.
        val headerIndex = lines.take(120).indexOfFirst { line ->
            val cells = splitRow(line, delimiter).map { it.trim().lowercase() }
            cells.any { it.contains("date") } && cells.any {
                it.contains("debit") || it.contains("credit") ||
                    it.contains("amount") || it.contains("narration") ||
                    it.contains("description") || it.contains("particulars") ||
                    it.contains("details") || it.contains("withdrawal") ||
                    it.contains("deposit")
            }
        }
        val headerLine = if (headerIndex >= 0) lines[headerIndex] else lines.first()
        val header = splitRow(headerLine, delimiter).map { it.trim().lowercase() }
        val hasHeader = headerIndex >= 0 || header.any {
            it.contains("date") || it.contains("amount") ||
                it.contains("merchant") || it.contains("description") ||
                it.contains("debit") || it.contains("credit")
        }
        val columns = if (hasHeader) header else listOf(
            "date", "merchant", "amount", "category", "type", "note"
        )
        fun indexOf(vararg names: String): Int =
            columns.indexOfFirst { col -> names.any { it in col } }

        val dateIdx = indexOf("date")
        // "details" is Slice's narration column header.
        val merchantIdx = indexOf(
            "merchant", "description", "narration", "particulars", "details", "remarks", "name"
        )
        val amountIdx = indexOf("amount")
        val debitIdx = indexOf("debit", "withdrawal")
        val creditIdx = indexOf("credit", "deposit")
        val categoryIdx = indexOf("category")
        val typeIdx = indexOf("type", "direction", "dr/cr", "cr/dr")
        val noteIdx = indexOf("note")
        val refIdx = indexOf("utr", "ref", "chq", "cheque")

        val rows = mutableListOf<Row>()
        var skipped = 0
        val dataLines = when {
            headerIndex >= 0 -> lines.drop(headerIndex + 1)
            hasHeader -> lines.drop(1)
            else -> lines
        }
        // If there's only one unsigned Amount column (no Type/Debit/Credit columns)
        // and no rows use negative/-/(...)/Dr/Cr markers, treat positive rows as
        // expenses unless narration signals an incoming credit.
        val hasSignedAmounts = if (amountIdx >= 0 && debitIdx < 0 && creditIdx < 0) {
            dataLines.any { line ->
                val raw = splitRow(line, delimiter).getOrNull(amountIdx)?.trim().orEmpty()
                raw.startsWith("-") || raw.startsWith("+") ||
                    (raw.startsWith("(") && raw.endsWith(")")) ||
                    raw.endsWith(" Dr", ignoreCase = true) ||
                    raw.endsWith(" Cr", ignoreCase = true) ||
                    Regex("""[0-9](Dr|Cr)$""", RegexOption.IGNORE_CASE).containsMatchIn(raw)
            }
        } else {
            true
        }
        for (line in dataLines) {
            val cells = splitRow(line, delimiter)
            fun cell(idx: Int): String =
                if (idx in cells.indices) cells[idx].trim() else ""

            val timestamp = parseDate(cell(dateIdx))
            if (timestamp == null) {
                skipped++
                continue
            }
            val rawMerchant = cell(merchantIdx)
            val cleanedMerchant = cleanNarration(rawMerchant)
                .let {
                    if (it.isBlank() && SmsParser.isAtmWithdrawal(rawMerchant.lowercase())) {
                        "ATM Cash Withdrawal"
                    } else it
                }
                .ifBlank { "(unknown)" }

            var direction = Direction.DEBIT
            var amountPaise: Long? = null
            val debit = Money.parseRupeesToPaise(cell(debitIdx))
            val credit = Money.parseRupeesToPaise(cell(creditIdx))
            val rawAmount = cell(amountIdx)
            when {
                debit != null && debit > 0 -> {
                    amountPaise = debit
                    direction = Direction.DEBIT
                }
                credit != null && credit > 0 -> {
                    amountPaise = credit
                    direction = Direction.CREDIT
                }
                rawAmount.isNotBlank() -> {
                    val trimmed = rawAmount.trim()
                    val negative = trimmed.startsWith("-") ||
                        (trimmed.startsWith("(") && trimmed.endsWith(")")) ||
                        trimmed.endsWith(" Dr", ignoreCase = true) ||
                        (trimmed.endsWith("Dr", ignoreCase = true) &&
                            !trimmed.endsWith("Cr", ignoreCase = true))
                    val explicitCredit = trimmed.startsWith("+") ||
                        trimmed.endsWith(" Cr", ignoreCase = true) ||
                        Regex("""[0-9]Cr$""", RegexOption.IGNORE_CASE).containsMatchIn(trimmed)
                    amountPaise = Money.parseRupeesToPaise(
                        rawAmount.replace("-", "").replace("+", "")
                    )
                    direction = when {
                        negative -> Direction.DEBIT
                        explicitCredit || hasSignedAmounts -> Direction.CREDIT
                        isLikelyCreditNarration(rawMerchant) -> Direction.CREDIT
                        else -> Direction.DEBIT
                    }
                }
            }
            // Sanity: > ₹10 crore in one statement row is a shifted
            // column (date digits parsed as amount), not spending.
            if (amountPaise == null || amountPaise <= 0 ||
                amountPaise > 1_000_000_000L
            ) {
                skipped++
                continue
            }
            when (cell(typeIdx).lowercase()) {
                "debit", "spent", "expense", "dr" -> direction = Direction.DEBIT
                "credit", "received", "income", "cr" -> direction = Direction.CREDIT
                "refund" -> direction = Direction.REFUND
                "self-transfer", "self transfer", "transfer" ->
                    direction = Direction.SELF_TRANSFER
            }
            if (direction == Direction.DEBIT && SmsParser.isCreditCardBillPayment(rawMerchant.lowercase())) {
                direction = Direction.SELF_TRANSFER
            }
            val utr = extractUtr(cell(refIdx), rawMerchant)
            val category = cell(categoryIdx).ifBlank {
                Categories.categoriseFromText(cleanedMerchant, rawMerchant)
            }
            val baseNote = cell(noteIdx)
            val note = when {
                baseNote.isNotBlank() -> baseNote
                direction == Direction.SELF_TRANSFER && SmsParser.isCreditCardBillPayment(rawMerchant.lowercase()) ->
                    "Credit card bill payment (auto-transfer)"
                SmsParser.isAtmWithdrawal(rawMerchant.lowercase()) -> "ATM cash withdrawal"
                else -> ""
            }
            rows += Row(
                amountPaise = amountPaise,
                merchant = Categories.normaliseMerchant(cleanedMerchant),
                category = category,
                direction = direction,
                timestampMillis = timestamp,
                note = note,
                utr = utr
            )
        }
        return Result(
            rows, skipped,
            skipReason = when {
                skipped == 0 -> ""
                headerIndex < 0 && !hasHeader ->
                    "header row not recognised"
                dateIdx < 0 -> "no date column found"
                amountIdx < 0 && debitIdx < 0 && creditIdx < 0 ->
                    "no amount/debit/credit column found"
                else -> "rows had unreadable date or amount"
            }
        )
    }

    private fun isLikelyCreditNarration(raw: String): Boolean {
        val lower = raw.lowercase()
        return Regex(
            """\b(credited|received|salary|interest\s*cr|cashback|deposited|refund\s+of|refunded|upi[-/ ]credit)\b""",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(lower)
    }

    /** "Upi-debit-866237517608-SWIGGY" -> "SWIGGY" style cleanup. */
    private fun cleanNarration(raw: String): String {
        var text = raw.trim()
        text = text.replace(
            Regex("(?i)^upi[-/ ](debit|credit)[-/ ][0-9]{6,}[-/ ]*"), ""
        )
        text = text.replace(
            Regex("(?i)^fund transfer[-/ ](debit|credit)[-/ ]*(ref\\s*)?[0-9]*[-/ ]*"),
            "Fund Transfer "
        )
        text = text.replace(Regex("[-/][0-9]{8,}([- /]|$)"), " ")
        // Generic bank narration shapes:
        // "UPI/P2M/123456/MERCHANT/..." "POS 1234 MERCHANT"
        // "NEFT-REF-NAME" "IMPS/P2A/123/NAME" "ACH D- MERCHANT"
        // "BIL/123/MERCHANT" "MMT/IMPS/123/NAME"
        text = text.replace(
            Regex("(?i)^(upi|imps|neft|rtgs|mmt|bil|ach|nach|ecs|pos|ecom|vin)[-/ ]+(p2[am][-/ ]+)?[0-9]{4,}[-/ ]*"),
            ""
        )
        text = text.replace(
            Regex("(?i)^(neft|imps|rtgs|fund transfer)[-/ ]+(ref\\s*)?[a-z0-9]{6,}[-/ ]*"),
            ""
        )
        text = text.replace(Regex("(?i)\\b(via|thru|through)\\s+(upi|imps|neft)\\b.*$"), "")
        text = text.replace(Regex("/[0-9]{4,}/"), " ")
        return text.trim().trim('-', '/', ' ')
    }

    private fun parseDate(text: String): Long? {
        val cleaned = text.trim()
        if (cleaned.isBlank()) return null
        for (pattern in dateFormats) {
            try {
                val format = SimpleDateFormat(pattern, Locale.ENGLISH)
                format.isLenient = false
                val parsed = format.parse(cleaned)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // try next format
            }
        }
        val datePart = cleaned.substringBefore(" ").substringBefore(",")
        if (datePart != cleaned) {
            for (pattern in dateFormats) {
                try {
                    val format = SimpleDateFormat(pattern, Locale.ENGLISH)
                    format.isLenient = false
                    val parsed = format.parse(datePart)
                    if (parsed != null) return parsed.time
                } catch (_: Exception) { }
            }
        }
        // Epoch millis only, in a plausible range. A bare "0" or a
        // date-digit string must reject the row, not land on
        // 1 Jan 1970.
        cleaned.toLongOrNull()?.let {
            if (it in 946_684_800_000L..4_102_444_800_000L) return it
        }
        // Excel serial date in the date column (XLSX statements
        // store dates as days since 1899-12-30, e.g. 46020 =
        // 2026-01-01; fractional part is the time). This only runs
        // on the date cell, so an amount can never become a date.
        // Jason's statement import skipped all 94 rows as
        // "unreadable date" — serial dates were the likely cause.
        cleaned.toDoubleOrNull()?.let { serial ->
            if (serial in 30000.0..60000.0) {
                val cal = java.util.Calendar.getInstance().apply {
                    set(1899, java.util.Calendar.DECEMBER, 30, 0, 0, 0)
                    set(java.util.Calendar.MILLISECOND, 0)
                    add(java.util.Calendar.DAY_OF_YEAR, serial.toInt())
                    add(
                        java.util.Calendar.MILLISECOND,
                        ((serial - serial.toInt()) * 86_400_000).toInt()
                    )
                }
                return cal.timeInMillis
            }
        }
        return null
    }

    /** Split CSV text into lines, respecting quoted newlines. */
    private fun splitLines(csv: String): List<String> {
        val lines = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (c in csv) {
            when {
                c == '"' -> {
                    inQuotes = !inQuotes
                    current.append(c)
                }
                c == '\n' && !inQuotes -> {
                    lines += current.toString().trimEnd('\r')
                    current.clear()
                }
                else -> current.append(c)
            }
        }
        if (current.isNotEmpty()) lines += current.toString()
        return lines
    }

    private fun extractUtr(refCell: String, narration: String): String? {
        val direct = refCell.trim().uppercase()
        if (direct.length in 8..22 && direct.any { it.isDigit() } && direct.all { it.isLetterOrDigit() }) {
            return direct
        }
        val utrMatch = Regex("""(?:UTR|RRN|Ref)[:\s/.-]*([A-Z0-9]{8,22})""", RegexOption.IGNORE_CASE)
            .find("$refCell $narration")?.groupValues?.get(1)
            ?.uppercase()?.takeIf { it.any { c -> c.isDigit() } }
        if (utrMatch != null) return utrMatch
        return Regex("""(?:UPI/(?:P2[AM]/)?|IMPS/|NEFT/)([0-9]{9,22})""", RegexOption.IGNORE_CASE)
            .find(narration)?.groupValues?.get(1)
    }

    private fun detectDelimiter(lines: List<String>): Char {
        val sample = lines.take(40)
        val candidates = listOf(',', ';', '\t', '|')
        for (sep in candidates) {
            val headerMatch = sample.any { line ->
                val parts = splitRow(line, sep).map { it.trim().lowercase() }
                parts.size >= 3 && parts.any { it.contains("date") } && parts.any {
                    it.contains("debit") || it.contains("credit") ||
                        it.contains("amount") || it.contains("narration") ||
                        it.contains("description") || it.contains("particulars")
                }
            }
            if (headerMatch) return sep
        }
        return candidates.maxByOrNull { sep ->
            sample.sumOf { line -> splitRow(line, sep).size.coerceAtLeast(1) }
        } ?: ','
    }

    /** Split one CSV/delimited row, respecting quoted delimiters and "" escapes. */
    private fun splitRow(line: String, delimiter: Char = ','): List<String> {
        val cells = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                    current.append('"')
                    i++
                }
                c == '"' -> inQuotes = !inQuotes
                c == delimiter && !inQuotes -> {
                    cells += current.toString()
                    current.clear()
                }
                else -> current.append(c)
            }
            i++
        }
        cells += current.toString()
        return cells
    }
}
