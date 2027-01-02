package com.jason.trace.core

/**
 * Decides what happens to one incoming SMS (spec §3) — PURE Kotlin,
 * unit-tested with synthetic messages. The repository does the
 * database work; this object only classifies.
 *
 *   Ignored     — OTPs, failed/cancelled payments, balance alerts,
 *                 offers, and anything from an unknown sender.
 *                 Never stored. (Spec: OTPs and failed payments are
 *                 ignored completely.)
 *   Parsed      — a completed transaction the parser understood.
 *   NeedsReview — from a known bank/payment sender and looks like a
 *                 real transaction (an amount + a money word) but
 *                 fits no parser template. Stored as unparsed and
 *                 shown in the review queue — never silently dropped.
 */
sealed interface SmsOutcome {
    data object Ignored : SmsOutcome
    data class Parsed(val parsed: ParsedSms) : SmsOutcome
    data object NeedsReview : SmsOutcome
}

object SmsIngest {

    private val amountRegex = Regex(
        """(?:Rs\.?|INR|₹)\s*[0-9][0-9,]*""",
        RegexOption.IGNORE_CASE
    )

    // Money words that make an unparsable message look like a real
    // transaction rather than an alert or an offer. "payment" is in
    // here on purpose ("Rs.250 payment to SWIGGY"); failed payments
    // never reach this check because isIgnorable() runs first.
    private val transactionKeywords = listOf(
        "debited", "debit", "credited", "credit", "paid", "spent",
        "received", "sent", "withdrawn", "refund", "deducted",
        "purchase", "transferred", "payment"
    )

    fun classify(sender: String?, body: String, timestampMillis: Long): SmsOutcome {
        if (SmsParser.isIgnorable(body)) return SmsOutcome.Ignored
        // Promotional TRAI suffix: never a transaction, never review.
        if (sender?.trim()?.uppercase()?.endsWith("-P") == true) {
            return SmsOutcome.Ignored
        }
        if (!SmsSender.isKnownBankOrPaymentSender(sender)) {
            // rc13: transaction-like SMS from an unknown sender must
            // not vanish silently (Jason: 728 checked, only 2 JIO*
            // senders ever matched, 0 review). Surface it in the
            // review queue for the user to approve or dismiss.
            val lowerUnknown = body.lowercase()
            val hasAmount = amountRegex.containsMatchIn(body)
            val hasVerb = transactionKeywords.any { lowerUnknown.contains(it) }
            return if (hasAmount && hasVerb) SmsOutcome.NeedsReview
            else SmsOutcome.Ignored
        }
        val parsed = SmsParser.parse(body, sender.orEmpty())
        if (parsed != null) return SmsOutcome.Parsed(parsed)
        if (SmsParser.isForeignTransaction(body)) return SmsOutcome.NeedsReview

        val lower = body.lowercase()
        val hasAmount = amountRegex.containsMatchIn(body)
        val hasVerb = transactionKeywords.any { lower.contains(it) }
        return if (hasAmount && hasVerb) SmsOutcome.NeedsReview else SmsOutcome.Ignored
    }
}
