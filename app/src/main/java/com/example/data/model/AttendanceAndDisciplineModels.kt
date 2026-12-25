package com.example.data.model

import java.util.Locale

enum class AttendanceStatus(val label: String, val code: String) {
    HADIR("Hadir", "H"),
    SAKIT("Sakit", "S"),
    IZIN("Izin", "I"),
    TERLAMBAT("Terlambat", "T"),
    ALPA("Alpa", "A")
}

data class AttendanceRecord(
    val id: String,
    val studentId: String,
    val studentName: String,
    val sessionName: String, // e.g. "Halaqah Al-Qur'an Pagi", "Madrasah Diniyah", "Kajian Kitab Sore", "Absensi Asrama Malam"
    val status: AttendanceStatus,
    val date: String, // "28 Okt 2026"
    val notes: String = ""
)

// FORMAL SCHOOL ATTENDANCE MODEL (SMP/MTs/SMA/MA)
data class SchoolAttendanceRecord(
    val id: String,
    val studentId: String,
    val studentName: String,
    val className: String, // e.g. "Kelas 7 MTs A", "Kelas 8 MTs B", "Kelas 10 MA IPA"
    val subjectName: String, // e.g. "Matematika", "Bahasa Arab", "Fiqih", "Bahasa Inggris", "IPA Terpadu"
    val periodName: String, // e.g. "Jam Ke-1 & 2 (07:30 - 09:00 WIB)"
    val teacherName: String, // e.g. "Ust. Ahmad S.Pd."
    val status: AttendanceStatus = AttendanceStatus.HADIR,
    val date: String,
    val notes: String = ""
)

data class DisciplineRecord(
    val id: String,
    val studentId: String,
    val studentName: String,
    val category: String, // "Ringan", "Sedang", "Berat"
    val violation: String,
    val sanction: String, // e.g. "Membaca Surah Yasin 3x", "Teguran tertulis & piket masjid"
    val date: String,
    val recordedBy: String,
    val status: String = TakziranSanctionStatus.PENDING.label, // "Belum Dijalani", "Proses", "Selesai"
    val activityName: String = "",
    val activityCategory: String = DisciplineActivityCategories.TATA_TERTIB_UMUM,
    val incidentTime: String = "",
    val location: String = "",
    val chronologyNote: String = "",
    val sanctionDescription: String = "",
    val sanctionStatus: TakziranSanctionStatus = TakziranSanctionStatus.PENDING,
    val completedAt: String = "",
    val verifiedBy: String = "",
    val points: Int = 0,
    val sourceAttendanceId: String = ""
) {
    val effectiveActivityName: String
        get() = activityName.ifBlank { violation }
    val effectiveIncidentTime: String
        get() = incidentTime.ifBlank { date }
    val effectiveSanctionDescription: String
        get() = sanctionDescription.ifBlank { sanction }
    val effectiveLocation: String
        get() = location.ifBlank { "Lingkungan Pesantren" }
}

enum class LeaveStatus(val label: String) {
    PENDING("Menunggu Persetujuan"),
    APPROVED("Disetujui Pengurus"),
    REJECTED("Ditolak")
}

enum class LeaveReturnStatus(val label: String) {
    ON_TIME_SCHEDULED("Masa Izin Aktif"),
    REMINDER_2_HOURS("Pengingat < 2 Jam"),
    OVERSTAY("Overstay (Telat Kembali)"),
    RETURNED("Sudah Kembali")
}

data class LeaveDeadlineEvaluation(
    val request: LeaveRequest,
    val returnStatus: LeaveReturnStatus,
    val deadlineMillis: Long,
    val remainingMinutes: Long = 0L,
    val overdueMinutes: Long = 0L,
    val exceedsTolerance: Boolean = false
)

data class LeaveRequest(
    val id: String,
    val studentId: String,
    val studentName: String,
    val leaveType: String, // "Izin Pulang Kampung", "Izin Berobat ke RS", "Izin Keperluan Keluarga"
    val reason: String,
    val startDate: String,
    val endDate: String,
    val destination: String,
    val status: LeaveStatus = LeaveStatus.PENDING,
    val submissionDate: String,
    val approvedBy: String? = null,
    val responseNotes: String? = null,
    val returnDeadlineMillis: Long = 0L,
    val returnedAtMillis: Long? = null,
    val isOverstayRecordedToTakziran: Boolean = false
)

// ARSIP & EVALUASI PRESENSI MINGGUAN (HARI MINGGU RESET)
data class WeeklyStudentAttendanceSummary(
    val studentId: String,
    val studentName: String,
    val nis: String = "",
    val className: String = "",
    val hadirCount: Int = 0,
    val izinCount: Int = 0,
    val sakitCount: Int = 0,
    val terlambatCount: Int = 0,
    val alpaCount: Int = 0,
    val weeklyScoreDeduction: Double = 0.0,
    val finalWeeklyScore: Double = 100.0,
    val takziranGenerated: Boolean = false,
    val takziranDescription: String = ""
)

data class WeeklyAttendanceArchive(
    val id: String = "archive_${System.currentTimeMillis()}",
    val weekPeriodLabel: String,
    val sundayResetDate: String,
    val totalRecordsArchived: Int,
    val totalStudentsEvaluated: Int,
    val totalTakziranIssued: Int,
    val studentSummaries: List<WeeklyStudentAttendanceSummary>,
    val timestamp: Long = System.currentTimeMillis()
)

enum class AutoFillActivityType(val label: String) {
    JAMAAH("Shalat Jamaah"),
    MADIN("Madrasah Diniyah"),
    KEGIATAN("Kegiatan & Asrama")
}

enum class AutoFillSessionStatus(val label: String) {
    RECORDED_BY_OFFICER("Sudah Diabsen"),
    AUTO_FILLED("Terisi Otomatis (>2 Jam)"),
    WAITING_WITHIN_2H("Menunggu (<2 Jam)"),
    UPCOMING("Belum Dimulai")
}

data class ScheduledActivityAutoFillStatus(
    val id: String,
    val activityType: AutoFillActivityType,
    val title: String,
    val subtitle: String,
    val startHour: Int,
    val startMinute: Int,
    val deadlineHour: Int,
    val deadlineMinute: Int,
    val status: AutoFillSessionStatus,
    val recordedCount: Int = 0,
    val minutesRemainingOrOverdue: Int = 0,
    val sessionId: String = "",
    val className: String = ""
) {
    val startTimeFormatted: String
        get() = String.format(Locale.ROOT, "%02d:%02d WIB", startHour, startMinute)
    val deadlineTimeFormatted: String
        get() = String.format(Locale.ROOT, "%02d:%02d WIB", deadlineHour, deadlineMinute)
}

data class AutoFillAttendanceSummaryEvent(
    val id: String = "af_sum_${System.currentTimeMillis()}",
    val timestamp: String,
    val date: String,
    val filledActivities: List<String>,
    val filledActivityTypes: List<AutoFillActivityType>,
    val targetOfficers: List<String>,
    val totalStudentsPerSession: Int,
    val hadirCountPerSession: Int,
    val sakitCountPerSession: Int = 0,
    val izinCountPerSession: Int = 0,
    val triggerSource: String = ""
) {
    val summaryHeadline: String
        get() = "${filledActivities.size} kegiatan diisi otomatis (${hadirCountPerSession} Hadir" +
            (if (sakitCountPerSession > 0) ", $sakitCountPerSession Sakit" else "") +
            (if (izinCountPerSession > 0) ", $izinCountPerSession Izin" else "") + ")"
}

data class AutoFillWorkManagerStatus(
    val isScheduled: Boolean = true,
    val intervalHours: Int = 2,
    val lastCheckedAt: String = "Baru saja",
    val nextScheduledAt: String = "Setiap 2 Jam",
    val totalRunsCount: Int = 0,
    val totalAutoFilledSessionsCount: Int = 0,
    val lastRunResultSummary: String = "WorkManager aktif memantau 13 kegiatan harian setiap 2 jam"
)



