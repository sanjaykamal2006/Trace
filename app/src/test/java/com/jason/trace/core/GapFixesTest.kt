package com.jason.trace.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GapFixesTest {

    @Test
    fun `foreign currency spend without INR goes to Review instead of Ignored`() {
        val sms = "Alert: USD 20.00 spent on HDFC Card XX4821 at CURSOR AI on 01-Jan-27. Avl Limit: INR 1,50,000.00."
        val parsed = SmsParser.parse(sms)
        assertNull(parsed)
        assertEquals(SmsOutcome.NeedsReview, SmsIngest.classify("HDFCBK", sms, 1_700_000_000_000L))
    }

    @Test
    fun `foreign currency spend with INR billed parses exact INR and ignores Avl Limit`() {
        val sms = "Spent USD 10.00 (INR 855.50) debited from ICICI Card XX1122 at NETFLIX on 01-Jan-27. Avl Limit: INR 99,000.00"
        val parsed = SmsParser.parse(sms)
        assertNotNull(parsed)
        assertEquals(85550L, parsed!!.amountPaise)
        assertEquals(Direction.DEBIT, parsed.direction)
        assertEquals("Netflix", parsed.merchant)
    }

    @Test
    fun `credit card bill payment auto marks as Self-transfer`() {
        val sms = "Rs.14,200.00 debited from A/c XX4821 towards your HDFC Credit Card bill payment Ref 701122334455."
        val parsed = SmsParser.parse(sms)
        assertNotNull(parsed)
        assertEquals(Direction.SELF_TRANSFER, parsed!!.direction)
        assertEquals(1420000L, parsed.amountPaise)
    }

    @Test
    fun `ATM withdrawal without merchant names itself ATM Cash Withdrawal`() {
        val sms = "Rs.2,000.00 debited from SBI A/c XX9900 at ATM on 01-Jan-27."
        val parsed = SmsParser.parse(sms)
        assertNotNull(parsed)
        assertEquals("ATM", parsed!!.mode)
        assertEquals("Atm Cash Withdrawal", parsed.merchant)
    }

    @Test
    fun `email notification opt-in parses Gmail bank alert and ignores regular emails`() {
        val gmail = "com.google.android.gm"
        assertNull(
            NotificationParser.parse(gmail, "HDFC Bank alert", "Rs.199.00 debited from A/c *4821 to SWIGGY via UPI.", allowEmailNotifications = false)
        )
        val ok = NotificationParser.parse(
            gmail,
            "HDFC Bank: Transaction alert",
            "Rs.199.00 debited from A/c *4821 to SWIGGY via UPI.",
            allowEmailNotifications = true
        )
        assertNotNull(ok)
        assertEquals(19900L, ok!!.amountPaise)
        assertEquals("Swiggy", ok.merchant)

        // Regular promotional email must still be ignored
        assertNull(
            NotificationParser.parse(gmail, "Your OTP is 448811", "Rs.500 offer cashback won click to shop", allowEmailNotifications = true)
        )
    }

    @Test
    fun `EmailAlertParser strips HTML and Quoted-Printable and classifies sub-500 UPI alert`() {
        val htmlBody = """
            <html><style>.x{color:red}</style><body>
            <div>Dear Customer,<br/>Rs.=E2=82=B9? No: Rs. 149.00 debited from A/c **4821=
             to ZOMATO via UPI Ref 701122334466.</div>
            </body></html>
        """.trimIndent()
        val outcome = EmailAlertParser.classifyEmail(
            from = "alerts@hdfcbank.net",
            subject = "Transaction alert on your HDFC Bank account",
            rawBody = htmlBody,
            timestampMillis = 1_700_000_000_000L
        )
        assertTrue(outcome is SmsOutcome.Parsed)
        val parsed = (outcome as SmsOutcome.Parsed).parsed
        assertEquals(14900L, parsed.amountPaise)
        assertEquals("Zomato", parsed.merchant)
        assertEquals("701122334466", parsed.utr)
    }

    @Test
    fun `ImapConfigCodec round-trips multi-account configs cleanly`() {
        val accounts = listOf(
            ImapAccount("1", "Gmail", "imap.gmail.com", 993, "a@gmail.com", "abcd efgh ijkl mnop", 42L),
            ImapAccount("2", "Outlook", "outlook.office365.com", 993, "b@outlook.com", "xyz!@#", 99L)
        )
        val decoded = ImapConfigCodec.decode(ImapConfigCodec.encode(accounts))
        assertEquals(accounts, decoded)
    }

    @Test
    fun `CsvImport handles semicolon delimiter, over 25 preamble rows, UTR, and CC self-transfer`() {
        val preamble = (1..32).joinToString("\n") { "Account Summary Line $it;;" }
        val csv = """
            $preamble
            Txn Date;Narration;Debit;Credit;Reference
            01/01/2027;UPI/P2M/701122339988/SWIGGY;245.50;;701122339988
            02/01/2027;Payment towards HDFC Credit Card bill;12000.00;;998877665544
        """.trimIndent()
        val res = CsvImport.parse(csv)
        assertEquals(2, res.rows.size)
        assertEquals("701122339988", res.rows[0].utr)
        assertEquals(24550L, res.rows[0].amountPaise)
        assertEquals("Swiggy", res.rows[0].merchant)
        assertEquals(Direction.SELF_TRANSFER, res.rows[1].direction)
    }

    @Test
    fun `XlsImport parses disguised HTML xls tables cleanly`() {
        val html = """
            <html><body><table>
              <tr><td>Bank Statement</td></tr>
              <tr><th>Date</th><th>Description</th><th>Withdrawal</th><th>Deposit</th></tr>
              <tr><td>01-01-2027</td><td>UPI/123456789012/ZEPTO</td><td>320.00</td><td></td></tr>
            </table></body></html>
        """.trimIndent()
        val res = XlsImport.parse(html.toByteArray(Charsets.UTF_8))
        assertEquals(1, res.rows.size)
        assertEquals(32000L, res.rows[0].amountPaise)
        assertEquals("Zepto", res.rows[0].merchant)
    }

    @Test
    fun `PdfStatementImport extracts multiline statement rows and ignores closing balance`() {
        val pdfText = """
            HDFC Bank Account Statement
            01/01/2027 UPI-SWIGGY INDIA 450.00 Dr 14,550.00
            02/01/2027 Salary Credit from
            ACME CORP 50,000.00 Cr 64,550.00
            Closing Balance 64,550.00
        """.trimIndent()
        val res = PdfStatementImport.parseExtractedText(pdfText)
        assertEquals(2, res.rows.size)
        assertEquals(45000L, res.rows[0].amountPaise)
        assertEquals(Direction.DEBIT, res.rows[0].direction)
        assertEquals(5000000L, res.rows[1].amountPaise)
        assertEquals(Direction.CREDIT, res.rows[1].direction)
    }

    @Test
    fun `Dedupe matches partial merchant names and calendar day cleanly`() {
        assertTrue(Dedupe.merchantMatches("Zomato", "Zomato India Pvt Ltd"))
        val t1 = 1_704_067_200_000L // midnight UTC
        val t2 = t1 + 5 * 60 * 60 * 1000L
        assertTrue(Dedupe.sameCalendarDay(t1, t2))
        assertFalse(Dedupe.sameCalendarDay(t1, t1 + 36 * 60 * 60 * 1000L))
    }

    @Test
    fun `BackupCodec preserves receiptUri cleanly`() {
        val data = BackupData(
            transactions = listOf(
                BackupTransaction(
                    id = 1L,
                    amountPaise = 49900L,
                    merchant = "Cafe",
                    category = "Food",
                    direction = "DEBIT",
                    timestampMillis = 1_700_000_000_000L,
                    note = "lunch",
                    source = "MANUAL",
                    utr = null,
                    accountLast4 = null,
                    mode = null,
                    mergedIntoId = null,
                    mergedCount = 0,
                    manuallyEdited = false,
                    receiptUri = "content://media/external/images/42"
                )
            ),
            customCategories = emptyList(),
            settings = emptyMap(),
            unparsedSms = emptyList()
        )
        val restored = BackupCodec.fromJson(BackupCodec.toJson(data))
        assertEquals("content://media/external/images/42", restored.transactions.single().receiptUri)
    }
}
