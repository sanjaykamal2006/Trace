package com.jason.trace.core

/**
 * SMS parser core (spec §3) — PURE Kotlin, no Android dependencies,
 * so it is unit-testable on any machine.
 *
 * Slice 2 status: wired to a real SMS receiver (SmsReceiver) and to
 * the 90-day history import (SmsHistoryImporter) through SmsIngest.
 *
 * 25 Dec 2026: stress-tested against real-world Indian bank + UPI
 * formats researched from public sources (open-source parser
 * fixtures, per-bank format pages) — see RealWorldSmsParserTest.
 * Verified formats include SBI, HDFC, ICICI, Axis, Kotak, PNB,
 * Bank of Baroda, Canara, IDFC First, Yes Bank, Federal, Indian
 * Bank, Bank of India, Central Bank of India, and the shared
 * canonical GPay/PhonePe/Paytm UPI SMS. Formats change, and several
 * banks send the same event in more than one wording, so anything
 * unparsed still goes to the review queue instead of being dropped.
 *
 * Design: extract amount / direction / merchant / UTR / account last-4 /
 * mode with tolerant patterns that cover the major Indian bank + UPI
 * formats. Anything that is not clearly a completed transaction
 * (OTP, failed, declined, balance-only, offers) returns null and must
 * be discarded by the caller — never stored. In slice 2, messages from
 * whitelisted senders that look financial but don't parse go to a
 * review queue instead of being silently dropped.
 */
data class ParsedSms(
    val amountPaise: Long,
    val direction: Direction,
    val merchant: String?,
    val utr: String?,
    val accountLast4: String?,
    val mode: String?, // UPI / CARD / IMPS / NEFT / ATM, when stated
    val bankName: String? = null
)

object SmsParser {

    private val ignorePhrases = listOf(
        "otp", "one time password", "one-time password",
        "collect request", "failed", "declined", "unsuccessful", "cancelled", "canceled",
        "could not be processed", "transaction declined",
        "do not share", "never share",
        // Not a completed transaction: a debit that hasn't happened yet.
        "will be debited", "will be deducted",
        // Promotional wallet credits, not income: "You have received
        // Rs. 300 in your JioMart wallet and it expires soon! Click
        // to shop now" — expiring promo balance with a shopping link.
        // A real bank credit never says any of these.
        "expires soon", "click to shop", "shop now on"
    )

    // V1 is INR-only. A foreign-currency card spend ("USD 11.80 spent
    // ... Avl Limit: INR 17,95,899.53") must not be recorded as the
    // INR limit — ignore the whole message.
    private val foreignCurrencyRegex = Regex(
        """\b(USD|EUR|GBP|AED|SGD|AUD|CAD|CHF|JPY|CNY|HKD)\b""",
        RegexOption.IGNORE_CASE
    )

    private val amountRegex = Regex(
        """(?:Rs\.?|INR|₹)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )

    // SBI UPI debits carry no currency marker at all:
    // "A/C X1001 debited by 305.0 on date 08Oct25 ..."
    private val bareAmountRegex = Regex(
        """(?:debited|credited)\s+(?:by|for|with)\s+([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )

    // Reference labels seen in the wild: UTR, UPI Ref (No), Ref (No),
    // Refno, RRN (IDFC/Indian Bank), IMPS:, UPI: (ICICI), Txn ID.
    // NEFT refs look like "Ref No./XUTR/IN22AB12CD34EF56" — the "/"
    // separator matters.
    private val utrRegex = Regex(
        """(?:UTR|UPI\s*Ref(?:erence)?(?:\s*(?:No|ID)\.?)?|Ref(?:erence)?\s*(?:(?:No|ID)\.?)?|RRN|IMPS|UPI|Txn(?:\s*ID)?)[:\s/.]*([A-Z0-9]{8,22})""",
        RegexOption.IGNORE_CASE
    )

    // "UPI/P2M/<12-digit ref>/<MERCHANT>" (Axis) — the ref is a path
    // segment, not a labelled value.
    private val upiPathUtrRegex = Regex(
        """UPI/(?:P2[AM]/)?([0-9]{8,22})/""",
        RegexOption.IGNORE_CASE
    )

    // Account masks vary wildly: X1234, XX1234, XX123 (3 digits,
    // ICICI/Canara), *1234, **4921, XXXXXX7788, XX345678 (6 digits,
    // Bank of Baroda). Capture 3–6 digits and keep the last 4.
    // "AC XX5566" (Kotak) is a bare "AC", not "A/c".
    private val accountRegexes = listOf(
        Regex("""(?:A/c|Acct|Account|Card|AC)(?:\s*(?:no\.?|ending|xx+|\*+))*\s*[*Xx]*([0-9]{3,6})\b""", RegexOption.IGNORE_CASE),
        Regex("""ending\s+(?:in\s+)?[*Xx]*([0-9]{3,6})\b""", RegexOption.IGNORE_CASE)
    )

    // End of a merchant capture. "Ref<digits>" ends it (SBI "trf to
    // AAHARA CAFE Refno 100000000001"), as do "thru" (PNB), "using"
    // and a bare "@" (VPA handle follows). A decimal point inside a
    // number is NOT a sentence end — the gap pattern below handles it.
    private const val MERCHANT_END =
        """(?:\s+on\s|\s+via\s|\s+from\s|\s+thru\s|\s+using\s|\s+(?:RRN|UTR)\b|@|;|\s+Ref(?:erence)?(?:\s*No\.?)?\s+[0-9]|\.|,|\r?\n|${'$'})"""

    // Gap between a direction verb and the merchant: any characters
    // except a sentence-ending ".", while allowing decimal points
    // ("Rs 1,299.00", "Rs. 599") and "No." ("A/c No. XX1234").
    private const val GAP = """(?:[^.]|\.(?=\s*\d)|(?i:(?<=\bNo)|(?<=\bRs))\.)*?"""

    // Ordered: most specific merchant patterns first.
    private val merchantRegexes = listOf(
        // Multiline/tabular alerts (Slice, Jupiter, Fi, bank email alerts):
        // "From\nMs ESAIVANI S\nRRN" or "Paid to\nSwiggy"
        Regex("""(?im)^(?:From|Paid\s+to|Sent\s+to|Transferred\s+to|Received\s+from|Beneficiary|Payee|Merchant|Recipient|To)\s*[:\-]?\s*(?:\r?\n\s*|[ \t]+)([A-Za-z0-9 &.'*-]{2,60}?)\s*(?=\r?\n|$)""", RegexOption.IGNORE_CASE),
        Regex("""UPI\s+payment\s+of\s+Rs\.?\s*[0-9,]+(?:\.[0-9]{1,2})?\s+to\s+([A-Za-z0-9 &.'*-]{2,40}?)(?:\s+via\s|\s+on\s|\s+from\s|\.|,|\r?\n|$)""", RegexOption.IGNORE_CASE),
        // "in favour of NAME" / "beneficiary NAME" / "merchant: NAME"
        Regex("""(?:in favou?r of|beneficiary|merchant)[:\s]+([A-Za-z0-9 &.'*-]{2,40}?)(?:\s+via\s|\s+on\s|\s+from\s|\.|,|$)""", RegexOption.IGNORE_CASE),
        // "txn at NAME" / "transaction at NAME" / "payment at NAME"
        Regex("""(?:txn|transaction|payment|purchase)\s+at\s+([A-Za-z0-9 &.'*-]{2,40}?)(?:\s+on\s|\s+via\s|\s+from\s|\.|,|$)""", RegexOption.IGNORE_CASE),
        // "debited for NAME" / "paid for NAME" (subscriptions, bills)
        Regex("""(?:debited|paid|charged)\s+for\s+([A-Za-z0-9 &.'*-]{2,40}?)(?:\s+on\s|\s+via\s|\s+from\s|\.|,|$)""", RegexOption.IGNORE_CASE),
        // "Paid Rs.250 to SWIGGY via UPI" / "payment to NAME"
        Regex("""(?:paid|payment|sent|transferred)(?:\s+Rs\.?\s*[0-9,]+(?:\.[0-9]{1,2})?)?\s+to\s+([A-Za-z0-9 &.'*-]{2,40}?)(?:\s+via\s|\s+on\s|\s+from\s|\.|,|$)""", RegexOption.IGNORE_CASE),
        // "UPI payment of Rs.250 to NAME" / "towards NAME"
        Regex("""(?:UPI|IMPS|NEFT)(?:\s+payment)?$GAP\b(?:to|towards)\s+([A-Za-z0-9 &.'*-]{2,40}?)(?:\s+via\s|\s+on\s|\s+from\s|\.|,|$)""", RegexOption.IGNORE_CASE),
        // Refund merchant: "Refund of INR 599 against your Aqualogica order"
        Regex("""refund$GAP\b(?:against|for)(?:\s+your)?\s+([A-Za-z0-9 &.'*-]{2,40}?)(?:\s+order\b|\.|,|$)""", RegexOption.IGNORE_CASE),
        // "debited ... at NAME" / "spent at NAME"
        Regex("""(?:debited|spent|purchase)$GAP\bat\s+([A-Za-z0-9 &.'*-]{2,40}?)(?:\s+on\s|\s+from\s|\.|,|$)""", RegexOption.IGNORE_CASE),
        // Subscription activation: "Premium 1 Month is successfully
        // activated on your JioHotstar account ... Amount paid:
        // Rs.299.00" — the merchant is the service named before
        // "account", and there is no "paid to X" wording at all.
        Regex("""activated on your\s+([A-Za-z0-9 &.'*-]{2,40}?)\s+account\b""", RegexOption.IGNORE_CASE),
        // GoKwik refund: "Refund of INR 599.00 against your
        // Aqualogica order 123... has been processed."
        Regex("""(?:against your|for)\s+([A-Za-z0-9 &.'*-]{2,40}?)\s+order\b""", RegexOption.IGNORE_CASE),
        // "Info: UPI/123456789012/SWIGGY/..." or "UPI/P2M/.../MERCHANT"
        Regex("""UPI/(?:P2[AM]/)?[0-9]{6,}/([A-Za-z0-9 &.'*-]{2,40})""", RegexOption.IGNORE_CASE),
        // "Info: BIL*NETFLIX" (ICICI bill payments)
        Regex("""Info:\s*[A-Z]{2,4}\*([A-Za-z0-9 &.'*-]{2,40}?)(?:\.|,|$)""", RegexOption.IGNORE_CASE),
        // "to VPA swiggy@okhdfc" / "to VPA 9876543210@paytm (Name)"
        Regex("""to VPA\s+([A-Za-z0-9._-]+)@""", RegexOption.IGNORE_CASE),
        // Yes Bank card: "Card X3349 @UPI_MOHAMMED AKRAM 23-08-2025 ..."
        Regex("""@UPI_([A-Za-z0-9 &.'*-]{2,40}?)(?:\s+\d|\.|,|$)""", RegexOption.IGNORE_CASE),
        // "paid to SWIGGY" / "sent to someone" / "trf to AMAZON"
        Regex("""(?:paid|sent|transferred|trf)\s+to\s+([A-Za-z0-9 &.'*-]{2,60}?)$MERCHANT_END""", RegexOption.IGNORE_CASE),
        // "debited ... to SWIGGY" / "paid Rs.599 from slice a/c XX0111 to ZEE ENTERTAINMENT ENTERPRISES"
        Regex("""(?:debited|paid|sent|spent|purchase|transferred|deducted)$GAP\b(?:to|towards|at)\s+([A-Za-z0-9 &.'*-]{2,60}?)$MERCHANT_END""", RegexOption.IGNORE_CASE),
        // "at AMAZON on 12-Dec" (card spends)
        Regex("""\bat\s+([A-Za-z0-9 &.'*-]{2,40}?)(?:\s+on\s|\s+thru\s|\.|,|$)""", RegexOption.IGNORE_CASE),
        // Two-sided messages: "...; Dominos Pizza credited."
        // (ICICI) / "...; REDBUS credited." (IDFC)
        Regex(""";\s*([A-Za-z0-9 &.'*-]{2,40}?)\s+credited\b""", RegexOption.IGNORE_CASE),
        // credits: "from Rahul Sharma" / "received from AMAZON"
        Regex("""(?:received|credited)$GAP\bfrom\s+([A-Za-z0-9 &.'*-]{2,50}?)(?:\s+(?:on|via|RRN|UTR|Txn|Ref|Best|Avl)\b|@|;|\.|,|\r?\n|$)""", RegexOption.IGNORE_CASE),
        Regex("""\bfrom\s+([A-Za-z0-9 &.'*-]{2,50}?)(?:\s+(?:on|via|RRN|UTR|Txn|Ref|Best|Avl)\b|@|;|\.|,|\r?\n|$)""", RegexOption.IGNORE_CASE),
        // "by ABHISHEK PANWA thru UPI" (PNB credit) /
        // "By. NEXTBILLION TECHNOLOGY PRIVATE LIMI" (Central Bank NEFT)
        Regex("""\bby\.?\s+([A-Za-z0-9 &.'*-]{2,40}?)(?:\s+on\s|\s+via\s|\s+thru\s|\s+from\s|\.|,|-(?=[A-Z])|$)""", RegexOption.IGNORE_CASE),
        // "for LOADED FRIES REFUND CORNER" (PhonePe wallet)
        Regex("""\bfor\s+([A-Za-z0-9 &.'*-]{2,40}?)(?:\.|,|$)""", RegexOption.IGNORE_CASE),
        // Bare VPA handle: "Rs.1000.00 Cr. to merchant@okaxis"
        // (Bank of Baroda)
        Regex("""([A-Za-z0-9._-]{2,40})@""", RegexOption.IGNORE_CASE)
    )

    // Cr/Dr abbreviations ("Rs.1000.00 Cr.", "A/c XX123 Cr INR ...")
    // must sit next to an amount — a bare "Dr." could be a person's
    // title ("received from Dr. Anil Kumar").
    private val crRegex = Regex(
        """(?:(?:Rs\.?|INR|₹)\s*[0-9][0-9,]*(\.[0-9]{1,2})?\s*Cr\b|\bCr\s+(?:INR|Rs\.?|₹))""",
        RegexOption.IGNORE_CASE
    )
    private val drRegex = Regex(
        """(?:(?:Rs\.?|INR|₹)\s*[0-9][0-9,]*(\.[0-9]{1,2})?\s*Dr\b|\bDr\s+(?:INR|Rs\.?|₹))""",
        RegexOption.IGNORE_CASE
    )

    private val debitWordRegex = Regex(
        """\b(debited|spent|paid|sent|withdrawn|purchase|deducted|transferred|remitted|transfer\s+to|upi\s+payment\s+of)\b""",
        RegexOption.IGNORE_CASE
    )
    private val creditWordRegex = Regex(
        """\b(credited|received|deposited|reversed|reversal|transfer\s+received)\b""",
        RegexOption.IGNORE_CASE
    )

    /** True for OTPs, failed/cancelled/declined payments and other
     *  messages that must be ignored completely (spec) — used by
     *  SmsIngest so they never even reach the review queue. */
    fun isIgnorable(body: String): Boolean {
        val lower = body.lowercase()
        // GoKwik sends two SMS per refund: "initiated, will reflect
        // soon" then "processed". Counting both doubles the refund;
        // the initiated one is not money back yet, so ignore it and
        // keep the processed one.
        val refundInitiated = lower.contains("refund") &&
            lower.contains("initiated") && lower.contains("will reflect")
        return refundInitiated || ignorePhrases.any { lower.contains(it) }
    }

    /** True when a transaction SMS only names a foreign currency amount
     *  without an INR transaction amount (so SmsIngest routes it to Review). */
    fun isForeignTransaction(body: String): Boolean {
        if (isIgnorable(body)) return false
        val stripped = stripBalanceTail(body)
        val hasForeign = foreignCurrencyRegex.containsMatchIn(body)
        val hasInrAmount = (amountRegex.find(stripped) ?: bareAmountRegex.find(stripped)) != null
        val lower = body.lowercase()
        return hasForeign && !hasInrAmount &&
            (debitWordRegex.containsMatchIn(lower) || creditWordRegex.containsMatchIn(lower))
    }

    private val balanceTailRegex = Regex(
        """\b(?:Avl\.?\s*(?:Bal|Limit|Lmt)|Available\s*(?:Bal|Balance|Limit)|Curr\.?\s*Bal|Bal(?:ance)?\s*(?:is|:))\b(?:\s*(?:is|:|-))?\s*(?:Rs\.?|INR|₹)?\s*[0-9][0-9,]*(?:\.[0-9]{1,2})?(?:\s*(?:Cr|Dr))?\.?[^\r\n]*?(?=\r?\n|\s+\b(?:Transaction\s+date|From|To|Paid\s+to|Sent\s+to|RRN|UTR|Ref(?:erence)?)\b|$)""",
        RegexOption.IGNORE_CASE
    )

    fun stripBalanceTail(text: String): String =
        text.replace(balanceTailRegex, " ").trim()

    fun hasForeignCurrency(text: String): Boolean =
        foreignCurrencyRegex.containsMatchIn(text)

    fun isCreditCardBillPayment(lower: String): Boolean =
        Regex(
            """\b(?:credit\s+card\s+bill|cc\s+bill|cc\s+payment|card\s+bill\s+payment|payment\s+(?:for|towards)\s+(?:your\s+)?(?:[a-z]+\s+)?credit\s+card|towards?\s+(?:[a-z]+\s+)?credit\s+card|credit\s+card\s+(?:payment|dues)|cred\.club|cred\s+(?:club|app|pay|bill)|billdk.*credit\s*card)\b""",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(lower)

    fun isAtmWithdrawal(lower: String): Boolean =
        Regex("""\b(?:atm\s*(?:wdl|withdrawal|cash|txn)?|atw\b|cash\s+withdrawal)\b""", RegexOption.IGNORE_CASE)
            .containsMatchIn(lower)

    fun parse(body: String, sender: String = ""): ParsedSms? {
        val text = body.trim()
        if (text.isEmpty()) return null
        val lower = text.lowercase()

        // OTPs, failed/cancelled payments and future ("will be debited")
        // notices: ignore completely (spec).
        if (isIgnorable(text)) return null

        // Strip trailing Avl Limit / Balance clauses so foreign-currency
        // SMS never mistake "Avl Limit: INR 17,95,899.53" for a spend.
        val transactionText = stripBalanceTail(text)
        val amountMatch = amountRegex.find(transactionText) ?: bareAmountRegex.find(transactionText)
            ?: return null
        val amountPaise = Money.parseRupeesToPaise(amountMatch.groupValues[1]) ?: return null

        var direction = detectDirection(lower) ?: return null
        if (direction == Direction.DEBIT && isCreditCardBillPayment(lower)) {
            direction = Direction.SELF_TRANSFER
        }

        var merchant = merchantRegexes.firstNotNullOfOrNull { regex ->
            regex.find(text)?.groupValues?.get(1)?.let { cleanMerchant(it) }
        }
        // A cash deposit names the machine, not a merchant:
        // "... from Cash Acceptor Machine R0807030 at MAIN ROAD ..."
        if (lower.contains("cash acceptor")) merchant = null
        if (isAtmWithdrawal(lower) && (merchant == null || merchant.equals("ATM", ignoreCase = true))) {
            merchant = "ATM Cash Withdrawal"
        }

        val utr = utrRegex.find(text)?.groupValues?.get(1)
            ?.uppercase()
            ?.takeIf { it.any { c -> c.isDigit() } }
            ?: upiPathUtrRegex.find(text)?.groupValues?.get(1)

        val last4 = accountRegexes.firstNotNullOfOrNull {
            it.find(text)?.groupValues?.get(1)?.takeLast(4)
        }

        val mode = when {
            // Card first: a RuPay credit-card UPI payment ("Card X3349
            // @UPI_MOHAMMED AKRAM") mentions both UPI and the card —
            // the card is the funding instrument.
            isAtmWithdrawal(lower) -> "ATM"
            lower.contains("card") -> "CARD"
            lower.contains("upi") -> "UPI"
            lower.contains("imps") -> "IMPS"
            lower.contains("neft") -> "NEFT"
            lower.contains("atm") -> "ATM"
            else -> null
        }

        return ParsedSms(
            amountPaise = amountPaise,
            direction = direction,
            merchant = merchant?.let { Categories.normaliseMerchant(it) }?.ifBlank { null },
            utr = utr,
            accountLast4 = last4,
            mode = mode,
            bankName = BankDetector.detectBankName(sender, text, last4, mode)
        )
    }

    private fun detectDirection(lower: String): Direction? = when {
        // Refund first: "Rs.499 refunded / credited as refund" must not
        // count as income; it reduces category spend (spec). But a
        // shop literally called "REFUND CORNER" is a payment, not a
        // refund — so only verb forms count ("refunded", "refund of").
        lower.contains("refunded") ||
            lower.contains("refund of") ||
            lower.contains("refund received") -> Direction.REFUND
        // Kotak cashback is worded "Cashback ... sent to your A/c" —
        // money in despite "sent". But "cashback" alone is often an
        // offer ("Get up to Rs.500 cashback on your next recharge"),
        // so it only counts as a credit with "sent to your" or
        // "credited" next to it.
        lower.contains("cashback") &&
            (lower.contains("sent to your") || lower.contains("credited")) ->
            Direction.CREDIT
        // Outgoing NEFT is worded "credited to the beneficiary" — a
        // debit disguised as a credit.
        lower.contains("credited to the beneficiary") -> Direction.DEBIT
        debitWordRegex.containsMatchIn(lower) || drRegex.containsMatchIn(lower) ->
            Direction.DEBIT
        creditWordRegex.containsMatchIn(lower) || crRegex.containsMatchIn(lower) ->
            Direction.CREDIT
        else -> null // e.g. balance enquiry, offer SMS: not a transaction
    }

    fun looksLikeOpaqueId(raw: String?): Boolean {
        val t = raw?.trim().orEmpty()
        if (t.isEmpty()) return false
        val compact = t.replace("-", "")
        // 16+ char hex hashes / UUIDs / order hashes like "01a2cf6d123979078493bde1bf39731a"
        if (compact.length >= 16 &&
            compact.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' } &&
            compact.any { it.isDigit() }
        ) return true
        // 20+ char unbroken alphanumeric tokens containing digits (e.g. UMN / mandate refs)
        if (compact.length >= 20 &&
            compact.all { it.isLetterOrDigit() } &&
            compact.any { it.isDigit() } &&
            compact.any { it.isLetter() }
        ) return true
        return false
    }

    private val junkMerchants = listOf(
        "your account", "account", "bank", "upi", "ref",
        "upi payment", "payment", "upi transaction", "transaction",
        // Currency words & boilerplate words are never merchants.
        "rs", "inr", "amount", "balance", "available balance",
        "help", "support", "assistance", "queries", "any queries",
        "details", "more details", "information", "info",
        "customer care", "confirmation", "reference",
        "transaction details", "your reference", "us"
    )

    fun isJunkMerchant(raw: String?): Boolean {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty()) return false
        return junkMerchants.any { cleaned.equals(it, ignoreCase = true) }
    }

    private fun cleanMerchant(raw: String): String? {
        val cleaned = raw.trim()
            .trim('.', ',', '-', '/')
            .replace(Regex("\\s+"), " ")
        // Reject junk captures: pure numbers, opaque hex hashes, bank boilerplate, and
        // sources that are not merchants ("from Paytm wallet",
        // "sent to your A/c", "from Cash Acceptor Machine").
        if (cleaned.length < 2) return null
        if (cleaned.all { it.isDigit() || it == ' ' }) return null
        if (looksLikeOpaqueId(cleaned)) return null
        val lower = cleaned.lowercase()
        if (lower.startsWith("rs ") || lower.startsWith("rs.") || lower.contains("a/c") || lower.contains("cash acceptor") ||
            lower.contains("bank account") || lower.contains("noreply") || lower.contains("no-reply") ||
            lower.contains("donotreply") ||
            (lower == "wallet" || lower.endsWith(" wallet") && lower.contains("paytm")) || lower.startsWith("your ")
        ) return null
        if (isJunkMerchant(cleaned)) return null
        return cleaned
    }
}
