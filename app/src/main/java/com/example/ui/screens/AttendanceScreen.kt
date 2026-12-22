package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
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
import com.example.data.model.*
import com.example.data.repository.SimpRepository
import com.example.ui.components.ClassMonthlyAttendanceBarChart
import com.example.ui.components.TodayActivitiesOverviewCard
import com.example.ui.components.TodayActivityScheduleItem
import com.example.ui.theme.EmeraldPrimary
import com.example.util.AttendanceTimeWindowHelper
import com.example.util.AttendanceWindowSettings
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttendanceScreen(
    currentUser: UserProfile,
    students: List<Student>,
    attendanceRecords: List<AttendanceRecord>,
    permanentAttendanceStatuses: Map<String, AttendanceStatus> = emptyMap(),
    permanentMadinStatuses: Map<String, AttendanceStatus> = emptyMap(),
    disciplineRecords: List<DisciplineRecord>,
    leaveRequests: List<LeaveRequest>,
    madinClasses: List<MadinClass> = emptyList(),
    madinSessions: List<MadinSession> = emptyList(),
    dailyLessons: List<DailyLesson> = emptyList(),
    madinAttendanceRecords: List<MadinAttendanceRecord> = emptyList(),
    schoolAttendanceRecords: List<SchoolAttendanceRecord> = emptyList(),
    formalSchoolClasses: List<String> = emptyList(),
    formalSchoolSubjects: List<String> = emptyList(),
    formalSchoolPeriods: List<String> = emptyList(),
    showLeaveRequestDialog: Boolean,
    initialSubTab: Int? = null,
    onConsumeInitialSubTab: () -> Unit = {},
    onOpenLeaveDialog: (Boolean) -> Unit,
    onSubmitLeaveRequest: (LeaveRequest) -> Unit,
    onUpdateLeaveStatus: (String, LeaveStatus, String?) -> Unit,
    onMarkLeaveReturned: (String) -> Unit = {},
    onRecordOverstayToTakziran: (LeaveRequest, Long) -> Unit = { _, _ -> },
    onEvaluateLeaveDeadlines: (Boolean) -> Unit = {},
    onRecordMadinAttendance: (List<MadinAttendanceRecord>) -> Unit = {},
    onRecordSchoolAttendance: (List<SchoolAttendanceRecord>) -> Unit = {},
    onRecordJamaahAttendance: (List<AttendanceRecord>) -> Unit = {},
    onSetAttendanceStatusPermanent: (AttendanceRecord) -> Unit = {},
    onSetMadinAttendanceStatusPermanent: (MadinAttendanceRecord) -> Unit = {},
    onUpdateMadinSession: (String, String, String, String) -> Unit = { _, _, _, _ -> },
    onRecordDailyAttendance: (List<AttendanceRecord>) -> Unit = {},
    onUpdateAttendanceStatus: (String, AttendanceStatus, String?) -> Unit = { _, _, _ -> },
    onDeleteAttendanceRecord: (String) -> Unit = {},
    weeklyAttendanceArchives: List<WeeklyAttendanceArchive> = emptyList(),
    onProcessSundayReset: () -> Unit = {},
    isAutoFillEnabled: Boolean = true,
    autoFillStatuses: List<ScheduledActivityAutoFillStatus> = emptyList(),
    onToggleAutoFill: (Boolean) -> Unit = {},
    onTriggerAutoFillOverdue: (Boolean) -> Unit = {},
    onTriggerAutoFillSingle: (String) -> Unit = {},
    attendanceWindowSettings: AttendanceWindowSettings = AttendanceWindowSettings()
) {
    val subTabMeta = remember {
        listOf(
            "Jamaah" to Icons.Default.Mosque,
            "Kegiatan" to Icons.Default.EventAvailable,
            "Absen Malam" to Icons.Default.Bedtime,
            "Madin 4 Sesi" to Icons.AutoMirrored.Filled.MenuBook,
            "Izin" to Icons.Default.DepartureBoard,
            "Grafik" to Icons.Default.BarChart,
            "Disiplin" to Icons.Default.Gavel,
            "Arsip" to Icons.Default.HistoryEdu
        )
    }

    var selectedSubTab by remember(currentUser.role) {
        mutableIntStateOf(
            (initialSubTab ?: when (currentUser.role) {
                UserRole.STUDENT_OFFICER -> 0
                UserRole.STUDENT, UserRole.GUARDIAN -> 4
                else -> 0
            }).coerceIn(0, subTabMeta.lastIndex)
        )
    }
    LaunchedEffect(initialSubTab) {
        if (initialSubTab != null) {
            selectedSubTab = initialSubTab.coerceIn(0, subTabMeta.lastIndex)
            onConsumeInitialSubTab()
        }
    }

    var nowMinutes by remember { mutableIntStateOf(AttendanceTimeWindowHelper.currentMinutesOfDay()) }
    var currentWibTime by remember { mutableStateOf(AttendanceTimeWindowHelper.formatCurrentWibTime()) }
    var todayDateShort by remember { mutableStateOf(AttendanceTimeWindowHelper.formatDateShort()) }
    var todayDateFull by remember { mutableStateOf(AttendanceTimeWindowHelper.formatDateFull()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            nowMinutes = AttendanceTimeWindowHelper.currentMinutesOfDay()
            currentWibTime = AttendanceTimeWindowHelper.formatCurrentWibTime()
            todayDateShort = AttendanceTimeWindowHelper.formatDateShort()
            todayDateFull = AttendanceTimeWindowHelper.formatDateFull()
        }
    }

    val jamaahSchedules = remember {
        DAILY_JAMAAH_ONLY_SESSIONS.map { AttendanceTimeWindowHelper.resolveJamaahSchedule(it) }
    }
    val kegiatanSchedules = remember {
        DAILY_KEGIATAN_ONLY_SESSIONS.map { AttendanceTimeWindowHelper.resolveJamaahSchedule(it) }
    }

    var selectedJamaahSessionIndex by remember {
        mutableIntStateOf(
            AttendanceTimeWindowHelper.findBestInitialIndex(
                schedules = jamaahSchedules,
                settings = attendanceWindowSettings,
                userRole = currentUser.role,
                nowMinutes = nowMinutes
            )
        )
    }
    var selectedKegiatanSessionIndex by remember {
        mutableIntStateOf(
            AttendanceTimeWindowHelper.findBestInitialIndex(
                schedules = kegiatanSchedules,
                settings = attendanceWindowSettings,
                userRole = currentUser.role,
                nowMinutes = nowMinutes
            )
        )
    }

    // Index sekali (O(N)) jumlah santri yang sudah dikonfirmasi pengurus hari ini per sesi
    val todayOfficerCountBySession = remember(attendanceRecords, todayDateShort) {
        val map = HashMap<String, MutableSet<String>>(16)
        for (rec in attendanceRecords) {
            if (AttendanceTimeWindowHelper.isSameDate(rec.date, todayDateShort) &&
                !AttendanceTimeWindowHelper.isAutoFillAttendanceNote(rec.notes)
            ) {
                val key = SimpRepository.canonicalSessionKey(rec.sessionName)
                map.getOrPut(key) { HashSet() }.add(rec.studentId)
            }
        }
        map.mapValues { it.value.size }
    }

    val todayJamaahItems = remember(
        todayOfficerCountBySession,
        students.size,
        selectedJamaahSessionIndex
    ) {
        val total = students.size
        DAILY_JAMAAH_ONLY_SESSIONS.mapIndexed { idx, sessionName ->
            val key = SimpRepository.canonicalSessionKey(sessionName)
            val officerCount = todayOfficerCountBySession[key] ?: 0
            TodayActivityScheduleItem(
                id = "jamaah_$idx",
                title = sessionName,
                shortLabel = sessionName,
                categoryLabel = "Jamaah",
                schedule = jamaahSchedules[idx],
                targetSubTab = 0,
                targetSessionIndex = idx,
                isRecordedByOfficer = officerCount > 0,
                officerRecordedCount = officerCount,
                totalStudents = total,
                isSelectedNow = selectedJamaahSessionIndex == idx
            )
        }
    }

    val todayKegiatanItems = remember(
        todayOfficerCountBySession,
        students.size,
        selectedKegiatanSessionIndex
    ) {
        val total = students.size
        DAILY_KEGIATAN_ONLY_SESSIONS.mapIndexed { idx, sessionName ->
            val key = SimpRepository.canonicalSessionKey(sessionName)
            val officerCount = todayOfficerCountBySession[key] ?: 0
            TodayActivityScheduleItem(
                id = "kegiatan_$idx",
                title = sessionName,
                shortLabel = sessionName,
                categoryLabel = "Kegiatan",
                schedule = kegiatanSchedules[idx],
                targetSubTab = 1,
                targetSessionIndex = idx,
                isRecordedByOfficer = officerCount > 0,
                officerRecordedCount = officerCount,
                totalStudents = total,
                isSelectedNow = selectedKegiatanSessionIndex == idx
            )
        }
    }

    val subTabRowHeader: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ScrollableTabRow(
                selectedTabIndex = selectedSubTab,
                containerColor = Color.Transparent,
                contentColor = EmeraldPrimary,
                edgePadding = 0.dp,
                divider = {}
            ) {
                subTabMeta.forEachIndexed { index, (title, icon) ->
                    val isSelected = selectedSubTab == index
                    Tab(
                        selected = isSelected,
                        onClick = { selectedSubTab = index },
                        modifier = Modifier
                            .padding(end = 6.dp, bottom = 2.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isSelected) EmeraldPrimary.copy(alpha = 0.14f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            )
                            .testTag("attendance_subtab_$index")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = title,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                fontSize = 10.sp,
                                color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Hanya tampilkan strip jadwal milik tab aktif (Jamaah 5 Waktu saja / Kegiatan Rutin saja),
            // tanpa menggabungkan seluruh kegiatan jadi 1 & tanpa menumpuk di Absen Malam / Madin 4 Sesi.
            when (selectedSubTab) {
                0 -> TodayActivitiesOverviewCard(
                    todayDateFull = todayDateFull,
                    todayDateShort = todayDateShort,
                    currentWibTime = currentWibTime,
                    nowMinutes = nowMinutes,
                    activities = todayJamaahItems,
                    attendanceWindowSettings = attendanceWindowSettings,
                    userRole = currentUser.role,
                    sectionSubtitlePrefix = "Shalat Jamaah 5 Waktu",
                    onSelectActivity = { item ->
                        selectedJamaahSessionIndex = item.targetSessionIndex
                    }
                )
                1 -> TodayActivitiesOverviewCard(
                    todayDateFull = todayDateFull,
                    todayDateShort = todayDateShort,
                    currentWibTime = currentWibTime,
                    nowMinutes = nowMinutes,
                    activities = todayKegiatanItems,
                    attendanceWindowSettings = attendanceWindowSettings,
                    userRole = currentUser.role,
                    sectionSubtitlePrefix = "Kegiatan Rutin Hari Ini",
                    onSelectActivity = { item ->
                        selectedKegiatanSessionIndex = item.targetSessionIndex
                    }
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("attendance_screen")
    ) {
        when (selectedSubTab) {
            0 -> PengurusJamaahSection(
                currentUser = currentUser,
                students = students,
                attendanceRecords = attendanceRecords,
                permanentAttendanceStatuses = permanentAttendanceStatuses,
                attendanceWindowSettings = attendanceWindowSettings,
                sessions = DAILY_JAMAAH_ONLY_SESSIONS,
                selectedSessionIndex = selectedJamaahSessionIndex,
                onSelectedSessionChange = { selectedJamaahSessionIndex = it },
                madinClasses = madinClasses,
                onStatusChangePermanent = onSetAttendanceStatusPermanent,
                onSave = onRecordJamaahAttendance,
                headerContent = subTabRowHeader,
                externalNowMinutes = nowMinutes,
                externalCurrentWibTime = currentWibTime,
                externalTodayDateShort = todayDateShort,
                externalTodayDateFull = todayDateFull
            )
            1 -> PengurusJamaahSection(
                currentUser = currentUser,
                students = students,
                attendanceRecords = attendanceRecords,
                permanentAttendanceStatuses = permanentAttendanceStatuses,
                attendanceWindowSettings = attendanceWindowSettings,
                sessions = DAILY_KEGIATAN_ONLY_SESSIONS,
                selectedSessionIndex = selectedKegiatanSessionIndex,
                onSelectedSessionChange = { selectedKegiatanSessionIndex = it },
                madinClasses = madinClasses,
                onStatusChangePermanent = onSetAttendanceStatusPermanent,
                onSave = onRecordJamaahAttendance,
                headerContent = subTabRowHeader,
                externalNowMinutes = nowMinutes,
                externalCurrentWibTime = currentWibTime,
                externalTodayDateShort = todayDateShort,
                externalTodayDateFull = todayDateFull
            )
            2 -> NightAttendanceSection(
                currentUser = currentUser,
                students = students,
                attendanceRecords = attendanceRecords,
                permanentAttendanceStatuses = permanentAttendanceStatuses,
                attendanceWindowSettings = attendanceWindowSettings,
                onStatusChangePermanent = onSetAttendanceStatusPermanent,
                onSave = onRecordDailyAttendance,
                headerContent = subTabRowHeader,
                externalNowMinutes = nowMinutes,
                externalCurrentWibTime = currentWibTime,
                externalTodayDateShort = todayDateShort,
                externalTodayDateFull = todayDateFull
            )
            3 -> DailyLessonAttendanceScreen(
                currentUser = currentUser,
                students = students,
                madinClasses = madinClasses,
                madinSessions = madinSessions,
                dailyLessons = dailyLessons,
                madinAttendanceRecords = madinAttendanceRecords,
                permanentMadinStatuses = permanentMadinStatuses,
                attendanceWindowSettings = attendanceWindowSettings,
                onStatusChangePermanent = onSetMadinAttendanceStatusPermanent,
                onSaveAttendance = onRecordMadinAttendance,
                onUpdateMadinSession = onUpdateMadinSession,
                headerContent = subTabRowHeader
            )
            4 -> LeaveRequestsSection(
                currentUser = currentUser,
                students = students,
                leaveRequests = leaveRequests,
                onOpenLeaveDialog = { onOpenLeaveDialog(true) },
                onUpdateLeaveStatus = onUpdateLeaveStatus,
                onMarkLeaveReturned = onMarkLeaveReturned,
                onRecordOverstayToTakziran = onRecordOverstayToTakziran,
                onEvaluateDeadlines = onEvaluateLeaveDeadlines,
                headerContent = subTabRowHeader
            )
            5 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(top = 4.dp, bottom = 32.dp)
            ) {
                item(key = "chart_header") {
                    subTabRowHeader()
                }
                item(key = "attendance_chart") {
                    ClassMonthlyAttendanceBarChart(
                        students = students,
                        madinClasses = madinClasses,
                        madinAttendanceRecords = madinAttendanceRecords,
                        schoolAttendanceRecords = schoolAttendanceRecords,
                        attendanceRecords = attendanceRecords,
                        officerName = currentUser.name
                    )
                }
            }
            6 -> DisciplineSection(
                disciplineRecords = disciplineRecords,
                headerContent = subTabRowHeader
            )
            7 -> SundayResetAndArchiveSection(
                currentUser = currentUser,
                activeDailyCount = attendanceRecords.size,
                activeMadinCount = madinAttendanceRecords.size,
                activeSchoolCount = schoolAttendanceRecords.size,
                archives = weeklyAttendanceArchives,
                onProcessSundayReset = onProcessSundayReset,
                headerContent = subTabRowHeader
            )
        }
    }

    if (showLeaveRequestDialog && currentUser.role.canSubmitLeaveRequests) {
        AddLeaveRequestDialog(
            currentUser = currentUser,
            students = students,
            onDismiss = { onOpenLeaveDialog(false) },
            onSave = onSubmitLeaveRequest
        )
    }
}
