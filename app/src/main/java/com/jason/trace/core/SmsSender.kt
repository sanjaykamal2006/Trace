package com.jason.trace.core

/**
 * Sender whitelist (spec §3) — PURE Kotlin, unit-tested.
 *
 * Trace only ever reads SMS from known bank / payment senders.
 * Indian sender IDs look like "AD-HDFCBK", "VM-HDFCBK-S" or
 * "AX-SBIN": a two-letter prefix, the sender code, sometimes a
 * "-S"/"-D" suffix. We strip everything but letters/digits and
 * look for a known keyword, so all of those spellings match.
 *
 * Anything from any other sender is ignored outright, even if
 * its text happens to look like a transaction.
 */
object SmsSender {

    private val knownKeywords = listOf(
        // Banks
        "HDFC", "HDFCBK", "HDFCBN", "SBI", "SBIN", "SBIUPI", "ICICI", "ICICIB",
        "AXIS", "KOTAK", "PNB", "BARODA", "BOB", "CANARA", "CANBNK", "UNION",
        "IDFC", "IDFCFB", "YESBANK", "YESBNK", "INDUSIND", "FEDERAL", "FEDBNK",
        "FDRLBN", "RBL", "BANDHAN", "CENTRAL", "CENTBK", "IOB", "UCO", "INDIAN",
        "INDBNK", "BOIIND", "BANKOFINDIA", "MAHARASHTRA", "KARNATAKA",
        "TMB", "CITYUNION", "CUBANK", "JKBANK", "SARASWAT",
        // Fintech / small-finance senders seen on Jason's phone
        // 29 Dec 2026: Slice bank (JD/VA/JK/BT-SLCBNK-S/T, 119 of
        // 203 review-queue messages) and Tide Expense Card
        // (JD-TIDEPF-S). Without these, every real transaction
        // from his main account landed in the review queue.
        "SLCBNK", "TIDEPF", "GKKWIK",
        // UPI rails / generic UPI-activity header
        "UPIACT",
        // UPI apps / wallets
        "GPAY", "GOOGLEPAY", "PHONEPE", "PHONPE", "PAYTM", "BHIM", "AMAZONPAY",
        "MOBIKWIK", "FREECHARGE", "PAYZAPP", // bare JIO/AIRTEL removed:
        // JD-JIOMRT-S shopping matched as payment sender
        // Slice (SLCBNK), Tide, City Union Bank — Jason's actual
        // senders, found via rc13 import diagnostics (203 in review)
        "SLCBNK", "SLICE", "TIDE", "CUBANK", "CITYUNION",
        // Small finance + payments banks
        "AUBANK", "AUFIN", "EQUITAS", "UJJIVAN", "ESAF", "SURYODAY",
        "UTKARSH", "JANABANK", "FINCARE", "NSDL", "FINO", "IPPB",
        "AIRTELPAY", "JIOPAY", "JIOHTT", "JIOHOTSTAR", "PAYTMPAY",
        // Foreign / other private banks in India
        "DBS", "HSBC", "CITI", "STANCHART", "SCBANK", "DEUTSCHE",
        "BARCLAYS", "CSBBANK", "DHANLAXMI", "KVB", "KARUR", "LVB",
        "SIB", "SOUTHBANK", "TMB", "DCBBANK", "IDBI", "PSB", "MAHABK",
        // Fintech / neobank / payment gateways
        "JUPITER", "JUPITR", "FIAPP", "NIYO", "CRED", "RAZORPAY",
        "CASHFREE", "PAYU", "BILLDESK", "CCAVENUE", "OPENBANK",
        "WHATSAPP", "WAPAY", "BHIMUPI", "NPCI", "GOKWIK", "GKKWIK"
    )

    fun isKnownBankOrPaymentSender(sender: String?): Boolean {
        if (sender.isNullOrBlank()) return false
        // TRAI sender suffixes: "-P" is promotional, "-S" service,
        // "-T" transactional. A promo from a known brand is still a
        // promo — e.g. "JD-JIOMRT-P" ("You have received Rs. 300 in
        // your JioMart wallet and it expires soon!") is a shopping
        // offer, not money received. Never treat "-P" as a
        // transaction sender, even when the brand keyword matches.
        if (sender.trim().uppercase().endsWith("-P")) return false
        // Anchored DLT code: XX-CODE-S/T. Keyword must be the code
        // or code = keyword + banking suffix, so HDFCSHOP and
        // JIOMRT do not pass as payment senders.
        val parts = sender.trim().uppercase().split("-")
            .map { it.filter { c -> c.isLetterOrDigit() } }
            .filter { it.isNotEmpty() }
        val code = when {
            parts.size >= 3 -> parts[1]
            parts.size == 2 && parts[0].length == 2 -> parts[1]
            parts.size == 2 -> parts[0]
            else -> parts.firstOrNull() ?: return false
        }
        val suffixes = listOf("BK", "BNK", "BANK", "UPI", "PAY", "PF", "SMS")
        if (knownKeywords.any { kw ->
                code == kw || (code.startsWith(kw) &&
                    code.removePrefix(kw) in suffixes)
            }
        ) return true
        return code.endsWith("BNK") || code.endsWith("BANK") ||
            code.endsWith("UPI")
    }
}
