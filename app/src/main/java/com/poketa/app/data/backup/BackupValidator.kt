package com.poketa.app.data.backup

import com.poketa.app.core.finance.MoneyRules
import com.poketa.app.core.model.AccountEntity

object BackupValidator {
    fun validate(p: BackupPayload): String? {
        fun bad(message: String): String = "Data cadangan tidak valid: $message"
        if (p.format != BackupPayload.FORMAT) return "Berkas ini bukan cadangan Poketa"
        if (p.version != BackupPayload.VERSION) return "Versi cadangan tidak didukung"
        val categories = p.categories ?: return bad("daftar kategori tidak ditemukan")
        if (categories.isEmpty()) return bad("cadangan tidak berisi kategori")
        if (categories.map { it.id }.toSet().size != categories.size) return bad("id kategori ganda")
        if (categories.map { it.name to it.kind }.toSet().size != categories.size) return bad("kategori ganda")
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
        if (transactions.map { it.id }.toSet().size != transactions.size) return bad("id transaksi ganda")
        val transactionOccurrenceIds = transactions.mapNotNull { it.billOccurrenceId }
        if (transactionOccurrenceIds.toSet().size != transactionOccurrenceIds.size) return bad("jadwal tagihan transaksi ganda")

        if (budgets.any { it.limitAmount < 0L || it.limitAmount > MoneyRules.MAX_AMOUNT }) return bad("batas anggaran di luar rentang")
        if (budgets.any { it.categoryId !in categoryIds }) return bad("kategori anggaran tidak ditemukan")
        if (budgets.any { it.periodMonth !in 1..12 || it.periodYear !in MoneyRules.MIN_VALID_YEAR..(MoneyRules.MIN_VALID_YEAR + 200) }) return bad("periode anggaran tidak valid")
        if (budgets.map { Triple(it.categoryId, it.periodYear, it.periodMonth) }.toSet().size != budgets.size) return bad("anggaran ganda pada periode yang sama")
        if (budgets.map { it.id }.toSet().size != budgets.size) return bad("id anggaran ganda")

        if (goals.any { it.targetAmount <= 0L || it.targetAmount > MoneyRules.MAX_AMOUNT }) return bad("target tabungan di luar rentang")
        if (goals.map { it.id }.toSet().size != goals.size) return bad("id target tabungan ganda")
        val goalIds = goals.map { it.id }.toSet()
        if (contributions.any { it.amount <= 0L || it.amount > MoneyRules.MAX_AMOUNT }) return bad("nominal kontribusi di luar rentang")
        if (contributions.any { it.goalId !in goalIds }) return bad("target kontribusi tidak ditemukan")
        if (contributions.map { it.idempotencyKey }.toSet().size != contributions.size) return bad("kunci idempotensi kontribusi duplikat")
        if (contributions.map { it.id }.toSet().size != contributions.size) return bad("id kontribusi ganda")

        if (bills.any { it.amount <= 0L || it.amount > MoneyRules.MAX_AMOUNT }) return bad("nominal tagihan di luar rentang")
        if (bills.any { it.categoryId != null && it.categoryId !in categoryIds }) return bad("kategori tagihan tidak ditemukan")
        if (bills.map { it.id }.toSet().size != bills.size) return bad("id tagihan ganda")
        val billIds = bills.map { it.id }.toSet()
        if (occurrences.any { it.billId !in billIds }) return bad("tagihan pada jadwal tidak ditemukan")
        if (occurrences.any { it.amount <= 0L || it.amount > MoneyRules.MAX_AMOUNT }) return bad("nominal jadwal tagihan di luar rentang")
        if (occurrences.map { it.billId to it.periodKey }.toSet().size != occurrences.size) return bad("jadwal tagihan ganda")
        if (occurrences.map { it.id }.toSet().size != occurrences.size) return bad("id jadwal tagihan ganda")
        val txIds = transactions.map { it.id }.toSet()
        if (occurrences.any { it.transactionId != null && it.transactionId !in txIds }) return bad("transaksi pembayaran tagihan tidak ditemukan")
        val paidTransactionIds = occurrences.mapNotNull { it.transactionId }
        if (paidTransactionIds.toSet().size != paidTransactionIds.size) return bad("pembayaran ganda pada jadwal tagihan")
        if (contributions.any { it.linkedTransactionId != null && it.linkedTransactionId !in txIds }) return bad("transaksi kontribusi tidak ditemukan")
        if (p.account == null && transactions.isNotEmpty()) return bad("data akun tidak ditemukan")

        if (insights.map { it.dedupKey }.toSet().size != insights.size) return bad("kunci wawasan ganda")
        if (insights.map { it.id }.toSet().size != insights.size) return bad("id wawasan ganda")
        val memoryItems = p.memoryItems.orEmpty()
        val memoryIds = memoryItems.map { it.id }.toSet()
        if (memoryIds.size != memoryItems.size) return bad("id memori ganda")
        val memoryEvidence = p.memoryEvidence.orEmpty()
        if (memoryEvidence.any { it.memoryId !in memoryIds }) return bad("bukti memori tidak memiliki memori")
        if (memoryEvidence.map { it.id }.toSet().size != memoryEvidence.size) return bad("id bukti memori ganda")
        val memoryProposals = p.memoryProposals.orEmpty()
        if (memoryProposals.map { it.id }.toSet().size != memoryProposals.size) return bad("id usulan memori ganda")
        val memoryEvents = p.memoryEvents.orEmpty()
        if (memoryEvents.map { it.id }.toSet().size != memoryEvents.size) return bad("id peristiwa memori ganda")
        val memorySummaries = p.memorySummaries.orEmpty()
        if (memorySummaries.map { it.id }.toSet().size != memorySummaries.size) return bad("id ringkasan memori ganda")
        val memoryRelations = p.memoryRelations.orEmpty()
        if (memoryRelations.any { it.fromMemoryId !in memoryIds || it.toMemoryId !in memoryIds }) return bad("relasi memori tidak lengkap")
        if (memoryRelations.map { it.id }.toSet().size != memoryRelations.size) return bad("id relasi memori ganda")
        return null
    }
}
