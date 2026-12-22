package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.DapurBudgetCycle
import com.example.data.model.DapurIngredientCategory
import com.example.data.model.DapurIngredientItem
import com.example.data.model.formatQuantityDapur
import com.example.data.model.formatRupiahDapur
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.StatusError

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DapurWeeklySpiceModalSheet(
    weeklySpices: List<DapurIngredientItem>,
    jumlahSantri: Int,
    scaleFactor: Double,
    budgetCycle: DapurBudgetCycle = DapurBudgetCycle.MINGGUAN,
    onSaveSpices: (List<DapurIngredientItem>) -> Result<Unit>,
    onResetSpices: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var isEditing by remember { mutableStateOf(false) }
    val editableSpices = remember(weeklySpices) {
        mutableStateListOf<DapurIngredientItem>().apply { addAll(weeklySpices) }
    }
    var submitError by remember { mutableStateOf<String?>(null) }

    val periodScaleFactor = scaleFactor * budgetCycle.weekMultiplier
    val totalScaledCost = remember(weeklySpices, periodScaleFactor) {
        weeklySpices.sumOf { it.estimatedCost(scaleFactor) } * budgetCycle.weekMultiplier
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .testTag("dapur_weekly_spice_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = GoldAccent.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Spa,
                            contentDescription = null,
                            tint = GoldAccent,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Stok Bumbu (${budgetCycle.shortLabel})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${budgetCycle.mealSessionCount}x masak • $jumlahSantri santri",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                TextButton(onClick = { isEditing = !isEditing }) {
                    Text(if (isEditing) "Mode Lihat" else "Edit")
                }
            }

            Surface(
                color = GoldAccent.copy(alpha = 0.14f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Total Estimasi Bumbu (${budgetCycle.shortLabel})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = formatRupiahDapur(totalScaledCost),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = GoldAccent
                    )
                }
            }

            if (!isEditing) {
                weeklySpices.forEachIndexed { index, sp ->
                    if (index > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = sp.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Harga acuan ${formatRupiahDapur(sp.unitPrice)} / ${sp.unit}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = formatQuantityDapur(sp.scaledQuantity(periodScaleFactor), sp.unit),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = GoldAccent
                            )
                            Text(
                                text = formatRupiahDapur(sp.estimatedCost(scaleFactor) * budgetCycle.weekMultiplier),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onResetSpices()
                            onDismiss()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("dapur_reset_weekly_spices_button")
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reset")
                    }
                    Button(
                        onClick = { isEditing = true },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Edit Paket Bumbu 1 Minggu", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Text(
                    text = "Basis 50 santri / minggu (otomatis terskala).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                editableSpices.forEachIndexed { idx, sp ->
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
                                    value = sp.name,
                                    onValueChange = { editableSpices[idx] = sp.copy(name = it) },
                                    label = { Text("Nama Bumbu") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        if (editableSpices.size > 1) {
                                            editableSpices.removeAt(idx)
                                        }
                                    },
                                    enabled = editableSpices.size > 1,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus Bumbu")
                                }
                            }

                            var qtyText by remember(sp.id) { mutableStateOf(sp.baseQuantityFor50.toString()) }
                            var priceText by remember(sp.id) { mutableStateOf(sp.unitPrice.toString()) }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = qtyText,
                                    onValueChange = { raw ->
                                        qtyText = raw
                                        raw.replace(',', '.').toDoubleOrNull()?.let { parsed ->
                                            editableSpices[idx] = editableSpices[idx].copy(baseQuantityFor50 = parsed)
                                        }
                                    },
                                    label = { Text("Qty/Minggu") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = sp.unit,
                                    onValueChange = { editableSpices[idx] = editableSpices[idx].copy(unit = it) },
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
                                            editableSpices[idx] = editableSpices[idx].copy(unitPrice = parsed)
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
                        editableSpices.add(
                            DapurIngredientItem(
                                id = "wk_custom_${System.currentTimeMillis()}",
                                name = "Bumbu Tambahan",
                                category = DapurIngredientCategory.BUMBU,
                                baseQuantityFor50 = 1.0,
                                unit = "paket",
                                unitPrice = 15_000L
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Tambah Item Bumbu 1 Minggu")
                }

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
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                    ) {
                        Text("Batal")
                    }
                    Button(
                        onClick = {
                            val result = onSaveSpices(editableSpices.toList())
                            if (result.isSuccess) {
                                onDismiss()
                            } else {
                                submitError = result.exceptionOrNull()?.message ?: "Gagal menyimpan stok bumbu."
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("dapur_save_weekly_spices_button")
                    ) {
                        Text("Simpan Bumbu", fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}
