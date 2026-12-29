package com.jason.trace.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {

    private val sample = BackupData(
        transactions = listOf(
            BackupTransaction(
                id = 1, amountPaise = 25000, merchant = "Swiggy \"special\"",
                category = "Food", direction = "DEBIT",
                timestampMillis = 1767000000000, note = "line1\nline2 ₹ café",
                source = "SMS", utr = "123456789012", accountLast4 = "4321",
                mode = "UPI", mergedIntoId = null, mergedCount = 2,
                manuallyEdited = true
            ),
            BackupTransaction(
                id = 2, amountPaise = 10000, merchant = "Duplicate alert",
                category = "Food", direction = "DEBIT",
                timestampMillis = 1767000060000, note = "", source = "SMS",
                utr = null, accountLast4 = null, mode = null,
                mergedIntoId = 1, mergedCount = 0, manuallyEdited = false
            )
        ),
        customCategories = listOf("Hostel", "Mess \\ fees"),
        settings = mapOf(
            "monthly_budget_paise" to "1000000",
            "auto_tracking_enabled" to "true"
        ),
        unparsedSms = listOf(
            BackupUnparsedSms(7, "VM-HDFCBK", "Rs.500 debited\tunknown format", 1767000100000, "PENDING")
        )
    )

    @Test
    fun `json round trip preserves everything including escapes`() {
        assertEquals(sample, BackupCodec.fromJson(BackupCodec.toJson(sample)))
    }

    @Test
    fun `empty backup round trips`() {
        val empty = BackupData(emptyList(), emptyList(), emptyMap(), emptyList())
        assertEquals(empty, BackupCodec.fromJson(BackupCodec.toJson(empty)))
    }

    @Test
    fun `encrypted round trip with correct password`() {
        val plain = BackupCodec.toJson(sample).toByteArray(Charsets.UTF_8)
        val file = BackupCrypto.encrypt(plain, "correct horse".toCharArray())
        val back = BackupCrypto.decrypt(file, "correct horse".toCharArray())
        assertEquals(sample, BackupCodec.fromJson(String(back, Charsets.UTF_8)))
    }

    @Test
    fun `ciphertext does not contain the plaintext`() {
        val plain = BackupCodec.toJson(sample).toByteArray(Charsets.UTF_8)
        val file = BackupCrypto.encrypt(plain, "hunter2hunter2".toCharArray())
        assertTrue(!String(file, Charsets.ISO_8859_1).contains("Swiggy"))
    }

    @Test
    fun `wrong password fails cleanly`() {
        val file = BackupCrypto.encrypt("hello".toByteArray(), "right-password".toCharArray())
        assertThrows(BackupException::class.java) {
            BackupCrypto.decrypt(file, "wrong-password".toCharArray())
        }
    }

    @Test
    fun `tampered ciphertext fails cleanly`() {
        val file = BackupCrypto.encrypt("hello".toByteArray(), "password123".toCharArray())
        file[file.size - 1] = (file[file.size - 1].toInt() xor 1).toByte()
        assertThrows(BackupException::class.java) {
            BackupCrypto.decrypt(file, "password123".toCharArray())
        }
    }

    @Test
    fun `truncated and foreign files fail cleanly`() {
        val file = BackupCrypto.encrypt("hello".toByteArray(), "password123".toCharArray())
        assertThrows(BackupException::class.java) {
            BackupCrypto.decrypt(file.copyOf(10), "password123".toCharArray())
        }
        assertThrows(BackupException::class.java) {
            BackupCrypto.decrypt("not a backup at all".toByteArray(), "password123".toCharArray())
        }
        assertThrows(BackupException::class.java) {
            BackupCrypto.decrypt(ByteArray(0), "password123".toCharArray())
        }
    }

    @Test
    fun `corrupt json fails cleanly`() {
        assertThrows(BackupException::class.java) { BackupCodec.fromJson("{}") }
        assertThrows(BackupException::class.java) { BackupCodec.fromJson("{\"format\":2}") }
        assertThrows(BackupException::class.java) { BackupCodec.fromJson("not json") }
    }
}
