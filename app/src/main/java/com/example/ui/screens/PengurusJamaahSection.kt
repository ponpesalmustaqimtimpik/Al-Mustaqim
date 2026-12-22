package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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

internal val DAILY_JAMAAH_ONLY_SESSIONS: List<String> = listOf(
    "Shalat Subuh",
    "Shalat Dzuhur",
    "Shalat Ashar",
    "Shalat Maghrib",
    "Shalat Isya'"
)

internal val DAILY_KEGIATAN_ONLY_SESSIONS: List<String> = listOf(
    "Halaqah Al-Qur'an Pagi",
    "Ro'an & Kebersihan Asrama",
    "Pengajian Rutin / Simaan",
    "Kajian Kitab Malam"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PengurusJamaahSection(
    students: List<Student>,
    attendanceRecords: List<AttendanceRecord> = emptyList(),
    permanentAttendanceStatuses: Map<String, AttendanceStatus> = emptyMap(),
    onStatusChangePermanent: (AttendanceRecord) -> Unit = {},
    onSave: (List<AttendanceRecord>) -> Unit,
    headerContent: (@Composable () -> Unit)? = null,
    currentUser: UserProfile? = null,
    attendanceWindowSettings: AttendanceWindowSettings = AttendanceWindowSettings(),
    sessions: List<String> = DAILY_JAMAAH_ONLY_SESSIONS,
    selectedSessionIndex: Int? = null,
    onSelectedSessionChange: ((Int) -> Unit)? = null,
    madinClasses: List<MadinClass> = emptyList(),
    externalNowMinutes: Int? = null,
    externalCurrentWibTime: String? = null,
    externalTodayDateShort: String? = null,
    externalTodayDateFull: String? = null
) {
    val context = LocalContext.current
    val jamaahSessions = remember(sessions) {
        sessions.ifEmpty { DAILY_JAMAAH_ONLY_SESSIONS }
    }
    val sessionSchedules = remember(jamaahSessions) {
        jamaahSessions.map { AttendanceTimeWindowHelper.resolveJamaahSchedule(it) }
    }

    var fallbackNowMinutes by remember { mutableIntStateOf(AttendanceTimeWindowHelper.currentMinutesOfDay()) }
    var fallbackCurrentWibTime by remember { mutableStateOf(AttendanceTimeWindowHelper.formatCurrentWibTime()) }
    var fallbackTodayStr by remember { mutableStateOf(AttendanceTimeWindowHelper.formatDateShort()) }
    var fallbackTodayFullStr by remember { mutableStateOf(AttendanceTimeWindowHelper.formatDateFull()) }
    if (externalNowMinutes == null) {
        LaunchedEffect(Unit) {
            while (true) {
                delay(60_000L)
                fallbackNowMinutes = AttendanceTimeWindowHelper.currentMinutesOfDay()
                fallbackCurrentWibTime = AttendanceTimeWindowHelper.formatCurrentWibTime()
                fallbackTodayStr = AttendanceTimeWindowHelper.formatDateShort()
                fallbackTodayFullStr = AttendanceTimeWindowHelper.formatDateFull()
            }
        }
    }
    val nowMinutes = externalNowMinutes ?: fallbackNowMinutes
    val currentWibTime = externalCurrentWibTime ?: fallbackCurrentWibTime
    val todayStr = externalTodayDateShort ?: fallbackTodayStr
    val todayFullStr = externalTodayDateFull ?: fallbackTodayFullStr

    var internalSelectedIndex by remember(jamaahSessions) {
        mutableIntStateOf(
            AttendanceTimeWindowHelper.findBestInitialIndex(
                schedules = sessionSchedules,
                settings = attendanceWindowSettings,
                userRole = currentUser?.role ?: UserRole.STUDENT_OFFICER,
                nowMinutes = nowMinutes
            )
        )
    }
    val activeSessionIndex = (selectedSessionIndex ?: internalSelectedIndex).coerceIn(0, jamaahSessions.lastIndex)

    val currentJamaahSession = jamaahSessions[activeSessionIndex]
    val currentSchedule = sessionSchedules[activeSessionIndex]
    val currentSessionKey = remember(currentJamaahSession) {
        SimpRepository.canonicalSessionKey(currentJamaahSession)
    }

    val canManage = currentUser?.role?.canManageAttendance ?: true
    val windowEvaluation = remember(currentJamaahSession, attendanceWindowSettings, currentUser?.role, nowMinutes) {
        AttendanceTimeWindowHelper.evaluate(
            activityName = currentJamaahSession,
            schedule = currentSchedule,
            settings = attendanceWindowSettings,
            userRole = currentUser?.role ?: UserRole.STUDENT_OFFICER,
            nowMinutes = nowMinutes,
            dayOffsetFromToday = 0
        )
    }
    val canRecordNow = canManage && windowEvaluation.canRecord

    val todaySavedByStudent = remember(attendanceRecords, currentSessionKey, todayStr) {
        attendanceRecords
            .filter { rec ->
                SimpRepository.canonicalSessionKey(rec.sessionName) == currentSessionKey &&
                    AttendanceTimeWindowHelper.isSameDate(rec.date, todayStr)
            }
            .associateBy { it.studentId }
    }

    val availableClasses = remember(madinClasses, students) {
        AttendanceClassGrouping.resolveAvailableClasses(
            madinClasses = madinClasses,
            students = students
        )
    }
    var selectedClassFilterIndex by remember { mutableIntStateOf(0) }
    val safeClassFilterIndex = selectedClassFilterIndex.coerceIn(0, availableClasses.size)
    val selectedClassObj = if (safeClassFilterIndex > 0) availableClasses.getOrNull(safeClassFilterIndex - 1) else null
    val activeClassScopeLabel = selectedClassObj?.name ?: "Semua Kelas"

    val groupedStudents = remember(students, availableClasses, safeClassFilterIndex) {
        AttendanceClassGrouping.filterAndGroupStudents(
            students = students,
            availableClasses = availableClasses,
            selectedClassFilterIndex = safeClassFilterIndex
        )
    }
    val scopedStudents = remember(groupedStudents) {
        groupedStudents.map { it.second }
    }

    val classStatsByLabel = remember(students, availableClasses, todaySavedByStudent) {
        val groupedAll = AttendanceClassGrouping.filterAndGroupStudents(
            students = students,
            availableClasses = availableClasses,
            selectedClassFilterIndex = 0
        )
        groupedAll.groupBy({ it.first }, { it.second }).mapValues { (_, list) ->
            val recorded = list.count { st ->
                val rec = todaySavedByStudent[st.id]
                rec != null && !AttendanceTimeWindowHelper.isAutoFillAttendanceNote(rec.notes)
            }
            recorded to list.size
        }
    }

    val officerRecordedCount = remember(scopedStudents, todaySavedByStudent) {
        scopedStudents.count { st ->
            val rec = todaySavedByStudent[st.id]
            rec != null && !AttendanceTimeWindowHelper.isAutoFillAttendanceNote(rec.notes)
        }
    }
    val isSessionAutoFilledPendingOfficer = scopedStudents.isNotEmpty() && officerRecordedCount == 0

    val santriAttendanceMap = remember { mutableStateMapOf<String, AttendanceStatus>() }
    var postSaveWaCandidates by remember(currentSessionKey, todayStr, safeClassFilterIndex) {
        mutableStateOf<List<SavedAttendanceWaCandidate>?>(null)
    }
    var showPostSaveWaDialog by remember { mutableStateOf(false) }

    LaunchedEffect(
        currentJamaahSession,
        scopedStudents,
        todaySavedByStudent,
        permanentAttendanceStatuses
    ) {
        santriAttendanceMap.clear()
        scopedStudents.forEach { st ->
            val todayRec = todaySavedByStudent[st.id]
            val resolvedStatus = todayRec?.status ?: AttendanceStatus.HADIR
            santriAttendanceMap[st.id] = resolvedStatus
        }
    }

    val listState = rememberLazyListState()
    val pagination = rememberLazyPaginationState(
        totalCount = groupedStudents.size,
        initialPageSize = 20,
        pageStep = 20,
        resetKey = "$currentSessionKey-$activeSessionIndex-$safeClassFilterIndex"
    )
    val pagedGroupedStudents = remember(groupedStudents, pagination.visibleCount) {
        if (groupedStudents.size <= pagination.visibleCount) {
            groupedStudents
        } else {
            groupedStudents.subList(0, pagination.visibleCount)
        }
    }
    LazyListLoadMoreTrigger(
        listState = listState,
        hasMore = pagination.hasMore,
        onLoadMore = { pagination.loadMore() }
    )

    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 16.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("pengurus_jamaah_section")
    ) {
        if (headerContent != null) {
            item(key = "jamaah_header", contentType = "header") {
                headerContent()
            }
        }

        item(key = "jamaah_session_controls", contentType = "controls") {
            Column {
                AttendanceTimeWindowBanner(
                    evaluation = windowEvaluation,
                    activityName = currentJamaahSession,
                    dateLabel = todayFullStr,
                    currentTimeLabel = currentWibTime,
                    isAutoFilledPendingOfficer = isSessionAutoFilledPendingOfficer,
                    officerRecordedCount = officerRecordedCount,
                    totalStudents = scopedStudents.size
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Filter & Pembagian Santri Per Kelas (mengikuti struktur kelas Madin)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("jamaah_class_filter_card")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.School,
                                    contentDescription = "Filter Kelas Jamaah",
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Pembagian Per Kelas",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = EmeraldContainer.copy(alpha = 0.7f)
                            ) {
                                Text(
                                    text = "$activeClassScopeLabel • ${scopedStudents.size} Santri",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = EmeraldPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            item(key = "jamaah_class_all") {
                                FilterChip(
                                    selected = safeClassFilterIndex == 0,
                                    onClick = { selectedClassFilterIndex = 0 },
                                    label = {
                                        Text(
                                            text = "Semua Kelas (${students.size})",
                                            fontSize = 10.5.sp,
                                            fontWeight = if (safeClassFilterIndex == 0) FontWeight.ExtraBold else FontWeight.Medium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = EmeraldPrimary,
                                        selectedLabelColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("jamaah_class_filter_0")
                                )
                            }
                            itemsIndexed(availableClasses, key = { _, cls -> cls.id }) { idx, cls ->
                                val filterIdx = idx + 1
                                val isSelected = safeClassFilterIndex == filterIdx
                                val (recordedInCls, totalInCls) = classStatsByLabel[cls.name] ?: (0 to 0)
                                val isClassDone = totalInCls > 0 && recordedInCls == totalInCls
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectedClassFilterIndex = filterIdx },
                                    leadingIcon = if (isClassDone) {
                                        {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = "Kelas ${cls.name} selesai diabsen",
                                                tint = if (isSelected) Color.White else StatusSuccess,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    } else null,
                                    label = {
                                        Text(
                                            text = "${cls.name} ($totalInCls)",
                                            fontSize = 10.5.sp,
                                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = EmeraldPrimary,
                                        selectedLabelColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("jamaah_class_filter_$filterIdx")
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (selectedClassObj != null) {
                                "Absensi • $currentJamaahSession (${selectedClassObj.name})"
                            } else {
                                "Absensi • $currentJamaahSession"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$todayFullStr • ${currentSchedule.formatScheduleLabel()} • ${scopedStudents.size} Santri",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (canManage && scopedStudents.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            enabled = canRecordNow,
                            onClick = {
                                val officerName = currentUser?.name ?: "Pengurus"
                                val records = scopedStudents.map { st ->
                                    santriAttendanceMap[st.id] = AttendanceStatus.HADIR
                                    AttendanceRecord(
                                        id = "att_perm_${currentSessionKey}_${st.id}",
                                        studentId = st.id,
                                        studentName = st.fullName,
                                        sessionName = currentJamaahSession,
                                        status = AttendanceStatus.HADIR,
                                        date = todayStr,
                                        notes = "Diabsen Pengurus • $currentJamaahSession"
                                    )
                                }
                                onSave(records)
                                postSaveWaCandidates = scopedStudents.map { st ->
                                    SavedAttendanceWaCandidate(
                                        student = st,
                                        sessionName = currentJamaahSession,
                                        status = AttendanceStatus.HADIR,
                                        date = todayStr,
                                        recordedBy = officerName
                                    )
                                }
                                Toast.makeText(
                                    context,
                                    "Semua santri $activeClassScopeLabel dikonfirmasi Hadir • $currentJamaahSession",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldContainer, contentColor = EmeraldPrimary),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("jamaah_mark_all_present_button")
                        ) {
                            Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (selectedClassObj != null) "Hadir Kelas Ini" else "Semua Hadir",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        if (scopedStudents.isEmpty()) {
            item(key = "jamaah_empty_class", contentType = "empty") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("jamaah_empty_class_card"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.School,
                            contentDescription = "Tidak ada santri di kelas ini",
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = "Belum ada santri di $activeClassScopeLabel",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Pilih kelas lain pada filter di atas atau tampilkan seluruh kelas.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (safeClassFilterIndex != 0) {
                            OutlinedButton(
                                onClick = { selectedClassFilterIndex = 0 },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("jamaah_reset_class_filter_btn")
                            ) {
                                Text("Tampilkan Semua Kelas", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        itemsIndexed(
            items = pagedGroupedStudents,
            key = { _, pair -> pair.second.id },
            contentType = { _, _ -> "jamaah_student_row" }
        ) { index, (studentClassLabel, student) ->
            val showClassGroupHeader = safeClassFilterIndex == 0 &&
                (index == 0 || pagedGroupedStudents[index - 1].first != studentClassLabel)
            val (recordedInCls, totalInCls) = classStatsByLabel[studentClassLabel] ?: (0 to 0)
            val todayRec = todaySavedByStudent[student.id]
            val currentStatus = santriAttendanceMap[student.id]
                ?: todayRec?.status
                ?: AttendanceStatus.HADIR
            val isOfficerRecordedToday = todayRec != null && !AttendanceTimeWindowHelper.isAutoFillAttendanceNote(todayRec.notes)
            val isAutoFilledDefault = !isOfficerRecordedToday

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (showClassGroupHeader) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = EmeraldContainer.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = if (index == 0) 0.dp else 4.dp)
                            .testTag("jamaah_class_group_header_$studentClassLabel")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Class,
                                    contentDescription = "Kelompok $studentClassLabel",
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Column {
                                    Text(
                                        text = studentClassLabel,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = EmeraldPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$recordedInCls/$totalInCls santri diabsen",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            val targetIdx = availableClasses.indexOfFirst {
                                it.name.equals(studentClassLabel, ignoreCase = true)
                            }
                            if (targetIdx >= 0) {
                                OutlinedButton(
                                    onClick = { selectedClassFilterIndex = targetIdx + 1 },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Fokus Kelas", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                StudentAttendanceRowItem(
                    studentName = student.fullName,
                    nis = student.nis,
                    roomName = student.roomName,
                    className = studentClassLabel,
                    currentStatus = currentStatus,
                    isSavedPermanently = isOfficerRecordedToday,
                    isAutoFilledDefault = isAutoFilledDefault,
                    studentIdTag = student.id,
                    enabled = canRecordNow,
                    onWhatsAppClick = if (canManage) {
                        {
                            dispatchStudentAttendanceWhatsApp(
                                context = context,
                                student = student,
                                sessionName = currentJamaahSession,
                                status = currentStatus,
                                date = todayStr,
                                recordedBy = currentUser?.name ?: "Pengurus"
                            )
                        }
                    } else null,
                    onStatusChange = { newStatus ->
                        if (!canRecordNow) return@StudentAttendanceRowItem
                        santriAttendanceMap[student.id] = newStatus
                        onStatusChangePermanent(
                            AttendanceRecord(
                                id = "att_perm_${currentSessionKey}_${student.id}",
                                studentId = student.id,
                                studentName = student.fullName,
                                sessionName = currentJamaahSession,
                                status = newStatus,
                                date = todayStr,
                                notes = "Diabsen Pengurus • $currentJamaahSession"
                            )
                        )
                    }
                )
            }
        }

        if (pagination.hasMore) {
            item(key = "jamaah_load_more", contentType = "load_more") {
                LazyLoadMoreFooter(
                    shownCount = pagedGroupedStudents.size,
                    totalCount = groupedStudents.size,
                    itemLabel = "santri",
                    onLoadMore = { pagination.loadMore() },
                    testTag = "jamaah_load_more_footer"
                )
            }
        }

        if (canManage && scopedStudents.isNotEmpty()) {
            postSaveWaCandidates?.let { candidates ->
                item(key = "jamaah_post_save_wa_prompt", contentType = "wa_prompt") {
                    PostSaveAttendanceWhatsAppBanner(
                        sessionName = currentJamaahSession,
                        totalSaved = candidates.size,
                        urgentCount = candidates.count { it.status != AttendanceStatus.HADIR },
                        onOpenWhatsAppDispatcher = { showPostSaveWaDialog = true },
                        onDismiss = { postSaveWaCandidates = null }
                    )
                }
            }

            item(key = "jamaah_save_footer", contentType = "footer") {
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    enabled = canRecordNow,
                    onClick = {
                        val officerName = currentUser?.name ?: "Pengurus"
                        val records = scopedStudents.map { st ->
                            AttendanceRecord(
                                id = "att_perm_${currentSessionKey}_${st.id}",
                                studentId = st.id,
                                studentName = st.fullName,
                                sessionName = currentJamaahSession,
                                status = santriAttendanceMap[st.id] ?: AttendanceStatus.HADIR,
                                date = todayStr,
                                notes = "Diabsen Pengurus • $currentJamaahSession"
                            )
                        }
                        onSave(records)
                        postSaveWaCandidates = scopedStudents.map { st ->
                            SavedAttendanceWaCandidate(
                                student = st,
                                sessionName = currentJamaahSession,
                                status = santriAttendanceMap[st.id] ?: AttendanceStatus.HADIR,
                                date = todayStr,
                                recordedBy = officerName
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("save_jamaah_attendance_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        if (canRecordNow) Icons.Default.CloudUpload else Icons.Default.LockClock,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (canRecordNow) {
                            if (selectedClassObj != null) {
                                "Simpan Absensi $currentJamaahSession • ${selectedClassObj.name}"
                            } else {
                                "Simpan & Konfirmasi Absensi $currentJamaahSession"
                            }
                        } else {
                            "Waktu Absen Ditutup (${windowEvaluation.deadlineLabel})"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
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
}
