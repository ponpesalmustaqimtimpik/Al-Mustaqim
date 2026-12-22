package com.example.data.model

import com.google.firebase.firestore.IgnoreExtraProperties

@IgnoreExtraProperties
data class Santri(
    val id: String = "",
    val nis: String = "",
    val name: String = "",
    val className: String = "Kelas 1 Ula",
    val roomName: String = "Kamar Al-Fatih 01",
    val guardianName: String = "",
    val guardianPhone: String = "",
    val status: String = "Aktif",
    val isBoarding: Boolean = true,
    val currentJuz: Double = 0.0,
    val targetJuz: Int = 30,
    val photoUri: String = ""
)

@IgnoreExtraProperties
data class TransaksiKeuangan(
    val id: String = "",
    val studentId: String = "",
    val studentName: String = "",
    val amount: Long = 0L,
    val type: String = "IN", // "IN" (Uang Masuk or "OUT" (Pengeluaran)
    val description: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val recordedBy: String = "",
    val referenceNo: String = ""
)

@IgnoreExtraProperties
data class AbsensiMadin(
    val id: String = "",
    val studentId: String = "",
    val studentName: String = "",
    val classId: String = "",
    val className: String = "Kelas 1 Ula",
    val timeSlot: String = "", // e.g. "Subuh (05:30 - 06:30)"
    val teacherName: String = "",
    val bookName: String = "", // Kitab Kuning e.g. "Safinatun Naja"
    val status: String = "HADIR", // "HADIR", "SAKIT", "IZIN", "TERLAMBAT", "ALPA"
    val date: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

@IgnoreExtraProperties
data class HafalanQuran(
    val id: String = "",
    val studentId: String = "",
    val studentName: String = "",
    val juzNumber: Int = 1,
    val surahName: String = "Al-Baqarah",
    val startVerse: Int = 1,
    val endVerse: Int = 20,
    val qualityRating: String = "Jayyid Jiddan", // "Mumtaz", "Jayyid Jiddan", "Jayyid", "Maqbul"
    val testStatus: String = "Lulus", // "Lulus", "Perbaikan", "Menunggu"
    val teacherName: String = "Ust. Ahmad Al-Hafidz, Lc.",
    val isMilestoneAchieved: Boolean = false, // e.g., milestone completion of 1 Juz, 5 Juz, 30 Juz
    val milestoneNotes: String = "",
    val dateRecorded: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

