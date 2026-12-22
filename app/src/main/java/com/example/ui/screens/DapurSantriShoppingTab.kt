package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DapurIngredientCategory
import com.example.data.model.DapurSantriUiState
import com.example.data.model.DapurShoppingEntry
import com.example.data.model.formatQuantityDapur
import com.example.data.model.formatRupiahDapur
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.StatusDeductedGreen
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.StatusInfo
import com.example.util.DapurSantriPdfGenerator

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DapurSantriShoppingTab(
    state: DapurSantriUiState,
    isExportingPdf: Boolean = false,
    onToggleItem: (String) -> Unit,
    onUpdateActualPrice: (String, Long?) -> Unit,
    onOpenWeeklySpices: () -> Unit,
    onResetChecks: () -> Unit,
    onCopySummary: () -> Unit = {},
    onPrintPdf: () -> Unit = {},
    onShareWhatsAppPdf: () -> Unit = {},
    onOpenPdf: () -> Unit = {},
    onSyncToCashbookAndCloud: () -> Unit = {}
) {
    val clipboardManager = LocalClipboardManager.current
    var selectedCategory by remember { mutableStateOf<DapurIngredientCategory?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    val filteredByCategory = remember(state.shoppingList, selectedCategory, searchQuery) {
        val q = searchQuery.trim()
        val matched = state.shoppingList.filter { entry ->
            val matchCat = selectedCategory == null || entry.category == selectedCategory
            val matchQuery = q.isEmpty() || entry.name.contains(q, ignoreCase = true)
            matchCat && matchQuery
        }
        DapurIngredientCategory.entries.mapNotNull { cat ->
            val itemsInCat = matched.filter { it.category == cat }
            if (itemsInCat.isEmpty()) null else cat to itemsInCat
        }
    }

    val totalItems = state.shoppingList.size.coerceAtLeast(1)
    val progress = state.totalItemTercentang.toFloat() / totalItems.toFloat()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("dapur_shopping_tab"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Ringkasan Belanja Pasar
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "CHECKLIST BELANJA PASAR",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${state.totalItemTercentang}/${state.shoppingList.size} Item Terbeli",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${state.budgetCycle.shortLabel} • ${state.jumlahSantri} santri",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = onResetChecks,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("dapur_reset_checks_button")
                        ) {
                            Icon(Icons.Default.CleaningServices, contentDescription = "Reset Centang", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Reset Centang")
                        }
                    }

                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(9.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = StatusDeductedGreen,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "Total Estimasi",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatRupiahDapur(state.totalEstimasiBelanja),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Surface(
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "Realisasi Aktual",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatRupiahDapur(state.totalRealisasiAktual),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = StatusDeductedGreen
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalButton(
                                onClick = onPrintPdf,
                                enabled = !isExportingPdf && state.shoppingList.isNotEmpty(),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("dapur_print_pdf_button")
                            ) {
                                if (isExportingPdf) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Print,
                                        contentDescription = "Cetak PDF",
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Cetak PDF", fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }

                            Button(
                                onClick = onShareWhatsAppPdf,
                                enabled = !isExportingPdf && state.shoppingList.isNotEmpty(),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("dapur_share_wa_pdf_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = "Bagikan PDF ke WhatsApp",
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Bagikan WA", fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }

                            OutlinedIconButton(
                                onClick = onOpenPdf,
                                enabled = !isExportingPdf && state.shoppingList.isNotEmpty(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("dapur_open_pdf_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PictureAsPdf,
                                    contentDescription = "Buka Berkas PDF Daftar Belanja",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                val summary = DapurSantriPdfGenerator.buildWhatsAppSummaryText(state)
                                clipboardManager.setText(AnnotatedString(summary))
                                onCopySummary()
                            },
                            enabled = state.shoppingList.isNotEmpty(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("dapur_copy_summary_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Salin Ringkasan",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Salin Ringkasan", fontWeight = FontWeight.SemiBold)
                        }

                        FilledTonalButton(
                            onClick = onSyncToCashbookAndCloud,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("dapur_sync_cashbook_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountBalanceWallet,
                                contentDescription = "Catat ke Kas Operasional",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Catat ke Kas Operasional & Cloud", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Pencarian & Filter Kategori
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Cari sayur, lauk hewani/nabati, bumbu, atau gas...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("Semua (${state.shoppingList.size})") }
                    )
                    DapurIngredientCategory.entries.forEach { cat ->
                        val count = state.shoppingList.count { it.category == cat }
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                            label = {
                                val short = when (cat) {
                                    DapurIngredientCategory.SAYURAN -> "Sayuran"
                                    DapurIngredientCategory.BUMBU -> "Bumbu 1 Minggu"
                                    DapurIngredientCategory.GAS_LPG -> "Gas LPG"
                                }
                                Text("$short ($count)")
                            }
                        )
                    }
                }
            }
        }

        if (filteredByCategory.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Text(
                        text = "Tidak ada bahan belanja yang cocok dengan \"$searchQuery\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            filteredByCategory.forEach { (category, entries) ->
                item(key = "section_${category.name}") {
                    val subtotal = entries.sumOf { it.estimatedCost }
                    val (icon: ImageVector, accent: Color, title: String, badgeText: String?) = when (category) {
                        DapurIngredientCategory.SAYURAN -> Quadruple(
                            Icons.Default.Eco,
                            StatusDeductedGreen,
                            "Sayur, Hewani & Nabati",
                            null
                        )
                        DapurIngredientCategory.BUMBU -> Quadruple(
                            Icons.Default.Spa,
                            GoldAccent,
                            "Bumbu Dapur",
                            "Stok ${state.budgetCycle.shortLabel}"
                        )
                        DapurIngredientCategory.GAS_LPG -> Quadruple(
                            Icons.Default.LocalFireDepartment,
                            StatusInfo,
                            "Gas LPG",
                            state.budgetCycle.shortLabel
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                            badgeText?.let { b ->
                                Surface(
                                    color = accent.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(
                                        text = b,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = accent,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = formatRupiahDapur(subtotal),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            if (category == DapurIngredientCategory.BUMBU) {
                                TextButton(onClick = onOpenWeeklySpices) {
                                    Text("Atur", color = GoldAccent, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                items(entries, key = { it.key }) { entry ->
                    DapurShoppingItemCard(
                        entry = entry,
                        onToggle = { onToggleItem(entry.key) },
                        onActualPriceChange = { price -> onUpdateActualPrice(entry.key, price) }
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun DapurShoppingItemCard(
    entry: DapurShoppingEntry,
    onToggle: () -> Unit,
    onActualPriceChange: (Long?) -> Unit
) {
    var actualInput by remember(entry.key) {
        mutableStateOf(entry.actualCost?.toString().orEmpty())
    }
    var showPriceInput by remember(entry.key) {
        mutableStateOf(entry.actualCost != null)
    }

    LaunchedEffect(entry.actualCost) {
        val synced = entry.actualCost?.toString().orEmpty()
        if (actualInput != synced && actualInput.toLongOrNull() != entry.actualCost) {
            actualInput = synced
        }
        if (entry.actualCost != null) {
            showPriceInput = true
        }
    }

    val catAccent = when (entry.category) {
        DapurIngredientCategory.SAYURAN -> StatusDeductedGreen
        DapurIngredientCategory.BUMBU -> GoldAccent
        DapurIngredientCategory.GAS_LPG -> StatusInfo
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dapur_shopping_item_${entry.key}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (entry.isPurchased) {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (entry.isPurchased) StatusDeductedGreen.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Checkbox(
                    checked = entry.isPurchased,
                    onCheckedChange = { onToggle() },
                    modifier = Modifier.minimumInteractiveComponentSize()
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        textDecoration = if (entry.isPurchased) TextDecoration.LineThrough else TextDecoration.None,
                        color = if (entry.isPurchased) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = catAccent.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = formatQuantityDapur(entry.scaledQuantity, entry.unit),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = catAccent,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatRupiahDapur(entry.estimatedCost),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showPriceInput = !showPriceInput }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.EditNote,
                                contentDescription = "Catat Harga Aktual",
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = entry.actualCost?.let { formatRupiahDapur(it) } ?: "Catat Rp",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = showPriceInput) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedTextField(
                        value = actualInput,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }
                            actualInput = digits
                            if (digits.isEmpty()) {
                                onActualPriceChange(null)
                            } else {
                                digits.toLongOrNull()?.let { onActualPriceChange(it) }
                            }
                        },
                        label = { Text("Harga Aktual Belanja (Rp)") },
                        placeholder = { Text("Masukkan harga pasar sebenarnya") },
                        prefix = { Text("Rp ") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    entry.actualCost?.let { actual ->
                        val diff = entry.estimatedCost - actual
                        Text(
                            text = if (diff >= 0) {
                                "Lebih hemat ${formatRupiahDapur(diff)} dari estimasi"
                            } else {
                                "Lebih mahal ${formatRupiahDapur(-diff)} dari estimasi"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (diff >= 0) StatusDeductedGreen else StatusError
                        )
                    }
                }
            }
        }
    }
}
