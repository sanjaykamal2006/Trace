package com.jason.trace.core

import org.junit.Assert.assertEquals
import org.junit.Test

class DedupeUnknownTest {
    private fun cand(merchant: String?, last4: String?) = DedupeCandidate(
        amountPaise = 25000, merchant = merchant, utr = null,
        accountLast4 = last4, timestampMillis = 1000000
    )
    @Test fun `two unknown different accounts not duplicate`() {
        assertEquals(
            DedupeDecision.NOT_DUPLICATE,
            Dedupe.decide(cand("(unknown)", "1111"), cand("(unknown)", "2222"))
        )
    }
    @Test fun `unknown vs known same account duplicate`() {
        assertEquals(
            DedupeDecision.DUPLICATE_MATCH,
            Dedupe.decide(cand("(unknown)", "1111"), cand("Swiggy", "1111"))
        )
    }
}
