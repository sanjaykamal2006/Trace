package com.jason.trace.core

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class ParsedReceiptOcr(
    val amountPaise: Long?,
    val merchant: String?,
    val direction: Direction,
    val category: String,
    val timestampMillis: Long?,
    val utr: String?,
    val noteHint: String
)

/**
 * Pure Kotlin parser for on-device OCR text extracted from:
 * - GPay, PhonePe, Paytm, BHIM, CRED, Amazon Pay screenshots
 * - Printed thermal receipts & restaurant/grocery invoices
 */
object ReceiptOcrParser {

    private val currencyAmountRegex = Regex(
        """(?:₹|Rs\.?|INR)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val plainDecimalRegex = Regex("""\b([0-9]{1,6}\.[0-9]{2})\b""")
    private val totalLabelRegex = Regex(
        """(?:grand\s*total|net\s*payable|amount\s*paid|total\s*payable|bill\s*amount|total\s*amount|you\s*paid|paid\s*successfully|\btotal\b)""",
        RegexOption.IGNORE_CASE
    )
    private val ignoreAmountLineRegex = Regex(
        """\b(gstin|gst|cgst|sgst|tax|discount|saved|cashback|balance|avl\.?\s*bal|round\s*off|sub\s*total|subtotal|qty|items?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val utrRegex = Regex(
        """(?:UPI\s*(?:transaction|txn|ref(?:erence)?)?\s*(?:ID|No\.?)?|UTR|RRN|Ref(?:erence)?\s*(?:No\.?|ID))[:\s#-]*([A-Z0-9]{8,24})""",
        RegexOption.IGNORE_CASE
    )
    private val boilerplateLines = listOf(
        "google pay", "gpay", "phonepe", "paytm", "bhim", "cred", "amazon pay",
        "transaction successful", "payment successful", "paid successfully",
        "completed", "money sent", "money received", "tax invoice", "retail invoice",
        "bill of supply", "cash memo", "receipt", "welcome", "thank you", "visit again",
        "powered by", "upi", "hdfc bank", "icici bank", "sbi", "axis bank", "kotak"
    )
    private val dateFormats = listOf(
        SimpleDateFormat("d MMM yyyy, h:mm a", Locale.ENGLISH),
        SimpleDateFormat("d MMM yyyy h:mm a", Locale.ENGLISH),
        SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.ENGLISH),
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.ENGLISH),
        SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.ENGLISH),
        SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH),
        SimpleDateFormat("dd-MM-yyyy", Locale.ENGLISH),
        SimpleDateFormat("d MMM yyyy", Locale.ENGLISH)
    )

    fun parse(rawOcrText: String, nowMillis: Long = System.currentTimeMillis()): ParsedReceiptOcr? {
        val cleaned = rawOcrText.trim()
        if (cleaned.isEmpty()) return null
        val lines = cleaned.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val lower = cleaned.lowercase()

        val amountPaise = extractBestAmount(lines, cleaned)
        val direction = when {
            "refund" in lower -> Direction.REFUND
            listOf("received from", "money received", "credited to", "received ₹", "credited")
                .any { it in lower } -> Direction.CREDIT
            SmsParser.isCreditCardBillPayment(lower) -> Direction.SELF_TRANSFER
            else -> Direction.DEBIT
        }
        val merchant = extractMerchant(lines, cleaned)
        val category = Categories.categoriseFromText(merchant, cleaned)
        val utr = utrRegex.find(cleaned)?.groupValues?.get(1)?.uppercase()
            ?.takeIf { s -> s.any { it.isDigit() } }
        val parsedTime = extractTimestamp(lines, nowMillis)
        if (amountPaise == null && merchant == null) return null

        return ParsedReceiptOcr(
            amountPaise = amountPaise,
            merchant = merchant,
            direction = direction,
            category = category,
            timestampMillis = parsedTime,
            utr = utr,
            noteHint = listOfNotNull(
                utr?.let { "UTR $it" },
                BankDetector.detectBankName("", cleaned)
            ).joinToString(" · ")
        )
    }

    private fun extractBestAmount(lines: List<String>, fullText: String): Long? {
        // 1. Line explicitly mentioning Total / Paid / Net Payable
        val labeledCandidates = mutableListOf<Long>()
        lines.forEachIndexed { idx, line ->
            if (totalLabelRegex.containsMatchIn(line) && !ignoreAmountLineRegex.containsMatchIn(line)) {
                currencyAmountRegex.findAll(line).forEach { m ->
                    Money.parseRupeesToPaise(m.groupValues[1])?.let { labeledCandidates += it }
                }
                if (labeledCandidates.isEmpty()) {
                    plainDecimalRegex.findAll(line).forEach { m ->
                        Money.parseRupeesToPaise(m.groupValues[1])?.let { labeledCandidates += it }
                    }
                }
                if (labeledCandidates.isEmpty() && idx + 1 < lines.size) {
                    val nextLine = lines[idx + 1]
                    (currencyAmountRegex.find(nextLine) ?: plainDecimalRegex.find(nextLine))
                        ?.groupValues?.get(1)
                        ?.let { Money.parseRupeesToPaise(it) }
                        ?.let { labeledCandidates += it }
                }
            }
        }
        if (labeledCandidates.isNotEmpty()) return labeledCandidates.maxOrNull()

        // 2. Standalone UPI hero line like "₹450" or "Rs. 1,299.00"
        val currencyAmounts = lines
            .filter { !ignoreAmountLineRegex.containsMatchIn(it) }
            .flatMap { currencyAmountRegex.findAll(it).toList() }
            .mapNotNull { Money.parseRupeesToPaise(it.groupValues[1]) }
            .filter { it in 100L..50_000_000L }
        if (currencyAmounts.isNotEmpty()) {
            // Hero UPI screens usually have one prominent paid amount; pick max non-balance line
            return currencyAmounts.maxOrNull()
        }

        // 3. Fallback to any ₹ match or largest decimal amount (printed receipt)
        currencyAmountRegex.findAll(fullText)
            .mapNotNull { Money.parseRupeesToPaise(it.groupValues[1]) }
            .filter { it in 100L..50_000_000L }
            .maxOrNull()?.let { return it }

        return lines
            .filter { !ignoreAmountLineRegex.containsMatchIn(it) }
            .flatMap { plainDecimalRegex.findAll(it).toList() }
            .mapNotNull { Money.parseRupeesToPaise(it.groupValues[1]) }
            .filter { it in 100L..5_000_000L }
            .maxOrNull()
    }

    private fun extractMerchant(lines: List<String>, fullText: String): String? {
        // Explicit "Paid to X" / "To X" / "From X" / UPI header
        val patterns = listOf(
            Regex("""(?:paid\s+to|sent\s+to|received\s+from|merchant\s*name|merchant|payee|billed\s+to)\s*[:\-]?\s*(?:\r?\n\s*|[ \t]+)([A-Za-z0-9 &.'*-]{2,48})""", RegexOption.IGNORE_CASE),
            Regex("""(?im)^to\s*[:\-]?\s*([A-Za-z0-9 &.'*-]{2,48})$"""),
            Regex("""([A-Za-z0-9._-]{3,36})@[a-z]{3,}""", RegexOption.IGNORE_CASE)
        )
        for (p in patterns) {
            val match = p.find(fullText)?.groupValues?.get(1)?.trim()
            if (!match.isNullOrBlank() && !isBoilerplate(match) && !SmsParser.looksLikeOpaqueId(match)) {
                return Categories.normaliseMerchant(match).ifBlank { null }
            }
        }
        // Known merchant name mentioned anywhere
        Categories.merchantInText(fullText)?.let { return it }

        // Top line of a printed store receipt
        for (line in lines.take(5)) {
            val stripped = line.replace(Regex("""[^A-Za-z0-9 &.'-]"""), " ").replace(Regex("\\s+"), " ").trim()
            if (stripped.length in 3..38 &&
                stripped.any { it.isLetter() } &&
                !stripped.all { it.isDigit() || it == ' ' } &&
                !isBoilerplate(stripped) &&
                !stripped.contains("gst", ignoreCase = true) &&
                !stripped.contains("phone", ignoreCase = true) &&
                !stripped.contains("tel", ignoreCase = true)
            ) {
                return Categories.normaliseMerchant(stripped).ifBlank { null }
            }
        }
        return null
    }

    private fun isBoilerplate(s: String): Boolean {
        val low = s.lowercase().trim()
        if (MerchantMemory.isSentinel(low) || SmsParser.isJunkMerchant(low)) return true
        return boilerplateLines.any { low == it || low.startsWith("$it ") }
    }

    private fun extractTimestamp(lines: List<String>, nowMillis: Long): Long? {
        val dateCandidateRegex = Regex(
            """\b(\d{1,2}\s+[A-Za-z]{3,9}\s+\d{2,4}(?:[,\s]+\d{1,2}:\d{2}(?:\s*[AaPp][Mm])?)?|\d{1,2}[/-]\d{1,2}[/-]\d{2,4}(?:\s+\d{1,2}:\d{2})?)\b"""
        )
        for (line in lines) {
            val match = dateCandidateRegex.find(line)?.groupValues?.get(1)?.trim() ?: continue
            for (fmt in dateFormats) {
                fmt.isLenient = false
                val parsed = runCatching { fmt.parse(match) }.getOrNull() ?: continue
                val cal = Calendar.getInstance().apply { time = parsed }
                val year = cal.get(Calendar.YEAR)
                if (year in 2020..2035 && parsed.time <= nowMillis + 2L * 86_400_000L) {
                    return parsed.time
                }
            }
        }
        return null
    }
}
