package com.jason.trace.data

import com.jason.trace.core.Direction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests the slice 2 wiring: ingestSms -> classify -> parse -> dedupe
 * at insert -> review queue, against an in-memory fake DAO.
 * All SMS strings are synthetic — no real messages, no real UTRs.
 */
class SmsDedupeWiringTest {

    /** Minimal in-memory TraceDao so the real repository can be tested. */
    private class FakeDao : TraceDao {
        private val transactionsFlow = MutableStateFlow<List<TransactionEntity>>(emptyList())
        private val customCategoriesFlow = MutableStateFlow<List<CustomCategoryEntity>>(emptyList())
        private val settingsFlow = MutableStateFlow<Map<String, String>>(emptyMap())
        private val unparsedFlow = MutableStateFlow<List<UnparsedSmsEntity>>(emptyList())
        private var nextTxId = 1L
        private var nextUnparsedId = 1L

        val transactions: List<TransactionEntity> get() = transactionsFlow.value
        val visible: List<TransactionEntity>
            get() = transactions.filter { it.mergedIntoId == null }
        val unparsed: List<UnparsedSmsEntity> get() = unparsedFlow.value

        override fun observeTransactions(): Flow<List<TransactionEntity>> =
            transactionsFlow.map { list ->
                list.filter { it.mergedIntoId == null }
                    .sortedWith(compareByDescending<TransactionEntity> { it.timestampMillis }
                        .thenByDescending { it.id })
            }

        override suspend fun insertTransaction(transaction: TransactionEntity): Long {
            val id = if (transaction.id == 0L) nextTxId++ else transaction.id
            val row = transaction.copy(id = id)
            transactionsFlow.value = transactionsFlow.value
                .filter { it.id != id } + row
            return id
        }

        override suspend fun updateTransaction(transaction: TransactionEntity) {
            transactionsFlow.value = transactionsFlow.value.map {
                if (it.id == transaction.id) transaction else it
            }
        }

        override suspend fun deleteTransaction(transaction: TransactionEntity) {
            transactionsFlow.value = transactionsFlow.value.filter { it.id != transaction.id }
        }

        override suspend fun deleteAllTransactions() {
            transactionsFlow.value = emptyList()
        }

        override fun observeCustomCategories(): Flow<List<CustomCategoryEntity>> =
            customCategoriesFlow

        override suspend fun insertCustomCategory(category: CustomCategoryEntity) {
            customCategoriesFlow.value = customCategoriesFlow.value + category
        }

        override suspend fun deleteCustomCategory(name: String) {
            customCategoriesFlow.value = customCategoriesFlow.value.filterNot { it.name == name }
        }

        override suspend fun reassignTransactionCategory(oldName: String, newName: String) {
            transactionsFlow.value = transactionsFlow.value.map {
                if (it.category == oldName) it.copy(category = newName) else it
            }
        }

        override fun observeSetting(key: String): Flow<String?> =
            settingsFlow.map { it[key] }

        override suspend fun insertSetting(setting: SettingEntity) {
            settingsFlow.value = settingsFlow.value + (setting.key to setting.value)
        }

        override suspend fun updateSetting(setting: SettingEntity) {
            settingsFlow.value = settingsFlow.value + (setting.key to setting.value)
        }

        override suspend fun getSetting(key: String): String? = settingsFlow.value[key]

        override suspend fun getTransactionByUtr(utr: String): TransactionEntity? =
            visible.firstOrNull { it.utr == utr }

        override suspend fun getTransactionById(id: Long): TransactionEntity? =
            transactions.firstOrNull { it.id == id }

        override suspend fun getVisibleTransactionsSince(sinceMillis: Long): List<TransactionEntity> =
            visible.filter { it.timestampMillis >= sinceMillis }
        override suspend fun getVisibleTransactionsAt(timestampMillis: Long): List<TransactionEntity> =
            transactions.filter { it.timestampMillis == timestampMillis && it.mergedIntoId == null }
                .sortedByDescending { it.timestampMillis }

        override suspend fun getMergedInto(id: Long): List<TransactionEntity> =
            transactions.filter { it.mergedIntoId == id }

        override suspend fun deleteMergedChildren(parentId: Long) {
            transactionsFlow.value = transactionsFlow.value.filterNot { it.mergedIntoId == parentId }
        }

        override suspend fun deleteOrphanedMergedRows() {
            val validIds = transactionsFlow.value.map { it.id }.toSet()
            transactionsFlow.value = transactionsFlow.value.filter {
                it.mergedIntoId == null || it.mergedIntoId in validIds
            }
        }

        override fun observePendingUnparsed(): Flow<List<UnparsedSmsEntity>> =
            unparsedFlow.map { list ->
                list.filter { it.status == "PENDING" }
                    .sortedByDescending { it.timestampMillis }
            }

        override suspend fun findUnparsedSms(
        sender: String, body: String, timestampMillis: Long
    ): UnparsedSmsEntity? =
        unparsed.firstOrNull {
            it.sender == sender && it.body == body &&
                it.timestampMillis == timestampMillis
        }

    override suspend fun insertUnparsedSms(unparsed: UnparsedSmsEntity): Long {
            val id = nextUnparsedId++
            unparsedFlow.value = unparsedFlow.value + unparsed.copy(id = id)
            return id
        }

        override suspend fun updateUnparsedStatus(id: Long, status: String) {
            unparsedFlow.value = unparsedFlow.value.map {
                if (it.id == id) it.copy(status = status) else it
            }
        }

        override suspend fun ignorePendingUnparsedBefore(cutoffMs: Long) {
            unparsedFlow.value = unparsedFlow.value.map {
                if (it.status == "PENDING" && it.timestampMillis < cutoffMs) it.copy(status = "IGNORED") else it
            }
        }

        override suspend fun ignoreAllPendingUnparsed() {
            unparsedFlow.value = unparsedFlow.value.map {
                if (it.status == "PENDING") it.copy(status = "IGNORED") else it
            }
        }

        override suspend fun deleteAllUnparsed() {
            unparsedFlow.value = emptyList()
        }

        // Slice 4 backup/restore
        override suspend fun getAllTransactions(): List<TransactionEntity> =
            transactions.sortedBy { it.id }

        override suspend fun getAllCustomCategories(): List<CustomCategoryEntity> =
            customCategoriesFlow.value

        override suspend fun getAllSettings(): List<SettingEntity> =
            settingsFlow.value.map { (k, v) -> SettingEntity(k, v) }

        override suspend fun getAllUnparsed(): List<UnparsedSmsEntity> =
            unparsedFlow.value

        override suspend fun deleteAllCustomCategories() {
            customCategoriesFlow.value = emptyList()
        }

        override suspend fun deleteAllSettings() {
            settingsFlow.value = emptyMap()
        }

        override suspend fun insertTransactions(transactions: List<TransactionEntity>) {
            transactions.forEach { insertTransaction(it) }
        }

        override suspend fun insertCustomCategories(categories: List<CustomCategoryEntity>) {
            customCategoriesFlow.value = customCategoriesFlow.value + categories
        }

        override suspend fun insertSettings(settings: List<SettingEntity>) {
            settings.forEach { insertSetting(it) }
        }

        override suspend fun insertUnparsedList(items: List<UnparsedSmsEntity>) {
            unparsedFlow.value = unparsedFlow.value + items
        }

        // Slice 7 splits (unused by these tests, in-memory only)
        private val splitsFlow = MutableStateFlow<List<SplitEntity>>(emptyList())
        private val sharesFlow = MutableStateFlow<List<SplitShareEntity>>(emptyList())
        private var nextSplitId = 1L
        private var nextShareId = 1L

        override fun observeSplits(): Flow<List<SplitEntity>> = splitsFlow
        override fun observeSplitShares(): Flow<List<SplitShareEntity>> = sharesFlow

        override suspend fun insertSplit(split: SplitEntity): Long {
            val id = if (split.id == 0L) nextSplitId++ else split.id
            splitsFlow.value = splitsFlow.value + split.copy(id = id)
            return id
        }

        override suspend fun insertSplitShares(shares: List<SplitShareEntity>) {
            sharesFlow.value = sharesFlow.value + shares.map {
                if (it.id == 0L) it.copy(id = nextShareId++) else it
            }
        }

        override suspend fun setShareSettled(id: Long, settled: Boolean) {
            sharesFlow.value = sharesFlow.value.map {
                if (it.id == id) it.copy(settled = settled) else it
            }
        }

        override suspend fun deleteSharesOfSplit(splitId: Long) {
            sharesFlow.value = sharesFlow.value.filter { it.splitId != splitId }
        }

        override suspend fun deleteSplit(id: Long) {
            splitsFlow.value = splitsFlow.value.filter { it.id != id }
        }

        override suspend fun getAllSplits(): List<SplitEntity> = splitsFlow.value
        override suspend fun getAllSplitShares(): List<SplitShareEntity> = sharesFlow.value

        override suspend fun deleteAllSplitShares() { sharesFlow.value = emptyList() }
        override suspend fun deleteAllSplits() { splitsFlow.value = emptyList() }

        override suspend fun insertSplits(splits: List<SplitEntity>) {
            splits.forEach { insertSplit(it) }
        }
    }

    private val now = 1_700_000_000_000L

    private fun repository(): Pair<FakeDao, TraceRepository> {
        val dao = FakeDao()
        return dao to TraceRepository(dao)
    }

    @Test
    fun `same UTR twice merges into one visible transaction`() = runBlocking {
        val (dao, repo) = repository()
        val bankSms = "Rs.250.00 debited from a/c **1234 on 12-12-26 to VPA swiggy@okhdfc. " +
            "UPI Ref No 345612345678."
        val gpaySms = "Rs.250.00 paid to SWIGGY via UPI. UPI Ref No 345612345678."
        assertTrue(repo.ingestSms("AD-HDFCBK", bankSms, now) is IngestResult.Imported)
        val second = repo.ingestSms("BP-GPAY", gpaySms, now + 2 * 60 * 1000L)
        assertTrue(second is IngestResult.Merged)
        assertEquals(1, dao.visible.size)
        assertEquals(1, dao.visible.first().mergedCount)
        assertEquals(2, dao.transactions.size) // raw duplicate kept, linked
    }

    @Test
    fun `same amount and merchant within 10 minutes merges without UTR`() = runBlocking {
        val (dao, repo) = repository()
        val sms = "Rs.250.00 debited from a/c **1234 to VPA swiggy@okhdfc"
        repo.ingestSms("AD-HDFCBK", sms, now)
        val second = repo.ingestSms("AD-HDFCBK", sms, now + 5 * 60 * 1000L)
        assertTrue(second is IngestResult.Merged)
        assertEquals(1, dao.visible.size)
    }

    @Test
    fun `same amount and merchant an hour apart stays two transactions`() = runBlocking {
        val (dao, repo) = repository()
        val sms = "Rs.250.00 debited from a/c **1234 to VPA swiggy@okhdfc"
        repo.ingestSms("AD-HDFCBK", sms, now)
        val second = repo.ingestSms("AD-HDFCBK", sms, now + 60 * 60 * 1000L)
        assertTrue(second is IngestResult.Imported)
        assertEquals(2, dao.visible.size)
    }

    @Test
    fun `OTP from known sender is ignored and stores nothing`() = runBlocking {
        val (dao, repo) = repository()
        val result = repo.ingestSms(
            "AD-HDFCBK",
            "123456 is your OTP for transaction of Rs.250 at SWIGGY. Do not share it.",
            now
        )
        assertEquals(IngestResult.Ignored, result)
        assertTrue(dao.transactions.isEmpty())
        assertTrue(dao.unparsed.isEmpty())
    }

    @Test
    fun `parseable SMS from unknown sender goes to review`() = runBlocking {
        val (dao, repo) = repository()
        val result = repo.ingestSms(
            "VM-RANDOM",
            "Rs.250.00 debited from a/c **1234 to VPA swiggy@okhdfc. " +
                "UPI Ref No 345612345678.",
            now
        )
        assertTrue(result is IngestResult.NeedsReview)
        assertTrue(dao.transactions.isEmpty())
    }

    @Test
    fun `unparsable transaction-like SMS goes to the review queue`() = runBlocking {
        val (dao, repo) = repository()
        val result = repo.ingestSms("AD-HDFCBK", "INR 250.00 debit to SWIGGY", now)
        assertTrue(result is IngestResult.NeedsReview)
        assertTrue(dao.transactions.isEmpty())
        assertEquals(1, dao.unparsed.size)
        assertEquals("PENDING", dao.unparsed.first().status)
    }

    @Test
    fun `refund SMS creates a REFUND transaction`() = runBlocking {
        val (dao, repo) = repository()
        val result = repo.ingestSms(
            "AD-HDFCBK",
            "Rs.499.00 refunded to your A/c XX1234 from AMAZON on 13-12-26. " +
                "UTR 445566778899",
            now
        )
        assertTrue(result is IngestResult.Imported)
        assertEquals(Direction.REFUND.name, dao.visible.first().direction)
    }

    @Test
    fun `unmerge restores the hidden duplicate`() = runBlocking {
        val (dao, repo) = repository()
        val sms = "Rs.250.00 debited from a/c **1234 to VPA swiggy@okhdfc"
        repo.ingestSms("AD-HDFCBK", sms, now)
        repo.ingestSms("AD-HDFCBK", sms, now + 5 * 60 * 1000L)
        assertEquals(1, dao.visible.size)
        val kept = dao.visible.first()
        repo.unmerge(kept.id)
        assertEquals(2, dao.visible.size)
        assertEquals(0, dao.visible.first { it.id == kept.id }.mergedCount)
    }

    @Test
    fun `backup export then restore replaces all data`() = runBlocking {
        val (dao, repo) = repository()
        repo.addTransaction(
            TransactionEntity(
                amountPaise = 25000, merchant = "Swiggy", category = "Food",
                direction = "DEBIT", timestampMillis = now
            )
        )
        repo.setMonthlyBudgetPaise(1000000)
        repo.addCustomCategory("Hostel")
        val backup = repo.exportBackupData()
        assertEquals(1, backup.transactions.size)
        assertEquals("1000000", backup.settings["monthly_budget_paise"])

        // Wipe, add something else, then restore the backup over it.
        repo.clearAllTransactions()
        repo.addTransaction(
            TransactionEntity(
                amountPaise = 99900, merchant = "Other", category = "Other",
                direction = "DEBIT", timestampMillis = now
            )
        )
        repo.restoreBackupData(backup)
        assertEquals(1, dao.visible.size)
        assertEquals("Swiggy", dao.visible.first().merchant)
        assertEquals("1000000", dao.getSetting("monthly_budget_paise"))
        assertEquals(listOf("Hostel"), dao.getAllCustomCategories().map { it.name })
    }

    @Test
    fun `mergeInto preserves NOTIFICATION source on unmerge`() = runBlocking {
        val (dao, repo) = repository()
        repo.ingestSms(
            "AD-HDFCBK",
            "Rs.250.00 debited from A/c XX1234 to SWIGGY Ref 701122334499",
            now
        )
        repo.ingestNotification(
            "com.google.android.apps.nbu.paisa.user",
            "Paid Swiggy",
            "Paid ₹250.00 to Swiggy UPI Ref 701122334499",
            now + 1000L
        )
        assertEquals(1, dao.visible.size)
        repo.unmerge(dao.visible.first().id)
        assertEquals(2, dao.visible.size)
        assertTrue(dao.visible.any { it.source == "NOTIFICATION" })
    }

    @Test
    fun `rememberMerchantCategory leaves existing history intact unless applyToExisting is true`() = runBlocking {
        val (dao, repo) = repository()
        repo.addTransaction(
            TransactionEntity(
                amountPaise = 100000, merchant = "Amazon", category = "Shopping",
                direction = "DEBIT", timestampMillis = now
            )
        )
        repo.rememberMerchantCategory("Amazon", "Groceries", applyToExisting = false)
        assertEquals("Shopping", dao.visible.first().category)
        repo.rememberMerchantCategory("Amazon", "Groceries", applyToExisting = true)
        assertEquals("Groceries", dao.visible.first().category)
    }

    @Test
    fun `custom categories can be renamed and deleted with transaction reassignment`() = runBlocking {
        val (dao, repo) = repository()
        repo.addCustomCategory("Pets")
        repo.addTransaction(
            TransactionEntity(
                amountPaise = 50000, merchant = "Vet Clinic", category = "Pets",
                direction = "DEBIT", timestampMillis = now
            )
        )
        repo.renameCustomCategory("Pets", "Pet Care")
        assertEquals("Pet Care", dao.visible.first().category)
        repo.deleteCustomCategory("Pet Care")
        assertEquals("Uncategorised", dao.visible.first().category)
    }

    @Test
    fun `deleting merged parent and purging children leaves zero orphaned rows in backup`() = runBlocking {
        val (dao, repo) = repository()
        val sms = "Rs.250.00 debited from A/c XX1234 to SWIGGY Ref 701122335500"
        repo.ingestSms("AD-HDFCBK", sms, now)
        repo.ingestSms("AD-HDFCBK", sms, now + 1000L)
        assertEquals(2, dao.transactions.size)
        val parent = dao.visible.first()
        repo.deleteTransaction(parent)
        assertEquals(0, repo.exportBackupData().transactions.size)
        assertTrue(dao.transactions.isEmpty())
    }

    @Test
    fun `concurrent or repeated Gmail alerts for Slice credit count once with sender name`() = runBlocking {
        val (dao, repo) = repository()
        repo.setEmailNotificationsEnabled(true)
        val title = "slice Your UPI credit transactions on 01-January-2027"
        val body = """
            Hi Sanjay,
            You have received ₹210 via UPI in your slice bank account xx0111.
            Avl. Bal. ₹1,197.49
            Transaction date
            01-Jan-27
            From
            Ms ESAIVANI S
            RRN
            736705263885
            Best,
            Team slice
            Digital safety tips
        """.trimIndent()
        val first = repo.ingestNotification("com.google.android.gm", title, body, now)
        val second = repo.ingestNotification("com.google.android.gm", title, body, now + 2_500L)
        assertTrue(first is IngestResult.Imported)
        assertTrue(second is IngestResult.Merged)
        assertEquals(1, dao.visible.size)
        assertEquals("Ms Esaivani S", dao.visible.first().merchant)
        assertEquals("736705263885", dao.visible.first().utr)
    }

    @Test
    fun `existing unknown duplicate rows cleanup and enrich on upgrade`() = runBlocking {
        val (dao, repo) = repository()
        val body = "slice Your UPI credit transactions on 01-January-2027\n" +
            "You have received ₹210 via UPI in your slice bank account xx0111.\n" +
            "Avl. Bal. ₹1,197.49\nFrom\nMs ESAIVANI S\nRRN\n736705263885"
        repo.addTransaction(
            TransactionEntity(
                amountPaise = 21000L, merchant = "(unknown)", category = "Transfers",
                direction = "CREDIT", timestampMillis = now, source = "NOTIFICATION",
                sourceSender = "com.google.android.gm", sourceBody = body
            )
        )
        repo.addTransaction(
            TransactionEntity(
                amountPaise = 21000L, merchant = "(unknown)", category = "Transfers",
                direction = "CREDIT", timestampMillis = now + 1500L, source = "NOTIFICATION",
                sourceSender = "com.google.android.gm", sourceBody = body
            )
        )
        repo.cleanupPromoAndActivationRows()
        repo.cleanupExactDuplicates()
        assertEquals(1, dao.visible.size)
        assertEquals("Ms Esaivani S", dao.visible.first().merchant)
        assertEquals("736705263885", dao.visible.first().utr)
    }
}
