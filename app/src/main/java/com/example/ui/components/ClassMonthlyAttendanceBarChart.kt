package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.ui.screens.AttendanceClassGrouping
import com.example.ui.theme.*
import com.example.util.AttendanceClassRecapExporter

/**
 * Data representation for monthly class attendance trends.
 */
data class MonthlyClassAttendanceData(
    val className: String,
    val totalStudents: Int,
    val week1Rate: Float, // percentage 0 - 100
    val week2Rate: Float,
    val week3Rate: Float,
    val week4Rate: Float,
    val hadirCount: Int,
    val izinCount: Int,
    val sakitCount: Int,
    val alpaCount: Int
) {
    val averageRate: Float get() = ((week1Rate + week2Rate + week3Rate + week4Rate) / 4f)
}

@Composable
fun ClassMonthlyAttendanceBarChart(
    students: List<Student> = emptyList(),
    madinClasses: List<MadinClass> = emptyList(),
    madinAttendanceRecords: List<MadinAttendanceRecord> = emptyList(),
    schoolAttendanceRecords: List<SchoolAttendanceRecord> = emptyList(),
    attendanceRecords: List<AttendanceRecord> = emptyList(),
    institution: InstitutionSettings = InstitutionSettings(),
    officerName: String = "Pengurus Keamanan & Presensi",
    monthLabel: String = remember { AttendanceClassRecapExporter.defaultMonthLabel() },
    modifier: Modifier = Modifier
) {
    // Determine list of official Pesantren classes (including custom classes on students)
    val availableClassNames = remember(madinClasses, students) {
        AttendanceClassGrouping.resolveAvailableClasses(madinClasses, students)
            .map { it.name }
            .distinct()
    }

    var selectedClassFilter by remember { mutableStateOf("Semua Kelas") }
    var selectedTimeResolution by remember { mutableIntStateOf(0) } // 0: Per Minggu (M1 - M4), 1: Perbandingan Semua Kelas
    var selectedBarIndex by remember { mutableIntStateOf(-1) }

    // Generate monthly class attendance data dynamically from actual records (synced with PDF/CSV exporter)
    val classAttendanceDataList = remember(
        students,
        madinClasses,
        madinAttendanceRecords,
        schoolAttendanceRecords,
        attendanceRecords,
        availableClassNames
    ) {
        AttendanceClassRecapExporter.computeClassSummaries(
            students = students,
            madinClasses = madinClasses,
            madinAttendanceRecords = madinAttendanceRecords,
            schoolAttendanceRecords = schoolAttendanceRecords,
            attendanceRecords = attendanceRecords,
            selectedClassFilter = "Semua Kelas"
        ).map { summary ->
            MonthlyClassAttendanceData(
                className = summary.className,
                totalStudents = summary.totalStudents,
                week1Rate = summary.week1Rate,
                week2Rate = summary.week2Rate,
                week3Rate = summary.week3Rate,
                week4Rate = summary.week4Rate,
                hadirCount = summary.hadirCount,
                izinCount = summary.izinCount,
                sakitCount = summary.sakitCount,
                alpaCount = summary.alpaCount
            )
        }
    }

    val activeClassData = remember(selectedClassFilter, classAttendanceDataList) {
        if (selectedClassFilter == "Semua Kelas") {
            val totalSt = classAttendanceDataList.sumOf { it.totalStudents }
            val totalH = classAttendanceDataList.sumOf { it.hadirCount }
            val totalI = classAttendanceDataList.sumOf { it.izinCount }
            val totalS = classAttendanceDataList.sumOf { it.sakitCount }
            val totalA = classAttendanceDataList.sumOf { it.alpaCount }
            val nonEmpty = classAttendanceDataList.filter { (it.hadirCount + it.izinCount + it.sakitCount + it.alpaCount) > 0 }
            MonthlyClassAttendanceData(
                className = "Semua Kelas",
                totalStudents = totalSt,
                week1Rate = if (nonEmpty.isNotEmpty()) nonEmpty.map { it.week1Rate }.average().toFloat() else 0f,
                week2Rate = if (nonEmpty.isNotEmpty()) nonEmpty.map { it.week2Rate }.average().toFloat() else 0f,
                week3Rate = if (nonEmpty.isNotEmpty()) nonEmpty.map { it.week3Rate }.average().toFloat() else 0f,
                week4Rate = if (nonEmpty.isNotEmpty()) nonEmpty.map { it.week4Rate }.average().toFloat() else 0f,
                hadirCount = totalH,
                izinCount = totalI,
                sakitCount = totalS,
                alpaCount = totalA
            )
        } else {
            classAttendanceDataList.find { it.className == selectedClassFilter }
                ?: classAttendanceDataList.firstOrNull()
                ?: MonthlyClassAttendanceData(selectedClassFilter, 0, 0f, 0f, 0f, 0f, 0, 0, 0, 0)
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("class_monthly_attendance_bar_chart_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            // Header Title & Month Label
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(EmeraldContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.BarChart,
                            contentDescription = "Bar Chart Presensi",
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Tren Presensi Bulanan Per Kelas",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Persentase kehadiran santri sepanjang bulan",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.DateRange,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = monthLabel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Class Selector Chips Scrollable
            Text(
                text = "Pilih Kelas:",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    FilterChip(
                        selected = selectedClassFilter == "Semua Kelas",
                        onClick = {
                            selectedClassFilter = "Semua Kelas"
                            selectedBarIndex = -1
                        },
                        label = { Text("Semua Kelas", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldPrimary,
                            selectedLabelColor = Color.White
                        ),
                        modifier = Modifier.testTag("filter_chip_semua_kelas")
                    )
                }
                items(availableClassNames) { cls ->
                    val isSelected = selectedClassFilter == cls
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedClassFilter = cls
                            selectedBarIndex = -1
                        },
                        label = { Text(cls, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldPrimary,
                            selectedLabelColor = Color.White
                        ),
                        modifier = Modifier.testTag("filter_chip_$cls")
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // View Resolution Toggle Switcher (Per Minggu vs Komparasi Semua Kelas)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val resolutionOptions = listOf("M1 - M4 (Per Minggu)", "Komparasi Antar Kelas")
                resolutionOptions.forEachIndexed { idx, label ->
                    val selected = selectedTimeResolution == idx
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .clickable {
                                selectedTimeResolution = idx
                                selectedBarIndex = -1
                            }
                            .testTag("chart_resolution_tab_$idx"),
                        color = if (selected) EmeraldPrimary else Color.Transparent,
                        shape = RoundedCornerShape(9.dp)
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Average Badge and Trend Summary Header
            val avgPercentage = if (selectedTimeResolution == 0) {
                activeClassData.averageRate
            } else {
                classAttendanceDataList.map { it.averageRate }.average().toFloat()
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(EmeraldContainer.copy(alpha = 0.4f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (selectedTimeResolution == 0) "Rata-Rata ${activeClassData.className}" else "Rata-Rata Seluruh Kelas",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Total Santri: ${if (selectedTimeResolution == 0) activeClassData.totalStudents else classAttendanceDataList.sumOf { it.totalStudents }} Santri",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                        contentDescription = "Trend Up",
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = String.format(Locale.US, "%.1f%%", avgPercentage),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = EmeraldPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // MAIN BAR CHART CANVAS / COMPOSABLE
            if (selectedTimeResolution == 0) {
                // Mode 0: Weekly Bar Chart for Selected Class (Minggu 1 to Minggu 4)
                WeeklyBarChartVisualizer(
                    classData = activeClassData,
                    selectedIndex = selectedBarIndex,
                    onSelectBar = { selectedBarIndex = it }
                )
            } else {
                // Mode 1: Class Comparison Bar Chart (Each Class Average)
                ClassComparisonBarChartVisualizer(
                    classDataList = classAttendanceDataList,
                    selectedIndex = selectedBarIndex,
                    onSelectBar = { selectedBarIndex = it }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Detailed Interactive Tooltip or Breakdown Card
            if (selectedTimeResolution == 0 && selectedBarIndex in 0..3) {
                val weekLabels = listOf("Minggu 1", "Minggu 2", "Minggu 3", "Minggu 4")
                val rates = listOf(
                    activeClassData.week1Rate,
                    activeClassData.week2Rate,
                    activeClassData.week3Rate,
                    activeClassData.week4Rate
                )
                val rate = rates[selectedBarIndex]

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Detail ${weekLabels[selectedBarIndex]} - ${activeClassData.className}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary
                            )
                            Text(
                                text = String.format(Locale.US, "%.1f%% Hadir", rate),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (rate >= 90f) StatusSuccess else GoldAccent
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Estimasi Hadir: ${(activeClassData.totalStudents * (rate / 100f)).toInt()} / ${activeClassData.totalStudents} Santri", fontSize = 11.sp)
                            Text("Izin/Sakit/Alpa: ${activeClassData.totalStudents - (activeClassData.totalStudents * (rate / 100f)).toInt()} Santri", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            } else if (selectedTimeResolution == 1 && selectedBarIndex in classAttendanceDataList.indices) {
                val selectedClass = classAttendanceDataList[selectedBarIndex]
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Detail Kelas: ${selectedClass.className}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary
                            )
                            Text(
                                text = String.format(Locale.US, "%.1f%% Kehadiran Bulanan", selectedClass.averageRate),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (selectedClass.averageRate >= 90f) StatusSuccess else GoldAccent
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Santri: ${selectedClass.totalStudents} Santri", fontSize = 11.sp)
                            Text("Hadir: ${selectedClass.hadirCount} • Izin: ${selectedClass.izinCount} • Sakit: ${selectedClass.sakitCount} • Alpa: ${selectedClass.alpaCount}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            } else {
                // Legend and General Status
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(EmeraldPrimary))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Sangat Baik (>90%)", fontSize = 10.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(GoldAccent))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Cukup (75%-90%)", fontSize = 10.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(Color(0xFFEF4444)))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Perlu Perhatian (<75%)", fontSize = 10.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            AttendanceClassRecapExportBar(
                selectedClassFilter = selectedClassFilter,
                monthLabel = monthLabel,
                students = students,
                madinClasses = madinClasses,
                attendanceRecords = attendanceRecords,
                madinAttendanceRecords = madinAttendanceRecords,
                schoolAttendanceRecords = schoolAttendanceRecords,
                institution = institution,
                officerName = officerName
            )
        }
    }
}

@Composable
private fun WeeklyBarChartVisualizer(
    classData: MonthlyClassAttendanceData,
    selectedIndex: Int,
    onSelectBar: (Int) -> Unit
) {
    val weekLabels = listOf("Minggu 1", "Minggu 2", "Minggu 3", "Minggu 4")
    val rates = listOf(classData.week1Rate, classData.week2Rate, classData.week3Rate, classData.week4Rate)

    Column {
        // Bar chart container
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f), shape = RoundedCornerShape(12.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Bottom
        ) {
            rates.forEachIndexed { idx, rate ->
                val isSelected = selectedIndex == idx
                val barColor = when {
                    rate >= 90f -> EmeraldPrimary
                    rate >= 75f -> GoldAccent
                    else -> Color(0xFFEF4444)
                }

                val animatedHeightFraction by animateFloatAsState(
                    targetValue = (rate / 100f).coerceIn(0.1f, 1f),
                    animationSpec = tween(durationMillis = 600, delayMillis = idx * 100),
                    label = "bar_height_$idx"
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onSelectBar(if (isSelected) -1 else idx) }
                        .padding(horizontal = 4.dp),
                    verticalArrangement = Arrangement.Bottom
                ) {
                    // Percentage Label on top of bar
                    Text(
                        text = String.format(Locale.US, "%.1f%%", rate),
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold,
                        color = if (isSelected) barColor else MaterialTheme.colorScheme.onSurface
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    // The Rounded Bar
                    Box(
                        modifier = Modifier
                            .width(28.dp)
                            .fillMaxHeight(animatedHeightFraction * 0.82f)
                            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                            .background(if (isSelected) barColor else barColor.copy(alpha = 0.75f))
                            .then(
                                if (isSelected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                else Modifier
                            )
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    // X-Axis Label
                    Text(
                        text = weekLabels[idx],
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ClassComparisonBarChartVisualizer(
    classDataList: List<MonthlyClassAttendanceData>,
    selectedIndex: Int,
    onSelectBar: (Int) -> Unit
) {
    Column {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f), shape = RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            itemsIndexed(classDataList) { idx, cls ->
                val isSelected = selectedIndex == idx
                val rate = cls.averageRate
                val barColor = when {
                    rate >= 90f -> EmeraldPrimary
                    rate >= 75f -> GoldAccent
                    else -> Color(0xFFEF4444)
                }

                val animatedHeightFraction by animateFloatAsState(
                    targetValue = (rate / 100f).coerceIn(0.1f, 1f),
                    animationSpec = tween(durationMillis = 600, delayMillis = idx * 80),
                    label = "cls_bar_height_$idx"
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(62.dp)
                        .fillMaxHeight()
                        .clickable { onSelectBar(if (isSelected) -1 else idx) },
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Text(
                        text = String.format(Locale.US, "%.1f%%", rate),
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold,
                        color = if (isSelected) barColor else MaterialTheme.colorScheme.onSurface
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Box(
                        modifier = Modifier
                            .width(26.dp)
                            .fillMaxHeight(animatedHeightFraction * 0.8f)
                            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                            .background(if (isSelected) barColor else barColor.copy(alpha = 0.75f))
                            .then(
                                if (isSelected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                else Modifier
                            )
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = cls.className,
                        fontSize = 9.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
