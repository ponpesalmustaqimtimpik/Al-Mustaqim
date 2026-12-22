package com.example.data.model

enum class TakziranStatus(val label: String) {
    BELUM_DITETAPKAN("Perlu Penetapan Takzir"),
    MENUNGGU("Belum Dijalani"),
    SEDANG_DIJALANI("Sedang Dijalani"),
    SELESAI("Selesai (Lunas)")
}

data class TakziranAttendanceViolationDetail(
    val recordId: String = "",
    val moduleLabel: String = "",
    val activityTitle: String = "",
    val date: String = "",
    val statusLabel: String = "Alpa",
    val detailInfo: String = ""
)

data class TakziranItem(
    val id: String,
    val studentId: String,
    val studentName: String,
    val className: String = "",
    val scoreAtAssignment: Double,
    val punishmentDescription: String,
    val assignedBy: String,
    val dateAssigned: String,
    val status: TakziranStatus = TakziranStatus.MENUNGGU,
    val notes: String = "",
    val attendanceViolationDetails: List<TakziranAttendanceViolationDetail> = emptyList()
)

data class StudentActivityScore(
    val studentId: String,
    val studentName: String,
    val nis: String = "-",
    val className: String = "-",
    val roomName: String = "-",
    val attendanceScore: Double = 100.0,
    val jamaahScore: Double = 100.0,
    val hafalanScore: Double = 100.0,
    val disciplineScore: Double = 100.0,
    val customScoreModifier: Double = 0.0,
    val totalScore: Double = 100.0,
    val isTakziranRequired: Boolean = false,
    val statusLabel: String = "TERTIB & BAIK",
    val activeTakziran: TakziranItem? = null
)
