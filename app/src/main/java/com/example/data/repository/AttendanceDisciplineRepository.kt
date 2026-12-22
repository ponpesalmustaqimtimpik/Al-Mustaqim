package com.example.data.repository

import android.content.Context
import com.example.data.model.*
import com.example.util.AttendanceWindowSettings
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Facade & coordinator yang menyatukan [AttendanceRepository] dan [DisciplineLeaveRepository]
 * agar seluruh pemanggil lama (SimpRepository, AttendanceDisciplineViewModel, dan unit test)
 * tetap kompatibel 100%, sekaligus menyediakan skor evaluasi lintas-domain & reset mingguan.
 */
class AttendanceDisciplineRepository(
    private val core: SimpRepository,
    private val academicDormRepo: AcademicDormRepository
) {
    val disciplineLeaveRepository: DisciplineLeaveRepository = DisciplineLeaveRepository(core)
    val attendanceRepository: AttendanceRepository = AttendanceRepository(
        core = core,
        academicDormRepo = academicDormRepo,
        disciplineLeaveRepo = disciplineLeaveRepository
    )

    // === Attendance State & Constants (Delegated to AttendanceRepository) ===
    val formalSchoolClasses: List<String> get() = attendanceRepository.formalSchoolClasses
    val formalSchoolSubjects: List<String> get() = attendanceRepository.formalSchoolSubjects
    val formalSchoolPeriods: List<String> get() = attendanceRepository.formalSchoolPeriods

    internal val _attendanceRecords: MutableStateFlow<List<AttendanceRecord>> get() = attendanceRepository._attendanceRecords
    val attendanceRecords: StateFlow<List<AttendanceRecord>> get() = attendanceRepository.attendanceRecords

    internal val _permanentAttendanceStatuses: MutableStateFlow<Map<String, AttendanceStatus>> get() = attendanceRepository._permanentAttendanceStatuses
    val permanentAttendanceStatuses: StateFlow<Map<String, AttendanceStatus>> get() = attendanceRepository.permanentAttendanceStatuses

    internal val _permanentMadinStatuses: MutableStateFlow<Map<String, AttendanceStatus>> get() = attendanceRepository._permanentMadinStatuses
    val permanentMadinStatuses: StateFlow<Map<String, AttendanceStatus>> get() = attendanceRepository.permanentMadinStatuses

    internal val _madinAttendanceRecords: MutableStateFlow<List<MadinAttendanceRecord>> get() = attendanceRepository._madinAttendanceRecords
    val madinAttendanceRecords: StateFlow<List<MadinAttendanceRecord>> get() = attendanceRepository.madinAttendanceRecords

    internal val _schoolAttendanceRecords: MutableStateFlow<List<SchoolAttendanceRecord>> get() = attendanceRepository._schoolAttendanceRecords
    val schoolAttendanceRecords: StateFlow<List<SchoolAttendanceRecord>> get() = attendanceRepository.schoolAttendanceRecords

    internal val _weeklyAttendanceArchives: MutableStateFlow<List<WeeklyAttendanceArchive>> get() = attendanceRepository._weeklyAttendanceArchives
    val weeklyAttendanceArchives: StateFlow<List<WeeklyAttendanceArchive>> get() = attendanceRepository.weeklyAttendanceArchives

    internal val _isAutoFillAttendanceEnabled: MutableStateFlow<Boolean> get() = attendanceRepository._isAutoFillAttendanceEnabled
    val isAutoFillAttendanceEnabled: StateFlow<Boolean> get() = attendanceRepository.isAutoFillAttendanceEnabled

    internal val _autoFillActivityStatuses: MutableStateFlow<List<ScheduledActivityAutoFillStatus>> get() = attendanceRepository._autoFillActivityStatuses
    val autoFillActivityStatuses: StateFlow<List<ScheduledActivityAutoFillStatus>> get() = attendanceRepository.autoFillActivityStatuses

    internal val _autoFillWorkManagerStatus: MutableStateFlow<AutoFillWorkManagerStatus> get() = attendanceRepository._autoFillWorkManagerStatus
    val autoFillWorkManagerStatus: StateFlow<AutoFillWorkManagerStatus> get() = attendanceRepository.autoFillWorkManagerStatus

    internal val _autoFillSummaryHistory: MutableStateFlow<List<AutoFillAttendanceSummaryEvent>> get() = attendanceRepository._autoFillSummaryHistory
    val autoFillSummaryHistory: StateFlow<List<AutoFillAttendanceSummaryEvent>> get() = attendanceRepository.autoFillSummaryHistory

    val attendanceWindowSettings: StateFlow<AttendanceWindowSettings> get() = attendanceRepository.attendanceWindowSettings

    internal val dirtyAttendanceRoom: AtomicBoolean get() = attendanceRepository.dirtyAttendanceRoom

    // === Discipline, Leave, UKS, Laundry & Mudik State (Delegated to DisciplineLeaveRepository) ===
    internal val _disciplineRecords: MutableStateFlow<List<DisciplineRecord>> get() = disciplineLeaveRepository._disciplineRecords
    val disciplineRecords: StateFlow<List<DisciplineRecord>> get() = disciplineLeaveRepository.disciplineRecords

    internal val _leaveRequests: MutableStateFlow<List<LeaveRequest>> get() = disciplineLeaveRepository._leaveRequests
    val leaveRequests: StateFlow<List<LeaveRequest>> get() = disciplineLeaveRepository.leaveRequests

    internal val _healthRecords: MutableStateFlow<List<HealthRecord>> get() = disciplineLeaveRepository._healthRecords
    val healthRecords: StateFlow<List<HealthRecord>> get() = disciplineLeaveRepository.healthRecords

    internal val _disciplineViolations: MutableStateFlow<List<DisciplineViolationItem>> get() = disciplineLeaveRepository._disciplineViolations
    val disciplineViolations: StateFlow<List<DisciplineViolationItem>> get() = disciplineLeaveRepository.disciplineViolations

    internal val _disciplineAchievements: MutableStateFlow<List<DisciplineAchievementItem>> get() = disciplineLeaveRepository._disciplineAchievements
    val disciplineAchievements: StateFlow<List<DisciplineAchievementItem>> get() = disciplineLeaveRepository.disciplineAchievements

    internal val _takziranList: MutableStateFlow<List<TakziranItem>> get() = disciplineLeaveRepository._takziranList
    val takziranList: StateFlow<List<TakziranItem>> get() = disciplineLeaveRepository.takziranList

    internal val _customScoreModifiers: MutableStateFlow<Map<String, Double>> get() = disciplineLeaveRepository._customScoreModifiers
    val customScoreModifiers: StateFlow<Map<String, Double>> get() = disciplineLeaveRepository.customScoreModifiers

    internal val _laundryItems: MutableStateFlow<List<LaundryItem>> get() = disciplineLeaveRepository._laundryItems
    val laundryItems: StateFlow<List<LaundryItem>> get() = disciplineLeaveRepository.laundryItems

    internal val _consulateRegions: MutableStateFlow<List<ConsulateRegion>> get() = disciplineLeaveRepository._consulateRegions
    val consulateRegions: StateFlow<List<ConsulateRegion>> get() = disciplineLeaveRepository.consulateRegions

    internal val _mudikFleets: MutableStateFlow<List<MudikFleet>> get() = disciplineLeaveRepository._mudikFleets
    val mudikFleets: StateFlow<List<MudikFleet>> get() = disciplineLeaveRepository.mudikFleets

    internal val _mudikPassengers: MutableStateFlow<List<MudikPassenger>> get() = disciplineLeaveRepository._mudikPassengers
    val mudikPassengers: StateFlow<List<MudikPassenger>> get() = disciplineLeaveRepository.mudikPassengers

    internal fun seedInitialData() {
        attendanceRepository.seedInitialData()
        disciplineLeaveRepository.seedInitialData()
    }

    // === Attendance Operations Delegation ===
    fun canonicalAttendanceSessionKey(sessionName: String): String =
        attendanceRepository.canonicalAttendanceSessionKey(sessionName)

    fun canonicalAttendanceDateKey(date: String): String =
        attendanceRepository.canonicalAttendanceDateKey(date)

    fun buildPermanentAttendanceId(studentId: String, sessionName: String, date: String): String =
        attendanceRepository.buildPermanentAttendanceId(studentId, sessionName, date)

    fun buildPermanentMadinAttendanceId(
        studentId: String,
        className: String,
        sessionId: String,
        date: String
    ): String = attendanceRepository.buildPermanentMadinAttendanceId(studentId, className, sessionId, date)

    fun permanentAttendanceStatusKey(studentId: String, sessionName: String): String =
        attendanceRepository.permanentAttendanceStatusKey(studentId, sessionName)

    fun permanentMadinStatusKey(studentId: String, className: String, sessionId: String): String =
        attendanceRepository.permanentMadinStatusKey(studentId, className, sessionId)

    fun resolvePermanentAttendanceStatus(studentId: String, sessionName: String, date: String): AttendanceStatus? =
        attendanceRepository.resolvePermanentAttendanceStatus(studentId, sessionName, date)

    fun resolvePermanentMadinStatus(
        studentId: String,
        className: String,
        sessionId: String,
        date: String
    ): AttendanceStatus? = attendanceRepository.resolvePermanentMadinStatus(studentId, className, sessionId, date)

    internal fun isAutoFillNote(notes: String): Boolean =
        attendanceRepository.isAutoFillNote(notes)

    fun upsertPermanentAttendanceStatus(record: AttendanceRecord, recordAuditLog: Boolean = false) =
        attendanceRepository.upsertPermanentAttendanceStatus(record, recordAuditLog)

    fun upsertPermanentMadinAttendanceStatus(record: MadinAttendanceRecord, recordAuditLog: Boolean = false) =
        attendanceRepository.upsertPermanentMadinAttendanceStatus(record, recordAuditLog)

    fun recordAttendance(records: List<AttendanceRecord>) =
        attendanceRepository.recordAttendance(records)

    fun updateAttendanceStatus(recordId: String, newStatus: AttendanceStatus, notes: String? = null) =
        attendanceRepository.updateAttendanceStatus(recordId, newStatus, notes)

    fun deleteAttendanceRecord(recordId: String) =
        attendanceRepository.deleteAttendanceRecord(recordId)

    fun recordMadinAttendance(records: List<MadinAttendanceRecord>) =
        attendanceRepository.recordMadinAttendance(records)

    fun recordJamaahAttendance(records: List<AttendanceRecord>) =
        attendanceRepository.recordJamaahAttendance(records)

    fun setAutoFillAttendanceEnabled(enabled: Boolean) =
        attendanceRepository.setAutoFillAttendanceEnabled(enabled)

    fun updateAttendanceWindowSettings(
        isEnabled: Boolean,
        durationMinutes: Int,
        allowAdminOverride: Boolean = attendanceWindowSettings.value.allowAdminOverride
    ) = attendanceRepository.updateAttendanceWindowSettings(isEnabled, durationMinutes, allowAdminOverride)

    fun recordWorkManagerCheckResult(
        filledSessionsCount: Int,
        triggerSource: String = "WorkManager Periodik",
        customMessage: String? = null
    ) = attendanceRepository.recordWorkManagerCheckResult(filledSessionsCount, triggerSource, customMessage)

    fun executeAutoFillOverdueAttendanceWithSummary(
        forceAllToday: Boolean = false,
        triggerSource: String = "WorkManager Periodik"
    ): AutoFillAttendanceSummaryEvent? =
        attendanceRepository.executeAutoFillOverdueAttendanceWithSummary(forceAllToday, triggerSource)

    fun ensureTodayDefaultHadirAttendance(
        triggerSource: String = "Otomatis Hadir Hari Ini"
    ): Int = attendanceRepository.ensureTodayDefaultHadirAttendance(triggerSource)

    fun getOverdueUnrecordedActivities(forceAllToday: Boolean = false): List<String> =
        attendanceRepository.getOverdueUnrecordedActivities(forceAllToday)

    fun checkAndAutoFillOverdueAttendance(
        forceAllToday: Boolean = false,
        triggerSource: String = "Pemeriksaan Otomatis"
    ): Int = attendanceRepository.checkAndAutoFillOverdueAttendance(forceAllToday, triggerSource)

    fun autoFillSingleActivity(activityId: String): Boolean =
        attendanceRepository.autoFillSingleActivity(activityId)

    fun refreshAutoFillActivityStatuses() =
        attendanceRepository.refreshAutoFillActivityStatuses()

    fun getGuardianAttendanceSummary(studentId: String): GuardianStudentAttendanceSummary =
        attendanceRepository.getGuardianAttendanceSummary(studentId)

    fun recordSchoolAttendance(records: List<SchoolAttendanceRecord>) =
        attendanceRepository.recordSchoolAttendance(records)

    internal fun persistAttendanceToRoom(
        records: List<AttendanceRecord>,
        context: Context? = core.appContext,
        isSynced: Boolean = false
    ) = attendanceRepository.persistAttendanceToRoom(records, context, isSynced)

    internal fun persistMissingAttendanceToRoom(
        records: List<AttendanceRecord>,
        context: Context? = core.appContext
    ) = attendanceRepository.persistMissingAttendanceToRoom(records, context)

    internal fun markAttendanceSyncedInRoom(
        ids: List<String>,
        context: Context? = core.appContext
    ) = attendanceRepository.markAttendanceSyncedInRoom(ids, context)

    internal fun deleteAttendanceFromRoom(id: String, context: Context? = core.appContext) =
        attendanceRepository.deleteAttendanceFromRoom(id, context)

    internal fun savePermanentAttendanceToLocal(context: Context? = core.appContext) =
        attendanceRepository.savePermanentAttendanceToLocal(context)

    internal fun loadPermanentAttendanceFromLocal(context: Context) =
        attendanceRepository.loadPermanentAttendanceFromLocal(context)

    internal fun mergeAttendanceRecordsSafely(
        baseRecords: List<AttendanceRecord>,
        incomingRecords: List<AttendanceRecord>,
        preferIncoming: Boolean
    ): List<AttendanceRecord> = attendanceRepository.mergeAttendanceRecordsSafely(baseRecords, incomingRecords, preferIncoming)

    internal fun mergeMadinAttendanceRecordsSafely(
        baseRecords: List<MadinAttendanceRecord>,
        incomingRecords: List<MadinAttendanceRecord>,
        preferIncoming: Boolean
    ): List<MadinAttendanceRecord> = attendanceRepository.mergeMadinAttendanceRecordsSafely(baseRecords, incomingRecords, preferIncoming)

    internal fun clearAttendanceFromRoom(context: Context? = core.appContext) =
        attendanceRepository.clearAttendanceFromRoom(context)

    fun syncAttendanceToCloud(record: AttendanceRecord) =
        attendanceRepository.syncAttendanceToCloud(record)

    fun syncAttendanceBatchToCloud(records: List<AttendanceRecord>, onComplete: (Boolean) -> Unit = {}) =
        attendanceRepository.syncAttendanceBatchToCloud(records, onComplete)

    fun syncMadinAttendanceBatchToCloud(records: List<MadinAttendanceRecord>, onComplete: (Boolean) -> Unit = {}) =
        attendanceRepository.syncMadinAttendanceBatchToCloud(records, onComplete)

    fun syncSchoolAttendanceBatchToCloud(records: List<SchoolAttendanceRecord>, onComplete: (Boolean) -> Unit = {}) =
        attendanceRepository.syncSchoolAttendanceBatchToCloud(records, onComplete)

    fun syncWeeklyAttendanceArchiveToCloud(archive: WeeklyAttendanceArchive) =
        attendanceRepository.syncWeeklyAttendanceArchiveToCloud(archive)

    // === Discipline, Leave, UKS, Laundry & Mudik Delegation ===
    fun submitLeaveRequest(request: LeaveRequest) =
        disciplineLeaveRepository.submitLeaveRequest(request)

    fun updateLeaveStatus(requestId: String, newStatus: LeaveStatus, notes: String?): Boolean =
        disciplineLeaveRepository.updateLeaveStatus(requestId, newStatus, notes)

    fun markLeaveReturned(
        requestId: String,
        returnedAtMillis: Long = System.currentTimeMillis(),
        notes: String? = null
    ): LeaveRequest? = disciplineLeaveRepository.markLeaveReturned(requestId, returnedAtMillis, notes)

    fun recordLeaveOverstayViolation(
        request: LeaveRequest,
        overdueMinutes: Long = 60L,
        recordedBy: String? = null
    ): DisciplineViolationItem = disciplineLeaveRepository.recordLeaveOverstayViolation(request, overdueMinutes, recordedBy)

    fun evaluateActiveLeaveDeadlines(
        nowMillis: Long = System.currentTimeMillis(),
        toleranceMinutes: Int = com.example.service.LeaveRequestNotificationService.DEFAULT_OVERSTAY_TOLERANCE_MINUTES,
        autoRecordOverstayToTakziran: Boolean = false
    ): List<LeaveDeadlineEvaluation> = disciplineLeaveRepository.evaluateActiveLeaveDeadlines(
        nowMillis = nowMillis,
        toleranceMinutes = toleranceMinutes,
        autoRecordOverstayToTakziran = autoRecordOverstayToTakziran
    )

    fun addHealthRecord(record: HealthRecord) =
        disciplineLeaveRepository.addHealthRecord(record)

    fun updateHealthRecordStatus(recordId: String, newStatus: HealthStatus, nurseNotes: String = "") =
        disciplineLeaveRepository.updateHealthRecordStatus(recordId, newStatus, nurseNotes)

    fun addDisciplineViolation(violation: DisciplineViolationItem) =
        disciplineLeaveRepository.addDisciplineViolation(violation)

    fun addDisciplineAchievement(achievement: DisciplineAchievementItem) =
        disciplineLeaveRepository.addDisciplineAchievement(achievement)

    fun syncDisciplineViolationToCloud(violation: DisciplineViolationItem) =
        disciplineLeaveRepository.syncDisciplineViolationToCloud(violation)

    fun syncDisciplineAchievementToCloud(achievement: DisciplineAchievementItem) =
        disciplineLeaveRepository.syncDisciplineAchievementToCloud(achievement)

    fun fetchDisciplineRecordsFromFirestore(onComplete: (Boolean) -> Unit = {}) =
        disciplineLeaveRepository.fetchDisciplineRecordsFromFirestore(onComplete)

    fun getStudentDisciplineSummary(studentId: String): StudentDisciplineSummary =
        disciplineLeaveRepository.getStudentDisciplineSummary(studentId)

    fun updateTakziranStatus(takziranId: String, newStatus: TakziranStatus, notes: String = "") =
        disciplineLeaveRepository.updateTakziranStatus(takziranId, newStatus, notes)

    fun updateDisciplineSanctionStatus(
        recordId: String,
        newStatus: TakziranSanctionStatus,
        verifierName: String = core._currentUser.value.name,
        verifierRole: String = core._currentUser.value.role.title,
        completionNote: String = ""
    ): DisciplineViolationItem? = disciplineLeaveRepository.updateDisciplineSanctionStatus(
        recordId = recordId,
        newStatus = newStatus,
        verifierName = verifierName,
        verifierRole = verifierRole,
        completionNote = completionNote
    )

    fun markDisciplineSanctionCompleted(
        recordId: String,
        verifierName: String = core._currentUser.value.name,
        verifierRole: String = core._currentUser.value.role.title,
        completionNote: String = ""
    ): DisciplineViolationItem? = disciplineLeaveRepository.markDisciplineSanctionCompleted(
        recordId = recordId,
        verifierName = verifierName,
        verifierRole = verifierRole,
        completionNote = completionNote
    )

    fun reportPiketViolation(
        assignment: DormPiketAssignment,
        absentStudentNames: List<String> = assignment.assignedStudents,
        notes: String = ""
    ): List<DisciplineViolationItem> {
        val targetNames = absentStudentNames.map { it.trim() }.filter { it.isNotBlank() }
        if (targetNames.isEmpty()) return emptyList()
        val todayStr = SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("id-ID")).format(Date())
        val currentUser = core._currentUser.value
        val recorderLabel = if (currentUser.role.title.isNotBlank() && !currentUser.name.contains(currentUser.role.title, ignoreCase = true)) {
            "${currentUser.name} (${currentUser.role.title})"
        } else {
            currentUser.name.ifBlank { "Pengurus Kebersihan" }
        }
        val studentsList = core._students.value
        val created = mutableListOf<DisciplineViolationItem>()
        targetNames.forEachIndexed { idx, rawName ->
            val matched = studentsList.firstOrNull { st ->
                st.fullName.equals(rawName, ignoreCase = true) ||
                    st.fullName.contains(rawName, ignoreCase = true) ||
                    rawName.contains(st.fullName, ignoreCase = true)
            }
            val studentId = matched?.id ?: "piket_unknown_${rawName.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_")}_${idx}"
            val studentName = matched?.fullName ?: rawName
            val activityName = "Piket Kebersihan ${assignment.roomName} (${assignment.dayName})"
            val chronology = buildString {
                append("Santri tidak melaksanakan jadwal piket ${assignment.areaTask} di ${assignment.roomName} (${assignment.dayName}).")
                if (notes.isNotBlank()) append(" Keterangan: $notes")
            }
            val item = disciplineLeaveRepository.upsertAutoViolationFromAttendance(
                studentId = studentId,
                studentName = studentName,
                date = todayStr,
                sessionId = "piket_${assignment.id}",
                activityName = activityName,
                activityCategory = DisciplineActivityCategories.KEBERSIHAN_PIKET,
                incidentTime = "$todayStr • Jadwal Piket ${assignment.dayName}",
                location = "${assignment.roomName} (${assignment.floorLevel.shortLabel})",
                chronologyNote = chronology,
                recordedBy = recorderLabel,
                sanctionDescription = "Membersihkan teras masjid & area ${assignment.roomName}",
                severity = ViolationSeverity.SEDANG,
                points = 15,
                sourceAttendanceId = "piket_${assignment.id}"
            )
            created.add(item)
        }
        if (created.isNotEmpty()) {
            core.addAuditLog(
                actor = currentUser.name,
                role = currentUser.role.title,
                actionType = "PIKET_VIOLATION_RECORDED",
                description = "Mencatat ${created.size} takzir piket pada ${assignment.roomName} (${assignment.dayName})"
            )
            core.triggerAutoSyncSnapshot("Auto-sync takzir piket ${assignment.roomName}")
        }
        return created
    }

    fun updateCustomScoreModifier(studentId: String, modifier: Double) =
        disciplineLeaveRepository.updateCustomScoreModifier(studentId, modifier)

    fun updateLaundryStatus(itemId: String, newStatus: LaundryStatus) =
        disciplineLeaveRepository.updateLaundryStatus(itemId, newStatus)

    fun addLaundryItem(item: LaundryItem) =
        disciplineLeaveRepository.addLaundryItem(item)

    fun addConsulateRegion(region: ConsulateRegion) =
        disciplineLeaveRepository.addConsulateRegion(region)

    fun addMudikFleet(fleet: MudikFleet) =
        disciplineLeaveRepository.addMudikFleet(fleet)

    fun updateMudikFleetStatus(fleetId: String, status: MudikFleetStatus) =
        disciplineLeaveRepository.updateMudikFleetStatus(fleetId, status)

    fun addMudikPassenger(passenger: MudikPassenger): Boolean =
        disciplineLeaveRepository.addMudikPassenger(passenger)

    fun deleteMudikPassenger(passengerId: String) =
        disciplineLeaveRepository.deleteMudikPassenger(passengerId)

    fun togglePassengerBoarding(passengerId: String) =
        disciplineLeaveRepository.togglePassengerBoarding(passengerId)

    fun togglePassengerPayment(passengerId: String) =
        disciplineLeaveRepository.togglePassengerPayment(passengerId)

    fun getPassengersForFleet(fleetId: String): List<MudikPassenger> =
        disciplineLeaveRepository.getPassengersForFleet(fleetId)

    fun updateMudikFleetLocation(
        fleetId: String,
        latitude: Double?,
        longitude: Double?,
        speedKmh: Double = 0.0,
        headingDeg: Float = 0f,
        accuracyMeters: Float = 0f,
        checkpoint: String? = null,
        isGpsLive: Boolean,
        trackedByUser: String = core._currentUser.value.name
    ) = disciplineLeaveRepository.updateMudikFleetLocation(
        fleetId,
        latitude,
        longitude,
        speedKmh,
        headingDeg,
        accuracyMeters,
        checkpoint,
        isGpsLive,
        trackedByUser
    )

    internal fun syncLeaveToCloud(leave: LeaveRequest) =
        disciplineLeaveRepository.syncLeaveToCloud(leave)

    fun syncTakziranToCloud(takziran: TakziranItem) =
        disciplineLeaveRepository.syncTakziranToCloud(takziran)

    fun syncHealthRecordToCloud(record: HealthRecord) =
        disciplineLeaveRepository.syncHealthRecordToCloud(record)

    fun syncLaundryItemToCloud(item: LaundryItem) =
        disciplineLeaveRepository.syncLaundryItemToCloud(item)

    fun syncConsulateRegionToCloud(region: ConsulateRegion) =
        disciplineLeaveRepository.syncConsulateRegionToCloud(region)

    fun syncMudikFleetToCloud(fleet: MudikFleet) =
        disciplineLeaveRepository.syncMudikFleetToCloud(fleet)

    fun syncMudikPassengerToCloud(passenger: MudikPassenger) =
        disciplineLeaveRepository.syncMudikPassengerToCloud(passenger)

    // === Cross-Domain Evaluation & Sunday Reset Coordination ===
    fun getStudentActivityScore(studentId: String): StudentActivityScore {
        val student = core._students.value.find { it.id == studentId }
        val name = student?.fullName ?: "Santri Al-Mustaqim"
        val nis = student?.nis ?: "-"
        val className = student?.className ?: "-"
        val roomName = student?.roomName ?: "-"

        // 1. Presensi Pelajaran/Madin/Sekolah (30%)
        val dailyAttStatuses = attendanceRepository._attendanceRecords.value.filter { it.studentId == studentId }.map { it.status }
        val madinAttStatuses = attendanceRepository._madinAttendanceRecords.value.filter { it.studentId == studentId }.map { it.status }
        val schoolAttStatuses = attendanceRepository._schoolAttendanceRecords.value.filter { it.studentId == studentId }.map { it.status }
        val allStatuses = dailyAttStatuses + madinAttStatuses + schoolAttStatuses

        val attScore = if (allStatuses.isNotEmpty()) {
            val hadir = allStatuses.count { it == AttendanceStatus.HADIR }.toDouble()
            val izinSakit = allStatuses.count { it == AttendanceStatus.IZIN || it == AttendanceStatus.SAKIT }.toDouble()
            val terlambat = allStatuses.count { it == AttendanceStatus.TERLAMBAT }.toDouble()
            val total = allStatuses.size.toDouble()
            val raw = ((hadir * 100.0) + (izinSakit * 85.0) + (terlambat * 70.0)) / total
            raw.coerceIn(0.0, 100.0)
        } else {
            100.0
        }

        // 2. Jamaah Shalat & Kegiatan Asrama (25%)
        val jamaahList = attendanceRepository._attendanceRecords.value.filter {
            it.studentId == studentId && (it.sessionName.contains("Shalat", ignoreCase = true) || it.sessionName.contains("Jamaah", ignoreCase = true))
        }
        val jamaahScore = if (jamaahList.isNotEmpty()) {
            val hadir = jamaahList.count { it.status == AttendanceStatus.HADIR }.toDouble()
            val total = jamaahList.size.toDouble()
            ((hadir / total) * 100.0).coerceIn(0.0, 100.0)
        } else {
            100.0
        }

        // 3. Hafalan & Tahfidz Al-Qur'an (20%)
        val hafalanList = academicDormRepo._hafalanRecords.value.filter { it.studentId == studentId }
        val hafalanScore = if (hafalanList.isNotEmpty()) {
            val lancarCount = hafalanList.count { it.kelancaran.contains("Lancar", ignoreCase = true) || it.kelancaran.contains("Sangat", ignoreCase = true) }.toDouble()
            val total = hafalanList.size.toDouble()
            ((lancarCount / total) * 100.0).coerceAtLeast(60.0).coerceIn(0.0, 100.0)
        } else {
            90.0
        }

        // 4. Kedisiplinan & Ketertiban (25%)
        val violations = disciplineLeaveRepository._disciplineViolations.value.filter { it.studentId == studentId }
        val achievements = disciplineLeaveRepository._disciplineAchievements.value.filter { it.studentId == studentId }
        val violationDeduction = violations.sumOf { it.points }.toDouble()
        val achievementBonus = achievements.sumOf { it.rewardPoints }.toDouble()
        val disciplineScore = (100.0 - violationDeduction + achievementBonus).coerceIn(0.0, 100.0)

        // 5. Penyesuaian Pengurus/Ustaz
        val modifier = disciplineLeaveRepository._customScoreModifiers.value[studentId] ?: 0.0

        val weightedTotal = (attScore * 0.30) + (jamaahScore * 0.25) + (hafalanScore * 0.20) + (disciplineScore * 0.25) + modifier
        val totalScore = (Math.round(weightedTotal * 10.0) / 10.0).coerceIn(0.0, 100.0)

        val isTakziran = totalScore < 75.0
        val statusLabel = when {
            totalScore < 75.0 -> "KENO TAKZIRAN (< 75 Poin)"
            totalScore < 85.0 -> "WASPODO"
            else -> "JOSJIS"
        }

        val activeTakzir = disciplineLeaveRepository._takziranList.value.firstOrNull { it.studentId == studentId && it.status != TakziranStatus.SELESAI }

        return StudentActivityScore(
            studentId = studentId,
            studentName = name,
            nis = nis,
            className = className,
            roomName = roomName,
            attendanceScore = Math.round(attScore * 10.0) / 10.0,
            jamaahScore = Math.round(jamaahScore * 10.0) / 10.0,
            hafalanScore = Math.round(hafalanScore * 10.0) / 10.0,
            disciplineScore = Math.round(disciplineScore * 10.0) / 10.0,
            customScoreModifier = modifier,
            totalScore = totalScore,
            isTakziranRequired = isTakziran,
            statusLabel = statusLabel,
            activeTakziran = activeTakzir
        )
    }

    fun getAllStudentActivityScores(): List<StudentActivityScore> {
        return core._students.value.map { getStudentActivityScore(it.id) }
    }

    fun getStudentAttendanceViolationDetails(studentId: String): List<TakziranAttendanceViolationDetail> =
        collectStudentAttendanceViolationDetails(
            studentId = studentId,
            dailyRecords = attendanceRepository._attendanceRecords.value,
            madinRecords = attendanceRepository._madinAttendanceRecords.value,
            schoolRecords = attendanceRepository._schoolAttendanceRecords.value
        )

    fun assignTakziran(
        studentId: String,
        punishmentDescription: String,
        assignedBy: String = core._currentUser.value.name,
        notes: String = ""
    ): TakziranItem {
        val studentScore = getStudentActivityScore(studentId)
        val violationDetails = getStudentAttendanceViolationDetails(studentId)
        return disciplineLeaveRepository.assignTakziranWithScore(
            studentId = studentId,
            studentScore = studentScore,
            punishmentDescription = punishmentDescription,
            assignedBy = assignedBy,
            notes = notes,
            attendanceViolationDetails = violationDetails
        )
    }

    fun processSundayAttendanceResetAndTakziran(): WeeklyAttendanceArchive {
        val currentDaily = attendanceRepository._attendanceRecords.value
        val currentMadin = attendanceRepository._madinAttendanceRecords.value
        val currentSchool = attendanceRepository._schoolAttendanceRecords.value
        val totalRecords = currentDaily.size + currentMadin.size + currentSchool.size

        val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("id-ID"))
        val todayDateStr = dateFormat.format(Date())

        val students = core._students.value
        val studentSummaries = mutableListOf<WeeklyStudentAttendanceSummary>()
        var totalTakziranIssued = 0

        val updatedTakziranList = disciplineLeaveRepository._takziranList.value.toMutableList()
        val updatedViolations = disciplineLeaveRepository._disciplineViolations.value.toMutableList()

        students.forEach { student ->
            val sDaily = currentDaily.filter { it.studentId == student.id }
            val sMadin = currentMadin.filter { it.studentId == student.id }
            val sSchool = currentSchool.filter { it.studentId == student.id }

            val hadir = sDaily.count { it.status == AttendanceStatus.HADIR } +
                sMadin.count { it.status == AttendanceStatus.HADIR } +
                sSchool.count { it.status == AttendanceStatus.HADIR }

            val izin = sDaily.count { it.status == AttendanceStatus.IZIN } +
                sMadin.count { it.status == AttendanceStatus.IZIN } +
                sSchool.count { it.status == AttendanceStatus.IZIN }

            val sakit = sDaily.count { it.status == AttendanceStatus.SAKIT } +
                sMadin.count { it.status == AttendanceStatus.SAKIT } +
                sSchool.count { it.status == AttendanceStatus.SAKIT }

            val terlambat = sDaily.count { it.status == AttendanceStatus.TERLAMBAT } +
                sMadin.count { it.status == AttendanceStatus.TERLAMBAT } +
                sSchool.count { it.status == AttendanceStatus.TERLAMBAT }

            val alpa = sDaily.count { it.status == AttendanceStatus.ALPA } +
                sMadin.count { it.status == AttendanceStatus.ALPA } +
                sSchool.count { it.status == AttendanceStatus.ALPA }

            val deduction = (alpa * 10.0) + (terlambat * 3.0)
            val scoreBefore = getStudentActivityScore(student.id).totalScore
            val weeklyScore = (100.0 - deduction).coerceIn(0.0, 100.0)

            var takzirGenerated = false
            var takzirDesc = ""

            if (alpa >= 1 || scoreBefore < 75.0 || deduction >= 15.0) {
                takzirGenerated = true
                takzirDesc = when {
                    alpa >= 5 -> "Takziran Alpa Berat (${alpa}x Alpa): Setoran Juz 30 & Piket Kebersihan Masjid 3 Hari"
                    alpa >= 3 -> "Takziran Alpa (${alpa}x Alpa): Menghafal Surah Yasin & Kurve Komplek Pesantren"
                    terlambat >= 5 -> "Takziran Terlambat (${terlambat}x Terlambat): Menghafal Surah Al-Waqi'ah di Masjid"
                    else -> "Takziran Skor Presensi Rendah (<75 Poin): Pembinaan Kedisiplinan & Tugas Mandiri"
                }

                val violationDetails = collectStudentAttendanceViolationDetails(
                    studentId = student.id,
                    dailyRecords = sDaily,
                    madinRecords = sMadin,
                    schoolRecords = sSchool
                )
                val detailSummaryText = violationDetails
                    .take(3)
                    .joinToString(", ") { "${it.activityTitle} (${it.statusLabel} - ${it.date})" }
                    .let { summary ->
                        if (violationDetails.size > 3) "$summary +${violationDetails.size - 3} kegiatan lain" else summary
                    }

                val violation = DisciplineViolationItem(
                    id = "vio_auto_${System.currentTimeMillis()}_${student.id.takeLast(4)}",
                    studentId = student.id,
                    violationTitle = if (detailSummaryText.isNotBlank()) {
                        "Presensi Mingguan ($alpa Alpa, $terlambat Terlambat): $detailSummaryText"
                    } else {
                        "Presensi Mingguan: $alpa Alpa, $terlambat Terlambat"
                    },
                    severity = if (alpa >= 3) ViolationSeverity.BERAT else ViolationSeverity.SEDANG,
                    points = (alpa * 10) + (terlambat * 3),
                    sanction = takzirDesc,
                    date = todayDateStr,
                    reportedBy = "Sistem Otomatis (Reset Hari Minggu)",
                    status = "Aktif (Menjalani Takzir)"
                )
                updatedViolations.add(violation)

                val hasActiveTakziran = updatedTakziranList.any { it.studentId == student.id && it.status != TakziranStatus.SELESAI }
                if (!hasActiveTakziran) {
                    val takziranItem = TakziranItem(
                        id = "takzir_auto_${System.currentTimeMillis()}_${student.id.takeLast(4)}",
                        studentId = student.id,
                        studentName = student.fullName,
                        className = student.className,
                        scoreAtAssignment = scoreBefore,
                        punishmentDescription = takzirDesc,
                        assignedBy = "Sistem Otomatis Presensi Minggu",
                        dateAssigned = todayDateStr,
                        status = TakziranStatus.SEDANG_DIJALANI,
                        notes = "Akumulasi Takziran Mingguan",
                        attendanceViolationDetails = violationDetails
                    )
                    updatedTakziranList.add(takziranItem)
                    disciplineLeaveRepository.syncTakziranToCloud(takziranItem)
                    totalTakziranIssued++
                }
            }

            studentSummaries.add(
                WeeklyStudentAttendanceSummary(
                    studentId = student.id,
                    studentName = student.fullName,
                    nis = student.nis,
                    className = student.className,
                    hadirCount = hadir,
                    izinCount = izin,
                    sakitCount = sakit,
                    terlambatCount = terlambat,
                    alpaCount = alpa,
                    weeklyScoreDeduction = deduction,
                    finalWeeklyScore = weeklyScore,
                    takziranGenerated = takzirGenerated,
                    takziranDescription = takzirDesc
                )
            )
        }

        disciplineLeaveRepository._takziranList.value = updatedTakziranList
        disciplineLeaveRepository._disciplineViolations.value = updatedViolations

        studentSummaries.filter { it.takziranGenerated }.forEach { summary ->
            val st = students.firstOrNull { it.id == summary.studentId }
            val studentViols = updatedViolations.filter { it.studentId == summary.studentId }
            val recap = DisciplineActivityRecapAggregator.aggregateForStudent(
                studentId = summary.studentId,
                studentName = summary.studentName,
                className = summary.className,
                roomName = st?.roomName.orEmpty(),
                violations = studentViols
            )
            val actSummary = recap.activeItems.joinToString(", ") { "${it.activityLabel} (${it.activeCount}x)" }
            com.example.service.DisciplineNotificationService.instance.recordViolationRecapNotification(
                student = st,
                studentId = summary.studentId,
                studentName = summary.studentName,
                activitySummary = actSummary,
                activeViolationCount = recap.totalActiveCount,
                completedCount = recap.totalCompletedCount,
                points = recap.totalActivePoints,
                latestReason = summary.takziranDescription,
                recordedBy = "Sistem Otomatis (Reset Hari Minggu)",
                recordedByRole = "Sistem",
                date = todayDateStr,
                context = core.getAppContext(),
                currentUser = core._currentUser.value
            )
        }

        val archive = WeeklyAttendanceArchive(
            id = "archive_${System.currentTimeMillis()}",
            weekPeriodLabel = "Evaluasi Mingguan Hari Minggu ($todayDateStr)",
            sundayResetDate = todayDateStr,
            totalRecordsArchived = totalRecords,
            totalStudentsEvaluated = students.size,
            totalTakziranIssued = totalTakziranIssued,
            studentSummaries = studentSummaries
        )

        attendanceRepository._weeklyAttendanceArchives.value = listOf(archive) + attendanceRepository._weeklyAttendanceArchives.value
        attendanceRepository.syncWeeklyAttendanceArchiveToCloud(archive)

        core.addAuditLog(
            actor = core._currentUser.value.name,
            role = core._currentUser.value.role.title,
            actionType = "ARSIP_PRESENSI_MINGGUAN",
            description = "Evaluasi mingguan Hari Minggu ($todayDateStr) selesai: $totalRecords presensi diarsipkan, $totalTakziranIssued takziran diterbitkan. Data kehadiran permanen tetap tersimpan."
        )

        core.triggerAutoSyncSnapshot("Arsip evaluasi presensi mingguan Hari Minggu ($todayDateStr)")
        return archive
    }

    internal fun pushAllToCloud() {
        attendanceRepository.pushAllToCloud()
        disciplineLeaveRepository.pushAllToCloud()
    }

    internal fun attachListeners(
        db: FirebaseFirestore,
        activeListeners: MutableList<ListenerRegistration>
    ) {
        attendanceRepository.attachListeners(db, activeListeners)
        disciplineLeaveRepository.attachListeners(db, activeListeners)
    }

    companion object {
        fun collectStudentAttendanceViolationDetails(
            studentId: String,
            dailyRecords: List<AttendanceRecord>,
            madinRecords: List<MadinAttendanceRecord>,
            schoolRecords: List<SchoolAttendanceRecord>
        ): List<TakziranAttendanceViolationDetail> {
            val details = mutableListOf<TakziranAttendanceViolationDetail>()

            dailyRecords
                .asSequence()
                .filter { it.studentId == studentId && (it.status == AttendanceStatus.ALPA || it.status == AttendanceStatus.TERLAMBAT) }
                .forEach { rec ->
                    val moduleLabel = when {
                        rec.sessionName.contains("Absen Malam", ignoreCase = true) -> "Absen Malam"
                        rec.sessionName.contains("Shalat", ignoreCase = true) ||
                            rec.sessionName.contains("Jamaah", ignoreCase = true) -> "Jamaah 5 Waktu"
                        else -> "Kegiatan Pondok"
                    }
                    details.add(
                        TakziranAttendanceViolationDetail(
                            recordId = rec.id,
                            moduleLabel = moduleLabel,
                            activityTitle = rec.sessionName.ifBlank { "Kegiatan Harian" },
                            date = rec.date,
                            statusLabel = if (rec.status == AttendanceStatus.ALPA) "Alpa" else "Terlambat",
                            detailInfo = rec.notes.ifBlank { "Presensi $moduleLabel" }
                        )
                    )
                }

            madinRecords
                .asSequence()
                .filter { it.studentId == studentId && (it.status == AttendanceStatus.ALPA || it.status == AttendanceStatus.TERLAMBAT) }
                .forEach { rec ->
                    val moduleLabel = if (rec.sessionId.startsWith("ses_")) {
                        "Madin 4 Sesi"
                    } else {
                        "Pelajaran Harian Madin"
                    }
                    val title = if (rec.kitabTitle.isNotBlank() && !rec.sessionName.contains(rec.kitabTitle, ignoreCase = true)) {
                        "${rec.sessionName} • ${rec.kitabTitle}"
                    } else {
                        rec.sessionName.ifBlank { rec.kitabTitle.ifBlank { "Madrasah Diniyah" } }
                    }
                    val metaParts = buildList {
                        if (rec.className.isNotBlank()) add("Kelas: ${rec.className}")
                        if (rec.timeRange.isNotBlank()) add("Waktu: ${rec.timeRange}")
                        if (rec.teacherName.isNotBlank()) add("Ustaz: ${rec.teacherName}")
                        if (rec.notes.isNotBlank()) add(rec.notes)
                    }
                    details.add(
                        TakziranAttendanceViolationDetail(
                            recordId = rec.id,
                            moduleLabel = moduleLabel,
                            activityTitle = title,
                            date = rec.date,
                            statusLabel = if (rec.status == AttendanceStatus.ALPA) "Alpa" else "Terlambat",
                            detailInfo = metaParts.joinToString(" • ")
                        )
                    )
                }

            schoolRecords
                .asSequence()
                .filter { it.studentId == studentId && (it.status == AttendanceStatus.ALPA || it.status == AttendanceStatus.TERLAMBAT) }
                .forEach { rec ->
                    val metaParts = buildList {
                        if (rec.periodName.isNotBlank()) add(rec.periodName)
                        if (rec.teacherName.isNotBlank()) add("Guru: ${rec.teacherName}")
                        if (rec.notes.isNotBlank()) add(rec.notes)
                    }
                    details.add(
                        TakziranAttendanceViolationDetail(
                            recordId = rec.id,
                            moduleLabel = "Sekolah Formal",
                            activityTitle = "${rec.subjectName} (${rec.className})",
                            date = rec.date,
                            statusLabel = if (rec.status == AttendanceStatus.ALPA) "Alpa" else "Terlambat",
                            detailInfo = metaParts.joinToString(" • ")
                        )
                    )
                }

            return details.distinctBy { "${it.recordId}|${it.activityTitle}|${it.date}|${it.statusLabel}" }
        }
    }
}
