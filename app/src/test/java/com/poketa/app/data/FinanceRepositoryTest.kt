package com.poketa.app.data

import androidx.room.Room
import com.poketa.app.cognitive.memory.MemoryEngine
import com.poketa.app.core.finance.MoneyRules
import com.poketa.app.core.model.BillRecurrence
import com.poketa.app.core.model.BillStatus
import com.poketa.app.core.model.CategoryEntity
import com.poketa.app.core.model.CategoryKind
import com.poketa.app.core.model.GoalStatus
import com.poketa.app.core.model.MemoryPreferenceEntity
import com.poketa.app.core.model.MemoryState
import com.poketa.app.core.model.TransactionType
import com.poketa.app.core.util.DateFormats
import com.poketa.app.core.util.Money
import com.poketa.app.core.util.OpResult
import com.poketa.app.data.local.PoketaDatabase
import com.poketa.app.data.prefs.UserPreferences
import com.poketa.app.proactive.detection.InsightService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FinanceRepositoryTest {
    private lateinit var db: PoketaDatabase
    private lateinit var prefs: UserPreferences
    private lateinit var memoryEngine: MemoryEngine
    private lateinit var repo: FinanceRepository

    private val today: LocalDate
        get() = LocalDate.now(DateFormats.DEFAULT_ZONE)

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), PoketaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefs = UserPreferences(RuntimeEnvironment.getApplication())
        prefs.resetAll()
        memoryEngine = MemoryEngine(db)
        repo = FinanceRepository(db, prefs, memoryEngine, InsightService(db))
        repo.ensureSeeded()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun <T> OpResult<T>.successData(): T {
        assertTrue("Expected Success but was $this", this is OpResult.Success)
        return (this as OpResult.Success).data
    }

    private fun OpResult<*>.failureMessage(): String {
        assertTrue("Expected Failure but was $this", this is OpResult.Failure)
        return (this as OpResult.Failure).message
    }

    private suspend fun expenseCategory(name: String = "Makan & Minum"): CategoryEntity =
        db.categoryDao().getAll().first { it.kind == CategoryKind.EXPENSE && it.name == name }

    private suspend fun incomeCategory(): CategoryEntity =
        db.categoryDao().getByKind(CategoryKind.INCOME).first()

    @Test
    fun ensureSeeded_isIdempotentAndCreatesDefaults() = runBlocking {
        repo.ensureSeeded()
        repo.ensureSeeded()

        val categories = db.categoryDao().getAll()
        assertEquals(13, categories.size)
        assertEquals(9, categories.count { it.kind == CategoryKind.EXPENSE })
        assertEquals(4, categories.count { it.kind == CategoryKind.INCOME })
        assertTrue(categories.all { it.isDefault })
        val account = db.accountDao().get()
        assertNotNull(account)
        assertEquals("Dompet Utama", account!!.name)
        assertEquals(0L, account.openingBalance)
        assertEquals(MemoryPreferenceEntity(), db.memoryDao().getPreferences())
        assertEquals(0, memoryEngine.countMemories())
    }

    @Test
    fun setOpeningBalance_updatesExistingAccountWithTransactionsAndRecordsMemory() = runBlocking {
        val category = expenseCategory()
        val txId = repo.addTransaction(TransactionType.EXPENSE, 50_000L, category.id, today, "Makan").successData()

        repo.setOpeningBalance(1_000_000L).successData()
        assertEquals(1_000_000L, db.accountDao().get()!!.openingBalance)
        assertNotNull(db.transactionDao().getById(txId))
        val memory = db.memoryDao().getBySourceRef("account:opening_balance")!!
        assertTrue(memory.content.contains(Money.format(1_000_000L)))
        assertEquals(1, db.memoryDao().getEvidence(memory.id).size)

        repo.setOpeningBalance(2_000_000L).successData()
        assertEquals(2_000_000L, db.accountDao().get()!!.openingBalance)
        assertEquals(1, db.transactionDao().count())
        assertEquals(2, db.memoryDao().getEvidence(memory.id).size)
        assertTrue(db.memoryDao().getBySourceRef("account:opening_balance")!!.content.contains(Money.format(2_000_000L)))

        assertEquals("Nominal tidak boleh negatif", repo.setOpeningBalance(-1L).failureMessage())
        assertTrue(repo.setOpeningBalance(MoneyRules.MAX_AMOUNT + 1).failureMessage().contains("melebihi batas"))
        assertEquals(2_000_000L, db.accountDao().get()!!.openingBalance)
    }

    @Test
    fun addUpdateAndDeleteTransaction_validatesAndIsIdempotent() = runBlocking {
        val expense = expenseCategory()
        val income = incomeCategory()

        assertEquals("Nominal harus lebih dari Rp 0", repo.addTransaction(TransactionType.EXPENSE, 0L, expense.id, today, null).failureMessage())
        assertEquals("Nominal tidak boleh negatif", repo.addTransaction(TransactionType.EXPENSE, -5L, expense.id, today, null).failureMessage())
        assertEquals("Pilih kategori terlebih dahulu", repo.addTransaction(TransactionType.EXPENSE, 1_000L, null, today, null).failureMessage())
        assertTrue(repo.addTransaction(TransactionType.EXPENSE, 1_000L, income.id, today, null).failureMessage().contains("kategori pengeluaran"))
        assertTrue(repo.addTransaction(TransactionType.INCOME, 1_000L, expense.id, today, null).failureMessage().contains("kategori pemasukan"))
        assertEquals("Tanggal tidak valid", repo.addTransaction(TransactionType.EXPENSE, 1_000L, expense.id, LocalDate.of(1999, 12, 31), null).failureMessage())
        assertEquals("Tanggal tidak valid", repo.addTransaction(TransactionType.EXPENSE, 1_000L, expense.id, today.plusYears(11), null).failureMessage())

        val txId = repo.addTransaction(TransactionType.EXPENSE, 25_000L, expense.id, today, "  Kopi  ", "idem-1").successData()
        val saved = db.transactionDao().getById(txId)!!
        assertEquals("Kopi", saved.description)
        assertEquals(25_000L, saved.amount)
        assertEquals(OpResult.Success(txId), repo.addTransaction(TransactionType.EXPENSE, 99_000L, expense.id, today, "Lain", "idem-1"))
        assertEquals(1, db.transactionDao().count())

        repo.updateTransaction(txId, TransactionType.EXPENSE, 30_000L, expense.id, today, "  Kopi susu ").successData()
        val updated = db.transactionDao().getById(txId)!!
        assertEquals(30_000L, updated.amount)
        assertEquals("Kopi susu", updated.description)
        repo.updateTransaction(txId, TransactionType.INCOME, 30_000L, income.id, today, null).successData()
        assertEquals(TransactionType.INCOME, db.transactionDao().getById(txId)!!.type)

        assertEquals("Transaksi tidak ditemukan", repo.updateTransaction(9999L, TransactionType.EXPENSE, 1_000L, expense.id, today, null).failureMessage())
        assertEquals("Nominal harus lebih dari Rp 0", repo.updateTransaction(txId, TransactionType.EXPENSE, 0L, expense.id, today, null).failureMessage())
        assertEquals("Kategori tidak sesuai dengan jenis transaksi", repo.updateTransaction(txId, TransactionType.EXPENSE, 30_000L, income.id, today, null).failureMessage())

        repo.deleteTransaction(txId).successData()
        assertNull(db.transactionDao().getById(txId))
        repo.deleteTransaction(9999L).successData()
    }

    @Test
    fun saveBudget_upsertsPerPeriodAndDeleteMarksMemoryStale() = runBlocking {
        val expense = expenseCategory()
        val income = incomeCategory()
        val year = today.year
        val month = today.monthValue

        assertEquals("Anggaran hanya untuk kategori pengeluaran", repo.saveBudget(income.id, 100_000L, year, month).failureMessage())
        assertEquals("Periode anggaran tidak valid", repo.saveBudget(expense.id, 100_000L, year, 13).failureMessage())
        assertEquals("Nominal tidak boleh negatif", repo.saveBudget(expense.id, -1L, year, month).failureMessage())
        assertEquals("Kategori tidak ditemukan", repo.saveBudget(9999L, 100_000L, year, month).failureMessage())

        val budgetId = repo.saveBudget(expense.id, 1_000_000L, year, month).successData()
        assertEquals(1_000_000L, db.budgetDao().getById(budgetId)!!.limitAmount)
        val memory = db.memoryDao().getBySourceRef("budget:${expense.id}")!!
        assertTrue(memory.content.contains(Money.format(1_000_000L)))
        assertEquals(MemoryState.OBSERVED, memory.state)
        assertEquals(1, db.memoryDao().getEvidence(memory.id).size)

        val updatedId = repo.saveBudget(expense.id, 1_500_000L, year, month).successData()
        assertEquals(budgetId, updatedId)
        assertEquals(1, db.budgetDao().getAll().size)
        assertEquals(1_500_000L, db.budgetDao().getById(budgetId)!!.limitAmount)
        assertTrue(db.memoryDao().getBySourceRef("budget:${expense.id}")!!.content.contains(Money.format(1_500_000L)))
        assertEquals(2, db.memoryDao().getEvidence(memory.id).size)
        assertTrue(db.memoryDao().observeEventsFor(memory.id).first().any { it.eventType == "UPDATED" })

        repo.deleteBudget(budgetId).successData()
        assertNull(db.budgetDao().getById(budgetId))
        assertEquals(MemoryState.STALE, db.memoryDao().getBySourceRef("budget:${expense.id}")!!.state)
        assertTrue(db.memoryDao().observeEventsFor(memory.id).first().any { it.eventType == "STALE" })
        val eventCountAfterDelete = db.memoryDao().observeEventsFor(memory.id).first().size

        repo.deleteBudget(budgetId).successData()
        assertEquals(eventCountAfterDelete, db.memoryDao().observeEventsFor(memory.id).first().size)
    }

    @Test
    fun saveGoal_validatesUpdatesAndRecordsMemory() = runBlocking {
        assertEquals("Nama target tidak boleh kosong", repo.saveGoal(null, "   ", 1_000_000L, null).failureMessage())
        assertEquals("Nama target maksimal 60 karakter", repo.saveGoal(null, "a".repeat(61), 1_000_000L, null).failureMessage())
        assertEquals("Nominal harus lebih dari Rp 0", repo.saveGoal(null, "Dana", 0L, null).failureMessage())
        assertEquals("Tanggal target tidak boleh di masa lalu", repo.saveGoal(null, "Dana", 1_000_000L, today.minusDays(1)).failureMessage())
        assertEquals("Tanggal tidak valid", repo.saveGoal(null, "Dana", 1_000_000L, today.plusYears(11)).failureMessage())

        val goalId = repo.saveGoal(null, "  Dana Darurat  ", 10_000_000L, today.plusDays(30), "lime").successData()
        val goal = db.savingsDao().getGoal(goalId)!!
        assertEquals("Dana Darurat", goal.name)
        assertEquals(GoalStatus.ACTIVE, goal.status)
        val memory = db.memoryDao().getBySourceRef("goal:$goalId")!!
        assertTrue(memory.content.contains("Dana Darurat"))
        assertTrue(memory.content.contains(Money.format(10_000_000L)))
        assertEquals(MemoryState.OBSERVED, memory.state)

        repo.saveGoal(goalId, "Dana Darurat Keluarga", 12_000_000L, today.plusDays(60), "lime").successData()
        assertEquals("Dana Darurat Keluarga", db.savingsDao().getGoal(goalId)!!.name)
        assertTrue(db.memoryDao().getBySourceRef("goal:$goalId")!!.content.contains(Money.format(12_000_000L)))
        assertEquals(2, db.memoryDao().getEvidence(memory.id).size)
        assertEquals("Target tidak ditemukan", repo.saveGoal(9999L, "Dana", 1_000_000L, null).failureMessage())
    }

    @Test
    fun addContribution_linksExpenseCompletesGoalAndReopensOnDelete() = runBlocking {
        val goalId = repo.saveGoal(null, "Laptop", 150_000L, today.plusDays(30)).successData()

        val firstContributionId = repo.addContribution(goalId, 100_000L, today, "Tahap 1", linkToExpense = true, idempotencyKey = "c-1").successData()
        assertEquals(1, db.transactionDao().count())
        val firstContribution = db.savingsDao().getContribution(firstContributionId)!!
        assertNotNull(firstContribution.linkedTransactionId)
        val linkedTx = db.transactionDao().getById(firstContribution.linkedTransactionId!!)!!
        assertEquals(TransactionType.EXPENSE, linkedTx.type)
        assertEquals(100_000L, linkedTx.amount)
        assertEquals(expenseCategory("Tabungan").id, linkedTx.categoryId)
        assertEquals("Kontribusi tabungan: Laptop", linkedTx.description)
        assertEquals(GoalStatus.ACTIVE, db.savingsDao().getGoal(goalId)!!.status)

        assertEquals(OpResult.Success(firstContributionId), repo.addContribution(goalId, 200_000L, today, "Ulang", linkToExpense = true, idempotencyKey = "c-1"))
        assertEquals(1, db.transactionDao().count())
        assertEquals(100_000L, db.savingsDao().getContribution(firstContributionId)!!.amount)

        val secondContributionId = repo.addContribution(goalId, 50_000L, today, null, linkToExpense = false, idempotencyKey = "c-2").successData()
        assertEquals(1, db.transactionDao().count())
        val completed = db.savingsDao().getGoal(goalId)!!
        assertEquals(GoalStatus.COMPLETED, completed.status)
        assertNotNull(completed.completedAt)
        val completedMemory = db.memoryDao().getBySourceRef("goal-completed:$goalId")
        assertNotNull(completedMemory)
        assertTrue(completedMemory!!.content.contains("Laptop"))
        assertTrue(completedMemory.content.contains(Money.format(150_000L)))
        assertEquals("Target ini sudah tidak aktif", repo.addContribution(goalId, 10_000L, today, null, false, idempotencyKey = "c-3").failureMessage())

        repo.deleteContribution(secondContributionId).successData()
        val reopened = db.savingsDao().getGoal(goalId)!!
        assertEquals(GoalStatus.ACTIVE, reopened.status)
        assertNull(reopened.completedAt)
        assertEquals(1, db.transactionDao().count())

        repo.deleteContribution(firstContributionId).successData()
        assertEquals(0, db.transactionDao().count())
        assertTrue(db.savingsDao().getContributions(goalId).isEmpty())
        repo.deleteContribution(9999L).successData()

        assertEquals("Target tidak ditemukan", repo.addContribution(9999L, 10_000L, today, null, false).failureMessage())
        assertEquals("Nominal harus lebih dari Rp 0", repo.addContribution(goalId, 0L, today, null, false).failureMessage())
        assertEquals("Tanggal tidak valid", repo.addContribution(goalId, 10_000L, LocalDate.of(1999, 12, 31), null, false).failureMessage())
        val income = incomeCategory()
        assertEquals(
            "Kategori kontribusi harus kategori pengeluaran",
            repo.addContribution(goalId, 10_000L, today, null, linkToExpense = true, categoryId = income.id).failureMessage()
        )
        assertTrue(db.savingsDao().getContributions(goalId).isEmpty())
    }

    @Test
    fun deleteGoal_cascadesContributionsAndMarksMemoryStale() = runBlocking {
        val goalId = repo.saveGoal(null, "Sepeda", 500_000L, today.plusDays(10)).successData()
        repo.addContribution(goalId, 100_000L, today, null, linkToExpense = false, idempotencyKey = "goal-del-1").successData()
        assertEquals(1, db.savingsDao().getContributions(goalId).size)

        repo.deleteGoal(goalId).successData()
        assertNull(db.savingsDao().getGoal(goalId))
        assertTrue(db.savingsDao().getContributions(goalId).isEmpty())
        assertEquals(MemoryState.STALE, db.memoryDao().getBySourceRef("goal:$goalId")!!.state)
        repo.deleteGoal(goalId).successData()
    }

    @Test
    fun saveBill_validatesAndGeneratesOccurrences() = runBlocking {
        val expense = expenseCategory()
        val income = incomeCategory()
        val start = today.minusMonths(1)

        assertEquals("Nama tagihan tidak boleh kosong", repo.saveBill(null, "  ", 100_000L, expense.id, BillRecurrence.MONTHLY, 31, start, null).failureMessage())
        assertEquals("Nama tagihan maksimal 60 karakter", repo.saveBill(null, "a".repeat(61), 100_000L, expense.id, BillRecurrence.MONTHLY, 31, start, null).failureMessage())
        assertEquals("Nominal harus lebih dari Rp 0", repo.saveBill(null, "Listrik", 0L, expense.id, BillRecurrence.MONTHLY, 31, start, null).failureMessage())
        assertEquals("Tanggal tidak valid", repo.saveBill(null, "Listrik", 100_000L, expense.id, BillRecurrence.MONTHLY, 31, LocalDate.of(1999, 12, 31), null).failureMessage())
        assertEquals("Tanggal berakhir tidak boleh sebelum tanggal mulai", repo.saveBill(null, "Listrik", 100_000L, expense.id, BillRecurrence.MONTHLY, 31, start, start.minusDays(1)).failureMessage())
        assertEquals("Tanggal jatuh tempo harus 1 sampai 31", repo.saveBill(null, "Listrik", 100_000L, expense.id, BillRecurrence.MONTHLY, 0, start, null).failureMessage())
        assertEquals("Tagihan harus memakai kategori pengeluaran", repo.saveBill(null, "Listrik", 100_000L, income.id, BillRecurrence.MONTHLY, 31, start, null).failureMessage())
        assertEquals("Kategori tidak ditemukan", repo.saveBill(null, "Listrik", 100_000L, 9999L, BillRecurrence.MONTHLY, 31, start, null).failureMessage())
        assertEquals("Tagihan tidak ditemukan", repo.saveBill(9999L, "Listrik", 100_000L, expense.id, BillRecurrence.MONTHLY, 31, start, null).failureMessage())

        val billId = repo.saveBill(null, "Listrik", 300_000L, expense.id, BillRecurrence.MONTHLY, 31, start, null).successData()
        val bill = db.billDao().getBill(billId)!!
        assertEquals("Listrik", bill.name)
        assertEquals(300_000L, bill.amount)
        assertEquals(31, bill.dueDayOfMonth)
        assertTrue(bill.isActive)
        val memory = db.memoryDao().getBySourceRef("bill:$billId")!!
        assertTrue(memory.content.contains("Listrik"))
        assertTrue(memory.content.contains(Money.format(300_000L)))

        val occurrences = db.billDao().getOccurrencesForBill(billId)
        val currentMonth = YearMonth.from(today)
        assertTrue(occurrences.isNotEmpty())
        assertTrue(occurrences.all { it.billId == billId && it.amount == 300_000L && it.status == BillStatus.SCHEDULED })
        assertTrue(occurrences.any { YearMonth.from(it.dueDate) == currentMonth })
        assertTrue(occurrences.any { YearMonth.from(it.dueDate) == currentMonth.plusMonths(2) })
        assertTrue(occurrences.all { it.periodKey.startsWith("M:") })

        repo.saveBill(billId, "Listrik Rumah", 350_000L, expense.id, BillRecurrence.MONTHLY, 31, start, null).successData()
        val updated = db.billDao().getBill(billId)!!
        assertEquals("Listrik Rumah", updated.name)
        assertEquals(350_000L, updated.amount)
        val regenerated = db.billDao().getOccurrencesForBill(billId)
        assertTrue(regenerated.filter { it.dueDate >= today }.all { it.amount == 350_000L && it.status == BillStatus.SCHEDULED })
        assertTrue(regenerated.filter { it.dueDate >= today }.any { YearMonth.from(it.dueDate) == currentMonth })
        assertTrue(regenerated.filter { it.dueDate >= today }.any { YearMonth.from(it.dueDate) == currentMonth.plusMonths(2) })
    }

    @Test
    fun billPayment_protectsLinkedTransactionAndDeactivationCancelsFuture() = runBlocking {
        val expense = expenseCategory()
        val billId = repo.saveBill(null, "Internet", 300_000L, expense.id, BillRecurrence.MONTHLY, 31, today.minusMonths(1), null).successData()
        val currentMonth = YearMonth.from(today)
        val occurrences = db.billDao().getOccurrencesForBill(billId)
        val payable = occurrences.first { YearMonth.from(it.dueDate) == currentMonth.plusMonths(1) }
        val skippable = occurrences.first { YearMonth.from(it.dueDate) == currentMonth.plusMonths(2) }
        val cancelTarget = occurrences.first { YearMonth.from(it.dueDate) == currentMonth }

        val txId = repo.markOccurrencePaid(payable.id).successData()
        val paidOccurrence = db.billDao().getOccurrenceById(payable.id)!!
        assertEquals(BillStatus.PAID, paidOccurrence.status)
        assertEquals(txId, paidOccurrence.transactionId)
        assertNotNull(paidOccurrence.paidAt)
        val tx = db.transactionDao().getById(txId)!!
        assertEquals(TransactionType.EXPENSE, tx.type)
        assertEquals(300_000L, tx.amount)
        assertEquals(expense.id, tx.categoryId)
        assertEquals(payable.id, tx.billOccurrenceId)
        assertEquals("bill-paid:${payable.id}", tx.idempotencyKey)
        assertEquals(today, tx.date)
        assertTrue(tx.description!!.contains("Internet"))
        val paymentMemory = db.memoryDao().getBySourceRef("bill-paid:${payable.id}")!!
        assertTrue(paymentMemory.content.contains(Money.format(300_000L)))
        assertEquals(1, db.memoryDao().getEvidence(paymentMemory.id).size)
        val txCountAfterPayment = db.transactionDao().count()

        assertEquals(OpResult.Success(txId), repo.markOccurrencePaid(payable.id))
        assertEquals(txCountAfterPayment, db.transactionDao().count())
        assertEquals("Transaksi pembayaran tagihan tidak dapat diedit", repo.updateTransaction(txId, TransactionType.EXPENSE, 1_000L, expense.id, today, null).failureMessage())
        assertEquals("Transaksi pembayaran tagihan tidak dapat dihapus", repo.deleteTransaction(txId).failureMessage())
        assertTrue(repo.deleteBill(billId).failureMessage().contains("tidak dapat dihapus"))

        repo.skipOccurrence(skippable.id).successData()
        assertEquals(BillStatus.SKIPPED, db.billDao().getOccurrenceById(skippable.id)!!.status)
        assertTrue(repo.markOccurrencePaid(skippable.id).failureMessage().contains("sudah dilewati atau dibatalkan"))
        assertTrue(repo.skipOccurrence(payable.id).failureMessage().contains("Hanya tagihan yang belum lunas"))
        assertEquals("Jadwal tagihan tidak ditemukan", repo.markOccurrencePaid(9999L).failureMessage())
        val income = incomeCategory()
        assertTrue(repo.markOccurrencePaid(cancelTarget.id, categoryId = income.id).failureMessage().contains("kategori pengeluaran"))
        assertEquals("Tanggal tidak valid", repo.markOccurrencePaid(cancelTarget.id, paidDate = LocalDate.of(1999, 12, 31)).failureMessage())
        assertEquals(BillStatus.SCHEDULED, db.billDao().getOccurrenceById(cancelTarget.id)!!.status)

        repo.setBillActive(billId, false).successData()
        assertTrue(db.billDao().getBill(billId)!!.isActive.not())
        assertEquals(BillStatus.CANCELLED, db.billDao().getOccurrenceById(cancelTarget.id)!!.status)
        assertEquals(BillStatus.PAID, db.billDao().getOccurrenceById(payable.id)!!.status)
        assertEquals(BillStatus.SKIPPED, db.billDao().getOccurrenceById(skippable.id)!!.status)
        assertTrue(db.billDao().getOccurrencesForBill(billId).filter { it.dueDate >= today }.none { it.status == BillStatus.SCHEDULED })
        assertEquals(MemoryState.STALE, db.memoryDao().getBySourceRef("bill:$billId")!!.state)
        assertTrue(repo.markOccurrencePaid(cancelTarget.id).failureMessage().contains("sudah dilewati atau dibatalkan"))
        repo.setBillActive(billId, false).successData()

        repo.setBillActive(billId, true).successData()
        assertTrue(db.billDao().getBill(billId)!!.isActive)
        val reactivated = db.billDao().getOccurrencesForBill(billId)
        assertEquals(BillStatus.SCHEDULED, reactivated.first { YearMonth.from(it.dueDate) == currentMonth }.status)
        assertTrue(reactivated.none { it.status == BillStatus.CANCELLED })
        assertEquals(BillStatus.PAID, reactivated.first { it.id == payable.id }.status)
        assertEquals(BillStatus.SKIPPED, reactivated.first { it.id == skippable.id }.status)
        assertEquals(MemoryState.OBSERVED, db.memoryDao().getBySourceRef("bill:$billId")!!.state)
        val txIdAfterReactivation = repo.markOccurrencePaid(reactivated.first { YearMonth.from(it.dueDate) == currentMonth }.id).successData()
        assertTrue(txIdAfterReactivation > 0L)
        assertEquals(BillStatus.PAID, db.billDao().getOccurrenceById(reactivated.first { YearMonth.from(it.dueDate) == currentMonth }.id)!!.status)
    }

    @Test
    fun deleteBill_withoutPaymentRemovesOccurrencesAndMarksMemoryStale() = runBlocking {
        val expense = expenseCategory()
        val billId = repo.saveBill(null, "Air", 150_000L, expense.id, BillRecurrence.MONTHLY, 10, today.minusMonths(1), null).successData()
        assertTrue(db.billDao().getOccurrencesForBill(billId).isNotEmpty())

        repo.deleteBill(billId).successData()
        assertNull(db.billDao().getBill(billId))
        assertTrue(db.billDao().getOccurrencesForBill(billId).isEmpty())
        assertEquals(MemoryState.STALE, db.memoryDao().getBySourceRef("bill:$billId")!!.state)
        repo.deleteBill(billId).successData()
    }

    @Test
    fun refreshInsights_delegatesToServiceAndPersistsScanTimestamp() = runBlocking {
        val expense = expenseCategory()
        val budgetId = repo.saveBudget(expense.id, 100_000L, today.year, today.monthValue).successData()
        repo.addTransaction(TransactionType.EXPENSE, 120_000L, expense.id, today, "Belanja").successData()
        assertEquals(0L, prefs.current().lastInsightScanEpochMillis)

        assertEquals(1, repo.refreshInsights())
        val active = db.insightDao().getActive()
        assertEquals(1, active.size)
        assertEquals("budget-exceeded:$budgetId:${today.year}-${today.monthValue}", active.single().dedupKey)
        assertTrue(prefs.current().lastInsightScanEpochMillis > 0L)

        assertEquals(0, repo.refreshInsights())
        assertEquals(1, db.insightDao().getAll().size)
    }
}
