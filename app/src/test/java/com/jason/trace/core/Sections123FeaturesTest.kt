package com.jason.trace.core

import com.jason.trace.backup.AutoBackupWorker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class Sections123FeaturesTest {

    private fun calMillis(year: Int, month: Int, day: Int, hour: Int = 12): Long =
        Calendar.getInstance().apply {
            set(year, month - 1, day, hour, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    @Test
    fun `subscriptionRadar detects monthly hikes and calculates true safe to spend`() {
        val now = calMillis(2027, 1, 5)
        val txs = listOf(
            // Netflix: ₹499 in Nov, ₹499 in Dec, due Jan 20 -> unpaid this month
            TxSnapshot(49900L, "Netflix", "Entertainment", Direction.DEBIT, calMillis(2026, 11, 20)),
            TxSnapshot(49900L, "Netflix", "Entertainment", Direction.DEBIT, calMillis(2026, 12, 20)),
            // Airtel Fiber: ₹799 in Nov, ₹999 in Dec (+25% hike), already paid Jan 2
            TxSnapshot(79900L, "Airtel", "Recharge & Bills", Direction.DEBIT, calMillis(2026, 11, 2)),
            TxSnapshot(79900L, "Airtel", "Recharge & Bills", Direction.DEBIT, calMillis(2026, 12, 2)),
            TxSnapshot(99900L, "Airtel", "Recharge & Bills", Direction.DEBIT, calMillis(2027, 1, 2))
        )
        val radar = Insights.subscriptionRadar(txs, nowMillis = now)
        assertEquals(2, radar.size)

        val netflix = radar.first { it.merchant == "Netflix" }
        assertEquals(Insights.RecurrenceCadence.MONTHLY, netflix.cadence)
        assertFalse(netflix.paidThisMonth)
        assertNotNull(netflix.dueThisMonthMillis)

        val airtel = radar.first { it.merchant == "Airtel" }
        assertTrue(airtel.paidThisMonth)
        assertNotNull(airtel.priceHikePercent)
        assertTrue(airtel.priceHikePercent!! >= 24.0)

        // Budget ₹10,000, spent ₹2,000 -> nominal left ₹8,000, upcoming Netflix ₹499 -> true free ₹7,501
        val trueSafe = Insights.trueSafeToSpend(
            budgetPaise = 1_000_000L,
            spentPaise = 200_000L,
            subscriptions = radar,
            nowMillis = now
        )
        assertNotNull(trueSafe)
        assertEquals(49900L, trueSafe!!.upcomingBillsPaise)
        assertEquals(1, trueSafe.upcomingBillsCount)
        assertEquals(750_100L, trueSafe.trueFreeLeftPaise)
    }

    @Test
    fun `weekendVsWeekdayPace, multiMonthTrend, categoryDeltas, and accountWalletSummary compute accurately`() {
        val txs = listOf(
            // Dec 2026: Food ₹1,000
            TxSnapshot(100_000L, "Swiggy", "Food", Direction.DEBIT, calMillis(2026, 12, 10)),
            // Jan 2027: Sat Jan 2 (weekend) Travel ₹900; Mon Jan 4 (weekday) Food ₹1,500
            TxSnapshot(90_000L, "Uber", "Travel", Direction.DEBIT, calMillis(2027, 1, 2)),
            TxSnapshot(150_000L, "Zomato", "Food", Direction.DEBIT, calMillis(2027, 1, 4))
        )
        val pace = Insights.weekendVsWeekdayPace(txs, 2027, 1)
        assertNotNull(pace)
        assertEquals(150_000L, pace!!.weekdayDailyAvgPaise)
        assertEquals(90_000L, pace.weekendDailyAvgPaise)

        val trend = Insights.multiMonthTrend(txs, 3, 2027, 1)
        assertEquals(3, trend.size)
        assertEquals(100_000L, trend[1].spentPaise)
        assertEquals(240_000L, trend[2].spentPaise)

        val deltas = Insights.categoryDeltas(txs, 2027, 1)
        assertEquals("Food", deltas.first().category)
        assertEquals(50_000L, deltas.first().deltaPaise)

        val walletSummary = Insights.accountWalletSummary(
            listOf(
                Insights.AccountTxInput("HDFC Bank ••4821", Direction.DEBIT, 50_000L),
                Insights.AccountTxInput("HDFC Bank ••4821", Direction.SELF_TRANSFER, 1_200_000L, isCardRepayment = true),
                Insights.AccountTxInput("SBI ••9012", Direction.SELF_TRANSFER, 200_000L, isAtm = true)
            )
        )
        assertEquals(2, walletSummary.size)
        assertEquals(1_200_000L, walletSummary.first { it.label.startsWith("HDFC") }.cardRepaymentPaise)
        assertEquals(200_000L, walletSummary.first { it.label.startsWith("SBI") }.atmWithdrawnPaise)
    }

    @Test
    fun `ReceiptOcrParser extracts Google Pay screenshot and thermal paper bill`() {
        val gpayText = """
            Paid to Swiggy
            ₹450.00
            Completed · 2 Jan 2027, 1:15 PM
            HDFC Bank 4821
            UPI transaction ID
            401122334455
        """.trimIndent()
        val parsedGpay = ReceiptOcrParser.parse(gpayText, calMillis(2027, 1, 3))
        assertNotNull(parsedGpay)
        assertEquals(45_000L, parsedGpay!!.amountPaise)
        assertEquals("Swiggy", parsedGpay.merchant)
        assertEquals("Food", parsedGpay.category)
        assertEquals(Direction.DEBIT, parsedGpay.direction)
        assertEquals("401122334455", parsedGpay.utr)

        val paperReceipt = """
            AARAV SUPERMARKET
            GSTIN: 29ABCDE1234F1Z5
            Milk 2L         120.00
            Sub Total       900.00
            GST 5%           45.00
            Grand Total   ₹ 945.00
        """.trimIndent()
        val parsedPaper = ReceiptOcrParser.parse(paperReceipt, calMillis(2027, 1, 3))
        assertNotNull(parsedPaper)
        assertEquals(94_500L, parsedPaper!!.amountPaise)
        assertEquals("Aarav Supermarket", parsedPaper.merchant)
    }

    @Test
    fun `UpiPayHelper builds valid upi link and WhatsApp share copy`() {
        assertTrue(UpiPayHelper.isValidUpiId("alex@okaxis"))
        assertFalse(UpiPayHelper.isValidUpiId("not-a-vpa"))

        val uri = UpiPayHelper.buildUpiUri(
            upiId = "alex@okaxis",
            payeeName = "Alex",
            amountPaise = 60_000L,
            note = "New Year Dinner"
        )
        assertTrue(uri.startsWith("upi://pay?pa=alex%40okaxis") || uri.startsWith("upi://pay?pa=alex@okaxis"))
        assertTrue(uri.contains("am=600.00"))
        assertTrue(uri.contains("cu=INR"))

        val msg = UpiPayHelper.formatShareMessage("Rahul", "Dinner", 60_000L, "alex@okaxis", "Alex")
        assertTrue(msg.contains("Rahul"))
        assertTrue(msg.contains("₹600.00"))
        assertTrue(msg.contains("upi://pay?"))
    }

    @Test
    fun `MerchantRuleCodec round-trips rules and matches patterns cleanly`() {
        val rules = listOf(
            MerchantRule("q482910@okaxis", alias = "Corner Tea Shop", category = "Food", markRecurring = false),
            MerchantRule("airtel fiber", alias = "Airtel Fiber", category = "Recharge & Bills", direction = Direction.DEBIT, markRecurring = true)
        )
        val encoded = MerchantRuleCodec.encode(rules)
        val decoded = MerchantRuleCodec.decode(encoded)
        assertEquals(rules, decoded)

        val matched = MerchantMemory.matchRule(decoded, "Q482910", "Paid to q482910@okaxis via UPI")
        assertNotNull(matched)
        assertEquals("Corner Tea Shop", matched!!.alias)
        assertEquals("Food", matched.category)
    }

    @Test
    fun `CRED bill payment parses as Self-transfer and AutoBackupWorker maps cadences`() {
        val parsed = SmsParser.parse("Rs.18,500.00 debited from ICICI A/c XX9012 for CRED Club payment Ref 701188990011.")
        assertNotNull(parsed)
        assertEquals(Direction.SELF_TRANSFER, parsed!!.direction)
        assertEquals(24L, AutoBackupWorker.cadenceHours("daily"))
        assertEquals(168L, AutoBackupWorker.cadenceHours("weekly"))
        assertEquals(720L, AutoBackupWorker.cadenceHours("monthly"))
        assertNull(ReceiptOcrParser.parse("   "))
    }

    @Test
    fun `computeResponsiveScale caps max zoom at Compact while preserving small user fonts and allowing Tiny`() {
        // Small-font user (412dp wide, 3.0 density, 0.85x font scale): never inflated!
        val smallUser = computeResponsiveScale(412f, 3.0f, 0.85f, DisplayScaleMode.COMPACT)
        assertTrue(smallUser.density <= 3.0f)
        assertEquals(0.85f, smallUser.fontScale, 0.001f)

        // Zoomed parent phone (320dp wide, 3.5 density, 1.6x font scale):
        // Compact is the maximum zoom ceiling -> density scaled down & font capped at 1.00f
        val zoomed = computeResponsiveScale(320f, 3.5f, 1.6f, DisplayScaleMode.COMPACT)
        assertTrue(zoomed.density < 3.5f)
        assertEquals(1.00f, zoomed.fontScale, 0.001f)

        // Tiny & Small modes make everything progressively smaller
        val smallMode = computeResponsiveScale(412f, 3.0f, 1.0f, DisplayScaleMode.SMALL)
        val tinyMode = computeResponsiveScale(412f, 3.0f, 1.0f, DisplayScaleMode.TINY)
        assertTrue(tinyMode.density < smallMode.density && smallMode.density < smallUser.density)
        assertTrue(tinyMode.fontScale <= 0.90f && smallMode.fontScale <= 0.96f)
    }

    @Test
    fun `smartInitial strips honorifics, BankDetector detects payment app, ImapConfigCodec keeps label, styles map cleanly`() {
        assertEquals("S", Categories.smartInitial("Mr Sundar G"))
        assertEquals("E", Categories.smartInitial("Ms. Esaivani S"))
        assertEquals("K", Categories.smartInitial("Dr. Kavitha"))
        assertEquals("?", Categories.smartInitial("(unknown)"))

        assertEquals(
            "Google Pay",
            BankDetector.detectPaymentAppName("com.google.android.apps.nbu.paisa.user", "Paid ₹450", null)
        )
        assertEquals(
            "PhonePe",
            BankDetector.detectPaymentAppName("HDFCBK", "Paid via PhonePe on HDFC Bank A/c 4821", null)
        )
        assertTrue(BankDetector.isSpecificPaymentApp("Google Pay"))
        assertFalse(BankDetector.isSpecificPaymentApp("UPI"))

        val acct = ImapAccount(
            id = "1",
            provider = "Gmail",
            host = "imap.gmail.com",
            port = 993,
            email = "me@gmail.com",
            appPassword = "abcdefghijklmnop",
            label = "Personal · HDFC"
        )
        val decoded = ImapConfigCodec.decode(ImapConfigCodec.encode(listOf(acct)))
        assertEquals(1, decoded.size)
        assertEquals("Personal · HDFC", decoded.first().label)

        assertEquals(HomeHeaderStyle.RING, HomeHeaderStyle.fromId("gauge"))
        assertEquals(HomeHeaderStyle.BENTO, HomeHeaderStyle.fromId("balance"))
        assertEquals(HomeHeaderStyle.SPEEDOMETER, HomeHeaderStyle.fromId("speedometer"))
        assertEquals(HomeHeaderStyle.METER, HomeHeaderStyle.fromId("meter"))
        assertEquals(HomeHeaderStyle.COMPACT, HomeHeaderStyle.fromId("compact"))
        assertEquals(RowBadgeStyle.INITIALS, RowBadgeStyle.fromId("initials"))
        assertEquals(RowBadgeStyle.ICONS, RowBadgeStyle.fromId(null))
    }
}
