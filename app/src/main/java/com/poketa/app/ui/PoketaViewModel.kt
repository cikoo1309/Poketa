package com.poketa.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.poketa.app.PoketaApplication
import com.poketa.app.ai.ChatTurn
import com.poketa.app.ai.ModelSpec
import com.poketa.app.core.model.BillRecurrence
import com.poketa.app.core.model.CategoryEntity
import com.poketa.app.core.model.CategoryKind
import com.poketa.app.core.model.InsightFeedback
import com.poketa.app.core.model.MemoryPreferenceEntity
import com.poketa.app.core.model.TransactionType
import com.poketa.app.core.util.OpResult
import com.poketa.app.data.prefs.UserPreferences
import com.poketa.app.data.prefs.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

data class ChatUiMessage(
    val id: Long,
    val fromUser: Boolean,
    val text: String,
    val modeLabel: String? = null,
    val sources: List<String> = emptyList(),
    val notice: String? = null,
    val proposals: Int = 0,
    val pending: Boolean = false
)

class PoketaViewModel(application: Application) : AndroidViewModel(application) {
    val container = (application as PoketaApplication).container
    private val repo = container.repository
    private val db = container.database
    private val prefs = container.preferences

    val settings: StateFlow<UserSettings> = prefs.settings.stateIn(viewModelScope, SharingStarted.Eagerly, UserSettings())
    val settingsLoaded: StateFlow<Boolean> = prefs.settings.map { true }.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val account = repo.observeAccount().stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val categories = repo.observeCategories().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val transactions = repo.observeTransactions().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val budgets = repo.observeBudgets().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val goals = repo.observeGoals().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val contributions = repo.observeContributions().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val bills = repo.observeBills().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val occurrences = repo.observeOccurrences().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val insights = repo.observeInsights().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val memoryItems = db.memoryDao().observeItems().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val proposals = db.memoryDao().observeProposals().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val memoryEvents = db.memoryDao().observeRecentEvents(50).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val memoryPreferences = db.memoryDao().observePreferences().stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val memorySummaries = db.memoryDao().observeSummaries().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val downloadState = container.modelManager.downloadState

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _chat = MutableStateFlow<List<ChatUiMessage>>(emptyList())
    val chat: StateFlow<List<ChatUiMessage>> = _chat.asStateFlow()
    private val _asking = MutableStateFlow(false)
    val asking: StateFlow<Boolean> = _asking.asStateFlow()
    private var nextChatId = 1L
    private val transactionSaveCoordinator by lazy {
        TransactionSaveCoordinator(
            scope = viewModelScope,
            addTransaction = { type, amount, categoryId, date, description ->
                repo.addTransaction(type, amount, categoryId, date, description)
            },
            updateTransaction = { id, type, amount, categoryId, date, description ->
                repo.updateTransaction(id, type, amount, categoryId, date, description)
            },
            onSaved = { isNew -> toast(if (isNew) "Transaksi disimpan" else "Transaksi diperbarui") },
            onError = { toast(it) },
            afterMutation = { afterMutation() }
        )
    }

    fun clearMessage() {
        _message.value = null
    }

    private fun toast(text: String) {
        _message.value = text
    }

    private fun afterMutation() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                container.insightService.refresh()
                container.proactiveNotifier.dispatchPendingInsights()
            }
        }
    }

    private fun launchOp(
        successMessage: String? = null,
        onSuccess: (() -> Unit)? = null,
        block: suspend () -> OpResult<*>
    ) {
        viewModelScope.launch {
            when (val result = block()) {
                is OpResult.Success -> {
                    onSuccess?.invoke()
                    if (successMessage != null) toast(successMessage)
                    afterMutation()
                }
                is OpResult.Failure -> toast(result.message)
            }
        }
    }

    fun editPrefs(block: suspend UserPreferences.() -> Unit) {
        viewModelScope.launch {
            prefs.block()
            launch(Dispatchers.IO) { runCatching { container.proactiveNotifier.dispatchPendingInsights() } }
        }
    }

    fun onNotificationPermissionChanged() {
        viewModelScope.launch(Dispatchers.IO) { runCatching { container.proactiveNotifier.dispatchPendingInsights() } }
    }

    fun saveOpeningBalance(amount: Long, onDone: () -> Unit = {}) =
        launchOp("Saldo awal disimpan", onDone) { repo.setOpeningBalance(amount) }

    fun completeOnboarding(openingBalance: Long, onDone: () -> Unit) {
        viewModelScope.launch {
            when (val result = repo.setOpeningBalance(openingBalance)) {
                is OpResult.Failure -> toast(result.message)
                is OpResult.Success -> {
                    prefs.setOnboardingCompleted(true)
                    onDone()
                    afterMutation()
                }
            }
        }
    }

    fun addCategory(name: String, kind: CategoryKind, iconKey: String = "category", onDone: () -> Unit = {}) =
        launchOp("Kategori ditambahkan", onDone) { repo.addCategory(name, kind, iconKey) }

    fun deleteCategory(category: CategoryEntity) =
        launchOp("Kategori dihapus") { repo.deleteCategory(category) }

    fun saveTransaction(
        editId: Long?,
        type: TransactionType,
        amount: Long,
        categoryId: Long?,
        date: LocalDate,
        description: String?,
        onDone: () -> Unit = {}
    ) = transactionSaveCoordinator.save(editId, type, amount, categoryId, date, description, onDone)

    fun deleteTransaction(id: Long, onDone: () -> Unit = {}) = launchOp("Transaksi dihapus", onDone) { repo.deleteTransaction(id) }

    fun saveBudget(categoryId: Long, limitAmount: Long, year: Int, month: Int, onDone: () -> Unit = {}) =
        launchOp("Anggaran disimpan", onDone) { repo.saveBudget(categoryId, limitAmount, year, month) }

    fun deleteBudget(id: Long) = launchOp("Anggaran dihapus") { repo.deleteBudget(id) }

    fun saveGoal(goalId: Long?, name: String, targetAmount: Long, targetDate: LocalDate?, colorKey: String, onDone: () -> Unit = {}) =
        launchOp(if (goalId == null) "Target tabungan dibuat" else "Target tabungan diperbarui", onDone) {
            repo.saveGoal(goalId, name, targetAmount, targetDate, colorKey)
        }

    fun deleteGoal(id: Long) = launchOp("Target tabungan dihapus") { repo.deleteGoal(id) }

    fun addContribution(
        goalId: Long,
        amount: Long,
        date: LocalDate,
        note: String?,
        linkToExpense: Boolean,
        onDone: () -> Unit = {}
    ) = launchOp("Kontribusi dicatat", onDone) { repo.addContribution(goalId, amount, date, note, linkToExpense) }

    fun deleteContribution(id: Long) = launchOp("Kontribusi dihapus") { repo.deleteContribution(id) }

    fun saveBill(
        billId: Long?,
        name: String,
        amount: Long,
        categoryId: Long?,
        recurrence: BillRecurrence,
        dueDayOfMonth: Int,
        startDate: LocalDate,
        endDate: LocalDate?,
        onDone: () -> Unit = {}
    ) = launchOp(if (billId == null) "Tagihan dibuat" else "Tagihan diperbarui", onDone) {
        repo.saveBill(billId, name, amount, categoryId, recurrence, dueDayOfMonth, startDate, endDate)
    }

    fun setBillActive(id: Long, active: Boolean) =
        launchOp(if (active) "Tagihan diaktifkan kembali" else "Tagihan dihentikan") { repo.setBillActive(id, active) }

    fun deleteBill(id: Long) = launchOp("Tagihan dihapus") { repo.deleteBill(id) }

    fun payOccurrence(occurrenceId: Long, paidDate: LocalDate, onDone: () -> Unit = {}) =
        launchOp("Tagihan ditandai lunas dan transaksi pembayaran dicatat", onDone) {
            repo.markOccurrencePaid(occurrenceId, paidDate)
        }

    fun skipOccurrence(occurrenceId: Long) = launchOp("Tagihan dilewati") { repo.skipOccurrence(occurrenceId) }

    fun dismissInsight(id: Long) {
        viewModelScope.launch { container.insightService.dismiss(id) }
    }

    fun setInsightFeedback(id: Long, feedback: InsightFeedback) {
        viewModelScope.launch { container.insightService.setFeedback(id, feedback) }
    }

    fun refreshInsights(showToast: Boolean = false) {
        viewModelScope.launch {
            runCatching {
                repo.refreshInsights()
                container.proactiveNotifier.dispatchPendingInsights()
            }
            if (showToast) toast("Wawasan diperbarui")
        }
    }

    fun approveProposal(id: Long, editedContent: String? = null, onDone: () -> Unit = {}) =
        launchOp("Usulan disimpan ke memori", onDone) {
            if (container.memoryEngine.approveProposal(id, editedContent)) OpResult.Success(Unit)
            else OpResult.Failure("Usulan tidak dapat disetujui")
        }

    fun rejectProposal(id: Long) =
        launchOp("Usulan ditolak dan tidak akan diajukan lagi") {
            if (container.memoryEngine.rejectProposal(id)) OpResult.Success(Unit)
            else OpResult.Failure("Usulan tidak dapat ditolak")
        }

    fun editMemory(id: String, content: String, onDone: () -> Unit = {}) =
        launchOp("Memori diperbarui", onDone) {
            if (container.memoryEngine.editMemory(id, content)) OpResult.Success(Unit)
            else OpResult.Failure("Memori gagal diperbarui")
        }

    fun setMemoryPinned(id: String, pinned: Boolean) =
        launchOp(if (pinned) "Memori disematkan" else "Sematan memori dilepas") {
            if (container.memoryEngine.setPinned(id, pinned)) OpResult.Success(Unit)
            else OpResult.Failure("Sematan memori gagal diperbarui")
        }

    fun deleteMemory(id: String) =
        launchOp("Memori dihapus") {
            container.memoryEngine.deleteMemory(id)
            OpResult.Success(Unit)
        }

    fun clearAllMemories() =
        launchOp("Semua memori AI dihapus") {
            container.memoryEngine.clearAllMemories()
            OpResult.Success(Unit)
        }

    fun updateMemoryPreferences(preferences: MemoryPreferenceEntity) {
        viewModelScope.launch {
            runCatching {
                container.memoryEngine.updatePreferences(preferences)
                container.memoryEngine.pruneExpiredMemories()
            }.onSuccess { removed ->
                if (removed > 0) toast("Preferensi disimpan; $removed memori lama dihapus")
                afterMutation()
            }.onFailure {
                toast("Preferensi memori gagal disimpan")
            }
        }
    }

    fun regenerateSummaries() =
        launchOp("Ringkasan memori diperbarui") {
            container.memoryEngine.rebuildSummaries()
            OpResult.Success(Unit)
        }

    suspend fun evidenceFor(memoryId: String) = db.memoryDao().getEvidence(memoryId)

    fun sendChat(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || _asking.value) return
        val history = _chat.value.filter { !it.pending }.map {
            ChatTurn(if (it.fromUser) ChatTurn.ROLE_USER else ChatTurn.ROLE_MODEL, it.text)
        }
        _chat.value = _chat.value + ChatUiMessage(nextChatId++, true, clean)
        _chat.value = _chat.value + ChatUiMessage(nextChatId++, false, "", pending = true)
        _asking.value = true
        viewModelScope.launch {
            val reply = runCatching { container.assistantOrchestrator.ask(clean, history) }.getOrNull()
            val updated = _chat.value.filterNot { it.pending }.toMutableList()
            if (reply != null) {
                updated += ChatUiMessage(
                    id = nextChatId++,
                    fromUser = false,
                    text = reply.text,
                    modeLabel = reply.modeLabel,
                    sources = reply.sources,
                    notice = reply.modelNotice,
                    proposals = reply.proposalsCreated
                )
            } else {
                updated += ChatUiMessage(
                    id = nextChatId++,
                    fromUser = false,
                    text = "Maaf, terjadi kesalahan saat menyusun jawaban. Silakan coba lagi.",
                    modeLabel = "Kesalahan"
                )
            }
            _chat.value = updated
            _asking.value = false
        }
    }

    fun clearChat() {
        _chat.value = emptyList()
    }

    fun downloadModel(spec: ModelSpec) {
        container.assistantOrchestrator.startDownload(spec)
    }

    fun cancelDownload() {
        container.assistantOrchestrator.cancelDownload()
    }

    fun deleteModel(spec: ModelSpec) {
        container.liteRtEngine.closeQuietly()
        if (container.modelManager.delete(spec)) toast("Model ${spec.displayName} dihapus dari perangkat")
    }

    fun exportEncrypted(passphrase: String, uri: Uri, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val bytes = container.backupManager.exportEncrypted(passphrase.toCharArray())
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: error("Tujuan berkas tidak dapat dibuka")
                }
            }
            if (result.isSuccess) {
                toast("Cadangan terenkripsi berhasil disimpan")
                onDone(true)
            } else {
                toast("Gagal mengekspor cadangan: ${result.exceptionOrNull()?.message ?: "kesalahan tidak diketahui"}")
                onDone(false)
            }
        }
    }

    fun exportPlain(uri: Uri, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val json = container.backupManager.exportJson()
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                        ?: error("Tujuan berkas tidak dapat dibuka")
                }
            }
            if (result.isSuccess) {
                toast("Cadangan JSON polos berhasil disimpan")
                onDone(true)
            } else {
                toast("Gagal mengekspor cadangan: ${result.exceptionOrNull()?.message ?: "kesalahan tidak diketahui"}")
                onDone(false)
            }
        }
    }

    fun importBackup(
        uri: Uri,
        passphrase: String,
        onError: ((String) -> Unit)? = null,
        onDone: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val bytes = getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Berkas tidak dapat dibaca")
                    container.backupManager.restoreFromFile(bytes, passphrase.takeIf { it.isNotEmpty() }?.toCharArray())
                }
            }
            val outcome = result.getOrNull()
            when {
                result.isFailure -> {
                    val message = "Gagal membaca berkas cadangan: ${result.exceptionOrNull()?.message ?: "kesalahan tidak diketahui"}"
                    if (onError != null) onError(message) else toast(message)
                    onDone(false)
                }
                outcome is OpResult.Success -> {
                    container.liteRtEngine.closeQuietly()
                    toast("Restore selesai: ${outcome.data} transaksi dipulihkan")
                    afterMutation()
                    onDone(true)
                }
                outcome is OpResult.Failure -> {
                    if (onError != null) onError(outcome.message) else toast(outcome.message)
                    onDone(false)
                }
                else -> {
                    val message = "Restore gagal: hasil tidak diketahui"
                    if (onError != null) onError(message) else toast(message)
                    onDone(false)
                }
            }
        }
    }

    fun wipeAllData(onDone: () -> Unit) {
        viewModelScope.launch {
            runCatching { container.wipeAllData() }
                .onFailure { toast("Gagal menghapus data: ${it.message ?: "kesalahan tidak diketahui"}") }
            _chat.value = emptyList()
            onDone()
        }
    }
}
