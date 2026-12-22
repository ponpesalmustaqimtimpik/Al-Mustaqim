package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.*
import com.example.data.repository.AttendanceDisciplineRepository
import com.example.data.repository.SimpRepository
import com.example.service.LeaveRequestNotificationService
import com.example.service.LiveGpsPoint
import com.example.service.LiveLocationTracker
import com.example.service.NotificationCooldownManager
import com.example.util.AttendanceTimeWindowHelper
import com.example.util.AttendanceWindowSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Domain ViewModel khusus Presensi (Jamaah, Madin, Sekolah, Auto-Fill), Perizinan, Mudik GPS, Disiplin/Takziran, UKS, dan Laundry.
 */
class AttendanceDisciplineViewModel(
    private val repository: SimpRepository = SimpRepository.getInstance(),
    private val sharedUiState: MutableStateFlow<SimpUiState> = MutableStateFlow(SimpUiState()),
    private val externalScope: CoroutineScope? = null,
    startWatchersImmediately: Boolean = true
) : ViewModel() {

    constructor() : this(SimpRepository.getInstance())

    private val attendanceRepo: AttendanceDisciplineRepository get() = repository.attendanceDisciplineRepository
    private val scope: CoroutineScope get() = externalScope ?: viewModelScope

    val attendanceRecords: StateFlow<List<AttendanceRecord>> = attendanceRepo.attendanceRecords
    val permanentAttendanceStatuses: StateFlow<Map<String, AttendanceStatus>> = attendanceRepo.permanentAttendanceStatuses
    val permanentMadinStatuses: StateFlow<Map<String, AttendanceStatus>> = attendanceRepo.permanentMadinStatuses
    val disciplineRecords: StateFlow<List<DisciplineRecord>> = attendanceRepo.disciplineRecords
    val leaveRequests: StateFlow<List<LeaveRequest>> = combine(
        attendanceRepo.leaveRequests,
        repository.currentUser
    ) { list, user ->
        if (user.role.canReceiveLeaveRequests) list else emptyList()
    }
        .catch { t ->
            if (t is CancellationException) throw t
            Log.w("AttendanceDisciplineVM", "leaveRequests flow failed safely", t)
            emit(emptyList())
        }
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    val madinAttendanceRecords: StateFlow<List<MadinAttendanceRecord>> = attendanceRepo.madinAttendanceRecords
    val schoolAttendanceRecords: StateFlow<List<SchoolAttendanceRecord>> = attendanceRepo.schoolAttendanceRecords
    val weeklyAttendanceArchives: StateFlow<List<WeeklyAttendanceArchive>> = attendanceRepo.weeklyAttendanceArchives
    val formalSchoolClasses: List<String> = attendanceRepo.formalSchoolClasses
    val formalSchoolSubjects: List<String> = attendanceRepo.formalSchoolSubjects
    val formalSchoolPeriods: List<String> = attendanceRepo.formalSchoolPeriods

    val healthRecords: StateFlow<List<HealthRecord>> = attendanceRepo.healthRecords
    val disciplineViolations: StateFlow<List<DisciplineViolationItem>> = attendanceRepo.disciplineViolations
    val disciplineAchievements: StateFlow<List<DisciplineAchievementItem>> = attendanceRepo.disciplineAchievements
    val takziranList: StateFlow<List<TakziranItem>> = attendanceRepo.takziranList
    val customScoreModifiers: StateFlow<Map<String, Double>> = attendanceRepo.customScoreModifiers

    /**
     * Rekap agregasi real-time jumlah ketidakhadiran/takziran per kegiatan untuk seluruh santri.
     * Otomatis terbarui setiap kali presensi Alfa dicatat atau takzir ditandai Selesai Pembinaan.
     */
    val studentDisciplineActivityRecaps: StateFlow<Map<String, StudentDisciplineActivityRecap>> = combine(
        repository.students,
        disciplineViolations,
        attendanceRecords,
        madinAttendanceRecords,
        schoolAttendanceRecords
    ) { students, violations, dailyAtt, madinAtt, schoolAtt ->
        val studentMap = students.associateBy { it.id }
        val allIds = buildSet {
            students.forEach { add(it.id) }
            violations.forEach { add(it.studentId) }
            dailyAtt.filter { it.status == AttendanceStatus.ALPA }.forEach { add(it.studentId) }
            madinAtt.filter { it.status == AttendanceStatus.ALPA }.forEach { add(it.studentId) }
            schoolAtt.filter { it.status == AttendanceStatus.ALPA }.forEach { add(it.studentId) }
        }
        buildMap {
            allIds.forEach { stId ->
                val st = studentMap[stId]
                val fallbackName = st?.fullName
                    ?: violations.firstOrNull { it.studentId == stId }?.studentName
                    ?: dailyAtt.firstOrNull { it.studentId == stId }?.studentName
                    ?: madinAtt.firstOrNull { it.studentId == stId }?.studentName
                    ?: schoolAtt.firstOrNull { it.studentId == stId }?.studentName
                    ?: "Santri"
                val recap = DisciplineActivityRecapAggregator.aggregateForStudent(
                    studentId = stId,
                    studentName = fallbackName,
                    className = st?.className.orEmpty(),
                    roomName = st?.roomName.orEmpty(),
                    violations = violations,
                    attendanceRecords = dailyAtt,
                    madinAttendanceRecords = madinAtt,
                    schoolAttendanceRecords = schoolAtt
                )
                if (recap.totalCount > 0) {
                    put(stId, recap)
                }
            }
        }
    }
        .catch { t ->
            if (t is CancellationException) throw t
            Log.w("AttendanceDisciplineVM", "studentDisciplineActivityRecaps flow failed safely", t)
            emit(emptyMap())
        }
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val laundryItems: StateFlow<List<LaundryItem>> = attendanceRepo.laundryItems
    val consulateRegions: StateFlow<List<ConsulateRegion>> = attendanceRepo.consulateRegions
    val mudikFleets: StateFlow<List<MudikFleet>> = attendanceRepo.mudikFleets
    val mudikPassengers: StateFlow<List<MudikPassenger>> = attendanceRepo.mudikPassengers

    val isAutoFillAttendanceEnabled: StateFlow<Boolean> = attendanceRepo.isAutoFillAttendanceEnabled
    val autoFillActivityStatuses: StateFlow<List<ScheduledActivityAutoFillStatus>> = attendanceRepo.autoFillActivityStatuses
    val autoFillWorkManagerStatus: StateFlow<AutoFillWorkManagerStatus> = attendanceRepo.autoFillWorkManagerStatus
    val autoFillSummaryHistory: StateFlow<List<AutoFillAttendanceSummaryEvent>> = attendanceRepo.autoFillSummaryHistory
    val attendanceWindowSettings: StateFlow<AttendanceWindowSettings> = attendanceRepo.attendanceWindowSettings

    private val _activeGpsTrackingFleetId = MutableStateFlow<String?>(null)
    val activeGpsTrackingFleetId: StateFlow<String?> = _activeGpsTrackingFleetId.asStateFlow()

    private val _liveGpsPoint = MutableStateFlow<LiveGpsPoint?>(null)
    val liveGpsPoint: StateFlow<LiveGpsPoint?> = _liveGpsPoint.asStateFlow()

    private var gpsTrackingJob: Job? = null
    private val knownLeaveRequestIds = mutableSetOf<String>()

    private val watcherExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.w("AttendanceDisciplineVM", "Background watcher error caught safely", throwable)
    }

    init {
        knownLeaveRequestIds.addAll(attendanceRepo.leaveRequests.value.map { it.id })
        if (startWatchersImmediately) {
            startBackgroundWatchers()
        }
    }

    internal fun startBackgroundWatchers() {
        // Jalankan otomatis Hadir saat daftar ID santri pertama kali dimuat atau ada santri baru
        scope.launch(Dispatchers.Default + watcherExceptionHandler) {
            repository.students
                .map { list -> list.map { it.id } }
                .distinctUntilChanged()
                .catch { t ->
                    if (t is CancellationException) throw t
                    Log.w("AttendanceDisciplineVM", "students watcher failed safely", t)
                }
                .collect { studentIds ->
                    if (studentIds.isNotEmpty()) {
                        runCatching {
                            attendanceRepo.ensureTodayDefaultHadirAttendance("Sinkronisasi Santri Hari Ini")
                        }.onFailure { e ->
                            if (e is CancellationException) throw e
                            Log.w("AttendanceDisciplineVM", "Student-sync default Hadir skipped: ${e.message}")
                        }
                    }
                }
        }

        scope.launch(Dispatchers.Default + watcherExceptionHandler) {
            delay(5_000L)
            while (true) {
                try {
                    attendanceRepo.checkAndAutoFillOverdueAttendance(
                        forceAllToday = false,
                        triggerSource = "WorkManager Background Service (Interval 2 Jam)"
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Log.w("AttendanceDisciplineVM", "Auto-fill watcher check skipped: ${t.message}")
                }
                delay(5 * 60_000L)
            }
        }

        scope.launch(watcherExceptionHandler) {
            try {
                attendanceRepo.leaveRequests.collect { currentList ->
                    try {
                        val activeRole = repository.currentUser.value.role
                        if (!activeRole.canReceiveLeaveRequests) {
                            sharedUiState.update { state ->
                                if (state.unreadLeaveNotifications.isEmpty()) state
                                else state.copy(unreadLeaveNotifications = emptyList())
                            }
                            return@collect
                        }
                        val newlyAdded = currentList.filter { req ->
                            req.status == LeaveStatus.PENDING && knownLeaveRequestIds.add(req.id)
                        }
                        if (newlyAdded.isNotEmpty()) {
                            val latest = newlyAdded.first()
                            val appCtx = repository.getAppContext()
                            runCatching {
                                LeaveRequestNotificationService.instance.notifyNewLeaveRequest(
                                    context = appCtx,
                                    request = latest,
                                    user = repository.currentUser.value
                                )
                            }
                            val allowAutoSnackbar = appCtx == null || runCatching {
                                NotificationCooldownManager.canNotifyAndMark(appCtx, "leave_snackbar_24h")
                            }.getOrDefault(false)
                            sharedUiState.update { state ->
                                val updatedUnread = (newlyAdded + state.unreadLeaveNotifications)
                                    .distinctBy { it.id }
                                    .filter { it.status == LeaveStatus.PENDING }
                                if (allowAutoSnackbar) {
                                    state.copy(
                                        unreadLeaveNotifications = updatedUnread,
                                        snackbarMessage = "🔔 Izin Santri Baru: ${latest.studentName} mengajukan ${latest.leaveType} (Tujuan: ${latest.destination})",
                                        snackbarActionLabel = "Verifikasi",
                                        snackbarActionType = SnackbarActionType.OPEN_LEAVE_REQUESTS,
                                        isAlertSnackbar = true
                                    )
                                } else {
                                    state.copy(unreadLeaveNotifications = updatedUnread)
                                }
                            }
                        }
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (t: Throwable) {
                        Log.w("AttendanceDisciplineVM", "Leave request notification handling skipped safely", t)
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.w("AttendanceDisciplineVM", "leaveRequests watcher failed safely", t)
            }
        }
    }

    fun getStudentActivityScore(studentId: String): StudentActivityScore =
        attendanceRepo.getStudentActivityScore(studentId)

    fun getAllStudentActivityScores(): List<StudentActivityScore> =
        attendanceRepo.getAllStudentActivityScores()

    fun assignTakziran(studentId: String, punishmentDescription: String, notes: String = "") {
        val item = attendanceRepo.assignTakziran(studentId, punishmentDescription, repository.currentUser.value.name, notes)
        sharedUiState.update {
            it.copy(snackbarMessage = "Takzir ditetapkan: '${item.punishmentDescription}' untuk ${item.studentName}")
        }
    }

    fun updateTakziranStatus(takziranId: String, newStatus: TakziranStatus, notes: String = "") {
        attendanceRepo.updateTakziranStatus(takziranId, newStatus, notes)
        sharedUiState.update {
            it.copy(snackbarMessage = "Status takzir diperbarui ke: ${newStatus.label}")
        }
    }

    fun updateDisciplineSanctionStatus(
        recordId: String,
        newStatus: TakziranSanctionStatus,
        completionNote: String = ""
    ) {
        val currentUser = repository.currentUser.value
        val updated = attendanceRepo.updateDisciplineSanctionStatus(
            recordId = recordId,
            newStatus = newStatus,
            verifierName = currentUser.name,
            verifierRole = currentUser.role.title,
            completionNote = completionNote
        )
        sharedUiState.update {
            it.copy(
                snackbarMessage = if (updated != null) {
                    "✅ Pembinaan takzir ${updated.studentName} (${updated.effectiveActivityName}) diperbarui: ${newStatus.label}"
                } else {
                    "Catatan takzir tidak ditemukan."
                }
            )
        }
    }

    fun markDisciplineSanctionCompleted(
        recordId: String,
        completionNote: String = ""
    ) {
        val currentUser = repository.currentUser.value
        val updated = attendanceRepo.markDisciplineSanctionCompleted(
            recordId = recordId,
            verifierName = currentUser.name,
            verifierRole = currentUser.role.title,
            completionNote = completionNote
        )
        sharedUiState.update {
            it.copy(
                snackbarMessage = if (updated != null) {
                    "✅ Takzir selesai diverifikasi untuk ${updated.studentName} (${updated.effectiveActivityName}) oleh ${currentUser.name}."
                } else {
                    "Catatan takzir tidak ditemukan."
                }
            )
        }
    }

    fun getStudentDisciplineActivityRecap(studentId: String): StudentDisciplineActivityRecap {
        val st = repository.students.value.find { it.id == studentId }
        return DisciplineActivityRecapAggregator.aggregateForStudent(
            studentId = studentId,
            studentName = st?.fullName
                ?: disciplineViolations.value.firstOrNull { it.studentId == studentId }?.studentName
                ?: "Santri",
            className = st?.className.orEmpty(),
            roomName = st?.roomName.orEmpty(),
            violations = disciplineViolations.value,
            attendanceRecords = attendanceRecords.value,
            madinAttendanceRecords = madinAttendanceRecords.value,
            schoolAttendanceRecords = schoolAttendanceRecords.value
        )
    }

    fun markActivityGroupSanctionsCompleted(
        studentId: String,
        activityLabel: String,
        completionNote: String = ""
    ) {
        val currentUser = repository.currentUser.value
        val recap = getStudentDisciplineActivityRecap(studentId)
        val targetItem = recap.items.firstOrNull { it.activityLabel == activityLabel }
        val pendingIds = targetItem?.pendingViolationIds.orEmpty()
        if (pendingIds.isEmpty()) {
            sharedUiState.update {
                it.copy(snackbarMessage = "Tidak ada tanggungan takzir aktif pada kegiatan $activityLabel.")
            }
            return
        }
        var updatedCount = 0
        pendingIds.forEach { recordId ->
            val updated = attendanceRepo.markDisciplineSanctionCompleted(
                recordId = recordId,
                verifierName = currentUser.name,
                verifierRole = currentUser.role.title,
                completionNote = completionNote.ifBlank { "Selesai pembinaan rekap $activityLabel" }
            )
            if (updated != null) updatedCount += 1
        }
        sharedUiState.update {
            it.copy(
                snackbarMessage = "✅ $updatedCount tanggungan $activityLabel (${recap.studentName}) ditandai Selesai Pembinaan."
            )
        }
    }

    fun markAllStudentSanctionsCompleted(
        studentId: String,
        completionNote: String = ""
    ) {
        val currentUser = repository.currentUser.value
        val recap = getStudentDisciplineActivityRecap(studentId)
        val pendingIds = recap.pendingViolationIds
        if (pendingIds.isEmpty()) {
            sharedUiState.update {
                it.copy(snackbarMessage = "Seluruh tanggungan takzir ${recap.studentName} sudah selesai.")
            }
            return
        }
        var updatedCount = 0
        pendingIds.forEach { recordId ->
            val updated = attendanceRepo.markDisciplineSanctionCompleted(
                recordId = recordId,
                verifierName = currentUser.name,
                verifierRole = currentUser.role.title,
                completionNote = completionNote.ifBlank { "Seluruh tanggungan pembinaan selesai diverifikasi" }
            )
            if (updated != null) updatedCount += 1
        }
        sharedUiState.update {
            it.copy(
                snackbarMessage = "✅ $updatedCount tanggungan takzir ${recap.studentName} ditandai Selesai Pembinaan oleh ${currentUser.name}."
            )
        }
    }

    fun reportPiketViolation(
        assignment: DormPiketAssignment,
        absentStudentNames: List<String> = assignment.assignedStudents,
        notes: String = ""
    ) {
        val created = attendanceRepo.reportPiketViolation(assignment, absentStudentNames, notes)
        sharedUiState.update {
            it.copy(
                snackbarMessage = if (created.isNotEmpty()) {
                    "📋 ${created.size} santri dicatat ke Buku Takziran dari Piket ${assignment.roomName} (${assignment.dayName})."
                } else {
                    "Pilih minimal 1 santri petugas piket yang berhalangan / alpa."
                }
            )
        }
    }

    fun updateCustomScoreModifier(studentId: String, modifier: Double) {
        attendanceRepo.updateCustomScoreModifier(studentId, modifier)
        checkAndAlertSuperAdminForTakziran(studentId)
    }

    fun checkAndAlertSuperAdminForTakziran(studentId: String) {
        val score = attendanceRepo.getStudentActivityScore(studentId)
        if (score.isTakziranRequired) {
            val studentName = score.studentName
            sharedUiState.update {
                it.copy(
                    snackbarMessage = "🚨 PERHATIAN SUPER ADMIN: Skor Kegiatan $studentName Turun ke ${score.totalScore} (< 75 Poin)! Santri Berhak Mendapatkan Takziran.",
                    snackbarActionLabel = "Tetapkan Takzir",
                    snackbarActionType = SnackbarActionType.NAVIGATE_TO_TAB,
                    snackbarTargetTab = MainNavigationTab.DISCIPLINE,
                    isAlertSnackbar = true
                )
            }
        } else {
            sharedUiState.update {
                it.copy(snackbarMessage = "Nilai evaluasi kegiatan santri diperbarui. Skor saat ini: ${score.totalScore} Poin.")
            }
        }
    }

    fun toggleAutoFillAttendance(enabled: Boolean) {
        attendanceRepo.setAutoFillAttendanceEnabled(enabled)
    }

    fun updateAttendanceWindowSettings(
        isEnabled: Boolean,
        durationMinutes: Int,
        allowAdminOverride: Boolean = attendanceWindowSettings.value.allowAdminOverride
    ) {
        val clamped = AttendanceTimeWindowHelper.clampDurationMinutes(durationMinutes)
        attendanceRepo.updateAttendanceWindowSettings(isEnabled, clamped, allowAdminOverride)
        val durationLabel = AttendanceTimeWindowHelper.formatDurationLabel(clamped)
        sharedUiState.update {
            it.copy(
                snackbarMessage = if (isEnabled) {
                    "⏱️ Durasi waktu absen kegiatan diatur: maksimal $durationLabel setelah kegiatan selesai."
                } else {
                    "⏱️ Pembatasan durasi waktu absen kegiatan dinonaktifkan."
                }
            )
        }
    }

    fun triggerAutoFillOverdueAttendance(forceAllToday: Boolean = false) {
        val currentStudentsCount = repository.students.value.size
        if (currentStudentsCount == 0) {
            sharedUiState.update {
                it.copy(snackbarMessage = "Belum ada data santri terdaftar untuk diisi presensi otomatis.")
            }
            return
        }
        val triggerLabel = if (forceAllToday) {
            "WorkManager Eksekusi Penuh (Semua Sesi Hari Ini)"
        } else {
            "WorkManager Pemeriksaan Batas 2 Jam"
        }
        val filledCount = attendanceRepo.checkAndAutoFillOverdueAttendance(
            forceAllToday = forceAllToday,
            triggerSource = triggerLabel
        )
        val latestSummary = attendanceRepo.autoFillSummaryHistory.value.firstOrNull()
        sharedUiState.update {
            it.copy(
                snackbarMessage = if (filledCount > 0 && latestSummary != null) {
                    "⚡ WorkManager: $filledCount kegiatan diisi otomatis (${latestSummary.hadirCountPerSession} Hadir) & notifikasi ringkasan dikirim ke ${latestSummary.targetOfficers.joinToString()}!"
                } else {
                    "✅ WorkManager: Seluruh kegiatan yang melewati batas waktu 2 jam hari ini sudah terabsen lengkap."
                }
            )
        }
    }

    fun triggerAutoFillSingleActivity(activityId: String) {
        val currentStudentsCount = repository.students.value.size
        if (currentStudentsCount == 0) {
            sharedUiState.update {
                it.copy(snackbarMessage = "Belum ada data santri terdaftar untuk diisi presensi otomatis.")
            }
            return
        }
        val success = attendanceRepo.autoFillSingleActivity(activityId)
        val latestSummary = attendanceRepo.autoFillSummaryHistory.value.firstOrNull()
        sharedUiState.update {
            it.copy(
                snackbarMessage = if (success && latestSummary != null) {
                    "⚡ Presensi diisi otomatis (${latestSummary.hadirCountPerSession} Hadir) & notifikasi ringkasan dikirim ke ${latestSummary.targetOfficers.joinToString()}!"
                } else {
                    "Kegiatan ini sudah memiliki rekaman presensi hari ini."
                }
            )
        }
    }

    fun setLeaveRequestDialog(show: Boolean) {
        if (show && !repository.currentUser.value.role.canSubmitLeaveRequests) {
            sharedUiState.update {
                it.copy(
                    showLeaveRequestDialog = false,
                    snackbarMessage = "Akses dibatasi: Pengajuan surat izin khusus untuk Wali Santri, Santri, dan Pengurus."
                )
            }
            return
        }
        sharedUiState.update { it.copy(showLeaveRequestDialog = show) }
    }

    fun openLeaveRequestsSection() {
        sharedUiState.update {
            it.copy(
                currentTab = MainNavigationTab.ATTENDANCE,
                attendanceInitialSubTab = 4,
                unreadLeaveNotifications = emptyList()
            )
        }
    }

    fun clearAttendanceInitialSubTab() {
        sharedUiState.update { it.copy(attendanceInitialSubTab = null) }
    }

    fun submitLeaveRequest(request: LeaveRequest) {
        val role = repository.currentUser.value.role
        if (!role.canSubmitLeaveRequests) {
            sharedUiState.update {
                it.copy(
                    showLeaveRequestDialog = false,
                    snackbarMessage = "Akses ditolak: Pengajuan surat izin khusus untuk Wali Santri, Santri, dan Pengurus."
                )
            }
            return
        }
        knownLeaveRequestIds.add(request.id)
        attendanceRepo.submitLeaveRequest(request)
        if (role.canReceiveLeaveRequests) {
            runCatching {
                LeaveRequestNotificationService.instance.notifyNewLeaveRequest(
                    context = repository.getAppContext(),
                    request = request,
                    user = repository.currentUser.value
                )
            }
        }
        sharedUiState.update { state ->
            if (role.canReceiveLeaveRequests) {
                val updatedUnread = (listOf(request) + state.unreadLeaveNotifications)
                    .distinctBy { it.id }
                    .filter { it.status == LeaveStatus.PENDING }
                state.copy(
                    showLeaveRequestDialog = false,
                    unreadLeaveNotifications = updatedUnread,
                    snackbarMessage = "🔔 [${role.title}] Izin Baru: ${request.studentName} mengajukan ${request.leaveType} (${request.startDate} s.d ${request.endDate})",
                    snackbarActionLabel = "Verifikasi",
                    snackbarActionType = SnackbarActionType.OPEN_LEAVE_REQUESTS,
                    snackbarTargetTab = MainNavigationTab.ATTENDANCE,
                    isAlertSnackbar = true
                )
            } else {
                state.copy(
                    showLeaveRequestDialog = false,
                    unreadLeaveNotifications = emptyList(),
                    snackbarMessage = "✅ [${role.title}] Surat izin ${request.studentName} (${request.leaveType}) terkirim ke Pengurus & Admin.",
                    snackbarActionLabel = null,
                    snackbarActionType = null,
                    snackbarTargetTab = null,
                    isAlertSnackbar = false
                )
            }
        }
    }

    fun triggerLeaveNotificationCheck() {
        sharedUiState.update { it.copy(showRoleNotificationDialog = true) }
    }

    fun updateLeaveStatus(requestId: String, newStatus: LeaveStatus, notes: String?) {
        val role = repository.currentUser.value.role
        if (!role.canApproveLeaves) {
            sharedUiState.update {
                it.copy(snackbarMessage = "Akses ditolak: Penerima dan verifikator surat izin khusus Pengurus & Admin.")
            }
            return
        }
        val target = attendanceRepo.leaveRequests.value.find { it.id == requestId }
        val updated = attendanceRepo.updateLeaveStatus(requestId, newStatus, notes)
        sharedUiState.update { state ->
            if (updated) {
                state.copy(
                    unreadLeaveNotifications = state.unreadLeaveNotifications.filterNot { it.id == requestId },
                    snackbarMessage = "✅ [${role.title}] Status izin ${target?.studentName ?: "santri"} diperbarui ke ${newStatus.label}.",
                    snackbarActionLabel = "Perizinan",
                    snackbarActionType = SnackbarActionType.OPEN_LEAVE_REQUESTS,
                    snackbarTargetTab = MainNavigationTab.ATTENDANCE,
                    isAlertSnackbar = false
                )
            } else {
                state.copy(
                    snackbarMessage = "Perubahan status ditolak: izin tidak ditemukan, sudah diproses, atau role tidak berwenang pada tahap ini.",
                    isAlertSnackbar = true
                )
            }
        }
    }

    fun markLeaveReturned(requestId: String) {
        val role = repository.currentUser.value.role
        if (!role.canApproveLeaves) {
            sharedUiState.update {
                it.copy(snackbarMessage = "Akses ditolak: Konfirmasi kepulangan izin khusus Pengurus & Admin.")
            }
            return
        }
        val existing = attendanceRepo.leaveRequests.value.find { it.id == requestId }
        val updated = attendanceRepo.markLeaveReturned(requestId)
        sharedUiState.update {
            it.copy(
                snackbarMessage = when {
                    updated != null -> "✅ Kepulangan ${updated.studentName} telah dikonfirmasi (lokal)."
                    existing == null -> "Data perizinan tidak ditemukan."
                    existing.status != LeaveStatus.APPROVED -> "Hanya izin yang sudah disetujui yang dapat dicatat kembali."
                    existing.returnedAtMillis != null -> "Kepulangan santri sudah pernah dikonfirmasi sebelumnya."
                    else -> "Gagal mengonfirmasi kepulangan santri."
                }
            )
        }
    }

    fun recordLeaveOverstayToTakziran(request: LeaveRequest, overdueMinutes: Long) {
        val role = repository.currentUser.value.role
        if (!role.canApproveLeaves) {
            sharedUiState.update {
                it.copy(snackbarMessage = "Akses ditolak: Pencatatan takziran overstay khusus Pengurus & Admin.")
            }
            return
        }
        val violation = attendanceRepo.recordLeaveOverstayViolation(request, overdueMinutes)
        sharedUiState.update {
            it.copy(
                snackbarMessage = "⚠️ Overstay ${violation.studentName} berhasil dicatat ke Buku Takziran (${violation.activityCategory}).",
                isAlertSnackbar = true
            )
        }
    }

    fun evaluateActiveLeaveDeadlines(autoRecordOverstayToTakziran: Boolean = false) {
        val evaluations = attendanceRepo.evaluateActiveLeaveDeadlines(
            autoRecordOverstayToTakziran = autoRecordOverstayToTakziran
        )
        val overstayCount = evaluations.count { it.returnStatus == LeaveReturnStatus.OVERSTAY }
        val reminderCount = evaluations.count { it.returnStatus == LeaveReturnStatus.REMINDER_2_HOURS }
        if (overstayCount > 0 || reminderCount > 0) {
            val summary = buildString {
                if (overstayCount > 0) append("$overstayCount santri Overstay")
                if (overstayCount > 0 && reminderCount > 0) append(" • ")
                if (reminderCount > 0) append("$reminderCount izin berakhir < 2 jam")
            }
            sharedUiState.update {
                it.copy(
                    snackbarMessage = "🔔 Pantauan Batas Izin: $summary",
                    isAlertSnackbar = overstayCount > 0
                )
            }
        }
    }

    fun recordMadinAttendance(records: List<MadinAttendanceRecord>) {
        attendanceRepo.recordMadinAttendance(records)
        sharedUiState.update {
            it.copy(snackbarMessage = "Presensi Madin (${records.firstOrNull()?.className ?: ""}) berhasil disimpan (${records.size} santri)!")
        }
    }

    fun recordAttendance(records: List<AttendanceRecord>) {
        attendanceRepo.recordAttendance(records)
        sharedUiState.update {
            it.copy(snackbarMessage = "Presensi Harian (${records.firstOrNull()?.sessionName ?: ""}) berhasil disimpan & disinkronkan ke Firestore (${records.size} santri)!")
        }
    }

    fun updateAttendanceRecord(recordId: String, newStatus: AttendanceStatus, notes: String? = null) {
        attendanceRepo.updateAttendanceStatus(recordId, newStatus, notes)
        sharedUiState.update {
            it.copy(snackbarMessage = "Status presensi berhasil diubah ke ${newStatus.label} & disinkronkan ke Firestore!")
        }
    }

    fun deleteAttendanceRecord(recordId: String) {
        attendanceRepo.deleteAttendanceRecord(recordId)
        sharedUiState.update { it.copy(snackbarMessage = "Catatan presensi berhasil dihapus!") }
    }

    fun setAttendanceStatusPermanent(record: AttendanceRecord) {
        attendanceRepo.upsertPermanentAttendanceStatus(record, recordAuditLog = false)
    }

    fun setMadinAttendanceStatusPermanent(record: MadinAttendanceRecord) {
        attendanceRepo.upsertPermanentMadinAttendanceStatus(record, recordAuditLog = false)
    }

    fun recordJamaahAttendance(records: List<AttendanceRecord>) {
        attendanceRepo.recordJamaahAttendance(records)
        sharedUiState.update {
            it.copy(snackbarMessage = "Presensi Shalat Jamaah (${records.firstOrNull()?.sessionName ?: ""}) tersimpan permanen & disinkronkan (${records.size} santri)!")
        }
    }

    fun processSundayAttendanceResetAndTakziran() {
        val archive = attendanceRepo.processSundayAttendanceResetAndTakziran()
        sharedUiState.update {
            it.copy(
                snackbarMessage = "Evaluasi Mingguan selesai! ${archive.totalRecordsArchived} data diarsipkan, ${archive.totalTakziranIssued} poin takziran diterbitkan. Data presensi permanen tetap tersimpan."
            )
        }
    }

    fun refreshDisciplineFromFirestore() {
        attendanceRepo.fetchDisciplineRecordsFromFirestore { success ->
            sharedUiState.update {
                it.copy(snackbarMessage = if (success) "Poin kedisiplinan santri berhasil disinkronkan real-time dari Firestore!" else "Gagal menyinkronkan poin kedisiplinan dari Cloud.")
            }
        }
    }

    fun setAddHealthDialog(show: Boolean) {
        sharedUiState.update { it.copy(showAddHealthDialog = show) }
    }

    fun addHealthRecord(record: HealthRecord) {
        attendanceRepo.addHealthRecord(record)
        sharedUiState.update {
            it.copy(
                showAddHealthDialog = false,
                snackbarMessage = "🔔 [UKS Pesantren] Rekam medis ${record.studentName} (${record.status.label}) dicatat! Notifikasi dikirim ke Wali, Guru & Pengurus.",
                snackbarActionLabel = "Lihat UKS",
                snackbarActionType = SnackbarActionType.NAVIGATE_TO_TAB,
                snackbarTargetTab = MainNavigationTab.HEALTH_DESK,
                isAlertSnackbar = true
            )
        }
    }

    fun updateHealthStatus(recordId: String, newStatus: HealthStatus, nurseNotes: String = "") {
        attendanceRepo.updateHealthRecordStatus(recordId, newStatus, nurseNotes)
        sharedUiState.update {
            it.copy(
                snackbarMessage = "🔔 Status rawat UKS diperbarui ke '${newStatus.label}' (Notifikasi diteruskan ke Wali & Pengurus Kamar).",
                snackbarActionLabel = "Cek UKS",
                snackbarActionType = SnackbarActionType.NAVIGATE_TO_TAB,
                snackbarTargetTab = MainNavigationTab.HEALTH_DESK,
                isAlertSnackbar = true
            )
        }
    }

    fun setSelectedStudentForDiscipline(student: Student?) {
        sharedUiState.update { it.copy(selectedStudentForDiscipline = student) }
    }

    fun getStudentDisciplineSummary(studentId: String): StudentDisciplineSummary =
        attendanceRepo.getStudentDisciplineSummary(studentId)

    fun addDisciplineViolation(violation: DisciplineViolationItem) {
        attendanceRepo.addDisciplineViolation(violation)
        val score = attendanceRepo.getStudentActivityScore(violation.studentId)
        if (score.isTakziranRequired) {
            sharedUiState.update {
                it.copy(
                    snackbarMessage = "🚨 PERHATIAN SUPER ADMIN & PENGURUS: Catatan pelanggaran ditambahkan. Skor Kegiatan ${score.studentName} Turun ke ${score.totalScore} (< 75 Poin)! Berhak Mendapatkan Takziran.",
                    snackbarActionLabel = "Tetapkan Takzir",
                    snackbarActionType = SnackbarActionType.NAVIGATE_TO_TAB,
                    snackbarTargetTab = MainNavigationTab.DISCIPLINE,
                    isAlertSnackbar = true
                )
            }
        } else {
            sharedUiState.update {
                it.copy(
                    snackbarMessage = "🔔 [Kedisiplinan] Catatan pelanggaran (+${violation.points} poin) ditambahkan. Notifikasi dikirim ke Pengurus, Pengasuh & Wali.",
                    snackbarActionLabel = "Buka Disiplin",
                    snackbarActionType = SnackbarActionType.NAVIGATE_TO_TAB,
                    snackbarTargetTab = MainNavigationTab.DISCIPLINE,
                    isAlertSnackbar = true
                )
            }
        }
    }

    fun addDisciplineAchievement(achievement: DisciplineAchievementItem) {
        attendanceRepo.addDisciplineAchievement(achievement)
        sharedUiState.update {
            it.copy(
                snackbarMessage = "🔔 Penghargaan prestasi '${achievement.achievementTitle}' dicatat! Notifikasi apresiasi dikirim ke Santri & Wali.",
                snackbarActionLabel = "Lihat Prestasi",
                snackbarActionType = SnackbarActionType.NAVIGATE_TO_TAB,
                snackbarTargetTab = MainNavigationTab.DISCIPLINE,
                isAlertSnackbar = true
            )
        }
    }

    fun setAddLaundryDialog(show: Boolean) {
        sharedUiState.update { it.copy(showAddLaundryDialog = show) }
    }

    fun addLaundryItem(item: LaundryItem) {
        attendanceRepo.addLaundryItem(item)
        sharedUiState.update {
            it.copy(
                showAddLaundryDialog = false,
                snackbarMessage = "🔔 [Laundry Asrama] Cucian kantong ${item.bagCode} (${item.studentName}) tercatat masuk antrian.",
                snackbarActionLabel = "Cek Laundry",
                snackbarActionType = SnackbarActionType.NAVIGATE_TO_TAB,
                snackbarTargetTab = MainNavigationTab.LAUNDRY,
                isAlertSnackbar = true
            )
        }
    }

    fun updateLaundryStatus(itemId: String, newStatus: LaundryStatus) {
        attendanceRepo.updateLaundryStatus(itemId, newStatus)
        sharedUiState.update {
            it.copy(
                snackbarMessage = "🔔 Status cucian diperbarui ke '${newStatus.title}' (Notifikasi diteruskan ke Santri & Pengurus Kamar).",
                snackbarActionLabel = "Lihat Laundry",
                snackbarActionType = SnackbarActionType.NAVIGATE_TO_TAB,
                snackbarTargetTab = MainNavigationTab.LAUNDRY,
                isAlertSnackbar = true
            )
        }
    }

    fun getGuardianAttendanceSummary(studentId: String): GuardianStudentAttendanceSummary =
        attendanceRepo.getGuardianAttendanceSummary(studentId)

    fun recordSchoolAttendance(records: List<SchoolAttendanceRecord>) {
        attendanceRepo.recordSchoolAttendance(records)
        sharedUiState.update {
            it.copy(snackbarMessage = "Absensi sekolah formal (${records.size} santri) berhasil disimpan!")
        }
    }

    fun addConsulateRegion(region: ConsulateRegion) {
        attendanceRepo.addConsulateRegion(region)
        sharedUiState.update { it.copy(snackbarMessage = "Konsulat ${region.namaKonsulat} berhasil ditambahkan!") }
    }

    fun addMudikFleet(fleet: MudikFleet) {
        attendanceRepo.addMudikFleet(fleet)
        sharedUiState.update { it.copy(snackbarMessage = "Armada ${fleet.namaArmada} berhasil didaftarkan!") }
    }

    fun updateMudikFleetStatus(fleetId: String, status: MudikFleetStatus) {
        attendanceRepo.updateMudikFleetStatus(fleetId, status)
    }

    fun addMudikPassenger(passenger: MudikPassenger): Boolean {
        val success = attendanceRepo.addMudikPassenger(passenger)
        if (success) {
            sharedUiState.update { it.copy(snackbarMessage = "Santri ${passenger.studentName} berhasil didaftarkan ke bus!") }
        } else {
            sharedUiState.update { it.copy(snackbarMessage = "Kapasitas bus sudah penuh! Pilih armada lain.", isAlertSnackbar = true) }
        }
        return success
    }

    fun deleteMudikPassenger(passengerId: String) {
        attendanceRepo.deleteMudikPassenger(passengerId)
        sharedUiState.update { it.copy(snackbarMessage = "Pendaftaran mudik berhasil dibatalkan.") }
    }

    fun togglePassengerBoarding(passengerId: String) {
        attendanceRepo.togglePassengerBoarding(passengerId)
    }

    fun togglePassengerPayment(passengerId: String) {
        attendanceRepo.togglePassengerPayment(passengerId)
    }

    fun startFleetGpsBroadcast(
        context: Context,
        fleetId: String,
        checkpoint: String = ""
    ) {
        gpsTrackingJob?.cancel()
        if (!LiveLocationTracker.hasLocationPermission(context)) {
            sharedUiState.update {
                it.copy(
                    snackbarMessage = "Izin lokasi GPS diperlukan untuk menyiarkan posisi armada bus secara real-time.",
                    isAlertSnackbar = true
                )
            }
            return
        }
        _activeGpsTrackingFleetId.value = fleetId
        val actorName = repository.currentUser.value.name.ifBlank { "Koordinator Armada" }
        attendanceRepo.updateMudikFleetLocation(
            fleetId = fleetId,
            latitude = null,
            longitude = null,
            checkpoint = checkpoint.ifBlank { null },
            isGpsLive = true,
            trackedByUser = actorName
        )

        gpsTrackingJob = scope.launch {
            try {
                LiveLocationTracker.observeDeviceLocation(context, intervalMillis = 5_000L).collect { point ->
                    _liveGpsPoint.value = point
                    attendanceRepo.updateMudikFleetLocation(
                        fleetId = fleetId,
                        latitude = point.latitude,
                        longitude = point.longitude,
                        speedKmh = point.speedKmh,
                        headingDeg = point.bearingDeg,
                        accuracyMeters = point.accuracyMeters,
                        checkpoint = checkpoint.ifBlank { null },
                        isGpsLive = true,
                        trackedByUser = actorName
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _activeGpsTrackingFleetId.value = null
                attendanceRepo.updateMudikFleetLocation(
                    fleetId = fleetId,
                    latitude = null,
                    longitude = null,
                    isGpsLive = false,
                    trackedByUser = actorName
                )
                sharedUiState.update {
                    it.copy(
                        snackbarMessage = "Siaran GPS berhenti: ${e.localizedMessage ?: "Sensor lokasi tidak tersedia"}",
                        isAlertSnackbar = true
                    )
                }
            }
        }
    }

    fun stopFleetGpsBroadcast(fleetId: String? = _activeGpsTrackingFleetId.value) {
        gpsTrackingJob?.cancel()
        gpsTrackingJob = null
        _activeGpsTrackingFleetId.value = null
        if (!fleetId.isNullOrBlank()) {
            attendanceRepo.updateMudikFleetLocation(
                fleetId = fleetId,
                latitude = null,
                longitude = null,
                isGpsLive = false,
                trackedByUser = repository.currentUser.value.name
            )
        }
        sharedUiState.update {
            it.copy(snackbarMessage = "Siaran GPS real-time armada dihentikan.")
        }
    }

    fun updateMudikFleetCheckpoint(fleetId: String, checkpoint: String) {
        attendanceRepo.updateMudikFleetLocation(
            fleetId = fleetId,
            latitude = null,
            longitude = null,
            checkpoint = checkpoint.trim(),
            isGpsLive = _activeGpsTrackingFleetId.value == fleetId,
            trackedByUser = repository.currentUser.value.name
        )
        sharedUiState.update {
            it.copy(snackbarMessage = "Pos pantau armada diperbarui: ${checkpoint.trim()}")
        }
    }

    internal fun cancelJobs() {
        gpsTrackingJob?.cancel()
    }

    override fun onCleared() {
        super.onCleared()
        cancelJobs()
    }
}
