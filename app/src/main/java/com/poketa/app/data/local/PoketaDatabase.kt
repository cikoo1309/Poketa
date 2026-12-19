package com.poketa.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.poketa.app.core.model.AccountEntity
import com.poketa.app.core.model.BillEntity
import com.poketa.app.core.model.BillOccurrenceEntity
import com.poketa.app.core.model.BudgetEntity
import com.poketa.app.core.model.CategoryEntity
import com.poketa.app.core.model.GoalContributionEntity
import com.poketa.app.core.model.InsightEntity
import com.poketa.app.core.model.MemoryEvidenceEntity
import com.poketa.app.core.model.MemoryEventEntity
import com.poketa.app.core.model.MemoryItemEntity
import com.poketa.app.core.model.MemoryPreferenceEntity
import com.poketa.app.core.model.MemoryProposalEntity
import com.poketa.app.core.model.MemoryRelationEntity
import com.poketa.app.core.model.MemorySummaryEntity
import com.poketa.app.core.model.SavingsGoalEntity
import com.poketa.app.core.model.TransactionEntity
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        BudgetEntity::class,
        SavingsGoalEntity::class,
        GoalContributionEntity::class,
        BillEntity::class,
        BillOccurrenceEntity::class,
        InsightEntity::class,
        MemoryItemEntity::class,
        MemoryEvidenceEntity::class,
        MemoryProposalEntity::class,
        MemoryEventEntity::class,
        MemoryPreferenceEntity::class,
        MemorySummaryEntity::class,
        MemoryRelationEntity::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class PoketaDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun budgetDao(): BudgetDao
    abstract fun savingsDao(): SavingsDao
    abstract fun billDao(): BillDao
    abstract fun insightDao(): InsightDao
    abstract fun memoryDao(): MemoryDao

    companion object {
        const val DATABASE_NAME = "poketa.db"

        fun create(context: Context, passphrase: ByteArray): PoketaDatabase {
            System.loadLibrary("sqlcipher")
            val factory = SupportOpenHelperFactory(passphrase, null, false)
            return Room.databaseBuilder(
                context.applicationContext,
                PoketaDatabase::class.java,
                DATABASE_NAME
            )
                .openHelperFactory(factory)
                .build()
        }
    }
}
