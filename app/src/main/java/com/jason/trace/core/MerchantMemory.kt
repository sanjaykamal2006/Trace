package com.jason.trace.core

/**
 * Merchant-correction memory & user-defined merchant alias / auto-rules.
 * Stored locally in SQLCipher settings — 100% on-device.
 */
data class MerchantRule(
    val pattern: String,
    val alias: String? = null,
    val category: String? = null,
    val direction: Direction? = null,
    val markRecurring: Boolean = false
)

object MerchantMemory {

    private const val PREFIX = "merchant_category:"

    /** Placeholder merchants that must never be learned/applied. */
    fun isSentinel(merchant: String?): Boolean {
        if (merchant.isNullOrBlank()) return true
        val cleaned = merchant.lowercase()
            .replace(Regex("[^a-z0-9]+"), " ").trim()
        if (cleaned.isEmpty()) return true
        return cleaned in setOf(
            "unknown", "na", "n a", "upi", "null", "none",
            "payment", "transaction", "bank", "account"
        )
    }

    fun keyFor(merchant: String): String =
        PREFIX + normalisePattern(merchant)

    fun normalisePattern(raw: String): String =
        raw.lowercase()
            .replace(Regex("[^a-z0-9@._-]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")

    fun matchRule(
        rules: List<MerchantRule>,
        merchant: String?,
        sourceBody: String = ""
    ): MerchantRule? {
        if (rules.isEmpty()) return null
        val mNorm = merchant?.let { normalisePattern(it) }.orEmpty()
        val bodyNorm = normalisePattern(sourceBody)
        // Exact merchant match first, then substring match against merchant or raw body.
        rules.firstOrNull { r ->
            val p = normalisePattern(r.pattern)
            p.isNotEmpty() && mNorm == p
        }?.let { return it }
        return rules.firstOrNull { r ->
            val p = normalisePattern(r.pattern)
            p.length >= 3 && ((mNorm.isNotEmpty() && mNorm.contains(p)) || bodyNorm.contains(p))
        }
    }
}

object MerchantRuleCodec {
    private const val SEP_FIELD = "\u001F"
    private const val SEP_ROW = "\u001E"

    fun encode(rules: List<MerchantRule>): String =
        rules.filter { it.pattern.isNotBlank() }.joinToString(SEP_ROW) { r ->
            listOf(
                clean(r.pattern.trim()),
                clean(r.alias?.trim().orEmpty()),
                clean(r.category?.trim().orEmpty()),
                r.direction?.name.orEmpty(),
                if (r.markRecurring) "1" else "0"
            ).joinToString(SEP_FIELD)
        }

    fun decode(raw: String?): List<MerchantRule> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(SEP_ROW).mapNotNull { row ->
            val parts = row.split(SEP_FIELD)
            if (parts.size < 5) return@mapNotNull null
            val pattern = parts[0].trim()
            if (pattern.isEmpty()) return@mapNotNull null
            MerchantRule(
                pattern = pattern,
                alias = parts[1].trim().ifBlank { null },
                category = parts[2].trim().ifBlank { null },
                direction = parts[3].trim().takeIf { it.isNotEmpty() }?.let {
                    runCatching { Direction.valueOf(it) }.getOrNull()
                },
                markRecurring = parts[4].trim() == "1"
            )
        }
    }

    private fun clean(s: String): String =
        s.replace(SEP_FIELD, "").replace(SEP_ROW, "")
}
