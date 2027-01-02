package com.jason.trace.core

/**
 * Categories + merchant normalisation (spec §5).
 * Rules, not AI: normalise the merchant name, look it up in a curated
 * Indian merchant dictionary, fall back to keywords, else "Transfers", "Uncategorised"
 * (visible, never hidden, so the user can fix it).
 */
object Categories {

    const val UNCATEGORISED = "Uncategorised"
    const val MAX_FREE_CUSTOM = Int.MAX_VALUE

    /** V1 categories from the spec, kept small on purpose. */
    val builtIn: List<String> = listOf(
        "Food",
        "Travel",
        "Shopping",
        "Recharge & Bills",
        "Groceries",
        "Entertainment",
        "Health",
        "Education",
        "Transfers",
        "Other",
        UNCATEGORISED
    )

    /** Honorific-clean initial for row avatars: "Mr Sundar G" -> "S", "Ms Esaivani S" -> "E". */
    fun smartInitial(merchant: String?): String {
        val raw = merchant?.trim().orEmpty()
        if (raw.isEmpty() || MerchantMemory.isSentinel(raw)) return "?"
        val withoutHonorific = raw.replace(
            Regex("""^(?:mr|mrs|ms|miss|dr|shri|sri|smt|prof)\.?\s+""", RegexOption.IGNORE_CASE),
            ""
        ).trim()
        val target = withoutHonorific.ifBlank { raw }
        return target.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "?"
    }

    /**
     * "SWIGGY*BANGALORE", "Swiggy Ltd", "UPI/SWIGGY/..." -> "Swiggy".
     * Known merchants collapse to one canonical display name; unknown
     * names are just tidied (trimmed, title-cased, noise suffixes removed).
     */
    fun normaliseMerchant(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val upper = raw.uppercase()
        for ((keyword, canonical) in canonicalMerchants) {
            if (matches(upper, keyword)) return canonical
        }
        var cleaned = raw.trim()
            .substringBefore("*")
            .substringBefore("@") // UPI VPA like name@okhdfc -> name
            .replace(Regex("(?i)\\b(pvt\\.?|private|ltd\\.?|limited|llp|india)\\b"), "")
            .replace(Regex("[^A-Za-z0-9 &.'-]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.isEmpty()) cleaned = raw.trim()
        return cleaned.lowercase().split(" ")
            .joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
    }

    /** Best-guess category for a merchant name. Never null. */
    fun categorise(merchant: String?): String {
        if (merchant.isNullOrBlank()) return UNCATEGORISED
        val upper = merchant.uppercase()
        for ((keyword, category) in merchantDictionary) {
            if (matches(upper, keyword)) return category
        }
        for ((keyword, category) in keywordFallback) {
            if (matches(upper, keyword)) return category
        }
        return UNCATEGORISED
    }

    /**
     * Categorise using the full SMS/narration text, not only the
     * extracted merchant. Many bank debits name the merchant only
     * inside the narration ("UPI/123/SWIGGY", "POS AMAZON") while
     * extraction returns a person or nothing; searching the whole
     * text for known merchants/keywords rescues those rows from
     * Uncategorised. Generic across banks/UPI apps.
     */
    fun categoriseFromText(merchant: String?, context: String?): String {
        val direct = categorise(merchant)
        if (direct != UNCATEGORISED) return direct
        if (context.isNullOrBlank()) return UNCATEGORISED
        val upper = context.uppercase()
        for ((keyword, category) in merchantDictionary) {
            if (matches(upper, keyword)) return category
        }
        for ((keyword, category) in keywordFallback) {
            if (matches(upper, keyword)) return category
        }
        // Person-to-person rails with no known merchant = a transfer,
        // not a mystery expense.
        val businessWords = listOf(
            "STORE", "SHOP", "ENTERPRISES", "TRADERS", "MART",
            "AGENCY", "SERVICES", "SERVICE", "COMPANY", "MATTRESS", "SOLUTIONS", "PVT", "LTD"
        )
        val merchantUpper = merchant?.uppercase().orEmpty()
        if (listOf("UPI", "IMPS", "NEFT", "RTGS", "FUND TRANSFER")
                .any { upper.contains(it) } &&
            businessWords.none { merchantUpper.contains(it) }
        ) return "Transfers"
        if (upper.contains("INTEREST") || upper.contains("SALARY") ||
            upper.contains("CASHBACK") || upper.contains("REWARD")
        ) return "Other"
        return UNCATEGORISED
    }

    /** Known merchant named anywhere in free text, if any. */
    fun merchantInText(context: String?): String? {
        if (context.isNullOrBlank()) return null
        val upper = context.uppercase()
        for ((keyword, canonical) in canonicalMerchants) {
            if (matches(upper, keyword)) return canonical
        }
        return null
    }

    /**
     * Short keywords (OLA, JIO, KFC, EMI) must match on a word
     * boundary so GOLAM TEA STALL is not Travel via "OLA"; long
     * merchant names still substring-match SWIGGYBANGALORE.
     */
    private fun matches(upper: String, keyword: String): Boolean =
        if (keyword.length <= 4) {
            Regex("(?<![A-Z0-9])" + Regex.escape(keyword.trim()) +
                "(?![A-Z0-9])").containsMatchIn(upper)
        } else upper.contains(keyword)

    private val canonicalMerchants: List<Pair<String, String>> = listOf(
        "SWIGGY" to "Swiggy",
        "ZOMATO" to "Zomato",
        "BLINKIT" to "Blinkit",
        "ZEPTO" to "Zepto",
        "BIGBASKET" to "BigBasket",
        "AMAZON" to "Amazon",
        "FLIPKART" to "Flipkart",
        "MYNTRA" to "Myntra",
        "OLA" to "Ola",
        "UBER" to "Uber",
        "RAPIDO" to "Rapido",
        "IRCTC" to "IRCTC",
        "NETFLIX" to "Netflix",
        "SPOTIFY" to "Spotify",
        "BOOKMYSHOW" to "BookMyShow",
        // JioHotstar / JioMart before plain Jio: first match wins,
        // and "JIOHOTSTAR" also contains "JIO".
        "JIOHOTSTAR" to "JioHotstar",
        "HOTSTAR" to "JioHotstar",
        "JIOMART" to "JioMart",
        "JIO" to "Jio",
        "AIRTEL" to "Airtel", "MAKEMYTRIP" to "MakeMyTrip",
        "REDBUS" to "Redbus", "DMART" to "DMart", "NYKAA" to "Nykaa",
        "MEESHO" to "Meesho", "NETMEDS" to "Netmeds",
        "BOOKMYSHOW" to "BookMyShow", "IRCTC" to "IRCTC"
    )

    private val merchantDictionary: List<Pair<String, String>> = listOf(
        // Specific Jio services before the generic "JIO" ->
        // Recharge & Bills entry below: first match wins, and a
        // JioHotstar subscription is Entertainment, not a recharge.
        "JIOHOTSTAR" to "Entertainment", "HOTSTAR" to "Entertainment",
        "JIOMART" to "Groceries",
        // Food
        "SWIGGY" to "Food", "ZOMATO" to "Food", "DOMINOS" to "Food",
        "MCDONALD" to "Food", "KFC" to "Food", "PIZZA" to "Food",
        "RESTAURANT" to "Food", "CAFE" to "Food", "BAKERY" to "Food", "BURGER" to "Food",
        // Groceries
        "BLINKIT" to "Groceries", "DUNZO" to "Groceries", "ZEPTO" to "Groceries",
        "BIGBASKET" to "Groceries", "DMART" to "Groceries",
        "RELIANCE FRESH" to "Groceries", "GROCER" to "Groceries",
        "KIRANA" to "Groceries",
        // Travel
        "OLA" to "Travel", "UBER" to "Travel", "RAPIDO" to "Travel",
        "IRCTC" to "Travel", "METRO" to "Travel", "TAXI" to "Travel", "TRAIN" to "Travel", "CAB" to "Travel", "PETROL" to "Travel",
        "HPCL" to "Travel", "IOCL" to "Travel", "INDIAN OIL" to "Travel",
        "BHARAT PETROLEUM" to "Travel", "REDBUS" to "Travel",
        "MAKEMYTRIP" to "Travel", "INDIGO" to "Travel",
        // Shopping
        "AMAZON" to "Shopping", "FLIPKART" to "Shopping",
        "MYNTRA" to "Shopping", "MEESHO" to "Shopping",
        "AJIO" to "Shopping", "CROMA" to "Shopping",
        // Recharge & Bills
        "JIO" to "Recharge & Bills", "AIRTEL" to "Recharge & Bills",
        "VODAFONE" to "Recharge & Bills", "BSNL" to "Recharge & Bills",
        "ELECTRICITY" to "Recharge & Bills", "RECHARGE" to "Recharge & Bills",
        "BROADBAND" to "Recharge & Bills", "DTH" to "Recharge & Bills",
        // Entertainment
        "NETFLIX" to "Entertainment", "SPOTIFY" to "Entertainment",
        "BOOKMYSHOW" to "Entertainment", "HOTSTAR" to "Entertainment",
        "PRIME VIDEO" to "Entertainment", "YOUTUBE" to "Entertainment",
        "PVR" to "Entertainment", "INOX" to "Entertainment",
        // Health
        "APOLLO" to "Health", "PHARMACY" to "Health",
        "MEDPLUS" to "Health", "HOSPITAL" to "Health",
        "CLINIC" to "Health", "PRACTO" to "Health",
        // Education
        "UDEMY" to "Education", "COURSERA" to "Education",
        "UNACADEMY" to "Education", "BYJU" to "Education",
        "COLLEGE" to "Education", "UNIVERSITY" to "Education",
        "TUITION" to "Education", "ACADEMY" to "Education", "INSTITUTE" to "Education", "SCHOOL" to "Education",
        // More food / local eateries
        "HALDIRAM" to "Food", "BARBEQUE" to "Food", "BIRYANI" to "Food",
        "CHAI" to "Food", "COFFEE" to "Food",
        "DHABA" to "Food", "SWEETS" to "Food", "JUICE" to "Food",
        "HOTEL BOOKING" to "Travel", "RESORT" to "Travel",
        "EATERY" to "Food", "KITCHEN" to "Food", "FOODS" to "Food",
        // Groceries / daily needs
        "MORE SUPERMARKET" to "Groceries", "SPAR" to "Groceries",
        "NILGIRIS" to "Groceries", "RATNADEEP" to "Groceries",
        "SUPERMARKET" to "Groceries",
        "GENERAL STORE" to "Groceries", "PROVISION" to "Groceries",
        // Travel / fuel / transport
        "SHELL" to "Travel", "NAYARA" to "Travel", "ESSAR" to "Travel",
        "FASTAG" to "Travel", "BUS" to "Travel", "PORTER" to "Travel", "TOLL" to "Travel", "PARKING" to "Travel",
        "AIR INDIA" to "Travel", "SPICEJET" to "Travel",
        "AKASA" to "Travel", "VISTARA" to "Travel",
        "GOIBIBO" to "Travel", "YATRA" to "Travel", "CLEARTRIP" to "Travel",
        "OYO" to "Travel", "FABHOTELS" to "Travel",
        // Shopping
        "NYKAA" to "Shopping", "AJIO" to "Shopping", "TATACLIQ" to "Shopping",
        "SNAPDEAL" to "Shopping", "DECATHLON" to "Shopping",
        "RELIANCE DIGITAL" to "Shopping", "VIJAY SALES" to "Shopping",
        "IKEA" to "Shopping", "LENSKART" to "Shopping",
        "FIRSTCRY" to "Shopping", "PEPPERFRY" to "Shopping",
        // Bills / recharge / utilities
        "VI " to "Recharge & Bills", "TATA PLAY" to "Recharge & Bills",
        "DISH TV" to "Recharge & Bills", "ACT FIBERNET" to "Recharge & Bills",
        "HATHWAY" to "Recharge & Bills", "BESCOM" to "Recharge & Bills",
        "TNEB" to "Recharge & Bills", "MSEB" to "Recharge & Bills",
        "GAS BILL" to "Recharge & Bills", "INDANE" to "Recharge & Bills",
        "LPG" to "Recharge & Bills", "WATER BILL" to "Recharge & Bills",
        "INSURANCE" to "Recharge & Bills", "LIC" to "Recharge & Bills",
        "EMI" to "Recharge & Bills", "BILL PAYMENT" to "Recharge & Bills", "LOAN" to "Recharge & Bills",
        // Entertainment
        "DISNEY" to "Entertainment", "ZEE5" to "Entertainment",
        "ZEE ENTERTAINMENT" to "Entertainment", "ENTERTAINMENT" to "Entertainment",
        "SONYLIV" to "Entertainment", "APPLE.COM/BILL" to "Entertainment",
        "APPLE STORE" to "Shopping", "FASHION" to "Shopping", "RENT" to "Other", "URBAN LADDER" to "Shopping", "THYROCARE" to "Health", "AUTO RICKSHAW" to "Travel", "JIOSAAVN" to "Entertainment", "SAAVN" to "Entertainment",
        "GOOGLE PLAY" to "Entertainment", "STEAM" to "Entertainment",
        "CINEMA" to "Entertainment", "THEATRE" to "Entertainment",
        // Health
        "NETMEDS" to "Health", "PHARMEASY" to "Health",
        "TATA 1MG" to "Health", "DIAGNOSTIC" to "Health",
        "DENTAL" to "Health", "OPTICAL" to "Health",
        // Education
        "SCHOOL" to "Education", "BOOKS" to "Education",
        "STATIONERY" to "Education", "EXAM" to "Education"
    )

    private val keywordFallback: List<Pair<String, String>> = listOf(
        "ATM" to "Transfers",
        "TRANSFER" to "Transfers",
        "TUITION" to "Education", "ACADEMY" to "Education", "INSTITUTE" to "Education", "SCHOOL" to "Education",
        "MEDICAL" to "Health"
    )
}
