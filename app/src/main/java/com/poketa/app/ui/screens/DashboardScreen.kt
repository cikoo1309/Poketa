package com.poketa.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.poketa.app.core.finance.BudgetProgress
import com.poketa.app.core.finance.FinanceCore
import com.poketa.app.core.model.BillOccurrenceEntity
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
import com.poketa.app.ui.components.GlassSurface
import com.poketa.app.ui.components.Pill
import com.poketa.app.ui.components.PoketaCard
import com.poketa.app.ui.components.PoketaProgressBar
import com.poketa.app.ui.components.SecondaryButton
import com.poketa.app.ui.components.SectionTitle
import com.poketa.app.ui.components.rememberFeedback
import com.poketa.app.ui.theme.PoketaSpacing
import com.poketa.app.ui.theme.PoketaTheme
import com.poketa.app.ui.theme.poketaEntrance
import com.poketa.app.ui.theme.poketaPressScale
import com.poketa.app.ui.theme.tabular
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val dashboardDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.forLanguageTag("id-ID"))

@Composable
fun DashboardScreen(
    vm: PoketaViewModel,
    onOpenInsights: () -> Unit,
    onOpenTransactions: () -> Unit,
    onOpenAssistant: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenPlanTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
    bottomContentPadding: Dp = PoketaSpacing.floatingBarClearance
) {
    val colors = PoketaTheme.colors
    val feedback = rememberFeedback()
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
    val dateLabel = remember(today) {
        today.format(dashboardDateFormatter).replaceFirstChar { it.uppercase() }
    }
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
    val monthBudgets = remember(budgets, transactions, month, categoryNames) {
        budgets.filter { it.periodYear == month.year && it.periodMonth == month.monthValue }
            .map { FinanceCore.budgetProgress(it, transactions) to (categoryNames[it.categoryId] ?: "Tanpa Kategori") }
    }
    val activeGoals = remember(goals, contributions) {
        goals.filter { it.status == GoalStatus.ACTIVE }.map { it to FinanceCore.savingsProgress(it, contributions) }
    }
    val billsById = remember(bills) { bills.associateBy { it.id } }
    val listState = rememberLazyListState()
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = PoketaSpacing.xl,
            end = PoketaSpacing.xl,
            top = statusBarTop + PoketaSpacing.md,
            bottom = bottomContentPadding
        ),
        verticalArrangement = Arrangement.spacedBy(PoketaSpacing.md + PoketaSpacing.xxs)
    ) {
        item(key = "header", contentType = "header") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .poketaEntrance(index = 0, key = "dash-header")
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.limeDeep,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(PoketaSpacing.xxs))
                    Text(
                        text = "Ringkasan keuanganmu",
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(PoketaSpacing.sm))
                GlassSurface(
                    shape = CircleShape,
                    shadowElevation = 4.dp,
                    blurRadius = 16.dp,
                    onClick = {
                        feedback.tap()
                        onOpenMemory()
                    },
                    modifier = Modifier.size(PoketaSpacing.minTouchTarget)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Psychology,
                        contentDescription = "Pusat Memori",
                        tint = colors.ink,
                        modifier = Modifier.align(Alignment.Center).size(22.dp)
                    )
                }
            }
        }

        // Single signature glass hero card — no rolling/count-up animation on money.
        item(key = "hero-balance", contentType = "hero") {
            GlassSurface(
                shape = RoundedCornerShape(28.dp),
                tintColor = colors.heroBase,
                fallbackColor = colors.heroFallback,
                borderColor = colors.heroBorder,
                borderWidth = 1.dp,
                shadowElevation = 14.dp,
                blurRadius = 24.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .poketaEntrance(index = 1, key = "dash-hero")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(PoketaSpacing.xl)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Saldo Aktual",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.heroContentMuted
                        )
                        Spacer(Modifier.weight(1f))
                        Pill("Proyeksi", colors.heroChip, content = colors.lime)
                    }
                    Spacer(Modifier.height(PoketaSpacing.sm))
                    // Fraunces display serif for hero balance — instantaneous real value, never animated.
                    Text(
                        text = Money.format(actual),
                        style = MaterialTheme.typography.displayMedium,
                        color = colors.heroContent,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(PoketaSpacing.xs))
                    Text(
                        text = "Setelah tagihan belum lunas: ${Money.format(projected)}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = colors.heroContentMuted
                    )
                    Spacer(Modifier.height(PoketaSpacing.lg))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MiniStat(
                            label = "Pemasukan bulan ini",
                            value = Money.format(summary.income),
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .padding(horizontal = PoketaSpacing.md)
                                .width(1.dp)
                                .height(36.dp)
                                .background(colors.heroDivider)
                        )
                        MiniStat(
                            label = "Pengeluaran bersih",
                            value = Money.format(summary.netExpenses),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(PoketaSpacing.lg))
                    Row(horizontalArrangement = Arrangement.spacedBy(PoketaSpacing.sm + PoketaSpacing.xxs)) {
                        val assistantInteraction = remember { MutableInteractionSource() }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = PoketaSpacing.minTouchTarget)
                                .poketaPressScale(assistantInteraction)
                                .clip(RoundedCornerShape(50))
                                .background(colors.lime)
                                .clickable(
                                    interactionSource = assistantInteraction,
                                    indication = androidx.compose.material3.ripple()
                                ) {
                                    feedback.tap()
                                    onOpenAssistant()
                                }
                                .padding(horizontal = PoketaSpacing.md, vertical = PoketaSpacing.sm),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = colors.onLime,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(PoketaSpacing.xs + 2.dp))
                            Text(
                                "Tanya Asisten",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.onLime,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        val insightInteraction = remember { MutableInteractionSource() }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = PoketaSpacing.minTouchTarget)
                                .poketaPressScale(insightInteraction)
                                .clip(RoundedCornerShape(50))
                                .background(colors.heroSecondaryAction)
                                .clickable(
                                    interactionSource = insightInteraction,
                                    indication = androidx.compose.material3.ripple()
                                ) {
                                    feedback.tap()
                                    onOpenInsights()
                                }
                                .padding(horizontal = PoketaSpacing.md, vertical = PoketaSpacing.sm),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Lihat Wawasan",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.heroContent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.height(PoketaSpacing.md))
                    Text(
                        text = "Dihitung dari catatanmu di Poketa, bukan saldo rekening bank terverifikasi.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.heroContentMuted.copy(alpha = 0.85f)
                    )
                }
            }
        }

        item(key = "quick-actions", contentType = "quick-actions") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(PoketaSpacing.sm + PoketaSpacing.xxs),
                modifier = Modifier
                    .fillMaxWidth()
                    .poketaEntrance(index = 2, key = "dash-quick")
            ) {
                QuickAction(Icons.Rounded.Add, "Catat", Modifier.weight(1f)) {
                    feedback.tap()
                    onOpenTransactions()
                }
                QuickAction(Icons.Rounded.TrackChanges, "Anggaran", Modifier.weight(1f)) {
                    feedback.tap()
                    onOpenPlanTab(0)
                }
                QuickAction(Icons.Rounded.Savings, "Tabungan", Modifier.weight(1f)) {
                    feedback.tap()
                    onOpenPlanTab(1)
                }
                QuickAction(Icons.AutoMirrored.Rounded.ReceiptLong, "Tagihan", Modifier.weight(1f)) {
                    feedback.tap()
                    onOpenPlanTab(2)
                }
            }
        }

        item(key = "title-insights", contentType = "section-title") {
            SectionTitle(
                text = "Perlu perhatian",
                modifier = Modifier.poketaEntrance(index = 3, key = "dash-title-insights"),
                trailing = {
                    if (insights.isNotEmpty()) {
                        TextButton(
                            onClick = onOpenInsights,
                            modifier = Modifier.heightIn(min = PoketaSpacing.minTouchTarget)
                        ) {
                            Text("Lihat semua", color = colors.limeDeep, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            )
        }
        if (insights.isEmpty()) {
            item(key = "empty-insights", contentType = "empty-card") {
                PoketaCard(modifier = Modifier.poketaEntrance(index = 4, key = "dash-empty-insights")) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(colors.safeSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = colors.safe,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(PoketaSpacing.md))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Belum ada yang mendesak", style = MaterialTheme.typography.titleSmall, color = colors.ink)
                            Spacer(Modifier.height(PoketaSpacing.xxs))
                            Text(
                                "Wawasan muncul dari aturan yang bisa dijelaskan: tagihan, anggaran, anomali pengeluaran, dan progres tabungan.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.inkSoft
                            )
                        }
                    }
                }
            }
        } else {
            items(
                items = insights.take(2),
                key = { "insight-${it.id}" },
                contentType = { "insight-preview" }
            ) { insight ->
                InsightPreviewCard(insight, onClick = onOpenInsights)
            }
        }

        item(key = "title-budgets", contentType = "section-title") {
            SectionTitle(
                text = "Anggaran bulan ini",
                trailing = {
                    TextButton(
                        onClick = { onOpenPlanTab(0) },
                        modifier = Modifier.heightIn(min = PoketaSpacing.minTouchTarget)
                    ) {
                        Text("Kelola", color = colors.limeDeep, style = MaterialTheme.typography.labelLarge)
                    }
                }
            )
        }
        if (monthBudgets.isEmpty()) {
            item(key = "empty-budgets", contentType = "empty-card") {
                PoketaCard {
                    Text(
                        "Belum ada anggaran untuk ${DateFormats.formatMonthYear(month)}.",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.ink
                    )
                    Spacer(Modifier.height(PoketaSpacing.xs))
                    Text(
                        "Tetapkan batas per kategori supaya Poketa bisa mengingatkan sebelum pengeluaranmu melewati batas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSoft
                    )
                    Spacer(Modifier.height(PoketaSpacing.md))
                    SecondaryButton(text = "Buat anggaran pertama", onClick = { onOpenPlanTab(0) })
                }
            }
        } else {
            item(key = "budgets-row", contentType = "budgets-row") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(PoketaSpacing.sm + PoketaSpacing.xxs)) {
                    items(
                        items = monthBudgets,
                        key = { "budget-${it.first.budget.id}" },
                        contentType = { "budget-mini" }
                    ) { (progress, name) ->
                        BudgetMiniCard(progress, name, onClick = { onOpenPlanTab(0) })
                    }
                }
            }
        }

        item(key = "title-goals", contentType = "section-title") {
            SectionTitle(
                text = "Target tabungan",
                trailing = {
                    TextButton(
                        onClick = { onOpenPlanTab(1) },
                        modifier = Modifier.heightIn(min = PoketaSpacing.minTouchTarget)
                    ) {
                        Text("Kelola", color = colors.limeDeep, style = MaterialTheme.typography.labelLarge)
                    }
                }
            )
        }
        if (activeGoals.isEmpty()) {
            item(key = "empty-goals", contentType = "empty-card") {
                PoketaCard {
                    Text("Belum ada target tabungan aktif.", style = MaterialTheme.typography.titleSmall, color = colors.ink)
                    Spacer(Modifier.height(PoketaSpacing.xs))
                    Text(
                        "Buat target seperti dana darurat atau liburan, lalu catat kontribusinya.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSoft
                    )
                    Spacer(Modifier.height(PoketaSpacing.md))
                    SecondaryButton(text = "Buat target", onClick = { onOpenPlanTab(1) })
                }
            }
        } else {
            items(
                items = activeGoals.take(2),
                key = { "goal-${it.first.id}" },
                contentType = { "goal-preview" }
            ) { (goal, progress) ->
                PoketaCard(onClick = { onOpenPlanTab(1) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            goal.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.ink,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(PoketaSpacing.sm))
                        Text(
                            "${progress.percent}%",
                            style = MaterialTheme.typography.titleSmall.tabular(),
                            color = colors.limeDeep
                        )
                    }
                    Spacer(Modifier.height(PoketaSpacing.xs))
                    Text(
                        "${Money.format(progress.saved)} dari ${Money.format(goal.targetAmount)}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = colors.inkSoft
                    )
                    Spacer(Modifier.height(PoketaSpacing.sm))
                    PoketaProgressBar(progress.fraction)
                }
            }
        }

        item(key = "title-bills", contentType = "section-title") {
            SectionTitle(
                text = "Tagihan mendatang",
                trailing = {
                    TextButton(
                        onClick = { onOpenPlanTab(2) },
                        modifier = Modifier.heightIn(min = PoketaSpacing.minTouchTarget)
                    ) {
                        Text("Kelola", color = colors.limeDeep, style = MaterialTheme.typography.labelLarge)
                    }
                }
            )
        }
        if (unpaidNear.isEmpty()) {
            item(key = "empty-bills", contentType = "empty-card") {
                PoketaCard {
                    Text(
                        "Tidak ada tagihan belum lunas dalam 30 hari ke depan.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSoft
                    )
                }
            }
        } else {
            items(
                items = unpaidNear.take(3),
                key = { "occ-${it.id}" },
                contentType = { "upcoming-bill" }
            ) { occurrence ->
                UpcomingBillRow(occurrence, billsById[occurrence.billId]?.name ?: "Tagihan", today)
            }
        }

        item(key = "title-transactions", contentType = "section-title") {
            SectionTitle(
                text = "Transaksi terakhir",
                trailing = {
                    TextButton(
                        onClick = onOpenTransactions,
                        modifier = Modifier.heightIn(min = PoketaSpacing.minTouchTarget)
                    ) {
                        Text("Semua", color = colors.limeDeep, style = MaterialTheme.typography.labelLarge)
                    }
                }
            )
        }
        if (transactions.isEmpty()) {
            item(key = "empty-transactions", contentType = "empty-state") {
                EmptyState(
                    icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                    title = "Belum ada transaksi",
                    subtitle = "Catat pemasukan atau pengeluaran pertamamu agar ringkasan ini mulai terisi.",
                    actionLabel = "Catat transaksi",
                    onAction = onOpenTransactions
                )
            }
        } else {
            items(
                items = transactions.take(5),
                key = { "tx-${it.id}" },
                contentType = { "transaction-row" }
            ) { tx ->
                TransactionRow(tx, categoryNames[tx.categoryId] ?: "Tanpa Kategori")
            }
        }

        item(key = "local-footer", contentType = "footer") {
            Text(
                text = "Semua perhitungan dan AI berjalan lokal di perangkatmu.",
                style = MaterialTheme.typography.labelSmall,
                color = colors.inkSoft,
                modifier = Modifier.padding(top = PoketaSpacing.xs, bottom = PoketaSpacing.sm)
            )
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = PoketaTheme.colors
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.heroContentMuted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(PoketaSpacing.xxs))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.tabular(),
            color = colors.heroContent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun QuickAction(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = PoketaTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .heightIn(min = 76.dp)
            .poketaPressScale(interactionSource)
            .clip(MaterialTheme.shapes.medium)
            .background(colors.card)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .padding(horizontal = PoketaSpacing.xs, vertical = PoketaSpacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(colors.limeSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = colors.limeDeep,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(Modifier.height(PoketaSpacing.xs + PoketaSpacing.xxs))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.ink,
            maxLines = 2,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun priorityColors(priority: InsightPriority): Pair<Color, Color> {
    val colors = PoketaTheme.colors
    return when (priority) {
        InsightPriority.P0 -> colors.dangerSoft to colors.danger
        InsightPriority.P1 -> colors.warningSoft to colors.warning
        InsightPriority.P2 -> colors.infoSoft to colors.info
        InsightPriority.P3 -> colors.safeSoft to colors.safe
    }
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
    val colors = PoketaTheme.colors
    val (container, content) = priorityColors(insight.priority)
    PoketaCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Pill(priorityLabel(insight.priority), container, content = content)
            Spacer(Modifier.weight(1f))
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.inkSoft)
        }
        Spacer(Modifier.height(PoketaSpacing.sm))
        Text(insight.title, style = MaterialTheme.typography.titleSmall, color = colors.ink)
        Spacer(Modifier.height(PoketaSpacing.xxs))
        Text(
            insight.body,
            style = MaterialTheme.typography.bodySmall,
            color = colors.inkSoft,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BudgetMiniCard(progress: BudgetProgress, name: String, onClick: () -> Unit) {
    val colors = PoketaTheme.colors
    val color = when (progress.state) {
        BudgetState.SAFE -> colors.safe
        BudgetState.WARNING -> colors.warning
        BudgetState.EXCEEDED -> colors.danger
    }
    val soft = when (progress.state) {
        BudgetState.SAFE -> colors.safeSoft
        BudgetState.WARNING -> colors.warningSoft
        BudgetState.EXCEEDED -> colors.dangerSoft
    }
    PoketaCard(modifier = Modifier.width(232.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                name,
                style = MaterialTheme.typography.titleSmall,
                color = colors.ink,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(PoketaSpacing.xs + PoketaSpacing.xxs))
            Pill("${progress.utilizationPercent.toInt()}%", soft, content = color)
        }
        Spacer(Modifier.height(PoketaSpacing.xs + PoketaSpacing.xxs))
        Text(
            "${Money.format(progress.used)} / ${Money.format(progress.budget.limitAmount)}",
            style = MaterialTheme.typography.bodySmall.tabular(),
            color = colors.inkSoft,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(PoketaSpacing.sm))
        PoketaProgressBar(progress.utilizationPercent / 100f, color = color)
    }
}

@Composable
fun UpcomingBillRow(occurrence: BillOccurrenceEntity, billName: String, today: LocalDate) {
    val colors = PoketaTheme.colors
    val days = ChronoUnit.DAYS.between(today, occurrence.dueDate)
    val pillText: String
    val container: Color
    val content: Color
    when {
        days < 0 -> {
            pillText = "Terlambat ${-days} hari"
            container = colors.dangerSoft
            content = colors.danger
        }
        days == 0L -> {
            pillText = "Jatuh tempo hari ini"
            container = colors.warningSoft
            content = colors.warning
        }
        else -> {
            pillText = "$days hari lagi"
            container = colors.infoSoft
            content = colors.info
        }
    }
    PoketaCard(contentPadding = PaddingValues(PoketaSpacing.md + PoketaSpacing.xxs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    billName,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(PoketaSpacing.xxs))
                Text(
                    "Jatuh tempo ${DateFormats.formatDate(occurrence.dueDate)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSoft
                )
            }
            Spacer(Modifier.width(PoketaSpacing.sm))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    Money.format(occurrence.amount),
                    style = MaterialTheme.typography.titleSmall.tabular(),
                    color = colors.ink
                )
                Spacer(Modifier.height(PoketaSpacing.xs))
                Pill(pillText, container, content = content)
            }
        }
    }
}

@Composable
fun TransactionRow(tx: TransactionEntity, categoryName: String) {
    val colors = PoketaTheme.colors
    val inflow = tx.type != TransactionType.EXPENSE
    val initial = categoryName.trim().firstOrNull()?.uppercase() ?: "?"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(colors.card)
            .padding(horizontal = PoketaSpacing.md + PoketaSpacing.xxs, vertical = PoketaSpacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (inflow) colors.safeSoft else colors.limeSoft),
            contentAlignment = Alignment.Center
        ) {
            Text(
                initial,
                style = MaterialTheme.typography.titleSmall,
                color = if (inflow) colors.safe else colors.ink
            )
        }
        Spacer(Modifier.width(PoketaSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = categoryName,
                style = MaterialTheme.typography.titleSmall,
                color = colors.ink,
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
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkSoft,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(PoketaSpacing.sm))
        Text(
            text = Money.formatSigned(inflow, tx.amount),
            style = MaterialTheme.typography.titleSmall.tabular(),
            color = if (inflow) colors.safe else colors.ink
        )
    }
}
