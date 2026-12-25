package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Gender
import com.example.data.model.HafalanRecord
import com.example.data.model.Student
import com.example.ui.theme.*
import kotlin.math.max
import kotlin.math.roundToInt
import java.util.Locale

enum class TahfidzSortOption(val label: String) {
    RANK_DESC("Tertinggi (Rank)"),
    NEED_ATTENTION("Perlu Bimbingan"),
    NAME_ASC("Nama (A-Z)")
}

enum class TahfidzGenderFilter(val label: String) {
    ALL("Semua"),
    PUTRA("Putra"),
    PUTRI("Putri")
}

/**
 * Recharts-style Bar Chart specifically designed for Tahfidz progress per santri.
 * Enables teachers/pengajar to monitor each student's current juz towards the 30-Juz Khatam target.
 */
@Composable
fun TahfidzProgressRechartsBarChart(
    students: List<Student>,
    hafalanRecords: List<HafalanRecord>,
    canCreateRapor: Boolean = false,
    onAddSetoranClick: () -> Unit = {},
    onViewRaportClick: (Student) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedGenderFilter by remember { mutableStateOf(TahfidzGenderFilter.ALL) }
    var selectedSortOption by remember { mutableStateOf(TahfidzSortOption.RANK_DESC) }
    var selectedStudentId by remember { mutableStateOf<String?>(null) }

    // 1. Filter & Sort Students
    val filteredStudents = remember(students, selectedGenderFilter, selectedSortOption) {
        val byGender = when (selectedGenderFilter) {
            TahfidzGenderFilter.ALL -> students
            TahfidzGenderFilter.PUTRA -> students.filter { it.gender == Gender.PUTRA }
            TahfidzGenderFilter.PUTRI -> students.filter { it.gender == Gender.PUTRI }
        }

        when (selectedSortOption) {
            TahfidzSortOption.RANK_DESC -> byGender.sortedByDescending { it.currentJuz }
            TahfidzSortOption.NEED_ATTENTION -> byGender.sortedBy { it.currentJuz }
            TahfidzSortOption.NAME_ASC -> byGender.sortedBy { it.fullName }
        }
    }

    // Default select highest or first student if none selected
    LaunchedEffect(filteredStudents) {
        if (selectedStudentId == null || filteredStudents.none { it.id == selectedStudentId }) {
            selectedStudentId = filteredStudents.firstOrNull()?.id
        }
    }

    val selectedStudent = remember(filteredStudents, selectedStudentId) {
        filteredStudents.find { it.id == selectedStudentId } ?: filteredStudents.firstOrNull()
    }

    // 2. Summary Statistics for Teachers
    val khatamCount = remember(filteredStudents) { filteredStudents.count { it.currentJuz >= 30.0 } }
    val advancedCount = remember(filteredStudents) { filteredStudents.count { it.currentJuz in 10.0..29.9 } }
    val beginnerCount = remember(filteredStudents) { filteredStudents.count { it.currentJuz < 5.0 } }
    val averageJuz = remember(filteredStudents) {
        if (filteredStudents.isNotEmpty()) {
            filteredStudents.map { it.currentJuz }.average()
        } else 0.0
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("tahfidz_progress_recharts_bar_chart_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header Bar with Recharts Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(listOf(EmeraldPrimary, EmeraldPrimaryLight))
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Grafik Batang Progres Tahfidz",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = GoldContainer
                            ) {
                                Text(
                                    text = "Recharts Bar",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = OnGoldContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "Distribusi capaian juz per santri menuju 30 Juz",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Quick Action: Add Setoran
                IconButton(
                    onClick = onAddSetoranClick,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(EmeraldContainer)
                        .testTag("tahfidz_chart_quick_add_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Tambah Setoran",
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Summary KPI Chips for Teachers
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TeacherTahfidzSummaryKpi(
                    title = "Rata-rata",
                    value = String.format(Locale.US, "%.1f J", averageJuz),
                    subtitle = "dari 30 Juz",
                    color = EmeraldPrimary,
                    containerColor = EmeraldContainer.copy(alpha = 0.5f),
                    modifier = Modifier.weight(1f)
                )
                TeacherTahfidzSummaryKpi(
                    title = "Khatam",
                    value = "$khatamCount Santri",
                    subtitle = "Lulus 30 Juz",
                    color = GoldDark,
                    containerColor = GoldContainer.copy(alpha = 0.6f),
                    modifier = Modifier.weight(1f)
                )
                TeacherTahfidzSummaryKpi(
                    title = "Progres",
                    value = "$advancedCount Santri",
                    subtitle = "10-29 Juz",
                    color = GenZPurple,
                    containerColor = GenZPurpleContainer.copy(alpha = 0.6f),
                    modifier = Modifier.weight(1f)
                )
                TeacherTahfidzSummaryKpi(
                    title = "Bimbingan",
                    value = "$beginnerCount Santri",
                    subtitle = "< 5 Juz",
                    color = StatusWarning,
                    containerColor = StatusWarningContainer.copy(alpha = 0.6f),
                    modifier = Modifier.weight(1f)
                )
            }

            // Filter & Sorting Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Gender Filter Switcher
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    TahfidzGenderFilter.values().forEach { filter ->
                        val isSelected = selectedGenderFilter == filter
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent)
                                .clickable { selectedGenderFilter = filter }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = filter.label,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Sort Option Switcher
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Urutkan:",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)) {
                            Text(
                                text = selectedSortOption.label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = EmeraldPrimary,
                                modifier = Modifier.clickable {
                                    selectedSortOption = when (selectedSortOption) {
                                        TahfidzSortOption.RANK_DESC -> TahfidzSortOption.NEED_ATTENTION
                                        TahfidzSortOption.NEED_ATTENTION -> TahfidzSortOption.NAME_ASC
                                        TahfidzSortOption.NAME_ASC -> TahfidzSortOption.RANK_DESC
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // RECHARTS BAR CHART CANVAS (With Cartesian Grid & Target 30 Juz Reference Line)
            RechartsTahfidzBarCanvas(
                students = filteredStudents,
                selectedStudentId = selectedStudentId,
                onSelectStudent = { selectedStudentId = it }
            )

            // INTERACTIVE TOOLTIP / INSPECTION CARD
            if (selectedStudent != null) {
                val latestRecord = remember(selectedStudent, hafalanRecords) {
                    hafalanRecords.filter { it.studentId == selectedStudent.id }.maxByOrNull { it.timestamp }
                }

                TahfidzStudentInspectorTooltipCard(
                    student = selectedStudent,
                    latestRecord = latestRecord,
                    canCreateRapor = canCreateRapor,
                    onViewRaport = { onViewRaportClick(selectedStudent) },
                    onAddSetoran = onAddSetoranClick
                )
            }
        }
    }
}

// =================================================================
// SUB-COMPONENT: BAR CANVAS (RECHARTS STYLE)
// =================================================================
@Composable
private fun RechartsTahfidzBarCanvas(
    students: List<Student>,
    selectedStudentId: String?,
    onSelectStudent: (String) -> Unit
) {
    if (students.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Tidak ada data santri pada filter ini",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val maxJuz = 30.0f
    val barWidthDp = 42.dp
    val barSpacingDp = 14.dp
    val scrollState = rememberScrollState()

    // Container with Y-Axis on left and scrollable bars on right
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp)
    ) {
        // 1. FIXED Y-AXIS (0 to 30 Juz)
        Column(
            modifier = Modifier
                .width(38.dp)
                .fillMaxHeight()
                .padding(bottom = 34.dp), // align with bottom axis line
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End
        ) {
            val yTicks = listOf("30J", "25J", "20J", "15J", "10J", "5J", "0J")
            yTicks.forEachIndexed { idx, tick ->
                Text(
                    text = tick,
                    fontSize = 9.sp,
                    fontWeight = if (idx == 0) FontWeight.Bold else FontWeight.Medium,
                    color = if (idx == 0) GoldDark else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        // 2. SCROLLABLE HORIZONTAL CHART AREA
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .horizontalScroll(scrollState)
        ) {
            val totalContentWidthDp = (barWidthDp + barSpacingDp) * students.size + 20.dp
            val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            val referenceTargetColor = GoldDark.copy(alpha = 0.85f)

            Canvas(
                modifier = Modifier
                    .width(totalContentWidthDp)
                    .fillMaxHeight()
                    .pointerInput(students) {
                        detectTapGestures { offset ->
                            val colWidth = (barWidthDp + barSpacingDp).toPx()
                            val index = (offset.x / colWidth).toInt().coerceIn(0, students.lastIndex)
                            onSelectStudent(students[index].id)
                        }
                    }
            ) {
                val chartHeight = size.height - 34.dp.toPx()
                val totalWidth = size.width

                // 1. Cartesian Grid Horizontal Dashed Lines (0, 5, 10, 15, 20, 25, 30)
                val lines = 6
                for (i in 0..lines) {
                    val y = chartHeight * (i.toFloat() / lines)
                    val isTopLine = i == 0
                    drawLine(
                        color = if (isTopLine) referenceTargetColor else gridColor,
                        start = Offset(0f, y),
                        end = Offset(totalWidth, y),
                        strokeWidth = if (isTopLine) 1.5.dp.toPx() else 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    )
                }

                // 2. Draw Bars for Each Student
                val barWidthPx = barWidthDp.toPx()
                val spacingPx = barSpacingDp.toPx()

                students.forEachIndexed { index, student ->
                    val x = index * (barWidthPx + spacingPx) + 6.dp.toPx()
                    val normalizedJuz = (student.currentJuz.toFloat() / maxJuz).coerceIn(0.04f, 1.0f)
                    val barHeight = normalizedJuz * chartHeight
                    val y = chartHeight - barHeight

                    val isSelected = student.id == selectedStudentId
                    val isKhatam = student.currentJuz >= 30.0
                    val isAdvanced = student.currentJuz >= 15.0

                    // Bar Fill Brush
                    val barBrush = if (isKhatam) {
                        Brush.verticalGradient(listOf(GoldAccent, GoldDark))
                    } else if (isAdvanced) {
                        Brush.verticalGradient(listOf(EmeraldPrimaryLight, EmeraldPrimary))
                    } else {
                        Brush.verticalGradient(listOf(Color(0xFFFB923C), EmeraldPrimaryVariant))
                    }

                    // Draw Selection Halo
                    if (isSelected) {
                        drawRoundRect(
                            color = EmeraldPrimary.copy(alpha = 0.2f),
                            topLeft = Offset(x - 3.dp.toPx(), y - 4.dp.toPx()),
                            size = Size(barWidthPx + 6.dp.toPx(), barHeight + 4.dp.toPx()),
                            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                        )
                    }

                    // Draw Main Bar
                    drawRoundRect(
                        brush = barBrush,
                        topLeft = Offset(x, y),
                        size = Size(barWidthPx, barHeight),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )

                    // Draw Top Border for selected bar
                    if (isSelected) {
                        drawRoundRect(
                            color = Color.White,
                            topLeft = Offset(x, y),
                            size = Size(barWidthPx, barHeight),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                    }
                }
            }

            // Labels and Values Over Canvas (Using Compose Layout for Crisper Text Rendering)
            Row(
                modifier = Modifier
                    .width(totalContentWidthDp)
                    .fillMaxHeight(),
                horizontalArrangement = Arrangement.Start
            ) {
                students.forEachIndexed { _, student ->
                    val isSelected = student.id == selectedStudentId
                    val isKhatam = student.currentJuz >= 30.0

                    Column(
                        modifier = Modifier
                            .width(barWidthDp)
                            .fillMaxHeight()
                            .clickable { onSelectStudent(student.id) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Top Value Tag above bar
                        Box(
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .height(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (student.currentJuz % 1.0 == 0.0) "${student.currentJuz.toInt()}" else String.format(Locale.US, "%.1f", student.currentJuz),
                                fontSize = 9.sp,
                                fontWeight = if (isSelected || isKhatam) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = if (isKhatam) GoldDark else if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.onSurface
                            )
                        }

                        // Bottom X-Axis Label: Nickname and Gender Dot
                        Column(
                            modifier = Modifier
                                .height(32.dp)
                                .padding(top = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            val shortName = student.nickName.ifBlank { student.fullName.substringBefore(" ") }
                            Text(
                                text = shortName,
                                fontSize = 10.sp,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(if (student.gender == Gender.PUTRA) EmeraldPrimary else GenZPurple)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(barSpacingDp))
                }
            }
        }
    }

    // Reference legend row below chart
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(GoldAccent)
            )
            Text("Target 30 Juz (Khatam)", fontSize = 10.sp, color = GoldDark, fontWeight = FontWeight.Bold)
        }
        Text(
            text = "Ketuk batang santri untuk melihat rincian",
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// =================================================================
// SUB-COMPONENT: TEACHER TAHFIDZ SUMMARY KPI
// =================================================================
@Composable
private fun TeacherTahfidzSummaryKpi(
    title: String,
    value: String,
    subtitle: String,
    color: Color,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(1.dp, color.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(title, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = color)
            Text(value, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

// =================================================================
// SUB-COMPONENT: TOOLTIP INSPECTOR POPUP CARD
// =================================================================
@Composable
private fun TahfidzStudentInspectorTooltipCard(
    student: Student,
    latestRecord: HafalanRecord?,
    canCreateRapor: Boolean,
    onViewRaport: () -> Unit,
    onAddSetoran: () -> Unit
) {
    val percentage = ((student.currentJuz / 30.0) * 100.0).coerceIn(0.0, 100.0)
    val isKhatam = student.currentJuz >= 30.0
    val predicate = when {
        isKhatam -> "Khatam 30 Juz (Mumtaz)"
        student.currentJuz >= 20.0 -> "Jayyid Jiddan (Sangat Baik)"
        student.currentJuz >= 10.0 -> "Jayyid (Baik)"
        student.currentJuz >= 5.0 -> "Maqbul (Sedang)"
        else -> "Perlu Bimbingan Intensif"
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tahfidz_student_inspector_tooltip_card"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f))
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
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (student.gender == Gender.PUTRA) EmeraldContainer else GenZPurpleContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = student.nickName.take(2).uppercase(),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (student.gender == Gender.PUTRA) EmeraldPrimary else GenZPurple
                        )
                    }
                    Column {
                        Text(
                            text = student.fullName,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "NIS: ${student.nis} • ${student.halaqahGroup}",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isKhatam) GoldContainer else EmeraldContainer
                ) {
                    Text(
                        text = if (isKhatam) "🏆 KHATAM" else "${student.currentJuz} / 30 JUZ",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isKhatam) OnGoldContainer else OnEmeraldContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }

            // Progress bar
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                LinearProgressIndicator(
                    progress = { (student.currentJuz.toFloat() / 30f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = if (isKhatam) GoldAccent else EmeraldPrimary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = predicate,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isKhatam) GoldDark else EmeraldPrimary
                    )
                    Text(
                        text = String.format(Locale.US, "%.1f%% Terpenuhi", percentage),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Setoran Terakhir info
            if (latestRecord != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Setoran Terakhir: ${latestRecord.surahName} (Juz ${latestRecord.juzNumber})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Ayat ${latestRecord.ayatStart}-${latestRecord.ayatEnd} • Nilai: ${latestRecord.kelancaran}",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = latestRecord.timestamp.substringBefore(","),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Teacher Quick Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (canCreateRapor) {
                    OutlinedButton(
                        onClick = onViewRaport,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Cetak Raport", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                    }
                }

                Button(
                    onClick = onAddSetoran,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Input Setoran", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
