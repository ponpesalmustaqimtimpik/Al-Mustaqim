package com.example

import com.example.data.model.LeaveRequest
import com.example.data.model.LeaveStatus
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.SimpRepository
import com.example.ui.RoleNotificationCategory
import com.example.ui.RoleNotificationGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit test untuk memastikan kontrol akses peran pada modul Pengajuan & Penerimaan Surat Izin:
 * - Pengajuan surat izin khusus: Wali Santri (GUARDIAN), Santri (STUDENT), dan Pengurus (STUDENT_OFFICER).
 * - Penerima & verifikator surat izin & notifikasinya: khusus Pengurus (STUDENT_OFFICER) dan Admin (ADMIN, SUPER_ADMIN).
 * - Wali Santri & Santri hanya bertindak sebagai pengirim dan tidak menerima notifikasi/data pengajuan.
 */
class LeaveRequestRoleAccessTest {

    @Test
    fun canSubmitLeaveRequests_onlyAllowsGuardianStudentAndStudentOfficer() {
        val allowedSubmitters = setOf(
            UserRole.GUARDIAN,
            UserRole.STUDENT,
            UserRole.STUDENT_OFFICER
        )
        UserRole.entries.forEach { role ->
            if (role in allowedSubmitters) {
                assertTrue("${role.name} harus dapat mengajukan surat izin", role.canSubmitLeaveRequests)
            } else {
                assertFalse("${role.name} tidak boleh mengajukan surat izin", role.canSubmitLeaveRequests)
            }
        }
    }

    @Test
    fun canReceiveAndApproveLeaves_onlyAllowsStudentOfficerAndAdmin() {
        val allowedReceivers = setOf(
            UserRole.STUDENT_OFFICER,
            UserRole.ADMIN,
            UserRole.SUPER_ADMIN
        )
        UserRole.entries.forEach { role ->
            if (role in allowedReceivers) {
                assertTrue("${role.name} harus menerima surat izin", role.canReceiveLeaveRequests)
                assertTrue("${role.name} harus dapat menyetujui/menolak izin", role.canApproveLeaves)
            } else {
                assertFalse("${role.name} tidak boleh menerima surat izin", role.canReceiveLeaveRequests)
                assertFalse("${role.name} tidak boleh menyetujui/menolak izin", role.canApproveLeaves)
            }
        }
    }

    @Test
    fun roleNotifications_deliverLeaveNotificationsOnlyToPengurusAndAdmin_evenWhenLinkedStudentMatches() {
        val pendingLeave = LeaveRequest(
            id = "lev_test_1",
            studentId = "san_1",
            studentName = "Ahmad Fathan",
            leaveType = "Pulang Kampung",
            reason = "Acara keluarga",
            startDate = "20 Nov 2026",
            endDate = "22 Nov 2026",
            destination = "Semarang",
            status = LeaveStatus.PENDING,
            submissionDate = "17 Nov 2026"
        )
        val approvedLeave = pendingLeave.copy(id = "lev_test_2", status = LeaveStatus.APPROVED)

        UserRole.entries.forEach { role ->
            val user = UserProfile(
                id = "usr_${role.code}",
                email = "${role.code}@almustaqim.id",
                name = role.title,
                phone = "08123456789",
                role = role,
                linkedStudentId = if (role == UserRole.GUARDIAN || role == UserRole.STUDENT) "san_1" else null
            )
            val notifications = RoleNotificationGenerator.buildNotificationsForUser(
                user = user,
                students = emptyList(),
                leaveRequests = listOf(pendingLeave, approvedLeave),
                paymentProofs = emptyList(),
                invoices = emptyList(),
                healthRecords = emptyList(),
                hafalanRecords = emptyList(),
                disciplineViolations = emptyList(),
                laundryItems = emptyList(),
                pocketMoneyTransactions = emptyList(),
                rfidCards = emptyMap(),
                managedUsers = emptyList(),
                readIdsOverride = emptySet()
            )
            val hasLeaveNotif = notifications.any {
                it.category == RoleNotificationCategory.PERIZINAN
            }

            if (role == UserRole.STUDENT_OFFICER || role == UserRole.ADMIN || role == UserRole.SUPER_ADMIN) {
                assertTrue(
                    "${role.name} harus menerima notifikasi surat izin masuk",
                    hasLeaveNotif
                )
            } else {
                assertFalse(
                    "${role.name} tidak boleh menerima notifikasi surat izin (wali/santri hanya pengirim)",
                    hasLeaveNotif
                )
            }
        }
    }

    @Test
    fun sampleUsers_pengurusPutraAndPutriUseStudentOfficerRole() {
        val repository = SimpRepository()
        val pengurusPutra = repository.sampleUsers.find { it.username == "pengurus.putra" }
        val pengurusPutri = repository.sampleUsers.find { it.username == "pengurus.putri" }
        val musyrif = repository.sampleUsers.find { it.username == "musyrif.tahfidz" }

        assertNotNull(pengurusPutra)
        assertNotNull(pengurusPutri)
        assertNotNull(musyrif)

        assertEquals(UserRole.STUDENT_OFFICER, pengurusPutra?.role)
        assertEquals(UserRole.STUDENT_OFFICER, pengurusPutri?.role)
        assertEquals(UserRole.TEACHER, musyrif?.role)
    }
}
