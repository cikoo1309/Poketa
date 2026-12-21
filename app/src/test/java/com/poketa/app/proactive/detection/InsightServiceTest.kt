package com.poketa.app.proactive.detection

import androidx.room.Room
import com.poketa.app.core.model.AccountEntity
import com.poketa.app.core.model.BillEntity
import com.poketa.app.core.model.BillOccurrenceEntity
import com.poketa.app.core.model.BillRecurrence
import com.poketa.app.core.model.BillStatus
import com.poketa.app.core.model.BudgetEntity
import com.poketa.app.core.model.CategoryEntity
import com.poketa.app.core.model.CategoryKind
import com.poketa.app.core.model.GoalContributionEntity
import com.poketa.app.core.model.InsightFeedback
import com.poketa.app.core.model.InsightKind
import com.poketa.app.core.model.InsightPriority
import com.poketa.app.core.model.SavingsGoalEntity
import com.poketa.app.core.model.TransactionEntity
import com.poketa.app.core.model.TransactionType
import com.poketa.app.data.local.PoketaDatabase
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
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class InsightServiceTest {
    private lateinit var db: PoketaDatabase
    private lateinit var service: InsightService

    private val today = LocalDate.of(2026, 12, 20)
    private val now = Instant.parse("2026-12-20T03:00:00Z")

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), PoketaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        service = InsightService(db)
        db.accountDao().upsert(AccountEntity(openingBalance = 10_000_000L, createdAt = Instant.parse("2026-11-01T00:00:00Z")))
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun category(name: String, kind: CategoryKind = CategoryKind.EXPENSE): Long =
        db.categoryDao().insert(CategoryEntity(name = name, kind = kind, createdAt = Instant.parse("2026-11-01T00:00:00Z")))

    private suspend fun transaction(amount: Long, categoryId: Long, date: LocalDate, key: String): Long =
        db.transactionDao().insert(
            TransactionEntity(
                type = TransactionType.EXPENSE,
                amount = amount,
                categoryId = categoryId,
                date = date,
                idempotencyKey = key
            )
        )

    private suspend fun budget(categoryId: Long, limit: Long): Long =
        db.budgetDao().insert(
            BudgetEntity(
                categoryId = categoryId,
                limitAmount = limit,
                periodYear = 2026,
                periodMonth = 12
            )
        )

    private suspend fun bill(name: String): Long =
        db.billDao().insertBill(
            BillEntity(
                name = name,
                amount = 200_000L,
                recurrence = BillRecurrence.MONTHLY,
                dueDayOfMonth = 20,
                startDate = LocalDate.of(2026, 1, 1),
                idempotencyKey = "bill-$name"
            )
        )

    private suspend fun occurrence(
        billId: Long,
        dueDate: LocalDate,
        status: BillStatus = BillStatus.SCHEDULED,
        transactionId: Long? = null
    ): Long = db.billDao().insertOccurrence(
        BillOccurrenceEntity(
            billId = billId,
            periodKey = "M:${dueDate.year}-${dueDate.monthValue}",
            dueDate = dueDate,
            amount = 200_000L,
            status = status,
            transactionId = transactionId
        )
    )

    @Test
    fun computeDrafts_detectsAllSupportedKindsFromDatabase() = runBlocking {
        val foodId = category("Makan")
        val transportId = category("Transportasi")
        val foodBudgetId = budget(foodId, 500_000L)
        val transportBudgetId = budget(transportId, 100_000L)
        transaction(600_000L, foodId, LocalDate.of(2026, 12, 5), "tx-food")
        transaction(85_000L, transportId, LocalDate.of(2026, 12, 6), "tx-transport")

        val electricityBill = bill("Listrik")
        val dueOccurrence = occurrence(electricityBill, today)
        val waterBill = bill("Air")
        val overdueOccurrence = occurrence(waterBill, LocalDate.of(2026, 12, 17))
        val internetBill = bill("Internet")
        val integrityOccurrence = occurrence(internetBill, LocalDate.of(2026, 12, 10), BillStatus.PAID, null)

        val goalId = db.savingsDao().insertGoal(
            SavingsGoalEntity(
                name = "Dana Darurat",
                targetAmount = 1_000_000L,
                createdAt = Instant.parse("2026-11-01T00:00:00Z")
            )
        )
        db.savingsDao().insertContribution(
            GoalContributionEntity(
                goalId = goalId,
                amount = 600_000L,
                date = LocalDate.of(2026, 12, 1),
                idempotencyKey = "contrib-1"
            )
        )

        val drafts = service.computeDrafts(today, now)

        assertEquals(6, drafts.size)
        assertEquals(
            setOf(
                InsightKind.BILL_DUE,
                InsightKind.BILL_OVERDUE,
                InsightKind.BUDGET_EXCEEDED,
                InsightKind.BUDGET_WARNING,
                InsightKind.SAVINGS_PROGRESS,
                InsightKind.DATA_INTEGRITY
            ),
            drafts.map { it.kind }.toSet()
        )
        val byKind = drafts.associateBy { it.kind }
        assertEquals("bill-due:$dueOccurrence", byKind.getValue(InsightKind.BILL_DUE).dedupKey)
        assertEquals("bill-overdue:$overdueOccurrence", byKind.getValue(InsightKind.BILL_OVERDUE).dedupKey)
        assertEquals("budget-exceeded:$foodBudgetId:2026-12", byKind.getValue(InsightKind.BUDGET_EXCEEDED).dedupKey)
        assertEquals("budget-warning:$transportBudgetId:2026-12", byKind.getValue(InsightKind.BUDGET_WARNING).dedupKey)
        assertEquals("savings-milestone:$goalId:50", byKind.getValue(InsightKind.SAVINGS_PROGRESS).dedupKey)
        assertEquals("integrity:paid-without-tx:$integrityOccurrence", byKind.getValue(InsightKind.DATA_INTEGRITY).dedupKey)
        assertEquals(InsightPriority.P0, byKind.getValue(InsightKind.DATA_INTEGRITY).priority)
        assertEquals(InsightPriority.P1, byKind.getValue(InsightKind.BILL_OVERDUE).priority)
        assertEquals(InsightKind.DATA_INTEGRITY, drafts.first().kind)
        assertTrue(drafts.all { it.createdAt == now && it.evidence.isNotEmpty() })
        assertTrue(drafts.all { it.title.isNotBlank() && it.body.isNotBlank() && it.calculationResult.isNotBlank() })
        assertTrue(byKind.getValue(InsightKind.BUDGET_WARNING).title.contains("Transportasi"))
        assertTrue(byKind.getValue(InsightKind.BILL_OVERDUE).title.contains("Air"))

        val created = service.refresh(today, now)
        assertEquals(6, created)
        val active = db.insightDao().getActive()
        assertEquals(6, active.size)
        assertEquals(InsightKind.DATA_INTEGRITY, db.insightDao().observeActive().first().first().kind)
        assertTrue(active.all { it.dismissedAt == null && it.notifiedAt == null && it.feedback == InsightFeedback.NONE })
        assertEquals(active.size, db.insightDao().getAll().size)
    }

    @Test
    fun refresh_updatesChangedInsightsDeduplicatesAndHandlesDismissal() = runBlocking {
        val foodId = category("Makan")
        val budgetId = budget(foodId, 100_000L)
        transaction(120_000L, foodId, LocalDate.of(2026, 12, 5), "tx-1")
        val electricityBill = bill("Listrik")
        val dueOccurrence = occurrence(electricityBill, today)

        assertEquals(2, service.refresh(today, now))
        val initialBudget = db.insightDao().getByDedupKey("budget-exceeded:$budgetId:2026-12")!!
        val billInsight = db.insightDao().getByDedupKey("bill-due:$dueOccurrence")!!
        assertEquals(now, initialBudget.createdAt)
        assertTrue(initialBudget.calculationResult.contains("120"))
        assertEquals(now, billInsight.createdAt)

        assertEquals(0, service.refresh(today, now.plusSeconds(60)))
        assertEquals(2, db.insightDao().getAll().size)
        assertEquals(now, db.insightDao().getByDedupKey("budget-exceeded:$budgetId:2026-12")!!.createdAt)

        transaction(60_000L, foodId, LocalDate.of(2026, 12, 6), "tx-2")
        assertEquals(0, service.refresh(today, now.plusSeconds(120)))
        val updatedBudget = db.insightDao().getByDedupKey("budget-exceeded:$budgetId:2026-12")!!
        assertEquals(initialBudget.id, updatedBudget.id)
        assertEquals(now, updatedBudget.createdAt)
        assertTrue(updatedBudget.calculationResult.contains("180"))
        assertTrue(updatedBudget.calculationResult != initialBudget.calculationResult)
        assertTrue(updatedBudget.body != initialBudget.body)
        assertEquals(2, db.insightDao().getAll().size)

        val occurrence = db.billDao().getOccurrenceById(dueOccurrence)!!
        db.billDao().updateOccurrence(occurrence.copy(status = BillStatus.SKIPPED))
        val reconcileAt = now.plusSeconds(180)
        assertEquals(0, service.refresh(today, reconcileAt))
        assertEquals(reconcileAt, db.insightDao().getByDedupKey("bill-due:$dueOccurrence")!!.dismissedAt)
        val activeAfterReconcile = db.insightDao().getActive()
        assertEquals(1, activeAfterReconcile.size)
        assertEquals(InsightKind.BUDGET_EXCEEDED, activeAfterReconcile.single().kind)

        val manualDismissAt = now.plusSeconds(240)
        service.dismiss(updatedBudget.id, manualDismissAt)
        assertTrue(db.insightDao().getActive().isEmpty())
        assertEquals(manualDismissAt, db.insightDao().getByDedupKey("budget-exceeded:$budgetId:2026-12")!!.dismissedAt)

        db.transactionDao().deleteAll()
        assertEquals(0, service.refresh(today, now.plusSeconds(300)))
        transaction(300_000L, foodId, LocalDate.of(2026, 12, 7), "tx-3")
        assertEquals(0, service.refresh(today, now.plusSeconds(360)))
        assertTrue(db.insightDao().getActive().isEmpty())
        assertEquals(2, db.insightDao().getAll().size)
        assertEquals(manualDismissAt, db.insightDao().getByDedupKey("budget-exceeded:$budgetId:2026-12")!!.dismissedAt)
    }

    @Test
    fun refresh_autoDismissedStatefulInsightDoesNotReactivateWhenConditionReturns() = runBlocking {
        val foodId = category("Makan")
        val budgetId = budget(foodId, 100_000L)
        transaction(150_000L, foodId, LocalDate.of(2026, 12, 5), "tx-1")

        assertEquals(1, service.refresh(today, now))
        val insight = db.insightDao().getByDedupKey("budget-exceeded:$budgetId:2026-12")!!
        assertNull(insight.dismissedAt)

        db.transactionDao().deleteAll()
        val autoDismissAt = now.plusSeconds(60)
        assertEquals(0, service.refresh(today, autoDismissAt))
        assertEquals(autoDismissAt, db.insightDao().getByDedupKey("budget-exceeded:$budgetId:2026-12")!!.dismissedAt)
        assertTrue(db.insightDao().getActive().isEmpty())

        transaction(200_000L, foodId, LocalDate.of(2026, 12, 6), "tx-2")
        assertEquals(0, service.refresh(today, now.plusSeconds(120)))
        assertTrue(db.insightDao().getActive().isEmpty())
        assertEquals(1, db.insightDao().getAll().size)
        assertEquals(autoDismissAt, db.insightDao().getByDedupKey("budget-exceeded:$budgetId:2026-12")!!.dismissedAt)
    }

    @Test
    fun refresh_doesNotAutoDismissNonStatefulSavingsInsight() = runBlocking {
        val goalId = db.savingsDao().insertGoal(
            SavingsGoalEntity(
                name = "Dana Darurat",
                targetAmount = 100_000L,
                createdAt = Instant.parse("2026-11-01T00:00:00Z")
            )
        )
        val contributionId = db.savingsDao().insertContribution(
            GoalContributionEntity(
                goalId = goalId,
                amount = 60_000L,
                date = LocalDate.of(2026, 12, 1),
                idempotencyKey = "contrib-1"
            )
        )

        assertEquals(1, service.refresh(today, now))
        val insight = db.insightDao().getByDedupKey("savings-milestone:$goalId:50")!!
        assertNull(insight.dismissedAt)

        db.savingsDao().deleteContribution(contributionId)
        assertEquals(0, service.refresh(today, now.plusSeconds(60)))
        val active = db.insightDao().getActive()
        assertEquals(1, active.size)
        assertEquals(insight.id, active.single().id)
        assertNull(active.single().dismissedAt)
    }

    @Test
    fun refresh_transitionsBillFromDueToOverdueAndDismissesStaleInsight() = runBlocking {
        val electricityBill = bill("Listrik")
        val dueOccurrence = occurrence(electricityBill, today)

        assertEquals(1, service.refresh(today, now))
        val dueInsight = db.insightDao().getByDedupKey("bill-due:$dueOccurrence")!!
        assertEquals(InsightKind.BILL_DUE, dueInsight.kind)

        val nextDay = today.plusDays(1)
        val nextMoment = now.plusSeconds(86_400)
        assertEquals(1, service.refresh(nextDay, nextMoment))

        assertNotNull(db.insightDao().getByDedupKey("bill-due:$dueOccurrence")!!.dismissedAt)
        assertEquals(nextMoment, db.insightDao().getByDedupKey("bill-due:$dueOccurrence")!!.dismissedAt)
        val overdueInsight = db.insightDao().getByDedupKey("bill-overdue:$dueOccurrence")!!
        assertEquals(InsightKind.BILL_OVERDUE, overdueInsight.kind)
        assertEquals(InsightPriority.P1, overdueInsight.priority)
        assertNull(overdueInsight.dismissedAt)
        assertEquals(2, db.insightDao().getAll().size)
        val active = db.insightDao().getActive()
        assertEquals(1, active.size)
        assertEquals(InsightKind.BILL_OVERDUE, active.single().kind)
    }

    @Test
    fun dismissAndFeedback_updateInsightRows() = runBlocking {
        val foodId = category("Makan")
        budget(foodId, 100_000L)
        transaction(150_000L, foodId, LocalDate.of(2026, 12, 5), "tx-1")
        assertEquals(1, service.refresh(today, now))
        val id = db.insightDao().getActive().single().id

        service.setFeedback(id, InsightFeedback.USEFUL)
        assertEquals(InsightFeedback.USEFUL, db.insightDao().getById(id)!!.feedback)
        service.setFeedback(id, InsightFeedback.NOT_USEFUL)
        assertEquals(InsightFeedback.NOT_USEFUL, db.insightDao().getById(id)!!.feedback)

        val dismissedAt = now.plusSeconds(30)
        service.dismiss(id, dismissedAt)
        assertEquals(dismissedAt, db.insightDao().getById(id)!!.dismissedAt)
        assertTrue(db.insightDao().getActive().isEmpty())
        assertTrue(db.insightDao().observeActive().first().isEmpty())
        assertEquals(1, db.insightDao().getRecent(10).size)
    }
}
