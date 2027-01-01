package com.jason.trace.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationParserTest {

    private val gpay = "com.google.android.apps.nbu.paisa.user"
    private val phonepe = "com.phonepe.app"

    @Test
    fun `gpay paid notification parses`() {
        val parsed = NotificationParser.parse(
            gpay, "Payment successful", "You paid ₹250 to Swiggy"
        )
        assertEquals(25000L, parsed?.amountPaise)
        assertEquals(Direction.DEBIT, parsed?.direction)
        assertEquals("Swiggy", parsed?.merchant)
        assertEquals("Google Pay", parsed?.mode)
    }

    @Test
    fun `phonepe received notification parses as credit`() {
        val parsed = NotificationParser.parse(
            phonepe, "Money received", "₹1,000 received from Aditya"
        )
        assertEquals(100000L, parsed?.amountPaise)
        assertEquals(Direction.CREDIT, parsed?.direction)
        assertEquals("Aditya", parsed?.merchant)
    }

    @Test
    fun `refund notification parses as refund`() {
        val parsed = NotificationParser.parse(
            gpay, "Refund processed", "₹499 refund from Amazon"
        )
        assertEquals(Direction.REFUND, parsed?.direction)
        assertEquals(49900L, parsed?.amountPaise)
    }

    @Test
    fun `failed and promo notifications are ignored`() {
        assertNull(
            NotificationParser.parse(gpay, "Payment failed", "₹250 to Swiggy failed")
        )
        assertNull(
            NotificationParser.parse(phonepe, "Offer", "Win cashback on ₹100 payment")
        )
        assertNull(
            NotificationParser.parse(gpay, "Collect request", "Aditya requested ₹500")
        )
    }

    @Test
    fun `non payment apps are never read`() {
        assertNull(
            NotificationParser.parse(
                "com.whatsapp2", "Chat", "You paid ₹250 to Swiggy"
            )
        )
        assertNull(
            NotificationParser.parse(
                "com.google.android.gm", "Mail", "₹250 debited"
            )
        )
    }

    @Test
    fun `utr is captured for dedupe against sms`() {
        val parsed = NotificationParser.parse(
            gpay, "Paid", "You paid ₹250 to Swiggy. UPI Ref No 345612345678"
        )
        assertEquals("345612345678", parsed?.utr)
    }

    @Test
    fun `multiline slice email notification extracts sender RRN and account without unknown`() {
        val title = "slice Your UPI credit transactions on 01-January-2027"
        val body = """
            Hi Sanjay,
            You have received ₹210 via UPI in your slice bank account xx0111.
            Avl. Bal. ₹1,197.49
            Transaction date
            01-Jan-27
            From
            Ms ESAIVANI S
            RRN
            736705263885
            Best,
            Team slice
            Digital safety tips
        """.trimIndent()
        val parsed = NotificationParser.parse(
            "com.google.android.gm", title, body, allowEmailNotifications = true
        )
        assertEquals(21000L, parsed?.amountPaise)
        assertEquals(Direction.CREDIT, parsed?.direction)
        assertEquals("Ms Esaivani S", parsed?.merchant)
        assertEquals("736705263885", parsed?.utr)
        assertEquals("0111", parsed?.accountLast4)

        val emailOutcome = EmailAlertParser.classifyEmail(
            from = "alerts@sliceit.com",
            subject = title,
            rawBody = body,
            timestampMillis = 1_700_000_000_000L
        )
        assertEquals(
            "Ms Esaivani S",
            (emailOutcome as? SmsOutcome.Parsed)?.parsed?.merchant
        )
    }

    @Test
    fun `opaque 32 char hex hash is rejected as merchant`() {
        val sms = "Rs.599.00 debited from A/c xx0111 to 01a2cf6d123979078493bde1bf39731a via UPI."
        val parsed = SmsParser.parse(sms)
        assertEquals(59900L, parsed?.amountPaise)
        assertNull(parsed?.merchant)
    }
}
