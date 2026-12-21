package com.poketa.app.data.backup

import androidx.room.Room
import com.google.gson.JsonParser
import com.poketa.app.core.model.AccountEntity
import com.poketa.app.core.model.ApprovalStatus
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
import com.poketa.app.core.model.InsightFeedback
import com.poketa.app.core.model.InsightKind
import com.poketa.app.core.model.InsightPriority
import com.poketa.app.core.model.MemoryEventEntity
import com.poketa.app.core.model.MemoryEvidenceEntity
import com.poketa.app.core.model.MemoryItemEntity
import com.poketa.app.core.model.MemoryPreferenceEntity
import com.poketa.app.core.model.MemoryProposalEntity
import com.poketa.app.core.model.MemoryRelationEntity
import com.poketa.app.core.model.MemorySourceType
import com.poketa.app.core.model.MemoryState
import com.poketa.app.core.model.MemorySummaryEntity
import com.poketa.app.core.model.MemoryType
import com.poketa.app.core.model.ProposalState
import com.poketa.app.core.model.SavingsGoalEntity
import com.poketa.app.core.model.TransactionEntity
import com.poketa.app.core.model.TransactionType
import com.poketa.app.core.security.BackupCrypto
import com.poketa.app.core.util.OpResult
import com.poketa.app.data.local.PoketaDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupManagerTest {
    private lateinit var db: PoketaDatabase
    private lateinit var manager: BackupManager

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), PoketaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        manager = BackupManager(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun d(day: Int): LocalDate = LocalDate.of(2026, 12, day)

    private fun at(day: Int, hour: Int = 0): Instant =
        LocalDateTime.of(2026, 12, day, hour, 0).toInstant(ZoneOffset.UTC)

    private suspend fun seedFullData() {
        db.accountDao().upsert(
            AccountEntity(
                name = "Dompet Utama",
                openingBalance = 1_500_000L,
                currency = "IDR",
                createdAt = at(1)
            )
        )
        val foodId = db.categoryDao().insert(
            CategoryEntity(name = "Makan", kind = CategoryKind.EXPENSE, iconKey = "food", isDefault = true, createdAt = at(1, 1))
        )
        val salaryId = db.categoryDao().insert(
            CategoryEntity(name = "Gaji", kind = CategoryKind.INCOME, iconKey = "salary", isDefault = true, createdAt = at(1, 2))
        )
        val transportId = db.categoryDao().insert(
            CategoryEntity(name = "Transportasi", kind = CategoryKind.EXPENSE, iconKey = "transport", createdAt = at(1, 3))
        )

        db.transactionDao().insert(
            TransactionEntity(
                type = TransactionType.INCOME,
                amount = 5_000_000L,
                categoryId = salaryId,
                date = d(1),
                createdAt = at(1, 4),
                description = "Gaji bulanan",
                idempotencyKey = "tx-income"
            )
        )
        db.transactionDao().insert(
            TransactionEntity(
                type = TransactionType.EXPENSE,
                amount = 250_000L,
                categoryId = foodId,
                date = d(2),
                createdAt = at(2, 1),
                description = "Makan siang",
                idempotencyKey = "tx-expense"
            )
        )
        db.transactionDao().insert(
            TransactionEntity(
                type = TransactionType.REFUND,
                amount = 50_000L,
                categoryId = foodId,
                date = d(3),
                createdAt = at(3, 1),
                description = "Refund makanan",
                idempotencyKey = "tx-refund"
            )
        )
        val goalTxId = db.transactionDao().insert(
            TransactionEntity(
                type = TransactionType.EXPENSE,
                amount = 100_000L,
                categoryId = transportId,
                date = d(4),
                createdAt = at(4, 1),
                description = "Kontribusi tabungan: Dana Darurat",
                idempotencyKey = "goal-tx:c-1"
            )
        )

        val billId = db.billDao().insertBill(
            BillEntity(
                name = "Listrik",
                amount = 500_000L,
                categoryId = foodId,
                recurrence = BillRecurrence.MONTHLY,
                dueDayOfMonth = 15,
                startDate = d(1),
                endDate = LocalDate.of(2027, 12, 1),
                isActive = true,
                createdAt = at(1, 5),
                idempotencyKey = "bill-listrik"
            )
        )
        val occurrenceId = db.billDao().insertOccurrence(
            BillOccurrenceEntity(
                billId = billId,
                periodKey = "M:2026-12",
                dueDate = d(15),
                amount = 500_000L
            )
        )
        val billTxId = db.transactionDao().insert(
            TransactionEntity(
                type = TransactionType.EXPENSE,
                amount = 500_000L,
                categoryId = foodId,
                date = d(15),
                createdAt = at(15, 1),
                description = "Pembayaran tagihan Listrik",
                idempotencyKey = "bill-paid:$occurrenceId",
                billOccurrenceId = occurrenceId
            )
        )
        db.billDao().updateOccurrence(
            BillOccurrenceEntity(
                id = occurrenceId,
                billId = billId,
                periodKey = "M:2026-12",
                dueDate = d(15),
                amount = 500_000L,
                status = BillStatus.PAID,
                transactionId = billTxId,
                paidAt = at(15, 2)
            )
        )

        val budgetId = db.budgetDao().insert(
            BudgetEntity(
                categoryId = foodId,
                limitAmount = 1_000_000L,
                periodYear = 2026,
                periodMonth = 12,
                createdAt = at(1, 6),
                updatedAt = at(2, 6)
            )
        )

        val goalId = db.savingsDao().insertGoal(
            SavingsGoalEntity(
                name = "Dana Darurat",
                targetAmount = 10_000_000L,
                targetDate = LocalDate.of(2027, 6, 1),
                status = GoalStatus.ACTIVE,
                colorKey = "lime",
                createdAt = at(1, 7)
            )
        )
        db.savingsDao().insertContribution(
            GoalContributionEntity(
                goalId = goalId,
                amount = 100_000L,
                date = d(4),
                note = "Sisihkan",
                linkedTransactionId = goalTxId,
                createdAt = at(4, 2),
                idempotencyKey = "c-1"
            )
        )

        db.insightDao().insertIgnore(
            InsightEntity(
                dedupKey = "budget-warning:$foodId:2026-12",
                kind = InsightKind.BUDGET_WARNING,
                priority = InsightPriority.P2,
                title = "Anggaran hampir habis",
                body = "Detail anggaran",
                evidenceJson = "[\"Makan 80%\"]",
                analysisPeriod = "Desember 2026",
                calculationResult = "80%",
                dataCompleteness = "lengkap",
                reliability = "tinggi",
                entityType = "budget",
                entityRef = budgetId.toString(),
                score = 0.75,
                createdAt = at(10),
                expiresAt = at(31),
                dismissedAt = at(11),
                feedback = InsightFeedback.USEFUL,
                notifiedAt = at(10, 1)
            )
        )

        val mem = db.memoryDao()
        mem.upsertItem(
            MemoryItemEntity(
                id = "mem_goal",
                type = MemoryType.GOAL,
                content = "Target keuangan \"Dana Darurat\" sebesar Rp10.000.000.",
                state = MemoryState.CONFIRMED,
                sourceType = MemorySourceType.CONVERSATION,
                sourceRef = "proposal:1",
                createdAt = at(1, 8),
                updatedAt = at(5),
                lastVerifiedAt = at(5),
                approvalStatus = ApprovalStatus.APPROVED,
                pinned = true
            )
        )
        mem.upsertItem(
            MemoryItemEntity(
                id = "mem_budget",
                type = MemoryType.FINANCIAL_FACT,
                content = "Anggaran Makan ditetapkan Rp1.000.000.",
                state = MemoryState.OBSERVED,
                sourceType = MemorySourceType.BUDGET,
                sourceRef = "budget:$foodId",
                createdAt = at(2, 8),
                updatedAt = at(6),
                lastVerifiedAt = at(6),
                expiresAt = at(31),
                approvalStatus = ApprovalStatus.NOT_REQUIRED
            )
        )
        mem.insertEvidence(
            MemoryEvidenceEntity(
                memoryId = "mem_goal",
                kind = "CONVERSATION",
                refId = "1",
                description = "Disetujui pengguna dari usulan percakapan",
                createdAt = at(5, 1)
            )
        )
        mem.insertEvidence(
            MemoryEvidenceEntity(
                memoryId = "mem_budget",
                kind = "BUDGET",
                refId = budgetId.toString(),
                description = "Anggaran kategori Makan periode Desember 2026",
                createdAt = at(6, 1)
            )
        )
        mem.insertProposal(
            MemoryProposalEntity(
                type = MemoryType.GOAL,
                content = "Target pengguna: dana darurat Rp10.000.000",
                reason = "Pengguna menyebut target",
                sourceSnippet = "Saya ingin dana darurat",
                state = ProposalState.APPROVED,
                createdAt = at(1, 9),
                decidedAt = at(5, 2)
            )
        )
        mem.insertEvent(
            MemoryEventEntity(
                memoryId = "mem_goal",
                eventType = "APPROVED",
                description = "Usulan memori disetujui pengguna",
                createdAt = at(5, 3)
            )
        )
        mem.insertEvent(
            MemoryEventEntity(
                memoryId = "mem_budget",
                eventType = "CREATED",
                description = "Dibuat otomatis dari kejadian aplikasi",
                createdAt = at(2, 9)
            )
        )
        mem.insertSummary(
            MemorySummaryEntity(
                content = "Ringkasan 2 memori aktif",
                memoryIdsCsv = "mem_goal,mem_budget",
                createdAt = at(7)
            )
        )
        mem.insertRelation(
            MemoryRelationEntity(
                fromMemoryId = "mem_goal",
                toMemoryId = "mem_budget",
                relationType = "supports",
                createdAt = at(7, 1)
            )
        )
        mem.upsertPreferences(
            MemoryPreferenceEntity(
                autoCaptureAppEvents = false,
                allowInferredProposals = false,
                requireApprovalForConversationFacts = false,
                retentionDays = 30
            )
        )
    }

    private suspend fun seedMinimal(): Long {
        db.accountDao().upsert(
            AccountEntity(openingBalance = 777_000L, createdAt = at(1))
        )
        val categoryId = db.categoryDao().insert(CategoryEntity(name = "Makan", kind = CategoryKind.EXPENSE))
        return db.transactionDao().insert(
            TransactionEntity(
                type = TransactionType.EXPENSE,
                amount = 25_000L,
                categoryId = categoryId,
                date = d(2),
                createdAt = at(2),
                idempotencyKey = "tx-1"
            )
        )
    }

    @Test
    fun exportAndRestore_roundTripsEveryTable() = runBlocking {
        seedFullData()
        val before = manager.buildPayload()
        val json = manager.exportJson()
        assertTrue(json.contains("\"format\": \"poketa-backup\""))

        db.accountDao().upsert(db.accountDao().get()!!.copy(openingBalance = 0L))
        val tempCategoryId = db.categoryDao().insert(CategoryEntity(name = "Sementara", kind = CategoryKind.EXPENSE))
        db.transactionDao().insert(
            TransactionEntity(
                type = TransactionType.EXPENSE,
                amount = 1_000L,
                categoryId = tempCategoryId,
                date = d(20),
                idempotencyKey = "temp-tx"
            )
        )
        db.memoryDao().deleteItem("mem_budget")
        db.memoryDao().upsertPreferences(MemoryPreferenceEntity(retentionDays = 90))

        val result = manager.restoreFromJson(json)
        assertEquals(OpResult.Success(5), result)

        val after = manager.buildPayload()
        assertEquals(before.copy(exportedAtEpochMillis = 0L), after.copy(exportedAtEpochMillis = 0L))
        assertEquals(3, db.categoryDao().count())
        assertEquals(5, db.transactionDao().count())
        assertNotNull(db.memoryDao().getItem("mem_budget"))
        assertNull(db.transactionDao().getByIdempotencyKey("temp-tx"))
        assertEquals(30, db.memoryDao().getPreferences()!!.retentionDays)
        val restoredBillTx = db.transactionDao().getAll().first { it.billOccurrenceId != null }
        val restoredOccurrence = db.billDao().getAllOccurrences().single()
        assertEquals(BillStatus.PAID, restoredOccurrence.status)
        assertEquals(restoredBillTx.id, restoredOccurrence.transactionId)
    }

    @Test
    fun restoreFromFile_handlesEncryptedAndPlainPayloads() = runBlocking {
        val transactionId = seedMinimal()
        val encrypted = manager.exportEncrypted("rahasia".toCharArray())
        assertTrue(BackupCrypto.isEncrypted(encrypted))
        assertFalse(String(encrypted, Charsets.ISO_8859_1).contains("Makan"))

        db.accountDao().upsert(db.accountDao().get()!!.copy(openingBalance = 0L))
        db.transactionDao().deleteById(transactionId)

        val noPassphrase = manager.restoreFromFile(encrypted, null)
        assertTrue(noPassphrase is OpResult.Failure)
        assertTrue((noPassphrase as OpResult.Failure).message.contains("frasa sandi"))
        assertEquals(0, db.transactionDao().count())
        assertEquals(0L, db.accountDao().get()!!.openingBalance)

        val wrongPassphrase = manager.restoreFromFile(encrypted, "salah".toCharArray())
        assertTrue(wrongPassphrase is OpResult.Failure)
        assertTrue((wrongPassphrase as OpResult.Failure).message.contains("Frasa sandi salah"))
        assertEquals(0, db.transactionDao().count())

        val corrupted = encrypted.copyOf().also { bytes ->
            bytes[bytes.lastIndex] = (bytes[bytes.lastIndex].toInt() xor 1).toByte()
        }
        val corruptResult = manager.restoreFromFile(corrupted, "rahasia".toCharArray())
        assertTrue(corruptResult is OpResult.Failure)
        assertEquals(0, db.transactionDao().count())

        val restored = manager.restoreFromFile(encrypted, "rahasia".toCharArray())
        assertEquals(OpResult.Success(1), restored)
        assertEquals(1, db.transactionDao().count())
        assertEquals(777_000L, db.accountDao().get()!!.openingBalance)

        val plainJson = manager.exportJson()
        db.transactionDao().deleteAll()
        db.accountDao().upsert(db.accountDao().get()!!.copy(openingBalance = 1L))
        val plainResult = manager.restoreFromFile(plainJson.toByteArray(Charsets.UTF_8), null)
        assertEquals(OpResult.Success(1), plainResult)
        assertEquals(1, db.transactionDao().count())
        assertEquals(777_000L, db.accountDao().get()!!.openingBalance)
    }

    @Test
    fun restoreFromJson_databaseFailureRollsBackAndKeepsExistingData() = runBlocking {
        seedMinimal()
        db.memoryDao().upsertPreferences(MemoryPreferenceEntity(retentionDays = 7))
        val exported = manager.exportJson()

        val tempCategoryId = db.categoryDao().insert(CategoryEntity(name = "Sementara", kind = CategoryKind.EXPENSE))
        db.transactionDao().insert(
            TransactionEntity(
                type = TransactionType.EXPENSE,
                amount = 1_000L,
                categoryId = tempCategoryId,
                date = d(3),
                idempotencyKey = "temp-tx"
            )
        )
        db.accountDao().upsert(db.accountDao().get()!!.copy(openingBalance = 123_000L))
        db.memoryDao().upsertPreferences(MemoryPreferenceEntity(retentionDays = 14))

        val root = JsonParser.parseString(exported).asJsonObject
        root.getAsJsonArray("transactions")[0].asJsonObject.addProperty("type", "BOGUS")
        val result = manager.restoreFromJson(root.toString())

        assertEquals(OpResult.Failure("Restore gagal: data cadangan tidak konsisten atau rusak"), result)
        assertEquals(2, db.transactionDao().count())
        assertEquals(2, db.categoryDao().count())
        assertEquals(123_000L, db.accountDao().get()!!.openingBalance)
        assertEquals(14, db.memoryDao().getPreferences()!!.retentionDays)
        assertNotNull(db.transactionDao().getByIdempotencyKey("tx-1"))
        assertNotNull(db.transactionDao().getByIdempotencyKey("temp-tx"))
        assertNotNull(db.categoryDao().getAll().firstOrNull { it.name == "Sementara" })
    }

    @Test
    fun restoreFromJson_rejectsMalformedInvalidAndDuplicatePayloadsWithoutChanges() = runBlocking {
        seedMinimal()
        db.memoryDao().upsertPreferences(MemoryPreferenceEntity(retentionDays = 7))
        val exported = manager.exportJson()

        val malformed = manager.restoreFromJson("{bukan-json")
        assertEquals(OpResult.Failure("Berkas cadangan bukan JSON yang valid"), malformed)
        val empty = manager.restoreFromJson("")
        assertEquals(OpResult.Failure("Berkas cadangan kosong atau rusak"), empty)
        val nullJson = manager.restoreFromJson("null")
        assertEquals(OpResult.Failure("Berkas cadangan kosong atau rusak"), nullJson)

        val wrongVersion = JsonParser.parseString(exported).asJsonObject.apply { addProperty("version", 2) }
        assertEquals(OpResult.Failure("Versi cadangan tidak didukung"), manager.restoreFromJson(wrongVersion.toString()))

        val duplicateTransaction = JsonParser.parseString(exported).asJsonObject
        val transactions = duplicateTransaction.getAsJsonArray("transactions")
        val transactionCopy = transactions[0].asJsonObject.deepCopy()
        transactionCopy.addProperty("idempotencyKey", "tx-2")
        transactions.add(transactionCopy)
        val duplicateTransactionResult = manager.restoreFromJson(duplicateTransaction.toString())
        assertTrue(duplicateTransactionResult is OpResult.Failure)
        assertTrue((duplicateTransactionResult as OpResult.Failure).message.contains("id transaksi ganda"))

        val duplicateCategory = JsonParser.parseString(exported).asJsonObject
        val categories = duplicateCategory.getAsJsonArray("categories")
        val categoryCopy = categories[0].asJsonObject.deepCopy()
        categoryCopy.addProperty("id", 999)
        categories.add(categoryCopy)
        val duplicateCategoryResult = manager.restoreFromJson(duplicateCategory.toString())
        assertTrue(duplicateCategoryResult is OpResult.Failure)
        assertTrue((duplicateCategoryResult as OpResult.Failure).message.contains("kategori ganda"))

        assertEquals(1, db.transactionDao().count())
        assertEquals(1, db.categoryDao().count())
        assertEquals(777_000L, db.accountDao().get()!!.openingBalance)
        assertEquals(7, db.memoryDao().getPreferences()!!.retentionDays)
        assertNotNull(db.transactionDao().getByIdempotencyKey("tx-1"))
        assertTrue(db.categoryDao().getAll().none { it.id == 999L })
    }
}
