package com.jason.trace.core

import kotlin.math.abs

/**
 * Deduplication decision (spec §4) — pure Kotlin, unit-tested.
 *
 * The same payment can arrive as a bank SMS, a GPay alert and a
 * PhonePe alert. Priority:
 *  1. Same UTR / reference number -> duplicate (strongest signal).
 *     Different UTRs -> definitely NOT a duplicate, stop there.
 *  2. Same amount + same normalised merchant + within 10 minutes.
 *  3. Same amount + same account last-4 + within 10 minutes,
 *     when the merchant is missing/vague on either side.
 *
 * The time window is what separates a duplicate alert from a second
 * coffee at the same shop for the same amount.
 *
 * Slice 2: wired into insert-time merging in TraceRepository
 * (ingestSms), with the "merged" note + unmerge. The database
 * already had the fields for it since slice 1.
 */
data class DedupeCandidate(
    val amountPaise: Long,
    val merchant: String?,
    val utr: String?,
    val accountLast4: String?,
    val timestampMillis: Long,
    val direction: Direction = Direction.DEBIT
)

enum class DedupeDecision { DUPLICATE_UTR, DUPLICATE_MATCH, NOT_DUPLICATE }

object Dedupe {

    const val DEFAULT_WINDOW_MILLIS: Long = 10 * 60 * 1000L // 10 minutes

    fun decide(
        a: DedupeCandidate,
        b: DedupeCandidate,
        windowMillis: Long = DEFAULT_WINDOW_MILLIS
    ): DedupeDecision {
        // A debit and a credit of the same amount are not duplicates.
        if (a.direction != b.direction) return DedupeDecision.NOT_DUPLICATE

        val utrA = a.utr?.trim()?.uppercase()?.ifBlank { null }
        val utrB = b.utr?.trim()?.uppercase()?.ifBlank { null }
        if (utrA != null && utrB != null) {
            return if (utrA == utrB && a.amountPaise == b.amountPaise) {
                DedupeDecision.DUPLICATE_UTR
            } else {
                DedupeDecision.NOT_DUPLICATE
            }
        }

        if (a.amountPaise != b.amountPaise) return DedupeDecision.NOT_DUPLICATE
        if (abs(a.timestampMillis - b.timestampMillis) > windowMillis) {
            return DedupeDecision.NOT_DUPLICATE
        }

        fun realMerchant(raw: String?): String =
            Categories.normaliseMerchant(raw)
                .takeUnless { MerchantMemory.isSentinel(it) }
                .orEmpty()
        val merchantA = realMerchant(a.merchant)
        val merchantB = realMerchant(b.merchant)
        if (merchantA.isNotBlank() && merchantB.isNotBlank()) {
            return if (merchantA.equals(merchantB, ignoreCase = true)) {
                DedupeDecision.DUPLICATE_MATCH
            } else {
                DedupeDecision.NOT_DUPLICATE
            }
        }

        // Merchant missing/vague on at least one side: fall back to account.
        val last4A = a.accountLast4?.ifBlank { null }
        val last4B = b.accountLast4?.ifBlank { null }
        if (last4A != null && last4A == last4B) return DedupeDecision.DUPLICATE_MATCH

        return DedupeDecision.NOT_DUPLICATE
    }

    fun isDuplicate(a: DedupeCandidate, b: DedupeCandidate): Boolean =
        decide(a, b) != DedupeDecision.NOT_DUPLICATE
}
