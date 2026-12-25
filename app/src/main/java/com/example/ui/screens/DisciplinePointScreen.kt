package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.Chat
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.service.GeminiAiUiState
import com.example.ui.components.ActivityScoreDistributionChartCard
import com.example.ui.components.ScoreDistributionTier
import com.example.ui.components.WaMessageTemplateStore
import com.example.ui.theme.*
import com.example.util.WhatsAppIntentDispatcher
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class DisciplineCoachingFilter(val label: String) {
    ALL("Semua Catatan"),
    PENDING("Belum Takzir"),
    COMPLETED("Selesai")
}

/**
 * Tampilan Modul Sistem Skor Kegiatan Santri & Manajemen Takziran (< 75 Poin -> Takziran)
 * Serta Visualisasi Distribusi Skor Kegiatan & Pencatatan Poin Kedisiplinan Pesantren.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DisciplinePointScreen(
    student: Student,
    disciplineSummary: StudentDisciplineSummary,
    violations: List<DisciplineViolationItem>,
    achievements: List<DisciplineAchievementItem>,
    currentUser: UserProfile,
    geminiUiState: GeminiAiUiState,
    students: List<Student> = emptyList(),
    activityScore: StudentActivityScore? = null,
    allActivityScores: List<StudentActivityScore> = emptyList(),
    takziranList: List<TakziranItem> = emptyList(),
    attendanceViolationsByStudent: Map<String, List<TakziranAttendanceViolationDetail>> = emptyMap(),
    activityRecapsByStudent: Map<String, StudentDisciplineActivityRecap> = emptyMap(),
    onSelectStudent: (Student) -> Unit = {},
    onAddViolation: (DisciplineViolationItem) -> Unit = {},
    onAddAchievement: (DisciplineAchievementItem) -> Unit = {},
    onAssignTakziran: (studentId: String, description: String, notes: String) -> Unit = { _, _, _ -> },
    onUpdateTakziranStatus: (takziranId: String, newStatus: TakziranStatus, notes: String) -> Unit = { _, _, _ -> },
    onMarkSanctionCompleted: (recordId: String, completionNote: String) -> Unit = { _, _ -> },
    onUpdateSanctionStatus: (recordId: String, newStatus: TakziranSanctionStatus, completionNote: String) -> Unit = { _, _, _ -> },
    onMarkActivityGroupCompleted: (studentId: String, activityLabel: String) -> Unit = { _, _ -> },
    onMarkAllStudentSanctionsCompleted: (studentId: String) -> Unit = {},
    onUpdateCustomModifier: (studentId: String, modifier: Double) -> Unit = { _, _ -> },
    onConsultDisciplineAi: (studentName: String, currentPoints: Int, violation: String) -> Unit = { _, _, _ -> },
    onClearGeminiState: () -> Unit = {}
) {
    val context = LocalContext.current
    var mainSectionTab by remember { mutableIntStateOf(0) } // 0: Skor Kegiatan & Visualisasi, 1: Daftar Takziran, 2: Pelanggaran & Prestasi
    var activeViolationTab by remember { mutableIntStateOf(0) } // 0: Semua, 1: Pelanggaran, 2: Prestasi
    var coachingFilter by remember { mutableStateOf(DisciplineCoachingFilter.ALL) }
    var showRawIndividualViolations by remember(student.id) { mutableStateOf(false) }

    var showAddViolationDialog by remember { mutableStateOf(false) }
    var showAddAchievementDialog by remember { mutableStateOf(false) }
    var showAssignTakziranDialog by remember { mutableStateOf(false) }
    var showEditModifierDialog by remember { mutableStateOf(false) }

    val currentScore = remember(activityScore, student) {
        activityScore ?: StudentActivityScore(
            studentId = student.id,
            studentName = student.fullName,
            nis = student.nis,
            className = student.className,
            roomName = student.roomName,
            attendanceScore = 90.0,
            jamaahScore = 85.0,
            hafalanScore = 80.0,
            disciplineScore = (100.0 - disciplineSummary.currentViolationPoints).coerceAtLeast(0.0),
            totalScore = (85.0 - (disciplineSummary.currentViolationPoints * 0.5)).coerceIn(0.0, 100.0)
        )
    }

    val accessibleStudentIds = remember(students, student) {
        if (students.isNotEmpty()) students.map { it.id }.toSet() else setOf(student.id)
    }

    val scopedTakziranList = remember(takziranList, accessibleStudentIds, currentUser.role) {
        if (currentUser.role.isPersonalScopeOnly) {
            takziranList.filter { it.studentId in accessibleStudentIds }
        } else {
            takziranList
        }
    }

    val studentsNeedingTakziran = remember(allActivityScores, accessibleStudentIds, currentUser.role) {
        allActivityScores.filter {
            it.isTakziranRequired && (!currentUser.role.isPersonalScopeOnly || it.studentId in accessibleStudentIds)
        }
    }

    val scopedViolations = remember(violations, accessibleStudentIds, currentUser.role) {
        if (currentUser.role.isPersonalScopeOnly) {
            violations.filter { it.studentId in accessibleStudentIds }
        } else {
            violations
        }
    }

    val filteredTakziranList = remember(scopedTakziranList, coachingFilter) {
        when (coachingFilter) {
            DisciplineCoachingFilter.ALL -> scopedTakziranList
            DisciplineCoachingFilter.PENDING -> scopedTakziranList.filter { it.status != TakziranStatus.SELESAI }
            DisciplineCoachingFilter.COMPLETED -> scopedTakziranList.filter { it.status == TakziranStatus.SELESAI }
        }
    }

    val studentsById = remember(students, student) {
        students.associateBy { it.id } + (student.id to student)
    }

    val effectiveRecapsByStudent = remember(
        activityRecapsByStudent,
        scopedViolations,
        attendanceViolationsByStudent,
        studentsById,
        accessibleStudentIds,
        currentUser.role
    ) {
        if (activityRecapsByStudent.isNotEmpty()) {
            activityRecapsByStudent.filterKeys { !currentUser.role.isPersonalScopeOnly || it in accessibleStudentIds }
        } else {
            val allIds = (scopedViolations.map { it.studentId } + attendanceViolationsByStudent.keys).toSet()
            buildMap {
                allIds.forEach { stId ->
                    if (currentUser.role.isPersonalScopeOnly && stId !in accessibleStudentIds) return@forEach
                    val st = studentsById[stId]
                    val stViols = scopedViolations.filter { it.studentId == stId }
                    val recap = if (stViols.isNotEmpty()) {
                        DisciplineActivityRecapAggregator.aggregateForStudent(
                            studentId = stId,
                            studentName = st?.fullName ?: stViols.first().studentName.ifBlank { "Santri" },
                            className = st?.className.orEmpty(),
                            roomName = st?.roomName.orEmpty(),
                            violations = stViols
                        )
                    } else {
                        val attItems = DisciplineActivityRecapAggregator.aggregateFromViolationDetails(
                            attendanceViolationsByStudent[stId].orEmpty()
                        )
                        StudentDisciplineActivityRecap(
                            studentId = stId,
                            studentName = st?.fullName ?: "Santri",
                            className = st?.className.orEmpty(),
                            roomName = st?.roomName.orEmpty(),
                            items = attItems
                        )
                    }
                    if (recap.totalCount > 0) put(stId, recap)
                }
            }
        }
    }

    val sortedScopedRecaps = remember(effectiveRecapsByStudent) {
        effectiveRecapsByStudent.values.sortedWith(
            compareByDescending<StudentDisciplineActivityRecap> { it.totalActiveCount }
                .thenByDescending { it.totalCount }
                .thenBy { it.studentName }
        )
    }

    val filteredScopedRecaps = remember(sortedScopedRecaps, coachingFilter) {
        when (coachingFilter) {
            DisciplineCoachingFilter.ALL -> sortedScopedRecaps.filter { it.totalCount > 0 }
            DisciplineCoachingFilter.PENDING -> sortedScopedRecaps.filter { it.totalActiveCount > 0 }
            DisciplineCoachingFilter.COMPLETED -> sortedScopedRecaps.filter { it.totalCompletedCount > 0 }
        }
    }

    val selectedStudentRecap = remember(effectiveRecapsByStudent, student, violations) {
        effectiveRecapsByStudent[student.id] ?: DisciplineActivityRecapAggregator.aggregateForStudent(
            studentId = student.id,
            studentName = student.fullName,
            className = student.className,
            roomName = student.roomName,
            violations = violations
        )
    }

    val takziranTabBadgeCount = remember(
        studentsNeedingTakziran,
        scopedTakziranList,
        sortedScopedRecaps
    ) {
        (studentsNeedingTakziran.map { it.studentId } +
            scopedTakziranList.filter { it.status != TakziranStatus.SELESAI }.map { it.studentId } +
            sortedScopedRecaps.filter { it.totalActiveCount > 0 }.map { it.studentId }).toSet().size
    }

    val studentViolations = remember(violations, student) { violations.filter { it.studentId == student.id } }
    val filteredStudentViolations = remember(studentViolations, coachingFilter) {
        when (coachingFilter) {
            DisciplineCoachingFilter.ALL -> studentViolations
            DisciplineCoachingFilter.PENDING -> studentViolations.filter { !it.isSanctionCompleted }
            DisciplineCoachingFilter.COMPLETED -> studentViolations.filter { it.isSanctionCompleted }
        }
    }
    val studentAchievements = remember(achievements, student) { achievements.filter { it.studentId == student.id } }

    val sendDisciplineRecapWa: (StudentDisciplineActivityRecap) -> Unit = { recap ->
        val st = studentsById[recap.studentId]
        val message = WaMessageTemplateStore.formatDisciplineActivityRecapWhatsAppMessage(
            studentName = recap.studentName.ifBlank { st?.fullName ?: "Santri" },
            nis = st?.nis ?: "-",
            recap = recap,
            recordedBy = "${currentUser.name} (${currentUser.role.title})",
            activeOnly = coachingFilter != DisciplineCoachingFilter.COMPLETED
        )
        WhatsAppIntentDispatcher.sendNotification(
            context = context,
            phoneNumber = st?.guardianPhone.orEmpty(),
            message = message,
            chooserTitle = "Kirim Rekap Takzir ke WA Wali"
        )
    }

    val sendDisciplineWa: (DisciplineViolationItem) -> Unit = { viol ->
        val st = studentsById[viol.studentId]
        val recap = effectiveRecapsByStudent[viol.studentId]
        val message = if (recap != null && recap.totalCount > 0) {
            WaMessageTemplateStore.formatDisciplineActivityRecapWhatsAppMessage(
                studentName = viol.studentName.ifBlank { st?.fullName ?: "Santri" },
                nis = st?.nis ?: "-",
                recap = recap,
                recordedBy = viol.effectiveRecordedBy,
                activeOnly = !viol.isSanctionCompleted
            )
        } else {
            WaMessageTemplateStore.formatDisciplineCoachingWhatsAppMessage(
                studentName = viol.studentName.ifBlank { st?.fullName ?: "Santri" },
                nis = st?.nis ?: "-",
                activityName = viol.effectiveActivityName,
                activityCategory = viol.activityCategory,
                incidentTime = viol.effectiveIncidentTime,
                location = viol.effectiveLocation,
                chronologyNote = viol.chronologyNote,
                sanctionDescription = viol.effectiveSanctionDescription,
                sanctionStatusLabel = viol.sanctionStatus.label,
                recordedBy = viol.effectiveRecordedBy,
                verifiedBy = viol.verifiedBy,
                completedAt = viol.completedAt
            )
        }
        WhatsAppIntentDispatcher.sendNotification(
            context = context,
            phoneNumber = st?.guardianPhone.orEmpty(),
            message = message,
            chooserTitle = "Kirim Info Pembinaan Santri"
        )
    }

    val totalPoints = disciplineSummary.currentViolationPoints

    val scoreColor = when {
        currentScore.totalScore < 75.0 -> Color(0xFFDC2626) // Red (Takziran)
        currentScore.totalScore < 85.0 -> Color(0xFFEA580C) // Orange (Warning)
        else -> Color(0xFF06B6D4)                            // Gen Z Cyber Cyan (Good - No green)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("discipline_screen"),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 0. Pilihan Santri (LazyRow) jika ada lebih dari 1 santri
        if (students.size > 1) {
            item {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(students, key = { it.id }) { st ->
                        val isSelected = st.id == student.id
                        val stScore = allActivityScores.find { it.studentId == st.id }
                        val isTakziranAlert = stScore?.isTakziranRequired == true

                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectStudent(st) },
                            label = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = st.fullName.split(" ").take(2).joinToString(" "),
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                    if (isTakziranAlert) {
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFFDC2626))
                                        )
                                    }
                                }
                            },
                            leadingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            } else null,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldPrimary,
                                selectedLabelColor = Color.White,
                                selectedLeadingIconColor = Color.White
                            )
                        )
                    }
                }
            }
        }

        // Warning Alert Banner untuk Santri yang Mendapatkan Skor < 75 (Perlu Takziran)
        if (studentsNeedingTakziran.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = StatusErrorContainer.copy(alpha = 0.65f)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, StatusError.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(StatusError),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Gavel,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "⚠️ PERLU TAKZIRAN (< 75 POIN)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = StatusError
                                )
                                Text(
                                    text = "${studentsNeedingTakziran.size} santri memiliki skor di bawah 75.",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Button(
                            onClick = { mainSectionTab = 1 },
                            colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Takziran", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Tab Navigasi Utama: 0: Skor Kegiatan & Visualisasi, 1: Daftar Takziran, 2: Pelanggaran & Prestasi (Mengikuti Scroll)
        item {
            ScrollableTabRow(
                selectedTabIndex = mainSectionTab,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = EmeraldPrimary,
                edgePadding = 0.dp
            ) {
                Tab(
                    selected = mainSectionTab == 0,
                    onClick = { mainSectionTab = 0 },
                    text = {
                        Text(
                            text = "Skor (${currentScore.totalScore.toInt()}/100)",
                            fontWeight = if (mainSectionTab == 0) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 11.sp
                        )
                    }
                )
                Tab(
                    selected = mainSectionTab == 1,
                    onClick = { mainSectionTab = 1 },
                    text = {
                        Text(
                            text = "Takziran ($takziranTabBadgeCount)",
                            fontWeight = if (mainSectionTab == 1) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 11.sp
                        )
                    }
                )
                Tab(
                    selected = mainSectionTab == 2,
                    onClick = { mainSectionTab = 2 },
                    text = {
                        Text(
                            text = "Pelanggaran & Prestasi",
                            fontWeight = if (mainSectionTab == 2) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 11.sp
                        )
                    }
                )
            }
        }

        when (mainSectionTab) {
            0 -> {
                // SECTION 1: VISUALISASI DISTRIBUSI SKOR & BREAKDOWN
                item {
                    ActivityScoreDistributionChartCard(
                        activityScores = if (allActivityScores.isNotEmpty()) allActivityScores else listOf(currentScore),
                        onSelectTierFilter = { tier ->
                            if (tier == ScoreDistributionTier.BELOW_75_TAKZIRAN) {
                                mainSectionTab = 1
                            }
                        }
                    )
                }

                item {
                    // Kartu Rincian Skor Individual Santri
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("activity_score_card"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Header Identitas & Score Badge
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = student.fullName,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${student.className} • NIS: ${student.nis} • ${student.roomName}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                // Score Badge
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = scoreColor.copy(alpha = 0.12f),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, scoreColor.copy(alpha = 0.4f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "${currentScore.totalScore}",
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = scoreColor
                                        )
                                        Text(
                                            text = "Skor Kegiatan",
                                            fontSize = 9.sp,
                                            color = scoreColor,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            // Badge Status Takziran
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (currentScore.isTakziranRequired) StatusErrorContainer else StatusSuccessContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = if (currentScore.isTakziranRequired) Icons.Default.Warning else Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = if (currentScore.isTakziranRequired) StatusError else StatusSuccess,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Status: ${currentScore.statusLabel}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (currentScore.isTakziranRequired) StatusError else StatusSuccess
                                        )
                                    }

                                    if (currentScore.isTakziranRequired && currentUser.role.canManageDiscipline) {
                                        TextButton(
                                            onClick = { showAssignTakziranDialog = true },
                                            contentPadding = PaddingValues(0.dp)
                                        ) {
                                            Text("+ Tetapkan Takzir", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            // Breakdown Komponen Kegiatan
                            Text(
                                text = "Rincian Skor Komponen Kegiatan Santri:",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            // 1. Presensi Pelajaran (30%)
                            ScoreComponentItem(
                                title = "1. Presensi Madin (30%)",
                                score = currentScore.attendanceScore,
                                weightText = "Kontribusi: ${(currentScore.attendanceScore * 0.30).let { String.format(Locale.US, "%.1f", it) }} Pts",
                                color = EmeraldPrimary
                            )

                            // 2. Shalat Jamaah & Asrama (25%)
                            ScoreComponentItem(
                                title = "2. Shalat Jamaah & Kegiatan Pondok (25%)",
                                score = currentScore.jamaahScore,
                                weightText = "Kontribusi: ${(currentScore.jamaahScore * 0.25).let { String.format(Locale.US, "%.1f", it) }} Pts",
                                color = Color(0xFF2563EB)
                            )

                            // 3. Hafalan Al-Qur'an (20%)
                            ScoreComponentItem(
                                title = "3. Hafalan & Setoran Tahfidz (20%)",
                                score = currentScore.hafalanScore,
                                weightText = "Kontribusi: ${(currentScore.hafalanScore * 0.20).let { String.format(Locale.US, "%.1f", it) }} Pts",
                                color = Color(0xFFD97706)
                            )

                            // 4. Kedisiplinan & Ketertiban (25%)
                            ScoreComponentItem(
                                title = "4. Kedisiplinan & Ketertiban (25%)",
                                score = currentScore.disciplineScore,
                                weightText = "Poin Pelanggaran: $totalPoints • Kontribusi: ${(currentScore.disciplineScore * 0.25).let { String.format(Locale.US, "%.1f", it) }} Pts",
                                color = Color(0xFF7C3AED)
                            )

                            // 5. Penyesuaian Pengurus (+/-)
                            if (currentScore.customScoreModifier != 0.0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("5. Penyesuaian Nilai Pengurus:", fontSize = 11.sp)
                                    Text(
                                        text = if (currentScore.customScoreModifier >= 0) "+${currentScore.customScoreModifier} Pts" else "${currentScore.customScoreModifier} Pts",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (currentScore.customScoreModifier >= 0) EmeraldPrimary else Color(0xFFDC2626)
                                    )
                                }
                            }

                            // Action Buttons untuk Staf/Pengurus
                            if (currentUser.role.canManageDiscipline) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { showEditModifierDialog = true },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Ubah Penyesuaian (+/-)", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                    }

                                    if (currentScore.isTakziranRequired) {
                                        Button(
                                            onClick = { showAssignTakziranDialog = true },
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Icon(Icons.Default.Gavel, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("+ Tetapkan Takzir", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                // SECTION 2: REKAP JUMLAH KETIDAKHADIRAN PER KEGIATAN & DAFTAR TAKZIRAN
                item {
                    CoachingFilterChipRow(
                        selectedFilter = coachingFilter,
                        allCount = sortedScopedRecaps.size + scopedTakziranList.size,
                        pendingCount = sortedScopedRecaps.count { it.totalActiveCount > 0 } + scopedTakziranList.count { it.status != TakziranStatus.SELESAI },
                        completedCount = sortedScopedRecaps.count { it.totalCompletedCount > 0 } + scopedTakziranList.count { it.status == TakziranStatus.SELESAI },
                        onSelectFilter = { coachingFilter = it }
                    )
                }

                if (filteredScopedRecaps.isEmpty() &&
                    studentsNeedingTakziran.isEmpty() &&
                    filteredTakziranList.isEmpty()
                ) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Default.VerifiedUser,
                                    contentDescription = null,
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = if (coachingFilter == DisciplineCoachingFilter.COMPLETED) {
                                        "Belum ada takzir dengan status Selesai Pembinaan."
                                    } else {
                                        "Alhamdulillah! Tidak ada santri yang terkena Takziran."
                                    },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = "Belum ada ketidakhadiran Alfa dan seluruh skor kegiatan di atas 75 poin.",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    if (filteredScopedRecaps.isNotEmpty()) {
                        item {
                            Text(
                                text = "Kartu Rekap Jumlah Ketidakhadiran per Kegiatan (${filteredScopedRecaps.size} Santri):",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        items(filteredScopedRecaps, key = { "recap_${it.studentId}" }) { recap ->
                            val stScore = allActivityScores.find { it.studentId == recap.studentId }
                            val subtitle = buildList {
                                if (recap.className.isNotBlank()) add(recap.className)
                                if (recap.roomName.isNotBlank()) add(recap.roomName)
                                if (stScore != null) add("Skor ${stScore.totalScore.toInt()}/100")
                            }.joinToString(" • ")

                            DisciplineActivityRecapCard(
                                recap = recap,
                                showStudentHeader = true,
                                studentSubtitle = subtitle.ifBlank { null },
                                showActiveOnly = coachingFilter == DisciplineCoachingFilter.PENDING,
                                showCompletedOnly = coachingFilter == DisciplineCoachingFilter.COMPLETED,
                                canManage = currentUser.role.canManageDiscipline,
                                onMarkActivityCompleted = { actLabel ->
                                    onMarkActivityGroupCompleted(recap.studentId, actLabel)
                                },
                                onMarkAllCompleted = {
                                    onMarkAllStudentSanctionsCompleted(recap.studentId)
                                },
                                onSendWaGuardian = { sendDisciplineRecapWa(recap) }
                            )
                        }
                    }

                    if (filteredTakziranList.isNotEmpty()) {
                        item {
                            Text(
                                text = "Daftar Hukuman Takzir Santri (${filteredTakziranList.size}):",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        items(filteredTakziranList, key = { it.id }) { item ->
                            val combinedDetails = remember(item, attendanceViolationsByStudent) {
                                (item.attendanceViolationDetails + attendanceViolationsByStudent[item.studentId].orEmpty())
                                    .distinctBy { "${it.recordId}|${it.activityTitle}|${it.date}|${it.statusLabel}" }
                            }
                            TakziranCard(
                                item = item,
                                violationDetails = combinedDetails,
                                canManage = currentUser.role.canManageDiscipline,
                                onUpdateStatus = { newStatus ->
                                    onUpdateTakziranStatus(item.id, newStatus, "")
                                }
                            )
                        }
                    }

                    // Santri dengan skor < 75 yang belum ditetapkan takzirannya
                    val unassigned = if (coachingFilter == DisciplineCoachingFilter.COMPLETED) {
                        emptyList()
                    } else {
                        studentsNeedingTakziran.filter { st ->
                            scopedTakziranList.none { it.studentId == st.studentId && it.status != TakziranStatus.SELESAI }
                        }
                    }

                    if (unassigned.isNotEmpty()) {
                        item {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Santri Skor < 75 Perlu Penetapan Hukuman (${unassigned.size}):",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF991B1B)
                            )
                        }

                        items(unassigned, key = { "unassigned_${it.studentId}" }) { stScore ->
                            val stViolations = attendanceViolationsByStudent[stScore.studentId].orEmpty()
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("unassigned_takziran_card_${stScore.studentId}"),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = StatusErrorContainer.copy(alpha = 0.65f)),
                                border = androidx.compose.foundation.BorderStroke(1.dp, StatusError.copy(alpha = 0.6f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stScore.studentName,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.5.sp,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "${stScore.className} • Skor Kegiatan: ${stScore.totalScore} / 100",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        if (currentUser.role.canManageDiscipline) {
                                            Button(
                                                onClick = {
                                                    onSelectStudent(students.find { it.id == stScore.studentId } ?: student)
                                                    showAssignTakziranDialog = true
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text("+ Tetapkan", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }

                                    AttendanceViolationDetailSection(
                                        details = stViolations,
                                        emptyHint = "Penurunan skor berasal dari poin kedisiplinan / hafalan / kehadiran."
                                    )
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                // SECTION 3: RIWAYAT PELANGGARAN & PRESTASI INDIVIDUAL
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Filter Tab (Semua, Pelanggaran, Prestasi)
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val tabs = listOf(
                                "Semua (${studentViolations.size + studentAchievements.size})",
                                "Pelanggaran (${studentViolations.size})",
                                "Prestasi (${studentAchievements.size})"
                            )
                            items(tabs.size) { index ->
                                val label = tabs[index]
                                val isSelected = activeViolationTab == index
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { activeViolationTab = index },
                                    label = {
                                        Text(
                                            text = label,
                                            fontSize = 11.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = EmeraldPrimary,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }

                        // Action Add Buttons
                        if (currentUser.role.canManageDiscipline) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showAddViolationDialog = true },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626))
                                ) {
                                    Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("+ Catat Pelanggaran", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = { showAddAchievementDialog = true },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                                ) {
                                    Icon(Icons.Default.EmojiEvents, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("+ Catat Prestasi", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (activeViolationTab == 0 || activeViolationTab == 1) {
                            CoachingFilterChipRow(
                                selectedFilter = coachingFilter,
                                allCount = studentViolations.size,
                                pendingCount = studentViolations.count { !it.isSanctionCompleted },
                                completedCount = studentViolations.count { it.isSanctionCompleted },
                                onSelectFilter = { coachingFilter = it }
                            )
                        }
                    }
                }

                if (activeViolationTab == 0 || activeViolationTab == 1) {
                    item(key = "selected_student_recap_${student.id}") {
                        DisciplineActivityRecapCard(
                            recap = selectedStudentRecap,
                            showStudentHeader = true,
                            studentSubtitle = "${student.className} • ${student.roomName}",
                            showActiveOnly = coachingFilter == DisciplineCoachingFilter.PENDING,
                            showCompletedOnly = coachingFilter == DisciplineCoachingFilter.COMPLETED,
                            canManage = currentUser.role.canManageDiscipline,
                            onMarkActivityCompleted = { actLabel ->
                                onMarkActivityGroupCompleted(student.id, actLabel)
                            },
                            onMarkAllCompleted = {
                                onMarkAllStudentSanctionsCompleted(student.id)
                            },
                            onSendWaGuardian = { sendDisciplineRecapWa(selectedStudentRecap) }
                        )
                    }

                    if (filteredStudentViolations.isNotEmpty()) {
                        item(key = "toggle_individual_chronology_${student.id}") {
                            TextButton(
                                onClick = { showRawIndividualViolations = !showRawIndividualViolations },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("toggle_individual_chronology_btn")
                            ) {
                                Text(
                                    text = if (showRawIndividualViolations) {
                                        "Sembunyikan Rincian Per Catatan (${filteredStudentViolations.size})"
                                    } else {
                                        "Lihat Rincian Per Catatan (${filteredStudentViolations.size})"
                                    },
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldPrimary
                                )
                            }
                        }
                        if (showRawIndividualViolations) {
                            items(filteredStudentViolations, key = { "viol_${it.id}" }) { violation ->
                                val st = studentsById[violation.studentId]
                                DetailedViolationCoachingCard(
                                    violation = violation,
                                    displayStudentName = violation.studentName.ifBlank { st?.fullName ?: student.fullName },
                                    canManage = currentUser.role.canManageDiscipline,
                                    onMarkCompleted = { onMarkSanctionCompleted(violation.id, "") },
                                    onMarkInProgress = {
                                        onUpdateSanctionStatus(violation.id, TakziranSanctionStatus.IN_PROGRESS, "")
                                    },
                                    onSendWaGuardian = { sendDisciplineWa(violation) }
                                )
                            }
                        }
                    }
                }

                if (activeViolationTab == 0 || activeViolationTab == 2) {
                    items(studentAchievements, key = { "achv_${it.id}" }) { achievement ->
                        SimpleAchievementCard(achievement = achievement)
                    }
                }
            }
        }
    }

    // Modal Penetapan Takziran Dialog
    if (showAssignTakziranDialog) {
        val selectedStudentViolations = attendanceViolationsByStudent[student.id].orEmpty()
        var punishmentText by remember { mutableStateOf("Membaca Surah Yasin 3x di depan serambi masjid & piket kebersihan gedung") }
        var notesText by remember { mutableStateOf("Ditentukan berdasarkan evaluasi skor kegiatan dan absensi santri") }

        AlertDialog(
            onDismissRequest = { showAssignTakziranDialog = false },
            icon = { Icon(Icons.Default.Gavel, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(28.dp)) },
            title = {
                Text("Tetapkan Hukuman Takzir", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Santri: ${student.fullName} (Skor: ${currentScore.totalScore})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = Color(0xFFDC2626)
                    )
                    if (selectedStudentViolations.isNotEmpty()) {
                        AttendanceViolationDetailSection(
                            details = selectedStudentViolations,
                            maxVisible = 4
                        )
                    }
                    OutlinedTextField(
                        value = punishmentText,
                        onValueChange = { punishmentText = it },
                        label = { Text("Bentuk Hukuman / Takzir Pesantren") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notesText,
                        onValueChange = { notesText = it },
                        label = { Text("Catatan / Tenggat Waktu") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (punishmentText.isNotBlank()) {
                            onAssignTakziran(student.id, punishmentText, notesText)
                            showAssignTakziranDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text("Simpan Takziran", fontSize = 12.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAssignTakziranDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    // Modal Edit Modifier Dialog
    if (showEditModifierDialog) {
        var modifierVal by remember { mutableStateOf(currentScore.customScoreModifier.toString()) }

        AlertDialog(
            onDismissRequest = { showEditModifierDialog = false },
            title = { Text("Penyesuaian Skor Kegiatan", fontWeight = FontWeight.Bold, fontSize = 15.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pemberian nilai khusus (+ / -) dari pengurus/ustaz untuk ${student.fullName}:", fontSize = 11.sp)
                    OutlinedTextField(
                        value = modifierVal,
                        onValueChange = { modifierVal = it },
                        label = { Text("Nilai Tambahan/Pengurangan (misal: +5 atau -10)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val num = modifierVal.toDoubleOrNull() ?: 0.0
                        onUpdateCustomModifier(student.id, num)
                        showEditModifierDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Text("Simpan Penyesuaian", fontSize = 12.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditModifierDialog = false }) { Text("Batal") }
            }
        )
    }

    // Modal Catat Pelanggaran dengan Detail Kegiatan & Konteks
    if (showAddViolationDialog) {
        val todayStr = remember { SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("id-ID")).format(Date()) }
        val nowTimeStr = remember { SimpleDateFormat("dd MMM yyyy • HH:mm 'WIB'", Locale.forLanguageTag("id-ID")).format(Date()) }
        var activityNameState by remember { mutableStateOf("Jamaah Salat Subuh") }
        var categoryState by remember { mutableStateOf(DisciplineActivityCategories.IBADAH_JAMAAH) }
        var incidentTimeState by remember { mutableStateOf(nowTimeStr) }
        var locationState by remember { mutableStateOf("Masjid Pondok Al-Mustaqim") }
        var chronologyState by remember { mutableStateOf("") }
        var severityState by remember { mutableStateOf(ViolationSeverity.RINGAN) }
        var sanctionState by remember { mutableStateOf("Membaca & menyetorkan Surat Al-Mulk") }
        val recorderFull = remember(currentUser) { "${currentUser.name} (${currentUser.role.title})" }

        AlertDialog(
            onDismissRequest = { showAddViolationDialog = false },
            title = { Text("Catat Pelanggaran: ${student.fullName}", fontWeight = FontWeight.Bold, fontSize = 15.sp) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = activityNameState,
                        onValueChange = { activityNameState = it },
                        label = { Text("Nama Kegiatan yang Dilanggar") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Kategori Kegiatan:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(DisciplineActivityCategories.ALL) { cat ->
                            FilterChip(
                                selected = categoryState == cat,
                                onClick = { categoryState = cat },
                                label = { Text(cat, fontSize = 10.sp) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = incidentTimeState,
                        onValueChange = { incidentTimeState = it },
                        label = { Text("Waktu & Tanggal Kejadian") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = locationState,
                        onValueChange = { locationState = it },
                        label = { Text("Lokasi Kejadian") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = chronologyState,
                        onValueChange = { chronologyState = it },
                        label = { Text("Kronologi / Keterangan Pengurus") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Tingkat Pelanggaran:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ViolationSeverity.entries) { sev ->
                            FilterChip(
                                selected = severityState == sev,
                                onClick = { severityState = sev },
                                label = { Text("${sev.name} (+${sev.basePoints})", fontSize = 10.sp) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = sanctionState,
                        onValueChange = { sanctionState = it },
                        label = { Text("Sanksi / Takzir Edukatif") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (activityNameState.isNotBlank()) {
                            val cleanSanction = sanctionState.ifBlank { "Pembinaan adab & takzir edukatif" }
                            onAddViolation(
                                DisciplineViolationItem(
                                    id = "viol_${System.currentTimeMillis().toString().takeLast(8)}",
                                    studentId = student.id,
                                    studentName = student.fullName,
                                    violationTitle = activityNameState.trim(),
                                    severity = severityState,
                                    points = severityState.basePoints,
                                    sanction = cleanSanction,
                                    date = todayStr,
                                    reportedBy = recorderFull,
                                    status = TakziranSanctionStatus.PENDING.label,
                                    activityName = activityNameState.trim(),
                                    activityCategory = categoryState,
                                    incidentTime = incidentTimeState.ifBlank { todayStr },
                                    location = locationState.ifBlank { "Lingkungan Pesantren" },
                                    chronologyNote = chronologyState.trim(),
                                    recordedBy = recorderFull,
                                    sanctionDescription = cleanSanction,
                                    sanctionStatus = TakziranSanctionStatus.PENDING
                                )
                            )
                            showAddViolationDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Simpan Pelanggaran", fontSize = 12.sp)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showAddViolationDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Batal")
                }
            }
        )
    }

    // Modal Catat Prestasi
    if (showAddAchievementDialog) {
        var titleState by remember { mutableStateOf("Juara 1 Setoran Tahfidz Mingguan") }
        var categoryState by remember { mutableStateOf("Tahfidz & Akhlak") }
        var pointsState by remember { mutableStateOf("15") }
        var notesState by remember { mutableStateOf("Disiplin hadir di saf pertama & lancar murajaah") }
        val todayStr = remember { SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("id-ID")).format(Date()) }

        AlertDialog(
            onDismissRequest = { showAddAchievementDialog = false },
            title = { Text("Catat Prestasi: ${student.fullName}", fontWeight = FontWeight.Bold, fontSize = 15.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = titleState,
                        onValueChange = { titleState = it },
                        label = { Text("Nama Prestasi / Apresiasi") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = categoryState,
                            onValueChange = { categoryState = it },
                            label = { Text("Kategori") },
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = pointsState,
                            onValueChange = { pointsState = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Poin (+)") },
                            modifier = Modifier.width(96.dp)
                        )
                    }
                    OutlinedTextField(
                        value = notesState,
                        onValueChange = { notesState = it },
                        label = { Text("Catatan Apresiasi") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (titleState.isNotBlank()) {
                            onAddAchievement(
                                DisciplineAchievementItem(
                                    id = "achv_${System.currentTimeMillis().toString().takeLast(6)}",
                                    studentId = student.id,
                                    achievementTitle = titleState,
                                    category = categoryState.ifBlank { "Kedisiplinan" },
                                    rewardPoints = pointsState.toIntOrNull() ?: 10,
                                    date = todayStr,
                                    awardedBy = "${currentUser.name} (${currentUser.role.title})",
                                    notes = notesState
                                )
                            )
                            showAddAchievementDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Text("Simpan Prestasi", fontSize = 12.sp)
                }
            },
            dismissButton = { TextButton(onClick = { showAddAchievementDialog = false }) { Text("Batal") } }
        )
    }
}

@Composable
fun ScoreComponentItem(
    title: String,
    score: Double,
    weightText: String,
    color: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = title, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Text(text = "$score / 100", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = color)
        }
        LinearProgressIndicator(
            progress = { (score / 100.0).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape),
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
        Text(text = weightText, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun TakziranCard(
    item: TakziranItem,
    violationDetails: List<TakziranAttendanceViolationDetail> = item.attendanceViolationDetails,
    canManage: Boolean,
    onUpdateStatus: (TakziranStatus) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("takziran_card_${item.id}"),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.studentName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${item.className.ifBlank { "Santri" }} • Skor: ${item.scoreAtAssignment}/100 • ${item.dateAssigned}",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = when (item.status) {
                        TakziranStatus.SELESAI -> StatusSuccessContainer
                        TakziranStatus.SEDANG_DIJALANI -> Color(0xFFFEF3C7)
                        else -> Color(0xFFFEE2E2)
                    }
                ) {
                    Text(
                        text = item.status.label,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = when (item.status) {
                            TakziranStatus.SELESAI -> Color(0xFF0E7490)
                            TakziranStatus.SEDANG_DIJALANI -> Color(0xFFB45309)
                            else -> Color(0xFF991B1B)
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = "Hukuman Takzir: ${item.punishmentDescription}",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF991B1B)
            )

            AttendanceViolationDetailSection(
                details = violationDetails,
                emptyHint = "Ditentukan dari akumulasi poin kedisiplinan / evaluasi mingguan."
            )

            if (item.notes.isNotBlank()) {
                Text(text = "Catatan: ${item.notes}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            if (canManage && item.status != TakziranStatus.SELESAI) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = { onUpdateStatus(TakziranStatus.SELESAI) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF06B6D4)),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Mark Selesai (Lunas)", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun AttendanceViolationDetailSection(
    details: List<TakziranAttendanceViolationDetail>,
    emptyHint: String? = null,
    maxVisible: Int = 6
) {
    val aggregatedItems = remember(details) {
        DisciplineActivityRecapAggregator.aggregateFromViolationDetails(details)
    }
    var expanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("attendance_violation_detail_section"),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.EventBusy,
                        contentDescription = null,
                        tint = if (aggregatedItems.isNotEmpty()) Color(0xFFDC2626) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (aggregatedItems.isNotEmpty()) {
                            "Rekap Ketidakhadiran per Kegiatan (${details.size}x)"
                        } else {
                            "Rekap Ketidakhadiran per Kegiatan"
                        },
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (aggregatedItems.isEmpty()) {
                if (!emptyHint.isNullOrBlank()) {
                    Text(
                        text = emptyHint,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val visibleItems = if (expanded) aggregatedItems else aggregatedItems.take(maxVisible)
                visibleItems.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFDC2626))
                            )
                            Text(
                                text = item.activityLabel,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFFFEE2E2)
                        ) {
                            Text(
                                text = "${item.totalCount}x",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFFDC2626),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (aggregatedItems.size > maxVisible) {
                    TextButton(
                        onClick = { expanded = !expanded },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = if (expanded) {
                                "Tampilkan lebih ringkas"
                            } else {
                                "Lihat semua (${aggregatedItems.size - maxVisible} kegiatan lainnya)"
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CoachingFilterChipRow(
    selectedFilter: DisciplineCoachingFilter,
    allCount: Int,
    pendingCount: Int,
    completedCount: Int,
    onSelectFilter: (DisciplineCoachingFilter) -> Unit
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val counts = mapOf(
            DisciplineCoachingFilter.ALL to allCount,
            DisciplineCoachingFilter.PENDING to pendingCount,
            DisciplineCoachingFilter.COMPLETED to completedCount
        )
        items(DisciplineCoachingFilter.entries) { filter ->
            val selected = selectedFilter == filter
            val count = counts[filter] ?: 0
            FilterChip(
                selected = selected,
                onClick = { onSelectFilter(filter) },
                modifier = Modifier.testTag("discipline_filter_${filter.name.lowercase()}"),
                label = {
                    Text(
                        text = "${filter.label} ($count)",
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = EmeraldPrimary,
                    selectedLabelColor = Color.White
                )
            )
        }
    }
}

@Composable
fun DetailedViolationCoachingCard(
    violation: DisciplineViolationItem,
    displayStudentName: String,
    canManage: Boolean,
    onMarkCompleted: () -> Unit,
    onMarkInProgress: () -> Unit = {},
    onSendWaGuardian: () -> Unit
) {
    val (statusBg, statusColor) = when (violation.sanctionStatus) {
        TakziranSanctionStatus.COMPLETED -> StatusSuccessContainer to StatusSuccess
        TakziranSanctionStatus.IN_PROGRESS -> StatusWarningContainer to StatusWarning
        TakziranSanctionStatus.PENDING -> StatusErrorContainer to StatusError
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("detailed_violation_card_${violation.id}"),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (violation.isSanctionCompleted) StatusSuccess.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayStudentName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = violation.effectiveActivityName,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        color = Color(0xFF991B1B)
                    )
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(shape = RoundedCornerShape(6.dp), color = statusBg) {
                        Text(
                            text = violation.sanctionStatus.label,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFDC2626)) {
                        Text(
                            text = "+${violation.points} Poin",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(5.dp), color = EmeraldContainer) {
                    Text(
                        text = violation.activityCategory,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = "${violation.effectiveIncidentTime} • ${violation.effectiveLocation}",
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }

            if (violation.chronologyNote.isNotBlank()) {
                Text(
                    text = "Kronologi: ${violation.chronologyNote}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Takzir Edukatif: ${violation.effectiveSanctionDescription}",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EmeraldPrimary
                    )
                    Text(
                        text = "Dicatat oleh: ${violation.effectiveRecordedBy}",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (violation.isSanctionCompleted && violation.verifiedBy.isNotBlank()) {
                        Text(
                            text = "Selesai diverifikasi: ${violation.verifiedBy}${if (violation.completedAt.isNotBlank()) " (${violation.completedAt})" else ""}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = StatusSuccess
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onSendWaGuardian,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("send_discipline_wa_${violation.id}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Chat,
                        contentDescription = "Kirim Info Pembinaan ke WA Wali",
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Kirim Info Pembinaan ke WA Wali",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (canManage && !violation.isSanctionCompleted) {
                    if (violation.sanctionStatus == TakziranSanctionStatus.PENDING) {
                        OutlinedButton(
                            onClick = onMarkInProgress,
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("mark_sanction_progress_${violation.id}")
                        ) {
                            Text("Proses", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Button(
                        onClick = onMarkCompleted,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("mark_sanction_completed_${violation.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Tandai Takzir Selesai",
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Tandai Takzir Selesai",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SimpleViolationCard(violation: DisciplineViolationItem) {
    DetailedViolationCoachingCard(
        violation = violation,
        displayStudentName = violation.studentName.ifBlank { "Santri" },
        canManage = false,
        onMarkCompleted = {},
        onSendWaGuardian = {}
    )
}

@Composable
fun SimpleAchievementCard(achievement: DisciplineAchievementItem) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFE0F2FE)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.EmojiEvents,
                    contentDescription = null,
                    tint = Color(0xFF0284C7),
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = achievement.achievementTitle,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = Color(0xFF0369A1)
                )
                Text(
                    text = "${achievement.category} • ${achievement.notes}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${achievement.date} • Diberikan: ${achievement.awardedBy}",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color(0xFF0284C7)
            ) {
                Text(
                    text = "🏆 +${achievement.rewardPoints}",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    softWrap = false,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }
    }
}
