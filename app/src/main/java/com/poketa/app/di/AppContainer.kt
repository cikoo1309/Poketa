package com.poketa.app.di

import android.content.ComponentCallbacks2
import android.content.Context
import androidx.room.withTransaction
import com.poketa.app.ai.AssistantOrchestrator
import com.poketa.app.ai.LiteRtEngine
import com.poketa.app.ai.ModelManager
import com.poketa.app.cognitive.memory.MemoryEngine
import com.poketa.app.core.security.CryptoManager
import com.poketa.app.data.FinanceRepository
import com.poketa.app.data.backup.BackupManager
import com.poketa.app.data.local.PoketaDatabase
import com.poketa.app.data.prefs.UserPreferences
import com.poketa.app.proactive.ProactiveNotifier
import com.poketa.app.proactive.ProactiveScheduler
import com.poketa.app.proactive.detection.InsightService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(private val context: Context) {
    private val appContext = context.applicationContext

    val cryptoManager: CryptoManager by lazy { CryptoManager(appContext) }
    val database: PoketaDatabase by lazy {
        PoketaDatabase.create(appContext, cryptoManager.getOrCreateDatabasePassphrase())
    }
    val preferences: UserPreferences by lazy { UserPreferences(appContext) }
    val memoryEngine: MemoryEngine by lazy { MemoryEngine(database) }
    val insightService: InsightService by lazy { InsightService(database) }
    val repository: FinanceRepository by lazy {
        FinanceRepository(database, preferences, memoryEngine, insightService)
    }
    val proactiveNotifier: ProactiveNotifier by lazy {
        ProactiveNotifier(appContext, preferences, database)
    }
    val backupManager: BackupManager by lazy { BackupManager(database) }
    val modelManager: ModelManager by lazy { ModelManager(appContext) }
    val liteRtEngine: LiteRtEngine by lazy { LiteRtEngine(appContext) }
    val assistantOrchestrator: AssistantOrchestrator by lazy {
        AssistantOrchestrator(database, preferences, modelManager, memoryEngine, liteRtEngine)
    }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun initializeAsync() {
        appScope.launch {
            runCatching {
                repository.ensureSeeded()
                memoryEngine.pruneExpiredMemories()
                repository.refreshInsights()
                proactiveNotifier.dispatchPendingInsights()
            }
            runCatching { ProactiveScheduler.schedule(appContext) }
        }
    }

    fun onTrimMemory(level: Int) {
        if (level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            appScope.launch { runCatching { liteRtEngine.closeWhenIdle() } }
        }
    }

    suspend fun wipeAllData() {
        database.withTransaction {
            val mem = database.memoryDao()
            database.billDao().deleteAllOccurrences()
            database.billDao().deleteAllBills()
            database.savingsDao().deleteAllContributions()
            database.savingsDao().deleteAllGoals()
            database.budgetDao().deleteAll()
            database.transactionDao().deleteAll()
            database.categoryDao().deleteAll()
            database.accountDao().deleteAll()
            mem.deleteAllEvidence()
            mem.deleteAllRelations()
            mem.deleteAllSummaries()
            mem.deleteAllEvents()
            mem.deleteAllProposals()
            mem.deleteAllItems()
            mem.deleteAllPreferences()
            database.insightDao().deleteAll()
        }
        preferences.resetAll()
        proactiveNotifier.cancelAll()
        repository.ensureSeeded()
        memoryEngine.ensureDefaults()
        runCatching { repository.refreshInsights() }
    }
}
