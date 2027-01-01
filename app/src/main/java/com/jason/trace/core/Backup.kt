package com.jason.trace.core

import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Slice 4: encrypted backup + restore (spec: an encrypted backup file
 * that must not be readable by anyone else; restore with a password
 * chosen at export; forgotten password = backup cannot be recovered).
 *
 * Plain English, for interviews: the backup is a JSON snapshot of all
 * user data, encrypted with AES-256-GCM. The key is derived from the
 * user's password with PBKDF2-HMAC-SHA256 (210,000 iterations, random
 * 16-byte salt per backup), so guessing the password from the file is
 * deliberately slow. GCM also authenticates the ciphertext, so a
 * tampered or truncated file fails cleanly instead of restoring
 * garbage. There is no server and no recovery backdoor — Trace never
 * sees the password anywhere except this phone.
 *
 * File layout: magic "TRACEBK1" | version byte | iterations (4B BE) |
 * salt length (1B) | salt | IV length (1B) | IV | ciphertext+tag.
 * Everything here is plain Kotlin/JVM (javax.crypto), no Android
 * dependency, so it unit-tests on any computer.
 */

data class BackupTransaction(
    val id: Long,
    val amountPaise: Long,
    val merchant: String,
    val category: String,
    val direction: String,
    val timestampMillis: Long,
    val note: String,
    val source: String,
    val utr: String?,
    val accountLast4: String?,
    val mode: String?,
    val mergedIntoId: Long?,
    val mergedCount: Int,
    val manuallyEdited: Boolean,
    val receiptUri: String = ""
)

data class BackupUnparsedSms(
    val id: Long,
    val sender: String,
    val body: String,
    val timestampMillis: Long,
    val status: String
)

data class BackupSplitShare(
    val id: Long,
    val splitId: Long,
    val personName: String,
    val amountPaise: Long,
    val settled: Boolean
)

data class BackupSplit(
    val id: Long,
    val title: String,
    val totalPaise: Long,
    val yourSharePaise: Long,
    val createdAtMillis: Long,
    val shares: List<BackupSplitShare>
)

data class BackupData(
    val transactions: List<BackupTransaction>,
    val customCategories: List<String>,
    val settings: Map<String, String>,
    val unparsedSms: List<BackupUnparsedSms>,
    /** Slice 7; empty for backups made before bill splitting existed. */
    val splits: List<BackupSplit> = emptyList(),
    /** Optional base64-encoded media files (receipts/avatar) for cross-device restore. */
    val attachments: Map<String, String> = emptyMap()
)

class BackupException(message: String) : Exception(message)

object BackupCrypto {

    private val MAGIC = "TRACEBK1".toByteArray(Charsets.US_ASCII)
    private const val VERSION: Byte = 1
    const val ITERATIONS = 210_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private const val GCM_TAG_BITS = 128

    fun encrypt(plaintext: ByteArray, password: CharArray): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            deriveKey(password, salt, ITERATIONS),
            GCMParameterSpec(GCM_TAG_BITS, iv)
        )
        val ciphertext = cipher.doFinal(plaintext)
        val out = ByteArrayOutputStream()
        out.write(MAGIC)
        out.write(VERSION.toInt())
        out.writeInt(ITERATIONS)
        out.write(salt.size)
        out.write(salt)
        out.write(iv.size)
        out.write(iv)
        out.write(ciphertext)
        return out.toByteArray()
    }

    /** Throws [BackupException] on wrong password or any corruption. */
    fun decrypt(fileBytes: ByteArray, password: CharArray): ByteArray {
        try {
            var pos = 0
            fun take(n: Int): ByteArray {
                if (n < 0 || pos + n > fileBytes.size) {
                    throw BackupException("Backup file is incomplete")
                }
                val slice = fileBytes.copyOfRange(pos, pos + n)
                pos += n
                return slice
            }
            if (!take(MAGIC.size).contentEquals(MAGIC)) {
                throw BackupException("Not a Trace backup file")
            }
            val version = take(1)[0]
            if (version != VERSION) {
                throw BackupException("Backup version $version is not supported")
            }
            val iterations = take(4).fold(0) { acc, b -> (acc shl 8) or (b.toInt() and 0xFF) }
            if (iterations <= 0 || iterations > 10_000_000) {
                throw BackupException("Backup file is corrupt")
            }
            val salt = take(take(1)[0].toInt() and 0xFF)
            val iv = take(take(1)[0].toInt() and 0xFF)
            if (salt.isEmpty() || iv.isEmpty()) {
                throw BackupException("Backup file is corrupt")
            }
            val ciphertext = take(fileBytes.size - pos)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                deriveKey(password, salt, iterations),
                GCMParameterSpec(GCM_TAG_BITS, iv)
            )
            return cipher.doFinal(ciphertext)
        } catch (e: BackupException) {
            throw e
        } catch (e: AEADBadTagException) {
            throw BackupException("Wrong password, or the backup file is damaged")
        } catch (e: Exception) {
            throw BackupException("Could not read this backup file")
        }
    }

    private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        val keyBytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec).encoded
        return SecretKeySpec(keyBytes, "AES")
    }

    private fun ByteArrayOutputStream.writeInt(value: Int) {
        write((value ushr 24) and 0xFF)
        write((value ushr 16) and 0xFF)
        write((value ushr 8) and 0xFF)
        write(value and 0xFF)
    }
}

/**
 * Backup payload as JSON, hand-rolled both ways: org.json is an
 * Android stub that breaks JVM unit tests, and a backup format must
 * not depend on a library's quirks. The parser is a small strict
 * recursive-descent JSON reader (objects, arrays, strings with
 * escapes, integers, booleans, null) — enough for our own format,
 * and it rejects anything else instead of guessing.
 */
object BackupCodec {

    fun toJson(data: BackupData): String {
        val sb = StringBuilder()
        sb.append("{\"format\":1,\"transactions\":[")
        data.transactions.forEachIndexed { i, tx ->
            if (i > 0) sb.append(',')
            sb.append('{')
            sb.field("id", tx.id).comma()
            sb.field("amountPaise", tx.amountPaise).comma()
            sb.field("merchant", tx.merchant).comma()
            sb.field("category", tx.category).comma()
            sb.field("direction", tx.direction).comma()
            sb.field("timestampMillis", tx.timestampMillis).comma()
            sb.field("note", tx.note).comma()
            sb.field("source", tx.source).comma()
            sb.fieldNullable("utr", tx.utr).comma()
            sb.fieldNullable("accountLast4", tx.accountLast4).comma()
            sb.fieldNullable("mode", tx.mode).comma()
            sb.fieldNullableLong("mergedIntoId", tx.mergedIntoId).comma()
            sb.field("mergedCount", tx.mergedCount.toLong()).comma()
            sb.append("\"manuallyEdited\":").append(tx.manuallyEdited).comma()
            sb.field("receiptUri", tx.receiptUri)
            sb.append('}')
        }
        sb.append("],\"customCategories\":[")
        data.customCategories.forEachIndexed { i, name ->
            if (i > 0) sb.append(',')
            sb.appendQuoted(name)
        }
        sb.append("],\"settings\":{")
        data.settings.entries.forEachIndexed { i, (k, v) ->
            if (i > 0) sb.append(',')
            sb.appendQuoted(k).append(':').appendQuoted(v)
        }
        sb.append("},\"unparsedSms\":[")
        data.unparsedSms.forEachIndexed { i, sms ->
            if (i > 0) sb.append(',')
            sb.append('{')
            sb.field("id", sms.id).comma()
            sb.field("sender", sms.sender).comma()
            sb.field("body", sms.body).comma()
            sb.field("timestampMillis", sms.timestampMillis).comma()
            sb.field("status", sms.status)
            sb.append('}')
        }
        sb.append("],\"splits\":[")
        data.splits.forEachIndexed { i, split ->
            if (i > 0) sb.append(',')
            sb.append('{')
            sb.field("id", split.id).comma()
            sb.field("title", split.title).comma()
            sb.field("totalPaise", split.totalPaise).comma()
            sb.field("yourSharePaise", split.yourSharePaise).comma()
            sb.field("createdAtMillis", split.createdAtMillis).comma()
            sb.append("\"shares\":[")
            split.shares.forEachIndexed { j, share ->
                if (j > 0) sb.append(',')
                sb.append('{')
                sb.field("id", share.id).comma()
                sb.field("splitId", share.splitId).comma()
                sb.field("personName", share.personName).comma()
                sb.field("amountPaise", share.amountPaise).comma()
                sb.append("\"settled\":").append(share.settled)
                sb.append('}')
            }
            sb.append("]}")
        }
        sb.append(']')
        if (data.attachments.isNotEmpty()) {
            sb.append(",\"attachments\":{")
            data.attachments.entries.forEachIndexed { i, (k, v) ->
                if (i > 0) sb.append(',')
                sb.appendQuoted(k).append(':').appendQuoted(v)
            }
            sb.append('}')
        }
        sb.append('}')
        return sb.toString()
    }

    /** Throws [BackupException] on anything that is not our format. */
    fun fromJson(json: String): BackupData {
        val root = JsonParser(json).parse() as? Map<*, *>
            ?: throw BackupException("Backup contents are not recognised")
        if ((root["format"] as? Long) != 1L) {
            throw BackupException("Backup contents are not recognised")
        }
        fun list(key: String): List<*> =
            root[key] as? List<*> ?: throw BackupException("Backup is missing $key")
        fun obj(value: Any?): Map<*, *> =
            value as? Map<*, *> ?: throw BackupException("Backup contents are corrupt")
        fun Map<*, *>.str(key: String): String =
            this[key] as? String ?: throw BackupException("Backup is missing $key")
        fun Map<*, *>.strOrNull(key: String): String? = this[key] as? String
        fun Map<*, *>.long(key: String): Long =
            this[key] as? Long ?: throw BackupException("Backup is missing $key")
        fun Map<*, *>.longOrNull(key: String): Long? = this[key] as? Long

        val transactions = list("transactions").map { item ->
            val o = obj(item)
            BackupTransaction(
                id = o.long("id"),
                amountPaise = o.long("amountPaise"),
                merchant = o.str("merchant"),
                category = o.str("category"),
                direction = o.str("direction"),
                timestampMillis = o.long("timestampMillis"),
                note = o.str("note"),
                source = o.str("source"),
                utr = o.strOrNull("utr"),
                accountLast4 = o.strOrNull("accountLast4"),
                mode = o.strOrNull("mode"),
                mergedIntoId = o.longOrNull("mergedIntoId"),
                mergedCount = o.long("mergedCount").toInt(),
                manuallyEdited = o["manuallyEdited"] as? Boolean
                    ?: throw BackupException("Backup is missing manuallyEdited"),
                receiptUri = o.strOrNull("receiptUri") ?: ""
            )
        }
        val categories = list("customCategories").map {
            it as? String ?: throw BackupException("Backup contents are corrupt")
        }
        val settingsObj = obj(root["settings"])
        val settings = settingsObj.entries.associate { (k, v) ->
            (k as? String ?: throw BackupException("Backup contents are corrupt")) to
                (v as? String ?: throw BackupException("Backup contents are corrupt"))
        }
        val unparsed = list("unparsedSms").map { item ->
            val o = obj(item)
            BackupUnparsedSms(
                id = o.long("id"),
                sender = o.str("sender"),
                body = o.str("body"),
                timestampMillis = o.long("timestampMillis"),
                status = o.str("status")
            )
        }
        // Splits are optional so pre-slice-7 backups still restore.
        val splits = (root["splits"] as? List<*>)?.map { item ->
            val o = obj(item)
            BackupSplit(
                id = o.long("id"),
                title = o.str("title"),
                totalPaise = o.long("totalPaise"),
                yourSharePaise = o.long("yourSharePaise"),
                createdAtMillis = o.long("createdAtMillis"),
                shares = (o["shares"] as? List<*> ?: emptyList<Any>()).map { sItem ->
                    val so = obj(sItem)
                    BackupSplitShare(
                        id = so.long("id"),
                        splitId = so.long("splitId"),
                        personName = so.str("personName"),
                        amountPaise = so.long("amountPaise"),
                        settled = so["settled"] as? Boolean
                            ?: throw BackupException("Backup is missing settled")
                    )
                }
            )
        } ?: emptyList()
        val attachmentsObj = root["attachments"] as? Map<*, *>
        val attachments = attachmentsObj?.entries?.associate { (k, v) ->
            (k as? String ?: throw BackupException("Backup contents are corrupt")) to
                (v as? String ?: throw BackupException("Backup contents are corrupt"))
        } ?: emptyMap()
        return BackupData(transactions, categories, settings, unparsed, splits, attachments)
    }

    private fun StringBuilder.comma(): StringBuilder = append(',')
    private fun StringBuilder.field(name: String, value: Long): StringBuilder =
        appendQuoted(name).append(':').append(value)
    private fun StringBuilder.field(name: String, value: String): StringBuilder =
        appendQuoted(name).append(':').appendQuoted(value)
    private fun StringBuilder.fieldNullable(name: String, value: String?): StringBuilder =
        if (value == null) appendQuoted(name).append(":null") else field(name, value)
    private fun StringBuilder.fieldNullableLong(name: String, value: Long?): StringBuilder =
        if (value == null) appendQuoted(name).append(":null") else field(name, value)

    private fun StringBuilder.appendQuoted(value: String): StringBuilder {
        append('"')
        for (c in value) {
            when (c) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                else -> if (c.code < 0x20) {
                    append("\\u").append(c.code.toString(16).padStart(4, '0'))
                } else {
                    append(c)
                }
            }
        }
        append('"')
        return this
    }
}

private class JsonParser(private val text: String) {
    private var pos = 0

    fun parse(): Any? {
        val value = readValue()
        skipWhitespace()
        if (pos != text.length) fail()
        return value
    }

    private fun fail(): Nothing = throw BackupException("Backup contents are corrupt")

    private fun skipWhitespace() {
        while (pos < text.length && text[pos] in " \t\n\r") pos++
    }

    private fun readValue(): Any? {
        skipWhitespace()
        if (pos >= text.length) fail()
        return when (text[pos]) {
            '{' -> readObject()
            '[' -> readArray()
            '"' -> readString()
            't' -> readLiteral("true", true)
            'f' -> readLiteral("false", false)
            'n' -> readLiteral("null", null)
            else -> readNumber()
        }
    }

    private fun readObject(): Map<String, Any?> {
        pos++ // {
        val map = LinkedHashMap<String, Any?>()
        skipWhitespace()
        if (pos < text.length && text[pos] == '}') {
            pos++
            return map
        }
        while (true) {
            skipWhitespace()
            if (pos >= text.length || text[pos] != '"') fail()
            val key = readString()
            skipWhitespace()
            if (pos >= text.length || text[pos] != ':') fail()
            pos++
            map[key] = readValue()
            skipWhitespace()
            if (pos >= text.length) fail()
            when (text[pos]) {
                ',' -> pos++
                '}' -> {
                    pos++
                    return map
                }
                else -> fail()
            }
        }
    }

    private fun readArray(): List<Any?> {
        pos++ // [
        val list = mutableListOf<Any?>()
        skipWhitespace()
        if (pos < text.length && text[pos] == ']') {
            pos++
            return list
        }
        while (true) {
            list.add(readValue())
            skipWhitespace()
            if (pos >= text.length) fail()
            when (text[pos]) {
                ',' -> pos++
                ']' -> {
                    pos++
                    return list
                }
                else -> fail()
            }
        }
    }

    private fun readString(): String {
        pos++ // opening quote
        val sb = StringBuilder()
        while (true) {
            if (pos >= text.length) fail()
            val c = text[pos++]
            when (c) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (pos >= text.length) fail()
                    when (val esc = text[pos++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'u' -> {
                            if (pos + 4 > text.length) fail()
                            val hex = text.substring(pos, pos + 4)
                            pos += 4
                            sb.append(hex.toIntOrNull(16)?.toChar() ?: fail())
                        }
                        else -> fail()
                    }
                }
                else -> sb.append(c)
            }
        }
    }

    private fun readLiteral(word: String, value: Any?): Any? {
        if (!text.startsWith(word, pos)) fail()
        pos += word.length
        return value
    }

    private fun readNumber(): Long {
        val start = pos
        if (pos < text.length && text[pos] == '-') pos++
        while (pos < text.length && text[pos].isDigit()) pos++
        if (start == pos || (text[start] == '-' && pos == start + 1)) fail()
        // Our format stores integers only; reject fractions/exponents.
        if (pos < text.length && text[pos] in ".eE") fail()
        return text.substring(start, pos).toLongOrNull() ?: fail()
    }
}
