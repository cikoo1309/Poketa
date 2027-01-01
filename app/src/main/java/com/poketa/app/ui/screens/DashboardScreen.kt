package com.poketa.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.poketa.app.core.finance.BudgetProgress
import com.poketa.app.core.finance.FinanceCore
import com.poketa.app.core.finance.MoneyRules
import com.poketa.app.core.model.BillOccurrenceEntity
import com.poketa.app.core.model.BillStatus
import com.poketa.app.core.model.BudgetState
import com.poketa.app.core.model.GoalStatus
import com.poketa.app.core.model.InsightEntity
import com.poketa.app.core.model.InsightPriority
import com.poketa.app.core.model.TransactionEntity
import com.poketa.app.core.model.TransactionType
import com.poketa.app.core.util.DateFormats
import com.poketa.app.core.util.Money
import com.poketa.app.ui.PoketaViewModel
import com.poketa.app.ui.components.EmptyState
import com.poketa.app.ui.components.Pill
import com.poketa.app.ui.components.PoketaCard
import com.poketa.app.ui.components.PoketaProgressBar
import com.poketa.app.ui.components.SecondaryButton
import com.poketa.app.ui.components.SectionTitle
import com.poketa.app.ui.theme.PoketaPalette
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

@Composable
fun DashboardScreen(
    vm: PoketaViewModel,
    onOpenInsights: () -> Unit,
    onOpenTransactions: () -> Unit,
    onOpenAssistant: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenPlanTab: (Int) -> Unit
) {
    val account = vm.account.collectAsState().value
    val transactions = vm.transactions.collectAsState().value
    val categories = vm.categories.collectAsState().value
    val budgets = vm.budgets.collectAsState().value
    val goals = vm.goals.collectAsState().value
    val contributions = vm.contributions.collectAsState().value
    val bills = vm.bills.collectAsState().value
    val occurrences = vm.occurrences.collectAsState().value
    val insights = vm.insights.collectAsState().value

    val today = remember { LocalDate.now(DateFormats.DEFAULT_ZONE) }
    val month = remember(today) { YearMonth.from(today) }
    val opening = account?.openingBalance ?: 0L
    val actual = remember(opening, transactions) { FinanceCore.actualBalance(opening, transactions) }
    val activeOccurrences = remember(occurrences, bills) {
        val activeIds = bills.filter { it.isActive }.map { it.id }.toSet()
        occurrences.filter { it.billId in activeIds && it.status in FinanceCore.UNPAID_BILL_STATUSES }
    }
    val unpaidNear = remember(activeOccurrences, today) {
        activeOccurrences.filter { !it.dueDate.isAfter(today.plusDays(30)) }.sortedBy { it.dueDate }
    }
    val projected = remember(actual, unpaidNear) { FinanceCore.projectedBalance(actual, unpaidNear) }
    val summary = remember(transactions, month) { FinanceCore.monthlySummary(transactions, month) }
    val categoryNames = remember(categories) { categories.associate { it.id to it.name } }
    val monthBudgets = remember(budgets, transactions, month) {
        budgets.filter { it.periodYear == month.year && it.periodMonth == month.monthValue }
            .map { FinanceCore.budgetProgress(it, transactions) to (categoryNames[it.categoryId] ?: "Tanpa Kategori") }
    }
    val activeGoals = remember(goals, contributions) {
        goals.filter { it.status == GoalStatus.ACTIVE }.map { it to FinanceCore.savingsProgress(it, contributions) }
    }
    val billsById = remember(bills) { bills.associateBy { it.id } }
    val listState = rememberLazyListState()

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.forLanguageTag("id-ID")))
                            .replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.labelMedium,
                        color = PoketaPalette.limeDeep
                    )
                    Text("Ringkasan keuanganmu", style = MaterialTheme.typography.headlineSmall, color = PoketaPalette.ink)
                }
                IconButton(onClick = onOpenMemory) {
                    Icon(Icons.Rounded.Psychology, contentDescription = "Pusat Memori", tint = PoketaPalette.ink)
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(PoketaPalette.ink)
                    .padding(20.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Saldo Aktual", style = MaterialTheme.typography.labelMedium, color = Color(0xFFC9D2BD))
                    Spacer(Modifier.weight(1f))
                    Pill("Proyeksi", Color(0xFF2A3325), content = PoketaPalette.lime)
                }
                Spacer(Modifier.height(6.dp))
                Text(Money.format(actual), style = MaterialTheme.typography.headlineLarge, color = Color.White)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Setelah tagihan belum lunas: ${Money.format(projected)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFC9D2BD)
                )
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MiniStat("Pemasukan bulan ini", Money.format(summary.income), Modifier.weight(1f))
                    Box(modifier = Modifier.width(1.dp).height(34.dp).background(Color(0xFF394235)))
                    Spacer(Modifier.width(14.dp))
                    MiniStat("Pengeluaran bersih", Money.format(summary.netExpenses), Modifier.weight(1f))
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(PoketaPalette.lime)
                            .clickable(onClick = onOpenAssistant)
                            .padding(vertical = 11.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = PoketaPalette.ink, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Tanya Asisten", style = MaterialTheme.typography.labelMedium, color = PoketaPalette.ink, fontWeight = FontWeight.SemiBold)
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFF2A3325))
                            .clickable(onClick = onOpenInsights)
                            .padding(vertical = 11.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Lihat Wawasan", style = MaterialTheme.typography.labelMedium, color = Color.White)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Dihitung dari catatanmu di Poketa, bukan saldo rekening bank terverifikasi.",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF9AA391)
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                QuickAction(Icons.Rounded.Add, "Catat", Modifier.weight(1f), onOpenTransactions)
                QuickAction(Icons.Rounded.TrackChanges, "Anggaran", Modifier.weight(1f)) { onOpenPlanTab(0) }
                QuickAction(Icons.Rounded.Savings, "Tabungan", Modifier.weight(1f)) { onOpenPlanTab(1) }
                QuickAction(Icons.AutoMirrored.Rounded.ReceiptLong, "Tagihan", Modifier.weight(1f)) { onOpenPlanTab(2) }
            }
        }

        item {
            SectionTitle("Perlu perhatian", trailing = {
                if (insights.isNotEmpty()) {
                    TextButton(onClick = onOpenInsights) { Text("Lihat semua", color = PoketaPalette.limeDeep) }
                }
            })
        }
        if (insights.isEmpty()) {
            item {
                PoketaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = PoketaPalette.safe, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Belum ada yang mendesak", style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink)
                            Text(
                                "Wawasan muncul dari aturan yang bisa dijelaskan: tagihan, anggaran, anomali pengeluaran, dan progres tabungan.",
                                style = MaterialTheme.typography.bodySmall,
                                color = PoketaPalette.inkSoft
                            )
                        }
                    }
                }
            }
        } else {
            items(insights.take(2), key = { "insight-${it.id}" }) { insight ->
                InsightPreviewCard(insight, onClick = onOpenInsights)
            }
        }

        item {
            SectionTitle("Anggaran bulan ini", trailing = {
                TextButton(onClick = { onOpenPlanTab(0) }) { Text("Kelola", color = PoketaPalette.limeDeep) }
            })
        }
        if (monthBudgets.isEmpty()) {
            item {
                PoketaCard {
                    Text("Belum ada anggaran untuk ${DateFormats.formatMonthYear(month)}.", style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Tetapkan batas per kategori supaya Poketa bisa mengingatkan sebelum pengeluaranmu melewati batas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PoketaPalette.inkSoft
                    )
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton(text = "Buat anggaran pertama", onClick = { onOpenPlanTab(0) })
                }
            }
        } else {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(monthBudgets, key = { "budget-${it.first.budget.id}" }) { (progress, name) ->
                        BudgetMiniCard(progress, name, onClick = { onOpenPlanTab(0) })
                    }
                }
            }
        }

        item {
            SectionTitle("Target tabungan", trailing = {
                TextButton(onClick = { onOpenPlanTab(1) }) { Text("Kelola", color = PoketaPalette.limeDeep) }
            })
        }
        if (activeGoals.isEmpty()) {
            item {
                PoketaCard {
                    Text("Belum ada target tabungan aktif.", style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink)
                    Spacer(Modifier.height(4.dp))
                    Text("Buat target seperti dana darurat atau liburan, lalu catat kontribusinya.", style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton(text = "Buat target", onClick = { onOpenPlanTab(1) })
                }
            }
        } else {
            items(activeGoals.take(2), key = { "goal-${it.first.id}" }) { (goal, progress) ->
                PoketaCard(onClick = { onOpenPlanTab(1) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(goal.name, style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${progress.percent}%", style = MaterialTheme.typography.titleSmall, color = PoketaPalette.limeDeep)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("${Money.format(progress.saved)} dari ${Money.format(goal.targetAmount)}", style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
                    Spacer(Modifier.height(8.dp))
                    PoketaProgressBar(progress.fraction)
                }
            }
        }

        item {
            SectionTitle("Tagihan mendatang", trailing = {
                TextButton(onClick = { onOpenPlanTab(2) }) { Text("Kelola", color = PoketaPalette.limeDeep) }
            })
        }
        if (unpaidNear.isEmpty()) {
            item {
                PoketaCard {
                    Text("Tidak ada tagihan belum lunas dalam 30 hari ke depan.", style = MaterialTheme.typography.bodyMedium, color = PoketaPalette.inkSoft)
                }
            }
        } else {
            items(unpaidNear.take(3), key = { "occ-${it.id}" }) { occurrence ->
                UpcomingBillRow(occurrence, billsById[occurrence.billId]?.name ?: "Tagihan", today)
            }
        }

        item {
            SectionTitle("Transaksi terakhir", trailing = {
                TextButton(onClick = onOpenTransactions) { Text("Semua", color = PoketaPalette.limeDeep) }
            })
        }
        if (transactions.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                    title = "Belum ada transaksi",
                    subtitle = "Catat pemasukan atau pengeluaran pertamamu agar ringkasan ini mulai terisi.",
                    actionLabel = "Catat transaksi",
                    onAction = onOpenTransactions
                )
            }
        } else {
            items(transactions.take(5), key = { "tx-${it.id}" }) { tx ->
                TransactionRow(tx, categoryNames[tx.categoryId] ?: "Tanpa Kategori")
            }
        }

        item {
            Text(
                "Semua perhitungan dan AI berjalan lokal di perangkatmu.",
                style = MaterialTheme.typography.labelSmall,
                color = PoketaPalette.inkSoft,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFF9AA391))
        Spacer(Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .background(PoketaPalette.card)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(36.dp).clip(CircleShape).background(PoketaPalette.limeSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = PoketaPalette.ink, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = PoketaPalette.ink)
    }
}

@Composable
fun priorityColors(priority: InsightPriority): Pair<Color, Color> = when (priority) {
    InsightPriority.P0 -> PoketaPalette.dangerSoft to PoketaPalette.danger
    InsightPriority.P1 -> PoketaPalette.warningSoft to PoketaPalette.warning
    InsightPriority.P2 -> PoketaPalette.infoSoft to PoketaPalette.info
    InsightPriority.P3 -> PoketaPalette.safeSoft to PoketaPalette.safe
}

@Composable
fun priorityLabel(priority: InsightPriority): String = when (priority) {
    InsightPriority.P0 -> "P0 · Penting"
    InsightPriority.P1 -> "P1 · Segera"
    InsightPriority.P2 -> "P2 · Perhatikan"
    InsightPriority.P3 -> "P3 · Info"
}

@Composable
fun InsightPreviewCard(insight: InsightEntity, onClick: () -> Unit) {
    val (container, content) = priorityColors(insight.priority)
    PoketaCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Pill(priorityLabel(insight.priority), container, content = content)
            Spacer(Modifier.weight(1f))
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = PoketaPalette.inkSoft)
        }
        Spacer(Modifier.height(8.dp))
        Text(insight.title, style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink)
        Spacer(Modifier.height(2.dp))
        Text(insight.body, style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun BudgetMiniCard(progress: BudgetProgress, name: String, onClick: () -> Unit) {
    val color = when (progress.state) {
        BudgetState.SAFE -> PoketaPalette.safe
        BudgetState.WARNING -> PoketaPalette.warning
        BudgetState.EXCEEDED -> PoketaPalette.danger
    }
    PoketaCard(modifier = Modifier.width(220.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(6.dp))
            Pill("${progress.utilizationPercent.toInt()}%", when (progress.state) {
                BudgetState.SAFE -> PoketaPalette.safeSoft
                BudgetState.WARNING -> PoketaPalette.warningSoft
                BudgetState.EXCEEDED -> PoketaPalette.dangerSoft
            }, content = color)
        }
        Spacer(Modifier.height(6.dp))
        Text("${Money.format(progress.used)} / ${Money.format(progress.budget.limitAmount)}", style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
        Spacer(Modifier.height(8.dp))
        PoketaProgressBar(progress.utilizationPercent / 100f, color = color)
    }
}

@Composable
fun UpcomingBillRow(occurrence: BillOccurrenceEntity, billName: String, today: LocalDate) {
    val days = ChronoUnit.DAYS.between(today, occurrence.dueDate)
    val pillText: String
    val container: Color
    val content: Color
    when {
        days < 0 -> {
            pillText = "Terlambat ${-days} hari"
            container = PoketaPalette.dangerSoft
            content = PoketaPalette.danger
        }
        days == 0L -> {
            pillText = "Jatuh tempo hari ini"
            container = PoketaPalette.warningSoft
            content = PoketaPalette.warning
        }
        else -> {
            pillText = "$days hari lagi"
            container = PoketaPalette.infoSoft
            content = PoketaPalette.info
        }
    }
    PoketaCard(contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(billName, style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text("Jatuh tempo ${DateFormats.formatDate(occurrence.dueDate)}", style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(Money.format(occurrence.amount), style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink)
                Spacer(Modifier.height(4.dp))
                Pill(pillText, container, content = content)
            }
        }
    }
}

@Composable
fun TransactionRow(tx: TransactionEntity, categoryName: String) {
    val inflow = tx.type != TransactionType.EXPENSE
    val initial = categoryName.trim().firstOrNull()?.uppercase() ?: "?"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(PoketaPalette.card)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(40.dp).clip(CircleShape).background(PoketaPalette.limeSoft),
            contentAlignment = Alignment.Center
        ) {
            Text(initial, style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink)
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = categoryName,
                style = MaterialTheme.typography.titleSmall,
                color = PoketaPalette.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subtitle = buildString {
                append(DateFormats.formatDate(tx.date))
                if (!tx.description.isNullOrBlank()) append(" · ${tx.description}")
                when (tx.type) {
                    TransactionType.INCOME -> append(" · Pemasukan")
                    TransactionType.EXPENSE -> Unit
                    TransactionType.REFUND -> append(" · Refund")
                }
            }
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = Money.formatSigned(inflow, tx.amount),
            style = MaterialTheme.typography.titleSmall,
            color = if (inflow) PoketaPalette.safe else PoketaPalette.ink
        )
    }
}
