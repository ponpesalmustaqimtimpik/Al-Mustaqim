package com.example.data.model

enum class Gender(val label: String) {
    PUTRA("Putra"),
    PUTRI("Putri")
}

data class Student(
    val id: String,
    val nis: String, // Nomor Induk Santri
    val nisn: String,
    val fullName: String,
    val nickName: String,
    val gender: Gender,
    val birthPlaceDate: String,
    val address: String,
    val className: String, // e.g., "Kelas 1 Ula", "Kelas 2 Wustho"
    val roomName: String, // e.g., "Kamar Abu Bakar", "Kamar Umar"
    val halaqahGroup: String, // e.g., "Halaqah Tahfidz Ula"
    val guardianId: String,
    val guardianName: String,
    val guardianPhone: String,
    val guardianRelation: String, // "Ayah", "Ibu", "Wali"
    val entryYear: String,
    val status: String = "Aktif", // "Aktif", "Lulus", "Mukim", "Non-Mukim"
    val isBoarding: Boolean = true, // Mukim di asrama
    val currentJuz: Double = 0.0, // Progress hafalan dalam Juz (e.g. 5.5)
    val totalHafalanTarget: Int = 30, // Target 7 Juz
    val photoUri: String = "", // URI foto profil santri hasil tangkapan kamera
    val classId: String = "cls_01",
    val groupName: String = "",
    // Kredensial Akun Login Santri & Wali Santri (disimpan hanya sebagai hash SHA-256)
    val studentUsername: String = "",
    val studentPassword: String = "",
    val guardianUsername: String = "",
    val guardianPassword: String = "",
    val credentialsCreatedBy: String = "Super Admin (Den Bagus. widodo)",
    val credentialsUpdatedAt: String = "28 Okt 2026",
    val roomId: String = "",
    val dailyCanteenSpendingLimit: Long = 25_000L,
    val pocketMoney: Long = 0L,
    val debtAmount: Long = 0L,
    val schoolInfaqAmount: Long = 100_000L
) {
    val defaultCredentialSlug: String
        get() = nickName.ifBlank { fullName.substringBefore(" ") }
            .lowercase()
            .replace(Regex("[^a-z0-9]"), "")
            .ifBlank { id.takeLast(4).lowercase() }

    private fun isSha256Hex(value: String): Boolean =
        value.length == 64 && value.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }

    val effectiveStudentUsername: String
        get() = studentUsername.ifBlank { "santri.$defaultCredentialSlug" }

    val effectiveStudentPassword: String
        get() = studentPassword.trim()

    val isStudentPasswordConfigured: Boolean
        get() = studentPassword.trim().isNotBlank() && isSha256Hex(studentPassword.trim())

    val effectiveGuardianUsername: String
        get() = guardianUsername.ifBlank { "wali.$defaultCredentialSlug" }

    val effectiveGuardianPassword: String
        get() = guardianPassword.trim()

    val isGuardianPasswordConfigured: Boolean
        get() = guardianPassword.trim().isNotBlank() && isSha256Hex(guardianPassword.trim())
}

