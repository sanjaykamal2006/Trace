package com.jason.trace.core

/**
 * Pure-Kotlin email alert parser + multi-inbox account config codec.
 * Supports sub-₹500 bank & UPI email alerts (HTML stripping,
 * quoted-printable decoding, bank/UPI classification) while rejecting
 * OTPs, promos, and personal mail before persistence.
 */
data class ImapAccount(
    val id: String,
    val provider: String,
    val host: String,
    val port: Int,
    val email: String,
    val appPassword: String,
    val lastUid: Long = 0L
)

data class EmailPreset(
    val name: String,
    val host: String,
    val port: Int,
    val hint: String
)

object EmailPresets {
    val all = listOf(
        EmailPreset("Gmail", "imap.gmail.com", 993, "Use a 16-char Google App Password (2FA required)"),
        EmailPreset("Outlook", "outlook.office365.com", 993, "outlook.office365.com · port 993"),
        EmailPreset("Yahoo", "imap.mail.yahoo.com", 993, "Use a Yahoo App Password"),
        EmailPreset("iCloud", "imap.mail.me.com", 993, "Use an Apple app-specific password"),
        EmailPreset("Custom", "", 993, "Enter any IMAP SSL/TLS server")
    )
}

object ImapConfigCodec {
    private const val SEP_FIELD = "\u001F"
    private const val SEP_ROW = "\u001E"

    fun encode(accounts: List<ImapAccount>): String =
        accounts.joinToString(SEP_ROW) { a ->
            listOf(
                clean(a.id),
                clean(a.provider),
                clean(a.host),
                a.port.toString(),
                clean(a.email),
                clean(a.appPassword),
                a.lastUid.toString()
            ).joinToString(SEP_FIELD)
        }

    fun decode(raw: String?): List<ImapAccount> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(SEP_ROW).mapNotNull { line ->
            val p = line.split(SEP_FIELD)
            if (p.size < 7) return@mapNotNull null
            val email = p[4].trim()
            val host = p[2].trim()
            if (email.isBlank() || host.isBlank()) return@mapNotNull null
            ImapAccount(
                id = p[0],
                provider = p[1],
                host = host,
                port = p[3].toIntOrNull() ?: 993,
                email = email,
                appPassword = p[5],
                lastUid = p[6].toLongOrNull() ?: 0L
            )
        }
    }

    private fun clean(s: String): String =
        s.replace(SEP_FIELD, "").replace(SEP_ROW, "")
}

object EmailAlertParser {

    private val bankDomainOrSenderSignals = listOf(
        "hdfcbank", "icicibank", "sbi.co.in", "onlinesbi", "axisbank", "kotak",
        "idfcfirstbank", "yesbank", "bankofbaroda", "pnbindia", "canarabank",
        "federalbank", "indusind", "rblbank", "unionbank", "hsbc", "sc.com",
        "citibank", "amex", "sliceit", "cred.club", "phonepe", "paytm", "googlepay",
        "payments-noreply", "alerts@", "donotreply@", "noreply@"
    )

    private val mailIgnorePhrases = listOf(
        "one time password", "one-time password", "verification code", "login code",
        "sign-in attempt", "security alert", "password reset", "newsletter",
        "unsubscribe", "pre-approved", "apply now", "statement is ready",
        "e-statement", "monthly statement"
    )

    private val amountRegex = Regex(
        """(?:Rs\.?|INR|₹)\s*[0-9][0-9,]*(?:\.[0-9]{1,2})?""",
        RegexOption.IGNORE_CASE
    )

    private val transactionVerbRegex = Regex(
        """\b(debited|debit|credited|credit|spent|paid|sent|received|refund|withdrawn|payment)\b""",
        RegexOption.IGNORE_CASE
    )

    /** Decodes Quoted-Printable fragments + strips HTML into plain text lines. */
    fun extractPlainText(rawBody: String): String {
        val qp = decodeQuotedPrintable(rawBody)
        var text = qp
            .replace(Regex("(?is)<style[^>]*>.*?</style>"), " ")
            .replace(Regex("(?is)<script[^>]*>.*?</script>"), " ")
            .replace(Regex("(?i)<(br|p|div|tr|li)[^>]*>"), "\n")
            .replace(Regex("<[^>]+>"), " ")
        text = text
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
        text = Regex("&#(\\d+);").replace(text) {
            it.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: " "
        }
        text = Regex("&#[xX]([0-9A-Fa-f]+);").replace(text) {
            it.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: " "
        }
        return text.replace(Regex("[ \\t\\r]+"), " ")
            .replace(Regex("\\n\\s*\\n+"), "\n")
            .trim()
    }

    fun decodeQuotedPrintable(input: String): String {
        val softRemoved = input.replace(Regex("=\r?\n"), "")
        val out = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < softRemoved.length) {
            val c = softRemoved[i]
            if (c == '=' && i + 2 < softRemoved.length) {
                val h = softRemoved.substring(i + 1, i + 3).toIntOrNull(16)
                if (h != null) {
                    out.write(h)
                    i += 3
                    continue
                }
            }
            val bytes = c.toString().toByteArray(Charsets.UTF_8)
            out.write(bytes)
            i++
        }
        return out.toByteArray().toString(Charsets.UTF_8)
    }

    /** Quickly decides from headers/snippet whether an email could be a bank/UPI alert. */
    fun looksLikeFinancialAlert(from: String, subject: String, plainSnippet: String = ""): Boolean {
        val combined = "$from $subject $plainSnippet".lowercase()
        if (mailIgnorePhrases.any { it in combined }) return false
        if (SmsParser.isIgnorable("$subject $plainSnippet")) return false
        val hasSenderSignal = bankDomainOrSenderSignals.any { it in from.lowercase() }
        val hasTxnVerb = transactionVerbRegex.containsMatchIn("$subject $plainSnippet")
        val hasMoneyOrBank = amountRegex.containsMatchIn("$subject $plainSnippet") ||
            listOf("upi", "a/c", "acct", "card", "transaction", "debited", "credited", "spent")
                .any { it in "$subject $plainSnippet".lowercase() }
        return (hasSenderSignal && hasMoneyOrBank) || (hasTxnVerb && amountRegex.containsMatchIn("$subject $plainSnippet"))
    }

    /** Runs Trace's full SMS parser + foreign-currency/review logic over extracted email text. */
    fun classifyEmail(from: String, subject: String, rawBody: String, timestampMillis: Long): SmsOutcome {
        val plain = extractPlainText(rawBody)
        if (!looksLikeFinancialAlert(from, subject, plain)) return SmsOutcome.Ignored
        val full = "$subject. $plain".replace("\n", " ").replace(Regex("\\s+"), " ").take(1200)
        if (SmsParser.isIgnorable(full)) return SmsOutcome.Ignored
        val parsed = SmsParser.parse(full)
        if (parsed != null) return SmsOutcome.Parsed(parsed)
        if (SmsParser.isForeignTransaction(full)) return SmsOutcome.NeedsReview
        return if (amountRegex.containsMatchIn(full) && transactionVerbRegex.containsMatchIn(full)) {
            SmsOutcome.NeedsReview
        } else {
            SmsOutcome.Ignored
        }
    }
}
