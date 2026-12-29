package com.jason.trace.core

/**
 * Slice 9: merchant-correction memory. When the user recategorises a
 * merchant, Trace remembers and applies it to future transactions
 * from that merchant — stored as a setting, on-device only.
 */
object MerchantMemory {

    private const val PREFIX = "merchant_category:"

    fun keyFor(merchant: String): String =
        PREFIX + merchant.lowercase()
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
}
