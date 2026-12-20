package com.poketa.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.poketa.app.ui.PoketaViewModel
import com.poketa.app.ui.components.AmountField
import com.poketa.app.ui.components.Pill
import com.poketa.app.ui.components.PoketaCard
import com.poketa.app.ui.components.PrimaryButton
import com.poketa.app.ui.components.SwitchRow
import com.poketa.app.ui.components.rememberFeedback
import com.poketa.app.ui.theme.LocalUiEffects
import com.poketa.app.ui.theme.PoketaPalette
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween

@Composable
fun OnboardingScreen(vm: PoketaViewModel, onFinished: () -> Unit) {
    var page by remember { mutableIntStateOf(0) }
    var amountText by remember { mutableStateOf("") }
    val settings = vm.settings.collectAsState().value
    val effects = LocalUiEffects.current
    val feedback = rememberFeedback()
    val contentAlpha = if (effects.reducedMotion) null else tween<Float>(220)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(PoketaPalette.mint, Color(0xFFF8FBEE), PoketaPalette.limeSoft)))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(48.dp).clip(CircleShape).background(PoketaPalette.ink),
                    contentAlignment = Alignment.Center
                ) {
                    Text("P", style = MaterialTheme.typography.headlineMedium, color = PoketaPalette.lime)
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Poketa", style = MaterialTheme.typography.headlineSmall, color = PoketaPalette.ink)
                    Text("Keuangan pribadi yang berpikir di perangkatmu", style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
                }
            }
            Spacer(Modifier.height(22.dp))

            Crossfade(targetState = page, animationSpec = if (contentAlpha != null) contentAlpha else tween(0), label = "onboarding-page") { current ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    when (current) {
                        0 -> OnboardingIntroPage()
                        1 -> OnboardingPrivacyPage(vm)
                        else -> OnboardingStartPage(vm, amountText) { amountText = it }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(3) { index ->
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .height(8.dp)
                            .width(if (index == page) 26.dp else 8.dp)
                            .clip(CircleShape)
                            .background(if (index == page) PoketaPalette.ink else Color(0xFFC9D3B8))
                    )
                }
            }
            Spacer(Modifier.height(18.dp))

            when (page) {
                0, 1 -> {
                    PrimaryButton(
                        text = if (page == 0) "Lanjut" else "Lanjut ke mulai",
                        onClick = {
                            feedback.tap()
                            page++
                        }
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        TextButton(onClick = {
                            feedback.tap()
                            page = 2
                        }) {
                            Text("Lewati", color = PoketaPalette.inkSoft)
                        }
                    }
                }
                else -> {
                    PrimaryButton(
                        text = "Mulai Pakai Poketa",
                        onClick = {
                            feedback.success()
                            val amount = amountText.toLongOrNull() ?: 0L
                            vm.completeOnboarding(amount) { onFinished() }
                        }
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Kamu bisa mengubah saldo awal kapan saja di Pengaturan. Semua data disimpan terenkripsi di perangkat ini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PoketaPalette.inkSoft,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun OnboardingIntroPage() {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            "Catat uangmu, pahami polanya, ambil keputusan dengan tenang.",
            style = MaterialTheme.typography.headlineMedium,
            color = PoketaPalette.ink
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Poketa adalah asisten keuangan pribadi yang berjalan sepenuhnya di perangkatmu.",
            style = MaterialTheme.typography.bodyLarge,
            color = PoketaPalette.inkSoft
        )
        Spacer(Modifier.height(18.dp))
        PoketaCard(containerColor = PoketaPalette.ink) {
            Text("Saldo hari ini", style = MaterialTheme.typography.labelMedium, color = PoketaPalette.lime)
            Spacer(Modifier.height(4.dp))
            Text("Rp 0", style = MaterialTheme.typography.headlineLarge, color = Color.White)
            Spacer(Modifier.height(8.dp))
            Text(
                "Saldo aktualmu dihitung di sini setelah kamu mulai mencatat transaksi.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFC7CDBF)
            )
        }
        Spacer(Modifier.height(14.dp))
        FeatureRow(Icons.Rounded.AccountBalanceWallet, "Catat dengan cepat", "Pemasukan, pengeluaran, dan pengembalian dana dengan kategori yang rapi.")
        FeatureRow(Icons.Rounded.AutoAwesome, "Wawasan proaktif", "Peringatan anggaran, tagihan jatuh tempo, anomali pengeluaran - lengkap dengan bukti.")
        FeatureRow(Icons.Rounded.Psychology, "Memori yang terkendali", "Asisten mengingat preferensimu hanya dengan persetujuanmu.")
    }
}

@Composable
private fun OnboardingPrivacyPage(vm: PoketaViewModel) {
    val settings = vm.settings.collectAsState().value
    Column(modifier = Modifier.fillMaxWidth()) {
        Text("Kendalikan data dan pengalamanmu", style = MaterialTheme.typography.headlineMedium, color = PoketaPalette.ink)
        Spacer(Modifier.height(8.dp))
        Text("Tidak ada akun, tidak ada cloud. Semua yang kamu catat tetap di perangkat ini.", style = MaterialTheme.typography.bodyLarge, color = PoketaPalette.inkSoft)
        Spacer(Modifier.height(16.dp))
        FeatureRow(Icons.Rounded.Lock, "Basis data terenkripsi", "SQLCipher dengan kunci yang dilindungi Android Keystore. Cadangan diekspor terenkripsi.")
        FeatureRow(Icons.Rounded.VisibilityOff, "AI opsional & lokal", "Model AI diunduh manual jika kamu mau. Tanpa model pun asisten tetap jalan dengan mesin lokal terverifikasi.")
        FeatureRow(Icons.Rounded.Notifications, "Notifikasi yang sopan", "Ada jam tenang, batas harian, dan jeda per jenis. Peringatan penting tetap diutamakan.")
        Spacer(Modifier.height(8.dp))
        PoketaCard {
            SwitchRow(
                title = "Suara & getaran",
                checked = settings.soundEnabled,
                onCheckedChange = { value -> vm.editPrefs { setSoundEnabled(value) } },
                subtitle = "Efek suara orisinal dan umpan balik getar saat berinteraksi"
            )
            SwitchRow(
                title = "Getaran",
                checked = settings.hapticsEnabled,
                onCheckedChange = { value -> vm.editPrefs { setHapticsEnabled(value) } },
                subtitle = "Umpan balik haptic halus"
            )
            SwitchRow(
                title = "Kurangi animasi",
                checked = settings.reducedMotion,
                onCheckedChange = { value -> vm.editPrefs { setReducedMotion(value) } },
                subtitle = "Batasi transisi untuk kenyamanan"
            )
        }
    }
}

@Composable
private fun OnboardingStartPage(vm: PoketaViewModel, amountText: String, onAmountChange: (String) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text("Mulai dari kondisi sekarang", style = MaterialTheme.typography.headlineMedium, color = PoketaPalette.ink)
        Spacer(Modifier.height(8.dp))
        Text(
            "Masukkan saldo awal dompet atau rekening utama. Jika belum yakin, biarkan 0 - bisa diubah nanti.",
            style = MaterialTheme.typography.bodyLarge,
            color = PoketaPalette.inkSoft
        )
        Spacer(Modifier.height(18.dp))
        PoketaCard {
            AmountField(value = amountText, onValueChange = onAmountChange, label = "Saldo awal (opsional)")
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill("Lokal", PoketaPalette.limeSoft, content = PoketaPalette.ink)
                Spacer(Modifier.width(6.dp))
                Pill("Terenkripsi", PoketaPalette.safeSoft, content = PoketaPalette.safe)
                Spacer(Modifier.width(6.dp))
                Pill("Tanpa akun", PoketaPalette.infoSoft, content = PoketaPalette.info)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "Tips: setelah masuk, catat transaksi pertamamu lalu buat anggaran untuk kategori yang paling sering kamu pakai.",
            style = MaterialTheme.typography.bodySmall,
            color = PoketaPalette.inkSoft
        )
    }
}

@Composable
private fun FeatureRow(icon: ImageVector, title: String, body: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier.size(40.dp).clip(CircleShape).background(PoketaPalette.card),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = PoketaPalette.limeDeep, modifier = Modifier.size(21.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink, fontWeight = FontWeight.SemiBold)
            Text(body, style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
        }
    }
}
