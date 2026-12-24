package com.poketa.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.poketa.app.ui.PoketaViewModel
import com.poketa.app.ui.components.ConfirmDialog
import com.poketa.app.ui.components.PoketaCard
import com.poketa.app.ui.components.PoketaSheet
import com.poketa.app.ui.components.PoketaTopBar
import com.poketa.app.ui.components.PrimaryButton
import com.poketa.app.ui.components.SecondaryButton
import com.poketa.app.ui.components.poketaFieldColors
import com.poketa.app.ui.components.rememberFeedback
import com.poketa.app.ui.theme.PoketaPalette
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun BackupScreen(vm: PoketaViewModel, onBack: () -> Unit) {
    val feedback = rememberFeedback()
    val stamp = remember { LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) }
    var passphraseSheetOpen by remember { mutableStateOf(false) }
    var confirmPlain by remember { mutableStateOf(false) }
    var pendingPassphrase by remember { mutableStateOf("") }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }

    val exportEncryptedLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            val pass = pendingPassphrase
            pendingPassphrase = ""
            vm.exportEncrypted(pass, uri) { ok ->
                if (ok) feedback.success() else feedback.error()
            }
        } else {
            pendingPassphrase = ""
        }
    }
    val exportPlainLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            vm.exportPlain(uri) { ok ->
                if (ok) feedback.success() else feedback.error()
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) pendingImportUri = uri
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PoketaTopBar(title = "Cadangan & Pemulihan", onBack = onBack)
        Column(modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text(
                "Cadangan memuat seluruh data lokalmu: saldo awal, kategori, transaksi, anggaran, target tabungan dan kontribusinya, tagihan dan jadwalnya, wawasan, serta memori AI. Berkas disimpan lewat pemilih berkas Android, jadi kamu yang menentukan lokasinya.",
                style = MaterialTheme.typography.bodySmall,
                color = PoketaPalette.inkSoft
            )
            Spacer(Modifier.height(12.dp))
            PoketaCard {
                Text("Ekspor terenkripsi (disarankan)", style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Berkas dikunci AES-256-GCM dengan kunci dari frasa sandimu (PBKDF2-HMAC-SHA256, 120.000 iterasi). Tanpa frasa sandi, isi cadangan tidak bisa dibaca. Simpan frasa sandi di tempat aman — Poketa tidak bisa memulihkannya.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PoketaPalette.inkSoft
                )
                Spacer(Modifier.height(10.dp))
                PrimaryButton(text = "Ekspor terenkripsi", onClick = { passphraseSheetOpen = true })
            }
            Spacer(Modifier.height(10.dp))
            PoketaCard {
                Text("Ekspor JSON polos", style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Berkas JSON tanpa enkripsi. Praktis untuk dibaca atau dipindahkan, tetapi siapa pun yang membuka berkas dapat melihat seluruh data keuanganmu. Jangan simpan di lokasi yang tidak aman.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PoketaPalette.inkSoft
                )
                Spacer(Modifier.height(10.dp))
                SecondaryButton(
                    text = "Ekspor JSON polos",
                    onClick = { confirmPlain = true },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(10.dp))
            PoketaCard {
                Text("Pulihkan dari cadangan", style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Pilih berkas .pokb (terenkripsi) atau .json (polos). Pemulihan tervalidasi lalu mengganti seluruh data keuangan dan memori AI yang ada saat ini. Tindakan ini tidak dapat dibatalkan — ekspor cadangan terlebih dahulu bila perlu.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PoketaPalette.inkSoft
                )
                Spacer(Modifier.height(10.dp))
                SecondaryButton(
                    text = "Pilih berkas cadangan",
                    onClick = { importLauncher.launch(arrayOf("*/*")) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "Format terenkripsi memakai header POKB versi 1 (salt 16 byte, IV 12 byte, ciphertext AES-GCM). Restore menolak berkas rusak, versi tak dikenal, atau data yang tidak konsisten tanpa mengubah data saat ini.",
                style = MaterialTheme.typography.labelSmall,
                color = PoketaPalette.inkSoft
            )
        }
    }

    if (passphraseSheetOpen) {
        val passphraseState = remember { TextFieldState() }
        val confirmState = remember { TextFieldState() }
        var error by remember { mutableStateOf<String?>(null) }
        PoketaSheet(onDismiss = { passphraseSheetOpen = false }) {
            val passphrase = passphraseState.text.toString()
            val confirm = confirmState.text.toString()
            LaunchedEffect(passphrase, confirm) { error = null }
            Text("Ekspor Terenkripsi", style = MaterialTheme.typography.titleLarge, color = PoketaPalette.ink)
            Spacer(Modifier.height(4.dp))
            Text(
                "Buat frasa sandi minimal 8 karakter. Kamu akan memerlukannya saat memulihkan cadangan.",
                style = MaterialTheme.typography.bodySmall,
                color = PoketaPalette.inkSoft
            )
            Spacer(Modifier.height(12.dp))
            OutlinedSecureTextField(
                state = passphraseState,
                label = { Text("Frasa sandi") },
                inputTransformation = InputTransformation.maxLengthTrim(128),
                shape = MaterialTheme.shapes.small,
                colors = poketaFieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            OutlinedSecureTextField(
                state = confirmState,
                label = { Text("Ulangi frasa sandi") },
                inputTransformation = InputTransformation.maxLengthTrim(128),
                shape = MaterialTheme.shapes.small,
                colors = poketaFieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            if (error != null) {
                Spacer(Modifier.height(6.dp))
                Text(error!!, style = MaterialTheme.typography.bodySmall, color = PoketaPalette.danger)
            }
            Spacer(Modifier.height(16.dp))
            PrimaryButton(
                text = "Lanjutkan ke pemilih berkas",
                onClick = {
                    when {
                        passphrase.length < 8 -> error = "Frasa sandi minimal 8 karakter"
                        passphrase != confirm -> error = "Ulangan frasa sandi tidak sama"
                        else -> {
                            pendingPassphrase = passphrase
                            passphraseSheetOpen = false
                            exportEncryptedLauncher.launch("poketa-backup-$stamp.pokb")
                        }
                    }
                }
            )
            Spacer(Modifier.height(8.dp))
            SecondaryButton(text = "Batal", onClick = { passphraseSheetOpen = false }, modifier = Modifier.fillMaxWidth())
        }
    }

    if (confirmPlain) {
        ConfirmDialog(
            title = "Ekspor tanpa enkripsi?",
            text = "Berkas JSON polos bisa dibaca siapa pun yang memegangnya. Gunakan hanya jika kamu benar-benar membutuhkannya atau menyimpannya di tempat aman.",
            confirmText = "Ya, ekspor polos",
            danger = true,
            onConfirm = {
                confirmPlain = false
                exportPlainLauncher.launch("poketa-backup-$stamp.json")
            },
            onDismiss = { confirmPlain = false }
        )
    }

    pendingImportUri?.let { uri ->
        val passphraseState = remember(uri) { TextFieldState() }
        val passphrase = passphraseState.text.toString()
        var working by remember { mutableStateOf(false) }
        var error by remember(uri) { mutableStateOf<String?>(null) }
        LaunchedEffect(passphrase) { error = null }
        PoketaSheet(onDismiss = { if (!working) pendingImportUri = null }) {
            Text("Pulihkan Cadangan", style = MaterialTheme.typography.titleLarge, color = PoketaPalette.ink)
            Spacer(Modifier.height(4.dp))
            Text(
                "Jika berkas terenkripsi (.pokb), masukkan frasa sandinya. Untuk berkas JSON polos, biarkan kosong.",
                style = MaterialTheme.typography.bodySmall,
                color = PoketaPalette.inkSoft
            )
            Spacer(Modifier.height(12.dp))
            OutlinedSecureTextField(
                state = passphraseState,
                label = { Text("Frasa sandi (opsional)") },
                enabled = !working,
                inputTransformation = InputTransformation.maxLengthTrim(128),
                shape = MaterialTheme.shapes.small,
                colors = poketaFieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "Seluruh data saat ini akan diganti dengan isi cadangan. Ekspor data saat ini terlebih dahulu bila kamu masih membutuhkannya.",
                style = MaterialTheme.typography.bodySmall,
                color = PoketaPalette.warning
            )
            if (error != null) {
                Spacer(Modifier.height(8.dp))
                Text(error!!, style = MaterialTheme.typography.bodySmall, color = PoketaPalette.danger)
            }
            Spacer(Modifier.height(16.dp))
            PrimaryButton(
                text = if (working) "Memulihkan…" else "Pulihkan Sekarang",
                enabled = !working,
                onClick = {
                    working = true
                    error = null
                    vm.importBackup(
                        uri = uri,
                        passphrase = passphrase.trim(),
                        onError = { message -> error = message }
                    ) { ok ->
                        working = false
                        if (ok) {
                            pendingImportUri = null
                            feedback.success()
                        } else {
                            feedback.error()
                        }
                    }
                }
            )
            Spacer(Modifier.height(8.dp))
            SecondaryButton(
                text = "Batal",
                onClick = { if (!working) pendingImportUri = null },
                enabled = !working,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
