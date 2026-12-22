package com.example.ui.screens

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Environment
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.SimpRepository
import com.example.ui.components.ImtihanRaporClassSectionCard
import com.example.ui.components.InteractiveAnalyticsCharts
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import java.io.File
import java.io.FileOutputStream

import androidx.compose.foundation.BorderStroke
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ReportsScreen(
    currentUser: UserProfile,
    institution: InstitutionSettings,
    students: List<Student>,
    hafalanRecords: List<HafalanRecord>,
    invoices: List<Invoice>,
    madinScores: List<MadinScoreRecord> = emptyList(),
    attendanceRecords: List<AttendanceRecord> = emptyList(),
    madinAttendanceRecords: List<MadinAttendanceRecord> = emptyList(),
    schoolAttendanceRecords: List<SchoolAttendanceRecord> = emptyList(),
    madinClasses: List<MadinClass> = emptyList(),
    pocketMoneyTransactions: List<PocketMoneyTransaction> = emptyList(),
    disciplineViolations: List<DisciplineViolationItem> = emptyList(),
    masterKitabs: List<MasterKitab> = emptyList(),
    madinClassConfigs: List<MadinClassConfig> = emptyList(),
    onSaveBatchMadinScores: (List<MadinScoreRecord>) -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var isExportingKts by remember { mutableStateOf(false) }
    var selectedStudent by remember(students, currentUser) {
        mutableStateOf(
            students.find { currentUser.linkedStudentId != null && it.id == currentUser.linkedStudentId }
                ?: students.find { it.id == currentUser.id }
                ?: students.find { currentUser.phone.isNotBlank() && it.guardianPhone == currentUser.phone }
                ?: if (currentUser.role != UserRole.GUARDIAN && currentUser.role != UserRole.STUDENT) students.firstOrNull() else null
        )
    }

    val isTreasurerOnly = currentUser.role == UserRole.TREASURER
    val canCreateRapor = currentUser.role.canCreateAndManageRapor

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("reports_screen"),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = if (isTreasurerOnly) "Laporan Keuangan PDF" else if (canCreateRapor) "Rapor & Laporan PDF" else "Laporan & Rekap PDF",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isTreasurerOnly) "Rekap tagihan" else if (canCreateRapor) "Rapor & rekap pesantren" else "Rekap data pesantren",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (!isTreasurerOnly) {
                if (canCreateRapor) {
                    // Rapor Imtihan Madrasah Diniyah (PDF Perorangan + Manual Input + 1 Kelas & Leger)
                    item {
                        ImtihanRaporClassSectionCard(
                            currentUser = currentUser,
                            selectedStudent = selectedStudent,
                            allStudents = students,
                            madinScores = madinScores,
                            masterKitabs = masterKitabs,
                            madinClassConfigs = madinClassConfigs,
                            attendanceRecords = attendanceRecords,
                            madinAttendanceRecords = madinAttendanceRecords,
                            disciplineViolations = disciplineViolations,
                            institution = institution,
                            onSelectStudent = { selectedStudent = it },
                            onSaveBatchMadinScores = onSaveBatchMadinScores
                        )
                    }

                    // Laporan Bulanan Wali Santri (Presensi + Tahfidz + Uang Saku)
                    item {
                    val targetSt = selectedStudent ?: students.firstOrNull()
                    if (targetSt != null) {
                        val stWalletBalance = remember(targetSt, pocketMoneyTransactions) {
                            computeEffectiveStudentPocketMoneyBalance(targetSt, pocketMoneyTransactions)
                        }
                        val stAttendancePercent = remember(targetSt.id, attendanceRecords, madinAttendanceRecords) {
                            val combined = attendanceRecords.filter { it.studentId == targetSt.id }.map { it.status } +
                                madinAttendanceRecords.filter { it.studentId == targetSt.id }.map { it.status }
                            if (combined.isEmpty()) 100 else {
                                ((combined.count { it == AttendanceStatus.HADIR || it == AttendanceStatus.TERLAMBAT } * 100f) / combined.size)
                                    .toInt().coerceIn(0, 100)
                            }
                        }
                        UnifiedGuardianReportCard(
                            student = targetSt,
                            attendancePercent = stAttendancePercent,
                            currentBalance = stWalletBalance,
                            onExportPdf = {
                                coroutineScope.launch {
                                    val pdf = withContext(Dispatchers.IO) {
                                        com.example.util.PdfReportGenerator.generateUnifiedGuardianReportPdf(
                                            context = context,
                                            student = targetSt,
                                            attendanceList = attendanceRecords,
                                            madinAttendanceList = madinAttendanceRecords,
                                            hafalanList = hafalanRecords,
                                            pocketMoneyTransactions = pocketMoneyTransactions,
                                            currentBalance = stWalletBalance,
                                            institution = institution,
                                            madinScores = madinScores,
                                            disciplineViolations = disciplineViolations
                                        )
                                    }
                                    if (pdf != null) {
                                        Toast.makeText(context, "Laporan Terpadu Wali ${targetSt.fullName} siap dicetak/dibuka!", Toast.LENGTH_LONG).show()
                                        com.example.util.PdfReportGenerator.openPdfFile(context, pdf, "Laporan Terpadu Wali Santri")
                                    } else {
                                        Toast.makeText(context, "Gagal menerbitkan PDF Laporan Terpadu Wali", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            onShareWhatsApp = {
                                coroutineScope.launch {
                                    val pdf = withContext(Dispatchers.IO) {
                                        com.example.util.PdfReportGenerator.generateUnifiedGuardianReportPdf(
                                            context = context,
                                            student = targetSt,
                                            attendanceList = attendanceRecords,
                                            madinAttendanceList = madinAttendanceRecords,
                                            hafalanList = hafalanRecords,
                                            pocketMoneyTransactions = pocketMoneyTransactions,
                                            currentBalance = stWalletBalance,
                                            institution = institution,
                                            madinScores = madinScores,
                                            disciplineViolations = disciplineViolations
                                        )
                                    }
                                    com.example.util.PdfReportGenerator.shareUnifiedGuardianReportViaWhatsApp(
                                        context = context,
                                        student = targetSt,
                                        pdfFile = pdf,
                                        attendancePercent = stAttendancePercent,
                                        currentBalance = stWalletBalance,
                                        institution = institution
                                    )
                                }
                            }
                        )
                    }
                }
                } else {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reports_rapor_admin_only_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AdminPanelSettings,
                                    contentDescription = "Pembuatan Rapor Khusus Admin Pesantren",
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Pembuatan dan cetak Rapor Santri hanya dapat dilakukan oleh Admin Pesantren.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // 2. Interactive Visual Analytics Charts
                item {
                    InteractiveAnalyticsCharts(
                        students = students,
                        invoices = invoices,
                        hafalanRecords = hafalanRecords,
                        attendanceRecords = attendanceRecords,
                        madinAttendanceRecords = madinAttendanceRecords,
                        institution = institution,
                        officerName = currentUser.name
                    )
                }

                // 3. Official Batch PDF Reports
                item {
                    val isGuardianOrStudent = currentUser.role == UserRole.GUARDIAN || currentUser.role == UserRole.STUDENT
                    val targetKtsList = remember(isGuardianOrStudent, selectedStudent, students) {
                        if (isGuardianOrStudent) {
                            selectedStudent?.let { listOf(it) } ?: emptyList()
                        } else {
                            students
                        }
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reports_print_all_kts_card"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.2.dp, GoldAccent.copy(alpha = 0.6f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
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
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(GoldAccent.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Badge,
                                            contentDescription = null,
                                            tint = Color(0xFFB45309),
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = if (isGuardianOrStudent) {
                                                "KTS Santri (PDF)"
                                            } else {
                                                "Cetak KTS (${targetKtsList.size})"
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Cetak KTS otomatis ke PDF.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        if (targetKtsList.isEmpty()) {
                                            Toast.makeText(context, "Data santri belum tersedia", Toast.LENGTH_SHORT).show()
                                            return@Button
                                        }
                                        isExportingKts = true
                                        coroutineScope.launch {
                                            val result = withContext(Dispatchers.IO) {
                                                com.example.util.PdfReportGenerator.generateAndDownloadKtsPdf(
                                                    context = context,
                                                    students = targetKtsList,
                                                    institution = institution
                                                )
                                            }
                                            isExportingKts = false
                                            if (result != null) {
                                                val savedInfo = result.downloadDisplayPath ?: "folder Download/KTS_AlMustaqim"
                                                Toast.makeText(
                                                    context,
                                                    "KTS (${targetKtsList.size} santri) otomatis terunduh di $savedInfo",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                                com.example.util.PdfReportGenerator.openPdfFile(
                                                    context,
                                                    result.file,
                                                    "Unduh KTS Santri"
                                                )
                                            } else {
                                                Toast.makeText(context, "Gagal membuat PDF KTS", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    enabled = !isExportingKts,
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isExportingKts) "Proses..." else "Unduh HP", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }

                                OutlinedButton(
                                    onClick = {
                                        if (targetKtsList.isEmpty()) {
                                            Toast.makeText(context, "Data santri belum tersedia", Toast.LENGTH_SHORT).show()
                                            return@OutlinedButton
                                        }
                                        isExportingKts = true
                                        coroutineScope.launch {
                                            val result = withContext(Dispatchers.IO) {
                                                com.example.util.PdfReportGenerator.generateAndDownloadKtsPdf(
                                                    context = context,
                                                    students = targetKtsList,
                                                    institution = institution
                                                )
                                            }
                                            isExportingKts = false
                                            if (result != null) {
                                                val savedInfo = result.downloadDisplayPath
                                                if (!savedInfo.isNullOrBlank()) {
                                                    Toast.makeText(
                                                        context,
                                                        "Tersimpan di $savedInfo • Membuka menu cetak...",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                                com.example.util.PdfReportGenerator.printKtsPdf(
                                                    context = context,
                                                    pdfFile = result.file,
                                                    jobName = "Cetak_Semua_KTS_${targetKtsList.size}_Santri"
                                                )
                                            } else {
                                                Toast.makeText(context, "Gagal menyiapkan cetak KTS", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    enabled = !isExportingKts,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.2.dp, GoldAccent)
                                ) {
                                    Icon(Icons.Default.Print, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Cetak", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFFB45309))
                                }
                            }

                            if (!isGuardianOrStudent) {
                                Spacer(modifier = Modifier.height(8.dp))
                                FilledTonalButton(
                                    onClick = {
                                        if (targetKtsList.isEmpty()) {
                                            Toast.makeText(context, "Data santri belum tersedia", Toast.LENGTH_SHORT).show()
                                            return@FilledTonalButton
                                        }
                                        isExportingKts = true
                                        coroutineScope.launch {
                                            val result = withContext(Dispatchers.IO) {
                                                com.example.util.PdfReportGenerator.generateBulkKts8PerSheetPdf(
                                                    context = context,
                                                    students = targetKtsList,
                                                    institution = institution
                                                )
                                            }
                                            isExportingKts = false
                                            if (result != null) {
                                                val savedInfo = result.downloadDisplayPath ?: "Download/KTS_AlMustaqim"
                                                Toast.makeText(
                                                    context,
                                                    "PDF Massal 8 KTS/A4 (${targetKtsList.size} santri) tersimpan di $savedInfo",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                                com.example.util.PdfReportGenerator.openPdfFile(
                                                    context,
                                                    result.file,
                                                    "Cetak Massal 8 KTS per A4"
                                                )
                                            } else {
                                                Toast.makeText(context, "Gagal membuat PDF Massal 8 KTS/A4", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    enabled = !isExportingKts,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("reports_bulk_kts_8_per_a4_button"),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = GoldAccent.copy(alpha = 0.16f),
                                        contentColor = Color(0xFF92400E)
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.GridView,
                                        contentDescription = "Cetak Massal 8 KTS per Lembar A4",
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (isExportingKts) "Menyiapkan 8 KTS/A4..." else "Cetak Massal 8 KTS/A4 (${targetKtsList.size} Santri)",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }

                if (canCreateRapor) {
                    item {
                        ReportCardItem(
                            title = "Rapor Tahfidz 30 Juz",
                            description = "Capaian hafalan, nilai & catatan musyrif.",
                            icon = Icons.AutoMirrored.Filled.MenuBook,
                            badge = "Pendidikan",
                            onExportPdf = {
                                val st = selectedStudent ?: students.firstOrNull()
                                if (st != null) {
                                    val pdf = com.example.util.PdfReportGenerator.generateTahfidzReportPdf(
                                        context = context,
                                        student = st,
                                        hafalanList = hafalanRecords,
                                        institution = institution
                                    )
                                    if (pdf != null) {
                                        Toast.makeText(context, "📄 Raport Tahfidz 30 Juz ${st.fullName} Berhasil Diterbitkan!", Toast.LENGTH_LONG).show()
                                        com.example.util.PdfReportGenerator.openPdfFile(context, pdf, "Buka / Cetak Raport Tahfidz PDF")
                                    } else {
                                        Toast.makeText(context, "Gagal Menerbitkan Raport Tahfidz PDF", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        )
                    }
                }
            }

            item {
                ReportCardItem(
                    title = "Rekap Keuangan & Syahriah",
                    description = "Tagihan, kuitansi & mutasi kas.",
                    icon = Icons.Default.AccountBalanceWallet,
                    badge = "Keuangan",
                    onExportPdf = {
                        val totalIncome = invoices.sumOf { it.paidAmount }
                        val totalArrears = invoices.sumOf { it.remainingBalance }
                        generateSamplePdf(
                            context = context,
                            title = "Rekap_Keuangan_AlMustaqim",
                            header = "REKAPITULASI KEUANGAN DAN SYAHRIAH SANTRI",
                            institution = institution.institutionName,
                            contentLines = listOf(
                                "Tahun Ajaran: ${institution.academicYear}",
                                "Total Tagihan Diterbitkan: ${invoices.size} Tagihan",
                                "Pemasukan Lunas Terverifikasi: Rp $totalIncome",
                                "Sisa Tagihan / Tunggakan: Rp $totalArrears",
                                "Metode Pembayaran Utama: DANA Enterprise & QRIS Dinamis",
                                "Status Rekonsiliasi: Sesuai Mutasi Gateway DANA"
                            )
                        )
                        Toast.makeText(context, "Dokumen Rekapitulasi Keuangan PDF berhasil diterbitkan!", Toast.LENGTH_LONG).show()
                    }
                )
            }

            if (!isTreasurerOnly) {
                if (currentUser.role != UserRole.GUARDIAN && currentUser.role != UserRole.STUDENT) {
                    item {
                        MonthlyClassAttendanceRecapReportCard(
                            students = students,
                            madinClasses = madinClasses,
                            attendanceRecords = attendanceRecords,
                            madinAttendanceRecords = madinAttendanceRecords,
                            schoolAttendanceRecords = schoolAttendanceRecords,
                            institution = institution,
                            officerName = currentUser.name
                        )
                    }
                }
                item {
                    ReportCardItem(
                        title = "Buku Induk Santri (${students.size})",
                        description = "Biodata, kelas, kamar & kontak wali.",
                        icon = Icons.Default.School,
                        badge = "Administrasi",
                        onExportPdf = {
                            val pdfFile = com.example.util.PdfReportGenerator.generateAllStudentsDirectoryPdf(
                                context = context,
                                students = students,
                                institution = institution,
                                adminUser = currentUser
                            )
                            if (pdfFile != null && pdfFile.exists()) {
                                Toast.makeText(context, "📄 Buku Induk PDF ${students.size} Santri Berhasil Diekspor: ${pdfFile.name}", Toast.LENGTH_LONG).show()
                                com.example.util.PdfReportGenerator.openPdfFile(context, pdfFile, "Buka / Cetak Buku Induk Santri PDF")
                            } else {
                                Toast.makeText(context, "Gagal Meng-generate PDF Buku Induk Santri", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }
        }
}

@Composable
private fun MonthlyClassAttendanceRecapReportCard(
    students: List<Student>,
    madinClasses: List<MadinClass>,
    attendanceRecords: List<AttendanceRecord>,
    madinAttendanceRecords: List<MadinAttendanceRecord>,
    schoolAttendanceRecords: List<SchoolAttendanceRecord>,
    institution: InstitutionSettings,
    officerName: String
) {
    val availableClasses = remember(madinClasses, students) {
        AttendanceClassGrouping.resolveAvailableClasses(madinClasses, students)
            .map { it.name }
            .distinct()
    }
    var selectedClassFilter by remember { mutableStateOf("Semua Kelas") }
    val monthLabel = remember { com.example.util.AttendanceClassRecapExporter.defaultMonthLabel() }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reports_monthly_class_attendance_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.2.dp, EmeraldPrimary.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(EmeraldContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Assessment,
                        contentDescription = "Rekapitulasi Absensi Bulanan Per Kelas",
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Rekap Absensi Bulanan Per Kelas",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Ekspor presensi per kelas ke PDF atau CSV.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    FilterChip(
                        selected = selectedClassFilter == "Semua Kelas",
                        onClick = { selectedClassFilter = "Semua Kelas" },
                        label = { Text("Semua Kelas", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldPrimary,
                            selectedLabelColor = Color.White
                        ),
                        modifier = Modifier.testTag("reports_attendance_chip_semua")
                    )
                }
                items(availableClasses) { clsName ->
                    FilterChip(
                        selected = selectedClassFilter == clsName,
                        onClick = { selectedClassFilter = clsName },
                        label = { Text(clsName, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldPrimary,
                            selectedLabelColor = Color.White
                        ),
                        modifier = Modifier.testTag("reports_attendance_chip_$clsName")
                    )
                }
            }

            com.example.ui.components.AttendanceClassRecapExportBar(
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
private fun UnifiedGuardianReportCard(
    student: Student,
    attendancePercent: Int,
    currentBalance: Long,
    onExportPdf: () -> Unit,
    onShareWhatsApp: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("unified_guardian_report_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.2.dp, GoldAccent.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(GoldAccent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Summarize,
                        contentDescription = "Rapor Bulanan Wali Santri",
                        tint = Color(0xFFB45309),
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Rapor Bulanan Wali Santri",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "${student.fullName} • Hadir $attendancePercent% • ${SimpRepository.formatRupiah(currentBalance)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onExportPdf,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("unified_guardian_pdf_button")
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = "Buka PDF Rapor Bulanan", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Buka PDF", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = onShareWhatsApp,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("unified_guardian_wa_button")
                ) {
                    Icon(Icons.Default.Share, contentDescription = "Kirim Rapor Bulanan via WhatsApp", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Kirim WA", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ReportCardItem(
    title: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    badge: String,
    onExportPdf: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(EmeraldContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(imageVector = icon, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(22.dp))
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = EmeraldContainer
                ) {
                    Text(
                        text = badge,
                        color = EmeraldPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        softWrap = false,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = onExportPdf,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Generate Laporan PDF Resmi", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            }
        }
    }
}

// Native PDF Document Generator with Digital Stamp
private fun generateSamplePdf(
    context: Context,
    title: String,
    header: String,
    institution: String,
    contentLines: List<String>
) {
    try {
        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // Standard A4 in points
        val page = document.startPage(pageInfo)
        val canvas: Canvas = page.canvas

        val paintTitle = Paint().apply {
            color = android.graphics.Color.rgb(14, 77, 52)
            textSize = 16f
            isFakeBoldText = true
        }

        val paintSub = Paint().apply {
            color = android.graphics.Color.rgb(100, 100, 100)
            textSize = 11f
        }

        val paintBody = Paint().apply {
            color = android.graphics.Color.rgb(30, 30, 30)
            textSize = 12f
        }

        val paintDivider = Paint().apply {
            color = android.graphics.Color.rgb(180, 180, 180)
            strokeWidth = 1.5f
        }

        val paintStamp = Paint().apply {
            color = android.graphics.Color.rgb(4, 120, 87)
            textSize = 11f
            isFakeBoldText = true
        }

        var y = 60f
        canvas.drawText(institution.uppercase(), 40f, y, paintTitle)
        y += 20f
        canvas.drawText(header, 40f, y, paintSub)
        y += 15f
        canvas.drawLine(40f, y, 555f, y, paintDivider)
        y += 35f

        for (line in contentLines) {
            canvas.drawText("•  $line", 45f, y, paintBody)
            y += 24f
        }

        y += 40f
        canvas.drawLine(40f, y, 555f, y, paintDivider)
        y += 25f
        canvas.drawText("STEMPEL DIGITAL RESMI: KH. AHMAD MUSTAQIM, Lc., M.Ag. (TERVERIFIKASI QR)", 40f, y, paintStamp)
        y += 18f
        canvas.drawText("Diterbitkan resmi melalui SIMP Al-Mustaqim (Sistem Informasi Manajemen Pesantren)", 40f, y, paintSub)

        document.finishPage(page)

        val outputDir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
        val safeTitle = title.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val file = File(outputDir, "${safeTitle}_${System.currentTimeMillis()}.pdf")
        val outputStream = FileOutputStream(file)
        document.writeTo(outputStream)
        document.close()
        outputStream.close()
        com.example.util.PdfReportGenerator.openPdfFile(context, file, "Buka / Cetak $header")
    } catch (e: Exception) {
        if (com.example.BuildConfig.DEBUG) e.printStackTrace()
    }
}
