package com.poketa.app.data.backup

import com.poketa.app.core.finance.MoneyRules
import com.poketa.app.core.model.AccountEntity
import com.poketa.app.core.model.BillEntity
import com.poketa.app.core.model.BillOccurrenceEntity
import com.poketa.app.core.model.BillRecurrence
import com.poketa.app.core.model.BudgetEntity
import com.poketa.app.core.model.CategoryEntity
import com.poketa.app.core.model.CategoryKind
import com.poketa.app.core.model.GoalContributionEntity
import com.poketa.app.core.model.InsightEntity
import com.poketa.app.core.model.InsightKind
import com.poketa.app.core.model.InsightPriority
import com.poketa.app.core.model.MemoryEventEntity
import com.poketa.app.core.model.MemoryEvidenceEntity
import com.poketa.app.core.model.MemoryItemEntity
import com.poketa.app.core.model.MemoryProposalEntity
import com.poketa.app.core.model.MemoryRelationEntity
import com.poketa.app.core.model.MemorySummaryEntity
import com.poketa.app.core.model.MemorySourceType
import com.poketa.app.core.model.MemoryState
import com.poketa.app.core.model.MemoryType
import com.poketa.app.core.model.SavingsGoalEntity
import com.poketa.app.core.model.TransactionEntity
import com.poketa.app.core.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class BackupValidatorTest {

    private val date = LocalDate.parse("2026-12-01")

    private fun category(id: Long = 1L) = CategoryEntity(id = id, name = "Makan", kind = CategoryKind.EXPENSE)

    private fun transaction(
        id: Long = 1L,
        amount: Long = 10_000,
        categoryId: Long? = 1L,
        key: String = "tx-$id",
        accountId: Long = AccountEntity.PRIMARY_ACCOUNT_ID
    ) = TransactionEntity(
        id = id,
        type = TransactionType.EXPENSE,
        amount = amount,
        categoryId = categoryId,
        date = date,
        accountId = accountId,
        idempotencyKey = key
    )

    private fun base() = BackupPayload(
        account = AccountEntity(),
        categories = listOf(category()),
        transactions = listOf(transaction())
    )

    @Test
    fun validate_acceptsMinimalValidPayload() {
        assertNull(BackupValidator.validate(base()))
    }

    @Test
    fun validate_rejectsWrongFormatAndVersion() {
        assertEquals("Berkas ini bukan cadangan Poketa", BackupValidator.validate(base().copy(format = "lain")))
        assertEquals("Versi cadangan tidak didukung", BackupValidator.validate(base().copy(version = 2)))
    }

    @Test
    fun validate_rejectsMissingOrEmptyCategories() {
        assertTrueContains("daftar kategori tidak ditemukan", BackupValidator.validate(base().copy(categories = null)))
        assertTrueContains("cadangan tidak berisi kategori", BackupValidator.validate(base().copy(categories = emptyList(), transactions = emptyList())))
    }

    @Test
    fun validate_rejectsTransactionWithInvalidAmount() {
        assertTrueContains("nominal transaksi", BackupValidator.validate(base().copy(transactions = listOf(transaction(amount = 0)))))
        assertTrueContains("nominal transaksi", BackupValidator.validate(base().copy(transactions = listOf(transaction(amount = MoneyRules.MAX_AMOUNT + 1)))))
    }

    @Test
    fun validate_rejectsUnknownAccountOrCategoryReference() {
        assertTrueContains("akun transaksi", BackupValidator.validate(base().copy(transactions = listOf(transaction(accountId = 9)))))
        assertTrueContains("kategori transaksi", BackupValidator.validate(base().copy(transactions = listOf(transaction(categoryId = 9)))))
    }

    @Test
    fun validate_rejectsDuplicateTransactionIdempotencyKey() {
        val dup = listOf(transaction(id = 1, key = "same"), transaction(id = 2, key = "same"))
        assertTrueContains("kunci idempotensi transaksi duplikat", BackupValidator.validate(base().copy(transactions = dup)))
    }

    @Test
    fun validate_rejectsInvalidOrDuplicateBudgets() {
        val ok = BudgetEntity(id = 1, categoryId = 1, limitAmount = 100_000, periodYear = 2026, periodMonth = 12)
        assertNull(BackupValidator.validate(base().copy(budgets = listOf(ok))))
        assertTrueContains("batas anggaran", BackupValidator.validate(base().copy(budgets = listOf(ok.copy(limitAmount = -1)))))
        assertTrueContains("periode anggaran", BackupValidator.validate(base().copy(budgets = listOf(ok.copy(periodMonth = 13)))))
        val dup = listOf(ok, ok.copy(id = 2))
        assertTrueContains("anggaran ganda", BackupValidator.validate(base().copy(budgets = dup)))
    }

    @Test
    fun validate_rejectsOrphanContributionsAndMissingLinkedTransaction() {
        val goal = SavingsGoalEntity(id = 1, name = "Dana", targetAmount = 1_000_000)
        val contribution = GoalContributionEntity(id = 1, goalId = 1, amount = 50_000, date = date, idempotencyKey = "c-1")
        assertNull(BackupValidator.validate(base().copy(goals = listOf(goal), contributions = listOf(contribution))))
        assertTrueContains("target kontribusi", BackupValidator.validate(base().copy(contributions = listOf(contribution))))
        assertTrueContains(
            "transaksi kontribusi",
            BackupValidator.validate(base().copy(goals = listOf(goal), contributions = listOf(contribution.copy(linkedTransactionId = 99))))
        )
    }

    @Test
    fun validate_rejectsInvalidBillsAndOccurrences() {
        val bill = BillEntity(id = 1, name = "Listrik", amount = 200_000, recurrence = BillRecurrence.MONTHLY, startDate = date, idempotencyKey = "b-1")
        val occ = BillOccurrenceEntity(id = 1, billId = 1, periodKey = "M:2026-12", dueDate = date, amount = 200_000)
        assertNull(BackupValidator.validate(base().copy(bills = listOf(bill), occurrences = listOf(occ))))
        assertTrueContains("nominal tagihan", BackupValidator.validate(base().copy(bills = listOf(bill.copy(amount = 0)))))
        assertTrueContains("tagihan pada jadwal", BackupValidator.validate(base().copy(occurrences = listOf(occ))))
        assertTrueContains("jadwal tagihan ganda", BackupValidator.validate(base().copy(bills = listOf(bill), occurrences = listOf(occ, occ.copy(id = 2)))))
        assertTrueContains("transaksi pembayaran tagihan", BackupValidator.validate(base().copy(bills = listOf(bill), occurrences = listOf(occ.copy(transactionId = 99)))))
    }

    @Test
    fun validate_requiresAccountWhenTransactionsExist() {
        assertTrueContains("data akun tidak ditemukan", BackupValidator.validate(base().copy(account = null)))
        assertNull(BackupValidator.validate(base().copy(account = null, transactions = emptyList())))
    }

    @Test
    fun validate_rejectsDuplicateInsightDedupKeys() {
        val insight = InsightEntity(
            id = 1,
            dedupKey = "budget:1",
            kind = InsightKind.BUDGET_WARNING,
            priority = InsightPriority.P2,
            title = "Anggaran hampir habis",
            body = "Detail",
            evidenceJson = "[]",
            analysisPeriod = "Desember 2026",
            calculationResult = "80%",
            dataCompleteness = "lengkap",
            reliability = "tinggi"
        )
        assertNull(BackupValidator.validate(base().copy(insights = listOf(insight))))
        assertTrueContains("kunci wawasan ganda", BackupValidator.validate(base().copy(insights = listOf(insight, insight.copy(id = 2)))))
    }

    @Test
    fun validate_rejectsOrphanMemoryEvidenceAndRelations() {
        val memory = MemoryItemEntity(
            id = "mem_1",
            type = MemoryType.GOAL,
            content = "Target pengguna: dana darurat",
            state = MemoryState.CONFIRMED,
            sourceType = MemorySourceType.CONVERSATION
        )
        val evidence = MemoryEvidenceEntity(id = 1, memoryId = "mem_1", kind = "CONVERSATION", description = "Bukti")
        val relation = MemoryRelationEntity(id = 1, fromMemoryId = "mem_1", toMemoryId = "mem_1", relationType = "related")
        assertNull(BackupValidator.validate(base().copy(memoryItems = listOf(memory), memoryEvidence = listOf(evidence), memoryRelations = listOf(relation))))
        assertTrueContains("bukti memori", BackupValidator.validate(base().copy(memoryEvidence = listOf(evidence))))
        assertTrueContains("relasi memori", BackupValidator.validate(base().copy(memoryItems = listOf(memory), memoryRelations = listOf(relation.copy(toMemoryId = "missing")))))
        assertTrueContains("id memori ganda", BackupValidator.validate(base().copy(memoryItems = listOf(memory, memory))))
    }

    @Test
    fun validate_rejectsDuplicateCategoryIdsAndNames() {
        assertTrueContains("id kategori ganda", BackupValidator.validate(base().copy(categories = listOf(category(1), category(1).copy(name = "Transportasi")))))
        assertTrueContains("kategori ganda", BackupValidator.validate(base().copy(categories = listOf(category(1), category(2)))))
        assertNull(
            BackupValidator.validate(
                base().copy(categories = listOf(category(1), category(2).copy(kind = CategoryKind.INCOME)))
            )
        )
    }

    @Test
    fun validate_rejectsDuplicateRowIds() {
        assertTrueContains(
            "id transaksi ganda",
            BackupValidator.validate(base().copy(transactions = listOf(transaction(id = 1, key = "a"), transaction(id = 1, key = "b"))))
        )
        val budget = BudgetEntity(id = 1, categoryId = 1, limitAmount = 100_000, periodYear = 2026, periodMonth = 12)
        assertTrueContains("id anggaran ganda", BackupValidator.validate(base().copy(budgets = listOf(budget, budget.copy(periodMonth = 11)))))
        val goal = SavingsGoalEntity(id = 1, name = "Dana", targetAmount = 1_000_000)
        assertTrueContains("id target tabungan ganda", BackupValidator.validate(base().copy(goals = listOf(goal, goal.copy(name = "Lain")))))
        val contribution = GoalContributionEntity(id = 1, goalId = 1, amount = 50_000, date = date, idempotencyKey = "c-1")
        assertTrueContains(
            "id kontribusi ganda",
            BackupValidator.validate(base().copy(goals = listOf(goal), contributions = listOf(contribution, contribution.copy(idempotencyKey = "c-2"))))
        )
        val bill = BillEntity(id = 1, name = "Listrik", amount = 200_000, recurrence = BillRecurrence.MONTHLY, startDate = date, idempotencyKey = "b-1")
        assertTrueContains("id tagihan ganda", BackupValidator.validate(base().copy(bills = listOf(bill, bill.copy(name = "Air")))))
        val occ = BillOccurrenceEntity(id = 1, billId = 1, periodKey = "M:2026-12", dueDate = date, amount = 200_000)
        assertTrueContains(
            "id jadwal tagihan ganda",
            BackupValidator.validate(base().copy(bills = listOf(bill), occurrences = listOf(occ, occ.copy(periodKey = "M:2027-01"))))
        )
        val insight = InsightEntity(
            id = 1,
            dedupKey = "budget:1",
            kind = InsightKind.BUDGET_WARNING,
            priority = InsightPriority.P2,
            title = "Anggaran hampir habis",
            body = "Detail",
            evidenceJson = "[]",
            analysisPeriod = "Desember 2026",
            calculationResult = "80%",
            dataCompleteness = "lengkap",
            reliability = "tinggi"
        )
        assertTrueContains("id wawasan ganda", BackupValidator.validate(base().copy(insights = listOf(insight, insight.copy(dedupKey = "budget:2")))))
    }

    @Test
    fun validate_rejectsDuplicateRowIdsInMemoryTables() {
        val memory = MemoryItemEntity(
            id = "mem_1",
            type = MemoryType.GOAL,
            content = "Target pengguna: dana darurat",
            state = MemoryState.CONFIRMED,
            sourceType = MemorySourceType.CONVERSATION
        )
        val evidence = MemoryEvidenceEntity(id = 1, memoryId = "mem_1", kind = "CONVERSATION", description = "Bukti")
        val proposal = MemoryProposalEntity(id = 1, type = MemoryType.GOAL, content = "Target", reason = "Alasan")
        val event = MemoryEventEntity(id = 1, memoryId = "mem_1", eventType = "CREATED", description = "Dibuat")
        val summary = MemorySummaryEntity(id = 1, content = "Ringkasan", memoryIdsCsv = "mem_1")
        val relation = MemoryRelationEntity(id = 1, fromMemoryId = "mem_1", toMemoryId = "mem_1", relationType = "related")
        val withMemory = base().copy(memoryItems = listOf(memory))
        assertTrueContains("id bukti memori ganda", BackupValidator.validate(withMemory.copy(memoryEvidence = listOf(evidence, evidence.copy(id = 1, description = "Lain")))))
        assertTrueContains("id usulan memori ganda", BackupValidator.validate(withMemory.copy(memoryProposals = listOf(proposal, proposal.copy(content = "Lain")))))
        assertTrueContains("id peristiwa memori ganda", BackupValidator.validate(withMemory.copy(memoryEvents = listOf(event, event.copy(description = "Lain")))))
        assertTrueContains("id ringkasan memori ganda", BackupValidator.validate(withMemory.copy(memorySummaries = listOf(summary, summary.copy(content = "Lain")))))
        assertTrueContains("id relasi memori ganda", BackupValidator.validate(withMemory.copy(memoryRelations = listOf(relation, relation.copy(relationType = "supports")))))
    }

    @Test
    fun validate_rejectsDuplicateOccurrenceAndTransactionLinks() {
        val tx1 = transaction(id = 1, key = "tx-1")
        val tx2 = transaction(id = 2, key = "tx-2")
        assertTrueContains(
            "jadwal tagihan transaksi ganda",
            BackupValidator.validate(base().copy(transactions = listOf(tx1.copy(billOccurrenceId = 5), tx2.copy(billOccurrenceId = 5))))
        )
        val bill = BillEntity(id = 1, name = "Listrik", amount = 200_000, recurrence = BillRecurrence.MONTHLY, startDate = date, idempotencyKey = "b-1")
        val occ1 = BillOccurrenceEntity(id = 1, billId = 1, periodKey = "M:2026-12", dueDate = date, amount = 200_000, transactionId = 1)
        val occ2 = BillOccurrenceEntity(id = 2, billId = 1, periodKey = "M:2027-01", dueDate = date, amount = 200_000, transactionId = 1)
        assertTrueContains(
            "pembayaran ganda pada jadwal tagihan",
            BackupValidator.validate(base().copy(bills = listOf(bill), occurrences = listOf(occ1, occ2)))
        )
    }

    private fun assertTrueContains(expected: String, actual: String?) {
        org.junit.Assert.assertTrue("Expected message containing '$expected' but was '$actual'", actual != null && actual.contains(expected))
    }
}
