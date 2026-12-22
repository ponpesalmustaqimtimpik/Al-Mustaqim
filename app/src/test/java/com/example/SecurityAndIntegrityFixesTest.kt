package com.example

import com.example.data.model.DormRoom
import com.example.data.model.Gender
import com.example.data.model.LeaveRequest
import com.example.data.model.LeaveStatus
import com.example.data.model.Student
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.countTotalAssignedOccupants
import com.example.data.model.findOccupantsForRoom
import com.example.data.repository.AcademicDormRepository
import com.example.data.repository.SimpRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecurityAndIntegrityFixesTest {

    private fun makeStudent(
        id: String,
        fullName: String,
        roomId: String,
        roomName: String,
        gender: Gender = Gender.PUTRA
    ): Student = Student(
        id = id,
        nis = "2026.$id",
        nisn = "000100$id",
        fullName = fullName,
        nickName = fullName.substringBefore(" "),
        gender = gender,
        birthPlaceDate = "",
        address = "",
        className = "Kelas 1 Ula A",
        roomName = roomName,
        roomId = roomId,
        halaqahGroup = "",
        guardianId = "grd_$id",
        guardianName = "",
        guardianPhone = "",
        guardianRelation = "Ayah",
        entryYear = "2026"
    )

    private fun makeLeave(
        id: String,
        status: LeaveStatus = LeaveStatus.PENDING,
        returnedAtMillis: Long? = null
    ): LeaveRequest = LeaveRequest(
        id = id,
        studentId = "san_01",
        studentName = "Ahmad Santri",
        leaveType = "Pulang",
        startDate = "2026-10-10",
        endDate = "2026-10-12",
        reason = "Keperluan keluarga",
        destination = "Semarang",
        status = status,
        submissionDate = "2026-10-09",
        returnedAtMillis = returnedAtMillis
    )

    @Test
    fun jakartaDateHelpersRespectUtcPlus7MidnightBoundary() {
        // 2026-10-20 18:30 UTC == 2026-10-21 01:30 WIB (Asia/Jakarta)
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(2026, Calendar.OCTOBER, 20, 18, 30, 0)
        }
        val nowMillis = utcCal.timeInMillis

        assertEquals("2026-10-21", SimpRepository.currentDateKeyJakarta(nowMillis))
        assertEquals("Hari ini", SimpRepository.relativeDateLabelJakarta("2026-10-21", nowMillis))
        assertEquals("Kemarin", SimpRepository.relativeDateLabelJakarta("2026-10-20", nowMillis))
        assertEquals("19 Okt 2026", SimpRepository.relativeDateLabelJakarta("2026-10-19", nowMillis))
        assertEquals("-", SimpRepository.relativeDateLabelJakarta("   ", nowMillis))
    }

    @Test
    fun leaveStateMachineRejectsUnauthorizedRolesAndInvalidTransitions() {
        val repo = SimpRepository()
        val pendingLeave = makeLeave("lv_pending", LeaveStatus.PENDING)
        val approvedLeave = makeLeave("lv_approved", LeaveStatus.APPROVED)
        val rejectedLeave = makeLeave("lv_rejected", LeaveStatus.REJECTED)
        repo.attendanceDisciplineRepository._leaveRequests.value = listOf(pendingLeave, approvedLeave, rejectedLeave)

        val guardian = UserProfile(
            id = "usr_grd",
            email = "wali@example.test",
            name = "Wali Contoh",
            phone = "",
            role = UserRole.GUARDIAN
        )
        repo.activateAuthenticatedSessionUser(guardian)

        // Role tidak berwenang tidak boleh menyetujui/menolak/mencatat kembali
        assertFalse(repo.updateLeaveStatus("lv_pending", LeaveStatus.APPROVED, "tidak sah"))
        assertFalse(repo.updateLeaveStatus("lv_pending", LeaveStatus.REJECTED, "tidak sah"))
        assertNull(repo.markLeaveReturned("lv_approved"))

        // Aktifkan role berwenang (ADMIN)
        val admin = UserProfile(
            id = "usr_adm",
            email = "admin@example.test",
            name = "Admin Contoh",
            phone = "",
            role = UserRole.ADMIN
        )
        repo.activateAuthenticatedSessionUser(admin)

        // Tidak boleh mencatat kembali izin PENDING atau REJECTED
        assertNull(repo.markLeaveReturned("lv_pending"))
        assertNull(repo.markLeaveReturned("lv_rejected"))

        // Tidak boleh mengubah izin yang sudah APPROVED -> REJECTED atau REJECTED -> APPROVED
        assertFalse(repo.updateLeaveStatus("lv_approved", LeaveStatus.REJECTED, "terlambat"))
        assertFalse(repo.updateLeaveStatus("lv_rejected", LeaveStatus.APPROVED, "ulang"))

        // Transisi sah: PENDING -> APPROVED, lalu catat kembali satu kali
        assertTrue(repo.updateLeaveStatus("lv_pending", LeaveStatus.APPROVED, "disetujui"))
        assertEquals(
            LeaveStatus.APPROVED,
            repo.leaveRequests.value.first { it.id == "lv_pending" }.status
        )

        val returnedAt = 1_792_500_000_000L
        val returned = repo.markLeaveReturned("lv_pending", returnedAtMillis = returnedAt, notes = "Kembali tepat waktu")
        assertNotNull(returned)
        assertEquals(returnedAt, returned!!.returnedAtMillis)

        // Tidak boleh mencatat kembali dua kali atau mengubah status setelah santri kembali
        assertNull(repo.markLeaveReturned("lv_pending", returnedAtMillis = returnedAt + 60_000L))
        assertFalse(repo.updateLeaveStatus("lv_pending", LeaveStatus.REJECTED, "sudah kembali"))
    }

    @Test
    fun dormOccupancyAvoidsSubstringFalsePositivesAndDoubleCounting() {
        val roomA = DormRoom(id = "room_a", namaKamar = "Kamar Umar", namaGedung = "Gedung A", kapasitasMaksimal = 2, gender = Gender.PUTRA)
        val roomA2 = DormRoom(id = "room_a2", namaKamar = "Kamar Umar 02", namaGedung = "Gedung A", kapasitasMaksimal = 2, gender = Gender.PUTRA)

        val st1 = makeStudent("s1", "Santri Satu", roomId = "room_a", roomName = "Kamar Umar")
        val st2 = makeStudent("s2", "Santri Dua", roomId = "room_a2", roomName = "Kamar Umar 02")
        // Santri dengan roomId kosong: fallback ke kecocokan nama persis (case-insensitive)
        val st3 = makeStudent("s3", "Santri Tiga", roomId = "", roomName = "kamar umar")
        // Santri dengan roomId berbeda tidak boleh terhitung ganda di room_a walaupun nama mirip
        val st4 = makeStudent("s4", "Santri Empat", roomId = "room_other", roomName = "Kamar Umar")

        val allStudents = listOf(st1, st2, st3, st4, st1)

        val occupantsA = findOccupantsForRoom(roomA, allStudents).map { it.id }.toSet()
        val occupantsA2 = findOccupantsForRoom(roomA2, allStudents).map { it.id }.toSet()

        assertEquals(setOf("s1", "s3"), occupantsA)
        assertEquals(setOf("s2"), occupantsA2)
        assertEquals(3, countTotalAssignedOccupants(listOf(roomA, roomA2), allStudents))
    }

    @Test
    fun moveStudentRoomEnforcesCapacityAndSameRoomChecksWithoutUnconfirmedGenderLock() {
        val repo = SimpRepository()
        val roomFull = DormRoom(id = "r_full", namaKamar = "Kamar Penuh", namaGedung = "Gedung 1", kapasitasMaksimal = 1, gender = Gender.PUTRA)
        val roomOpen = DormRoom(id = "r_open", namaKamar = "Kamar Terbuka", namaGedung = "Gedung 2", kapasitasMaksimal = 2, gender = Gender.PUTRI)
        val roomZero = DormRoom(id = "r_zero", namaKamar = "Kamar Invalid", namaGedung = "Gedung 3", kapasitasMaksimal = 0, gender = Gender.PUTRA)

        val s1 = makeStudent("s1", "Santri A", roomId = "r_full", roomName = "Kamar Penuh", gender = Gender.PUTRA)
        val s2 = makeStudent("s2", "Santri B", roomId = "r_open", roomName = "Kamar Terbuka", gender = Gender.PUTRA)

        repo.academicDormRepository._dormRooms.value = listOf(roomFull, roomOpen, roomZero)
        repo._students.value = listOf(s1, s2)

        // Tidak boleh pindah ke kamar yang sama
        assertEquals(
            AcademicDormRepository.MoveRoomOutcome.SAME_ROOM,
            repo.academicDormRepository.moveStudentRoomWithOutcome("s1", "r_full")
        )
        // Tidak boleh pindah ke kamar yang sudah penuh
        assertEquals(
            AcademicDormRepository.MoveRoomOutcome.ROOM_FULL,
            repo.academicDormRepository.moveStudentRoomWithOutcome("s2", "r_full")
        )
        // Tidak boleh pindah ke kamar dengan kapasitas <= 0
        assertEquals(
            AcademicDormRepository.MoveRoomOutcome.ROOM_CAPACITY_INVALID,
            repo.academicDormRepository.moveStudentRoomWithOutcome("s1", "r_zero")
        )
        // Pindah ke kamar yang tersedia tetap diperbolehkan (tidak mengunci aturan gender yang belum dikonfirmasi)
        assertEquals(
            AcademicDormRepository.MoveRoomOutcome.SUCCESS,
            repo.academicDormRepository.moveStudentRoomWithOutcome("s1", "r_open", "Pemerataan")
        )
        assertEquals("r_open", repo.students.value.first { it.id == "s1" }.roomId)
        assertEquals(2, findOccupantsForRoom(roomOpen, repo.students.value).size)
    }
}
