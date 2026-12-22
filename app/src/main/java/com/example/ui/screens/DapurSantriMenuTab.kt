package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DapurIngredientCategory
import com.example.data.model.DapurIngredientItem
import com.example.data.model.DapurMealTime
import com.example.data.model.DapurMenuSlot
import com.example.data.model.DapurSantriUiState
import com.example.data.model.formatQuantityDapur
import com.example.data.model.formatRupiahDapur
import com.example.data.repository.DapurSantriCalculator
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.StatusDeductedGreen
import com.example.ui.theme.StatusDeductedGreenContainer
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.StatusInfo

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DapurSantriMenuTab(
    state: DapurSantriUiState,
    onShuffleMenus: () -> Unit,
    onResetDefaultMenus: () -> Unit,
    onOpenWeeklySpices: () -> Unit,
    onUpdateMenuSlot: (slotId: String, newName: String, ingredients: List<DapurIngredientItem>, notes: String) -> Result<Unit>
) {
    var selectedSlot by remember { mutableStateOf<DapurMenuSlot?>(null) }
    var selectedDayFilter by remember { mutableStateOf<String?>(null) }

    val sortedSlots = remember(state.menuSlots) {
        state.menuSlots.sortedWith(compareBy<DapurMenuSlot> { it.dayOrder }.thenBy { it.mealTime.sortOrder })
    }
    val allDays = remember(sortedSlots) { sortedSlots.map { it.dayName }.distinct() }

    val groupedByDay = remember(sortedSlots, selectedDayFilter) {
        sortedSlots
            .filter { selectedDayFilter == null || it.dayName == selectedDayFilter }
            .groupBy { it.dayName }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("dapur_menu_tab"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Editorial Jadwal 16 Menu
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
                                text = "JADWAL MENU",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Jadwal 16 Menu Santri",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Surface(
                            color = if (state.duplicateMenuCount == 0) StatusDeductedGreenContainer else StatusErrorContainer,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (state.duplicateMenuCount == 0) Icons.Default.Verified else Icons.Default.WarningAmber,
                                    contentDescription = null,
                                    tint = if (state.duplicateMenuCount == 0) StatusDeductedGreen else StatusError,
                                    modifier = Modifier.size(14.dp)
                                )
                                val uniqueCount = (state.menuSlots.size - state.duplicateMenuCount).coerceAtLeast(0)
                                Text(
                                    text = if (state.duplicateMenuCount == 0) "$uniqueCount/${state.menuSlots.size} Menu Unik" else "${state.duplicateMenuCount} Duplikat",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (state.duplicateMenuCount == 0) StatusDeductedGreen else StatusError
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onShuffleMenus,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("dapur_shuffle_menus_button")
                        ) {
                            Icon(Icons.Default.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Acak Menu (Unik)", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onResetDefaultMenus,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("dapur_reset_menus_button")
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reset")
                        }
                    }

                    // Ringkasan Kombinasi Hewani + Nabati & Pengaman Anggaran
                    Surface(
                        color = StatusDeductedGreenContainer.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, StatusDeductedGreen.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Menu Hewani + Nabati + Sayur",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = StatusDeductedGreen
                            )
                            Text(
                                text = "${formatRupiahDapur(state.totalEstimasiBelanja)} • ${state.budgetStatus.label}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (state.sisaAnggaran >= 0L) StatusDeductedGreen else StatusError
                            )
                        }
                    }

                    // Banner Info Bumbu
                    Surface(
                        color = GoldAccent.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenWeeklySpices)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Spa,
                                contentDescription = null,
                                tint = GoldAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Stok Bumbu (${state.weeklySpices.size} item • ${formatRupiahDapur(state.totalBumbuCost)})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Atur",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = GoldAccent
                            )
                        }
                    }
                }
            }
        }

        // Day Filter Strip
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = selectedDayFilter == null,
                        onClick = { selectedDayFilter = null },
                        label = { Text("Semua (16)") }
                    )
                }
                items(allDays) { day ->
                    val count = sortedSlots.count { it.dayName == day }
                    FilterChip(
                        selected = selectedDayFilter == day,
                        onClick = { selectedDayFilter = if (selectedDayFilter == day) null else day },
                        label = { Text("$day ($count)") }
                    )
                }
            }
        }

        groupedByDay.forEach { (dayName, daySlots) ->
            item(key = "header_$dayName") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = dayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${daySlots.size} waktu makan",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            items(daySlots, key = { it.slotId }) { slot ->
                val mealCost = slot.ingredients.sumOf { it.estimatedCost(state.scaleFactor) }
                val mealAccent = when (slot.mealTime) {
                    DapurMealTime.PAGI -> StatusInfo
                    DapurMealTime.SIANG -> GoldAccent
                    DapurMealTime.MALAM -> MaterialTheme.colorScheme.primary
                }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { selectedSlot = slot }
                        .testTag("dapur_menu_card_${slot.slotId}"),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(5.dp)
                                .fillMaxHeight()
                                .background(mealAccent)
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = mealAccent.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = slot.mealTime.label.uppercase(),
                                        color = mealAccent,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = formatRupiahDapur(mealCost),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Edit Menu",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            Text(
                                text = slot.menuName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                slot.ingredients.forEach { ing ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "${ing.name} • ${formatQuantityDapur(ing.scaledQuantity(state.scaleFactor), ing.unit)} (${formatRupiahDapur(ing.estimatedCost(state.scaleFactor))})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                            if (slot.notes.isNotBlank()) {
                                Text(
                                    text = "Catatan: ${slot.notes}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    selectedSlot?.let { slot ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { selectedSlot = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            DapurMenuDetailEditSheet(
                slot = slot,
                allSlots = state.menuSlots,
                jumlahSantri = state.jumlahSantri,
                scaleFactor = state.scaleFactor,
                onOpenWeeklySpices = {
                    selectedSlot = null
                    onOpenWeeklySpices()
                },
                onSave = { newName, updatedIngredients, updatedNotes ->
                    val result = onUpdateMenuSlot(slot.slotId, newName, updatedIngredients, updatedNotes)
                    if (result.isSuccess) {
                        selectedSlot = null
                    }
                    result
                },
                onClose = { selectedSlot = null }
            )
        }
    }
}

@Composable
private fun DapurMenuDetailEditSheet(
    slot: DapurMenuSlot,
    allSlots: List<DapurMenuSlot>,
    jumlahSantri: Int,
    scaleFactor: Double,
    onOpenWeeklySpices: () -> Unit,
    onSave: (String, List<DapurIngredientItem>, String) -> Result<Unit>,
    onClose: () -> Unit
) {
    var isEditing by remember(slot.slotId) { mutableStateOf(false) }
    var editedMenuName by remember(slot.slotId) { mutableStateOf(slot.menuName) }
    var editedNotes by remember(slot.slotId) { mutableStateOf(slot.notes) }
    val editableIngredients = remember(slot.slotId) {
        mutableStateListOf<DapurIngredientItem>().apply { addAll(slot.ingredients) }
    }
    var submitError by remember { mutableStateOf<String?>(null) }

    val liveNameWarning = remember(editedMenuName, allSlots) {
        DapurSantriCalculator.validateMenuNameUnique(allSlots, slot.slotId, editedMenuName)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.RestaurantMenu,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = slot.slotLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$jumlahSantri santri",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            TextButton(onClick = { isEditing = !isEditing }) {
                Text(if (isEditing) "Mode Lihat" else "Edit Menu")
            }
        }

        if (!isEditing) {
            Text(
                text = slot.menuName,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            slot.ingredients.forEach { ing ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = ing.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = ing.category.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = formatQuantityDapur(ing.scaledQuantity(scaleFactor), ing.unit),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = formatRupiahDapur(ing.estimatedCost(scaleFactor)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (slot.notes.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Catatan / Alternatif Bahan: ${slot.notes}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Surface(
                color = GoldAccent.copy(alpha = 0.12f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenWeeklySpices)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Spa, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Stok Bumbu ($jumlahSantri santri)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Button(
                onClick = { isEditing = true },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
            ) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Ubah Nama Menu & Komposisi Bahan")
            }
        } else {
            OutlinedTextField(
                value = editedMenuName,
                onValueChange = {
                    editedMenuName = it
                    submitError = null
                },
                label = { Text("Nama Menu (Wajib Unik)") },
                isError = liveNameWarning != null,
                shape = RoundedCornerShape(14.dp),
                supportingText = {
                    val msg = liveNameWarning ?: "Nama menu unik dan belum digunakan di slot lain."
                    Text(
                        text = msg,
                        color = if (liveNameWarning != null) StatusError else StatusDeductedGreen
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dapur_edit_menu_name_input")
            )

            Text(
                text = "Bahan Sayuran, Lauk Hewani & Nabati",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )

            editableIngredients.forEachIndexed { idx, ing ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = ing.name,
                                onValueChange = { editableIngredients[idx] = ing.copy(name = it) },
                                label = { Text("Nama Bahan") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    if (editableIngredients.size > 1) {
                                        editableIngredients.removeAt(idx)
                                    }
                                },
                                enabled = editableIngredients.size > 1,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus Bahan")
                            }
                        }

                        var qtyText by remember(ing.id) { mutableStateOf(ing.baseQuantityFor50.toString()) }
                        var priceText by remember(ing.id) { mutableStateOf(ing.unitPrice.toString()) }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = qtyText,
                                onValueChange = { raw ->
                                    qtyText = raw
                                    raw.replace(',', '.').toDoubleOrNull()?.let { parsed ->
                                        editableIngredients[idx] = editableIngredients[idx].copy(baseQuantityFor50 = parsed)
                                    }
                                },
                                label = { Text("Takaran") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = ing.unit,
                                onValueChange = { editableIngredients[idx] = editableIngredients[idx].copy(unit = it) },
                                label = { Text("Satuan") },
                                singleLine = true,
                                modifier = Modifier.weight(0.9f)
                            )
                            OutlinedTextField(
                                value = priceText,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }
                                    priceText = digits
                                    digits.toLongOrNull()?.let { parsed ->
                                        editableIngredients[idx] = editableIngredients[idx].copy(unitPrice = parsed)
                                    }
                                },
                                label = { Text("Harga/Unit") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1.2f)
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    editableIngredients.add(
                        DapurIngredientItem(
                            id = "custom_${System.currentTimeMillis()}",
                            name = "Sayur Tambahan",
                            category = DapurIngredientCategory.SAYURAN,
                            baseQuantityFor50 = 1.0,
                            unit = "kg",
                            unitPrice = 10_000L
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Tambah Sayur / Hewani / Nabati")
            }

            OutlinedTextField(
                value = editedNotes,
                onValueChange = { editedNotes = it },
                label = { Text("Catatan / Alternatif Bahan (Opsional)") },
                placeholder = { Text("Contoh: Jika kol kosong, ganti sawi putih") },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            submitError?.let { err ->
                Text(
                    text = err,
                    color = StatusError,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onClose,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                ) {
                    Text("Batal")
                }
                Button(
                    onClick = {
                        val result = onSave(editedMenuName, editableIngredients.toList(), editedNotes)
                        if (result.isFailure) {
                            submitError = result.exceptionOrNull()?.message ?: "Gagal menyimpan perubahan menu."
                        }
                    },
                    enabled = liveNameWarning == null,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("dapur_save_menu_button")
                ) {
                    Text("Simpan Menu", fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
    }
}
