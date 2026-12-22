package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import java.text.SimpleDateFormat
import java.util.*

private val NIGHT_SESSION_ALIASES = setOf("Absen Malam", "Absensi Asrama Malam")

internal fun isNightSessionMatch(recordSessionName: String, aliases: Set<String> = NIGHT_SESSION_ALIASES): Boolean =
    aliases.any { it.equals(recordSessionName.trim(), ignoreCase = true) }

@Composable
fun NightAttendanceSection(
    currentUser: UserProfile,
    students: List<Student>,
    attendanceRecords: List<AttendanceRecord>,
    permanentAttendanceStatuses: Map<String, AttendanceStatus> = emptyMap(),
    onStatusChangePermanent: (AttendanceRecord) -> Unit = {},
    onSave: (List<AttendanceRecord>) -> Unit,
    headerContent: (@Composable () -> Unit)? = null,
    attendanceWindowSettings: AttendanceWindowSettings = AttendanceWindowSettings(),
    externalNowMinutes: Int? = null,
    externalCurrentWibTime: String? = null,
    externalTodayDateShort: String? = null,
    externalTodayDateFull: String? = null
) {
    val context = LocalContext.current
    val canManage = currentUser.role.canManageAttendance

    var fallbackNowMinutes by remember { mutableIntStateOf(AttendanceTimeWindowHelper.currentMinutesOfDay()) }
    var fallbackCurrentWibTime by remember { mutableStateOf(AttendanceTimeWindowHelper.formatCurrentWibTime()) }
    var fallbackTodayDateStr by remember { mutableStateOf(AttendanceTimeWindowHelper.formatDateShort()) }
    var fallbackTodayDateFull by remember { mutableStateOf(AttendanceTimeWindowHelper.formatDateFull()) }
    if (externalNowMinutes == null) {
        LaunchedEffect(Unit) {
            while (true) {
                delay(60_000L)
                fallbackNowMinutes = AttendanceTimeWindowHelper.currentMinutesOfDay()
                fallbackCurrentWibTime = AttendanceTimeWindowHelper.formatCurrentWibTime()
                fallbackTodayDateStr = AttendanceTimeWindowHelper.formatDateShort()
                fallbackTodayDateFull = AttendanceTimeWindowHelper.formatDateFull()
            }
        }
    }
    val nowMinutes = externalNowMinutes ?: fallbackNowMinutes
    val currentWibTime = externalCurrentWibTime ?: fallbackCurrentWibTime
    val todayDateStr = externalTodayDateShort ?: fallbackTodayDateStr
    val todayDateFull = externalTodayDateFull ?: fallbackTodayDateFull
    val nightSchedule = remember { AttendanceTimeWindowHelper.resolveNightAttendanceSchedule() }
    val windowEvaluation = remember(attendanceWindowSettings, currentUser.role, nowMinutes) {
        AttendanceTimeWindowHelper.evaluate(
            activityName = "Absen Malam",
            schedule = nightSchedule,
            settings = attendanceWindowSettings,
            userRole = currentUser.role,
            nowMinutes = nowMinutes,
            dayOffsetFromToday = 0
        )
    }
    val canRecordNow = canManage && windowEvaluation.canRecord

    val boardingStudents = remember(students) {
        students.filter { it.status.equals("Aktif", ignoreCase = true) || it.isBoarding }
            .ifEmpty { students }
    }

    val scopedStudents = remember(boardingStudents, currentUser) {
        if (currentUser.role.isPersonalScopeOnly && !currentUser.linkedStudentId.isNullOrBlank()) {
            boardingStudents.filter { it.id == currentUser.linkedStudentId }
        } else {
            boardingStudents
        }
    }

    val tonightSavedByStudent = remember(attendanceRecords, todayDateStr) {
        attendanceRecords
            .filter { rec ->
                AttendanceTimeWindowHelper.isSameDate(rec.date, todayDateStr) &&
                    isNightSessionMatch(rec.sessionName)
            }
            .associateBy { it.studentId }
    }

    val officerRecordedCount = remember(scopedStudents, tonightSavedByStudent) {
        scopedStudents.count { st ->
            val rec = tonightSavedByStudent[st.id]
            rec != null && !AttendanceTimeWindowHelper.isAutoFillAttendanceNote(rec.notes)
        }
    }
    val isNightAutoFilledPendingOfficer = scopedStudents.isNotEmpty() && officerRecordedCount == 0

    val statusMap = remember { mutableStateMapOf<String, AttendanceStatus>() }
    val notesMap = remember { mutableStateMapOf<String, String>() }
    var postSaveWaCandidates by remember(todayDateStr) {
        mutableStateOf<List<SavedAttendanceWaCandidate>?>(null)
    }
    var showPostSaveWaDialog by remember { mutableStateOf(false) }

    fun buildNightRecord(student: Student, status: AttendanceStatus, customNote: String): AttendanceRecord {
        val roomLabel = student.roomName.ifBlank { "Asrama" }
        val trimmedNote = customNote.trim()
        val fullNote = buildString {
            append("Absen Malam ($roomLabel)")
            if (trimmedNote.isNotBlank()) {
                append(" - ")
                append(trimmedNote)
            }
        }
        return AttendanceRecord(
            id = "att_perm_absen_malam_${student.id}",
            studentId = student.id,
            studentName = student.fullName,
            sessionName = "Absen Malam",
            status = status,
            date = todayDateStr,
            notes = fullNote
        )
    }

    LaunchedEffect(scopedStudents, tonightSavedByStudent, permanentAttendanceStatuses) {
        scopedStudents.forEach { st ->
            val saved = tonightSavedByStudent[st.id]
            val resolvedStatus = saved?.status ?: AttendanceStatus.HADIR
            statusMap[st.id] = resolvedStatus
            val cleanedNote = saved?.notes
                ?.replace(Regex("^Absen Malam\\s*(\\(.*?\\))?\\s*-?\\s*", RegexOption.IGNORE_CASE), "")
                ?.trim()
                .orEmpty()
            if (cleanedNote.isNotBlank() &&
                !AttendanceTimeWindowHelper.isAutoFillAttendanceNote(cleanedNote) &&
                !cleanedNote.equals("Status Permanen Santri", ignoreCase = true)
            ) {
                if (st.id !in notesMap || notesMap[st.id].isNullOrBlank()) {
                    notesMap[st.id] = cleanedNote
                }
            }
        }
    }

    val listState = rememberLazyListState()
    val pagination = rememberLazyPaginationState(
        totalCount = scopedStudents.size,
        initialPageSize = 20,
        pageStep = 20,
        resetKey = currentUser.id
    )
    val pagedStudents = remember(scopedStudents, pagination.visibleCount) {
        if (scopedStudents.size <= pagination.visibleCount) {
            scopedStudents
        } else {
            scopedStudents.subList(0, pagination.visibleCount)
        }
    }
    LazyListLoadMoreTrigger(
        listState = listState,
        hasMore = pagination.hasMore,
        onLoadMore = { pagination.loadMore() }
    )

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .testTag("night_attendance_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        if (headerContent != null) {
            item(key = "night_header", contentType = "header") { headerContent() }
        }

        item(key = "night_time_window_banner", contentType = "banner") {
            AttendanceTimeWindowBanner(
                evaluation = windowEvaluation,
                activityName = "Absen Malam",
                dateLabel = todayDateFull,
                currentTimeLabel = currentWibTime,
                isAutoFilledPendingOfficer = isNightAutoFilledPendingOfficer,
                officerRecordedCount = officerRecordedCount,
                totalStudents = scopedStudents.size
            )
        }

        // Baris ringkas judul & tombol Semua Hadir (langsung diikuti daftar per santri)
        item(key = "night_title_row", contentType = "controls") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Absen Malam Per Santri",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$todayDateFull • ${nightSchedule.formatScheduleLabel()} • ${scopedStudents.size} Santri",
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
                            val recordsToSave = scopedStudents.map { st ->
                                statusMap[st.id] = AttendanceStatus.HADIR
                                notesMap.remove(st.id)
                                buildNightRecord(st, AttendanceStatus.HADIR, "")
                            }
                            onSave(recordsToSave)
                            postSaveWaCandidates = scopedStudents.map { st ->
                                SavedAttendanceWaCandidate(
                                    student = st,
                                    sessionName = "Absen Malam",
                                    status = AttendanceStatus.HADIR,
                                    date = todayDateStr,
                                    recordedBy = currentUser.name
                                )
                            }
                            Toast.makeText(
                                context,
                                "Semua santri tersimpan permanen Hadir Absen Malam",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldContainer,
                            contentColor = OnEmeraldContainer
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("night_attendance_mark_all_present")
                    ) {
                        Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Semua Hadir", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (scopedStudents.isEmpty()) {
            item(key = "night_empty", contentType = "empty_state") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PeopleOutline,
                            contentDescription = "Belum ada data santri",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = "Belum ada data santri untuk diabsen.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(
                items = pagedStudents,
                key = { it.id },
                contentType = { "night_student_card" }
            ) { student ->
                val tonightRec = tonightSavedByStudent[student.id]
                val currentStatus = statusMap[student.id]
                    ?: tonightRec?.status
                    ?: AttendanceStatus.HADIR
                val currentNote = notesMap[student.id] ?: ""
                val isOfficerRecordedTonight = tonightRec != null && !AttendanceTimeWindowHelper.isAutoFillAttendanceNote(tonightRec.notes)
                val isAutoFilledDefault = !isOfficerRecordedTonight

                NightAttendanceStudentCard(
                    student = student,
                    currentStatus = currentStatus,
                    currentNote = currentNote,
                    isSavedTonight = isOfficerRecordedTonight,
                    isAutoFilledDefault = isAutoFilledDefault,
                    canManage = canManage,
                    isRecordingEnabled = canRecordNow,
                    onWhatsAppClick = if (canManage) {
                        {
                            dispatchStudentAttendanceWhatsApp(
                                context = context,
                                student = student,
                                sessionName = "Absen Malam",
                                status = currentStatus,
                                date = todayDateStr,
                                recordedBy = currentUser.name
                            )
                        }
                    } else null,
                    onStatusChange = { newStatus ->
                        if (!canRecordNow) return@NightAttendanceStudentCard
                        statusMap[student.id] = newStatus
                        val updatedNote = if (newStatus == AttendanceStatus.HADIR) {
                            notesMap.remove(student.id)
                            ""
                        } else {
                            notesMap[student.id].orEmpty()
                        }
                        onStatusChangePermanent(buildNightRecord(student, newStatus, updatedNote))
                    },
                    onNoteChange = { newNote ->
                        if (!canRecordNow) return@NightAttendanceStudentCard
                        notesMap[student.id] = newNote
                        val activeStatus = statusMap[student.id] ?: currentStatus
                        onStatusChangePermanent(buildNightRecord(student, activeStatus, newNote))
                    }
                )
            }

            if (pagination.hasMore) {
                item(key = "night_load_more", contentType = "load_more") {
                    LazyLoadMoreFooter(
                        shownCount = pagedStudents.size,
                        totalCount = scopedStudents.size,
                        itemLabel = "santri",
                        onLoadMore = { pagination.loadMore() },
                        testTag = "night_attendance_load_more_footer"
                    )
                }
            }
        }

        if (canManage && scopedStudents.isNotEmpty()) {
            postSaveWaCandidates?.let { candidates ->
                item(key = "night_post_save_wa_prompt", contentType = "wa_prompt") {
                    PostSaveAttendanceWhatsAppBanner(
                        sessionName = "Absen Malam",
                        totalSaved = candidates.size,
                        urgentCount = candidates.count { it.status != AttendanceStatus.HADIR },
                        onOpenWhatsAppDispatcher = { showPostSaveWaDialog = true },
                        onDismiss = { postSaveWaCandidates = null }
                    )
                }
            }

            item(key = "night_save_footer", contentType = "footer") {
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    enabled = canRecordNow,
                    onClick = {
                        val recordsToSave = scopedStudents.map { student ->
                            val status = statusMap[student.id] ?: AttendanceStatus.HADIR
                            val customNote = notesMap[student.id].orEmpty()
                            buildNightRecord(student, status, customNote)
                        }
                        onSave(recordsToSave)
                        postSaveWaCandidates = scopedStudents.map { st ->
                            SavedAttendanceWaCandidate(
                                student = st,
                                sessionName = "Absen Malam",
                                status = statusMap[st.id] ?: AttendanceStatus.HADIR,
                                date = todayDateStr,
                                recordedBy = currentUser.name
                            )
                        }
                        Toast.makeText(
                            context,
                            "Absen Malam tersimpan permanen (${recordsToSave.size} santri)",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("save_night_attendance_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Icon(
                        imageVector = if (canRecordNow) Icons.Default.CloudUpload else Icons.Default.LockClock,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (canRecordNow) {
                            "Simpan Absen Malam (${scopedStudents.size} Santri)"
                        } else {
                            "Waktu Absen Ditutup (${windowEvaluation.deadlineLabel})"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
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

@Composable
private fun NightAttendanceStudentCard(
    student: Student,
    currentStatus: AttendanceStatus,
    currentNote: String,
    isSavedTonight: Boolean,
    isAutoFilledDefault: Boolean = false,
    canManage: Boolean,
    isRecordingEnabled: Boolean = canManage,
    onStatusChange: (AttendanceStatus) -> Unit,
    onNoteChange: (String) -> Unit,
    onWhatsAppClick: (() -> Unit)? = null
) {
    val initials = remember(student.fullName) {
        student.fullName.trim().split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.take(1).uppercase() }
            .ifBlank { "S" }
    }

    val statusBorderColor = when (currentStatus) {
        AttendanceStatus.HADIR -> EmeraldPrimary.copy(alpha = 0.3f)
        AttendanceStatus.IZIN -> StatusWarning.copy(alpha = 0.55f)
        AttendanceStatus.SAKIT -> StatusInfo.copy(alpha = 0.55f)
        AttendanceStatus.TERLAMBAT -> Color(0xFFE65100).copy(alpha = 0.55f)
        AttendanceStatus.ALPA -> StatusError.copy(alpha = 0.65f)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("night_student_card_${student.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, statusBorderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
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
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(
                                if (student.gender == Gender.PUTRI) Color(0xFFFCE7F3)
                                else EmeraldContainer
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = initials,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (student.gender == Gender.PUTRI) Color(0xFFBE185D) else EmeraldPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                                    shape = RoundedCornerShape(6.dp),
                                    color = StatusWarningContainer.copy(alpha = 0.8f)
                                ) {
                                    Text(
                                        text = "Auto Hadir",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = StatusWarning,
                                        softWrap = false,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            } else if (isSavedTonight) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = EmeraldContainer
                                ) {
                                    Text(
                                        text = "Diabsen",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = OnEmeraldContainer,
                                        softWrap = false,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = "${student.roomName.ifBlank { "Asrama" }} • NIS ${student.nis}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (onWhatsAppClick != null) {
                        IconButton(
                            onClick = onWhatsAppClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("wa_night_student_${student.id}")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Kirim WA Wali ${student.fullName}",
                                tint = Color(0xFF16A34A),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = when (currentStatus) {
                            AttendanceStatus.HADIR -> StatusSuccessContainer
                            AttendanceStatus.IZIN -> StatusWarningContainer
                            AttendanceStatus.SAKIT -> StatusInfoContainer
                            AttendanceStatus.TERLAMBAT -> Color(0xFFFFF3E0)
                            AttendanceStatus.ALPA -> StatusErrorContainer
                        }
                    ) {
                        Text(
                            text = currentStatus.label,
                            color = when (currentStatus) {
                                AttendanceStatus.HADIR -> StatusSuccess
                                AttendanceStatus.IZIN -> StatusWarning
                                AttendanceStatus.SAKIT -> StatusInfo
                                AttendanceStatus.TERLAMBAT -> Color(0xFFE65100)
                                AttendanceStatus.ALPA -> StatusError
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (canManage) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    val statuses = listOf(
                        Triple(AttendanceStatus.HADIR, "Hadir", StatusSuccess),
                        Triple(AttendanceStatus.IZIN, "Izin", StatusWarning),
                        Triple(AttendanceStatus.SAKIT, "Sakit", StatusInfo),
                        Triple(AttendanceStatus.TERLAMBAT, "Telat", Color(0xFFE65100)),
                        Triple(AttendanceStatus.ALPA, "Alpa", StatusError)
                    )

                    statuses.forEach { (status, label, activeColor) ->
                        val isSelected = currentStatus == status
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = if (isSelected) activeColor
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .alpha(if (isRecordingEnabled) 1f else 0.5f)
                                .clip(RoundedCornerShape(9.dp))
                                .clickable(enabled = isRecordingEnabled) { onStatusChange(status) }
                                .testTag("night_status_${student.id}_${status.code}")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 2.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                if (currentStatus != AttendanceStatus.HADIR) {
                    val quickSuggestions = when (currentStatus) {
                        AttendanceStatus.IZIN -> listOf("Izin pulang", "Izin keluarga", "Tugas pondok")
                        AttendanceStatus.SAKIT -> listOf("Istirahat di UKS", "Istirahat di kamar", "Berobat")
                        AttendanceStatus.TERLAMBAT -> listOf("Telat kembali ke kamar", "Dari masjid")
                        AttendanceStatus.ALPA -> listOf("Tidak di kamar", "Keluar tanpa izin")
                        else -> emptyList()
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (quickSuggestions.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                quickSuggestions.forEach { preset ->
                                    SuggestionChip(
                                        enabled = isRecordingEnabled,
                                        onClick = { onNoteChange(preset) },
                                        label = { Text(preset, fontSize = 10.sp) }
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = currentNote,
                            enabled = isRecordingEnabled,
                            onValueChange = onNoteChange,
                            placeholder = { Text("Catatan kontrol malam (opsional)...", fontSize = 11.sp) },
                            singleLine = true,
                            textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            } else if (currentNote.isNotBlank()) {
                Text(
                    text = "Catatan: $currentNote",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
