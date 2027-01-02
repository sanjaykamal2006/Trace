package com.jason.trace.core

import java.net.URLEncoder
import java.util.Locale

/**
 * Pure Kotlin helper for generating NPCI `upi://pay` deep links and
 * clean shareable split settlement messages for WhatsApp / Messages.
 */
object UpiPayHelper {

    private val upiIdRegex = Regex("""^[A-Za-z0-9._-]{2,64}@[A-Za-z0-9.-]{2,32}$""")

    fun isValidUpiId(raw: String?): Boolean =
        !raw.isNullOrBlank() && upiIdRegex.matches(raw.trim())

    fun buildUpiUri(
        upiId: String,
        payeeName: String,
        amountPaise: Long,
        note: String
    ): String {
        val pa = upiId.trim()
        require(isValidUpiId(pa)) { "Enter a valid UPI ID (example@okaxis)" }
        require(amountPaise > 0L) { "Amount must be positive" }
        val pn = URLEncoder.encode(payeeName.trim().ifBlank { "Trace user" }, "UTF-8")
        val tn = URLEncoder.encode(note.trim().ifBlank { "Split settlement" }, "UTF-8")
        val am = String.format(Locale.US, "%.2f", amountPaise / 100.0)
        return "upi://pay?pa=$pa&pn=$pn&am=$am&cu=INR&tn=$tn"
    }

    fun formatShareMessage(
        personName: String,
        splitTitle: String,
        amountPaise: Long,
        upiId: String?,
        payeeName: String
    ): String = buildString {
        append("Hi ${personName.trim()}, your share for $splitTitle is ${Money.formatPaise(amountPaise)}.")
        val cleanUpi = upiId?.trim()
        if (isValidUpiId(cleanUpi)) {
            append("\nPay via UPI ($cleanUpi): ")
            append(buildUpiUri(cleanUpi!!, payeeName, amountPaise, splitTitle))
        }
    }
}
