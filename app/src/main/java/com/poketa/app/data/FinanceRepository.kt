package com.poketa.app.data

import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import com.poketa.app.cognitive.memory.MemoryEngine
import com.poketa.app.core.finance.AmountValidation
import com.poketa.app.core.finance.FinanceCore
import com.poketa.app.core.finance.MoneyRules
import com.poketa.app.core.model.AccountEntity
import com.poketa.app.core.model.BillEntity
import com.poketa.app.core.model.BillOccurrenceEntity
import com.poketa.app.core.model.BillRecurrence
import com.poketa.app.core.model.BillStatus
import com.poketa.app.core.model.BudgetEntity
import com.poketa.app.core.model.CategoryEntity
import com.poketa.app.core.model.CategoryKind
import com.poketa.app.core.model.GoalContributionEntity
import com.poketa.app.core.model.GoalStatus
import com.poketa.app.core.model.InsightEntity
import com.poketa.app.core.model.SavingsGoalEntity
import com.poketa.app.core.model.TransactionEntity
import com.poketa.app.core.model.TransactionType
import com.poketa.app.core.util.DateFormats
import com.poketa.app.core.util.OpResult
import com.poketa.app.data.local.PoketaDatabase
import com.poketa.app.data.prefs.UserPreferences
import com.poketa.app.proactive.detection.InsightService
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

class FinanceRepository(
    private val db: PoketaDatabase,
    private val prefs: UserPreferences,
    private val memoryEngine: MemoryEngine,
    private val insightService: InsightService
) {
    private val accountDao = db.accountDao()
    private val categoryDao = db.categoryDao()
    private val txDao = db.transactionDao()
    private val budgetDao = db.budgetDao()
    private val savingsDao = db.savingsDao()
    private val billDao = db.billDao()
    private val insightDao = db.insightDao()

    private fun today(): LocalDate = LocalDate.now(DateFormats.DEFAULT_ZONE)

    fun observeAccount(): Flow<AccountEntity?> = accountDao.observe()
    fun observeCategories(): Flow<List<CategoryEntity>> = categoryDao.observeAll()
    fun observeTransactions(): Flow<List<TransactionEntity>> = txDao.observeAll()
    fun observeBudgets(): Flow<List<BudgetEntity>> = budgetDao.observeAll()
    fun observeGoals(): Flow<List<SavingsGoalEntity>> = savingsDao.observeGoals()
    fun observeContributions(): Flow<List<GoalContributionEntity>> = savingsDao.observeAllContributions()
    fun observeBills(): Flow<List<BillEntity>> = billDao.observeBills()
    fun observeOccurrences(): Flow<List<BillOccurrenceEntity>> = billDao.observeOccurrences()
    fun observeInsights(): Flow<List<InsightEntity>> = insightDao.observeActive()

    suspend fun ensureSeeded() {
        if (categoryDao.count() == 0) {
            val defaults = listOf(
                Triple("Makan & Minum", CategoryKind.EXPENSE, "food"),
                Triple("Transportasi", CategoryKind.EXPENSE, "transport"),
                Triple("Belanja", CategoryKind.EXPENSE, "shopping"),
                Triple("Tagihan & Utilitas", CategoryKind.EXPENSE, "bill"),
                Triple("Hiburan", CategoryKind.EXPENSE, "entertainment"),
                Triple("Kesehatan", CategoryKind.EXPENSE, "health"),
                Triple("Pendidikan", CategoryKind.EXPENSE, "education"),
                Triple("Tabungan", CategoryKind.EXPENSE, "savings"),
                Triple("Lainnya", CategoryKind.EXPENSE, "more"),
                Triple("Gaji", CategoryKind.INCOME, "salary"),
                Triple("Bonus", CategoryKind.INCOME, "bonus"),
                Triple("Hadiah", CategoryKind.INCOME, "gift"),
                Triple("Lainnya", CategoryKind.INCOME, "more")
            ).map { (name, kind, icon) ->
                CategoryEntity(name = name, kind = kind, iconKey = icon, isDefault = true)
            }
            categoryDao.insertAll(defaults)
        }
        if (accountDao.get() == null) {
            accountDao.upsert(AccountEntity(id = AccountEntity.PRIMARY_ACCOUNT_ID, name = "Dompet Utama", openingBalance = 0L))
        }
        memoryEngine.ensureDefaults()
    }

    private fun amountError(validation: AmountValidation, allowZero: Boolean = false): String? = when (validation) {
        AmountValidation.VALID -> null
        AmountValidation.ZERO -> if (allowZero) null else "Nominal harus lebih dari Rp 0"
        AmountValidation.NEGATIVE -> "Nominal tidak boleh negatif"
        AmountValidation.TOO_LARGE -> "Nominal melebihi batas maksimum ${MoneyRules.MAX_AMOUNT}"
    }

    private fun dateError(date: LocalDate): String? =
        if (MoneyRules.isValidFinancialDate(date, today())) null else "Tanggal tidak valid"

    private fun cleanText(value: String?, maxLength: Int = 200): String? =
        value?.trim()?.takeIf { it.isNotEmpty() }?.take(maxLength)

    private suspend fun fallbackExpenseCategory(preferredNames: List<String>): CategoryEntity? {
        val expense = categoryDao.getByKind(CategoryKind.EXPENSE)
        for (name in preferredNames) {
            expense.firstOrNull { it.name == name }?.let { return it }
        }
        return expense.firstOrNull()
    }

    suspend fun setOpeningBalance(amount: Long): OpResult<Unit> {
        amountError(MoneyRules.validateAmount(amount), allowZero = true)?.let { return OpResult.Failure(it) }
        val existing = accountDao.get() ?: AccountEntity(id = AccountEntity.PRIMARY_ACCOUNT_ID)
        accountDao.upsert(existing.copy(openingBalance = amount))
        memoryEngine.recordOpeningBalance(existing.name, amount)
        return OpResult.Success(Unit)
    }

    suspend fun addCategory(name: String, kind: CategoryKind, iconKey: String = "category"): OpResult<Long> {
        val clean = name.trim()
        if (clean.isEmpty()) return OpResult.Failure("Nama kategori tidak boleh kosong")
        if (clean.length > 40) return OpResult.Failure("Nama kategori maksimal 40 karakter")
        return try {
            val id = categoryDao.insert(
                CategoryEntity(name = clean, kind = kind, iconKey = iconKey, isDefault = false)
            )
            OpResult.Success(id)
        } catch (e: SQLiteConstraintException) {
            OpResult.Failure("Kategori dengan nama itu sudah ada")
        }
    }

    suspend fun deleteCategory(category: CategoryEntity): OpResult<Unit> {
        if (category.isDefault) {
            return OpResult.Failure("Kategori bawaan tidak dapat dihapus")
        }
        categoryDao.delete(category)
        return OpResult.Success(Unit)
    }

    suspend fun addTransaction(
        type: TransactionType,
        amount: Long,
        categoryId: Long?,
        date: LocalDate,
        description: String?,
        idempotencyKey: String = UUID.randomUUID().toString()
    ): OpResult<Long> {
        amountError(MoneyRules.validateAmount(amount))?.let { return OpResult.Failure(it) }
        dateError(date)?.let { return OpResult.Failure(it) }
        val category = categoryId?.let { categoryDao.getById(it) }
            ?: return OpResult.Failure("Pilih kategori terlebih dahulu")
        val expectedKind = if (type == TransactionType.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE
        if (category.kind != expectedKind) {
            return OpResult.Failure(
                if (expectedKind == CategoryKind.INCOME) {
                    "Transaksi pemasukan harus memakai kategori pemasukan"
                } else {
                    "Transaksi pengeluaran dan pengembalian dana harus memakai kategori pengeluaran"
                }
            )
        }
        txDao.getByIdempotencyKey(idempotencyKey)?.let { return OpResult.Success(it.id) }
        return try {
            val id = txDao.insert(
                TransactionEntity(
                    type = type,
                    amount = amount,
                    categoryId = category.id,
                    date = date,
                    description = cleanText(description),
                    idempotencyKey = idempotencyKey
                )
            )
            OpResult.Success(id)
        } catch (e: SQLiteConstraintException) {
            txDao.getByIdempotencyKey(idempotencyKey)?.let { OpResult.Success(it.id) }
                ?: OpResult.Failure("Transaksi gagal disimpan karena konflik data")
        }
    }

    suspend fun updateTransaction(
        transactionId: Long,
        type: TransactionType,
        amount: Long,
        categoryId: Long?,
        date: LocalDate,
        description: String?
    ): OpResult<Unit> {
        val existing = txDao.getById(transactionId) ?: return OpResult.Failure("Transaksi tidak ditemukan")
        if (existing.billOccurrenceId != null) {
            return OpResult.Failure("Transaksi pembayaran tagihan tidak dapat diedit")
        }
        amountError(MoneyRules.validateAmount(amount))?.let { return OpResult.Failure(it) }
        dateError(date)?.let { return OpResult.Failure(it) }
        val category = categoryId?.let { categoryDao.getById(it) }
            ?: return OpResult.Failure("Pilih kategori terlebih dahulu")
        val expectedKind = if (type == TransactionType.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE
        if (category.kind != expectedKind) return OpResult.Failure("Kategori tidak sesuai dengan jenis transaksi")
        txDao.update(
            existing.copy(
                type = type,
                amount = amount,
                categoryId = category.id,
                date = date,
                description = cleanText(description)
            )
        )
        return OpResult.Success(Unit)
    }

    suspend fun deleteTransaction(transactionId: Long): OpResult<Unit> {
        val existing = txDao.getById(transactionId) ?: return OpResult.Success(Unit)
        if (existing.billOccurrenceId != null) {
            return OpResult.Failure("Transaksi pembayaran tagihan tidak dapat dihapus")
        }
        txDao.delete(existing)
        return OpResult.Success(Unit)
    }

    suspend fun saveBudget(categoryId: Long, limitAmount: Long, year: Int, month: Int): OpResult<Long> {
        val today = today()
        if (year < MoneyRules.MIN_VALID_YEAR || year > today.year + 10 || month !in 1..12) {
            return OpResult.Failure("Periode anggaran tidak valid")
        }
        amountError(MoneyRules.validateAmount(limitAmount), allowZero = true)?.let { return OpResult.Failure(it) }
        val category = categoryDao.getById(categoryId) ?: return OpResult.Failure("Kategori tidak ditemukan")
        if (category.kind != CategoryKind.EXPENSE) {
            return OpResult.Failure("Anggaran hanya untuk kategori pengeluaran")
        }
        val existing = budgetDao.getForCategoryPeriod(categoryId, year, month)
        val budget = if (existing != null) {
            val updated = existing.copy(limitAmount = limitAmount, updatedAt = Instant.now())
            budgetDao.update(updated)
            updated
        } else {
            val created = BudgetEntity(
                categoryId = categoryId,
                limitAmount = limitAmount,
                periodYear = year,
                periodMonth = month
            )
            created.copy(id = budgetDao.insert(created))
        }
        memoryEngine.recordBudgetSet(budget, category.name)
        return OpResult.Success(budget.id)
    }

    suspend fun deleteBudget(budgetId: Long): OpResult<Unit> {
        val budget = budgetDao.getById(budgetId) ?: return OpResult.Success(Unit)
        budgetDao.deleteById(budgetId)
        memoryEngine.recordBudgetRemoved(budget.categoryId)
        return OpResult.Success(Unit)
    }

    suspend fun saveGoal(
        goalId: Long?,
        name: String,
        targetAmount: Long,
        targetDate: LocalDate?,
        colorKey: String = "lime"
    ): OpResult<Long> {
        val clean = name.trim()
        if (clean.isEmpty()) return OpResult.Failure("Nama target tidak boleh kosong")
        if (clean.length > 60) return OpResult.Failure("Nama target maksimal 60 karakter")
        amountError(MoneyRules.validateAmount(targetAmount))?.let { return OpResult.Failure(it) }
        if (targetDate != null) {
            dateError(targetDate)?.let { return OpResult.Failure(it) }
            if (targetDate.isBefore(today())) return OpResult.Failure("Tanggal target tidak boleh di masa lalu")
        }
        val now = Instant.now()
        val goal = if (goalId != null) {
            val existing = savingsDao.getGoal(goalId) ?: return OpResult.Failure("Target tidak ditemukan")
            val updated = existing.copy(
                name = clean,
                targetAmount = targetAmount,
                targetDate = targetDate,
                colorKey = colorKey
            )
            savingsDao.updateGoal(updated)
            updated
        } else {
            val created = SavingsGoalEntity(
                name = clean,
                targetAmount = targetAmount,
                targetDate = targetDate,
                colorKey = colorKey,
                createdAt = now
            )
            created.copy(id = savingsDao.insertGoal(created))
        }
        memoryEngine.recordGoalCreated(goal)
        return OpResult.Success(goal.id)
    }

    suspend fun deleteGoal(goalId: Long): OpResult<Unit> {
        savingsDao.getGoal(goalId) ?: return OpResult.Success(Unit)
        savingsDao.deleteGoal(goalId)
        memoryEngine.recordGoalRemoved(goalId)
        return OpResult.Success(Unit)
    }

    suspend fun addContribution(
        goalId: Long,
        amount: Long,
        date: LocalDate,
        note: String?,
        linkToExpense: Boolean,
        categoryId: Long? = null,
        idempotencyKey: String = UUID.randomUUID().toString()
    ): OpResult<Long> {
        amountError(MoneyRules.validateAmount(amount))?.let { return OpResult.Failure(it) }
        dateError(date)?.let { return OpResult.Failure(it) }
        val goal = savingsDao.getGoal(goalId) ?: return OpResult.Failure("Target tidak ditemukan")
        if (goal.status != GoalStatus.ACTIVE) return OpResult.Failure("Target ini sudah tidak aktif")
        savingsDao.getContributionByKey(idempotencyKey)?.let { return OpResult.Success(it.id) }

        var completedNow = false
        val contributionId = try {
            db.withTransaction {
                var linkedTxId: Long? = null
                if (linkToExpense) {
                    val category = categoryId?.let { categoryDao.getById(it) }
                    if (category != null && category.kind != CategoryKind.EXPENSE) {
                        throw IllegalArgumentException("Kategori kontribusi harus kategori pengeluaran")
                    }
                    val chosen = category ?: fallbackExpenseCategory(listOf("Tabungan"))
                        ?: throw IllegalArgumentException("Buat kategori pengeluaran terlebih dahulu")
                    val txKey = "goal-tx:$idempotencyKey"
                    val existingTx = txDao.getByIdempotencyKey(txKey)
                    linkedTxId = existingTx?.id ?: txDao.insert(
                        TransactionEntity(
                            type = TransactionType.EXPENSE,
                            amount = amount,
                            categoryId = chosen.id,
                            date = date,
                            description = "Kontribusi tabungan: ${goal.name}",
                            idempotencyKey = txKey
                        )
                    )
                }
                val contrib = GoalContributionEntity(
                    goalId = goalId,
                    amount = amount,
                    date = date,
                    note = cleanText(note),
                    linkedTransactionId = linkedTxId,
                    idempotencyKey = idempotencyKey
                )
                val id = savingsDao.insertContribution(contrib)
                val all = savingsDao.getContributions(goalId)
                val progress = FinanceCore.savingsProgress(goal, all)
                if (progress.isCompleted && goal.status == GoalStatus.ACTIVE) {
                    savingsDao.updateGoal(goal.copy(status = GoalStatus.COMPLETED, completedAt = Instant.now()))
                    completedNow = true
                }
                id
            }
        } catch (e: IllegalArgumentException) {
            return OpResult.Failure(e.message ?: "Kontribusi tidak valid")
        } catch (e: SQLiteConstraintException) {
            savingsDao.getContributionByKey(idempotencyKey)?.let { return OpResult.Success(it.id) }
            return OpResult.Failure("Kontribusi gagal disimpan karena konflik data")
        }
        if (completedNow) {
            memoryEngine.recordGoalCompleted(goal, date)
        }
        return OpResult.Success(contributionId)
    }

    suspend fun deleteContribution(contributionId: Long): OpResult<Unit> {
        val contribution = savingsDao.getContribution(contributionId) ?: return OpResult.Success(Unit)
        val goal = savingsDao.getGoal(contribution.goalId)
        db.withTransaction {
            contribution.linkedTransactionId?.let { txId ->
                val tx = txDao.getById(txId)
                if (tx != null && tx.billOccurrenceId == null) txDao.delete(tx)
            }
            savingsDao.deleteContribution(contributionId)
            if (goal != null && goal.status == GoalStatus.COMPLETED) {
                val remaining = savingsDao.getContributions(goal.id).filter { it.id != contribution.id }
                val progress = FinanceCore.savingsProgress(goal, remaining)
                if (!progress.isCompleted) {
                    savingsDao.updateGoal(goal.copy(status = GoalStatus.ACTIVE, completedAt = null))
                }
            }
        }
        return OpResult.Success(Unit)
    }

    private suspend fun regenerateOccurrences(bill: BillEntity, today: LocalDate) {
        if (!bill.isActive) return
        billDao.deleteOpenOccurrencesFrom(
            bill.id,
            today,
            (FinanceCore.UNPAID_BILL_STATUSES + BillStatus.CANCELLED).toList()
        )
        val through = when (bill.recurrence) {
            BillRecurrence.ONCE -> if (bill.startDate.isAfter(today.plusMonths(3))) bill.startDate else today.plusMonths(3)
            BillRecurrence.YEARLY -> today.plusYears(1)
            else -> today.plusMonths(3)
        }
        val plan = FinanceCore.occurrencePlan(bill, today.minusMonths(2), through)
        for (item in plan) {
            billDao.insertOccurrence(
                BillOccurrenceEntity(
                    billId = bill.id,
                    periodKey = item.periodKey,
                    dueDate = item.dueDate,
                    amount = item.amount
                )
            )
        }
    }

    suspend fun saveBill(
        billId: Long?,
        name: String,
        amount: Long,
        categoryId: Long?,
        recurrence: BillRecurrence,
        dueDayOfMonth: Int,
        startDate: LocalDate,
        endDate: LocalDate?
    ): OpResult<Long> {
        val clean = name.trim()
        if (clean.isEmpty()) return OpResult.Failure("Nama tagihan tidak boleh kosong")
        if (clean.length > 60) return OpResult.Failure("Nama tagihan maksimal 60 karakter")
        amountError(MoneyRules.validateAmount(amount))?.let { return OpResult.Failure(it) }
        dateError(startDate)?.let { return OpResult.Failure(it) }
        if (endDate != null) {
            dateError(endDate)?.let { return OpResult.Failure(it) }
            if (endDate.isBefore(startDate)) return OpResult.Failure("Tanggal berakhir tidak boleh sebelum tanggal mulai")
        }
        if (recurrence != BillRecurrence.ONCE && recurrence != BillRecurrence.WEEKLY && dueDayOfMonth !in 1..31) {
            return OpResult.Failure("Tanggal jatuh tempo harus 1 sampai 31")
        }
        if (categoryId != null) {
            val category = categoryDao.getById(categoryId) ?: return OpResult.Failure("Kategori tidak ditemukan")
            if (category.kind != CategoryKind.EXPENSE) {
                return OpResult.Failure("Tagihan harus memakai kategori pengeluaran")
            }
        }
        val now = Instant.now()
        val existing = billId?.let { billDao.getBill(it) ?: return OpResult.Failure("Tagihan tidak ditemukan") }
        val bill = if (existing != null) {
            val updated = existing.copy(
                name = clean,
                amount = amount,
                categoryId = categoryId,
                recurrence = recurrence,
                dueDayOfMonth = dueDayOfMonth.coerceIn(1, 31),
                startDate = startDate,
                endDate = endDate
            )
            billDao.updateBill(updated)
            updated
        } else {
            val created = BillEntity(
                name = clean,
                amount = amount,
                categoryId = categoryId,
                recurrence = recurrence,
                dueDayOfMonth = dueDayOfMonth.coerceIn(1, 31),
                startDate = startDate,
                endDate = endDate,
                createdAt = now,
                idempotencyKey = "bill:${UUID.randomUUID()}"
            )
            created.copy(id = billDao.insertBill(created))
        }
        regenerateOccurrences(bill, today())
        memoryEngine.recordBillCreated(bill)
        return OpResult.Success(bill.id)
    }

    suspend fun setBillActive(billId: Long, active: Boolean): OpResult<Unit> {
        val bill = billDao.getBill(billId) ?: return OpResult.Failure("Tagihan tidak ditemukan")
        if (bill.isActive == active) return OpResult.Success(Unit)
        val updated = bill.copy(isActive = active)
        billDao.updateBill(updated)
        if (active) {
            regenerateOccurrences(updated, today())
            memoryEngine.recordBillCreated(updated)
        } else {
            billDao.cancelFutureOccurrences(
                billId = billId,
                after = today().minusDays(1),
                cancelled = BillStatus.CANCELLED,
                openStatuses = FinanceCore.UNPAID_BILL_STATUSES.toList()
            )
            memoryEngine.recordBillCancelled(billId)
        }
        return OpResult.Success(Unit)
    }

    suspend fun deleteBill(billId: Long): OpResult<Unit> {
        val bill = billDao.getBill(billId) ?: return OpResult.Success(Unit)
        val occurrences = billDao.getOccurrencesForBill(billId)
        if (occurrences.any { it.transactionId != null }) {
            return OpResult.Failure("Tagihan yang memiliki pembayaran tercatat tidak dapat dihapus. Nonaktifkan saja.")
        }
        billDao.deleteBill(bill.id)
        memoryEngine.recordBillCancelled(billId)
        return OpResult.Success(Unit)
    }

    suspend fun markOccurrencePaid(
        occurrenceId: Long,
        paidDate: LocalDate = today(),
        categoryId: Long? = null,
        idempotencyKey: String = "bill-paid:$occurrenceId"
    ): OpResult<Long> {
        dateError(paidDate)?.let { return OpResult.Failure(it) }
        val occurrence = billDao.getOccurrenceById(occurrenceId)
            ?: return OpResult.Failure("Jadwal tagihan tidak ditemukan")
        if (occurrence.status == BillStatus.PAID) {
            val existingTx = occurrence.transactionId ?: txDao.getByOccurrence(occurrenceId)?.id
            return if (existingTx != null) {
                OpResult.Success(existingTx)
            } else {
                OpResult.Failure("Tagihan sudah ditandai lunas tetapi transaksi pembayarannya tidak ditemukan")
            }
        }
        if (occurrence.status == BillStatus.SKIPPED || occurrence.status == BillStatus.CANCELLED) {
            return OpResult.Failure("Jadwal tagihan ini sudah dilewati atau dibatalkan")
        }
        val bill = billDao.getBill(occurrence.billId) ?: return OpResult.Failure("Tagihan tidak ditemukan")
        if (!bill.isActive) return OpResult.Failure("Tagihan sudah dihentikan")
        val chosenCategory = categoryId?.let { categoryDao.getById(it) }
        if (chosenCategory != null && chosenCategory.kind != CategoryKind.EXPENSE) {
            return OpResult.Failure("Pembayaran tagihan harus memakai kategori pengeluaran")
        }
        val fallback = chosenCategory
            ?: bill.categoryId?.let { categoryDao.getById(it) }?.takeIf { it.kind == CategoryKind.EXPENSE }
            ?: fallbackExpenseCategory(listOf("Tagihan & Utilitas"))
            ?: return OpResult.Failure("Buat kategori pengeluaran terlebih dahulu")
        val now = Instant.now()
        val resultTxId = try {
            db.withTransaction {
                if (billDao.getOccurrenceById(occurrenceId)?.status == BillStatus.PAID) {
                    throw IllegalStateException("Tagihan sudah ditandai lunas")
                }
                val existingTx = txDao.getByIdempotencyKey(idempotencyKey)
                val txId = existingTx?.id ?: txDao.insert(
                    TransactionEntity(
                        type = TransactionType.EXPENSE,
                        amount = occurrence.amount,
                        categoryId = fallback.id,
                        date = paidDate,
                        createdAt = now,
                        description = "Pembayaran tagihan ${bill.name}",
                        idempotencyKey = idempotencyKey,
                        billOccurrenceId = occurrence.id
                    )
                )
                billDao.updateOccurrence(
                    occurrence.copy(status = BillStatus.PAID, transactionId = txId, paidAt = now)
                )
                txId
            }
        } catch (e: IllegalStateException) {
            return OpResult.Failure(e.message ?: "Tagihan tidak dapat dibayar")
        } catch (e: SQLiteConstraintException) {
            val current = billDao.getOccurrenceById(occurrenceId)
            current?.transactionId?.let { return OpResult.Success(it) }
            return OpResult.Failure("Pembayaran gagal dicatat karena konflik data")
        }
        memoryEngine.recordBillPaid(bill, occurrence, resultTxId, paidDate)
        return OpResult.Success(resultTxId)
    }

    suspend fun skipOccurrence(occurrenceId: Long): OpResult<Unit> {
        val occurrence = billDao.getOccurrenceById(occurrenceId)
            ?: return OpResult.Failure("Jadwal tagihan tidak ditemukan")
        if (occurrence.status !in FinanceCore.UNPAID_BILL_STATUSES) {
            return OpResult.Failure("Hanya tagihan yang belum lunas yang dapat dilewati")
        }
        billDao.updateOccurrence(occurrence.copy(status = BillStatus.SKIPPED))
        return OpResult.Success(Unit)
    }

    suspend fun refreshInsights(): Int {
        val created = insightService.refresh()
        prefs.setLastInsightScanEpochMillis(System.currentTimeMillis())
        return created
    }
}
