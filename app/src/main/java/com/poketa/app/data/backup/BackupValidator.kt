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
