package com.example.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AttendanceRecord
import com.example.data.model.DailyLesson
import com.example.data.model.DisciplineRecord
import com.example.data.model.HafalanRecord
import com.example.data.model.InstitutionSettings
import com.example.data.model.LeaveRequest
import com.example.data.model.MadinAttendanceRecord
import com.example.data.model.MadinSession
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.ScheduledActivityAutoFillStatus
import com.example.data.model.SchoolAttendanceRecord
import com.example.data.model.Student
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.WeeklyAttendanceArchive
import com.example.service.GeminiAiUiState
import com.example.ui.SimpUiState
import com.example.ui.SimpViewModel
import com.example.ui.screens.AttendanceScreen
import com.example.ui.screens.GuardianAttendanceReportScreen
import com.example.ui.screens.UnlinkedStudentProfileScreen

@Composable
fun AttendanceTabRoute(
    currentUser: UserProfile,
    institution: InstitutionSettings = InstitutionSettings(),
    accessibleStudents: List<Student>,
    students: List<Student>,
    attendanceRecords: List<AttendanceRecord>,
    disciplineRecords: List<DisciplineRecord>,
    leaveRequests: List<LeaveRequest>,
    madinSessions: List<MadinSession>,
    dailyLessons: List<DailyLesson>,
    madinAttendanceRecords: List<MadinAttendanceRecord>,
    schoolAttendanceRecords: List<SchoolAttendanceRecord>,
    weeklyAttendanceArchives: List<WeeklyAttendanceArchive>,
    hafalanRecords: List<HafalanRecord> = emptyList(),
    pocketMoneyTransactions: List<PocketMoneyTransaction> = emptyList(),
    isAutoFillAttendanceEnabled: Boolean,
    autoFillActivityStatuses: List<ScheduledActivityAutoFillStatus>,
    geminiUiState: GeminiAiUiState,
    uiState: SimpUiState,
    viewModel: SimpViewModel
) {
    val permanentAttendanceStatuses by viewModel.permanentAttendanceStatuses.collectAsStateWithLifecycle()
    val permanentMadinStatuses by viewModel.permanentMadinStatuses.collectAsStateWithLifecycle()
    val attendanceWindowSettings by viewModel.attendanceWindowSettings.collectAsStateWithLifecycle()
    val attendanceNotifications by viewModel.attendanceNotifications.collectAsStateWithLifecycle()

    if (currentUser.role == UserRole.GUARDIAN) {
        val guardianStudent = accessibleStudents.find { currentUser.linkedStudentId != null && it.id == currentUser.linkedStudentId }
            ?: accessibleStudents.find { it.guardianId == currentUser.id || (currentUser.phone.isNotBlank() && it.guardianPhone == currentUser.phone) }
        if (guardianStudent != null) {
            val attendanceSummary = viewModel.getGuardianAttendanceSummary(guardianStudent.id)
            GuardianAttendanceReportScreen(
                student = guardianStudent,
                institution = institution,
                attendanceSummary = attendanceSummary,
                attendanceRecords = attendanceRecords,
                madinAttendanceRecords = madinAttendanceRecords,
                hafalanRecords = hafalanRecords,
                pocketMoneyTransactions = pocketMoneyTransactions,
                currentPocketMoneyBalance = viewModel.getStudentBalance(guardianStudent.id),
                leaveRequests = leaveRequests,
                attendanceNotifications = attendanceNotifications,
                onMarkAttendanceNotifRead = { viewModel.markAttendanceNotificationAsRead(it) },
                geminiUiState = geminiUiState,
                onRequestLeaveClick = { viewModel.setLeaveRequestDialog(true) },
                onGenerateAiSummary = { viewModel.generateAttendanceSummaryWithGemini(guardianStudent) },
                onClearGeminiState = { viewModel.clearGeminiState() }
            )
        } else {
            UnlinkedStudentProfileScreen(
                currentUser = currentUser,
                onNavigateToTab = { viewModel.setTab(it) }
            )
        }
    } else {
        AttendanceScreen(
            currentUser = currentUser,
            students = students,
            attendanceRecords = attendanceRecords,
            permanentAttendanceStatuses = permanentAttendanceStatuses,
            permanentMadinStatuses = permanentMadinStatuses,
            disciplineRecords = disciplineRecords,
            leaveRequests = leaveRequests,
            madinClasses = viewModel.madinClasses,
            madinSessions = madinSessions,
            dailyLessons = dailyLessons,
            madinAttendanceRecords = madinAttendanceRecords,
            schoolAttendanceRecords = schoolAttendanceRecords,
            formalSchoolClasses = viewModel.formalSchoolClasses,
            formalSchoolSubjects = viewModel.formalSchoolSubjects,
            formalSchoolPeriods = viewModel.formalSchoolPeriods,
            showLeaveRequestDialog = false,
            initialSubTab = uiState.attendanceInitialSubTab,
            onConsumeInitialSubTab = { viewModel.clearAttendanceInitialSubTab() },
            onOpenLeaveDialog = { viewModel.setLeaveRequestDialog(it) },
            onSubmitLeaveRequest = { viewModel.submitLeaveRequest(it) },
            onUpdateLeaveStatus = { id, status, notes -> viewModel.updateLeaveStatus(id, status, notes) },
            onMarkLeaveReturned = { id -> viewModel.markLeaveReturned(id) },
            onRecordOverstayToTakziran = { req, overdueMins -> viewModel.recordLeaveOverstayToTakziran(req, overdueMins) },
            onEvaluateLeaveDeadlines = { autoRecord -> viewModel.evaluateActiveLeaveDeadlines(autoRecord) },
            onRecordMadinAttendance = { viewModel.recordMadinAttendance(it) },
            onRecordSchoolAttendance = { viewModel.recordSchoolAttendance(it) },
            onRecordJamaahAttendance = { viewModel.recordJamaahAttendance(it) },
            onSetAttendanceStatusPermanent = { viewModel.setAttendanceStatusPermanent(it) },
            onSetMadinAttendanceStatusPermanent = { viewModel.setMadinAttendanceStatusPermanent(it) },
            onUpdateMadinSession = { id, kit, tea, cat -> viewModel.updateMadinSession(id, kit, tea, cat) },
            onRecordDailyAttendance = { viewModel.recordAttendance(it) },
            onUpdateAttendanceStatus = { id, status, notes -> viewModel.updateAttendanceRecord(id, status, notes) },
            onDeleteAttendanceRecord = { viewModel.deleteAttendanceRecord(it) },
            weeklyAttendanceArchives = weeklyAttendanceArchives,
            onProcessSundayReset = { viewModel.processSundayAttendanceResetAndTakziran() },
            isAutoFillEnabled = isAutoFillAttendanceEnabled,
            autoFillStatuses = autoFillActivityStatuses,
            onToggleAutoFill = { viewModel.toggleAutoFillAttendance(it) },
            onTriggerAutoFillOverdue = { viewModel.triggerAutoFillOverdueAttendance(it) },
            onTriggerAutoFillSingle = { viewModel.triggerAutoFillSingleActivity(it) },
            attendanceWindowSettings = attendanceWindowSettings
        )
    }
}
