package com.jason.trace.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Synthetic SMS only — no real messages, no real account numbers,
 * no real UTRs. Tests the classify() decision, not the database.
 */
class SmsIngestTest {

    private val now = 1_700_000_000_000L

    @Test
    fun `known sender parseable SMS is parsed`() {
        val outcome = SmsIngest.classify(
            "AD-HDFCBK",
            "Rs.250.00 debited from a/c **1234 on 12-12-26 to VPA swiggy@okhdfc. " +
                "UPI Ref No 345612345678.",
            now
        )
        assertTrue(outcome is SmsOutcome.Parsed)
        val parsed = (outcome as SmsOutcome.Parsed).parsed
        assertEquals(25000L, parsed.amountPaise)
        assertEquals(Direction.DEBIT, parsed.direction)
    }

    @Test
    fun `sender id spellings all recognised`() {
        for (sender in listOf("AD-HDFCBK", "VM-HDFCBK-S", "AX-SBIN", "BP-GPAY", "AD-PHONEPE")) {
            assertTrue(
                "expected $sender to be a known sender",
                SmsSender.isKnownBankOrPaymentSender(sender)
            )
        }
    }

    @Test
    fun `non-bank sender is not recognised`() {
        assertTrue(!SmsSender.isKnownBankOrPaymentSender("VM-FLIPKART"))
        assertTrue(!SmsSender.isKnownBankOrPaymentSender("AD-OLAMSG"))
        assertTrue(!SmsSender.isKnownBankOrPaymentSender(null))
        assertTrue(!SmsSender.isKnownBankOrPaymentSender(""))
    }

    @Test
    fun `parseable SMS from unknown sender goes to review`() {
        val outcome = SmsIngest.classify(
            "VM-RANDOM",
            "Rs.250.00 debited from a/c **1234 to VPA swiggy@okhdfc. " +
                "UPI Ref No 345612345678.",
            now
        )
        assertEquals(SmsOutcome.NeedsReview, outcome)
    }

    @Test
    fun `OTP from known sender is ignored`() {
        assertEquals(
            SmsOutcome.Ignored,
            SmsIngest.classify(
                "AD-HDFCBK",
                "123456 is your OTP for transaction of Rs.250 at SWIGGY. Do not share it.",
                now
            )
        )
    }

    @Test
    fun `failed payment from known sender is ignored`() {
        assertEquals(
            SmsOutcome.Ignored,
            SmsIngest.classify(
                "AD-HDFCBK",
                "Your UPI payment of Rs.250 to SWIGGY failed. " +
                    "Amount if debited will be refunded.",
                now
            )
        )
    }

    @Test
    fun `balance-only SMS from known sender is ignored`() {
        assertEquals(
            SmsOutcome.Ignored,
            SmsIngest.classify(
                "AD-SBIN",
                "Your A/c XX1234 balance is Rs.12,345.67 as on 12-12-26.",
                now
            )
        )
    }

    @Test
    fun `unparsable transaction-like SMS goes to review`() {
        // "debit" (noun) is not a direction word the parser knows,
        // but amount + money word from a known sender = review, not drop.
        assertEquals(
            SmsOutcome.NeedsReview,
            SmsIngest.classify("AD-HDFCBK", "INR 250.00 debit to SWIGGY", now)
        )
        assertEquals(
            SmsOutcome.NeedsReview,
            SmsIngest.classify("VM-SBIN", "Rs.250 payment to SWIGGY", now)
        )
    }
}
