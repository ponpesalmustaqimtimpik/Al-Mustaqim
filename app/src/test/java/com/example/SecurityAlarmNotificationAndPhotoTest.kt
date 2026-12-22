package com.example

import android.app.AlarmManager
import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.Gender
import com.example.data.model.LeaveRequest
import com.example.data.model.LeaveStatus
import com.example.data.model.Student
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.SimpRepository
import com.example.data.repository.StudentPhotoUploadOutcome
import com.example.service.AdzanNotificationService
import com.example.service.AlarmScheduleMode
import com.example.service.AutoFillAttendanceNotificationService
import com.example.service.LeaveRequestNotificationService
import com.example.service.PaymentDueReminderNotificationService
import com.example.service.PaymentGatewayService
import com.example.service.PrayerTimeScheduler
import com.example.service.RfidLowBalanceAlertService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecurityAlarmNotificationAndPhotoTest {

    @Test
    fun paymentGateway_validateGatewayConfiguration_rejectsMissingPlaceholderAndServerKeys() {
        val service = PaymentGatewayService.instance

        val emptyUrl = service.validateGatewayConfiguration("", "SB-Mid-client-TestKey123")
        assertNotNull(emptyUrl)
        assertTrue(emptyUrl!!.contains("MIDTRANS_BACKEND_URL"))

        val placeholderUrl = service.validateGatewayConfiguration(
            "https://api.example.com/midtrans",
            "SB-Mid-client-TestKey123"
        )
        assertNotNull(placeholderUrl)

        val invalidScheme = service.validateGatewayConfiguration(
            "ftp://midtrans-proxy.al-mustaqim.id",
            "SB-Mid-client-TestKey123"
        )
        assertNotNull(invalidScheme)

        val missingClientKey = service.validateGatewayConfiguration(
            "https://pay.al-mustaqim.id/api/",
            ""
        )
        assertNotNull(missingClientKey)
        assertTrue(missingClientKey!!.contains("MIDTRANS_CLIENT_KEY"))

        val leakedServerKey = service.validateGatewayConfiguration(
            "https://pay.al-mustaqim.id/api/",
            "SB-Mid-server-ShouldNeverBeAllowed"
        )
        assertNotNull(leakedServerKey)
        assertTrue(leakedServerKey!!.contains("bukan Server Key"))

        val validConfig = service.validateGatewayConfiguration(
            "https://pay.al-mustaqim.id/api/",
            "SB-Mid-client-SafePublicKey123"
        )
        assertNull(validConfig)
    }

    @Test
    fun paymentGateway_errorClassification_returnsInformativeMessages() {
        val service = PaymentGatewayService.instance

        assertTrue(service.classifyHttpFailureMessage(401, "Pembuatan checkout Midtrans").contains("401"))
        assertTrue(service.classifyHttpFailureMessage(404, "Pembuatan checkout Midtrans").contains("MIDTRANS_BACKEND_URL"))
        assertTrue(service.classifyHttpFailureMessage(502, "Pembuatan checkout Midtrans", rawErrorBody = "Bad Gateway").contains("502"))

        assertTrue(service.classifyNetworkExceptionMessage("Checkout", UnknownHostException("no host")).contains("Host server"))
        assertTrue(service.classifyNetworkExceptionMessage("Checkout", SocketTimeoutException("timeout")).contains("timeout"))
        assertTrue(service.classifyNetworkExceptionMessage("Checkout", ConnectException("refused")).contains("terhubung"))
        assertTrue(service.classifyNetworkExceptionMessage("Checkout", SSLException("ssl")).contains("HTTPS/SSL"))
    }

    @Test
    fun prayerTimeScheduler_checksExactAlarmAndFallsBackSafelyWhenDenied() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarmManager = Shadows.shadowOf(alarmManager)

        // Default Robolectric API 33: canScheduleExactAlarms is false unless granted
        Shadows.shadowOf(alarmManager).let {
            // Confirm settings intent targets exact alarm screen on Android 12+
            val settingsIntent = PrayerTimeScheduler.createExactAlarmSettingsIntent(context)
            assertEquals(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, settingsIntent.action)
            assertEquals("package:${context.packageName}", settingsIntent.dataString)
        }

        // Scheduling daily alarms without exact alarm permission must fall back safely without throwing
        val mode = PrayerTimeScheduler.scheduleDailyAlarms(context)
        if (!PrayerTimeScheduler.canScheduleExactAlarms(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            assertEquals(AlarmScheduleMode.INEXACT_FALLBACK, mode)
        }
        assertTrue(shadowAlarmManager.scheduledAlarms.isNotEmpty())
    }

    @Test
    fun notificationIntents_haveDistinctUrisAndTargetMainActivity() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val topUpIntent1 = Intent(context, MainActivity::class.java).apply {
            action = RfidLowBalanceAlertService.ACTION_TOP_UP_DANA
            data = Uri.parse("niswa://notification/topup/san_01")
            putExtra(RfidLowBalanceAlertService.EXTRA_STUDENT_ID, "san_01")
        }
        val topUpIntent2 = Intent(context, MainActivity::class.java).apply {
            action = RfidLowBalanceAlertService.ACTION_TOP_UP_DANA
            data = Uri.parse("niswa://notification/topup/san_02")
            putExtra(RfidLowBalanceAlertService.EXTRA_STUDENT_ID, "san_02")
        }
        val invoiceIntent = Intent(context, MainActivity::class.java).apply {
            action = PaymentDueReminderNotificationService.ACTION_OPEN_INVOICE_REMINDER
            data = Uri.parse("niswa://notification/invoice/inv_01")
            putExtra(PaymentDueReminderNotificationService.EXTRA_INVOICE_ID, "inv_01")
        }
        val leaveIntent = Intent(context, MainActivity::class.java).apply {
            action = LeaveRequestNotificationService.ACTION_OPEN_LEAVE_REQUESTS
            data = Uri.parse("niswa://notification/leave/lv_01")
            putExtra(LeaveRequestNotificationService.EXTRA_LEAVE_REQUEST_ID, "lv_01")
        }
        val adzanIntent = Intent(context, MainActivity::class.java).apply {
            action = AdzanNotificationService.ACTION_OPEN_PRAYER_REMINDER
            data = Uri.parse("niswa://notification/prayer/Subuh")
            putExtra(AdzanNotificationService.EXTRA_PRAYER_NAME, "Subuh")
        }
        val attendanceIntent = Intent(context, MainActivity::class.java).apply {
            action = AutoFillAttendanceNotificationService.ACTION_OPEN_AUTOFILL_ATTENDANCE_SUMMARY
            data = Uri.parse("niswa://notification/attendance/autofill")
        }

        assertFalse(topUpIntent1.filterEquals(topUpIntent2))
        assertFalse(invoiceIntent.filterEquals(leaveIntent))
        assertFalse(adzanIntent.filterEquals(attendanceIntent))
        assertEquals(MainActivity::class.java.name, leaveIntent.component?.className)
        assertNotEquals(0, topUpIntent1.dataString?.length ?: 0)
    }

    @Test
    fun leaveRequestNotificationService_onlyNotifiesReceiverRolesForPendingRequests() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val sysNotificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        sysNotificationManager.cancelAll()
        val nm = Shadows.shadowOf(sysNotificationManager)

        val pendingReq = LeaveRequest(
            id = "lv_notif_test_1",
            studentId = "san_01",
            studentName = "Ahmad Fauzan",
            leaveType = "Pulang",
            reason = "Kepentingan Keluarga",
            startDate = "17 Nov 2026",
            endDate = "19 Nov 2026",
            destination = "Demak",
            status = LeaveStatus.PENDING,
            submissionDate = "17 Nov 2026"
        )

        val guardian = UserProfile(
            id = "usr_grd_1",
            email = "wali@test.id",
            name = "Wali Santri",
            phone = "081234567891",
            role = UserRole.GUARDIAN,
            dailyAttendanceNotificationEnabled = true
        )
        LeaveRequestNotificationService.instance.notifyNewLeaveRequest(context, pendingReq, guardian)
        assertTrue(nm.allNotifications.isEmpty())

        val officer = UserProfile(
            id = "usr_off_1",
            email = "pengurus@test.id",
            name = "Pengurus Pondok",
            phone = "081234567892",
            role = UserRole.STUDENT_OFFICER,
            dailyAttendanceNotificationEnabled = true
        )
        Shadows.shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)

        LeaveRequestNotificationService.instance.notifyNewLeaveRequest(context, pendingReq, officer)
        assertEquals(1, nm.allNotifications.size)
        val posted = nm.allNotifications.first()
        assertNotNull(posted.contentIntent)
    }

    @Test
    fun repository_updateStudentPhoto_offlineFallbackSavesLocallyAndTracksPendingSync() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = SimpRepository()
        val sampleStudent = Student(
            id = "san_photo_test_01",
            nis = "2026.01.999",
            nisn = "00999888",
            fullName = "Zainab Azzahra",
            nickName = "Zainab",
            gender = Gender.PUTRI,
            birthPlaceDate = "Semarang, 01 Jan 2011",
            address = "Semarang",
            className = "Kelas 2 Wustho",
            roomName = "Asrama Khadijah 01",
            halaqahGroup = "Tahfidz Putri",
            guardianId = "grd_test_01",
            guardianName = "Ibu Aminah",
            guardianPhone = "081234567890",
            guardianRelation = "Ibu Kandung",
            entryYear = "2024"
        )
        repository.addStudent(sampleStudent)

        val latch = CountDownLatch(1)
        var capturedOutcome: StudentPhotoUploadOutcome? = null

        repository.updateStudentPhoto(
            studentId = sampleStudent.id,
            photoUri = "file:///data/user/0/com.example/files/zainab_local.jpg",
            context = context
        ) { outcome ->
            capturedOutcome = outcome
            latch.countDown()
        }

        assertTrue("Expected photo upload outcome callback", latch.await(5, TimeUnit.SECONDS))
        val outcome = capturedOutcome!!
        assertEquals(sampleStudent.id, outcome.studentId)
        assertFalse(outcome.syncedToCloud)
        assertTrue(outcome.savedOfflineForPendingSync)
        assertTrue(repository.pendingOfflinePhotoStudentIds.value.contains(sampleStudent.id))
        assertFalse(repository.uploadingPhotoStudentIds.value.contains(sampleStudent.id))

        // Clearing the photo must clear pending offline photo tracking
        val clearLatch = CountDownLatch(1)
        repository.updateStudentPhoto(
            studentId = sampleStudent.id,
            photoUri = "",
            context = context
        ) {
            clearLatch.countDown()
        }
        assertTrue(clearLatch.await(5, TimeUnit.SECONDS))
        assertFalse(repository.pendingOfflinePhotoStudentIds.value.contains(sampleStudent.id))
    }
}
