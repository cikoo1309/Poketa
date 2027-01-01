package com.poketa.app.ui.screens

import android.text.format.Formatter
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.poketa.app.ai.ModelCatalog
import com.poketa.app.ai.ModelSpec
import com.poketa.app.ui.PoketaViewModel
import com.poketa.app.ui.components.Pill
import com.poketa.app.ui.components.PoketaCard
import com.poketa.app.ui.components.PoketaDropdown
import com.poketa.app.ui.components.PoketaProgressBar
import com.poketa.app.ui.components.PoketaTopBar
import com.poketa.app.ui.components.PrimaryButton
import com.poketa.app.ui.components.SecondaryButton
import com.poketa.app.ui.components.ConfirmDialog
import com.poketa.app.ui.components.rememberFeedback
import com.poketa.app.ui.theme.PoketaPalette

@Composable
fun ModelsScreen(vm: PoketaViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val settings = vm.settings.collectAsState().value
    val download = vm.downloadState.collectAsState().value
    val feedback = rememberFeedback()
    val manager = vm.container.modelManager
    val totalRam = remember { manager.totalRamGb() }
    val statuses = manager.allStatuses()
    val activeSpec = remember(settings.aiBackend, statuses) { manager.activeSpec(settings.aiBackend) }
    val backendOptions = remember(statuses) { listOf("auto", "local") + statuses.filter { it.installed }.map { it.spec.id } }
    var deleting by remember { mutableStateOf<ModelSpec?>(null) }
    val listState = rememberLazyListState()

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        item { PoketaTopBar(title = "Model AI Lokal", onBack = onBack) }
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                PoketaCard(containerColor = Color(0xFFF4F8EC)) {
                    Text("100% di perangkat", style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Model AI diunduh sekali dari Hugging Face, lalu berjalan penuh di perangkatmu. Tidak ada pertanyaan, data keuangan, atau memori yang dikirim ke server. Tanpa model, asisten tetap menjawab memakai mesin lokal deterministik.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PoketaPalette.inkSoft
                    )
                }
                Spacer(Modifier.height(10.dp))
                PoketaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("RAM perangkat", style = MaterialTheme.typography.labelMedium, color = PoketaPalette.inkSoft)
                            Text("± $totalRam GB", style = MaterialTheme.typography.titleMedium, color = PoketaPalette.ink)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Mesin jawaban aktif", style = MaterialTheme.typography.labelMedium, color = PoketaPalette.inkSoft)
                            Text(
                                text = when {
                                    settings.aiBackend == "local" -> "Mesin lokal deterministik"
                                    activeSpec != null -> activeSpec.displayName
                                    else -> "Mesin lokal deterministik"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = PoketaPalette.limeDeep
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    val labels = mapOf(
                        "auto" to "Otomatis (pilih model terpasang sesuai RAM)",
                        "local" to "Mesin lokal deterministik (tanpa model)"
                    ) + statuses.filter { it.installed }.associate { it.spec.id to it.spec.displayName }
                    PoketaDropdown(
                        label = "Pilih mesin jawaban",
                        options = backendOptions,
                        selected = settings.aiBackend.takeIf { it in backendOptions } ?: "auto",
                        optionLabel = { key -> labels[key] ?: key },
                        onSelect = { key ->
                            feedback.tap()
                            vm.editPrefs { setAiBackend(key) }
                        }
                    )
                }
                if (download.message != null && !download.active && download.error == null) {
                    Spacer(Modifier.height(8.dp))
                    Text(download.message, style = MaterialTheme.typography.bodySmall, color = PoketaPalette.limeDeep)
                }
                Spacer(Modifier.height(14.dp))
                Text("Unduhan", style = MaterialTheme.typography.titleMedium, color = PoketaPalette.ink)
                Spacer(Modifier.height(2.dp))
                Text(
                    "Ukuran berkas besar. Gunakan Wi-Fi dan biarkan aplikasi tetap terbuka selama pengunduhan. Integritas berkas diverifikasi dengan SHA-256 sebelum dipakai.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PoketaPalette.inkSoft
                )
            }
        }
        items(
            statuses,
            key = { it.spec.id },
            contentType = { it.spec.id.hashCode() }
        ) { status ->
            val spec = status.spec
            val isThisDownloading = download.active && download.modelId == spec.id
            val isOtherDownloading = download.active && download.modelId != spec.id
            val lowRam = totalRam < spec.minRamGb
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                PoketaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(spec.displayName, style = MaterialTheme.typography.titleMedium, color = PoketaPalette.ink)
                            Text(spec.recommendedFor, style = MaterialTheme.typography.labelMedium, color = PoketaPalette.limeDeep)
                        }
                        Pill(
                            text = if (status.installed) "Terpasang" else "Belum ada",
                            container = if (status.installed) PoketaPalette.safeSoft else Color(0xFFE7EEDC),
                            content = if (status.installed) PoketaPalette.safe else PoketaPalette.inkSoft
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(spec.description, style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "${Formatter.formatShortFileSize(context, spec.sizeBytes)} · min. RAM ${spec.minRamGb} GB · konteks ${spec.contextTokens} token",
                        style = MaterialTheme.typography.labelSmall,
                        color = PoketaPalette.inkSoft
                    )
                    if (lowRam) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "RAM perangkatmu ± $totalRam GB, di bawah anjuran ${spec.minRamGb} GB. Bisa dicoba, tetapi mungkin lambat atau gagal dimuat.",
                            style = MaterialTheme.typography.labelSmall,
                            color = PoketaPalette.warning
                        )
                    }
                    if (isThisDownloading) {
                        Spacer(Modifier.height(10.dp))
                        PoketaProgressBar(download.progress.coerceIn(0f, 1f))
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${(download.progress * 100).toInt()}% · ${Formatter.formatShortFileSize(context, download.bytesDownloaded)} / ${Formatter.formatShortFileSize(context, download.totalBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = PoketaPalette.inkSoft
                        )
                        Spacer(Modifier.height(8.dp))
                        SecondaryButton(
                            text = "Batalkan unduhan",
                            onClick = { vm.cancelDownload() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else if (download.error != null && download.modelId == spec.id) {
                        Spacer(Modifier.height(8.dp))
                        Text("Unduhan gagal: ${download.error}", style = MaterialTheme.typography.bodySmall, color = PoketaPalette.danger)
                    }
                    Spacer(Modifier.height(10.dp))
                    if (status.installed) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (settings.aiBackend != spec.id) {
                                SecondaryButton(
                                    text = "Pakai model ini",
                                    onClick = {
                                        feedback.tap()
                                        vm.editPrefs { setAiBackend(spec.id) }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                Pill("Sedang dipilih", PoketaPalette.limeSoft, content = PoketaPalette.limeDeep)
                                Spacer(Modifier.weight(1f))
                            }
                            SecondaryButton(
                                text = "Hapus",
                                onClick = { deleting = spec },
                                modifier = Modifier.weight(1f),
                                danger = true,
                                icon = Icons.Rounded.DeleteOutline
                            )
                        }
                    } else {
                        PrimaryButton(
                            text = if (isOtherDownloading) "Tunggu unduhan lain selesai" else "Unduh model",
                            onClick = {
                                feedback.tap()
                                vm.downloadModel(spec)
                            },
                            enabled = !isOtherDownloading,
                            icon = Icons.Rounded.CloudDownload
                        )
                    }
                }
            }
        }
        item {
            Text(
                "Sumber model: huggingface.co/litert-community (format LiteRT-LM). Unduhan diverifikasi terhadap SHA-256 yang tercantum di katalog aplikasi.",
                style = MaterialTheme.typography.labelSmall,
                color = PoketaPalette.inkSoft,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )
        }
    }

    deleting?.let { spec ->
        ConfirmDialog(
            title = "Hapus model ${spec.displayName}?",
            text = "Berkas model akan dihapus dari perangkat. Kamu perlu mengunduh ulang untuk memakainya lagi. Setelah dihapus, asisten kembali ke mesin lokal deterministik bila tidak ada model lain.",
            confirmText = "Hapus",
            danger = true,
            onConfirm = {
                deleting = null
                vm.deleteModel(spec)
            },
            onDismiss = { deleting = null }
        )
    }
}
