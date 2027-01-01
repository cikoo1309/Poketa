package com.poketa.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.gson.JsonParser
import com.poketa.app.core.model.InsightEntity
import com.poketa.app.core.model.InsightFeedback
import com.poketa.app.core.model.InsightKind
import com.poketa.app.core.util.DateFormats
import com.poketa.app.ui.PoketaViewModel
import com.poketa.app.ui.components.ConfirmDialog
import com.poketa.app.ui.components.EmptyState
import com.poketa.app.ui.components.Pill
import com.poketa.app.ui.components.PoketaCard
import com.poketa.app.ui.components.PoketaTopBar
import com.poketa.app.ui.components.rememberFeedback
import com.poketa.app.ui.theme.PoketaPalette
import java.util.Locale

private fun kindLabel(kind: InsightKind): String = when (kind) {
    InsightKind.BILL_DUE, InsightKind.BILL_OVERDUE -> "Tagihan"
    InsightKind.BUDGET_WARNING, InsightKind.BUDGET_EXCEEDED -> "Anggaran"
    InsightKind.SAVINGS_PROGRESS, InsightKind.SAVINGS_COMPLETED -> "Tabungan"
    InsightKind.SPENDING_ANOMALY -> "Anomali pengeluaran"
    InsightKind.DATA_INTEGRITY -> "Integritas data"
}

private fun parseEvidence(json: String): List<String> = runCatching {
    JsonParser.parseString(json).asJsonArray.mapNotNull { it.asString }
}.getOrDefault(emptyList())

@Composable
fun InsightsScreen(
    vm: PoketaViewModel,
    onBack: () -> Unit
) {
    val insights = vm.insights.collectAsState().value
    val feedback = rememberFeedback()
    val expanded = remember { mutableStateMapOf<Long, Boolean>() }
    var dismissing by remember { mutableStateOf<InsightEntity?>(null) }
    val listState = rememberLazyListState()

    Column(modifier = Modifier.fillMaxSize()) {
        PoketaTopBar(
            title = "Wawasan",
            onBack = onBack,
            actions = {
                IconButton(onClick = {
                    feedback.tap()
                    vm.refreshInsights(showToast = true)
                }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Perbarui wawasan", tint = PoketaPalette.ink)
                }
            }
        )
        if (insights.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.Lightbulb,
                title = "Belum ada wawasan aktif",
                subtitle = "Poketa memeriksa tagihan, anggaran, anomali pengeluaran, dan progres tabungan secara berkala. Semua wawasan disertai bukti dan perhitungan yang bisa kamu periksa.",
                actionLabel = "Periksa sekarang",
                onAction = {
                    feedback.tap()
                    vm.refreshInsights(showToast = true)
                },
                modifier = Modifier.fillMaxSize().padding(bottom = 60.dp)
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Text(
                        "Diurutkan berdasarkan prioritas dan skor. Ketuk kartu untuk melihat bukti, periode analisis, dan tingkat keyakinannya.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PoketaPalette.inkSoft
                    )
                }
                items(
                    insights,
                    key = { it.id },
                    contentType = { it.kind.ordinal }
                ) { insight ->
                    val isExpanded = expanded[insight.id] == true
                    InsightDetailCard(
                        insight = insight,
                        expanded = isExpanded,
                        onToggle = { expanded[insight.id] = !isExpanded },
                        onFeedback = { value ->
                            feedback.tap()
                            val next = if (insight.feedback == value) InsightFeedback.NONE else value
                            vm.setInsightFeedback(insight.id, next)
                        },
                        onDismiss = { dismissing = insight }
                    )
                }
            }
        }
    }

    dismissing?.let { insight ->
        ConfirmDialog(
            title = "Sembunyikan wawasan ini?",
            text = "Wawasan \"${insight.title}\" akan disembunyikan dari daftar. Wawasan dengan kondisi yang sama tidak akan muncul lagi pada periode yang sama.",
            confirmText = "Sembunyikan",
            onConfirm = {
                dismissing = null
                feedback.tap()
                vm.dismissInsight(insight.id)
            },
            onDismiss = { dismissing = null }
        )
    }
}

@Composable
private fun InsightDetailCard(
    insight: InsightEntity,
    expanded: Boolean,
    onToggle: () -> Unit,
    onFeedback: (InsightFeedback) -> Unit,
    onDismiss: () -> Unit
) {
    val (soft, strong) = priorityColors(insight.priority)
    PoketaCard(modifier = Modifier.clickable(onClick = onToggle)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Pill(priorityLabel(insight.priority), soft, content = strong)
            Spacer(Modifier.width(8.dp))
            Text(kindLabel(insight.kind), style = MaterialTheme.typography.labelSmall, color = PoketaPalette.inkSoft, modifier = Modifier.weight(1f))
            IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Sembunyikan wawasan", tint = PoketaPalette.inkSoft, modifier = Modifier.size(17.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(insight.title, style = MaterialTheme.typography.titleMedium, color = PoketaPalette.ink)
        Spacer(Modifier.height(4.dp))
        Text(insight.body, style = MaterialTheme.typography.bodyMedium, color = PoketaPalette.inkSoft)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier.clickable(onClick = onToggle).padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (expanded) "Sembunyikan bukti" else "Lihat bukti & perhitungan",
                    style = MaterialTheme.typography.labelMedium,
                    color = PoketaPalette.limeDeep,
                    fontWeight = FontWeight.SemiBold
                )
                Icon(
                    if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = PoketaPalette.limeDeep,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { onFeedback(InsightFeedback.USEFUL) }, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Rounded.ThumbUp,
                    contentDescription = "Berguna",
                    tint = if (insight.feedback == InsightFeedback.USEFUL) PoketaPalette.limeDeep else PoketaPalette.inkSoft,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = { onFeedback(InsightFeedback.NOT_USEFUL) }, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Rounded.ThumbDown,
                    contentDescription = "Tidak berguna",
                    tint = if (insight.feedback == InsightFeedback.NOT_USEFUL) PoketaPalette.limeDeep else PoketaPalette.inkSoft,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(
                expandFrom = Alignment.Top,
                animationSpec = tween(300, easing = { t -> t * t })
            ) + fadeIn(animationSpec = tween(250)),
            exit = shrinkVertically(
                shrinkTowards = Alignment.Top,
                animationSpec = tween(200, easing = { t -> t * t })
            ) + fadeOut(animationSpec = tween(150))
        ) {
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .background(Color(0xFFF4F8EC))
                    .padding(12.dp)
                    .animateContentSize(animationSpec = tween(300))
            ) {
                Text("Bukti", style = MaterialTheme.typography.labelMedium, color = PoketaPalette.limeDeep, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                parseEvidence(insight.evidenceJson).forEach { line ->
                    Text("• $line", style = MaterialTheme.typography.bodySmall, color = PoketaPalette.ink, modifier = Modifier.padding(bottom = 2.dp))
                }
                Spacer(Modifier.height(8.dp))
                MetaRow("Periode analisis", insight.analysisPeriod)
                MetaRow("Hasil perhitungan", insight.calculationResult)
                MetaRow("Kelengkapan data", insight.dataCompleteness)
                MetaRow("Tingkat keyakinan", insight.reliability)
                MetaRow("Skor relevansi", String.format(Locale.US, "%.2f", insight.score))
                MetaRow("Dibuat", DateFormats.formatDateTime(insight.createdAt))
            }
        }
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    Column(modifier = Modifier.padding(bottom = 6.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = PoketaPalette.inkSoft)
        Text(value, style = MaterialTheme.typography.bodySmall, color = PoketaPalette.ink)
    }
}
