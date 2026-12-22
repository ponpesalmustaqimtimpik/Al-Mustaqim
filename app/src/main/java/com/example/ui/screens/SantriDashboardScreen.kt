package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.*
import com.example.ui.MainNavigationTab
import com.example.ui.components.DigitalKtsFlipCard
import com.example.ui.components.RoleResponsiveModulesHubCard
import com.example.ui.components.StudentGuardianCredentialSectionCard
import com.example.ui.components.DashboardQuickActionFab
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SantriDashboardScreen(
    currentUser: UserProfile,
    students: List<Student>,
    student: Student? = null,
    hafalanRecords: List<HafalanRecord>,
    attendanceRecords: List<AttendanceRecord>,
    madinAttendanceRecords: List<MadinAttendanceRecord> = emptyList(),
    schoolAttendanceRecords: List<SchoolAttendanceRecord> = emptyList(),
    madinSessions: List<MadinSession> = emptyList(),
    announcements: List<Announcement>,
    disciplineViolations: List<DisciplineViolationItem> = emptyList(),
    disciplineAchievements: List<DisciplineAchievementItem> = emptyList(),
    disciplineSummary: StudentDisciplineSummary? = null,
    onRefreshAnnouncements: () -> Unit = {},
    onRefreshDiscipline: () -> Unit = {},
    onRequestLeaveClick: () -> Unit = {},
    onNavigateToTab: (MainNavigationTab) -> Unit = {},
    embedInParentScroll: Boolean = false
) {
    val resolvedStudent = student
        ?: students.find { currentUser.linkedStudentId != null && it.id == currentUser.linkedStudentId }
        ?: students.find { it.id == currentUser.id }
        ?: students.find { currentUser.phone.isNotBlank() && it.guardianPhone == currentUser.phone }

    if (resolvedStudent == null) {
        UnlinkedStudentProfileScreen(
            currentUser = currentUser,
            onNavigateToTab = onNavigateToTab
        )
        return
    }

    val selectedStudent = resolvedStudent
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedAnnouncementForDetail by remember { mutableStateOf<Announcement?>(null) }
    var selectedHafalanForDetail by remember { mutableStateOf<HafalanRecord?>(null) }
    var selectedViolationForDetail by remember { mutableStateOf<DisciplineViolationItem?>(null) }
    var selectedAchievementForDetail by remember { mutableStateOf<DisciplineAchievementItem?>(null) }
    var disciplineTabFilter by remember { mutableIntStateOf(0) } // 0: Semua, 1: Pelanggaran, 2: Prestasi

    val myHafalan = remember(hafalanRecords, selectedStudent.id) {
        hafalanRecords.filter { it.studentId == selectedStudent.id }
    }
    val myDailyAttendance = remember(attendanceRecords, selectedStudent.id) {
        attendanceRecords.filter { it.studentId == selectedStudent.id }
    }
    val myMadinAttendance = remember(madinAttendanceRecords, selectedStudent.id) {
        madinAttendanceRecords.filter { it.studentId == selectedStudent.id }
    }
    val mySchoolAttendance = remember(schoolAttendanceRecords, selectedStudent.id) {
        schoolAttendanceRecords.filter { it.studentId == selectedStudent.id }
    }
    val myViolations = remember(disciplineViolations, selectedStudent.id) {
        disciplineViolations.filter { it.studentId == selectedStudent.id }
    }
    val myAchievements = remember(disciplineAchievements, selectedStudent.id) {
        disciplineAchievements.filter { it.studentId == selectedStudent.id }
    }
    val myActivityRecap = remember(
        selectedStudent,
        myViolations,
        myDailyAttendance,
        myMadinAttendance,
        mySchoolAttendance
    ) {
        DisciplineActivityRecapAggregator.aggregateForStudent(
            studentId = selectedStudent.id,
            studentName = selectedStudent.fullName,
            className = selectedStudent.className,
            roomName = selectedStudent.roomName,
            violations = myViolations,
            attendanceRecords = myDailyAttendance,
            madinAttendanceRecords = myMadinAttendance,
            schoolAttendanceRecords = mySchoolAttendance
        )
    }
    var showRawViolationHistory by remember(selectedStudent.id) { mutableStateOf(false) }
    val myDisciplineSummary = remember(disciplineSummary, myViolations, myAchievements, selectedStudent) {
        disciplineSummary ?: run {
            val totalPts = myViolations.sumOf { it.points }
            val cat = when {
                totalPts >= 100 -> "Peringatan Terakhir (SP 3)"
                totalPts >= 60 -> "Peringatan Keras (SP 2)"
                totalPts >= 30 -> "Peringatan Tertulis (SP 1)"
                totalPts > 0 -> "Pembinaan Ringan"
                else -> "Tertib / Sangat Baik"
            }
            StudentDisciplineSummary(
                studentId = selectedStudent.id,
                studentName = selectedStudent.fullName,
                studentNis = selectedStudent.nis,
                currentViolationPoints = totalPts,
                totalAchievements = myAchievements.size,
                statusCategory = cat
            )
        }
    }

    val tabs = listOf(
        "Ikhtisar & Tahfidz",
        "Kedisiplinan & Poin (${myDisciplineSummary.currentViolationPoints} Pts)",
        "Madrasah Diniyah",
        "Presensi & Kegiatan",
        "Pengumuman (${announcements.size})"
    )

    BoxWithConstraints(
        modifier = (if (embedInParentScroll) {
            Modifier.fillMaxWidth().heightIn(max = 760.dp)
        } else {
            Modifier.fillMaxSize()
        }).testTag("santri_dashboard_screen")
    ) {
        val isWide = maxWidth >= 640.dp

        LazyColumn(
            modifier = if (embedInParentScroll) Modifier.fillMaxWidth().heightIn(max = 760.dp) else Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
        ) {
            // Welcome Card & E-KTS Flip Card (Side-by-side on wide screens)
            item {
                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = EmeraldContainer.copy(alpha = 0.45f)),
                                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Surface(
                                                shape = CircleShape,
                                                color = EmeraldPrimary,
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        Icons.Default.School,
                                                        contentDescription = null,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Column {
                                                Text(
                                                    text = "Ahlan wa Sahlan,",
                                                    fontSize = 10.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = selectedStudent.fullName,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = TextPrimary
                                                )
                                            }
                                        }
                                        Text(
                                            text = selectedStudent.roomName,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = EmeraldPrimary
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "NIS: ${selectedStudent.nis} • ${selectedStudent.className}",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onRequestLeaveClick,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("btn_santri_request_leave")
                                ) {
                                    Icon(Icons.Default.DepartureBoard, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Ajukan Izin", fontSize = 11.sp)
                                }

                                OutlinedButton(
                                    onClick = { onNavigateToTab(MainNavigationTab.EDUCATION) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(15.dp), tint = EmeraldPrimary)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Setor Hafalan", fontSize = 11.sp)
                                }

                                OutlinedButton(
                                    onClick = { onNavigateToTab(MainNavigationTab.FINANCE) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("btn_santri_pocket_money")
                                ) {
                                    Icon(Icons.Default.Savings, contentDescription = null, modifier = Modifier.size(15.dp), tint = DanaBlue)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Tabungan", fontSize = 11.sp, color = DanaBlue)
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            DigitalKtsFlipCard(student = selectedStudent)
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = EmeraldContainer.copy(alpha = 0.45f)),
                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Surface(
                                            shape = CircleShape,
                                            color = EmeraldPrimary,
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    Icons.Default.School,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = "Ahlan, ${selectedStudent.fullName}",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = TextPrimary
                                            )
                                            Text(
                                                text = "NIS: ${selectedStudent.nis} • ${selectedStudent.className}",
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Text(
                                        text = selectedStudent.roomName,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldPrimary
                                    )
                                }
                            }
                        }

                        DigitalKtsFlipCard(student = selectedStudent)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onRequestLeaveClick,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("btn_santri_request_leave")
                            ) {
                                Icon(Icons.Default.DepartureBoard, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Ajukan Izin", fontSize = 11.sp)
                            }

                            OutlinedButton(
                                onClick = { onNavigateToTab(MainNavigationTab.EDUCATION) },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(15.dp), tint = EmeraldPrimary)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Setor Hafalan", fontSize = 11.sp)
                            }

                            OutlinedButton(
                                onClick = { onNavigateToTab(MainNavigationTab.FINANCE) },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("btn_santri_pocket_money")
                            ) {
                                Icon(Icons.Default.Savings, contentDescription = null, modifier = Modifier.size(15.dp), tint = DanaBlue)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Tabungan", fontSize = 11.sp, color = DanaBlue)
                            }
                        }
                    }
                }
            }

            // Menu Lengkap Santri (Hanya Tampil di Dashboard)
            item {
                RoleResponsiveModulesHubCard(
                    currentUser = currentUser,
                    onNavigateToTab = onNavigateToTab,
                    onOpenRoleSwitcher = {}
                )
            }

        // Tab Navigation
        item {
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = EmeraldPrimary,
                edgePadding = 0.dp
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = {
                            Text(
                                text = title,
                                fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 11.sp
                            )
                        }
                    )
                }
            }
        }

        // Tab Content Sections
        when (selectedTab) {
            0 -> {
                // Tahfidz Al-Qur'an Progress
                item {
                    TahfidzAcademicProgressCard(
                        student = selectedStudent,
                        hafalanRecords = myHafalan
                    )
                }

                // Ringkasan Poin Kedisiplinan & Safe Quota
                item {
                    SantriDisciplineOverviewCard(
                        summary = myDisciplineSummary,
                        onOpenDisciplineTab = { selectedTab = 1 }
                    )
                }

                item {
                    Text(
                        text = "Riwayat Setoran Tahfidz Terbaru (Firestore)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (myHafalan.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("Belum ada catatan setoran tahfidz tercatat di Cloud.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                } else {
                    items(myHafalan.take(5)) { record ->
                        HafalanRecordCard(record = record, onClick = { selectedHafalanForDetail = record })
                    }
                }
            }

            1 -> {
                // Pelacakan Poin Kedisiplinan & Prestasi (Real-time Cloud Firestore)
                item {
                    DisciplinePointsDetailHeaderCard(
                        summary = myDisciplineSummary,
                        violationsCount = myViolations.size,
                        achievementsCount = myAchievements.size,
                        onRefresh = onRefreshDiscipline
                    )
                }

                // Filter Selector (Semua, Pelanggaran, Prestasi)
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = disciplineTabFilter == 0,
                            onClick = { disciplineTabFilter = 0 },
                            label = { Text("Semua (${myViolations.size + myAchievements.size})", fontSize = 11.sp) },
                            leadingIcon = if (disciplineTabFilter == 0) {
                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp)) }
                            } else null
                        )
                        FilterChip(
                            selected = disciplineTabFilter == 1,
                            onClick = { disciplineTabFilter = 1 },
                            label = { Text("Pelanggaran (${myViolations.size})", fontSize = 11.sp) },
                            leadingIcon = if (disciplineTabFilter == 1) {
                                { Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(14.dp), tint = StatusWarning) }
                            } else null
                        )
                        FilterChip(
                            selected = disciplineTabFilter == 2,
                            onClick = { disciplineTabFilter = 2 },
                            label = { Text("Prestasi (${myAchievements.size})", fontSize = 11.sp) },
                            leadingIcon = if (disciplineTabFilter == 2) {
                                { Icon(Icons.Default.EmojiEvents, contentDescription = null, modifier = Modifier.size(14.dp), tint = GoldAccent) }
                            } else null
                        )
                    }
                }

                // Display items based on filter
                when (disciplineTabFilter) {
                    0 -> {
                        if (myActivityRecap.totalCount == 0 && myAchievements.isEmpty()) {
                            item {
                                EmptyDisciplineCard(message = "Alhamdulillah! Tidak ada catatan ketidakhadiran/takzir aktif dan belum ada catatan prestasi tercatat.")
                            }
                        } else {
                            if (myActivityRecap.totalCount > 0) {
                                item {
                                    DisciplineActivityRecapCard(
                                        recap = myActivityRecap,
                                        showStudentHeader = false,
                                        canManage = false
                                    )
                                }
                                if (myViolations.isNotEmpty()) {
                                    item {
                                        TextButton(
                                            onClick = { showRawViolationHistory = !showRawViolationHistory },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("toggle_santri_violation_history")
                                        ) {
                                            Text(
                                                text = if (showRawViolationHistory) {
                                                    "Sembunyikan Rincian Kronologi (${myViolations.size})"
                                                } else {
                                                    "Lihat Rincian Kronologi (${myViolations.size} Catatan)"
                                                },
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = EmeraldPrimary
                                            )
                                        }
                                    }
                                    if (showRawViolationHistory) {
                                        items(myViolations, key = { "santri_v_${it.id}" }) { v ->
                                            SantriViolationCard(violation = v, onClick = { selectedViolationForDetail = v })
                                        }
                                    }
                                }
                            }
                            if (myAchievements.isNotEmpty()) {
                                item {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Catatan Prestasi (${myAchievements.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldPrimary
                                    )
                                }
                                items(myAchievements) { a ->
                                    SantriAchievementCard(achievement = a, onClick = { selectedAchievementForDetail = a })
                                }
                            }
                        }
                    }
                    1 -> {
                        if (myActivityRecap.totalCount == 0) {
                            item {
                                EmptyDisciplineCard(message = "Alhamdulillah! Tidak ada riwayat ketidakhadiran/takzir tercatat. Tetap pertahankan predikat santri tertib!")
                            }
                        } else {
                            item {
                                DisciplineActivityRecapCard(
                                    recap = myActivityRecap,
                                    showStudentHeader = false,
                                    canManage = false
                                )
                            }
                            if (myViolations.isNotEmpty()) {
                                item {
                                    TextButton(
                                        onClick = { showRawViolationHistory = !showRawViolationHistory },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("toggle_santri_violation_history_tab1")
                                    ) {
                                        Text(
                                            text = if (showRawViolationHistory) {
                                                "Sembunyikan Rincian Kronologi (${myViolations.size})"
                                            } else {
                                                "Lihat Rincian Kronologi (${myViolations.size} Catatan)"
                                            },
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = EmeraldPrimary
                                        )
                                    }
                                }
                                if (showRawViolationHistory) {
                                    items(myViolations, key = { "santri_v1_${it.id}" }) { v ->
                                        SantriViolationCard(violation = v, onClick = { selectedViolationForDetail = v })
                                    }
                                }
                            }
                        }
                    }
                    2 -> {
                        if (myAchievements.isEmpty()) {
                            item {
                                EmptyDisciplineCard(message = "Belum ada catatan prestasi atau penghargaan yang tercatat untuk santri ini.")
                            }
                        } else {
                            items(myAchievements) { a ->
                                SantriAchievementCard(achievement = a, onClick = { selectedAchievementForDetail = a })
                            }
                        }
                    }
                }
            }

            2 -> {
                // Madrasah Diniyah (Madin) Academic Progress
                item {
                    MadinAcademicOverviewCard(
                        student = selectedStudent,
                        attendanceRecords = myMadinAttendance
                    )
                }

                item {
                    Text(
                        text = "Jadwal 4 Sesi Kitab Kuning Harian",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                items(madinSessions) { session ->
                    MadinSessionCard(session = session)
                }
            }

            3 -> {
                // Presensi Santri & Sekolah Formal
                item {
                    AttendanceAndSchoolProgressCard(
                        dailyAttendance = myDailyAttendance,
                        schoolAttendance = mySchoolAttendance,
                        onOpenAttendanceTab = { onNavigateToTab(MainNavigationTab.ATTENDANCE) }
                    )
                }

                item {
                    Text(
                        text = "Log Presensi Kegiatan Terbaru",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (myDailyAttendance.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(modifier = Modifier.padding(20.dp), contentAlignment = Alignment.Center) {
                                Text("Belum ada log presensi harian.", fontSize = 12.sp)
                            }
                        }
                    }
                } else {
                    items(myDailyAttendance.take(5)) { att ->
                        DailyAttendanceLogCard(record = att)
                    }
                }
            }

            4 -> {
                // Pengumuman Pesantren dari Cloud Firestore
                item {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = EmeraldContainer.copy(alpha = 0.35f)),
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Papan Pengumuman Pesantren",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = "Informasi akademik & jadwal resmi disinkronkan dari Cloud Firestore.",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = onRefreshAnnouncements) {
                                Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = EmeraldPrimary)
                            }
                        }
                    }
                }

                if (announcements.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Default.Campaign, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(36.dp))
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("Tidak ada pengumuman baru di Firestore.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                } else {
                    items(announcements) { anc ->
                        PesantrenAnnouncementCard(
                            announcement = anc,
                            onReadMore = { selectedAnnouncementForDetail = anc }
                        )
                    }
                }
            }
        }

        // Kredensial Login Santri
        item {
            Spacer(modifier = Modifier.height(6.dp))
            StudentGuardianCredentialSectionCard(
                student = selectedStudent,
                currentUser = currentUser
            )
        }
    }

        // Floating Action Button (FAB) Speed Dial for Quick Tasks
        DashboardQuickActionFab(
            currentUser = currentUser,
            onAddNewSantri = { onNavigateToTab(MainNavigationTab.STUDENTS) },
            onRecordPayment = { onNavigateToTab(MainNavigationTab.FINANCE) },
            onCreatePermissionSlip = onRequestLeaveClick,
            onAddHafalan = { onNavigateToTab(MainNavigationTab.EDUCATION) },
            modifier = Modifier.align(Alignment.BottomEnd)
        )
    }

    // Modal Detail Pengumuman
    selectedAnnouncementForDetail?.let { anc ->
        AnnouncementDetailDialog(
            announcement = anc,
            onDismiss = { selectedAnnouncementForDetail = null }
        )
    }

    // Modal Detail Setoran Tahfidz
    selectedHafalanForDetail?.let { hafalan ->
        HafalanDetailDialog(
            record = hafalan,
            onDismiss = { selectedHafalanForDetail = null }
        )
    }

    // Modal Detail Pelanggaran Kedisiplinan
    selectedViolationForDetail?.let { violation ->
        ViolationDetailDialog(
            violation = violation,
            onDismiss = { selectedViolationForDetail = null }
        )
    }

    // Modal Detail Prestasi / Penghargaan
    selectedAchievementForDetail?.let { achievement ->
        AchievementDetailDialog(
            achievement = achievement,
            onDismiss = { selectedAchievementForDetail = null }
        )
    }
}
