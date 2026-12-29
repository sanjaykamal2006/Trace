package com.jason.trace.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import net.sqlcipher.database.SQLiteDatabase
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Slice 6: encrypted database (SQLCipher).
 *
 * The database file is encrypted with a random 256-bit passphrase.
 * That passphrase is itself encrypted ("wrapped") with a key that
 * never leaves the Android Keystore, so copying trace.db off the
 * phone gives an attacker nothing readable.
 *
 * The Keystore key deliberately does NOT require fingerprint auth:
 * the SMS receiver must write transactions in the background while
 * the phone is locked. App lock (slice 5) guards the UI; this guards
 * the file. Neither one phones home — Trace still has no internet
 * permission.
 *
 * Existing plain databases (slices 1-5) are migrated in place with
 * sqlcipher_export, verified, and only then swapped in. The plain
 * file is deleted after a verified swap; if anything fails before
 * the swap, the original plain database is left untouched.
 */
object DbEncryption {

    private const val PREFS = "trace_db_key"
    private const val KEY_WRAPPED = "wrapped_passphrase"
    private const val KEY_IV = "wrapped_iv"
    private const val KEYSTORE_ALIAS = "trace_db_key_wrap"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"

    /** Returns the database passphrase, creating + wrapping it once. */
    fun passphrase(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val wrapped = prefs.getString(KEY_WRAPPED, null)
        val iv = prefs.getString(KEY_IV, null)
        if (wrapped != null && iv != null) {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE, wrapKey(),
                GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP))
            )
            val plain = cipher.doFinal(Base64.decode(wrapped, Base64.NO_WRAP))
            return String(plain, Charsets.UTF_8)
        }
        val random = ByteArray(32)
        SecureRandom().nextBytes(random)
        val passphrase = Base64.encodeToString(random, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, wrapKey())
        val encrypted = cipher.doFinal(passphrase.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString(KEY_WRAPPED, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .putString(KEY_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .apply()
        return passphrase
    }

    private fun wrapKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(KEYSTORE_ALIAS, null) as? KeyStore.SecretKeyEntry)
            ?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    /**
     * If [dbName] exists as a plain SQLite file, encrypt it in place.
     * No-op for fresh installs and already-encrypted databases.
     */
    fun ensureEncrypted(context: Context, dbName: String, passphrase: String) {
        val dbFile = context.getDatabasePath(dbName)
        val plainBackup = File(dbFile.parentFile, "$dbName.plain-backup")
        val tmp = File(dbFile.parentFile, "$dbName.encrypted-tmp")

        // Crash recovery: a previous swap died after moving the plain
        // file aside. Put it back and migrate again.
        if (!dbFile.exists() && plainBackup.exists()) {
            plainBackup.renameTo(dbFile)
        }
        if (!dbFile.exists()) return

        SQLiteDatabase.loadLibs(context)

        if (opensWith(dbFile, passphrase)) {
            // Already encrypted: any leftover plain backup is stale.
            plainBackup.delete()
            tmp.delete()
            return
        }
        if (!isPlainSqlite(dbFile)) {
            // Neither our encrypted DB nor a plain one: do not touch it.
            return
        }

        // Migrate plain -> encrypted into a temp file first.
        tmp.delete()
        val plain = SQLiteDatabase.openDatabase(
            dbFile.absolutePath, "", null, SQLiteDatabase.OPEN_READWRITE
        )
        try {
            plain.rawExecSQL(
                "ATTACH DATABASE '${tmp.absolutePath}' AS encrypted " +
                    "KEY '$passphrase'"
            )
            plain.rawExecSQL("SELECT sqlcipher_export('encrypted')")
            plain.rawExecSQL("DETACH DATABASE encrypted")
        } finally {
            plain.close()
        }

        check(opensWith(tmp, passphrase)) {
            "Encrypted database migration failed verification; " +
                "original database left untouched"
        }

        // Verified: swap files, then remove the plain copy.
        plainBackup.delete()
        check(dbFile.renameTo(plainBackup)) { "Could not move plain database aside" }
        // Stale journal/WAL files belong to the plain database.
        File(dbFile.absolutePath + "-wal").delete()
        File(dbFile.absolutePath + "-shm").delete()
        File(dbFile.absolutePath + "-journal").delete()
        if (!tmp.renameTo(dbFile)) {
            plainBackup.renameTo(dbFile)
            error("Could not install encrypted database; plain database restored")
        }
        plainBackup.delete()
    }

    private fun opensWith(file: File, passphrase: String): Boolean = try {
        val db = SQLiteDatabase.openDatabase(
            file.absolutePath, passphrase, null, SQLiteDatabase.OPEN_READONLY
        )
        try {
            db.rawQuery("SELECT count(*) FROM sqlite_master", null).use {
                it.moveToFirst()
            }
            true
        } finally {
            db.close()
        }
    } catch (e: Exception) {
        false
    }

    private fun isPlainSqlite(file: File): Boolean = try {
        val header = ByteArray(16)
        file.inputStream().use { it.read(header) }
        String(header, Charsets.US_ASCII).startsWith("SQLite format 3")
    } catch (e: Exception) {
        false
    }
}
