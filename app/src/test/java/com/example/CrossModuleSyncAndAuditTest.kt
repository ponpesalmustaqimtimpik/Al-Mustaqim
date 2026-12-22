package com.example

import com.example.data.model.*
import com.example.data.repository.SimpRepository
import com.example.service.DisciplineNotification
import com.example.service.DisciplineNotificationEventType
import com.example.service.PocketMoneyNotification
import com.example.service.PocketMoneyNotificationType
import com.example.ui.MainNavigationTab
import com.example.ui.RoleNotificationCategory
import com.example.ui.RoleNotificationGenerator
import com.example.ui.allowedTabsForRole
import com.example.ui.bottomNavTabsForRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifikasi kesinkronan lintas modul hasil audit:
 * 1. Pemulihan sesi Santri & Wali Santri saat cold-start (resolveSessionUserProfile).
 * 2. Konsistensi hak akses tab & RBAC (Uang Saku Santri baca-saja, Rapor hanya Admin, Pengurus ke Finance, Bendahara tanpa tab BILLING_PROOF terpisah).
 * 3. Penghitungan saldo uang saku efektif saat riwayat mutasi IN belum ter-seed atau sudah ada mutasi.
 * 4. Kesinkronan RoleNotificationGenerator dengan filter kategori nonaktif & notifikasi real-time.
 */
class CrossModuleSyncAndAuditTest {

    private fun sampleStudent(
        id: String = "st_sync_01",
        guardianId: String = "grd_sync_01",
        pocketMoney: Long = 125_000L
    ) = Student(
        id = id,
        nis = "2026.07.901",
        nisn = "0099887766",
        fullName = "Zaid Al-Harits",
        nickName = "Zaid",
        gender = Gender.PUTRA,
        birthPlaceDate = "Semarang, 02 Feb 2012",
        address = "Timpik, Susukan",
        classId = "cls_1",
        className = "Kelas 1 Ula",
        roomName = "Kamar Umar",
        halaqahGroup = "Halaqah 1",
        guardianId = guardianId,
        guardianName = "H. Ahmad Fauzan",
        guardianPhone = "081234567899",
        guardianRelation = "Ayah",
        entryYear = "2026",
        pocketMoney = pocketMoney,
        studentUsername = "zaid.901",
        guardianUsername = "wali.zaid.901"
    )

    @Test
    fun resolveSessionUserProfile_restoresStudentAndGuardianAndStaffSessions() {
        val repository = SimpRepository()
        val student = sampleStudent()
        repository.addStudent(student)

        val restoredStudent = repository.resolveSessionUserProfile("usr_student_${student.id}")
        assertNotNull("Sesi Santri harus dapat dipulihkan dari studentId", restoredStudent)
        assertEquals(UserRole.STUDENT, restoredStudent!!.role)
        assertEquals(student.id, restoredStudent.linkedStudentId)
        assertEquals(student.fullName, restoredStudent.name)

        val restoredGuardianById = repository.resolveSessionUserProfile(student.guardianId)
        assertNotNull("Sesi Wali harus dapat dipulihkan dari guardianId", restoredGuardianById)
        assertEquals(UserRole.GUARDIAN, restoredGuardianById!!.role)
        assertEquals(student.id, restoredGuardianById.linkedStudentId)

        val restoredGuardianFallback = repository.resolveSessionUserProfile("usr_guardian_${student.id}")
        assertNotNull("Sesi Wali fallback harus dapat dipulihkan dari usr_guardian_<id>", restoredGuardianFallback)
        assertEquals(UserRole.GUARDIAN, restoredGuardianFallback!!.role)
        assertEquals(student.id, restoredGuardianFallback.linkedStudentId)

        val adminStaff = repository.managedUsers.value.firstOrNull { it.isActive }
        assertNotNull(adminStaff)
        val restoredStaff = repository.resolveSessionUserProfile(adminStaff!!.id)
        assertNotNull("Sesi staf aktif harus dapat dipulihkan", restoredStaff)
        assertEquals(adminStaff.id, restoredStaff!!.id)

        assertNull("ID kosong tidak boleh memulihkan profil", repository.resolveSessionUserProfile("   "))
        assertNull("ID tak dikenal harus mengembalikan null", repository.resolveSessionUserProfile("unknown_id_999"))
    }

    @Test
    fun roleAccessAndNavigationTabs_remainConsistentAcrossAllRoles() {
        UserRole.entries.forEach { role ->
            assertEquals(
                "Hanya ADMIN yang boleh membuat/mengelola Rapor",
                role == UserRole.ADMIN,
                role.canCreateAndManageRapor
            )
        }

        assertTrue(UserRole.STUDENT.canViewPocketMoney)
        assertFalse(UserRole.STUDENT.canDepositPocketMoney)
        assertFalse(UserRole.STUDENT.canWithdrawPocketMoney)
        assertTrue(MainNavigationTab.FINANCE in allowedTabsForRole(UserRole.STUDENT))
        assertTrue(MainNavigationTab.FINANCE in bottomNavTabsForRole(UserRole.STUDENT))

        val treasurerAllowed = allowedTabsForRole(UserRole.TREASURER)
        assertTrue(MainNavigationTab.FINANCE in treasurerAllowed)
        assertFalse(MainNavigationTab.BILLING_PROOF in treasurerAllowed)

        val officerAllowed = allowedTabsForRole(UserRole.STUDENT_OFFICER)
        assertTrue(MainNavigationTab.FINANCE in officerAllowed)
        assertFalse(MainNavigationTab.REPORTS in officerAllowed)

        UserRole.entries.forEach { role ->
            assertEquals(
                "Jumlah label & ikon menu bawah harus sama untuk ${role.name}",
                bottomNavTabsForRole(role).size,
                role.bottomBarMenuLabels.size
            )
        }
    }

    @Test
    fun computeEffectiveStudentPocketMoneyBalance_handlesSeedFallbackAndActiveCycle() {
        val student = sampleStudent(pocketMoney = 100_000L)

        val outOnlyTx = listOf(
            PocketMoneyTransaction(
                id = "tx_out_1",
                studentId = student.id,
                studentName = student.fullName,
                type = PocketMoneyType.OUT,
                amount = 15_000L,
                categoryPurpose = "Jajan Kantin",
                date = "01 Des 2026",
                referenceNo = "REF-OUT-1",
                recordedBy = "Pengurus"
            )
        )
        assertEquals(85_000L, computeEffectiveStudentPocketMoneyBalance(student, outOnlyTx))

        val activeCycleTx = listOf(
            PocketMoneyTransaction(
                id = "tx_in_1",
                studentId = student.id,
                studentName = student.fullName,
                type = PocketMoneyType.IN,
                amount = 200_000L,
                categoryPurpose = "Top Up DANA Wali",
                date = "02 Des 2026",
                referenceNo = "REF-IN-1",
                recordedBy = "Wali"
            ),
            PocketMoneyTransaction(
                id = "tx_out_2",
                studentId = student.id,
                studentName = student.fullName,
                type = PocketMoneyType.OUT,
                amount = 30_000L,
                categoryPurpose = "Pembelian Kitab & Alat Tulis",
                date = "02 Des 2026",
                referenceNo = "REF-OUT-2",
                recordedBy = "Bendahara"
            )
        )
        assertEquals(170_000L, computeEffectiveStudentPocketMoneyBalance(student, activeCycleTx))
    }

    @Test
    fun roleNotificationGenerator_respectsDisabledCategoryAndScopedRealtimeFeeds() {
        val student = sampleStudent(pocketMoney = 5_000L)
        val guardian = UserProfile(
            id = student.guardianId,
            email = "wali@almustaqim.id",
            name = "H. Ahmad Fauzan (Wali)",
            phone = student.guardianPhone,
            role = UserRole.GUARDIAN,
            linkedStudentId = student.id
        )
        val pocketNotif = PocketMoneyNotification(
            id = "pm_notif_1",
            studentId = student.id,
            nis = student.nis,
            studentName = student.fullName,
            eventType = PocketMoneyNotificationType.WEEKLY_DISBURSEMENT.code,
            title = "Jatah Mingguan Dicairkan",
            message = "Jatah Rp 50.000 telah dicairkan",
            amount = 50_000L,
            weeklyLimit = 50_000L,
            weeklyLimitStatusLabel = "Aman",
            dailyLimit = 10_000L,
            currentBalance = 5_000L,
            recordedBy = "Bendahara",
            date = "02 Des 2026",
            timestamp = "08:00 WIB",
            isRead = false
        )
        val disciplineNotif = DisciplineNotification(
            id = "disc_notif_1",
            studentId = student.id,
            nis = student.nis,
            studentName = student.fullName,
            className = student.className,
            eventType = DisciplineNotificationEventType.TAKZIRAN_RECAP.code,
            title = "Catatan Kedisiplinan",
            message = "Terlambat jamaah subuh",
            points = 5,
            statusLabel = "Pembinaan",
            recordedBy = "Keamanan",
            date = "02 Des 2026",
            timestamp = "05:30 WIB",
            isRead = false
        )

        val enabledItems = RoleNotificationGenerator.buildNotificationsForUser(
            user = guardian,
            students = listOf(student),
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
            readIdsOverride = emptySet(),
            attendanceNotifications = emptyList(),
            pocketMoneyNotifications = listOf(pocketNotif),
            disciplineNotifications = listOf(disciplineNotif),
            disabledCategoryKeysOverride = emptySet()
        )
        assertTrue(enabledItems.any { it.id == "pm_notif_1" })
        assertTrue(enabledItems.any { it.id == "disc_notif_1" })

        val disabledFinanceKey = "${UserRole.GUARDIAN.name}_${RoleNotificationCategory.KEUANGAN.name}"
        val filteredItems = RoleNotificationGenerator.buildNotificationsForUser(
            user = guardian,
            students = listOf(student),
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
            readIdsOverride = emptySet(),
            attendanceNotifications = emptyList(),
            pocketMoneyNotifications = listOf(pocketNotif),
            disciplineNotifications = listOf(disciplineNotif),
            disabledCategoryKeysOverride = setOf(disabledFinanceKey)
        )
        assertFalse(
            "Notifikasi kategori KEUANGAN harus disembunyikan bila kategori dinonaktifkan",
            filteredItems.any { it.category == RoleNotificationCategory.KEUANGAN }
        )
        assertTrue(
            "Notifikasi kategori lain tetap tampil",
            filteredItems.any { it.id == "disc_notif_1" }
        )
    }
}
