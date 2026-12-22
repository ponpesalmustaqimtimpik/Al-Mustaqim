package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AutoFillActivityType
import com.example.data.model.AutoFillAttendanceSummaryEvent
import com.example.data.model.ExpenseCategory
import com.example.data.model.Gender
import com.example.data.model.Invoice
import com.example.data.model.InvoiceStatus
import com.example.data.model.LeaveRequest
import com.example.data.model.LeaveStatus
import com.example.data.model.OperationalExpense
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.PocketMoneyType
import com.example.data.model.Student
import com.example.data.model.StudentRfidCard
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.calculateWeekly2rbPoolSummary
import com.example.data.repository.SimpRepository
import com.example.service.AdzanNotificationService
import com.example.service.AutoFillAttendanceNotificationService
import com.example.service.LeaveRequestNotificationService
import com.example.service.NotificationCooldownManager
import com.example.service.PaymentDueReminderNotificationService
import com.example.service.RfidLowBalanceAlertService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FeatureVerification24hLogKasTest {

    private lateinit var context: Application

    private fun buildSampleStudent(id: String, name: String) = Student(
        id = id,
        nis = "2026.01.001",
        nisn = "00112233",
        fullName = name,
        nickName = name.substringBefore(" "),
        gender = Gender.PUTRA,
        birthPlaceDate = "Semarang, 10 Mei 2010",
        address = "Semarang",
        className = "1 Wustho",
        roomName = "Kamar A1",
        halaqahGroup = "Halaqah A",
        guardianId = "grd_$id",
        guardianName = "Wali $name",
        guardianPhone = "081234567890",
        guardianRelation = "Ayah",
        entryYear = "2026"
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        Shadows.shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        NotificationCooldownManager.clearAll(context)
        RfidLowBalanceAlertService.instance.clearAlertEvent(context)
        PaymentDueReminderNotificationService.instance.clearNotificationDebounceCache(context)
    }

    @Test
    fun `notification cooldown blocks repeat within 24 hours and allows after 24 hours`() {
        val t0 = 1_700_000_000_000L
        assertTrue(NotificationCooldownManager.canNotifyAndMark(context, "test_topic", nowMs = t0))

        // Within 1 hour -> blocked
        assertFalse(
            NotificationCooldownManager.canNotifyAndMark(
                context,
                "test_topic",
                nowMs = t0 + 60L * 60L * 1000L
            )
        )
        // Within 23h 59m -> still blocked
        assertFalse(
            NotificationCooldownManager.canNotifyAndMark(
                context,
                "test_topic",
                nowMs = t0 + NotificationCooldownManager.TWENTY_FOUR_HOURS_MS - 1_000L
            )
        )
        // Exactly after 24h -> allowed
        assertTrue(
            NotificationCooldownManager.canNotifyAndMark(
                context,
                "test_topic",
                nowMs = t0 + NotificationCooldownManager.TWENTY_FOUR_HOURS_MS
            )
        )
    }

    @Test
    fun `notification services emit only once in 24 hours with Android Context`() {
        val student = buildSampleStudent("st_24h_01", "Ahmad Fauzan")
        val card = StudentRfidCard(
            cardId = "RFID_24H_01",
            studentId = student.id,
            studentName = student.fullName,
            studentNis = student.nis,
            rfidUid = "UID_24H_01",
            minimumBalanceThreshold = 20_000L,
            notifyOnLowBalance = true
        )
        val user = UserProfile(
            id = "usr_test_guardian",
            email = "wali@test.id",
            name = "Wali Fauzan",
            phone = "08123456789",
            role = UserRole.GUARDIAN,
            lowBalanceNotificationEnabled = true,
            monthlyBillingNotificationEnabled = true,
            dailyAttendanceNotificationEnabled = true
        )

        // 1. RFID Low Balance: first alert succeeds, second alert even with lower balance within 24h is blocked
        assertTrue(RfidLowBalanceAlertService.instance.evaluateAndNotify(context, student, card, 15_000L, user))
        RfidLowBalanceAlertService.instance.clearAlertEvent() // Dismiss dialog must NOT reset 24h cooldown
        assertFalse(RfidLowBalanceAlertService.instance.evaluateAndNotify(context, student, card, 5_000L, user))

        // 2. Payment Due Reminder: automatic check only triggers once in 24 hours
        val dueInvoices = listOf(
            Invoice(
                id = "inv_24h_1",
                invoiceNumber = "INV-1",
                studentId = student.id,
                studentName = student.fullName,
                guardianName = user.name,
                title = "Syahriyah Nov",
                category = "Syahriyah Bulanan",
                amount = 500_000L,
                paidAmount = 0L,
                dueDate = "Hari Ini",
                createdAt = "01 Nov 2026",
                status = InvoiceStatus.BELUM_LUNAS
            ),
            Invoice(
                id = "inv_24h_2",
                invoiceNumber = "INV-2",
                studentId = student.id,
                studentName = student.fullName,
                guardianName = user.name,
                title = "Kitab Nov",
                category = "Kitab",
                amount = 100_000L,
                paidAmount = 0L,
                dueDate = "Hari Ini",
                createdAt = "01 Nov 2026",
                status = InvoiceStatus.BELUM_LUNAS
            )
        )
        val firstRun = PaymentDueReminderNotificationService.instance.evaluateAndNotifyDueInvoices(
            context = context,
            invoices = dueInvoices,
            forceNotify = false,
            user = user
        )
        assertEquals(1, firstRun.size)
        val secondRun = PaymentDueReminderNotificationService.instance.evaluateAndNotifyDueInvoices(
            context = context,
            invoices = dueInvoices,
            forceNotify = false,
            user = user
        )
        assertEquals(0, secondRun.size)

        // 3. AutoFill Attendance, Leave Request & Adzan cooldown flags are marked within 24h
        val officer = user.copy(id = "usr_off", role = UserRole.STUDENT_OFFICER)
        AutoFillAttendanceNotificationService.instance.sendAutoFillSummaryNotification(
            context = context,
            summaryEvent = AutoFillAttendanceSummaryEvent(
                id = "af_24h_1",
                timestamp = "19 Nov, 05:30",
                date = "19 Nov 2026",
                filledActivities = listOf("Sholat Subuh"),
                filledActivityTypes = listOf(AutoFillActivityType.JAMAAH),
                targetOfficers = listOf("Pengurus"),
                totalStudentsPerSession = 10,
                hadirCountPerSession = 10,
                sakitCountPerSession = 0,
                izinCountPerSession = 0,
                triggerSource = "Test"
            ),
            user = officer
        )
        assertFalse(NotificationCooldownManager.isAllowed(context, "autofill_summary_24h"))

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        nm.cancelAll()
        val shadowNm = Shadows.shadowOf(nm)

        LeaveRequestNotificationService.instance.notifyNewLeaveRequest(
            context = context,
            request = LeaveRequest(
                id = "lr_24h_1",
                studentId = student.id,
                studentName = student.fullName,
                leaveType = "Izin Pulang",
                destination = "Semarang",
                startDate = "19 Nov",
                endDate = "20 Nov",
                reason = "Keperluan Keluarga",
                status = LeaveStatus.PENDING,
                submissionDate = "19 Nov 2026"
            ),
            user = officer
        )
        LeaveRequestNotificationService.instance.notifyNewLeaveRequest(
            context = context,
            request = LeaveRequest(
                id = "lr_24h_2",
                studentId = student.id,
                studentName = student.fullName,
                leaveType = "Izin Sakit",
                destination = "Rumah",
                startDate = "19 Nov",
                endDate = "20 Nov",
                reason = "Kontrol",
                status = LeaveStatus.PENDING,
                submissionDate = "19 Nov 2026"
            ),
            user = officer
        )
        // Should only dispatch 1 leave notification in 24h despite 2 different requests
        assertFalse(NotificationCooldownManager.isAllowed(context, "leave_req_notif_24h"))
        assertEquals(1, shadowNm.allNotifications.count { it.extras.getString(android.app.Notification.EXTRA_TITLE)?.contains("Pengajuan Izin") == true })

        AdzanNotificationService.instance.sendPrayerReminder(context, "Subuh", force = false)
        assertFalse(NotificationCooldownManager.isAllowed(context, "adzan_24h_Subuh"))
    }

    @Test
    fun `audit logs mark and permanent deletion remove logs without altering student balance`() {
        val repo = SimpRepository()
        val student = buildSampleStudent("st_log_del_1", "Zaid Al-Khair")
        repo.addStudent(student)
        repo.topUpPocketMoneyViaDana(student.id, 50_000L, "Wali Zaid")
        repo.addAuditLog("Admin", "Super Admin", "TEST_LOG_1", "Aktivitas uji 1")
        repo.addAuditLog("Admin", "Super Admin", "TEST_LOG_2", "Aktivitas uji 2")

        val initialBalance = repo.getStudentBalance(student.id)
        assertEquals(50_000L, initialBalance)

        // Verify system audit logs mark & permanent batch deletion
        val systemLogsBefore = repo.auditLogs.value
        assertTrue(systemLogsBefore.size >= 2)
        val markedIds = systemLogsBefore.take(2).map { it.id }.toSet()
        val removedSys = repo.deleteSystemAuditLogsPermanent(markedIds)
        assertEquals(2, removedSys)
        assertTrue(repo.auditLogs.value.none { it.id in markedIds })

        // Verify delete all system logs permanently clears everything
        repo.deleteAllSystemAuditLogsPermanent()
        assertTrue(repo.auditLogs.value.isEmpty())

        // Verify pocket money audit log permanent delete keeps student wallet balance intact
        val pmLogsBefore = repo.pocketMoneyAuditLogs.value
        assertTrue(pmLogsBefore.isNotEmpty())
        val removedPm = repo.deletePocketMoneyAuditLogsPermanent(setOf(pmLogsBefore.first().id))
        assertEquals(1, removedPm)
        assertEquals(50_000L, repo.getStudentBalance(student.id))
    }

    @Test
    fun `weekly 2rb malam senin pool calculates inflows disbursements and net balance for menu kas`() {
        val tx1 = PocketMoneyTransaction(
            id = "tx_malam_senin_1",
            studentId = "s1",
            studentName = "Santri A",
            type = PocketMoneyType.OUT,
            amount = 2_000L,
            categoryPurpose = "Potong Otomatis Mingguan Rp 2.000 (Minggu Malam Senin)",
            date = "18 Nov 2026, 20:00 WIB",
            referenceNo = "AUTO2RB/MMS-2026-11-18/s1",
            recordedBy = "Sistem Otomatis"
        )
        val tx2 = PocketMoneyTransaction(
            id = "tx_malam_senin_2",
            studentId = "s2",
            studentName = "Santri B",
            type = PocketMoneyType.OUT,
            amount = 2_000L,
            categoryPurpose = "Potong Otomatis Mingguan Rp 2.000 (Minggu Malam Senin)",
            date = "18 Nov 2026, 20:00 WIB",
            referenceNo = "AUTO2RB/MMS-2026-11-18/s2",
            recordedBy = "Sistem Otomatis"
        )
        val regularCanteenTx = PocketMoneyTransaction(
            id = "tx_canteen_1",
            studentId = "s1",
            studentName = "Santri A",
            type = PocketMoneyType.OUT,
            amount = 5_000L,
            categoryPurpose = "Jajan Kantin",
            date = "18 Nov 2026, 10:00 WIB",
            referenceNo = "POS/123",
            recordedBy = "Kasir Kantin"
        )
        val kas2rbExpense = OperationalExpense(
            id = "ope_2rb_1",
            title = "Pengadaan Sabun & Kebersihan Malam Senin",
            category = ExpenseCategory.OPERASIONAL_LAIN,
            amount = 1_500L,
            date = "19 Nov 2026",
            fundSource = OperationalExpense.FUND_SOURCE_WEEKLY_2RB_MALAM_SENIN
        )
        val generalExpense = OperationalExpense(
            id = "ope_gen_1",
            title = "Beras Dapur",
            category = ExpenseCategory.DAPUR_SANTRI,
            amount = 500_000L,
            date = "19 Nov 2026",
            fundSource = OperationalExpense.FUND_SOURCE_GENERAL
        )

        val summary = calculateWeekly2rbPoolSummary(
            transactions = listOf(tx1, tx2, regularCanteenTx),
            expenses = listOf(kas2rbExpense, generalExpense)
        )

        assertEquals(4_000L, summary.totalCollected)
        assertEquals(2, summary.totalTransactionsCount)
        assertEquals(1_500L, summary.totalDisbursed)
        assertEquals(2_500L, summary.remainingBalance)
        assertEquals(1, summary.cycleBreakdowns.size)
        assertEquals(2, summary.cycleBreakdowns.first().santriCount)
        assertEquals(4_000L, summary.cycleBreakdowns.first().totalAmount)
    }
}
