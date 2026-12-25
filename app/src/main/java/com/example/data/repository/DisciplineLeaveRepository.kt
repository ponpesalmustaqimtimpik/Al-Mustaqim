package com.example.data.repository

import android.util.Log
import com.example.data.model.*
import com.example.service.DisciplineNotification
import com.example.service.DisciplineNotificationEventType
import com.example.service.DisciplineNotificationService
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Domain repository khusus kedisiplinan, takziran, perizinan/mudik, UKS (kesehatan), dan laundry santri.
 * Tidak memiliki dependensi ke [AttendanceRepository] sehingga bebas circular dependency.
 */
class DisciplineLeaveRepository(
    private val core: SimpRepository
) {
    internal val _disciplineRecords = MutableStateFlow<List<DisciplineRecord>>(emptyList())
    val disciplineRecords: StateFlow<List<DisciplineRecord>> = _disciplineRecords.asStateFlow()

    internal val _leaveRequests = MutableStateFlow<List<LeaveRequest>>(emptyList())
    val leaveRequests: StateFlow<List<LeaveRequest>> = _leaveRequests.asStateFlow()

    // HEALTH / UKS DESK RECORDS
    internal val _healthRecords = MutableStateFlow<List<HealthRecord>>(emptyList())
    val healthRecords: StateFlow<List<HealthRecord>> = _healthRecords.asStateFlow()

    // DISCIPLINE & ACHIEVEMENTS
    internal val _disciplineViolations = MutableStateFlow<List<DisciplineViolationItem>>(emptyList())
    val disciplineViolations: StateFlow<List<DisciplineViolationItem>> = _disciplineViolations.asStateFlow()

    internal val _disciplineAchievements = MutableStateFlow<List<DisciplineAchievementItem>>(emptyList())
    val disciplineAchievements: StateFlow<List<DisciplineAchievementItem>> = _disciplineAchievements.asStateFlow()

    // TAKZIRAN & ACTIVITY SCORING MODIFIERS
    internal val _takziranList = MutableStateFlow<List<TakziranItem>>(emptyList())
    val takziranList: StateFlow<List<TakziranItem>> = _takziranList.asStateFlow()

    internal val _customScoreModifiers = MutableStateFlow<Map<String, Double>>(emptyMap())
    val customScoreModifiers: StateFlow<Map<String, Double>> = _customScoreModifiers.asStateFlow()

    // LAUNDRY TRACKER
    internal val _laundryItems = MutableStateFlow<List<LaundryItem>>(emptyList())
    val laundryItems: StateFlow<List<LaundryItem>> = _laundryItems.asStateFlow()

    // MANAJEMEN MUDIK BERSAMA & KONSULAT DAERAH
    internal val _consulateRegions = MutableStateFlow<List<ConsulateRegion>>(
        listOf(
            ConsulateRegion("con_01", "Konsulat Jabodetabek", "Muhammad Zaidan", "0812-9876-5432", "Jakarta, Bogor, Depok, Tangerang, Bekasi", "Rombongan santri kawasan ibukota dan sekitarnya"),
            ConsulateRegion("con_02", "Konsulat Jawa Barat", "Ahmad Fauzi", "0821-5566-7788", "Bandung, Tasikmalaya, Garut, Cirebon, Sukabumi", "Rombongan santri Jawa Barat & Priangan Timur"),
            ConsulateRegion("con_03", "Konsulat Sumatera", "Bilal Al-Habsyi", "0813-7788-9900", "Lampung, Palembang, Padang, Medan, Aceh", "Rombongan lintas pulau Sumatera via Penyeberangan Merak-Bakauheni"),
            ConsulateRegion("con_04", "Konsulat Jawa Timur & Madura", "Hamzah Asadullah", "0852-3344-5566", "Surabaya, Malang, Kediri, Jember, Bangkalan", "Rombongan santri Jawa Timur jalur tol Trans-Jawa"),
            ConsulateRegion("con_05", "Konsulat DIY & Jateng Selatan", "Siti Fatimah Azzahra", "0877-8899-1122", "Yogyakarta, Magelang, Kebumen, Banyumas, Cilacap", "Rombongan santri DIY dan pesisir selatan Jawa")
        )
    )
    val consulateRegions: StateFlow<List<ConsulateRegion>> = _consulateRegions.asStateFlow()

    internal val _mudikFleets = MutableStateFlow<List<MudikFleet>>(
        listOf(
            MudikFleet(
                id = "flt_01",
                consulateId = "con_01",
                namaArmada = "Bus Pariwisata PO Haryanto 01",
                kapasitasKursi = 50,
                namaSopir = "Pak Bambang Sutrisno",
                kontakSopir = "0812-3456-7890",
                titikKumpulKeberangkatan = "Lapangan Utama Ponpes Al-Mustaqim",
                titikTurunAkhir = "Terminal Pulo Gebang, Jakarta Timur",
                tanggalKeberangkatan = "12 April 2026, 08:00 WIB",
                estimasiBiayaPerSantri = 260_000L,
                statusKeberangkatan = MudikFleetStatus.SIAP_BERANGKAT,
                nomorPolisi = "B 7289 KAA"
            ),
            MudikFleet(
                id = "flt_02",
                consulateId = "con_01",
                namaArmada = "Bus PO Sinar Jaya Executive 02",
                kapasitasKursi = 48,
                namaSopir = "Pak Hendro Wibowo",
                kontakSopir = "0856-7891-2345",
                titikKumpulKeberangkatan = "Lapangan Utama Ponpes Al-Mustaqim",
                titikTurunAkhir = "Terminal Baranangsiang, Bogor",
                tanggalKeberangkatan = "12 April 2026, 08:30 WIB",
                estimasiBiayaPerSantri = 275_000L,
                statusKeberangkatan = MudikFleetStatus.PERSIAPAN,
                nomorPolisi = "B 7943 TGA"
            ),
            MudikFleet(
                id = "flt_03",
                consulateId = "con_02",
                namaArmada = "Bus Primajasa Pariwisata Jabar",
                kapasitasKursi = 45,
                namaSopir = "Kang Asep Saepudin",
                kontakSopir = "0819-8765-4321",
                titikKumpulKeberangkatan = "Lapangan Utama Ponpes Al-Mustaqim",
                titikTurunAkhir = "Terminal Leuwi Panjang, Bandung",
                tanggalKeberangkatan = "12 April 2026, 09:00 WIB",
                estimasiBiayaPerSantri = 220_000L,
                statusKeberangkatan = MudikFleetStatus.SIAP_BERANGKAT,
                nomorPolisi = "D 7611 AC"
            ),
            MudikFleet(
                id = "flt_04",
                consulateId = "con_03",
                namaArmada = "Bus ALS Antar Lintas Sumatera",
                kapasitasKursi = 42,
                namaSopir = "Bang Ucok Siregar",
                kontakSopir = "0822-1133-4455",
                titikKumpulKeberangkatan = "Lapangan Utama Ponpes Al-Mustaqim",
                titikTurunAkhir = "Terminal Rajabasa, Lampung",
                tanggalKeberangkatan = "11 April 2026, 14:00 WIB",
                estimasiBiayaPerSantri = 380_000L,
                statusKeberangkatan = MudikFleetStatus.PERJALANAN,
                nomorPolisi = "BK 7890 AL"
            ),
            MudikFleet(
                id = "flt_05",
                consulateId = "con_04",
                namaArmada = "Bus PO Sumber Selamat Jatim",
                kapasitasKursi = 50,
                namaSopir = "Cak Sugeng Riyadi",
                kontakSopir = "0813-4455-6677",
                titikKumpulKeberangkatan = "Lapangan Utama Ponpes Al-Mustaqim",
                titikTurunAkhir = "Terminal Bungurasih (Purabaya), Surabaya",
                tanggalKeberangkatan = "12 April 2026, 08:00 WIB",
                estimasiBiayaPerSantri = 175_000L,
                statusKeberangkatan = MudikFleetStatus.SIAP_BERANGKAT,
                nomorPolisi = "W 7123 UZ"
            )
        )
    )
    val mudikFleets: StateFlow<List<MudikFleet>> = _mudikFleets.asStateFlow()

    internal val _mudikPassengers = MutableStateFlow<List<MudikPassenger>>(emptyList())
    val mudikPassengers: StateFlow<List<MudikPassenger>> = _mudikPassengers.asStateFlow()

    internal fun seedInitialData() {
        _disciplineRecords.value = emptyList()
        _leaveRequests.value = emptyList()
        _mudikPassengers.value = emptyList()
        _healthRecords.value = emptyList()
        _disciplineViolations.value = emptyList()
        _disciplineAchievements.value = emptyList()
        _laundryItems.value = emptyList()
        _takziranList.value = emptyList()
        _customScoreModifiers.value = emptyMap()
    }

    // Leave Requests
    fun submitLeaveRequest(request: LeaveRequest) {
        _leaveRequests.value = listOf(request) + _leaveRequests.value
        core.addAuditLog(
            core._currentUser.value.name,
            core._currentUser.value.role.title,
            "LEAVE_REQUESTED",
            "Pengajuan ${request.leaveType} oleh ${request.studentName}"
        )
        syncLeaveToCloud(request)
        core.triggerAutoSyncSnapshot("Auto-sync izin santri: ${request.studentName}")
    }

    fun canTransitionLeaveStatus(
        current: LeaveStatus,
        target: LeaveStatus,
        returnedAtMillis: Long?,
        actorRole: UserRole
    ): Boolean {
        if (!actorRole.canApproveLeaves) return false
        if (returnedAtMillis != null) return false
        return current == LeaveStatus.PENDING &&
            (target == LeaveStatus.APPROVED || target == LeaveStatus.REJECTED)
    }

    fun canMarkLeaveReturned(request: LeaveRequest, actorRole: UserRole): Boolean {
        if (!actorRole.canApproveLeaves) return false
        return request.status == LeaveStatus.APPROVED && request.returnedAtMillis == null
    }

    fun updateLeaveStatus(requestId: String, newStatus: LeaveStatus, notes: String?): Boolean {
        val actor = core._currentUser.value
        val existing = _leaveRequests.value.find { it.id == requestId } ?: return false
        if (!canTransitionLeaveStatus(existing.status, newStatus, existing.returnedAtMillis, actor.role)) {
            return false
        }
        val approver = actor.name
        var updatedLeave: LeaveRequest? = null
        _leaveRequests.value = _leaveRequests.value.map {
            if (it.id == requestId) {
                val l = it.copy(status = newStatus, approvedBy = approver, responseNotes = notes)
                updatedLeave = l
                l
            } else it
        }
        core.addAuditLog(
            approver,
            actor.role.title,
            "LEAVE_STATUS_CHANGED",
            "Memperbarui izin $requestId menjadi ${newStatus.label}"
        )
        updatedLeave?.let { syncLeaveToCloud(it) }
        core.triggerAutoSyncSnapshot("Auto-sync status izin: ${newStatus.label}")
        return updatedLeave != null
    }

    fun markLeaveReturned(
        requestId: String,
        returnedAtMillis: Long = System.currentTimeMillis(),
        notes: String? = null
    ): LeaveRequest? {
        val actor = core._currentUser.value
        val existing = _leaveRequests.value.find { it.id == requestId } ?: return null
        if (!canMarkLeaveReturned(existing, actor.role)) {
            return null
        }
        val approver = actor.name
        var updatedLeave: LeaveRequest? = null
        _leaveRequests.value = _leaveRequests.value.map { item ->
            if (item.id == requestId) {
                val mergedNotes = notes?.takeIf { it.isNotBlank() }
                    ?: listOfNotNull(item.responseNotes?.takeIf { it.isNotBlank() }, "Santri telah kembali ke pondok")
                        .joinToString(" • ")
                val next = item.copy(
                    returnedAtMillis = returnedAtMillis,
                    responseNotes = mergedNotes
                )
                updatedLeave = next
                next
            } else {
                item
            }
        }
        updatedLeave?.let {
            syncLeaveToCloud(it)
            core.addAuditLog(
                actor = approver,
                role = actor.role.title,
                actionType = "LEAVE_RETURN_CONFIRMED",
                description = "Konfirmasi kepulangan santri ${it.studentName} (${it.leaveType})."
            )
            core.triggerAutoSyncSnapshot("Konfirmasi kembali izin: ${it.studentName}")
        }
        return updatedLeave
    }

    fun recordLeaveOverstayViolation(
        request: LeaveRequest,
        overdueMinutes: Long = 60L,
        recordedBy: String? = null
    ): DisciplineViolationItem {
        val actorLabel = recordedBy?.takeIf { it.isNotBlank() } ?: run {
            val u = core._currentUser.value
            "${u.name} (${u.role.title})"
        }
        val overdueText = com.example.service.LeaveRequestNotificationService.formatDurationBadge(overdueMinutes)
        val nowStamp = SimpleDateFormat("dd MMM yyyy • HH:mm 'WIB'", Locale.forLanguageTag("id-ID")).format(Date())
        val todayDate = SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("id-ID")).format(Date())

        val violation = upsertAutoViolationFromAttendance(
            studentId = request.studentId,
            studentName = request.studentName,
            date = request.endDate.ifBlank { todayDate },
            sessionId = "leave_overstay_${request.id}",
            activityName = "Keterlambatan Kembali Izin (${request.leaveType})",
            activityCategory = DisciplineActivityCategories.PERIZINAN_TELAT,
            incidentTime = nowStamp,
            location = "Pos Keamanan & Gerbang Pondok",
            chronologyNote = "Santri terlambat kembali $overdueText dari batas izin ${request.endDate} (Tujuan: ${request.destination}).",
            recordedBy = actorLabel,
            sanctionDescription = "Pembinaan kedisiplinan izin: menulis komitmen kepulangan & membaca Al-Qur'an 1 Juz",
            severity = if (overdueMinutes >= 180L) ViolationSeverity.SEDANG else ViolationSeverity.RINGAN,
            points = if (overdueMinutes >= 180L) 20 else 10,
            sourceAttendanceId = "leave_${request.id}"
        )

        var updatedLeave: LeaveRequest? = null
        _leaveRequests.value = _leaveRequests.value.map { item ->
            if (item.id == request.id) {
                val next = item.copy(isOverstayRecordedToTakziran = true)
                updatedLeave = next
                next
            } else {
                item
            }
        }
        updatedLeave?.let { syncLeaveToCloud(it) }
        core.triggerAutoSyncSnapshot("Auto-catat overstay izin ke takziran: ${request.studentName}")
        return violation
    }

    fun evaluateActiveLeaveDeadlines(
        nowMillis: Long = System.currentTimeMillis(),
        toleranceMinutes: Int = com.example.service.LeaveRequestNotificationService.DEFAULT_OVERSTAY_TOLERANCE_MINUTES,
        autoRecordOverstayToTakziran: Boolean = false
    ): List<LeaveDeadlineEvaluation> {
        return com.example.service.LeaveRequestNotificationService.instance.evaluateAndNotifyLeaveDeadlineReminders(
            context = core.getAppContext(),
            requests = _leaveRequests.value,
            user = core._currentUser.value,
            nowMillis = nowMillis,
            toleranceMinutes = toleranceMinutes,
            onOverstayDetected = if (autoRecordOverstayToTakziran) {
                { overdueRequest, overdueMinutes ->
                    recordLeaveOverstayViolation(
                        request = overdueRequest,
                        overdueMinutes = overdueMinutes
                    )
                }
            } else {
                null
            }
        )
    }

    // Health / UKS Operations
    fun addHealthRecord(record: HealthRecord) {
        _healthRecords.value = listOf(record) + _healthRecords.value
        syncHealthRecordToCloud(record)
        core.addAuditLog(
            actor = core._currentUser.value.name,
            role = core._currentUser.value.role.title,
            actionType = "HEALTH_RECORD_ADDED",
            description = "Pencatatan rawat UKS santri ${record.studentName} (${record.complaint})"
        )
        core.triggerAutoSyncSnapshot("Auto-sync rekam medis UKS: ${record.studentName}")
    }

    fun updateHealthRecordStatus(recordId: String, newStatus: HealthStatus, nurseNotes: String = "") {
        var updatedItem: HealthRecord? = null
        _healthRecords.value = _healthRecords.value.map { item ->
            if (item.id == recordId) {
                val u = item.copy(
                    status = newStatus,
                    notes = if (nurseNotes.isNotBlank()) nurseNotes else item.notes
                )
                updatedItem = u
                u
            } else item
        }
        updatedItem?.let { syncHealthRecordToCloud(it) }
        core.addAuditLog(
            actor = core._currentUser.value.name,
            role = core._currentUser.value.role.title,
            actionType = "HEALTH_STATUS_UPDATED",
            description = "Perubahan status rawat UKS ID $recordId menjadi ${newStatus.label}"
        )
        core.triggerAutoSyncSnapshot("Auto-sync update status UKS: ${newStatus.label}")
    }

    // Discipline Operations
    private fun enrichViolationItem(violation: DisciplineViolationItem): DisciplineViolationItem {
        val resolvedStudentName = violation.studentName.ifBlank {
            core._students.value.firstOrNull { it.id == violation.studentId }?.fullName ?: "Santri Al-Mustaqim"
        }
        val resolvedRecordedBy = violation.recordedBy.ifBlank {
            violation.reportedBy.ifBlank {
                val u = core._currentUser.value
                "${u.name} (${u.role.title})"
            }
        }
        val resolvedSanction = violation.sanctionDescription.ifBlank {
            violation.sanction.ifBlank { "Pembinaan adab & takzir edukatif" }
        }
        val resolvedActivity = violation.activityName.ifBlank { violation.violationTitle }
        val resolvedTime = violation.incidentTime.ifBlank { violation.date }
        val resolvedLocation = violation.location.ifBlank { "Lingkungan Pesantren" }
        val resolvedStatusText = when (violation.sanctionStatus) {
            TakziranSanctionStatus.COMPLETED -> TakziranSanctionStatus.COMPLETED.label
            TakziranSanctionStatus.IN_PROGRESS -> TakziranSanctionStatus.IN_PROGRESS.label
            TakziranSanctionStatus.PENDING -> violation.status.ifBlank { TakziranSanctionStatus.PENDING.label }
        }
        return violation.copy(
            studentName = resolvedStudentName,
            reportedBy = violation.reportedBy.ifBlank { resolvedRecordedBy },
            recordedBy = resolvedRecordedBy,
            sanction = violation.sanction.ifBlank { resolvedSanction },
            sanctionDescription = resolvedSanction,
            activityName = resolvedActivity,
            incidentTime = resolvedTime,
            location = resolvedLocation,
            status = resolvedStatusText
        )
    }

    private fun mirrorViolationsToDisciplineRecords(items: List<DisciplineViolationItem>) {
        val studentNames = core._students.value.associate { it.id to it.fullName }
        _disciplineRecords.value = items.map { item ->
            item.toDisciplineRecord(studentNames[item.studentId].orEmpty())
        }
    }

    fun addDisciplineViolation(violation: DisciplineViolationItem) {
        val enriched = enrichViolationItem(violation)
        _disciplineViolations.value = listOf(enriched) + _disciplineViolations.value.filterNot { it.id == enriched.id }
        mirrorViolationsToDisciplineRecords(_disciplineViolations.value)
        syncDisciplineViolationToCloud(enriched)
        syncSharedDisciplineRecordToCloud(enriched)
        emitDisciplineRecapNotification(enriched, latestReason = enriched.effectiveActivityName)
        core.addAuditLog(
            actor = core._currentUser.value.name,
            role = core._currentUser.value.role.title,
            actionType = "DISCIPLINE_VIOLATION_RECORDED",
            description = "Catatan takzir '${enriched.effectiveActivityName}' (${enriched.activityCategory}) +${enriched.points} poin untuk ${enriched.studentName}"
        )
    }

    fun upsertAutoViolationFromAttendance(
        studentId: String,
        studentName: String,
        date: String,
        sessionId: String,
        activityName: String,
        activityCategory: String,
        incidentTime: String,
        location: String,
        chronologyNote: String,
        recordedBy: String,
        sanctionDescription: String,
        severity: ViolationSeverity,
        points: Int,
        sourceAttendanceId: String
    ): DisciplineViolationItem {
        val deterministicId = buildDeterministicAttendanceViolationId(
            studentId = studentId,
            date = date,
            sessionId = sessionId
        )
        val existing = _disciplineViolations.value.firstOrNull { it.id == deterministicId }
        val preservedStatus = existing?.sanctionStatus ?: TakziranSanctionStatus.PENDING
        val item = enrichViolationItem(
            DisciplineViolationItem(
                id = deterministicId,
                studentId = studentId,
                studentName = studentName,
                violationTitle = "Pelanggaran Absensi: $activityName",
                severity = severity,
                points = points,
                sanction = sanctionDescription,
                sanctionDescription = sanctionDescription,
                date = date,
                reportedBy = recordedBy,
                recordedBy = recordedBy,
                status = preservedStatus.label,
                activityName = activityName,
                activityCategory = activityCategory,
                incidentTime = incidentTime,
                location = location,
                chronologyNote = chronologyNote,
                sanctionStatus = preservedStatus,
                completedAt = existing?.completedAt ?: "",
                verifiedBy = existing?.verifiedBy ?: "",
                sourceAttendanceId = sourceAttendanceId
            )
        )
        _disciplineViolations.value = listOf(item) + _disciplineViolations.value.filterNot { it.id == deterministicId }
        mirrorViolationsToDisciplineRecords(_disciplineViolations.value)
        syncDisciplineViolationToCloud(item)
        syncSharedDisciplineRecordToCloud(item)
        if (existing == null || existing.points != item.points || existing.activityName != item.activityName) {
            emitDisciplineRecapNotification(item, latestReason = item.effectiveActivityName)
        }
        return item
    }

    fun resolveAutoViolationIfAttendanceCorrected(
        studentId: String,
        date: String,
        sessionId: String
    ) {
        val deterministicId = buildDeterministicAttendanceViolationId(
            studentId = studentId,
            date = date,
            sessionId = sessionId
        )
        val existing = _disciplineViolations.value.firstOrNull { it.id == deterministicId } ?: return
        if (existing.sanctionStatus == TakziranSanctionStatus.COMPLETED) return
        _disciplineViolations.value = _disciplineViolations.value.filterNot { it.id == deterministicId }
        mirrorViolationsToDisciplineRecords(_disciplineViolations.value)
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = core.getNamedFirestore() ?: return
        runCatching {
            db.collection("discipline_violations").document(deterministicId).delete()
            disciplineRecordsCollectionRef(db).document(deterministicId).delete()
        }
    }

    fun updateDisciplineSanctionStatus(
        recordId: String,
        newStatus: TakziranSanctionStatus,
        verifierName: String = core._currentUser.value.name,
        verifierRole: String = core._currentUser.value.role.title,
        completionNote: String = ""
    ): DisciplineViolationItem? {
        val nowStamp = SimpleDateFormat("dd MMM yyyy • HH:mm 'WIB'", Locale.forLanguageTag("id-ID")).format(Date())
        val verifierFull = if (verifierRole.isNotBlank() && !verifierName.contains(verifierRole, ignoreCase = true)) {
            "$verifierName ($verifierRole)"
        } else {
            verifierName.ifBlank { "Pengurus Keamanan" }
        }
        var updatedItem: DisciplineViolationItem? = null
        _disciplineViolations.value = _disciplineViolations.value.map { item ->
            if (item.id == recordId) {
                val updatedChronology = if (completionNote.isNotBlank()) {
                    listOf(item.chronologyNote, "Verifikasi Pembinaan: $completionNote")
                        .filter { it.isNotBlank() }
                        .joinToString(" | ")
                } else {
                    item.chronologyNote
                }
                val next = item.copy(
                    sanctionStatus = newStatus,
                    status = newStatus.label,
                    completedAt = if (newStatus == TakziranSanctionStatus.COMPLETED) nowStamp else "",
                    verifiedBy = if (newStatus == TakziranSanctionStatus.COMPLETED) verifierFull else "",
                    chronologyNote = updatedChronology
                )
                updatedItem = next
                next
            } else {
                item
            }
        }
        if (updatedItem != null) {
            mirrorViolationsToDisciplineRecords(_disciplineViolations.value)
            syncDisciplineViolationToCloud(updatedItem!!)
            syncSharedDisciplineRecordToCloud(updatedItem!!)
            if (newStatus == TakziranSanctionStatus.COMPLETED) {
                emitDisciplineCompletionNotification(
                    completedViolation = updatedItem!!,
                    verifierName = verifierName.ifBlank { core._currentUser.value.name },
                    verifierRole = verifierRole.ifBlank { core._currentUser.value.role.title }
                )
            } else {
                emitDisciplineRecapNotification(
                    violation = updatedItem!!,
                    latestReason = "${updatedItem!!.effectiveActivityName} (${newStatus.label})"
                )
            }
            core.addAuditLog(
                actor = verifierName.ifBlank { core._currentUser.value.name },
                role = verifierRole.ifBlank { core._currentUser.value.role.title },
                actionType = "TAKZIRAN_SANCTION_STATUS_UPDATED",
                description = "Status takzir '${updatedItem!!.effectiveActivityName}' (${updatedItem!!.studentName}) diperbarui ke ${newStatus.label} oleh $verifierFull"
            )
            core.triggerAutoSyncSnapshot("Update status pembinaan takzir: ${updatedItem!!.studentName}")
        }
        return updatedItem
    }

    fun markDisciplineSanctionCompleted(
        recordId: String,
        verifierName: String = core._currentUser.value.name,
        verifierRole: String = core._currentUser.value.role.title,
        completionNote: String = ""
    ): DisciplineViolationItem? = updateDisciplineSanctionStatus(
        recordId = recordId,
        newStatus = TakziranSanctionStatus.COMPLETED,
        verifierName = verifierName,
        verifierRole = verifierRole,
        completionNote = completionNote
    )

    private fun buildStudentViolationRecapSummary(studentId: String): Pair<Student?, StudentDisciplineActivityRecap> {
        val student = core._students.value.firstOrNull { it.id == studentId }
        val studentViolations = _disciplineViolations.value.filter { it.studentId == studentId }
        val recap = DisciplineActivityRecapAggregator.aggregateForStudent(
            studentId = studentId,
            studentName = student?.fullName ?: studentViolations.firstOrNull()?.studentName.orEmpty(),
            className = student?.className.orEmpty(),
            roomName = student?.roomName.orEmpty(),
            violations = studentViolations
        )
        return student to recap
    }

    private fun emitDisciplineRecapNotification(
        violation: DisciplineViolationItem,
        latestReason: String
    ) {
        val (student, recap) = buildStudentViolationRecapSummary(violation.studentId)
        val activitySummary = recap.activeItems.joinToString(", ") { "${it.activityLabel} (${it.activeCount}x)" }
        val activeUser = core._currentUser.value
        DisciplineNotificationService.instance.recordViolationRecapNotification(
            student = student,
            studentId = violation.studentId,
            studentName = violation.studentName.ifBlank { student?.fullName ?: "Santri" },
            activitySummary = activitySummary,
            activeViolationCount = recap.totalActiveCount,
            completedCount = recap.totalCompletedCount,
            points = recap.totalActivePoints.takeIf { it > 0 } ?: violation.points,
            latestReason = latestReason,
            recordedBy = violation.effectiveRecordedBy.ifBlank { activeUser.name },
            recordedByRole = activeUser.role.title,
            date = violation.date,
            context = core.getAppContext(),
            currentUser = activeUser
        )
    }

    private fun emitDisciplineCompletionNotification(
        completedViolation: DisciplineViolationItem,
        verifierName: String,
        verifierRole: String
    ) {
        val (student, recap) = buildStudentViolationRecapSummary(completedViolation.studentId)
        val remainingSummary = recap.activeItems.joinToString(", ") { "${it.activityLabel} (${it.activeCount}x)" }
        val activeUser = core._currentUser.value
        DisciplineNotificationService.instance.recordSanctionCompletedNotification(
            student = student,
            studentId = completedViolation.studentId,
            studentName = completedViolation.studentName.ifBlank { student?.fullName ?: "Santri" },
            completedTitle = completedViolation.effectiveActivityName,
            remainingActivitySummary = remainingSummary,
            activeViolationCount = recap.totalActiveCount,
            completedCount = recap.totalCompletedCount,
            recordedBy = verifierName.ifBlank { activeUser.name },
            recordedByRole = verifierRole.ifBlank { activeUser.role.title },
            date = completedViolation.completedAt.ifBlank { completedViolation.date },
            context = core.getAppContext(),
            currentUser = activeUser
        )
    }

    fun addDisciplineAchievement(achievement: DisciplineAchievementItem) {
        _disciplineAchievements.value = listOf(achievement) + _disciplineAchievements.value
        syncDisciplineAchievementToCloud(achievement)
        core.addAuditLog(
            actor = core._currentUser.value.name,
            role = core._currentUser.value.role.title,
            actionType = "ACHIEVEMENT_AWARDED",
            description = "Penghargaan prestasi ${achievement.achievementTitle} (+${achievement.rewardPoints} poin)"
        )
    }

    private fun syncDocToCloud(
        collection: String,
        docId: String,
        data: Map<String, Any>,
        requireAutoSync: Boolean = true
    ) {
        if (requireAutoSync && !core._autoSyncState.value.isAutoSyncEnabled) return
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = core.getNamedFirestore() ?: return
        runCatching {
            db.collection(collection).document(docId).set(data, SetOptions.merge())
        }
    }

    private fun parseViolationDoc(doc: com.google.firebase.firestore.DocumentSnapshot): DisciplineViolationItem? {
        val id = doc.getString("id") ?: doc.id
        if (id in core.legacyDemoIds) return null
        val studentId = doc.getString("studentId") ?: return null
        if (studentId in core.legacyDemoIds) return null
        val severityStr = doc.getString("severity") ?: "RINGAN"
        val severity = runCatching { ViolationSeverity.valueOf(severityStr) }.getOrDefault(ViolationSeverity.RINGAN)
        val rawStatusText = doc.getString("status") ?: TakziranSanctionStatus.PENDING.label
        val sanctionStatusStr = doc.getString("sanctionStatus")
        val sanctionStatus = if (!sanctionStatusStr.isNullOrBlank()) {
            runCatching { TakziranSanctionStatus.valueOf(sanctionStatusStr) }
                .getOrDefault(TakziranSanctionStatus.PENDING)
        } else {
            when {
                rawStatusText.contains("Selesai", ignoreCase = true) -> TakziranSanctionStatus.COMPLETED
                rawStatusText.contains("Proses", ignoreCase = true) -> TakziranSanctionStatus.IN_PROGRESS
                else -> TakziranSanctionStatus.PENDING
            }
        }
        val sanctionText = doc.getString("sanctionDescription")?.takeIf { it.isNotBlank() }
            ?: doc.getString("sanction")
            ?: "Peringatan Lisan & Pembinaan"
        val recordedByText = doc.getString("recordedBy")?.takeIf { it.isNotBlank() }
            ?: doc.getString("reportedBy")
            ?: "Musyrif"
        val violationTitle = doc.getString("violationTitle")
            ?: doc.getString("activityName")
            ?: "Pelanggaran Tata Tertib"
        val activityName = doc.getString("activityName")?.takeIf { it.isNotBlank() } ?: violationTitle
        val dateText = doc.getString("date") ?: "Hari ini"
        return DisciplineViolationItem(
            id = id,
            studentId = studentId,
            violationTitle = violationTitle,
            severity = severity,
            points = (doc.getLong("points") ?: severity.basePoints.toLong()).toInt(),
            sanction = doc.getString("sanction")?.takeIf { it.isNotBlank() } ?: sanctionText,
            date = dateText,
            reportedBy = doc.getString("reportedBy")?.takeIf { it.isNotBlank() } ?: recordedByText,
            status = sanctionStatus.label,
            studentName = doc.getString("studentName") ?: "",
            activityName = activityName,
            activityCategory = doc.getString("activityCategory") ?: DisciplineActivityCategories.TATA_TERTIB_UMUM,
            incidentTime = doc.getString("incidentTime")?.takeIf { it.isNotBlank() } ?: dateText,
            location = doc.getString("location") ?: "Lingkungan Pesantren",
            chronologyNote = doc.getString("chronologyNote") ?: "",
            recordedBy = recordedByText,
            sanctionDescription = sanctionText,
            sanctionStatus = sanctionStatus,
            completedAt = doc.getString("completedAt") ?: "",
            verifiedBy = doc.getString("verifiedBy") ?: "",
            sourceAttendanceId = doc.getString("sourceAttendanceId") ?: ""
        )
    }

    private fun parseAchievementDoc(doc: com.google.firebase.firestore.DocumentSnapshot): DisciplineAchievementItem? {
        val id = doc.getString("id") ?: doc.id
        if (id in core.legacyDemoIds) return null
        val studentId = doc.getString("studentId") ?: return null
        if (studentId in core.legacyDemoIds) return null
        return DisciplineAchievementItem(
            id = id,
            studentId = studentId,
            achievementTitle = doc.getString("achievementTitle") ?: "Prestasi Santri",
            category = doc.getString("category") ?: "Kedisiplinan",
            rewardPoints = (doc.getLong("rewardPoints") ?: 10L).toInt(),
            date = doc.getString("date") ?: "Hari ini",
            awardedBy = doc.getString("awardedBy") ?: "Pengasuh",
            notes = doc.getString("notes") ?: ""
        )
    }

    private fun buildViolationCloudPayload(violation: DisciplineViolationItem): Map<String, Any> {
        val enriched = enrichViolationItem(violation)
        return mapOf(
            "id" to enriched.id,
            "studentId" to enriched.studentId,
            "studentName" to enriched.studentName,
            "violationTitle" to enriched.violationTitle,
            "severity" to enriched.severity.name,
            "points" to enriched.points,
            "sanction" to enriched.effectiveSanctionDescription,
            "sanctionDescription" to enriched.effectiveSanctionDescription,
            "sanctionStatus" to enriched.sanctionStatus.name,
            "status" to enriched.sanctionStatus.label,
            "date" to enriched.date,
            "reportedBy" to enriched.effectiveRecordedBy,
            "recordedBy" to enriched.effectiveRecordedBy,
            "activityName" to enriched.effectiveActivityName,
            "activityCategory" to enriched.activityCategory,
            "incidentTime" to enriched.effectiveIncidentTime,
            "location" to enriched.effectiveLocation,
            "chronologyNote" to enriched.chronologyNote,
            "completedAt" to enriched.completedAt,
            "verifiedBy" to enriched.verifiedBy,
            "sourceAttendanceId" to enriched.sourceAttendanceId,
            "updatedAt" to System.currentTimeMillis(),
            "serverTimestamp" to FieldValue.serverTimestamp()
        )
    }

    fun syncDisciplineViolationToCloud(violation: DisciplineViolationItem) = syncDocToCloud(
        collection = "discipline_violations",
        docId = violation.id,
        requireAutoSync = false,
        data = buildViolationCloudPayload(violation)
    )

    fun syncSharedDisciplineRecordToCloud(violation: DisciplineViolationItem) {
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = core.getNamedFirestore() ?: return
        val payload = buildViolationCloudPayload(violation)
        runCatching {
            disciplineRecordsCollectionRef(db)
                .document(violation.id)
                .set(payload, SetOptions.merge())
        }
    }

    fun syncDisciplineAchievementToCloud(achievement: DisciplineAchievementItem) = syncDocToCloud(
        collection = "discipline_achievements",
        docId = achievement.id,
        requireAutoSync = false,
        data = mapOf(
            "id" to achievement.id,
            "studentId" to achievement.studentId,
            "achievementTitle" to achievement.achievementTitle,
            "category" to achievement.category,
            "rewardPoints" to achievement.rewardPoints,
            "date" to achievement.date,
            "awardedBy" to achievement.awardedBy,
            "notes" to achievement.notes,
            "updatedAt" to System.currentTimeMillis()
        )
    )

    fun fetchDisciplineRecordsFromFirestore(onComplete: (Boolean) -> Unit = {}) {
        val db = core.getNamedFirestore() ?: run {
            onComplete(false)
            return
        }
        val activeUser = core._currentUser.value
        val isPersonalScope = core.isPersonalScopeFirestoreQuery()
        val linkedStudentId = activeUser.linkedStudentId?.takeIf { it.isNotBlank() }

        val sharedQuery = if (isPersonalScope) {
            linkedStudentId?.let { disciplineRecordsCollectionRef(db).whereEqualTo("studentId", it) }
        } else {
            disciplineRecordsCollectionRef(db)
        }
        if (sharedQuery == null) {
            onComplete(false)
            return
        }
        sharedQuery.get().addOnSuccessListener { sharedSnap ->
            val sharedViolations = sharedSnap?.documents?.mapNotNull { parseViolationDoc(it) }?.distinctBy { it.id }.orEmpty()
            val applyAchievements: () -> Unit = {
                val achQuery = if (isPersonalScope) {
                    linkedStudentId?.let { db.collection("discipline_achievements").whereEqualTo("studentId", it) }
                } else {
                    db.collection("discipline_achievements")
                }
                achQuery?.get()?.addOnSuccessListener { achSnap ->
                    if (achSnap != null) {
                        val remoteAch = achSnap.documents.mapNotNull { parseAchievementDoc(it) }.distinctBy { it.id }
                        _disciplineAchievements.value = remoteAch
                    }
                    onComplete(true)
                }?.addOnFailureListener { onComplete(false) } ?: onComplete(true)
            }

            if (sharedViolations.isNotEmpty()) {
                _disciplineViolations.value = sharedViolations
                mirrorViolationsToDisciplineRecords(sharedViolations)
                applyAchievements()
            } else {
                val legacyQuery = if (isPersonalScope) {
                    linkedStudentId?.let { db.collection("discipline_violations").whereEqualTo("studentId", it) }
                } else {
                    db.collection("discipline_violations")
                }
                legacyQuery?.get()?.addOnSuccessListener { snapshot ->
                    val legacyViolations = snapshot?.documents?.mapNotNull { parseViolationDoc(it) }?.distinctBy { it.id }.orEmpty()
                    _disciplineViolations.value = legacyViolations
                    mirrorViolationsToDisciplineRecords(legacyViolations)
                    applyAchievements()
                }?.addOnFailureListener { onComplete(false) } ?: applyAchievements()
            }
        }.addOnFailureListener { onComplete(false) }
    }

    fun getStudentDisciplineSummary(studentId: String): StudentDisciplineSummary {
        val student = core._students.value.find { it.id == studentId }
        val violations = _disciplineViolations.value.filter { it.studentId == studentId }
        val achievements = _disciplineAchievements.value.filter { it.studentId == studentId }
        val points = violations.sumOf { it.points }
        val category = when {
            points >= 100 -> "Peringatan Terakhir (SP 3)"
            points >= 60 -> "Peringatan Keras (SP 2)"
            points >= 30 -> "Peringatan Tertulis (SP 1)"
            points > 0 -> "Dalam Pembinaan Ringan"
            else -> "Sangat Baik / Teladan"
        }
        return StudentDisciplineSummary(
            studentId = studentId,
            studentName = student?.fullName ?: "Santri Al-Mustaqim",
            studentNis = student?.nis ?: "-",
            currentViolationPoints = points,
            maxAllowedPoints = 100,
            totalAchievements = achievements.size,
            statusCategory = category
        )
    }

    fun assignTakziranWithScore(
        studentId: String,
        studentScore: StudentActivityScore,
        punishmentDescription: String,
        assignedBy: String = core._currentUser.value.name,
        notes: String = "",
        attendanceViolationDetails: List<TakziranAttendanceViolationDetail> = emptyList()
    ): TakziranItem {
        val id = "takzir_${System.currentTimeMillis().toString().takeLast(6)}"
        val todayStr = SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("id-ID")).format(Date())
        val item = TakziranItem(
            id = id,
            studentId = studentId,
            studentName = studentScore.studentName,
            className = studentScore.className,
            scoreAtAssignment = studentScore.totalScore,
            punishmentDescription = punishmentDescription.ifBlank { "Membaca Surah Yasin 3x di depan serambi masjid & Menulis Huruf Hijaiyah per halaman 1 huruf" },
            assignedBy = assignedBy,
            dateAssigned = todayStr,
            status = TakziranStatus.SEDANG_DIJALANI,
            notes = notes,
            attendanceViolationDetails = attendanceViolationDetails
        )
        _takziranList.value = listOf(item) + _takziranList.value.filterNot { it.id == id }
        syncTakziranToCloud(item)
        val (student, recap) = buildStudentViolationRecapSummary(studentId)
        val activitySummary = recap.activeItems.joinToString(", ") { "${it.activityLabel} (${it.activeCount}x)" }
        val activeUser = core._currentUser.value
        DisciplineNotificationService.instance.recordTakziranAssignedNotification(
            student = student,
            studentId = studentId,
            studentName = item.studentName,
            punishmentDescription = item.punishmentDescription,
            activitySummary = activitySummary,
            activeViolationCount = recap.totalActiveCount,
            completedCount = recap.totalCompletedCount,
            recordedBy = assignedBy.ifBlank { activeUser.name },
            recordedByRole = activeUser.role.title,
            date = todayStr,
            context = core.getAppContext(),
            currentUser = activeUser
        )
        core.addAuditLog(
            actor = assignedBy,
            role = core._currentUser.value.role.title,
            actionType = "TAKZIRAN_ASSIGNED",
            description = "Penetapan hukuman takzir '${item.punishmentDescription}' untuk santri ${item.studentName} (Skor Kegiatan: ${item.scoreAtAssignment})"
        )
        return item
    }

    fun updateTakziranStatus(takziranId: String, newStatus: TakziranStatus, notes: String = "") {
        _takziranList.value = _takziranList.value.map { item ->
            if (item.id == takziranId) {
                item.copy(status = newStatus, notes = notes.ifBlank { item.notes })
            } else item
        }
        val target = _takziranList.value.find { it.id == takziranId }
        if (target != null) {
            syncTakziranToCloud(target)
            val (student, recap) = buildStudentViolationRecapSummary(target.studentId)
            val activeSummary = recap.activeItems.joinToString(", ") { "${it.activityLabel} (${it.activeCount}x)" }
            val activeUser = core._currentUser.value
            if (newStatus == TakziranStatus.SELESAI) {
                DisciplineNotificationService.instance.recordSanctionCompletedNotification(
                    student = student,
                    studentId = target.studentId,
                    studentName = target.studentName,
                    completedTitle = target.punishmentDescription,
                    remainingActivitySummary = activeSummary,
                    activeViolationCount = recap.totalActiveCount,
                    completedCount = recap.totalCompletedCount + 1,
                    recordedBy = activeUser.name,
                    recordedByRole = activeUser.role.title,
                    date = SimpRepository.currentDateFormatted(),
                    context = core.getAppContext(),
                    currentUser = activeUser
                )
            } else {
                DisciplineNotificationService.instance.recordTakziranAssignedNotification(
                    student = student,
                    studentId = target.studentId,
                    studentName = target.studentName,
                    punishmentDescription = "${target.punishmentDescription} (${newStatus.label})",
                    activitySummary = activeSummary,
                    activeViolationCount = recap.totalActiveCount,
                    completedCount = recap.totalCompletedCount,
                    recordedBy = activeUser.name,
                    recordedByRole = activeUser.role.title,
                    date = SimpRepository.currentDateFormatted(),
                    context = core.getAppContext(),
                    currentUser = activeUser
                )
            }
        }
        core.addAuditLog(
            actor = core._currentUser.value.name,
            role = core._currentUser.value.role.title,
            actionType = "TAKZIRAN_STATUS_UPDATED",
            description = "Update status takzir santri ${target?.studentName ?: ""} menjadi ${newStatus.label}"
        )
    }

    fun updateCustomScoreModifier(studentId: String, modifier: Double) {
        val map = _customScoreModifiers.value.toMutableMap()
        map[studentId] = modifier
        _customScoreModifiers.value = map
        val student = core._students.value.find { it.id == studentId }
        core.addAuditLog(
            actor = core._currentUser.value.name,
            role = core._currentUser.value.role.title,
            actionType = "SCORE_MODIFIER_UPDATED",
            description = "Penyesuaian nilai evaluasi kegiatan (${if (modifier >= 0) "+$modifier" else "$modifier"}) untuk ${student?.fullName ?: studentId}"
        )
    }

    // Laundry Operations
    fun updateLaundryStatus(itemId: String, newStatus: LaundryStatus) {
        var updatedLaundry: LaundryItem? = null
        _laundryItems.value = _laundryItems.value.map { item ->
            if (item.id == itemId) {
                val u = item.copy(status = newStatus, updatedBy = core._currentUser.value.name)
                updatedLaundry = u
                u
            } else item
        }
        updatedLaundry?.let { syncLaundryItemToCloud(it) }
        core.addAuditLog(
            actor = core._currentUser.value.name,
            role = core._currentUser.value.role.title,
            actionType = "LAUNDRY_STATUS_UPDATED",
            description = "Update status cucian ID $itemId ke ${newStatus.title}"
        )
        core.triggerAutoSyncSnapshot("Auto-sync status laundry: ${newStatus.title}")
    }

    fun addLaundryItem(item: LaundryItem) {
        _laundryItems.value = listOf(item) + _laundryItems.value
        syncLaundryItemToCloud(item)
        core.addAuditLog(
            actor = core._currentUser.value.name,
            role = core._currentUser.value.role.title,
            actionType = "LAUNDRY_ITEM_ADDED",
            description = "Penerimaan kantong cucian ${item.bagCode} (${item.studentName}, ${item.weightKg} Kg)"
        )
        core.triggerAutoSyncSnapshot("Auto-sync penerimaan laundry: ${item.studentName}")
    }

    // MANAJEMEN MUDIK BERSAMA & KONSULAT SANTRI
    fun addConsulateRegion(region: ConsulateRegion) {
        _consulateRegions.value = _consulateRegions.value + region
        syncConsulateRegionToCloud(region)
        core.addAuditLog(
            actor = core._currentUser.value.name.ifBlank { "Pengurus Kesantrian" },
            role = core._currentUser.value.role.title,
            actionType = "ADD_CONSULATE",
            description = "Tambah Master Konsulat: ${region.namaKonsulat} (Ketua: ${region.ketuaKonsulatSantri})."
        )
        core.triggerAutoSyncSnapshot("Tambah konsulat ${region.namaKonsulat}")
    }

    fun addMudikFleet(fleet: MudikFleet) {
        _mudikFleets.value = _mudikFleets.value + fleet
        syncMudikFleetToCloud(fleet)
        core.addAuditLog(
            actor = core._currentUser.value.name.ifBlank { "Pengurus Konsulat" },
            role = core._currentUser.value.role.title,
            actionType = "ADD_MUDIK_FLEET",
            description = "Tambah Armada Mudik: ${fleet.namaArmada} (${fleet.kapasitasKursi} Kursi, Tujuan: ${fleet.titikTurunAkhir})."
        )
        core.triggerAutoSyncSnapshot("Tambah armada mudik ${fleet.namaArmada}")
    }

    fun updateMudikFleetStatus(fleetId: String, status: MudikFleetStatus) {
        _mudikFleets.value = _mudikFleets.value.map {
            if (it.id == fleetId) it.copy(statusKeberangkatan = status) else it
        }
        val fleet = _mudikFleets.value.find { it.id == fleetId }
        if (fleet != null) {
            syncMudikFleetToCloud(fleet)
        }
        core.addAuditLog(
            actor = core._currentUser.value.name.ifBlank { "Koordinator Bus" },
            role = core._currentUser.value.role.title,
            actionType = "UPDATE_FLEET_STATUS",
            description = "Update Status Armada ${fleet?.namaArmada ?: fleetId}: ${status.label}."
        )
        core.triggerAutoSyncSnapshot("Update status armada ${fleet?.namaArmada}")
    }

    fun addMudikPassenger(passenger: MudikPassenger): Boolean {
        val fleet = _mudikFleets.value.find { it.id == passenger.mudikFleetId } ?: return false
        val currentPassengers = _mudikPassengers.value.count { it.mudikFleetId == passenger.mudikFleetId }
        if (fleet.isFull(currentPassengers)) {
            return false
        }
        _mudikPassengers.value = listOf(passenger) + _mudikPassengers.value
        syncMudikPassengerToCloud(passenger)
        core.addAuditLog(
            actor = core._currentUser.value.name.ifBlank { "Pengurus Konsulat" },
            role = core._currentUser.value.role.title,
            actionType = "ADD_MUDIK_PASSENGER",
            description = "Daftar Mudik Santri: ${passenger.studentName} ke armada ${fleet.namaArmada} (Turun: ${passenger.titikTurunPilihan})."
        )
        core.triggerAutoSyncSnapshot("Daftar mudik santri ${passenger.studentName}")
        return true
    }

    fun deleteMudikPassenger(passengerId: String) {
        val target = _mudikPassengers.value.find { it.id == passengerId } ?: return
        _mudikPassengers.value = _mudikPassengers.value.filterNot { it.id == passengerId }
        runCatching {
            core.getNamedFirestore()?.collection("mudik_passengers")?.document(passengerId)?.delete()
        }
        core.addAuditLog(
            actor = core._currentUser.value.name.ifBlank { "Pengurus Konsulat" },
            role = core._currentUser.value.role.title,
            actionType = "DELETE_MUDIK_PASSENGER",
            description = "Batalkan Tiket Mudik: ${target.studentName}."
        )
        core.triggerAutoSyncSnapshot("Batalkan mudik ${target.studentName}")
    }

    fun togglePassengerBoarding(passengerId: String) {
        _mudikPassengers.value = _mudikPassengers.value.map {
            if (it.id == passengerId) {
                val newStatus = if (it.statusBoarding == MudikBoardingStatus.SUDAH_NAIK_BUS) {
                    MudikBoardingStatus.BELUM
                } else {
                    MudikBoardingStatus.SUDAH_NAIK_BUS
                }
                it.copy(statusBoarding = newStatus)
            } else it
        }
        val updated = _mudikPassengers.value.find { it.id == passengerId }
        if (updated != null) {
            syncMudikPassengerToCloud(updated)
            core.triggerAutoSyncSnapshot("Boarding ${updated.studentName}: ${updated.statusBoarding.title}")
        }
    }

    fun togglePassengerPayment(passengerId: String) {
        _mudikPassengers.value = _mudikPassengers.value.map {
            if (it.id == passengerId) {
                val newStatus = if (it.statusPembayaran == MudikPaymentStatus.LUNAS) {
                    MudikPaymentStatus.BELUM_LUNAS
                } else {
                    MudikPaymentStatus.LUNAS
                }
                it.copy(statusPembayaran = newStatus)
            } else it
        }
        val updated = _mudikPassengers.value.find { it.id == passengerId }
        if (updated != null) {
            syncMudikPassengerToCloud(updated)
            core.triggerAutoSyncSnapshot("Status bayar mudik ${updated.studentName}: ${updated.statusPembayaran.title}")
        }
    }

    fun getPassengersForFleet(fleetId: String): List<MudikPassenger> {
        return _mudikPassengers.value.filter { it.mudikFleetId == fleetId }
    }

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
    ) {
        val now = System.currentTimeMillis()
        var updatedFleet: MudikFleet? = null
        _mudikFleets.value = _mudikFleets.value.map { fleet ->
            if (fleet.id == fleetId) {
                val next = fleet.copy(
                    currentLat = latitude ?: fleet.currentLat,
                    currentLng = longitude ?: fleet.currentLng,
                    speedKmh = speedKmh,
                    headingDeg = headingDeg,
                    accuracyMeters = accuracyMeters,
                    currentCheckpoint = checkpoint ?: fleet.currentCheckpoint,
                    isGpsLive = isGpsLive,
                    gpsUpdatedAt = if (latitude != null && longitude != null) now else fleet.gpsUpdatedAt,
                    trackedByUser = trackedByUser
                )
                updatedFleet = next
                next
            } else fleet
        }
        updatedFleet?.let { fleet ->
            syncMudikFleetToCloud(fleet)
        }
    }

    // Cloud Sync Helpers
    internal fun syncLeaveToCloud(leave: LeaveRequest) = syncDocToCloud(
        collection = "leave_requests",
        docId = leave.id,
        data = mapOf(
            "id" to leave.id,
            "studentId" to leave.studentId,
            "studentName" to leave.studentName,
            "leaveType" to leave.leaveType,
            "reason" to leave.reason,
            "startDate" to leave.startDate,
            "endDate" to leave.endDate,
            "destination" to leave.destination,
            "status" to leave.status.name,
            "submissionDate" to leave.submissionDate,
            "approvedBy" to (leave.approvedBy ?: ""),
            "responseNotes" to (leave.responseNotes ?: ""),
            "returnDeadlineMillis" to leave.returnDeadlineMillis,
            "returnedAtMillis" to (leave.returnedAtMillis ?: 0L),
            "isOverstayRecordedToTakziran" to leave.isOverstayRecordedToTakziran,
            "updatedAt" to System.currentTimeMillis()
        )
    )

    fun syncTakziranToCloud(takziran: TakziranItem) = syncDocToCloud(
        collection = "takziran_list",
        docId = takziran.id,
        requireAutoSync = false,
        data = mapOf(
            "id" to takziran.id,
            "studentId" to takziran.studentId,
            "studentName" to takziran.studentName,
            "className" to takziran.className,
            "scoreAtAssignment" to takziran.scoreAtAssignment,
            "punishmentDescription" to takziran.punishmentDescription,
            "assignedBy" to takziran.assignedBy,
            "dateAssigned" to takziran.dateAssigned,
            "status" to takziran.status.name,
            "notes" to takziran.notes,
            "attendanceViolationDetails" to takziran.attendanceViolationDetails.map { d ->
                mapOf(
                    "recordId" to d.recordId,
                    "moduleLabel" to d.moduleLabel,
                    "activityTitle" to d.activityTitle,
                    "date" to d.date,
                    "statusLabel" to d.statusLabel,
                    "detailInfo" to d.detailInfo
                )
            },
            "syncedAt" to System.currentTimeMillis()
        )
    )

    fun syncHealthRecordToCloud(record: HealthRecord) = syncDocToCloud(
        collection = "health_records",
        docId = record.id,
        data = mapOf(
            "id" to record.id,
            "studentId" to record.studentId,
            "studentName" to record.studentName,
            "studentNis" to record.studentNis,
            "className" to record.className,
            "roomName" to record.roomName,
            "complaint" to record.complaint,
            "temperature" to record.temperature,
            "diagnosis" to record.diagnosis,
            "treatment" to record.treatment,
            "bedNumber" to record.bedNumber,
            "admissionDate" to record.admissionDate,
            "nurseName" to record.nurseName,
            "status" to record.status.name,
            "notes" to record.notes,
            "updatedAt" to System.currentTimeMillis()
        )
    )

    fun syncLaundryItemToCloud(item: LaundryItem) = syncDocToCloud(
        collection = "laundry_items",
        docId = item.id,
        data = mapOf(
            "id" to item.id,
            "bagCode" to item.bagCode,
            "studentId" to item.studentId,
            "studentName" to item.studentName,
            "studentNis" to item.studentNis,
            "className" to item.className,
            "roomName" to item.roomName,
            "weightKg" to item.weightKg,
            "itemDetails" to item.itemDetails,
            "receivedDate" to item.receivedDate,
            "estimatedFinishedDate" to item.estimatedFinishedDate,
            "status" to item.status.name,
            "updatedBy" to item.updatedBy,
            "notes" to item.notes,
            "updatedAt" to System.currentTimeMillis()
        )
    )

    fun syncConsulateRegionToCloud(region: ConsulateRegion) = syncDocToCloud(
        collection = "consulate_regions",
        docId = region.id,
        data = mapOf(
            "id" to region.id,
            "namaKonsulat" to region.namaKonsulat,
            "ketuaKonsulatSantri" to region.ketuaKonsulatSantri,
            "nomorKontakKoordinator" to region.nomorKontakKoordinator,
            "wilayahCakupan" to region.wilayahCakupan,
            "description" to region.description,
            "updatedAt" to System.currentTimeMillis()
        )
    )

    fun syncMudikFleetToCloud(fleet: MudikFleet) {
        val rawData: Map<String, Any?> = mapOf(
            "id" to fleet.id,
            "consulateId" to fleet.consulateId,
            "namaArmada" to fleet.namaArmada,
            "kapasitasKursi" to fleet.kapasitasKursi,
            "namaSopir" to fleet.namaSopir,
            "kontakSopir" to fleet.kontakSopir,
            "titikKumpulKeberangkatan" to fleet.titikKumpulKeberangkatan,
            "titikTurunAkhir" to fleet.titikTurunAkhir,
            "tanggalKeberangkatan" to fleet.tanggalKeberangkatan,
            "estimasiBiayaPerSantri" to fleet.estimasiBiayaPerSantri,
            "statusKeberangkatan" to fleet.statusKeberangkatan.name,
            "nomorPolisi" to fleet.nomorPolisi,
            "currentLat" to fleet.currentLat,
            "currentLng" to fleet.currentLng,
            "speedKmh" to fleet.speedKmh,
            "headingDeg" to fleet.headingDeg.toDouble(),
            "accuracyMeters" to fleet.accuracyMeters.toDouble(),
            "currentCheckpoint" to fleet.currentCheckpoint,
            "isGpsLive" to fleet.isGpsLive,
            "gpsUpdatedAt" to fleet.gpsUpdatedAt,
            "trackedByUser" to fleet.trackedByUser,
            "destLat" to fleet.destLat,
            "destLng" to fleet.destLng,
            "updatedAt" to System.currentTimeMillis()
        )
        val nonNullData = buildMap<String, Any> {
            rawData.forEach { (k, v) -> if (v != null) put(k, v) }
        }
        syncDocToCloud(collection = "mudik_fleets", docId = fleet.id, data = nonNullData)
    }

    fun syncMudikPassengerToCloud(passenger: MudikPassenger) = syncDocToCloud(
        collection = "mudik_passengers",
        docId = passenger.id,
        data = mapOf(
            "id" to passenger.id,
            "mudikFleetId" to passenger.mudikFleetId,
            "studentId" to passenger.studentId,
            "studentName" to passenger.studentName,
            "studentClass" to passenger.studentClass,
            "dormRoom" to passenger.dormRoom,
            "guardianPhone" to passenger.guardianPhone,
            "titikTurunPilihan" to passenger.titikTurunPilihan,
            "statusPembayaran" to passenger.statusPembayaran.name,
            "statusBoarding" to passenger.statusBoarding.name,
            "nomorKursi" to passenger.nomorKursi,
            "catatanBarangBawaan" to passenger.catatanBarangBawaan,
            "updatedAt" to System.currentTimeMillis()
        )
    )

    internal fun pushAllToCloud() {
        _disciplineViolations.value.forEach {
            syncDisciplineViolationToCloud(it)
            syncSharedDisciplineRecordToCloud(it)
        }
        _disciplineAchievements.value.forEach { syncDisciplineAchievementToCloud(it) }
        _leaveRequests.value.forEach { syncLeaveToCloud(it) }
        _takziranList.value.forEach { syncTakziranToCloud(it) }
        _healthRecords.value.forEach { syncHealthRecordToCloud(it) }
        _laundryItems.value.forEach { syncLaundryItemToCloud(it) }
        _consulateRegions.value.forEach { syncConsulateRegionToCloud(it) }
        _mudikFleets.value.forEach { syncMudikFleetToCloud(it) }
        _mudikPassengers.value.forEach { syncMudikPassengerToCloud(it) }
    }

    internal fun attachListeners(
        db: FirebaseFirestore,
        activeListeners: MutableList<ListenerRegistration>
    ) {
        val activeUser = core._currentUser.value
        val isPersonalScope = core.isPersonalScopeFirestoreQuery()
        val linkedStudentId = activeUser.linkedStudentId?.takeIf { it.isNotBlank() }

        // Real-time listener utama terpusat untuk Takziran & Kedisiplinan:
        // pesantren_data/al_mustaqim/discipline_records (scoped by studentId for Guardian/Student)
        val sharedDisciplineCol = disciplineRecordsCollectionRef(db)
        val sharedDisciplineQuery = if (isPersonalScope) {
            linkedStudentId?.let { sharedDisciplineCol.whereEqualTo("studentId", it) }
        } else {
            sharedDisciplineCol
        }
        sharedDisciplineQuery?.addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                core.reportCloudPendingWrites(snapshot.metadata.hasPendingWrites())
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val remoteRecords = snapshot.documents.mapNotNull { parseViolationDoc(it) }
                _disciplineViolations.value = reconcileCollectionSnapshot(
                    localItems = _disciplineViolations.value,
                    remoteItems = remoteRecords,
                    isAuthoritativeFullSnapshot = isAuthoritative,
                    idSelector = { it.id }
                )
                mirrorViolationsToDisciplineRecords(_disciplineViolations.value)
                core.refreshAutoSyncMetrics("Sinkronisasi real-time discipline_records dari Cloud (${_disciplineViolations.value.size} catatan)")
            } catch (e: Exception) {
                Log.w("DisciplineLeaveRepo", "Discipline records snapshot parse error", e)
            }
        }?.let { activeListeners.add(it) }

        // Real-time listener untuk Notifikasi Takziran & Kedisiplinan:
        // pesantren_data/al_mustaqim/discipline_notifications (scoped by studentId for Guardian/Student)
        val discNotifCol = DisciplineNotificationService.collectionRef(db)
        val discNotifQuery = if (isPersonalScope) {
            linkedStudentId?.let { discNotifCol.whereEqualTo("studentId", it) }
        } else {
            discNotifCol
        }
        discNotifQuery?.addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val remoteItems = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    val stId = doc.getString("studentId") ?: return@mapNotNull null
                    if (id.isBlank() || stId.isBlank() || stId in core.legacyDemoIds) return@mapNotNull null
                    DisciplineNotification(
                        id = id,
                        studentId = stId,
                        nis = doc.getString("nis") ?: "-",
                        studentName = doc.getString("studentName") ?: "Santri",
                        className = doc.getString("className") ?: "",
                        eventType = doc.getString("eventType") ?: DisciplineNotificationEventType.TAKZIRAN_RECAP.code,
                        title = doc.getString("title") ?: "Info Takziran",
                        message = doc.getString("message") ?: "",
                        activitySummary = doc.getString("activitySummary") ?: "",
                        activeViolationCount = (doc.get("activeViolationCount") as? Number)?.toInt() ?: 0,
                        completedCount = (doc.get("completedCount") as? Number)?.toInt() ?: 0,
                        points = (doc.get("points") as? Number)?.toInt() ?: 0,
                        statusLabel = doc.getString("statusLabel") ?: "Aktif Pembinaan",
                        recordedBy = doc.getString("recordedBy") ?: "Pengurus Keamanan",
                        recordedByRole = doc.getString("recordedByRole") ?: "Pengurus",
                        date = doc.getString("date") ?: "",
                        timestamp = doc.getString("timestamp") ?: "",
                        isRead = doc.getBoolean("isRead") ?: false,
                        recordedAtMillis = (doc.get("recordedAtMillis") as? Number)?.toLong() ?: 0L
                    )
                }
                DisciplineNotificationService.instance.reconcileRemoteNotifications(
                    remoteItems = remoteItems,
                    currentUser = activeUser,
                    context = core.getAppContext(),
                    isAuthoritativeFullSnapshot = isAuthoritative
                )
            } catch (e: Exception) {
                Log.w("DisciplineLeaveRepo", "Discipline notifications snapshot parse error", e)
            }
        }?.let { activeListeners.add(it) }

        // Real-time listener fallback untuk koleksi legacy Discipline Violations (scoped by studentId for Guardian/Student)
        val violationsQuery = if (isPersonalScope) {
            linkedStudentId?.let { db.collection("discipline_violations").whereEqualTo("studentId", it) }
        } else {
            db.collection("discipline_violations")
        }
        violationsQuery?.addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val remoteViolations = snapshot.documents.mapNotNull { parseViolationDoc(it) }.distinctBy { it.id }
                // Hanya dipakai sebagai fallback apabila koleksi utama discipline_records masih kosong (tidak menggabungkan data lama)
                if (remoteViolations.isNotEmpty() && _disciplineViolations.value.isEmpty()) {
                    _disciplineViolations.value = remoteViolations
                    mirrorViolationsToDisciplineRecords(remoteViolations)
                }
                core.refreshAutoSyncMetrics("Sinkronisasi real-time poin kedisiplinan dari Firestore (${_disciplineViolations.value.size} data)")
            } catch (e: Exception) {
                Log.w("DisciplineLeaveRepo", "Discipline violations snapshot parse error", e)
            }
        }?.let { activeListeners.add(it) }

        // Real-time listener for Discipline Achievements (scoped by studentId for Guardian/Student)
        val achievementsQuery = if (isPersonalScope) {
            linkedStudentId?.let { db.collection("discipline_achievements").whereEqualTo("studentId", it) }
        } else {
            db.collection("discipline_achievements")
        }
        achievementsQuery?.addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val remoteAchievements = snapshot.documents.mapNotNull { parseAchievementDoc(it) }
                _disciplineAchievements.value = reconcileCollectionSnapshot(
                    localItems = _disciplineAchievements.value,
                    remoteItems = remoteAchievements,
                    isAuthoritativeFullSnapshot = isAuthoritative,
                    idSelector = { it.id }
                )
                core.refreshAutoSyncMetrics("Sinkronisasi real-time prestasi & reward santri dari Firestore (${_disciplineAchievements.value.size} data)")
            } catch (e: Exception) {
                Log.w("DisciplineLeaveRepo", "Discipline achievements snapshot parse error", e)
            }
        }?.let { activeListeners.add(it) }

        // Real-time listener for Takziran List (scoped by studentId for Guardian/Student)
        val takziranQuery = if (isPersonalScope) {
            linkedStudentId?.let { db.collection("takziran_list").whereEqualTo("studentId", it) }
        } else {
            db.collection("takziran_list")
        }
        takziranQuery?.addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val remoteTakziran = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    if (id in core.legacyDemoIds) return@mapNotNull null
                    val stId = doc.getString("studentId") ?: return@mapNotNull null
                    if (stId in core.legacyDemoIds) return@mapNotNull null
                    val statusStr = doc.getString("status") ?: TakziranStatus.MENUNGGU.name
                    val status = runCatching { TakziranStatus.valueOf(statusStr) }.getOrDefault(TakziranStatus.MENUNGGU)
                    val rawViolDetails = (doc.get("attendanceViolationDetails") as? List<*>)
                        ?.mapNotNull { entry ->
                            val map = entry as? Map<*, *> ?: return@mapNotNull null
                            val actTitle = (map["activityTitle"] as? String).orEmpty()
                            if (actTitle.isBlank()) return@mapNotNull null
                            TakziranAttendanceViolationDetail(
                                recordId = (map["recordId"] as? String).orEmpty(),
                                moduleLabel = (map["moduleLabel"] as? String).orEmpty(),
                                activityTitle = actTitle,
                                date = (map["date"] as? String).orEmpty(),
                                statusLabel = (map["statusLabel"] as? String).orEmpty().ifBlank { "Alpa" },
                                detailInfo = (map["detailInfo"] as? String).orEmpty()
                            )
                        } ?: emptyList()
                    TakziranItem(
                        id = id,
                        studentId = stId,
                        studentName = doc.getString("studentName") ?: "Santri",
                        className = doc.getString("className") ?: "",
                        scoreAtAssignment = doc.getDouble("scoreAtAssignment") ?: 0.0,
                        punishmentDescription = doc.getString("punishmentDescription") ?: "",
                        assignedBy = doc.getString("assignedBy") ?: "Pengurus Keamanan",
                        dateAssigned = doc.getString("dateAssigned") ?: "",
                        status = status,
                        notes = doc.getString("notes") ?: "",
                        attendanceViolationDetails = rawViolDetails
                    )
                }
                _takziranList.value = reconcileCollectionSnapshot(
                    localItems = _takziranList.value,
                    remoteItems = remoteTakziran,
                    isAuthoritativeFullSnapshot = isAuthoritative,
                    idSelector = { it.id }
                )
                core.refreshAutoSyncMetrics("Daftar takziran tersinkron (${_takziranList.value.size})")
            } catch (e: Exception) {
                Log.w("DisciplineLeaveRepo", "Takziran snapshot parse error", e)
            }
        }?.let { activeListeners.add(it) }

        // Real-time listener for Leave Requests (Pengurus / Admin per Firestore rules)
        if (!isPersonalScope) {
            val leavesReg = db.collection("leave_requests").addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                try {
                    core.reportCloudPendingWrites(snapshot.metadata.hasPendingWrites())
                    val isAuthoritative = !snapshot.metadata.isFromCache
                    if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                    val remoteLeaves = snapshot.documents.mapNotNull { doc ->
                        val id = doc.getString("id") ?: doc.id
                        if (id in core.legacyDemoIds) return@mapNotNull null
                        val studentId = doc.getString("studentId") ?: return@mapNotNull null
                        if (studentId in core.legacyDemoIds) return@mapNotNull null
                        val studentName = doc.getString("studentName") ?: "Santri"
                        val leaveType = doc.getString("leaveType") ?: "Izin Pulang"
                        val reason = doc.getString("reason") ?: ""
                        val startDate = doc.getString("startDate") ?: ""
                        val endDate = doc.getString("endDate") ?: ""
                        val destination = doc.getString("destination") ?: ""
                        val statusStr = doc.getString("status") ?: "PENDING"
                        val status = runCatching { LeaveStatus.valueOf(statusStr) }.getOrDefault(LeaveStatus.PENDING)
                        val submissionDate = doc.getString("submissionDate") ?: "Hari ini"
                        val approvedBy = doc.getString("approvedBy")?.takeIf { it.isNotBlank() }
                        val responseNotes = doc.getString("responseNotes")?.takeIf { it.isNotBlank() }
                        val returnDeadlineMillis = (doc.get("returnDeadlineMillis") as? Number)?.toLong() ?: 0L
                        val returnedRaw = (doc.get("returnedAtMillis") as? Number)?.toLong() ?: 0L
                        val returnedAtMillis = returnedRaw.takeIf { it > 0L }
                        val isOverstayRecorded = doc.getBoolean("isOverstayRecordedToTakziran") ?: false
                        LeaveRequest(
                            id = id,
                            studentId = studentId,
                            studentName = studentName,
                            leaveType = leaveType,
                            reason = reason,
                            startDate = startDate,
                            endDate = endDate,
                            destination = destination,
                            status = status,
                            submissionDate = submissionDate,
                            approvedBy = approvedBy,
                            responseNotes = responseNotes,
                            returnDeadlineMillis = returnDeadlineMillis,
                            returnedAtMillis = returnedAtMillis,
                            isOverstayRecordedToTakziran = isOverstayRecorded
                        )
                    }
                    _leaveRequests.value = reconcileCollectionSnapshot(
                        localItems = _leaveRequests.value,
                        remoteItems = remoteLeaves,
                        isAuthoritativeFullSnapshot = isAuthoritative,
                        idSelector = { it.id }
                    )
                    core.refreshAutoSyncMetrics("Data izin tersinkron (${_leaveRequests.value.size})")
                } catch (e: Exception) {
                    Log.w("DisciplineLeaveRepo", "Leave requests snapshot parse error", e)
                }
            }
            activeListeners.add(leavesReg)
        }

        // Real-time Health Records (UKS) Listener (scoped by studentId for Guardian/Student)
        val healthQuery = if (isPersonalScope) {
            linkedStudentId?.let { db.collection("health_records").whereEqualTo("studentId", it) }
        } else {
            db.collection("health_records")
        }
        healthQuery?.addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val remoteList = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    if (id in core.legacyDemoIds) return@mapNotNull null
                    val stId = doc.getString("studentId") ?: return@mapNotNull null
                    if (stId in core.legacyDemoIds) return@mapNotNull null
                    val statusStr = doc.getString("status") ?: "RAWAT_INAP"
                    val status = runCatching { HealthStatus.valueOf(statusStr) }.getOrDefault(HealthStatus.RAWAT_INAP)
                    HealthRecord(
                        id = id,
                        studentId = stId,
                        studentName = doc.getString("studentName") ?: "Santri",
                        studentNis = doc.getString("studentNis") ?: "",
                        className = doc.getString("className") ?: "",
                        roomName = doc.getString("roomName") ?: "",
                        complaint = doc.getString("complaint") ?: "",
                        temperature = doc.getDouble("temperature") ?: 36.8,
                        diagnosis = doc.getString("diagnosis") ?: "",
                        treatment = doc.getString("treatment") ?: "",
                        bedNumber = doc.getString("bedNumber") ?: "Bed UKS #01",
                        admissionDate = doc.getString("admissionDate") ?: SimpRepository.currentDateFormatted(),
                        nurseName = doc.getString("nurseName") ?: "Siti Rohmah, A.Md.Kep.",
                        status = status,
                        notes = doc.getString("notes") ?: ""
                    )
                }
                _healthRecords.value = reconcileCollectionSnapshot(
                    localItems = _healthRecords.value,
                    remoteItems = remoteList,
                    isAuthoritativeFullSnapshot = isAuthoritative,
                    idSelector = { it.id }
                )
                core.refreshAutoSyncMetrics("Data UKS tersinkron (${_healthRecords.value.size})")
            } catch (e: Exception) {
                Log.w("DisciplineLeaveRepo", "Health records snapshot parse error", e)
            }
        }?.let { activeListeners.add(it) }

        // Real-time Laundry Items Listener (scoped by studentId for Guardian/Student)
        val laundryQuery = if (isPersonalScope) {
            linkedStudentId?.let { db.collection("laundry_items").whereEqualTo("studentId", it) }
        } else {
            db.collection("laundry_items")
        }
        laundryQuery?.addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val remoteList = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    if (id in core.legacyDemoIds) return@mapNotNull null
                    val stId = doc.getString("studentId") ?: return@mapNotNull null
                    if (stId in core.legacyDemoIds) return@mapNotNull null
                    val statusStr = doc.getString("status") ?: "ANTRIAN"
                    val status = runCatching { LaundryStatus.valueOf(statusStr) }.getOrDefault(LaundryStatus.ANTRIAN)
                    LaundryItem(
                        id = id,
                        bagCode = doc.getString("bagCode") ?: id,
                        studentId = stId,
                        studentName = doc.getString("studentName") ?: "Santri",
                        studentNis = doc.getString("studentNis") ?: "",
                        className = doc.getString("className") ?: "",
                        roomName = doc.getString("roomName") ?: "",
                        weightKg = doc.getDouble("weightKg") ?: 1.0,
                        itemDetails = doc.getString("itemDetails") ?: "",
                        receivedDate = doc.getString("receivedDate") ?: "",
                        estimatedFinishedDate = doc.getString("estimatedFinishedDate") ?: "",
                        status = status,
                        updatedBy = doc.getString("updatedBy") ?: "Petugas Laundry",
                        notes = doc.getString("notes") ?: ""
                    )
                }
                _laundryItems.value = reconcileCollectionSnapshot(
                    localItems = _laundryItems.value,
                    remoteItems = remoteList,
                    isAuthoritativeFullSnapshot = isAuthoritative,
                    idSelector = { it.id }
                )
                core.refreshAutoSyncMetrics("Data Laundry tersinkron (${_laundryItems.value.size})")
            } catch (e: Exception) {
                Log.w("DisciplineLeaveRepo", "Laundry items snapshot parse error", e)
            }
        }?.let { activeListeners.add(it) }

        // Consulate Regions Listener
        val consulateReg = db.collection("consulate_regions").addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val remoteList = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    val nama = doc.getString("namaKonsulat") ?: return@mapNotNull null
                    ConsulateRegion(
                        id = id,
                        namaKonsulat = nama,
                        ketuaKonsulatSantri = doc.getString("ketuaKonsulatSantri") ?: "",
                        nomorKontakKoordinator = doc.getString("nomorKontakKoordinator") ?: "",
                        wilayahCakupan = doc.getString("wilayahCakupan") ?: "",
                        description = doc.getString("description") ?: ""
                    )
                }
                _consulateRegions.value = reconcileCollectionSnapshot(
                    localItems = _consulateRegions.value,
                    remoteItems = remoteList,
                    isAuthoritativeFullSnapshot = isAuthoritative && remoteList.isNotEmpty(),
                    idSelector = { it.id }
                )
            } catch (e: Exception) {
                Log.w("DisciplineLeaveRepo", "Consulate regions snapshot parse error", e)
            }
        }
        activeListeners.add(consulateReg)

        // Mudik Fleets Listener
        val fleetsReg = db.collection("mudik_fleets").addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val remoteList = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    val namaArmada = doc.getString("namaArmada") ?: return@mapNotNull null
                    val statusStr = doc.getString("statusKeberangkatan") ?: "PERSIAPAN"
                    val status = runCatching { MudikFleetStatus.valueOf(statusStr) }.getOrDefault(MudikFleetStatus.PERSIAPAN)
                    MudikFleet(
                        id = id,
                        consulateId = doc.getString("consulateId") ?: "",
                        namaArmada = namaArmada,
                        kapasitasKursi = (doc.getLong("kapasitasKursi") ?: 50L).toInt(),
                        namaSopir = doc.getString("namaSopir") ?: "",
                        kontakSopir = doc.getString("kontakSopir") ?: "",
                        titikKumpulKeberangkatan = doc.getString("titikKumpulKeberangkatan") ?: "Lapangan Utama Ponpes Al-Mustaqim",
                        titikTurunAkhir = doc.getString("titikTurunAkhir") ?: "",
                        tanggalKeberangkatan = doc.getString("tanggalKeberangkatan") ?: "",
                        estimasiBiayaPerSantri = doc.getLong("estimasiBiayaPerSantri") ?: 250_000L,
                        statusKeberangkatan = status,
                        nomorPolisi = doc.getString("nomorPolisi") ?: "",
                        currentLat = doc.getDouble("currentLat"),
                        currentLng = doc.getDouble("currentLng"),
                        speedKmh = doc.getDouble("speedKmh") ?: 0.0,
                        headingDeg = (doc.getDouble("headingDeg") ?: 0.0).toFloat(),
                        accuracyMeters = (doc.getDouble("accuracyMeters") ?: 0.0).toFloat(),
                        currentCheckpoint = doc.getString("currentCheckpoint") ?: "",
                        isGpsLive = doc.getBoolean("isGpsLive") ?: false,
                        gpsUpdatedAt = doc.getLong("gpsUpdatedAt") ?: 0L,
                        trackedByUser = doc.getString("trackedByUser") ?: "",
                        destLat = doc.getDouble("destLat"),
                        destLng = doc.getDouble("destLng")
                    )
                }
                _mudikFleets.value = reconcileCollectionSnapshot(
                    localItems = _mudikFleets.value,
                    remoteItems = remoteList,
                    isAuthoritativeFullSnapshot = isAuthoritative,
                    idSelector = { it.id }
                )
            } catch (e: Exception) {
                Log.w("DisciplineLeaveRepo", "Mudik fleets snapshot parse error", e)
            }
        }
        activeListeners.add(fleetsReg)

        // Mudik Passengers Listener (scoped by studentId for Guardian/Student)
        val passengersQuery = if (isPersonalScope) {
            linkedStudentId?.let { db.collection("mudik_passengers").whereEqualTo("studentId", it) }
        } else {
            db.collection("mudik_passengers")
        }
        passengersQuery?.addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val remoteList = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    if (id in core.legacyDemoIds) return@mapNotNull null
                    val stId = doc.getString("studentId") ?: return@mapNotNull null
                    if (stId in core.legacyDemoIds) return@mapNotNull null
                    val payStr = doc.getString("statusPembayaran") ?: "BELUM_LUNAS"
                    val payStatus = runCatching { MudikPaymentStatus.valueOf(payStr) }.getOrDefault(MudikPaymentStatus.BELUM_LUNAS)
                    val boardStr = doc.getString("statusBoarding") ?: "BELUM"
                    val boardStatus = runCatching { MudikBoardingStatus.valueOf(boardStr) }.getOrDefault(MudikBoardingStatus.BELUM)
                    MudikPassenger(
                        id = id,
                        mudikFleetId = doc.getString("mudikFleetId") ?: "",
                        studentId = stId,
                        studentName = doc.getString("studentName") ?: "Santri",
                        studentClass = doc.getString("studentClass") ?: "",
                        dormRoom = doc.getString("dormRoom") ?: "",
                        guardianPhone = doc.getString("guardianPhone") ?: "",
                        titikTurunPilihan = doc.getString("titikTurunPilihan") ?: "",
                        statusPembayaran = payStatus,
                        statusBoarding = boardStatus,
                        nomorKursi = doc.getString("nomorKursi") ?: "",
                        catatanBarangBawaan = doc.getString("catatanBarangBawaan") ?: "1 Koper / Tas Besar"
                    )
                }
                _mudikPassengers.value = reconcileCollectionSnapshot(
                    localItems = _mudikPassengers.value,
                    remoteItems = remoteList,
                    isAuthoritativeFullSnapshot = isAuthoritative,
                    idSelector = { it.id }
                )
            } catch (e: Exception) {
                Log.w("DisciplineLeaveRepo", "Mudik passengers snapshot parse error", e)
            }
        }?.let { activeListeners.add(it) }
    }

    companion object {
        const val DISCIPLINE_RECORDS_COLLECTION_PATH = "pesantren_data/al_mustaqim/discipline_records"
        private val NON_ALNUM_SESSION_REGEX = Regex("[^a-z0-9]+")

        fun disciplineRecordsCollectionRef(db: FirebaseFirestore) =
            db.collection("pesantren_data")
                .document("al_mustaqim")
                .collection("discipline_records")

        fun buildDeterministicAttendanceViolationId(
            studentId: String,
            date: String,
            sessionId: String
        ): String {
            val st = studentId.trim().lowercase(Locale.ROOT)
                .replace(NON_ALNUM_SESSION_REGEX, "_")
                .trim('_')
                .ifBlank { "santri" }
            val dt = date.trim().lowercase(Locale.ROOT)
                .replace(NON_ALNUM_SESSION_REGEX, "_")
                .trim('_')
                .ifBlank { "tgl" }
            val ses = sessionId.trim().lowercase(Locale.ROOT)
                .replace(NON_ALNUM_SESSION_REGEX, "_")
                .trim('_')
                .ifBlank { "sesi" }
            return "${st}_${dt}_${ses}"
        }
    }
}

