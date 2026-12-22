package com.example.data.model

import kotlin.math.roundToInt

/**
 * Model data pencatatan nilai evaluasi Madrasah Diniyah (Madin) per santri per kitab.
 */
data class MadinScoreRecord(
    val id: String,
    val studentId: String,
    val studentName: String,
    val studentNis: String = "",
    val classId: String, // e.g. "cls_01" (Kelas 1 Ula)
    val className: String, // e.g. "Kelas 1 Ula"
    val kitabId: String, // e.g. "ktb_01"
    val kitabTitle: String, // e.g. "Mabadi' Al-Fiqhiyyah Juz 1"
    val kitabCategory: String = "Fiqih",
    val teacherName: String = "Ust. M. Syafi'i",
    val dailyScore: Int = 85, // Nilai Harian / Kehadiran & Setoran Kitab (Bobot 40%)
    val examScore: Int = 88, // Nilai Imtihan Semester / Ujian Kitab (Bobot 60%)
    val semester: String = "Semester 1",
    val academicYear: String = "2026/2027",
    val notes: String = "Hafalan matan lancar, pemahaman kaidah baik.",
    val recordedBy: String = "Wali Kelas Madin",
    val updatedAt: Long = System.currentTimeMillis()
) {
    /**
     * Nilai Akhir Gabungan: 40% Nilai Harian + 60% Nilai Ujian Imtihan
     */
    val finalScore: Int
        get() = (dailyScore * 0.40f + examScore * 0.60f).roundToInt()

    /**
     * Predikat Prestasi Akademik Kitab Kuning Standar Pesantren
     */
    val predikat: String
        get() = when {
            finalScore >= 90 -> "Mumtaz (A)"
            finalScore >= 80 -> "Jayyid Jiddan (B+)"
            finalScore >= 70 -> "Jayyid (B)"
            finalScore >= 60 -> "Maqbul (C)"
            else -> "Rasib (D)"
        }

    val isPassed: Boolean
        get() = finalScore >= 60
}

/**
 * Rekap nilai E-Rapor per santri mencakup semua kitab yang dipelajari di kelasnya
 */
data class SantriMadinReportSummary(
    val student: Student,
    val scores: List<MadinScoreRecord>,
    val averageScore: Double,
    val overallPredikat: String,
    val rankInClass: Int = 1,
    val totalStudentsInClass: Int = 25
)
