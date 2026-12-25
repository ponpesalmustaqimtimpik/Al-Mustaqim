package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.Gender
import com.example.data.model.MadinAttendanceRecord
import com.example.data.model.SchoolAttendanceRecord
import com.example.data.model.Student
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.SimpRepository
import com.example.service.AttendanceNotificationFilterMode
import com.example.service.AttendanceNotificationInput
import com.example.service.StudentAttendanceNotification
import com.example.service.StudentAttendanceNotificationService
import com.example.ui.RoleNotificationCategory
import com.example.ui.RoleNotificationGenerator
import com.example.ui.components.WaMessageTemplateStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Unit test komprehensif untuk fitur Pemberitahuan Kehadiran Absensi Per Santri:
 * - Pemicu otomatis dari AttendanceRepository (Jamaah 5 Waktu, Madin 4 Sesi, Pelajaran Harian, Absen Malam)
 * - Pengabaian auto-fill WorkManager agar hanya absensi manual pengurus yang memicu notifikasi santri
 * - Scoping per peran (Wali Santri hanya membaca anak tertaut; Pengurus/SuperAdmin melihat semua)
 * - Format pesan WhatsApp persis sesuai ketentuan & editor template
 * - Pengaturan sakelar aktif/nonaktif + mode filter (Semua Status vs Khusus Alfa & Sakit)
 * - Sinkronisasi snapshot remote Cloud & status isRead
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StudentAttendanceNotificationTest {

    private lateinit var context: Context
    private val service = StudentAttendanceNotificationService.instance

    private val santriA = Student(
        id = "st_notif_a",
        nis = "2026001",
        nisn = "0011223344",
        fullName = "Ahmad Zaki Al-Fatih",
        nickName = "Zaki",
        gender = Gender.PUTRA,
        birthPlaceDate = "Semarang, 12 Mei 2011",
        address = "Timpik, Semarang",
        className = "Kelas 2 Wustho",
        roomName = "Kamar Umar 02",
        halaqahGroup = "Halaqah B",
        guardianId = "grd_a",
        guardianName = "H. Abdullah",
        guardianPhone = "081234567890",
        guardianRelation = "Ayah",
        entryYear = "2026"
    )

    private val santriB = Student(
        id = "st_notif_b",
        nis = "2026002",
        nisn = "0055667788",
        fullName = "Siti Aisyah",
        nickName = "Aisyah",
        gender = Gender.PUTRI,
        birthPlaceDate = "Salatiga, 03 Jul 2012",
        address = "Salatiga",
        className = "Kelas 1 Ula",
        roomName = "Kamar Khadijah 01",
        halaqahGroup = "Halaqah A",
        guardianId = "grd_b",
        guardianName = "Hj. Fatimah",
        guardianPhone = "081299887766",
        guardianRelation = "Ibu",
        entryYear = "2026"
    )

    private val pengurusUser = UserProfile(
        id = "usr_pengurus_1",
        email = "pengurus@almustaqim.id",
        name = "Ust. Hasan Pengurus",
        phone = "081111222333",
        role = UserRole.STUDENT_OFFICER
    )

    private val superAdminUser = UserProfile(
        id = "usr_super_1",
        email = "superadmin@almustaqim.id",
        name = "Pengasuh SuperAdmin",
        phone = "081111222444",
        role = UserRole.SUPER_ADMIN
    )

    private val waliSantriA = UserProfile(
        id = "usr_wali_a",
        email = "wali.a@almustaqim.id",
        name = "H. Abdullah",
        phone = "081234567890",
        role = UserRole.GUARDIAN,
        linkedStudentId = santriA.id,
        dailyAttendanceNotificationEnabled = true
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("student_attendance_notif_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("simp_wa_custom_templates_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        service.clearForTesting()
    }

    @After
    fun tearDown() {
        service.clearForTesting()
    }

    @Test
    fun attendanceRepositoryTriggersNotificationsAcrossAllFourModulesAndIgnoresAutoFill() {
        val repo = SimpRepository()
        repo.appContext = context.applicationContext
        repo._students.value = listOf(santriA, santriB)
        repo.activateAuthenticatedSessionUser(pengurusUser)

        // 1. Jamaah 5 Waktu (upsertPermanentAttendanceStatus)
        repo.attendanceRepository.upsertPermanentAttendanceStatus(
            AttendanceRecord(
                id = "att_perm_subuh_${santriA.id}",
                studentId = santriA.id,
                studentName = santriA.fullName,
                sessionName = "Shalat Subuh",
                status = AttendanceStatus.ALPA,
                date = "29 Nov 2026",
                notes = "Diabsen Pengurus • Shalat Subuh"
            )
        )

        // 2. Madin 4 Sesi (upsertPermanentMadinAttendanceStatus)
        repo.attendanceRepository.upsertPermanentMadinAttendanceStatus(
            MadinAttendanceRecord(
                id = "mda_perm_sorogan_${santriA.id}",
                studentId = santriA.id,
                studentName = santriA.fullName,
                className = santriA.className,
                sessionId = "ses_03",
                sessionName = "Waktu 3 (Bakda Maghrib Sorogan)",
                kitabTitle = "Sorogan Al-Qur'an & Tajwid",
                teacherName = "Ust. Rahmat",
                timeRange = "18:00 - 19:00 WIB",
                date = "29 Nov 2026",
                status = AttendanceStatus.SAKIT,
                notes = "Istirahat di UKS"
            )
        )

        // 3. Pelajaran Harian (recordMadinAttendance & recordSchoolAttendance)
        repo.attendanceRepository.recordMadinAttendance(
            listOf(
                MadinAttendanceRecord(
                    id = "mda_les_${santriB.id}",
                    studentId = santriB.id,
                    studentName = santriB.fullName,
                    className = santriB.className,
                    sessionId = "les_def_1",
                    sessionName = "Fiqih & Kitab Kuning",
                    kitabTitle = "Fiqih & Kitab Kuning",
                    teacherName = "Ust. Alim Rois",
                    timeRange = "20:00 - 21:00 WIB",
                    date = "29 Nov 2026",
                    status = AttendanceStatus.IZIN,
                    notes = "Izin acara keluarga"
                )
            )
        )
        repo.attendanceRepository.recordSchoolAttendance(
            listOf(
                SchoolAttendanceRecord(
                    id = "sch_1",
                    studentId = santriA.id,
                    studentName = santriA.fullName,
                    className = "Kelas VIII MTs A",
                    subjectName = "Bahasa Arab",
                    periodName = "Jam Ke 1-2 (07:15 - 08:45)",
                    teacherName = "Ust. Khalid M.Pd.",
                    date = "29 Nov 2026",
                    status = AttendanceStatus.HADIR,
                    notes = "Hadir kelas formal"
                )
            )
        )

        // 4. Absen Malam (recordAttendance)
        repo.attendanceRepository.recordAttendance(
            listOf(
                AttendanceRecord(
                    id = "att_perm_absen_malam_${santriA.id}",
                    studentId = santriA.id,
                    studentName = santriA.fullName,
                    sessionName = "Absen Malam",
                    status = AttendanceStatus.HADIR,
                    date = "29 Nov 2026",
                    notes = "Absen Malam (Kamar Umar 02)"
                ),
                // Auto-fill WorkManager -> wajib diabaikan
                AttendanceRecord(
                    id = "att_autofill_ignored_${santriB.id}",
                    studentId = santriB.id,
                    studentName = santriB.fullName,
                    sessionName = "Shalat Dzuhur",
                    status = AttendanceStatus.HADIR,
                    date = "29 Nov 2026",
                    notes = "Auto-Fill (Batas 2 Jam) • Shalat Dzuhur"
                )
            )
        )

        val allNotifs = service.notifications.value
        assertTrue(allNotifs.any { it.studentId == santriA.id && it.sessionName == "Shalat Subuh" && it.status == "Alfa" })
        assertTrue(allNotifs.any { it.studentId == santriA.id && it.sessionName.contains("Sorogan") && it.status == "Sakit" })
        assertTrue(allNotifs.any { it.studentId == santriB.id && it.sessionName == "Fiqih & Kitab Kuning (${santriB.className})" && it.status == "Izin" })
        assertTrue(allNotifs.any { it.studentId == santriA.id && it.sessionName == "Bahasa Arab (Kelas VIII MTs A)" && it.status == "Hadir" })
        assertTrue(allNotifs.any { it.studentId == santriA.id && it.sessionName == "Absen Malam" && it.status == "Hadir" })
        assertFalse(
            "Auto-fill WorkManager tidak boleh memicu notifikasi kehadiran manual",
            allNotifs.any { it.studentId == santriB.id && it.sessionName == "Shalat Dzuhur" }
        )

        val subuhNotif = allNotifs.first { it.studentId == santriA.id && it.sessionName == "Shalat Subuh" }
        assertEquals(santriA.nis, subuhNotif.nis)
        assertEquals(pengurusUser.name, subuhNotif.recordedBy)
        assertEquals(StudentAttendanceNotificationService.CLOUD_COLLECTION_PATH, "pesantren_data/al_mustaqim/attendance_notifications")
    }

    @Test
    fun whatsappMessageFormatterProducesExactRequiredFormat() {
        val message = WaMessageTemplateStore.formatStudentAttendanceWhatsAppMessage(
            studentName = santriA.fullName,
            nis = santriA.nis,
            sessionName = "Shalat Subuh",
            statusLabel = "ALPA",
            date = "29 Nov 2026",
            time = "04:45 WIB",
            recordedBy = "Ust. Hasan",
            context = context
        )

        assertEquals(
            "Assalamu'alaikum Wr. Wb. Menginformasikan kehadiran ananda Ahmad Zaki Al-Fatih (NIS: 2026001) pada kegiatan Shalat Subuh tanggal 29 Nov 2026 pukul 04:45 WIB: Status *ALPA*. Pengurus: Ust. Hasan.",
            message
        )
    }

    @Test
    fun notificationSettingsFilterModeControlsAllStatusVsAlphaAndSakit() {
        service.setAttendanceNotificationSettings(
            context = context,
            enabled = true,
            mode = AttendanceNotificationFilterMode.ALL_STATUS
        )
        assertTrue(service.shouldPushNotifyGuardian("HADIR"))
        assertTrue(service.shouldPushNotifyGuardian("IZIN"))
        assertTrue(service.shouldPushNotifyGuardian("SAKIT"))
        assertTrue(service.shouldPushNotifyGuardian("ALPA"))

        service.setAttendanceNotificationSettings(
            context = context,
            enabled = true,
            mode = AttendanceNotificationFilterMode.ALPA_AND_SAKIT_ONLY
        )
        assertFalse(service.shouldPushNotifyGuardian("HADIR"))
        assertFalse(service.shouldPushNotifyGuardian("IZIN"))
        assertTrue(service.shouldPushNotifyGuardian("SAKIT"))
        assertTrue(service.shouldPushNotifyGuardian("ALPA"))
        assertTrue(service.shouldPushNotifyGuardian("Alfa"))

        // Reload preferences dari SharedPreferences untuk memverifikasi persistensi
        service.clearForTesting()
        service.loadPreferences(context)
        assertTrue(service.isAttendanceNotifEnabled.value)
        assertEquals(AttendanceNotificationFilterMode.ALPA_AND_SAKIT_ONLY, service.filterMode.value)

        // Nonaktifkan total
        service.setAttendanceNotificationSettings(
            context = context,
            enabled = false,
            mode = AttendanceNotificationFilterMode.ALL_STATUS
        )
        assertFalse(service.shouldPushNotifyGuardian("ALPA"))
    }

    @Test
    fun guardianOnlyReceivesOwnChildNotificationsAndRoleNotificationCenterShowsPresensiBadges() {
        service.recordAttendanceNotifications(
            context = context,
            inputs = listOf(
                AttendanceNotificationInput(
                    studentId = santriA.id,
                    nis = santriA.nis,
                    studentName = santriA.fullName,
                    sessionName = "Jamaah Subuh",
                    status = AttendanceStatus.ALPA,
                    date = "29 Nov 2026",
                    recordedBy = pengurusUser.name
                ),
                AttendanceNotificationInput(
                    studentId = santriA.id,
                    nis = santriA.nis,
                    studentName = santriA.fullName,
                    sessionName = "Absen Malam",
                    status = AttendanceStatus.HADIR,
                    date = "29 Nov 2026",
                    recordedBy = pengurusUser.name
                ),
                AttendanceNotificationInput(
                    studentId = santriB.id,
                    nis = santriB.nis,
                    studentName = santriB.fullName,
                    sessionName = "Madin Sorogan",
                    status = AttendanceStatus.SAKIT,
                    date = "29 Nov 2026",
                    recordedBy = pengurusUser.name
                )
            ),
            currentUser = pengurusUser
        )

        val guardianScoped = service.filterForRole(service.notifications.value, waliSantriA)
        assertEquals(2, guardianScoped.size)
        assertTrue(guardianScoped.all { it.studentId == santriA.id })

        val superAdminScoped = service.filterForRole(service.notifications.value, superAdminUser)
        assertEquals(3, superAdminScoped.size)

        // Verifikasi integrasi dengan RoleNotificationGenerator
        val guardianRoleItems = RoleNotificationGenerator.buildNotificationsForUser(
            user = waliSantriA,
            students = listOf(santriA, santriB),
            leaveRequests = emptyList(),
            paymentProofs = emptyList(),
            invoices = emptyList(),
            healthRecords = emptyList(),
            hafalanRecords = emptyList(),
            disciplineViolations = emptyList(),
            laundryItems = emptyList(),
            pocketMoneyTransactions = emptyList(),
            rfidCards = emptyMap(),
            managedUsers = emptyList(),
            attendanceNotifications = service.notifications.value
        ).filter { it.category == RoleNotificationCategory.PRESENSI }

        assertEquals(2, guardianRoleItems.size)
        val urgentAlphaItem = guardianRoleItems.firstOrNull { it.isUrgent }
        assertNotNull(urgentAlphaItem)
        assertEquals("Alfa / Tanpa Keterangan", urgentAlphaItem?.statusBadgeLabel)

        // Verifikasi markAsRead & rekonsiliasi snapshot remote mempertahankan status dibaca
        val targetId = guardianScoped.first().id
        service.markAsRead(targetId, context)
        assertTrue(service.notifications.value.first { it.id == targetId }.isRead)

        service.reconcileRemoteNotifications(
            remoteItems = listOf(
                StudentAttendanceNotification(
                    id = targetId,
                    studentId = santriA.id,
                    nis = santriA.nis,
                    studentName = santriA.fullName,
                    sessionName = "Jamaah Subuh",
                    status = "Alfa",
                    statusCode = "ALPA",
                    date = "29 Nov 2026",
                    timestamp = "04:45 WIB",
                    recordedBy = pengurusUser.name,
                    isRead = false
                )
            ),
            currentUser = waliSantriA,
            context = context,
            isAuthoritativeFullSnapshot = true
        )
        assertTrue(
            "Locally read state harus tetap dipertahankan saat snapshot remote datang",
            service.notifications.value.first { it.id == targetId }.isRead
        )
    }

    @Test
    fun takziranAttendanceViolationDetailsAggregatesAllModulesAndAttachesToTakziranItem() {
        val repo = SimpRepository()
        repo.appContext = context.applicationContext
        repo._students.value = listOf(santriA, santriB)
        repo.activateAuthenticatedSessionUser(pengurusUser)

        // Catat pelanggaran absensi (ALPA / TERLAMBAT) pada Jamaah, Absen Malam, Madin, dan Sekolah Formal
        repo.attendanceRepository.upsertPermanentAttendanceStatus(
            AttendanceRecord(
                id = "att_perm_subuh_${santriA.id}",
                studentId = santriA.id,
                studentName = santriA.fullName,
                sessionName = "Shalat Subuh",
                status = AttendanceStatus.ALPA,
                date = "29 Nov 2026",
                notes = "Tidak hadir di masjid saat shalat subuh"
            )
        )
        repo.attendanceRepository.recordAttendance(
            listOf(
                AttendanceRecord(
                    id = "att_malam_${santriA.id}",
                    studentId = santriA.id,
                    studentName = santriA.fullName,
                    sessionName = "Absen Malam",
                    status = AttendanceStatus.TERLAMBAT,
                    date = "29 Nov 2026",
                    notes = "Kembali ke kamar pukul 22:30 WIB"
                )
            )
        )
        repo.attendanceRepository.upsertPermanentMadinAttendanceStatus(
            MadinAttendanceRecord(
                id = "mda_sorogan_${santriA.id}",
                studentId = santriA.id,
                studentName = santriA.fullName,
                className = santriA.className,
                sessionId = "ses_03",
                sessionName = "Waktu 3 (Bakda Maghrib Sorogan)",
                kitabTitle = "Sorogan Al-Qur'an & Tajwid",
                teacherName = "Ust. Rahmat",
                timeRange = "18:00 - 19:00 WIB",
                date = "29 Nov 2026",
                status = AttendanceStatus.ALPA,
                notes = "Tidak mengikuti sorogan"
            )
        )
        repo.attendanceRepository.recordSchoolAttendance(
            listOf(
                SchoolAttendanceRecord(
                    id = "sch_alpa_1",
                    studentId = santriA.id,
                    studentName = santriA.fullName,
                    className = "Kelas VIII MTs A",
                    subjectName = "Fiqih",
                    periodName = "Jam Ke-1 & 2 (07:30 - 09:00 WIB)",
                    teacherName = "Ust. Khalid M.Pd.",
                    status = AttendanceStatus.ALPA,
                    date = "29 Nov 2026",
                    notes = "Tanpa keterangan di kelas formal"
                )
            )
        )

        val details = repo.attendanceDisciplineRepository.getStudentAttendanceViolationDetails(santriA.id)
        assertEquals(4, details.size)
        assertTrue(details.any { it.moduleLabel == "Jamaah 5 Waktu" && it.activityTitle == "Shalat Subuh" && it.statusLabel == "Alpa" })
        assertTrue(details.any { it.moduleLabel == "Absen Malam" && it.activityTitle == "Absen Malam" && it.statusLabel == "Terlambat" })
        assertTrue(details.any { it.moduleLabel == "Madin 4 Sesi" && it.activityTitle.contains("Sorogan Al-Qur'an") && it.detailInfo.contains("Ust. Rahmat") })
        assertTrue(details.any { it.moduleLabel == "Sekolah Formal" && it.activityTitle == "Fiqih (Kelas VIII MTs A)" && it.detailInfo.contains("07:30 - 09:00") })

        // Pastikan santri yang patuh tidak muncul di daftar pelanggaran absensi
        assertTrue(repo.attendanceDisciplineRepository.getStudentAttendanceViolationDetails(santriB.id).isEmpty())

        // Penetapan takziran otomatis menyematkan detail kegiatan yang dilanggar
        val assigned = repo.assignTakziran(
            studentId = santriA.id,
            punishmentDescription = "Membaca Surah Yasin 3x & Piket Masjid",
            assignedBy = pengurusUser.name,
            notes = "Akumulasi absen alpa"
        )
        assertEquals(4, assigned.attendanceViolationDetails.size)
        assertTrue(assigned.attendanceViolationDetails.any { it.activityTitle == "Shalat Subuh" })
    }
}
