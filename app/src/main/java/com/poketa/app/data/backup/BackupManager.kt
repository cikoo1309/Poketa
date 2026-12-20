package com.poketa.app.data.backup

import androidx.room.withTransaction
import com.poketa.app.core.model.AccountEntity
import com.poketa.app.core.security.BackupCrypto
import com.poketa.app.core.util.OpResult
import com.poketa.app.data.local.PoketaDatabase
import kotlinx.coroutines.CancellationException
import java.time.Instant

class BackupManager(private val db: PoketaDatabase) {
    private val gson = BackupJson.gson()

    suspend fun buildPayload(): BackupPayload {
        val dbRef = db
        return BackupPayload(
            exportedAtEpochMillis = Instant.now().toEpochMilli(),
            account = dbRef.accountDao().get(),
            categories = dbRef.categoryDao().getAll(),
            transactions = dbRef.transactionDao().getAll(),
            budgets = dbRef.budgetDao().getAll(),
            goals = dbRef.savingsDao().getGoals(),
            contributions = dbRef.savingsDao().getAllContributions(),
            bills = dbRef.billDao().getBills(),
            occurrences = dbRef.billDao().getAllOccurrences(),
            insights = dbRef.insightDao().getAll(),
            memoryItems = dbRef.memoryDao().getItems(),
            memoryEvidence = dbRef.memoryDao().getAllEvidence(),
            memoryProposals = dbRef.memoryDao().getAllProposals(),
            memoryEvents = dbRef.memoryDao().getAllEvents(),
            memoryPreferences = dbRef.memoryDao().getPreferences(),
            memorySummaries = dbRef.memoryDao().getSummaries(),
            memoryRelations = dbRef.memoryDao().getAllRelations()
        )
    }

    suspend fun exportJson(): String = gson.toJson(buildPayload())

    suspend fun exportEncrypted(passphrase: CharArray): ByteArray =
        BackupCrypto.encrypt(exportJson().toByteArray(Charsets.UTF_8), passphrase)

    suspend fun restoreFromFile(bytes: ByteArray, passphrase: CharArray?): OpResult<Int> {
        val json = if (BackupCrypto.isEncrypted(bytes)) {
            if (passphrase == null || passphrase.isEmpty()) {
                return OpResult.Failure("Berkas cadangan terenkripsi. Masukkan frasa sandi terlebih dahulu.")
            }
            val decrypted = try {
                BackupCrypto.decrypt(bytes, passphrase)
            } catch (e: BackupCrypto.BackupCryptoException) {
                return OpResult.Failure(e.message ?: "Gagal membuka berkas cadangan")
            }
            String(decrypted, Charsets.UTF_8)
        } else {
            String(bytes, Charsets.UTF_8)
        }
        return restoreFromJson(json)
    }

    suspend fun restoreFromJson(json: String): OpResult<Int> {
        val payload = try {
            gson.fromJson(json, BackupPayload::class.java)
        } catch (e: Exception) {
            return OpResult.Failure("Berkas cadangan bukan JSON yang valid")
        } ?: return OpResult.Failure("Berkas cadangan kosong atau rusak")
        BackupValidator.validate(payload)?.let { return OpResult.Failure(it) }

        val account = payload.account ?: AccountEntity(id = AccountEntity.PRIMARY_ACCOUNT_ID)
        val categories = payload.categories.orEmpty()
        val transactions = payload.transactions.orEmpty()
        val budgets = payload.budgets.orEmpty()
        val goals = payload.goals.orEmpty()
        val contributions = payload.contributions.orEmpty()
        val bills = payload.bills.orEmpty()
        val occurrences = payload.occurrences.orEmpty()
        val insights = payload.insights.orEmpty()
        val memoryItems = payload.memoryItems.orEmpty()
        val memoryEvidence = payload.memoryEvidence.orEmpty()
        val memoryProposals = payload.memoryProposals.orEmpty()
        val memoryEvents = payload.memoryEvents.orEmpty()
        val memorySummaries = payload.memorySummaries.orEmpty()
        val memoryRelations = payload.memoryRelations.orEmpty()

        return try {
            db.withTransaction {
                val billDao = db.billDao()
                val savingsDao = db.savingsDao()
                val mem = db.memoryDao()
                billDao.deleteAllOccurrences()
                billDao.deleteAllBills()
                savingsDao.deleteAllContributions()
                savingsDao.deleteAllGoals()
                db.budgetDao().deleteAll()
                db.transactionDao().deleteAll()
                db.categoryDao().deleteAll()
                db.accountDao().deleteAll()
                mem.deleteAllEvidence()
                mem.deleteAllRelations()
                mem.deleteAllSummaries()
                mem.deleteAllEvents()
                mem.deleteAllProposals()
                mem.deleteAllItems()
                mem.deleteAllPreferences()
                db.insightDao().deleteAll()

                db.accountDao().upsert(account.copy(id = AccountEntity.PRIMARY_ACCOUNT_ID))
                db.categoryDao().insertAll(categories)
                db.transactionDao().insertAll(transactions)
                db.budgetDao().insertAll(budgets)
                savingsDao.insertGoals(goals)
                savingsDao.insertContributions(contributions)
                billDao.insertBills(bills)
                billDao.insertOccurrencesAll(occurrences)
                db.insightDao().insertAll(insights)
                for (item in memoryItems) mem.upsertItem(item)
                mem.insertEvidenceAll(memoryEvidence)
                mem.insertRelations(memoryRelations)
                mem.insertSummaries(memorySummaries)
                mem.insertProposals(memoryProposals)
                mem.insertEvents(memoryEvents)
                mem.upsertPreferences((payload.memoryPreferences ?: com.poketa.app.core.model.MemoryPreferenceEntity()).copy(id = 1))
            }
            OpResult.Success(transactions.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            OpResult.Failure("Restore gagal: data cadangan tidak konsisten atau rusak")
        }
    }
}
