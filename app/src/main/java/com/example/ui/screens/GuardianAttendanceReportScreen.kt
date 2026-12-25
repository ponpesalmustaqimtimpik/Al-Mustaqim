package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.SimpRepository
import com.example.service.GeminiAiUiState
import com.example.service.StudentAttendanceNotification
import com.example.ui.StudentAttendanceNotificationHistoryCard
import com.example.ui.theme.*
import com.example.util.PdfReportGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuardianAttendanceReportScreen(
    student: Student,
    institution: InstitutionSettings = InstitutionSettings(),
    attendanceSummary: GuardianStudentAttendanceSummary,
    attendanceRecords: List<AttendanceRecord>,
    madinAttendanceRecords: List<MadinAttendanceRecord>,
    hafalanRecords: List<HafalanRecord> = emptyList(),
    pocketMoneyTransactions: List<PocketMoneyTransaction> = emptyList(),
    currentPocketMoneyBalance: Long = 0L,
    leaveRequests: List<LeaveRequest>,
    geminiUiState: GeminiAiUiState,
    onRequestLeaveClick: () -> Unit,
    onGenerateAiSummary: () -> Unit,
    onClearGeminiState: () -> Unit,
    attendanceNotifications: List<StudentAttendanceNotification> = emptyList(),
    onMarkAttendanceNotifRead: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var showAiSummaryDialog by remember { mutableStateOf(false) }
    var isExportingUnifiedPdf by remember { mutableStateOf(false) }

    val studentMadinRecords = remember(madinAttendanceRecords, student) {
        madinAttendanceRecords.filter { it.studentId == student.id }
    }
    val childAttendanceNotifs = remember(attendanceNotifications, student.id) {
        attendanceNotifications
            .filter { it.studentId == student.id }
            .sortedByDescending { it.recordedAtMillis }
            .take(15)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            // Top Card Summary Kehadiran
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("guardian_attendance_summary_card"),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = EmeraldContainer)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("LAPORAN PRESENSI LENGKAP", fontSize = 10.sp, fontWeight = FontWeight.Black, color = EmeraldPrimary)
                            Text(
                                text = student.fullName,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 17.sp,
                                color = EmeraldPrimary,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${student.className} • ${student.roomName}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = EmeraldPrimary
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "${String.format(Locale.US, "%.0f", attendanceSummary.attendanceRatePercent)}%",
                                    fontWeight = FontWeight.Black,
                                    fontSize = 18.sp,
                                    color = Color.White,
                                    softWrap = false,
                                    maxLines = 1
                                )
                                Text("Kehadiran", fontSize = 9.sp, color = Color.White, softWrap = false, maxLines = 1)
                            }
                        }
                    }

                    HorizontalDivider(color = EmeraldPrimary.copy(alpha = 0.2f))

                    // Breakdown Stats Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        AttendanceStatChip("Hadir", attendanceSummary.presentCount, Color(0xFF06B6D4))
                        AttendanceStatChip("Sakit", attendanceSummary.sickCount, Color(0xFF1565C0))
                        AttendanceStatChip("Izin", attendanceSummary.permitCount, Color(0xFFE65100))
                        AttendanceStatChip("Terlambat", attendanceSummary.lateCount, Color(0xFFFBC02D))
                        AttendanceStatChip("Alpa", attendanceSummary.alphaCount, Color(0xFFC62828))
                    }

                    // Action Buttons Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onRequestLeaveClick,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.EventBusy, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ajukan Izin Santri", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }

                        OutlinedButton(
                            onClick = {
                                showAiSummaryDialog = true
                                onGenerateAiSummary()
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ringkasan AI", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary, maxLines = 1, softWrap = false)
                        }
                    }

                    // Unified Monthly Guardian PDF & WhatsApp Share Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (!isExportingUnifiedPdf) {
                                    isExportingUnifiedPdf = true
                                    coroutineScope.launch {
                                        val pdfFile = withContext(Dispatchers.IO) {
                                            PdfReportGenerator.generateUnifiedGuardianReportPdf(
                                                context = context,
                                                student = student,
                                                attendanceList = attendanceRecords,
                                                madinAttendanceList = madinAttendanceRecords,
                                                hafalanList = hafalanRecords,
                                                pocketMoneyTransactions = pocketMoneyTransactions,
                                                currentBalance = currentPocketMoneyBalance,
                                                institution = institution
                                            )
                                        }
                                        isExportingUnifiedPdf = false
                                        if (pdfFile != null) {
                                            PdfReportGenerator.openPdfFile(context, pdfFile, "Laporan Terpadu Wali Santri")
                                        } else {
                                            Toast.makeText(context, "Gagal membuat PDF laporan terpadu", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            },
                            enabled = !isExportingUnifiedPdf,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("guardian_unified_pdf_button"),
                            shape = RoundedCornerShape(10.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, GoldAccent),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = "Unduh Laporan Terpadu PDF", tint = EmeraldPrimary, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("PDF Terpadu", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary, maxLines = 1, softWrap = false)
                        }

                        Button(
                            onClick = {
                                if (!isExportingUnifiedPdf) {
                                    isExportingUnifiedPdf = true
                                    coroutineScope.launch {
                                        val pdfFile = withContext(Dispatchers.IO) {
                                            PdfReportGenerator.generateUnifiedGuardianReportPdf(
                                                context = context,
                                                student = student,
                                                attendanceList = attendanceRecords,
                                                madinAttendanceList = madinAttendanceRecords,
                                                hafalanList = hafalanRecords,
                                                pocketMoneyTransactions = pocketMoneyTransactions,
                                                currentBalance = currentPocketMoneyBalance,
                                                institution = institution
                                            )
                                        }
                                        isExportingUnifiedPdf = false
                                        PdfReportGenerator.shareUnifiedGuardianReportViaWhatsApp(
                                            context = context,
                                            student = student,
                                            pdfFile = pdfFile,
                                            attendancePercent = attendanceSummary.attendanceRatePercent.toInt(),
                                            currentBalance = currentPocketMoneyBalance,
                                            institution = institution
                                        )
                                    }
                                }
                            },
                            enabled = !isExportingUnifiedPdf,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("guardian_unified_wa_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Kirim Laporan Terpadu ke WA", modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Kirim WA", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        if (childAttendanceNotifs.isNotEmpty()) {
            item(key = "guardian_live_att_notif_header") {
                Text(
                    text = "Pemberitahuan Kehadiran Real-Time (${childAttendanceNotifs.size})",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = EmeraldPrimary
                )
            }
            items(childAttendanceNotifs, key = { "grd_att_${it.id}" }) { notif ->
                StudentAttendanceNotificationHistoryCard(
                    notification = notif,
                    onMarkAsRead = { onMarkAttendanceNotifRead(notif.id) }
                )
            }
        }

            item {
                Text(
                    text = "Riwayat Kehadiran Per Sesi (Madin & Asrama):",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = EmeraldPrimary
                )
            }

            items(studentMadinRecords, key = { "mda_${it.id}" }) { record ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    when (record.status) {
                                        AttendanceStatus.HADIR -> Color(0xFFFFEDD5)
                                        AttendanceStatus.SAKIT -> Color(0xFFE3F2FD)
                                        AttendanceStatus.IZIN -> Color(0xFFFEF3C7)
                                        AttendanceStatus.TERLAMBAT -> Color(0xFFFFFDE7)
                                        AttendanceStatus.ALPA -> Color(0xFFFFEBEE)
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when (record.status) {
                                    AttendanceStatus.HADIR -> Icons.Default.CheckCircle
                                    AttendanceStatus.SAKIT -> Icons.Default.LocalHospital
                                    AttendanceStatus.IZIN -> Icons.AutoMirrored.Filled.Assignment
                                    AttendanceStatus.TERLAMBAT -> Icons.Default.Schedule
                                    AttendanceStatus.ALPA -> Icons.Default.Cancel
                                },
                                contentDescription = null,
                                tint = when (record.status) {
                                    AttendanceStatus.HADIR -> Color(0xFFF97316)
                                    AttendanceStatus.SAKIT -> Color(0xFF1565C0)
                                    AttendanceStatus.IZIN -> Color(0xFFD97706)
                                    AttendanceStatus.TERLAMBAT -> Color(0xFFFBC02D)
                                    AttendanceStatus.ALPA -> Color(0xFFC62828)
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = record.sessionName, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(
                                text = "${record.kitabTitle} (${record.teacherName})",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (record.notes.isNotBlank()) {
                                Text(text = "Catatan: ${record.notes}", fontSize = 10.sp, color = EmeraldPrimary)
                            }
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = when (record.status) {
                                    AttendanceStatus.HADIR -> Color(0xFFCFFAFE)
                                    AttendanceStatus.SAKIT -> Color(0xFFE3F2FD)
                                    AttendanceStatus.IZIN -> Color(0xFFFFF3E0)
                                    AttendanceStatus.TERLAMBAT -> Color(0xFFFFFDE7)
                                    AttendanceStatus.ALPA -> Color(0xFFFFEBEE)
                                }
                            ) {
                                Text(
                                    text = record.status.label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = when (record.status) {
                                        AttendanceStatus.HADIR -> Color(0xFF06B6D4)
                                        AttendanceStatus.SAKIT -> Color(0xFF1565C0)
                                        AttendanceStatus.IZIN -> Color(0xFFE65100)
                                        AttendanceStatus.TERLAMBAT -> Color(0xFFFBC02D)
                                        AttendanceStatus.ALPA -> Color(0xFFC62828)
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Text(text = record.date, fontSize = 10.sp, color = Color.Gray)
                        }
                    }
                }
            }
        }

    // Modal Ringkasan Laporan AI Gemini
    if (showAiSummaryDialog) {
        AlertDialog(
            onDismissRequest = {
                showAiSummaryDialog = false
                onClearGeminiState()
            },
            icon = {
                Icon(Icons.Default.Psychology, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(32.dp))
            },
            title = {
                Text("Laporan Kehadiran AI Gemini", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Ringkasan Laporan Presensi untuk Wali Santri",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = EmeraldPrimary
                    )
                    HorizontalDivider()

                    when (geminiUiState) {
                        is GeminiAiUiState.Loading -> {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Text("Menyusun laporan santun wali santri...", fontSize = 12.sp)
                            }
                        }
                        is GeminiAiUiState.Success -> {
                            Text(
                                text = geminiUiState.responseText,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        is GeminiAiUiState.Error -> {
                            Text(
                                text = "Gagal memuat AI: ${geminiUiState.errorMessage}",
                                fontSize = 12.sp,
                                color = StatusError
                            )
                        }
                        else -> {}
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAiSummaryDialog = false
                        onClearGeminiState()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Text("Selesai")
                }
            }
        )
    }
}

@Composable
private fun AttendanceStatChip(label: String, count: Int, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = "$count", fontWeight = FontWeight.Black, fontSize = 16.sp, color = color)
        Text(text = label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
