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
}
