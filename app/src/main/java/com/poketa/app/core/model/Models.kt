package com.poketa.app.core.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant
import java.time.LocalDate

enum class TransactionType { INCOME, EXPENSE, REFUND }

enum class CategoryKind { EXPENSE, INCOME }

enum class BudgetState { SAFE, WARNING, EXCEEDED }

enum class GoalStatus { ACTIVE, COMPLETED, ARCHIVED }

enum class BillRecurrence { ONCE, WEEKLY, MONTHLY, YEARLY }

enum class BillStatus { SCHEDULED, DUE, PAID, OVERDUE, SKIPPED, CANCELLED }

enum class InsightPriority { P0, P1, P2, P3 }

enum class InsightKind {
    BILL_DUE,
    BILL_OVERDUE,
    BUDGET_WARNING,
    BUDGET_EXCEEDED,
    SAVINGS_PROGRESS,
    SAVINGS_COMPLETED,
    SPENDING_ANOMALY,
    DATA_INTEGRITY
}

enum class InsightFeedback { NONE, USEFUL, NOT_USEFUL }

enum class MemoryType {
    IDENTITY,
    FINANCIAL_FACT,
    EPISODIC,
    BEHAVIORAL,
    GOAL,
    DECISION,
    RELATIONAL,
    CONVERSATIONAL,
    HYPOTHESIS
}

enum class MemoryState { CONFIRMED, OBSERVED, INFERRED, PENDING, STALE, SUPERSEDED }

enum class MemorySourceType {
    USER_INPUT,
    APP_EVENT,
    TRANSACTION,
    BUDGET,
    SAVINGS_GOAL,
    BILL,
    CONVERSATION,
    SYSTEM
}

enum class ApprovalStatus { NOT_REQUIRED, PENDING, APPROVED, REJECTED }

enum class ProposalState { PENDING, APPROVED, REJECTED }

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val id: Long = PRIMARY_ACCOUNT_ID,
    val name: String = "Dompet Utama",
    val openingBalance: Long = 0L,
    val currency: String = "IDR",
    val createdAt: Instant = Instant.now()
) {
    companion object {
        const val PRIMARY_ACCOUNT_ID = 1L
    }
}

@Entity(
    tableName = "categories",
    indices = [Index(value = ["name", "kind"], unique = true)]
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val kind: CategoryKind,
    val iconKey: String = "category",
    val isDefault: Boolean = false,
    val createdAt: Instant = Instant.now()
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index("categoryId"),
        Index("accountId"),
        Index("date"),
        Index("type"),
        Index(value = ["idempotencyKey"], unique = true),
        Index(value = ["billOccurrenceId"], unique = true)
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val type: TransactionType,
    val amount: Long,
    val currency: String = "IDR",
    val categoryId: Long? = null,
    val date: LocalDate,
    val createdAt: Instant = Instant.now(),
    val description: String? = null,
    val accountId: Long = AccountEntity.PRIMARY_ACCOUNT_ID,
    val idempotencyKey: String,
    val billOccurrenceId: Long? = null
)

@Entity(
    tableName = "budgets",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["categoryId", "periodYear", "periodMonth"], unique = true)]
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val categoryId: Long,
    val limitAmount: Long,
    val periodYear: Int,
    val periodMonth: Int,
    val createdAt: Instant = Instant.now(),
    val updatedAt: Instant = Instant.now()
)

@Entity(tableName = "savings_goals")
data class SavingsGoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val targetAmount: Long,
    val targetDate: LocalDate? = null,
    val status: GoalStatus = GoalStatus.ACTIVE,
    val colorKey: String = "lime",
    val createdAt: Instant = Instant.now(),
    val completedAt: Instant? = null
)

@Entity(
    tableName = "goal_contributions",
    foreignKeys = [
        ForeignKey(
            entity = SavingsGoalEntity::class,
            parentColumns = ["id"],
            childColumns = ["goalId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["linkedTransactionId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("goalId"), Index("linkedTransactionId"), Index(value = ["idempotencyKey"], unique = true)]
)
data class GoalContributionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val goalId: Long,
    val amount: Long,
    val date: LocalDate,
    val note: String? = null,
    val linkedTransactionId: Long? = null,
    val createdAt: Instant = Instant.now(),
    val idempotencyKey: String
)

@Entity(
    tableName = "bills",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("categoryId")]
)
data class BillEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val amount: Long,
    val categoryId: Long? = null,
    val recurrence: BillRecurrence,
    val dueDayOfMonth: Int = 1,
    val startDate: LocalDate,
    val endDate: LocalDate? = null,
    val isActive: Boolean = true,
    val createdAt: Instant = Instant.now(),
    val idempotencyKey: String
)

@Entity(
    tableName = "bill_occurrences",
    foreignKeys = [
        ForeignKey(
            entity = BillEntity::class,
            parentColumns = ["id"],
            childColumns = ["billId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["transactionId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["billId", "periodKey"], unique = true),
        Index("dueDate"),
        Index("status"),
        Index(value = ["transactionId"], unique = true)
    ]
)
data class BillOccurrenceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val billId: Long,
    val periodKey: String,
    val dueDate: LocalDate,
    val amount: Long,
    val status: BillStatus = BillStatus.SCHEDULED,
    val transactionId: Long? = null,
    val paidAt: Instant? = null
)

@Entity(
    tableName = "insights",
    indices = [
        Index(value = ["dedupKey"], unique = true),
        Index("priority"),
        Index("createdAt")
    ]
)
data class InsightEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val dedupKey: String,
    val kind: InsightKind,
    val priority: InsightPriority,
    val title: String,
    val body: String,
    val evidenceJson: String,
    val analysisPeriod: String,
    val calculationResult: String,
    val dataCompleteness: String,
    val reliability: String,
    val entityType: String? = null,
    val entityRef: String? = null,
    val score: Double = 0.0,
    val createdAt: Instant = Instant.now(),
    val expiresAt: Instant? = null,
    val dismissedAt: Instant? = null,
    val feedback: InsightFeedback = InsightFeedback.NONE,
    val notifiedAt: Instant? = null
)

@Entity(
    tableName = "memory_items",
    indices = [Index("type"), Index("state"), Index("updatedAt")]
)
data class MemoryItemEntity(
    @PrimaryKey val id: String,
    val type: MemoryType,
    val content: String,
    val state: MemoryState,
    val sourceType: MemorySourceType,
    val sourceRef: String? = null,
    val createdAt: Instant = Instant.now(),
    val updatedAt: Instant = Instant.now(),
    val lastVerifiedAt: Instant = Instant.now(),
    val expiresAt: Instant? = null,
    val approvalStatus: ApprovalStatus = ApprovalStatus.NOT_REQUIRED,
    val pinned: Boolean = false
)

@Entity(
    tableName = "memory_evidence",
    foreignKeys = [
        ForeignKey(
            entity = MemoryItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["memoryId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("memoryId")]
)
data class MemoryEvidenceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val memoryId: String,
    val kind: String,
    val refId: String? = null,
    val description: String,
    val createdAt: Instant = Instant.now()
)

@Entity(tableName = "memory_proposals", indices = [Index("state")])
data class MemoryProposalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val type: MemoryType,
    val content: String,
    val reason: String,
    val sourceSnippet: String? = null,
    val state: ProposalState = ProposalState.PENDING,
    val createdAt: Instant = Instant.now(),
    val decidedAt: Instant? = null
)

@Entity(tableName = "memory_events", indices = [Index("memoryId")])
data class MemoryEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val memoryId: String? = null,
    val eventType: String,
    val description: String,
    val createdAt: Instant = Instant.now()
)

@Entity(tableName = "memory_preferences")
data class MemoryPreferenceEntity(
    @PrimaryKey val id: Int = 1,
    val autoCaptureAppEvents: Boolean = true,
    val allowInferredProposals: Boolean = true,
    val requireApprovalForConversationFacts: Boolean = true,
    val retentionDays: Int = 0
)

@Entity(tableName = "memory_summaries")
data class MemorySummaryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val content: String,
    val memoryIdsCsv: String,
    val createdAt: Instant = Instant.now()
)

@Entity(
    tableName = "memory_relations",
    foreignKeys = [
        ForeignKey(
            entity = MemoryItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["fromMemoryId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = MemoryItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["toMemoryId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("fromMemoryId"), Index("toMemoryId")]
)
data class MemoryRelationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val fromMemoryId: String,
    val toMemoryId: String,
    val relationType: String,
    val createdAt: Instant = Instant.now()
)
