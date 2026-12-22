package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EducationScreen(
    currentUser: UserProfile,
    students: List<Student>,
    hafalanRecords: List<HafalanRecord>,
    showAddHafalanDialog: Boolean,
    onOpenAddHafalan: (Boolean) -> Unit,
    onAddHafalan: (HafalanRecord) -> Unit,
    onApproveHafalan: (String, HafalanStatus) -> Unit,
    persistedCompletedMutabaahIds: Set<String> = emptySet(),
    persistedStudentDailyDays: Map<String, Set<Int>> = emptyMap(),
    onUpdateCompletedMutabaahIds: (Set<String>) -> Unit = {},
    onUpdateStudentDailyDays: (Map<String, Set<Int>>) -> Unit = {}
) {
    var selectedEducationTab by remember { mutableIntStateOf(0) }

    var preselectedStudentForSetoran by remember { mutableStateOf<Student?>(null) }
    var preselectedJuzForSetoran by remember { mutableStateOf<Int?>(null) }
    var preselectedSetoranType by remember { mutableStateOf<String?>(null) }
    var preselectedSurahNumber by remember { mutableStateOf<Int?>(null) }
    var preselectedAyatStart by remember { mutableStateOf<Int?>(null) }

    val visibleRecords = remember(currentUser, hafalanRecords, students) {
        if (currentUser.role == UserRole.GUARDIAN || currentUser.role == UserRole.STUDENT) {
            val linkedStudent = students.find { currentUser.linkedStudentId != null && it.id == currentUser.linkedStudentId }
                ?: students.find { it.id == currentUser.id }
                ?: students.find { currentUser.phone.isNotBlank() && it.guardianPhone == currentUser.phone }
            if (linkedStudent != null) {
                hafalanRecords.filter { it.studentId == linkedStudent.id }
            } else {
                emptyList()
            }
        } else {
            hafalanRecords
        }
    }

    val visibleStudents = remember(currentUser, students) {
        if (currentUser.role == UserRole.GUARDIAN || currentUser.role == UserRole.STUDENT) {
            val linkedStudent = students.find { currentUser.linkedStudentId != null && it.id == currentUser.linkedStudentId }
                ?: students.find { it.id == currentUser.id }
                ?: students.find { currentUser.phone.isNotBlank() && it.guardianPhone == currentUser.phone }
            if (linkedStudent != null) {
                students.filter { it.id == linkedStudent.id }
            } else {
                emptyList()
            }
        } else {
            students
        }
    }

    var setoranSearchQuery by remember { mutableStateOf("") }
    var setoranTypeFilter by remember { mutableStateOf("Semua") }
    var setoranStatusFilter by remember { mutableStateOf("Semua") }

    var completedMutabaahIds by remember {
        mutableStateOf(
            if (persistedCompletedMutabaahIds.isNotEmpty()) persistedCompletedMutabaahIds
            else setOf("san_001", "san_002")
        )
    }
    LaunchedEffect(persistedCompletedMutabaahIds) {
        if (persistedCompletedMutabaahIds.isNotEmpty()) {
            completedMutabaahIds = persistedCompletedMutabaahIds
        }
    }
    var mutabaahSearchQuery by remember { mutableStateOf("") }
    var mutabaahStatusFilter by remember { mutableStateOf("Semua") }
    var selectedStudentForMutabaahDetail by remember { mutableStateOf<Student?>(null) }
    var studentDailyDays by remember {
        mutableStateOf(
            if (persistedStudentDailyDays.isNotEmpty()) persistedStudentDailyDays
            else mapOf(
                "san_001" to setOf(0, 1, 2, 3, 4),
                "san_002" to setOf(0, 1, 2, 3, 4, 5),
                "san_003" to setOf(0, 1, 2)
            )
        )
    }
    LaunchedEffect(persistedStudentDailyDays) {
        if (persistedStudentDailyDays.isNotEmpty()) {
            studentDailyDays = persistedStudentDailyDays
        }
    }

    var selectedStudentForJuzMap by remember(visibleStudents) {
        mutableStateOf(visibleStudents.firstOrNull())
    }
    var juzMapStudentSearch by remember { mutableStateOf("") }
    var inspectedJuzNumber by remember { mutableStateOf<Int?>(null) }
    var studentForIstimaDialog by remember { mutableStateOf<Student?>(null) }
    var showCetakRaportTahfidzDialog by remember { mutableStateOf(false) }

    val context = LocalContext.current

    val canCreateRapor = currentUser.role.canCreateAndManageRapor
    val generateStudentPdfReport: (Student) -> Unit = { st ->
        if (!canCreateRapor) {
            Toast.makeText(context, "Hanya Admin Pesantren yang berhak membuat rapor", Toast.LENGTH_SHORT).show()
        } else {
            val pdf = com.example.util.PdfReportGenerator.generateTahfidzReportPdf(
                context = context,
                student = st,
                hafalanList = hafalanRecords
            )
            if (pdf != null) {
                Toast.makeText(context, "📄 Raport Tahfidz 30 Juz Berhasil Dibuat: ${pdf.name}", Toast.LENGTH_LONG).show()
                com.example.util.PdfReportGenerator.openPdfFile(context, pdf, "Buka / Cetak Raport Tahfidz PDF")
            } else {
                Toast.makeText(context, "Gagal Membuat Raport Tahfidz PDF", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val sendWhatsAppSetoranReport: (HafalanRecord) -> Unit = { rec ->
        val studentObj = students.find { it.id == rec.studentId }
        val rawPhone = studentObj?.guardianPhone?.replace(Regex("[^0-9]"), "") ?: ""
        val formattedPhone = when {
            rawPhone.startsWith("0") -> "62" + rawPhone.drop(1)
            rawPhone.startsWith("62") -> rawPhone
            rawPhone.isNotBlank() -> "62$rawPhone"
            else -> ""
        }
        val msg = buildString {
            appendLine("*LAPORAN SETORAN TAHFIDZ AL-QUR'AN*")
            appendLine("*Pondok Pesantren Al-Mustaqim*")
            appendLine("────────────────────")
            appendLine("• *Nama Santri:* ${rec.studentName}")
            if (studentObj != null) {
                appendLine("• *Kelas / Halaqah:* ${studentObj.className} (${studentObj.halaqahGroup})")
            }
            appendLine("• *Waktu:* ${rec.timestamp}")
            appendLine("• *Jenis Setoran:* ${rec.setoranType}")
            appendLine("• *Materi:* QS. ${rec.surahName} : Ayat ${rec.ayatStart}-${rec.ayatEnd} (Juz ${rec.juzNumber})")
            appendLine("• *Capaian:* ${rec.pageCount} Kaca/Halaman")
            appendLine("• *Nilai Akhir:* ${rec.weightedScore}/100 (${rec.kelancaran})")
            appendLine("• *Rubrik:* Tajwid (${rec.tajwidScore}) | Makhraj (${rec.makhrajScore}) | Adab (${rec.adabScore})")
            if (rec.mistakeCount > 0) {
                appendLine("• *Koreksi (Tanbih):* ${rec.mistakeCount}x koreksi bacaan")
            }
            appendLine("• *Status:* ${rec.status.title}")
            appendLine("• *Penyimak:* ${rec.teacherName}")
            if (rec.notes.isNotBlank()) {
                appendLine("• *Catatan Ustaz:* \"${rec.notes}\"")
            }
            if (studentObj != null) {
                appendLine("• *Total Hafalan Saat Ini:* ${studentObj.currentJuz} / 30 Juz")
            }
            appendLine("────────────────────")
            append("Semoga menjadi Ahlul Qur'an yang mutqin. Amin.")
        }
        runCatching {
            val uri = if (formattedPhone.isNotBlank()) {
                Uri.parse("https://api.whatsapp.com/send?phone=$formattedPhone&text=${Uri.encode(msg)}")
            } else {
                Uri.parse("https://api.whatsapp.com/send?text=${Uri.encode(msg)}")
            }
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, "Laporan disalin untuk dikirim ke Wali Santri", Toast.LENGTH_SHORT).show()
        }
    }

    val headerAndTabsContent: @Composable () -> Unit = {
        EducationHeaderAndTabs(
            selectedEducationTab = selectedEducationTab,
            onSelectTab = { selectedEducationTab = it },
            canManageHafalan = currentUser.role.canManageHafalan,
            canCreateRapor = canCreateRapor,
            onCetakRaportClick = {
                if (!canCreateRapor) {
                    Toast.makeText(context, "Hanya Admin Pesantren yang berhak membuat rapor", Toast.LENGTH_SHORT).show()
                } else if (visibleStudents.size == 1) {
                    generateStudentPdfReport(visibleStudents.first())
                } else {
                    showCetakRaportTahfidzDialog = true
                }
            },
            onOpenAddSetoran = {
                preselectedStudentForSetoran = null
                preselectedJuzForSetoran = null
                preselectedSetoranType = null
                preselectedSurahNumber = null
                preselectedAyatStart = null
                onOpenAddHafalan(true)
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("education_screen")
    ) {
        when (selectedEducationTab) {
            0 -> EducationProgressChartTab(
                students = students,
                visibleStudents = visibleStudents,
                visibleRecords = visibleRecords,
                headerContent = headerAndTabsContent,
                canCreateRapor = canCreateRapor,
                onAddSetoranClick = {
                    preselectedStudentForSetoran = null
                    onOpenAddHafalan(true)
                },
                onViewRaportClick = generateStudentPdfReport,
                onOpenJuzMap = { student ->
                    if (student != null) selectedStudentForJuzMap = student
                    selectedEducationTab = 3
                }
            )

            1 -> EducationSetoranHistoryTab(
                currentUser = currentUser,
                students = students,
                visibleRecords = visibleRecords,
                searchQuery = setoranSearchQuery,
                onSearchQueryChange = { setoranSearchQuery = it },
                typeFilter = setoranTypeFilter,
                onTypeFilterChange = { setoranTypeFilter = it },
                statusFilter = setoranStatusFilter,
                onStatusFilterChange = { setoranStatusFilter = it },
                headerContent = headerAndTabsContent,
                onOpenAddHafalan = { onOpenAddHafalan(true) },
                onApproveHafalan = onApproveHafalan,
                onShareWhatsApp = sendWhatsAppSetoranReport,
                onContinueSetoran = { record, studentObj ->
                    preselectedStudentForSetoran = studentObj
                    preselectedJuzForSetoran = record.juzNumber
                    preselectedSurahNumber = record.surahNumber
                    preselectedAyatStart = record.ayatEnd + 1
                    preselectedSetoranType = "Ziyadah (Baru)"
                    onOpenAddHafalan(true)
                }
            )

            2 -> EducationMutabaahTab(
                currentUser = currentUser,
                visibleStudents = visibleStudents,
                completedMutabaahIds = completedMutabaahIds,
                studentDailyDays = studentDailyDays,
                searchQuery = mutabaahSearchQuery,
                onSearchQueryChange = { mutabaahSearchQuery = it },
                statusFilter = mutabaahStatusFilter,
                onStatusFilterChange = { mutabaahStatusFilter = it },
                headerContent = headerAndTabsContent,
                onToggleStudentDay = { studentId, dayIdx ->
                    val currentSet = studentDailyDays[studentId] ?: emptySet()
                    val updated = if (dayIdx in currentSet) currentSet - dayIdx else currentSet + dayIdx
                    val nextMap = studentDailyDays + (studentId to updated)
                    studentDailyDays = nextMap
                    onUpdateStudentDailyDays(nextMap)
                    val nextCompleted = if (updated.size >= 5) {
                        completedMutabaahIds + studentId
                    } else {
                        completedMutabaahIds - studentId
                    }
                    completedMutabaahIds = nextCompleted
                    onUpdateCompletedMutabaahIds(nextCompleted)
                },
                onOpenJuzMapForStudent = { st ->
                    selectedStudentForJuzMap = st
                    selectedEducationTab = 3
                },
                onOpenIstimaDialog = { st -> studentForIstimaDialog = st },
                onOpenSetoranForStudent = { st ->
                    preselectedStudentForSetoran = st
                    preselectedJuzForSetoran = null
                    preselectedSetoranType = "Ziyadah (Baru)"
                    onOpenAddHafalan(true)
                },
                onOpenMutabaahDetail = { st -> selectedStudentForMutabaahDetail = st }
            )

            else -> EducationJuzMapTab(
                currentUser = currentUser,
                visibleStudents = visibleStudents,
                visibleRecords = visibleRecords,
                selectedStudent = selectedStudentForJuzMap,
                onSelectStudent = { st ->
                    selectedStudentForJuzMap = st
                    inspectedJuzNumber = null
                },
                searchQuery = juzMapStudentSearch,
                onSearchQueryChange = { juzMapStudentSearch = it },
                inspectedJuzNumber = inspectedJuzNumber,
                onInspectJuz = { juzNum -> inspectedJuzNumber = juzNum },
                headerContent = headerAndTabsContent,
                onOpenSetoranForJuz = { student, juzNum, firstSurahNumber ->
                    preselectedStudentForSetoran = student
                    preselectedJuzForSetoran = juzNum
                    preselectedSurahNumber = firstSurahNumber
                    preselectedAyatStart = 1
                    preselectedSetoranType = "Tasmi' 1 Juz"
                    onOpenAddHafalan(true)
                }
            )
        }
    }

    studentForIstimaDialog?.let { st ->
        IstimaMurottalDialog(
            student = st,
            teacherName = currentUser.name,
            onDismiss = { studentForIstimaDialog = null },
            onSave = { record ->
                onAddHafalan(record)
                studentForIstimaDialog = null
            }
        )
    }

    selectedStudentForMutabaahDetail?.let { activeSt ->
        val completedDays = studentDailyDays[activeSt.id] ?: emptySet()
        val isAchieved = activeSt.id in completedMutabaahIds
        MutabaahDetailDialog(
            student = activeSt,
            completedDaysCount = completedDays.size,
            isAchieved = isAchieved,
            onToggleAchieved = {
                val nextCompleted = if (isAchieved) {
                    completedMutabaahIds - activeSt.id
                } else {
                    completedMutabaahIds + activeSt.id
                }
                completedMutabaahIds = nextCompleted
                onUpdateCompletedMutabaahIds(nextCompleted)
                selectedStudentForMutabaahDetail = null
            },
            onDismiss = { selectedStudentForMutabaahDetail = null }
        )
    }

    if (showAddHafalanDialog) {
        AddHafalanDialog(
            students = students,
            teacherName = currentUser.name,
            initialStudent = preselectedStudentForSetoran,
            initialJuz = preselectedJuzForSetoran,
            initialSetoranType = preselectedSetoranType,
            initialSurahNumber = preselectedSurahNumber,
            initialAyatStart = preselectedAyatStart,
            onDismiss = { onOpenAddHafalan(false) },
            onSave = onAddHafalan
        )
    }

    if (showCetakRaportTahfidzDialog && canCreateRapor) {
        StudentSelectDialogForTahfidzReport(
            students = visibleStudents,
            hafalanRecords = hafalanRecords,
            onDismiss = { showCetakRaportTahfidzDialog = false }
        )
    }
}

@Composable
private fun EducationHeaderAndTabs(
    selectedEducationTab: Int,
    onSelectTab: (Int) -> Unit,
    canManageHafalan: Boolean,
    canCreateRapor: Boolean,
    onCetakRaportClick: () -> Unit,
    onOpenAddSetoran: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Tahfidz & Mutaba'ah Al-Qur'an",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Ziyadah, Muraja'ah, Tasmi', Rubrik Tajwid & Peta 30 Juz",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (canCreateRapor) {
                    OutlinedButton(
                        onClick = onCetakRaportClick,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(34.dp)
                            .testTag("open_cetak_raport_tahfidz_button")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Rapor PDF", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                    }
                }

                if (canManageHafalan) {
                    Button(
                        onClick = onOpenAddSetoran,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(34.dp)
                            .testTag("open_add_hafalan_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("+ Setoran", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        val educationTabMeta = remember {
            listOf(
                "Grafik" to Icons.Default.BarChart,
                "Setoran" to Icons.AutoMirrored.Filled.MenuBook,
                "Mutaba'ah" to Icons.AutoMirrored.Filled.EventNote,
                "Peta 30 Juz" to Icons.Default.GridView
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            educationTabMeta.forEachIndexed { idx, (title, icon) ->
                val isSelected = selectedEducationTab == idx
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) EmeraldPrimary.copy(alpha = 0.16f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectTab(idx) }
                        .testTag("education_tab_$idx")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = title,
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                            color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
