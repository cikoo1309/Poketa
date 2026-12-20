package com.poketa.app.ai

import com.poketa.app.core.model.BudgetState
import com.poketa.app.core.model.InsightPriority
import com.poketa.app.core.util.DateFormats
import com.poketa.app.core.util.Money
import java.util.Locale

data class LocalAnswer(
    val text: String,
    val sources: List<String>
)

object LocalAssistant {
    private val mutationIntent = Regex("(?i)\\b(?:catat(?:kan)?|tambah(?:kan)?|hapus(?:kan)?|ubah|edit|input)\\b")

    fun answer(question: String, snapshot: FinanceSnapshot): LocalAnswer {
        val q = question.lowercase(Locale.forLanguageTag("id-ID"))
        val sources = ArrayList<String>()
        fun source(label: String) { if (label !in sources) sources += label }

        if (q.isBlank()) {
            return LocalAnswer("Tulis pertanyaan tentang keuanganmu, misalnya \"berapa saldoku?\" atau \"ringkasan bulan ini\".", listOf("Panduan asisten"))
        }

        if (matchesAny(q, "saham", "kripto", "crypto", "bitcoin", "reksadana", "saham apa", "trading", "forex", "investasi apa", "beli saham")) {
            source("Kebijakan ruang lingkup")
            return LocalAnswer(
                "Aku tidak memberikan rekomendasi produk investasi spesifik seperti saham atau kripto. " +
                    "Aku bisa bantu kamu memahami arus kas, anggaran, dan target tabungan dari data yang tercatat di Poketa. " +
                    "Untuk keputusan investasi, pertimbangkan tujuan dan risikomu, atau konsultasikan dengan penasihat keuangan berizin.",
                sources
            )
        }

        if (matchesAny(q, "halo", "hai", "hi ", "selamat pagi", "selamat siang", "selamat malam") && q.length <= 30) {
            source("Sapaan")
            return LocalAnswer(
                "Halo! Aku asisten keuangan lokal Poketa. Saldo aktualmu saat ini ${Money.format(snapshot.actualBalance)} " +
                    "dan pengeluaran bersih bulan ini ${Money.format(snapshot.month.netExpenses)}. " +
                    "Kamu bisa bertanya soal saldo, pengeluaran, anggaran, tabungan, atau tagihan.",
                sources
            )
        }

        if (mutationIntent.containsMatchIn(q)) {
            source("Panduan aplikasi")
            return LocalAnswer(
                "Aku belum bisa mengubah data keuangan langsung dari percakapan. Untuk mencatat transaksi gunakan tombol tambah di menu Transaksi, " +
                    "untuk anggaran/tabungan/tagihan gunakan menu Rencana, dan untuk perubahan lain gunakan menu Pengaturan. " +
                    "Kalau kamu ingin aku mengingat sesuatu, tulis \"ingat bahwa ...\" dan usulan memori akan muncul di Pusat Memori untuk kamu setujui.",
                sources
            )
        }

        if (matchesAny(q, "saldo", "sisa uang", "uangku", "dompet")) {
            source("Saldo aktual (Finance Core)")
            source("Saldo proyeksi (Finance Core)")
            val upcomingCount = snapshot.upcomingBills.size
            val upcomingTotal = snapshot.upcomingBills.sumOf { it.occurrence.amount }
            val text = buildString {
                append("Saldo aktualmu tercatat ${Money.format(snapshot.actualBalance)} ")
                append("(saldo awal ${Money.format(snapshot.openingBalance)} ditambah seluruh pemasukan dan pengembalian dana, dikurangi pengeluaran). ")
                if (upcomingCount > 0) {
                    append("Jika semua ${upcomingCount} tagihan belum lunas dibayar (total ${Money.format(upcomingTotal)}), ")
                    append("saldo proyeksinya menjadi ${Money.format(snapshot.projectedBalance)}. ")
                } else {
                    append("Tidak ada tagihan belum lunas yang tercatat, jadi saldo proyeksi sama dengan saldo aktual. ")
                }
                append("Angka ini berasal dari catatanmu di Poketa, bukan saldo rekening bank terverifikasi.")
            }
            return LocalAnswer(text, sources)
        }

        val mentionedCategory = snapshot.categoryNames.values
            .filter { it != "Lainnya" && it.length >= 4 && q.contains(it.lowercase(Locale.forLanguageTag("id-ID"))) }
            .maxByOrNull { it.length }

        if (mentionedCategory != null && matchesAny(q, "pengeluaran", "habis", "berapa", "anggaran", "budget", "biaya", "keluar")) {
            source("Pengeluaran per kategori (bulan ini)")
            val catId = snapshot.categoryNames.entries.firstOrNull { it.value == mentionedCategory }?.key
            val spend = snapshot.categorySpending.firstOrNull { it.categoryId == catId }
            val budget = snapshot.budgets.firstOrNull { it.second == mentionedCategory }
            val text = buildString {
                if (spend == null) {
                    append("Belum ada pengeluaran tercatat untuk kategori $mentionedCategory di ${DateFormats.formatMonthYear(snapshot.month.yearMonth)}. ")
                } else {
                    append("Pengeluaran bersih untuk $mentionedCategory bulan ini ${Money.format(spend.total)} ")
                    append("dari ${spend.transactionCount} transaksi (${spend.sharePercent}% dari total pengeluaran bersih). ")
                }
                if (budget != null) {
                    source("Anggaran kategori (Finance Core)")
                    val (p, _) = budget
                    append("Anggaran kategori ini ${Money.format(p.budget.limitAmount)}, terpakai ${Money.format(p.used)} (${p.utilizationPercent}%), status ${stateLabel(p.state)}. ")
                } else if (catId != null && snapshot.categoryNames[catId] != null) {
                    append("Belum ada anggaran untuk kategori ini di bulan berjalan. ")
                }
                append("Ini hanya berdasarkan transaksi yang tercatat di aplikasi.")
            }
            return LocalAnswer(text.trim(), sources)
        }

        if (matchesAny(q, "anggaran", "budget", "batas pengeluaran", "batas anggaran")) {
            source("Anggaran bulan ini (Finance Core)")
            if (snapshot.budgets.isEmpty()) {
                return LocalAnswer(
                    "Belum ada anggaran yang ditetapkan untuk ${DateFormats.formatMonthYear(snapshot.month.yearMonth)}. " +
                        "Kamu bisa membuat anggaran di menu Rencana > Anggaran dengan memilih kategori dan batas nominalnya.",
                    sources
                )
            }
            val text = buildString {
                append("Status anggaran ${DateFormats.formatMonthYear(snapshot.month.yearMonth)}:\n")
                snapshot.budgets.forEach { (p, name) ->
                    append("- $name: terpakai ${Money.format(p.used)} dari ${Money.format(p.budget.limitAmount)} ")
                    append("(${p.utilizationPercent}%, ${stateLabel(p.state)})")
                    if (p.state == BudgetState.EXCEEDED) append(", lebih ${Money.format(p.exceededBy)}")
                    else append(", sisa ${Money.format(p.remaining.coerceAtLeast(0L))}")
                    append("\n")
                }
                append("Semua angka dihitung dari transaksi pengeluaran dikurangi pengembalian dana pada bulan ini.")
            }
            return LocalAnswer(text.trim(), sources)
        }

        if (matchesAny(q, "pengeluaran", "habis", "boros", "terbesar", "keluar")) {
            source("Ringkasan bulanan (Finance Core)")
            source("Pengeluaran per kategori (bulan ini)")
            val text = buildString {
                append("Pengeluaran kotor bulan ini ${Money.format(snapshot.month.expenses)}")
                if (snapshot.month.refunds > 0L) append(", dikurangi pengembalian dana ${Money.format(snapshot.month.refunds)}")
                append(", sehingga pengeluaran bersih ${Money.format(snapshot.month.netExpenses)}. ")
                if (snapshot.categorySpending.isEmpty()) {
                    append("Belum ada rincian pengeluaran per kategori yang tercatat.")
                } else {
                    append("Kategori terbesar: ")
                    append(snapshot.categorySpending.take(3).joinToString(", ") {
                        "${snapshot.categoryName(it.categoryId)} ${Money.format(it.total)} (${it.sharePercent}%)"
                    })
                    append(". ")
                    append("Total pengeluaran bersih ini ${percentOfIncome(snapshot)} dari pemasukan bulan ini.")
                }
            }
            return LocalAnswer(text, sources)
        }

        if (matchesAny(q, "pemasukan", "pendapatan", "income", "gaji")) {
            source("Ringkasan bulanan (Finance Core)")
            return LocalAnswer(
                "Pemasukan tercatat bulan ini ${Money.format(snapshot.month.income)} dari ${snapshot.month.transactionCount} transaksi keseluruhan. " +
                    "Pengembalian dana (refund) sebesar ${Money.format(snapshot.month.refunds)} tidak dihitung sebagai pemasukan, melainkan pengurang pengeluaran. " +
                    (snapshot.month.savingsRatePercent?.let { "Rasio tabungan bulan ini sekitar $it% dari pemasukan." }
                        ?: "Rasio tabungan belum bisa dihitung karena belum ada pemasukan tercatat bulan ini."),
                sources
            )
        }

        if (matchesAny(q, "tabungan", "target", "menabung", "nabung", "goal", "impian")) {
            source("Target tabungan (Finance Core)")
            if (snapshot.goals.isEmpty()) {
                return LocalAnswer(
                    "Belum ada target tabungan yang dibuat. Kamu bisa menambahkan target di menu Rencana > Tabungan, " +
                        "lalu mencatat kontribusinya. Kontribusi tidak mengurangi saldo kecuali kamu memilih untuk mencatatnya sebagai pengeluaran.",
                    sources
                )
            }
            val text = buildString {
                append("Progres target tabunganmu:\n")
                snapshot.goals.forEach { brief ->
                    append("- ${brief.goal.name}: ${Money.format(brief.progress.saved)} dari ${Money.format(brief.goal.targetAmount)} ")
                    append("(${brief.progress.percent}%, ${brief.goal.status})")
                    if (!brief.progress.isCompleted) append(", sisa ${Money.format(brief.progress.remaining)}")
                    append("\n")
                }
                append("Progres dihitung dari total kontribusi yang kamu catat pada tiap target.")
            }
            return LocalAnswer(text.trim(), sources)
        }

        if (matchesAny(q, "tagihan", "jatuh tempo", "terlambat", "utang", "bill", "bayar")) {
            source("Tagihan belum lunas (Finance Core)")
            if (snapshot.upcomingBills.isEmpty()) {
                return LocalAnswer(
                    "Tidak ada tagihan belum lunas yang tercatat saat ini. Saldo aktualmu ${Money.format(snapshot.actualBalance)}.",
                    sources
                )
            }
            val text = buildString {
                append("Tagihan yang belum lunas (termasuk yang terlambat):\n")
                snapshot.upcomingBills.forEach { item ->
                    val timing = when {
                        item.daysUntil < 0 -> "terlambat ${-item.daysUntil} hari"
                        item.daysUntil == 0L -> "jatuh tempo hari ini"
                        else -> "jatuh tempo dalam ${item.daysUntil} hari"
                    }
                    append("- ${item.billName}: ${Money.format(item.occurrence.amount)}, $timing (${DateFormats.formatDate(item.occurrence.dueDate)})\n")
                }
                val total = snapshot.upcomingBills.sumOf { it.occurrence.amount }
                append("Total ${Money.format(total)}. Jika semuanya dibayar, saldo proyeksimu menjadi ${Money.format(snapshot.projectedBalance)}. ")
                append("Tandai lunas di menu Rencana > Tagihan agar transaksi pembayarannya tercatat otomatis.")
            }
            return LocalAnswer(text.trim(), sources)
        }

        if (matchesAny(q, "wawasan", "insight", "anomali", "peringatan", "perhatian", "warning")) {
            source("Wawasan aktif (Proactive Engine)")
            if (snapshot.insights.isEmpty()) {
                return LocalAnswer(
                    "Tidak ada wawasan atau peringatan aktif saat ini. Pembagiannya berdasarkan prioritas: masalah data (P0), " +
                        "tagihan dan anggaran terlampaui (P1), peringatan anggaran dan anomali pengeluaran (P2), serta progres tabungan (P3).",
                    sources
                )
            }
            val text = buildString {
                append("Ada ${snapshot.insights.size} wawasan aktif:\n")
                snapshot.insights.take(5).forEach { insight ->
                    append("- [${insight.priority}] ${insight.title}: ${insight.body}\n")
                }
                append("Detail lengkap ada di menu Wawasan, termasuk bukti dan periode analisisnya.")
            }
            return LocalAnswer(text.trim(), sources)
        }

        if (matchesAny(q, "ringkasan", "rangkuman", "kondisi", "gimana keuanganku", "bagaimana keuanganku", "kesehatan keuangan", "overview", "status keuanganku")) {
            source("Ringkasan bulanan (Finance Core)")
            source("Saldo aktual & proyeksi (Finance Core)")
            source("Anggaran bulan ini (Finance Core)")
            source("Tagihan belum lunas (Finance Core)")
            source("Target tabungan (Finance Core)")
            val text = buildString {
                append("Ringkasan keuangan ${DateFormats.formatMonthYear(snapshot.month.yearMonth)}:\n")
                append("- Saldo aktual: ${Money.format(snapshot.actualBalance)}; proyeksi setelah tagihan: ${Money.format(snapshot.projectedBalance)}\n")
                append("- Pemasukan: ${Money.format(snapshot.month.income)}; pengeluaran bersih: ${Money.format(snapshot.month.netExpenses)}; arus kas bersih: ${Money.format(snapshot.month.netCashFlow)}\n")
                append("- Rasio tabungan: ${snapshot.month.savingsRatePercent?.let { "$it%" } ?: "belum tersedia"}\n")
                val exceeded = snapshot.budgets.filter { it.first.state == BudgetState.EXCEEDED }
                val warning = snapshot.budgets.filter { it.first.state == BudgetState.WARNING }
                if (snapshot.budgets.isEmpty()) {
                    append("- Anggaran: belum ada yang ditetapkan bulan ini\n")
                } else {
                    append("- Anggaran: ${snapshot.budgets.size} aktif, ${exceeded.size} terlampaui, ${warning.size} hampir habis")
                    if (exceeded.isNotEmpty()) append(" (${exceeded.joinToString(", ") { it.second }})")
                    append("\n")
                }
                if (snapshot.upcomingBills.isEmpty()) {
                    append("- Tagihan belum lunas: tidak ada\n")
                } else {
                    val overdue = snapshot.upcomingBills.count { it.daysUntil < 0 }
                    append("- Tagihan belum lunas: ${snapshot.upcomingBills.size} (${if (overdue > 0) "$overdue terlambat" else "tidak ada yang terlambat"})\n")
                }
                val activeGoals = snapshot.goals.filter { it.goal.status.name == "ACTIVE" }
                if (activeGoals.isNotEmpty()) {
                    append("- Target tabungan aktif: ${activeGoals.joinToString(", ") { "${it.goal.name} ${it.progress.percent}%" }}\n")
                }
                append("Semua angka dihitung dari data yang tercatat di Poketa.")
            }
            return LocalAnswer(text.trim(), sources)
        }

        source("Panduan asisten lokal")
        return LocalAnswer(
            "Aku belum menemukan data yang cocok dengan pertanyaan itu. Aku bisa membantu menjawab hal-hal seperti:\n" +
                "- \"Berapa saldo aktual dan proyeksiku?\"\n" +
                "- \"Berapa pengeluaran bulan ini dan kategori terbesarnya?\"\n" +
                "- \"Bagaimana status anggaranku?\"\n" +
                "- \"Bagaimana progres target tabungan?\"\n" +
                "- \"Tagihan apa yang belum lunas?\"\n" +
                "- \"Ringkasan keuangan bulan ini\"",
            sources
        )
    }

    private fun matchesAny(text: String, vararg keywords: String): Boolean =
        keywords.any { text.contains(it) }

    private fun stateLabel(state: BudgetState): String = when (state) {
        BudgetState.SAFE -> "aman"
        BudgetState.WARNING -> "hampir habis"
        BudgetState.EXCEEDED -> "terlampaui"
    }

    private fun percentOfIncome(snapshot: FinanceSnapshot): String {
        val income = snapshot.month.income
        if (income <= 0L) return "tidak bisa dibandingkan karena belum ada pemasukan"
        val pct = snapshot.month.netExpenses.toDouble() / income.toDouble() * 100.0
        return String.format(Locale.forLanguageTag("id-ID"), "%.1f%%", pct)
    }
}
