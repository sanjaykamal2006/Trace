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
    val lastUid: Long = 0L,
    val uidValidity: Long = 0L,
    val label: String = ""
)

data class EmailPreset(
    val name: String,
    val host: String,
    val port: Int,
    val hint: String,
    val appPasswordLength: Int? = null,
    val setupUrl: String? = null,
    val setupButtonLabel: String? = null,
    val steps: List<String> = emptyList()
)

object EmailPresets {
    val all = listOf(
        EmailPreset(
            name = "Gmail",
            host = "imap.gmail.com",
            port = 993,
            hint = "Needs a 16-letter Google App Password (2-Step Verification must be on).",
            appPasswordLength = 16,
            setupUrl = "https://myaccount.google.com/apppasswords",
            setupButtonLabel = "Open Google App Passwords",
            steps = listOf(
                "Turn on 2-Step Verification on your Google Account if it isn't on yet.",
                "Open myaccount.google.com/apppasswords, type 'Trace', and tap Create.",
                "Copy the 16-letter code Google shows and tap Paste below (spaces are removed automatically)."
            )
        ),
        EmailPreset(
            name = "Outlook",
            host = "outlook.office365.com",
            port = 993,
            hint = "outlook.office365.com · port 993 · Uses a Microsoft App Password if 2FA is on.",
            appPasswordLength = null,
            setupUrl = "https://account.live.com/proofs/AppPassword",
            setupButtonLabel = "Open Microsoft Security",
            steps = listOf(
                "Sign in to Microsoft Account Security and make sure 2-step verification is on.",
                "Open account.live.com/proofs/AppPassword to create a new App Password.",
                "Paste the generated password below (don't use your regular Microsoft login password)."
            )
        ),
        EmailPreset(
            name = "Yahoo",
            host = "imap.mail.yahoo.com",
            port = 993,
            hint = "Needs a 16-letter Yahoo App Password from Account Security.",
            appPasswordLength = 16,
            setupUrl = "https://login.yahoo.com/account/security",
            setupButtonLabel = "Open Yahoo Account Security",
            steps = listOf(
                "Open login.yahoo.com/account/security and turn on 2-step verification.",
                "Tap 'Generate app password', select 'Other app', and name it Trace.",
                "Copy the 16-letter password and tap Paste below."
            )
        ),
        EmailPreset(
            name = "iCloud",
            host = "imap.mail.me.com",
            port = 993,
            hint = "Needs an Apple App-Specific Password from account.apple.com.",
            appPasswordLength = 16,
            setupUrl = "https://account.apple.com/account/manage",
            setupButtonLabel = "Open Apple Account",
            steps = listOf(
                "Open account.apple.com and go to Sign-In & Security → App-Specific Passwords.",
                "Create a password labeled 'Trace'.",
                "Copy the code and tap Paste below."
            )
        ),
        EmailPreset(
            name = "Custom",
            host = "",
            port = 993,
            hint = "Enter any IMAP TLS server (port 993).",
            steps = listOf(
                "Check your email provider's IMAP server hostname and SSL/TLS port (usually 993).",
                "Generate an App Password if your provider enforces two-factor authentication."
            )
        )
    )

    fun presetForEmail(email: String): EmailPreset? {
        val domain = email.trim().lowercase().substringAfter('@', "")
        if (domain.isBlank()) return null
        return when {
            domain == "gmail.com" || domain == "googlemail.com" -> all.first { it.name == "Gmail" }
            domain in setOf("outlook.com", "hotmail.com", "live.com", "msn.com", "outlook.in") ->
                all.first { it.name == "Outlook" }
            domain.startsWith("yahoo.") || domain == "ymail.com" || domain == "rocketmail.com" ->
                all.first { it.name == "Yahoo" }
            domain in setOf("icloud.com", "me.com", "mac.com") -> all.first { it.name == "iCloud" }
            else -> null
        }
    }

    fun normalizeAppPassword(provider: String, raw: String): String {
        val trimmed = raw.trim()
        return when (provider) {
            "Gmail", "Yahoo" -> trimmed.replace(Regex("[\\s-]+"), "")
            else -> trimmed.replace(Regex("\\s+"), "")
        }
    }

    fun friendlyError(provider: String, rawError: String): String {
        val lower = rawError.lowercase()
        return when {
            "authentication" in lower || "invalid credentials" in lower || "login failed" in lower || "auth" in lower ->
                when (provider) {
                    "Gmail" -> "Google rejected this login. Use a 16-letter App Password from myaccount.google.com/apppasswords (not your normal Gmail password)."
                    "Yahoo" -> "Yahoo rejected this login. Generate a Yahoo App Password under Account Security."
                    else -> "Login failed — use an App Password (not your normal login password) and confirm IMAP is enabled."
                }
            "timed out" in lower || "timeout" in lower || "unknownhost" in lower ->
                "Could not reach $provider server. Check your internet connection and server hostname."
            else -> rawError
        }
    }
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
                a.lastUid.toString(),
                a.uidValidity.toString(),
                clean(a.label)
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
                lastUid = p[6].toLongOrNull() ?: 0L,
                uidValidity = p.getOrNull(7)?.toLongOrNull() ?: 0L,
                label = p.getOrNull(8)?.trim().orEmpty()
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

    /** Decodes RFC 2047 encoded words (=?UTF-8?B?...?= and =?UTF-8?Q?...?=). */
    fun decodeRfc2047(header: String): String {
        if (!header.contains("=?")) return header
        val pattern = Regex("""=\?([^?]+)\?([BQ])\?([^?]*)\?=""", RegexOption.IGNORE_CASE)
        val collapsed = header.replace(Regex("""\?=\s+=\?"""), "?==?")
        return pattern.replace(collapsed) { m ->
            val charsetName = m.groupValues[1].trim()
            val encoding = m.groupValues[2].uppercase()
            val payload = m.groupValues[3]
            val charset = runCatching { java.nio.charset.Charset.forName(charsetName) }
                .getOrDefault(Charsets.UTF_8)
            val bytes = when (encoding) {
                "B" -> decodeBase64Bytes(payload)
                "Q" -> decodeQuotedPrintable(payload.replace("_", " ")).toByteArray(Charsets.UTF_8)
                else -> payload.toByteArray(Charsets.UTF_8)
            }
            String(bytes, charset)
        }
    }

    /** Decodes MIME multipart / Base64 / Quoted-Printable + strips HTML into plain text. */
    fun extractPlainText(rawBody: String, transferEncoding: String = ""): String {
        val boundary = Regex("""boundary=["']?([^"';\r\n]+)["']?""", RegexOption.IGNORE_CASE)
            .find(rawBody)?.groupValues?.get(1)?.trim()
            ?: Regex("""(?m)^--([A-Za-z0-9'()+_,./:=?-]{4,70})\r?$""")
                .find(rawBody)?.groupValues?.get(1)?.trim()
                ?.takeIf { rawBody.contains("Content-Type:", ignoreCase = true) }
        val decodedBody = if (!boundary.isNullOrBlank() && rawBody.contains("--$boundary")) {
            extractFromMultipart(rawBody, boundary)
        } else {
            decodeLeafBody(rawBody, transferEncoding)
        }
        return stripHtml(decodedBody)
    }

    private fun extractFromMultipart(raw: String, boundary: String): String {
        val afterFirstBoundary = raw.substringAfter("--$boundary", "")
        if (afterFirstBoundary.isEmpty()) return raw
        val parts = afterFirstBoundary.split("--$boundary")
        val textParts = mutableListOf<String>()
        val htmlParts = mutableListOf<String>()
        for (part in parts) {
            val trimmed = part.trim()
            if (trimmed.isEmpty() || trimmed == "--") continue
            val nestedBoundary = Regex("""(?im)^Content-Type:[^\r\n]*boundary=["']?([^"';\r\n]+)["']?""")
                .find(trimmed)?.groupValues?.get(1)?.trim()
            if (!nestedBoundary.isNullOrBlank() && trimmed.contains("--$nestedBoundary")) {
                val nested = extractFromMultipart(trimmed, nestedBoundary)
                if (nested.isNotBlank()) textParts += nested
                continue
            }
            val splitIdx = trimmed.indexOf("\r\n\r\n").let { crlf ->
                if (crlf >= 0) crlf + 4 else trimmed.indexOf("\n\n").let { lf ->
                    if (lf >= 0) lf + 2 else -1
                }
            }
            if (splitIdx < 0) continue
            val partHeaders = trimmed.substring(0, splitIdx)
            val partBody = trimmed.substring(splitIdx)
            val contentType = Regex("""(?im)^Content-Type:\s*([^\r\n;]+)""")
                .find(partHeaders)?.groupValues?.get(1)?.trim()?.lowercase().orEmpty()
            val cte = Regex("""(?im)^Content-Transfer-Encoding:\s*([^\r\n;]+)""")
                .find(partHeaders)?.groupValues?.get(1)?.trim()?.lowercase().orEmpty()
            if (contentType.startsWith("image/") ||
                contentType.startsWith("application/") ||
                contentType.startsWith("multipart/")
            ) continue
            val decoded = decodeLeafBody(partBody, cte)
            if (contentType.contains("html")) htmlParts += decoded else textParts += decoded
        }
        return when {
            textParts.isNotEmpty() && textParts.joinToString("\n").isNotBlank() ->
                textParts.joinToString("\n")
            htmlParts.isNotEmpty() -> htmlParts.joinToString("\n")
            else -> raw
        }
    }

    private fun decodeLeafBody(body: String, explicitEncoding: String = ""): String {
        var content = body
        var enc = explicitEncoding.trim().lowercase()
        // Strip synthetic or MIME leaf headers if present at the top.
        if (content.startsWith("Content-Transfer-Encoding:", ignoreCase = true) ||
            content.startsWith("Content-Type:", ignoreCase = true) ||
            content.startsWith("MIME-Version:", ignoreCase = true)
        ) {
            val splitIdx = content.indexOf("\r\n\r\n").let { c ->
                if (c >= 0) c + 4 else content.indexOf("\n\n").let { l -> if (l >= 0) l + 2 else -1 }
            }
            if (splitIdx > 0) {
                val hdr = content.substring(0, splitIdx)
                if (enc.isEmpty()) {
                    enc = Regex("""(?im)^Content-Transfer-Encoding:\s*([^\r\n;]+)""")
                        .find(hdr)?.groupValues?.get(1)?.trim()?.lowercase().orEmpty()
                }
                content = content.substring(splitIdx)
            }
        }
        if (enc == "base64" || (enc.isEmpty() && looksLikeBase64Block(content))) {
            val decoded = decodeBase64(content)
            if (decoded.isNotBlank()) return decoded
        }
        return decodeQuotedPrintable(content)
    }

    private fun looksLikeBase64Block(s: String): Boolean {
        val compact = s.replace(Regex("""[\r\n\s]"""), "")
        if (compact.length < 24 || compact.length % 4 != 0) return false
        return Regex("""^[A-Za-z0-9+/]+=*$""").matches(compact)
    }

    fun decodeBase64(input: String): String {
        val bytes = decodeBase64Bytes(input)
        return if (bytes.isEmpty()) "" else String(bytes, Charsets.UTF_8)
    }

    private fun decodeBase64Bytes(input: String): ByteArray {
        val clean = input.filter { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '+' || it == '/' || it == '=' }
        if (clean.length < 4) return ByteArray(0)
        val out = java.io.ByteArrayOutputStream()
        var i = 0
        fun valOf(c: Char): Int = when (c) {
            in 'A'..'Z' -> c.code - 'A'.code
            in 'a'..'z' -> c.code - 'a'.code + 26
            in '0'..'9' -> c.code - '0'.code + 52
            '+' -> 62
            '/' -> 63
            else -> -1
        }
        while (i + 3 < clean.length) {
            val c0 = valOf(clean[i])
            val c1 = valOf(clean[i + 1])
            if (c0 < 0 || c1 < 0) break
            val b2 = clean[i + 2]
            val b3 = clean[i + 3]
            val c2 = if (b2 == '=') 0 else valOf(b2)
            val c3 = if (b3 == '=') 0 else valOf(b3)
            if (c2 < 0 || c3 < 0) break
            val triple = (c0 shl 18) or (c1 shl 12) or (c2 shl 6) or c3
            out.write((triple shr 16) and 0xFF)
            if (b2 != '=') out.write((triple shr 8) and 0xFF)
            if (b3 != '=') out.write(triple and 0xFF)
            i += 4
        }
        return out.toByteArray()
    }

    private fun stripHtml(decodedInput: String): String {
        var text = decodedInput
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
        val decodedFrom = decodeRfc2047(from)
        val decodedSubject = decodeRfc2047(subject)
        val combined = "$decodedFrom $decodedSubject $plainSnippet".lowercase()
        if (mailIgnorePhrases.any { it in combined }) return false
        if (SmsParser.isIgnorable("$decodedSubject $plainSnippet")) return false
        val hasSenderSignal = bankDomainOrSenderSignals.any { it in decodedFrom.lowercase() }
        val hasTxnVerb = transactionVerbRegex.containsMatchIn("$decodedSubject $plainSnippet")
        val hasMoneyOrBank = amountRegex.containsMatchIn("$decodedSubject $plainSnippet") ||
            listOf("upi", "a/c", "acct", "card", "transaction", "debited", "credited", "spent")
                .any { it in "$decodedSubject $plainSnippet".lowercase() }
        return (hasSenderSignal && hasMoneyOrBank) || (hasTxnVerb && amountRegex.containsMatchIn("$decodedSubject $plainSnippet"))
    }

    /** Runs Trace's full SMS parser + foreign-currency/review logic over extracted email text. */
    fun classifyEmail(from: String, subject: String, rawBody: String, timestampMillis: Long): SmsOutcome {
        val decodedFrom = decodeRfc2047(from)
        val decodedSubject = decodeRfc2047(subject)
        val plain = extractPlainText(rawBody)
        if (!looksLikeFinancialAlert(decodedFrom, decodedSubject, plain)) return SmsOutcome.Ignored
        val full = listOf(decodedSubject, plain)
            .filter { it.isNotBlank() }
            .joinToString("\n")
            .take(1500)
        if (SmsParser.isIgnorable(full)) return SmsOutcome.Ignored
        val parsed = SmsParser.parse(full, decodedFrom)
        if (parsed != null) return SmsOutcome.Parsed(parsed)
        if (SmsParser.isForeignTransaction(full)) return SmsOutcome.NeedsReview
        return if (amountRegex.containsMatchIn(full) && transactionVerbRegex.containsMatchIn(full)) {
            SmsOutcome.NeedsReview
        } else {
            SmsOutcome.Ignored
        }
    }
}
