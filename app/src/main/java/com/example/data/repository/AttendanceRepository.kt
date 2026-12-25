package com.example.data.repository

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.data.local.AppDatabase
import com.example.data.local.entity.AttendanceRecordEntity
import com.example.data.model.*
import com.example.service.AttendanceNotificationInput
import com.example.service.StudentAttendanceNotification
import com.example.service.StudentAttendanceNotificationService
import com.example.service.toNotificationDisplayStatus
import com.example.util.AttendanceTimeWindowHelper
import com.example.util.AttendanceWindowSettings
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Domain repository khusus presensi harian, jamaah 5 waktu, Madrasah Diniyah, sekolah formal,
 * status presensi permanen (Room + SharedPreferences + Firestore), dan Auto-Fill WorkManager.
 */
class AttendanceRepository(
    private val core: SimpRepository,
    private val academicDormRepo: AcademicDormRepository,
    private val disciplineLeaveRepo: DisciplineLeaveRepository
) {
    val formalSchoolClasses = listOf(
        "Kelas VII MTs A", "Kelas VII MTs B",
        "Kelas VIII MTs A", "Kelas VIII MTs B",
        "Kelas IX MTs A", "Kelas IX MTs B",
        "Kelas X MA/SMA A", "Kelas X MA/SMA B",
        "Kelas XI MA/SMA A", "Kelas XI MA/SMA B",
        "Kelas XII MA/SMA A", "Kelas XII MA/SMA B"
    )
    val formalSchoolSubjects = listOf(
        "Fiqih & Ushul Fiqih", "Al-Qur'an & Hadits", "Aqidah Akhlak", "Sejarah Kebudayaan Islam",
        "Bahasa Arab", "Bahasa Indonesia", "Bahasa Inggris", "Matematika", "IPA (Fisika/Biologi)", "IPS"
    )
    val formalSchoolPeriods = listOf(
        "Jam Ke 1-2 (07:15 - 08:45)", "Jam Ke 3-4 (08:45 - 10:15)", "Jam Ke 5-6 (10:30 - 12:00)", "Jam Ke 7-8 (13:00 - 14:30)"
    )

    internal val _attendanceRecords = MutableStateFlow<List<AttendanceRecord>>(emptyList())
    val attendanceRecords: StateFlow<List<AttendanceRecord>> = _attendanceRecords.asStateFlow()

    internal val _permanentAttendanceStatuses = MutableStateFlow<Map<String, AttendanceStatus>>(emptyMap())
    val permanentAttendanceStatuses: StateFlow<Map<String, AttendanceStatus>> = _permanentAttendanceStatuses.asStateFlow()

    internal val _permanentMadinStatuses = MutableStateFlow<Map<String, AttendanceStatus>>(emptyMap())
    val permanentMadinStatuses: StateFlow<Map<String, AttendanceStatus>> = _permanentMadinStatuses.asStateFlow()

    internal val _madinAttendanceRecords = MutableStateFlow<List<MadinAttendanceRecord>>(emptyList())
    val madinAttendanceRecords: StateFlow<List<MadinAttendanceRecord>> = _madinAttendanceRecords.asStateFlow()

    internal val _schoolAttendanceRecords = MutableStateFlow<List<SchoolAttendanceRecord>>(emptyList())
    val schoolAttendanceRecords: StateFlow<List<SchoolAttendanceRecord>> = _schoolAttendanceRecords.asStateFlow()

    internal val _weeklyAttendanceArchives = MutableStateFlow<List<WeeklyAttendanceArchive>>(emptyList())
    val weeklyAttendanceArchives: StateFlow<List<WeeklyAttendanceArchive>> = _weeklyAttendanceArchives.asStateFlow()

    internal val _isAutoFillAttendanceEnabled = MutableStateFlow(true)
    val isAutoFillAttendanceEnabled: StateFlow<Boolean> = _isAutoFillAttendanceEnabled.asStateFlow()

    internal val _autoFillActivityStatuses = MutableStateFlow<List<ScheduledActivityAutoFillStatus>>(emptyList())
    val autoFillActivityStatuses: StateFlow<List<ScheduledActivityAutoFillStatus>> = _autoFillActivityStatuses.asStateFlow()

    internal val _autoFillWorkManagerStatus = MutableStateFlow(AutoFillWorkManagerStatus())
    val autoFillWorkManagerStatus: StateFlow<AutoFillWorkManagerStatus> = _autoFillWorkManagerStatus.asStateFlow()

    internal val _autoFillSummaryHistory = MutableStateFlow<List<AutoFillAttendanceSummaryEvent>>(emptyList())
    val autoFillSummaryHistory: StateFlow<List<AutoFillAttendanceSummaryEvent>> = _autoFillSummaryHistory.asStateFlow()

    internal val _attendanceWindowSettings = MutableStateFlow(AttendanceWindowSettings())
    val attendanceWindowSettings: StateFlow<AttendanceWindowSettings> = _attendanceWindowSettings.asStateFlow()

    internal val dirtyAttendanceRoom = AtomicBoolean(false)
    @Volatile
    private var lastAutoFillOverdueSignature: String = ""
    private val nonAlnumKeyRegex = Regex("[^a-z0-9]+")

    internal fun seedInitialData() {
        _attendanceRecords.value = emptyList()
        _madinAttendanceRecords.value = emptyList()
    }

    fun canonicalAttendanceSessionKey(sessionName: String): String =
        SimpRepository.canonicalSessionKey(sessionName)

    fun canonicalAttendanceDateKey(date: String): String =
        date.trim().lowercase(Locale.ROOT).replace(nonAlnumKeyRegex, "_").trim('_').ifBlank { "tanggal" }

    fun buildPermanentAttendanceId(studentId: String, sessionName: String, date: String): String =
        "att_perm_${canonicalAttendanceSessionKey(sessionName)}_${canonicalAttendanceDateKey(date)}_${studentId.trim()}"

    fun buildPermanentMadinAttendanceId(
        studentId: String,
        className: String,
        sessionId: String,
        date: String
    ): String {
        val classKey = className.trim().lowercase(Locale.ROOT).replace(nonAlnumKeyRegex, "_").trim('_').ifBlank { "kelas" }
        val sesKey = sessionId.trim().lowercase(Locale.ROOT).replace(nonAlnumKeyRegex, "_").trim('_').ifBlank { "sesi" }
        return "mda_perm_${classKey}_${sesKey}_${canonicalAttendanceDateKey(date)}_${studentId.trim()}"
    }

    fun permanentAttendanceStatusKey(studentId: String, sessionName: String): String =
        "${studentId.trim()}|${canonicalAttendanceSessionKey(sessionName)}"

    fun permanentMadinStatusKey(studentId: String, className: String, sessionId: String): String =
        "${studentId.trim()}|${className.trim().lowercase(Locale.ROOT)}|${sessionId.trim().lowercase(Locale.ROOT)}"

    fun resolvePermanentAttendanceStatus(
        studentId: String,
        sessionName: String,
        date: String
    ): AttendanceStatus? {
        val sessionKey = canonicalAttendanceSessionKey(sessionName)
        val dateKey = canonicalAttendanceDateKey(date)
        val exactMatch = _attendanceRecords.value.firstOrNull { rec ->
            rec.studentId == studentId &&
                canonicalAttendanceSessionKey(rec.sessionName) == sessionKey &&
                canonicalAttendanceDateKey(rec.date) == dateKey
        }
        if (exactMatch != null) return exactMatch.status
        val permanentKey = permanentAttendanceStatusKey(studentId, sessionName)
        _permanentAttendanceStatuses.value[permanentKey]?.let { return it }
        return _attendanceRecords.value.firstOrNull { rec ->
            rec.studentId == studentId &&
                canonicalAttendanceSessionKey(rec.sessionName) == sessionKey &&
                !isAutoFillNote(rec.notes)
        }?.status
    }

    fun resolvePermanentMadinStatus(
        studentId: String,
        className: String,
        sessionId: String,
        date: String
    ): AttendanceStatus? {
        val classNorm = className.trim().lowercase(Locale.ROOT)
        val sesNorm = sessionId.trim().lowercase(Locale.ROOT)
        val dateKey = canonicalAttendanceDateKey(date)
        val exactMatch = _madinAttendanceRecords.value.firstOrNull { rec ->
            rec.studentId == studentId &&
                rec.className.trim().lowercase(Locale.ROOT) == classNorm &&
                rec.sessionId.trim().lowercase(Locale.ROOT) == sesNorm &&
                canonicalAttendanceDateKey(rec.date) == dateKey
        }
        if (exactMatch != null) return exactMatch.status
        val permanentKey = permanentMadinStatusKey(studentId, className, sessionId)
        _permanentMadinStatuses.value[permanentKey]?.let { return it }
        return _madinAttendanceRecords.value.firstOrNull { rec ->
            rec.studentId == studentId &&
                rec.className.trim().lowercase(Locale.ROOT) == classNorm &&
                rec.sessionId.trim().lowercase(Locale.ROOT) == sesNorm &&
                !isAutoFillNote(rec.notes)
        }?.status
    }

    internal fun isAutoFillNote(notes: String): Boolean =
        notes.contains("Auto-Fill", ignoreCase = true) ||
            notes.equals("Auto Fill", ignoreCase = true) ||
            notes.contains("Otomatis Hadir", ignoreCase = true)

    private fun attendanceCanonicalCompositeKey(rec: AttendanceRecord): String =
        "${rec.studentId.trim()}|${canonicalAttendanceSessionKey(rec.sessionName)}|${canonicalAttendanceDateKey(rec.date)}"

    private fun madinCanonicalCompositeKey(rec: MadinAttendanceRecord): String =
        "${rec.studentId.trim()}|${rec.className.trim().lowercase(Locale.ROOT)}|${rec.sessionId.trim().lowercase(Locale.ROOT)}|${canonicalAttendanceDateKey(rec.date)}"

    private fun deleteLegacyAttendanceIds(ids: List<String>) {
        if (ids.isEmpty()) return
        ids.forEach { deleteAttendanceFromRoom(it) }
        val db = core.getNamedFirestore() ?: return
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        runCatching {
            val batch = db.batch()
            ids.forEach { oldId ->
                batch.delete(db.collection("attendance_records").document(oldId))
                batch.delete(db.collection("jamaah_attendance").document(oldId))
            }
            batch.commit()
        }
    }

    private fun deleteLegacyMadinAttendanceIds(ids: List<String>) {
        if (ids.isEmpty()) return
        val db = core.getNamedFirestore() ?: return
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        runCatching {
            val batch = db.batch()
            ids.forEach { oldId ->
                batch.delete(db.collection("madin_attendance").document(oldId))
            }
            batch.commit()
        }
    }

    fun upsertPermanentAttendanceStatus(
        record: AttendanceRecord,
        recordAuditLog: Boolean = false
    ) {
        val normalized = record.copy(
            id = buildPermanentAttendanceId(record.studentId, record.sessionName, record.date)
        )
        val targetKey = attendanceCanonicalCompositeKey(normalized)
        val replacedLegacyIds = mutableListOf<String>()
        val filteredExisting = _attendanceRecords.value.filterNot { existing ->
            val matches = attendanceCanonicalCompositeKey(existing) == targetKey || existing.id == normalized.id
            if (matches && existing.id != normalized.id) {
                replacedLegacyIds.add(existing.id)
            }
            matches
        }
        _attendanceRecords.value = listOf(normalized) + filteredExisting

        val permKey = permanentAttendanceStatusKey(normalized.studentId, normalized.sessionName)
        _permanentAttendanceStatuses.value = _permanentAttendanceStatuses.value + (permKey to normalized.status)

        savePermanentAttendanceToLocal()
        if (replacedLegacyIds.isNotEmpty()) {
            deleteLegacyAttendanceIds(replacedLegacyIds)
        }
        persistAttendanceToRoom(listOf(normalized))
        syncAttendanceToCloud(normalized)
        syncPermanentAttendanceStatusToCloud(permKey, normalized.studentId, normalized.sessionName, normalized.status)
        syncAutoTakziranFromAttendanceRecords(listOf(normalized))
        emitStudentAttendanceNotifications(
            listOf(
                AttendanceNotificationInput(
                    studentId = normalized.studentId,
                    nis = core._students.value.firstOrNull { it.id == normalized.studentId }?.nis ?: "-",
                    studentName = normalized.studentName,
                    sessionName = normalized.sessionName,
                    status = normalized.status,
                    date = normalized.date,
                    recordedBy = core._currentUser.value.name,
                    recordedByRole = core._currentUser.value.role.title,
                    notes = normalized.notes
                )
            )
        )
        refreshAutoFillActivityStatuses()
        if (recordAuditLog) {
            core.addAuditLog(
                core._currentUser.value.name,
                core._currentUser.value.role.title,
                "ATTENDANCE_PERMANENT_UPDATED",
                "Menyimpan status permanen ${normalized.studentName} (${normalized.sessionName}) menjadi ${normalized.status.label}"
            )
            core.triggerAutoSyncSnapshot("Auto-sync presensi permanen: ${normalized.studentName}")
        }
    }

    fun upsertPermanentMadinAttendanceStatus(
        record: MadinAttendanceRecord,
        recordAuditLog: Boolean = false
    ) {
        val normalized = record.copy(
            id = buildPermanentMadinAttendanceId(record.studentId, record.className, record.sessionId, record.date)
        )
        val targetKey = madinCanonicalCompositeKey(normalized)
        val replacedLegacyIds = mutableListOf<String>()
        val filteredExisting = _madinAttendanceRecords.value.filterNot { existing ->
            val matches = madinCanonicalCompositeKey(existing) == targetKey || existing.id == normalized.id
            if (matches && existing.id != normalized.id) {
                replacedLegacyIds.add(existing.id)
            }
            matches
        }
        _madinAttendanceRecords.value = listOf(normalized) + filteredExisting

        val permKey = permanentMadinStatusKey(normalized.studentId, normalized.className, normalized.sessionId)
        _permanentMadinStatuses.value = _permanentMadinStatuses.value + (permKey to normalized.status)

        savePermanentAttendanceToLocal()
        if (replacedLegacyIds.isNotEmpty()) {
            deleteLegacyMadinAttendanceIds(replacedLegacyIds)
        }
        syncMadinAttendanceBatchToCloud(listOf(normalized))
        syncPermanentMadinStatusToCloud(permKey, normalized.studentId, normalized.className, normalized.sessionId, normalized.status)
        syncAutoTakziranFromMadinRecords(listOf(normalized))
        emitStudentAttendanceNotifications(
            listOf(
                AttendanceNotificationInput(
                    studentId = normalized.studentId,
                    nis = core._students.value.firstOrNull { it.id == normalized.studentId }?.nis ?: "-",
                    studentName = normalized.studentName,
                    sessionName = "${normalized.sessionName} (${normalized.className})",
                    status = normalized.status,
                    date = normalized.date,
                    recordedBy = core._currentUser.value.name,
                    recordedByRole = core._currentUser.value.role.title,
                    notes = normalized.notes
                )
            )
        )
        refreshAutoFillActivityStatuses()
        if (recordAuditLog) {
            core.addAuditLog(
                core._currentUser.value.name,
                core._currentUser.value.role.title,
                "MADIN_ATTENDANCE_PERMANENT_UPDATED",
                "Menyimpan status permanen Madin ${normalized.studentName} (${normalized.className} • ${normalized.sessionName}) menjadi ${normalized.status.label}"
            )
            core.triggerAutoSyncSnapshot("Auto-sync presensi Madin permanen: ${normalized.studentName}")
        }
    }

    private fun commitAttendanceBatch(
        records: List<AttendanceRecord>,
        auditActionType: String,
        auditDescriptionPrefix: String,
        syncSummaryPrefix: String
    ) {
        if (records.isEmpty()) return
        val normalizedRecords = records.map { rec ->
            rec.copy(id = buildPermanentAttendanceId(rec.studentId, rec.sessionName, rec.date))
        }
        val incomingKeys = normalizedRecords.map { attendanceCanonicalCompositeKey(it) }.toSet()
        val incomingIds = normalizedRecords.map { it.id }.toSet()
        val replacedLegacyIds = mutableListOf<String>()
        val filteredExisting = _attendanceRecords.value.filterNot { existing ->
            val matches = attendanceCanonicalCompositeKey(existing) in incomingKeys || existing.id in incomingIds
            if (matches && existing.id !in incomingIds) {
                replacedLegacyIds.add(existing.id)
            }
            matches
        }
        _attendanceRecords.value = normalizedRecords + filteredExisting

        val updatedPermanentMap = _permanentAttendanceStatuses.value.toMutableMap()
        normalizedRecords.forEach { rec ->
            if (!isAutoFillNote(rec.notes)) {
                updatedPermanentMap[permanentAttendanceStatusKey(rec.studentId, rec.sessionName)] = rec.status
            }
        }
        _permanentAttendanceStatuses.value = updatedPermanentMap

        savePermanentAttendanceToLocal()
        if (replacedLegacyIds.isNotEmpty()) {
            deleteLegacyAttendanceIds(replacedLegacyIds)
        }
        persistAttendanceToRoom(normalizedRecords)
        syncAttendanceBatchToCloud(normalizedRecords)
        syncPermanentAttendanceStatusesBatchToCloud(normalizedRecords)
        syncAutoTakziranFromAttendanceRecords(normalizedRecords)
        val studentsById = core._students.value.associateBy { it.id }
        val recorder = core._currentUser.value
        emitStudentAttendanceNotifications(
            normalizedRecords.map { rec ->
                AttendanceNotificationInput(
                    studentId = rec.studentId,
                    nis = studentsById[rec.studentId]?.nis ?: "-",
                    studentName = rec.studentName,
                    sessionName = rec.sessionName,
                    status = rec.status,
                    date = rec.date,
                    recordedBy = recorder.name,
                    recordedByRole = recorder.role.title,
                    notes = rec.notes
                )
            }
        )
        refreshAutoFillActivityStatuses()
        core.addAuditLog(
            core._currentUser.value.name,
            core._currentUser.value.role.title,
            auditActionType,
            "$auditDescriptionPrefix ${normalizedRecords.firstOrNull()?.sessionName ?: ""} (${normalizedRecords.size} santri) dan menyinkronkan ke Firestore"
        )
        core.triggerAutoSyncSnapshot("$syncSummaryPrefix (${normalizedRecords.size} santri)")
    }

    fun recordAttendance(records: List<AttendanceRecord>) = commitAttendanceBatch(
        records = records,
        auditActionType = "ATTENDANCE_RECORDED",
        auditDescriptionPrefix = "Merekam presensi permanen",
        syncSummaryPrefix = "Auto-sync presensi permanen"
    )

    fun updateAttendanceStatus(recordId: String, newStatus: AttendanceStatus, notes: String? = null) {
        val target = _attendanceRecords.value.find { it.id == recordId } ?: return
        val cleanedNotes = notes ?: target.notes.replace("Auto-Fill", "Diubah Permanen", ignoreCase = true)
            .replace("Auto Fill", "Diubah Permanen", ignoreCase = true)
        val updated = target.copy(
            id = buildPermanentAttendanceId(target.studentId, target.sessionName, target.date),
            status = newStatus,
            notes = cleanedNotes
        )
        val replacedIds = mutableListOf<String>()
        if (target.id != updated.id) {
            replacedIds.add(target.id)
        }
        val targetKey = attendanceCanonicalCompositeKey(updated)
        val filteredExisting = _attendanceRecords.value.filterNot { existing ->
            val matches = existing.id == recordId || existing.id == updated.id || attendanceCanonicalCompositeKey(existing) == targetKey
            if (matches && existing.id != updated.id) {
                replacedIds.add(existing.id)
            }
            matches
        }
        _attendanceRecords.value = listOf(updated) + filteredExisting

        val permKey = permanentAttendanceStatusKey(updated.studentId, updated.sessionName)
        _permanentAttendanceStatuses.value = _permanentAttendanceStatuses.value + (permKey to updated.status)

        savePermanentAttendanceToLocal()
        if (replacedIds.isNotEmpty()) {
            deleteLegacyAttendanceIds(replacedIds.distinct())
        }
        persistAttendanceToRoom(listOf(updated))
        syncAttendanceToCloud(updated)
        syncPermanentAttendanceStatusToCloud(permKey, updated.studentId, updated.sessionName, updated.status)
        syncAutoTakziranFromAttendanceRecords(listOf(updated))
        emitStudentAttendanceNotifications(
            listOf(
                AttendanceNotificationInput(
                    studentId = updated.studentId,
                    nis = core._students.value.firstOrNull { it.id == updated.studentId }?.nis ?: "-",
                    studentName = updated.studentName,
                    sessionName = updated.sessionName,
                    status = updated.status,
                    date = updated.date,
                    recordedBy = core._currentUser.value.name,
                    recordedByRole = core._currentUser.value.role.title,
                    notes = updated.notes
                )
            )
        )
        core.addAuditLog(
            core._currentUser.value.name,
            core._currentUser.value.role.title,
            "ATTENDANCE_UPDATED",
            "Memperbarui presensi permanen ${updated.studentName} (${updated.sessionName}) menjadi ${newStatus.label}"
        )
        core.triggerAutoSyncSnapshot("Auto-sync update presensi permanen: ${updated.studentName}")
    }

    fun deleteAttendanceRecord(recordId: String) {
        val target = _attendanceRecords.value.find { it.id == recordId }
        _attendanceRecords.value = _attendanceRecords.value.filterNot { it.id == recordId }
        if (target != null) {
            val permKey = permanentAttendanceStatusKey(target.studentId, target.sessionName)
            val fallbackLatest = _attendanceRecords.value.firstOrNull { rec ->
                rec.studentId == target.studentId &&
                    canonicalAttendanceSessionKey(rec.sessionName) == canonicalAttendanceSessionKey(target.sessionName) &&
                    !isAutoFillNote(rec.notes)
            }
            _permanentAttendanceStatuses.value = if (fallbackLatest != null) {
                _permanentAttendanceStatuses.value + (permKey to fallbackLatest.status)
            } else {
                _permanentAttendanceStatuses.value - permKey
            }
            savePermanentAttendanceToLocal()
        }
        deleteAttendanceFromRoom(recordId)
        if (target != null && !isAutoFillNote(target.notes)) {
            disciplineLeaveRepo.resolveAutoViolationIfAttendanceCorrected(
                studentId = target.studentId,
                date = target.date,
                sessionId = canonicalAttendanceSessionKey(target.sessionName).ifBlank { target.id }
            )
        }
        val db = core.getNamedFirestore()
        if (db != null) {
            runCatching {
                db.collection("attendance_records").document(recordId).delete()
                db.collection("jamaah_attendance").document(recordId).delete()
            }
        }
        core.addAuditLog(
            core._currentUser.value.name,
            core._currentUser.value.role.title,
            "ATTENDANCE_DELETED",
            "Menghapus data presensi ${target?.studentName ?: recordId}"
        )
        refreshAutoFillActivityStatuses()
        core.triggerAutoSyncSnapshot("Auto-sync hapus presensi")
    }

    fun recordMadinAttendance(records: List<MadinAttendanceRecord>) {
        if (records.isEmpty()) return
        val normalizedRecords = records.map { rec ->
            rec.copy(id = buildPermanentMadinAttendanceId(rec.studentId, rec.className, rec.sessionId, rec.date))
        }
        val incomingKeys = normalizedRecords.map { madinCanonicalCompositeKey(it) }.toSet()
        val incomingIds = normalizedRecords.map { it.id }.toSet()
        val replacedLegacyIds = mutableListOf<String>()
        val filteredExisting = _madinAttendanceRecords.value.filterNot { existing ->
            val matches = madinCanonicalCompositeKey(existing) in incomingKeys || existing.id in incomingIds
            if (matches && existing.id !in incomingIds) {
                replacedLegacyIds.add(existing.id)
            }
            matches
        }
        _madinAttendanceRecords.value = normalizedRecords + filteredExisting

        val updatedPermanentMap = _permanentMadinStatuses.value.toMutableMap()
        normalizedRecords.forEach { rec ->
            if (!isAutoFillNote(rec.notes)) {
                val permKey = permanentMadinStatusKey(rec.studentId, rec.className, rec.sessionId)
                updatedPermanentMap[permKey] = rec.status
            }
        }
        _permanentMadinStatuses.value = updatedPermanentMap

        savePermanentAttendanceToLocal()
        if (replacedLegacyIds.isNotEmpty()) {
            deleteLegacyMadinAttendanceIds(replacedLegacyIds)
        }
        syncMadinAttendanceBatchToCloud(normalizedRecords)
        syncPermanentMadinStatusesBatchToCloud(normalizedRecords)
        syncAutoTakziranFromMadinRecords(normalizedRecords)
        val studentsById = core._students.value.associateBy { it.id }
        val recorder = core._currentUser.value
        emitStudentAttendanceNotifications(
            normalizedRecords.map { rec ->
                AttendanceNotificationInput(
                    studentId = rec.studentId,
                    nis = studentsById[rec.studentId]?.nis ?: "-",
                    studentName = rec.studentName,
                    sessionName = "${rec.sessionName} (${rec.className})",
                    status = rec.status,
                    date = rec.date,
                    recordedBy = recorder.name,
                    recordedByRole = recorder.role.title,
                    notes = rec.notes
                )
            }
        )
        refreshAutoFillActivityStatuses()
        core.addAuditLog(
            core._currentUser.value.name,
            core._currentUser.value.role.title,
            "MADIN_ATTENDANCE",
            "Merekam presensi permanen Madin ${normalizedRecords.firstOrNull()?.className ?: ""} (${normalizedRecords.size} santri)"
        )
        core.triggerAutoSyncSnapshot("Auto-sync presensi Madin permanen (${normalizedRecords.size} santri)")
    }

    fun recordJamaahAttendance(records: List<AttendanceRecord>) = commitAttendanceBatch(
        records = records,
        auditActionType = "JAMAAH_ATTENDANCE",
        auditDescriptionPrefix = "Merekam presensi permanen shalat jamaah",
        syncSummaryPrefix = "Auto-sync presensi Jamaah permanen"
    )

    fun setAutoFillAttendanceEnabled(enabled: Boolean) {
        _isAutoFillAttendanceEnabled.value = enabled
        _autoFillWorkManagerStatus.value = _autoFillWorkManagerStatus.value.copy(
            isScheduled = enabled,
            lastRunResultSummary = if (enabled) {
                "WorkManager aktif memantau 13 kegiatan harian setiap 2 jam"
            } else {
                "WorkManager Auto-Fill dijeda sementara oleh pengurus"
            }
        )
        if (enabled) {
            core.appContext?.let { ctx ->
                runCatching { com.example.service.AutoFillAttendanceWorker.schedulePeriodicEveryTwoHours(ctx) }
            }
            executeAutoFillOverdueAttendanceWithSummary(forceAllToday = false, triggerSource = "Auto Fill")
            checkAndAutoFillOverdueAttendance(triggerSource = "Auto Fill")
            core.addAuditLog(
                core._currentUser.value.name,
                core._currentUser.value.role.title,
                "AUTO_FILL_ENABLED",
                "Mengaktifkan background service WorkManager Auto-Fill Presensi (interval setiap 2 jam)"
            )
        } else {
            core.appContext?.let { ctx ->
                runCatching { com.example.service.AutoFillAttendanceWorker.cancelPeriodicWork(ctx) }
            }
            refreshAutoFillActivityStatuses()
            core.addAuditLog(
                core._currentUser.value.name,
                core._currentUser.value.role.title,
                "AUTO_FILL_DISABLED",
                "Menonaktifkan sementara background service WorkManager Auto-Fill Presensi 2 Jam"
            )
        }
    }

    fun updateAttendanceWindowSettings(
        isEnabled: Boolean,
        durationMinutes: Int,
        allowAdminOverride: Boolean = _attendanceWindowSettings.value.allowAdminOverride
    ) {
        val safeDuration = AttendanceTimeWindowHelper.clampDurationMinutes(durationMinutes)
        val updated = AttendanceWindowSettings(
            isEnabled = isEnabled,
            durationMinutes = safeDuration,
            allowAdminOverride = allowAdminOverride
        )
        _attendanceWindowSettings.value = updated
        saveAttendanceWindowSettingsToLocal(updated)
        syncAttendanceWindowSettingsToCloud(updated)
        refreshAutoFillActivityStatuses()
        val label = AttendanceTimeWindowHelper.formatDurationLabel(safeDuration)
        core.addAuditLog(
            actor = core._currentUser.value.name,
            role = core._currentUser.value.role.title,
            actionType = "ATTENDANCE_WINDOW_UPDATED",
            description = if (isEnabled) {
                "Mengatur batas waktu mengabsen kegiatan: maksimal $label setelah kegiatan selesai (Override Admin: ${if (allowAdminOverride) "Aktif" else "Nonaktif"})."
            } else {
                "Menonaktifkan pembatasan durasi waktu mengabsen kegiatan."
            }
        )
    }

    private fun saveAttendanceWindowSettingsToLocal(
        settings: AttendanceWindowSettings,
        context: Context? = core.appContext
    ) {
        val ctx = context?.applicationContext ?: core.appContext ?: return
        runCatching {
            val prefs = openPermanentAttendancePrefs(ctx)
            prefs.edit()
                .putBoolean(KEY_ATTENDANCE_WINDOW_ENABLED, settings.isEnabled)
                .putInt(KEY_ATTENDANCE_WINDOW_MINUTES, settings.clampedDurationMinutes)
                .putBoolean(KEY_ATTENDANCE_WINDOW_ADMIN_OVERRIDE, settings.allowAdminOverride)
                .apply()
        }.onFailure { e ->
            Log.w("SimpRepository", "Gagal menyimpan pengaturan durasi waktu absen: ${e.message}")
        }
    }

    private fun syncAttendanceWindowSettingsToCloud(settings: AttendanceWindowSettings) {
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = core.getNamedFirestore() ?: return
        val data = mapOf(
            "isEnabled" to settings.isEnabled,
            "durationMinutes" to settings.clampedDurationMinutes,
            "allowAdminOverride" to settings.allowAdminOverride,
            "updatedBy" to core._currentUser.value.name,
            "updatedAt" to System.currentTimeMillis()
        )
        runCatching {
            db.collection("institution_settings")
                .document("attendance_window")
                .set(data, SetOptions.merge())
        }
    }

    private fun resolveAutoFillStudentStatus(student: Student): AttendanceStatus {
        val activeHealth = disciplineLeaveRepo._healthRecords.value.any {
            it.studentId == student.id && (it.status == HealthStatus.RAWAT_INAP || it.status == HealthStatus.RUJUK_RS)
        }
        if (activeHealth) return AttendanceStatus.SAKIT

        val approvedLeave = disciplineLeaveRepo._leaveRequests.value.firstOrNull {
            it.studentId == student.id && it.status == LeaveStatus.APPROVED
        }
        if (approvedLeave != null) {
            return if (approvedLeave.leaveType.contains("Sakit", ignoreCase = true) ||
                approvedLeave.leaveType.contains("Berobat", ignoreCase = true)
            ) {
                AttendanceStatus.SAKIT
            } else {
                AttendanceStatus.IZIN
            }
        }
        return AttendanceStatus.HADIR
    }

    private data class DailyActivitySpec(
        val id: String,
        val type: AutoFillActivityType,
        val title: String,
        val subtitle: String,
        val startHour: Int,
        val startMinute: Int,
        val endHour: Int = startHour + 1,
        val endMinute: Int = startMinute,
        val sessionId: String = "",
        val className: String = "Semua Kelas Madin"
    )

    private fun getAllDailyActivitySpecs(): List<DailyActivitySpec> = listOf(
        DailyActivitySpec("af_jam_subuh", AutoFillActivityType.JAMAAH, "Shalat Subuh", "Jamaah Masjid Utama", 3, 45, 4, 15),
        DailyActivitySpec("af_mad_1", AutoFillActivityType.MADIN, "Waktu 1 (Subuh)", "Kitab Safinatun Naja / Fiqih Dasar", 4, 30, 5, 30, sessionId = "ses_01"),
        DailyActivitySpec("af_keg_halaqah", AutoFillActivityType.KEGIATAN, "Halaqah Al-Qur'an Pagi", "Setoran & Murojaah Tahfidz Pagi", 5, 30, 6, 30),
        DailyActivitySpec("af_keg_roan", AutoFillActivityType.KEGIATAN, "Ro'an & Kebersihan Asrama", "Kurve Lingkungan Kamar & Komplek", 6, 30, 7, 30),
        DailyActivitySpec("af_jam_dzuhur", AutoFillActivityType.JAMAAH, "Shalat Dzuhur", "Jamaah Masjid Utama", 12, 0, 12, 30),
        DailyActivitySpec("af_jam_ashar", AutoFillActivityType.JAMAAH, "Shalat Ashar", "Jamaah Masjid Utama", 15, 45, 16, 15),
        DailyActivitySpec("af_mad_2", AutoFillActivityType.MADIN, "Waktu 2 (Ashar)", "Kitab Al-Jurumiyyah / Nahwu Shorof", 16, 0, 17, 0, sessionId = "ses_02"),
        DailyActivitySpec("af_jam_maghrib", AutoFillActivityType.JAMAAH, "Shalat Maghrib", "Jamaah Masjid Utama", 17, 45, 18, 15),
        DailyActivitySpec("af_mad_3", AutoFillActivityType.MADIN, "Waktu 3 (Bakda Maghrib Sorogan)", "Sorogan Al-Qur'an & Tajwid Rutin", 18, 0, 19, 0, sessionId = "ses_03"),
        DailyActivitySpec("af_jam_isya", AutoFillActivityType.JAMAAH, "Shalat Isya'", "Jamaah Masjid Utama", 19, 50, 20, 20),
        DailyActivitySpec("af_keg_pengajian", AutoFillActivityType.KEGIATAN, "Pengajian Rutin / Simaan", "Pengajian & Simaan Al-Qur'an", 19, 45, 21, 0),
        DailyActivitySpec("af_mad_4", AutoFillActivityType.MADIN, "Waktu 4 (Isya')", "Kitab Ta'lim Muta'allim / Aqidatul Awam", 20, 0, 21, 30, sessionId = "ses_04"),
        DailyActivitySpec("af_keg_kajian", AutoFillActivityType.KEGIATAN, "Kajian Kitab Malam", "Muthala'ah & Takror Malam", 20, 30, 21, 30),
        DailyActivitySpec("af_keg_asrama", AutoFillActivityType.KEGIATAN, "Absen Malam", "Kontrol Malam Kamar Santri Putra/Putri", 21, 0, 22, 0)
    )

    private fun resolveTargetOfficersForActivities(types: Set<AutoFillActivityType>): List<String> {
        val officers = mutableListOf<String>()
        val users = core._managedUsers.value

        if (AutoFillActivityType.JAMAAH in types) {
            val officerUser = users.find { it.role == UserRole.STUDENT_OFFICER }
            val name = officerUser?.name ?: "Ust. Ridwan Kamil"
            officers.add("Pengurus Keamanan & Jamaah ($name)")
        }
        if (AutoFillActivityType.MADIN in types) {
            val teacherUser = users.find { it.role == UserRole.TEACHER }
            val name = teacherUser?.name ?: "Ust. H. Ahmad Fauzi, Lc."
            officers.add("Pengurus Madin & Asatidz ($name)")
        }
        if (AutoFillActivityType.KEGIATAN in types) {
            val adminUser = users.find { it.role == UserRole.ADMIN }
            val name = adminUser?.name ?: "Hj. Nurul Hidayah, M.Pd."
            officers.add("Pengurus Asrama & Kesantrian ($name)")
        }
        if (officers.isEmpty()) {
            officers.add("Pengurus Piket & Keamanan Pesantren")
        }
        return officers
    }

    fun recordWorkManagerCheckResult(
        filledSessionsCount: Int,
        triggerSource: String = "WorkManager Periodik (Setiap 2 Jam)",
        customMessage: String? = null
    ) {
        val timeFmt = SimpleDateFormat("HH:mm 'WIB'", Locale.getDefault())
        val nowCal = Calendar.getInstance()
        val nowStr = timeFmt.format(nowCal.time)
        nowCal.add(Calendar.HOUR_OF_DAY, 2)
        val nextStr = timeFmt.format(nowCal.time)

        val current = _autoFillWorkManagerStatus.value
        val summaryMsg = customMessage ?: if (filledSessionsCount > 0) {
            "WorkManager mengisi otomatis $filledSessionsCount kegiatan & mengirim notifikasi ringkasan ke pengurus."
        } else {
            "Pemeriksaan selesai ($nowStr): Semua kegiatan yang jatuh tempo sudah terabsen."
        }

        _autoFillWorkManagerStatus.value = current.copy(
            isScheduled = _isAutoFillAttendanceEnabled.value,
            intervalHours = 2,
            lastCheckedAt = nowStr,
            nextScheduledAt = "$nextStr (+2 Jam)",
            totalRunsCount = current.totalRunsCount + 1,
            totalAutoFilledSessionsCount = current.totalAutoFilledSessionsCount + filledSessionsCount,
            lastRunResultSummary = summaryMsg
        )
    }

    fun executeAutoFillOverdueAttendanceWithSummary(
        forceAllToday: Boolean = false,
        triggerSource: String = "WorkManager Periodik (Setiap 2 Jam)"
    ): AutoFillAttendanceSummaryEvent? {
        val todayStr = AttendanceTimeWindowHelper.formatDateShort()
        val nowTimeStr = AttendanceTimeWindowHelper.formatCurrentWibTime()
        val nowMinutes = AttendanceTimeWindowHelper.currentMinutesOfDay()
        val specs = getAllDailyActivitySpecs()
        val currentStudents = core._students.value

        val newAttendanceRecords = mutableListOf<AttendanceRecord>()
        val newMadinRecords = mutableListOf<MadinAttendanceRecord>()
        val filledActivityNames = mutableListOf<String>()
        val filledTypes = linkedSetOf<AutoFillActivityType>()

        var hadirPerSession = 0
        var sakitPerSession = 0
        var izinPerSession = 0

        if (currentStudents.isNotEmpty()) {
            currentStudents.forEach { st ->
                when (resolveAutoFillStudentStatus(st)) {
                    AttendanceStatus.SAKIT -> sakitPerSession++
                    AttendanceStatus.IZIN -> izinPerSession++
                    else -> hadirPerSession++
                }
            }
        }

        val windowMinutes = _attendanceWindowSettings.value.clampedDurationMinutes
        if (currentStudents.isNotEmpty() && (_isAutoFillAttendanceEnabled.value || forceAllToday)) {
            specs.forEach { spec ->
                val endMinutes = spec.endHour * 60 + spec.endMinute
                val deadlineMinutes = endMinutes + windowMinutes
                val isOverdue2Hours = nowMinutes >= deadlineMinutes

                if (forceAllToday || isOverdue2Hours) {
                    when (spec.type) {
                        AutoFillActivityType.JAMAAH, AutoFillActivityType.KEGIATAN -> {
                            val specSessionKey = canonicalAttendanceSessionKey(spec.title)
                            val recordedStudentIds = _attendanceRecords.value
                                .filter { rec ->
                                    AttendanceTimeWindowHelper.isSameDate(rec.date, todayStr) &&
                                        canonicalAttendanceSessionKey(rec.sessionName) == specSessionKey
                                }
                                .map { it.studentId }
                                .toSet()
                            val missingStudents = currentStudents.filterNot { it.id in recordedStudentIds }
                            if (missingStudents.isNotEmpty()) {
                                val generated = missingStudents.map { st ->
                                    val permanentStatus = _permanentAttendanceStatuses.value[permanentAttendanceStatusKey(st.id, spec.title)]
                                    val resolvedStatus = permanentStatus ?: resolveAutoFillStudentStatus(st)
                                    AttendanceRecord(
                                        id = buildPermanentAttendanceId(st.id, spec.title, todayStr),
                                        studentId = st.id,
                                        studentName = st.fullName,
                                        sessionName = spec.title,
                                        status = resolvedStatus,
                                        date = todayStr,
                                        notes = if (permanentStatus != null) "Status Permanen Santri" else "Auto Fill"
                                    )
                                }
                                newAttendanceRecords.addAll(generated)
                                filledActivityNames.add("${spec.title} (${spec.type.label})")
                                filledTypes.add(spec.type)
                            }
                        }
                        AutoFillActivityType.MADIN -> {
                            val recordedStudentIds = _madinAttendanceRecords.value
                                .filter { rec ->
                                    AttendanceTimeWindowHelper.isSameDate(rec.date, todayStr) &&
                                        (rec.sessionId.equals(spec.sessionId, ignoreCase = true) || rec.sessionName.equals(spec.title, ignoreCase = true))
                                }
                                .map { it.studentId }
                                .toSet()
                            val missingStudents = currentStudents.filterNot { it.id in recordedStudentIds }
                            if (missingStudents.isNotEmpty()) {
                                val madinSes = academicDormRepo._madinSessions.value.find { it.id == spec.sessionId }
                                val generated = missingStudents.map { st ->
                                    val resolvedClass = st.className.ifBlank { "Kelas 1 Ula" }
                                    val permanentStatus = _permanentMadinStatuses.value[permanentMadinStatusKey(st.id, resolvedClass, spec.sessionId)]
                                    val resolvedStatus = permanentStatus ?: resolveAutoFillStudentStatus(st)
                                    MadinAttendanceRecord(
                                        id = buildPermanentMadinAttendanceId(st.id, resolvedClass, spec.sessionId, todayStr),
                                        studentId = st.id,
                                        studentName = st.fullName,
                                        className = resolvedClass,
                                        sessionId = spec.sessionId,
                                        sessionName = madinSes?.sessionName ?: spec.title,
                                        timeRange = madinSes?.timeRange ?: String.format(Locale.ROOT, "%02d:%02d WIB", spec.startHour, spec.startMinute),
                                        kitabTitle = madinSes?.kitabTitle ?: spec.subtitle,
                                        teacherName = madinSes?.teacherName ?: "Dewan Asatidz Madin",
                                        status = resolvedStatus,
                                        date = todayStr,
                                        notes = if (permanentStatus != null) "Status Permanen Santri" else "Auto Fill"
                                    )
                                }
                                newMadinRecords.addAll(generated)
                                filledActivityNames.add("${spec.title} (${spec.type.label})")
                                filledTypes.add(spec.type)
                            }
                        }
                    }
                }
            }

            if (newAttendanceRecords.isNotEmpty()) {
                val incomingIds = newAttendanceRecords.map { it.id }.toSet()
                _attendanceRecords.value = newAttendanceRecords + _attendanceRecords.value.filterNot { it.id in incomingIds }
                persistAttendanceToRoom(newAttendanceRecords)
                syncAttendanceBatchToCloud(newAttendanceRecords)
            }
            if (newMadinRecords.isNotEmpty()) {
                val incomingIds = newMadinRecords.map { it.id }.toSet()
                _madinAttendanceRecords.value = newMadinRecords + _madinAttendanceRecords.value.filterNot { it.id in incomingIds }
                savePermanentAttendanceToLocal()
                syncMadinAttendanceBatchToCloud(newMadinRecords)
            }
        }

        refreshAutoFillActivityStatuses()
        recordWorkManagerCheckResult(
            filledSessionsCount = filledActivityNames.size,
            triggerSource = triggerSource
        )

        if (filledActivityNames.isEmpty()) {
            return null
        }

        val targetOfficers = resolveTargetOfficersForActivities(filledTypes)
        val summaryEvent = AutoFillAttendanceSummaryEvent(
            id = "af_sum_${System.currentTimeMillis()}",
            timestamp = "$nowTimeStr, $todayStr",
            date = todayStr,
            filledActivities = filledActivityNames,
            filledActivityTypes = filledTypes.toList(),
            targetOfficers = targetOfficers,
            totalStudentsPerSession = currentStudents.size,
            hadirCountPerSession = hadirPerSession,
            sakitCountPerSession = sakitPerSession,
            izinCountPerSession = izinPerSession,
            triggerSource = triggerSource
        )

        _autoFillSummaryHistory.value = (listOf(summaryEvent) + _autoFillSummaryHistory.value).take(15)

        core.addAuditLog(
            actor = "WorkManager NISWA (2 Jam)",
            role = "Auto-Fill & Notifikasi Pengurus",
            actionType = "AUTO_FILL_ATTENDANCE_2H",
            description = "Mengisi otomatis ${filledActivityNames.size} kegiatan (${filledActivityNames.joinToString()}) dengan status default Hadir ($hadirPerSession Hadir, $sakitPerSession Sakit, $izinPerSession Izin) & mengirim notifikasi ringkasan ke: ${targetOfficers.joinToString()}."
        )
        core.triggerAutoSyncSnapshot("Auto-fill otomatis ${filledActivityNames.size} kegiatan (> 2 jam)")

        return summaryEvent
    }

    /**
     * Memastikan seluruh kegiatan hari ini yang belum diabsen pengurus otomatis terisi
     * status HADIR (sampai pengurus mengabsen/mengubahnya secara manual).
     * Tidak pernah menimpa absensi yang sudah dicatat hari ini oleh pengurus.
     */
    fun ensureTodayDefaultHadirAttendance(
        triggerSource: String = "Otomatis Hadir Hari Ini"
    ): Int {
        val currentStudents = core._students.value
        if (currentStudents.isEmpty()) {
            refreshAutoFillActivityStatuses()
            return 0
        }

        val todayStr = AttendanceTimeWindowHelper.formatDateShort()
        val specs = getAllDailyActivitySpecs()
        val newAttendanceRecords = mutableListOf<AttendanceRecord>()
        val newMadinRecords = mutableListOf<MadinAttendanceRecord>()
        var filledActivitiesCount = 0

        // Index hari ini sekali saja (O(N)) agar tidak memindai seluruh riwayat berulang kali per kegiatan
        val todayAttStudentIdsBySession = HashMap<String, MutableSet<String>>(16)
        for (rec in _attendanceRecords.value) {
            if (AttendanceTimeWindowHelper.isSameDate(rec.date, todayStr)) {
                val key = canonicalAttendanceSessionKey(rec.sessionName)
                todayAttStudentIdsBySession.getOrPut(key) { HashSet() }.add(rec.studentId)
            }
        }
        val todayMadinBySessionId = HashMap<String, MutableSet<String>>(8)
        val todayMadinBySessionName = HashMap<String, MutableSet<String>>(8)
        for (rec in _madinAttendanceRecords.value) {
            if (AttendanceTimeWindowHelper.isSameDate(rec.date, todayStr)) {
                todayMadinBySessionId.getOrPut(rec.sessionId.lowercase(Locale.ROOT)) { HashSet() }.add(rec.studentId)
                todayMadinBySessionName.getOrPut(rec.sessionName.lowercase(Locale.ROOT)) { HashSet() }.add(rec.studentId)
            }
        }
        val madinSessionsById = academicDormRepo._madinSessions.value.associateBy { it.id }

        specs.forEach { spec ->
            when (spec.type) {
                AutoFillActivityType.JAMAAH, AutoFillActivityType.KEGIATAN -> {
                    val specSessionKey = canonicalAttendanceSessionKey(spec.title)
                    val recordedStudentIds = todayAttStudentIdsBySession[specSessionKey].orEmpty()
                    val missingStudents = currentStudents.filterNot { it.id in recordedStudentIds }
                    if (missingStudents.isNotEmpty()) {
                        val generated = missingStudents.map { st ->
                            AttendanceRecord(
                                id = buildPermanentAttendanceId(st.id, spec.title, todayStr),
                                studentId = st.id,
                                studentName = st.fullName,
                                sessionName = spec.title,
                                status = AttendanceStatus.HADIR,
                                date = todayStr,
                                notes = "Otomatis Hadir (Menunggu Pengurus)"
                            )
                        }
                        newAttendanceRecords.addAll(generated)
                        filledActivitiesCount++
                    }
                }
                AutoFillActivityType.MADIN -> {
                    val byId = todayMadinBySessionId[spec.sessionId.lowercase(Locale.ROOT)]
                    val byName = todayMadinBySessionName[spec.title.lowercase(Locale.ROOT)]
                    val missingStudents = currentStudents.filterNot { st ->
                        (byId != null && st.id in byId) || (byName != null && st.id in byName)
                    }
                    if (missingStudents.isNotEmpty()) {
                        val madinSes = madinSessionsById[spec.sessionId]
                        val formattedRange = madinSes?.timeRange ?: String.format(
                            Locale.ROOT,
                            "%02d:%02d - %02d:%02d WIB",
                            spec.startHour,
                            spec.startMinute,
                            spec.endHour,
                            spec.endMinute
                        )
                        val generated = missingStudents.map { st ->
                            val resolvedClass = st.className.ifBlank { "Kelas 1 Ula" }
                            MadinAttendanceRecord(
                                id = buildPermanentMadinAttendanceId(st.id, resolvedClass, spec.sessionId, todayStr),
                                studentId = st.id,
                                studentName = st.fullName,
                                className = resolvedClass,
                                sessionId = spec.sessionId,
                                sessionName = madinSes?.sessionName ?: spec.title,
                                timeRange = formattedRange,
                                kitabTitle = madinSes?.kitabTitle ?: spec.subtitle,
                                teacherName = madinSes?.teacherName ?: "Dewan Asatidz Madin",
                                status = AttendanceStatus.HADIR,
                                date = todayStr,
                                notes = "Otomatis Hadir (Menunggu Pengurus)"
                            )
                        }
                        newMadinRecords.addAll(generated)
                        filledActivitiesCount++
                    }
                }
            }
        }

        if (newAttendanceRecords.isNotEmpty()) {
            val incomingIds = newAttendanceRecords.mapTo(HashSet(newAttendanceRecords.size)) { it.id }
            _attendanceRecords.value = newAttendanceRecords + _attendanceRecords.value.filterNot { it.id in incomingIds }
            persistAttendanceToRoom(newAttendanceRecords)
            syncAttendanceBatchToCloud(newAttendanceRecords)
        }
        if (newMadinRecords.isNotEmpty()) {
            val incomingIds = newMadinRecords.mapTo(HashSet(newMadinRecords.size)) { it.id }
            _madinAttendanceRecords.value = newMadinRecords + _madinAttendanceRecords.value.filterNot { it.id in incomingIds }
            savePermanentAttendanceToLocal()
            syncMadinAttendanceBatchToCloud(newMadinRecords)
        }
        refreshAutoFillActivityStatuses()
        return filledActivitiesCount
    }

    fun getOverdueUnrecordedActivities(forceAllToday: Boolean = false): List<String> {
        val todayStr = AttendanceTimeWindowHelper.formatDateShort()
        val nowMinutes = AttendanceTimeWindowHelper.currentMinutesOfDay()
        val specs = getAllDailyActivitySpecs()

        val overdueList = mutableListOf<String>()

        val windowMinutes = _attendanceWindowSettings.value.clampedDurationMinutes
        specs.forEach { spec ->
            val endMinutes = spec.endHour * 60 + spec.endMinute
            val deadlineMinutes = endMinutes + windowMinutes
            val isOverdue2Hours = nowMinutes >= deadlineMinutes

            if (forceAllToday || isOverdue2Hours) {
                when (spec.type) {
                    AutoFillActivityType.JAMAAH, AutoFillActivityType.KEGIATAN -> {
                        val specKey = canonicalAttendanceSessionKey(spec.title)
                        val alreadyRecordedByOfficer = _attendanceRecords.value.any { rec ->
                            AttendanceTimeWindowHelper.isSameDate(rec.date, todayStr) &&
                                canonicalAttendanceSessionKey(rec.sessionName) == specKey &&
                                !isAutoFillNote(rec.notes)
                        }
                        if (!alreadyRecordedByOfficer) {
                            overdueList.add("${spec.title} (${spec.type.label})")
                        }
                    }
                    AutoFillActivityType.MADIN -> {
                        val alreadyRecordedByOfficer = _madinAttendanceRecords.value.any { rec ->
                            AttendanceTimeWindowHelper.isSameDate(rec.date, todayStr) &&
                                (rec.sessionId.equals(spec.sessionId, ignoreCase = true) || rec.sessionName.equals(spec.title, ignoreCase = true)) &&
                                !isAutoFillNote(rec.notes)
                        }
                        if (!alreadyRecordedByOfficer) {
                            overdueList.add("${spec.title} (${spec.type.label})")
                        }
                    }
                }
            }
        }
        return overdueList
    }

    fun checkAndAutoFillOverdueAttendance(
        forceAllToday: Boolean = false,
        triggerSource: String = "Pemeriksaan Otomatis (Batas 2 Jam)"
    ): Int {
        // 1. Pastikan seluruh kegiatan hari ini yang belum diabsen otomatis terisi HADIR
        val defaultFilledCount = if (_isAutoFillAttendanceEnabled.value || forceAllToday) {
            ensureTodayDefaultHadirAttendance(triggerSource = triggerSource)
        } else {
            refreshAutoFillActivityStatuses()
            0
        }

        // 2. Periksa kegiatan yang melewati batas waktu namun belum dikonfirmasi pengurus
        val overdueActivities = getOverdueUnrecordedActivities(forceAllToday = forceAllToday)
        val overdueSignature = "${AttendanceTimeWindowHelper.formatDateShort()}|${overdueActivities.joinToString(",")}"
        if (overdueActivities.isNotEmpty()) {
            val hasChanged = forceAllToday || defaultFilledCount > 0 || overdueSignature != lastAutoFillOverdueSignature
            if (hasChanged) {
                lastAutoFillOverdueSignature = overdueSignature
                com.example.service.AutoFillAttendanceNotificationService.instance.sendEmergencyAttendanceReminderNotification(
                    context = core.appContext,
                    overdueActivities = overdueActivities,
                    triggerSource = triggerSource
                )
                recordWorkManagerCheckResult(
                    filledSessionsCount = defaultFilledCount.coerceAtLeast(overdueActivities.size),
                    triggerSource = triggerSource,
                    customMessage = "Otomatis Hadir aktif (${overdueActivities.size} kegiatan menunggu konfirmasi pengurus)."
                )
            }
        } else {
            lastAutoFillOverdueSignature = ""
        }
        return if (defaultFilledCount > 0) defaultFilledCount else overdueActivities.size
    }

    fun autoFillSingleActivity(activityId: String): Boolean {
        val spec = getAllDailyActivitySpecs().find { it.id == activityId } ?: return false
        val currentStudents = core._students.value
        if (currentStudents.isEmpty()) return false
        val todayStr = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
        val nowTimeStr = SimpleDateFormat("HH:mm 'WIB'", Locale.getDefault()).format(Date())
        val todayIdPrefix = todayStr.take(6)

        var hadirCount = 0
        var sakitCount = 0
        var izinCount = 0

        when (spec.type) {
            AutoFillActivityType.JAMAAH, AutoFillActivityType.KEGIATAN -> {
                val specSessionKey = canonicalAttendanceSessionKey(spec.title)
                val recordedStudentIds = _attendanceRecords.value
                    .filter { rec ->
                        (rec.date.equals(todayStr, ignoreCase = true) || rec.date.startsWith(todayIdPrefix, ignoreCase = true)) &&
                            canonicalAttendanceSessionKey(rec.sessionName) == specSessionKey
                    }
                    .map { it.studentId }
                    .toSet()
                val missingStudents = currentStudents.filterNot { it.id in recordedStudentIds }
                if (missingStudents.isEmpty()) return false
                val generated = missingStudents.map { st ->
                    val permanentStatus = _permanentAttendanceStatuses.value[permanentAttendanceStatusKey(st.id, spec.title)]
                    val resolved = permanentStatus ?: resolveAutoFillStudentStatus(st)
                    when (resolved) {
                        AttendanceStatus.SAKIT -> sakitCount++
                        AttendanceStatus.IZIN -> izinCount++
                        else -> hadirCount++
                    }
                    AttendanceRecord(
                        id = buildPermanentAttendanceId(st.id, spec.title, todayStr),
                        studentId = st.id,
                        studentName = st.fullName,
                        sessionName = spec.title,
                        status = resolved,
                        date = todayStr,
                        notes = if (permanentStatus != null) "Status Permanen Santri" else "Auto Fill"
                    )
                }
                val incomingIds = generated.map { it.id }.toSet()
                _attendanceRecords.value = generated + _attendanceRecords.value.filterNot { it.id in incomingIds }
                persistAttendanceToRoom(generated)
                syncAttendanceBatchToCloud(generated)
            }
            AutoFillActivityType.MADIN -> {
                val recordedStudentIds = _madinAttendanceRecords.value
                    .filter { rec ->
                        (rec.date.equals(todayStr, ignoreCase = true) || rec.date.startsWith(todayIdPrefix, ignoreCase = true)) &&
                            (rec.sessionId == spec.sessionId || rec.sessionName.equals(spec.title, ignoreCase = true))
                    }
                    .map { it.studentId }
                    .toSet()
                val missingStudents = currentStudents.filterNot { it.id in recordedStudentIds }
                if (missingStudents.isEmpty()) return false
                val madinSes = academicDormRepo._madinSessions.value.find { it.id == spec.sessionId }
                val generated = missingStudents.map { st ->
                    val resolvedClass = st.className.ifBlank { "Kelas 1 Ula" }
                    val permanentStatus = _permanentMadinStatuses.value[permanentMadinStatusKey(st.id, resolvedClass, spec.sessionId)]
                    val resolved = permanentStatus ?: resolveAutoFillStudentStatus(st)
                    when (resolved) {
                        AttendanceStatus.SAKIT -> sakitCount++
                        AttendanceStatus.IZIN -> izinCount++
                        else -> hadirCount++
                    }
                    MadinAttendanceRecord(
                        id = buildPermanentMadinAttendanceId(st.id, resolvedClass, spec.sessionId, todayStr),
                        studentId = st.id,
                        studentName = st.fullName,
                        className = resolvedClass,
                        sessionId = spec.sessionId,
                        sessionName = madinSes?.sessionName ?: spec.title,
                        timeRange = madinSes?.timeRange ?: String.format(Locale.ROOT, "%02d:%02d WIB", spec.startHour, spec.startMinute),
                        kitabTitle = madinSes?.kitabTitle ?: spec.subtitle,
                        teacherName = madinSes?.teacherName ?: "Dewan Asatidz Madin",
                        status = resolved,
                        date = todayStr,
                        notes = if (permanentStatus != null) "Status Permanen Santri" else "Auto Fill"
                    )
                }
                val incomingIds = generated.map { it.id }.toSet()
                _madinAttendanceRecords.value = generated + _madinAttendanceRecords.value.filterNot { it.id in incomingIds }
                savePermanentAttendanceToLocal()
                syncMadinAttendanceBatchToCloud(generated)
            }
        }

        val targetOfficers = resolveTargetOfficersForActivities(setOf(spec.type))
        val summaryEvent = AutoFillAttendanceSummaryEvent(
            id = "af_sum_${System.currentTimeMillis()}",
            timestamp = "$nowTimeStr, $todayStr",
            date = todayStr,
            filledActivities = listOf("${spec.title} (${spec.type.label})"),
            filledActivityTypes = listOf(spec.type),
            targetOfficers = targetOfficers,
            totalStudentsPerSession = currentStudents.size,
            hadirCountPerSession = hadirCount,
            sakitCountPerSession = sakitCount,
            izinCountPerSession = izinCount,
            triggerSource = "Auto-Fill Sesi Kegiatan"
        )
        _autoFillSummaryHistory.value = (listOf(summaryEvent) + _autoFillSummaryHistory.value).take(15)
        recordWorkManagerCheckResult(filledSessionsCount = 1, triggerSource = "Auto-Fill Sesi: ${spec.title}")
        com.example.service.AutoFillAttendanceNotificationService.instance.sendAutoFillSummaryNotification(
            context = core.appContext,
            summaryEvent = summaryEvent
        )

        core.addAuditLog(
            actor = "WorkManager NISWA (2 Jam)",
            role = "Auto-Fill Presensi 2 Jam",
            actionType = "AUTO_FILL_SINGLE",
            description = "Auto-fill presensi kegiatan ${spec.title} (${currentStudents.size} santri) & mengirim notifikasi ringkasan ke ${targetOfficers.joinToString()}."
        )
        refreshAutoFillActivityStatuses()
        core.triggerAutoSyncSnapshot("Auto-fill kegiatan: ${spec.title}")
        return true
    }

    fun refreshAutoFillActivityStatuses() {
        val todayStr = AttendanceTimeWindowHelper.formatDateShort()
        val nowMinutes = AttendanceTimeWindowHelper.currentMinutesOfDay()
        val specs = getAllDailyActivitySpecs()

        // Index sekali (O(N)) alih-alih memfilter seluruh list untuk setiap kegiatan
        val attBySession = HashMap<String, MutableList<AttendanceRecord>>(16)
        for (rec in _attendanceRecords.value) {
            if (AttendanceTimeWindowHelper.isSameDate(rec.date, todayStr)) {
                val key = canonicalAttendanceSessionKey(rec.sessionName)
                attBySession.getOrPut(key) { ArrayList() }.add(rec)
            }
        }
        val madinToday = _madinAttendanceRecords.value.filter {
            AttendanceTimeWindowHelper.isSameDate(it.date, todayStr)
        }

        val windowMinutes = _attendanceWindowSettings.value.clampedDurationMinutes
        val updatedStatuses = specs.map { spec ->
            val startMinutes = spec.startHour * 60 + spec.startMinute
            val endMinutes = spec.endHour * 60 + spec.endMinute
            val deadlineMinutes = endMinutes + windowMinutes
            val deadlineHour = (deadlineMinutes / 60) % 24
            val deadlineMinute = deadlineMinutes % 60

            val matchingRecordsNotesAndCount: Pair<Int, Boolean> = when (spec.type) {
                AutoFillActivityType.JAMAAH, AutoFillActivityType.KEGIATAN -> {
                    val specKey = canonicalAttendanceSessionKey(spec.title)
                    val recs = attBySession[specKey].orEmpty()
                    val allAutoFill = recs.isNotEmpty() && recs.all { isAutoFillNote(it.notes) }
                    Pair(recs.size, allAutoFill)
                }
                AutoFillActivityType.MADIN -> {
                    val recs = madinToday.filter { rec ->
                        rec.sessionId.equals(spec.sessionId, ignoreCase = true) ||
                            rec.sessionName.equals(spec.title, ignoreCase = true)
                    }
                    val allAutoFill = recs.isNotEmpty() && recs.all { isAutoFillNote(it.notes) }
                    Pair(recs.size, allAutoFill)
                }
            }

            val count = matchingRecordsNotesAndCount.first
            val isAutoFilledOnly = matchingRecordsNotesAndCount.second

            val status = when {
                count > 0 && !isAutoFilledOnly -> AutoFillSessionStatus.RECORDED_BY_OFFICER
                count > 0 && isAutoFilledOnly -> AutoFillSessionStatus.AUTO_FILLED
                nowMinutes < startMinutes -> AutoFillSessionStatus.UPCOMING
                else -> AutoFillSessionStatus.WAITING_WITHIN_2H
            }

            val diffMinutes = when (status) {
                AutoFillSessionStatus.WAITING_WITHIN_2H, AutoFillSessionStatus.AUTO_FILLED -> (deadlineMinutes - nowMinutes).coerceAtLeast(0)
                AutoFillSessionStatus.UPCOMING -> (startMinutes - nowMinutes).coerceAtLeast(0)
                else -> 0
            }

            ScheduledActivityAutoFillStatus(
                id = spec.id,
                activityType = spec.type,
                title = spec.title,
                subtitle = spec.subtitle,
                startHour = spec.startHour,
                startMinute = spec.startMinute,
                deadlineHour = deadlineHour,
                deadlineMinute = deadlineMinute,
                status = status,
                recordedCount = count,
                minutesRemainingOrOverdue = diffMinutes,
                sessionId = spec.sessionId,
                className = spec.className
            )
        }
        if (_autoFillActivityStatuses.value != updatedStatuses) {
            _autoFillActivityStatuses.value = updatedStatuses
        }
    }

    fun getGuardianAttendanceSummary(studentId: String): GuardianStudentAttendanceSummary {
        val student = core._students.value.find { it.id == studentId }
        val attRecords = _attendanceRecords.value.filter { it.studentId == studentId }
        val madinRecords = _madinAttendanceRecords.value.filter { it.studentId == studentId }
        val allStatuses = attRecords.map { it.status } + madinRecords.map { it.status }

        return GuardianStudentAttendanceSummary(
            studentId = studentId,
            studentName = student?.fullName ?: "Santri Al-Mustaqim",
            studentNis = student?.nis ?: "-",
            className = student?.className ?: "-",
            roomName = student?.roomName ?: "-",
            totalSessions = allStatuses.size.coerceAtLeast(1),
            presentCount = allStatuses.count { it == AttendanceStatus.HADIR },
            sickCount = allStatuses.count { it == AttendanceStatus.SAKIT },
            permitCount = allStatuses.count { it == AttendanceStatus.IZIN },
            lateCount = allStatuses.count { it == AttendanceStatus.TERLAMBAT },
            alphaCount = allStatuses.count { it == AttendanceStatus.ALPA }
        )
    }

    fun recordSchoolAttendance(records: List<SchoolAttendanceRecord>) {
        _schoolAttendanceRecords.value = records + _schoolAttendanceRecords.value
        syncSchoolAttendanceBatchToCloud(records)
        syncAutoTakziranFromSchoolRecords(records)
        val studentsById = core._students.value.associateBy { it.id }
        val recorder = core._currentUser.value
        emitStudentAttendanceNotifications(
            records.map { rec ->
                AttendanceNotificationInput(
                    studentId = rec.studentId,
                    nis = studentsById[rec.studentId]?.nis ?: "-",
                    studentName = rec.studentName,
                    sessionName = "${rec.subjectName} (${rec.className})",
                    status = rec.status,
                    date = rec.date,
                    recordedBy = recorder.name,
                    recordedByRole = recorder.role.title,
                    notes = rec.notes
                )
            }
        )
        core.addAuditLog(
            actor = core._currentUser.value.name,
            role = core._currentUser.value.role.title,
            actionType = "SCHOOL_ATTENDANCE_RECORDED",
            description = "Presensi sekolah formal disubmit (${records.size} santri) untuk mata pelajaran ${records.firstOrNull()?.subjectName ?: ""}"
        )
        core.triggerAutoSyncSnapshot("Auto-sync presensi sekolah formal (${records.size} santri)")
    }

    private fun formatRecorderLabel(): String {
        val user = core._currentUser.value
        return if (user.role.title.isNotBlank() && !user.name.contains(user.role.title, ignoreCase = true)) {
            "${user.name} (${user.role.title})"
        } else {
            user.name.ifBlank { "Pengurus Pesantren" }
        }
    }

    private fun inferDailyActivityCategory(sessionName: String): String = when {
        sessionName.contains("Shalat", ignoreCase = true) ||
            sessionName.contains("Jamaah", ignoreCase = true) ||
            sessionName.contains("Tahajud", ignoreCase = true) ||
            sessionName.contains("Dhuha", ignoreCase = true) -> DisciplineActivityCategories.IBADAH_JAMAAH
        sessionName.contains("Piket", ignoreCase = true) ||
            sessionName.contains("Ro'an", ignoreCase = true) ||
            sessionName.contains("Roan", ignoreCase = true) ||
            sessionName.contains("Kurve", ignoreCase = true) ||
            sessionName.contains("Kebersihan", ignoreCase = true) -> DisciplineActivityCategories.KEBERSIHAN_PIKET
        sessionName.contains("Madin", ignoreCase = true) ||
            sessionName.contains("Sorogan", ignoreCase = true) ||
            sessionName.contains("Kitab", ignoreCase = true) ||
            sessionName.contains("Kajian", ignoreCase = true) ||
            sessionName.contains("Halaqah", ignoreCase = true) -> DisciplineActivityCategories.MADRASAH_DINIYAH
        else -> DisciplineActivityCategories.TATA_TERTIB_UMUM
    }

    private fun inferDailyLocation(sessionName: String, category: String): String = when {
        sessionName.contains("Absen Malam", ignoreCase = true) -> "Asrama / Kamar Santri"
        category == DisciplineActivityCategories.IBADAH_JAMAAH -> "Masjid Pondok Al-Mustaqim"
        category == DisciplineActivityCategories.KEBERSIHAN_PIKET -> "Area Asrama & Lingkungan Pondok"
        category == DisciplineActivityCategories.MADRASAH_DINIYAH -> "Ruang Kelas / Aula Madin"
        else -> "Lingkungan Pondok Pesantren"
    }

    private fun inferEducativeSanction(
        status: AttendanceStatus,
        category: String,
        subjectOrKitabHint: String = ""
    ): String {
        if (status == AttendanceStatus.TERLAMBAT) {
            return "Menulis 50x Istighfar & hadir lebih awal pada sesi berikutnya"
        }
        return when (category) {
            DisciplineActivityCategories.IBADAH_JAMAAH ->
                "Membaca & menyetorkan Surat Al-Mulk di serambi masjid"
            DisciplineActivityCategories.KEBERSIHAN_PIKET ->
                "Membersihkan teras masjid & area kebersihan kamar"
            DisciplineActivityCategories.MADRASAH_DINIYAH ->
                if (subjectOrKitabHint.isNotBlank()) {
                    "Membaca & menyetorkan Surat Al-Mulk serta merangkum materi $subjectOrKitabHint"
                } else {
                    "Membaca & menyetorkan Surat Al-Mulk serta merangkum materi pelajaran"
                }
            else ->
                "Menulis 50x Istighfar & pembinaan adab bersama pengurus kamar"
        }
    }

    private fun syncAutoTakziranFromAttendanceRecords(records: List<AttendanceRecord>) {
        if (records.isEmpty()) return
        val recorderLabel = formatRecorderLabel()
        val studentsById = core._students.value.associateBy { it.id }
        records.forEach { rec ->
            if (isAutoFillNote(rec.notes)) return@forEach
            val sessionKey = canonicalAttendanceSessionKey(rec.sessionName).ifBlank { rec.id }
            if (rec.status == AttendanceStatus.ALPA || rec.status == AttendanceStatus.TERLAMBAT) {
                val category = inferDailyActivityCategory(rec.sessionName)
                val location = inferDailyLocation(rec.sessionName, category)
                val studentName = rec.studentName.ifBlank { studentsById[rec.studentId]?.fullName ?: "Santri Al-Mustaqim" }
                val timePart = SimpleDateFormat("HH:mm 'WIB'", Locale.forLanguageTag("id-ID")).format(Date())
                val incidentTime = "${rec.date} • $timePart"
                val extraNote = rec.notes.takeIf { it.isNotBlank() }?.let { " — $it" } ?: ""
                val chronology = "Tercatat ${rec.status.label} pada kegiatan ${rec.sessionName} (${rec.date})$extraNote"
                val sanction = inferEducativeSanction(rec.status, category)
                val severity = if (rec.status == AttendanceStatus.ALPA) ViolationSeverity.SEDANG else ViolationSeverity.RINGAN
                val points = if (rec.status == AttendanceStatus.ALPA) 15 else 5
                disciplineLeaveRepo.upsertAutoViolationFromAttendance(
                    studentId = rec.studentId,
                    studentName = studentName,
                    date = rec.date,
                    sessionId = sessionKey,
                    activityName = rec.sessionName.ifBlank { "Kegiatan Pondok" },
                    activityCategory = category,
                    incidentTime = incidentTime,
                    location = location,
                    chronologyNote = chronology,
                    recordedBy = recorderLabel,
                    sanctionDescription = sanction,
                    severity = severity,
                    points = points,
                    sourceAttendanceId = rec.id
                )
            } else {
                disciplineLeaveRepo.resolveAutoViolationIfAttendanceCorrected(
                    studentId = rec.studentId,
                    date = rec.date,
                    sessionId = sessionKey
                )
            }
        }
    }

    private fun syncAutoTakziranFromMadinRecords(records: List<MadinAttendanceRecord>) {
        if (records.isEmpty()) return
        val recorderLabel = formatRecorderLabel()
        val studentsById = core._students.value.associateBy { it.id }
        records.forEach { rec ->
            if (isAutoFillNote(rec.notes)) return@forEach
            val sesRaw = rec.sessionId.ifBlank { rec.sessionName }
            val sessionKey = "madin_${canonicalAttendanceSessionKey(rec.className)}_${canonicalAttendanceSessionKey(sesRaw)}"
            if (rec.status == AttendanceStatus.ALPA || rec.status == AttendanceStatus.TERLAMBAT) {
                val studentName = rec.studentName.ifBlank { studentsById[rec.studentId]?.fullName ?: "Santri Al-Mustaqim" }
                val activityTitle = if (rec.kitabTitle.isNotBlank() && !rec.sessionName.contains(rec.kitabTitle, ignoreCase = true)) {
                    "${rec.className} - ${rec.sessionName} (${rec.kitabTitle})"
                } else {
                    "${rec.className} - ${rec.sessionName.ifBlank { "Madrasah Diniyah" }}"
                }
                val timePart = rec.timeRange.takeIf { it.isNotBlank() } ?: "Jam Madin"
                val incidentTime = "${rec.date} • $timePart"
                val teacherSuffix = rec.teacherName.takeIf { it.isNotBlank() }?.let { " | Ustaz: $it" } ?: ""
                val notesSuffix = rec.notes.takeIf { it.isNotBlank() }?.let { " — $it" } ?: ""
                val chronology = "Tercatat ${rec.status.label} pada $activityTitle (${rec.date})$teacherSuffix$notesSuffix"
                val sanction = inferEducativeSanction(
                    status = rec.status,
                    category = DisciplineActivityCategories.MADRASAH_DINIYAH,
                    subjectOrKitabHint = rec.kitabTitle
                )
                val severity = if (rec.status == AttendanceStatus.ALPA) ViolationSeverity.SEDANG else ViolationSeverity.RINGAN
                val points = if (rec.status == AttendanceStatus.ALPA) 15 else 5
                disciplineLeaveRepo.upsertAutoViolationFromAttendance(
                    studentId = rec.studentId,
                    studentName = studentName,
                    date = rec.date,
                    sessionId = sessionKey,
                    activityName = activityTitle,
                    activityCategory = DisciplineActivityCategories.MADRASAH_DINIYAH,
                    incidentTime = incidentTime,
                    location = "Kelas Madin ${rec.className}".trim(),
                    chronologyNote = chronology,
                    recordedBy = recorderLabel,
                    sanctionDescription = sanction,
                    severity = severity,
                    points = points,
                    sourceAttendanceId = rec.id
                )
            } else {
                disciplineLeaveRepo.resolveAutoViolationIfAttendanceCorrected(
                    studentId = rec.studentId,
                    date = rec.date,
                    sessionId = sessionKey
                )
            }
        }
    }

    private fun syncAutoTakziranFromSchoolRecords(records: List<SchoolAttendanceRecord>) {
        if (records.isEmpty()) return
        val recorderLabel = formatRecorderLabel()
        val studentsById = core._students.value.associateBy { it.id }
        records.forEach { rec ->
            if (isAutoFillNote(rec.notes)) return@forEach
            val sessionKey = "school_${canonicalAttendanceSessionKey(rec.className)}_${canonicalAttendanceSessionKey(rec.subjectName)}_${canonicalAttendanceSessionKey(rec.periodName)}"
            if (rec.status == AttendanceStatus.ALPA || rec.status == AttendanceStatus.TERLAMBAT) {
                val studentName = rec.studentName.ifBlank { studentsById[rec.studentId]?.fullName ?: "Santri Al-Mustaqim" }
                val activityTitle = "${rec.subjectName} (${rec.className})"
                val incidentTime = "${rec.date} • ${rec.periodName.ifBlank { "Jam Pelajaran" }}"
                val teacherSuffix = rec.teacherName.takeIf { it.isNotBlank() }?.let { " | Guru: $it" } ?: ""
                val notesSuffix = rec.notes.takeIf { it.isNotBlank() }?.let { " — $it" } ?: ""
                val chronology = "Tercatat ${rec.status.label} pada pelajaran $activityTitle (${rec.date})$teacherSuffix$notesSuffix"
                val sanction = inferEducativeSanction(
                    status = rec.status,
                    category = DisciplineActivityCategories.MADRASAH_DINIYAH,
                    subjectOrKitabHint = rec.subjectName
                )
                val severity = if (rec.status == AttendanceStatus.ALPA) ViolationSeverity.SEDANG else ViolationSeverity.RINGAN
                val points = if (rec.status == AttendanceStatus.ALPA) 15 else 5
                disciplineLeaveRepo.upsertAutoViolationFromAttendance(
                    studentId = rec.studentId,
                    studentName = studentName,
                    date = rec.date,
                    sessionId = sessionKey,
                    activityName = activityTitle,
                    activityCategory = DisciplineActivityCategories.MADRASAH_DINIYAH,
                    incidentTime = incidentTime,
                    location = "Ruang Kelas ${rec.className}".trim(),
                    chronologyNote = chronology,
                    recordedBy = recorderLabel,
                    sanctionDescription = sanction,
                    severity = severity,
                    points = points,
                    sourceAttendanceId = rec.id
                )
            } else {
                disciplineLeaveRepo.resolveAutoViolationIfAttendanceCorrected(
                    studentId = rec.studentId,
                    date = rec.date,
                    sessionId = sessionKey
                )
            }
        }
    }

    private fun emitStudentAttendanceNotifications(inputs: List<AttendanceNotificationInput>) {
        if (inputs.isEmpty()) return
        StudentAttendanceNotificationService.instance.recordAttendanceNotifications(
            context = core.appContext,
            inputs = inputs,
            currentUser = core._currentUser.value
        )
    }

    // Room & Local Persistence Helpers
    internal fun persistAttendanceToRoom(
        records: List<AttendanceRecord>,
        context: Context? = core.appContext,
        isSynced: Boolean = false
    ) {
        if (records.isEmpty()) return
        val ctx = context?.applicationContext ?: core.appContext ?: return
        val now = System.currentTimeMillis()
        core.ioScope.launch {
            runCatching {
                val entities = records.map {
                    AttendanceRecordEntity.fromDomain(it, isSynced = isSynced, updatedAt = now)
                }
                AppDatabase.getDatabase(ctx).attendanceDao().upsertAll(entities)
                if (!isSynced) {
                    com.example.service.FirestoreTransactionSyncWorker.enqueueImmediateWhenOnline(ctx, "attendance_tx")
                }
            }.onFailure { e ->
                Log.w("SimpRepository", "Gagal menyimpan cadangan Room attendance_records: ${e.message}")
            }
        }
    }

    internal fun persistMissingAttendanceToRoom(
        records: List<AttendanceRecord>,
        context: Context? = core.appContext
    ) {
        if (records.isEmpty()) return
        val ctx = context?.applicationContext ?: core.appContext ?: return
        val now = System.currentTimeMillis()
        core.ioScope.launch {
            runCatching {
                val dao = AppDatabase.getDatabase(ctx).attendanceDao()
                val existingIds = dao.getAllAttendanceSync().map { it.id }.toSet()
                val missing = records.filter { it.id !in existingIds }
                if (missing.isNotEmpty()) {
                    dao.upsertAll(
                        missing.map {
                            AttendanceRecordEntity.fromDomain(it, isSynced = false, updatedAt = now)
                        }
                    )
                }
            }.onFailure { e ->
                Log.w("SimpRepository", "Gagal menyimpan missing attendance Room: ${e.message}")
            }
        }
    }

    internal fun markAttendanceSyncedInRoom(
        ids: List<String>,
        context: Context? = core.appContext
    ) {
        if (ids.isEmpty()) return
        val ctx = context?.applicationContext ?: core.appContext ?: return
        core.ioScope.launch {
            runCatching {
                AppDatabase.getDatabase(ctx).attendanceDao().markAsSynced(ids)
            }.onFailure { e ->
                Log.w("SimpRepository", "Gagal update is_synced attendance Room: ${e.message}")
            }
        }
    }

    internal fun deleteAttendanceFromRoom(id: String, context: Context? = core.appContext) {
        val ctx = context?.applicationContext ?: core.appContext ?: return
        core.ioScope.launch {
            runCatching {
                AppDatabase.getDatabase(ctx).attendanceDao().deleteById(id)
            }.onFailure { e ->
                Log.w("SimpRepository", "Gagal menghapus presensi di Room ($id): ${e.message}")
            }
        }
    }

    internal fun savePermanentAttendanceToLocal(context: Context? = core.appContext) {
        val ctx = context?.applicationContext ?: core.appContext ?: return
        runCatching {
            val prefs = openPermanentAttendancePrefs(ctx)
            val attStatusObj = JSONObject()
            _permanentAttendanceStatuses.value.forEach { (key, status) ->
                attStatusObj.put(key, status.name)
            }
            val madinStatusObj = JSONObject()
            _permanentMadinStatuses.value.forEach { (key, status) ->
                madinStatusObj.put(key, status.name)
            }
            val madinArray = JSONArray()
            _madinAttendanceRecords.value.forEach { rec ->
                madinArray.put(
                    JSONObject().apply {
                        put("id", rec.id)
                        put("studentId", rec.studentId)
                        put("studentName", rec.studentName)
                        put("className", rec.className)
                        put("sessionId", rec.sessionId)
                        put("sessionName", rec.sessionName)
                        put("timeRange", rec.timeRange)
                        put("kitabTitle", rec.kitabTitle)
                        put("teacherName", rec.teacherName)
                        put("status", rec.status.name)
                        put("date", rec.date)
                        put("notes", rec.notes)
                    }
                )
            }
            prefs.edit()
                .putString(KEY_PERMANENT_ATTENDANCE_STATUSES, attStatusObj.toString())
                .putString(KEY_PERMANENT_MADIN_STATUSES, madinStatusObj.toString())
                .putString(KEY_LOCAL_MADIN_RECORDS, madinArray.toString())
                .apply()
        }.onFailure { e ->
            Log.w("SimpRepository", "Gagal menyimpan status presensi permanen lokal: ${e.message}")
        }
    }

    internal fun clearPermanentAttendanceLocal(context: Context? = core.appContext) {
        val ctx = context?.applicationContext ?: core.appContext ?: return
        runCatching {
            openPermanentAttendancePrefs(ctx)
                .edit()
                .remove(KEY_PERMANENT_ATTENDANCE_STATUSES)
                .remove(KEY_PERMANENT_MADIN_STATUSES)
                .remove(KEY_LOCAL_MADIN_RECORDS)
                .apply()
        }.onFailure { e ->
            Log.w("SimpRepository", "Gagal menghapus status presensi permanen lokal: ${e.message}")
        }
    }

    internal fun loadPermanentAttendanceFromLocal(context: Context) {
        runCatching {
            val prefs = openPermanentAttendancePrefs(context)
            val attStatusRaw = prefs.getString(KEY_PERMANENT_ATTENDANCE_STATUSES, null)
            if (!attStatusRaw.isNullOrBlank()) {
                val obj = JSONObject(attStatusRaw)
                val loaded = _permanentAttendanceStatuses.value.toMutableMap()
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val statusName = obj.optString(k)
                    val parsed = runCatching { AttendanceStatus.valueOf(statusName) }.getOrNull()
                    if (parsed != null && k !in loaded) {
                        loaded[k] = parsed
                    }
                }
                _permanentAttendanceStatuses.value = loaded
            }

            val madinStatusRaw = prefs.getString(KEY_PERMANENT_MADIN_STATUSES, null)
            if (!madinStatusRaw.isNullOrBlank()) {
                val obj = JSONObject(madinStatusRaw)
                val loaded = _permanentMadinStatuses.value.toMutableMap()
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val statusName = obj.optString(k)
                    val parsed = runCatching { AttendanceStatus.valueOf(statusName) }.getOrNull()
                    if (parsed != null && k !in loaded) {
                        loaded[k] = parsed
                    }
                }
                _permanentMadinStatuses.value = loaded
            }

            val madinRecordsRaw = prefs.getString(KEY_LOCAL_MADIN_RECORDS, null)
            if (!madinRecordsRaw.isNullOrBlank()) {
                val arr = JSONArray(madinRecordsRaw)
                val localMadin = mutableListOf<MadinAttendanceRecord>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").ifBlank { continue }
                    val studentId = o.optString("studentId").ifBlank { continue }
                    if (id in core.legacyDemoIds || studentId in core.legacyDemoIds) continue
                    val status = runCatching { AttendanceStatus.valueOf(o.optString("status", "HADIR")) }
                        .getOrDefault(AttendanceStatus.HADIR)
                    localMadin.add(
                        MadinAttendanceRecord(
                            id = id,
                            studentId = studentId,
                            studentName = o.optString("studentName", "Santri"),
                            className = o.optString("className", "Kelas 1 Ula"),
                            sessionId = o.optString("sessionId", "ses_01"),
                            sessionName = o.optString("sessionName", "Madrasah Diniyah"),
                            timeRange = o.optString("timeRange", ""),
                            kitabTitle = o.optString("kitabTitle", ""),
                            teacherName = o.optString("teacherName", "Dewan Asatidz"),
                            status = status,
                            date = o.optString("date", ""),
                            notes = o.optString("notes", "")
                        )
                    )
                }
                if (localMadin.isNotEmpty()) {
                    val merged = LinkedHashMap<String, MadinAttendanceRecord>()
                    localMadin.forEach { rec -> merged[madinCanonicalCompositeKey(rec)] = rec }
                    _madinAttendanceRecords.value.forEach { rec -> merged[madinCanonicalCompositeKey(rec)] = rec }
                    _madinAttendanceRecords.value = merged.values.toList()
                }
            }

            if (prefs.contains(KEY_ATTENDANCE_WINDOW_MINUTES) || prefs.contains(KEY_ATTENDANCE_WINDOW_ENABLED)) {
                val loadedEnabled = prefs.getBoolean(KEY_ATTENDANCE_WINDOW_ENABLED, true)
                val loadedMinutes = AttendanceTimeWindowHelper.clampDurationMinutes(
                    prefs.getInt(KEY_ATTENDANCE_WINDOW_MINUTES, AttendanceTimeWindowHelper.MAX_DURATION_MINUTES)
                )
                val loadedOverride = prefs.getBoolean(KEY_ATTENDANCE_WINDOW_ADMIN_OVERRIDE, true)
                _attendanceWindowSettings.value = AttendanceWindowSettings(
                    isEnabled = loadedEnabled,
                    durationMinutes = loadedMinutes,
                    allowAdminOverride = loadedOverride
                )
            }
        }.onFailure { e ->
            Log.w("SimpRepository", "Gagal memuat status presensi permanen lokal: ${e.message}")
        }
    }

    private fun <T> mergeRecordsWithPrecedence(
        baseRecords: List<T>,
        incomingRecords: List<T>,
        preferIncoming: Boolean,
        keySelector: (T) -> String,
        notesSelector: (T) -> String,
        isPermSelector: (T) -> Boolean
    ): List<T> {
        val mergedByCanonical = LinkedHashMap<String, T>()
        fun insert(rec: T, overwriteExisting: Boolean) {
            val key = keySelector(rec)
            val existing = mergedByCanonical[key]
            if (existing == null) {
                mergedByCanonical[key] = rec
            } else {
                val existingIsAutoFill = isAutoFillNote(notesSelector(existing))
                val incomingIsAutoFill = isAutoFillNote(notesSelector(rec))
                val existingIsPerm = isPermSelector(existing)
                val incomingIsPerm = isPermSelector(rec)
                val shouldReplace = when {
                    existingIsAutoFill && !incomingIsAutoFill -> true
                    !existingIsAutoFill && incomingIsAutoFill -> false
                    !existingIsPerm && incomingIsPerm -> true
                    existingIsPerm && !incomingIsPerm -> false
                    else -> overwriteExisting
                }
                if (shouldReplace) {
                    mergedByCanonical[key] = rec
                }
            }
        }
        baseRecords.forEach { insert(it, overwriteExisting = false) }
        incomingRecords.forEach { insert(it, overwriteExisting = preferIncoming) }
        return mergedByCanonical.values.toList()
    }

    internal fun mergeAttendanceRecordsSafely(
        baseRecords: List<AttendanceRecord>,
        incomingRecords: List<AttendanceRecord>,
        preferIncoming: Boolean
    ): List<AttendanceRecord> = mergeRecordsWithPrecedence(
        baseRecords = baseRecords,
        incomingRecords = incomingRecords,
        preferIncoming = preferIncoming,
        keySelector = { attendanceCanonicalCompositeKey(it) },
        notesSelector = { it.notes },
        isPermSelector = { it.id.startsWith("att_perm_") }
    )

    internal fun mergeMadinAttendanceRecordsSafely(
        baseRecords: List<MadinAttendanceRecord>,
        incomingRecords: List<MadinAttendanceRecord>,
        preferIncoming: Boolean
    ): List<MadinAttendanceRecord> = mergeRecordsWithPrecedence(
        baseRecords = baseRecords,
        incomingRecords = incomingRecords,
        preferIncoming = preferIncoming,
        keySelector = { madinCanonicalCompositeKey(it) },
        notesSelector = { it.notes },
        isPermSelector = { it.id.startsWith("mda_perm_") }
    )

    internal fun clearAttendanceFromRoom(context: Context? = core.appContext) {
        val ctx = context?.applicationContext ?: core.appContext ?: return
        core.ioScope.launch {
            runCatching {
                AppDatabase.getDatabase(ctx).attendanceDao().deleteAll()
            }
        }
    }

    // Cloud Sync Helpers
    fun syncAttendanceToCloud(record: AttendanceRecord) {
        if (!core._autoSyncState.value.isAutoSyncEnabled) return
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = core.getNamedFirestore() ?: return
        val data = mapOf(
            "id" to record.id,
            "studentId" to record.studentId,
            "studentName" to record.studentName,
            "sessionName" to record.sessionName,
            "status" to record.status.name,
            "statusCode" to record.status.code,
            "statusLabel" to record.status.label,
            "date" to record.date,
            "notes" to record.notes,
            "syncedAt" to System.currentTimeMillis()
        )
        runCatching {
            db.collection("attendance_records").document(record.id).set(data, SetOptions.merge())
                .addOnSuccessListener { markAttendanceSyncedInRoom(listOf(record.id)) }
            if (record.sessionName.contains("Shalat", ignoreCase = true) || record.sessionName.contains("Jamaah", ignoreCase = true)) {
                db.collection("jamaah_attendance").document(record.id).set(data, SetOptions.merge())
            }
        }
    }

    fun syncAttendanceBatchToCloud(records: List<AttendanceRecord>, onComplete: (Boolean) -> Unit = {}) {
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) {
            onComplete(true)
            return
        }
        val db = core.getNamedFirestore() ?: run {
            onComplete(false)
            return
        }
        try {
            val batch = db.batch()
            records.forEach { record ->
                val docRef = db.collection("attendance_records").document(record.id)
                val data = mapOf(
                    "id" to record.id,
                    "studentId" to record.studentId,
                    "studentName" to record.studentName,
                    "sessionName" to record.sessionName,
                    "status" to record.status.name,
                    "statusCode" to record.status.code,
                    "statusLabel" to record.status.label,
                    "date" to record.date,
                    "notes" to record.notes,
                    "syncedAt" to System.currentTimeMillis()
                )
                batch.set(docRef, data, SetOptions.merge())
                if (record.sessionName.contains("Shalat", ignoreCase = true) || record.sessionName.contains("Jamaah", ignoreCase = true)) {
                    val jamaahDocRef = db.collection("jamaah_attendance").document(record.id)
                    batch.set(jamaahDocRef, data, SetOptions.merge())
                }
            }
            batch.commit()
                .addOnSuccessListener {
                    markAttendanceSyncedInRoom(records.map { it.id })
                    onComplete(true)
                }
                .addOnFailureListener { onComplete(false) }
        } catch (_: Exception) {
            onComplete(false)
        }
    }

    fun syncMadinAttendanceBatchToCloud(records: List<MadinAttendanceRecord>, onComplete: (Boolean) -> Unit = {}) {
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) {
            onComplete(true)
            return
        }
        val db = core.getNamedFirestore() ?: run {
            onComplete(false)
            return
        }
        try {
            val batch = db.batch()
            records.forEach { record ->
                val docRef = db.collection("madin_attendance").document(record.id)
                val data = mapOf(
                    "id" to record.id,
                    "studentId" to record.studentId,
                    "studentName" to record.studentName,
                    "className" to record.className,
                    "sessionId" to record.sessionId,
                    "sessionName" to record.sessionName,
                    "timeRange" to record.timeRange,
                    "kitabTitle" to record.kitabTitle,
                    "teacherName" to record.teacherName,
                    "status" to record.status.name,
                    "statusCode" to record.status.code,
                    "statusLabel" to record.status.label,
                    "date" to record.date,
                    "notes" to record.notes,
                    "syncedAt" to System.currentTimeMillis()
                )
                batch.set(docRef, data, SetOptions.merge())
            }
            batch.commit()
                .addOnSuccessListener { onComplete(true) }
                .addOnFailureListener { onComplete(false) }
        } catch (_: Exception) {
            onComplete(false)
        }
    }

    private fun permanentStateDocId(prefix: String, key: String): String =
        "${prefix}_${key.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").trim('_')}"

    private fun buildPermanentStatePayload(
        kind: String,
        key: String,
        studentId: String,
        status: AttendanceStatus,
        now: Long,
        extraFields: Map<String, Any>
    ): Map<String, Any> = buildMap {
        put("kind", kind)
        put("key", key)
        put("studentId", studentId)
        putAll(extraFields)
        put("status", status.name)
        put("updatedBy", core._currentUser.value.name)
        put("updatedRole", core._currentUser.value.role.name)
        put("updatedAt", now)
    }

    private fun syncPermanentStateDoc(docId: String, payload: Map<String, Any>) {
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = core.getNamedFirestore() ?: return
        runCatching {
            db.collection("permanent_attendance_states")
                .document(docId)
                .set(payload, SetOptions.merge())
        }
    }

    private fun syncPermanentStateBatch(entries: List<Pair<String, Map<String, Any>>>) {
        if (entries.isEmpty()) return
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = core.getNamedFirestore() ?: return
        runCatching {
            val batch = db.batch()
            val col = db.collection("permanent_attendance_states")
            entries.forEach { (docId, payload) ->
                batch.set(col.document(docId), payload, SetOptions.merge())
            }
            batch.commit()
        }
    }

    private fun syncPermanentAttendanceStatusToCloud(
        key: String,
        studentId: String,
        sessionName: String,
        status: AttendanceStatus
    ) = syncPermanentStateDoc(
        docId = permanentStateDocId("att", key),
        payload = buildPermanentStatePayload(
            kind = "attendance",
            key = key,
            studentId = studentId,
            status = status,
            now = System.currentTimeMillis(),
            extraFields = mapOf("sessionName" to sessionName)
        )
    )

    private fun syncPermanentAttendanceStatusesBatchToCloud(records: List<AttendanceRecord>) {
        val now = System.currentTimeMillis()
        val entries = records.filterNot { isAutoFillNote(it.notes) }.map { rec ->
            val key = permanentAttendanceStatusKey(rec.studentId, rec.sessionName)
            permanentStateDocId("att", key) to buildPermanentStatePayload(
                kind = "attendance",
                key = key,
                studentId = rec.studentId,
                status = rec.status,
                now = now,
                extraFields = mapOf("sessionName" to rec.sessionName)
            )
        }
        syncPermanentStateBatch(entries)
    }

    private fun syncPermanentMadinStatusToCloud(
        key: String,
        studentId: String,
        className: String,
        sessionId: String,
        status: AttendanceStatus
    ) = syncPermanentStateDoc(
        docId = permanentStateDocId("madin", key),
        payload = buildPermanentStatePayload(
            kind = "madin",
            key = key,
            studentId = studentId,
            status = status,
            now = System.currentTimeMillis(),
            extraFields = mapOf("className" to className, "sessionId" to sessionId)
        )
    )

    private fun syncPermanentMadinStatusesBatchToCloud(records: List<MadinAttendanceRecord>) {
        val now = System.currentTimeMillis()
        val entries = records.filterNot { isAutoFillNote(it.notes) }.map { rec ->
            val key = permanentMadinStatusKey(rec.studentId, rec.className, rec.sessionId)
            permanentStateDocId("madin", key) to buildPermanentStatePayload(
                kind = "madin",
                key = key,
                studentId = rec.studentId,
                status = rec.status,
                now = now,
                extraFields = mapOf("className" to rec.className, "sessionId" to rec.sessionId)
            )
        }
        syncPermanentStateBatch(entries)
    }

    fun syncSchoolAttendanceBatchToCloud(records: List<SchoolAttendanceRecord>, onComplete: (Boolean) -> Unit = {}) {
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) {
            onComplete(true)
            return
        }
        val db = core.getNamedFirestore() ?: run {
            onComplete(false)
            return
        }
        try {
            val batch = db.batch()
            records.forEach { record ->
                val docRef = db.collection("school_attendance").document(record.id)
                val data = mapOf(
                    "id" to record.id,
                    "studentId" to record.studentId,
                    "studentName" to record.studentName,
                    "className" to record.className,
                    "subjectName" to record.subjectName,
                    "periodName" to record.periodName,
                    "teacherName" to record.teacherName,
                    "status" to record.status.name,
                    "statusCode" to record.status.code,
                    "statusLabel" to record.status.label,
                    "date" to record.date,
                    "notes" to record.notes,
                    "syncedAt" to System.currentTimeMillis()
                )
                batch.set(docRef, data, SetOptions.merge())
            }
            batch.commit()
                .addOnSuccessListener { onComplete(true) }
                .addOnFailureListener { onComplete(false) }
        } catch (_: Exception) {
            onComplete(false)
        }
    }

    fun syncWeeklyAttendanceArchiveToCloud(archive: WeeklyAttendanceArchive) {
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = core.getNamedFirestore() ?: return
        runCatching {
            val summariesData = archive.studentSummaries.map { s ->
                mapOf(
                    "studentId" to s.studentId,
                    "studentName" to s.studentName,
                    "nis" to s.nis,
                    "className" to s.className,
                    "hadirCount" to s.hadirCount,
                    "izinCount" to s.izinCount,
                    "sakitCount" to s.sakitCount,
                    "terlambatCount" to s.terlambatCount,
                    "alpaCount" to s.alpaCount,
                    "weeklyScoreDeduction" to s.weeklyScoreDeduction,
                    "finalWeeklyScore" to s.finalWeeklyScore,
                    "takziranGenerated" to s.takziranGenerated,
                    "takziranDescription" to s.takziranDescription
                )
            }
            val data = mapOf(
                "id" to archive.id,
                "weekPeriodLabel" to archive.weekPeriodLabel,
                "sundayResetDate" to archive.sundayResetDate,
                "totalRecordsArchived" to archive.totalRecordsArchived,
                "totalStudentsEvaluated" to archive.totalStudentsEvaluated,
                "totalTakziranIssued" to archive.totalTakziranIssued,
                "studentSummaries" to summariesData,
                "timestamp" to archive.timestamp
            )
            db.collection("weekly_attendance_archives").document(archive.id).set(data, SetOptions.merge())
        }
    }

    internal fun pushAllToCloud() {
        _attendanceRecords.value.forEach { syncAttendanceToCloud(it) }
        if (_madinAttendanceRecords.value.isNotEmpty()) {
            syncMadinAttendanceBatchToCloud(_madinAttendanceRecords.value)
        }
    }

    internal fun attachListeners(
        db: FirebaseFirestore,
        activeListeners: MutableList<ListenerRegistration>
    ) {
        val activeUser = core._currentUser.value
        val isPersonalScope = core.isPersonalScopeFirestoreQuery()
        val linkedStudentId = activeUser.linkedStudentId?.takeIf { it.isNotBlank() }

        // Real-time listener for Daily Attendance collection (scoped by studentId for Guardian/Student)
        val attendanceQuery = if (isPersonalScope) {
            linkedStudentId?.let { db.collection("attendance_records").whereEqualTo("studentId", it) }
        } else {
            db.collection("attendance_records")
        }
        attendanceQuery?.addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                core.reportCloudPendingWrites(snapshot.metadata.hasPendingWrites())
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val remoteAttendance = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    if (id in core.legacyDemoIds) return@mapNotNull null
                    val studentId = doc.getString("studentId") ?: return@mapNotNull null
                    if (studentId in core.legacyDemoIds) return@mapNotNull null
                    val studentName = doc.getString("studentName") ?: "Santri"
                    val sessionName = doc.getString("sessionName") ?: "Halaqah Al-Qur'an Pagi"
                    val statusStr = doc.getString("status") ?: "HADIR"
                    val status = runCatching { AttendanceStatus.valueOf(statusStr) }.getOrDefault(AttendanceStatus.HADIR)
                    val date = doc.getString("date") ?: ""
                    val notes = doc.getString("notes") ?: ""
                    AttendanceRecord(
                        id = id,
                        studentId = studentId,
                        studentName = studentName,
                        sessionName = sessionName,
                        status = status,
                        date = date,
                        notes = notes
                    )
                }
                if (remoteAttendance.isNotEmpty() || isAuthoritative) {
                    val latestAttendance = remoteAttendance.distinctBy { it.id }
                    _attendanceRecords.value = latestAttendance
                    val rebuiltPerm = linkedMapOf<String, AttendanceStatus>()
                    latestAttendance.forEach { rec ->
                        if (!isAutoFillNote(rec.notes)) {
                            val permKey = permanentAttendanceStatusKey(rec.studentId, rec.sessionName)
                            rebuiltPerm[permKey] = rec.status
                        }
                    }
                    _permanentAttendanceStatuses.value = rebuiltPerm
                    savePermanentAttendanceToLocal()
                    core.getOrCreateFirestoreSimpRepo(core.appContext)?.let { repo ->
                        core.ioScope.launch {
                            repo.reconcileRemoteAttendanceToRoom(
                                remoteRecords = latestAttendance,
                                pruneDeletedSynced = !isPersonalScope && isAuthoritative
                            )
                        }
                    } ?: persistMissingAttendanceToRoom(latestAttendance)
                    core.refreshAutoSyncMetrics("Sinkronisasi real-time presensi terakhir dari Cloud (${_attendanceRecords.value.size} data)")
                }
            } catch (e: Exception) {
                Log.w("AttendanceRepository", "Attendance snapshot parse error", e)
            }
        }?.let { activeListeners.add(it) }

        // Real-time listener for Permanent Attendance Statuses (scoped by studentId for Guardian/Student)
        val permAttendanceQuery = if (isPersonalScope) {
            linkedStudentId?.let { db.collection("permanent_attendance_states").whereEqualTo("studentId", it) }
        } else {
            db.collection("permanent_attendance_states")
        }
        permAttendanceQuery?.addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val latestAtt = linkedMapOf<String, AttendanceStatus>()
                val latestMadin = linkedMapOf<String, AttendanceStatus>()
                snapshot.documents.forEach { doc ->
                    val kind = doc.getString("kind") ?: "attendance"
                    val key = doc.getString("key") ?: return@forEach
                    val statusStr = doc.getString("status") ?: return@forEach
                    val status = runCatching { AttendanceStatus.valueOf(statusStr) }.getOrNull() ?: return@forEach
                    if (kind == "madin") {
                        latestMadin[key] = status
                    } else {
                        latestAtt[key] = status
                    }
                }
                if (latestAtt.isNotEmpty() || isAuthoritative) {
                    _permanentAttendanceStatuses.value = latestAtt
                }
                if (latestMadin.isNotEmpty() || isAuthoritative) {
                    _permanentMadinStatuses.value = latestMadin
                }
                savePermanentAttendanceToLocal()
            } catch (e: Exception) {
                Log.w("AttendanceRepository", "Permanent attendance snapshot parse error", e)
            }
        }?.let { activeListeners.add(it) }

        // Real-time Madin Attendance Listener (scoped by studentId for Guardian/Student)
        val madinQuery = if (isPersonalScope) {
            linkedStudentId?.let { db.collection("madin_attendance").whereEqualTo("studentId", it) }
        } else {
            db.collection("madin_attendance")
        }
        madinQuery?.addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val remoteMadin = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    if (id in core.legacyDemoIds) return@mapNotNull null
                    val studentId = doc.getString("studentId") ?: return@mapNotNull null
                    if (studentId in core.legacyDemoIds) return@mapNotNull null
                    val statusStr = doc.getString("status") ?: "HADIR"
                    val status = runCatching { AttendanceStatus.valueOf(statusStr) }.getOrDefault(AttendanceStatus.HADIR)
                    MadinAttendanceRecord(
                        id = id,
                        studentId = studentId,
                        studentName = doc.getString("studentName") ?: "Santri",
                        className = doc.getString("className") ?: "Kelas 1 Ula",
                        sessionId = doc.getString("sessionId") ?: "ses_01",
                        sessionName = doc.getString("sessionName") ?: "Madrasah Diniyah",
                        timeRange = doc.getString("timeRange") ?: "",
                        kitabTitle = doc.getString("kitabTitle") ?: "",
                        teacherName = doc.getString("teacherName") ?: "Dewan Asatidz",
                        status = status,
                        date = doc.getString("date") ?: "",
                        notes = doc.getString("notes") ?: ""
                    )
                }
                if (remoteMadin.isNotEmpty() || isAuthoritative) {
                    val latestMadin = remoteMadin.distinctBy { it.id }
                    _madinAttendanceRecords.value = latestMadin
                    val rebuiltPerm = linkedMapOf<String, AttendanceStatus>()
                    latestMadin.forEach { rec ->
                        if (!isAutoFillNote(rec.notes)) {
                            val permKey = permanentMadinStatusKey(rec.studentId, rec.className, rec.sessionId)
                            rebuiltPerm[permKey] = rec.status
                        }
                    }
                    _permanentMadinStatuses.value = rebuiltPerm
                    savePermanentAttendanceToLocal()
                    refreshAutoFillActivityStatuses()
                    core.refreshAutoSyncMetrics("Sinkronisasi real-time presensi Madin terakhir (${_madinAttendanceRecords.value.size} data)")
                }
            } catch (e: Exception) {
                Log.w("AttendanceRepository", "Madin attendance snapshot parse error", e)
            }
        }?.let { activeListeners.add(it) }

        // Real-time Formal School Attendance Listener (scoped by studentId for Guardian/Student)
        val schoolQuery = if (isPersonalScope) {
            linkedStudentId?.let { db.collection("school_attendance").whereEqualTo("studentId", it) }
        } else {
            db.collection("school_attendance")
        }
        schoolQuery?.addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val remoteSchool = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    if (id in core.legacyDemoIds) return@mapNotNull null
                    val studentId = doc.getString("studentId") ?: return@mapNotNull null
                    if (studentId in core.legacyDemoIds) return@mapNotNull null
                    val statusStr = doc.getString("status") ?: "HADIR"
                    val status = runCatching { AttendanceStatus.valueOf(statusStr) }.getOrDefault(AttendanceStatus.HADIR)
                    SchoolAttendanceRecord(
                        id = id,
                        studentId = studentId,
                        studentName = doc.getString("studentName") ?: "Santri",
                        className = doc.getString("className") ?: "Kelas VII MTs A",
                        subjectName = doc.getString("subjectName") ?: "Pelajaran Umum",
                        periodName = doc.getString("periodName") ?: "",
                        teacherName = doc.getString("teacherName") ?: "Guru Sekolah",
                        status = status,
                        date = doc.getString("date") ?: "",
                        notes = doc.getString("notes") ?: ""
                    )
                }
                _schoolAttendanceRecords.value = reconcileCollectionSnapshot(
                    localItems = _schoolAttendanceRecords.value,
                    remoteItems = remoteSchool,
                    isAuthoritativeFullSnapshot = isAuthoritative,
                    idSelector = { it.id }
                )
                core.refreshAutoSyncMetrics("Sinkronisasi real-time presensi sekolah formal (${_schoolAttendanceRecords.value.size} data)")
            } catch (e: Exception) {
                Log.w("AttendanceRepository", "School attendance snapshot parse error", e)
            }
        }?.let { activeListeners.add(it) }

        // Real-time listener untuk pengaturan batas durasi waktu mengabsen kegiatan
        val windowSettingsReg = db.collection("institution_settings")
            .document("attendance_window")
            .addSnapshotListener(core.firestoreListenerExecutor) { doc, error ->
                if (error != null || doc == null || !doc.exists()) return@addSnapshotListener
                try {
                    val isEnabled = doc.getBoolean("isEnabled") ?: _attendanceWindowSettings.value.isEnabled
                    val rawMinutes = doc.getLong("durationMinutes")?.toInt()
                        ?: _attendanceWindowSettings.value.clampedDurationMinutes
                    val allowAdminOverride = doc.getBoolean("allowAdminOverride")
                        ?: _attendanceWindowSettings.value.allowAdminOverride
                    val synced = AttendanceWindowSettings(
                        isEnabled = isEnabled,
                        durationMinutes = AttendanceTimeWindowHelper.clampDurationMinutes(rawMinutes),
                        allowAdminOverride = allowAdminOverride
                    )
                    if (synced != _attendanceWindowSettings.value) {
                        _attendanceWindowSettings.value = synced
                        saveAttendanceWindowSettingsToLocal(synced)
                        refreshAutoFillActivityStatuses()
                    }
                } catch (e: Exception) {
                    Log.w("AttendanceRepository", "Attendance window settings parse error", e)
                }
            }
        activeListeners.add(windowSettingsReg)

        // Real-time listener pemberitahuan kehadiran per santri (pesantren_data/al_mustaqim/attendance_notifications)
        val attNotifCol = StudentAttendanceNotificationService.collectionRef(db)
        val attNotifQuery = if (isPersonalScope) {
            linkedStudentId?.let { attNotifCol.whereEqualTo("studentId", it) }
        } else {
            attNotifCol
        }
        attNotifQuery?.addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val remoteItems = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    val studentId = doc.getString("studentId") ?: return@mapNotNull null
                    val rawStatus = doc.getString("status") ?: "Hadir"
                    val rawCode = doc.getString("statusCode") ?: rawStatus.uppercase(Locale.ROOT)
                    StudentAttendanceNotification(
                        id = id,
                        studentId = studentId,
                        nis = doc.getString("nis") ?: "-",
                        studentName = doc.getString("studentName") ?: "Santri",
                        sessionName = doc.getString("sessionName") ?: "Kegiatan Pesantren",
                        status = rawStatus,
                        statusCode = rawCode,
                        date = doc.getString("date") ?: "",
                        timestamp = doc.getString("timestamp") ?: "",
                        recordedBy = doc.getString("recordedBy") ?: "Pengurus Pesantren",
                        recordedByRole = doc.getString("recordedByRole") ?: "Pengurus",
                        isRead = doc.getBoolean("isRead") ?: false,
                        recordedAtMillis = doc.getLong("recordedAtMillis") ?: 0L
                    )
                }
                StudentAttendanceNotificationService.instance.reconcileRemoteNotifications(
                    remoteItems = remoteItems,
                    currentUser = core._currentUser.value,
                    context = core.appContext,
                    isAuthoritativeFullSnapshot = isAuthoritative && !isPersonalScope
                )
            } catch (e: Exception) {
                Log.w("AttendanceRepository", "Attendance notification snapshot parse error", e)
            }
        }?.let { activeListeners.add(it) }
    }

    companion object {
        private const val PERMANENT_ATTENDANCE_PREFS = "simp_permanent_attendance_prefs"
        private const val KEY_PERMANENT_ATTENDANCE_STATUSES = "permanent_attendance_statuses_json"
        private const val KEY_PERMANENT_MADIN_STATUSES = "permanent_madin_statuses_json"
        private const val KEY_LOCAL_MADIN_RECORDS = "local_madin_attendance_records_json"
        private const val KEY_ATTENDANCE_WINDOW_ENABLED = "attendance_window_enabled"
        private const val KEY_ATTENDANCE_WINDOW_MINUTES = "attendance_window_duration_minutes"
        private const val KEY_ATTENDANCE_WINDOW_ADMIN_OVERRIDE = "attendance_window_admin_override"
        private const val PERMANENT_ATTENDANCE_PREFS_ENC = "simp_permanent_attendance_prefs_enc"
        private const val KEY_ATTENDANCE_PREFS_MIGRATED = "simp_permanent_attendance_prefs_migrated_v1"
        private val PERMANENT_ATTENDANCE_KEYS = listOf(
            KEY_PERMANENT_ATTENDANCE_STATUSES,
            KEY_PERMANENT_MADIN_STATUSES,
            KEY_LOCAL_MADIN_RECORDS,
            KEY_ATTENDANCE_WINDOW_ENABLED,
            KEY_ATTENDANCE_WINDOW_MINUTES,
            KEY_ATTENDANCE_WINDOW_ADMIN_OVERRIDE
        )

        /**
         * Membuka penyimpanan presensi permanen: EncryptedSharedPreferences sebagai jalur
         * utama (berisi JSON catatan madin: nama santri, kelas, guru, status, tanggal), dengan
         * fallback ke SharedPreferences biasa bila keystore tidak tersedia (mis. unit test JVM).
         * Data plaintext lama dimigrasi satu kali lalu kunci plaintext dihapus; kegagalan pada
         * langkah mana pun tidak menggagalkan pembukaan store.
         */
        internal fun openPermanentAttendancePrefs(context: Context): SharedPreferences {
            val appContext = context.applicationContext
            val encrypted = runCatching {
                val masterKey = MasterKey.Builder(appContext)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                EncryptedSharedPreferences.create(
                    appContext,
                    PERMANENT_ATTENDANCE_PREFS_ENC,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            }.getOrNull()
            if (encrypted == null) {
                return appContext.getSharedPreferences(PERMANENT_ATTENDANCE_PREFS, Context.MODE_PRIVATE)
            }
            migratePlainAttendancePrefsOnce(appContext, encrypted)
            return encrypted
        }

        private fun migratePlainAttendancePrefsOnce(appContext: Context, encrypted: SharedPreferences) {
            runCatching {
                if (encrypted.contains(KEY_ATTENDANCE_PREFS_MIGRATED)) return
                val plain = appContext.getSharedPreferences(PERMANENT_ATTENDANCE_PREFS, Context.MODE_PRIVATE)
                val editor = encrypted.edit()
                var copiedAny = false
                for (key in PERMANENT_ATTENDANCE_KEYS) {
                    if (!plain.contains(key)) continue
                    when (val value = plain.all[key]) {
                        is String -> editor.putString(key, value)
                        is Boolean -> editor.putBoolean(key, value)
                        is Int -> editor.putInt(key, value)
                        is Long -> editor.putLong(key, value)
                        is Float -> editor.putFloat(key, value)
                        is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
                        else -> null
                    }
                    copiedAny = true
                }
                editor.putBoolean(KEY_ATTENDANCE_PREFS_MIGRATED, true).apply()
                if (copiedAny) {
                    val plainEditor = plain.edit()
                    for (key in PERMANENT_ATTENDANCE_KEYS) {
                        plainEditor.remove(key)
                    }
                    plainEditor.apply()
                }
            }
        }
    }
}
