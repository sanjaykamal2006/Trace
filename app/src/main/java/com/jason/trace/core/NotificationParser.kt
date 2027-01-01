package com.jason.trace.core

/**
 * Slice 8: payment-app notifications.
 *
 * SMS is the primary source; notifications catch payments where the
 * bank SMS is delayed or missing, and they are the fallback if Play
 * ever rejects the SMS permission. Only known payment/bank apps are
 * read — Trace never looks at messages, mail, or anything else —
 * and everything is parsed on-device. Dedupe against SMS happens in
 * the repository (same UTR, or same amount+merchant within 10 min).
 */
object NotificationParser {

    /** Package -> display name / payment mode label. */
    val PAYMENT_APPS: Map<String, String> = mapOf(
        "com.google.android.apps.nbu.paisa.user" to "Google Pay",
        "com.phonepe.app" to "PhonePe",
        "net.one97.paytm" to "Paytm",
        "in.org.npci.upiapp" to "BHIM",
        "com.whatsapp" to "WhatsApp Pay",
        "in.amazon.mShop.android.shopping" to "Amazon Pay",
        "com.dreamplug.androidapp" to "CRED",
        "com.sbi.lotusintouch" to "SBI YONO",
        "com.snapwork.hdfc" to "HDFC Bank",
        "com.csam.icici.bank.imobile" to "ICICI iMobile",
        "com.axis.mobile" to "Axis Mobile",
        "com.msf.kbank.mobile" to "Kotak",
        "com.bankofbaroda.mconnect" to "Bank of Baroda",
        "com.infrasoft.uboi" to "Union Bank",
        "com.fss.pnbpsp" to "PNB One",
        "com.canarabank.mobility" to "Canara Bank",
        "com.idbibank" to "IDBI Bank",
        "com.federalbank" to "Federal Bank",
        "com.iexceed.appzillon.ippbMB" to "IPPB",
        "com.jio.myjio" to "JioPay",
        "com.mobikwik_new" to "MobiKwik",
        "com.freecharge.android" to "Freecharge",
        "com.airtel.money" to "Airtel Money"
    )

    val EMAIL_APPS: Map<String, String> = mapOf(
        "com.google.android.gm" to "Gmail",
        "com.microsoft.office.outlook" to "Outlook",
        "com.yahoo.mobile.client.android.mail" to "Yahoo Mail",
        "com.samsung.android.email.provider" to "Samsung Email",
        "com.fsck.k9" to "K-9 Mail",
        "me.bluemail.mail" to "BlueMail",
        "ch.protonmail.android" to "Proton Mail",
        "proton.android.mail" to "Proton Mail"
    )

    private val bankSignals = listOf(
        "a/c", "acct", "account", "upi", "hdfc", "icici", "sbi", "axis", "kotak",
        "idfc", "yes bank", "bob", "pnb", "canara", "federal", "indusind",
        "rbl", "debited", "credited", "vpa", "utr", "card"
    )

    fun isPaymentApp(packageName: String): Boolean = packageName in PAYMENT_APPS

    fun isEmailApp(packageName: String): Boolean = packageName in EMAIL_APPS

    fun isSupportedApp(
        packageName: String,
        allowEmailNotifications: Boolean = false
    ): Boolean = isPaymentApp(packageName) || (allowEmailNotifications && isEmailApp(packageName))

    private val ignorePhrases = listOf(
        "otp", "failed", "declined", "unsuccessful", "cancelled",
        "canceled", "pending", "processing", "request", "collect",
        "offer", "cashback won", "scratch", "reward", "expires",
        "bill due", "reminder", "low balance", "balance is"
    )

    private val amountRegex = Regex(
        "(?:₹|Rs\\.?|INR)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)",
        RegexOption.IGNORE_CASE
    )

    private val utrRegex = Regex(
        "(?:UPI Ref(?:erence)?(?: No)?|UTR|Ref No)[:\\s]*([0-9]{10,})",
        RegexOption.IGNORE_CASE
    )

    /**
     * Classify a payment or email notification so foreign-currency
     * alerts route to Review rather than reading Avl Limit as spend.
     */
    fun classify(
        packageName: String,
        title: String,
        text: String,
        allowEmailNotifications: Boolean = false
    ): SmsOutcome {
        if (!isSupportedApp(packageName, allowEmailNotifications)) return SmsOutcome.Ignored
        val combined = "$title $text".trim()
        val lower = combined.lowercase()
        if (ignorePhrases.any { it in lower } || SmsParser.isIgnorable(combined)) {
            return SmsOutcome.Ignored
        }
        if (isEmailApp(packageName) && bankSignals.none { it in lower }) {
            return SmsOutcome.Ignored
        }
        val parsed = parse(packageName, title, text, allowEmailNotifications)
        if (parsed != null) return SmsOutcome.Parsed(parsed)
        if (SmsParser.isForeignTransaction(combined)) return SmsOutcome.NeedsReview
        return SmsOutcome.Ignored
    }

    /**
     * Parse a payment notification, or null if it is not a completed
     * transaction. [title] and [text] are the notification's fields.
     */
    fun parse(
        packageName: String,
        title: String,
        text: String,
        allowEmailNotifications: Boolean = false
    ): ParsedSms? {
        if (!isSupportedApp(packageName, allowEmailNotifications)) return null
        val combined = "$title $text".trim()
        val lower = combined.lowercase()
        if (ignorePhrases.any { it in lower } || SmsParser.isIgnorable(combined)) return null
        if (isEmailApp(packageName) && bankSignals.none { it in lower }) return null

        val transactionText = SmsParser.stripBalanceTail(combined)
        val amountMatch = amountRegex.find(transactionText) ?: return null
        val amountPaise = Money.parseRupeesToPaise(amountMatch.groupValues[1])
            ?: return null

        var direction = when {
            "refund" in lower -> Direction.REFUND
            listOf("received", "credited", "added to", "money in")
                .any { it in lower } -> Direction.CREDIT
            listOf("paid", "sent", "debited", "payment of", "spent", "transferred")
                .any { it in lower } -> Direction.DEBIT
            else -> return null
        }
        if (direction == Direction.DEBIT && SmsParser.isCreditCardBillPayment(lower)) {
            direction = Direction.SELF_TRANSFER
        }

        val merchant = extractMerchant(combined, direction)
            ?.let { Categories.normaliseMerchant(it) }
            ?.ifBlank { null }
        val utr = utrRegex.find(combined)?.groupValues?.get(1)

        return ParsedSms(
            amountPaise = amountPaise,
            direction = direction,
            merchant = merchant,
            utr = utr,
            accountLast4 = null,
            mode = PAYMENT_APPS[packageName] ?: EMAIL_APPS[packageName]
        )
    }

    private fun extractMerchant(text: String, direction: Direction): String? {
        val patterns = when (direction) {
            Direction.CREDIT, Direction.REFUND -> listOf(
                Regex("from\\s+(.+?)(?:\\.|$|\\s+via\\s|\\s+on\\s)", RegexOption.IGNORE_CASE)
            )
            else -> listOf(
                Regex("to\\s+(.+?)(?:\\.|$|\\s+via\\s|\\s+on\\s|\\s+UPI)", RegexOption.IGNORE_CASE),
                Regex("at\\s+(.+?)(?:\\.|$|\\s+via\\s)", RegexOption.IGNORE_CASE)
            )
        }
        for (pattern in patterns) {
            val raw = pattern.find(text)?.groupValues?.get(1)?.trim()
            if (!raw.isNullOrBlank() && raw.length in 2..60 &&
                raw.any { it.isLetter() } &&
                !raw.contains("₹") && !raw.lowercase().startsWith("your")
            ) {
                return raw.trim('.', ' ')
            }
        }
        return null
    }
}
