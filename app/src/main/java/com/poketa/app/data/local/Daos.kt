package com.poketa.app.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.poketa.app.core.model.AccountEntity
import com.poketa.app.core.model.BillEntity
import com.poketa.app.core.model.BillOccurrenceEntity
import com.poketa.app.core.model.BillStatus
import com.poketa.app.core.model.BudgetEntity
import com.poketa.app.core.model.CategoryEntity
import com.poketa.app.core.model.CategoryKind
import com.poketa.app.core.model.GoalContributionEntity
import com.poketa.app.core.model.InsightEntity
import com.poketa.app.core.model.InsightFeedback
import com.poketa.app.core.model.MemoryEvidenceEntity
import com.poketa.app.core.model.MemoryEventEntity
import com.poketa.app.core.model.MemoryItemEntity
import com.poketa.app.core.model.MemoryPreferenceEntity
import com.poketa.app.core.model.MemoryProposalEntity
import com.poketa.app.core.model.MemoryRelationEntity
import com.poketa.app.core.model.MemorySummaryEntity
import com.poketa.app.core.model.SavingsGoalEntity
import com.poketa.app.core.model.TransactionEntity
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts WHERE id = 1")
    fun observe(): Flow<AccountEntity?>

    @Query("SELECT * FROM accounts WHERE id = 1")
    suspend fun get(): AccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(account: AccountEntity)

    @Query("DELETE FROM accounts")
    suspend fun deleteAll()
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY CASE kind WHEN 'EXPENSE' THEN 0 ELSE 1 END, id ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY CASE kind WHEN 'EXPENSE' THEN 0 ELSE 1 END, id ASC")
    suspend fun getAll(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun getById(id: Long): CategoryEntity?

    @Query("SELECT * FROM categories WHERE kind = :kind ORDER BY id ASC")
    suspend fun getByKind(kind: CategoryKind): List<CategoryEntity>

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(category: CategoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(categories: List<CategoryEntity>)

    @Delete
    suspend fun delete(category: CategoryEntity)

    @Query("DELETE FROM categories")
    suspend fun deleteAll()
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY date DESC, createdAt DESC, id DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE date BETWEEN :from AND :to ORDER BY date DESC, createdAt DESC, id DESC")
    fun observeBetween(from: LocalDate, to: LocalDate): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY date DESC, createdAt DESC, id DESC")
    suspend fun getAll(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: Long): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE idempotencyKey = :key LIMIT 1")
    suspend fun getByIdempotencyKey(key: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE billOccurrenceId = :occurrenceId LIMIT 1")
    suspend fun getByOccurrence(occurrenceId: Long): TransactionEntity?

    @Query(
        "SELECT * FROM transactions WHERE type = :type AND amount = :amount AND date = :date " +
            "AND categoryId IS :categoryId AND IFNULL(description, '') = IFNULL(:description, '') " +
            "AND id != :excludeId LIMIT 1"
    )
    suspend fun findDuplicate(
        type: String,
        amount: Long,
        date: LocalDate,
        categoryId: Long?,
        description: String?,
        excludeId: Long
    ): TransactionEntity?

    @Query("SELECT COUNT(*) FROM transactions")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(transaction: TransactionEntity): Long

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Delete
    suspend fun delete(transaction: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<TransactionEntity>)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets ORDER BY periodYear DESC, periodMonth DESC, categoryId ASC")
    fun observeAll(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets WHERE periodYear = :year AND periodMonth = :month ORDER BY categoryId ASC")
    fun observeForMonth(year: Int, month: Int): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets WHERE periodYear = :year AND periodMonth = :month")
    suspend fun getForMonth(year: Int, month: Int): List<BudgetEntity>

    @Query("SELECT * FROM budgets")
    suspend fun getAll(): List<BudgetEntity>

    @Query("SELECT * FROM budgets WHERE categoryId = :categoryId AND periodYear = :year AND periodMonth = :month LIMIT 1")
    suspend fun getForCategoryPeriod(categoryId: Long, year: Int, month: Int): BudgetEntity?

    @Query("SELECT * FROM budgets WHERE id = :id")
    suspend fun getById(id: Long): BudgetEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(budget: BudgetEntity): Long

    @Update
    suspend fun update(budget: BudgetEntity)

    @Query("DELETE FROM budgets WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<BudgetEntity>)

    @Query("DELETE FROM budgets")
    suspend fun deleteAll()
}

@Dao
interface SavingsDao {
    @Query(
        "SELECT * FROM savings_goals ORDER BY CASE status WHEN 'ACTIVE' THEN 0 WHEN 'COMPLETED' THEN 1 ELSE 2 END, " +
            "createdAt DESC"
    )
    fun observeGoals(): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goals ORDER BY createdAt DESC")
    suspend fun getGoals(): List<SavingsGoalEntity>

    @Query("SELECT * FROM savings_goals WHERE id = :id")
    suspend fun getGoal(id: Long): SavingsGoalEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertGoal(goal: SavingsGoalEntity): Long

    @Update
    suspend fun updateGoal(goal: SavingsGoalEntity)

    @Query("DELETE FROM savings_goals WHERE id = :id")
    suspend fun deleteGoal(id: Long)

    @Query("SELECT * FROM goal_contributions WHERE goalId = :goalId ORDER BY date DESC, createdAt DESC, id DESC")
    fun observeContributions(goalId: Long): Flow<List<GoalContributionEntity>>

    @Query("SELECT * FROM goal_contributions ORDER BY date DESC, createdAt DESC, id DESC")
    fun observeAllContributions(): Flow<List<GoalContributionEntity>>

    @Query("SELECT * FROM goal_contributions ORDER BY date ASC, createdAt ASC")
    suspend fun getAllContributions(): List<GoalContributionEntity>

    @Query("SELECT * FROM goal_contributions WHERE goalId = :goalId ORDER BY date ASC, createdAt ASC")
    suspend fun getContributions(goalId: Long): List<GoalContributionEntity>

    @Query("SELECT * FROM goal_contributions WHERE idempotencyKey = :key LIMIT 1")
    suspend fun getContributionByKey(key: String): GoalContributionEntity?

    @Query("SELECT * FROM goal_contributions WHERE id = :id")
    suspend fun getContribution(id: Long): GoalContributionEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertContribution(contribution: GoalContributionEntity): Long

    @Query("DELETE FROM goal_contributions WHERE id = :id")
    suspend fun deleteContribution(id: Long)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertGoals(items: List<SavingsGoalEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertContributions(items: List<GoalContributionEntity>)

    @Query("DELETE FROM goal_contributions")
    suspend fun deleteAllContributions()

    @Query("DELETE FROM savings_goals")
    suspend fun deleteAllGoals()
}

@Dao
interface BillDao {
    @Query("SELECT * FROM bills ORDER BY isActive DESC, dueDayOfMonth ASC, id ASC")
    fun observeBills(): Flow<List<BillEntity>>

    @Query("SELECT * FROM bills ORDER BY isActive DESC, id ASC")
    suspend fun getBills(): List<BillEntity>

    @Query("SELECT * FROM bills WHERE id = :id")
    suspend fun getBill(id: Long): BillEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBill(bill: BillEntity): Long

    @Update
    suspend fun updateBill(bill: BillEntity)

    @Query("DELETE FROM bills WHERE id = :id")
    suspend fun deleteBill(id: Long)

    @Query("SELECT * FROM bill_occurrences ORDER BY dueDate ASC, id ASC")
    fun observeOccurrences(): Flow<List<BillOccurrenceEntity>>

    @Query("SELECT * FROM bill_occurrences ORDER BY dueDate ASC, id ASC")
    suspend fun getAllOccurrences(): List<BillOccurrenceEntity>

    @Query("SELECT * FROM bill_occurrences WHERE id = :id")
    suspend fun getOccurrenceById(id: Long): BillOccurrenceEntity?

    @Query("SELECT * FROM bill_occurrences WHERE transactionId = :transactionId LIMIT 1")
    suspend fun getOccurrenceByTransaction(transactionId: Long): BillOccurrenceEntity?

    @Query("SELECT * FROM bill_occurrences WHERE billId = :billId AND periodKey = :periodKey LIMIT 1")
    suspend fun getOccurrence(billId: Long, periodKey: String): BillOccurrenceEntity?

    @Query("SELECT * FROM bill_occurrences WHERE billId = :billId ORDER BY dueDate ASC")
    suspend fun getOccurrencesForBill(billId: Long): List<BillOccurrenceEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOccurrence(occurrence: BillOccurrenceEntity): Long

    @Update
    suspend fun updateOccurrence(occurrence: BillOccurrenceEntity)

    @Update
    suspend fun updateOccurrences(occurrences: List<BillOccurrenceEntity>)

    @Query("UPDATE bill_occurrences SET status = :cancelled WHERE billId = :billId AND dueDate > :after AND status IN (:openStatuses)")
    suspend fun cancelFutureOccurrences(
        billId: Long,
        after: LocalDate,
        cancelled: BillStatus,
        openStatuses: List<BillStatus>
    ): Int

    @Query("DELETE FROM bill_occurrences WHERE billId = :billId AND dueDate >= :fromDate AND status IN (:openStatuses)")
    suspend fun deleteOpenOccurrencesFrom(billId: Long, fromDate: LocalDate, openStatuses: List<BillStatus>): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBills(items: List<BillEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertOccurrencesAll(items: List<BillOccurrenceEntity>)

    @Query("DELETE FROM bill_occurrences")
    suspend fun deleteAllOccurrences()

    @Query("DELETE FROM bills")
    suspend fun deleteAllBills()
}

@Dao
interface InsightDao {
    @Query(
        "SELECT * FROM insights WHERE dismissedAt IS NULL " +
            "ORDER BY CASE priority WHEN 'P0' THEN 0 WHEN 'P1' THEN 1 WHEN 'P2' THEN 2 ELSE 3 END, score DESC, createdAt DESC, id DESC"
    )
    fun observeActive(): Flow<List<InsightEntity>>

    @Query("SELECT * FROM insights WHERE dismissedAt IS NULL ORDER BY createdAt DESC")
    suspend fun getActive(): List<InsightEntity>

    @Query("SELECT * FROM insights ORDER BY createdAt DESC LIMIT :limit")
    suspend fun getRecent(limit: Int): List<InsightEntity>

    @Query("SELECT * FROM insights WHERE id = :id")
    suspend fun getById(id: Long): InsightEntity?

    @Query("SELECT * FROM insights WHERE dedupKey = :key LIMIT 1")
    suspend fun getByDedupKey(key: String): InsightEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(insight: InsightEntity): Long

    @Update
    suspend fun update(insight: InsightEntity)

    @Query("UPDATE insights SET dismissedAt = :dismissedAt WHERE id = :id")
    suspend fun dismiss(id: Long, dismissedAt: Instant)

    @Query("UPDATE insights SET feedback = :feedback WHERE id = :id")
    suspend fun setFeedback(id: Long, feedback: InsightFeedback)

    @Query("UPDATE insights SET notifiedAt = :notifiedAt WHERE id IN (:ids)")
    suspend fun markNotified(ids: List<Long>, notifiedAt: Instant)

    @Query("UPDATE insights SET dismissedAt = :dismissedAt WHERE id IN (:ids) AND dismissedAt IS NULL")
    suspend fun dismissAll(ids: List<Long>, dismissedAt: Instant)

    @Query("SELECT COUNT(*) FROM insights WHERE notifiedAt >= :since AND priority != 'P0'")
    suspend fun countNotifiedSince(since: Instant): Int

    @Query("SELECT MAX(notifiedAt) FROM insights WHERE kind = :kind AND notifiedAt IS NOT NULL")
    suspend fun lastNotifiedAtForKind(kind: String): Instant?

    @Query("SELECT * FROM insights WHERE notifiedAt IS NULL AND dismissedAt IS NULL ORDER BY createdAt ASC")
    suspend fun getUnnotified(): List<InsightEntity>

    @Query("SELECT * FROM insights ORDER BY id ASC")
    suspend fun getAll(): List<InsightEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<InsightEntity>)

    @Query("DELETE FROM insights WHERE dismissedAt IS NOT NULL AND dismissedAt < :before")
    suspend fun purgeDismissedBefore(before: Instant): Int

    @Query("DELETE FROM insights")
    suspend fun deleteAll()
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memory_items ORDER BY pinned DESC, updatedAt DESC")
    fun observeItems(): Flow<List<MemoryItemEntity>>

    @Query("SELECT * FROM memory_items ORDER BY pinned DESC, updatedAt DESC")
    suspend fun getItems(): List<MemoryItemEntity>

    @Query("SELECT * FROM memory_items WHERE id = :id")
    suspend fun getItem(id: String): MemoryItemEntity?

    @Query("SELECT * FROM memory_items WHERE sourceRef = :sourceRef LIMIT 1")
    suspend fun getBySourceRef(sourceRef: String): MemoryItemEntity?

    @Query(
        "SELECT * FROM memory_items WHERE state IN ('CONFIRMED', 'OBSERVED') " +
            "AND (expiresAt IS NULL OR expiresAt > :now) ORDER BY pinned DESC, updatedAt DESC LIMIT :limit"
    )
    suspend fun getContextItems(now: Instant, limit: Int): List<MemoryItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItem(item: MemoryItemEntity)

    @Update
    suspend fun updateItem(item: MemoryItemEntity)

    @Query("DELETE FROM memory_items WHERE id = :id")
    suspend fun deleteItem(id: String)

    @Query("DELETE FROM memory_items")
    suspend fun deleteAllItems()

    @Query("SELECT * FROM memory_evidence WHERE memoryId = :memoryId ORDER BY createdAt ASC, id ASC")
    fun observeEvidence(memoryId: String): Flow<List<MemoryEvidenceEntity>>

    @Query("SELECT * FROM memory_evidence WHERE memoryId = :memoryId ORDER BY createdAt ASC, id ASC")
    suspend fun getEvidence(memoryId: String): List<MemoryEvidenceEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEvidence(evidence: MemoryEvidenceEntity)

    @Query("SELECT * FROM memory_proposals ORDER BY CASE state WHEN 'PENDING' THEN 0 ELSE 1 END, createdAt DESC")
    fun observeProposals(): Flow<List<MemoryProposalEntity>>

    @Query("SELECT * FROM memory_proposals WHERE id = :id")
    suspend fun getProposal(id: Long): MemoryProposalEntity?

    @Query("SELECT * FROM memory_proposals WHERE content = :content AND state = 'REJECTED' LIMIT 1")
    suspend fun findRejectedProposal(content: String): MemoryProposalEntity?

    @Query("SELECT * FROM memory_proposals WHERE content = :content AND state = 'PENDING' LIMIT 1")
    suspend fun findPendingProposal(content: String): MemoryProposalEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertProposal(proposal: MemoryProposalEntity): Long

    @Update
    suspend fun updateProposal(proposal: MemoryProposalEntity)

    @Query("SELECT * FROM memory_events ORDER BY createdAt DESC, id DESC LIMIT :limit")
    fun observeRecentEvents(limit: Int): Flow<List<MemoryEventEntity>>

    @Query("SELECT * FROM memory_events WHERE memoryId = :memoryId ORDER BY createdAt DESC, id DESC")
    fun observeEventsFor(memoryId: String): Flow<List<MemoryEventEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEvent(event: MemoryEventEntity)

    @Query("DELETE FROM memory_events WHERE memoryId = :memoryId")
    suspend fun deleteEventsFor(memoryId: String)

    @Query("SELECT * FROM memory_preferences WHERE id = 1")
    fun observePreferences(): Flow<MemoryPreferenceEntity?>

    @Query("SELECT * FROM memory_preferences WHERE id = 1")
    suspend fun getPreferences(): MemoryPreferenceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPreferences(preferences: MemoryPreferenceEntity)

    @Query("SELECT * FROM memory_summaries ORDER BY createdAt DESC")
    fun observeSummaries(): Flow<List<MemorySummaryEntity>>

    @Query("SELECT * FROM memory_summaries")
    suspend fun getSummaries(): List<MemorySummaryEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSummary(summary: MemorySummaryEntity)

    @Query("DELETE FROM memory_summaries WHERE id IN (:ids)")
    suspend fun deleteSummaries(ids: List<Long>)

    @Query("DELETE FROM memory_summaries")
    suspend fun deleteAllSummaries()

    @Query("SELECT * FROM memory_relations WHERE fromMemoryId = :memoryId OR toMemoryId = :memoryId")
    suspend fun getRelationsFor(memoryId: String): List<MemoryRelationEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRelation(relation: MemoryRelationEntity)

    @Query("DELETE FROM memory_relations")
    suspend fun deleteAllRelations()

    @Query("SELECT COUNT(*) FROM memory_items")
    suspend fun countItems(): Int

    @Query("DELETE FROM memory_proposals")
    suspend fun deleteAllProposals()

    @Query("DELETE FROM memory_events")
    suspend fun deleteAllEvents()

    @Query("SELECT * FROM memory_evidence ORDER BY id ASC")
    suspend fun getAllEvidence(): List<MemoryEvidenceEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEvidenceAll(items: List<MemoryEvidenceEntity>)

    @Query("DELETE FROM memory_evidence")
    suspend fun deleteAllEvidence()

    @Query("SELECT * FROM memory_proposals ORDER BY id ASC")
    suspend fun getAllProposals(): List<MemoryProposalEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertProposals(items: List<MemoryProposalEntity>)

    @Query("SELECT * FROM memory_events ORDER BY id ASC")
    suspend fun getAllEvents(): List<MemoryEventEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEvents(items: List<MemoryEventEntity>)

    @Query("SELECT * FROM memory_relations ORDER BY id ASC")
    suspend fun getAllRelations(): List<MemoryRelationEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRelations(items: List<MemoryRelationEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSummaries(items: List<MemorySummaryEntity>)

    @Query("DELETE FROM memory_preferences")
    suspend fun deleteAllPreferences()
}
