package com.example

import com.example.data.model.AttendanceStatus
import com.example.data.model.DisciplineActivityCategories
import com.example.data.model.DisciplineViolationItem
import com.example.data.model.Gender
import com.example.data.model.Invoice
import com.example.data.model.InvoiceStatus
import com.example.data.model.LeaveRequest
import com.example.data.model.LeaveStatus
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.PocketMoneyType
import com.example.data.model.Student
import com.example.data.model.StudentRfidCard
import com.example.data.model.TakziranSanctionStatus
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.ViolationSeverity
import com.example.data.repository.SimpRepository
import com.example.service.DisciplineNotification
import com.example.service.DisciplineNotificationEventType
import com.example.service.DisciplineNotificationService
import com.example.service.PocketMoneyNotification
import com.example.service.PocketMoneyNotificationService
import com.example.service.PocketMoneyNotificationType
import com.example.service.StudentAttendanceNotification
import com.example.service.StudentAttendanceNotificationService
import com.example.ui.MainNavigationTab
import com.example.ui.RoleNotificationCategory
import com.example.ui.RoleNotificationGenerator
import com.example.ui.allowedTabsForRole
import com.example.ui.screens.PemberitahuanFilterCategory
import com.example.ui.screens.PemberitahuanSectionType
import com.example.ui.screens.canModerateLeaveNotifications
import com.example.ui.screens.resolveLowBalanceNotificationStudents
import com.example.ui.screens.resolvePendingLeaveRequestsForUser
import com.example.ui.screens.resolveUnpaidInvoiceAlerts
import com.example.ui.screens.shouldShowPemberitahuanSection
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Pengujian terintegrasi modul Pemberitahuan:
 * - Hak akses menu broadcast & tab ANNOUNCEMENTS antar peran
 * - Integrasi takziran -> DisciplineNotificationService -> RoleNotificationSystem (scoped per anak)
 * - Kartu notifikasi interaktif (Tagihan Syahriyah, Saldo Rendah, Persetujuan Izin khusus Pengurus/Admin)
 * - Filter kategori terpadu, batch Tandai Semua Dibaca, dan auto-cleanup riwayat dibaca > 45 hari
 */
class PemberitahuanRoleAccessTest {

    private val santriA = Student(
        id = "san_notif_a",
        nis = "2026101",
        nisn = "0099112201",
        fullName = "Muhammad Farhan",
        nickName = "Farhan",
        gender = Gender.PUTRA,
        birthPlaceDate = "Semarang, 10 Mei 2011",
        address = "Timpik, Semarang",
        className = "Kelas 2 Wustho",
        roomName = "Kamar Umar 01",
        halaqahGroup = "Halaqah A",
        guardianId = "grd_a",
        guardianName = "H. Ahmad",
        guardianPhone = "081234567890",
        guardianRelation = "Ayah",
        entryYear = "2026",
        pocketMoney = 10_000L
    )

    private val santriB = Student(
        id = "san_notif_b",
        nis = "2026102",
        nisn = "0099112202",
        fullName = "Zaidan Al-Hafidz",
        nickName = "Zaidan",
        gender = Gender.PUTRA,
        birthPlaceDate = "Salatiga, 14 Jun 2011",
        address = "Salatiga",
        className = "Kelas 2 Wustho",
        roomName = "Kamar Ali 02",
        halaqahGroup = "Halaqah B",
        guardianId = "grd_b",
        guardianName = "H. Ridwan",
        guardianPhone = "081299001122",
        guardianRelation = "Ayah",
        entryYear = "2026",
        pocketMoney = 90_000L
    )

    @Before
    fun setUp() {
        DisciplineNotificationService.instance.clearForTesting()
        StudentAttendanceNotificationService.instance.clearForTesting()
        PocketMoneyNotificationService.instance.clearForTesting()
    }

    @After
    fun tearDown() {
        DisciplineNotificationService.instance.clearForTesting()
        StudentAttendanceNotificationService.instance.clearForTesting()
        PocketMoneyNotificationService.instance.clearForTesting()
    }

    @Test
    fun studentOfficerHasPemberitahuanMenuAndBroadcastPermission() {
        assertTrue(UserRole.STUDENT_OFFICER.canAccessBroadcastNotifications)
        assertTrue(MainNavigationTab.ANNOUNCEMENTS in allowedTabsForRole(UserRole.STUDENT_OFFICER))
        assertTrue("Pemberitahuan" in UserRole.STUDENT_OFFICER.additionalMenuLabels)
    }

    @Test
    fun broadcastPermissionAndAnnouncementsTabMatchAuthorizedStaffRoles() {
        val authorizedRoles = setOf(
            UserRole.SUPER_ADMIN,
            UserRole.ADMIN,
            UserRole.TREASURER,
            UserRole.DIRECTOR,
            UserRole.STUDENT_OFFICER
        )
        val unauthorizedRoles = setOf(
            UserRole.TEACHER,
            UserRole.GUARDIAN,
            UserRole.STUDENT
        )

        authorizedRoles.forEach { role ->
            assertTrue("${role.name} harus memiliki canAccessBroadcastNotifications", role.canAccessBroadcastNotifications)
            assertTrue("${role.name} harus memiliki tab ANNOUNCEMENTS", MainNavigationTab.ANNOUNCEMENTS in allowedTabsForRole(role))
        }

        unauthorizedRoles.forEach { role ->
            assertFalse("${role.name} tidak boleh memiliki canAccessBroadcastNotifications", role.canAccessBroadcastNotifications)
            assertFalse("${role.name} tidak boleh memiliki tab ANNOUNCEMENTS", MainNavigationTab.ANNOUNCEMENTS in allowedTabsForRole(role))
        }
    }

    @Test
    fun addAndDeleteAnnouncementUpdatesRepositoryState() {
        val repository = SimpRepository()
        val initialCount = repository.announcements.value.size
        val created = repository.addAnnouncement(
            title = "Kerja Bakti Ro'an Ahad",
            content = "Seluruh santri kumpul di halaman utama pukul 07.00 WIB.",
            category = "Jadwal Kegiatan",
            isImportant = true,
            author = "Pengurus Putra (Pengurus)"
        )

        assertEquals(initialCount + 1, repository.announcements.value.size)
        assertTrue(repository.announcements.value.any { it.id == created.id && it.title == "Kerja Bakti Ro'an Ahad" && it.isImportant })

        val deleted = repository.deleteAnnouncement(created.id, deletedBy = "Pengurus Putra")
        assertTrue(deleted)
        assertEquals(initialCount, repository.announcements.value.size)
        assertFalse(repository.announcements.value.any { it.id == created.id })
    }

    @Test
    fun disciplineViolationAndSanctionCompletionEmitTakziranNotificationsAndRespectChildScope() {
        val repository = SimpRepository()
        repository._students.value = listOf(santriA, santriB)
        repository._currentUser.value = UserProfile(
            id = "usr_officer",
            email = "pengurus@almustaqim.id",
            name = "Ust. Hasan",
            phone = "081111222333",
            role = UserRole.STUDENT_OFFICER
        )

        val violationA = DisciplineViolationItem(
            id = "vio_takzir_a1",
            studentId = santriA.id,
            studentName = santriA.fullName,
            violationTitle = "Alfa Jamaah Subuh",
            severity = ViolationSeverity.RINGAN,
            points = 10,
            sanction = "Membaca Al-Qur'an 1 Juz",
            date = "01 Des 2026",
            reportedBy = "Ust. Hasan",
            activityName = "Jamaah Salat Subuh",
            activityCategory = DisciplineActivityCategories.IBADAH_JAMAAH
        )
        val violationB = DisciplineViolationItem(
            id = "vio_takzir_b1",
            studentId = santriB.id,
            studentName = santriB.fullName,
            violationTitle = "Alfa Madin Malam",
            severity = ViolationSeverity.RINGAN,
            points = 10,
            sanction = "Merangkum Kitab Ta'lim",
            date = "01 Des 2026",
            reportedBy = "Ust. Hasan",
            activityName = "Madrasah Diniyah (Madin)",
            activityCategory = DisciplineActivityCategories.MADRASAH_DINIYAH
        )

        repository.addDisciplineViolation(violationA)
        repository.addDisciplineViolation(violationB)

        val afterAddNotifs = DisciplineNotificationService.instance.notifications.value
        assertTrue(
            afterAddNotifs.any {
                it.studentId == santriA.id &&
                    it.eventType == DisciplineNotificationEventType.TAKZIRAN_RECAP.code &&
                    it.activitySummary.contains("Jamaah Salat Subuh")
            }
        )

        repository.updateDisciplineSanctionStatus(
            recordId = violationA.id,
            newStatus = TakziranSanctionStatus.COMPLETED,
            completionNote = "Sudah setor hafalan pembinaan"
        )

        val allDisciplineNotifs = DisciplineNotificationService.instance.notifications.value
        assertTrue(
            allDisciplineNotifs.any {
                it.studentId == santriA.id &&
                    it.eventType == DisciplineNotificationEventType.SANCTION_COMPLETED.code
            }
        )

        val guardianA = UserProfile(
            id = "usr_wali_a",
            email = "wali.a@almustaqim.id",
            name = "H. Ahmad",
            phone = "081234567890",
            role = UserRole.GUARDIAN,
            linkedStudentId = santriA.id
        )
        val guardianScoped = DisciplineNotificationService.instance.filterForRole(allDisciplineNotifs, guardianA)
        assertTrue(guardianScoped.isNotEmpty())
        assertTrue(guardianScoped.all { it.studentId == santriA.id })
        assertFalse(guardianScoped.any { it.studentId == santriB.id })

        val generatedForGuardian = RoleNotificationGenerator.buildNotificationsForUser(
            user = guardianA,
            students = listOf(santriA, santriB),
            leaveRequests = emptyList(),
            paymentProofs = emptyList(),
            invoices = emptyList(),
            healthRecords = emptyList(),
            hafalanRecords = emptyList(),
            disciplineViolations = listOf(violationA, violationB),
            laundryItems = emptyList(),
            pocketMoneyTransactions = emptyList(),
            rfidCards = emptyMap(),
            managedUsers = emptyList(),
            disciplineNotifications = allDisciplineNotifs,
            readIdsOverride = emptySet()
        )
        val kedisiplinanNotifs = generatedForGuardian.filter { it.category == RoleNotificationCategory.KEDISIPLINAN }
        assertTrue(kedisiplinanNotifs.isNotEmpty())
        assertTrue(kedisiplinanNotifs.none { it.message.contains(santriB.fullName) || it.title.contains(santriB.fullName) })
    }

    @Test
    fun actionableCards_resolveInvoicesLowBalanceAndLeaveApprovalByRole() {
        val invoiceA = Invoice(
            id = "inv_a",
            invoiceNumber = "INV-202612-001",
            studentId = santriA.id,
            studentName = santriA.fullName,
            guardianName = santriA.guardianName,
            title = "Syahriyah Desember 2026",
            category = "Syahriyah",
            amount = 450_000L,
            paidAmount = 0L,
            dueDate = "Hari ini",
            createdAt = "01 Des 2026",
            status = InvoiceStatus.BELUM_LUNAS
        )
        val invoiceBPaid = Invoice(
            id = "inv_b",
            invoiceNumber = "INV-202612-002",
            studentId = santriB.id,
            studentName = santriB.fullName,
            guardianName = santriB.guardianName,
            title = "Syahriyah Desember 2026",
            category = "Syahriyah",
            amount = 450_000L,
            paidAmount = 450_000L,
            dueDate = "10 Des 2026",
            createdAt = "01 Des 2026",
            status = InvoiceStatus.LUNAS
        )
        val invoiceBUnpaid = invoiceBPaid.copy(id = "inv_b_unpaid", status = InvoiceStatus.BELUM_LUNAS, paidAmount = 0L)

        val guardianA = UserProfile(
            id = "usr_wali_a",
            email = "wali.a@almustaqim.id",
            name = "H. Ahmad",
            phone = "081234567890",
            role = UserRole.GUARDIAN,
            linkedStudentId = santriA.id,
            minimumBalanceThreshold = 25_000L
        )
        val officer = UserProfile(
            id = "usr_officer",
            email = "pengurus@almustaqim.id",
            name = "Ust. Hasan",
            phone = "081111222333",
            role = UserRole.STUDENT_OFFICER,
            minimumBalanceThreshold = 25_000L
        )
        val treasurer = UserProfile(
            id = "usr_treasurer",
            email = "bendahara@almustaqim.id",
            name = "Ust. Karim",
            phone = "081111222555",
            role = UserRole.TREASURER,
            minimumBalanceThreshold = 25_000L
        )

        // Tagihan: wali hanya melihat tagihan anaknya yang belum lunas; bendahara melihat semua belum lunas
        val guardianInvoices = resolveUnpaidInvoiceAlerts(listOf(invoiceA, invoiceBPaid, invoiceBUnpaid), guardianA)
        assertEquals(listOf("inv_a"), guardianInvoices.map { it.id })

        val treasurerInvoices = resolveUnpaidInvoiceAlerts(listOf(invoiceA, invoiceBPaid, invoiceBUnpaid), treasurer)
        assertEquals(2, treasurerInvoices.size)

        // Saldo rendah: santriA saldo 10.000 < threshold 25.000, santriB saldo 90.000 >= 25.000
        val txList = listOf(
            PocketMoneyTransaction(
                id = "tx_a_in",
                studentId = santriA.id,
                studentName = santriA.fullName,
                type = PocketMoneyType.IN,
                amount = 10_000L,
                categoryPurpose = "Top Up",
                date = "01 Des 2026",
                referenceNo = "REF-1",
                recordedBy = "Bendahara"
            ),
            PocketMoneyTransaction(
                id = "tx_b_in",
                studentId = santriB.id,
                studentName = santriB.fullName,
                type = PocketMoneyType.IN,
                amount = 90_000L,
                categoryPurpose = "Top Up",
                date = "01 Des 2026",
                referenceNo = "REF-2",
                recordedBy = "Bendahara"
            )
        )
        val rfidCards = mapOf(
            santriA.id to StudentRfidCard(
                cardId = "rfid_a",
                studentId = santriA.id,
                studentName = santriA.fullName,
                studentNis = santriA.nis,
                minimumBalanceThreshold = 25_000L
            )
        )
        val lowBalancesGuardian = resolveLowBalanceNotificationStudents(listOf(santriA, santriB), txList, rfidCards, guardianA)
        assertEquals(listOf(santriA.id), lowBalancesGuardian.map { it.student.id })

        // Permohonan izin inline approval: HANYA Pengurus / Admin / SuperAdmin
        val pendingLeave = LeaveRequest(
            id = "lev_pending_1",
            studentId = santriA.id,
            studentName = santriA.fullName,
            leaveType = "Pulang Kampung",
            reason = "Sakit keluarga",
            startDate = "02 Des 2026",
            endDate = "04 Des 2026",
            destination = "Semarang",
            status = LeaveStatus.PENDING,
            submissionDate = "01 Des 2026"
        )
        val approvedLeave = pendingLeave.copy(id = "lev_approved_1", status = LeaveStatus.APPROVED)

        assertEquals(listOf("lev_pending_1"), resolvePendingLeaveRequestsForUser(listOf(pendingLeave, approvedLeave), officer).map { it.id })
        assertTrue(resolvePendingLeaveRequestsForUser(listOf(pendingLeave, approvedLeave), guardianA).isEmpty())
        assertTrue(resolvePendingLeaveRequestsForUser(listOf(pendingLeave, approvedLeave), treasurer).isEmpty())

        UserRole.entries.forEach { role ->
            val expectedModeration = role in setOf(UserRole.STUDENT_OFFICER, UserRole.ADMIN, UserRole.SUPER_ADMIN)
            assertEquals("Moderasi izin inline untuk ${role.name}", expectedModeration, canModerateLeaveNotifications(role))
        }
    }

    @Test
    fun categoryFilters_mapSectionsAccurately() {
        assertTrue(shouldShowPemberitahuanSection(PemberitahuanFilterCategory.SEMUA, PemberitahuanSectionType.INVOICES))
        assertTrue(shouldShowPemberitahuanSection(PemberitahuanFilterCategory.SEMUA, PemberitahuanSectionType.ANNOUNCEMENTS))

        assertTrue(shouldShowPemberitahuanSection(PemberitahuanFilterCategory.BELUM_DIBACA, PemberitahuanSectionType.INVOICES))
        assertFalse(shouldShowPemberitahuanSection(PemberitahuanFilterCategory.BELUM_DIBACA, PemberitahuanSectionType.ANNOUNCEMENTS))

        assertTrue(shouldShowPemberitahuanSection(PemberitahuanFilterCategory.PRESENSI, PemberitahuanSectionType.ATTENDANCE))
        assertFalse(shouldShowPemberitahuanSection(PemberitahuanFilterCategory.PRESENSI, PemberitahuanSectionType.DISCIPLINE))

        assertTrue(shouldShowPemberitahuanSection(PemberitahuanFilterCategory.UANG_SAKU_TAGIHAN, PemberitahuanSectionType.INVOICES))
        assertTrue(shouldShowPemberitahuanSection(PemberitahuanFilterCategory.UANG_SAKU_TAGIHAN, PemberitahuanSectionType.LOW_BALANCE))
        assertTrue(shouldShowPemberitahuanSection(PemberitahuanFilterCategory.UANG_SAKU_TAGIHAN, PemberitahuanSectionType.POCKET_MONEY))
        assertFalse(shouldShowPemberitahuanSection(PemberitahuanFilterCategory.UANG_SAKU_TAGIHAN, PemberitahuanSectionType.LEAVE_APPROVALS))

        assertTrue(shouldShowPemberitahuanSection(PemberitahuanFilterCategory.TAKZIRAN_IZIN, PemberitahuanSectionType.DISCIPLINE))
        assertTrue(shouldShowPemberitahuanSection(PemberitahuanFilterCategory.TAKZIRAN_IZIN, PemberitahuanSectionType.LEAVE_APPROVALS))
        assertFalse(shouldShowPemberitahuanSection(PemberitahuanFilterCategory.TAKZIRAN_IZIN, PemberitahuanSectionType.ATTENDANCE))
    }

    @Test
    fun markAllAsReadAnd45DayAutoCleanup_pruneExpiredReadAcrossAllNotificationServices() {
        val nowMillis = 1_800_000_000_000L
        val fortySixDaysAgo = nowMillis - (46L * 24L * 60L * 60L * 1000L)
        val tenDaysAgo = nowMillis - (10L * 24L * 60L * 60L * 1000L)

        // 1. DisciplineNotificationService
        val discService = DisciplineNotificationService.instance
        discService.reconcileRemoteNotifications(
            remoteItems = listOf(
                DisciplineNotification(
                    id = "disc_old_read",
                    studentId = santriA.id,
                    studentName = santriA.fullName,
                    title = "Lama Dibaca",
                    isRead = true,
                    recordedAtMillis = fortySixDaysAgo
                ),
                DisciplineNotification(
                    id = "disc_old_unread",
                    studentId = santriA.id,
                    studentName = santriA.fullName,
                    title = "Lama Belum Dibaca",
                    isRead = false,
                    recordedAtMillis = fortySixDaysAgo
                ),
                DisciplineNotification(
                    id = "disc_recent_read",
                    studentId = santriA.id,
                    studentName = santriA.fullName,
                    title = "Baru Dibaca",
                    isRead = true,
                    recordedAtMillis = tenDaysAgo
                )
            ),
            currentUser = null,
            context = null,
            isAuthoritativeFullSnapshot = true
        )
        val discRemoved = discService.purgeExpiredReadNotifications(nowMillis = nowMillis, context = null, allowCloudDelete = false)
        assertEquals(1, discRemoved)
        assertEquals(setOf("disc_old_unread", "disc_recent_read"), discService.notifications.value.map { it.id }.toSet())

        discService.markAllAsRead(studentId = santriA.id, context = null)
        assertTrue(discService.notifications.value.all { it.isRead })

        // 2. StudentAttendanceNotificationService
        val attService = StudentAttendanceNotificationService.instance
        attService.reconcileRemoteNotifications(
            remoteItems = listOf(
                StudentAttendanceNotification(
                    id = "attnotif_old_read",
                    studentId = santriA.id,
                    studentName = santriA.fullName,
                    sessionName = "Subuh",
                    status = AttendanceStatus.ALPA.label,
                    statusCode = AttendanceStatus.ALPA.name,
                    isRead = true,
                    recordedAtMillis = fortySixDaysAgo
                ),
                StudentAttendanceNotification(
                    id = "attnotif_recent_unread",
                    studentId = santriA.id,
                    studentName = santriA.fullName,
                    sessionName = "Maghrib",
                    status = AttendanceStatus.HADIR.label,
                    statusCode = AttendanceStatus.HADIR.name,
                    isRead = false,
                    recordedAtMillis = tenDaysAgo
                )
            ),
            currentUser = null,
            context = null,
            isAuthoritativeFullSnapshot = true
        )
        val attRemoved = attService.purgeExpiredReadNotifications(nowMillis = nowMillis, context = null, allowCloudDelete = false)
        assertEquals(1, attRemoved)
        assertEquals(listOf("attnotif_recent_unread"), attService.notifications.value.map { it.id })

        attService.markAllAsRead(studentId = santriA.id, context = null)
        assertTrue(attService.notifications.value.all { it.isRead })

        // 3. PocketMoneyNotificationService
        val pmService = PocketMoneyNotificationService.instance
        pmService.reconcileRemoteNotifications(
            remoteItems = listOf(
                PocketMoneyNotification(
                    id = "pmnotif_old_read",
                    studentId = santriA.id,
                    studentName = santriA.fullName,
                    eventType = PocketMoneyNotificationType.WEEKLY_DISBURSEMENT.code,
                    title = "Jatah Mingguan",
                    isRead = true,
                    recordedAtMillis = fortySixDaysAgo
                ),
                PocketMoneyNotification(
                    id = "pmnotif_old_unread",
                    studentId = santriA.id,
                    studentName = santriA.fullName,
                    eventType = PocketMoneyNotificationType.DAILY_LIMIT_UPDATED.code,
                    title = "Limit Harian",
                    isRead = false,
                    recordedAtMillis = fortySixDaysAgo
                )
            ),
            currentUser = null,
            context = null,
            isAuthoritativeFullSnapshot = true
        )
        val pmRemoved = pmService.purgeExpiredReadNotifications(nowMillis = nowMillis, context = null, allowCloudDelete = false)
        assertEquals(1, pmRemoved)
        assertEquals(listOf("pmnotif_old_unread"), pmService.notifications.value.map { it.id })

        pmService.markAllAsRead(studentId = santriA.id, context = null)
        assertTrue(pmService.notifications.value.all { it.isRead })
    }
}
