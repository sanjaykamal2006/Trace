package com.jason.trace.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Synthetic SMS only — no real messages, no real account numbers,
 * no real UTRs. Formats imitate major Indian bank / UPI alerts.
 */
class SmsParserTest {

    @Test
    fun `HDFC style UPI debit`() {
        val parsed = SmsParser.parse(
            "Rs.250.00 debited from a/c **1234 on 12-12-26 to VPA swiggy@okhdfc. " +
                "UPI Ref No 345612345678. Not you? Call 18002586161"
        )
        assertNotNull(parsed)
        assertEquals(25000L, parsed!!.amountPaise)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("Swiggy", parsed.merchant)
        assertEquals("345612345678", parsed.utr)
        assertEquals("1234", parsed.accountLast4)
        assertEquals("UPI", parsed.mode)
    }

    @Test
    fun `SBI style debit with commas`() {
        val parsed = SmsParser.parse(
            "Dear Customer, INR 1,000.00 debited from A/c No XX5678 on 12Dec26 " +
                "towards AMAZON. UTR 398765432109. -SBI"
        )
        assertNotNull(parsed)
        assertEquals(100000L, parsed!!.amountPaise)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("Amazon", parsed.merchant)
        assertEquals("398765432109", parsed.utr)
        assertEquals("5678", parsed.accountLast4)
    }

    @Test
    fun `ICICI card spend`() {
        val parsed = SmsParser.parse(
            "INR 499.00 spent on ICICI Bank Card ending 9012 at NETFLIX on 12-DEC-26. " +
                "Avl limit INR 50,000.00"
        )
        assertNotNull(parsed)
        assertEquals(49900L, parsed!!.amountPaise)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("Netflix", parsed.merchant)
        assertEquals("9012", parsed.accountLast4)
        assertEquals("CARD", parsed.mode)
    }

    @Test
    fun `Axis credit from person`() {
        val parsed = SmsParser.parse(
            "INR 2,000.00 credited to A/c no. XX3456 on 12-12-26 from Rahul Sharma via UPI. " +
                "UPI Ref 412345678901"
        )
        assertNotNull(parsed)
        assertEquals(200000L, parsed!!.amountPaise)
        assertEquals(Direction.CREDIT, parsed.direction)
        assertEquals("Rahul Sharma", parsed.merchant)
        assertEquals("412345678901", parsed.utr)
    }

    @Test
    fun `Kotak paid to merchant`() {
        val parsed = SmsParser.parse(
            "Rs 180 paid to ZOMATO via UPI from Kotak A/c XX7890. Ref No 356789012345"
        )
        assertNotNull(parsed)
        assertEquals(18000L, parsed!!.amountPaise)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("Zomato", parsed.merchant)
    }

    @Test
    fun `UPI info format merchant`() {
        val parsed = SmsParser.parse(
            "Rs.320.00 debited from account ending 4321. Info: UPI/412398765432/BLINKIT/order. " +
                "Avbl bal Rs.5,432.10"
        )
        assertNotNull(parsed)
        assertEquals(32000L, parsed!!.amountPaise)
        assertEquals("Blinkit", parsed.merchant)
        assertEquals("4321", parsed.accountLast4)
    }

    @Test
    fun `refund is refund not income`() {
        val parsed = SmsParser.parse(
            "Rs.499.00 refunded to your A/c XX1234 from AMAZON on 13-12-26. UTR 445566778899"
        )
        assertNotNull(parsed)
        assertEquals(Direction.REFUND, parsed!!.direction)
        assertEquals(49900L, parsed.amountPaise)
    }

    @Test
    fun `ATM withdrawal`() {
        val parsed = SmsParser.parse(
            "Rs.2,000 withdrawn at ATM from A/c XX1234 on 12-12-26. Avbl bal Rs.8,000"
        )
        assertNotNull(parsed)
        assertEquals(Direction.DEBIT, parsed!!.direction)
        assertEquals("ATM", parsed.mode)
        assertEquals(200000L, parsed.amountPaise)
    }

    @Test
    fun `OTP is ignored completely`() {
        assertNull(
            SmsParser.parse(
                "123456 is your OTP for transaction of Rs.250 at SWIGGY. Do not share it."
            )
        )
    }

    @Test
    fun `failed payment is ignored completely`() {
        assertNull(
            SmsParser.parse(
                "Your UPI payment of Rs.250 to SWIGGY failed. Amount if debited will be refunded."
            )
        )
    }

    @Test
    fun `declined card payment is ignored`() {
        assertNull(
            SmsParser.parse(
                "Transaction declined: INR 999 on card ending 9012 at AMAZON due to insufficient funds."
            )
        )
    }

    @Test
    fun `balance-only SMS is not a transaction`() {
        assertNull(
            SmsParser.parse("Your A/c XX1234 balance is Rs.12,345.67 as on 12-12-26.")
        )
    }

    @Test
    fun `offer SMS is not a transaction`() {
        assertNull(
            SmsParser.parse("Get up to Rs.500 cashback on your next recharge. T&C apply.")
        )
    }

    @Test
    fun `rupee symbol amount`() {
        val parsed = SmsParser.parse("₹150 debited from A/c XX1234 to METRO via UPI")
        assertNotNull(parsed)
        assertEquals(15000L, parsed!!.amountPaise)
        assertEquals(Direction.DEBIT, parsed.direction)
    }

    @Test
    fun bankTransferDebitIsRecognised() {
        val parsed = SmsParser.parse(
            "Rs.1.00 transferred to your account XX4321 via IMPS. " +
                "Ref No 123456789012. Avl Bal Rs.5,000.00"
        )
        assertEquals(Direction.DEBIT, parsed?.direction)
        assertEquals(100L, parsed?.amountPaise)
    }

    @Test
    fun neftTransferCreditIsRecognised() {
        val parsed = SmsParser.parse(
            "INR 2,500.00 credited to A/c XX1234 by NEFT transfer " +
                "received from RAHUL SHARMA. UTR IN1234567890AB"
        )
        assertEquals(Direction.CREDIT, parsed?.direction)
        assertEquals(250000L, parsed?.amountPaise)
    }

    @Test
    fun promoWalletCreditIsIgnored() {
        val body = "You have received Rs. 300 in your JioMart wallet " +
            "and it expires soon! Click to shop now on JioMart!"
        assertEquals(null, SmsParser.parse(body))
        assertEquals(
            false,
            SmsSender.isKnownBankOrPaymentSender("JD-JIOMRT-P")
        )
    }

    @Test
    fun activationConfirmationParsesMerchantAndCategory() {
        val parsed = SmsParser.parse(
            "Yay! Premium 1 Month is successfully activated on your " +
                "JioHotstar account XXXXXX1234. Amount paid: Rs.299.00. " +
                "Next billing date: 14th November, 2026"
        )
        assertEquals(Direction.DEBIT, parsed?.direction)
        assertEquals(29900L, parsed?.amountPaise)
        assertEquals("JioHotstar", parsed?.merchant)
        assertEquals(
            "Entertainment",
            Categories.categorise(parsed?.merchant)
        )
    }

    @Test
    fun unknownSenderTransactionLikeGoesToReview() {
        val outcome = SmsIngest.classify(
            "AD-XYZFIN-S",
            "Rs.450.00 debited from your account towards UPI payment. " +
                "Avl Bal Rs.9,000",
            0L
        )
        assertEquals(SmsOutcome.NeedsReview, outcome)
    }

    @Test
    fun promoSenderNeverGoesToReview() {
        val outcome = SmsIngest.classify(
            "JD-JIOMRT-P",
            "You have received Rs. 300 in your wallet, expires soon!",
            0L
        )
        assertEquals(SmsOutcome.Ignored, outcome)
    }

    @Test
    fun sliceReceivedUpiParses() {
        assertEquals(
            true,
            SmsSender.isKnownBankOrPaymentSender("BT-SLCBNK-T")
        )
        val parsed = SmsParser.parse(
            "Received Rs. 1.69 on 29-Dec-26 in your A/c xx0111 via UPI " +
                "(Ref ID. 123456789012). Avl. Bal. Rs. 827.21 - slice"
        )
        assertEquals(Direction.CREDIT, parsed?.direction)
        assertEquals(169L, parsed?.amountPaise)
    }

    @Test
    fun tideCardDebitParses() {
        assertEquals(
            true,
            SmsSender.isKnownBankOrPaymentSender("JD-TIDEPF-S")
        )
        val parsed = SmsParser.parse(
            "Rs.0.96 debited from your Tide Expense Card (issued by " +
                "Transcorp). Available balance is Rs..00. If " +
                "unauthorized, please contact us -Team Tide."
        )
        assertEquals(Direction.DEBIT, parsed?.direction)
        assertEquals(96L, parsed?.amountPaise)
    }

    @Test
    fun unknownBankPatternSenderIsKnown() {
        // A bank not in the keyword list still parses via pattern.
        assertEquals(
            true,
            SmsSender.isKnownBankOrPaymentSender("AD-XYZBNK-S")
        )
        assertEquals(
            true,
            SmsSender.isKnownBankOrPaymentSender("VM-ABCBANK-T")
        )
        assertEquals(
            false,
            SmsSender.isKnownBankOrPaymentSender("JD-JIOMRT-P")
        )
    }
}
