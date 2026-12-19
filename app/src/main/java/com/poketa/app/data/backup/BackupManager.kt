package com.poketa.app.data.backup

import androidx.room.withTransaction
import com.poketa.app.core.finance.MoneyRules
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
        validate(payload)?.let { return OpResult.Failure(it) }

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

    private fun validate(p: BackupPayload): String? {
        fun bad(message: String): String = "Data cadangan tidak valid: $message"
        if (p.format != BackupPayload.FORMAT) return "Berkas ini bukan cadangan Poketa"
        if (p.version != BackupPayload.VERSION) return "Versi cadangan tidak didukung"
        val categories = p.categories ?: return bad("daftar kategori tidak ditemukan")
        if (categories.isEmpty()) return bad("cadangan tidak berisi kategori")
        val categoryIds = categories.map { it.id }.toSet()
        val transactions = p.transactions.orEmpty()
        val budgets = p.budgets.orEmpty()
        val goals = p.goals.orEmpty()
        val contributions = p.contributions.orEmpty()
        val bills = p.bills.orEmpty()
        val occurrences = p.occurrences.orEmpty()
        val insights = p.insights.orEmpty()

        if (transactions.any { it.amount <= 0L || it.amount > MoneyRules.MAX_AMOUNT }) return bad("nominal transaksi di luar rentang")
        if (transactions.any { it.accountId != AccountEntity.PRIMARY_ACCOUNT_ID }) return bad("akun transaksi tidak dikenal")
        if (transactions.any { it.categoryId != null && it.categoryId !in categoryIds }) return bad("kategori transaksi tidak ditemukan")
        if (transactions.map { it.idempotencyKey }.toSet().size != transactions.size) return bad("kunci idempotensi transaksi duplikat")

        if (budgets.any { it.limitAmount < 0L || it.limitAmount > MoneyRules.MAX_AMOUNT }) return bad("batas anggaran di luar rentang")
        if (budgets.any { it.categoryId !in categoryIds }) return bad("kategori anggaran tidak ditemukan")
        if (budgets.any { it.periodMonth !in 1..12 || it.periodYear !in MoneyRules.MIN_VALID_YEAR..(MoneyRules.MIN_VALID_YEAR + 200) }) return bad("periode anggaran tidak valid")
        if (budgets.map { Triple(it.categoryId, it.periodYear, it.periodMonth) }.toSet().size != budgets.size) return bad("anggaran ganda pada periode yang sama")

        if (goals.any { it.targetAmount <= 0L || it.targetAmount > MoneyRules.MAX_AMOUNT }) return bad("target tabungan di luar rentang")
        val goalIds = goals.map { it.id }.toSet()
        if (contributions.any { it.amount <= 0L || it.amount > MoneyRules.MAX_AMOUNT }) return bad("nominal kontribusi di luar rentang")
        if (contributions.any { it.goalId !in goalIds }) return bad("target kontribusi tidak ditemukan")
        if (contributions.map { it.idempotencyKey }.toSet().size != contributions.size) return bad("kunci idempotensi kontribusi duplikat")

        if (bills.any { it.amount <= 0L || it.amount > MoneyRules.MAX_AMOUNT }) return bad("nominal tagihan di luar rentang")
        if (bills.any { it.categoryId != null && it.categoryId !in categoryIds }) return bad("kategori tagihan tidak ditemukan")
        val billIds = bills.map { it.id }.toSet()
        if (occurrences.any { it.billId !in billIds }) return bad("tagihan pada jadwal tidak ditemukan")
        if (occurrences.any { it.amount <= 0L || it.amount > MoneyRules.MAX_AMOUNT }) return bad("nominal jadwal tagihan di luar rentang")
        if (occurrences.map { it.billId to it.periodKey }.toSet().size != occurrences.size) return bad("jadwal tagihan ganda")
        val txIds = transactions.map { it.id }.toSet()
        if (occurrences.any { it.transactionId != null && it.transactionId !in txIds }) return bad("transaksi pembayaran tagihan tidak ditemukan")
        if (contributions.any { it.linkedTransactionId != null && it.linkedTransactionId !in txIds }) return bad("transaksi kontribusi tidak ditemukan")
        if (p.account == null && transactions.isNotEmpty()) return bad("data akun tidak ditemukan")

        if (insights.map { it.dedupKey }.toSet().size != insights.size) return bad("kunci wawasan ganda")
        val memoryItems = p.memoryItems.orEmpty()
        val memoryIds = memoryItems.map { it.id }.toSet()
        if (memoryItems.map { it.id }.toSet().size != memoryItems.size) return bad("id memori ganda")
        if (p.memoryEvidence.orEmpty().any { it.memoryId !in memoryIds }) return bad("bukti memori tidak memiliki memori")
        if (p.memoryRelations.orEmpty().any { it.fromMemoryId !in memoryIds || it.toMemoryId !in memoryIds }) return bad("relasi memori tidak lengkap")
        return null
    }
}
