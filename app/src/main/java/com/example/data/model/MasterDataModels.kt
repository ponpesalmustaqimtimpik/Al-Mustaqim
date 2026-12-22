package com.example.data.model

data class MasterTeacher(
    val id: String,
    val nip: String,
    val name: String,
    val phone: String,
    val specialization: String,
    val assignedClass: String,
    val status: String = "Aktif",
    val notes: String = ""
)

data class MasterKitab(
    val id: String,
    val title: String,
    val author: String,
    val category: String,
    val targetClass: String,
    val description: String = ""
)

data class MadinWeeklyDaySlot(
    val dayName: String,
    val asharSubject: String,
    val asharKitab: String,
    val asharTeacher: String,
    val maghribSubject: String,
    val maghribKitab: String = "",
    val maghribTeacher: String = "",
    val isyaSubject: String,
    val isyaKitab: String,
    val isyaTeacher: String,
    val subuhSubject: String,
    val subuhKitab: String = "",
    val subuhTeacher: String = ""
)

data class MadinClassConfig(
    val id: String,
    val className: String,
    val room: String,
    val waliKelasName: String,
    val totalStudents: Int = 25,
    val session1Kitab: String,
    val session1Teacher: String,
    val session2Kitab: String,
    val session2Teacher: String,
    val session3Kitab: String = "Al Qur'an / Sholawat Al Barzanji",
    val session3Teacher: String = "Asatidz Madin",
    val session4Kitab: String,
    val session4Teacher: String,
    val academicYear: String = "2026/2027",
    val weeklySchedule: List<MadinWeeklyDaySlot> = emptyList()
)
