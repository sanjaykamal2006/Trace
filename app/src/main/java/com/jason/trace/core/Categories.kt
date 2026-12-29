package com.jason.trace.core

/**
 * Categories + merchant normalisation (spec §5).
 * Rules, not AI: normalise the merchant name, look it up in a curated
 * Indian merchant dictionary, fall back to keywords, else "Transfers", "Uncategorised"
 * (visible, never hidden, so the user can fix it).
 */
object Categories {

    const val UNCATEGORISED = "Uncategorised"
    const val MAX_FREE_CUSTOM = 3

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
        "Transfer",
        "Other",
        UNCATEGORISED
    )

    /**
     * "SWIGGY*BANGALORE", "Swiggy Ltd", "UPI/SWIGGY/..." -> "Swiggy".
     * Known merchants collapse to one canonical display name; unknown
     * names are just tidied (trimmed, title-cased, noise suffixes removed).
     */
    fun normaliseMerchant(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val upper = raw.uppercase()
        for ((keyword, canonical) in canonicalMerchants) {
            if (upper.contains(keyword)) return canonical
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
            if (upper.contains(keyword)) return category
        }
        for ((keyword, category) in keywordFallback) {
            if (upper.contains(keyword)) return category
        }
        return UNCATEGORISED
    }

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
        "AIRTEL" to "Airtel"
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
        "RESTAURANT" to "Food", "CAFE" to "Food", "BAKERY" to "Food",
        // Groceries
        "BLINKIT" to "Groceries", "ZEPTO" to "Groceries",
        "BIGBASKET" to "Groceries", "DMART" to "Groceries",
        "RELIANCE FRESH" to "Groceries", "GROCER" to "Groceries",
        "KIRANA" to "Groceries",
        // Travel
        "OLA" to "Travel", "UBER" to "Travel", "RAPIDO" to "Travel",
        "IRCTC" to "Travel", "METRO" to "Travel", "PETROL" to "Travel",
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
        "TUITION" to "Education"
    )

    private val keywordFallback: List<Pair<String, String>> = listOf(
        "ATM" to "Transfer",
        "TRANSFER" to "Transfer",
        "TUITION" to "Education",
        "MEDICAL" to "Health"
    )
}
