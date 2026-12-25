package com.example.ui

import android.content.Context
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.*
import com.example.data.repository.SimpRepository
import com.example.service.AttendanceNotificationFilterMode
import com.example.service.DisciplineNotification
import com.example.service.DisciplineNotificationEventType
import com.example.service.DisciplineNotificationService
import com.example.service.PocketMoneyNotification
import com.example.service.PocketMoneyNotificationService
import com.example.service.PocketMoneyNotificationType
import com.example.service.StudentAttendanceNotification
import com.example.service.StudentAttendanceNotificationService
import com.example.ui.components.PesantrenKopSuratHeader
import com.example.ui.theme.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class RoleNotificationCategory(
    val label: String,
    val badgeColorHex: Long,
    val containerColorHex: Long
) {
    PRESENSI("Presensi", 0xFF059669, 0xFFD1FAE5),
    PERIZINAN("Perizinan", 0xFF6366F1, 0xFFEEF2FF),
    KEUANGAN("Keuangan", 0xFF0284C7, 0xFFE0F2FE),
    TAHFIDZ("Tahfidz", 0xFF7C3AED, 0xFFEDE9FE),
    KESEHATAN_UKS("UKS & Kesehatan", 0xFFDC2626, 0xFFFEE2E2),
    KEDISIPLINAN("Kedisiplinan", 0xFFD97706, 0xFFFEF3C7),
    LAUNDRY_ASRAMA("Laundry & Asrama", 0xFF0891B2, 0xFFCFFAFE),
    SISTEM_KEAMANAN("Sistem", 0xFF6B21A8, 0xFFF3E8FF)
}

data class RoleNotificationItem(
    val id: String,
    val role: UserRole,
    val responsibilityScope: String,
    val category: RoleNotificationCategory,
    val title: String,
    val message: String,
    val timestamp: String,
    val isUrgent: Boolean,
    val actionLabel: String,
    val targetTab: MainNavigationTab,
    val targetAttendanceSubTab: Int? = null,
    val isRead: Boolean = false,
    val statusBadgeLabel: String? = null,
    val statusBadgeColorHex: Long? = null,
    val statusContainerColorHex: Long? = null
)

data class RoleResponsibilityProfile(
    val role: UserRole,
    val scopeBadge: String,
    val summaryDescription: String,
    val responsibilities: List<String>
)

enum class RoleNotificationPreferenceBinding {
    CANTEEN_POCKET_MONEY,
    BILLING_SYAHRIAH,
    ATTENDANCE_LEAVE,
    ROLE_CATEGORY_TOGGLE
}

data class RoleNotificationOptionSpec(
    val key: String,
    val role: UserRole,
    val category: RoleNotificationCategory,
    val title: String,
    val subtitle: String,
    val binding: RoleNotificationPreferenceBinding
)

object RoleNotificationGenerator {
    private const val PREFS_NAME = "role_notification_read_prefs"
    private val _readNotificationIds = MutableStateFlow<Set<String>>(emptySet())
    val readNotificationIds: StateFlow<Set<String>> = _readNotificationIds.asStateFlow()

    private val _disabledRoleCategoryKeys = MutableStateFlow<Set<String>>(emptySet())
    val disabledRoleCategoryKeys: StateFlow<Set<String>> = _disabledRoleCategoryKeys.asStateFlow()

    fun loadReadNotificationIds(context: Context?, userId: String): Set<String> {
        if (context != null) {
            try {
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val saved = prefs.getStringSet("read_ids_$userId", emptySet()) ?: emptySet()
                _readNotificationIds.value = _readNotificationIds.value + saved
                val disabledSaved = prefs.getStringSet("disabled_cats_$userId", emptySet()) ?: emptySet()
                _disabledRoleCategoryKeys.value = disabledSaved
            } catch (e: Exception) {
                Log.w("RoleNotificationSys", "Failed loading read notification IDs", e)
            }
        }
        return _readNotificationIds.value
    }

    fun isRoleCategoryOptionEnabled(role: UserRole, category: RoleNotificationCategory): Boolean {
        val token = "${role.name}_${category.name}"
        return token !in _disabledRoleCategoryKeys.value
    }

    fun setRoleCategoryOptionEnabled(
        context: Context?,
        userId: String,
        role: UserRole,
        category: RoleNotificationCategory,
        enabled: Boolean
    ) {
        val token = "${role.name}_${category.name}"
        val updated = if (enabled) {
            _disabledRoleCategoryKeys.value - token
        } else {
            _disabledRoleCategoryKeys.value + token
        }
        _disabledRoleCategoryKeys.value = updated
        if (context != null) {
            try {
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                prefs.edit().putStringSet("disabled_cats_$userId", updated).apply()
            } catch (e: Exception) {
                Log.w("RoleNotificationSys", "Failed saving disabled notification categories", e)
            }
        }
    }

    fun getAllowedCategoriesForRole(role: UserRole): List<RoleNotificationCategory> = when (role) {
        UserRole.SUPER_ADMIN -> listOf(
            RoleNotificationCategory.PRESENSI,
            RoleNotificationCategory.PERIZINAN,
            RoleNotificationCategory.KEUANGAN,
            RoleNotificationCategory.KESEHATAN_UKS,
            RoleNotificationCategory.KEDISIPLINAN,
            RoleNotificationCategory.SISTEM_KEAMANAN
        )
        UserRole.ADMIN -> listOf(
            RoleNotificationCategory.PRESENSI,
            RoleNotificationCategory.PERIZINAN,
            RoleNotificationCategory.KESEHATAN_UKS,
            RoleNotificationCategory.LAUNDRY_ASRAMA,
            RoleNotificationCategory.TAHFIDZ,
            RoleNotificationCategory.KEDISIPLINAN
        )
        UserRole.TEACHER -> listOf(
            RoleNotificationCategory.PRESENSI,
            RoleNotificationCategory.TAHFIDZ,
            RoleNotificationCategory.KESEHATAN_UKS,
            RoleNotificationCategory.KEDISIPLINAN
        )
        UserRole.TREASURER -> listOf(
            RoleNotificationCategory.KEUANGAN
        )
        UserRole.STUDENT_OFFICER -> listOf(
            RoleNotificationCategory.PRESENSI,
            RoleNotificationCategory.PERIZINAN,
            RoleNotificationCategory.KEDISIPLINAN,
            RoleNotificationCategory.KESEHATAN_UKS,
            RoleNotificationCategory.LAUNDRY_ASRAMA
        )
        UserRole.DIRECTOR -> listOf(
            RoleNotificationCategory.PRESENSI,
            RoleNotificationCategory.KEDISIPLINAN,
            RoleNotificationCategory.KEUANGAN,
            RoleNotificationCategory.KESEHATAN_UKS
        )
        UserRole.GUARDIAN -> listOf(
            RoleNotificationCategory.PRESENSI,
            RoleNotificationCategory.KEUANGAN,
            RoleNotificationCategory.TAHFIDZ,
            RoleNotificationCategory.KESEHATAN_UKS,
            RoleNotificationCategory.KEDISIPLINAN
        )
        UserRole.STUDENT -> listOf(
            RoleNotificationCategory.PRESENSI,
            RoleNotificationCategory.TAHFIDZ,
            RoleNotificationCategory.LAUNDRY_ASRAMA,
            RoleNotificationCategory.KEUANGAN,
            RoleNotificationCategory.KEDISIPLINAN
        )
    }

    fun shouldShowLowBalanceCardForRole(role: UserRole): Boolean = when (role) {
        UserRole.GUARDIAN,
        UserRole.STUDENT,
        UserRole.TREASURER,
        UserRole.SUPER_ADMIN -> true
        UserRole.ADMIN,
        UserRole.TEACHER,
        UserRole.STUDENT_OFFICER,
        UserRole.DIRECTOR -> false
    }

    fun getLowBalanceCardTitleForRole(role: UserRole): String = when (role) {
        UserRole.GUARDIAN -> "Peringatan Saldo Uang Saku Anak"
        UserRole.STUDENT -> "Peringatan Saldo Kartu RFID Saya"
        UserRole.TREASURER -> "Monitoring Saldo Minimum RFID Santri"
        UserRole.SUPER_ADMIN -> "Ambang Peringatan Saldo RFID Global"
        else -> "Peringatan Saldo Menipis"
    }

    fun getLowBalanceCardSubtitleForRole(role: UserRole): String = when (role) {
        UserRole.GUARDIAN -> "Beri tahu saat saldo uang saku anak di bawah batas minimum"
        UserRole.STUDENT -> "Beri tahu saat saldo kartu RFID saya di bawah batas minimum"
        UserRole.TREASURER -> "Tampilkan peringatan santri dengan saldo di bawah batas minimum"
        UserRole.SUPER_ADMIN -> "Pantau batas saldo minimum kartu uang saku santri"
        else -> "Saat saldo di bawah batas minimum"
    }

    fun getNotificationOptionsForRole(role: UserRole): List<RoleNotificationOptionSpec> = when (role) {
        UserRole.SUPER_ADMIN -> listOf(
            RoleNotificationOptionSpec(
                key = "sa_perizinan_presensi",
                role = role,
                category = RoleNotificationCategory.PERIZINAN,
                title = "Otorisasi Perizinan & Presensi Darurat",
                subtitle = "Pengajuan surat izin santri & ringkasan auto-fill presensi 2 jam",
                binding = RoleNotificationPreferenceBinding.ATTENDANCE_LEAVE
            ),
            RoleNotificationOptionSpec(
                key = "sa_verifikasi_dana",
                role = role,
                category = RoleNotificationCategory.KEUANGAN,
                title = "Pengawasan Verifikasi Bukti Bayar & Syahriah",
                subtitle = "Bukti transfer DANA/BRI yang menunggu verifikasi Bendahara",
                binding = RoleNotificationPreferenceBinding.BILLING_SYAHRIAH
            ),
            RoleNotificationOptionSpec(
                key = "sa_mutasi_uang_saku",
                role = role,
                category = RoleNotificationCategory.KEUANGAN,
                title = "Mutasi Pemotongan Uang Saku & Kantin RFID",
                subtitle = "Notifikasi pengambilan uang saku manual & transaksi koperasi",
                binding = RoleNotificationPreferenceBinding.CANTEEN_POCKET_MONEY
            ),
            RoleNotificationOptionSpec(
                key = "sa_takzir_uks_keamanan",
                role = role,
                category = RoleNotificationCategory.KEDISIPLINAN,
                title = "Peringatan Takziran, Rawat UKS & Audit Akun",
                subtitle = "Pelanggaran disiplin >= 25 poin, santri rawat inap & keamanan role",
                binding = RoleNotificationPreferenceBinding.ROLE_CATEGORY_TOGGLE
            )
        )
        UserRole.ADMIN -> listOf(
            RoleNotificationOptionSpec(
                key = "adm_perizinan_presensi",
                role = role,
                category = RoleNotificationCategory.PERIZINAN,
                title = "Persetujuan Surat Izin & Presensi Pondok",
                subtitle = "Pengajuan izin keluar/pulang santri & auto-fill kegiatan asrama",
                binding = RoleNotificationPreferenceBinding.ATTENDANCE_LEAVE
            ),
            RoleNotificationOptionSpec(
                key = "adm_uks_kesehatan",
                role = role,
                category = RoleNotificationCategory.KESEHATAN_UKS,
                title = "Pemantauan Santri Dirawat di UKS",
                subtitle = "Peringatan santri rawat inap atau rujuk RS di Poskestren",
                binding = RoleNotificationPreferenceBinding.ROLE_CATEGORY_TOGGLE
            ),
            RoleNotificationOptionSpec(
                key = "adm_laundry_asrama",
                role = role,
                category = RoleNotificationCategory.LAUNDRY_ASRAMA,
                title = "Operasional Laundry Asrama Siap Diambil",
                subtitle = "Notifikasi kantong cucian santri yang selesai dicuci",
                binding = RoleNotificationPreferenceBinding.ROLE_CATEGORY_TOGGLE
            ),
            RoleNotificationOptionSpec(
                key = "adm_kurikulum_madin",
                role = role,
                category = RoleNotificationCategory.TAHFIDZ,
                title = "Administrasi Kurikulum Madin & Data Santri",
                subtitle = "Pengingat pembaruan jadwal kitab kuning & kamar santri",
                binding = RoleNotificationPreferenceBinding.ROLE_CATEGORY_TOGGLE
            )
        )
        UserRole.TEACHER -> listOf(
            RoleNotificationOptionSpec(
                key = "tch_tahfidz_halaqah",
                role = role,
                category = RoleNotificationCategory.TAHFIDZ,
                title = "Evaluasi Setoran Tahfidz & Muraja'ah",
                subtitle = "Antrean simak hafalan santri, revisi bacaan & target mutaba'ah",
                binding = RoleNotificationPreferenceBinding.ROLE_CATEGORY_TOGGLE
            ),
            RoleNotificationOptionSpec(
                key = "tch_presensi_madin",
                role = role,
                category = RoleNotificationCategory.KEDISIPLINAN,
                title = "Presensi Kelas Madin & Pengajian Halaqah",
                subtitle = "Pengingat absensi mengajar & ringkasan auto-fill kelas Madin",
                binding = RoleNotificationPreferenceBinding.ATTENDANCE_LEAVE
            ),
            RoleNotificationOptionSpec(
                key = "tch_uks_santri",
                role = role,
                category = RoleNotificationCategory.KESEHATAN_UKS,
                title = "Info Santri Halaqah Sakit (UKS)",
                subtitle = "Pemberitahuan santri yang berhalangan hadir halaqah karena sakit",
                binding = RoleNotificationPreferenceBinding.ROLE_CATEGORY_TOGGLE
            )
        )
        UserRole.TREASURER -> listOf(
            RoleNotificationOptionSpec(
                key = "trs_bukti_tagihan",
                role = role,
                category = RoleNotificationCategory.KEUANGAN,
                title = "Verifikasi Bukti Transfer & Tagihan Syahriah",
                subtitle = "Bukti bayar semi-manual (DANA/BRI) & tagihan mendekati jatuh tempo",
                binding = RoleNotificationPreferenceBinding.BILLING_SYAHRIAH
            ),
            RoleNotificationOptionSpec(
                key = "trs_uang_saku_kantin",
                role = role,
                category = RoleNotificationCategory.KEUANGAN,
                title = "Pemotongan Uang Saku, Top-Up & Kantin",
                subtitle = "Pencairan uang saku manual santri, talangan/hutang & transaksi RFID",
                binding = RoleNotificationPreferenceBinding.CANTEEN_POCKET_MONEY
            )
        )
        UserRole.STUDENT_OFFICER -> listOf(
            RoleNotificationOptionSpec(
                key = "off_izin_presensi",
                role = role,
                category = RoleNotificationCategory.PERIZINAN,
                title = "Pemeriksaan Surat Izin & Presensi Jamaah",
                subtitle = "Verifikasi surat jalan pos keamanan & pengingat absen berjamaah",
                binding = RoleNotificationPreferenceBinding.ATTENDANCE_LEAVE
            ),
            RoleNotificationOptionSpec(
                key = "off_disiplin_takzir",
                role = role,
                category = RoleNotificationCategory.KEDISIPLINAN,
                title = "Tindak Lanjut Takzir & Kedisiplinan Kamar",
                subtitle = "Notifikasi pengawasan sanksi pelanggaran santri di asrama",
                binding = RoleNotificationPreferenceBinding.ROLE_CATEGORY_TOGGLE
            ),
            RoleNotificationOptionSpec(
                key = "off_uks_kamar",
                role = role,
                category = RoleNotificationCategory.KESEHATAN_UKS,
                title = "Pendampingan Warga Kamar di UKS",
                subtitle = "Pemberitahuan anggota kamar yang sedang dirawat di Poskestren",
                binding = RoleNotificationPreferenceBinding.ROLE_CATEGORY_TOGGLE
            ),
            RoleNotificationOptionSpec(
                key = "off_laundry_kamar",
                role = role,
                category = RoleNotificationCategory.LAUNDRY_ASRAMA,
                title = "Distribusi Kantong Laundry Kamar",
                subtitle = "Notifikasi ketika cucian anggota kamar siap diambil",
                binding = RoleNotificationPreferenceBinding.ROLE_CATEGORY_TOGGLE
            )
        )
        UserRole.DIRECTOR -> listOf(
            RoleNotificationOptionSpec(
                key = "dir_disiplin_akhlak",
                role = role,
                category = RoleNotificationCategory.KEDISIPLINAN,
                title = "Evaluasi Pembinaan Akhlak & Disiplin Pondok",
                subtitle = "Laporan pelanggaran santri kategori sedang/berat & ringkasan presensi",
                binding = RoleNotificationPreferenceBinding.ATTENDANCE_LEAVE
            ),
            RoleNotificationOptionSpec(
                key = "dir_ikhtisar_keuangan",
                role = role,
                category = RoleNotificationCategory.KEUANGAN,
                title = "Ikhtisar Eksekutif Keuangan & Syahriah",
                subtitle = "Ringkasan realisasi penerimaan syahriah & total tunggakan pondok",
                binding = RoleNotificationPreferenceBinding.BILLING_SYAHRIAH
            ),
            RoleNotificationOptionSpec(
                key = "dir_kesehatan_uks",
                role = role,
                category = RoleNotificationCategory.KESEHATAN_UKS,
                title = "Perhatian Pengasuh: Kesehatan Santri (UKS)",
                subtitle = "Rekap santri yang sedang dirawat inap atau dirujuk ke Rumah Sakit",
                binding = RoleNotificationPreferenceBinding.ROLE_CATEGORY_TOGGLE
            )
        )
        UserRole.GUARDIAN -> listOf(
            RoleNotificationOptionSpec(
                key = "grd_tagihan_syahriah",
                role = role,
                category = RoleNotificationCategory.KEUANGAN,
                title = "Tagihan Syahriah & Konfirmasi Pembayaran Anak",
                subtitle = "Pengingat jatuh tempo iuran bulanan & status verifikasi bukti transfer",
                binding = RoleNotificationPreferenceBinding.BILLING_SYAHRIAH
            ),
            RoleNotificationOptionSpec(
                key = "grd_uang_saku_kantin",
                role = role,
                category = RoleNotificationCategory.KEUANGAN,
                title = "Pemotongan Uang Saku, Kantin & Koperasi Anak",
                subtitle = "Notifikasi pengambilan uang saku manual & belanja harian putra/putri",
                binding = RoleNotificationPreferenceBinding.CANTEEN_POCKET_MONEY
            ),
            RoleNotificationOptionSpec(
                key = "grd_tahfidz_anak",
                role = role,
                category = RoleNotificationCategory.TAHFIDZ,
                title = "Laporan Setoran Tahfidz & Presensi Anak",
                subtitle = "Perkembangan capaian hafalan Al-Qur'an & kehadiran putra/putri",
                binding = RoleNotificationPreferenceBinding.ATTENDANCE_LEAVE
            ),
            RoleNotificationOptionSpec(
                key = "grd_uks_anak",
                role = role,
                category = RoleNotificationCategory.KESEHATAN_UKS,
                title = "Informasi Kondisi Kesehatan & UKS Anak",
                subtitle = "Pemberitahuan segera apabila putra/putri diperiksa atau dirawat di UKS",
                binding = RoleNotificationPreferenceBinding.ROLE_CATEGORY_TOGGLE
            ),
            RoleNotificationOptionSpec(
                key = "grd_takzir_anak",
                role = role,
                category = RoleNotificationCategory.KEDISIPLINAN,
                title = "Takziran & Pembinaan Kedisiplinan Anak",
                subtitle = "Rekap ketidakhadiran takziran & status selesai pembinaan putra/putri",
                binding = RoleNotificationPreferenceBinding.ROLE_CATEGORY_TOGGLE
            )
        )
        UserRole.STUDENT -> listOf(
            RoleNotificationOptionSpec(
                key = "stu_tahfidz_evaluasi",
                role = role,
                category = RoleNotificationCategory.TAHFIDZ,
                title = "Hasil Evaluasi Setoran Tahfidz & Presensi Saya",
                subtitle = "Catatan kelancaran hafalan dari Ustadz & pengingat jadwal kegiatan",
                binding = RoleNotificationPreferenceBinding.ATTENDANCE_LEAVE
            ),
            RoleNotificationOptionSpec(
                key = "stu_uang_saku_rfid",
                role = role,
                category = RoleNotificationCategory.KEUANGAN,
                title = "Mutasi Uang Saku & Transaksi Kartu RFID Saya",
                subtitle = "Notifikasi pemotongan uang saku manual & belanja kantin/koperasi",
                binding = RoleNotificationPreferenceBinding.CANTEEN_POCKET_MONEY
            ),
            RoleNotificationOptionSpec(
                key = "stu_laundry_saya",
                role = role,
                category = RoleNotificationCategory.LAUNDRY_ASRAMA,
                title = "Status Cucian Laundry Saya",
                subtitle = "Pemberitahuan ketika kantong laundry selesai dicuci & siap diambil",
                binding = RoleNotificationPreferenceBinding.BILLING_SYAHRIAH
            ),
            RoleNotificationOptionSpec(
                key = "stu_takzir_saya",
                role = role,
                category = RoleNotificationCategory.KEDISIPLINAN,
                title = "Takziran & Pembinaan Kedisiplinan Saya",
                subtitle = "Rekap tanggungan takzir & verifikasi selesai pembinaan saya",
                binding = RoleNotificationPreferenceBinding.ROLE_CATEGORY_TOGGLE
            )
        )
    }

    fun markAsRead(context: Context?, userId: String, notificationId: String) {
        val updated = _readNotificationIds.value + notificationId
        _readNotificationIds.value = updated
        if (context != null) {
            try {
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val existing = prefs.getStringSet("read_ids_$userId", emptySet())?.toMutableSet() ?: mutableSetOf()
                existing.add(notificationId)
                prefs.edit().putStringSet("read_ids_$userId", existing).apply()
            } catch (e: Exception) {
                Log.w("RoleNotificationSys", "Failed saving read notification ID", e)
            }
        }
    }

    fun markAllAsRead(context: Context?, userId: String, notificationIds: Collection<String>) {
        val updated = _readNotificationIds.value + notificationIds
        _readNotificationIds.value = updated
        if (context != null) {
            try {
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val existing = prefs.getStringSet("read_ids_$userId", emptySet())?.toMutableSet() ?: mutableSetOf()
                existing.addAll(notificationIds)
                prefs.edit().putStringSet("read_ids_$userId", existing).apply()
            } catch (e: Exception) {
                Log.w("RoleNotificationSys", "Failed saving bulk read notification IDs", e)
            }
        }
    }

    fun clearAllReadIds(context: Context?) {
        _readNotificationIds.value = emptySet()
        if (context != null) {
            try {
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val editor = prefs.edit()
                prefs.all.keys.filter { it.startsWith("read_ids_") }.forEach { editor.remove(it) }
                editor.apply()
            } catch (e: Exception) {
                Log.w("RoleNotificationSys", "Failed clearing read notification IDs", e)
            }
        }
    }

    fun getResponsibilityProfile(role: UserRole): RoleResponsibilityProfile = when (role) {
        UserRole.SUPER_ADMIN -> RoleResponsibilityProfile(
            role = role,
            scopeBadge = "Otoritas Penuh",
            summaryDescription = "Menerima notifikasi keamanan",
            responsibilities = listOf(
                "Manajemen Role",
                "Pengawasan",
                "Monitoring",
                "Audit semua"
            )
        )
        UserRole.ADMIN -> RoleResponsibilityProfile(
            role = role,
            scopeBadge = "Administrasi Pondok",
            summaryDescription = "Izin santri, UKS & laundry",
            responsibilities = listOf("Izin santri", "UKS", "Master Data", "Laundry & piket")
        )
        UserRole.TEACHER -> RoleResponsibilityProfile(
            role = role,
            scopeBadge = "Tahfidz & Halaqah",
            summaryDescription = "Setoran tahfidz & adab",
            responsibilities = listOf("Setoran hafalan", "Presensi halaqah", "Pembinaan adab")
        )
        UserRole.TREASURER -> RoleResponsibilityProfile(
            role = role,
            scopeBadge = "Keuangan & DANA",
            summaryDescription = "Verifikasi bayar & tagihan",
            responsibilities = listOf("Bukti bayar", "Tagihan", "Saldo RFID", "Kas pesantren")
        )
        UserRole.STUDENT_OFFICER -> RoleResponsibilityProfile(
            role = role,
            scopeBadge = "Keamanan & Presensi",
            summaryDescription = "Izin, presensi, UKS & piket",
            responsibilities = listOf("Perizinan", "Absen jamaah", "UKS & laundry", "Disiplin")
        )
        UserRole.DIRECTOR -> RoleResponsibilityProfile(
            role = role,
            scopeBadge = "Pengasuh Pondok",
            summaryDescription = "Pengawasan pondok",
            responsibilities = listOf("Kedisiplinan", "Keuangan", "Tahfidz & UKS")
        )
        UserRole.GUARDIAN -> RoleResponsibilityProfile(
            role = role,
            scopeBadge = "Wali Santri",
            summaryDescription = "Tagihan, saldo, UKS & tahfidz",
            responsibilities = listOf("Syahriah & DANA", "Saldo RFID", "Ajukan izin", "Laporan anak")
        )
        UserRole.STUDENT -> RoleResponsibilityProfile(
            role = role,
            scopeBadge = "Santri",
            summaryDescription = "Tahfidz, laundry, saldo & piket",
            responsibilities = listOf("Ajukan izin", "Setoran tahfidz", "Laundry", "Piket kamar")
        )
    }

    fun buildNotificationsForUser(
        user: UserProfile,
        students: List<Student>,
        leaveRequests: List<LeaveRequest>,
        paymentProofs: List<PaymentProofSubmission>,
        invoices: List<Invoice>,
        healthRecords: List<HealthRecord>,
        hafalanRecords: List<HafalanRecord>,
        disciplineViolations: List<DisciplineViolationItem>,
        laundryItems: List<LaundryItem>,
        pocketMoneyTransactions: List<PocketMoneyTransaction>,
        rfidCards: Map<String, StudentRfidCard>,
        managedUsers: List<UserProfile>,
        autoFillSummaries: List<AutoFillAttendanceSummaryEvent> = emptyList(),
        readIdsOverride: Set<String>? = null,
        attendanceNotifications: List<StudentAttendanceNotification> = StudentAttendanceNotificationService.instance.notifications.value,
        pocketMoneyNotifications: List<PocketMoneyNotification> = PocketMoneyNotificationService.instance.notifications.value,
        disciplineNotifications: List<DisciplineNotification> = DisciplineNotificationService.instance.notifications.value,
        disabledCategoryKeysOverride: Set<String>? = null
    ): List<RoleNotificationItem> {
        val role = user.role
        val studentById = students.associateBy { it.id }
        val linkedStudentId = user.linkedStudentId?.takeIf { it.isNotBlank() }
        val linkedStudent = if (linkedStudentId != null) studentById[linkedStudentId] else null
        val items = mutableListOf<RoleNotificationItem>()
        val readIds = readIdsOverride ?: _readNotificationIds.value
        val disabledCategoryKeys = disabledCategoryKeysOverride ?: _disabledRoleCategoryKeys.value
        val batchBalances by lazy(LazyThreadSafetyMode.NONE) {
            computeAllStudentPocketMoneyBalances(students, pocketMoneyTransactions)
        }

        fun calculateBalance(studentId: String): Long {
            return batchBalances[studentId] ?: (studentById[studentId]?.pocketMoney?.coerceAtLeast(0L) ?: 0L)
        }

        when (role) {
            UserRole.SUPER_ADMIN -> {
                val pendingLeaves = leaveRequests.filter { it.status == LeaveStatus.PENDING }
                pendingLeaves.forEach { req ->
                    items.add(
                        RoleNotificationItem(
                            id = "sa_leave_${req.id}",
                            role = role,
                            responsibilityScope = "Otorisasi Perizinan Santri",
                            category = RoleNotificationCategory.PERIZINAN,
                            title = "Izin Baru: ${req.studentName} (${req.leaveType})",
                            message = "Tujuan: ${req.destination} • ${req.startDate} s.d ${req.endDate}. Menunggu persetujuan pengurus/admin.",
                            timestamp = req.startDate,
                            isUrgent = true,
                            actionLabel = "Verifikasi Izin",
                            targetTab = MainNavigationTab.ATTENDANCE,
                            targetAttendanceSubTab = 4
                        )
                    )
                }

                val pendingProofs = paymentProofs.filter { it.status == PaymentProofStatus.MENUNGGU_VERIFIKASI }
                pendingProofs.forEach { proof ->
                    items.add(
                        RoleNotificationItem(
                            id = "sa_proof_${proof.id}",
                            role = role,
                            responsibilityScope = "Pengawasan Verifikasi DANA",
                            category = RoleNotificationCategory.KEUANGAN,
                            title = "Bukti Bayar Menunggu: ${proof.studentName}",
                            message = "${proof.invoiceTitle} sebesar ${SimpRepository.formatRupiah(proof.amount)} via ${proof.paymentMethod}.",
                            timestamp = proof.submittedAt,
                            isUrgent = true,
                            actionLabel = "Cek Bukti",
                            targetTab = MainNavigationTab.BILLING_PROOF
                        )
                    )
                }

                val activeUks = healthRecords.filter { it.status == HealthStatus.RAWAT_INAP || it.status == HealthStatus.RUJUK_RS }
                activeUks.forEach { rec ->
                    items.add(
                        RoleNotificationItem(
                            id = "sa_uks_${rec.id}",
                            role = role,
                            responsibilityScope = "Monitoring Layanan UKS",
                            category = RoleNotificationCategory.KESEHATAN_UKS,
                            title = "UKS (${rec.status.label}): ${rec.studentName}",
                            message = "Keluhan: ${rec.complaint} (${rec.temperature}°C) • Diagnosa: ${rec.diagnosis}.",
                            timestamp = rec.admissionDate,
                            isUrgent = rec.status == HealthStatus.RUJUK_RS,
                            actionLabel = "Buka UKS",
                            targetTab = MainNavigationTab.HEALTH_DESK
                        )
                    )
                }

                // TAKZIRAN ALERT FOR SUPER ADMIN (< 75 POIN)
                disciplineViolations.groupBy { it.studentId }.forEach { (stId, viols) ->
                    val st = studentById[stId]
                    if (st != null) {
                        val pts = viols.sumOf { it.points }
                        if (pts >= 25) {
                            items.add(
                                RoleNotificationItem(
                                    id = "sa_takzir_warn_$stId",
                                    role = role,
                                    responsibilityScope = "Pengawasan Takziran & Kedisiplinan",
                                    category = RoleNotificationCategory.KEDISIPLINAN,
                                    title = "🚨 PERHATIAN TAKZIRAN: ${st.fullName} (${st.className})",
                                    message = "Tercatat ${viols.size} pelanggaran ($pts Poin). Santri teridentifikasi berhak menerima takziran.",
                                    timestamp = "Real-time",
                                    isUrgent = true,
                                    actionLabel = "Tetapkan Takzir",
                                    targetTab = MainNavigationTab.DISCIPLINE
                                )
                            )
                        }
                    }
                }

                items.add(
                    RoleNotificationItem(
                        id = "sa_cred_audit",
                        role = role,
                        responsibilityScope = "Keamanan Kredensial & Role",
                        category = RoleNotificationCategory.SISTEM_KEAMANAN,
                        title = "${managedUsers.size} Akun Pengurus & ${students.size} Pasang Akun Santri/Wali Aktif",
                        message = "Super Admin berwenang penuh mengelola User & Password login Santri, Wali Santri, dan Staf.",
                        timestamp = "Hari ini",
                        isUrgent = false,
                        actionLabel = "Kelola Akun",
                        targetTab = MainNavigationTab.SUPER_ADMIN_USER_MANAGEMENT
                    )
                )
            }

            UserRole.ADMIN -> {
                val pendingLeaves = leaveRequests.filter { it.status == LeaveStatus.PENDING }
                pendingLeaves.forEach { req ->
                    items.add(
                        RoleNotificationItem(
                            id = "adm_leave_${req.id}",
                            role = role,
                            responsibilityScope = "Tanggung Jawab Admin: Persetujuan Izin",
                            category = RoleNotificationCategory.PERIZINAN,
                            title = "Pengajuan Izin: ${req.studentName}",
                            message = "${req.leaveType} ke ${req.destination} (${req.startDate} - ${req.endDate}) • Alasan: ${req.reason}.",
                            timestamp = req.startDate,
                            isUrgent = true,
                            actionLabel = "Proses Izin",
                            targetTab = MainNavigationTab.ATTENDANCE,
                            targetAttendanceSubTab = 4
                        )
                    )
                }

                val activeUks = healthRecords.filter { it.status == HealthStatus.RAWAT_INAP || it.status == HealthStatus.RUJUK_RS }
                activeUks.forEach { rec ->
                    items.add(
                        RoleNotificationItem(
                            id = "adm_uks_${rec.id}",
                            role = role,
                            responsibilityScope = "Tanggung Jawab Admin: Pemantauan UKS",
                            category = RoleNotificationCategory.KESEHATAN_UKS,
                            title = "Santri Dirawat UKS: ${rec.studentName}",
                            message = "${rec.className} (${rec.roomName}) • ${rec.complaint} (${rec.status.label}).",
                            timestamp = rec.admissionDate,
                            isUrgent = true,
                            actionLabel = "Cek UKS",
                            targetTab = MainNavigationTab.HEALTH_DESK
                        )
                    )
                }

                val readyLaundry = laundryItems.filter { it.status == LaundryStatus.SIAP_DIAMBIL }
                if (readyLaundry.isNotEmpty()) {
                    items.add(
                        RoleNotificationItem(
                            id = "adm_laundry_ready",
                            role = role,
                            responsibilityScope = "Tanggung Jawab Admin: Operasional Asrama",
                            category = RoleNotificationCategory.LAUNDRY_ASRAMA,
                            title = "${readyLaundry.size} Kantong Laundry Santri Siap Diambil",
                            message = "Kantong ${readyLaundry.joinToString { it.bagCode }} telah selesai dicuci dan siap diambil santri.",
                            timestamp = "Hari ini",
                            isUrgent = false,
                            actionLabel = "Buka Laundry",
                            targetTab = MainNavigationTab.LAUNDRY
                        )
                    )
                }

                items.add(
                    RoleNotificationItem(
                        id = "adm_master_data",
                        role = role,
                        responsibilityScope = "Tanggung Jawab Admin: Kurikulum & Data Santri",
                        category = RoleNotificationCategory.TAHFIDZ,
                        title = "Administrasi ${students.size} Santri & Kurikulum Madin Aktif",
                        message = "Pastikan data kamar santri, jadwal kitab kuning, dan pengampu kelas Madin selalu mutakhir.",
                        timestamp = "Semester Ganjil",
                        isUrgent = false,
                        actionLabel = "Master Data",
                        targetTab = MainNavigationTab.ADMIN_MASTER_DATA
                    )
                )
            }

            UserRole.TEACHER -> {
                val revisionHafalan = hafalanRecords.filter {
                    it.status == HafalanStatus.PENDING || it.status == HafalanStatus.NEEDS_REVISION
                }
                if (revisionHafalan.isNotEmpty()) {
                    revisionHafalan.forEach { rec ->
                        items.add(
                            RoleNotificationItem(
                                id = "tch_hafalan_${rec.id}",
                                role = role,
                                responsibilityScope = "Tanggung Jawab Ustaz: Evaluasi Setoran Tahfidz",
                                category = RoleNotificationCategory.TAHFIDZ,
                                title = "Evaluasi Hafalan: ${rec.studentName} (QS. ${rec.surahName})",
                                message = "Ayat ${rec.ayatStart}-${rec.ayatEnd} (Juz ${rec.juzNumber}) • Status: ${rec.status.title}.",
                                timestamp = rec.timestamp,
                                isUrgent = rec.status == HafalanStatus.PENDING,
                                actionLabel = "Simak Setoran",
                                targetTab = MainNavigationTab.EDUCATION
                            )
                        )
                    }
                } else {
                    hafalanRecords.take(2).forEach { rec ->
                        items.add(
                            RoleNotificationItem(
                                id = "tch_hafalan_recent_${rec.id}",
                                role = role,
                                responsibilityScope = "Tanggung Jawab Ustaz: Pemantauan Halaqah",
                                category = RoleNotificationCategory.TAHFIDZ,
                                title = "Setoran Tercatat: ${rec.studentName} - QS. ${rec.surahName}",
                                message = "${rec.setoranType} Ayat ${rec.ayatStart}-${rec.ayatEnd} • Predikat: ${rec.kelancaran}.",
                                timestamp = rec.timestamp,
                                isUrgent = false,
                                actionLabel = "Buka Tahfidz",
                                targetTab = MainNavigationTab.EDUCATION
                            )
                        )
                    }
                }

                val sickStudents = healthRecords.filter { it.status != HealthStatus.PULANG_KE_ASRAMA }
                sickStudents.forEach { rec ->
                    items.add(
                        RoleNotificationItem(
                            id = "tch_uks_${rec.id}",
                            role = role,
                            responsibilityScope = "Info Wali Kelas/Halaqah: Santri Sakit",
                            category = RoleNotificationCategory.KESEHATAN_UKS,
                            title = "${rec.studentName} (${rec.className}) Sedang ${rec.status.label}",
                            message = "Keluhan: ${rec.complaint}. Mohon dimaklumi apabila berhalangan hadir di halaqah.",
                            timestamp = rec.admissionDate,
                            isUrgent = false,
                            actionLabel = "Lihat UKS",
                            targetTab = MainNavigationTab.HEALTH_DESK
                        )
                    )
                }
            }

            UserRole.TREASURER -> {
                val pendingProofs = paymentProofs.filter { it.status == PaymentProofStatus.MENUNGGU_VERIFIKASI }
                pendingProofs.forEach { proof ->
                    items.add(
                        RoleNotificationItem(
                            id = "trs_proof_${proof.id}",
                            role = role,
                            responsibilityScope = "Tanggung Jawab Bendahara: Verifikasi Bukti DANA",
                            category = RoleNotificationCategory.KEUANGAN,
                            title = "Verifikasi Bukti ${if (proof.proofPurposeType == "TOPUP_SALDO") "Setoran Saldo" else "Tagihan"}: ${proof.studentName}",
                            message = "Nominal ${SimpRepository.formatRupiah(proof.amount)} dari ${proof.senderAccountName} (${proof.paymentMethod}).",
                            timestamp = proof.submittedAt,
                            isUrgent = true,
                            actionLabel = "Verifikasi Sekarang",
                            targetTab = MainNavigationTab.BILLING_PROOF
                        )
                    )
                }

                val dueInvoices = invoices.filter { it.status != InvoiceStatus.LUNAS && it.isApproachingDueDate }
                dueInvoices.forEach { inv ->
                    items.add(
                        RoleNotificationItem(
                            id = "trs_inv_${inv.id}",
                            role = role,
                            responsibilityScope = "Tanggung Jawab Bendahara: Penagihan Syahriah",
                            category = RoleNotificationCategory.KEUANGAN,
                            title = "Tagihan ${inv.dueUrgencyLabel}: ${inv.studentName}",
                            message = "${inv.title} • Sisa tagihan ${SimpRepository.formatRupiah(inv.remainingBalance)} (Jatuh tempo: ${inv.dueDate}).",
                            timestamp = inv.dueDate,
                            isUrgent = true,
                            actionLabel = "Kelola Tagihan",
                            targetTab = MainNavigationTab.FINANCE
                        )
                    )
                }

                students.forEach { student ->
                    val bal = calculateBalance(student.id)
                    val threshold = rfidCards[student.id]?.minimumBalanceThreshold ?: 15_000L
                    if (bal < threshold) {
                        items.add(
                            RoleNotificationItem(
                                id = "trs_lowbal_${student.id}",
                                role = role,
                                responsibilityScope = "Tanggung Jawab Bendahara: Monitoring Saldo RFID",
                                category = RoleNotificationCategory.KEUANGAN,
                                title = "Saldo RFID Menipis: ${student.fullName}",
                                message = "Sisa saldo uang saku ${SimpRepository.formatRupiah(bal)} (di bawah batas ${SimpRepository.formatRupiah(threshold)}).",
                                timestamp = "Real-time",
                                isUrgent = false,
                                actionLabel = "Buku Tabungan",
                                targetTab = MainNavigationTab.FINANCE
                            )
                        )
                    }
                }
            }

            UserRole.STUDENT_OFFICER -> {
                val pendingLeaves = leaveRequests.filter { it.status == LeaveStatus.PENDING }
                pendingLeaves.forEach { req ->
                    items.add(
                        RoleNotificationItem(
                            id = "off_leave_${req.id}",
                            role = role,
                            responsibilityScope = "Tanggung Jawab Pengurus: Pemeriksaan Izin & Pos Keamanan",
                            category = RoleNotificationCategory.PERIZINAN,
                            title = "Pengajuan Izin Santri: ${req.studentName}",
                            message = "${req.leaveType} ke ${req.destination} (${req.startDate} s.d ${req.endDate}). Periksa kelengkapan surat jalan.",
                            timestamp = req.startDate,
                            isUrgent = true,
                            actionLabel = "Cek Perizinan",
                            targetTab = MainNavigationTab.ATTENDANCE,
                            targetAttendanceSubTab = 4
                        )
                    )
                }

                disciplineViolations.take(3).forEach { viol ->
                    val stName = studentById[viol.studentId]?.fullName ?: "Santri"
                    items.add(
                        RoleNotificationItem(
                            id = "off_disc_${viol.id}",
                            role = role,
                            responsibilityScope = "Tanggung Jawab Keamanan: Pengawasan Takzir",
                            category = RoleNotificationCategory.KEDISIPLINAN,
                            title = "Tindak Lanjut Takzir: $stName (+${viol.points} Poin)",
                            message = "${viol.violationTitle} • Sanksi: ${viol.sanction} (${viol.status}).",
                            timestamp = viol.date,
                            isUrgent = viol.severity == ViolationSeverity.BERAT,
                            actionLabel = "Cek Disiplin",
                            targetTab = MainNavigationTab.DISCIPLINE
                        )
                    )
                }

                val activeUks = healthRecords.filter { it.status != HealthStatus.PULANG_KE_ASRAMA }
                activeUks.forEach { rec ->
                    items.add(
                        RoleNotificationItem(
                            id = "off_uks_${rec.id}",
                            role = role,
                            responsibilityScope = "Tanggung Jawab Ketua Kamar: Pendampingan UKS",
                            category = RoleNotificationCategory.KESEHATAN_UKS,
                            title = "Warga Kamar di UKS: ${rec.studentName} (${rec.roomName})",
                            message = "${rec.status.label} di ${rec.bedNumber} • Keluhan: ${rec.complaint}.",
                            timestamp = rec.admissionDate,
                            isUrgent = rec.status == HealthStatus.RAWAT_INAP,
                            actionLabel = "Pantau UKS",
                            targetTab = MainNavigationTab.HEALTH_DESK
                        )
                    )
                }

                val readyLaundry = laundryItems.filter { it.status == LaundryStatus.SIAP_DIAMBIL }
                readyLaundry.forEach { item ->
                    items.add(
                        RoleNotificationItem(
                            id = "off_lnd_${item.id}",
                            role = role,
                            responsibilityScope = "Tanggung Jawab Pengurus: Distribusi Laundry Kamar",
                            category = RoleNotificationCategory.LAUNDRY_ASRAMA,
                            title = "Laundry Siap Ambil: Kantong ${item.bagCode} (${item.studentName})",
                            message = "${item.roomName} • ${item.itemDetails} (${item.weightKg} kg).",
                            timestamp = item.estimatedFinishedDate,
                            isUrgent = false,
                            actionLabel = "Ambil Laundry",
                            targetTab = MainNavigationTab.LAUNDRY
                        )
                    )
                }
            }

            UserRole.DIRECTOR -> {
                val seriousViolations = disciplineViolations.filter {
                    it.severity == ViolationSeverity.BERAT || it.severity == ViolationSeverity.SEDANG
                }
                seriousViolations.forEach { viol ->
                    val stName = studentById[viol.studentId]?.fullName ?: "Santri"
                    items.add(
                        RoleNotificationItem(
                            id = "dir_disc_${viol.id}",
                            role = role,
                            responsibilityScope = "Tinjauan Pengasuh: Pembinaan Akhlak & Disiplin",
                            category = RoleNotificationCategory.KEDISIPLINAN,
                            title = "Evaluasi Disiplin (${viol.severity.label}): $stName",
                            message = "${viol.violationTitle} (+${viol.points} poin) • Sanksi: ${viol.sanction}.",
                            timestamp = viol.date,
                            isUrgent = viol.severity == ViolationSeverity.BERAT,
                            actionLabel = "Tinjau Pembinaan",
                            targetTab = MainNavigationTab.DISCIPLINE
                        )
                    )
                }

                val unpaidInvoices = invoices.filter { it.status != InvoiceStatus.LUNAS }
                if (unpaidInvoices.isNotEmpty()) {
                    val totalArrears = unpaidInvoices.sumOf { it.remainingBalance }
                    items.add(
                        RoleNotificationItem(
                            id = "dir_finance_summary",
                            role = role,
                            responsibilityScope = "Ikhtisar Eksekutif Keuangan Pondok",
                            category = RoleNotificationCategory.KEUANGAN,
                            title = "${unpaidInvoices.size} Tagihan Belum Lunas (${SimpRepository.formatRupiah(totalArrears)})",
                            message = "Tinjau realisasi penerimaan syahriah dan rekonsiliasi pembayaran DANA pesantren.",
                            timestamp = "Bulan Ini",
                            isUrgent = false,
                            actionLabel = "Laporan Kas",
                            targetTab = MainNavigationTab.FINANCE
                        )
                    )
                }

                val activeUks = healthRecords.filter { it.status != HealthStatus.PULANG_KE_ASRAMA }
                if (activeUks.isNotEmpty()) {
                    items.add(
                        RoleNotificationItem(
                            id = "dir_uks_summary",
                            role = role,
                            responsibilityScope = "Perhatian Pengasuh: Kesehatan Santri",
                            category = RoleNotificationCategory.KESEHATAN_UKS,
                            title = "${activeUks.size} Santri Sedang Dirawat / Istirahat di UKS",
                            message = "Santri: ${activeUks.joinToString { "${it.studentName} (${it.diagnosis})" }}.",
                            timestamp = "Hari ini",
                            isUrgent = activeUks.any { it.status == HealthStatus.RUJUK_RS },
                            actionLabel = "Lihat UKS",
                            targetTab = MainNavigationTab.HEALTH_DESK
                        )
                    )
                }
            }

            UserRole.GUARDIAN -> {
                val child = linkedStudent
                if (child == null) {
                    items.add(
                        RoleNotificationItem(
                            id = "grd_unlinked_${user.id}",
                            role = role,
                            responsibilityScope = "Sistem & Penautan Akun Wali",
                            category = RoleNotificationCategory.SISTEM_KEAMANAN,
                            title = "Akun Belum Ditautkan ke Data Santri",
                            message = "Akun Wali Santri Anda belum tertaut dengan NIS/ID Santri yang valid. Hubungi Admin Pondok untuk menautkan data putra/putri Anda.",
                            timestamp = "Sistem",
                            isUrgent = false,
                            actionLabel = "Info Akun",
                            targetTab = MainNavigationTab.DASHBOARD
                        )
                    )
                } else {
                    val childInvoices = invoices.filter { it.studentId == child.id && it.status != InvoiceStatus.LUNAS }
                    childInvoices.forEach { inv ->
                        items.add(
                            RoleNotificationItem(
                                id = "grd_inv_${inv.id}",
                                role = role,
                                responsibilityScope = "Kewajiban Wali Santri: Tagihan Putra/Putri",
                                category = RoleNotificationCategory.KEUANGAN,
                                title = "Tagihan ${child.fullName}: ${inv.title}",
                                message = "Nominal ${SimpRepository.formatRupiah(inv.remainingBalance)} • ${inv.dueUrgencyLabel} (${inv.dueDate}).",
                                timestamp = inv.dueDate,
                                isUrgent = inv.isApproachingDueDate,
                                actionLabel = "Bayar / Bukti",
                                targetTab = MainNavigationTab.BILLING_PROOF
                            )
                        )
                    }

                    val bal = calculateBalance(child.id)
                    val threshold = rfidCards[child.id]?.minimumBalanceThreshold ?: user.minimumBalanceThreshold
                    val isLow = bal < threshold
                    items.add(
                        RoleNotificationItem(
                            id = "grd_bal_${child.id}",
                            role = role,
                            responsibilityScope = "Kewajiban Wali Santri: Uang Saku & Kartu RFID",
                            category = RoleNotificationCategory.KEUANGAN,
                            title = if (isLow) "⚠️ Saldo RFID ${child.nickName} Menipis (${SimpRepository.formatRupiah(bal)})"
                            else "Saldo Uang Saku ${child.nickName}: ${SimpRepository.formatRupiah(bal)}",
                            message = if (isLow) "Saldo berada di bawah batas peringatan (${SimpRepository.formatRupiah(threshold)}). Segera lakukan Setoran Saldo via DANA."
                            else "Saldo kartu RFID aman untuk transaksi kantin & koperasi pesantren.",
                            timestamp = "Real-time",
                            isUrgent = isLow,
                            actionLabel = "Setor Saldo",
                            targetTab = MainNavigationTab.FINANCE
                        )
                    )

                    val childHafalan = hafalanRecords.filter { it.studentId == child.id }.take(2)
                    childHafalan.forEach { rec ->
                        items.add(
                            RoleNotificationItem(
                                id = "grd_haf_${rec.id}",
                                role = role,
                                responsibilityScope = "Pemantauan Wali: Perkembangan Tahfidz Anak",
                                category = RoleNotificationCategory.TAHFIDZ,
                                title = "Setoran ${child.nickName}: QS. ${rec.surahName} (${rec.ayatStart}-${rec.ayatEnd})",
                                message = "Predikat: ${rec.kelancaran} • Disimak oleh ${rec.teacherName}.",
                                timestamp = rec.timestamp,
                                isUrgent = false,
                                actionLabel = "Lihat Tahfidz",
                                targetTab = MainNavigationTab.EDUCATION
                            )
                        )
                    }

                    val childHealth = healthRecords.filter { it.studentId == child.id && it.status != HealthStatus.PULANG_KE_ASRAMA }
                    childHealth.forEach { rec ->
                        items.add(
                            RoleNotificationItem(
                                id = "grd_uks_${rec.id}",
                                role = role,
                                responsibilityScope = "Pemantauan Wali: Kondisi Kesehatan Anak",
                                category = RoleNotificationCategory.KESEHATAN_UKS,
                                title = "Info UKS ${child.nickName}: ${rec.status.label}",
                                message = "Keluhan: ${rec.complaint} • Penanganan: ${rec.treatment} oleh ${rec.nurseName}.",
                                timestamp = rec.admissionDate,
                                isUrgent = true,
                                actionLabel = "Detail UKS",
                                targetTab = MainNavigationTab.HEALTH_DESK
                            )
                        )
                    }
                }
            }

            UserRole.STUDENT -> {
                val me = linkedStudent
                if (me == null) {
                    items.add(
                        RoleNotificationItem(
                            id = "stu_unlinked_${user.id}",
                            role = role,
                            responsibilityScope = "Sistem & Penautan Akun Santri",
                            category = RoleNotificationCategory.SISTEM_KEAMANAN,
                            title = "Akun Belum Ditautkan ke Profil Santri",
                            message = "Akun Santri Anda belum tertaut dengan data induk santri. Silakan hubungi pengurus atau Admin Pondok.",
                            timestamp = "Sistem",
                            isUrgent = false,
                            actionLabel = "Info Akun",
                            targetTab = MainNavigationTab.DASHBOARD
                        )
                    )
                } else {
                    val myHafalan = hafalanRecords.filter { it.studentId == me.id }.take(2)
                    myHafalan.forEach { rec ->
                        items.add(
                            RoleNotificationItem(
                                id = "stu_haf_${rec.id}",
                                role = role,
                                responsibilityScope = "Kewajiban Santri: Target & Evaluasi Tahfidz",
                                category = RoleNotificationCategory.TAHFIDZ,
                                title = "Hasil Setoran QS. ${rec.surahName}: ${rec.status.title}",
                                message = "Ayat ${rec.ayatStart}-${rec.ayatEnd} (${rec.kelancaran}) • Catatan Ustaz: ${rec.notes.ifBlank { "Pertahankan kelancaran murajaah" }}.",
                                timestamp = rec.timestamp,
                                isUrgent = rec.status == HafalanStatus.NEEDS_REVISION,
                                actionLabel = "Buka Tahfidz",
                                targetTab = MainNavigationTab.EDUCATION
                            )
                        )
                    }

                    val myLaundry = laundryItems.filter { it.studentId == me.id && it.status != LaundryStatus.SELESAI }
                    myLaundry.forEach { lnd ->
                        items.add(
                            RoleNotificationItem(
                                id = "stu_lnd_${lnd.id}",
                                role = role,
                                responsibilityScope = "Kebutuhan Harian Santri: Status Laundry Saya",
                                category = RoleNotificationCategory.LAUNDRY_ASRAMA,
                                title = "Laundry Kantong ${lnd.bagCode}: ${lnd.status.title}",
                                message = "${lnd.itemDetails} (${lnd.weightKg} kg) • Estimasi selesai: ${lnd.estimatedFinishedDate}.",
                                timestamp = lnd.receivedDate,
                                isUrgent = lnd.status == LaundryStatus.SIAP_DIAMBIL,
                                actionLabel = "Cek Laundry",
                                targetTab = MainNavigationTab.LAUNDRY
                            )
                        )
                    }

                    val bal = calculateBalance(me.id)
                    val threshold = rfidCards[me.id]?.minimumBalanceThreshold ?: 15_000L
                    val isLow = bal < threshold
                    items.add(
                        RoleNotificationItem(
                            id = "stu_bal_${me.id}",
                            role = role,
                            responsibilityScope = "Dompet Santri: Saldo Kartu RFID Saya",
                            category = RoleNotificationCategory.KEUANGAN,
                            title = if (isLow) "⚠️ Saldo Kartu RFID Menipis (${SimpRepository.formatRupiah(bal)})"
                            else "Saldo Kartu RFID Aktif: ${SimpRepository.formatRupiah(bal)}",
                            message = if (isLow) "Saldo uang saku di bawah ${SimpRepository.formatRupiah(threshold)}. Hubungi wali untuk Setoran Uang Saku."
                            else "Kartu siap digunakan untuk transaksi kantin dan koperasi pesantren.",
                            timestamp = "Hari ini",
                            isUrgent = isLow,
                            actionLabel = "Lihat Tabungan",
                            targetTab = MainNavigationTab.FINANCE
                        )
                    )
                }
            }
        }

        // Notifikasi Ringkasan Auto-Fill WorkManager (Setiap 2 Jam) kepada Pengurus Terkait
        if (role in setOf(UserRole.SUPER_ADMIN, UserRole.ADMIN, UserRole.TEACHER, UserRole.STUDENT_OFFICER, UserRole.DIRECTOR)) {
            val relevantSummaries = autoFillSummaries.filter { summary ->
                when (role) {
                    UserRole.TEACHER -> AutoFillActivityType.MADIN in summary.filledActivityTypes || summary.filledActivityTypes.isNotEmpty()
                    UserRole.ADMIN -> AutoFillActivityType.KEGIATAN in summary.filledActivityTypes || AutoFillActivityType.MADIN in summary.filledActivityTypes || summary.filledActivityTypes.isNotEmpty()
                    else -> true
                }
            }.take(3)

            relevantSummaries.forEach { summary ->
                val activitiesPreview = summary.filledActivities.take(3).joinToString(", ") +
                    if (summary.filledActivities.size > 3) " (+${summary.filledActivities.size - 3} lainnya)" else ""
                items.add(
                    RoleNotificationItem(
                        id = "autofill_wm_${role.name}_${summary.id}",
                        role = role,
                        responsibilityScope = "WorkManager Auto-Fill (2 Jam): ${summary.targetOfficers.joinToString()}",
                        category = RoleNotificationCategory.KEDISIPLINAN,
                        title = "⚡ Ringkasan Auto-Fill: ${summary.summaryHeadline}",
                        message = "Kegiatan: $activitiesPreview • Diisi otomatis dengan status default Hadir (${summary.hadirCountPerSession} Hadir, ${summary.sakitCountPerSession} Sakit, ${summary.izinCountPerSession} Izin) karena > 2 jam belum diabsen pengurus.",
                        timestamp = summary.timestamp,
                        isUrgent = true,
                        actionLabel = "Tinjau Presensi",
                        targetTab = MainNavigationTab.ATTENDANCE,
                        targetAttendanceSubTab = 0
                    )
                )
            }
        }

        // Notifikasi Kehadiran Absensi Per Santri Real-Time (Cloud attendance_notifications)
        val serviceInstance = StudentAttendanceNotificationService.instance
        if (serviceInstance.isAttendanceNotifEnabled.value && attendanceNotifications.isNotEmpty()) {
            val applyModeFilter = role == UserRole.GUARDIAN || role == UserRole.STUDENT
            val scopedAttendance = serviceInstance.filterForRole(
                items = attendanceNotifications,
                user = user,
                mode = serviceInstance.filterMode.value,
                applyModeFilter = applyModeFilter
            ).take(if (role == UserRole.GUARDIAN || role == UserRole.STUDENT) 25 else 12)

            scopedAttendance.forEach { att ->
                val (badgeHex, containerHex, normalizedBadge) = resolveAttendanceBadgePalette(att.statusCode.ifBlank { att.status })
                val isUrgentStatus = serviceInstance.isUrgentAttendanceStatus(att.statusCode.ifBlank { att.status })
                items.add(
                    RoleNotificationItem(
                        id = att.id,
                        role = role,
                        responsibilityScope = if (role == UserRole.GUARDIAN) {
                            "Kehadiran Real-Time Putra/Putri"
                        } else {
                            "Pantauan Presensi Santri Real-Time"
                        },
                        category = RoleNotificationCategory.PRESENSI,
                        title = "${att.sessionName} • ${att.studentName}",
                        message = "NIS: ${att.nis} • Status: $normalizedBadge • Pukul ${att.timestamp} (${att.date}) • Pencatat: ${att.recordedBy}.",
                        timestamp = "${att.timestamp} • ${att.date}",
                        isUrgent = isUrgentStatus,
                        actionLabel = "Lihat Presensi",
                        targetTab = MainNavigationTab.ATTENDANCE,
                        targetAttendanceSubTab = 0,
                        isRead = att.isRead || (att.id in readIds),
                        statusBadgeLabel = normalizedBadge,
                        statusBadgeColorHex = badgeHex,
                        statusContainerColorHex = containerHex
                    )
                )
            }
        }

        // Notifikasi Jatah Rutin Mingguan & Pembatasan Jajan Harian Real-Time (Cloud pocket_money_notifications)
        if (pocketMoneyNotifications.isNotEmpty()) {
            val scopedPocketMoneyNotifs = PocketMoneyNotificationService.instance.filterForRole(
                items = pocketMoneyNotifications,
                user = user
            ).take(if (role == UserRole.GUARDIAN || role == UserRole.STUDENT) 20 else 10)

            scopedPocketMoneyNotifs.forEach { pm ->
                val notifType = PocketMoneyNotificationType.fromCode(pm.eventType)
                val badgeHex = if (notifType == PocketMoneyNotificationType.WEEKLY_DISBURSEMENT) 0xFF047857 else 0xFFB45309
                val containerHex = if (notifType == PocketMoneyNotificationType.WEEKLY_DISBURSEMENT) 0xFFD1FAE5 else 0xFFFEF3C7
                items.add(
                    RoleNotificationItem(
                        id = pm.id,
                        role = role,
                        responsibilityScope = if (role == UserRole.GUARDIAN) {
                            "Uang Saku & Limit Jajan Putra/Putri"
                        } else {
                            "Pengelolaan Uang Saku Santri Real-Time"
                        },
                        category = RoleNotificationCategory.KEUANGAN,
                        title = pm.title.ifBlank { "Info Uang Saku • ${pm.studentName}" },
                        message = pm.message.ifBlank {
                            "${pm.studentName} • Limit Mingguan: ${SimpRepository.formatRupiah(pm.weeklyLimit)} (${pm.weeklyLimitStatusLabel}) • Limit Harian: ${SimpRepository.formatRupiah(pm.dailyLimit)}/hr • Sisa Saldo: ${SimpRepository.formatRupiah(pm.currentBalance)}."
                        },
                        timestamp = "${pm.timestamp} • ${pm.date}".trim(' ', '•'),
                        isUrgent = !pm.isRead,
                        actionLabel = "Lihat Uang Saku",
                        targetTab = MainNavigationTab.FINANCE,
                        isRead = pm.isRead || (pm.id in readIds),
                        statusBadgeLabel = notifType.badgeLabel,
                        statusBadgeColorHex = badgeHex,
                        statusContainerColorHex = containerHex
                    )
                )
            }
        }

        // Notifikasi Rekap Ketidakhadiran Takziran & Selesai Pembinaan Real-Time (Cloud discipline_notifications)
        if (disciplineNotifications.isNotEmpty()) {
            val scopedDiscNotifs = DisciplineNotificationService.instance.filterForRole(
                items = disciplineNotifications,
                user = user
            ).take(if (role == UserRole.GUARDIAN || role == UserRole.STUDENT) 20 else 12)

            scopedDiscNotifs.forEach { disc ->
                val eventType = DisciplineNotificationEventType.fromCode(disc.eventType)
                val isCompleted = eventType == DisciplineNotificationEventType.SANCTION_COMPLETED
                val badgeHex = if (isCompleted) 0xFF047857 else 0xFFB45309
                val containerHex = if (isCompleted) 0xFFD1FAE5 else 0xFFFEF3C7
                items.add(
                    RoleNotificationItem(
                        id = disc.id,
                        role = role,
                        responsibilityScope = if (role == UserRole.GUARDIAN || role == UserRole.STUDENT) {
                            "Kedisiplinan & Takziran Putra/Putri"
                        } else {
                            "Rekap Takziran & Pembinaan Real-Time"
                        },
                        category = RoleNotificationCategory.KEDISIPLINAN,
                        title = disc.title.ifBlank { "Info Takziran • ${disc.studentName}" },
                        message = disc.message.ifBlank { disc.activitySummary },
                        timestamp = "${disc.timestamp} • ${disc.date}".trim(' ', '•'),
                        isUrgent = !disc.isRead && !isCompleted,
                        actionLabel = "Lihat Takzir",
                        targetTab = MainNavigationTab.DISCIPLINE,
                        isRead = disc.isRead || (disc.id in readIds),
                        statusBadgeLabel = disc.statusLabel.ifBlank { eventType.badgeLabel },
                        statusBadgeColorHex = badgeHex,
                        statusContainerColorHex = containerHex
                    )
                )
            }
        }

        // Filter berdasarkan peran aktif (role) dan preferensi notifikasi milik currentUser
        val allowedCategories = getAllowedCategoriesForRole(role).toSet()
        val filteredItems = items.filter { item ->
            if (item.role != role || item.category !in allowedCategories) return@filter false
            if ("${role.name}_${item.category.name}" in disabledCategoryKeys) return@filter false

            val isLowBalItem = item.id.contains("_lowbal_") || item.id.contains("_bal_")
            val isBillingItem = item.id.contains("_inv_") || item.id.contains("_proof_") || item.id == "dir_finance_summary"
            val isAttendanceOrLeaveItem = item.category == RoleNotificationCategory.PERIZINAN ||
                item.category == RoleNotificationCategory.PRESENSI ||
                item.id.startsWith("autofill_wm_")
            val isCanteenItem = item.id.contains("_canteen_")
            val isGuardianTahfidzItem = role == UserRole.GUARDIAN && item.category == RoleNotificationCategory.TAHFIDZ
            val isStudentTahfidzItem = role == UserRole.STUDENT && item.category == RoleNotificationCategory.TAHFIDZ
            val isStudentLaundryItem = role == UserRole.STUDENT && item.category == RoleNotificationCategory.LAUNDRY_ASRAMA

            when {
                isLowBalItem && !user.lowBalanceNotificationEnabled -> false
                isBillingItem && !user.monthlyBillingNotificationEnabled -> false
                isAttendanceOrLeaveItem && !user.dailyAttendanceNotificationEnabled -> false
                isGuardianTahfidzItem && !user.dailyAttendanceNotificationEnabled -> false
                isStudentTahfidzItem && !user.dailyAttendanceNotificationEnabled -> false
                isStudentLaundryItem && !user.monthlyBillingNotificationEnabled -> false
                isCanteenItem && !user.canteenTxNotificationEnabled -> false
                else -> true
            }
        }.map { item ->
            item.copy(isRead = item.isRead || item.id in readIds)
        }

        return filteredItems.sortedWith(
            compareBy<RoleNotificationItem> { it.isRead }
                .thenByDescending { it.isUrgent }
        )
    }

    fun getBadgeCountForTab(
        role: UserRole,
        tab: MainNavigationTab,
        notifications: List<RoleNotificationItem>
    ): Int {
        return when (tab) {
            MainNavigationTab.ATTENDANCE -> notifications.count {
                it.targetTab == MainNavigationTab.ATTENDANCE && it.isUrgent && !it.isRead
            }
            MainNavigationTab.FINANCE -> notifications.count {
                it.targetTab == MainNavigationTab.FINANCE && it.isUrgent && !it.isRead
            }
            MainNavigationTab.BILLING_PROOF -> notifications.count {
                it.targetTab == MainNavigationTab.BILLING_PROOF && it.isUrgent && !it.isRead
            }
            MainNavigationTab.HEALTH_DESK -> notifications.count {
                it.targetTab == MainNavigationTab.HEALTH_DESK && it.isUrgent && !it.isRead
            }
            MainNavigationTab.EDUCATION -> notifications.count {
                it.targetTab == MainNavigationTab.EDUCATION && it.isUrgent && !it.isRead
            }
            MainNavigationTab.DISCIPLINE -> notifications.count {
                it.targetTab == MainNavigationTab.DISCIPLINE && it.isUrgent && !it.isRead
            }
            MainNavigationTab.LAUNDRY -> notifications.count {
                it.targetTab == MainNavigationTab.LAUNDRY && it.isUrgent && !it.isRead
            }
            else -> 0
        }
    }
}

@Composable
fun RoleNotificationCenterDialog(
    currentUser: UserProfile,
    notifications: List<RoleNotificationItem>,
    onSelectNotification: (RoleNotificationItem) -> Unit,
    onSimulateRoleSnackbar: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val readIdsState by RoleNotificationGenerator.readNotificationIds.collectAsState()

    LaunchedEffect(currentUser.id) {
        RoleNotificationGenerator.loadReadNotificationIds(context, currentUser.id)
    }

    var selectedCategory by remember(currentUser.role) { mutableStateOf<RoleNotificationCategory?>(null) }
    val allowedRoleCategories = remember(currentUser.role) {
        RoleNotificationGenerator.getAllowedCategoriesForRole(currentUser.role)
    }

    val resolvedNotifications = remember(notifications, readIdsState, currentUser.role, allowedRoleCategories) {
        notifications
            .filter { it.role == currentUser.role && it.category in allowedRoleCategories }
            .map { it.copy(isRead = it.isRead || it.id in readIdsState) }
    }

    val displayedNotifications = remember(resolvedNotifications, selectedCategory) {
        if (selectedCategory == null) resolvedNotifications
        else resolvedNotifications.filter { it.category == selectedCategory }
    }

    val profile = remember(currentUser.role) {
        RoleNotificationGenerator.getResponsibilityProfile(currentUser.role)
    }
    val urgentCount = remember(resolvedNotifications) {
        resolvedNotifications.count { it.isUrgent && !it.isRead }
    }
    val unreadCount = remember(resolvedNotifications) {
        resolvedNotifications.count { !it.isRead }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 560.dp)
                .fillMaxHeight(0.88f)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .testTag("role_notification_center_dialog"),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(EmeraldPrimary)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.NotificationsActive,
                                        contentDescription = null,
                                        tint = GoldAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "Notifikasi",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 15.sp,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "${currentUser.role.title} • ${currentUser.name}",
                                        fontSize = 11.sp,
                                        color = Color.White.copy(alpha = 0.88f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Tutup",
                                    tint = Color.White
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White.copy(alpha = 0.14f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VerifiedUser,
                                        contentDescription = null,
                                        tint = GoldAccent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = profile.scopeBadge,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (urgentCount > 0) StatusError else GoldAccent
                                ) {
                                    Text(
                                        text = if (urgentCount > 0) "$urgentCount Prioritas" else "$unreadCount Belum Dibaca",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (urgentCount > 0) Color.White else Color.Black,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Baris Filter Chip Kategori & Tandai Semua Sudah Dibaca
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { selectedCategory = null },
                            label = {
                                Text(
                                    text = "Semua (${resolvedNotifications.size})",
                                    fontSize = 11.sp,
                                    fontWeight = if (selectedCategory == null) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldPrimary,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("filter_chip_all")
                        )

                        allowedRoleCategories.forEach { category ->
                            val countInCategory = resolvedNotifications.count { it.category == category }
                            val isSelected = selectedCategory == category
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedCategory = if (isSelected) null else category
                                },
                                label = {
                                    Text(
                                        text = "${category.label} ($countInCategory)",
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(category.badgeColorHex),
                                    selectedLabelColor = Color.White
                                ),
                                modifier = Modifier.testTag("filter_chip_${category.name}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Daftar Notifikasi (${displayedNotifications.size}) • $unreadCount Belum Dibaca",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        TextButton(
                            onClick = {
                                RoleNotificationGenerator.markAllAsRead(
                                    context = context,
                                    userId = currentUser.id,
                                    notificationIds = resolvedNotifications.map { it.id }
                                )
                                StudentAttendanceNotificationService.instance.markAllAsRead(
                                    studentId = if (currentUser.role == UserRole.GUARDIAN || currentUser.role == UserRole.STUDENT) {
                                        currentUser.linkedStudentId
                                    } else {
                                        null
                                    },
                                    context = context
                                )
                                PocketMoneyNotificationService.instance.markAllAsRead(
                                    studentId = if (currentUser.role == UserRole.GUARDIAN || currentUser.role == UserRole.STUDENT) {
                                        currentUser.linkedStudentId
                                    } else {
                                        null
                                    },
                                    context = context
                                )
                                DisciplineNotificationService.instance.markAllAsRead(
                                    studentId = if (currentUser.role == UserRole.GUARDIAN || currentUser.role == UserRole.STUDENT) {
                                        currentUser.linkedStudentId
                                    } else {
                                        null
                                    },
                                    context = context
                                )
                            },
                            enabled = unreadCount > 0,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("mark_all_read_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DoneAll,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Tandai Semua Sudah Dibaca",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Content List
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (displayedNotifications.isEmpty()) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DoneAll,
                                        contentDescription = null,
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Text(
                                        text = "Belum ada notifikasi",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        }
                    } else {
                        items(displayedNotifications, key = { it.id }) { item ->
                            RoleNotificationCardItem(
                                item = item,
                                onClick = {
                                    RoleNotificationGenerator.markAsRead(context, currentUser.id, item.id)
                                    if (item.id.startsWith("attnotif_")) {
                                        StudentAttendanceNotificationService.instance.markAsRead(item.id, context)
                                    }
                                    if (item.id.startsWith("pmnotif_")) {
                                        PocketMoneyNotificationService.instance.markAsRead(item.id, context)
                                    }
                                    if (item.id.startsWith("discnotif_")) {
                                        DisciplineNotificationService.instance.markAsRead(item.id, context)
                                    }
                                    onSelectNotification(item)
                                }
                            )
                        }
                    }
                }

                // Footer Actions
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            onDismiss()
                            onOpenNotificationSettings()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pengaturan Notifikasi", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text("Tutup", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun RoleNotificationCardItem(
    item: RoleNotificationItem,
    onClick: () -> Unit
) {
    val badgeColor = Color(item.category.badgeColorHex)
    val containerColor = Color(item.category.containerColorHex)
    val categoryIcon: ImageVector = when (item.category) {
        RoleNotificationCategory.PRESENSI -> Icons.AutoMirrored.Filled.FactCheck
        RoleNotificationCategory.PERIZINAN -> Icons.Default.AssignmentLate
        RoleNotificationCategory.KEUANGAN -> Icons.Default.AccountBalanceWallet
        RoleNotificationCategory.TAHFIDZ -> Icons.AutoMirrored.Filled.MenuBook
        RoleNotificationCategory.KESEHATAN_UKS -> Icons.Default.LocalHospital
        RoleNotificationCategory.KEDISIPLINAN -> Icons.Default.Gavel
        RoleNotificationCategory.LAUNDRY_ASRAMA -> Icons.Default.LocalLaundryService
        RoleNotificationCategory.SISTEM_KEAMANAN -> Icons.Default.Security
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("role_notif_item_${item.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                item.isRead -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                item.isUrgent -> containerColor.copy(alpha = 0.35f)
                else -> MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (item.isUrgent && !item.isRead) 1.2.dp else 1.dp,
            color = if (item.isUrgent && !item.isRead) badgeColor.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        PesantrenKopSuratHeader()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = containerColor
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = categoryIcon,
                                contentDescription = null,
                                tint = badgeColor,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = item.category.label,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = badgeColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (!item.statusBadgeLabel.isNullOrBlank() &&
                        item.statusBadgeColorHex != null &&
                        item.statusContainerColorHex != null
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(item.statusContainerColorHex)
                        ) {
                            Text(
                                text = item.statusBadgeLabel,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(item.statusBadgeColorHex),
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!item.isRead) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(EmeraldPrimary)
                        )
                    } else {
                        Text(
                            text = "Dibaca",
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (item.isUrgent) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = StatusError
                        ) {
                            Text(
                                text = "PENTING",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Text(
                text = item.title,
                fontWeight = if (item.isRead) FontWeight.SemiBold else FontWeight.Bold,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = item.message,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 15.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "🕒 ${item.timestamp}",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilledTonalButton(
                    onClick = onClick,
                    modifier = Modifier.heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = badgeColor,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = item.actionLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }
}

internal fun resolveAttendanceBadgePalette(statusOrCode: String): Triple<Long, Long, String> {
    val norm = statusOrCode.trim().uppercase()
    return when {
        norm == "H" || norm.contains("HADIR") -> Triple(0xFF15803D, 0xFFDCFCE7, "Hadir")
        norm == "I" || norm.contains("IZIN") -> Triple(0xFF0369A1, 0xFFE0F2FE, "Izin")
        norm == "S" || norm.contains("SAKIT") -> Triple(0xFFB45309, 0xFFFEF3C7, "Sakit")
        norm == "T" || norm.contains("TERLAMBAT") || norm.contains("TELAT") -> Triple(0xFFC2410C, 0xFFFFEDD5, "Terlambat")
        else -> Triple(0xFFDC2626, 0xFFFEE2E2, "Alfa / Tanpa Keterangan")
    }
}

@Composable
fun StudentAttendanceNotificationHistoryCard(
    notification: StudentAttendanceNotification,
    onMarkAsRead: () -> Unit,
    onSendWhatsAppClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val (badgeHex, containerHex, statusLabel) = resolveAttendanceBadgePalette(
        notification.statusCode.ifBlank { notification.status }
    )
    val badgeColor = Color(badgeHex)
    val containerColor = Color(containerHex)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onMarkAsRead() }
            .testTag("student_attendance_notif_card_${notification.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (notification.isRead) {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (!notification.isRead) 1.3.dp else 1.dp,
            color = if (!notification.isRead) badgeColor.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        PesantrenKopSuratHeader()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = containerColor
                    ) {
                        Text(
                            text = statusLabel,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = badgeColor,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = notification.sessionName,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                if (!notification.isRead) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(EmeraldPrimary)
                    )
                } else {
                    Text(
                        text = "Dibaca",
                        fontSize = 9.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = "${notification.studentName} • NIS ${notification.nis}",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "🕒 Pukul ${notification.timestamp.ifBlank { "-" }} (${notification.date.ifBlank { "-" }})",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Pengurus pencatat: ${notification.recordedBy.ifBlank { "Pengurus" }}",
                        fontSize = 10.5.sp,
                        color = EmeraldPrimary,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (onSendWhatsAppClick != null) {
                    IconButton(
                        onClick = onSendWhatsAppClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("notif_send_wa_${notification.id}")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Kirim WA ke Wali ${notification.studentName}",
                            tint = Color(0xFF16A34A),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PocketMoneyNotificationHistoryCard(
    notification: PocketMoneyNotification,
    onMarkAsRead: () -> Unit,
    onSendWhatsAppClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val notifType = PocketMoneyNotificationType.fromCode(notification.eventType)
    val badgeColor = if (notifType == PocketMoneyNotificationType.WEEKLY_DISBURSEMENT) EmeraldPrimary else GoldDark
    val containerColor = if (notifType == PocketMoneyNotificationType.WEEKLY_DISBURSEMENT) EmeraldContainer else GoldContainer

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onMarkAsRead() }
            .testTag("pocket_money_notif_card_${notification.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (notification.isRead) {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (!notification.isRead) 1.3.dp else 1.dp,
            color = if (!notification.isRead) badgeColor.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        PesantrenKopSuratHeader()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = containerColor
                    ) {
                        Text(
                            text = notifType.badgeLabel,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = badgeColor,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = notification.studentName,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                if (!notification.isRead) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(EmeraldPrimary)
                    )
                } else {
                    Text(
                        text = "Dibaca",
                        fontSize = 9.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = notification.title.ifBlank { "Info Uang Saku Santri" },
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "Jadwal Rutin: Malam Senin Rp 20.000 & Hari Jumat Rp 15.000",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Limit Mingguan: ${SimpRepository.formatRupiah(notification.weeklyLimit)}/mgg • Limit Harian: ${SimpRepository.formatRupiah(notification.dailyLimit)}/hr",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary
                    )
                    Text(
                        text = "Status Limit: ${notification.weeklyLimitStatusLabel} • Sisa Saldo: ${SimpRepository.formatRupiah(notification.currentBalance)}",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pukul ${notification.timestamp.ifBlank { "-" }} (${notification.date.ifBlank { "-" }})",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Pengurus: ${notification.recordedBy.ifBlank { "Pengurus Keuangan Santri" }}",
                        fontSize = 10.5.sp,
                        color = EmeraldPrimary,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (onSendWhatsAppClick != null) {
                    IconButton(
                        onClick = onSendWhatsAppClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("pm_notif_send_wa_${notification.id}")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Kirim Info Uang Saku ke WA Wali ${notification.studentName}",
                            tint = Color(0xFF16A34A),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DisciplineNotificationHistoryCard(
    notification: DisciplineNotification,
    onMarkAsRead: () -> Unit,
    onOpenDisciplineAction: (() -> Unit)? = null,
    onSendWhatsAppClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val eventType = DisciplineNotificationEventType.fromCode(notification.eventType)
    val isCompleted = eventType == DisciplineNotificationEventType.SANCTION_COMPLETED
    val badgeColor = if (isCompleted) Color(0xFF047857) else Color(0xFFB45309)
    val containerColor = if (isCompleted) Color(0xFFD1FAE5) else Color(0xFFFEF3C7)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onMarkAsRead() }
            .testTag("discipline_notif_card_${notification.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (notification.isRead) {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (!notification.isRead) 1.3.dp else 1.dp,
            color = if (!notification.isRead) badgeColor.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        PesantrenKopSuratHeader()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = containerColor
                    ) {
                        Text(
                            text = notification.statusLabel.ifBlank { eventType.badgeLabel },
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = badgeColor,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = notification.studentName,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                if (!notification.isRead) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(GoldAccent)
                    )
                } else {
                    Text(
                        text = "Dibaca",
                        fontSize = 9.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = notification.title.ifBlank { "Info Takziran & Pembinaan" },
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (notification.activitySummary.isNotBlank()) {
                        Text(
                            text = "Rekap: ${notification.activitySummary}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = notification.message,
                        fontSize = 10.5.sp,
                        lineHeight = 15.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Tanggungan Aktif: ${notification.activeViolationCount} • Selesai Pembinaan: ${notification.completedCount}",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pukul ${notification.timestamp.ifBlank { "-" }} (${notification.date.ifBlank { "-" }})",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Pencatat: ${notification.recordedBy.ifBlank { "Pengurus Keamanan" }}",
                        fontSize = 10.5.sp,
                        color = GoldDark,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onOpenDisciplineAction != null) {
                        TextButton(
                            onClick = {
                                onMarkAsRead()
                                onOpenDisciplineAction()
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("disc_notif_open_${notification.id}")
                        ) {
                            Text("Detail Takzir", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (onSendWhatsAppClick != null) {
                        IconButton(
                            onClick = onSendWhatsAppClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("disc_notif_send_wa_${notification.id}")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Kirim Rekap Takzir ke WA Wali ${notification.studentName}",
                                tint = Color(0xFF16A34A),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}



