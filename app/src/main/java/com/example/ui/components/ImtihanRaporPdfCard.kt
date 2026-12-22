package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.*
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.util.ImtihanAttendanceBreakdown
import com.example.util.ImtihanManualOverride
import com.example.util.ImtihanReportPdfGenerator
import com.example.util.ImtihanStudentSummary
import com.example.util.ImtihanSubjectRow
import com.example.util.PdfReportGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private data class EditableImtihanRowState(
    val kitabId: String,
    val fan: String,
    val kitabTitle: String,
    val teacherName: String,
    val dailyText: String,
    val examText: String,
    val notes: String
)

/**
 * Dialog Rapor Imtihan PDF per santri dengan input nilai manual, rekap otomatis absensi Jamaah & Madin,
 * catatan wali kelas, buka PDF, cetak, dan kirim WhatsApp wali.
 */
@Composable
fun ImtihanRaporPdfActionDialog(
    currentUser: UserProfile,
    student: Student,
    allStudents: List<Student>,
    madinScores: List<MadinScoreRecord>,
    masterKitabs: List<MasterKitab>,
    madinClassConfigs: List<MadinClassConfig>,
    attendanceRecords: List<AttendanceRecord>,
    madinAttendanceRecords: List<MadinAttendanceRecord>,
    disciplineViolations: List<DisciplineViolationItem>,
    institution: InstitutionSettings,
    onSaveBatchMadinScores: ((List<MadinScoreRecord>) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val canCreateRapor = currentUser.role.canCreateAndManageRapor
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isBusy by remember { mutableStateOf(false) }

    val imtihanSchedule = remember(context) { WaMessageTemplateStore.getImtihanSchedule(context) }
    val baseSummary = remember(
        student.id, allStudents, madinScores, masterKitabs, madinClassConfigs,
        attendanceRecords, madinAttendanceRecords, disciplineViolations, imtihanSchedule
    ) {
        ImtihanReportPdfGenerator.buildStudentImtihanSummary(
            student = student,
            allStudents = allStudents,
            allMadinScores = madinScores,
            masterKitabs = masterKitabs,
            madinClassConfigs = madinClassConfigs,
            attendanceRecords = attendanceRecords,
            madinAttendanceRecords = madinAttendanceRecords,
            disciplineViolations = disciplineViolations,
            imtihanSchedule = imtihanSchedule
        )
    }

    val editRows = remember(student.id, baseSummary.rows) {
        mutableStateListOf<EditableImtihanRowState>().apply {
            baseSummary.rows.forEach { r ->
                add(
                    EditableImtihanRowState(
                        kitabId = r.kitabId,
                        fan = r.fan,
                        kitabTitle = r.kitabTitle,
                        teacherName = r.teacherName,
                        dailyText = r.dailyScore?.toString() ?: "",
                        examText = r.examScore?.toString() ?: "",
                        notes = r.notes
                    )
                )
            }
        }
    }

    var semesterText by remember(student.id, baseSummary.semester) { mutableStateOf(baseSummary.semester) }
    var academicYearText by remember(student.id, baseSummary.academicYear) { mutableStateOf(baseSummary.academicYear) }
    var waliKelasText by remember(student.id, baseSummary.waliKelas) { mutableStateOf(baseSummary.waliKelas) }
    var manualRankText by remember(student.id) { mutableStateOf("") }
    var teacherNoteText by remember(student.id, baseSummary.teacherNote) { mutableStateOf(baseSummary.teacherNote) }

    var showAttendanceEdit by remember(student.id) { mutableStateOf(false) }
    var jHadir by remember(student.id, baseSummary.attendance.jamaah) { mutableStateOf(baseSummary.attendance.jamaah.hadir.toString()) }
    var jSakit by remember(student.id, baseSummary.attendance.jamaah) { mutableStateOf(baseSummary.attendance.jamaah.sakit.toString()) }
    var jIzin by remember(student.id, baseSummary.attendance.jamaah) { mutableStateOf(baseSummary.attendance.jamaah.izin.toString()) }
    var jAlpa by remember(student.id, baseSummary.attendance.jamaah) { mutableStateOf(baseSummary.attendance.jamaah.alpa.toString()) }

    var mHadir by remember(student.id, baseSummary.attendance.madin) { mutableStateOf(baseSummary.attendance.madin.hadir.toString()) }
    var mSakit by remember(student.id, baseSummary.attendance.madin) { mutableStateOf(baseSummary.attendance.madin.sakit.toString()) }
    var mIzin by remember(student.id, baseSummary.attendance.madin) { mutableStateOf(baseSummary.attendance.madin.izin.toString()) }
    var mAlpa by remember(student.id, baseSummary.attendance.madin) { mutableStateOf(baseSummary.attendance.madin.alpa.toString()) }

    var showAddKitab by remember { mutableStateOf(false) }
    var newFan by remember { mutableStateOf("Fiqih") }
    var newKitabTitle by remember { mutableStateOf("") }
    var newDailyText by remember { mutableStateOf("") }
    var newExamText by remember { mutableStateOf("") }

    val customRowsSnapshot: List<ImtihanSubjectRow> = editRows.mapIndexed { idx, row ->
        val d = row.dailyText.toIntOrNull()?.coerceIn(0, 100)
        val e = row.examText.toIntOrNull()?.coerceIn(0, 100)
        val f = if (d != null && e != null) ImtihanReportPdfGenerator.calculateFinalScore(d, e) else null
        ImtihanSubjectRow(
            no = idx + 1,
            fan = row.fan,
            kitabTitle = row.kitabTitle,
            teacherName = row.teacherName,
            dailyScore = d,
            examScore = e,
            finalScore = f,
            predikat = f?.let { ImtihanReportPdfGenerator.resolveImtihanPredicate(it) } ?: "Belum Dinilai",
            notes = row.notes,
            kitabId = row.kitabId
        )
    }

    val jamaahOverride = if (showAttendanceEdit) {
        ImtihanAttendanceBreakdown(
            hadir = jHadir.toIntOrNull()?.coerceAtLeast(0) ?: baseSummary.attendance.jamaah.hadir,
            sakit = jSakit.toIntOrNull()?.coerceAtLeast(0) ?: baseSummary.attendance.jamaah.sakit,
            izin = jIzin.toIntOrNull()?.coerceAtLeast(0) ?: baseSummary.attendance.jamaah.izin,
            alpa = jAlpa.toIntOrNull()?.coerceAtLeast(0) ?: baseSummary.attendance.jamaah.alpa
        )
    } else null

    val madinOverride = if (showAttendanceEdit) {
        ImtihanAttendanceBreakdown(
            hadir = mHadir.toIntOrNull()?.coerceAtLeast(0) ?: baseSummary.attendance.madin.hadir,
            sakit = mSakit.toIntOrNull()?.coerceAtLeast(0) ?: baseSummary.attendance.madin.sakit,
            izin = mIzin.toIntOrNull()?.coerceAtLeast(0) ?: baseSummary.attendance.madin.izin,
            alpa = mAlpa.toIntOrNull()?.coerceAtLeast(0) ?: baseSummary.attendance.madin.alpa
        )
    } else null

    val manualOverride = ImtihanManualOverride(
        semester = semesterText.trim().takeIf { it.isNotBlank() },
        academicYear = academicYearText.trim().takeIf { it.isNotBlank() },
        waliKelas = waliKelasText.trim().takeIf { it.isNotBlank() },
        teacherNote = teacherNoteText.trim().takeIf { it.isNotBlank() },
        manualRankInClass = manualRankText.toIntOrNull()?.takeIf { it > 0 },
        customRows = customRowsSnapshot,
        jamaahAttendance = jamaahOverride,
        madinAttendance = madinOverride
    )

    val liveSummary: ImtihanStudentSummary = ImtihanReportPdfGenerator.buildStudentImtihanSummary(
        student = student,
        allStudents = allStudents,
        allMadinScores = madinScores,
        masterKitabs = masterKitabs,
        madinClassConfigs = madinClassConfigs,
        attendanceRecords = attendanceRecords,
        madinAttendanceRecords = madinAttendanceRecords,
        disciplineViolations = disciplineViolations,
        imtihanSchedule = imtihanSchedule,
        manualOverride = manualOverride
    )

    fun persistManualScoresIfProvided(showToast: Boolean) {
        if (!canCreateRapor) return
        val saver = onSaveBatchMadinScores ?: return
        val classCfg = ImtihanReportPdfGenerator.resolveClassConfigForStudent(student, madinClassConfigs)
        val resolvedClassId = classCfg?.id ?: student.classId.ifBlank { "cls_madin" }
        val resolvedClassName = classCfg?.className ?: student.className.ifBlank { "Madrasah Diniyah" }
        val recordsToSave = editRows.mapIndexedNotNull { idx, row ->
            val d = row.dailyText.toIntOrNull()?.coerceIn(0, 100)
            val e = row.examText.toIntOrNull()?.coerceIn(0, 100)
            if (d == null || e == null) return@mapIndexedNotNull null
            val kId = row.kitabId.ifBlank {
                "manual_${idx}_${row.kitabTitle.trim().lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_")}"
            }
            MadinScoreRecord(
                id = "mds_${student.id}_$kId",
                studentId = student.id,
                studentName = student.fullName,
                studentNis = student.nis,
                classId = resolvedClassId,
                className = resolvedClassName,
                kitabId = kId,
                kitabTitle = row.kitabTitle,
                kitabCategory = row.fan.ifBlank { "Diniyah" },
                teacherName = row.teacherName.ifBlank { waliKelasText.ifBlank { "Wali Kelas Madin" } },
                dailyScore = d,
                examScore = e,
                semester = semesterText.ifBlank { "Semester 1" },
                academicYear = academicYearText.ifBlank { "2026/2027" },
                notes = teacherNoteText.ifBlank { row.notes },
                recordedBy = waliKelasText.ifBlank { "Wali Kelas Madin" }
            )
        }
        if (recordsToSave.isNotEmpty()) {
            saver(recordsToSave)
            if (showToast) {
                Toast.makeText(context, "${recordsToSave.size} nilai kitab disimpan", Toast.LENGTH_SHORT).show()
            }
        } else if (showToast) {
            Toast.makeText(context, "Isi nilai Harian & Imtihan terlebih dahulu", Toast.LENGTH_SHORT).show()
        }
    }

    fun runAction(mode: String) {
        if (!canCreateRapor || isBusy) return
        isBusy = true
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                PdfReportGenerator.generateStudentImtihanReportPdf(
                    context = context,
                    student = student,
                    allStudents = allStudents,
                    allMadinScores = madinScores,
                    masterKitabs = masterKitabs,
                    madinClassConfigs = madinClassConfigs,
                    attendanceRecords = attendanceRecords,
                    madinAttendanceRecords = madinAttendanceRecords,
                    disciplineViolations = disciplineViolations,
                    institution = institution,
                    manualOverride = manualOverride
                )
            }
            isBusy = false
            if (file == null || !file.exists()) {
                Toast.makeText(context, "Gagal membuat Rapor Imtihan PDF", Toast.LENGTH_SHORT).show()
                return@launch
            }
            when (mode) {
                "open" -> PdfReportGenerator.openPdfFile(context, file, "Rapor Imtihan ${student.fullName}")
                "print" -> {
                    val ok = PdfReportGenerator.printPdfFile(context, file, "Rapor_Imtihan_${student.nis}")
                    if (!ok) {
                        Toast.makeText(context, "Layanan cetak Android tidak tersedia", Toast.LENGTH_SHORT).show()
                    }
                }
                "wa" -> PdfReportGenerator.shareImtihanReportViaWhatsApp(
                    context = context,
                    summary = liveSummary,
                    pdfFile = file,
                    institution = institution
                )
            }
        }
    }

    val avgText = if (liveSummary.scoredSubjectCount > 0) {
        String.format(Locale.US, "%.1f", liveSummary.averageScore)
    } else {
        "-"
    }
    val rankText = if (liveSummary.rankInClass > 0) {
        "#${liveSummary.rankInClass}/${liveSummary.totalStudentsInClass}"
    } else {
        "-"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White)
                        .border(1.dp, GoldAccent.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                        .padding(3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.logo_imtihan),
                        contentDescription = "Logo Imtihan Almustaqim",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Rapor Imtihan & Input Manual",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${student.fullName} • ${liveSummary.className}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        text = {
            if (!canCreateRapor) {
                Text(
                    text = "Hanya Admin Pesantren yang berhak membuat dan menerbitkan rapor.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("imtihan_admin_only_notice")
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 480.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                // Ringkasan Otomatis
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        ImtihanMetricCol("Dinilai", "${liveSummary.scoredSubjectCount}/${liveSummary.rows.size}")
                        ImtihanMetricCol("Rata2", avgText)
                        ImtihanMetricCol("Predikat", liveSummary.overallPredikat.substringBefore(" ("))
                        ImtihanMetricCol("Peringkat", rankText)
                    }
                }

                // Rekap Otomatis Absensi Jamaah, Madin & Takziran
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Absensi & Takziran Otomatis",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(
                                onClick = { showAttendanceEdit = !showAttendanceEdit },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("imtihan_toggle_attendance_edit")
                            ) {
                                Text(if (showAttendanceEdit) "Tutup Edit" else "Sesuaikan", fontSize = 11.sp)
                            }
                        }
                        val att = liveSummary.attendance
                        Text(
                            text = "Jamaah: H ${att.jamaah.hadir} • S ${att.jamaah.sakit} • I ${att.jamaah.izin} • A ${att.jamaah.alpa} (${att.jamaah.presentPercent}%)",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "Madin: H ${att.madin.hadir} • S ${att.madin.sakit} • I ${att.madin.izin} • A ${att.madin.alpa} (${att.madin.presentPercent}%)",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "Takziran: ${if (att.activeTakziranCount == 0) "Tertib" else "${att.activeTakziranCount} aktif"} • ${att.completedTakziranCount} tuntas",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (showAttendanceEdit) {
                            Text("Edit Absensi Jamaah (H/S/I/A)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                CompactNumberField("H", jHadir, { jHadir = it }, Modifier.weight(1f))
                                CompactNumberField("S", jSakit, { jSakit = it }, Modifier.weight(1f))
                                CompactNumberField("I", jIzin, { jIzin = it }, Modifier.weight(1f))
                                CompactNumberField("A", jAlpa, { jAlpa = it }, Modifier.weight(1f))
                            }
                            Text("Edit Absensi Madin (H/S/I/A)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                CompactNumberField("H", mHadir, { mHadir = it }, Modifier.weight(1f))
                                CompactNumberField("S", mSakit, { mSakit = it }, Modifier.weight(1f))
                                CompactNumberField("I", mIzin, { mIzin = it }, Modifier.weight(1f))
                                CompactNumberField("A", mAlpa, { mAlpa = it }, Modifier.weight(1f))
                            }
                        }
                    }
                }

                // Input Manual Nilai Per Kitab
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Nilai Kitab (Harian 40% / Imtihan 60%)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(
                        onClick = { showAddKitab = !showAddKitab },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("imtihan_add_kitab_toggle")
                    ) {
                        Text(if (showAddKitab) "Batal" else "+ Kitab", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (showAddKitab) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = newFan,
                                    onValueChange = { newFan = it },
                                    label = { Text("Fan", fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(0.9f)
                                )
                                OutlinedTextField(
                                    value = newKitabTitle,
                                    onValueChange = { newKitabTitle = it },
                                    label = { Text("Nama Kitab", fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1.4f)
                                        .testTag("imtihan_new_kitab_title")
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CompactNumberField("Harian", newDailyText, { newDailyText = it }, Modifier.weight(1f))
                                CompactNumberField("Imtihan", newExamText, { newExamText = it }, Modifier.weight(1f))
                                Button(
                                    onClick = {
                                        val title = newKitabTitle.trim()
                                        if (title.isBlank()) return@Button
                                        editRows.add(
                                            EditableImtihanRowState(
                                                kitabId = "",
                                                fan = newFan.trim().ifBlank { "Diniyah" },
                                                kitabTitle = title,
                                                teacherName = waliKelasText.ifBlank { "Wali Kelas Madin" },
                                                dailyText = newDailyText.filter { it.isDigit() },
                                                examText = newExamText.filter { it.isDigit() },
                                                notes = ""
                                            )
                                        )
                                        newKitabTitle = ""
                                        newDailyText = ""
                                        newExamText = ""
                                        showAddKitab = false
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("imtihan_confirm_add_kitab")
                                ) {
                                    Text("Tambah", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }

                editRows.forEachIndexed { idx, row ->
                    val d = row.dailyText.toIntOrNull()?.coerceIn(0, 100)
                    val e = row.examText.toIntOrNull()?.coerceIn(0, 100)
                    val f = if (d != null && e != null) ImtihanReportPdfGenerator.calculateFinalScore(d, e) else null
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${idx + 1}. ${row.kitabTitle} (${row.fan})",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = f?.let { "Akhir: $it" } ?: "-",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (f != null) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CompactNumberField(
                                    label = "Harian",
                                    value = row.dailyText,
                                    onChange = { editRows[idx] = row.copy(dailyText = it) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("imtihan_daily_input_$idx")
                                )
                                CompactNumberField(
                                    label = "Imtihan",
                                    value = row.examText,
                                    onChange = { editRows[idx] = row.copy(examText = it) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("imtihan_exam_input_$idx")
                                )
                            }
                        }
                    }
                }

                // Metadata & Catatan Wali Kelas
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = semesterText,
                        onValueChange = { semesterText = it },
                        label = { Text("Semester", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = academicYearText,
                        onValueChange = { academicYearText = it },
                        label = { Text("Tahun Ajaran", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = waliKelasText,
                        onValueChange = { waliKelasText = it },
                        label = { Text("Wali Kelas", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f)
                    )
                    OutlinedTextField(
                        value = manualRankText,
                        onValueChange = { manualRankText = it.filter { ch -> ch.isDigit() }.take(3) },
                        label = { Text("Peringkat", fontSize = 11.sp) },
                        placeholder = { Text("Auto", fontSize = 11.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.7f)
                    )
                }
                OutlinedTextField(
                    value = teacherNoteText,
                    onValueChange = { teacherNoteText = it },
                    label = { Text("Catatan Wali Kelas", fontSize = 11.sp) },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("imtihan_teacher_note_input")
                )

                if (isBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onSaveBatchMadinScores != null) {
                        FilledTonalButton(
                            onClick = { persistManualScoresIfProvided(showToast = true) },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("imtihan_dialog_save_scores"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Save, contentDescription = "Simpan Nilai Manual", modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Simpan Nilai ke Kelas", fontWeight = FontWeight.Bold)
                        }
                    }

                    Button(
                        onClick = { runAction("open") },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("imtihan_dialog_open_pdf"),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = "Buka PDF Rapor Imtihan", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Buka Rapor PDF", fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { runAction("print") },
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("imtihan_dialog_print_pdf"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Print, contentDescription = "Cetak PDF Rapor Imtihan", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Cetak", fontWeight = FontWeight.SemiBold)
                        }

                        OutlinedButton(
                            onClick = { runAction("wa") },
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("imtihan_dialog_share_wa"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Kirim Rapor Imtihan ke WhatsApp", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Kirim WA", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Tutup")
            }
        }
    )
}

@Composable
private fun CompactNumberField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { raw -> onChange(raw.filter { it.isDigit() }.take(3)) },
        label = { Text(label, fontSize = 10.sp) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = modifier
    )
}

/**
 * Kartu tunggal Rapor Imtihan PDF (input manual, absensi Jamaah & Madin otomatis, cetak 1 kelas + leger).
 */
@Composable
fun ImtihanRaporClassSectionCard(
    currentUser: UserProfile,
    selectedStudent: Student?,
    allStudents: List<Student>,
    madinScores: List<MadinScoreRecord>,
    masterKitabs: List<MasterKitab>,
    madinClassConfigs: List<MadinClassConfig>,
    attendanceRecords: List<AttendanceRecord>,
    madinAttendanceRecords: List<MadinAttendanceRecord>,
    disciplineViolations: List<DisciplineViolationItem>,
    institution: InstitutionSettings,
    onSelectStudent: ((Student) -> Unit)? = null,
    onSaveBatchMadinScores: ((List<MadinScoreRecord>) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isExporting by remember { mutableStateOf(false) }
    var showManualDialog by remember { mutableStateOf(false) }

    val canCreateRapor = currentUser.role.canCreateAndManageRapor
    val targetStudent = selectedStudent ?: allStudents.firstOrNull()
    val imtihanSchedule = remember(context) { WaMessageTemplateStore.getImtihanSchedule(context) }

    val summary = remember(
        targetStudent?.id, allStudents, madinScores, masterKitabs, madinClassConfigs,
        attendanceRecords, madinAttendanceRecords, disciplineViolations, imtihanSchedule
    ) {
        targetStudent?.let {
            ImtihanReportPdfGenerator.buildStudentImtihanSummary(
                student = it,
                allStudents = allStudents,
                allMadinScores = madinScores,
                masterKitabs = masterKitabs,
                madinClassConfigs = madinClassConfigs,
                attendanceRecords = attendanceRecords,
                madinAttendanceRecords = madinAttendanceRecords,
                disciplineViolations = disciplineViolations,
                imtihanSchedule = imtihanSchedule
            )
        }
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("imtihan_rapor_pdf_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.7f)),
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.logo_imtihan),
                            contentDescription = "Logo Menu Imtihan",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Rapor Imtihan Madrasah Diniyah",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = imtihanSchedule,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (canCreateRapor && allStudents.isNotEmpty() && onSelectStudent != null) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(allStudents, key = { it.id }) { st ->
                        val isSelected = st.id == targetStudent?.id
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectStudent(st) },
                            label = {
                                Text(
                                    text = st.fullName,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldPrimary,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("imtihan_student_chip_${st.id}")
                        )
                    }
                }
            }

            if (targetStudent != null && summary != null) {
                val avgStr = if (summary.scoredSubjectCount > 0) {
                    String.format(Locale.US, "%.1f", summary.averageScore)
                } else {
                    "-"
                }
                val rankStr = if (summary.rankInClass > 0) {
                    "Peringkat ${summary.rankInClass}/${summary.totalStudentsInClass}"
                } else {
                    "Belum Dinilai"
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${targetStudent.fullName} (${summary.className})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = rankStr,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = GoldAccent
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            ImtihanMetricCol("Dinilai", "${summary.scoredSubjectCount}/${summary.rows.size}")
                            ImtihanMetricCol("Rata2", avgStr)
                            ImtihanMetricCol("Predikat", summary.overallPredikat.substringBefore(" ("))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            ImtihanMetricCol("Jamaah", "${summary.attendance.jamaah.presentPercent}%")
                            ImtihanMetricCol("Madin", "${summary.attendance.madin.presentPercent}%")
                            ImtihanMetricCol(
                                "Takziran",
                                if (summary.attendance.activeTakziranCount == 0) "Tertib" else "${summary.attendance.activeTakziranCount} Aktif"
                            )
                        }
                    }
                }

                if (isExporting) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                if (canCreateRapor) {
                    FilledTonalButton(
                        onClick = { showManualDialog = true },
                        enabled = !isExporting,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("reports_imtihan_manual_input")
                    ) {
                        Icon(Icons.Default.EditNote, contentDescription = "Input Manual Rapor Imtihan", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Input Manual & Catatan Wali Kelas", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (isExporting) return@Button
                                isExporting = true
                                scope.launch {
                                    val file = withContext(Dispatchers.IO) {
                                        PdfReportGenerator.generateStudentImtihanReportPdf(
                                            context = context,
                                            student = targetStudent,
                                            allStudents = allStudents,
                                            allMadinScores = madinScores,
                                            masterKitabs = masterKitabs,
                                            madinClassConfigs = madinClassConfigs,
                                            attendanceRecords = attendanceRecords,
                                            madinAttendanceRecords = madinAttendanceRecords,
                                            disciplineViolations = disciplineViolations,
                                            institution = institution
                                        )
                                    }
                                    isExporting = false
                                    if (file != null && file.exists()) {
                                        PdfReportGenerator.openPdfFile(context, file, "Rapor Imtihan ${targetStudent.fullName}")
                                    } else {
                                        Toast.makeText(context, "Gagal membuat Rapor Imtihan PDF", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            enabled = !isExporting,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .heightIn(min = 48.dp)
                                .testTag("reports_imtihan_open_pdf")
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = "Buka Rapor Imtihan PDF", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Buka PDF", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = {
                                if (isExporting) return@OutlinedButton
                                isExporting = true
                                scope.launch {
                                    val file = withContext(Dispatchers.IO) {
                                        PdfReportGenerator.generateStudentImtihanReportPdf(
                                            context = context,
                                            student = targetStudent,
                                            allStudents = allStudents,
                                            allMadinScores = madinScores,
                                            masterKitabs = masterKitabs,
                                            madinClassConfigs = madinClassConfigs,
                                            attendanceRecords = attendanceRecords,
                                            madinAttendanceRecords = madinAttendanceRecords,
                                            disciplineViolations = disciplineViolations,
                                            institution = institution
                                        )
                                    }
                                    isExporting = false
                                    if (file != null && file.exists()) {
                                        PdfReportGenerator.printPdfFile(context, file, "Rapor_Imtihan_${targetStudent.nis}")
                                    } else {
                                        Toast.makeText(context, "Gagal menyiapkan cetak Rapor Imtihan", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            enabled = !isExporting,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(0.95f)
                                .heightIn(min = 48.dp)
                                .testTag("reports_imtihan_print_pdf")
                        ) {
                            Icon(Icons.Default.Print, contentDescription = "Cetak Rapor Imtihan PDF", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Cetak", fontSize = 12.sp)
                        }

                        OutlinedButton(
                            onClick = {
                                if (isExporting) return@OutlinedButton
                                isExporting = true
                                scope.launch {
                                    val file = withContext(Dispatchers.IO) {
                                        PdfReportGenerator.generateStudentImtihanReportPdf(
                                            context = context,
                                            student = targetStudent,
                                            allStudents = allStudents,
                                            allMadinScores = madinScores,
                                            masterKitabs = masterKitabs,
                                            madinClassConfigs = madinClassConfigs,
                                            attendanceRecords = attendanceRecords,
                                            madinAttendanceRecords = madinAttendanceRecords,
                                            disciplineViolations = disciplineViolations,
                                            institution = institution
                                        )
                                    }
                                    isExporting = false
                                    if (file != null && file.exists()) {
                                        PdfReportGenerator.shareImtihanReportViaWhatsApp(
                                            context = context,
                                            summary = summary,
                                            pdfFile = file,
                                            institution = institution
                                        )
                                    } else {
                                        Toast.makeText(context, "Gagal membagikan Rapor Imtihan PDF", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            enabled = !isExporting,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(0.95f)
                                .heightIn(min = 48.dp)
                                .testTag("reports_imtihan_share_wa")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Kirim Rapor Imtihan ke WhatsApp", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("WA", fontSize = 12.sp)
                        }
                    }

                    val classPeers = remember(targetStudent.id, summary.className, allStudents, madinClassConfigs) {
                        val cfg = ImtihanReportPdfGenerator.resolveClassConfigForStudent(targetStudent, madinClassConfigs)
                        allStudents.filter { cand ->
                            if (cfg != null) ImtihanReportPdfGenerator.matchesStudentClass(cand, cfg)
                            else cand.className.equals(summary.className, ignoreCase = true)
                        }.ifEmpty { listOf(targetStudent) }
                    }
                    OutlinedButton(
                        onClick = {
                            if (isExporting) return@OutlinedButton
                            isExporting = true
                            scope.launch {
                                val file = withContext(Dispatchers.IO) {
                                    PdfReportGenerator.generateClassImtihanReportsPdf(
                                        context = context,
                                        className = summary.className,
                                        classStudents = classPeers,
                                        allMadinScores = madinScores,
                                        masterKitabs = masterKitabs,
                                        madinClassConfigs = madinClassConfigs,
                                        attendanceRecords = attendanceRecords,
                                        madinAttendanceRecords = madinAttendanceRecords,
                                        disciplineViolations = disciplineViolations,
                                        institution = institution
                                    )
                                }
                                isExporting = false
                                if (file != null && file.exists()) {
                                    PdfReportGenerator.openPdfFile(context, file, "Rapor Imtihan ${summary.className}")
                                    Toast.makeText(
                                        context,
                                        "Rapor Imtihan ${summary.className} (${classPeers.size} santri + Leger) siap",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    Toast.makeText(context, "Gagal membuat Rapor Imtihan 1 Kelas", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        enabled = !isExporting,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("reports_imtihan_class_batch_pdf")
                    ) {
                        Icon(Icons.Default.Groups, contentDescription = "Cetak Rapor Imtihan 1 Kelas + Leger", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Cetak 1 Kelas + Leger (${summary.className} • ${classPeers.size})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Text(
                        text = "Pembuatan dan cetak rapor resmi hanya dapat dilakukan oleh Admin Pesantren.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("reports_imtihan_admin_only_note")
                    )
                }
            } else {
                Text(
                    text = "Pilih santri untuk membuka Rapor Imtihan PDF.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showManualDialog && canCreateRapor && targetStudent != null) {
        ImtihanRaporPdfActionDialog(
            currentUser = currentUser,
            student = targetStudent,
            allStudents = allStudents,
            madinScores = madinScores,
            masterKitabs = masterKitabs,
            madinClassConfigs = madinClassConfigs,
            attendanceRecords = attendanceRecords,
            madinAttendanceRecords = madinAttendanceRecords,
            disciplineViolations = disciplineViolations,
            institution = institution,
            onSaveBatchMadinScores = onSaveBatchMadinScores,
            onDismiss = { showManualDialog = false }
        )
    }
}

@Composable
private fun ImtihanMetricCol(label: String, value: String) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
