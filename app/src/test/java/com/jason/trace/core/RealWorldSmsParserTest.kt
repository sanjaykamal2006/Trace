package com.jason.trace.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Real-world SMS formats, researched 25 Dec 2026 from public sources
 * (open-source parser fixtures, per-bank format pages). All numbers are
 * fictional/anonymised. These are the formats Trace's parser must
 * handle in the wild — the synthetic tests in SmsParserTest only
 * cover the shapes we invented.
 *
 * Sources: bank_upi_sms_parser / upi_parser / upi_sms_parser docs,
 * PennyWise per-bank pages, moneytimeline, dev.to, pouchly.
 */
class RealWorldSmsParserTest {

    // ---- SBI ----

    @Test
    fun `SBI UPI debit has no currency marker`() {
        val parsed = SmsParser.parse(
            "Dear UPI user A/C X1001 debited by 305.0 on date 08Oct25 trf to AAHARA CAFE " +
                "Refno 100000000001 If not u? call-18001234567 for other services-9000000001-SBI"
        )
        assertNotNull(parsed)
        assertEquals(30500L, parsed!!.amountPaise)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("Aahara Cafe", parsed.merchant)
        assertEquals("100000000001", parsed.utr)
        assertEquals("1001", parsed.accountLast4)
    }

    // ---- HDFC ----

    @Test
    fun `HDFC UPI sent to merchant`() {
        val parsed = SmsParser.parse(
            "Sent Rs.450.00 From HDFC Bank A/c *1234 To SWIGGY On 26/08/26 Ref 418276539012"
        )
        assertNotNull(parsed)
        assertEquals(45000L, parsed!!.amountPaise)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("Swiggy", parsed.merchant)
        assertEquals("418276539012", parsed.utr)
        assertEquals("1234", parsed.accountLast4)
    }

    @Test
    fun `HDFC card spent`() {
        val parsed = SmsParser.parse(
            "Spent Rs.1,299.00 On HDFC Bank Card 5678 At AMAZON On 2026-08-26:12:34:56"
        )
        assertNotNull(parsed)
        assertEquals(129900L, parsed!!.amountPaise)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("Amazon", parsed.merchant)
        assertEquals("5678", parsed.accountLast4)
        assertEquals("CARD", parsed.mode)
    }

    // ---- ICICI ----

    @Test
    fun `ICICI debit two-sided with 3-digit account tail`() {
        val parsed = SmsParser.parse(
            "ICICI Bank Acct XX280 debited for Rs 598.10 on 02-Jun-26; Dominos Pizza credited. " +
                "UPI:123456789015"
        )
        assertNotNull(parsed)
        assertEquals(59810L, parsed!!.amountPaise)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("Dominos Pizza", parsed.merchant)
        assertEquals("123456789015", parsed.utr)
        assertEquals("280", parsed.accountLast4)
    }

    @Test
    fun `ICICI credit from person`() {
        val parsed = SmsParser.parse(
            "Dear Customer, Acct XX280 is credited with Rs 21000.00 on 04-May-26 from " +
                "ASHISH MAHENDRA. UPI:122599212796-ICICI Bank."
        )
        assertNotNull(parsed)
        assertEquals(2100000L, parsed!!.amountPaise)
        assertEquals(Direction.CREDIT, parsed.direction)
        assertEquals("Ashish Mahendra", parsed.merchant)
        assertEquals("122599212796", parsed.utr)
        assertEquals("280", parsed.accountLast4)
    }

    @Test
    fun `ICICI bill payment Info BIL merchant`() {
        val parsed = SmsParser.parse(
            "ICICI Bank Acct XX8012 debited with INR 2,999.00 on 24-Oct-26. Info: BIL*NETFLIX"
        )
        assertNotNull(parsed)
        assertEquals(299900L, parsed!!.amountPaise)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("Netflix", parsed.merchant)
        assertEquals("8012", parsed.accountLast4)
    }

    // ---- Axis ----

    @Test
    fun `Axis UPI path format with INR amount`() {
        val parsed = SmsParser.parse(
            "INR 450.00 debited A/c no. XX1234 26-08-26 12:34:56 UPI/P2M/418276539012/SWIGGY"
        )
        assertNotNull(parsed)
        assertEquals(45000L, parsed!!.amountPaise)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("Swiggy", parsed.merchant)
        assertEquals("418276539012", parsed.utr)
        assertEquals("1234", parsed.accountLast4)
    }

    @Test
    fun `Axis card spent at merchant`() {
        val parsed = SmsParser.parse(
            "Spent Rs 450.00 on Axis Bank Card no. XX4321 at SHELL PETROL on 26-08-26"
        )
        assertNotNull(parsed)
        assertEquals(45000L, parsed!!.amountPaise)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("Shell Petrol", parsed.merchant)
        assertEquals("4321", parsed.accountLast4)
        assertEquals("CARD", parsed.mode)
    }

    // ---- Kotak ----

    @Test
    fun `Kotak debit AC mask and VPA`() {
        val parsed = SmsParser.parse(
            "Rs.650.00 debited from Kotak Bank AC XX5566 on 18-11-26 to VPA cafe@okkotak " +
                "(UPI Ref 112233445566). Bal Rs.18,905.40."
        )
        assertNotNull(parsed)
        assertEquals(65000L, parsed!!.amountPaise)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("Cafe", parsed.merchant)
        assertEquals("112233445566", parsed.utr)
        assertEquals("5566", parsed.accountLast4)
    }

    @Test
    fun `Kotak cashback sent to account is money in`() {
        val parsed = SmsParser.parse(
            "Cashback of Rs.50.00 sent to your A/c XX5566 on 25-12-26."
        )
        assertNotNull(parsed)
        assertEquals(5000L, parsed!!.amountPaise)
        assertEquals(Direction.CREDIT, parsed.direction)
    }

    // ---- PNB ----

    @Test
    fun `PNB debit thru UPI`() {
        val parsed = SmsParser.parse(
            "A/c X0298 debited INR 141.50 Dt 28-05-26 00:51:33 to ABHISHEK PANWA thru " +
                "UPI:002507445616.Bal INR 263.50 -PNB"
        )
        assertNotNull(parsed)
        assertEquals(14150L, parsed!!.amountPaise)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("Abhishek Panwa", parsed.merchant)
        assertEquals("002507445616", parsed.utr)
        assertEquals("0298", parsed.accountLast4)
    }

    @Test
    fun `PNB credit by person thru UPI`() {
        val parsed = SmsParser.parse(
            "A/c X0298 credited for INR 593.00 on 30-05-26 19:01:10 by ABHISHEK PANWA thru " +
                "UPI.AvlBal INR 856.50-PNB"
        )
        assertNotNull(parsed)
        assertEquals(59300L, parsed!!.amountPaise)
        assertEquals(Direction.CREDIT, parsed.direction)
        assertEquals("Abhishek Panwa", parsed.merchant)
        assertEquals("0298", parsed.accountLast4)
    }

    // ---- Bank of Baroda ----

    @Test
    fun `BOB credit uses Cr abbreviation and VPA merchant`() {
        val parsed = SmsParser.parse(
            "Rs.1000.00 Cr. to merchant@okaxis A/c XX345678 on 16-11-2024. AvlBal:Rs10000.00. " +
                "Ref:1234567890 -Bank of Baroda"
        )
        assertNotNull(parsed)
        assertEquals(100000L, parsed!!.amountPaise)
        assertEquals(Direction.CREDIT, parsed.direction)
        assertEquals("Merchant", parsed.merchant)
        assertEquals("1234567890", parsed.utr)
        assertEquals("5678", parsed.accountLast4)
    }

    // ---- Canara ----

    @Test
    fun `Canara IMPS credit uses Cr and 3-digit tail`() {
        val parsed = SmsParser.parse(
            "A/c XX123 Cr INR 1,00,000.00 on 30/11/26 from TEST PAYER; IMPS: 123456789012; " +
                "Bal INR 1,05,000.00-CanaraBank"
        )
        assertNotNull(parsed)
        assertEquals(10000000L, parsed!!.amountPaise)
        assertEquals(Direction.CREDIT, parsed.direction)
        assertEquals("Test Payer", parsed.merchant)
        assertEquals("123456789012", parsed.utr)
        assertEquals("123", parsed.accountLast4)
    }

    // ---- IDFC First ----

    @Test
    fun `IDFC debit two-sided with RRN ref`() {
        val parsed = SmsParser.parse(
            "Your A/c XX4614 debited by Rs. 1,172.06 on 15/01/26; REDBUS credited. " +
                "RRN 123456789014. Available balance Rs. 9,134.15. Team IDFC FIRST Bank"
        )
        assertNotNull(parsed)
        assertEquals(117206L, parsed!!.amountPaise)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("Redbus", parsed.merchant)
        assertEquals("123456789014", parsed.utr)
        assertEquals("4614", parsed.accountLast4)
    }

    // ---- Yes Bank ----

    @Test
    fun `Yes Bank card spent with UPI handle merchant`() {
        val parsed = SmsParser.parse(
            "INR 24.00 spent on YES BANK Card X3349 @UPI_MOHAMMED AKRAM 23-08-2025 11:51:19 am. " +
                "Avl Lmt INR 212,012.60. SMS BLKCC 3349 to 9000000001 if not you"
        )
        assertNotNull(parsed)
        assertEquals(2400L, parsed!!.amountPaise)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("Mohammed Akram", parsed.merchant)
        assertEquals("3349", parsed.accountLast4)
        assertEquals("CARD", parsed.mode)
    }

    // ---- Federal ----

    @Test
    fun `Federal verb-first debit to VPA`() {
        val parsed = SmsParser.parse(
            "Debited Rs 123.45 from a/c X9999 on 10Jan26 12:34 via UPI to sampleshop@o. " +
                "Ref 123456789012.Bal Rs 1245.46. Not you?Call 0000000000 -Federal Bank"
        )
        assertNotNull(parsed)
        assertEquals(12345L, parsed!!.amountPaise)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("Sampleshop", parsed.merchant)
        assertEquals("123456789012", parsed.utr)
        assertEquals("9999", parsed.accountLast4)
    }

    // ---- Indian Bank ----

    @Test
    fun `Indian Bank sent with RRN and glued periods`() {
        val parsed = SmsParser.parse(
            "Sent Rs.1,500.00 from A/c *4512 on 17-07-26 to FLIPKART.RRN 213416112188." +
                "Avl Bal Rs.9585.65.Not you? SMS BLOCK to 9000000001-Indian Bank"
        )
        assertNotNull(parsed)
        assertEquals(150000L, parsed!!.amountPaise)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("Flipkart", parsed.merchant)
        assertEquals("213416112188", parsed.utr)
        assertEquals("4512", parsed.accountLast4)
    }

    // ---- Bank of India ----

    @Test
    fun `BOI cash deposit has no real merchant`() {
        val parsed = SmsParser.parse(
            "BOI - Cash Rs. 500 deposited in your account XX5468 from Cash Acceptor Machine " +
                "R0807030 at MAIN ROAD ON 14-10-2025. Available balance Rs. 15000.50"
        )
        assertNotNull(parsed)
        assertEquals(50000L, parsed!!.amountPaise)
        assertEquals(Direction.CREDIT, parsed.direction)
        assertNull(parsed.merchant)
        assertEquals("5468", parsed.accountLast4)
    }

    // ---- Central Bank of India ----

    @Test
    fun `Central Bank NEFT credit with XUTR ref`() {
        val parsed = SmsParser.parse(
            "Rs. 5,000.00 credited to your A/c xxxxxx1234 on 03/01/2026 through NEFT vide " +
                "Ref No./XUTR/IN22AB12CD34EF56 By. NEXTBILLION TECHNOLOGY PRIVATE LIMI-CBoI"
        )
        assertNotNull(parsed)
        assertEquals(500000L, parsed!!.amountPaise)
        assertEquals(Direction.CREDIT, parsed.direction)
        assertEquals("Nextbillion Technology Limi", parsed.merchant)
        assertEquals("IN22AB12CD34EF56", parsed.utr)
        assertEquals("1234", parsed.accountLast4)
        assertEquals("NEFT", parsed.mode)
    }

    // ---- UPI apps (shared canonical formats) ----

    @Test
    fun `canonical UPI debit paid to person`() {
        val parsed = SmsParser.parse(
            "₹58 paid to Mr PRADEEP KUMAR via UPI on 06-Jun-26. UPI Ref No 418276539012"
        )
        assertNotNull(parsed)
        assertEquals(5800L, parsed!!.amountPaise)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("Mr Pradeep Kumar", parsed.merchant)
        assertEquals("418276539012", parsed.utr)
        assertEquals("UPI", parsed.mode)
    }

    @Test
    fun `canonical UPI credit received from VPA`() {
        val parsed = SmsParser.parse(
            "You have received Rs.500 from ANITA RAO@okhdfcbank via UPI. UPI Ref No 418276539012"
        )
        assertNotNull(parsed)
        assertEquals(50000L, parsed!!.amountPaise)
        assertEquals(Direction.CREDIT, parsed.direction)
        assertEquals("Anita Rao", parsed.merchant)
        assertEquals("418276539012", parsed.utr)
    }

    @Test
    fun `PhonePe wallet payment to shop called Refund Corner is a debit`() {
        val parsed = SmsParser.parse(
            "You've paid Rs.120.00 via PhonePe wallet for LOADED FRIES REFUND CORNER. " +
                "Not you? Call us on 022-68727374. Remaining balance: Rs.30.00. " +
                "To top-up click https://phone.pe/PHONPE/ws"
        )
        assertNotNull(parsed)
        assertEquals(12000L, parsed!!.amountPaise)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("Loaded Fries Refund Corner", parsed.merchant)
    }

    @Test
    fun `Paytm wallet debit has no merchant`() {
        val parsed = SmsParser.parse(
            "Rs.250 debited from Paytm wallet. Available bal Rs.750"
        )
        assertNotNull(parsed)
        assertEquals(25000L, parsed!!.amountPaise)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertNull(parsed.merchant)
    }

    // ---- Direction traps ----

    @Test
    fun `outgoing NEFT credited to the beneficiary is a debit`() {
        val parsed = SmsParser.parse(
            "INR 5,000.00 credited to the beneficiary A/c XX5678 on 25-12-26 from your " +
                "A/c XX1234. Ref No 123456789012"
        )
        assertNotNull(parsed)
        assertEquals(Direction.DEBIT, parsed!!.direction)
        assertEquals(500000L, parsed.amountPaise)
    }

    @Test
    fun `reversed amount is money back in`() {
        val parsed = SmsParser.parse(
            "Rs.250.00 reversed to your A/c XX1234. UPI Ref 123456789012"
        )
        assertNotNull(parsed)
        assertEquals(Direction.CREDIT, parsed!!.direction)
        assertEquals(25000L, parsed.amountPaise)
    }

    // ---- Must be ignored completely ----

    @Test
    fun `foreign currency card spend is ignored in INR-only V1`() {
        assertNull(
            SmsParser.parse(
                "USD 11.80 spent on your HDFC Bank Credit Card XX1234 at AMAZON on 25-12-26. " +
                    "Avl Limit: INR 17,95,899.53"
            )
        )
    }

    @Test
    fun `future will-be-debited mandate notice is ignored`() {
        assertNull(
            SmsParser.parse(
                "Rs.999.00 will be debited from your A/c XX1234 on 26-12-26 towards NETFLIX mandate."
            )
        )
    }

    // ---- Sender whitelist ----

    @Test
    fun `new bank sender codes are known`() {
        val senders = listOf(
            "VM-CANBNK-S", "JM-IDFCFB-S", "JX-YESBNK-S", "JK-FEDBNK-T",
            "AD-INDBNK-S", "BOIIND", "JD-CENTBK-S", "VM-SBIUPI-S",
            "XX-UPIACT-S", "JD-PHONPE-S", "AD-SBIBNK", "VM-BOBSMS"
        )
        for (sender in senders) {
            assertEquals(sender, true, SmsSender.isKnownBankOrPaymentSender(sender))
        }
    }

    @Test
    fun `promotional sender is not a bank sender`() {
        assertEquals(false, SmsSender.isKnownBankOrPaymentSender("AD-XYZPROMO"))
        assertEquals(false, SmsSender.isKnownBankOrPaymentSender("CP-SHOPNOW"))
    }

    // ---- Found on Jason's phone, 29 Dec 2026 (synthetic numbers) ----

    @Test
    fun `promotional JioMart wallet credit is ignored, not income`() {
        // Sender "JD-JIOMRT-P": the "-P" suffix is promotional, so it
        // is not a transaction sender even though it contains "JIO".
        assertEquals(false, SmsSender.isKnownBankOrPaymentSender("JD-JIOMRT-P"))
        // And the body itself is an expiring promo, never a credit.
        assertNull(
            SmsParser.parse(
                "You have received Rs. 300 in your JioMart wallet and it expires soon! " +
                    "Click to shop now on JioMart! ct3.io/EXAMPLE"
            )
        )
        assertEquals(
            SmsOutcome.Ignored,
            SmsIngest.classify(
                "JD-JIOMRT-P",
                "You have received Rs. 300 in your JioMart wallet and it expires soon! " +
                    "Click to shop now on JioMart! ct3.io/EXAMPLE",
                0L
            )
        )
    }

    @Test
    fun `JioHotstar subscription activation names merchant and category`() {
        val parsed = SmsParser.parse(
            "Yay! Premium 1 Month is successfully activated on your JioHotstar account " +
                "1234567890. Amount paid: Rs.299.00. Next billing date: 14th November, 2026"
        )
        assertNotNull(parsed)
        assertEquals(29900L, parsed!!.amountPaise)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("JioHotstar", parsed.merchant)
        assertEquals("Entertainment", Categories.categorise(parsed.merchant))
        // Service sender ("-S") for the same brand stays known.
        assertEquals(true, SmsSender.isKnownBankOrPaymentSender("AD-JIOHTT-S"))
    }

    @Test
    fun `Slice bank received UPI parses instead of review queue`() {
        // Jason's main account: BT/JD/VA/JK-SLCBNK-S/T senders were
        // not whitelisted, so 119+ real messages sat in review.
        for (sender in listOf("BT-SLCBNK-T", "JD-SLCBNK-S", "VA-SLCBNK-T", "JK-SLCBNK-S")) {
            assertEquals(sender, true, SmsSender.isKnownBankOrPaymentSender(sender))
        }
        val body = "Received Rs. 1.69 on 29-Dec-26 in your A/c xx1234 via UPI " +
            "(Ref ID. 123456789012). Avl. Bal. Rs. 827.21 - slice"
        val parsed = SmsParser.parse(body)
        assertNotNull(parsed)
        assertEquals(169L, parsed!!.amountPaise)
        assertEquals(Direction.CREDIT, parsed.direction)
        assertEquals("123456789012", parsed.utr)
        assertEquals("1234", parsed.accountLast4)
        assertEquals(
            true,
            SmsIngest.classify("BT-SLCBNK-T", body, 0L) is SmsOutcome.Parsed
        )
    }

    @Test
    fun `Tide expense card debit and City Union sender are known`() {
        assertEquals(true, SmsSender.isKnownBankOrPaymentSender("JD-TIDEPF-S"))
        assertEquals(true, SmsSender.isKnownBankOrPaymentSender("CP-CUBANK-S"))
        val parsed = SmsParser.parse(
            "Rs.0.96 debited from your Tide Expense Card (issued by Transcorp). " +
                "Available balance is Rs..00. If unauthorized, please contact us -Team Tide."
        )
        assertNotNull(parsed)
        assertEquals(96L, parsed!!.amountPaise)
        assertEquals(Direction.DEBIT, parsed.direction)
    }

    @Test
    fun `GoKwik refund processed parses, initiated twin is ignored`() {
        assertEquals(true, SmsSender.isKnownBankOrPaymentSender("VA-GKKWIK-S"))
        val processed = SmsParser.parse(
            "Refund of INR 599.00 against your Aqualogica order 1234567890 " +
                "has been processed. The Refund reference number is 12345678901. " +
                "The amount may take 5-7 business days to reflect in your source " +
                "bank/wallet account. Powered by GoKwik!"
        )
        assertNotNull(processed)
        assertEquals(59900L, processed!!.amountPaise)
        assertEquals(Direction.REFUND, processed.direction)
        assertEquals("Aqualogica", processed.merchant)
        assertNull(
            SmsParser.parse(
                "Refund of Rs.599.00 for Aqualogica order 1234567890 initiated. " +
                    "Will reflect in source bank/wallet soon. Powered by GoKwik!"
            )
        )
    }

    @Test
    fun `Slice UPI AutoPay extracts merchant across from-account clause and ignores opaque UMN`() {
        assertEquals(true, SmsSender.isKnownBankOrPaymentSender("VM-SLCBNK-S"))
        val parsed = SmsParser.parse(
            "Successfully paid Rs.599 from slice a/c XX0111 to ZEE ENTERTAINMENT ENTERPRISES " +
                "on 01-Jan-27 via UPI AutoPay. UMN - 01a2cf6d123979078493bdelbf39731a@slc - slice"
        )
        assertNotNull(parsed)
        assertEquals(59900L, parsed!!.amountPaise)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("Zee Entertainment Enterprises", parsed.merchant)
        assertEquals("0111", parsed.accountLast4)
        assertEquals("UPI", parsed.mode)
        assertEquals("Entertainment", Categories.categorise(parsed.merchant))
    }

    @Test
    fun `boilerplate Help after for does not become merchant`() {
        val parsed = SmsParser.parse(
            "Rs.5.00 debited from A/c XX0111 on 01-Jan-27. For help, contact support."
        )
        assertNotNull(parsed)
        assertEquals(500L, parsed!!.amountPaise)
        assertNull(parsed.merchant)
    }

    @Test
    fun `BankDetector identifies bank and account tail across Slice, HDFC, SBI and ignores counterparty VPAs`() {
        val sliceParsed = SmsParser.parse(
            "Successfully paid Rs.599 from slice a/c XX0111 to ZEE ENTERTAINMENT ENTERPRISES on 01-Jan-27 via UPI AutoPay.",
            sender = "VM-SLCBNK-S"
        )
        assertEquals("Slice", sliceParsed?.bankName)
        assertEquals("Slice ••0111", BankDetector.formatAccountLabel(sliceParsed?.bankName, sliceParsed?.accountLast4))

        val hdfcParsed = SmsParser.parse(
            "Sent Rs.450.00 From HDFC Bank A/c *1234 To SWIGGY On 26/08/26 Ref 418276539012",
            sender = "AD-HDFCBK"
        )
        assertEquals("HDFC Bank", hdfcParsed?.bankName)
        assertEquals("HDFC Bank ••1234", BankDetector.formatAccountLabel(hdfcParsed?.bankName, hdfcParsed?.accountLast4))

        // Sender-only detection when body says only "Your A/c XX1001"
        val sbiBank = BankDetector.detectBankName("VM-SBIN-S", "Dear UPI user A/c X1001 debited by 305.0")
        assertEquals("SBI", sbiBank)

        // Email domain fallback
        val iciciBank = BankDetector.detectBankName("alerts@icicibank.com", "Rs.199 debited from A/c XX280")
        assertEquals("ICICI Bank", iciciBank)

        // Counterparty VPA "@okhdfcbank" must NOT falsely assign HDFC Bank as user's bank
        val vpaTrap = BankDetector.detectBankName(
            "com.google.android.apps.nbu.paisa.user",
            "You received Rs.500 from ANITA RAO@okhdfcbank via UPI"
        )
        assertEquals("Google Pay", vpaTrap)
    }
}
