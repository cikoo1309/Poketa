package com.poketa.app.data.local

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import com.poketa.app.core.model.AccountEntity
import com.poketa.app.core.model.CategoryEntity
import com.poketa.app.core.model.CategoryKind
import com.poketa.app.core.model.MemoryEvidenceEntity
import com.poketa.app.core.model.MemoryItemEntity
import com.poketa.app.core.model.MemoryRelationEntity
import com.poketa.app.core.model.MemorySourceType
import com.poketa.app.core.model.MemoryState
import com.poketa.app.core.model.MemoryType
import com.poketa.app.core.model.TransactionEntity
import com.poketa.app.core.model.TransactionType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PoketaDatabaseTest {
    private lateinit var db: PoketaDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), PoketaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun category_uniqueNamePerKind() = runBlocking {
        val dao = db.categoryDao()
        val id = dao.insert(CategoryEntity(name = "Makan", kind = CategoryKind.EXPENSE))
        assertTrue(id > 0)
        dao.insert(CategoryEntity(name = "Makan", kind = CategoryKind.INCOME))
        try {
            dao.insert(CategoryEntity(name = "Makan", kind = CategoryKind.EXPENSE))
            fail("Expected unique constraint violation")
        } catch (_: SQLiteConstraintException) {
        }
    }

    @Test
    fun transaction_categoryDeletionSetsNullAndPreservesAmount() = runBlocking {
        db.accountDao().upsert(AccountEntity(openingBalance = 100_000))
        val categoryId = db.categoryDao().insert(CategoryEntity(name = "Makan", kind = CategoryKind.EXPENSE))
        val txId = db.transactionDao().insert(
            TransactionEntity(
                type = TransactionType.EXPENSE,
                amount = 25_000,
                categoryId = categoryId,
                date = LocalDate.parse("2026-12-01"),
                idempotencyKey = "tx-1"
            )
        )

        db.categoryDao().delete(db.categoryDao().getById(categoryId)!!)

        val restored = db.transactionDao().getById(txId)
        assertNotNull(restored)
        assertNull(restored!!.categoryId)
        assertEquals(25_000L, restored.amount)
    }

    @Test
    fun transaction_idempotencyKeyIsUnique() = runBlocking {
        db.accountDao().upsert(AccountEntity())
        val categoryId = db.categoryDao().insert(CategoryEntity(name = "Makan", kind = CategoryKind.EXPENSE))
        val tx = TransactionEntity(
            type = TransactionType.EXPENSE,
            amount = 10_000,
            categoryId = categoryId,
            date = LocalDate.parse("2026-12-01"),
            idempotencyKey = "same-key"
        )
        db.transactionDao().insert(tx)
        try {
            db.transactionDao().insert(tx.copy(amount = 20_000))
            fail("Expected unique constraint violation")
        } catch (_: SQLiteConstraintException) {
        }
    }

    @Test
    fun transaction_findDuplicateIgnoresExcludedRowAndDistinguishesNullCategory() = runBlocking {
        db.accountDao().upsert(AccountEntity())
        val categoryId = db.categoryDao().insert(CategoryEntity(name = "Makan", kind = CategoryKind.EXPENSE))
        val date = LocalDate.parse("2026-12-01")
        val txId = db.transactionDao().insert(
            TransactionEntity(
                type = TransactionType.EXPENSE,
                amount = 10_000,
                categoryId = categoryId,
                date = date,
                description = "Kopi",
                idempotencyKey = "tx-a"
            )
        )
        val dao = db.transactionDao()
        assertNull(dao.findDuplicate(TransactionType.EXPENSE.name, 10_000, date, categoryId, "Kopi", txId))
        assertNull(dao.findDuplicate(TransactionType.EXPENSE.name, 10_000, date, null, "Kopi", 0))
        assertNotNull(dao.findDuplicate(TransactionType.EXPENSE.name, 10_000, date, categoryId, "Kopi", 0))
    }

    @Test
    fun memoryContext_excludesInactiveAndExpiredAndSortsPinnedFirst() = runBlocking {
        val dao = db.memoryDao()
        val now = Instant.parse("2026-12-21T00:00:00Z")
        fun item(id: String, state: MemoryState, pinned: Boolean = false, expiresAt: Instant? = null, updatedAt: Instant = now) =
            MemoryItemEntity(
                id = id,
                type = MemoryType.FINANCIAL_FACT,
                content = id,
                state = state,
                sourceType = MemorySourceType.APP_EVENT,
                createdAt = now,
                updatedAt = updatedAt,
                expiresAt = expiresAt,
                pinned = pinned
            )
        dao.upsertItem(item("observed-old", MemoryState.OBSERVED, updatedAt = now.minusSeconds(3600)))
        dao.upsertItem(item("confirmed-new", MemoryState.CONFIRMED, updatedAt = now.minusSeconds(10)))
        dao.upsertItem(item("pinned", MemoryState.OBSERVED, pinned = true, updatedAt = now.minusSeconds(7200)))
        dao.upsertItem(item("inferred", MemoryState.INFERRED))
        dao.upsertItem(item("stale", MemoryState.STALE))
        dao.upsertItem(item("expired", MemoryState.CONFIRMED, expiresAt = now.minusSeconds(1)))
        dao.upsertItem(item("future-expiry", MemoryState.CONFIRMED, expiresAt = now.plusSeconds(60), updatedAt = now.minusSeconds(20)))

        val ids = dao.getContextItems(now, 10).map { it.id }

        assertEquals(listOf("pinned", "confirmed-new", "future-expiry", "observed-old"), ids)
    }

    @Test
    fun account_upsertUpdatesBalanceWithoutCascadingTransactionReference() = runBlocking {
        val accountDao = db.accountDao()
        accountDao.upsert(AccountEntity(openingBalance = 100_000))
        val categoryId = db.categoryDao().insert(CategoryEntity(name = "Makan", kind = CategoryKind.EXPENSE))
        val txId = db.transactionDao().insert(
            TransactionEntity(
                type = TransactionType.EXPENSE,
                amount = 25_000,
                categoryId = categoryId,
                date = LocalDate.parse("2026-12-01"),
                idempotencyKey = "tx-account-upsert"
            )
        )

        accountDao.upsert(accountDao.get()!!.copy(openingBalance = 500_000))

        assertEquals(500_000L, accountDao.get()!!.openingBalance)
        assertNotNull(db.transactionDao().getById(txId))
    }

    @Test
    fun memoryItem_upsertPreservesEvidenceAndRelations() = runBlocking {
        val dao = db.memoryDao()
        val now = Instant.parse("2026-12-21T00:00:00Z")
        fun item(id: String) = MemoryItemEntity(
            id = id,
            type = MemoryType.FINANCIAL_FACT,
            content = id,
            state = MemoryState.OBSERVED,
            sourceType = MemorySourceType.APP_EVENT,
            createdAt = now,
            updatedAt = now
        )
        dao.upsertItem(item("mem-a"))
        dao.upsertItem(item("mem-b"))
        dao.insertEvidence(MemoryEvidenceEntity(memoryId = "mem-a", kind = "BUDGET", description = "Bukti"))
        dao.insertRelation(MemoryRelationEntity(fromMemoryId = "mem-a", toMemoryId = "mem-b", relationType = "supports"))

        dao.upsertItem(item("mem-a").copy(content = "Konten baru"))

        assertEquals("Konten baru", dao.getItem("mem-a")!!.content)
        assertEquals(1, dao.getEvidence("mem-a").size)
        assertEquals(1, dao.getRelationsFor("mem-a").size)
    }
}
