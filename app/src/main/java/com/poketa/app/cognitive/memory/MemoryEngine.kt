package com.poketa.app.cognitive.memory

import androidx.room.withTransaction
import com.poketa.app.core.model.ApprovalStatus
import com.poketa.app.core.model.BillEntity
import com.poketa.app.core.model.BillOccurrenceEntity
import com.poketa.app.core.model.BillRecurrence
import com.poketa.app.core.model.BudgetEntity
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
import com.poketa.app.core.util.DateFormats
import com.poketa.app.core.util.Money
import com.poketa.app.data.local.PoketaDatabase
import java.time.Duration
import java.time.Instant
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID

class MemoryEngine(private val db: PoketaDatabase) {
    private val dao = db.memoryDao()

    suspend fun ensureDefaults() {
        if (dao.getPreferences() == null) {
            dao.upsertPreferences(MemoryPreferenceEntity())
        }
    }

    suspend fun preferences(): MemoryPreferenceEntity =
        dao.getPreferences() ?: MemoryPreferenceEntity().also { dao.upsertPreferences(it) }

    suspend fun updatePreferences(preferences: MemoryPreferenceEntity) {
        dao.upsertPreferences(preferences.copy(id = 1))
        dao.insertEvent(
            MemoryEventEntity(
                eventType = "PREFERENCES_UPDATED",
                description = "Preferensi memori diperbarui pengguna"
            )
        )
    }

    private fun sourceTypeFor(evidenceKind: String): MemorySourceType = when (evidenceKind) {
        "BUDGET" -> MemorySourceType.BUDGET
        "BILL", "BILL_PAYMENT" -> MemorySourceType.BILL
        "GOAL" -> MemorySourceType.SAVINGS_GOAL
        "TRANSACTION" -> MemorySourceType.TRANSACTION
        "CONVERSATION" -> MemorySourceType.CONVERSATION
        "USER_INPUT", "USER_EDIT" -> MemorySourceType.USER_INPUT
        else -> MemorySourceType.APP_EVENT
    }

    private suspend fun upsertFromAppEvent(
        sourceRef: String,
        type: MemoryType,
        content: String,
        evidenceKind: String,
        evidenceRefId: String?,
        evidenceDescription: String,
        now: Instant = Instant.now()
    ) {
        val prefs = preferences()
        if (!prefs.autoCaptureAppEvents) return
        db.withTransaction {
            val existing = dao.getBySourceRef(sourceRef)
            if (existing != null) {
                val changed = existing.content != content || existing.state != MemoryState.OBSERVED
                dao.updateItem(
                    existing.copy(
                        content = content,
                        state = MemoryState.OBSERVED,
                        updatedAt = now,
                        lastVerifiedAt = now
                    )
                )
                if (changed) {
                    dao.insertEvidence(
                        MemoryEvidenceEntity(
                            memoryId = existing.id,
                            kind = evidenceKind,
                            refId = evidenceRefId,
                            description = evidenceDescription,
                            createdAt = now
                        )
                    )
                    dao.insertEvent(
                        MemoryEventEntity(
                            memoryId = existing.id,
                            eventType = "UPDATED",
                            description = "Diperbarui dari kejadian aplikasi: $evidenceDescription",
                            createdAt = now
                        )
                    )
                }
            } else {
                val id = "mem_${UUID.randomUUID()}"
                dao.upsertItem(
                    MemoryItemEntity(
                        id = id,
                        type = type,
                        content = content,
                        state = MemoryState.OBSERVED,
                        sourceType = sourceTypeFor(evidenceKind),
                        sourceRef = sourceRef,
                        createdAt = now,
                        updatedAt = now,
                        lastVerifiedAt = now,
                        approvalStatus = ApprovalStatus.NOT_REQUIRED
                    )
                )
                dao.insertEvidence(
                    MemoryEvidenceEntity(
                        memoryId = id,
                        kind = evidenceKind,
                        refId = evidenceRefId,
                        description = evidenceDescription,
                        createdAt = now
                    )
                )
                dao.insertEvent(
                    MemoryEventEntity(
                        memoryId = id,
                        eventType = "CREATED",
                        description = "Dibuat otomatis dari kejadian aplikasi: $evidenceDescription",
                        createdAt = now
                    )
                )
            }
        }
    }

    private suspend fun markStale(sourceRef: String, description: String, now: Instant = Instant.now()) {
        val existing = dao.getBySourceRef(sourceRef) ?: return
        if (existing.state == MemoryState.STALE || existing.state == MemoryState.SUPERSEDED) return
        dao.updateItem(existing.copy(state = MemoryState.STALE, updatedAt = now))
        dao.insertEvent(
            MemoryEventEntity(
                memoryId = existing.id,
                eventType = "STALE",
                description = description,
                createdAt = now
            )
        )
    }

    suspend fun recordBudgetSet(budget: BudgetEntity, categoryName: String) {
        val period = YearMonth.of(budget.periodYear, budget.periodMonth)
        val content = "Anggaran ${categoryName} ditetapkan ${Money.format(budget.limitAmount)} untuk ${DateFormats.formatMonthYear(period)}."
        upsertFromAppEvent(
            sourceRef = "budget:${budget.categoryId}",
            type = MemoryType.FINANCIAL_FACT,
            content = content,
            evidenceKind = "BUDGET",
            evidenceRefId = budget.id.toString(),
            evidenceDescription = "Anggaran kategori ${categoryName} periode ${DateFormats.formatMonthYear(period)}"
        )
    }

    suspend fun recordBudgetRemoved(categoryId: Long) {
        markStale("budget:$categoryId", "Anggaran kategori dihapus pengguna")
    }

    suspend fun recordGoalCreated(goal: SavingsGoalEntity) {
        val deadline = goal.targetDate?.let { " dengan target waktu ${DateFormats.formatDate(it)}" } ?: ""
        val content = "Target keuangan \"${goal.name}\" sebesar ${Money.format(goal.targetAmount)}$deadline."
        upsertFromAppEvent(
            sourceRef = "goal:${goal.id}",
            type = MemoryType.GOAL,
            content = content,
            evidenceKind = "GOAL",
            evidenceRefId = goal.id.toString(),
            evidenceDescription = "Target tabungan ${goal.name} dibuat pengguna"
        )
    }

    suspend fun recordGoalCompleted(goal: SavingsGoalEntity, completedOn: java.time.LocalDate) {
        val content = "Target keuangan \"${goal.name}\" sebesar ${Money.format(goal.targetAmount)} tercapai pada ${DateFormats.formatDate(completedOn)}."
        upsertFromAppEvent(
            sourceRef = "goal-completed:${goal.id}",
            type = MemoryType.EPISODIC,
            content = content,
            evidenceKind = "GOAL",
            evidenceRefId = goal.id.toString(),
            evidenceDescription = "Kontribusi mencapai target ${goal.name}"
        )
    }

    suspend fun recordGoalRemoved(goalId: Long) {
        markStale("goal:$goalId", "Target tabungan dihapus pengguna")
    }

    suspend fun recordBillCreated(bill: BillEntity) {
        val schedule = when (bill.recurrence) {
            BillRecurrence.ONCE -> "jatuh tempo sekali pada ${DateFormats.formatDate(bill.startDate)}"
            BillRecurrence.WEEKLY -> {
                val day = bill.startDate.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.forLanguageTag("id-ID"))
                "jatuh tempo setiap hari $day"
            }
            BillRecurrence.MONTHLY -> "jatuh tempo setiap tanggal ${bill.dueDayOfMonth} setiap bulan"
            BillRecurrence.YEARLY -> "jatuh tempo setiap tanggal ${bill.dueDayOfMonth} bulan ${DateFormats.formatMonthShort(YearMonth.of(bill.startDate.year, bill.startDate.monthValue))}"
        }
        val content = "Tagihan \"${bill.name}\" sebesar ${Money.format(bill.amount)} $schedule."
        upsertFromAppEvent(
            sourceRef = "bill:${bill.id}",
            type = MemoryType.FINANCIAL_FACT,
            content = content,
            evidenceKind = "BILL",
            evidenceRefId = bill.id.toString(),
            evidenceDescription = "Tagihan ${bill.name} dibuat pengguna"
        )
    }

    suspend fun recordBillCancelled(billId: Long) {
        markStale("bill:$billId", "Tagihan dihentikan pengguna")
    }

    suspend fun recordBillPaid(bill: BillEntity, occurrence: BillOccurrenceEntity, transactionId: Long, paidOn: java.time.LocalDate) {
        val content = "Tagihan \"${bill.name}\" sebesar ${Money.format(occurrence.amount)} dibayar pada ${DateFormats.formatDate(paidOn)}."
        upsertFromAppEvent(
            sourceRef = "bill-paid:${occurrence.id}",
            type = MemoryType.EPISODIC,
            content = content,
            evidenceKind = "BILL_PAYMENT",
            evidenceRefId = transactionId.toString(),
            evidenceDescription = "Pembayaran tagihan ${bill.name} periode ${occurrence.periodKey} tercatat sebagai transaksi #$transactionId"
        )
    }

    suspend fun recordOpeningBalance(accountName: String, openingBalance: Long) {
        val content = "Saldo awal $accountName yang tercatat: ${Money.format(openingBalance)}. " +
            "Nilai ini berasal dari data yang dimasukkan pengguna dan bukan saldo bank terverifikasi."
        upsertFromAppEvent(
            sourceRef = "account:opening_balance",
            type = MemoryType.FINANCIAL_FACT,
            content = content,
            evidenceKind = "USER_INPUT",
            evidenceRefId = "account:1",
            evidenceDescription = "Saldo awal diperbarui pengguna"
        )
    }

    suspend fun proposeFromConversation(
        type: MemoryType,
        content: String,
        reason: String,
        sourceSnippet: String?,
        now: Instant = Instant.now()
    ): Long? {
        val clean = content.trim()
        if (clean.isEmpty()) return null
        val key = MemoryTextNormalizer.dedupeKey(clean)
        if (key.isEmpty()) return null
        val prefs = preferences()
        if (!prefs.allowInferredProposals) return null
        val allProposals = dao.getAllProposals()
        val sameKey = allProposals.filter { MemoryTextNormalizer.dedupeKey(it.content) == key }
        if (sameKey.any { it.state == ProposalState.REJECTED || it.state == ProposalState.APPROVED }) return null
        val matchesActiveMemory = dao.getItems().any {
            (it.state == MemoryState.CONFIRMED || it.state == MemoryState.OBSERVED) &&
                MemoryTextNormalizer.dedupeKey(it.content) == key
        }
        if (matchesActiveMemory) return null
        sameKey.firstOrNull { it.state == ProposalState.PENDING }?.let { return it.id }
        if (isProposalRateLimited(allProposals, now)) return null
        val id = dao.insertProposal(
            MemoryProposalEntity(
                type = type,
                content = clean,
                reason = reason,
                sourceSnippet = sourceSnippet?.take(280),
                state = ProposalState.PENDING,
                createdAt = now
            )
        )
        dao.insertEvent(
            MemoryEventEntity(
                eventType = "PROPOSAL_CREATED",
                description = "Usulan memori baru menunggu persetujuan pengguna",
                createdAt = now
            )
        )
        return id
    }

    private fun isProposalRateLimited(proposals: List<MemoryProposalEntity>, now: Instant): Boolean {
        val cutoff = now.minus(PROPOSAL_RATE_WINDOW)
        return proposals.count { it.createdAt.isAfter(cutoff) } >= MAX_PROPOSALS_PER_WINDOW
    }

    suspend fun approveProposal(proposalId: Long, editedContent: String? = null): Boolean {
        return db.withTransaction {
            val proposal = dao.getProposal(proposalId) ?: return@withTransaction false
            if (proposal.state != ProposalState.PENDING) return@withTransaction false
            val now = Instant.now()
            val finalContent = (editedContent?.trim().takeUnless { it.isNullOrEmpty() }) ?: proposal.content
            dao.updateProposal(proposal.copy(state = ProposalState.APPROVED, decidedAt = now))
            val memoryId = "mem_${UUID.randomUUID()}"
            dao.upsertItem(
                MemoryItemEntity(
                    id = memoryId,
                    type = proposal.type,
                    content = finalContent,
                    state = MemoryState.CONFIRMED,
                    sourceType = MemorySourceType.CONVERSATION,
                    sourceRef = "proposal:${proposal.id}",
                    createdAt = now,
                    updatedAt = now,
                    lastVerifiedAt = now,
                    approvalStatus = ApprovalStatus.APPROVED
                )
            )
            val snippet = proposal.sourceSnippet?.let { " Cuplikan: \"$it\"" } ?: ""
            dao.insertEvidence(
                MemoryEvidenceEntity(
                    memoryId = memoryId,
                    kind = "CONVERSATION",
                    refId = proposal.id.toString(),
                    description = "Disetujui pengguna dari usulan percakapan. Alasan usulan: ${proposal.reason}.$snippet",
                    createdAt = now
                )
            )
            dao.insertEvent(
                MemoryEventEntity(
                    memoryId = memoryId,
                    eventType = "APPROVED",
                    description = "Usulan memori disetujui pengguna",
                    createdAt = now
                )
            )
            true
        }
    }

    suspend fun rejectProposal(proposalId: Long): Boolean {
        return db.withTransaction {
            val proposal = dao.getProposal(proposalId) ?: return@withTransaction false
            if (proposal.state != ProposalState.PENDING) return@withTransaction false
            dao.updateProposal(proposal.copy(state = ProposalState.REJECTED, decidedAt = Instant.now()))
            dao.insertEvent(
                MemoryEventEntity(
                    eventType = "PROPOSAL_REJECTED",
                    description = "Usulan memori ditolak pengguna dan tidak akan diajukan kembali"
                )
            )
            true
        }
    }

    suspend fun editMemory(memoryId: String, newContent: String): Boolean {
        val clean = newContent.trim()
        if (clean.isEmpty()) return false
        return db.withTransaction {
            val item = dao.getItem(memoryId) ?: return@withTransaction false
            val now = Instant.now()
            dao.updateItem(
                item.copy(
                    content = clean,
                    state = MemoryState.CONFIRMED,
                    approvalStatus = ApprovalStatus.APPROVED,
                    updatedAt = now,
                    lastVerifiedAt = now
                )
            )
            dao.insertEvidence(
                MemoryEvidenceEntity(
                    memoryId = memoryId,
                    kind = "USER_EDIT",
                    refId = null,
                    description = "Konten memori diedit langsung oleh pengguna",
                    createdAt = now
                )
            )
            dao.insertEvent(
                MemoryEventEntity(
                    memoryId = memoryId,
                    eventType = "USER_EDITED",
                    description = "Memori diedit pengguna",
                    createdAt = now
                )
            )
            true
        }
    }

    suspend fun setPinned(memoryId: String, pinned: Boolean, now: Instant = Instant.now()): Boolean =
        db.withTransaction {
            val item = dao.getItem(memoryId) ?: return@withTransaction false
            if (item.pinned == pinned) return@withTransaction true
            dao.updateItem(item.copy(pinned = pinned))
            dao.insertEvent(
                MemoryEventEntity(
                    memoryId = memoryId,
                    eventType = if (pinned) "PINNED" else "UNPINNED",
                    description = if (pinned) "Memori disematkan pengguna" else "Sematan memori dilepas pengguna",
                    createdAt = now
                )
            )
            true
        }

    private suspend fun removeSummariesReferencing(memoryIds: Set<String>) {
        if (memoryIds.isEmpty()) return
        val affected = dao.getSummaries().filter { summary ->
            summary.memoryIdsCsv.split(',').any { it in memoryIds }
        }
        if (affected.isNotEmpty()) dao.deleteSummaries(affected.map { it.id })
    }

    suspend fun pruneExpiredMemories(now: Instant = Instant.now()): Int {
        val retentionDays = preferences().retentionDays
        if (retentionDays <= 0) return 0
        val cutoff = now.minus(Duration.ofDays(retentionDays.toLong()))
        return db.withTransaction {
            val expired = dao.getItems().filter { !it.pinned && it.updatedAt.isBefore(cutoff) }
            if (expired.isEmpty()) return@withTransaction 0
            val ids = expired.map { it.id }
            ids.forEach { id ->
                dao.deleteItem(id)
                dao.deleteEventsFor(id)
            }
            removeSummariesReferencing(ids.toSet())
            rebuildSummaries()
            dao.insertEvent(
                MemoryEventEntity(
                    eventType = "MEMORY_PRUNED",
                    description = "${ids.size} memori lama dihapus otomatis oleh kebijakan retensi ($retentionDays hari)",
                    createdAt = now
                )
            )
            ids.size
        }
    }

    suspend fun deleteMemory(memoryId: String) {
        db.withTransaction {
            val item = dao.getItem(memoryId) ?: return@withTransaction
            dao.deleteItem(memoryId)
            dao.deleteEventsFor(memoryId)
            removeSummariesReferencing(setOf(memoryId))
            rebuildSummaries()
            dao.insertEvent(
                MemoryEventEntity(
                    eventType = "MEMORY_DELETED",
                    description = "Satu memori dihapus pengguna beserta bukti dan ringkasan terkait (${item.type.name})"
                )
            )
        }
    }

    suspend fun clearAllMemories() {
        db.withTransaction {
            dao.deleteAllSummaries()
            dao.deleteAllRelations()
            dao.deleteAllItems()
            dao.deleteAllProposals()
            dao.deleteAllEvents()
            dao.insertEvent(
                MemoryEventEntity(
                    eventType = "MEMORY_CLEARED",
                    description = "Semua data memori AI dihapus pengguna"
                )
            )
        }
    }

    suspend fun rebuildSummaries() {
        val items = dao.getItems().filter { it.state == MemoryState.CONFIRMED || it.state == MemoryState.OBSERVED }
        if (items.isEmpty()) return
        val confirmed = items.count { it.state == MemoryState.CONFIRMED }
        val observed = items.count { it.state == MemoryState.OBSERVED }
        val content = buildString {
            append("Ringkasan ${items.size} memori aktif: $confirmed terkonfirmasi, $observed teramati. ")
            items.take(8).forEachIndexed { index, item ->
                if (index > 0) append(" | ")
                append(item.content)
            }
            if (items.size > 8) append(" | dan ${items.size - 8} memori lain.")
        }
        dao.insertSummary(
            MemorySummaryEntity(
                content = content,
                memoryIdsCsv = items.joinToString(",") { it.id }
            )
        )
    }

    suspend fun buildContext(limit: Int = 20): List<MemoryItemEntity> =
        dao.getContextItems(Instant.now(), limit)

    suspend fun countMemories(): Int = dao.countItems()

    companion object {
        val PROPOSAL_RATE_WINDOW: Duration = Duration.ofMinutes(10)
        const val MAX_PROPOSALS_PER_WINDOW = 10
    }
}
