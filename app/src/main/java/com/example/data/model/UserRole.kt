package com.example.data.model

import androidx.compose.ui.graphics.Color
import com.example.util.PasswordHasher

enum class UserRole(
    val code: String,
    val title: String,
    val description: String,
    val canManageSystem: Boolean,
    val canManageStudents: Boolean,
    val canManageHafalan: Boolean,
    val canManageAttendance: Boolean,
    val canManageFinance: Boolean,
    val canApproveLeaves: Boolean,
    val canManageMadinCurriculum: Boolean = false
) {
    SUPER_ADMIN(
        code = "super_admin",
        title = "Super Admin",
        description = "Kontrol penuh",
        canManageSystem = true,
        canManageStudents = true,
        canManageHafalan = true,
        canManageAttendance = true,
        canManageFinance = true,
        canApproveLeaves = true,
        canManageMadinCurriculum = true
    ),
    ADMIN(
        code = "admin",
        title = "Admin Pesantren",
        description = "Pengelolaan Sistem",
        canManageSystem = false,
        canManageStudents = true,
        canManageHafalan = false,
        canManageAttendance = true,
        canManageFinance = false,
        canApproveLeaves = true,
        canManageMadinCurriculum = true
    ),
    TEACHER(
        code = "teacher",
        title = "Ustaz / Ustazah",
        description = "",
        canManageSystem = false,
        canManageStudents = false,
        canManageHafalan = true,
        canManageAttendance = true,
        canManageFinance = false,
        canApproveLeaves = false,
        canManageMadinCurriculum = false
    ),
    TREASURER(
        code = "treasurer",
        title = "Bendahara",
        description = "",
        canManageSystem = false,
        canManageStudents = true,
        canManageHafalan = false,
        canManageAttendance = false,
        canManageFinance = true,
        canApproveLeaves = false,
        canManageMadinCurriculum = false
    ),
    GUARDIAN(
        code = "guardian",
        title = "Wali Santri",
        description = "",
        canManageSystem = false,
        canManageStudents = false,
        canManageHafalan = false,
        canManageAttendance = false,
        canManageFinance = false,
        canApproveLeaves = false,
        canManageMadinCurriculum = false
    ),
    STUDENT(
        code = "student",
        title = "Santri",
        description = "",
        canManageSystem = false,
        canManageStudents = false,
        canManageHafalan = false,
        canManageAttendance = false,
        canManageFinance = false,
        canApproveLeaves = false,
        canManageMadinCurriculum = false
    ),
    DIRECTOR(
        code = "director",
        title = "Pengasuh Pondok",
        description = "",
        canManageSystem = false,
        canManageStudents = false,
        canManageHafalan = false,
        canManageAttendance = false,
        canManageFinance = false,
        canApproveLeaves = false,
        canManageMadinCurriculum = false
    ),
    STUDENT_OFFICER(
        code = "student_officer",
        title = "Pengurus Santri",
        description = "",
        canManageSystem = false,
        canManageStudents = true,
        canManageHafalan = false,
        canManageAttendance = true,
        canManageFinance = false,
        canApproveLeaves = true,
        canManageMadinCurriculum = false
    );

    val canAddNewStudent: Boolean
        get() = this == SUPER_ADMIN || this == TREASURER

    val canEditStudentBiodata: Boolean
        get() = this == SUPER_ADMIN || this == ADMIN || this == TREASURER

    val canDetermineUserRolesAndStaff: Boolean
        get() = this == SUPER_ADMIN

    val canManageUserCredentials: Boolean
        get() = this == SUPER_ADMIN

    /**
     * Pengajuan surat izin santri khusus untuk Wali Santri, Santri, dan Pengurus.
     */
    val canSubmitLeaveRequests: Boolean
        get() = this == GUARDIAN || this == STUDENT || this == STUDENT_OFFICER

    /**
     * Penerima dan verifikator surat izin santri khusus untuk Pengurus dan Admin.
     */
    val canReceiveLeaveRequests: Boolean
        get() = this == STUDENT_OFFICER || this == ADMIN || this == SUPER_ADMIN

    val roleColor: Color
        get() = when (this) {
            SUPER_ADMIN -> Color(0xFF8B5CF6) // Electric Neon Violet
            ADMIN -> Color(0xFF4F46E5) // Electric Indigo
            TEACHER -> Color(0xFFEC4899) // Vivid Cyber Pink
            TREASURER -> Color(0xFF06B6D4) // Gen Z Cyber Cyan
            GUARDIAN -> Color(0xFFF97316) // Sunset Coral Tangerine
            STUDENT -> Color(0xFF0EA5E9) // Electric Sky Blue
            DIRECTOR -> Color(0xFFF59E0B) // Cyber Amber Gold
            STUDENT_OFFICER -> Color(0xFFD946EF) // Electric Fuchsia
        }

    val roleContainerColor: Color
        get() = when (this) {
            SUPER_ADMIN -> Color(0xFFEDE9FE)
            ADMIN -> Color(0xFFEEF2FF)
            TEACHER -> Color(0xFFFCE7F3)
            TREASURER -> Color(0xFFCFFAFE)
            GUARDIAN -> Color(0xFFFFEDD5)
            STUDENT -> Color(0xFFE0F2FE)
            DIRECTOR -> Color(0xFFFEF3C7)
            STUDENT_OFFICER -> Color(0xFFFAE8FF)
        }

    val canAccessQrisDana: Boolean
        get() = this == SUPER_ADMIN || this == ADMIN || this == GUARDIAN || this == TREASURER || this == STUDENT

    val canManageDiscipline: Boolean
        get() = this == SUPER_ADMIN || this == ADMIN || this == TEACHER || this == STUDENT_OFFICER || this == DIRECTOR

    val canManageHealthUks: Boolean
        get() = this == SUPER_ADMIN || this == ADMIN || this == TEACHER || this == STUDENT_OFFICER

    val canManageLaundry: Boolean
        get() = this == SUPER_ADMIN || this == ADMIN || this == STUDENT_OFFICER

    val canVerifyPiketAndSambangan: Boolean
        get() = this == SUPER_ADMIN || this == ADMIN || this == TEACHER || this == STUDENT_OFFICER || this == DIRECTOR

    /**
     * Hak akses khusus Admin Pesantren (ADMIN / SUPER_ADMIN) dan Pengurus (STUDENT_OFFICER)
     * untuk membuat jadwal piket otomatis, input manual, mengedit, dan mencetak (print) jadwal piket & ro'an.
     */
    val canManagePiketSchedule: Boolean
        get() = this == SUPER_ADMIN || this == ADMIN || this == STUDENT_OFFICER

    val canAccessAuditLog: Boolean
        get() = this == SUPER_ADMIN || this == ADMIN || this == DIRECTOR

    val canAccessBackup: Boolean
        get() = this == SUPER_ADMIN || this == ADMIN

    val canViewReports: Boolean
        get() = this == SUPER_ADMIN || this == ADMIN || this == TREASURER || this == DIRECTOR || this == TEACHER

    /**
     * Hak akses khusus Admin Pesantren (ADMIN) untuk membuat, mengedit manual,
     * dan menerbitkan dokumen Rapor santri.
     */
    val canCreateAndManageRapor: Boolean
        get() = this == ADMIN

    /**
     * Hak akses tampilan fitur Uang Saku:
     * Tampil untuk Bendahara (TREASURER), Pengurus (STUDENT_OFFICER),
     * Super Admin (SUPER_ADMIN), Wali Santri (GUARDIAN), dan Santri (STUDENT, baca-saja).
     */
    val canViewPocketMoney: Boolean
        get() = this == TREASURER ||
            this == STUDENT_OFFICER ||
            this == SUPER_ADMIN ||
            this == GUARDIAN ||
            this == STUDENT

    /**
     * Hak akses khusus untuk memasukkan / menyetor uang saku santri (via DANA & Bank BRI):
     * HANYA untuk Wali Santri (GUARDIAN) dan Bendahara (TREASURER).
     */
    val canDepositPocketMoney: Boolean
        get() = this == TREASURER || this == GUARDIAN

    /**
     * Hak akses untuk menarik / mengeluarkan / membagi uang saku santri:
     * HANYA untuk Bendahara (TREASURER), Super Admin (SUPER_ADMIN), dan Pengurus (STUDENT_OFFICER).
     */
    val canWithdrawPocketMoney: Boolean
        get() = this == TREASURER || this == SUPER_ADMIN || this == STUDENT_OFFICER

    /**
     * Hak akses untuk menetapkan / mengubah batas uang saku keluar (global maupun per santri):
     * Bendahara (TREASURER), Pengurus (STUDENT_OFFICER), dan Super Admin (SUPER_ADMIN).
     */
    val canConfigurePocketMoneyLimits: Boolean
        get() = this == TREASURER || this == STUDENT_OFFICER || this == SUPER_ADMIN

    /**
     * Hak akses khusus Wali Santri (GUARDIAN) untuk menetapkan batas uang saku keluar bagi anaknya sendiri.
     */
    val canSetOwnChildPocketMoneyLimit: Boolean
        get() = this == GUARDIAN

    /**
     * Hak akses tab Syahriyah, Bukti, dan Kuitansi di menu Keuangan:
     * HANYA tampil untuk Bendahara (TREASURER).
     */
    val canViewSyahriyahAndReceiptsInFinance: Boolean
        get() = this == TREASURER

    /**
     * Hak akses tab Kas / Kas Operasional di menu Keuangan:
     * Tampil untuk Bendahara, Pengurus, Super Admin, Admin, dan Pimpinan.
     */
    val canViewCashbookInFinance: Boolean
        get() = this == TREASURER || this == STUDENT_OFFICER || this == SUPER_ADMIN || this == ADMIN || this == DIRECTOR

    /**
     * Hak akses Menu Pemberitahuan (Siaran WA Wali Santri & Papan Pengumuman Pondok):
     * Tampil untuk Super Admin, Admin, Bendahara (TREASURER), Pengasuh (DIRECTOR),
     * dan Pengurus Santri (STUDENT_OFFICER).
     */
    val canAccessBroadcastNotifications: Boolean
        get() = this == SUPER_ADMIN || this == ADMIN || this == TREASURER || this == DIRECTOR || this == STUDENT_OFFICER

    val isPersonalScopeOnly: Boolean
        get() = this == GUARDIAN || this == STUDENT

    val bottomBarMenuLabels: List<String>
        get() = when (this) {
            SUPER_ADMIN -> listOf("Beranda", "Akun", "Santri", "Presensi", "Keuangan")
            ADMIN -> listOf("Beranda", "Santri", "Presensi", "UKS", "Master")
            TEACHER -> listOf("Beranda", "Tahfidz", "Presensi", "Santri", "Disiplin")
            TREASURER -> listOf("Beranda", "Santri", "Keuangan", "Laporan")
            GUARDIAN -> listOf("Beranda", "Presensi", "Tagihan", "Saku", "Tahfidz")
            STUDENT -> listOf("Beranda", "Tahfidz", "Presensi", "Saku", "Disiplin")
            DIRECTOR -> listOf("Beranda", "Santri", "Tahfidz", "Keuangan", "Laporan")
            STUDENT_OFFICER -> listOf("Beranda", "Presensi", "Santri", "Disiplin", "Piket")
        }

    val additionalMenuLabels: List<String>
        get() = when (this) {
            SUPER_ADMIN -> listOf(
                "Pemberitahuan", "Tahfidz", "Tagihan", "UKS",
                "Disiplin", "Laundry", "Piket",
                "Notifikasi", "Master Data", "Audit Log",
                "Backup & Sync", "Laporan", "Setelan"
            )
            ADMIN -> listOf(
                "Pemberitahuan", "Tahfidz", "Disiplin", "Laundry",
                "Piket", "Audit Log", "Backup & Sync",
                "Laporan", "Notifikasi", "Setelan"
            )
            TEACHER -> listOf(
                "UKS", "Piket", "Laporan", "Notifikasi", "Setelan"
            )
            TREASURER -> listOf("Pemberitahuan")
            GUARDIAN -> listOf(
                "UKS", "Disiplin",
                "Laundry", "Piket",
                "Notifikasi", "Setelan"
            )
            STUDENT -> listOf(
                "Tagihan", "UKS", "Laundry",
                "Piket", "Notifikasi", "Setelan"
            )
            DIRECTOR -> listOf(
                "Pemberitahuan", "Presensi", "Tagihan", "Disiplin",
                "UKS", "Piket", "Audit Log",
                "Notifikasi", "Setelan"
            )
            STUDENT_OFFICER -> listOf(
                "Pemberitahuan", "Keuangan", "UKS", "Laundry", "Notifikasi", "Setelan"
            )
        }
}

data class UserProfile(
    val id: String,
    val email: String,
    val name: String,
    val phone: String,
    val role: UserRole,
    val avatarUrl: String? = null,
    val linkedStudentId: String? = null, // for guardian and student
    val titleOrSubject: String? = null, // e.g. "Pengampu Halaqah Tahfidz Juz 30"
    val lowBalanceNotificationEnabled: Boolean = true,
    val minimumBalanceThreshold: Long = 15000L,
    val canteenTxNotificationEnabled: Boolean = true,
    val monthlyBillingNotificationEnabled: Boolean = true,
    val dailyAttendanceNotificationEnabled: Boolean = true,
    val username: String = "widodo",
    val password: String = "",
    val isActive: Boolean = true,
    val updatedBy: String = "Den Bagus widodo",
    val updatedAt: String = "28 Okt 2026"
) {
    private fun isStoredPasswordHash(value: String): Boolean =
        PasswordHasher.isStoredPasswordHash(value)

    val effectiveUsername: String
        get() = username.ifBlank {
            when (role) {
                UserRole.SUPER_ADMIN -> "widodo"
                UserRole.ADMIN -> "admin"
                UserRole.TEACHER -> "musyrif.tahfidz"
                UserRole.TREASURER -> "bendahara"
                UserRole.DIRECTOR -> "pengasuh"
                UserRole.STUDENT_OFFICER -> "pengurus.putri"
                UserRole.GUARDIAN -> "wali.${name.substringBefore(" ").lowercase()}"
                UserRole.STUDENT -> "santri.${name.substringBefore(" ").lowercase()}"
            }
        }

    val effectivePassword: String
        get() = password.trim()

    val isPasswordEncrypted: Boolean
        get() = password.trim().isNotBlank() && isStoredPasswordHash(password.trim())
}

data class OneTimeCredentialEntry(
    val roleLabel: String,
    val accountName: String,
    val username: String,
    val temporaryPassword: String
)

data class OneTimeCredentialReveal(
    val title: String,
    val subtitle: String,
    val entries: List<OneTimeCredentialEntry>
)

