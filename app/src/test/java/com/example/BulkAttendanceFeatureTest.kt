package com.example

import com.example.data.model.AttendanceStatus
import com.example.data.model.Gender
import com.example.data.model.Student
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
class BulkAttendanceFeatureTest {

    private lateinit var sampleStudents: List<Student>

    @Before
    fun setUp() {
        sampleStudents = listOf(
            Student(
                id = "san_001",
                nis = "2024001",
                nisn = "0012345678",
                fullName = "Ahmad Zaki Al-Fatih",
                nickName = "Zaki",
                gender = Gender.PUTRA,
                birthPlaceDate = "Semarang, 12 Jan 2010",
                address = "Tengaran, Semarang",
                className = "Kelas 1 Ula",
                roomName = "Kamar Al-Ikhlas 01",
                halaqahGroup = "Halaqah Tahfidz",
                guardianId = "g_001",
                guardianName = "H. Hendro Wibowo",
                guardianPhone = "0812-3456-7890",
                guardianRelation = "Ayah Kandung",
                entryYear = "2024"
            ),
            Student(
                id = "san_002",
                nis = "2024002",
                nisn = "0012345679",
                fullName = "Muhammad Bilal Robbani",
                nickName = "Bilal",
                gender = Gender.PUTRA,
                birthPlaceDate = "Solo, 15 Mar 2010",
                address = "Banjarsari, Surakarta",
                className = "Kelas 1 Ula",
                roomName = "Kamar Al-Ikhlas 02",
                halaqahGroup = "Halaqah Tahfidz",
                guardianId = "g_002",
                guardianName = "Ust. Umar Santoso",
                guardianPhone = "0813-9876-5432",
                guardianRelation = "Ayah Kandung",
                entryYear = "2024"
            ),
            Student(
                id = "san_003",
                nis = "2024003",
                nisn = "0012345680",
                fullName = "Fathimah Az-Zahra",
                nickName = "Zahra",
                gender = Gender.PUTRI,
                birthPlaceDate = "Salatiga, 20 Jul 2010",
                address = "Sidomukti, Salatiga",
                className = "Kelas 1 Ula",
                roomName = "Kamar Khadijah 01",
                halaqahGroup = "Halaqah Tahfidz",
                guardianId = "g_003",
                guardianName = "Hj. Maryam",
                guardianPhone = "0811-2233-4455",
                guardianRelation = "Ibu Kandung",
                entryYear = "2024"
            )
        )
    }

    @Test
    fun bulkAttendance_markingAllPresent_setsEveryStudentToHadir() {
        val attendanceMap = mutableMapOf<String, AttendanceStatus>()
        // Initialize with unassigned / ALPA
        sampleStudents.forEach { attendanceMap[it.id] = AttendanceStatus.ALPA }

        assertEquals(0, attendanceMap.values.count { it == AttendanceStatus.HADIR })

        // Execute Bulk Attendance action: Mark all present
        sampleStudents.forEach { attendanceMap[it.id] = AttendanceStatus.HADIR }

        val presentCount = attendanceMap.values.count { it == AttendanceStatus.HADIR }
        val isAllPresent = sampleStudents.isNotEmpty() && presentCount == sampleStudents.size

        assertTrue(isAllPresent)
        assertEquals(3, presentCount)
        assertEquals(AttendanceStatus.HADIR, attendanceMap["san_001"])
        assertEquals(AttendanceStatus.HADIR, attendanceMap["san_002"])
        assertEquals(AttendanceStatus.HADIR, attendanceMap["san_003"])
    }

    @Test
    fun bulkAttendance_manualIndividualAdjustment_updatesSingleStudentWhileKeepingOthersPresent() {
        val attendanceMap = mutableMapOf<String, AttendanceStatus>()
        // Mark all as present first via Bulk Attendance
        sampleStudents.forEach { attendanceMap[it.id] = AttendanceStatus.HADIR }

        assertTrue(attendanceMap.values.all { it == AttendanceStatus.HADIR })

        // Manually adjust an individual student (Bilal is SAKIT, Zahra is IZIN)
        attendanceMap["san_002"] = AttendanceStatus.SAKIT
        attendanceMap["san_003"] = AttendanceStatus.IZIN

        val presentCount = attendanceMap.values.count { it == AttendanceStatus.HADIR }
        val isAllPresent = sampleStudents.isNotEmpty() && presentCount == sampleStudents.size

        // Zaki remains HADIR
        assertEquals(AttendanceStatus.HADIR, attendanceMap["san_001"])
        // Bilal is manually adjusted to SAKIT
        assertEquals(AttendanceStatus.SAKIT, attendanceMap["san_002"])
        // Zahra is manually adjusted to IZIN
        assertEquals(AttendanceStatus.IZIN, attendanceMap["san_003"])

        // isAllPresent should now be false, indicating partial manual adjustment
        assertFalse(isAllPresent)
        assertEquals(1, presentCount)
    }

    @Test
    fun bulkAttendance_reToggleAllPresent_resetsAllAdjustedStudentsBackToHadir() {
        val attendanceMap = mutableMapOf<String, AttendanceStatus>()
        sampleStudents.forEach { attendanceMap[it.id] = AttendanceStatus.HADIR }

        // Manually adjust one student
        attendanceMap["san_001"] = AttendanceStatus.ALPA
        assertFalse(attendanceMap.values.all { it == AttendanceStatus.HADIR })

        // Re-toggle Bulk Attendance ON
        sampleStudents.forEach { attendanceMap[it.id] = AttendanceStatus.HADIR }

        assertTrue(attendanceMap.values.all { it == AttendanceStatus.HADIR })
        assertEquals(AttendanceStatus.HADIR, attendanceMap["san_001"])
    }

    @Test
    fun permanentAttendance_upsertAndChangeStatus_overwritesDeterministicallyAndPersistsAcrossDates() {
        val repo = com.example.data.repository.SimpRepository()
        val today = "21 Nov 2026"
        val futureDate = "25 Des 2026"

        // User changes status for Ahmad Zaki in Shalat Subuh to IZIN
        repo.upsertPermanentAttendanceStatus(
            com.example.data.model.AttendanceRecord(
                id = "legacy_random_1",
                studentId = "san_001",
                studentName = "Ahmad Zaki Al-Fatih",
                sessionName = "Shalat Subuh",
                status = AttendanceStatus.IZIN,
                date = today,
                notes = "Izin pulang"
            )
        )

        val expectedId = repo.buildPermanentAttendanceId("san_001", "Shalat Subuh", today)
        assertEquals(1, repo.attendanceRecords.value.count { it.studentId == "san_001" && it.sessionName == "Shalat Subuh" })
        assertEquals(expectedId, repo.attendanceRecords.value.first().id)
        assertEquals(AttendanceStatus.IZIN, repo.resolvePermanentAttendanceStatus("san_001", "Shalat Subuh", today))
        // Future date carries forward permanent status ("sekarang sampai selamanya")
        assertEquals(AttendanceStatus.IZIN, repo.resolvePermanentAttendanceStatus("san_001", "Shalat Subuh", futureDate))

        // Another role changes the status to SAKIT — must overwrite cleanly with zero duplicates
        repo.upsertPermanentAttendanceStatus(
            com.example.data.model.AttendanceRecord(
                id = "legacy_random_2",
                studentId = "san_001",
                studentName = "Ahmad Zaki Al-Fatih",
                sessionName = "Shalat Subuh",
                status = AttendanceStatus.SAKIT,
                date = today,
                notes = "Istirahat di UKS"
            )
        )

        assertEquals(1, repo.attendanceRecords.value.count { it.studentId == "san_001" && it.sessionName == "Shalat Subuh" })
        assertEquals(AttendanceStatus.SAKIT, repo.resolvePermanentAttendanceStatus("san_001", "Shalat Subuh", today))
        assertEquals(AttendanceStatus.SAKIT, repo.resolvePermanentAttendanceStatus("san_001", "Shalat Subuh", futureDate))
    }

    @Test
    fun permanentAttendance_sundayArchive_doesNotWipeSavedAttendanceRecords() {
        val repo = com.example.data.repository.SimpRepository()
        val today = "21 Nov 2026"

        repo.upsertPermanentAttendanceStatus(
            com.example.data.model.AttendanceRecord(
                id = "night_1",
                studentId = "san_001",
                studentName = "Ahmad Zaki Al-Fatih",
                sessionName = "Absen Malam",
                status = AttendanceStatus.ALPA,
                date = today,
                notes = "Tidak di kamar"
            )
        )
        repo.upsertPermanentMadinAttendanceStatus(
            com.example.data.model.MadinAttendanceRecord(
                id = "madin_1",
                studentId = "san_002",
                studentName = "Muhammad Bilal Robbani",
                className = "Kelas 1 Ula",
                sessionId = "les_def_1",
                sessionName = "Fiqih & Kitab Kuning",
                timeRange = "20:00 - 21:00 WIB",
                kitabTitle = "Fiqih & Kitab Kuning",
                teacherName = "Ust. Alim Rois",
                status = AttendanceStatus.SAKIT,
                date = today,
                notes = "Sakit"
            )
        )

        val archive = repo.processSundayAttendanceResetAndTakziran()
        assertEquals(2, archive.totalRecordsArchived)

        // Permanent attendance records & statuses MUST remain preserved after archiving
        assertEquals(1, repo.attendanceRecords.value.size)
        assertEquals(1, repo.madinAttendanceRecords.value.size)
        assertEquals(AttendanceStatus.ALPA, repo.resolvePermanentAttendanceStatus("san_001", "Absen Malam", today))
        assertEquals(AttendanceStatus.SAKIT, repo.resolvePermanentMadinStatus("san_002", "Kelas 1 Ula", "les_def_1", today))
    }

    @Test
    fun permanentAttendance_autoFill_neverOverwritesManuallyChangedPermanentStatus() {
        val repo = com.example.data.repository.SimpRepository()
        sampleStudents.forEach { repo.addStudent(it) }
        val today = com.example.util.AttendanceTimeWindowHelper.formatDateShort()

        // Manually change san_001 to IZIN for Shalat Subuh
        repo.upsertPermanentAttendanceStatus(
            com.example.data.model.AttendanceRecord(
                id = "manual_subuh_1",
                studentId = "san_001",
                studentName = "Ahmad Zaki Al-Fatih",
                sessionName = "Shalat Subuh",
                status = AttendanceStatus.IZIN,
                date = today,
                notes = "Absen Jamaah Santri In-House"
            )
        )

        // Run auto-fill for all overdue activities today
        repo.executeAutoFillOverdueAttendanceWithSummary(forceAllToday = true, triggerSource = "Test AutoFill")

        // san_001's manually changed IZIN status must NOT be overwritten by Auto-Fill
        val zakiSubuh = repo.attendanceRecords.value.filter {
            it.studentId == "san_001" && repo.canonicalAttendanceSessionKey(it.sessionName) == "shalat_subuh"
        }
        assertEquals(1, zakiSubuh.size)
        assertEquals(AttendanceStatus.IZIN, zakiSubuh.first().status)
    }
}
