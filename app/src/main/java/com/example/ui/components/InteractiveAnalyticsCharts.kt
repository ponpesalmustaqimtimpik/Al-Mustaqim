package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AttendanceRecord
import com.example.data.model.Gender
import com.example.data.model.HafalanRecord
import com.example.data.model.InstitutionSettings
import com.example.data.model.Invoice
import com.example.data.model.InvoiceStatus
import com.example.data.model.MadinAttendanceRecord
import com.example.data.model.MadinClass
import com.example.data.model.SchoolAttendanceRecord
import com.example.data.model.Student
import com.example.data.repository.SimpRepository
import com.example.ui.theme.DanaBlue
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import java.util.Locale

@Composable
fun InteractiveAnalyticsCharts(
    students: List<Student>,
    invoices: List<Invoice>,
    hafalanRecords: List<HafalanRecord>,
    madinClasses: List<MadinClass> = emptyList(),
    attendanceRecords: List<AttendanceRecord> = emptyList(),
    madinAttendanceRecords: List<MadinAttendanceRecord> = emptyList(),
    schoolAttendanceRecords: List<SchoolAttendanceRecord> = emptyList(),
    institution: InstitutionSettings = InstitutionSettings(),
    officerName: String = "Pengurus Keamanan & Presensi",
    modifier: Modifier = Modifier
) {
    var selectedChartTab by remember { mutableIntStateOf(0) }
    val chartTabs = listOf("Tren Presensi", "Capaian Asrama", "Rasio Syahriyah")

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("interactive_analytics_charts_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(EmeraldContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.BarChart,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Analitik Visual Pesantren",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Grafik interaktif presensi, tahfidz & syahriyah",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Interactive Tab Switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                chartTabs.forEachIndexed { index, label ->
                    val selected = selectedChartTab == index
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .clickable { selectedChartTab = index }
                            .testTag("analytics_tab_$index"),
                        color = if (selected) EmeraldPrimary else Color.Transparent,
                        shape = RoundedCornerShape(9.dp)
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 7.dp),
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

            Spacer(modifier = Modifier.height(14.dp))

            when (selectedChartTab) {
                0 -> AttendanceTrendChartSection(
                    students = students,
                    madinClasses = madinClasses,
                    attendanceRecords = attendanceRecords,
                    madinAttendanceRecords = madinAttendanceRecords,
                    schoolAttendanceRecords = schoolAttendanceRecords,
                    institution = institution,
                    officerName = officerName
                )
                1 -> DormitoryHafalanChartSection(students = students, hafalanRecords = hafalanRecords)
                2 -> SyahriyahPaymentRatioSection(invoices = invoices)
            }
        }
    }
}

@Composable
private fun AttendanceTrendChartSection(
    students: List<Student>,
    madinClasses: List<MadinClass>,
    attendanceRecords: List<AttendanceRecord>,
    madinAttendanceRecords: List<MadinAttendanceRecord>,
    schoolAttendanceRecords: List<SchoolAttendanceRecord>,
    institution: InstitutionSettings,
    officerName: String
) {
    ClassMonthlyAttendanceBarChart(
        students = students,
        madinClasses = madinClasses,
        madinAttendanceRecords = madinAttendanceRecords,
        schoolAttendanceRecords = schoolAttendanceRecords,
        attendanceRecords = attendanceRecords,
        institution = institution,
        officerName = officerName
    )
}

@Composable
private fun DormitoryHafalanChartSection(
    students: List<Student>,
    hafalanRecords: List<HafalanRecord>
) {
    val dormGroups = remember(students) {
        students.groupBy { it.roomName }.map { (room, list) ->
            val avgJuz = if (list.isNotEmpty()) list.map { it.currentJuz }.average() else 0.0
            val isPutra = list.firstOrNull()?.gender == Gender.PUTRA
            Triple(room, avgJuz, isPutra)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Rata-Rata Capaian Hafalan Juz per Asrama (${hafalanRecords.size} Setoran Aktif)",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )

        dormGroups.forEach { (roomName, avgJuz, isPutra) ->
            val progress = (avgJuz / 30.0).toFloat().coerceIn(0.08f, 1f)
            val barColor = if (isPutra) EmeraldPrimary else Color(0xFF9333EA)

            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "$roomName (${if (isPutra) "Putra" else "Putri"})",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = String.format(Locale.US, "%.1f / 30 Juz", avgJuz),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = barColor
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                ) {
                    drawRoundRect(
                        color = barColor.copy(alpha = 0.15f),
                        size = size,
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                    drawRoundRect(
                        color = barColor,
                        size = Size(size.width * progress, size.height),
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                }
            }
        }
    }
}

@Composable
private fun SyahriyahPaymentRatioSection(
    invoices: List<Invoice>
) {
    val totalPaid = remember(invoices) { invoices.sumOf { it.paidAmount } }
    val totalUnpaid = remember(invoices) {
        invoices.filter { it.status == InvoiceStatus.BELUM_LUNAS }.sumOf { it.remainingBalance }
    }
    val grandTotal = (totalPaid + totalUnpaid).coerceAtLeast(1L)
    val paidRatio = totalPaid.toFloat() / grandTotal.toFloat()
    val paidPercent = (paidRatio * 100).toInt()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier.size(110.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(96.dp)) {
                val strokeWidth = 14.dp.toPx()
                drawArc(
                    color = Color(0xFFFEE2E2),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
                drawArc(
                    color = EmeraldPrimary,
                    startAngle = -90f,
                    sweepAngle = 360f * paidRatio,
                    useCenter = false,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "$paidPercent%",
                    fontWeight = FontWeight.Black,
                    fontSize = 20.sp,
                    color = EmeraldPrimary
                )
                Text(
                    text = "Lunas",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = EmeraldContainer.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text("Syahriyah Terbayar (Lunas)", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = SimpRepository.formatRupiah(totalPaid),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        color = EmeraldPrimary
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFFEF2F2),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text("Piutang / Belum Lunas", fontSize = 10.sp, color = Color(0xFF991B1B))
                    Text(
                        text = SimpRepository.formatRupiah(totalUnpaid),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        color = Color(0xFFDC2626)
                    )
                }
            }
        }
    }
}
