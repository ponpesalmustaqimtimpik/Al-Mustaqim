package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.*
import com.example.data.repository.SimpRepository
import com.example.ui.theme.*

@Composable
fun StudentProfileDialog(
    student: Student,
    currentUser: UserProfile? = null,
    institution: InstitutionSettings = InstitutionSettings(),
    hafalanRecords: List<HafalanRecord> = emptyList(),
    attendanceRecords: List<AttendanceRecord> = emptyList(),
    madinAttendanceRecords: List<MadinAttendanceRecord> = emptyList(),
    healthRecords: List<HealthRecord> = emptyList(),
    laundryItems: List<LaundryItem> = emptyList(),
    pocketMoneyTransactions: List<PocketMoneyTransaction> = emptyList(),
    isUploadingPhoto: Boolean = false,
    isPendingOfflinePhoto: Boolean = false,
    onUpdatePhoto: (String) -> Unit = {},
    onUpdateCredentials: (
        studentUsername: String,
        studentPassword: String,
        guardianUsername: String,
        guardianPassword: String
    ) -> Unit = { _, _, _, _ -> },
    onUpdateStudent: (Student) -> Unit = {},
    onTakeScheduledDebtAction: ((Student) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var selectedProfileTab by remember { mutableIntStateOf(0) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val profileTabs = listOf("E-KTS & Biodata", "Progress Tahfidz", "UKS & Kesehatan", "Laundry")

    val studentHafalan = remember(student.id, hafalanRecords) {
        hafalanRecords.filter { it.studentId == student.id }
    }
    val studentHealthRecords = remember(student.id, healthRecords) {
        healthRecords.filter { it.studentId == student.id }
    }
    val studentLaundryItems = remember(student.id, laundryItems) {
        laundryItems.filter { it.studentId == student.id }
    }
    val scheduledDebtSummary = remember(student.id, pocketMoneyTransactions) {
        computeStudentScheduledDeductionDebt(student.id, pocketMoneyTransactions)
    }
    val canSeeScheduledDebtAlert = currentUser == null || currentUser.role.canManageFinance

    val headerMediaPicker = rememberUnifiedMediaPicker(
        filePrefix = "santri_${student.id}",
        persistToInternalStorage = true,
        onPhotoSelected = { uri -> onUpdatePhoto(uri.toString()) }
    )

    if (headerMediaPicker.isChooserVisible) {
        UnifiedPhotoPickerDialog(
            title = "Foto Profil ${student.nickName.ifBlank { student.fullName }}",
            onDismiss = { headerMediaPicker.dismissChooser() },
            onPickCamera = { headerMediaPicker.launchCamera() },
            onPickGallery = { headerMediaPicker.launchGallery() }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.94f)
                .testTag("student_profile_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
            ) {
                // Profile Header Card
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clickable(enabled = !isUploadingPhoto) { headerMediaPicker.showSourceChooser() }
                                .testTag("profile_dialog_avatar_camera_box"),
                            contentAlignment = Alignment.BottomEnd
                        ) {
                            SantriAvatarImage(
                                photoUri = student.photoUri,
                                fallbackInitials = student.nickName.take(1).uppercase(),
                                gender = student.gender,
                                size = 50.dp,
                                shape = CircleShape,
                                fontSize = 20.sp,
                                borderColor = if (student.gender == Gender.PUTRA) EmeraldPrimary else GenZPink
                            )
                            if (isUploadingPhoto) {
                                Box(
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f))
                                        .testTag("profile_dialog_avatar_spinner"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        color = Color.White,
                                        strokeWidth = 2.5.dp
                                    )
                                }
                            } else {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isPendingOfflinePhoto) Color(0xFFD97706) else if (student.gender == Gender.PUTRA) EmeraldPrimary else GenZPink,
                                    contentColor = Color.White,
                                    modifier = Modifier.size(20.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isPendingOfflinePhoto) Icons.Default.CloudOff else Icons.Default.CameraAlt,
                                            contentDescription = "Ambil Foto Profil",
                                            modifier = Modifier.size(11.dp)
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = student.fullName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = StatusSuccessContainer
                                ) {
                                    Text(
                                        text = if (student.isBoarding) "Mukim" else "Non-Mukim",
                                        color = StatusSuccess,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        softWrap = false,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "NIS: ${student.nis} · ${student.className} · ${student.roomName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            val pdf = com.example.util.PdfReportGenerator.generateStudentAcademicReportPdf(
                                context = context,
                                student = student,
                                hafalanList = studentHafalan,
                                attendanceList = emptyList(),
                                activityScore = com.example.data.model.StudentActivityScore(
                                    studentId = student.id,
                                    studentName = student.fullName,
                                    nis = student.nis,
                                    className = student.className,
                                    roomName = student.roomName,
                                    totalScore = 85.0
                                )
                            )
                            if (pdf != null) {
                                android.widget.Toast.makeText(context, "📄 E-Rapor PDF Berhasil Dibuat: ${pdf.name}", android.widget.Toast.LENGTH_LONG).show()
                                com.example.util.PdfReportGenerator.openPdfFile(context, pdf, "Buka / Cetak E-Rapor PDF")
                            } else {
                                android.widget.Toast.makeText(context, "Gagal Membuat E-Rapor PDF", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.testTag("print_raport_pdf_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PictureAsPdf,
                            contentDescription = "Cetak E-Rapor PDF",
                            tint = EmeraldPrimary
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_student_profile_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup")
                    }
                }

                if (canSeeScheduledDebtAlert && scheduledDebtSummary.hasDebt) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = StatusError,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_dialog_scheduled_debt_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WarningAmber,
                                    contentDescription = "Indikator Tunggakan Potongan Terjadwal",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Tunggakan Potongan Terjadwal (${scheduledDebtSummary.pendingCount}x)",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = SimpRepository.formatRupiah(scheduledDebtSummary.totalAmount),
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Black,
                                softWrap = false,
                                maxLines = 1
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Profile Navigation Tabs
                TabRow(
                    selectedTabIndex = selectedProfileTab,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = EmeraldPrimary
                ) {
                    profileTabs.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedProfileTab == index,
                            onClick = { selectedProfileTab = index },
                            text = {
                                Text(
                                    text = title,
                                    fontWeight = if (selectedProfileTab == index) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 11.sp
                                )
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Tab Content
                when (selectedProfileTab) {
                    0 -> {
                        // Tab 0: Digital 3D E-KTS Flip Card & Biodata
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (canSeeScheduledDebtAlert && scheduledDebtSummary.hasDebt) {
                                ScheduledDeductionDebtActionCard(
                                    student = student,
                                    summary = scheduledDebtSummary,
                                    onTakeAction = onTakeScheduledDebtAction
                                )
                            }
                            val institutionSettings by com.example.data.repository.SimpRepository.getInstance().institution.collectAsState()
                            val activeInstitution = if (institution.institutionName.isNotBlank()) institution else institutionSettings
                            val studentWalletBalance = remember(student.id, pocketMoneyTransactions) {
                                val stTx = pocketMoneyTransactions.filter { it.studentId == student.id && !it.isArchivedDepleted }
                                val totIn = stTx.filter { it.type == PocketMoneyType.IN }.sumOf { it.amount }
                                val totOut = stTx.filter { it.type == PocketMoneyType.OUT }.sumOf { it.amount }
                                (totIn - totOut).coerceAtLeast(0L)
                            }
                            val studentAttendancePct = remember(student.id, attendanceRecords, madinAttendanceRecords) {
                                val combined = attendanceRecords.filter { it.studentId == student.id }.map { it.status } +
                                    madinAttendanceRecords.filter { it.studentId == student.id }.map { it.status }
                                if (combined.isEmpty()) 100 else {
                                    ((combined.count { it == AttendanceStatus.HADIR || it == AttendanceStatus.TERLAMBAT } * 100f) / combined.size)
                                        .toInt().coerceIn(0, 100)
                                }
                            }
                            DigitalKtsFlipCard(
                                student = student,
                                institution = activeInstitution
                            )
                            val canCreateRapor = currentUser?.role?.canCreateAndManageRapor == true
                            if (canCreateRapor) {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_unified_guardian_report_card"),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = EmeraldContainer.copy(alpha = 0.45f)),
                                border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.6f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "LAPORAN TERPADU WALI (BULAN BERJALAN)",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 11.sp,
                                        color = EmeraldPrimary
                                    )
                                    Text(
                                        text = "Presensi + Tahfidz + Mutasi Uang Saku (${SimpRepository.formatRupiah(studentWalletBalance)}) dalam 1 PDF.",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                val pdf = com.example.util.PdfReportGenerator.generateUnifiedGuardianReportPdf(
                                                    context = context,
                                                    student = student,
                                                    attendanceList = attendanceRecords,
                                                    madinAttendanceList = madinAttendanceRecords,
                                                    hafalanList = studentHafalan,
                                                    pocketMoneyTransactions = pocketMoneyTransactions,
                                                    currentBalance = studentWalletBalance,
                                                    currentDebt = scheduledDebtSummary.totalAmount,
                                                    institution = activeInstitution
                                                )
                                                if (pdf != null) {
                                                    com.example.util.PdfReportGenerator.openPdfFile(context, pdf, "Laporan Terpadu Wali Santri")
                                                } else {
                                                    android.widget.Toast.makeText(context, "Gagal membuat PDF laporan terpadu", android.widget.Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .minimumInteractiveComponentSize()
                                                .testTag("profile_unified_guardian_pdf_button")
                                        ) {
                                            Icon(Icons.Default.PictureAsPdf, contentDescription = "Cetak Laporan Terpadu PDF", modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("PDF Terpadu", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Button(
                                            onClick = {
                                                val pdf = com.example.util.PdfReportGenerator.generateUnifiedGuardianReportPdf(
                                                    context = context,
                                                    student = student,
                                                    attendanceList = attendanceRecords,
                                                    madinAttendanceList = madinAttendanceRecords,
                                                    hafalanList = studentHafalan,
                                                    pocketMoneyTransactions = pocketMoneyTransactions,
                                                    currentBalance = studentWalletBalance,
                                                    currentDebt = scheduledDebtSummary.totalAmount,
                                                    institution = activeInstitution
                                                )
                                                com.example.util.PdfReportGenerator.shareUnifiedGuardianReportViaWhatsApp(
                                                    context = context,
                                                    student = student,
                                                    pdfFile = pdf,
                                                    attendancePercent = studentAttendancePct,
                                                    currentBalance = studentWalletBalance,
                                                    institution = activeInstitution
                                                )
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .minimumInteractiveComponentSize()
                                                .testTag("profile_unified_guardian_wa_button")
                                        ) {
                                            Icon(Icons.Default.Share, contentDescription = "Kirim Laporan Terpadu ke WA", modifier = Modifier.size(14.dp), tint = Color.White)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Kirim WA", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                        }
                                    }
                                }
                            }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            UnifiedPhotoPickerCard(
                                photoUri = student.photoUri,
                                studentName = student.fullName,
                                gender = student.gender,
                                photoFilePrefix = "santri_${student.id}",
                                isUploadingPhoto = isUploadingPhoto,
                                isPendingOfflineSync = isPendingOfflinePhoto,
                                onPhotoUriChanged = { newUri ->
                                    onUpdatePhoto(newUri)
                                }
                            )
                            if (currentUser != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                SuperAdminStudentBiodataEditorCard(
                                    student = student,
                                    currentUser = currentUser,
                                    onSaveStudent = onUpdateStudent
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                StudentGuardianCredentialSectionCard(
                                    student = student,
                                    currentUser = currentUser,
                                    onSaveCredentials = onUpdateCredentials
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Identitas Santri:",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            DetailRow("Nama Lengkap", student.fullName)
                            DetailRow("Nama Panggilan", student.nickName)
                            DetailRow("NISN", "${student.nis} / ${student.nisn}")
                            DetailRow("Jenis Kelamin", student.gender.label)
                            DetailRow("Tempat, Tanggal Lahir", student.birthPlaceDate)
                            DetailRow("Alamat Asal", student.address)
                            DetailRow("Kelas & Kamar", "${student.className} · ${student.roomName}")
                            DetailRow("Kelompok Halaqah", student.halaqahGroup)
                            DetailRow("Wali Santri", "${student.guardianName} (${student.guardianRelation})")
                            DetailRow("Kontak Wali Santri", student.guardianPhone)
                            DetailRow("Tahun Masuk", student.entryYear)
                            DetailRow("Infak Operasional Sekolah", "${SimpRepository.formatRupiah(student.schoolInfaqAmount)} / bulan")
                            DetailRow("Pencapaian Hafalan", "${student.currentJuz} dari 7 Juz")
                            DetailRow(
                                "Status Foto Profil",
                                when {
                                    isUploadingPhoto -> "Mengunggah ke Cloud..."
                                    isPendingOfflinePhoto -> "Tersimpan Lokal (Menunggu Koneksi)"
                                    student.photoUri.startsWith("https://", ignoreCase = true) ||
                                        student.photoUri.startsWith("http://", ignoreCase = true) -> "Tersinkron ke Cloud"
                                    student.photoUri.isNotBlank() -> "Tersimpan Lokal"
                                    else -> "Belum Ada Foto"
                                }
                            )
                        }
                    }

                    1 -> {
                        // Tab 1: Hafalan Al-Qur'an Progress Tracker
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HafalanProgressChart(student = student)

                            if (currentUser?.role?.canCreateAndManageRapor == true) {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cetak_raport_tahfidz_profile_card"),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = EmeraldContainer.copy(alpha = 0.5f)),
                                border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("RAPORT MUTABA'AH TAHFIDZ 7 JUZ", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = EmeraldPrimary)
                                    Text("Dokumen PDF matriks 7 Juz & catatan musyrif.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                val pdf = com.example.util.PdfReportGenerator.generateTahfidzReportPdf(
                                                    context = context,
                                                    student = student,
                                                    hafalanList = studentHafalan
                                                )
                                                if (pdf != null) {
                                                    android.widget.Toast.makeText(context, "📄 Raport Tahfidz 7 Juz Berhasil Dibuat: ${pdf.name}", android.widget.Toast.LENGTH_LONG).show()
                                                    com.example.util.PdfReportGenerator.openPdfFile(context, pdf, "Buka / Cetak Raport Tahfidz PDF")
                                                } else {
                                                    android.widget.Toast.makeText(context, "Gagal Membuat Raport Tahfidz PDF", android.widget.Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Cetak Raport PDF", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }

                                        Button(
                                            onClick = {
                                                val pdf = com.example.util.PdfReportGenerator.generateTahfidzReportPdf(
                                                    context = context,
                                                    student = student,
                                                    hafalanList = studentHafalan
                                                )
                                                com.example.util.PdfReportGenerator.shareTahfidzReportViaWhatsApp(context, student, pdf)
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.White)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Kirim WA", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                        }
                                    }
                                }
                            }
                            }
                        }
                    }

                    2 -> {
                        // Tab 2: UKS & Rekam Medis Kesehatan Santri (Real Data)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val latestHealth = studentHealthRecords.firstOrNull()
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.LocalHospital, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(20.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Status Kesehatan UKS (${studentHealthRecords.size})", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        }
                                        val statusLabel = latestHealth?.status?.label ?: "SEHAT"
                                        val statusColor = latestHealth?.let { Color(it.status.colorHex) } ?: StatusSuccess
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = statusColor.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = statusLabel.uppercase(),
                                                color = statusColor,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (studentHealthRecords.isEmpty()) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = StatusSuccess, modifier = Modifier.size(18.dp))
                                            Text(
                                                text = "Sehat / Belum ada riwayat perawatan UKS",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = StatusSuccess
                                            )
                                        }
                                    }
                                }
                            }

                            studentHealthRecords.forEach { rec ->
                                val recColor = Color(rec.status.colorHex)
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, recColor.copy(alpha = 0.35f))
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = rec.admissionDate,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = recColor.copy(alpha = 0.14f)
                                            ) {
                                                Text(
                                                    text = rec.status.label,
                                                    color = recColor,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                                        DetailRow("Keluhan Utama", rec.complaint)
                                        DetailRow("Suhu Tubuh", "${rec.temperature} °C")
                                        if (rec.diagnosis.isNotBlank()) DetailRow("Diagnosis", rec.diagnosis)
                                        if (rec.treatment.isNotBlank()) DetailRow("Tindakan / Obat", rec.treatment)
                                        DetailRow("Bed / Lokasi", rec.bedNumber)
                                        DetailRow("Petugas UKS", rec.nurseName)
                                        if (rec.notes.isNotBlank()) DetailRow("Catatan", rec.notes)
                                    }
                                }
                            }
                        }
                    }

                    3 -> {
                        // Tab 3: Status Laundry Santri (Real Data)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (studentLaundryItems.isEmpty()) {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.LocalLaundryService, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(20.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Layanan Laundry", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        }
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        Text(
                                            text = "Belum ada riwayat antrian atau cucian laundry untuk santri ini.",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            } else {
                                studentLaundryItems.forEach { item ->
                                    val badgeColor = when (item.status) {
                                        LaundryStatus.ANTRIAN -> Color(0xFFF57C00)
                                        LaundryStatus.PROSES -> DanaBlue
                                        LaundryStatus.SIAP_DIAMBIL -> EmeraldPrimary
                                        LaundryStatus.SELESAI -> StatusSuccess
                                    }
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f))
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(Icons.Default.LocalLaundryService, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text("Kantong ${item.bagCode}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                }
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = badgeColor.copy(alpha = 0.14f)
                                                ) {
                                                    Text(
                                                        text = item.status.title.uppercase(),
                                                        color = badgeColor,
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                            DetailRow("Kode Kantong", item.bagCode)
                                            DetailRow("Berat Cucian", "${item.weightKg} kg")
                                            DetailRow("Rincian Pakaian", item.itemDetails)
                                            DetailRow("Tanggal Masuk", item.receivedDate)
                                            DetailRow("Estimasi Selesai", item.estimatedFinishedDate)
                                            DetailRow("Petugas", item.updatedBy)
                                            if (item.notes.isNotBlank()) DetailRow("Catatan", item.notes)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Text("Tutup Profil", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SuperAdminStudentBiodataEditorCard(
    student: Student,
    currentUser: UserProfile,
    onSaveStudent: (Student) -> Unit
) {
    var isEditing by remember { mutableStateOf(false) }
    var editFullName by remember(student) { mutableStateOf(student.fullName) }
    var editNickName by remember(student) { mutableStateOf(student.nickName) }
    var editNis by remember(student) { mutableStateOf(student.nis) }
    var editNisn by remember(student) { mutableStateOf(student.nisn) }
    var editClassName by remember(student) { mutableStateOf(student.className) }
    var editRoomName by remember(student) { mutableStateOf(student.roomName) }
    var editHalaqahGroup by remember(student) { mutableStateOf(student.halaqahGroup) }
    var editBirthPlaceDate by remember(student) { mutableStateOf(student.birthPlaceDate) }
    var editAddress by remember(student) { mutableStateOf(student.address) }
    var editGuardianName by remember(student) { mutableStateOf(student.guardianName) }
    var editGuardianPhone by remember(student) { mutableStateOf(student.guardianPhone) }
    var editGuardianRelation by remember(student) { mutableStateOf(student.guardianRelation) }
    var editSchoolInfaqOption by remember(student) {
        mutableStateOf(
            SchoolInfaqOption.standardPresets.firstOrNull { it.amount == student.schoolInfaqAmount }
                ?: SchoolInfaqOption.INFAQ_100K
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, if (currentUser.role.canEditStudentBiodata) GenZIndigoPrimary else MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (currentUser.role.canEditStudentBiodata) Icons.Default.EditNote else Icons.Default.Lock,
                        contentDescription = null,
                        tint = if (currentUser.role.canEditStudentBiodata) GenZIndigoPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (currentUser.role.canEditStudentBiodata) "Edit Biodata Santri" else "Akses Edit Biodata Santri",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = if (currentUser.role.canEditStudentBiodata) GenZIndigoPrimary else MaterialTheme.colorScheme.onSurface
                    )
                }

                if (currentUser.role.canEditStudentBiodata) {
                    IconButton(onClick = { isEditing = !isEditing }) {
                        Icon(
                            imageVector = if (isEditing) Icons.Default.ExpandLess else Icons.Default.Edit,
                            contentDescription = "Edit Biodata",
                            tint = GenZIndigoPrimary
                        )
                    }
                }
            }

            if (!currentUser.role.canEditStudentBiodata) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Text(
                        text = "🔒 Biodata Santri Dikunci: Hanya Super Admin, Admin, dan Bendahara yang berwenang",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            } else if (isEditing) {
                OutlinedTextField(
                    value = editFullName,
                    onValueChange = { editFullName = it },
                    label = { Text("Nama Lengkap") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editNickName,
                        onValueChange = { editNickName = it },
                        label = { Text("Nama Panggilan") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = editNis,
                        onValueChange = { editNis = it },
                        label = { Text("NIS") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editNisn,
                        onValueChange = { editNisn = it },
                        label = { Text("NISN") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = editClassName,
                        onValueChange = { editClassName = it },
                        label = { Text("Kelas Madin") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("Kelas 1 Ula A", "Kelas 1 Ula B", "Kelas 2 Wustho A", "Kelas 2 Wustho B", "Kelas 3 'Ulya", "Kelas 4 Al-Jami'ah")) { mCls ->
                        FilterChip(
                            selected = editClassName.contains(mCls.replace("Kelas ", "").trim(), ignoreCase = true),
                            onClick = { editClassName = mCls },
                            label = { Text(mCls, fontSize = 10.sp) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editRoomName,
                        onValueChange = { editRoomName = it },
                        label = { Text("Kamar Asrama") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = editHalaqahGroup,
                        onValueChange = { editHalaqahGroup = it },
                        label = { Text("Kelompok Halaqah") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = editBirthPlaceDate,
                    onValueChange = { editBirthPlaceDate = it },
                    label = { Text("Tempat, Tanggal Lahir") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = editAddress,
                    onValueChange = { editAddress = it },
                    label = { Text("Alamat Asal") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editGuardianName,
                        onValueChange = { editGuardianName = it },
                        label = { Text("Nama Wali") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = editGuardianPhone,
                        onValueChange = { editGuardianPhone = it },
                        label = { Text("HP Wali") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Infak Operasional Sekolah (${SimpRepository.formatRupiah(editSchoolInfaqOption.amount ?: student.schoolInfaqAmount)} / bulan):",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SchoolInfaqOptionSelector(
                        selectedOption = editSchoolInfaqOption,
                        onOptionSelected = { editSchoolInfaqOption = it },
                        includeCustomOption = false,
                        accentColor = GenZIndigoPrimary,
                        tagPrefix = "edit_student_school_infaq"
                    )
                }

                Button(
                    onClick = {
                        val updated = student.copy(
                            fullName = editFullName,
                            nickName = editNickName,
                            nis = editNis,
                            nisn = editNisn,
                            className = editClassName,
                            roomName = editRoomName,
                            halaqahGroup = editHalaqahGroup,
                            birthPlaceDate = editBirthPlaceDate,
                            address = editAddress,
                            guardianName = editGuardianName,
                            guardianPhone = editGuardianPhone,
                            guardianRelation = editGuardianRelation,
                            schoolInfaqAmount = editSchoolInfaqOption.amount ?: student.schoolInfaqAmount
                        )
                        onSaveStudent(updated)
                        isEditing = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = GenZIndigoPrimary),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Simpan Perubahan Biodata Santri", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.42f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            modifier = Modifier.weight(0.58f)
        )
    }
}

@Composable
private fun ScheduledDeductionDebtActionCard(
    student: Student,
    summary: ScheduledDeductionDebtSummary,
    onTakeAction: ((Student) -> Unit)?
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("profile_dialog_scheduled_debt_action_card"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = StatusErrorContainer.copy(alpha = 0.28f)),
        border = BorderStroke(1.4.dp, StatusError)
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
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = StatusError
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = "Peringatan Tunggakan Potongan Terjadwal",
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "TUNGGAKAN POTONGAN TERJADWAL",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            softWrap = false,
                            maxLines = 1
                        )
                    }
                }
                Text(
                    text = SimpRepository.formatRupiah(summary.totalAmount),
                    color = StatusError,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black,
                    softWrap = false,
                    maxLines = 1
                )
            }

            Text(
                text = "Santri memiliki ${summary.pendingCount} potongan rutin tertunda (${summary.schemeLabels.joinToString(", ")}). Akan lunas otomatis saat top-up uang saku terverifikasi.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            summary.pendingTransactions.take(3).forEach { trx ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    border = BorderStroke(0.8.dp, StatusError.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = resolveScheduledSchemeShortLabel(trx),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Jadwal: ${trx.date}",
                                fontSize = 9.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = SimpRepository.formatRupiah(trx.remainingDebt),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = StatusError,
                            softWrap = false,
                            maxLines = 1
                        )
                    }
                }
            }

            if (summary.pendingTransactions.size > 3) {
                Text(
                    text = "+${summary.pendingTransactions.size - 3} jadwal tertunda lainnya",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = StatusError
                )
            }

            if (onTakeAction != null) {
                Button(
                    onClick = { onTakeAction(student) },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("profile_dialog_take_debt_action_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Payments,
                        contentDescription = "Tindak Lanjuti Tunggakan",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Tindak Lanjuti di Uang Saku",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
