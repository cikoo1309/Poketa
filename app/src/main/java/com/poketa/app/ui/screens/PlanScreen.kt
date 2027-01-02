package com.poketa.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.poketa.app.core.finance.BudgetProgress
import com.poketa.app.core.finance.FinanceCore
import com.poketa.app.core.finance.MoneyRules
import com.poketa.app.core.finance.SavingsProgress
import com.poketa.app.core.model.BillEntity
import com.poketa.app.core.model.BillOccurrenceEntity
import com.poketa.app.core.model.BillRecurrence
import com.poketa.app.core.model.BillStatus
import com.poketa.app.core.model.BudgetEntity
import com.poketa.app.core.model.BudgetState
import com.poketa.app.core.model.CategoryEntity
import com.poketa.app.core.model.CategoryKind
import com.poketa.app.core.model.GoalContributionEntity
import com.poketa.app.core.model.GoalStatus
import com.poketa.app.core.model.SavingsGoalEntity
import com.poketa.app.core.util.DateFormats
import com.poketa.app.core.util.Money
import com.poketa.app.ui.PoketaViewModel
import com.poketa.app.ui.components.AmountField
import com.poketa.app.ui.components.ConfirmDialog
import com.poketa.app.ui.components.EmptyState
import com.poketa.app.ui.components.Pill
import com.poketa.app.ui.components.PoketaCard
import com.poketa.app.ui.components.PoketaDatePickerDialog
import com.poketa.app.ui.components.PoketaDropdown
import com.poketa.app.ui.components.PoketaProgressBar
import com.poketa.app.ui.components.PoketaSheet
import com.poketa.app.ui.components.PoketaTextField
import com.poketa.app.ui.components.PrimaryButton
import com.poketa.app.ui.components.SecondaryButton
import com.poketa.app.ui.components.SegmentedTabs
import com.poketa.app.ui.components.SwitchRow
import com.poketa.app.ui.components.formatDateButton
import com.poketa.app.ui.components.rememberFeedback
import com.poketa.app.ui.theme.PoketaPalette
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

@Composable
fun PlanScreen(vm: PoketaViewModel, tab: Int, onSelectTab: (Int) -> Unit) {
    val safeTab = tab.coerceIn(0, 2)
    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)) {
            Text("Rencana keuangan", style = MaterialTheme.typography.headlineSmall, color = PoketaPalette.ink)
            Text(
                text = when (safeTab) {
                    0 -> "Batasi pengeluaran per kategori setiap bulan"
                    1 -> "Kumpulkan dana untuk tujuan yang kamu tentukan"
                    else -> "Jadwalkan tagihan agar tidak ada yang terlewat"
                },
                style = MaterialTheme.typography.bodySmall,
                color = PoketaPalette.inkSoft
            )
            Spacer(Modifier.height(10.dp))
            SegmentedTabs(
                options = listOf("Anggaran", "Tabungan", "Tagihan"),
                selectedIndex = safeTab,
                onSelect = onSelectTab
            )
            Spacer(Modifier.height(4.dp))
        }
        when (safeTab) {
            0 -> BudgetsTab(vm, Modifier.weight(1f))
            1 -> GoalsTab(vm, Modifier.weight(1f))
            else -> BillsTab(vm, Modifier.weight(1f))
        }
    }
}

@Composable
private fun TabFab(text: String, contentDescription: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    ExtendedFloatingActionButton(
        onClick = onClick,
        containerColor = PoketaPalette.ink,
        contentColor = PoketaPalette.lime,
        shape = RoundedCornerShape(50),
        icon = { Icon(Icons.Rounded.Add, contentDescription = contentDescription) },
        text = { Text(text, fontWeight = FontWeight.SemiBold) },
        modifier = modifier
    )
}

// ---------------------------------------------------------------- ANGGARAN

@Composable
private fun BudgetsTab(vm: PoketaViewModel, modifier: Modifier = Modifier) {
    val budgets = vm.budgets.collectAsState().value
    val transactions = vm.transactions.collectAsState().value
    val categories = vm.categories.collectAsState().value
    val feedback = rememberFeedback()
    val today = remember { LocalDate.now() }
    val currentMonth = remember(today) { YearMonth.from(today) }
    var month by remember { mutableStateOf(currentMonth) }
    val categoryNames = remember(categories) { categories.associate { it.id to it.name } }
    val expenseCategories = remember(categories) { categories.filter { it.kind == CategoryKind.EXPENSE } }
    val monthBudgets = remember(budgets, transactions, month, categoryNames) {
        budgets.filter { it.periodYear == month.year && it.periodMonth == month.monthValue }
            .map { FinanceCore.budgetProgress(it, transactions) }
            .sortedBy { categoryNames[it.budget.categoryId] ?: "" }
    }
    var sheetOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<BudgetEntity?>(null) }
    var deleting by remember { mutableStateOf<BudgetEntity?>(null) }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .background(PoketaPalette.card)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { month = month.minusMonths(1) }) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "Bulan sebelumnya", tint = PoketaPalette.ink)
                    }
                    Text(
                        text = DateFormats.formatMonthYear(month),
                        style = MaterialTheme.typography.titleSmall,
                        color = PoketaPalette.ink,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    IconButton(onClick = { month = month.plusMonths(1) }) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Bulan berikutnya", tint = PoketaPalette.ink)
                    }
                }
            }
            if (monthBudgets.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.TrackChanges,
                        title = "Belum ada anggaran",
                        subtitle = "Tetapkan batas pengeluaran per kategori untuk ${DateFormats.formatMonthYear(month)}. Poketa akan memberi peringatan saat pemakaian mencapai 80% dan 100%.",
                        actionLabel = "Buat anggaran",
                        onAction = {
                            editing = null
                            sheetOpen = true
                        }
                    )
                }
            } else {
                val totalLimit = MoneyRules.sumCapped(monthBudgets.map { it.budget.limitAmount })
                val totalUsed = MoneyRules.sumCapped(monthBudgets.map { it.used })
                item {
                    PoketaCard(containerColor = PoketaPalette.ink) {
                        Text("Total anggaran ${DateFormats.formatMonthYear(month)}", style = MaterialTheme.typography.labelMedium, color = Color(0xFFC9D2BD))
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(Money.format(totalUsed), style = MaterialTheme.typography.headlineSmall, color = Color.White)
                            Text(" / ${Money.format(totalLimit)}", style = MaterialTheme.typography.bodyMedium, color = Color(0xFFC9D2BD), modifier = Modifier.padding(bottom = 2.dp))
                        }
                        Spacer(Modifier.height(10.dp))
                        val fraction = if (totalLimit > 0) totalUsed.toFloat() / totalLimit.toFloat() else if (totalUsed > 0) 1f else 0f
                        PoketaProgressBar(fraction = fraction, track = Color(0xFF2D3628), color = PoketaPalette.lime)
                    }
                }
                items(monthBudgets, key = { "budget-${it.budget.id}" }) { progress ->
                    BudgetCard(
                        progress = progress,
                        categoryName = categoryNames[progress.budget.categoryId] ?: "Tanpa Kategori",
                        onEdit = {
                            editing = progress.budget
                            sheetOpen = true
                        },
                        onDelete = { deleting = progress.budget }
                    )
                }
            }
        }
        TabFab(
            text = "Anggaran",
            contentDescription = "Tambah anggaran",
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 16.dp),
            onClick = {
                feedback.tap()
                editing = null
                sheetOpen = true
            }
        )
    }

    if (sheetOpen) {
        BudgetSheet(
            vm = vm,
            existing = editing,
            month = month,
            expenseCategories = expenseCategories,
            existingBudgetedIds = monthBudgets.map { it.budget.categoryId }.toSet(),
            categoryNames = categoryNames,
            onDismiss = {
                sheetOpen = false
                editing = null
            }
        )
    }
    val toDelete = deleting
    if (toDelete != null) {
        ConfirmDialog(
            title = "Hapus anggaran?",
            text = "Anggaran ${categoryNames[toDelete.categoryId] ?: "kategori"} untuk ${DateFormats.formatMonthYear(YearMonth.of(toDelete.periodYear, toDelete.periodMonth))} akan dihapus. Transaksi tidak ikut terhapus.",
            confirmText = "Hapus",
            danger = true,
            onConfirm = {
                deleting = null
                vm.deleteBudget(toDelete.id)
            },
            onDismiss = { deleting = null }
        )
    }
}

@Composable
private fun BudgetCard(progress: BudgetProgress, categoryName: String, onEdit: () -> Unit, onDelete: () -> Unit) {
    val stateLabel = when (progress.state) {
        BudgetState.SAFE -> "Aman"
        BudgetState.WARNING -> "Waspada"
        BudgetState.EXCEEDED -> "Terlampaui"
    }
    val soft = when (progress.state) {
        BudgetState.SAFE -> PoketaPalette.safeSoft
        BudgetState.WARNING -> PoketaPalette.warningSoft
        BudgetState.EXCEEDED -> PoketaPalette.dangerSoft
    }
    val strong = when (progress.state) {
        BudgetState.SAFE -> PoketaPalette.safe
        BudgetState.WARNING -> PoketaPalette.warning
        BudgetState.EXCEEDED -> PoketaPalette.danger
    }
    PoketaCard(modifier = Modifier.clickable(onClick = onEdit)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).background(PoketaPalette.limeSoft),
                contentAlignment = Alignment.Center
            ) {
                Text(categoryName.trim().firstOrNull()?.uppercase() ?: "?", style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(categoryName, style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(
                    "Terpakai ${Money.format(progress.used)} dari ${Money.format(progress.budget.limitAmount)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = PoketaPalette.inkSoft
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Pill("${progress.utilizationPercent.toInt()}% · $stateLabel", soft, content = strong)
                Spacer(Modifier.height(4.dp))
                IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus anggaran", tint = PoketaPalette.inkSoft, modifier = Modifier.size(18.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        PoketaProgressBar(progress.utilizationPercent / 100f, color = strong)
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (progress.exceededBy > 0) "Melebihi anggaran ${Money.format(progress.exceededBy)}"
            else "Sisa ${Money.format(progress.remaining)}",
            style = MaterialTheme.typography.bodySmall,
            color = if (progress.exceededBy > 0) PoketaPalette.danger else PoketaPalette.inkSoft
        )
    }
}

@Composable
private fun BudgetSheet(
    vm: PoketaViewModel,
    existing: BudgetEntity?,
    month: YearMonth,
    expenseCategories: List<CategoryEntity>,
    existingBudgetedIds: Set<Long>,
    categoryNames: Map<Long, String>,
    onDismiss: () -> Unit
) {
    val feedback = rememberFeedback()
    val options = remember(existing?.id, expenseCategories, existingBudgetedIds) {
        if (existing != null) expenseCategories.filter { it.id == existing.categoryId }
        else expenseCategories.filter { it.id !in existingBudgetedIds }
    }
    var categoryId by remember(existing?.id) { mutableStateOf(existing?.categoryId) }
    var limitText by remember(existing?.id) { mutableStateOf(existing?.limitAmount?.toString() ?: "") }
    var categoryError by remember { mutableStateOf(false) }
    val selectedCategory = options.firstOrNull { it.id == categoryId }

    PoketaSheet(onDismiss = onDismiss) {
        Text(if (existing == null) "Buat Anggaran" else "Ubah Anggaran", style = MaterialTheme.typography.titleLarge, color = PoketaPalette.ink)
        Text("Periode ${DateFormats.formatMonthYear(month)}", style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
        Spacer(Modifier.height(12.dp))
        if (existing != null) {
            Text("Kategori", style = MaterialTheme.typography.labelMedium, color = PoketaPalette.inkSoft)
            Spacer(Modifier.height(4.dp))
            PoketaCard(contentPadding = PaddingValues(14.dp)) {
                Text(categoryNames[existing.categoryId] ?: "Tanpa Kategori", style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink)
                Text("Kategori tidak dapat diganti saat mengubah anggaran.", style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
            }
        } else if (options.isEmpty()) {
            PoketaCard(containerColor = PoketaPalette.limeSoft) {
                Text("Semua kategori pengeluaran sudah memiliki anggaran bulan ini.", style = MaterialTheme.typography.bodyMedium, color = PoketaPalette.ink)
            }
        } else {
            PoketaDropdown(
                label = "Kategori pengeluaran",
                options = options,
                selected = selectedCategory,
                optionLabel = { it.name },
                onSelect = {
                    categoryId = it.id
                    categoryError = false
                },
                placeholder = "Pilih kategori"
            )
            if (categoryError) {
                Spacer(Modifier.height(4.dp))
                Text("Pilih kategori terlebih dahulu", style = MaterialTheme.typography.bodySmall, color = PoketaPalette.danger)
            }
        }
        Spacer(Modifier.height(12.dp))
        AmountField(
            value = limitText,
            onValueChange = { limitText = it },
            label = "Batas anggaran",
            supportingText = "Isi 0 jika ingin memantau kategori tanpa batas pengeluaran."
        )
        Spacer(Modifier.height(16.dp))
        PrimaryButton(
            text = if (existing == null) "Simpan Anggaran" else "Simpan Perubahan",
            enabled = existing != null || options.isNotEmpty(),
            onClick = {
                val chosen = categoryId
                if (chosen == null) {
                    categoryError = true
                    feedback.error()
                    return@PrimaryButton
                }
                vm.saveBudget(chosen, limitText.toLongOrNull() ?: 0L, month.year, month.monthValue) {
                    feedback.success()
                    onDismiss()
                }
            }
        )
        Spacer(Modifier.height(8.dp))
        SecondaryButton(text = "Batal", onClick = onDismiss, modifier = Modifier.fillMaxWidth())
    }
}

// ---------------------------------------------------------------- TABUNGAN

@Composable
private fun GoalsTab(vm: PoketaViewModel, modifier: Modifier = Modifier) {
    val goals = vm.goals.collectAsState().value
    val contributions = vm.contributions.collectAsState().value
    val feedback = rememberFeedback()
    val contributionsByGoal = remember(contributions) { contributions.groupBy { it.goalId } }
    val activeGoals = remember(goals, contributions) {
        goals.filter { it.status == GoalStatus.ACTIVE }
            .map { it to FinanceCore.savingsProgress(it, contributions.filter { c -> c.goalId == it.id }) }
            .sortedBy { it.first.createdAt }
    }
    val finishedGoals = remember(goals, contributions) {
        goals.filter { it.status == GoalStatus.COMPLETED || it.status == GoalStatus.ARCHIVED }
            .map { it to FinanceCore.savingsProgress(it, contributions.filter { c -> c.goalId == it.id }) }
    }
    var expandedGoalId by remember { mutableStateOf<Long?>(null) }
    var goalSheetOpen by remember { mutableStateOf(false) }
    var editingGoal by remember { mutableStateOf<SavingsGoalEntity?>(null) }
    var deletingGoal by remember { mutableStateOf<SavingsGoalEntity?>(null) }
    var contributingGoal by remember { mutableStateOf<SavingsGoalEntity?>(null) }
    var deletingContribution by remember { mutableStateOf<GoalContributionEntity?>(null) }

    Box(modifier = modifier.fillMaxSize()) {
        if (goals.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.Savings,
                title = "Belum ada target tabungan",
                subtitle = "Tentukan target seperti dana darurat, liburan, atau DP rumah. Catat kontribusi kapan pun kamu menyisihkan uang.",
                actionLabel = "Buat target pertama",
                onAction = {
                    editingGoal = null
                    goalSheetOpen = true
                },
                modifier = Modifier.align(Alignment.Center).padding(bottom = 60.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (activeGoals.isEmpty()) {
                    item {
                        PoketaCard {
                            Text("Tidak ada target aktif", style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink)
                            Text("Semua targetmu sudah tercapai atau diarsipkan. Buat target baru untuk mulai menabung lagi.", style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
                        }
                    }
                }
                items(activeGoals, key = { "goal-${it.first.id}" }) { (goal, progress) ->
                    val expanded = expandedGoalId == goal.id
                    val goalContributions = contributionsByGoal[goal.id].orEmpty().sortedByDescending { it.date }
                    GoalCard(
                        goal = goal,
                        progress = progress,
                        expanded = expanded,
                        contributions = goalContributions,
                        onToggleExpand = { expandedGoalId = if (expanded) null else goal.id },
                        onAddContribution = {
                            contributingGoal = goal
                        },
                        onEdit = {
                            editingGoal = goal
                            goalSheetOpen = true
                        },
                        onDelete = { deletingGoal = goal },
                        onDeleteContribution = { deletingContribution = it }
                    )
                }
                if (finishedGoals.isNotEmpty()) {
                    item {
                        Text(
                            "Target tercapai",
                            style = MaterialTheme.typography.titleMedium,
                            color = PoketaPalette.ink,
                            modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
                        )
                    }
                    items(finishedGoals, key = { "goal-done-${it.first.id}" }) { (goal, progress) ->
                        val expanded = expandedGoalId == goal.id
                        val goalContributions = contributionsByGoal[goal.id].orEmpty().sortedByDescending { it.date }
                        GoalCard(
                            goal = goal,
                            progress = progress,
                            expanded = expanded,
                            contributions = goalContributions,
                            onToggleExpand = { expandedGoalId = if (expanded) null else goal.id },
                            onAddContribution = null,
                            onEdit = {
                                editingGoal = goal
                                goalSheetOpen = true
                            },
                            onDelete = { deletingGoal = goal },
                            onDeleteContribution = { deletingContribution = it }
                        )
                    }
                }
            }
        }
        TabFab(
            text = "Target",
            contentDescription = "Tambah target tabungan",
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 16.dp),
            onClick = {
                feedback.tap()
                editingGoal = null
                goalSheetOpen = true
            }
        )
    }

    if (goalSheetOpen) {
        GoalSheet(
            vm = vm,
            editing = editingGoal,
            onDismiss = {
                goalSheetOpen = false
                editingGoal = null
            }
        )
    }
    contributingGoal?.let { goal ->
        ContributionSheet(vm = vm, goal = goal, onDismiss = { contributingGoal = null })
    }
    deletingGoal?.let { goal ->
        ConfirmDialog(
            title = "Hapus target tabungan?",
            text = "Target \"${goal.name}\" beserta riwayat kontribusinya akan dihapus permanen. Transaksi pengeluaran yang tertaut tidak ikut terhapus.",
            confirmText = "Hapus",
            danger = true,
            onConfirm = {
                deletingGoal = null
                vm.deleteGoal(goal.id)
            },
            onDismiss = { deletingGoal = null }
        )
    }
    deletingContribution?.let { contribution ->
        ConfirmDialog(
            title = "Hapus kontribusi?",
            text = "Kontribusi ${Money.format(contribution.amount)} tanggal ${DateFormats.formatDate(contribution.date)} akan dihapus." +
                if (contribution.linkedTransactionId != null) " Transaksi pengeluaran yang tertaut juga ikut dihapus." else "",
            confirmText = "Hapus",
            danger = true,
            onConfirm = {
                deletingContribution = null
                vm.deleteContribution(contribution.id)
            },
            onDismiss = { deletingContribution = null }
        )
    }
}

private fun goalColor(key: String): Color = when (key) {
    "info" -> Color(0xFF4C7FA6)
    "warning" -> Color(0xFFD9A441)
    "danger" -> Color(0xFFC0655A)
    "mint" -> Color(0xFF8FB8A0)
    else -> PoketaPalette.limeDeep
}

@Composable
private fun GoalCard(
    goal: SavingsGoalEntity,
    progress: SavingsProgress,
    expanded: Boolean,
    contributions: List<GoalContributionEntity>,
    onToggleExpand: () -> Unit,
    onAddContribution: (() -> Unit)?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDeleteContribution: (GoalContributionEntity) -> Unit
) {
    val accent = goalColor(goal.colorKey)
    PoketaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).background(accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Savings, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(goal.name, style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(
                    "${Money.format(progress.saved)} dari ${Money.format(goal.targetAmount)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = PoketaPalette.inkSoft
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Pill(
                    text = if (progress.isCompleted) "Tercapai" else "${progress.percent}%",
                    container = if (progress.isCompleted) PoketaPalette.safeSoft else PoketaPalette.limeSoft,
                    content = if (progress.isCompleted) PoketaPalette.safe else PoketaPalette.limeDeep
                )
                Spacer(Modifier.height(2.dp))
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Ubah target", tint = PoketaPalette.inkSoft, modifier = Modifier.size(17.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus target", tint = PoketaPalette.inkSoft, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        PoketaProgressBar(progress.fraction, color = accent)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    if (progress.isCompleted) "Target ini sudah tercapai. Terima kasih sudah konsisten!"
                    else "Sisa ${Money.format(progress.remaining)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = PoketaPalette.inkSoft
                )
                if (goal.targetDate != null && !progress.isCompleted) {
                    Text("Target tanggal ${DateFormats.formatDate(goal.targetDate)}", style = MaterialTheme.typography.labelSmall, color = PoketaPalette.inkSoft)
                }
            }
            if (onAddContribution != null) {
                TextButton(onClick = onAddContribution) {
                    Text("Catat Kontribusi", color = PoketaPalette.limeDeep, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = if (expanded) "Sembunyikan riwayat kontribusi" else "Riwayat kontribusi (${contributions.size})",
            style = MaterialTheme.typography.labelMedium,
            color = PoketaPalette.limeDeep,
            modifier = Modifier.clickable(onClick = onToggleExpand).padding(vertical = 6.dp)
        )
        if (expanded) {
            if (contributions.isEmpty()) {
                Text("Belum ada kontribusi untuk target ini.", style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
            } else {
                contributions.forEach { contribution ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(Money.format(contribution.amount), style = MaterialTheme.typography.bodyMedium, color = PoketaPalette.ink, fontWeight = FontWeight.SemiBold)
                            Text(
                                buildString {
                                    append(DateFormats.formatDate(contribution.date))
                                    if (!contribution.note.isNullOrBlank()) append(" · ${contribution.note}")
                                    if (contribution.linkedTransactionId != null) append(" · tercatat sebagai pengeluaran")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = PoketaPalette.inkSoft
                            )
                        }
                        IconButton(onClick = { onDeleteContribution(contribution) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus kontribusi", tint = PoketaPalette.inkSoft, modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }
        }
    }
}

private val goalColorKeys = listOf("lime" to "Hijau", "mint" to "Mint", "info" to "Biru", "warning" to "Kuning")

@Composable
private fun GoalSheet(vm: PoketaViewModel, editing: SavingsGoalEntity?, onDismiss: () -> Unit) {
    val feedback = rememberFeedback()
    var name by remember(editing?.id) { mutableStateOf(editing?.name ?: "") }
    var targetText by remember(editing?.id) { mutableStateOf(editing?.targetAmount?.toString() ?: "") }
    var hasDeadline by remember(editing?.id) { mutableStateOf(editing?.targetDate != null) }
    var targetDate by remember(editing?.id) { mutableStateOf(editing?.targetDate ?: LocalDate.now().plusMonths(3)) }
    var colorKey by remember(editing?.id) { mutableStateOf(editing?.colorKey ?: "lime") }
    var showPicker by remember { mutableStateOf(false) }

    PoketaSheet(onDismiss = onDismiss) {
        Text(if (editing == null) "Buat Target Tabungan" else "Ubah Target Tabungan", style = MaterialTheme.typography.titleLarge, color = PoketaPalette.ink)
        Spacer(Modifier.height(12.dp))
        PoketaTextField(value = name, onValueChange = { name = it }, label = "Nama target", maxLength = 60)
        Spacer(Modifier.height(12.dp))
        AmountField(value = targetText, onValueChange = { targetText = it }, label = "Jumlah target")
        Spacer(Modifier.height(8.dp))
        SwitchRow(
            title = "Punya tenggat waktu",
            subtitle = "Opsional. Membantu memperkirakan target selesai.",
            checked = hasDeadline,
            onCheckedChange = { hasDeadline = it }
        )
        if (hasDeadline) {
            Spacer(Modifier.height(4.dp))
            OutlinedButton(
                onClick = { showPicker = true },
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                contentPadding = PaddingValues(horizontal = 14.dp)
            ) {
                Text(formatDateButton(targetDate), color = PoketaPalette.ink, modifier = Modifier.weight(1f))
                Text("Ubah", color = PoketaPalette.limeDeep, style = MaterialTheme.typography.labelMedium)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("Warna target", style = MaterialTheme.typography.labelMedium, color = PoketaPalette.inkSoft)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            goalColorKeys.forEach { (key, _) ->
                val selected = key == colorKey
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(goalColor(key))
                        .then(if (selected) Modifier.border(3.dp, PoketaPalette.ink, CircleShape) else Modifier)
                        .clickable { colorKey = key }
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        PrimaryButton(
            text = if (editing == null) "Buat Target" else "Simpan Perubahan",
            onClick = {
                vm.saveGoal(
                    goalId = editing?.id,
                    name = name,
                    targetAmount = targetText.toLongOrNull() ?: 0L,
                    targetDate = if (hasDeadline) targetDate else null,
                    colorKey = colorKey
                ) {
                    feedback.success()
                    onDismiss()
                }
            }
        )
        Spacer(Modifier.height(8.dp))
        SecondaryButton(text = "Batal", onClick = onDismiss, modifier = Modifier.fillMaxWidth())
    }
    if (showPicker) {
        PoketaDatePickerDialog(
            initial = targetDate,
            title = "Tanggal target",
            onPick = {
                targetDate = it
                showPicker = false
            },
            onDismiss = { showPicker = false }
        )
    }
}

@Composable
private fun ContributionSheet(vm: PoketaViewModel, goal: SavingsGoalEntity, onDismiss: () -> Unit) {
    val feedback = rememberFeedback()
    var amountText by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var note by remember { mutableStateOf("") }
    var linkToExpense by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }

    PoketaSheet(onDismiss = onDismiss) {
        Text("Catat Kontribusi", style = MaterialTheme.typography.titleLarge, color = PoketaPalette.ink)
        Text("Target: ${goal.name}", style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
        Spacer(Modifier.height(12.dp))
        AmountField(value = amountText, onValueChange = { amountText = it }, label = "Nominal kontribusi")
        Spacer(Modifier.height(12.dp))
        Text("Tanggal", style = MaterialTheme.typography.labelMedium, color = PoketaPalette.inkSoft)
        Spacer(Modifier.height(4.dp))
        OutlinedButton(
            onClick = { showPicker = true },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            contentPadding = PaddingValues(horizontal = 14.dp)
        ) {
            Text(formatDateButton(date), color = PoketaPalette.ink, modifier = Modifier.weight(1f))
            Text("Ubah", color = PoketaPalette.limeDeep, style = MaterialTheme.typography.labelMedium)
        }
        Spacer(Modifier.height(12.dp))
        PoketaTextField(value = note, onValueChange = { note = it }, label = "Catatan (opsional)", maxLength = 120)
        Spacer(Modifier.height(6.dp))
        SwitchRow(
            title = "Tandai juga sebagai pengeluaran",
            subtitle = "Jika aktif, Poketa mencatat transaksi pengeluaran pada kategori Tabungan dan mengurangi saldo aktual. Default: tidak aktif.",
            checked = linkToExpense,
            onCheckedChange = { linkToExpense = it }
        )
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            text = "Simpan Kontribusi",
            onClick = {
                vm.addContribution(
                    goalId = goal.id,
                    amount = amountText.toLongOrNull() ?: 0L,
                    date = date,
                    note = note.trim().ifEmpty { null },
                    linkToExpense = linkToExpense
                ) {
                    feedback.coin()
                    onDismiss()
                }
            }
        )
        Spacer(Modifier.height(8.dp))
        SecondaryButton(text = "Batal", onClick = onDismiss, modifier = Modifier.fillMaxWidth())
    }
    if (showPicker) {
        PoketaDatePickerDialog(
            initial = date,
            title = "Tanggal kontribusi",
            onPick = {
                date = it
                showPicker = false
            },
            onDismiss = { showPicker = false }
        )
    }
}

// ---------------------------------------------------------------- TAGIHAN

private fun recurrenceLabel(bill: BillEntity): String = when (bill.recurrence) {
    BillRecurrence.ONCE -> "Sekali · ${DateFormats.formatDate(bill.startDate)}"
    BillRecurrence.WEEKLY -> "Mingguan · mulai ${DateFormats.formatDate(bill.startDate)}"
    BillRecurrence.MONTHLY -> "Bulanan · tiap tanggal ${bill.dueDayOfMonth}"
    BillRecurrence.YEARLY -> "Tahunan · tiap tanggal ${bill.dueDayOfMonth}"
}

private fun duePill(dueDate: LocalDate, today: LocalDate): Triple<String, Color, Color> {
    val days = ChronoUnit.DAYS.between(today, dueDate)
    return when {
        days < 0 -> Triple("Terlambat ${-days} hari", PoketaPalette.dangerSoft, PoketaPalette.danger)
        days == 0L -> Triple("Jatuh tempo hari ini", PoketaPalette.warningSoft, PoketaPalette.warning)
        days == 1L -> Triple("Besok", PoketaPalette.warningSoft, PoketaPalette.warning)
        else -> Triple("$days hari lagi", PoketaPalette.infoSoft, PoketaPalette.info)
    }
}

@Composable
private fun BillsTab(vm: PoketaViewModel, modifier: Modifier = Modifier) {
    val bills = vm.bills.collectAsState().value
    val occurrences = vm.occurrences.collectAsState().value
    val categories = vm.categories.collectAsState().value
    val feedback = rememberFeedback()
    val today = remember { LocalDate.now() }
    val categoryNames = remember(categories) { categories.associate { it.id to it.name } }
    val occurrencesByBill = remember(occurrences) {
        occurrences.filter { it.status in FinanceCore.UNPAID_BILL_STATUSES }
            .groupBy { it.billId }
    }
    val orderedBills = remember(bills) { bills.sortedWith(compareByDescending<BillEntity> { it.isActive }.thenBy { it.name.lowercase() }) }
    var sheetOpen by remember { mutableStateOf(false) }
    var editingBill by remember { mutableStateOf<BillEntity?>(null) }
    var deletingBill by remember { mutableStateOf<BillEntity?>(null) }
    var paying by remember { mutableStateOf<Pair<BillEntity, BillOccurrenceEntity>?>(null) }
    var skipping by remember { mutableStateOf<Pair<BillEntity, BillOccurrenceEntity>?>(null) }

    Box(modifier = modifier.fillMaxSize()) {
        if (bills.isEmpty()) {
            EmptyState(
                icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                title = "Belum ada tagihan",
                subtitle = "Catat tagihan rutin seperti listrik, internet, atau cicilan. Saat jatuh tempo, tandai lunas dan Poketa otomatis mencatat pengeluarannya.",
                actionLabel = "Tambah tagihan",
                onAction = {
                    editingBill = null
                    sheetOpen = true
                },
                modifier = Modifier.align(Alignment.Center).padding(bottom = 60.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(orderedBills, key = { "bill-${it.id}" }) { bill ->
                    val unpaid = occurrencesByBill[bill.id].orEmpty().sortedBy { it.dueDate }
                    BillCard(
                        bill = bill,
                        categoryName = bill.categoryId?.let { categoryNames[it] } ?: "Kategori default saat bayar",
                        unpaid = if (bill.isActive) unpaid else emptyList(),
                        today = today,
                        onEdit = {
                            editingBill = bill
                            sheetOpen = true
                        },
                        onToggleActive = {
                            feedback.tap()
                            vm.setBillActive(bill.id, !bill.isActive)
                        },
                        onDelete = { deletingBill = bill },
                        onPay = { occurrence -> paying = bill to occurrence },
                        onSkip = { occurrence -> skipping = bill to occurrence }
                    )
                }
            }
        }
        TabFab(
            text = "Tagihan",
            contentDescription = "Tambah tagihan",
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 16.dp),
            onClick = {
                feedback.tap()
                editingBill = null
                sheetOpen = true
            }
        )
    }

    if (sheetOpen) {
        BillSheet(
            vm = vm,
            editing = editingBill,
            categories = categories,
            onDismiss = {
                sheetOpen = false
                editingBill = null
            }
        )
    }
    paying?.let { (bill, occurrence) ->
        PaySheet(
            vm = vm,
            bill = bill,
            occurrence = occurrence,
            categoryName = bill.categoryId?.let { categoryNames[it] }
                ?: categoryNames.entries.firstOrNull { it.value == "Tagihan & Utilitas" }?.value
                ?: "kategori default",
            onDismiss = { paying = null }
        )
    }
    skipping?.let { (bill, occurrence) ->
        ConfirmDialog(
            title = "Lewati jadwal ini?",
            text = "Jadwal ${bill.name} tanggal ${DateFormats.formatDate(occurrence.dueDate)} sebesar ${Money.format(occurrence.amount)} akan ditandai dilewati tanpa mencatat pengeluaran.",
            confirmText = "Lewati",
            onConfirm = {
                skipping = null
                vm.skipOccurrence(occurrence.id)
            },
            onDismiss = { skipping = null }
        )
    }
    deletingBill?.let { bill ->
        ConfirmDialog(
            title = "Hapus tagihan?",
            text = "Tagihan \"${bill.name}\" dan jadwal yang belum lunas akan dihapus. Tagihan yang sudah memiliki pembayaran tercatat tidak dapat dihapus, gunakan opsi Hentikan.",
            confirmText = "Hapus",
            danger = true,
            onConfirm = {
                deletingBill = null
                vm.deleteBill(bill.id)
            },
            onDismiss = { deletingBill = null }
        )
    }
}

@Composable
private fun BillCard(
    bill: BillEntity,
    categoryName: String,
    unpaid: List<BillOccurrenceEntity>,
    today: LocalDate,
    onEdit: () -> Unit,
    onToggleActive: () -> Unit,
    onDelete: () -> Unit,
    onPay: (BillOccurrenceEntity) -> Unit,
    onSkip: (BillOccurrenceEntity) -> Unit
) {
    PoketaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(bill.name, style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(Money.format(bill.amount), style = MaterialTheme.typography.titleMedium, color = PoketaPalette.ink)
                Spacer(Modifier.height(2.dp))
                Text("${recurrenceLabel(bill)} · $categoryName", style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Pill(
                    text = if (bill.isActive) "Aktif" else "Dihentikan",
                    container = if (bill.isActive) PoketaPalette.safeSoft else Color(0xFFE7EEDC),
                    content = if (bill.isActive) PoketaPalette.safe else PoketaPalette.inkSoft
                )
                Spacer(Modifier.height(2.dp))
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Ubah tagihan", tint = PoketaPalette.inkSoft, modifier = Modifier.size(17.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus tagihan", tint = PoketaPalette.inkSoft, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        if (bill.isActive) {
            Spacer(Modifier.height(4.dp))
            if (unpaid.isEmpty()) {
                Text("Tidak ada jadwal belum lunas.", style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
            } else {
                unpaid.take(4).forEach { occurrence ->
                    val (pillText, soft, strong) = duePill(occurrence.dueDate, today)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(DateFormats.formatDate(occurrence.dueDate), style = MaterialTheme.typography.bodyMedium, color = PoketaPalette.ink)
                            Spacer(Modifier.height(2.dp))
                            Pill(pillText, soft, content = strong)
                        }
                        TextButton(onClick = { onPay(occurrence) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Text("Lunasi", color = PoketaPalette.limeDeep, fontWeight = FontWeight.SemiBold)
                        }
                        TextButton(onClick = { onSkip(occurrence) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Text("Lewati", color = PoketaPalette.inkSoft)
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            SecondaryButton(
                text = "Hentikan tagihan",
                onClick = onToggleActive,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Spacer(Modifier.height(6.dp))
            Text("Tagihan dihentikan. Jadwal mendatang dibatalkan dan tidak dihitung dalam proyeksi saldo.", style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
            Spacer(Modifier.height(8.dp))
            SecondaryButton(
                text = "Aktifkan kembali",
                onClick = onToggleActive,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun PaySheet(
    vm: PoketaViewModel,
    bill: BillEntity,
    occurrence: BillOccurrenceEntity,
    categoryName: String,
    onDismiss: () -> Unit
) {
    val feedback = rememberFeedback()
    var paidDate by remember { mutableStateOf(LocalDate.now()) }
    var showPicker by remember { mutableStateOf(false) }

    PoketaSheet(onDismiss = onDismiss) {
        Text("Tandai Tagihan Lunas", style = MaterialTheme.typography.titleLarge, color = PoketaPalette.ink)
        Spacer(Modifier.height(10.dp))
        PoketaCard(contentPadding = PaddingValues(14.dp)) {
            Text(bill.name, style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink)
            Text("Jatuh tempo ${DateFormats.formatDate(occurrence.dueDate)}", style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
            Spacer(Modifier.height(4.dp))
            Text(Money.format(occurrence.amount), style = MaterialTheme.typography.titleLarge, color = PoketaPalette.ink)
        }
        Spacer(Modifier.height(12.dp))
        Text("Tanggal pembayaran", style = MaterialTheme.typography.labelMedium, color = PoketaPalette.inkSoft)
        Spacer(Modifier.height(4.dp))
        OutlinedButton(
            onClick = { showPicker = true },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            contentPadding = PaddingValues(horizontal = 14.dp)
        ) {
            Text(formatDateButton(paidDate), color = PoketaPalette.ink, modifier = Modifier.weight(1f))
            Text("Ubah", color = PoketaPalette.limeDeep, style = MaterialTheme.typography.labelMedium)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Poketa akan otomatis mencatat transaksi pengeluaran ${Money.format(occurrence.amount)} pada kategori $categoryName dan menautkannya ke jadwal ini.",
            style = MaterialTheme.typography.bodySmall,
            color = PoketaPalette.inkSoft
        )
        Spacer(Modifier.height(16.dp))
        PrimaryButton(
            text = "Tandai Lunas",
            onClick = {
                vm.payOccurrence(occurrence.id, paidDate) {
                    feedback.coin()
                    onDismiss()
                }
            }
        )
        Spacer(Modifier.height(8.dp))
        SecondaryButton(text = "Batal", onClick = onDismiss, modifier = Modifier.fillMaxWidth())
    }
    if (showPicker) {
        PoketaDatePickerDialog(
            initial = paidDate,
            title = "Tanggal pembayaran",
            onPick = {
                paidDate = it
                showPicker = false
            },
            onDismiss = { showPicker = false }
        )
    }
}

@Composable
private fun BillSheet(
    vm: PoketaViewModel,
    editing: BillEntity?,
    categories: List<CategoryEntity>,
    onDismiss: () -> Unit
) {
    val feedback = rememberFeedback()
    val expenseCategories = remember(categories) { categories.filter { it.kind == CategoryKind.EXPENSE } }
    var name by remember(editing?.id) { mutableStateOf(editing?.name ?: "") }
    var amountText by remember(editing?.id) { mutableStateOf(editing?.amount?.toString() ?: "") }
    var categoryId by remember(editing?.id) { mutableStateOf(editing?.categoryId) }
    var recurrenceIndex by remember(editing?.id) {
        mutableIntStateOf(
            when (editing?.recurrence) {
                BillRecurrence.WEEKLY -> 1
                BillRecurrence.MONTHLY -> 2
                BillRecurrence.YEARLY -> 3
                else -> 0
            }
        )
    }
    var dueDayText by remember(editing?.id) { mutableStateOf((editing?.dueDayOfMonth ?: LocalDate.now().dayOfMonth).toString()) }
    var startDate by remember(editing?.id) { mutableStateOf(editing?.startDate ?: LocalDate.now()) }
    var hasEndDate by remember(editing?.id) { mutableStateOf(editing?.endDate != null) }
    var endDate by remember(editing?.id) { mutableStateOf(editing?.endDate ?: LocalDate.now().plusMonths(6)) }
    var picking by remember { mutableIntStateOf(0) }
    val recurrence = when (recurrenceIndex) {
        1 -> BillRecurrence.WEEKLY
        2 -> BillRecurrence.MONTHLY
        3 -> BillRecurrence.YEARLY
        else -> BillRecurrence.ONCE
    }
    val selectedCategory = expenseCategories.firstOrNull { it.id == categoryId }

    PoketaSheet(onDismiss = onDismiss) {
        Text(if (editing == null) "Tambah Tagihan" else "Ubah Tagihan", style = MaterialTheme.typography.titleLarge, color = PoketaPalette.ink)
        Spacer(Modifier.height(12.dp))
        PoketaTextField(value = name, onValueChange = { name = it }, label = "Nama tagihan", maxLength = 60)
        Spacer(Modifier.height(12.dp))
        AmountField(value = amountText, onValueChange = { amountText = it }, label = "Nominal tagihan")
        Spacer(Modifier.height(12.dp))
        PoketaDropdown(
            label = "Kategori (opsional)",
            options = expenseCategories,
            selected = selectedCategory,
            optionLabel = { it.name },
            onSelect = { categoryId = it.id },
            placeholder = "Pakai kategori default saat bayar"
        )
        if (selectedCategory != null) {
            Spacer(Modifier.height(2.dp))
            Text(
                "Hapus pilihan dengan memilih kategori lain; jika dikosongkan Poketa memakai kategori Tagihan & Utilitas.",
                style = MaterialTheme.typography.labelSmall,
                color = PoketaPalette.inkSoft
            )
        }
        Spacer(Modifier.height(12.dp))
        Text("Pengulangan", style = MaterialTheme.typography.labelMedium, color = PoketaPalette.inkSoft)
        Spacer(Modifier.height(4.dp))
        SegmentedTabs(
            options = listOf("Sekali", "Mingguan", "Bulanan", "Tahunan"),
            selectedIndex = recurrenceIndex,
            onSelect = { recurrenceIndex = it }
        )
        if (recurrence == BillRecurrence.MONTHLY || recurrence == BillRecurrence.YEARLY) {
            Spacer(Modifier.height(12.dp))
            PoketaTextField(
                value = dueDayText,
                onValueChange = { dueDayText = it.filter { ch -> ch.isDigit() }.take(2) },
                label = "Tanggal jatuh tempo (1–31)",
                supportingText = "Jika bulan lebih pendek, jatuh tempo menyesuaikan ke hari terakhir bulan."
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            if (recurrence == BillRecurrence.ONCE) "Tanggal jatuh tempo" else "Tanggal mulai",
            style = MaterialTheme.typography.labelMedium,
            color = PoketaPalette.inkSoft
        )
        Spacer(Modifier.height(4.dp))
        OutlinedButton(
            onClick = { picking = 1 },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            contentPadding = PaddingValues(horizontal = 14.dp)
        ) {
            Text(formatDateButton(startDate), color = PoketaPalette.ink, modifier = Modifier.weight(1f))
            Text("Ubah", color = PoketaPalette.limeDeep, style = MaterialTheme.typography.labelMedium)
        }
        if (recurrence != BillRecurrence.ONCE) {
            Spacer(Modifier.height(4.dp))
            SwitchRow(
                title = "Punya tanggal berakhir",
                subtitle = "Tagihan berhenti dijadwalkan setelah tanggal ini.",
                checked = hasEndDate,
                onCheckedChange = { hasEndDate = it }
            )
            if (hasEndDate) {
                OutlinedButton(
                    onClick = { picking = 2 },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp)
                ) {
                    Text(formatDateButton(endDate), color = PoketaPalette.ink, modifier = Modifier.weight(1f))
                    Text("Ubah", color = PoketaPalette.limeDeep, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        PrimaryButton(
            text = if (editing == null) "Simpan Tagihan" else "Simpan Perubahan",
            onClick = {
                vm.saveBill(
                    billId = editing?.id,
                    name = name,
                    amount = amountText.toLongOrNull() ?: 0L,
                    categoryId = categoryId,
                    recurrence = recurrence,
                    dueDayOfMonth = dueDayText.toIntOrNull() ?: 1,
                    startDate = startDate,
                    endDate = if (hasEndDate && recurrence != BillRecurrence.ONCE) endDate else null
                ) {
                    feedback.success()
                    onDismiss()
                }
            }
        )
        Spacer(Modifier.height(8.dp))
        SecondaryButton(text = "Batal", onClick = onDismiss, modifier = Modifier.fillMaxWidth())
    }
    if (picking != 0) {
        PoketaDatePickerDialog(
            initial = if (picking == 1) startDate else endDate,
            title = if (picking == 1) "Tanggal mulai" else "Tanggal berakhir",
            onPick = {
                if (picking == 1) startDate = it else endDate = it
                picking = 0
            },
            onDismiss = { picking = 0 }
        )
    }
}
