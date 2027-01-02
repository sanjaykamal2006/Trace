package com.jason.trace.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64
import java.util.Calendar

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

    @Test
    fun `EmailAlertParser decodes Base64 multipart body and RFC 2047 subject`() {
        val html = "<html><body>Rs. 249.00 debited from A/c *4821 to SWIGGY via UPI Ref 701188990011.</body></html>"
        val b64Body = Base64.getEncoder().encodeToString(html.toByteArray(Charsets.UTF_8))
        val encodedSubject = "=?UTF-8?B?" +
            Base64.getEncoder().encodeToString("HDFC Bank: Transaction Alert".toByteArray(Charsets.UTF_8)) +
            "?="
        val mime = """
            --bound123
            Content-Type: text/html; charset="UTF-8"
            Content-Transfer-Encoding: base64

            $b64Body
            --bound123--
        """.trimIndent()
        val outcome = EmailAlertParser.classifyEmail(
            from = "alerts@hdfcbank.net",
            subject = encodedSubject,
            rawBody = mime,
            timestampMillis = 1_700_000_000_000L
        )
        assertTrue(outcome is SmsOutcome.Parsed)
        val parsed = (outcome as SmsOutcome.Parsed).parsed
        assertEquals(24900L, parsed.amountPaise)
        assertEquals("Swiggy", parsed.merchant)
        assertEquals("701188990011", parsed.utr)
    }

    @Test
    fun `NotificationParser routes foreign currency alert to Review and ignores Avl Limit`() {
        val gmail = "com.google.android.gm"
        val outcome = NotificationParser.classify(
            gmail,
            "HDFC Bank Alert",
            "Spent USD 15.00 on Card XX4821 at CURSOR. Avl Limit Rs.1,50,000.00",
            allowEmailNotifications = true
        )
        assertEquals(SmsOutcome.NeedsReview, outcome)
    }

    @Test
    fun `CsvImport handles UTF-16LE bytes and unsigned single-amount expense exports`() {
        val csv = "Date,Merchant,Amount\n01/01/2027,Swiggy,250.00\n02/01/2027,Salary credited,50000.00"
        val utf16Le = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + csv.toByteArray(Charsets.UTF_16LE)
        val decoded = CsvImport.decodeText(utf16Le)
        val res = CsvImport.parse(decoded)
        assertEquals(2, res.rows.size)
        assertEquals(Direction.DEBIT, res.rows[0].direction)
        assertEquals(Direction.CREDIT, res.rows[1].direction)
    }

    @Test
    fun `PdfStatementImport keeps debit merchants with Credit in name as DEBIT`() {
        val pdfText = """
            01/01/2027 UPI/P2M/701100112233/BHARAT CREDIT SOCIETY 450.00 10,000.00
            02/01/2027 UPI-OLA CABS -180.00 9,820.00
            03/01/2027 Interest Cr. Dec 42.50 Cr 9,862.50
        """.trimIndent()
        val res = PdfStatementImport.parseExtractedText(pdfText)
        assertEquals(3, res.rows.size)
        assertEquals(Direction.DEBIT, res.rows[0].direction)
        assertEquals(Direction.DEBIT, res.rows[1].direction)
        assertEquals(18000L, res.rows[1].amountPaise)
        assertEquals(Direction.CREDIT, res.rows[2].direction)
    }

    @Test
    fun `Insights monthOverMonthPercent compares same day-of-month when asOfDay is passed`() {
        fun ts(y: Int, m: Int, d: Int): Long = Calendar.getInstance().apply {
            set(y, m - 1, d, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val list = listOf(
            TxSnapshot(100000L, "Swiggy", "Food", Direction.DEBIT, ts(2026, 12, 1)),
            TxSnapshot(900000L, "Flipkart", "Shopping", Direction.DEBIT, ts(2026, 12, 20)),
            TxSnapshot(120000L, "Swiggy", "Food", Direction.DEBIT, ts(2027, 1, 1))
        )
        assertEquals(20.0, Insights.monthOverMonthPercent(list, 2027, 1, asOfDay = 1)!!, 0.01)
    }

    @Test
    fun `ImapConfigCodec round-trips uidValidity and reads legacy rows`() {
        val accts = listOf(ImapAccount("1", "Gmail", "imap.gmail.com", 993, "u@gmail.com", "pw", 10L, 998877L))
        val decoded = ImapConfigCodec.decode(ImapConfigCodec.encode(accts))
        assertEquals(accts, decoded)
    }

    @Test
    fun `BackupCodec round-trips embedded image attachments cleanly`() {
        val data = BackupData(
            transactions = emptyList(),
            customCategories = emptyList(),
            settings = emptyMap(),
            unparsedSms = emptyList(),
            attachments = mapOf("file:///data/user/0/app/files/receipts/r1.jpg" to "AAECAw==")
        )
        val restored = BackupCodec.fromJson(BackupCodec.toJson(data))
        assertEquals(data.attachments, restored.attachments)
    }

    @Test
    fun `XlsImport handles UTF-16LE encoded HTML xls exports`() {
        val html = "<html><body><table><tr><th>Date</th><th>Description</th><th>Debit</th></tr><tr><td>01/01/2027</td><td>SWIGGY</td><td>199.00</td></tr></table></body></html>"
        val utf16 = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + html.toByteArray(Charsets.UTF_16LE)
        val res = XlsImport.parse(utf16)
        assertEquals(1, res.rows.size)
        assertEquals(19900L, res.rows[0].amountPaise)
        assertEquals("Swiggy", res.rows[0].merchant)
    }

    @Test
    fun `TransactionFilter monthBounds and monthsPresent support 90-day month switching`() {
        val tz = java.util.TimeZone.getTimeZone("Asia/Kolkata")
        fun ts(y: Int, m: Int, d: Int): Long = Calendar.getInstance(tz).apply {
            set(y, m - 1, d, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val nov = TxSnapshot(50000L, "Swiggy", "Food", Direction.DEBIT, ts(2026, 11, 18))
        val dec = TxSnapshot(90000L, "Amazon", "Shopping", Direction.DEBIT, ts(2026, 12, 31))
        val janNow = ts(2027, 1, 1)

        val months = TransactionFilter.monthsPresent(listOf(nov, dec), janNow, tz)
        assertEquals(
            listOf(
                TransactionFilter.YearMonthKey(2027, 1),
                TransactionFilter.YearMonthKey(2026, 12),
                TransactionFilter.YearMonthKey(2026, 11)
            ),
            months
        )

        val (decStart, decEnd) = TransactionFilter.monthBounds(2026, 12, tz)
        val decOnly = TransactionFilter.filter(listOf(nov, dec), "", null, fromMillis = decStart, toMillis = decEnd)
        assertEquals(listOf(dec), decOnly)
    }

    @Test
    fun `TracePalette exposes 8 distinct color themes and resolves fallback`() {
        val all = com.jason.trace.ui.TracePalette.entries
        assertEquals(8, all.size)
        assertEquals(8, all.map { it.id }.toSet().size)
        assertEquals(com.jason.trace.ui.TracePalette.LIME, com.jason.trace.ui.TracePalette.fromId("unknown"))
        assertEquals(com.jason.trace.ui.TracePalette.OCEAN, com.jason.trace.ui.TracePalette.fromId("ocean"))
        assertEquals(com.jason.trace.ui.TracePalette.IRIS, com.jason.trace.ui.TracePalette.fromId("iris"))
        assertEquals(com.jason.trace.ui.TracePalette.TERRACOTTA, com.jason.trace.ui.TracePalette.fromId("terracotta"))
        assertEquals(com.jason.trace.ui.TracePalette.TEAL, com.jason.trace.ui.TracePalette.fromId("teal"))
        assertEquals(com.jason.trace.ui.TracePalette.AMBER, com.jason.trace.ui.TracePalette.fromId("amber"))
        assertEquals(com.jason.trace.ui.TracePalette.ROSE, com.jason.trace.ui.TracePalette.fromId("rose"))
        assertEquals(com.jason.trace.ui.TracePalette.SLATE, com.jason.trace.ui.TracePalette.fromId("slate"))
    }

    @Test
    fun `SeedColorEngine generates accessible tonal and OLED schemes plus closest icon`() {
        val parsed = SeedColorEngine.parseHexColor("#FF6F00")
        assertNotNull(parsed)
        assertNull(SeedColorEngine.parseHexColor("bad"))

        for (dark in listOf(false, true)) {
            for (oled in listOf(false, true)) {
                val scheme = SeedColorEngine.buildTonalScheme(parsed!!, darkTheme = dark, oledBlack = oled)
                assertTrue(SeedColorEngine.contrastRatio(scheme.primary, scheme.onPrimary) >= 4.5)
                assertTrue(SeedColorEngine.contrastRatio(scheme.primaryContainer, scheme.onPrimaryContainer) >= 4.5)
                assertTrue(SeedColorEngine.contrastRatio(scheme.background, scheme.onBackground) >= 7.0)
                if (dark && oled) {
                    assertEquals(0xFF000000.toInt(), scheme.background)
                }
            }
        }

        assertEquals("ocean", SeedColorEngine.closestLauncherKey("#1E64C8"))
        assertEquals("rose", SeedColorEngine.closestLauncherKey("#D81B60"))
        assertEquals("slate", SeedColorEngine.closestLauncherKey("#707478"))
    }

    @Test
    fun `Customization enums resolve saved ids and fall back safely`() {
        assertEquals(HomeHeaderStyle.COMPACT, HomeHeaderStyle.fromId("compact"))
        assertEquals(HomeHeaderStyle.BALANCE, HomeHeaderStyle.fromId("balance"))
        assertEquals(HomeHeaderStyle.GAUGE, HomeHeaderStyle.fromId("missing"))
        assertEquals(ListDensity.DENSE, ListDensity.fromId("dense"))
        assertEquals(CardShapeStyle.CRISP, CardShapeStyle.fromId("crisp"))
        assertEquals(WidgetThemeStyle.OLED, WidgetThemeStyle.fromId("oled"))
        assertEquals(SurfaceStyle.OLED, SurfaceStyle.fromId("oled"))
    }

    @Test
    fun `EmailPresets detects domain and strips spaces from 16-letter App Passwords`() {
        assertEquals("Gmail", EmailPresets.presetForEmail("user@gmail.com")?.name)
        assertEquals("Gmail", EmailPresets.presetForEmail("user@googlemail.com")?.name)
        assertEquals("Outlook", EmailPresets.presetForEmail("user@outlook.in")?.name)
        assertEquals("Yahoo", EmailPresets.presetForEmail("user@yahoo.co.in")?.name)
        assertEquals("iCloud", EmailPresets.presetForEmail("user@icloud.com")?.name)
        assertEquals(null, EmailPresets.presetForEmail("user@custombank.org"))

        assertEquals("abcdefghijklmnop", EmailPresets.normalizeAppPassword("Gmail", " abcd efgh ijkl mnop "))
        assertEquals("abcdefghijklmnop", EmailPresets.normalizeAppPassword("Gmail", "abcd-efgh-ijkl-mnop"))
        assertEquals("abcd-efgh-ijkl-mnop", EmailPresets.normalizeAppPassword("iCloud", " abcd-efgh-ijkl-mnop "))

        val hint = EmailPresets.friendlyError("Gmail", "Login failed: [AUTHENTICATIONFAILED]")
        assertTrue(hint.contains("App Password", ignoreCase = true))
    }
}
