package com.poketa.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import com.poketa.app.core.model.CategoryEntity
import com.poketa.app.core.model.CategoryKind
import com.poketa.app.ui.PoketaViewModel
import com.poketa.app.ui.components.ConfirmDialog
import com.poketa.app.ui.components.EmptyState
import com.poketa.app.ui.components.Pill
import com.poketa.app.ui.components.PoketaCard
import com.poketa.app.ui.components.PoketaSheet
import com.poketa.app.ui.components.PoketaTextField
import com.poketa.app.ui.components.PoketaTopBar
import com.poketa.app.ui.components.PrimaryButton
import com.poketa.app.ui.components.SecondaryButton
import com.poketa.app.ui.components.SegmentedTabs
import com.poketa.app.ui.components.rememberFeedback
import com.poketa.app.ui.theme.PoketaPalette

@Composable
fun CategoriesScreen(vm: PoketaViewModel, onBack: () -> Unit) {
    val categories = vm.categories.collectAsState().value
    val feedback = rememberFeedback()
    var kindIndex by remember { mutableIntStateOf(0) }
    var sheetOpen by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<CategoryEntity?>(null) }
    val kind = if (kindIndex == 0) CategoryKind.EXPENSE else CategoryKind.INCOME
    val visible = remember(categories, kind) { categories.filter { it.kind == kind } }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            PoketaTopBar(title = "Kategori", onBack = onBack)
            Text(
                "Kategori membantu Poketa mengelompokkan transaksi, anggaran, dan anomali pengeluaran. Kategori bawaan tidak dapat dihapus.",
                style = MaterialTheme.typography.bodySmall,
                color = PoketaPalette.inkSoft,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
            SegmentedTabs(
                options = listOf("Pengeluaran", "Pemasukan"),
                selectedIndex = kindIndex,
                onSelect = { kindIndex = it },
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
            if (visible.isEmpty()) {
                EmptyState(
                    icon = Icons.Rounded.Add,
                    title = "Belum ada kategori",
                    subtitle = "Tambahkan kategori untuk jenis ini.",
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(visible, key = { it.id }) { category ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .background(PoketaPalette.card)
                                .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.size(36.dp).clip(CircleShape).background(PoketaPalette.limeSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(category.name.trim().firstOrNull()?.uppercase() ?: "?", style = MaterialTheme.typography.titleSmall, color = PoketaPalette.ink)
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                category.name,
                                style = MaterialTheme.typography.bodyLarge,
                                color = PoketaPalette.ink,
                                modifier = Modifier.weight(1f)
                            )
                            Pill(
                                text = if (category.isDefault) "Bawaan" else "Kustom",
                                container = if (category.isDefault) PoketaPalette.limeSoft else Color(0xFFE7EEDC),
                                content = if (category.isDefault) PoketaPalette.limeDeep else PoketaPalette.inkSoft
                            )
                            if (!category.isDefault) {
                                IconButton(onClick = { deleting = category }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus kategori", tint = PoketaPalette.inkSoft)
                                }
                            } else {
                                Spacer(Modifier.width(12.dp))
                            }
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = {
                feedback.tap()
                sheetOpen = true
            },
            containerColor = PoketaPalette.ink,
            contentColor = PoketaPalette.lime,
            shape = RoundedCornerShape(50),
            icon = { Icon(Icons.Rounded.Add, contentDescription = "Tambah kategori") },
            text = { Text("Kategori", fontWeight = FontWeight.SemiBold) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 16.dp)
        )
    }

    if (sheetOpen) {
        var name by remember { mutableStateOf("") }
        PoketaSheet(onDismiss = { sheetOpen = false }) {
            Text("Tambah Kategori ${if (kind == CategoryKind.EXPENSE) "Pengeluaran" else "Pemasukan"}", style = MaterialTheme.typography.titleLarge, color = PoketaPalette.ink)
            Spacer(Modifier.height(12.dp))
            PoketaTextField(value = name, onValueChange = { name = it }, label = "Nama kategori", maxLength = 40)
            Spacer(Modifier.height(16.dp))
            PrimaryButton(
                text = "Simpan Kategori",
                onClick = {
                    vm.addCategory(name, kind) {
                        feedback.success()
                        sheetOpen = false
                    }
                }
            )
            Spacer(Modifier.height(8.dp))
            SecondaryButton(text = "Batal", onClick = { sheetOpen = false }, modifier = Modifier.fillMaxWidth())
        }
    }

    deleting?.let { category ->
        ConfirmDialog(
            title = "Hapus kategori \"${category.name}\"?",
            text = "Transaksi lama pada kategori ini tetap tersimpan tetapi menjadi Tanpa Kategori. Anggaran untuk kategori ini ikut terhapus, dan tagihan yang memakainya akan memakai kategori default saat dibayar.",
            confirmText = "Hapus",
            danger = true,
            onConfirm = {
                deleting = null
                vm.deleteCategory(category)
            },
            onDismiss = { deleting = null }
        )
    }
}
