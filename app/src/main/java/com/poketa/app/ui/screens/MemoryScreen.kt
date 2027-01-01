package com.poketa.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.poketa.app.core.model.ApprovalStatus
import com.poketa.app.core.model.MemoryEvidenceEntity
import com.poketa.app.core.model.MemoryItemEntity
import com.poketa.app.core.model.MemoryPreferenceEntity
import com.poketa.app.core.model.MemoryProposalEntity
import com.poketa.app.core.model.MemorySourceType
import com.poketa.app.core.model.MemoryState
import com.poketa.app.core.model.MemoryType
import com.poketa.app.core.model.ProposalState
import com.poketa.app.core.util.DateFormats
import com.poketa.app.ui.PoketaViewModel
import com.poketa.app.ui.components.ConfirmDialog
import com.poketa.app.ui.components.EmptyState
import com.poketa.app.ui.components.Pill
import com.poketa.app.ui.components.PoketaCard
import com.poketa.app.ui.components.PoketaProgressBar
import com.poketa.app.ui.components.PoketaSheet
import com.poketa.app.ui.components.PoketaTextField
import com.poketa.app.ui.components.PoketaTopBar
import com.poketa.app.ui.components.PrimaryButton
import com.poketa.app.ui.components.SecondaryButton
import com.poketa.app.ui.components.SegmentedTabs
import com.poketa.app.ui.components.SwitchRow
import com.poketa.app.ui.components.poketaFieldColors
import com.poketa.app.ui.components.rememberFeedback
import com.poketa.app.ui.theme.PoketaPalette

private val RETENTION_OPTIONS = listOf(
    0 to "Selamanya",
    30 to "30 hari",
    90 to "90 hari",
    365 to "1 tahun"
)

private fun memoryTypeLabel(type: MemoryType): String = when (type) {
    MemoryType.IDENTITY -> "Identitas"
    MemoryType.FINANCIAL_FACT -> "Fakta keuangan"
    MemoryType.EPISODIC -> "Peristiwa"
    MemoryType.BEHAVIORAL -> "Kebiasaan"
    MemoryType.GOAL -> "Tujuan"
    MemoryType.DECISION -> "Keputusan"
    MemoryType.RELATIONAL -> "Relasi"
    MemoryType.CONVERSATIONAL -> "Percakapan"
    MemoryType.HYPOTHESIS -> "Hipotesis"
}

private fun memorySourceLabel(source: MemorySourceType): String = when (source) {
    MemorySourceType.USER_INPUT -> "Input pengguna"
    MemorySourceType.APP_EVENT -> "Peristiwa aplikasi"
    MemorySourceType.TRANSACTION -> "Transaksi"
    MemorySourceType.BUDGET -> "Anggaran"
    MemorySourceType.SAVINGS_GOAL -> "Target tabungan"
    MemorySourceType.BILL -> "Tagihan"
    MemorySourceType.CONVERSATION -> "Percakapan"
    MemorySourceType.SYSTEM -> "Sistem"
}

private fun memoryStateLabel(state: MemoryState): String = when (state) {
    MemoryState.CONFIRMED -> "Terkonfirmasi"
    MemoryState.OBSERVED -> "Teramati"
    MemoryState.INFERRED -> "Disimpulkan"
    MemoryState.PENDING -> "Menunggu"
    MemoryState.STALE -> "Usang"
    MemoryState.SUPERSEDED -> "Digantikan"
}

@Composable
private fun MemoryStatePill(state: MemoryState) {
    val (soft, strong) = when (state) {
        MemoryState.CONFIRMED -> PoketaPalette.safeSoft to PoketaPalette.safe
        MemoryState.OBSERVED -> PoketaPalette.infoSoft to PoketaPalette.info
        MemoryState.INFERRED, MemoryState.PENDING -> PoketaPalette.warningSoft to PoketaPalette.warning
        MemoryState.STALE, MemoryState.SUPERSEDED -> Color(0xFFE7EEDC) to PoketaPalette.inkSoft
    }
    Pill(memoryStateLabel(state), soft, content = strong)
}

@Composable
fun MemoryScreen(
    vm: PoketaViewModel,
    onBack: () -> Unit,
    onOpenAssistant: () -> Unit
) {
    val items = vm.memoryItems.collectAsState().value
    val proposals = vm.proposals.collectAsState().value
    val preferences = vm.memoryPreferences.collectAsState().value
    val summaries = vm.memorySummaries.collectAsState().value
    val events = vm.memoryEvents.collectAsState().value
    val feedback = rememberFeedback()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val pending = remember(proposals) { proposals.filter { it.state == ProposalState.PENDING } }

    Column(modifier = Modifier.fillMaxSize()) {
        PoketaTopBar(
            title = "Pusat Memori",
            onBack = onBack,
            actions = {
                IconButton(onClick = {
                    feedback.tap()
                    vm.regenerateSummaries()
                }) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = "Bangun ulang ringkasan", tint = PoketaPalette.ink)
                }
            }
        )
        SegmentedTabs(
            options = listOf(
                "Memori",
                if (pending.isEmpty()) "Usulan" else "Usulan (${pending.size})",
                "Preferensi"
            ),
            selectedIndex = tab,
            onSelect = { tab = it },
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
        )
        when (tab) {
            0 -> MemoryListTab(
                vm = vm,
                items = items,
                summaries = summaries.map { it.content },
                modifier = Modifier.weight(1f)
            )
            1 -> ProposalsTab(
                vm = vm,
                pending = pending,
                requireApproval = preferences?.requireApprovalForConversationFacts ?: true,
                onOpenAssistant = onOpenAssistant,
                modifier = Modifier.weight(1f)
            )
            else -> PreferencesTab(
                vm = vm,
                preferences = preferences,
                events = events,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun MemoryListTab(vm: PoketaViewModel, items: List<MemoryItemEntity>, summaries: List<String>, modifier: Modifier = Modifier) {
    val feedback = rememberFeedback()
    val expanded = remember { mutableStateMapOf<String, Boolean>() }
    val evidence = remember { mutableStateMapOf<String, List<MemoryEvidenceEntity>>() }
    var editing by remember { mutableStateOf<MemoryItemEntity?>(null) }
    var deleting by remember { mutableStateOf<MemoryItemEntity?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val grouped = remember(items) {
        items
            .sortedWith(compareByDescending<MemoryItemEntity> { it.pinned }.thenByDescending { it.updatedAt })
            .groupBy { it.type }
    }
    val listState = rememberLazyListState()

    if (items.isEmpty()) {
        EmptyState(
            icon = Icons.Rounded.Psychology,
            title = "Belum ada memori tersimpan",
            subtitle = "Memori adalah catatan yang kamu izinkan untuk diingat Poketa, misalnya tujuan keuangan atau kebiasaan yang kamu sebutkan saat mengobrol.",
            modifier = modifier.fillMaxWidth().padding(top = 40.dp)
        )
        return
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                "Semua memori tersimpan di perangkat ini dan bisa kamu sunting atau hapus kapan saja. Memori dipakai untuk mempersonalisasi jawaban asisten.",
                style = MaterialTheme.typography.bodySmall,
                color = PoketaPalette.inkSoft
            )
        }
        if (summaries.isNotEmpty()) {
            item {
                PoketaCard(containerColor = Color(0xFFF4F8EC)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = PoketaPalette.limeDeep, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Ringkasan memori", style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(summaries.first(), style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
                }
            }
        }
        grouped.forEach { (type, groupItems) ->
            item(key = "header-$type") {
                Text(
                    memoryTypeLabel(type),
                    style = MaterialTheme.typography.labelMedium,
                    color = PoketaPalette.limeDeep,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            items(
                groupItems,
                key = { it.id },
                contentType = { it.type.ordinal }
            ) { item ->
                val isExpanded = expanded[item.id] == true
                LaunchedEffect(isExpanded) {
                    if (isExpanded && evidence[item.id] == null) {
                        evidence[item.id] = runCatching { vm.evidenceFor(item.id) }.getOrDefault(emptyList())
                    }
                }
                PoketaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MemoryStatePill(item.state)
                        Spacer(Modifier.width(6.dp))
                        if (item.approvalStatus == ApprovalStatus.APPROVED) {
                            Pill("Disetujui", PoketaPalette.limeSoft, content = PoketaPalette.limeDeep)
                            Spacer(Modifier.width(6.dp))
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(
                            onClick = { vm.setMemoryPinned(item.id, !item.pinned) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Rounded.PushPin,
                                contentDescription = if (item.pinned) "Lepas sematan memori" else "Sematkan memori",
                                tint = if (item.pinned) PoketaPalette.limeDeep else PoketaPalette.inkSoft,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        IconButton(onClick = { editing = item }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Sunting memori", tint = PoketaPalette.inkSoft, modifier = Modifier.size(17.dp))
                        }
                        IconButton(onClick = { deleting = item }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus memori", tint = PoketaPalette.inkSoft, modifier = Modifier.size(18.dp))
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(item.content, style = MaterialTheme.typography.bodyMedium, color = PoketaPalette.ink)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Sumber: ${memorySourceLabel(item.sourceType)} · Diperbarui ${DateFormats.formatDateTime(item.updatedAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = PoketaPalette.inkSoft
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (isExpanded) "Sembunyikan bukti" else "Lihat bukti",
                        style = MaterialTheme.typography.labelMedium,
                        color = PoketaPalette.limeDeep,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { expanded[item.id] = !isExpanded }.padding(vertical = 4.dp)
                    )
                    if (isExpanded) {
                        val list = evidence[item.id]
                        Spacer(Modifier.height(4.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .background(Color(0xFFF4F8EC))
                                .padding(10.dp)
                        ) {
                            if (list == null) {
                                Text("Memuat bukti…", style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
                            } else if (list.isEmpty()) {
                                Text("Tidak ada bukti rinci untuk memori ini.", style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
                            } else {
                                list.forEach { ev ->
                                    Text(
                                        "• ${ev.description} (${DateFormats.formatDate(ev.createdAt.atZone(DateFormats.DEFAULT_ZONE).toLocalDate())})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PoketaPalette.ink,
                                        modifier = Modifier.padding(bottom = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(4.dp))
            SecondaryButton(
                text = "Hapus semua memori AI",
                onClick = { confirmClear = true },
                modifier = Modifier.fillMaxWidth(),
                danger = true,
                icon = Icons.Rounded.DeleteOutline
            )
        }
    }

    editing?.let { item ->
        EditTextDialog(
            title = "Sunting memori",
            initial = item.content,
            label = "Isi memori",
            confirmText = "Simpan",
            onConfirm = { text ->
                editing = null
                vm.editMemory(item.id, text) { feedback.success() }
            },
            onDismiss = { editing = null }
        )
    }
    deleting?.let { item ->
        ConfirmDialog(
            title = "Hapus memori ini?",
            text = "Poketa akan melupakan: \"${item.content}\". Tindakan ini tidak dapat dibatalkan.",
            confirmText = "Hapus",
            danger = true,
            onConfirm = {
                deleting = null
                vm.deleteMemory(item.id)
            },
            onDismiss = { deleting = null }
        )
    }
    if (confirmClear) {
        ConfirmDialog(
            title = "Hapus semua memori AI?",
            text = "Seluruh item memori, usulan, bukti, dan ringkasan akan dihapus. Data transaksi, anggaran, tabungan, dan tagihanmu tidak terpengaruh.",
            confirmText = "Hapus semua",
            danger = true,
            onConfirm = {
                confirmClear = false
                vm.clearAllMemories()
            },
            onDismiss = { confirmClear = false }
        )
    }
}

@Composable
private fun ProposalsTab(
    vm: PoketaViewModel,
    pending: List<MemoryProposalEntity>,
    requireApproval: Boolean,
    onOpenAssistant: () -> Unit,
    modifier: Modifier = Modifier
) {
    val feedback = rememberFeedback()
    var editing by remember { mutableStateOf<MemoryProposalEntity?>(null) }
    val listState = rememberLazyListState()

    if (pending.isEmpty()) {
        EmptyState(
            icon = Icons.Rounded.Inbox,
            title = "Tidak ada usulan menunggu",
            subtitle = if (requireApproval) {
                "Saat kamu bercerita tentang kebiasaan, tujuan, atau fakta keuangan di Asisten, Poketa dapat mengusulkan catatan memori. Kamu selalu yang memutuskan untuk menyetujuinya."
            } else {
                "Persetujuan fakta percakapan sedang dinonaktifkan di Preferensi, jadi fakta baru langsung disimpan."
            },
            actionLabel = "Buka Asisten",
            onAction = onOpenAssistant,
            modifier = modifier.fillMaxWidth().padding(top = 30.dp)
        )
        return
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                "Usulan berikut belum disimpan sebagai memori. Setujui untuk menyimpan, sunting isinya terlebih dahulu, atau tolak agar tidak diajukan lagi.",
                style = MaterialTheme.typography.bodySmall,
                color = PoketaPalette.inkSoft
            )
        }
        items(
            pending,
            key = { it.id },
            contentType = { it.type.ordinal }
        ) { proposal ->
            PoketaCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pill(memoryTypeLabel(proposal.type), PoketaPalette.limeSoft, content = PoketaPalette.limeDeep)
                    Spacer(Modifier.weight(1f))
                    Text(DateFormats.formatDateTime(proposal.createdAt), style = MaterialTheme.typography.labelSmall, color = PoketaPalette.inkSoft)
                }
                Spacer(Modifier.height(8.dp))
                Text(proposal.content, style = MaterialTheme.typography.bodyLarge, color = PoketaPalette.ink)
                Spacer(Modifier.height(4.dp))
                Text("Alasan: ${proposal.reason}", style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
                if (!proposal.sourceSnippet.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "\"${proposal.sourceSnippet}\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = PoketaPalette.inkSoft,
                        fontStyle = FontStyle.Italic
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton(
                        text = "Setujui",
                        onClick = {
                            vm.approveProposal(proposal.id) { feedback.success() }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryButton(
                        text = "Tolak",
                        onClick = {
                            feedback.tap()
                            vm.rejectProposal(proposal.id)
                        },
                        modifier = Modifier.weight(1f),
                        danger = true
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Sunting sebelum menyetujui",
                    style = MaterialTheme.typography.labelMedium,
                    color = PoketaPalette.limeDeep,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { editing = proposal }.padding(vertical = 6.dp)
                )
            }
        }
    }

    editing?.let { proposal ->
        EditTextDialog(
            title = "Sunting usulan memori",
            initial = proposal.content,
            label = "Isi memori",
            confirmText = "Setujui & simpan",
            onConfirm = { text ->
                editing = null
                vm.approveProposal(proposal.id, text) { feedback.success() }
            },
            onDismiss = { editing = null }
        )
    }
}

@Composable
private fun PreferencesTab(
    vm: PoketaViewModel,
    preferences: MemoryPreferenceEntity?,
    events: List<com.poketa.app.core.model.MemoryEventEntity>,
    modifier: Modifier = Modifier
) {
    val feedback = rememberFeedback()
    val prefs = preferences ?: MemoryPreferenceEntity()
    var confirmClear by remember { mutableStateOf(false) }
    val retentionOptions = remember(prefs.retentionDays) {
        val current = prefs.retentionDays.takeIf { it > 0 } ?: 0
        if (RETENTION_OPTIONS.any { it.first == current }) {
            RETENTION_OPTIONS
        } else {
            (RETENTION_OPTIONS + (current to "$current hari")).sortedBy { it.first }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        PoketaCard {
            Text("Kendali memori", style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink)
            Spacer(Modifier.height(4.dp))
            SwitchRow(
                title = "Tangkap peristiwa aplikasi",
                subtitle = "Simpan fakta penting saat kamu membuat anggaran, target tabungan, atau tagihan.",
                checked = prefs.autoCaptureAppEvents,
                onCheckedChange = { value ->
                    feedback.tap()
                    vm.updateMemoryPreferences(prefs.copy(autoCaptureAppEvents = value))
                }
            )
            SwitchRow(
                title = "Izinkan usulan dari kesimpulan",
                subtitle = "Poketa boleh mengusulkan memori dari pola data. Usulan tetap menunggu persetujuanmu.",
                checked = prefs.allowInferredProposals,
                onCheckedChange = { value ->
                    feedback.tap()
                    vm.updateMemoryPreferences(prefs.copy(allowInferredProposals = value))
                }
            )
            SwitchRow(
                title = "Wajib persetujuan untuk fakta percakapan",
                subtitle = "Fakta yang kamu sebut saat mengobrol tidak disimpan sebelum kamu setujui di tab Usulan.",
                checked = prefs.requireApprovalForConversationFacts,
                onCheckedChange = { value ->
                    feedback.tap()
                    vm.updateMemoryPreferences(prefs.copy(requireApprovalForConversationFacts = value))
                }
            )
            Spacer(Modifier.height(10.dp))
            Text("Retensi memori", style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink)
            Spacer(Modifier.height(4.dp))
            Text(
                "Memori yang tidak diperbarui lebih lama dari batas ini dihapus otomatis. Memori yang disematkan selalu dipertahankan.",
                style = MaterialTheme.typography.bodySmall,
                color = PoketaPalette.inkSoft
            )
            Spacer(Modifier.height(8.dp))
            SegmentedTabs(
                options = retentionOptions.map { it.second },
                selectedIndex = retentionOptions.indexOfFirst { it.first == (prefs.retentionDays.takeIf { days -> days > 0 } ?: 0) },
                onSelect = { index ->
                    val days = retentionOptions[index].first
                    if (days != prefs.retentionDays) {
                        feedback.tap()
                        vm.updateMemoryPreferences(prefs.copy(retentionDays = days))
                    }
                }
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (prefs.retentionDays <= 0) {
                    "Retensi: memori disimpan sampai kamu menghapusnya."
                } else {
                    "Retensi aktif: ${prefs.retentionDays} hari sejak pembaruan terakhir."
                },
                style = MaterialTheme.typography.bodySmall,
                color = PoketaPalette.inkSoft
            )
        }
        Spacer(Modifier.height(12.dp))
        PoketaCard {
            Text("Aktivitas memori terakhir", style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink)
            Spacer(Modifier.height(6.dp))
            if (events.isEmpty()) {
                Text("Belum ada aktivitas memori.", style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
            } else {
                events.take(12).forEach { event ->
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        Text(event.description, style = MaterialTheme.typography.bodySmall, color = PoketaPalette.ink)
                        Text(
                            "${event.eventType} · ${DateFormats.formatDateTime(event.createdAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = PoketaPalette.inkSoft
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        SecondaryButton(
            text = "Hapus semua memori AI",
            onClick = { confirmClear = true },
            modifier = Modifier.fillMaxWidth(),
            danger = true,
            icon = Icons.Rounded.DeleteOutline
        )
        Spacer(Modifier.height(16.dp))
    }

    if (confirmClear) {
        ConfirmDialog(
            title = "Hapus semua memori AI?",
            text = "Seluruh item memori, usulan, bukti, dan ringkasan akan dihapus. Data keuanganmu tidak terpengaruh.",
            confirmText = "Hapus semua",
            danger = true,
            onConfirm = {
                confirmClear = false
                vm.clearAllMemories()
            },
            onDismiss = { confirmClear = false }
        )
    }
}

@Composable
private fun EditTextDialog(
    title: String,
    initial: String,
    label: String,
    confirmText: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PoketaPalette.card,
        shape = MaterialTheme.shapes.large,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(300) },
                label = { Text(label) },
                minLines = 2,
                maxLines = 5,
                shape = MaterialTheme.shapes.small,
                colors = poketaFieldColors,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (text.isNotBlank()) onConfirm(text.trim())
                },
                enabled = text.isNotBlank()
            ) {
                Text(confirmText, color = PoketaPalette.limeDeep, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal", color = PoketaPalette.inkSoft) }
        }
    )
}
