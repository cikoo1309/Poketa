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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.poketa.app.ui.ChatUiMessage
import com.poketa.app.ui.PoketaViewModel
import com.poketa.app.ui.components.PoketaCard
import com.poketa.app.ui.components.poketaFieldColors
import com.poketa.app.ui.components.rememberFeedback
import com.poketa.app.ui.theme.PoketaPalette

private val suggestions = listOf(
    "Berapa saldo aktualku?",
    "Ringkasan pengeluaran bulan ini",
    "Tagihan apa yang harus dibayar?",
    "Apakah anggaran makan aman?",
    "Bagaimana progres target tabunganku?"
)

@Composable
fun AssistantScreen(vm: PoketaViewModel, onOpenMemory: () -> Unit, onOpenModels: () -> Unit) {
    val chat = vm.chat.collectAsState().value
    val asking = vm.asking.collectAsState().value
    val settings = vm.settings.collectAsState().value
    val feedback = rememberFeedback()
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val activeSpec = remember(settings.aiBackend) {
        vm.container.modelManager.activeSpec(settings.aiBackend)
    }
    val subtitle = when {
        settings.aiBackend == "local" -> "Mesin lokal deterministik · tanpa model AI"
        activeSpec != null -> "Model AI: ${activeSpec.displayName} · berjalan lokal"
        else -> "Mesin lokal deterministik · model AI belum aktif"
    }

    LaunchedEffect(chat.size, asking) {
        if (chat.isNotEmpty()) {
            runCatching { listState.animateScrollToItem(chat.size - 1) }
        }
    }

    Column(modifier = Modifier.fillMaxSize().imePadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Asisten Poketa", style = MaterialTheme.typography.headlineSmall, color = PoketaPalette.ink)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
            }
            if (chat.isNotEmpty()) {
                IconButton(onClick = {
                    feedback.tap()
                    vm.clearChat()
                }) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = "Bersihkan percakapan", tint = PoketaPalette.inkSoft)
                }
            }
            IconButton(onClick = onOpenMemory) {
                Icon(Icons.Rounded.Psychology, contentDescription = "Pusat Memori", tint = PoketaPalette.ink)
            }
        }

        if (chat.isEmpty()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        modifier = Modifier.size(34.dp).clip(CircleShape).background(PoketaPalette.lime),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = PoketaPalette.ink, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 18.dp))
                            .background(PoketaPalette.card)
                            .border(1.dp, PoketaPalette.outlineSoft, RoundedCornerShape(topStart = 6.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 18.dp))
                            .padding(14.dp)
                    ) {
                        Text(
                            "Halo! Aku asisten keuangan lokalmu. Aku membaca ringkasan data Poketa di perangkat ini dan menjawab berdasarkan angka yang tercatat.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = PoketaPalette.ink
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Percakapan tidak dikirim ke internet. Aku tidak memberikan nasihat investasi atau pinjaman.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PoketaPalette.inkSoft
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text("Coba tanyakan", style = MaterialTheme.typography.titleMedium, color = PoketaPalette.ink)
                Spacer(Modifier.height(8.dp))
                suggestions.forEach { suggestion ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(PoketaPalette.card)
                            .border(1.dp, PoketaPalette.outlineSoft, MaterialTheme.shapes.medium)
                            .clickable {
                                feedback.tap()
                                vm.sendChat(suggestion)
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(suggestion, style = MaterialTheme.typography.bodyMedium, color = PoketaPalette.ink, modifier = Modifier.weight(1f))
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, tint = PoketaPalette.limeDeep, modifier = Modifier.size(16.dp))
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    if (activeSpec == null) {
                        "Kamu memakai mesin lokal deterministik. Pasang model AI di Pengaturan → Model AI untuk jawaban yang lebih luwes, tetap sepenuhnya di perangkat."
                    } else {
                        "Model AI aktif: ${activeSpec.displayName}. Jawaban model tetap diverifikasi terhadap angka di ringkasanmu sebelum ditampilkan."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = PoketaPalette.inkSoft
                )
                if (activeSpec == null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Buka pengaturan model",
                        style = MaterialTheme.typography.labelMedium,
                        color = PoketaPalette.limeDeep,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable(onClick = onOpenModels).padding(vertical = 6.dp)
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                state = listState,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    chat,
                    key = { it.id },
                    contentType = { if (it.fromUser) 0 else if (it.pending) 2 else 1 }
                ) { message ->
                    ChatBubble(message)
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PoketaPalette.card)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it.take(600) },
                placeholder = { Text("Tanyakan soal keuanganmu…") },
                shape = RoundedCornerShape(24.dp),
                maxLines = 4,
                colors = poketaFieldColors,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            FilledIconButton(
                onClick = {
                    val text = input.trim()
                    if (text.isNotEmpty() && !asking) {
                        feedback.tap()
                        input = ""
                        vm.sendChat(text)
                    }
                },
                enabled = input.isNotBlank() && !asking,
                modifier = Modifier.size(50.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = PoketaPalette.ink,
                    contentColor = PoketaPalette.lime,
                    disabledContainerColor = Color(0xFFE1E8D5),
                    disabledContentColor = Color(0xFF8A9283)
                )
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Kirim")
            }
        }
    }
}

@Composable
private fun ChatBubble(message: ChatUiMessage) {
    if (message.fromUser) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Column(
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 6.dp))
                    .background(PoketaPalette.ink)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(message.text, style = MaterialTheme.typography.bodyMedium, color = Color.White)
            }
        }
        return
    }
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier.size(30.dp).clip(CircleShape).background(PoketaPalette.lime),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = PoketaPalette.ink, modifier = Modifier.size(15.dp))
        }
        Spacer(Modifier.width(8.dp))
        Column(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 18.dp))
                .background(PoketaPalette.card)
                .border(
                    1.dp,
                    PoketaPalette.outlineSoft,
                    RoundedCornerShape(topStart = 6.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 18.dp)
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            if (message.pending) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = PoketaPalette.limeDeep
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Sedang menyusun jawaban…", style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
                }
            } else {
                if (message.modeLabel != null) {
                    Text(
                        message.modeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = PoketaPalette.limeDeep,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                }
                Text(message.text, style = MaterialTheme.typography.bodyMedium, color = PoketaPalette.ink)
                if (message.sources.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Sumber data: ${message.sources.joinToString(", ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = PoketaPalette.inkSoft
                    )
                }
                if (message.notice != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(message.notice, style = MaterialTheme.typography.labelSmall, color = PoketaPalette.warning)
                }
                if (message.proposals > 0) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${message.proposals} usulan memori menunggu persetujuanmu di Pusat Memori.",
                        style = MaterialTheme.typography.labelSmall,
                        color = PoketaPalette.limeDeep
                    )
                }
            }
        }
    }
}
