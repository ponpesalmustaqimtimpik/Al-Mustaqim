package com.example.data.model

import androidx.compose.ui.graphics.Color

// ==========================================
// 1. HEALTH / UKS DESK MODELS
// ==========================================
enum class HealthStatus(val label: String, val colorHex: Long) {
    RAWAT_INAP("Rawat Inap UKS", 0xFFD32F2F),       // Red
    ISTIRAHAT("Istirahat di Kamar", 0xFFF57C00),    // Orange/Amber
    PULANG_KE_ASRAMA("Sembuh", 0xFFEA580C), // Orange
    RUJUK_RS("Rujuk ke RS", 0xFF7B1FA2)   // Purple
}

data class HealthRecord(
    val id: String,
    val studentId: String,
    val studentName: String,
    val studentNis: String,
    val className: String,
    val roomName: String,
    val complaint: String, // Keluhan utama
    val temperature: Double = 36.8, // Suhu tubuh (°C)
    val diagnosis: String,
    val treatment: String, // Obat & tindakan
    val bedNumber: String = "Bed UKS #01",
    val admissionDate: String, // e.g. "28 Okt 2026, 08:30 WIB"
    val nurseName: String = "Siti Rohmah, A.Md.Kep.",
    val status: HealthStatus = HealthStatus.RAWAT_INAP,
    val notes: String = ""
)

// ==========================================
// 2. DISCIPLINE & ACHIEVEMENT MODELS
// ==========================================
enum class ViolationSeverity(val label: String, val basePoints: Int, val colorHex: Long) {
    RINGAN("Pelanggaran Ringan", 5, 0xFFFBC02D),   // Yellow
    SEDANG("Pelanggaran Sedang", 15, 0xFFF57C00),  // Orange
    BERAT("Pelanggaran Berat", 30, 0xFFD32F2F)     // Red
}

enum class TakziranSanctionStatus(val label: String) {
    PENDING("Belum Dijalani"),
    IN_PROGRESS("Proses"),
    COMPLETED("Selesai")
}

object DisciplineActivityCategories {
    const val IBADAH_JAMAAH = "Ibadah / Jamaah"
    const val MADRASAH_DINIYAH = "Madrasah Diniyah"
    const val KEBERSIHAN_PIKET = "Kebersihan & Piket"
    const val PERIZINAN_TELAT = "Perizinan / Telat Kembali"
    const val TATA_TERTIB_UMUM = "Tata Tertib Umum"

    val ALL = listOf(
        IBADAH_JAMAAH,
        MADRASAH_DINIYAH,
        KEBERSIHAN_PIKET,
        PERIZINAN_TELAT,
        TATA_TERTIB_UMUM
    )
}

data class DisciplineViolationItem(
    val id: String,
    val studentId: String,
    val violationTitle: String,
    val severity: ViolationSeverity,
    val points: Int,
    val sanction: String,
    val date: String,
    val reportedBy: String,
    val status: String = TakziranSanctionStatus.PENDING.label,
    val studentName: String = "",
    val activityName: String = "",
    val activityCategory: String = DisciplineActivityCategories.TATA_TERTIB_UMUM,
    val incidentTime: String = "",
    val location: String = "",
    val chronologyNote: String = "",
    val recordedBy: String = "",
    val sanctionDescription: String = "",
    val sanctionStatus: TakziranSanctionStatus = TakziranSanctionStatus.PENDING,
    val completedAt: String = "",
    val verifiedBy: String = "",
    val sourceAttendanceId: String = ""
) {
    val effectiveActivityName: String
        get() = activityName.ifBlank { violationTitle }
    val effectiveIncidentTime: String
        get() = incidentTime.ifBlank { date }
    val effectiveRecordedBy: String
        get() = recordedBy.ifBlank { reportedBy }
    val effectiveSanctionDescription: String
        get() = sanctionDescription.ifBlank { sanction }
    val effectiveLocation: String
        get() = location.ifBlank { "Lingkungan Pesantren" }
    val isSanctionCompleted: Boolean
        get() = sanctionStatus == TakziranSanctionStatus.COMPLETED ||
            status.equals("Selesai", ignoreCase = true) ||
            status.contains("Selesai", ignoreCase = true)

    fun toDisciplineRecord(fallbackStudentName: String = ""): DisciplineRecord = DisciplineRecord(
        id = id,
        studentId = studentId,
        studentName = studentName.ifBlank { fallbackStudentName.ifBlank { "Santri Al-Mustaqim" } },
        category = when (severity) {
            ViolationSeverity.RINGAN -> "Ringan"
            ViolationSeverity.SEDANG -> "Sedang"
            ViolationSeverity.BERAT -> "Berat"
        },
        violation = violationTitle,
        sanction = effectiveSanctionDescription,
        date = date,
        recordedBy = effectiveRecordedBy,
        status = sanctionStatus.label,
        activityName = effectiveActivityName,
        activityCategory = activityCategory,
        incidentTime = effectiveIncidentTime,
        location = effectiveLocation,
        chronologyNote = chronologyNote,
        sanctionDescription = effectiveSanctionDescription,
        sanctionStatus = sanctionStatus,
        completedAt = completedAt,
        verifiedBy = verifiedBy,
        points = points,
        sourceAttendanceId = sourceAttendanceId
    )
}

data class DisciplineAchievementItem(
    val id: String,
    val studentId: String,
    val achievementTitle: String,
    val category: String, // "Tahfidz", "Lomba Kaligrafi", "Kedisiplinan", "Bahasa Arab"
    val rewardPoints: Int = 10, // Mengurangi akumulasi poin atau reward poin kebaikan
    val date: String,
    val awardedBy: String,
    val notes: String = ""
)

data class StudentDisciplineSummary(
    val studentId: String,
    val studentName: String,
    val studentNis: String,
    val currentViolationPoints: Int,
    val maxAllowedPoints: Int = 100, // SP 1 pada 30 poin, SP 2 pada 60 poin, SP 3 pada 100 poin
    val totalAchievements: Int,
    val statusCategory: String = "Baik"
)

// ==========================================
// 3. LAUNDRY TRACKER MODELS
// ==========================================
enum class LaundryStatus(val title: String, val stepIndex: Int) {
    ANTRIAN("Antrian", 0),
    PROSES("Sedang Proses Cuci", 1),
    SIAP_DIAMBIL("Siap Diambil", 2),
    SELESAI("Sudah Diambil", 3)
}

data class LaundryItem(
    val id: String,
    val bagCode: String, // e.g. "K-024", "LND-09"
    val studentId: String,
    val studentName: String,
    val studentNis: String,
    val className: String,
    val roomName: String,
    val weightKg: Double,
    val itemDetails: String, // e.g. "2 Gamis, 3 Sarung, 4 Kaos, 2 Celana"
    val receivedDate: String, // e.g. "27 Okt 2026, 14:00"
    val estimatedFinishedDate: String, // e.g. "29 Okt 2026, 17:00"
    val status: LaundryStatus = LaundryStatus.ANTRIAN,
    val updatedBy: String = "Petugas Laundry Putri #01",
    val notes: String = ""
)

// ==========================================
// 4. FINANCE & BILLING PROOF MODELS
// ==========================================
enum class PaymentProofStatus(val label: String) {
    MENUNGGU_VERIFIKASI("Menunggu Verifikasi Bendahara"),
    DITERIMA("Diterima & Lunas"),
    DITOLAK("Ditolak (Bukti Tidak Sesuai)")
}

data class PaymentProofSubmission(
    val id: String,
    val invoiceId: String,
    val invoiceTitle: String,
    val studentId: String,
    val studentName: String,
    val guardianName: String,
    val amount: Long,
    val paymentMethod: String, // "DANA Indonesia", "QRIS DANA", "Transfer Bank BCA", "BSI", "Mandiri", "Potong Saldo Tabungan"
    val senderAccountName: String,
    val transferDate: String,
    val notes: String = "",
    val proofFileName: String = "bukti_transfer_dana.jpg",
    val proofImageUri: String = "",
    val danaReferenceId: String = "",
    val proofPurposeType: String = "TAGIHAN", // "TAGIHAN" atau "TOPUP_SALDO"
    val autoVerifiedBySystem: Boolean = false,
    val status: PaymentProofStatus = PaymentProofStatus.MENUNGGU_VERIFIKASI,
    val submittedAt: String,
    val verifiedBy: String? = null,
    val rejectionReason: String? = null
)

// ==========================================
// 5. GUARDIAN STUDENT ATTENDANCE REPORT
// ==========================================
data class GuardianStudentAttendanceSummary(
    val studentId: String,
    val studentName: String,
    val studentNis: String,
    val className: String,
    val roomName: String,
    val totalSessions: Int,
    val presentCount: Int,
    val sickCount: Int,
    val permitCount: Int,
    val lateCount: Int,
    val alphaCount: Int
) {
    val attendanceRatePercent: Double
        get() = if (totalSessions > 0) {
            ((presentCount.toDouble() + (lateCount.toDouble() * 0.8)) / totalSessions.toDouble()) * 100.0
        } else 100.0
}
