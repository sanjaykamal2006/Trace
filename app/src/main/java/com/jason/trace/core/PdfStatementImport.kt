package com.jason.trace.core

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper

/**
 * Bank statement PDF importer (including password-protected bank PDFs).
 * Extracts positioned text offline via PdfBox-Android and feeds Trace's
 * multi-bank narration cleaner, credit-card bill detector, and deduper.
 */
object PdfStatementImport {

    sealed interface Outcome {
        data class Parsed(val result: CsvImport.Result) : Outcome
        data object NeedsPassword : Outcome
        data object WrongPassword : Outcome
        data class Error(val message: String) : Outcome
    }

    fun isPdf(bytes: ByteArray): Boolean {
        if (bytes.size < 5) return false
        val head = bytes.copyOfRange(0, minOf(bytes.size, 64)).toString(Charsets.US_ASCII)
        return head.contains("%PDF-")
    }

    fun parsePdf(context: Context, bytes: ByteArray, password: String? = null): Outcome {
        return try {
            PDFBoxResourceLoader.init(context.applicationContext)
            val doc = if (password.isNullOrEmpty()) {
                PDDocument.load(bytes)
            } else {
                PDDocument.load(bytes, password)
            }
            doc.use { pd ->
                val stripper = PDFTextStripper().apply {
                    sortByPosition = true
                }
                val combined = mutableListOf<CsvImport.Row>()
                var skipped = 0
                var lastReason = ""
                for (page in 1..pd.numberOfPages) {
                    stripper.startPage = page
                    stripper.endPage = page
                    val pageRes = parseExtractedText(stripper.getText(pd))
                    combined += pageRes.rows
                    skipped += pageRes.skipped
                    if (pageRes.skipReason.isNotBlank()) lastReason = pageRes.skipReason
                }
                if (combined.isEmpty() && skipped == 0) {
                    Outcome.Parsed(CsvImport.Result(emptyList(), 0, "no dated statement rows found in PDF"))
                } else {
                    Outcome.Parsed(CsvImport.Result(combined, skipped, lastReason))
                }
            }
        } catch (_: InvalidPasswordException) {
            if (password.isNullOrEmpty()) Outcome.NeedsPassword else Outcome.WrongPassword
        } catch (e: Exception) {
            Outcome.Error(e.message ?: "Could not read PDF statement")
        }
    }

    // Matches transaction rows beginning with a bank statement date:
    // "01/01/2027", "01-01-2027", "01-Jan-2027", "01 Jan 27", "2027-01-01"
    private val leadingDateRegex = Regex(
        """^(\d{1,2}[/-]\d{1,2}[/-]\d{2,4}|\d{1,2}[\s-][A-Za-z]{3}[\s-]'\d{2}|\d{1,2}[\s-][A-Za-z]{3}[\s-]\d{2,4}|\d{4}[/-]\d{1,2}[/-]\d{1,2})\b\s*(.*)$"""
    )

    private val lineMoneyTokenRegex = Regex(
        """(?:\(\s*)?(?:Rs\.?|INR|₹)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)\s*\)?(?:\s*(Cr|Dr)\b)?""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Pure-Kotlin parser over PDF-extracted lines so it is unit-testable
     * without requiring Android Assets.
     */
    fun parseExtractedText(text: String): CsvImport.Result {
        val rawLines = text.lines().map { it.trim() }.filter { it.isNotBlank() }
        val entries = mutableListOf<Pair<String, String>>() // dateStr to fullRest
        for (line in rawLines) {
            val m = leadingDateRegex.matchEntire(line)
            if (m != null) {
                entries += m.groupValues[1] to m.groupValues[2]
            } else if (entries.isNotEmpty() && !isFooterOrSummaryLine(line)) {
                val (d, prev) = entries.last()
                entries[entries.lastIndex] = d to "$prev $line".trim()
            }
        }
        if (entries.isEmpty()) {
            return CsvImport.Result(emptyList(), 0, "no dated statement rows found in PDF")
        }

        val csvLines = mutableListOf("Date,Narration,Amount,Type")
        for ((dateRaw, rest) in entries) {
            val lower = rest.lowercase()
            if (lower.startsWith("opening balance") || lower.startsWith("closing balance") ||
                lower.startsWith("brought forward") || lower.startsWith("carried forward")
            ) continue

            // Extract decimal-formatted currency numbers cleanly so ref IDs
            // (12-digit UTRs) don't look like money amounts.
            val moneyMatches = Regex(
                """(-?\s*(?:\(\s*)?(?:Rs\.?|INR|₹)?\s*[0-9]{1,3}(?:,[0-9]{2,3})*\.[0-9]{2}|-?\s*(?:\(\s*)?(?:Rs\.?|INR|₹)?\s*[0-9]+\.[0-9]{2})\s*\)?(?:\s*(Cr|Dr)\b)?""",
                RegexOption.IGNORE_CASE
            ).findAll(rest).toList()
            if (moneyMatches.isEmpty()) continue

            // Typically bank PDFs end with: <txn amount> <running balance>
            // (or <debit/credit> <balance>). When 2+ decimal numbers are
            // present near the end, take the second-to-last as the
            // transaction amount and the last as the running balance.
            val txnMatch = if (moneyMatches.size >= 2) {
                moneyMatches[moneyMatches.size - 2]
            } else {
                moneyMatches.last()
            }
            val rawNum = txnMatch.groupValues[1]
            val amtRaw = rawNum.replace(Regex("[^0-9.,]"), "")
            val marker = txnMatch.groupValues[2].uppercase()
            val fullToken = txnMatch.value.trim()
            val explicitDebit = marker == "DR" || fullToken.startsWith("(") || fullToken.startsWith("-")
            val isCredit = when {
                marker == "CR" -> true
                explicitDebit -> false
                else -> isCreditPdfNarration(lower)
            }
            val narration = rest.substring(0, moneyMatches.first().range.first).trim()
            val cleanDate = dateRaw.replace("'", "")
            val q = { s: String -> "\"" + s.replace("\"", "\"\"") + "\"" }
            csvLines += "${q(cleanDate)},${q(narration)},${q(amtRaw)},${q(if (isCredit) "Credit" else "Debit")}"
        }
        return CsvImport.parse(csvLines.joinToString("\n"))
    }

    private fun isCreditPdfNarration(lower: String): Boolean =
        Regex(
            """\b(credited|cr/|upi[-/ ]credit|neft[-/ ]cr|imps[-/ ]cr|received|refunded|refund of|deposited|salary|interest\s*cr|cashback\s+(?:credited|received))\b""",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(lower)

    private fun isFooterOrSummaryLine(line: String): Boolean {
        val l = line.lowercase()
        return l.startsWith("page ") || l.contains("closing balance") ||
            l.contains("opening balance") || l.contains("statement summary") ||
            l.contains("total debit") || l.contains("total credit") ||
            l.contains("this is a computer generated") || l.contains("registered office")
    }
}
