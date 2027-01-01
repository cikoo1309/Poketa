package com.poketa.app.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.poketa.app.core.finance.FinanceCore
import com.poketa.app.core.util.Money
import com.poketa.app.ui.PoketaViewModel
import com.poketa.app.ui.components.AmountField
import com.poketa.app.ui.components.ConfirmDialog
import com.poketa.app.ui.components.Pill
import com.poketa.app.ui.components.PoketaCard
import com.poketa.app.ui.components.PoketaDropdown
import com.poketa.app.ui.components.PoketaSheet
import com.poketa.app.ui.components.PrimaryButton
import com.poketa.app.ui.components.SecondaryButton
import com.poketa.app.ui.components.SwitchRow
import com.poketa.app.ui.components.rememberFeedback
import com.poketa.app.ui.theme.PoketaPalette
import java.util.Locale

private fun notificationsGranted(context: Context): Boolean =
    Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

@Composable
fun SettingsScreen(
    vm: PoketaViewModel,
    onOpenCategories: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenInsights: () -> Unit,
    onDataWiped: () -> Unit
) {
    val context = LocalContext.current
    val settings = vm.settings.collectAsState().value
    val account = vm.account.collectAsState().value
    val transactions = vm.transactions.collectAsState().value
    val feedback = rememberFeedback()
    var permissionGranted by remember { mutableStateOf(notificationsGranted(context)) }
    var balanceSheetOpen by remember { mutableStateOf(false) }
    var confirmWipe by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionGranted = granted || notificationsGranted(context)
        if (permissionGranted) vm.onNotificationPermissionChanged()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionGranted = notificationsGranted(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val actualBalance = remember(account, transactions) {
        FinanceCore.actualBalance(account?.openingBalance ?: 0L, transactions)
    }
    val versionName = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "0.1.0"
    }
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 100.dp)
            .navigationBarsPadding()
    ) {
        Text("Pengaturan", style = MaterialTheme.typography.headlineSmall, color = PoketaPalette.ink)
        Text("Semua data dan AI tetap di perangkatmu.", style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
        Spacer(Modifier.height(12.dp))

        PoketaCard {
            Text("Saldo awal", style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(Money.format(account?.openingBalance ?: 0L), style = MaterialTheme.typography.titleLarge, color = PoketaPalette.ink)
                    Text("Saldo aktual saat ini ${Money.format(actualBalance)}", style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
                }
                TextButton(onClick = { balanceSheetOpen = true }) {
                    Text("Ubah", color = PoketaPalette.limeDeep, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        PoketaCard {
            Text("Notifikasi", style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink)
            SwitchRow(
                title = "Aktifkan notifikasi",
                subtitle = "Notifikasi lokal untuk tagihan, anggaran, anomali, dan progres tabungan.",
                checked = settings.notificationsEnabled,
                onCheckedChange = { value ->
                    feedback.tap()
                    vm.editPrefs { setNotificationsEnabled(value) }
                }
            )
            if (settings.notificationsEnabled) {
                if (!permissionGranted) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(PoketaPalette.warningSoft)
                            .padding(12.dp)
                    ) {
                        Text(
                            "Izin notifikasi belum diberikan. Tanpa izin ini, perangkat tidak menampilkan peringatan dari Poketa.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PoketaPalette.ink
                        )
                        Spacer(Modifier.height(8.dp))
                        SecondaryButton(
                            text = "Izinkan notifikasi",
                            onClick = {
                                if (Build.VERSION.SDK_INT >= 33) {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    permissionGranted = notificationsGranted(context)
                                    vm.onNotificationPermissionChanged()
                                }
                            }
                        )
                    }
                } else {
                    Spacer(Modifier.height(2.dp))
                    Pill("Izin notifikasi aktif", PoketaPalette.safeSoft, content = PoketaPalette.safe)
                }
                Spacer(Modifier.height(4.dp))
                SwitchRow(
                    title = "Pengiriman langsung",
                    subtitle = "Kirim wawasan segera saat terdeteksi, selama tidak terkena jam tenang atau batas harian.",
                    checked = settings.immediateDelivery,
                    onCheckedChange = { value -> vm.editPrefs { setImmediateDelivery(value) } }
                )
                SwitchRow(
                    title = "Ringkasan harian",
                    subtitle = "Satu ringkasan singkat sehari jika ada wawasan yang tertunda.",
                    checked = settings.dailyDigest,
                    onCheckedChange = { value -> vm.editPrefs { setDailyDigest(value) } }
                )
                Spacer(Modifier.height(6.dp))
                Text("Jenis wawasan yang dikirim", style = MaterialTheme.typography.labelMedium, color = PoketaPalette.inkSoft)
                SwitchRow(
                    title = "Tagihan & jatuh tempo",
                    checked = settings.billAlerts,
                    onCheckedChange = { value -> vm.editPrefs { setBillAlerts(value) } }
                )
                SwitchRow(
                    title = "Anggaran",
                    checked = settings.budgetAlerts,
                    onCheckedChange = { value -> vm.editPrefs { setBudgetAlerts(value) } }
                )
                SwitchRow(
                    title = "Perubahan pengeluaran",
                    subtitle = "Anomali pengeluaran dibanding rata-rata bulan sebelumnya.",
                    checked = settings.spendingChanges,
                    onCheckedChange = { value -> vm.editPrefs { setSpendingChanges(value) } }
                )
                SwitchRow(
                    title = "Progres tabungan",
                    checked = settings.savingsProgress,
                    onCheckedChange = { value -> vm.editPrefs { setSavingsProgress(value) } }
                )
                SwitchRow(
                    title = "Wawasan personal",
                    checked = settings.personalInsights,
                    onCheckedChange = { value -> vm.editPrefs { setPersonalInsights(value) } }
                )
                Spacer(Modifier.height(8.dp))
                SwitchRow(
                    title = "Jam tenang",
                    subtitle = "Tidak mengirim notifikasi biasa pada rentang jam ini.",
                    checked = settings.quietHoursEnabled,
                    onCheckedChange = { value -> vm.editPrefs { setQuietHoursEnabled(value) } }
                )
                if (settings.quietHoursEnabled) {
                    val hours = remember { (0..23).toList() }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PoketaDropdown(
                            label = "Mulai",
                            options = hours,
                            selected = settings.quietStartHour,
                            optionLabel = { String.format(Locale.US, "%02d:00", it) },
                            onSelect = { hour -> vm.editPrefs { setQuietStartHour(hour) } },
                            modifier = Modifier.weight(1f)
                        )
                        PoketaDropdown(
                            label = "Selesai",
                            options = hours,
                            selected = settings.quietEndHour,
                            optionLabel = { String.format(Locale.US, "%02d:00", it) },
                            onSelect = { hour -> vm.editPrefs { setQuietEndHour(hour) } },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
                val dailyOptions = remember { listOf(0, 1, 2, 3, 4, 5) }
                PoketaDropdown(
                    label = "Batas notifikasi biasa per hari",
                    options = dailyOptions,
                    selected = settings.maxDailyOrdinary,
                    optionLabel = { if (it == 0) "Hanya P0 (paling penting)" else "$it per hari" },
                    onSelect = { value -> vm.editPrefs { setMaxDailyOrdinary(value) } }
                )
                Spacer(Modifier.height(8.dp))
                val cooldownOptions = remember { listOf(0, 15, 30, 60, 120, 360, 720, 1440) }
                PoketaDropdown(
                    label = "Jeda antar wawasan sejenis",
                    options = cooldownOptions,
                    selected = settings.cooldownMinutes,
                    optionLabel = { minutes ->
                        when {
                            minutes == 0 -> "Tanpa jeda"
                            minutes < 60 -> "$minutes menit"
                            minutes % 60 == 0 -> "${minutes / 60} jam"
                            else -> "$minutes menit"
                        }
                    },
                    onSelect = { value -> vm.editPrefs { setCooldownMinutes(value) } }
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Wawasan prioritas P0 (masalah integritas data) selalu dikirim meskipun jam tenang atau batas harian sedang berlaku.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PoketaPalette.inkSoft
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        PoketaCard {
            Text("Tampilan & efek", style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink)
            SwitchRow(
                title = "Efek suara",
                subtitle = "Bunyi orisinal saat mengetuk, berhasil, gagal, dan mencatat kontribusi.",
                checked = settings.soundEnabled,
                onCheckedChange = { value ->
                    if (value) feedback.tap()
                    vm.editPrefs { setSoundEnabled(value) }
                }
            )
            if (settings.soundEnabled) {
                val volumeState = rememberSliderState(
                    value = settings.soundVolume,
                    trackRange = 0f..1f
                )
                LaunchedEffect(settings.soundVolume) {
                    if (volumeState.value != settings.soundVolume) volumeState.value = settings.soundVolume
                }
                Slider(
                    state = volumeState,
                    onValueChange = { value ->
                        volumeState.value = value
                        vm.editPrefs { setSoundVolume(value) }
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = PoketaPalette.limeDeep,
                        activeTrackColor = PoketaPalette.limeDeep,
                        inactiveTrackColor = Color(0xFFE1E8D5)
                    )
                )
            }
            SwitchRow(
                title = "Getaran",
                subtitle = "Umpan balik haptic halus saat berinteraksi.",
                checked = settings.hapticsEnabled,
                onCheckedChange = { value -> vm.editPrefs { setHapticsEnabled(value) } }
            )
            SwitchRow(
                title = "Kurangi animasi",
                subtitle = "Mengurangi gerakan visual pada transisi dan elemen dekoratif.",
                checked = settings.reducedMotion,
                onCheckedChange = { value -> vm.editPrefs { setReducedMotion(value) } }
            )
        }
        Spacer(Modifier.height(10.dp))

        PoketaCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 6.dp)) {
            SettingsNavRow(Icons.Rounded.CloudDownload, "Model AI lokal", "Unduh & pilih model on-device", onOpenModels)
            SettingsNavRow(Icons.Rounded.Psychology, "Pusat Memori", "Kelola apa yang diingat asisten", onOpenMemory)
            SettingsNavRow(Icons.Rounded.Lightbulb, "Wawasan", "Semua temuan dan buktinya", onOpenInsights)
            SettingsNavRow(Icons.Rounded.Category, "Kategori", "Tambah atau hapus kategori kustom", onOpenCategories)
            SettingsNavRow(Icons.Rounded.Backup, "Cadangan & Pemulihan", "Ekspor terenkripsi atau JSON polos", onOpenBackup)
        }
        Spacer(Modifier.height(10.dp))

        PoketaCard {
            Text("Tentang Poketa", style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink)
            Spacer(Modifier.height(4.dp))
            Text("Versi $versionName", style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
            Text(
                "Asisten keuangan pribadi yang berjalan sepenuhnya di perangkat: basis data terenkripsi SQLCipher, mesin aturan deterministik untuk wawasan, dan model bahasa lokal opsional lewat LiteRT-LM.",
                style = MaterialTheme.typography.bodySmall,
                color = PoketaPalette.inkSoft
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Poketa tidak memberikan nasihat investasi, kredit, atau pinjaman, dan tidak mengirim data ke server.",
                style = MaterialTheme.typography.labelSmall,
                color = PoketaPalette.inkSoft
            )
        }
        Spacer(Modifier.height(10.dp))

        PoketaCard {
            Text("Hapus semua data", style = MaterialTheme.typography.titleSmall, color = PoketaPalette.danger)
            Spacer(Modifier.height(4.dp))
            Text(
                "Menghapus seluruh transaksi, anggaran, target tabungan, tagihan, wawasan, memori AI, dan preferensi. Kategori bawaan dibuat ulang, lalu kamu kembali ke layar awal. Model AI yang sudah diunduh tidak ikut terhapus dan dapat dihapus terpisah di menu Model AI lokal.",
                style = MaterialTheme.typography.bodySmall,
                color = PoketaPalette.inkSoft
            )
            Spacer(Modifier.height(10.dp))
            SecondaryButton(
                text = "Hapus semua data",
                onClick = { confirmWipe = true },
                modifier = Modifier.fillMaxWidth(),
                danger = true
            )
        }
    }

    if (balanceSheetOpen) {
        var amountText by remember { mutableStateOf((account?.openingBalance ?: 0L).toString()) }
        PoketaSheet(onDismiss = { balanceSheetOpen = false }) {
            Text("Ubah Saldo Awal", style = MaterialTheme.typography.titleLarge, color = PoketaPalette.ink)
            Spacer(Modifier.height(4.dp))
            Text(
                "Saldo awal adalah jumlah uang yang kamu miliki saat mulai mencatat di Poketa. Saldo aktual dihitung dari saldo awal ditambah pemasukan dan refund dikurangi pengeluaran.",
                style = MaterialTheme.typography.bodySmall,
                color = PoketaPalette.inkSoft
            )
            Spacer(Modifier.height(12.dp))
            AmountField(value = amountText, onValueChange = { amountText = it }, label = "Saldo awal", supportingText = "Isi 0 jika tidak ingin memakai saldo awal.")
            Spacer(Modifier.height(16.dp))
            PrimaryButton(
                text = "Simpan Saldo Awal",
                onClick = {
                    vm.saveOpeningBalance(amountText.toLongOrNull() ?: 0L) {
                        feedback.success()
                        balanceSheetOpen = false
                    }
                }
            )
            Spacer(Modifier.height(8.dp))
            SecondaryButton(text = "Batal", onClick = { balanceSheetOpen = false }, modifier = Modifier.fillMaxWidth())
        }
    }

    if (confirmWipe) {
        ConfirmDialog(
            title = "Hapus semua data Poketa?",
            text = "Seluruh data keuangan, memori AI, dan preferensi akan dihapus permanen dari perangkat ini. Model AI yang sudah diunduh tetap tersimpan. Tindakan ini tidak dapat dibatalkan. Ekspor cadangan terlebih dahulu bila kamu masih membutuhkannya.",
            confirmText = "Ya, hapus semuanya",
            danger = true,
            onConfirm = {
                confirmWipe = false
                vm.wipeAllData {
                    feedback.success()
                    onDataWiped()
                }
            },
            onDismiss = { confirmWipe = false }
        )
    }
}

@Composable
private fun SettingsNavRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(38.dp).clip(CircleShape).background(PoketaPalette.limeSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = PoketaPalette.ink, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = PoketaPalette.ink)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = PoketaPalette.inkSoft)
    }
}
