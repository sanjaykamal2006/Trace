package com.jason.trace.core

/**
 * Pure-Kotlin bank, card-issuer, and payment-app detector.
 * Identifies which bank or account paid/received a transaction from
 * TRAI SMS sender IDs, bank alert domains, and message wording—while
 * ignoring counterparty UPI VPA handles (like "@okhdfcbank") so another
 * person's handle is never mistaken for the user's own bank.
 */
object BankDetector {

    private data class BankRule(
        val displayName: String,
        val senderCodes: List<String>,
        val bodyPatterns: List<Regex>
    )

    private val vpaHandleRegex = Regex("""[A-Za-z0-9._-]+@[A-Za-z0-9._-]+""")

    private val rules: List<BankRule> = listOf(
        BankRule(
            displayName = "Slice",
            senderCodes = listOf("SLCBNK", "SLICE"),
            bodyPatterns = listOf(
                Regex("""\bslice\b(?:\s+(?:bank|a/c|acct|account|card|upi))?""", RegexOption.IGNORE_CASE),
                Regex("""-\s*slice\s*$""", RegexOption.IGNORE_CASE)
            )
        ),
        BankRule(
            displayName = "HDFC Bank",
            senderCodes = listOf("HDFC", "HDFCBK", "HDFCBN"),
            bodyPatterns = listOf(Regex("""\bhdfc(?:\s+bank|\s+card|\s+credit\s+card)?\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "ICICI Bank",
            senderCodes = listOf("ICICI", "ICICIB"),
            bodyPatterns = listOf(Regex("""\bicici(?:\s+bank|\s+card|\s+imobile)?\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "SBI",
            senderCodes = listOf("SBI", "SBIN", "SBIUPI", "SBICRD"),
            bodyPatterns = listOf(Regex("""\b(?:state\s+bank\s+of\s+india|sbi(?:\s+bank|\s+card|\s+upi)?)\b|-\s*sbi\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "Axis Bank",
            senderCodes = listOf("AXIS", "AXISBK"),
            bodyPatterns = listOf(Regex("""\baxis(?:\s+bank|\s+card)?\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "Kotak Bank",
            senderCodes = listOf("KOTAK", "KOTAKB"),
            bodyPatterns = listOf(Regex("""\bkotak(?:\s+mahindra)?(?:\s+bank)?\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "IDFC First",
            senderCodes = listOf("IDFC", "IDFCFB"),
            bodyPatterns = listOf(Regex("""\bidfc(?:\s+first)?(?:\s+bank)?\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "Yes Bank",
            senderCodes = listOf("YESBANK", "YESBNK"),
            bodyPatterns = listOf(Regex("""\byes\s*bank\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "Federal Bank",
            senderCodes = listOf("FEDERAL", "FEDBNK", "FDRLBN"),
            bodyPatterns = listOf(Regex("""\bfederal\s*bank\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "IndusInd Bank",
            senderCodes = listOf("INDUSIND", "INDUSB"),
            bodyPatterns = listOf(Regex("""\bindusind(?:\s+bank)?\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "Bank of Baroda",
            senderCodes = listOf("BARODA", "BOB", "BOBSMS", "BOBTXN"),
            bodyPatterns = listOf(Regex("""\bbank\s+of\s+baroda\b|\bbob\s+(?:bank|card|upi)\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "Canara Bank",
            senderCodes = listOf("CANARA", "CANBNK"),
            bodyPatterns = listOf(Regex("""\bcanara(?:\s*bank)?\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "PNB",
            senderCodes = listOf("PNB", "PNBSMS", "PNBBNK"),
            bodyPatterns = listOf(Regex("""\b(?:punjab\s+national\s+bank|pnb)\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "Union Bank",
            senderCodes = listOf("UNION", "UBOI", "UNIONB"),
            bodyPatterns = listOf(Regex("""\bunion\s+bank\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "Indian Bank",
            senderCodes = listOf("INDBNK", "INDIAN"),
            bodyPatterns = listOf(Regex("""\bindian\s+bank\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "Bank of India",
            senderCodes = listOf("BOIIND", "BANKOFINDIA"),
            bodyPatterns = listOf(Regex("""\b(?:bank\s+of\s+india|boi\s*-)\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "Central Bank",
            senderCodes = listOf("CENTBK", "CENTRAL"),
            bodyPatterns = listOf(Regex("""\bcentral\s+bank\b|-\s*cboi\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "City Union Bank",
            senderCodes = listOf("CUBANK", "CITYUNION"),
            bodyPatterns = listOf(Regex("""\bcity\s+union(?:\s+bank)?\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "RBL Bank",
            senderCodes = listOf("RBL", "RBLBNK"),
            bodyPatterns = listOf(Regex("""\brbl(?:\s+bank)?\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "AU Small Finance",
            senderCodes = listOf("AUBANK", "AUFIN"),
            bodyPatterns = listOf(Regex("""\bau\s+(?:small\s+finance|bank)\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "Jupiter",
            senderCodes = listOf("JUPITER", "JUPITR"),
            bodyPatterns = listOf(Regex("""\bjupiter\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "Fi Money",
            senderCodes = listOf("FIAPP"),
            bodyPatterns = listOf(Regex("""\bfi\s+money\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "Tide Card",
            senderCodes = listOf("TIDEPF", "TIDE"),
            bodyPatterns = listOf(Regex("""\btide(?:\s+expense\s+card)?\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "Amex",
            senderCodes = listOf("AMEX"),
            bodyPatterns = listOf(Regex("""\b(?:american\s+express|amex)\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "HSBC",
            senderCodes = listOf("HSBC"),
            bodyPatterns = listOf(Regex("""\bhsbc\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "OneCard",
            senderCodes = listOf("ONECARD", "ONECRD"),
            bodyPatterns = listOf(Regex("""\bone\s*card\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "IOB",
            senderCodes = listOf("IOB"),
            bodyPatterns = listOf(Regex("""\b(?:indian\s+overseas\s+bank|iob)\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "South Indian Bank",
            senderCodes = listOf("SIB", "SOUTHBANK"),
            bodyPatterns = listOf(Regex("""\bsouth\s+indian\s+bank\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "Karur Vysya",
            senderCodes = listOf("KVB", "KARUR"),
            bodyPatterns = listOf(Regex("""\b(?:karur\s+vysya|kvb)\b""", RegexOption.IGNORE_CASE))
        ),
        BankRule(
            displayName = "IDBI Bank",
            senderCodes = listOf("IDBI"),
            bodyPatterns = listOf(Regex("""\bidbi(?:\s+bank)?\b""", RegexOption.IGNORE_CASE))
        )
    )

    fun detectBankName(
        sourceSender: String,
        sourceBody: String,
        accountLast4: String? = null,
        mode: String? = null
    ): String? {
        // Strip counterparty UPI VPAs (e.g. name@okhdfcbank) before scanning body.
        val bodyWithoutVpas = vpaHandleRegex.replace(sourceBody, " ")
        for (rule in rules) {
            if (rule.bodyPatterns.any { it.containsMatchIn(bodyWithoutVpas) }) {
                return rule.displayName
            }
        }
        val senderUpper = sourceSender.trim().uppercase()
        if (senderUpper.isNotEmpty()) {
            val dltTokens = senderUpper.split("-")
                .map { it.filter { c -> c.isLetterOrDigit() } }
                .filter { it.isNotEmpty() }
            for (rule in rules) {
                if (rule.senderCodes.any { code ->
                        dltTokens.any { tok -> tok == code || tok.startsWith(code) } ||
                            senderUpper.contains(code.lowercase(), ignoreCase = true)
                    }
                ) {
                    return rule.displayName
                }
            }
        }
        val paymentApp = NotificationParser.PAYMENT_APPS[sourceSender.trim()]
        if (paymentApp != null) return paymentApp
        if (mode != null && mode in NotificationParser.PAYMENT_APPS.values) return mode
        return null
    }

    fun formatAccountLabel(bankName: String?, accountLast4: String?): String? {
        val bank = bankName?.trim()?.ifBlank { null }
        val tail = accountLast4?.trim()?.ifBlank { null }
        return when {
            bank != null && tail != null -> "$bank ••$tail"
            bank != null -> bank
            tail != null -> "A/c ••$tail"
            else -> null
        }
    }

    fun detectAccountLabel(
        sourceSender: String,
        sourceBody: String,
        accountLast4: String? = null,
        mode: String? = null
    ): String? {
        val bank = detectBankName(sourceSender, sourceBody, accountLast4, mode)
        return formatAccountLabel(bank, accountLast4)
    }

    /**
     * Resolves the payment app or rail ("Google Pay", "PhonePe", "Paytm", "BHIM",
     * "CRED", "Amazon Pay", "WhatsApp Pay", "Card", "Cash", "UPI", etc.) while
     * distinguishing app from bank.
     */
    fun detectPaymentAppName(
        sourceSender: String,
        sourceBody: String,
        mode: String? = null
    ): String? {
        val cleanMode = mode?.trim()?.ifBlank { null }
        val appFromPkg = NotificationParser.PAYMENT_APPS[sourceSender.trim()]
        if (appFromPkg != null) return appFromPkg
        if (cleanMode != null && cleanMode in NotificationParser.PAYMENT_APPS.values) return cleanMode
        val lower = sourceBody.lowercase()
        return when {
            "google pay" in lower || "gpay" in lower || "@okaxis" in lower || "@okicici" in lower ||
                "@okhdfcbank" in lower || "@oksbi" in lower -> "Google Pay"
            "phonepe" in lower || "@ybl" in lower || "@ibl" in lower || "@axl" in lower -> "PhonePe"
            "paytm" in lower || "@ptyes" in lower || "@ptsbi" in lower -> "Paytm"
            "cred.club" in lower || "cred pay" in lower -> "CRED"
            "amazon pay" in lower -> "Amazon Pay"
            "bhim" in lower || "@upi" in lower -> "BHIM"
            cleanMode.equals("CARD", ignoreCase = true) -> "Card"
            cleanMode.equals("ATM", ignoreCase = true) -> "ATM Cash"
            cleanMode.equals("CASH", ignoreCase = true) -> "Cash"
            cleanMode.equals("NEFT", ignoreCase = true) -> "NEFT"
            cleanMode.equals("IMPS", ignoreCase = true) -> "IMPS"
            cleanMode.equals("UPI", ignoreCase = true) || "upi" in lower -> "UPI"
            else -> cleanMode
        }
    }

    fun isSpecificPaymentApp(mode: String?): Boolean {
        val clean = mode?.trim() ?: return false
        return clean in NotificationParser.PAYMENT_APPS.values ||
            clean in setOf("Google Pay", "PhonePe", "Paytm", "BHIM", "CRED", "Amazon Pay", "WhatsApp Pay")
    }
}
