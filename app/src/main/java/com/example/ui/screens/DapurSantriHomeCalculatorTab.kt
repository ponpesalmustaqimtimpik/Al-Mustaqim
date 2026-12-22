package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DapurBudgetStatus
import com.example.data.model.DapurCategoryBreakdown
import com.example.data.model.DapurIngredientCategory
import com.example.data.model.DapurPeriodComparisonRow
import com.example.data.model.DapurSantriUiState
import com.example.data.model.formatRupiahDapur
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.StatusDeductedGreen
import com.example.ui.theme.StatusDeductedGreenContainer
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningContainer
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Composable
fun DapurSantriHomeCalculatorTab(
    state: DapurSantriUiState,
    onAnggaranChange: (Long) -> Unit,
    onSantriChange: (Int) -> Unit,
    onScaledGasChange: (Long) -> Unit,
    onWeeklyActualChange: (Int, Long?) -> Unit,
    onOpenWeeklySpices: () -> Unit,
    onResetDefault: () -> Unit
) {
    var anggaranInput by remember(state.anggaran) { mutableStateOf(state.anggaran.toString()) }
    var santriInput by remember(state.jumlahSantri) { mutableStateOf(state.jumlahSantri.toString()) }
    var gasInput by remember(state.scaledBiayaGas) { mutableStateOf(state.scaledBiayaGas.toString()) }
    var editingWeekRow by remember { mutableStateOf<DapurPeriodComparisonRow?>(null) }

    LaunchedEffect(state.anggaran) {
        if (anggaranInput.toLongOrNull() != state.anggaran) anggaranInput = state.anggaran.toString()
    }
    LaunchedEffect(state.jumlahSantri) {
        if (santriInput.toIntOrNull() != state.jumlahSantri) santriInput = state.jumlahSantri.toString()
    }
    LaunchedEffect(state.scaledBiayaGas) {
        if (gasInput.toLongOrNull() != state.scaledBiayaGas) gasInput = state.scaledBiayaGas.toString()
    }

    val statusStyle = remember(state.budgetStatus) {
        when (state.budgetStatus) {
            DapurBudgetStatus.AMAN -> StatusDeductedGreen to StatusDeductedGreenContainer
            DapurBudgetStatus.HAMPIR_HABIS -> StatusWarning to StatusWarningContainer
            DapurBudgetStatus.OVERBUDGET -> StatusError to StatusErrorContainer
        }
    }

    val animatedProgress by animateFloatAsState(
        targetValue = (state.terpakaiPersen / 100.0).toFloat().coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 280f),
        label = "dapur_budget_ring"
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("dapur_home_tab"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Editorial Hero Budget Card dengan Gauge Ring
        item {
            val heroBrush = Brush.linearGradient(
                colors = listOf(
                    MaterialTheme.colorScheme.surface,
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f),
                    statusStyle.second.copy(alpha = 0.55f)
                )
            )
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dapur_budget_summary_card"),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, statusStyle.first.copy(alpha = 0.45f)),
                tonalElevation = 4.dp
            ) {
                Column(
                    modifier = Modifier
                        .background(heroBrush)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "DAPUR SANTRI",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.1.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Ringkasan Belanja",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Surface(
                            color = statusStyle.second,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, statusStyle.first.copy(alpha = 0.7f)),
                            modifier = Modifier.testTag("dapur_budget_status_badge")
                        ) {
                            Text(
                                text = state.budgetStatus.label,
                                color = statusStyle.first,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    // Baris Utama: Sisa Anggaran & Circular Gauge Ring
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (state.sisaAnggaran >= 0L) "Sisa Anggaran" else "Selisih Overbudget",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = formatRupiahDapur(state.sisaAnggaran),
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = statusStyle.first
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(86.dp)
                        ) {
                            val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val strokeWidth = 9.dp.toPx()
                                drawArc(
                                    color = trackColor,
                                    startAngle = -90f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                                )
                                drawArc(
                                    color = statusStyle.first,
                                    startAngle = -90f,
                                    sweepAngle = 360f * animatedProgress,
                                    useCenter = false,
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "${state.terpakaiPersen.roundToInt()}%",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "terpakai",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Bento KPI Strip (2 baris agar responsif di layar HP)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DapurHeroMiniTile(
                                modifier = Modifier.weight(1f),
                                label = "Anggaran Aktif",
                                value = formatRupiahDapur(state.anggaran),
                                accent = MaterialTheme.colorScheme.onSurface
                            )
                            DapurHeroMiniTile(
                                modifier = Modifier.weight(1f),
                                label = "Total Estimasi",
                                value = formatRupiahDapur(state.totalEstimasiBelanja),
                                accent = GoldAccent
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DapurHeroMiniTile(
                                modifier = Modifier.weight(1f),
                                label = "Santri Aktif",
                                value = "${state.jumlahSantri} anak",
                                accent = StatusInfo
                            )
                            DapurHeroMiniTile(
                                modifier = Modifier.weight(1f),
                                label = "Biaya / Porsi (${state.totalPorsi})",
                                value = formatRupiahDapur(state.estimasiBiayaPerPorsi),
                                accent = StatusDeductedGreen
                            )
                        }
                    }
                }
            }
        }

        // 2. Komposisi Biaya & Kategori (dengan Shortcut Paket Bumbu)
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
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Komposisi Belanja (${state.budgetCycle.shortLabel})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Periode ${String.format(Locale.forLanguageTag("id-ID"), "%.2fx", state.periodScaleFactor)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    // Stacked Proportional Bar
                    val vegWeight = (state.totalSayuranCost.toFloat() / state.totalEstimasiBelanja.coerceAtLeast(1L)).coerceAtLeast(0.05f)
                    val spiceWeight = (state.totalBumbuCost.toFloat() / state.totalEstimasiBelanja.coerceAtLeast(1L)).coerceAtLeast(0.05f)
                    val gasWeight = (state.scaledBiayaGas.toFloat() / state.totalEstimasiBelanja.coerceAtLeast(1L)).coerceAtLeast(0.05f)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Box(modifier = Modifier.weight(vegWeight).fillMaxSize().background(StatusDeductedGreen))
                        Box(modifier = Modifier.weight(spiceWeight).fillMaxSize().background(GoldAccent))
                        Box(modifier = Modifier.weight(gasWeight).fillMaxSize().background(StatusInfo))
                    }

                    state.categoryBreakdowns.forEach { breakdown ->
                        DapurCategoryRow(
                            breakdown = breakdown,
                            onClick = if (breakdown.category == DapurIngredientCategory.BUMBU) onOpenWeeklySpices else null
                        )
                    }
                }
            }
        }

        // 4. Perbandingan Minggu 1, 2, 3, 4 & Total Bulanan (4 Siklus)
        item {
            DapurPeriodComparisonCard(
                rows = state.periodComparisons,
                onEditWeekActual = { row -> editingWeekRow = row }
            )
        }

        // 3. Panel Kontrol Kalkulator
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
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
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Atur Kalkulator",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedButton(
                            onClick = onResetDefault,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("dapur_reset_default_button"),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = "Reset Default", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reset Default")
                        }
                    }

                    // Anggaran
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Anggaran Belanja (${state.budgetCycle.label})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        OutlinedTextField(
                            value = anggaranInput,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }
                                anggaranInput = digits
                                digits.toLongOrNull()?.let { onAnggaranChange(it) }
                            },
                            label = { Text("Nominal Anggaran (${state.budgetCycle.shortLabel})") },
                            prefix = { Text("Rp ") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dapur_anggaran_input")
                        )
                        val minBudgetSlider = 500_000f * state.budgetCycle.weekMultiplier
                        val maxBudgetSlider = maxOf(
                            5_000_000f * state.budgetCycle.weekMultiplier,
                            (state.totalEstimasiBelanja * 1.25f)
                        )
                        Slider(
                            value = state.anggaran.toFloat().coerceIn(minBudgetSlider, maxBudgetSlider),
                            onValueChange = { value ->
                                val step = 50_000f * state.budgetCycle.weekMultiplier
                                onAnggaranChange((value / step).roundToLong() * step.toLong())
                            },
                            valueRange = minBudgetSlider..maxBudgetSlider,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Jumlah Santri
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Jumlah Santri Aktif", style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .clickable { onSantriChange((state.jumlahSantri - 5).coerceAtLeast(1)) }
                            ) {
                                Icon(
                                    Icons.Default.Remove,
                                    contentDescription = "Kurangi 5 Santri",
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                            OutlinedTextField(
                                value = santriInput,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }
                                    santriInput = digits
                                    digits.toIntOrNull()?.let { onSantriChange(it) }
                                },
                                label = { Text("Jumlah Santri") },
                                suffix = { Text("anak") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dapur_santri_input")
                            )
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .clickable { onSantriChange((state.jumlahSantri + 5).coerceAtMost(1000)) }
                            ) {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = "Tambah 5 Santri",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        Slider(
                            value = state.jumlahSantri.toFloat().coerceIn(10f, 300f),
                            onValueChange = { onSantriChange(it.roundToInt()) },
                            valueRange = 10f..300f
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Alokasi Gas LPG (terskala otomatis sesuai jumlah santri & siklus)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = gasInput,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }
                                gasInput = digits
                                digits.toLongOrNull()?.let { onScaledGasChange(it) }
                            },
                            label = { Text("Biaya Gas LPG (${state.jumlahSantri} Santri • ${state.budgetCycle.shortLabel})") },
                            prefix = { Text("Rp ") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dapur_gas_input")
                        )
                        val maxGasSlider = maxOf(
                            600_000f * state.budgetCycle.weekMultiplier,
                            state.scaledBiayaGas.toFloat() * 1.5f
                        )
                        Slider(
                            value = state.scaledBiayaGas.toFloat().coerceIn(0f, maxGasSlider),
                            onValueChange = { value ->
                                onScaledGasChange((value / 11_000f).roundToLong() * 11_000L)
                            },
                            valueRange = 0f..maxGasSlider
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    editingWeekRow?.let { targetRow ->
        val weekNum = targetRow.weekNumber
        if (weekNum != null) {
            DapurWeeklyActualDialog(
                row = targetRow,
                onSave = { amount ->
                    onWeeklyActualChange(weekNum, amount)
                    editingWeekRow = null
                },
                onDismiss = { editingWeekRow = null }
            )
        }
    }
}

@Composable
private fun DapurHeroMiniTile(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    accent: Color
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DapurCategoryRow(
    breakdown: DapurCategoryBreakdown,
    onClick: (() -> Unit)?
) {
    val (icon: ImageVector, accent: Color, subtitleHint: String) = when (breakdown.category) {
        DapurIngredientCategory.SAYURAN -> Triple(
            Icons.Default.Eco,
            StatusDeductedGreen,
            "${breakdown.itemCount} item"
        )
        DapurIngredientCategory.BUMBU -> Triple(
            Icons.Default.Spa,
            GoldAccent,
            "${breakdown.itemCount} item"
        )
        DapurIngredientCategory.GAS_LPG -> Triple(
            Icons.Default.LocalFireDepartment,
            StatusInfo,
            "LPG"
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (onClick != null) accent.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = accent.copy(alpha = 0.16f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.size(42.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = breakdown.label,
                    tint = accent,
                    modifier = Modifier.padding(9.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = breakdown.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "$subtitleHint • ${String.format(Locale.forLanguageTag("id-ID"), "%.1f%%", breakdown.sharePercent)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatRupiahDapur(breakdown.estimatedCost),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
            }
            if (onClick != null) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Atur Bumbu 1 Minggu",
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun DapurPeriodComparisonCard(
    rows: List<DapurPeriodComparisonRow>,
    onEditWeekActual: (DapurPeriodComparisonRow) -> Unit
) {
    if (rows.isEmpty()) return

    var dropdownExpanded by remember { mutableStateOf(false) }
    var selectedIndex by rememberSaveable { mutableIntStateOf(0) }
    val safeIndex = selectedIndex.coerceIn(0, rows.lastIndex)
    val selectedRow = rows[safeIndex]

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dapur_period_comparison_card"),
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                    contentDescription = null,
                    tint = GoldAccent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Perbandingan Minggu 1–4 & Bulanan",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Dropdown Pemilih Periode (Minggu 1, 2, 3, 4, Total Bulanan)
            Box(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (selectedRow.isHighlighted) GoldAccent.copy(alpha = 0.7f)
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { dropdownExpanded = true }
                        .testTag("dapur_period_dropdown_trigger")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${selectedRow.periodLabel} (${selectedRow.mealSessions}x)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (selectedRow.isHighlighted) GoldAccent else Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = formatRupiahDapur(selectedRow.totalEstimated),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            Icon(
                                imageVector = if (dropdownExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = "Pilih Periode Perbandingan",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                DropdownMenu(
                    expanded = dropdownExpanded,
                    onDismissRequest = { dropdownExpanded = false },
                    modifier = Modifier.fillMaxWidth(0.86f)
                ) {
                    rows.forEachIndexed { idx, option ->
                        val isSelected = idx == safeIndex
                        DropdownMenuItem(
                            text = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = option.periodLabel,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (option.isHighlighted) GoldAccent else MaterialTheme.colorScheme.onSurface
                                        )
                                        val actualText = option.actualTracked?.let {
                                            " • Aktual ${formatRupiahDapur(it)}"
                                        }.orEmpty()
                                        Text(
                                            text = "${option.mealSessions}x makan$actualText",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = formatRupiahDapur(option.totalEstimated),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (option.difference >= 0L) StatusDeductedGreen else StatusError
                                    )
                                }
                            },
                            trailingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Terpilih",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            } else null,
                            onClick = {
                                selectedIndex = idx
                                dropdownExpanded = false
                            },
                            modifier = Modifier.testTag(
                                if (option.weekNumber != null) {
                                    "dapur_dropdown_option_week_${option.weekNumber}"
                                } else {
                                    "dapur_dropdown_option_monthly"
                                }
                            )
                        )
                    }
                }
            }

            // Kartu Detail Periode Terpilih (1 kartu ringkas saja)
            val borderColor = if (selectedRow.isHighlighted) {
                GoldAccent.copy(alpha = 0.7f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
            }
            val bgColor = if (selectedRow.isHighlighted) {
                GoldAccent.copy(alpha = 0.12f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            }
            val diffColor = if (selectedRow.difference >= 0L) StatusDeductedGreen else StatusError

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(
                        if (selectedRow.weekNumber != null) {
                            "dapur_comparison_week_${selectedRow.weekNumber}"
                        } else {
                            "dapur_comparison_monthly"
                        }
                    ),
                color = bgColor,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, borderColor)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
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
                            Text(
                                text = selectedRow.periodLabel,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (selectedRow.isHighlighted) GoldAccent else Color.White
                            )
                            Surface(
                                color = (if (selectedRow.isHighlighted) GoldAccent else StatusInfo).copy(alpha = 0.16f),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = "${selectedRow.mealSessions}x makan",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selectedRow.isHighlighted) GoldAccent else StatusInfo,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }

                        if (selectedRow.weekNumber != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onEditWeekActual(selectedRow) }
                                    .testTag("dapur_week_actual_button_${selectedRow.weekNumber}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.EditNote,
                                        contentDescription = "Catat Aktual ${selectedRow.periodLabel}",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = selectedRow.actualTracked?.let { "Aktual: ${formatRupiahDapur(it)}" } ?: "Catat Aktual",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Estimasi",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = formatRupiahDapur(selectedRow.totalEstimated),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Pagu Anggaran",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = formatRupiahDapur(selectedRow.budgetTarget),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = if (selectedRow.difference >= 0L) "Sisa Pagu" else "Defisit",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = formatRupiahDapur(selectedRow.difference),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = diffColor
                            )
                        }
                    }

                    val ratio = if (selectedRow.budgetTarget > 0L) {
                        (selectedRow.totalEstimated.toFloat() / selectedRow.budgetTarget.toFloat()).coerceIn(0f, 1f)
                    } else {
                        1f
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(ratio)
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (selectedRow.difference >= 0L) StatusDeductedGreen else StatusError)
                        )
                    }

                    Text(
                        text = "Sayur & Lauk ${formatRupiahDapur(selectedRow.estimatedSayuran)} • Bumbu ${formatRupiahDapur(selectedRow.estimatedBumbu)} • Gas ${formatRupiahDapur(selectedRow.estimatedGas)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    selectedRow.actualTracked?.let { tracked ->
                        val actualDelta = selectedRow.budgetTarget - tracked
                        val actualLabel = if (selectedRow.isHighlighted) {
                            "Total Aktual / Proyeksi Bulanan"
                        } else {
                            "Realisasi ${selectedRow.periodLabel}"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$actualLabel: ${formatRupiahDapur(tracked)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = GoldAccent
                            )
                            Text(
                                text = if (actualDelta >= 0L) {
                                    "Hemat ${formatRupiahDapur(actualDelta)}"
                                } else {
                                    "Lebih ${formatRupiahDapur(-actualDelta)}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (actualDelta >= 0L) StatusDeductedGreen else StatusError
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DapurWeeklyActualDialog(
    row: DapurPeriodComparisonRow,
    onSave: (Long?) -> Unit,
    onDismiss: () -> Unit
) {
    var inputText by remember(row.weekNumber) {
        mutableStateOf(row.actualTracked?.toString().orEmpty())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Realisasi ${row.periodLabel}",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Estimasi: ${formatRupiahDapur(row.totalEstimated)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { raw -> inputText = raw.filter { it.isDigit() } },
                    label = { Text("Total Belanja Aktual (Rp)") },
                    prefix = { Text("Rp ") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dapur_week_actual_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = inputText.toLongOrNull()
                    onSave(parsed)
                },
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text("Simpan", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (row.actualTracked != null) {
                    TextButton(
                        onClick = { onSave(null) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text("Hapus", color = StatusError)
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("Batal")
                }
            }
        }
    )
}

