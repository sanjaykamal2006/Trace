package com.jason.trace.email

import com.jason.trace.core.EmailAlertParser
import com.jason.trace.core.EmailPresets
import com.jason.trace.core.ImapAccount
import com.jason.trace.core.SmsOutcome
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Pure TLS IMAP4rev1 client (using built-in SSLSocketFactory; zero
 * external dependencies). Connects directly from the phone to the
 * user's mail server to fetch recent bank/UPI alert emails — no Trace
 * backend, no analytics, and BODY.PEEK keeps read/unread flags intact.
 */
object ImapSyncClient {

    data class FetchedEmail(
        val uid: Long,
        val from: String,
        val subject: String,
        val body: String,
        val timestampMillis: Long
    )

    data class SyncResult(
        val emails: List<FetchedEmail>,
        val maxUidSeen: Long,
        val error: String? = null,
        val uidValidity: Long = 0L
    )

    fun testConnection(account: ImapAccount): Result<Int> {
        return try {
            withSocket(account) { reader, writer ->
                login(writer, reader, account)
                val (_, lines) = command(writer, reader, "A002", "SELECT INBOX")
                val exists = lines.firstNotNullOfOrNull { line ->
                    Regex("""\*\s+(\d+)\s+EXISTS""").find(line)?.groupValues?.get(1)?.toIntOrNull()
                } ?: 0
                runCatching { command(writer, reader, "A003", "LOGOUT") }
                Result.success(exists)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun fetchRecentBankEmails(account: ImapAccount, lookbackDays: Int = 14): SyncResult {
        return try {
            withSocket(account) { reader, writer ->
                login(writer, reader, account)
                val (_, selectLines) = command(writer, reader, "A002", "SELECT INBOX")
                val serverUidValidity = selectLines.firstNotNullOfOrNull { line ->
                    Regex("""\[UIDVALIDITY\s+(\d+)]""", RegexOption.IGNORE_CASE)
                        .find(line)?.groupValues?.get(1)?.toLongOrNull()
                } ?: account.uidValidity
                val uidReset = account.uidValidity != 0L && serverUidValidity != 0L &&
                    account.uidValidity != serverUidValidity
                val baseLastUid = if (uidReset) 0L else account.lastUid

                val searchCmd = if (baseLastUid > 0L) {
                    "UID SEARCH UID ${baseLastUid + 1}:*"
                } else {
                    val cal = Calendar.getInstance().apply {
                        add(Calendar.DAY_OF_YEAR, -lookbackDays)
                    }
                    val sinceStr = SimpleDateFormat("dd-MMM-yyyy", Locale.US).format(cal.time)
                    "UID SEARCH SINCE $sinceStr"
                }
                val (_, searchLines) = command(writer, reader, "A003", searchCmd)
                val uids = searchLines
                    .filter { it.startsWith("* SEARCH", ignoreCase = true) }
                    .flatMap { it.substringAfter("SEARCH").trim().split(Regex("\\s+")) }
                    .mapNotNull { it.toLongOrNull() }
                    .filter { it > baseLastUid }
                    .sorted()
                    .takeLast(80)

                if (uids.isEmpty()) {
                    runCatching { command(writer, reader, "A004", "LOGOUT") }
                    return@withSocket SyncResult(emptyList(), baseLastUid, uidValidity = serverUidValidity)
                }

                val collected = mutableListOf<FetchedEmail>()
                var maxUid = baseLastUid
                val uidList = uids.joinToString(",")
                val (_, fetchLines) = command(
                    writer,
                    reader,
                    "A004",
                    "UID FETCH $uidList (UID INTERNALDATE BODY.PEEK[HEADER.FIELDS (FROM SUBJECT DATE CONTENT-TYPE CONTENT-TRANSFER-ENCODING)] BODY.PEEK[TEXT]<0.131072>)"
                )

                var curUid = 0L
                var curDate = System.currentTimeMillis()
                var curHeader = ""
                var curBody = ""
                var capturing: String? = null // "HEADER" or "TEXT"
                val buf = StringBuilder()

                fun flushCurrent() {
                    if (curUid > 0L) {
                        if (curUid > maxUid) maxUid = curUid
                        val from = EmailAlertParser.decodeRfc2047(extractHeader(curHeader, "From"))
                        val subject = EmailAlertParser.decodeRfc2047(extractHeader(curHeader, "Subject"))
                        val ct = extractHeader(curHeader, "Content-Type")
                        val cte = extractHeader(curHeader, "Content-Transfer-Encoding")
                        val mimeReadyBody = buildString {
                            if (ct.isNotBlank() && !curBody.contains("Content-Type:", ignoreCase = true)) {
                                append("Content-Type: ").append(ct).append('\n')
                            }
                            if (cte.isNotBlank() && !curBody.contains("Content-Transfer-Encoding:", ignoreCase = true)) {
                                append("Content-Transfer-Encoding: ").append(cte).append('\n')
                            }
                            if (isNotEmpty()) append('\n')
                            append(curBody)
                        }
                        if (EmailAlertParser.looksLikeFinancialAlert(from, subject, EmailAlertParser.extractPlainText(mimeReadyBody))) {
                            collected += FetchedEmail(curUid, from, subject, mimeReadyBody, curDate)
                        }
                    }
                    curUid = 0L
                    curDate = System.currentTimeMillis()
                    curHeader = ""
                    curBody = ""
                    capturing = null
                    buf.clear()
                }

                for (line in fetchLines) {
                    if (line.startsWith("* ") && line.contains(" FETCH ", ignoreCase = true)) {
                        if (capturing == "HEADER") curHeader = buf.toString()
                        if (capturing == "TEXT") curBody = buf.toString()
                        flushCurrent()
                        curUid = Regex("""UID\s+(\d+)""", RegexOption.IGNORE_CASE)
                            .find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                        val internalDate = Regex("""INTERNALDATE\s+"([^"]+)"""")
                            .find(line)?.groupValues?.get(1)
                        if (internalDate != null) {
                            curDate = parseImapDate(internalDate) ?: curDate
                        }
                        if (line.contains("BODY[HEADER", ignoreCase = true)) {
                            capturing = "HEADER"
                            buf.clear()
                        } else if (line.contains("BODY[TEXT]", ignoreCase = true)) {
                            capturing = "TEXT"
                            buf.clear()
                        }
                    } else if (line.contains("BODY[TEXT]", ignoreCase = true) && line.trimStart().startsWith("BODY[TEXT]", ignoreCase = true)) {
                        if (capturing == "HEADER") curHeader = buf.toString()
                        capturing = "TEXT"
                        buf.clear()
                    } else if (line.contains("BODY[HEADER", ignoreCase = true) && line.trimStart().startsWith("BODY[HEADER", ignoreCase = true)) {
                        if (capturing == "TEXT") curBody = buf.toString()
                        capturing = "HEADER"
                        buf.clear()
                    } else if (line == ")") {
                        if (capturing == "HEADER") curHeader = buf.toString()
                        if (capturing == "TEXT") curBody = buf.toString()
                        capturing = null
                    } else if (capturing != null) {
                        buf.append(line).append('\n')
                    }
                }
                if (capturing == "HEADER") curHeader = buf.toString()
                if (capturing == "TEXT") curBody = buf.toString()
                flushCurrent()

                runCatching { command(writer, reader, "A005", "LOGOUT") }
                SyncResult(collected, maxUid, uidValidity = serverUidValidity)
            }
        } catch (e: Exception) {
            SyncResult(emptyList(), account.lastUid, e.message ?: "IMAP sync failed", account.uidValidity)
        }
    }

    private fun <T> withSocket(
        account: ImapAccount,
        block: (BufferedInputStream, OutputStreamWriter) -> T
    ): T {
        val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
        val rawSocket = factory.createSocket() as SSLSocket
        rawSocket.connect(InetSocketAddress(account.host, account.port), 15_000)
        rawSocket.soTimeout = 20_000
        rawSocket.startHandshake()
        rawSocket.use { sock ->
            val reader = BufferedInputStream(sock.getInputStream())
            val writer = OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8)
            readLineAscii(reader) // consume greeting * OK
            return block(reader, writer)
        }
    }

    private fun login(writer: OutputStreamWriter, reader: BufferedInputStream, account: ImapAccount) {
        val q = { s: String -> "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"" }
        val normalizedPass = EmailPresets.normalizeAppPassword(account.provider, account.appPassword)
        val (status, lines) = command(
            writer,
            reader,
            "A001",
            "LOGIN ${q(account.email.trim())} ${q(normalizedPass)}"
        )
        if (!status.startsWith("OK", ignoreCase = true)) {
            val reason = lines.lastOrNull().orEmpty().substringAfter("A001 ", "").trim()
            val raw = if (reason.isNotBlank()) "Login failed: $reason"
            else "Login failed — check email & App Password"
            throw IllegalStateException(EmailPresets.friendlyError(account.provider, raw))
        }
    }

    private fun command(
        writer: OutputStreamWriter,
        reader: BufferedInputStream,
        tag: String,
        cmd: String
    ): Pair<String, List<String>> {
        writer.write("$tag $cmd\r\n")
        writer.flush()
        val lines = mutableListOf<String>()
        while (true) {
            val line = readLineAscii(reader) ?: break
            lines += line
            if (line.startsWith("$tag ")) {
                val status = line.removePrefix("$tag ").trim()
                return status to lines
            }
            // If server sends literal {N}, consume exact N bytes cleanly.
            val litMatch = Regex("""\{(\d+)\}$""").find(line)
            if (litMatch != null) {
                val len = litMatch.groupValues[1].toIntOrNull()?.coerceIn(0, 2 * 1024 * 1024) ?: 0
                if (len > 0) {
                    val litBytes = readExact(reader, len)
                    lines.addAll(litBytes.toString(Charsets.UTF_8).lines())
                }
            }
        }
        return "BAD" to lines
    }

    private fun readLineAscii(input: BufferedInputStream): String? {
        val out = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) return if (out.size() == 0) null else out.toByteArray().toString(Charsets.UTF_8)
            if (b == '\n'.code) break
            if (b != '\r'.code) out.write(b)
        }
        return out.toByteArray().toString(Charsets.UTF_8)
    }

    private fun readExact(input: BufferedInputStream, len: Int): ByteArray {
        val out = ByteArray(len)
        var off = 0
        while (off < len) {
            val n = input.read(out, off, len - off)
            if (n <= 0) break
            off += n
        }
        return if (off == len) out else out.copyOfRange(0, off)
    }

    private fun extractHeader(headers: String, key: String): String =
        Regex("""(?im)^$key:\s*(.+?)(?=\r?\n\S|\z)""", RegexOption.DOT_MATCHES_ALL)
            .find(headers)?.groupValues?.get(1)
            ?.replace(Regex("\r?\n\\s+"), " ")
            ?.trim().orEmpty()

    private fun parseImapDate(s: String): Long? = try {
        SimpleDateFormat("dd-MMM-yyyy HH:mm:ss Z", Locale.US).parse(s.trim())?.time
    } catch (_: Exception) {
        null
    }
}
