package com.jason.trace.core

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToLong

/**
 * Money is always stored as paise in a Long (₹1 = 100 paise).
 * Never use Double for money: 0.1 + 0.2 != 0.3 in floating point,
 * and an expense tracker that is off by a paisa loses trust fast.
 */
object Money {

    /** "499", "499.5", "1,000.00", "₹250" -> paise. Null if not a positive number. */
    fun parseRupeesToPaise(input: String): Long? {
        val cleaned = input.trim()
            .removePrefix("₹")
            .removePrefix("Rs.")
            .removePrefix("Rs")
            .removePrefix("INR")
            .replace(",", "")
            .replace(Regex("(?i)\\s*(dr|cr)\\.?$"), "")
            .trim().trim('(', ')')
        if (cleaned.isEmpty()) return null
        // Strict decimal only: toDoubleOrNull accepts NaN/Infinity/
        // 1e5, and NaN.roundToLong() throws — a statement cell
        // "NaN" must skip cleanly, not crash the import.
        if (!Regex("""^[0-9]+(\.[0-9]{1,2})?$""").matches(cleaned)) return null
        val value = cleaned.toDoubleOrNull() ?: return null
        if (!value.isFinite() || value <= 0.0 || value > 1e12) return null
        return (value * 100.0).roundToLong()
    }

    /** 123456 paise -> "₹1,234.56" (Indian digit grouping). */
    fun formatPaise(paise: Long): String {
        val format = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
        return format.format(paise / 100.0)
    }

    /** Paise -> plain editable text, e.g. 49900 -> "499", 49950 -> "499.50". */
    fun paiseToEditableText(paise: Long): String {
        val rupees = paise / 100
        val remainder = paise % 100
        return if (remainder == 0L) rupees.toString()
        else "%d.%02d".format(rupees, remainder)
    }
}

enum class Direction(val label: String) {
    DEBIT("Spent"),
    CREDIT("Received"),
    REFUND("Refund"),
    SELF_TRANSFER("Self-transfer");

    companion object {
        fun fromName(name: String): Direction =
            entries.firstOrNull { it.name == name } ?: DEBIT
    }
}
