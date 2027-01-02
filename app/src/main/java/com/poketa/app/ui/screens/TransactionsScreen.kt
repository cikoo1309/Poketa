package com.poketa.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.poketa.app.core.model.CategoryEntity
import com.poketa.app.core.model.CategoryKind
import com.poketa.app.core.model.TransactionEntity
import com.poketa.app.core.model.TransactionType
import com.poketa.app.core.util.Money
import com.poketa.app.ui.PoketaViewModel
import com.poketa.app.ui.components.AmountField
import com.poketa.app.ui.components.ConfirmDialog
import com.poketa.app.ui.components.EmptyState
import com.poketa.app.ui.components.LocalAppSnackbarHostState
import com.poketa.app.ui.components.PoketaDatePickerDialog
import com.poketa.app.ui.components.PoketaDropdown
import com.poketa.app.ui.components.PoketaSnackbarHost
import com.poketa.app.ui.components.PoketaTextField
import com.poketa.app.ui.components.PrimaryButton
import com.poketa.app.ui.components.SecondaryButton
import com.poketa.app.ui.components.SegmentedTabs
import com.poketa.app.ui.components.formatDateButton
import com.poketa.app.ui.components.poketaFieldColors
import com.poketa.app.ui.components.rememberFeedback
import com.poketa.app.ui.theme.PoketaPalette
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(vm: PoketaViewModel) {
    val transactions = vm.transactions.collectAsState().value
    val categories = vm.categories.collectAsState().value
    val feedback = rememberFeedback()
    var search by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var sheetOpen by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<Long?>(null) }
    val categoryNames = remember(categories) { categories.associate { it.id to it.name } }

    val filtered = remember(transactions, search, filter, categoryNames) {
        transactions.filter { tx ->
            val typeOk = when (filter) {
                1 -> tx.type == TransactionType.EXPENSE
                2 -> tx.type == TransactionType.INCOME
                3 -> tx.type == TransactionType.REFUND
                else -> true
            }
            val query = search.trim()
            val queryOk = query.isEmpty() ||
                (categoryNames[tx.categoryId] ?: "").contains(query, ignoreCase = true) ||
                (tx.description ?: "").contains(query, ignoreCase = true)
            typeOk && queryOk
        }
    }
    val grouped = remember(filtered) { filtered.groupBy { it.date } }
    val listState = rememberLazyListState()

    Box(modifier = Modifier.fillMaxSize().focusable()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Transaksi", style = MaterialTheme.typography.headlineSmall, color = PoketaPalette.ink)
                    Text("${transactions.size} transaksi tercatat", style = MaterialTheme.typography.bodySmall, color = PoketaPalette.inkSoft)
                }
            }
            OutlinedTextField(
                value = search,
                onValueChange = { search = it.take(60) },
                placeholder = { Text("Cari kategori atau catatan") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                colors = poketaFieldColors,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)
            )
            SegmentedTabs(
                options = listOf("Semua", "Keluar", "Masuk", "Refund"),
                selectedIndex = filter,
                onSelect = { filter = it },
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )
            if (filtered.isEmpty()) {
                EmptyState(
                    icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                    title = if (transactions.isEmpty()) "Belum ada transaksi" else "Tidak ada yang cocok",
                    subtitle = if (transactions.isEmpty()) {
                        "Ketuk tombol Catat untuk menyimpan pemasukan, pengeluaran, atau pengembalian dana pertamamu."
                    } else {
                        "Coba ubah kata kunci pencarian atau filter jenis transaksi."
                    },
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    grouped.forEach { (date, items) ->
                        item(key = "header-$date") {
                            Text(
                                text = dateHeader(date),
                                style = MaterialTheme.typography.labelMedium,
                                color = PoketaPalette.limeDeep,
                                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                            )
                        }
                        items(
                            items,
                            key = { it.id },
                            contentType = { it.type.ordinal }
                        ) { tx ->
                            Box(
                                modifier = Modifier
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable {
                                        feedback.tap()
                                        editingId = tx.id
                                        sheetOpen = true
                                    }
                            ) {
                                TransactionRow(tx, categoryNames[tx.categoryId] ?: "Tanpa Kategori")
                            }
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = {
                feedback.tap()
                editingId = null
                sheetOpen = true
            },
            containerColor = PoketaPalette.ink,
            contentColor = PoketaPalette.lime,
            shape = RoundedCornerShape(50),
            icon = { Icon(Icons.Rounded.Add, contentDescription = "Tambah transaksi") },
            text = { Text("Catat", fontWeight = FontWeight.SemiBold) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 20.dp)
        )
    }

    if (sheetOpen) {
        val editing = transactions.firstOrNull { it.id == editingId }
        TransactionSheet(
            vm = vm,
            editing = editing,
            categories = categories,
            onDismiss = {
                sheetOpen = false
                editingId = null
            }
        )
    }
}

private fun dateHeader(date: LocalDate): String {
    val today = LocalDate.now()
    val prefix = when (ChronoUnit.DAYS.between(date, today)) {
        0L -> "Hari ini · "
        1L -> "Kemarin · "
        else -> ""
    }
    return prefix + com.poketa.app.core.util.DateFormats.formatDate(date)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TransactionSheet(
    vm: PoketaViewModel,
    editing: TransactionEntity?,
    categories: List<CategoryEntity>,
    onDismiss: () -> Unit
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    val feedback = rememberFeedback()
    var typeIndex by remember(editing?.id) {
        mutableIntStateOf(
            when (editing?.type) {
                TransactionType.INCOME -> 1
                TransactionType.REFUND -> 2
                else -> 0
            }
        )
    }
    var amountText by remember(editing?.id) { mutableStateOf(editing?.amount?.toString() ?: "") }
    var categoryId by remember(editing?.id) { mutableStateOf(editing?.categoryId) }
    var date by remember(editing?.id) { mutableStateOf(editing?.date ?: LocalDate.now()) }
    var description by remember(editing?.id) { mutableStateOf(editing?.description ?: "") }
    var showDatePicker by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val linkedToBill = editing?.billOccurrenceId != null

    val type = when (typeIndex) {
        1 -> TransactionType.INCOME
        2 -> TransactionType.REFUND
        else -> TransactionType.EXPENSE
    }
    val expectedKind = if (type == TransactionType.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE
    val options = remember(categories, expectedKind) { categories.filter { it.kind == expectedKind } }
    val selectedCategory = options.firstOrNull { it.id == categoryId }

    val appSnackbarHostState = LocalAppSnackbarHostState.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PoketaPalette.card,
        dragHandle = { BottomSheetDefaults.DragHandle(color = PoketaPalette.outlineSoft) }
    ) {
        Box(modifier = Modifier.fillMaxWidth().focusable()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = if (appSnackbarHostState?.currentSnackbarData != null) 96.dp else 24.dp)
                    .navigationBarsPadding()
                    .imePadding()
            ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (editing == null) "Catat Transaksi" else "Ubah Transaksi",
                    style = MaterialTheme.typography.titleLarge,
                    color = PoketaPalette.ink,
                    modifier = Modifier.weight(1f)
                )
                if (editing != null && !linkedToBill) {
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus transaksi", tint = PoketaPalette.danger)
                    }
                }
            }
            if (linkedToBill) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Transaksi ini tercatat sebagai pembayaran tagihan, jadi tidak dapat diedit atau dihapus dari sini.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PoketaPalette.warning
                )
            }
            Spacer(Modifier.height(10.dp))
            SegmentedTabs(
                options = listOf("Pengeluaran", "Pemasukan", "Refund"),
                selectedIndex = typeIndex,
                onSelect = { index ->
                    if (index != typeIndex) {
                        typeIndex = index
                        categoryId = null
                    }
                }
            )
            if (type == TransactionType.REFUND) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Refund mengurangi pengeluaran pada kategori terkait dan menambah saldo, tetapi tidak dihitung sebagai pemasukan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PoketaPalette.inkSoft
                )
            }
            Spacer(Modifier.height(12.dp))
            AmountField(value = amountText, onValueChange = { amountText = it }, label = "Nominal")
            Spacer(Modifier.height(12.dp))
            PoketaDropdown(
                label = "Kategori",
                options = options,
                selected = selectedCategory,
                optionLabel = { it.name },
                onSelect = { categoryId = it.id },
                placeholder = if (options.isEmpty()) "Belum ada kategori" else "Pilih kategori"
            )
            Spacer(Modifier.height(12.dp))
            Text("Tanggal", style = MaterialTheme.typography.labelMedium, color = PoketaPalette.inkSoft)
            Spacer(Modifier.height(4.dp))
            OutlinedButton(
                onClick = { showDatePicker = true },
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                contentPadding = PaddingValues(horizontal = 14.dp)
            ) {
                Text(formatDateButton(date), color = PoketaPalette.ink, modifier = Modifier.weight(1f))
                Text("Ubah", color = PoketaPalette.limeDeep, style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.height(12.dp))
            PoketaTextField(
                value = description,
                onValueChange = { description = it },
                label = "Catatan (opsional)",
                maxLength = 160
            )
            Spacer(Modifier.height(16.dp))
            PrimaryButton(
                text = if (editing == null) "Simpan Transaksi" else "Simpan Perubahan",
                enabled = !linkedToBill,
                onClick = {
                    val amount = amountText.toLongOrNull() ?: 0L
                    vm.saveTransaction(
                        editId = editing?.id,
                        type = type,
                        amount = amount,
                        categoryId = categoryId,
                        date = date,
                        description = description
                    ) {
                        feedback.success()
                        onDismiss()
                    }
                }
            )
            Spacer(Modifier.height(8.dp))
                SecondaryButton(text = "Batal", onClick = onDismiss, modifier = Modifier.fillMaxWidth())
            }
            if (appSnackbarHostState != null) {
                PoketaSnackbarHost(
                    hostState = appSnackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .imePadding()
                )
            }
        }
    }

    AnimatedVisibility(
        visible = showDatePicker,
        enter = expandVertically(
            expandFrom = Alignment.Top,
            animationSpec = tween(250, easing = { t -> t * t })
        ),
        exit = shrinkVertically(
            shrinkTowards = Alignment.Top,
            animationSpec = tween(200, easing = { t -> t * t })
        )
    ) {
        PoketaDatePickerDialog(
            initial = date,
            title = "Tanggal transaksi",
            onPick = {
                date = it
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false }
        )
    }

    AnimatedVisibility(
        visible = confirmDelete && editing != null,
        enter = fadeIn(animationSpec = tween(200)) + expandVertically(animationSpec = tween(250)),
        exit = fadeOut(animationSpec = tween(150)) + shrinkVertically(animationSpec = tween(200))
    ) {
        ConfirmDialog(
            title = "Hapus transaksi?",
            text = "Transaksi ${Money.format(editing?.amount ?: 0L)} akan dihapus permanen dari catatanmu.",
            confirmText = "Hapus",
            danger = true,
            onConfirm = {
                confirmDelete = false
                vm.deleteTransaction(editing?.id ?: 0L) {
                    feedback.success()
                    onDismiss()
                }
            },
            onDismiss = { confirmDelete = false }
        )
    }
}
