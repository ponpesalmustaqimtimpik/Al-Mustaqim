package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.SimpRepository
import com.example.ui.components.AttendanceTimeWindowBanner
import com.example.ui.components.AttendanceWhatsAppBatchDialog
import com.example.ui.components.BulkAttendanceToggleCard
import com.example.ui.components.LazyListLoadMoreTrigger
import com.example.ui.components.LazyLoadMoreFooter
import com.example.ui.components.PostSaveAttendanceWhatsAppBanner
import com.example.ui.components.SavedAttendanceWaCandidate
import com.example.ui.components.dispatchStudentAttendanceWhatsApp
import com.example.ui.components.rememberLazyPaginationState
import com.example.ui.theme.*
import com.example.util.AttendanceTimeWindowHelper
import com.example.util.AttendanceWindowSettings
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*

/**
 * Modul Presensi Pelajaran Harian untuk Administrator & Pengurus
 * Pembagian Akademik 4 Kelas:
 * 1. Kelas 1 Ula
 * 2. Kelas 2 Wustho
 * 3. Kelas 3 'Ulya
 * 4. Kelas 4 Al-Jami'ah
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyLessonAttendanceScreen(
    currentUser: UserProfile,
    students: List<Student>,
    madinClasses: List<MadinClass>,
    madinSessions: List<MadinSession> = emptyList(),
    dailyLessons: List<DailyLesson>,
    madinAttendanceRecords: List<MadinAttendanceRecord>,
    permanentMadinStatuses: Map<String, AttendanceStatus> = emptyMap(),
    onStatusChangePermanent: (MadinAttendanceRecord) -> Unit = {},
    onSaveAttendance: (List<MadinAttendanceRecord>) -> Unit,
    onUpdateMadinSession: (String, String, String, String) -> Unit = { _, _, _, _ -> },
    modifier: Modifier = Modifier,
    headerContent: (@Composable () -> Unit)? = null,
    attendanceWindowSettings: AttendanceWindowSettings = AttendanceWindowSettings(),
    selectedSessionIndexExternal: Int? = null,
    onSelectedSessionChangeExternal: ((Int) -> Unit)? = null
) {
    val context = LocalContext.current

    // Mode 0: Absensi Madin 4 Sesi (Subuh, Ashar, Bakda Maghrib Sorogan, Isya')
    // Mode 1: Absensi Pelajaran Per Kelas Akademik (Kelas 1 Ula - 4 Al-Jami'ah)
    var selectedMadinMode by remember { mutableIntStateOf(0) }
    val isFourSessionsMode = selectedMadinMode == 0

    val resolvedMadinSessions = remember(madinSessions) {
        if (madinSessions.isNotEmpty()) madinSessions else DEFAULT_MADIN_FOUR_SESSIONS
    }
    val madinSchedules = remember(resolvedMadinSessions) {
        resolvedMadinSessions.map { AttendanceTimeWindowHelper.parseTimeRangeOrFallback(it.timeRange) }
    }
    var internalSelectedSessionIndex by remember(madinSchedules) {
        mutableIntStateOf(
            AttendanceTimeWindowHelper.findBestInitialIndex(
                schedules = madinSchedules,
                settings = attendanceWindowSettings,
                userRole = currentUser.role
            )
        )
    }
    val safeSessionIndex = (selectedSessionIndexExternal ?: internalSelectedSessionIndex)
        .coerceIn(0, resolvedMadinSessions.lastIndex)
    val selectMadinSession: (Int) -> Unit = { idx ->
        val safe = idx.coerceIn(0, resolvedMadinSessions.lastIndex)
        internalSelectedSessionIndex = safe
        selectedMadinMode = 0
        onSelectedSessionChangeExternal?.invoke(safe)
    }
    val currentSession = resolvedMadinSessions[safeSessionIndex]
    var selectedSessionClassFilterIndex by remember { mutableIntStateOf(0) }
    var showEditSessionDialog by remember { mutableStateOf(false) }
    var postSaveWaCandidates by remember { mutableStateOf<List<SavedAttendanceWaCandidate>?>(null) }
    var showPostSaveWaDialog by remember { mutableStateOf(false) }
    val canEditMadinSession = currentUser.role in setOf(
        UserRole.SUPER_ADMIN,
        UserRole.ADMIN,
        UserRole.TEACHER
    )

    // Default to the 4 official academic classes
    val officialClasses = remember(madinClasses) {
        if (madinClasses.isNotEmpty()) {
            madinClasses
        } else {
            listOf(
                MadinClass("cls_01", "Kelas 1 Ula", "Ruang Ibnu Sina 01", 28),
                MadinClass("cls_02", "Kelas 2 Wustho", "Ruang Al-Ghazali 02", 30),
                MadinClass("cls_03", "Kelas 3 'Ulya", "Ruang Asy-Syafi'i 03", 25),
                MadinClass("cls_04", "Kelas 4 Al-Jami'ah", "Ruang An-Nawawi 04", 22)
            )
        }
    }

    var selectedClassIndex by remember { mutableIntStateOf(0) }
    val currentClass = officialClasses.getOrNull(selectedClassIndex) ?: officialClasses.first()

    // Filter lessons for the selected class
    val classLessons = remember(dailyLessons, currentClass) {
        val filtered = dailyLessons.filter {
            it.academicClass.equals(currentClass.name, ignoreCase = true) ||
            it.academicClass.contains(currentClass.name.replace("Kelas ", "").take(3), ignoreCase = true)
        }
        if (filtered.isNotEmpty()) {
            filtered
        } else {
            listOf(
                DailyLesson(
                    id = "les_def_1",
                    academicClass = currentClass.name,
                    subjectTitle = "Fiqih & Kitab Kuning",
                    category = "Fiqih",
                    teacherName = "Ust. Alim Rois",
                    timeSlot = "20:00 - 21:00 WIB",
                    room = currentClass.room
                ),
                DailyLesson(
                    id = "les_def_2",
                    academicClass = currentClass.name,
                    subjectTitle = "Nahwu & Shorof Dasar",
                    category = "Nahwu",
                    teacherName = "Ust. M. Syukron, S.Pd.",
                    timeSlot = "09:15 - 10:45 WIB",
                    room = currentClass.room
                ),
                DailyLesson(
                    id = "les_def_3",
                    academicClass = currentClass.name,
                    subjectTitle = "Hadits & Akhlaq Santri",
                    category = "Hadits",
                    teacherName = "Ust. Zaenal Abidin, S.Ag.",
                    timeSlot = "13:30 - 15:00 WIB",
                    room = currentClass.room
                ),
                DailyLesson(
                    id = "les_def_4",
                    academicClass = currentClass.name,
                    subjectTitle = "Sorogan Al-Qur'an",
                    category = "Al-Qur'an",
                    teacherName = "Ust. Widodo",
                    timeSlot = "16:00 - 17:15 WIB",
                    room = currentClass.room
                )
            )
        }
    }

    var selectedLessonIndex by remember(currentClass) { mutableIntStateOf(0) }
    val currentLesson = classLessons.getOrNull(selectedLessonIndex) ?: classLessons.first()

    // Date navigation (WIB & Bahasa Indonesia)
    val calendar = remember { AttendanceTimeWindowHelper.nowWibCalendar() }
    var selectedDateText by remember {
        mutableStateOf(AttendanceTimeWindowHelper.formatDateShort(calendar.time))
    }
    var selectedDateFullText by remember {
        mutableStateOf(AttendanceTimeWindowHelper.formatDateFull(calendar.time))
    }

    var nowMinutes by remember { mutableIntStateOf(AttendanceTimeWindowHelper.currentMinutesOfDay()) }
    var currentWibTime by remember { mutableStateOf(AttendanceTimeWindowHelper.formatCurrentWibTime()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            nowMinutes = AttendanceTimeWindowHelper.currentMinutesOfDay()
            currentWibTime = AttendanceTimeWindowHelper.formatCurrentWibTime()
        }
    }
    val canManage = currentUser.role.canManageAttendance
    val activeWindowActivityLabel = if (isFourSessionsMode) currentSession.sessionName else currentLesson.subjectTitle
    val activeWindowTimeRangeText = if (isFourSessionsMode) currentSession.timeRange else currentLesson.timeSlot
    val windowEvaluation = remember(
        activeWindowActivityLabel,
        activeWindowTimeRangeText,
        selectedDateText,
        attendanceWindowSettings,
        currentUser.role,
        nowMinutes
    ) {
        AttendanceTimeWindowHelper.evaluate(
            activityName = activeWindowActivityLabel,
            schedule = AttendanceTimeWindowHelper.parseTimeRangeOrFallback(activeWindowTimeRangeText),
            settings = attendanceWindowSettings,
            userRole = currentUser.role,
            nowMinutes = nowMinutes,
            dayOffsetFromToday = AttendanceTimeWindowHelper.resolveDayOffsetFromToday(selectedDateText)
        )
    }
    val canRecordNow = canManage && windowEvaluation.canRecord

    fun matchesMadinClass(st: Student, targetClass: MadinClass): Boolean =
        st.classId.equals(targetClass.id, ignoreCase = true) ||
            st.groupName.equals(targetClass.name, ignoreCase = true) ||
            st.className.equals(targetClass.name, ignoreCase = true) ||
            st.className.contains(targetClass.name.replace("Kelas ", "").take(3), ignoreCase = true) ||
            when (targetClass.name) {
                "Kelas 1 Ula" -> st.className.contains("Ula", ignoreCase = true) || st.className.contains("1", ignoreCase = true) || st.classId == "cls_01"
                "Kelas 2 Wustho" -> st.className.contains("Wustho", ignoreCase = true) || st.className.contains("2", ignoreCase = true) || st.classId == "cls_02"
                "Kelas 3 'Ulya" -> st.className.contains("Ulya", ignoreCase = true) || st.className.contains("3", ignoreCase = true) || st.classId == "cls_03"
                "Kelas 4 Al-Jami'ah" -> st.className.contains("Jami", ignoreCase = true) || st.className.contains("4", ignoreCase = true) || st.className.contains("Mahasiswa", ignoreCase = true) || st.classId == "cls_04"
                else -> false
            }

    // Filter active students for current mode (Madin 4 Sesi or Pelajaran Per Kelas)
    val classStudents = remember(students, currentClass, isFourSessionsMode, selectedSessionClassFilterIndex, officialClasses) {
        if (isFourSessionsMode) {
            if (selectedSessionClassFilterIndex == 0) {
                students
            } else {
                val filterClass = officialClasses.getOrNull(selectedSessionClassFilterIndex - 1)
                if (filterClass != null) {
                    val matched = students.filter { matchesMadinClass(it, filterClass) }
                    if (matched.isNotEmpty()) matched else students
                } else {
                    students
                }
            }
        } else {
            val matched = students.filter { matchesMadinClass(it, currentClass) }
            if (matched.isNotEmpty()) matched else students
        }
    }

    val activeTargetSessionId = if (isFourSessionsMode) currentSession.id else currentLesson.id
    val activeScopeKey = if (isFourSessionsMode) {
        "ses_${currentSession.id}_cls_$selectedSessionClassFilterIndex"
    } else {
        "cls_${currentClass.name}_les_${currentLesson.id}"
    }

    fun resolveStudentClassName(st: Student): String {
        if (!isFourSessionsMode) return currentClass.name
        return st.className.ifBlank {
            if (selectedSessionClassFilterIndex > 0) {
                officialClasses.getOrNull(selectedSessionClassFilterIndex - 1)?.name ?: "Kelas 1 Ula"
            } else {
                "Kelas 1 Ula"
            }
        }
    }

    val activeStudentIds = remember(classStudents) { classStudents.map { it.id }.toSet() }

    // Live completion counts across all 4 Madin sessions for the selected date (distinguishing Officer vs Auto Hadir)
    val sessionStatsById = remember(madinAttendanceRecords, resolvedMadinSessions, selectedDateText, activeStudentIds) {
        val dateRecords = madinAttendanceRecords.filter { rec ->
            AttendanceTimeWindowHelper.isSameDate(rec.date, selectedDateText) && rec.studentId in activeStudentIds
        }
        resolvedMadinSessions.associate { ses ->
            val matching = dateRecords.filter { rec ->
                rec.sessionId.equals(ses.id, ignoreCase = true) ||
                    rec.sessionName.equals(ses.sessionName, ignoreCase = true)
            }.distinctBy { it.studentId }
            val officerCount = matching.count { !AttendanceTimeWindowHelper.isAutoFillAttendanceNote(it.notes) }
            val autoCount = matching.count { AttendanceTimeWindowHelper.isAutoFillAttendanceNote(it.notes) }
            val hadir = matching.count { it.status == AttendanceStatus.HADIR }
            ses.id to MadinSessionDayStats(
                officerRecordedCount = officerCount,
                autoFilledCount = autoCount,
                hadirCount = hadir
            )
        }
    }

    val savedForDateByStudent = remember(
        madinAttendanceRecords,
        isFourSessionsMode,
        currentClass.name,
        currentLesson.id,
        currentSession.id,
        currentSession.sessionName,
        selectedDateText
    ) {
        madinAttendanceRecords
            .filter { rec ->
                AttendanceTimeWindowHelper.isSameDate(rec.date, selectedDateText) && if (isFourSessionsMode) {
                    rec.sessionId.equals(currentSession.id, ignoreCase = true) ||
                        rec.sessionName.equals(currentSession.sessionName, ignoreCase = true)
                } else {
                    rec.className.equals(currentClass.name, ignoreCase = true) &&
                        rec.sessionId.equals(currentLesson.id, ignoreCase = true)
                }
            }
            .associateBy { it.studentId }
    }

    val officerRecordedCount = remember(classStudents, savedForDateByStudent) {
        classStudents.count { st ->
            val rec = savedForDateByStudent[st.id]
            rec != null && !AttendanceTimeWindowHelper.isAutoFillAttendanceNote(rec.notes)
        }
    }
    val isSessionAutoFilledPendingOfficer = classStudents.isNotEmpty() && officerRecordedCount == 0

    fun buildMadinRecord(st: Student, status: AttendanceStatus, customNote: String): MadinAttendanceRecord {
        val resolvedClass = resolveStudentClassName(st)
        return if (isFourSessionsMode) {
            val stNotes = customNote.ifBlank {
                if (status == AttendanceStatus.ALPA) "Tidak hadir pada ${currentSession.sessionName}"
                else "Hadir mengikuti ${currentSession.sessionName}"
            }
            MadinAttendanceRecord(
                id = "mda_perm_${resolvedClass}_${currentSession.id}_${st.id}",
                studentId = st.id,
                studentName = st.fullName,
                className = resolvedClass,
                sessionId = currentSession.id,
                sessionName = currentSession.sessionName,
                timeRange = currentSession.timeRange,
                kitabTitle = currentSession.kitabTitle,
                teacherName = currentSession.teacherName,
                status = status,
                date = selectedDateText,
                notes = stNotes
            )
        } else {
            val stNotes = customNote.ifBlank {
                if (status == AttendanceStatus.ALPA) "Tidak hadir pada pelajaran" else "Hadir mengikuti pelajaran"
            }
            MadinAttendanceRecord(
                id = "mda_perm_${currentClass.name}_${currentLesson.id}_${st.id}",
                studentId = st.id,
                studentName = st.fullName,
                className = currentClass.name,
                sessionId = currentLesson.id,
                sessionName = currentLesson.subjectTitle,
                timeRange = currentLesson.timeSlot,
                kitabTitle = currentLesson.subjectTitle,
                teacherName = currentLesson.teacherName,
                status = status,
                date = selectedDateText,
                notes = stNotes
            )
        }
    }

    // Map studentId -> AttendanceStatus (selalu tersinkron dengan status permanen)
    val attendanceMap = remember { mutableStateMapOf<String, AttendanceStatus>() }

    // Map studentId -> Notes
    val notesMap = remember(activeScopeKey, selectedDateText) {
        mutableStateMapOf<String, String>()
    }

    LaunchedEffect(
        activeScopeKey,
        activeTargetSessionId,
        selectedDateText,
        classStudents,
        savedForDateByStudent,
        permanentMadinStatuses
    ) {
        attendanceMap.clear()
        classStudents.forEach { st ->
            val savedExact = savedForDateByStudent[st.id]
            val resolvedStatus = savedExact?.status ?: AttendanceStatus.HADIR
            attendanceMap[st.id] = resolvedStatus
            val savedNote = savedExact?.notes.orEmpty()
            if (savedNote.isNotBlank() &&
                !savedNote.startsWith("Hadir mengikuti ", ignoreCase = true) &&
                !savedNote.startsWith("Tidak hadir pada ", ignoreCase = true) &&
                !AttendanceTimeWindowHelper.isAutoFillAttendanceNote(savedNote) &&
                !savedNote.equals("Status Permanen Santri", ignoreCase = true)
            ) {
                if (st.id !in notesMap || notesMap[st.id].isNullOrBlank()) {
                    notesMap[st.id] = savedNote
                }
            }
        }
    }

    var searchQuery by remember { mutableStateOf("") }
    var filterStatusFilter by remember { mutableStateOf<AttendanceStatus?>(null) }
    var showHistorySection by remember { mutableStateOf(false) }

    // Live counts
    val presentCount = attendanceMap.values.count { it == AttendanceStatus.HADIR }
    val absentCount = attendanceMap.values.count { it == AttendanceStatus.ALPA }
    val sickCount = attendanceMap.values.count { it == AttendanceStatus.SAKIT }
    val permissionCount = attendanceMap.values.count { it == AttendanceStatus.IZIN }
    val totalCount = classStudents.size
    val presentRate = if (totalCount > 0) (presentCount * 100f / totalCount) else 100f

    val displayedStudents = remember(classStudents, searchQuery, filterStatusFilter, attendanceMap) {
        classStudents.filter { st ->
            val matchSearch = searchQuery.isBlank() ||
                st.fullName.contains(searchQuery, ignoreCase = true) ||
                st.nis.contains(searchQuery, ignoreCase = true) ||
                st.roomName.contains(searchQuery, ignoreCase = true)
            val stStatus = attendanceMap[st.id] ?: AttendanceStatus.HADIR
            val matchStatus = filterStatusFilter == null || stStatus == filterStatusFilter
            matchSearch && matchStatus
        }
    }

    val listState = rememberLazyListState()
    val studentPagination = rememberLazyPaginationState(
        totalCount = displayedStudents.size,
        initialPageSize = 20,
        pageStep = 20,
        resetKey = listOf(selectedMadinMode, safeSessionIndex, selectedSessionClassFilterIndex, selectedClassIndex, selectedLessonIndex, searchQuery.trim(), filterStatusFilter)
    )
    val pagedStudents = remember(displayedStudents, studentPagination.visibleCount) {
        if (displayedStudents.size <= studentPagination.visibleCount) {
            displayedStudents
        } else {
            displayedStudents.subList(0, studentPagination.visibleCount)
        }
    }
    val historyPagination = rememberLazyPaginationState(
        totalCount = madinAttendanceRecords.size,
        initialPageSize = 20,
        pageStep = 20,
        resetKey = showHistorySection
    )
    val pagedHistory = remember(madinAttendanceRecords, historyPagination.visibleCount) {
        if (madinAttendanceRecords.size <= historyPagination.visibleCount) {
            madinAttendanceRecords
        } else {
            madinAttendanceRecords.subList(0, historyPagination.visibleCount)
        }
    }
    LazyListLoadMoreTrigger(
        listState = listState,
        hasMore = if (showHistorySection) historyPagination.hasMore else studentPagination.hasMore,
        onLoadMore = {
            if (showHistorySection) historyPagination.loadMore() else studentPagination.loadMore()
        }
    )

    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxSize()
            .testTag("daily_lesson_attendance_screen")
    ) {
        if (headerContent != null) {
            item(key = "madin_header", contentType = "header") {
                headerContent()
            }
        }

        // 1. Header Card: Modul Presensi Pelajaran
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = EmeraldContainer.copy(alpha = 0.55f)),
                border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldPrimary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                    contentDescription = null,
                                    tint = GoldAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (isFourSessionsMode) "Presensi Madin 4 Sesi" else "Presensi Pelajaran Harian",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldPrimary
                                )
                                Text(
                                    text = if (isFourSessionsMode) "Subuh • Ashar • Bakda Maghrib Sorogan • Isya'" else "4 Kelas Akademik Madrasah Diniyah",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Toggle History
                        OutlinedButton(
                            onClick = { showHistorySection = !showHistorySection },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp).testTag("toggle_history_button")
                        ) {
                            Icon(
                                imageVector = if (showHistorySection) Icons.Default.EditNote else Icons.Default.History,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (showHistorySection) "Isi Absen" else "Riwayat",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Date selector row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CalendarToday,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = selectedDateFullText,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilledTonalIconButton(
                                onClick = {
                                    calendar.add(Calendar.DAY_OF_YEAR, -1)
                                    selectedDateText = AttendanceTimeWindowHelper.formatDateShort(calendar.time)
                                    selectedDateFullText = AttendanceTimeWindowHelper.formatDateFull(calendar.time)
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.ChevronLeft, contentDescription = "Kemarin", modifier = Modifier.size(16.dp))
                            }
                            FilledTonalButton(
                                onClick = {
                                    calendar.time = Date()
                                    selectedDateText = AttendanceTimeWindowHelper.formatDateShort(calendar.time)
                                    selectedDateFullText = AttendanceTimeWindowHelper.formatDateFull(calendar.time)
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                modifier = Modifier.height(28.dp),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text("Hari Ini", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            FilledTonalIconButton(
                                onClick = {
                                    calendar.add(Calendar.DAY_OF_YEAR, 1)
                                    selectedDateText = AttendanceTimeWindowHelper.formatDateShort(calendar.time)
                                    selectedDateFullText = AttendanceTimeWindowHelper.formatDateFull(calendar.time)
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.ChevronRight, contentDescription = "Besok", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }

        // If History Section is active, show paginated recap of records directly in LazyColumn
        if (showHistorySection) {
            item(key = "madin_history_title", contentType = "title") {
                Text(
                    text = "Rekap Presensi Pelajaran Tersimpan (${madinAttendanceRecords.size} Catatan)",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
            if (madinAttendanceRecords.isEmpty()) {
                item(key = "madin_history_empty", contentType = "empty_state") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = "Belum ada rekaman absensi pelajaran. Silakan pilih kelas & pelajaran untuk mencatat presensi.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(
                    items = pagedHistory,
                    key = { it.id },
                    contentType = { "madin_history_row" }
                ) { rec ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${rec.studentName} • ${rec.className}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (rec.sessionName.isNotBlank() && !rec.sessionName.equals(rec.kitabTitle, ignoreCase = true)) {
                                        "${rec.sessionName} • ${rec.kitabTitle} (${rec.teacherName})"
                                    } else {
                                        "${rec.kitabTitle} (${rec.teacherName})"
                                    },
                                    fontSize = 11.sp,
                                    color = EmeraldPrimary
                                )
                                Text(
                                    text = "${rec.date} • ${rec.timeRange}",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            val (statusBg, statusFg, statusLabel) = when (rec.status) {
                                AttendanceStatus.HADIR -> Triple(StatusSuccessContainer, StatusSuccess, "HADIR")
                                AttendanceStatus.ALPA -> Triple(StatusErrorContainer, StatusError, "ALPA")
                                AttendanceStatus.SAKIT -> Triple(StatusWarningContainer, StatusWarning, "SAKIT")
                                AttendanceStatus.IZIN -> Triple(DanaBlueContainer, DanaBlue, "IZIN")
                                AttendanceStatus.TERLAMBAT -> Triple(StatusWarningContainer, StatusWarning, "TERLAMBAT")
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = statusBg
                            ) {
                                Text(
                                    text = statusLabel,
                                    color = statusFg,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                if (historyPagination.hasMore) {
                    item(key = "madin_history_load_more", contentType = "load_more") {
                        LazyLoadMoreFooter(
                            shownCount = pagedHistory.size,
                            totalCount = madinAttendanceRecords.size,
                            itemLabel = "riwayat",
                            onLoadMore = { historyPagination.loadMore() },
                            testTag = "madin_history_load_more_footer"
                        )
                    }
                }
            }
        } else {
            // Mode Switcher: Madin 4 Sesi vs Pelajaran Per Kelas
            item(key = "madin_mode_switcher") {
                MadinAttendanceModeSwitcher(
                    selectedMode = selectedMadinMode,
                    onSelectMode = { selectedMadinMode = it }
                )
            }

            if (isFourSessionsMode) {
                item(key = "madin_four_sessions_selector") {
                    MadinFourSessionsSelectorCard(
                        sessions = resolvedMadinSessions,
                        selectedSessionIndex = safeSessionIndex,
                        onSelectSession = { selectMadinSession(it) },
                        sessionStatsById = sessionStatsById,
                        totalStudentsInScope = classStudents.size,
                        officialClasses = officialClasses,
                        selectedClassFilterIndex = selectedSessionClassFilterIndex,
                        onSelectClassFilter = { selectedSessionClassFilterIndex = it },
                        canEditSession = canEditMadinSession,
                        onEditActiveSession = { showEditSessionDialog = true },
                        selectedDateLabel = selectedDateFullText,
                        onSendWhatsAppSessionClick = if (canManage && classStudents.isNotEmpty()) {
                            {
                                postSaveWaCandidates = classStudents.map { st ->
                                    SavedAttendanceWaCandidate(
                                        student = st,
                                        sessionName = currentSession.sessionName,
                                        status = attendanceMap[st.id] ?: AttendanceStatus.HADIR,
                                        date = selectedDateText,
                                        recordedBy = currentUser.name
                                    )
                                }
                                showPostSaveWaDialog = true
                            }
                        } else null
                    )
                }
            } else {
            // 2. Academic Class Tabs (4 KELAS RESMI)
            item {
                Text(
                    text = "Pilih Tingkat Kelas Akademik (4 Kelas):",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                ScrollableTabRow(
                    selectedTabIndex = selectedClassIndex,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = EmeraldPrimary,
                    edgePadding = 0.dp,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp))
                ) {
                    officialClasses.forEachIndexed { index, mClass ->
                        val isSelected = selectedClassIndex == index
                        Tab(
                            selected = isSelected,
                            onClick = { selectedClassIndex = index },
                            modifier = Modifier.testTag("class_tab_$index"),
                            text = {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                ) {
                                    Text(
                                        text = mClass.name,
                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                        fontSize = 12.sp
                                    )
                                    Text(
                                        text = mClass.room,
                                        fontSize = 10.sp,
                                        color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        )
                    }
                }
            }

            // 3. Daily Lesson Selector
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Kitab:",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = EmeraldContainer
                            ) {
                                Text(
                                    text = currentLesson.timeSlot,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldPrimary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(classLessons.size) { idx ->
                                val lesson = classLessons[idx]
                                val isSelected = selectedLessonIndex == idx
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectedLessonIndex = idx },
                                    modifier = Modifier.testTag("lesson_chip_$idx"),
                                    label = {
                                        Column {
                                            Text(
                                                text = lesson.subjectTitle,
                                                fontSize = 11.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                            )
                                            Text(
                                                text = lesson.teacherName,
                                                fontSize = 9.sp,
                                                color = if (isSelected) EmeraldPrimary else Color.Gray
                                            )
                                        }
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.School,
                                            contentDescription = null,
                                            tint = if (isSelected) EmeraldPrimary else Color.Gray,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Active Lesson Detail Pill
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${currentClass.name} • ${currentLesson.subjectTitle}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldPrimary
                                    )
                                    Text(
                                        text = "Pengampu: ${currentLesson.teacherName} • ${currentLesson.category}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }

            item(key = "madin_time_window_banner") {
                AttendanceTimeWindowBanner(
                    evaluation = windowEvaluation,
                    activityName = activeWindowActivityLabel,
                    dateLabel = selectedDateFullText,
                    currentTimeLabel = currentWibTime,
                    isAutoFilledPendingOfficer = isSessionAutoFilledPendingOfficer,
                    officerRecordedCount = officerRecordedCount,
                    totalStudents = classStudents.size
                )
            }

            // 4. Live Attendance Statistics Dashboard
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Ringkasan Kehadiran Santri",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${"%.1f".format(presentRate)}% Hadir",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (presentRate >= 80f) StatusSuccess else StatusError
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        LinearProgressIndicator(
                            progress = { (presentRate / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = StatusSuccess,
                            trackColor = StatusError.copy(alpha = 0.3f)
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // Total
                            StatSummaryPill(
                                label = "Total Santri",
                                count = totalCount,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            // Hadir
                            StatSummaryPill(
                                label = "Hadir",
                                count = presentCount,
                                color = StatusSuccess,
                                modifier = Modifier.weight(1f)
                            )
                            // Alpa
                            StatSummaryPill(
                                label = "Alpa",
                                count = absentCount,
                                color = StatusError,
                                modifier = Modifier.weight(1.1f)
                            )
                            // Izin / Sakit
                            StatSummaryPill(
                                label = "Sakit / Izin",
                                count = sickCount + permissionCount,
                                color = DanaBlue,
                                modifier = Modifier.weight(1f)
                            
                            )
                        }
                    }
                }
            }

            // 5. Bulk Attendance Control Card (Single Toggle Presensi Massal untuk Sesi Ini)
            item {
                val isAllLessonPresent = classStudents.isNotEmpty() && presentCount == classStudents.size
                BulkAttendanceToggleCard(
                    sessionTitle = if (isFourSessionsMode) {
                        "${currentSession.sessionName} • ${currentSession.timeRange}"
                    } else {
                        "${currentClass.name} • ${currentLesson.subjectTitle} (${currentLesson.timeSlot})"
                    },
                    totalStudents = classStudents.size,
                    presentCount = presentCount,
                    isAllPresent = isAllLessonPresent,
                    enabled = canRecordNow,
                    onToggleAllPresent = { checked ->
                        if (!canRecordNow) return@BulkAttendanceToggleCard
                        val targetStatus = if (checked) AttendanceStatus.HADIR else AttendanceStatus.ALPA
                        val bulkRecords = classStudents.map { st ->
                            attendanceMap[st.id] = targetStatus
                            buildMadinRecord(st, targetStatus, notesMap[st.id].orEmpty())
                        }
                        onSaveAttendance(bulkRecords)
                    },
                    onQuickPresetAlpa = {
                        if (!canRecordNow) return@BulkAttendanceToggleCard
                        val bulkRecords = classStudents.map { st ->
                            attendanceMap[st.id] = AttendanceStatus.ALPA
                            buildMadinRecord(st, AttendanceStatus.ALPA, notesMap[st.id].orEmpty())
                        }
                        onSaveAttendance(bulkRecords)
                    }
                )
            }

            // Search Bar & Status Filter
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Cari nama/NIS santri...", fontSize = 11.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Hapus", modifier = Modifier.size(14.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("search_student_attendance_input")
                    )

                    // Filter chips for Present / Absent
                    FilterChip(
                        selected = filterStatusFilter == AttendanceStatus.ALPA,
                        onClick = {
                            filterStatusFilter = if (filterStatusFilter == AttendanceStatus.ALPA) null else AttendanceStatus.ALPA
                        },
                        label = { Text("Alpa ($absentCount)", fontSize = 10.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StatusErrorContainer,
                            selectedLabelColor = StatusError
                        )
                    )
                }
            }

            // 6. Student Attendance List
            if (displayedStudents.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.PersonOff, contentDescription = null, modifier = Modifier.size(36.dp), tint = Color.Gray)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Tidak ada",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(
                    items = pagedStudents,
                    key = { it.id },
                    contentType = { "lesson_student_card" }
                ) { student ->
                    val savedRec = savedForDateByStudent[student.id]
                    val currentStatus = attendanceMap[student.id] ?: AttendanceStatus.HADIR
                    val currentNotes = notesMap[student.id] ?: ""
                    val isOfficerRecorded = savedRec != null && !AttendanceTimeWindowHelper.isAutoFillAttendanceNote(savedRec.notes)
                    val isAutoFilledDefault = !isOfficerRecorded

                    StudentAttendanceLessonCard(
                        student = student,
                        currentStatus = currentStatus,
                        notes = currentNotes,
                        isOfficerRecorded = isOfficerRecorded,
                        isAutoFilledDefault = isAutoFilledDefault,
                        enabled = canRecordNow,
                        onWhatsAppClick = if (canManage) {
                            {
                                dispatchStudentAttendanceWhatsApp(
                                    context = context,
                                    student = student,
                                    sessionName = activeWindowActivityLabel,
                                    status = currentStatus,
                                    date = selectedDateText,
                                    recordedBy = currentUser.name
                                )
                            }
                        } else null,
                        onStatusChange = { newStatus ->
                            if (!canRecordNow) return@StudentAttendanceLessonCard
                            attendanceMap[student.id] = newStatus
                            onStatusChangePermanent(
                                buildMadinRecord(student, newStatus, notesMap[student.id].orEmpty())
                            )
                        },
                        onNotesChange = { newNotes ->
                            if (!canRecordNow) return@StudentAttendanceLessonCard
                            notesMap[student.id] = newNotes
                            val activeStatus = attendanceMap[student.id] ?: currentStatus
                            onStatusChangePermanent(
                                buildMadinRecord(student, activeStatus, newNotes)
                            )
                        }
                    )
                }

                if (studentPagination.hasMore) {
                    item(key = "madin_students_load_more", contentType = "load_more") {
                        LazyLoadMoreFooter(
                            shownCount = pagedStudents.size,
                            totalCount = displayedStudents.size,
                            itemLabel = "santri",
                            onLoadMore = { studentPagination.loadMore() },
                            testTag = "madin_students_load_more_footer"
                        )
                    }
                }
            }

            if (canManage) {
                postSaveWaCandidates?.let { candidates ->
                    item(key = "madin_post_save_wa_prompt", contentType = "wa_prompt") {
                        PostSaveAttendanceWhatsAppBanner(
                            sessionName = activeWindowActivityLabel,
                            totalSaved = candidates.size,
                            urgentCount = candidates.count { it.status != AttendanceStatus.HADIR },
                            onOpenWhatsAppDispatcher = { showPostSaveWaDialog = true },
                            onDismiss = { postSaveWaCandidates = null }
                        )
                    }
                }
            }

            // 7. Save & Record Attendance Button
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    enabled = canRecordNow,
                    onClick = {
                        val records = classStudents.map { st ->
                            val stStatus = attendanceMap[st.id] ?: AttendanceStatus.HADIR
                            buildMadinRecord(st, stStatus, notesMap[st.id].orEmpty())
                        }
                        onSaveAttendance(records)
                        postSaveWaCandidates = classStudents.map { st ->
                            SavedAttendanceWaCandidate(
                                student = st,
                                sessionName = activeWindowActivityLabel,
                                status = attendanceMap[st.id] ?: AttendanceStatus.HADIR,
                                date = selectedDateText,
                                recordedBy = currentUser.name
                            )
                        }
                        val toastTitle = if (isFourSessionsMode) {
                            "${currentSession.sessionName} (${currentSession.kitabTitle})"
                        } else {
                            "'${currentLesson.subjectTitle}' (${currentClass.name})"
                        }
                        Toast.makeText(
                            context,
                            "Presensi $toastTitle tersimpan permanen: $presentCount Hadir, $absentCount Alpa",
                            Toast.LENGTH_LONG
                        ).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("save_daily_lesson_attendance_button")
                ) {
                    Icon(
                        if (canRecordNow) Icons.Default.Save else Icons.Default.LockClock,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (!canRecordNow) {
                            "Waktu Absen Ditutup (${windowEvaluation.deadlineLabel})"
                        } else if (isFourSessionsMode) {
                            "Simpan Presensi ${currentSession.sessionName} ($presentCount Hadir, $absentCount Alpa)"
                        } else {
                            "Simpan Presensi Pelajaran Ini ($presentCount Hadir, $absentCount Alpa)"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showPostSaveWaDialog) {
        postSaveWaCandidates?.let { candidates ->
            AttendanceWhatsAppBatchDialog(
                context = context,
                candidates = candidates,
                onDismiss = { showPostSaveWaDialog = false }
            )
        }
    }

    if (showEditSessionDialog && isFourSessionsMode) {
        EditMadinSessionDialog(
            session = currentSession,
            onDismiss = { showEditSessionDialog = false },
            onSave = { newKitab, newTeacher, newCategory ->
                onUpdateMadinSession(currentSession.id, newKitab, newTeacher, newCategory)
                showEditSessionDialog = false
                Toast.makeText(
                    context,
                    "Jadwal ${currentSession.sessionName} diperbarui.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }
}

/**
 * Kartu baris santri untuk presensi pelajaran harian
 */
@Composable
private fun StudentAttendanceLessonCard(
    student: Student,
    currentStatus: AttendanceStatus,
    notes: String,
    isOfficerRecorded: Boolean = false,
    isAutoFilledDefault: Boolean = false,
    onStatusChange: (AttendanceStatus) -> Unit,
    onNotesChange: (String) -> Unit,
    enabled: Boolean = true,
    onWhatsAppClick: (() -> Unit)? = null
) {
    var showNotesInput by remember { mutableStateOf(notes.isNotBlank()) }

    val borderColor = when (currentStatus) {
        AttendanceStatus.HADIR -> StatusSuccess.copy(alpha = 0.5f)
        AttendanceStatus.ALPA -> StatusError.copy(alpha = 0.6f)
        AttendanceStatus.SAKIT -> StatusWarning.copy(alpha = 0.5f)
        AttendanceStatus.IZIN -> DanaBlue.copy(alpha = 0.5f)
        AttendanceStatus.TERLAMBAT -> StatusWarning.copy(alpha = 0.5f)
    }

    val cardBg = when (currentStatus) {
        AttendanceStatus.ALPA -> StatusErrorContainer.copy(alpha = 0.25f)
        AttendanceStatus.HADIR -> MaterialTheme.colorScheme.surface
        else -> MaterialTheme.colorScheme.surface
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("student_attendance_card_${student.id}"),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Student Info Row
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
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(
                                when (currentStatus) {
                                    AttendanceStatus.HADIR -> StatusSuccess.copy(alpha = 0.15f)
                                    AttendanceStatus.ALPA -> StatusError.copy(alpha = 0.15f)
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = student.nickName.take(2).uppercase().ifBlank { student.fullName.take(2).uppercase() },
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = when (currentStatus) {
                                AttendanceStatus.HADIR -> StatusSuccess
                                AttendanceStatus.ALPA -> StatusError
                                else -> EmeraldPrimary
                            }
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = student.fullName,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (isAutoFilledDefault) {
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = StatusWarningContainer.copy(alpha = 0.8f)
                                ) {
                                    Text(
                                        text = "Auto Hadir",
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = StatusWarning,
                                        softWrap = false,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            } else if (isOfficerRecorded) {
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = EmeraldContainer
                                ) {
                                    Text(
                                        text = "Diabsen",
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = OnEmeraldContainer,
                                        softWrap = false,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "NIS: ${student.nis}",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "• ${student.roomName}",
                                fontSize = 10.sp,
                                color = Color.Gray,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (onWhatsAppClick != null) {
                        IconButton(
                            onClick = onWhatsAppClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("wa_lesson_student_${student.id}")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Kirim WA Wali ${student.fullName}",
                                tint = Color(0xFF16A34A),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Current Status Tag
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = when (currentStatus) {
                            AttendanceStatus.HADIR -> StatusSuccessContainer
                            AttendanceStatus.ALPA -> StatusErrorContainer
                            AttendanceStatus.SAKIT -> StatusWarningContainer
                            AttendanceStatus.IZIN -> DanaBlueContainer
                            AttendanceStatus.TERLAMBAT -> StatusWarningContainer
                        }
                    ) {
                        Text(
                            text = when (currentStatus) {
                                AttendanceStatus.HADIR -> "HADIR"
                                AttendanceStatus.ALPA -> "ALPA"
                                AttendanceStatus.SAKIT -> "SAKIT"
                                AttendanceStatus.IZIN -> "IZIN"
                                AttendanceStatus.TERLAMBAT -> "TERLAMBAT"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = when (currentStatus) {
                                AttendanceStatus.HADIR -> StatusSuccess
                                AttendanceStatus.ALPA -> StatusError
                                AttendanceStatus.SAKIT -> StatusWarning
                                AttendanceStatus.IZIN -> DanaBlue
                                AttendanceStatus.TERLAMBAT -> StatusWarning
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Primary Attendance Action Buttons (Present vs Absent + Other Statuses)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // 1. HADIR (PRESENT) BUTTON
                val isHadir = currentStatus == AttendanceStatus.HADIR
                Button(
                    enabled = enabled,
                    onClick = { onStatusChange(AttendanceStatus.HADIR) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isHadir) StatusSuccess else StatusSuccess.copy(alpha = 0.12f),
                        contentColor = if (isHadir) Color.White else StatusSuccess
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(38.dp)
                        .testTag("mark_present_${student.id}")
                ) {
                    Icon(
                        imageVector = if (isHadir) Icons.Default.CheckCircle else Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Hadir", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                // 2. ALPA (ABSENT) BUTTON
                val isAlpa = currentStatus == AttendanceStatus.ALPA
                Button(
                    enabled = enabled,
                    onClick = {
                        onStatusChange(AttendanceStatus.ALPA)
                        if (notes.isBlank()) onNotesChange("Tanpa keterangan")
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isAlpa) StatusError else StatusError.copy(alpha = 0.12f),
                        contentColor = if (isAlpa) Color.White else StatusError
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(38.dp)
                        .testTag("mark_absent_${student.id}")
                ) {
                    Icon(
                        imageVector = if (isAlpa) Icons.Default.Cancel else Icons.Default.Close,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Alpa", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                // 3. SAKIT BUTTON
                val isSakit = currentStatus == AttendanceStatus.SAKIT
                OutlinedButton(
                    enabled = enabled,
                    onClick = {
                        onStatusChange(AttendanceStatus.SAKIT)
                        showNotesInput = true
                    },
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isSakit) StatusWarningContainer else Color.Transparent,
                        contentColor = StatusWarning
                    ),
                    border = androidx.compose.foundation.BorderStroke(1.dp, if (isSakit) StatusWarning else Color.LightGray),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .testTag("mark_sick_${student.id}")
                ) {
                    Text("Sakit", fontSize = 10.sp, fontWeight = if (isSakit) FontWeight.Bold else FontWeight.Normal)
                }

                // 4. IZIN BUTTON
                val isIzin = currentStatus == AttendanceStatus.IZIN
                OutlinedButton(
                    enabled = enabled,
                    onClick = {
                        onStatusChange(AttendanceStatus.IZIN)
                        showNotesInput = true
                    },
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isIzin) DanaBlueContainer else Color.Transparent,
                        contentColor = DanaBlue
                    ),
                    border = androidx.compose.foundation.BorderStroke(1.dp, if (isIzin) DanaBlue else Color.LightGray),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .testTag("mark_permit_${student.id}")
                ) {
                    Text("Izin", fontSize = 10.sp, fontWeight = if (isIzin) FontWeight.Bold else FontWeight.Normal)
                }
            }

            // Expandable Notes input for Absences / Sickness / Reasons
            if (currentStatus != AttendanceStatus.HADIR || showNotesInput) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = notes,
                    enabled = enabled,
                    onValueChange = onNotesChange,
                    placeholder = {
                        Text(
                            text = when (currentStatus) {
                                AttendanceStatus.ALPA -> "Alasan alpa"
                                AttendanceStatus.SAKIT -> "Keterangan sakit..."
                                AttendanceStatus.IZIN -> "Keterangan izin..."
                                else -> "Catatan presensi..."
                            },
                            fontSize = 11.sp
                        )
                    },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.Notes, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("attendance_notes_${student.id}")
                )
            }
        }
    }
}

@Composable
private fun StatSummaryPill(
    label: String,
    count: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.08f),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "$count",
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                color = color
            )
            Text(
                text = label,
                fontSize = 9.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
