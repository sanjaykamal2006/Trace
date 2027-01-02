package com.jason.trace.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.jason.trace.core.BackupData
import com.jason.trace.core.BackupSplit
import com.jason.trace.core.BackupSplitShare
import com.jason.trace.core.BackupTransaction
import com.jason.trace.core.BackupUnparsedSms
import com.jason.trace.core.BankDetector
import com.jason.trace.core.Categories
import com.jason.trace.core.Dedupe
import com.jason.trace.core.DedupeCandidate
import com.jason.trace.core.DedupeDecision
import com.jason.trace.core.Direction
import com.jason.trace.core.MerchantMemory
import com.jason.trace.core.MerchantRule
import com.jason.trace.core.MerchantRuleCodec
import com.jason.trace.core.NotificationParser
import com.jason.trace.core.ParsedSms
import com.jason.trace.core.SmsIngest
import com.jason.trace.core.SmsOutcome
import com.jason.trace.core.SmsParser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Local database (Room). Slice 1 is a plain Room database.
 * Spec §2 wants SQLCipher encryption + Keystore key + app lock;
 * that is a later slice — do not claim slice 2 data is encrypted.
 * It is, however, already fully offline: no INTERNET permission.
 *
 * Version 2 (slice 2) adds the review queue table (unparsed_sms)
 * for SMS from known senders that fit no parser template.
 */

@Entity(tableName = "transactions")
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Amount in paise (₹1 = 100). Always positive; direction says which way. */
    val amountPaise: Long,
    val merchant: String,
    val category: String,
    /** Direction.name: DEBIT / CREDIT / REFUND / SELF_TRANSFER */
    val direction: String,
    val timestampMillis: Long,
    val note: String = "",
    /** MANUAL in slice 1; SMS / NOTIFICATION arrive in slice 2+. */
    val source: String = "MANUAL",
    val utr: String? = null,
    val accountLast4: String? = null,
    val mode: String? = null,
    /** If this row was merged into another, that row's id (slice 2 dedupe). */
    val mergedIntoId: Long? = null,
    /** How many duplicate alerts were merged into this row. */
    val mergedCount: Int = 0,
    /** True if the user edited the amount by hand (spec: mark it). */
    val manuallyEdited: Boolean = false,
    /** Original alert that created this row (rc12): sender + full
     *  SMS/notification text, so the user can verify any entry
     *  against its source. Empty for manual/CSV rows. */
    val sourceSender: String = "",
    val sourceBody: String = "",
    val receiptUri: String = ""
)

@Entity(tableName = "custom_categories")
data class CustomCategoryEntity(
    @PrimaryKey val name: String
)

/**
 * An SMS from a known bank/payment sender that looked like a real
 * transaction but fit no parser template (spec §3). Stored, never
 * silently dropped, and shown in the review queue where the user
 * can add it manually or ignore it.
 * status: PENDING / ADDED / IGNORED.
 */
@Entity(tableName = "unparsed_sms")
data class UnparsedSmsEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sender: String,
    val body: String,
    val timestampMillis: Long,
    val status: String = "PENDING"
)

/** Slice 7: a bill you paid and split with other people. */
@Entity(tableName = "splits")
data class SplitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val totalPaise: Long,
    val yourSharePaise: Long,
    val createdAtMillis: Long
)

/** One person's share of a split; settled when they pay you back. */
@Entity(tableName = "split_shares")
data class SplitShareEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val splitId: Long,
    val personName: String,
    val amountPaise: Long,
    val settled: Boolean = false
)

@Entity(tableName = "settings")
data class SettingEntity(
    @PrimaryKey val key: String,
    val value: String
)

@Dao
interface TraceDao {

    @Query(
        "SELECT * FROM transactions WHERE mergedIntoId IS NULL " +
            "ORDER BY timestampMillis DESC, id DESC"
    )
    fun observeTransactions(): Flow<List<TransactionEntity>>

    @Insert
    suspend fun insertTransaction(transaction: TransactionEntity): Long

    @Update
    suspend fun updateTransaction(transaction: TransactionEntity)

    @Delete
    suspend fun deleteTransaction(transaction: TransactionEntity)

    @Query("DELETE FROM transactions")
    suspend fun deleteAllTransactions()

    // --- Slice 2: dedupe lookups (insert-time merging) ---

    @Query(
        "SELECT * FROM transactions WHERE utr = :utr " +
            "AND mergedIntoId IS NULL LIMIT 1"
    )
    suspend fun getTransactionByUtr(utr: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getTransactionById(id: Long): TransactionEntity?

    @Query(
        "SELECT * FROM transactions WHERE mergedIntoId IS NULL " +
            "AND timestampMillis >= :sinceMillis ORDER BY timestampMillis DESC"
    )
    suspend fun getVisibleTransactionsSince(sinceMillis: Long): List<TransactionEntity>

    @Query(
        "SELECT * FROM transactions WHERE timestampMillis = :timestampMillis " +
            "AND mergedIntoId IS NULL"
    )
    suspend fun getVisibleTransactionsAt(timestampMillis: Long): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE mergedIntoId = :id")
    suspend fun getMergedInto(id: Long): List<TransactionEntity>

    @Query("DELETE FROM transactions WHERE mergedIntoId = :parentId")
    suspend fun deleteMergedChildren(parentId: Long)

    @Query(
        "DELETE FROM transactions WHERE mergedIntoId IS NOT NULL " +
            "AND mergedIntoId NOT IN (SELECT id FROM transactions)"
    )
    suspend fun deleteOrphanedMergedRows()

    // --- Slice 2: review queue ---

    @Query(
        "SELECT * FROM unparsed_sms WHERE status = 'PENDING' " +
            "ORDER BY timestampMillis DESC"
    )
    fun observePendingUnparsed(): Flow<List<UnparsedSmsEntity>>

    @Insert
    suspend fun insertUnparsedSms(unparsed: UnparsedSmsEntity): Long

    @Query(
        "SELECT * FROM unparsed_sms WHERE sender = :sender AND body = :body " +
            "AND timestampMillis = :timestampMillis LIMIT 1"
    )
    suspend fun findUnparsedSms(
        sender: String, body: String, timestampMillis: Long
    ): UnparsedSmsEntity?

    @Query("UPDATE unparsed_sms SET status = :status WHERE id = :id")
    suspend fun updateUnparsedStatus(id: Long, status: String)

    @Query("UPDATE unparsed_sms SET status = 'IGNORED' WHERE status = 'PENDING' AND timestampMillis < :cutoffMs")
    suspend fun ignorePendingUnparsedBefore(cutoffMs: Long)

    @Query("UPDATE unparsed_sms SET status = 'IGNORED' WHERE status = 'PENDING'")
    suspend fun ignoreAllPendingUnparsed()

    @Query("DELETE FROM unparsed_sms")
    suspend fun deleteAllUnparsed()

    @Query("SELECT * FROM custom_categories ORDER BY name ASC")
    fun observeCustomCategories(): Flow<List<CustomCategoryEntity>>

    @Insert
    suspend fun insertCustomCategory(category: CustomCategoryEntity)

    @Query("DELETE FROM custom_categories WHERE name = :name")
    suspend fun deleteCustomCategory(name: String)

    @Query("UPDATE transactions SET category = :newName WHERE category = :oldName")
    suspend fun reassignTransactionCategory(oldName: String, newName: String)

    @Query("SELECT value FROM settings WHERE key = :key")
    fun observeSetting(key: String): Flow<String?>

    @Insert
    suspend fun insertSetting(setting: SettingEntity)

    @Update
    suspend fun updateSetting(setting: SettingEntity)

    @Query("SELECT value FROM settings WHERE key = :key")
    suspend fun getSetting(key: String): String?

    // --- Slice 4: encrypted backup / restore ---

    @Query("SELECT * FROM transactions ORDER BY id ASC")
    suspend fun getAllTransactions(): List<TransactionEntity>

    @Query("SELECT * FROM custom_categories ORDER BY name ASC")
    suspend fun getAllCustomCategories(): List<CustomCategoryEntity>

    @Query("SELECT * FROM settings")
    suspend fun getAllSettings(): List<SettingEntity>

    @Query("SELECT * FROM unparsed_sms ORDER BY id ASC")
    suspend fun getAllUnparsed(): List<UnparsedSmsEntity>

    @Query("DELETE FROM custom_categories")
    suspend fun deleteAllCustomCategories()

    @Query("DELETE FROM settings")
    suspend fun deleteAllSettings()

    @Insert
    suspend fun insertTransactions(transactions: List<TransactionEntity>)

    @Insert
    suspend fun insertCustomCategories(categories: List<CustomCategoryEntity>)

    @Insert
    suspend fun insertSettings(settings: List<SettingEntity>)

    @Insert
    suspend fun insertUnparsedList(items: List<UnparsedSmsEntity>)

    // --- Slice 7: bill splitting ---

    @Query("SELECT * FROM splits ORDER BY createdAtMillis DESC, id DESC")
    fun observeSplits(): Flow<List<SplitEntity>>

    @Query("SELECT * FROM split_shares ORDER BY id ASC")
    fun observeSplitShares(): Flow<List<SplitShareEntity>>

    @Insert
    suspend fun insertSplit(split: SplitEntity): Long

    @Insert
    suspend fun insertSplitShares(shares: List<SplitShareEntity>)

    @Query("UPDATE split_shares SET settled = :settled WHERE id = :id")
    suspend fun setShareSettled(id: Long, settled: Boolean)

    @Query("DELETE FROM split_shares WHERE splitId = :splitId")
    suspend fun deleteSharesOfSplit(splitId: Long)

    @Query("DELETE FROM splits WHERE id = :id")
    suspend fun deleteSplit(id: Long)

    @Query("SELECT * FROM splits ORDER BY id ASC")
    suspend fun getAllSplits(): List<SplitEntity>

    @Query("SELECT * FROM split_shares ORDER BY id ASC")
    suspend fun getAllSplitShares(): List<SplitShareEntity>

    @Query("DELETE FROM split_shares")
    suspend fun deleteAllSplitShares()

    @Query("DELETE FROM splits")
    suspend fun deleteAllSplits()

    @Insert
    suspend fun insertSplits(splits: List<SplitEntity>)

    /** Restore: wipe and replace everything in one transaction. */
    @Transaction
    suspend fun replaceAllData(
        transactions: List<TransactionEntity>,
        categories: List<CustomCategoryEntity>,
        settings: List<SettingEntity>,
        unparsed: List<UnparsedSmsEntity>,
        splits: List<SplitEntity> = emptyList(),
        splitShares: List<SplitShareEntity> = emptyList()
    ) {
        deleteAllTransactions()
        deleteAllCustomCategories()
        deleteAllSettings()
        deleteAllUnparsed()
        deleteAllSplitShares()
        deleteAllSplits()
        insertTransactions(transactions)
        insertCustomCategories(categories)
        insertSettings(settings)
        insertUnparsedList(unparsed)
        insertSplits(splits)
        insertSplitShares(splitShares)
    }
}

@Database(
    entities = [
        TransactionEntity::class,
        CustomCategoryEntity::class,
        SettingEntity::class,
        UnparsedSmsEntity::class,
        SplitEntity::class,
        SplitShareEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class TraceDatabase : RoomDatabase() {
    abstract fun dao(): TraceDao

    companion object {
        const val KEY_MONTHLY_BUDGET_PAISE = "monthly_budget_paise"
        const val KEY_ONBOARDING_DONE = "onboarding_done"
        const val KEY_AUTO_TRACKING = "auto_tracking_enabled"
        const val KEY_HISTORY_IMPORTED = "history_imported"
        const val KEY_APP_LOCK = "app_lock_enabled"
        const val KEY_BUDGET_ALERTS = "budget_alerts_enabled"
        const val KEY_LAST_BACKUP_AT = "last_backup_at"
        const val KEY_BUDGET_ALERT_SENT = "budget_alert_sent"
        const val KEY_THEME_MODE = "theme_mode" // system | light | dark
        const val KEY_DYNAMIC_COLOR = "dynamic_color_enabled"
        const val KEY_COLOR_PALETTE = "color_palette" // lime | ocean | iris | terracotta | teal | amber | rose | slate | custom
        const val KEY_CUSTOM_ACCENT_HEX = "custom_accent_hex"
        const val KEY_SURFACE_STYLE = "surface_style" // tonal | oled
        const val KEY_HOME_HEADER_STYLE = "home_header_style" // gauge | compact | balance
        const val KEY_LIST_DENSITY = "list_density" // cozy | dense
        const val KEY_SHAPE_STYLE = "shape_style" // pixel | crisp
        const val KEY_NAV_BAR_STYLE = "nav_bar_style" // compact | roomy | labeled
        const val KEY_NAV_AUTO_HIDE = "nav_auto_hide" // true | false
        const val KEY_SWIPE_TABS_ENABLED = "swipe_tabs_enabled" // true | false
        const val KEY_HAPTICS_ENABLED = "haptics_enabled" // true | false
        const val KEY_DISPLAY_SCALE_MODE = "display_scale_mode" // tiny | small | compact
        const val KEY_ROW_BADGE_STYLE = "row_badge_style" // icons | initials
        const val KEY_MATCH_APP_ICON = "match_app_icon" // true | false
        const val KEY_MANUAL_APP_ICON = "manual_app_icon" // lime..slate
        const val KEY_WIDGET_THEME = "widget_theme" // match | oled | light | accent
        const val KEY_WIDGET_PRIVACY_HIDE = "widget_privacy_hide" // true | false
        const val KEY_PROFILE_NAME = "profile_name"
        const val KEY_PROFILE_BIO = "profile_bio"
        const val KEY_PROFILE_PHOTO = "profile_photo_uri"
        const val KEY_EMAIL_NOTIFICATIONS = "email_notifications_enabled"
        const val KEY_IMAP_ACCOUNTS = "imap_accounts_config"
        const val KEY_AUTO_BACKUP_ENABLED = "auto_backup_enabled"
        const val KEY_LAST_AUTO_BACKUP_AT = "last_auto_backup_at"
        const val KEY_LAST_EMAIL_SYNC_AT = "last_email_sync_at"
        const val KEY_MERCHANT_RULES = "merchant_rules"
        const val KEY_DISMISSED_RECURRING = "dismissed_recurring"
        const val KEY_EXCLUDE_ATM_SPEND = "exclude_atm_spend"
        const val KEY_USER_UPI_ID = "user_upi_id"
        const val KEY_BACKUP_FOLDER_URI = "backup_folder_uri"
        const val KEY_BACKUP_CADENCE = "backup_cadence"
        const val KEY_LAST_FOLDER_BACKUP_AT = "last_folder_backup_at"
        const val KEY_IGNORED_UNNAMED_BEFORE_MS = "ignored_unnamed_before_ms"
        const val KEY_IGNORED_UNNAMED_IDS = "ignored_unnamed_ids"
        const val KEY_HOME_HERO_SHOW_SPENT = "home_hero_show_spent"

        /** Slice 1 -> 2: only adds the unparsed_sms review-queue table. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `unparsed_sms` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`sender` TEXT NOT NULL, " +
                        "`body` TEXT NOT NULL, " +
                        "`timestampMillis` INTEGER NOT NULL, " +
                        "`status` TEXT NOT NULL)"
                )
            }
        }

        /** Slice 6 -> 7: adds bill-splitting tables. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `splits` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`totalPaise` INTEGER NOT NULL, " +
                        "`yourSharePaise` INTEGER NOT NULL, " +
                        "`createdAtMillis` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `split_shares` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`splitId` INTEGER NOT NULL, " +
                        "`personName` TEXT NOT NULL, " +
                        "`amountPaise` INTEGER NOT NULL, " +
                        "`settled` INTEGER NOT NULL)"
                )
            }
        }

        /** rc12: original-alert columns on transactions. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE transactions ADD COLUMN " +
                        "sourceSender TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE transactions ADD COLUMN " +
                        "sourceBody TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        /** rc51: receipt photo URI attachment per transaction. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE transactions ADD COLUMN " +
                        "receiptUri TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        fun create(context: Context): TraceDatabase {
            // Slice 6: SQLCipher-encrypted database. Migrates an
            // existing plain database in place on first open.
            val passphrase = DbEncryption.passphrase(context)
            DbEncryption.ensureEncrypted(context, "trace.db", passphrase)
            return Room.databaseBuilder(context, TraceDatabase::class.java, "trace.db")
                .openHelperFactory(
                    net.sqlcipher.database.SupportFactory(passphrase.toByteArray(Charsets.UTF_8))
                )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                .build()
        }
    }
}

/** Thin repository so the UI never talks to Room directly. */
class TraceRepository(
    private val dao: TraceDao,
    private val appContext: Context? = null
) {

    val transactions: Flow<List<TransactionEntity>> = dao.observeTransactions()
    val customCategories: Flow<List<CustomCategoryEntity>> = dao.observeCustomCategories()
    val monthlyBudgetPaise: Flow<String?> =
        dao.observeSetting(TraceDatabase.KEY_MONTHLY_BUDGET_PAISE)
    val splits: Flow<List<SplitEntity>> = dao.observeSplits()
    val splitShares: Flow<List<SplitShareEntity>> = dao.observeSplitShares()

    suspend fun addTransaction(transaction: TransactionEntity): Long {
        val id = dao.insertTransaction(transaction)
        checkBudgetAlert()
        notifyWidget()
        return id
    }

    /** Remember the user's category for a merchant (slice 9). */
    suspend fun rememberMerchantCategory(
        merchant: String,
        category: String,
        applyToExisting: Boolean = false
    ) {
        if (MerchantMemory.isSentinel(merchant)) return
        putSetting(MerchantMemory.keyFor(merchant), category)
        if (!applyToExisting) return
        // Apply the correction to existing rows from the same
        // merchant only when explicitly requested.
        dao.getVisibleTransactionsSince(0)
            .filter {
                it.merchant.equals(merchant, ignoreCase = true) &&
                    it.category != category
            }
            .forEach { dao.updateTransaction(it.copy(category = category)) }
        notifyWidget()
    }

    suspend fun categoriseWithMemory(merchant: String?): String {
        if (!MerchantMemory.isSentinel(merchant)) {
            dao.getSetting(MerchantMemory.keyFor(merchant!!))?.let { return it }
        }
        return Categories.categorise(merchant)
    }

    suspend fun updateTransaction(transaction: TransactionEntity) {
        dao.updateTransaction(transaction)
        checkBudgetAlert()
        notifyWidget()
    }

    suspend fun deleteTransaction(transaction: TransactionEntity) {
        dao.deleteTransaction(transaction)
        notifyWidget()
    }

    suspend fun deleteMergedChildren(parentId: Long, deletedReceiptUri: String = "") {
        dao.deleteMergedChildren(parentId)
        deleteLocalReceiptIfUnused(deletedReceiptUri)
    }

    private suspend fun deleteLocalReceiptIfUnused(uriStr: String) {
        val ctx = appContext ?: return
        if (uriStr.isBlank()) return
        val inUse = dao.getAllTransactions().any { it.receiptUri == uriStr }
        if (inUse) return
        runCatching {
            val uri = android.net.Uri.parse(uriStr)
            if (uri.scheme == "file" && uri.path != null) {
                val file = java.io.File(uri.path!!)
                val receiptsDir = java.io.File(ctx.filesDir, "receipts")
                if (file.exists() && file.canonicalPath.startsWith(receiptsDir.canonicalPath)) {
                    file.delete()
                }
            }
        }
    }

    suspend fun clearAllTransactions() {
        dao.deleteAllTransactions()
        appContext?.let { ctx ->
            runCatching {
                java.io.File(ctx.filesDir, "receipts").deleteRecursively()
            }
        }
        notifyWidget()
    }

    suspend fun addCustomCategory(name: String) =
        dao.insertCustomCategory(CustomCategoryEntity(name.trim()))

    suspend fun renameCustomCategory(oldName: String, newName: String) {
        val cleanNew = newName.trim()
        if (cleanNew.isEmpty() || cleanNew == oldName) return
        dao.deleteCustomCategory(oldName)
        dao.insertCustomCategory(CustomCategoryEntity(cleanNew))
        dao.reassignTransactionCategory(oldName, cleanNew)
        dao.getSetting("category_budget:$oldName")?.takeIf { it.isNotBlank() }?.let { bud ->
            putSetting("category_budget:$cleanNew", bud)
            putSetting("category_budget:$oldName", "")
        }
        notifyWidget()
    }

    suspend fun deleteCustomCategory(name: String) {
        dao.deleteCustomCategory(name)
        dao.reassignTransactionCategory(name, Categories.UNCATEGORISED)
        putSetting("category_budget:$name", "")
        notifyWidget()
    }

    suspend fun setMonthlyBudgetPaise(paise: Long) {
        val setting = SettingEntity(TraceDatabase.KEY_MONTHLY_BUDGET_PAISE, paise.toString())
        if (dao.getSetting(setting.key) == null) dao.insertSetting(setting)
        else dao.updateSetting(setting)
        notifyWidget()
    }

    suspend fun getMonthlyBudgetPaiseOnce(): Long? =
        dao.getSetting(TraceDatabase.KEY_MONTHLY_BUDGET_PAISE)?.toLongOrNull()

    private fun notifyWidget() {
        appContext?.let { com.jason.trace.widget.TraceWidgetProvider.refreshAll(it) }
    }

    // --- Slice 2: settings (onboarding / auto-tracking) ---

    fun observeSetting(key: String): Flow<String?> = dao.observeSetting(key)

    suspend fun setThemeMode(mode: String) {
        putSetting(TraceDatabase.KEY_THEME_MODE, mode)
        notifyWidget()
    }

    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        putSetting(TraceDatabase.KEY_DYNAMIC_COLOR, enabled.toString())
        notifyWidget()
    }

    suspend fun setColorPalette(paletteId: String) {
        putSetting(TraceDatabase.KEY_COLOR_PALETTE, paletteId)
        notifyWidget()
    }

    suspend fun setCustomAccentHex(hex: String) {
        putSetting(TraceDatabase.KEY_CUSTOM_ACCENT_HEX, hex)
        notifyWidget()
    }

    suspend fun setSurfaceStyle(styleId: String) {
        putSetting(TraceDatabase.KEY_SURFACE_STYLE, styleId)
        notifyWidget()
    }

    suspend fun setHomeHeaderStyle(styleId: String) =
        putSetting(TraceDatabase.KEY_HOME_HEADER_STYLE, styleId)

    suspend fun setHomeHeroShowSpent(showSpent: Boolean) =
        putSetting(TraceDatabase.KEY_HOME_HERO_SHOW_SPENT, showSpent.toString())

    suspend fun setListDensity(densityId: String) =
        putSetting(TraceDatabase.KEY_LIST_DENSITY, densityId)

    suspend fun setShapeStyle(shapeId: String) =
        putSetting(TraceDatabase.KEY_SHAPE_STYLE, shapeId)

    suspend fun setNavBarStyle(styleId: String) =
        putSetting(TraceDatabase.KEY_NAV_BAR_STYLE, styleId)

    suspend fun setNavAutoHide(autoHide: Boolean) =
        putSetting(TraceDatabase.KEY_NAV_AUTO_HIDE, autoHide.toString())

    suspend fun setSwipeTabsEnabled(enabled: Boolean) =
        putSetting(TraceDatabase.KEY_SWIPE_TABS_ENABLED, enabled.toString())

    suspend fun setHapticsEnabled(enabled: Boolean) =
        putSetting(TraceDatabase.KEY_HAPTICS_ENABLED, enabled.toString())

    suspend fun setDisplayScaleMode(modeId: String) =
        putSetting(TraceDatabase.KEY_DISPLAY_SCALE_MODE, modeId)

    suspend fun setRowBadgeStyle(styleId: String) =
        putSetting(TraceDatabase.KEY_ROW_BADGE_STYLE, styleId)

    suspend fun setMatchAppIcon(enabled: Boolean) =
        putSetting(TraceDatabase.KEY_MATCH_APP_ICON, enabled.toString())

    suspend fun setManualAppIcon(iconKey: String) =
        putSetting(TraceDatabase.KEY_MANUAL_APP_ICON, iconKey)

    suspend fun setWidgetTheme(themeId: String) {
        putSetting(TraceDatabase.KEY_WIDGET_THEME, themeId)
        notifyWidget()
    }

    suspend fun setWidgetPrivacyHide(hide: Boolean) {
        putSetting(TraceDatabase.KEY_WIDGET_PRIVACY_HIDE, hide.toString())
        notifyWidget()
    }

    suspend fun setProfile(name: String, bio: String) {
        putSetting(TraceDatabase.KEY_PROFILE_NAME, name)
        putSetting(TraceDatabase.KEY_PROFILE_BIO, bio)
    }

    suspend fun setProfilePhoto(uri: String) =
        putSetting(TraceDatabase.KEY_PROFILE_PHOTO, uri)

    suspend fun isOnboardingDone(): Boolean =
        dao.getSetting(TraceDatabase.KEY_ONBOARDING_DONE) == "true"

    suspend fun setOnboardingDone() =
        putSetting(TraceDatabase.KEY_ONBOARDING_DONE, "true")

    suspend fun isAutoTrackingEnabled(): Boolean =
        dao.getSetting(TraceDatabase.KEY_AUTO_TRACKING) == "true"

    suspend fun setAutoTrackingEnabled(enabled: Boolean) =
        putSetting(TraceDatabase.KEY_AUTO_TRACKING, enabled.toString())

    suspend fun hasImportedHistory(): Boolean =
        dao.getSetting(TraceDatabase.KEY_HISTORY_IMPORTED) == "true"

    suspend fun setHistoryImported() =
        putSetting(TraceDatabase.KEY_HISTORY_IMPORTED, "true")

    // --- Slice 5: app lock ---

    suspend fun isAppLockEnabled(): Boolean =
        dao.getSetting(TraceDatabase.KEY_APP_LOCK) == "true"

    suspend fun setAppLockEnabled(enabled: Boolean) =
        putSetting(TraceDatabase.KEY_APP_LOCK, enabled.toString())

    // --- Slice 10 extras ---

    suspend fun isBudgetAlertsEnabled(): Boolean =
        dao.getSetting(TraceDatabase.KEY_BUDGET_ALERTS) != "false"

    suspend fun setBudgetAlertsEnabled(enabled: Boolean) =
        putSetting(TraceDatabase.KEY_BUDGET_ALERTS, enabled.toString())

    suspend fun isEmailNotificationsEnabled(): Boolean {
        val enabled = dao.getSetting(TraceDatabase.KEY_EMAIL_NOTIFICATIONS) == "true"
        appContext?.getSharedPreferences(
            com.jason.trace.notifications.PaymentNotificationListener.PREFS_FAST_FLAGS,
            Context.MODE_PRIVATE
        )?.edit()?.putBoolean(
            com.jason.trace.notifications.PaymentNotificationListener.KEY_EMAIL_NOTIF_CACHED,
            enabled
        )?.apply()
        return enabled
    }

    suspend fun setEmailNotificationsEnabled(enabled: Boolean) {
        putSetting(TraceDatabase.KEY_EMAIL_NOTIFICATIONS, enabled.toString())
        appContext?.getSharedPreferences(
            com.jason.trace.notifications.PaymentNotificationListener.PREFS_FAST_FLAGS,
            Context.MODE_PRIVATE
        )?.edit()?.putBoolean(
            com.jason.trace.notifications.PaymentNotificationListener.KEY_EMAIL_NOTIF_CACHED,
            enabled
        )?.apply()
    }

    suspend fun isAutoBackupEnabled(): Boolean =
        dao.getSetting(TraceDatabase.KEY_AUTO_BACKUP_ENABLED) == "true"

    suspend fun setAutoBackupEnabled(enabled: Boolean) =
        putSetting(TraceDatabase.KEY_AUTO_BACKUP_ENABLED, enabled.toString())

    suspend fun getBackupFolderUriOnce(): String? =
        dao.getSetting(TraceDatabase.KEY_BACKUP_FOLDER_URI)?.ifBlank { null }

    suspend fun setBackupFolderUri(uri: String?) =
        putSetting(TraceDatabase.KEY_BACKUP_FOLDER_URI, uri?.trim().orEmpty())

    suspend fun getBackupCadenceOnce(): String =
        dao.getSetting(TraceDatabase.KEY_BACKUP_CADENCE)?.ifBlank { null } ?: "daily"

    suspend fun setBackupCadence(cadence: String) =
        putSetting(TraceDatabase.KEY_BACKUP_CADENCE, cadence)

    suspend fun markFolderBackupDone() =
        putSetting(
            TraceDatabase.KEY_LAST_FOLDER_BACKUP_AT,
            System.currentTimeMillis().toString()
        )

    suspend fun lastFolderBackupAt(): Long? =
        dao.getSetting(TraceDatabase.KEY_LAST_FOLDER_BACKUP_AT)?.toLongOrNull()

    suspend fun setExcludeAtmFromSpend(enabled: Boolean) {
        putSetting(TraceDatabase.KEY_EXCLUDE_ATM_SPEND, enabled.toString())
        notifyWidget()
    }

    suspend fun setUserUpiId(upiId: String) =
        putSetting(TraceDatabase.KEY_USER_UPI_ID, upiId.trim())

    suspend fun getMerchantRulesOnce(): List<MerchantRule> =
        MerchantRuleCodec.decode(dao.getSetting(TraceDatabase.KEY_MERCHANT_RULES))

    suspend fun saveMerchantRules(rules: List<MerchantRule>) {
        putSetting(TraceDatabase.KEY_MERCHANT_RULES, MerchantRuleCodec.encode(rules))
    }

    suspend fun upsertMerchantRule(rule: MerchantRule, applyToHistory: Boolean = false) {
        val current = getMerchantRulesOnce().toMutableList()
        val key = MerchantMemory.normalisePattern(rule.pattern)
        if (key.isEmpty()) return
        val idx = current.indexOfFirst { MerchantMemory.normalisePattern(it.pattern) == key }
        if (idx >= 0) current[idx] = rule else current.add(0, rule)
        saveMerchantRules(current)
        if (!rule.category.isNullOrBlank()) {
            putSetting(MerchantMemory.keyFor(rule.alias ?: rule.pattern), rule.category)
        }
        if (applyToHistory) applyMerchantRuleToHistory(rule)
    }

    suspend fun deleteMerchantRule(pattern: String) {
        val key = MerchantMemory.normalisePattern(pattern)
        val filtered = getMerchantRulesOnce().filterNot {
            MerchantMemory.normalisePattern(it.pattern) == key
        }
        saveMerchantRules(filtered)
    }

    suspend fun applyMerchantRuleToHistory(rule: MerchantRule): Int {
        var updated = 0
        dao.getVisibleTransactionsSince(0).forEach { tx ->
            if (MerchantMemory.matchRule(listOf(rule), tx.merchant, tx.sourceBody) != null) {
                val nextMerchant = rule.alias?.ifBlank { null } ?: tx.merchant
                val nextCat = rule.category?.ifBlank { null } ?: tx.category
                val nextDir = rule.direction?.name ?: tx.direction
                if (nextMerchant != tx.merchant || nextCat != tx.category || nextDir != tx.direction) {
                    dao.updateTransaction(
                        tx.copy(
                            merchant = nextMerchant,
                            category = nextCat,
                            direction = nextDir
                        )
                    )
                    updated++
                }
            }
        }
        if (updated > 0) notifyWidget()
        return updated
    }

    suspend fun getDismissedRecurringOnce(): Set<String> =
        dao.getSetting(TraceDatabase.KEY_DISMISSED_RECURRING)
            ?.split("\u001E")?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet().orEmpty()

    suspend fun setRecurringDismissed(merchant: String, dismissed: Boolean) {
        val key = merchant.trim().lowercase()
        val next = getDismissedRecurringOnce().toMutableSet()
        if (dismissed) next += key else next -= key
        putSetting(TraceDatabase.KEY_DISMISSED_RECURRING, next.joinToString("\u001E"))
    }

    suspend fun getImapAccounts(): List<com.jason.trace.core.ImapAccount> =
        com.jason.trace.core.ImapConfigCodec.decode(
            dao.getSetting(TraceDatabase.KEY_IMAP_ACCOUNTS)
        )

    suspend fun saveImapAccounts(accounts: List<com.jason.trace.core.ImapAccount>) =
        putSetting(
            TraceDatabase.KEY_IMAP_ACCOUNTS,
            com.jason.trace.core.ImapConfigCodec.encode(accounts)
        )

    /** Syncs every configured IMAP inbox on-device and ingests bank/UPI alerts. */
    suspend fun syncAllImapAccounts(): Pair<Int, String?> = ingestMutex.withLock {
        val accounts = getImapAccounts()
        if (accounts.isEmpty()) return@withLock 0 to null
        var imported = 0
        var firstError: String? = null
        val updatedAccounts = mutableListOf<com.jason.trace.core.ImapAccount>()
        for (acct in accounts) {
            val res = com.jason.trace.email.ImapSyncClient.fetchRecentBankEmails(acct)
            if (res.error != null && firstError == null) {
                firstError = "${acct.email}: ${res.error}"
            }
            for (mail in res.emails) {
                when (val outcome = com.jason.trace.core.EmailAlertParser.classifyEmail(
                    mail.from, mail.subject, mail.body, mail.timestampMillis
                )) {
                    SmsOutcome.Ignored -> Unit
                    SmsOutcome.NeedsReview -> {
                        val reviewText = "${mail.subject}: " +
                            com.jason.trace.core.EmailAlertParser.extractPlainText(mail.body).take(400)
                        val existing = dao.findUnparsedSms(mail.from, reviewText, mail.timestampMillis)
                        if (existing == null) {
                            dao.insertUnparsedSms(
                                UnparsedSmsEntity(
                                    sender = mail.from.ifBlank { acct.email },
                                    body = reviewText,
                                    timestampMillis = mail.timestampMillis
                                )
                            )
                        }
                    }
                    is SmsOutcome.Parsed -> {
                        val r = insertParsedSms(
                            outcome.parsed,
                            mail.timestampMillis,
                            source = "EMAIL",
                            sourceSender = mail.from,
                            sourceBody = "${mail.subject}\n" +
                                com.jason.trace.core.EmailAlertParser.extractPlainText(mail.body).take(400)
                        )
                        if (r is IngestResult.Imported) imported++
                    }
                }
            }
            updatedAccounts += acct.copy(
                lastUid = if (res.uidValidity != 0L && acct.uidValidity != 0L && res.uidValidity != acct.uidValidity) {
                    res.maxUidSeen
                } else {
                    maxOf(acct.lastUid, res.maxUidSeen)
                },
                uidValidity = if (res.uidValidity != 0L) res.uidValidity else acct.uidValidity
            )
        }
        saveImapAccounts(updatedAccounts)
        putSetting(TraceDatabase.KEY_LAST_EMAIL_SYNC_AT, System.currentTimeMillis().toString())
        if (imported > 0) notifyWidget()
        return@withLock imported to firstError
    }

    suspend fun markBackupDone() =
        putSetting(
            TraceDatabase.KEY_LAST_BACKUP_AT,
            System.currentTimeMillis().toString()
        )

    suspend fun lastBackupAt(): Long? =
        dao.getSetting(TraceDatabase.KEY_LAST_BACKUP_AT)?.toLongOrNull()

    suspend fun markAutoBackupDone() =
        putSetting(
            TraceDatabase.KEY_LAST_AUTO_BACKUP_AT,
            System.currentTimeMillis().toString()
        )

    suspend fun lastAutoBackupAt(): Long? =
        dao.getSetting(TraceDatabase.KEY_LAST_AUTO_BACKUP_AT)?.toLongOrNull()

    /** Per-category monthly budget, null if none set. */
    suspend fun categoryBudgetPaise(category: String): Long? =
        dao.getSetting("category_budget:$category")?.toLongOrNull()

    suspend fun setCategoryBudgetPaise(category: String, paise: Long?) {
        putSetting("category_budget:$category", paise?.toString() ?: "")
    }

    fun observeCategoryBudget(category: String): Flow<String?> =
        dao.observeSetting("category_budget:$category")

    /**
     * After new spending lands, fire the 80%/100% budget notification
     * once per threshold per month (spec: alerts with a toggle).
     */
    suspend fun checkBudgetAlert() {
        val context = appContext ?: return
        if (!isBudgetAlertsEnabled()) return
        val budget = dao.getSetting(TraceDatabase.KEY_MONTHLY_BUDGET_PAISE)
            ?.toLongOrNull()?.takeIf { it > 0 } ?: return
        val cal = java.util.Calendar.getInstance()
        val monthStart = cal.clone() as java.util.Calendar
        monthStart.set(java.util.Calendar.DAY_OF_MONTH, 1)
        monthStart.set(java.util.Calendar.HOUR_OF_DAY, 0)
        monthStart.set(java.util.Calendar.MINUTE, 0)
        monthStart.set(java.util.Calendar.SECOND, 0)
        monthStart.set(java.util.Calendar.MILLISECOND, 0)
        val spent = dao.getVisibleTransactionsSince(monthStart.timeInMillis)
            .sumOf { tx ->
                when (Direction.fromName(tx.direction)) {
                    Direction.DEBIT -> tx.amountPaise
                    Direction.REFUND -> -tx.amountPaise
                    else -> 0L
                }
            }
        val percent = spent * 100 / budget
        val monthKey = "${cal.get(java.util.Calendar.YEAR)}-" +
            "${cal.get(java.util.Calendar.MONTH) + 1}"
        val sent = dao.getSetting(TraceDatabase.KEY_BUDGET_ALERT_SENT) ?: ""
        for (threshold in listOf(100, 80)) {
            val marker = "$monthKey:$threshold"
            if (percent >= threshold && marker !in sent.split(",")) {
                com.jason.trace.notifications.BudgetNotifier
                    .notifyThreshold(context, threshold, spent, budget)
                putSetting(
                    TraceDatabase.KEY_BUDGET_ALERT_SENT,
                    (sent.split(",").filter { it.isNotBlank() } + marker)
                        .joinToString(",")
                )
                break
            }
        }
    }

    private suspend fun putSetting(key: String, value: String) {
        val setting = SettingEntity(key, value)
        if (dao.getSetting(key) == null) dao.insertSetting(setting)
        else dao.updateSetting(setting)
    }

    // --- Slice 2: SMS ingest (receiver + history import) ---

    /**
     * One incoming SMS, end to end: classify it (SmsIngest), parse it,
     * dedupe it at insert time (spec §4), or file it in the review
     * queue. OTPs / failed payments / unknown senders are ignored
     * completely and never stored.
     */
    /**
     * Removes exact duplicates left by older imports: same amount,
     * direction, merchant and timestamp. Keeps the earliest row.
     * Returns how many were removed. Called after history import.
     */
    /**
     * rc13 cleanup for rows imported before the promo/activation
     * fixes: delete promotional rows (-P sender or promo wording in
     * the original SMS), and reclassify service-activation rows
     * that sat as (unknown)/Uncategorised. Returns rows changed.
     */
    suspend fun cleanupPromoAndActivationRows(): Int = ingestMutex.withLock {
        var changed = 0
        val all = dao.getVisibleTransactionsSince(0)
        for (tx in all) {
            val body = tx.sourceBody.lowercase()
            val isGarbageStatementRow = tx.source == "CSV" &&
                (tx.timestampMillis < 946_684_800_000L ||
                    tx.amountPaise > 1_000_000_000L)
            if (isGarbageStatementRow) {
                dao.deleteTransaction(tx)
                changed++
                continue
            }
            val isPromo = tx.sourceSender.trim().uppercase().endsWith("-P") ||
                body.contains("expires soon") || body.contains("click to shop")
            if (isPromo && tx.sourceBody.isNotBlank()) {
                dao.deleteTransaction(tx)
                changed++
                continue
            }
            val reparsed = if (tx.sourceBody.isNotBlank()) {
                SmsParser.parse(tx.sourceBody)
            } else null

            val opaqueMerchant = SmsParser.looksLikeOpaqueId(tx.merchant)
            val junkMerchant = SmsParser.isJunkMerchant(tx.merchant)
            if ((tx.merchant == "(unknown)" || opaqueMerchant || junkMerchant) && tx.sourceBody.isNotBlank()) {
                val m = reparsed?.merchant?.takeIf { !SmsParser.looksLikeOpaqueId(it) && !SmsParser.isJunkMerchant(it) }
                    ?: Categories.merchantInText(tx.sourceBody)
                if (!m.isNullOrBlank() && m != "(unknown)") {
                    val normalised = Categories.normaliseMerchant(m)
                    val newCategory = if (tx.category == "Uncategorised" || tx.category == "Transfers") {
                        val c = categoriseWithMemory(normalised)
                        if (c == "Uncategorised") Categories.categoriseFromText(normalised, tx.sourceBody) else c
                    } else tx.category
                    dao.updateTransaction(
                        tx.copy(
                            merchant = normalised,
                            category = newCategory,
                            utr = tx.utr?.ifBlank { null } ?: reparsed?.utr,
                            accountLast4 = tx.accountLast4?.ifBlank { null } ?: reparsed?.accountLast4
                        )
                    )
                    changed++
                    continue
                } else if (opaqueMerchant || junkMerchant) {
                    dao.updateTransaction(
                        tx.copy(
                            merchant = "(unknown)",
                            utr = tx.utr?.ifBlank { null } ?: reparsed?.utr,
                            accountLast4 = tx.accountLast4?.ifBlank { null } ?: reparsed?.accountLast4
                        )
                    )
                    changed++
                    continue
                }
            }
            if ((tx.utr.isNullOrBlank() || tx.accountLast4.isNullOrBlank()) && reparsed != null) {
                val nextUtr = tx.utr?.ifBlank { null } ?: reparsed.utr
                val nextLast4 = tx.accountLast4?.ifBlank { null } ?: reparsed.accountLast4
                if (nextUtr != tx.utr || nextLast4 != tx.accountLast4) {
                    dao.updateTransaction(tx.copy(utr = nextUtr, accountLast4 = nextLast4))
                    changed++
                    continue
                }
            }
            if (tx.category == "Uncategorised" &&
                tx.sourceBody.isNotBlank()
            ) {
                val known = com.jason.trace.core.Categories
                    .merchantInText(tx.sourceBody)
                val newCategory = com.jason.trace.core.Categories
                    .categoriseFromText(tx.merchant, tx.sourceBody)
                if (newCategory != "Uncategorised" || known != null) {
                    dao.updateTransaction(
                        tx.copy(
                            merchant = if (tx.merchant == "(unknown)" &&
                                known != null
                            ) known else tx.merchant,
                            category = newCategory
                        )
                    )
                    changed++
                    continue
                }
            }
            if (tx.merchant == "(unknown)" && body.contains("activated on your")) {
                val merchant = Regex(
                    "activated on your\\s+([A-Za-z0-9 &.'*-]{2,40}?)\\s+account",
                    RegexOption.IGNORE_CASE
                ).find(tx.sourceBody)?.groupValues?.get(1)?.trim()
                if (!MerchantMemory.isSentinel(merchant)) {
                    val normalised =
                        com.jason.trace.core.Categories.normaliseMerchant(merchant)
                    dao.updateTransaction(
                        tx.copy(
                            merchant = normalised,
                            category = com.jason.trace.core.Categories
                                .categorise(normalised)
                        )
                    )
                    changed++
                }
            }
        }
        return@withLock changed
    }

    suspend fun cleanupExactDuplicates(): Int = ingestMutex.withLock {
        val all = dao.getVisibleTransactionsSince(0).sortedBy { it.id }
        val kept = mutableListOf<TransactionEntity>()
        var removed = 0
        for (tx in all) {
            val matchIdx = kept.indexOfFirst { k -> isExistingDuplicate(k, tx) }
            if (matchIdx >= 0) {
                val k = kept[matchIdx]
                val enriched = enrichRow(k, tx)
                if (enriched != k) {
                    dao.updateTransaction(enriched)
                    kept[matchIdx] = enriched
                }
                dao.deleteTransaction(tx)
                removed++
            } else {
                kept += tx
            }
        }
        return@withLock removed
    }

    private fun isExistingDuplicate(a: TransactionEntity, b: TransactionEntity): Boolean {
        if (a.amountPaise != b.amountPaise || a.direction != b.direction) return false
        val utrA = a.utr?.trim()?.uppercase()?.ifBlank { null }
        val utrB = b.utr?.trim()?.uppercase()?.ifBlank { null }
        if (utrA != null && utrB != null) return utrA == utrB
        val bodyA = normaliseAlertBody(a.sourceBody)
        val bodyB = normaliseAlertBody(b.sourceBody)
        val sameBodyWindow = if (a.source == "EMAIL" || b.source == "EMAIL") {
            24L * 60 * 60 * 1000L
        } else {
            Dedupe.DEFAULT_WINDOW_MILLIS
        }
        if (bodyA.isNotEmpty() && bodyA == bodyB &&
            kotlin.math.abs(a.timestampMillis - b.timestampMillis) <= sameBodyWindow
        ) return true
        if (a.timestampMillis == b.timestampMillis &&
            a.merchant.equals(b.merchant, ignoreCase = true)
        ) return true
        if (a.source != "MANUAL" && b.source != "MANUAL" &&
            kotlin.math.abs(a.timestampMillis - b.timestampMillis) <= 2L * 60 * 1000L
        ) {
            val last4A = a.accountLast4?.ifBlank { null }
            val last4B = b.accountLast4?.ifBlank { null }
            if (last4A != null && last4B != null && last4A != last4B) return false
            val mA = a.merchant.takeUnless { MerchantMemory.isSentinel(it) || SmsParser.looksLikeOpaqueId(it) }
            val mB = b.merchant.takeUnless { MerchantMemory.isSentinel(it) || SmsParser.looksLikeOpaqueId(it) }
            if (mA == null || mB == null || Dedupe.merchantMatches(mA, mB)) return true
        }
        return false
    }

    private fun enrichRow(existing: TransactionEntity, other: TransactionEntity): TransactionEntity {
        val otherHasBetterMerchant =
            (MerchantMemory.isSentinel(existing.merchant) || SmsParser.looksLikeOpaqueId(existing.merchant)) &&
                !MerchantMemory.isSentinel(other.merchant) &&
                !SmsParser.looksLikeOpaqueId(other.merchant)
        val nextMerchant = if (otherHasBetterMerchant) other.merchant else existing.merchant
        val nextCategory = if (otherHasBetterMerchant && existing.category == Categories.UNCATEGORISED &&
            other.category != Categories.UNCATEGORISED
        ) other.category else existing.category
        return existing.copy(
            merchant = nextMerchant,
            category = nextCategory,
            utr = existing.utr?.ifBlank { null } ?: other.utr?.ifBlank { null },
            accountLast4 = existing.accountLast4?.ifBlank { null } ?: other.accountLast4?.ifBlank { null },
            sourceSender = existing.sourceSender.ifBlank { other.sourceSender },
            sourceBody = existing.sourceBody.ifBlank { other.sourceBody }
        )
    }

    private fun normaliseAlertBody(body: String): String =
        body.trim().replace(Regex("\\s+"), " ")

    suspend fun ingestSms(sender: String, body: String, timestampMillis: Long): IngestResult =
        ingestMutex.withLock {
            when (val outcome = SmsIngest.classify(sender, body, timestampMillis)) {
                SmsOutcome.Ignored -> IngestResult.Ignored
                SmsOutcome.NeedsReview -> {
                    // Re-import must be idempotent: same message already
                    // in the review queue counts as merged, not a copy.
                    val existing = dao.findUnparsedSms(sender, body, timestampMillis)
                    if (existing != null) return@withLock IngestResult.Merged(existing.id)
                    val id = dao.insertUnparsedSms(
                        UnparsedSmsEntity(
                            sender = sender,
                            body = body,
                            timestampMillis = timestampMillis
                        )
                    )
                    IngestResult.NeedsReview(id)
                }
                is SmsOutcome.Parsed -> {
                    // Stuck-in-review from an older build (unknown
                    // sender then, known now) converts on re-import.
                    dao.findUnparsedSms(sender, body, timestampMillis)
                        ?.let { dao.updateUnparsedStatus(it.id, "ADDED") }
                    insertParsedSms(
                        outcome.parsed, timestampMillis,
                        sourceSender = sender, sourceBody = body
                    )
                }
            }
        }

    /**
     * Slice 8: a payment-app notification through the same dedupe
     * path as SMS, so one payment alerted twice counts once.
     */
    suspend fun ingestNotification(
        packageName: String,
        title: String,
        text: String,
        timestampMillis: Long
    ): IngestResult = ingestMutex.withLock {
        val allowEmail = isEmailNotificationsEnabled()
        val combinedBody = listOf(title, text).filter { it.isNotBlank() }.joinToString("\n").trim()
        when (val outcome = NotificationParser.classify(packageName, title, text, allowEmail)) {
            SmsOutcome.Ignored -> IngestResult.Ignored
            SmsOutcome.NeedsReview -> {
                val existing = dao.findUnparsedSms(packageName, combinedBody, timestampMillis)
                if (existing != null) return@withLock IngestResult.Merged(existing.id)
                val id = dao.insertUnparsedSms(
                    UnparsedSmsEntity(
                        sender = packageName,
                        body = combinedBody,
                        timestampMillis = timestampMillis
                    )
                )
                IngestResult.NeedsReview(id)
            }
            is SmsOutcome.Parsed -> insertParsedSms(
                outcome.parsed, timestampMillis, source = "NOTIFICATION",
                sourceSender = packageName, sourceBody = combinedBody
            )
        }
    }

    /** Slice 11: CSV/XLSX/XLS/PDF statement import rows through the same dedupe path. */
    suspend fun importCsvRows(
        rows: List<com.jason.trace.core.CsvImport.Row>,
        sourceLabel: String = "CSV",
        modeLabel: String = "CSV import"
    ): Pair<Int, Int> = ingestMutex.withLock {
        var imported = 0
        var merged = 0
        // Statement rows are often dated at midnight; the matching SMS
        // or notification has a real time of day, and UPI notifications
        // may lack UTR & accountLast4. Match by UTR first, else amount +
        // direction + (same calendar day or <=36h) + fuzzy merchant match.
        val existing = dao.getVisibleTransactionsSince(0).toMutableList()
        for (row in rows) {
            val match = existing.firstOrNull { tx ->
                val utrMatch = !row.utr.isNullOrBlank() &&
                    tx.utr?.equals(row.utr, ignoreCase = true) == true &&
                    tx.amountPaise == row.amountPaise
                val fuzzyMatch = tx.amountPaise == row.amountPaise &&
                    tx.direction == row.direction.name &&
                    (kotlin.math.abs(tx.timestampMillis - row.timestampMillis) <=
                        36L * 60 * 60 * 1000 ||
                        Dedupe.sameCalendarDay(tx.timestampMillis, row.timestampMillis)) &&
                    (Dedupe.merchantMatches(tx.merchant, row.merchant) ||
                        MerchantMemory.isSentinel(tx.merchant) ||
                        MerchantMemory.isSentinel(row.merchant))
                utrMatch || fuzzyMatch
            }
            if (match != null) {
                val enriched = match.copy(
                    merchant = if (MerchantMemory.isSentinel(match.merchant) &&
                        !MerchantMemory.isSentinel(row.merchant)
                    ) row.merchant else match.merchant,
                    category = if (match.category == "Uncategorised" &&
                        row.category != "Uncategorised"
                    ) row.category else match.category,
                    utr = match.utr ?: row.utr
                )
                if (enriched != match) {
                    dao.updateTransaction(enriched)
                    existing[existing.indexOf(match)] = enriched
                }
                merged++
                continue
            }
            val result = insertParsedSms(
                ParsedSms(
                    amountPaise = row.amountPaise,
                    direction = row.direction,
                    merchant = row.merchant,
                    utr = row.utr,
                    accountLast4 = null,
                    mode = modeLabel
                ),
                row.timestampMillis,
                source = sourceLabel,
                categoryOverride = row.category,
                note = row.note
            )
            when (result) {
                is IngestResult.Imported -> imported++
                is IngestResult.Merged -> merged++
                else -> {}
            }
        }
        return@withLock imported to merged
    }

    private suspend fun insertParsedSms(
        parsed: ParsedSms,
        timestampMillis: Long,
        source: String = "SMS",
        categoryOverride: String? = null,
        note: String = "",
        sourceSender: String = "",
        sourceBody: String = ""
    ): IngestResult {
        val candidate = DedupeCandidate(
            amountPaise = parsed.amountPaise,
            merchant = parsed.merchant,
            utr = parsed.utr,
            accountLast4 = parsed.accountLast4,
            timestampMillis = timestampMillis,
            direction = parsed.direction
        )
        // 0. Exact re-import: same amount + direction at the exact
        // same millisecond is the same message, even when merchant
        // and account are both missing (fuzzy rules below cannot
        // match those, which caused re-import duplicates).
        val sameInstant = dao.getVisibleTransactionsAt(timestampMillis)
        for (existing in sameInstant) {
            if (existing.amountPaise == parsed.amountPaise &&
                existing.direction == parsed.direction.name
            ) {
                return mergeInto(existing, candidate, source, parsed.mode, sourceSender, sourceBody)
            }
        }
        // 1. Same UTR — strongest match, no time window.
        if (!parsed.utr.isNullOrBlank()) {
            val existing = dao.getTransactionByUtr(parsed.utr)
            if (existing != null &&
                existing.amountPaise == parsed.amountPaise &&
                existing.direction == parsed.direction.name
            ) {
                return mergeInto(existing, candidate, source, parsed.mode, sourceSender, sourceBody)
            }
        }
        // 1a. Same normalized alert body within dedupe window (10m for SMS/notif updates;
        // 24h when EMAIL IMAP sync overlaps an earlier Gmail notification).
        val normBody = normaliseAlertBody(sourceBody)
        if (normBody.isNotEmpty()) {
            for (existing in dao.getVisibleTransactionsSince(timestampMillis - 24L * 60 * 60 * 1000L)) {
                val window = if (source == "EMAIL" || existing.source == "EMAIL") {
                    24L * 60 * 60 * 1000L
                } else {
                    Dedupe.DEFAULT_WINDOW_MILLIS
                }
                if (existing.amountPaise == parsed.amountPaise &&
                    existing.direction == parsed.direction.name &&
                    kotlin.math.abs(existing.timestampMillis - timestampMillis) <= window &&
                    normaliseAlertBody(existing.sourceBody) == normBody
                ) {
                    return mergeInto(existing, candidate, source, parsed.mode, sourceSender, sourceBody)
                }
            }
        }
        // 1b. Service-activation confirmations ("successfully
        // activated ... Amount paid: Rs.299") duplicate the bank/UPI
        // debit for the same payment. Same amount + direction within
        // 30 minutes merges, whatever the bank called the merchant.
        if (sourceBody.contains("successfully activated", ignoreCase = true)) {
            val recentActivation = dao.getVisibleTransactionsSince(
                timestampMillis - 30 * 60 * 1000L
            )
            for (existing in recentActivation) {
                if (existing.amountPaise == parsed.amountPaise &&
                    existing.direction == parsed.direction.name &&
                    kotlin.math.abs(existing.timestampMillis - timestampMillis) <=
                        30 * 60 * 1000L &&
                    !existing.sourceBody.contains(
                        "successfully activated", ignoreCase = true
                    )
                ) {
                    return mergeInto(existing, candidate, source, parsed.mode, sourceSender, sourceBody)
                }
            }
        }
        // 2. Same amount + merchant (+ account) within 10 minutes.
        val recent = dao.getVisibleTransactionsSince(
            timestampMillis - Dedupe.DEFAULT_WINDOW_MILLIS
        )
        for (existing in recent) {
            if (kotlin.math.abs(existing.timestampMillis - timestampMillis) > Dedupe.DEFAULT_WINDOW_MILLIS) continue
            val other = DedupeCandidate(
                amountPaise = existing.amountPaise,
                merchant = existing.merchant,
                utr = existing.utr,
                accountLast4 = existing.accountLast4,
                timestampMillis = existing.timestampMillis,
                direction = Direction.fromName(existing.direction)
            )
            if (Dedupe.decide(candidate, other) != DedupeDecision.NOT_DUPLICATE) {
                return mergeInto(existing, candidate, source, parsed.mode, sourceSender, sourceBody)
            }
            // 2b. Tight cross-channel / missing-metadata dedupe (<= 2 min):
            // handles notification updates or SMS+Gmail where one/both sides lacked
            // UTR, merchant, or accountLast4 without conflicting on any known identifier.
            if (existing.amountPaise == parsed.amountPaise &&
                existing.direction == parsed.direction.name &&
                kotlin.math.abs(existing.timestampMillis - timestampMillis) <= 2L * 60 * 1000L
            ) {
                val utrA = parsed.utr?.trim()?.uppercase()?.ifBlank { null }
                val utrB = existing.utr?.trim()?.uppercase()?.ifBlank { null }
                val utrConflict = utrA != null && utrB != null && utrA != utrB
                val last4A = parsed.accountLast4?.ifBlank { null }
                val last4B = existing.accountLast4?.ifBlank { null }
                val last4Conflict = last4A != null && last4B != null && last4A != last4B
                val mA = parsed.merchant?.takeUnless { MerchantMemory.isSentinel(it) || SmsParser.looksLikeOpaqueId(it) }
                val mB = existing.merchant.takeUnless { MerchantMemory.isSentinel(it) || SmsParser.looksLikeOpaqueId(it) }
                val merchantConflict = mA != null && mB != null && !Dedupe.merchantMatches(mA, mB)
                if (!utrConflict && !last4Conflict && !merchantConflict &&
                    (mA == null || mB == null || last4A == null || last4B == null)
                ) {
                    return mergeInto(existing, candidate, source, parsed.mode, sourceSender, sourceBody)
                }
            }
        }
        val rawCleanMerchant = parsed.merchant?.takeUnless { SmsParser.looksLikeOpaqueId(it) }
        val rules = getMerchantRulesOnce()
        val matchedRule = MerchantMemory.matchRule(rules, rawCleanMerchant, sourceBody)
        val cleanMerchant = matchedRule?.alias?.ifBlank { null } ?: rawCleanMerchant
        val resolvedDirection = matchedRule?.direction ?: parsed.direction
        val resolvedCategory = categoryOverride ?: matchedRule?.category?.ifBlank { null }
            ?: categoriseWithMemory(cleanMerchant).let {
                if (it == "Uncategorised")
                    com.jason.trace.core.Categories
                        .categoriseFromText(cleanMerchant, sourceBody)
                else it
            }
        val id = dao.insertTransaction(
            TransactionEntity(
                amountPaise = parsed.amountPaise,
                merchant = cleanMerchant ?: "(unknown)",
                category = resolvedCategory,
                direction = resolvedDirection.name,
                timestampMillis = timestampMillis,
                note = note,
                source = source,
                utr = parsed.utr,
                accountLast4 = parsed.accountLast4,
                mode = parsed.mode,
                sourceSender = sourceSender,
                sourceBody = sourceBody
            )
        )
        checkBudgetAlert()
        notifyWidget()
        return IngestResult.Imported(id)
    }

    /**
     * Keep the record with the most detail, link the duplicate to it
     * (don't delete the raw record, so a wrong merge can be debugged)
     * and note the merge on the visible transaction (spec §4).
     */
    private suspend fun mergeInto(
        existing: TransactionEntity,
        candidate: DedupeCandidate,
        source: String = "SMS",
        mode: String? = null,
        sourceSender: String = "",
        sourceBody: String = ""
    ): IngestResult {
        val cleanCandMerchant = candidate.merchant?.takeUnless { SmsParser.looksLikeOpaqueId(it) }
        dao.insertTransaction(
            TransactionEntity(
                amountPaise = candidate.amountPaise,
                merchant = cleanCandMerchant ?: "(unknown)",
                category = existing.category,
                direction = candidate.direction.name,
                timestampMillis = candidate.timestampMillis,
                source = source,
                utr = candidate.utr,
                accountLast4 = candidate.accountLast4,
                mode = mode,
                mergedIntoId = existing.id,
                sourceSender = sourceSender,
                sourceBody = sourceBody
            )
        )
        val existingBadMerchant = MerchantMemory.isSentinel(existing.merchant) ||
            SmsParser.looksLikeOpaqueId(existing.merchant)
        val nextMerchant = if (existingBadMerchant && !MerchantMemory.isSentinel(cleanCandMerchant)) {
            cleanCandMerchant!!
        } else {
            existing.merchant
        }
        val nextCategory = if (existingBadMerchant && nextMerchant != existing.merchant &&
            (existing.category == Categories.UNCATEGORISED || existing.category == "Transfers")
        ) {
            categoriseWithMemory(nextMerchant).let {
                if (it == Categories.UNCATEGORISED) {
                    Categories.categoriseFromText(nextMerchant, sourceBody.ifBlank { existing.sourceBody })
                } else it
            }
        } else existing.category
        val nextMode = when {
            BankDetector.isSpecificPaymentApp(mode) -> mode
            BankDetector.isSpecificPaymentApp(existing.mode) -> existing.mode
            else -> existing.mode?.ifBlank { null } ?: mode?.ifBlank { null }
        }
        dao.updateTransaction(
            existing.copy(
                merchant = nextMerchant,
                category = nextCategory,
                mode = nextMode,
                utr = existing.utr?.ifBlank { null } ?: candidate.utr?.ifBlank { null },
                accountLast4 = existing.accountLast4?.ifBlank { null } ?: candidate.accountLast4?.ifBlank { null },
                sourceSender = existing.sourceSender.ifBlank { sourceSender },
                sourceBody = existing.sourceBody.ifBlank { sourceBody },
                mergedCount = existing.mergedCount + 1
            )
        )
        return IngestResult.Merged(existing.id)
    }

    /** Undo a merge: the hidden duplicates become visible again. */
    suspend fun unmerge(transactionId: Long) {
        for (row in dao.getMergedInto(transactionId)) {
            dao.updateTransaction(row.copy(mergedIntoId = null))
        }
        dao.getTransactionById(transactionId)?.let { tx ->
            dao.updateTransaction(tx.copy(mergedCount = 0))
        }
        checkBudgetAlert()
        notifyWidget()
    }

    // --- Slice 2: review queue ---

    val pendingReview: Flow<List<UnparsedSmsEntity>> = dao.observePendingUnparsed()

    suspend fun markUnparsedAdded(id: Long) = dao.updateUnparsedStatus(id, "ADDED")

    suspend fun markUnparsedIgnored(id: Long) = dao.updateUnparsedStatus(id, "IGNORED")

    suspend fun ignorePendingUnparsedBefore(cutoffMs: Long) =
        dao.ignorePendingUnparsedBefore(cutoffMs)

    suspend fun ignoreAllPendingUnparsed() = dao.ignoreAllPendingUnparsed()

    suspend fun ignoreUnnamedBefore(cutoffMs: Long) {
        val current = dao.getSetting(TraceDatabase.KEY_IGNORED_UNNAMED_BEFORE_MS)?.toLongOrNull() ?: 0L
        if (cutoffMs > current) {
            putSetting(TraceDatabase.KEY_IGNORED_UNNAMED_BEFORE_MS, cutoffMs.toString())
        }
    }

    suspend fun ignoreUnnamedTransactionIds(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        val existing = dao.getSetting(TraceDatabase.KEY_IGNORED_UNNAMED_IDS)
            ?.split(",")
            ?.mapNotNull { it.trim().toLongOrNull() }
            ?.toMutableSet()
            ?: mutableSetOf()
        existing.addAll(ids)
        putSetting(TraceDatabase.KEY_IGNORED_UNNAMED_IDS, existing.joinToString(","))
    }

    // --- Slice 4: encrypted backup / restore ---

    // --- Slice 7: bill splitting ---

    suspend fun addSplit(
        title: String,
        totalPaise: Long,
        yourSharePaise: Long,
        shares: List<com.jason.trace.core.BillSplit.Share>
    ): Long {
        val splitId = dao.insertSplit(
            SplitEntity(
                title = title,
                totalPaise = totalPaise,
                yourSharePaise = yourSharePaise,
                createdAtMillis = System.currentTimeMillis()
            )
        )
        dao.insertSplitShares(
            shares.map {
                SplitShareEntity(
                    splitId = splitId,
                    personName = it.personName,
                    amountPaise = it.amountPaise
                )
            }
        )
        return splitId
    }

    suspend fun setShareSettled(shareId: Long, settled: Boolean) =
        dao.setShareSettled(shareId, settled)

    suspend fun deleteSplit(splitId: Long) {
        dao.deleteSharesOfSplit(splitId)
        dao.deleteSplit(splitId)
    }

    suspend fun exportBackupData(): BackupData {
        dao.deleteOrphanedMergedRows()
        val allShares = dao.getAllSplitShares()
        val allTxs = dao.getAllTransactions()
        val rawSettings = dao.getAllSettings().associate { it.key to it.value }
        val attachments = linkedMapOf<String, String>()
        fun captureFile(uriStr: String) {
            if (uriStr.isBlank() || uriStr in attachments) return
            val path = android.net.Uri.parse(uriStr).takeIf { it.scheme == "file" }?.path ?: return
            val file = java.io.File(path)
            val baseDir = appContext?.filesDir ?: return
            if (file.exists() && file.length() in 1L..(2L * 1024 * 1024) &&
                file.canonicalPath.startsWith(baseDir.canonicalPath)
            ) {
                runCatching {
                    val b64 = android.util.Base64.encodeToString(
                        file.readBytes(),
                        android.util.Base64.NO_WRAP
                    )
                    attachments[uriStr] = b64
                }
            }
        }
        allTxs.forEach { captureFile(it.receiptUri) }
        rawSettings[TraceDatabase.KEY_PROFILE_PHOTO]?.let { captureFile(it) }

        return BackupData(
            transactions = allTxs.map { tx ->
                BackupTransaction(
                    id = tx.id, amountPaise = tx.amountPaise, merchant = tx.merchant,
                    category = tx.category, direction = tx.direction,
                    timestampMillis = tx.timestampMillis, note = tx.note,
                    source = tx.source, utr = tx.utr, accountLast4 = tx.accountLast4,
                    mode = tx.mode, mergedIntoId = tx.mergedIntoId,
                    mergedCount = tx.mergedCount, manuallyEdited = tx.manuallyEdited,
                    receiptUri = tx.receiptUri
                )
            },
            customCategories = dao.getAllCustomCategories().map { it.name },
            settings = rawSettings,
            unparsedSms = dao.getAllUnparsed().map { sms ->
                BackupUnparsedSms(sms.id, sms.sender, sms.body, sms.timestampMillis, sms.status)
            },
            splits = dao.getAllSplits().map { split ->
                BackupSplit(
                    id = split.id, title = split.title,
                    totalPaise = split.totalPaise,
                    yourSharePaise = split.yourSharePaise,
                    createdAtMillis = split.createdAtMillis,
                    shares = allShares.filter { it.splitId == split.id }.map { share ->
                        BackupSplitShare(
                            share.id, share.splitId, share.personName,
                            share.amountPaise, share.settled
                        )
                    }
                )
            },
            attachments = attachments
        )
    }

    suspend fun restoreBackupData(data: BackupData) {
        val remappedUris = mutableMapOf<String, String>()
        val baseDir = appContext?.filesDir
        if (baseDir != null && data.attachments.isNotEmpty()) {
            data.attachments.entries.forEachIndexed { idx, (oldUri, b64) ->
                runCatching {
                    val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                    val sub = if (oldUri.contains("profile")) "profile" else "receipts"
                    val dir = java.io.File(baseDir, sub).apply { mkdirs() }
                    val file = java.io.File(dir, "restored_${System.currentTimeMillis()}_$idx.jpg")
                    file.writeBytes(bytes)
                    remappedUris[oldUri] = android.net.Uri.fromFile(file).toString()
                }
            }
        }
        val restoredSettings = data.settings.map { (k, v) ->
            val resolved = if (k == TraceDatabase.KEY_PROFILE_PHOTO) remappedUris[v] ?: v else v
            SettingEntity(k, resolved)
        }
        dao.replaceAllData(
            transactions = data.transactions.map { tx ->
                TransactionEntity(
                    id = tx.id, amountPaise = tx.amountPaise, merchant = tx.merchant,
                    category = tx.category, direction = tx.direction,
                    timestampMillis = tx.timestampMillis, note = tx.note,
                    source = tx.source, utr = tx.utr, accountLast4 = tx.accountLast4,
                    mode = tx.mode, mergedIntoId = tx.mergedIntoId,
                    mergedCount = tx.mergedCount, manuallyEdited = tx.manuallyEdited,
                    receiptUri = remappedUris[tx.receiptUri] ?: tx.receiptUri
                )
            },
            categories = data.customCategories.map { CustomCategoryEntity(it) },
            settings = restoredSettings,
            unparsed = data.unparsedSms.map { sms ->
                UnparsedSmsEntity(sms.id, sms.sender, sms.body, sms.timestampMillis, sms.status)
            },
            splits = data.splits.map { split ->
                SplitEntity(
                    split.id, split.title, split.totalPaise,
                    split.yourSharePaise, split.createdAtMillis
                )
            },
            splitShares = data.splits.flatMap { split ->
                split.shares.map { share ->
                    SplitShareEntity(
                        share.id, share.splitId, share.personName,
                        share.amountPaise, share.settled
                    )
                }
            }
        )
        notifyWidget()
        appContext?.let { ctx ->
            val settingsMap = restoredSettings.associate { it.key to it.value }
            ctx.getSharedPreferences(
                com.jason.trace.notifications.PaymentNotificationListener.PREFS_FAST_FLAGS,
                Context.MODE_PRIVATE
            ).edit().putBoolean(
                com.jason.trace.notifications.PaymentNotificationListener.KEY_EMAIL_NOTIF_CACHED,
                settingsMap[TraceDatabase.KEY_EMAIL_NOTIFICATIONS] == "true"
            ).apply()
            val hasImap = com.jason.trace.core.ImapConfigCodec
                .decode(settingsMap[TraceDatabase.KEY_IMAP_ACCOUNTS])
                .isNotEmpty()
            runCatching {
                com.jason.trace.email.EmailSyncWorker.scheduleOrCancel(ctx, hasImap)
                com.jason.trace.backup.AutoBackupWorker.scheduleOrCancel(
                    ctx,
                    settingsMap[TraceDatabase.KEY_AUTO_BACKUP_ENABLED] == "true",
                    cadence = settingsMap[TraceDatabase.KEY_BACKUP_CADENCE] ?: "daily"
                )
            }
        }
    }

    companion object {
        // Serialize all SMS / Notification / IMAP / CSV ingestion paths across
        // binder callbacks and background workers so concurrent posts cannot
        // both pass dedupe checks before either commits.
        private val ingestMutex = Mutex()
    }
}

/** What happened to one SMS after ingest. */
sealed interface IngestResult {
    data object Ignored : IngestResult
    data class Imported(val transactionId: Long) : IngestResult
    data class Merged(val intoTransactionId: Long) : IngestResult
    data class NeedsReview(val unparsedId: Long) : IngestResult
}
