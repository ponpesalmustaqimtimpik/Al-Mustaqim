package com.example

import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.Gender
import com.example.data.model.InstitutionSettings
import com.example.data.model.MadinAttendanceRecord
import com.example.data.model.MadinClass
import com.example.data.model.SchoolAttendanceRecord
import com.example.data.model.Student
import com.example.util.AttendanceClassRecapExporter
import com.example.util.PdfReportGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.charset.StandardCharsets

class MonthlyClassAttendanceExportTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun makeStudent(
        id: String,
        nis: String,
        name: String,
        className: String,
        classId: String,
        roomName: String = "Kamar 01"
    ) = Student(
        id = id,
        nis = nis,
        nisn = "000$id",
        fullName = name,
        nickName = name.substringBefore(" "),
        gender = Gender.PUTRA,
        birthPlaceDate = "Semarang, 01 Jan 2010",
        address = "Susukan",
        className = className,
        roomName = roomName,
        halaqahGroup = "Halaqah 1",
        guardianId = "g_$id",
        guardianName = "Wali $name",
        guardianPhone = "08123456789",
        guardianRelation = "Ayah",
        entryYear = "2024",
        classId = classId
    )

    private val classes = listOf(
        MadinClass("cls_01", "Kelas 1 Ula", "Ruang 1", 20),
        MadinClass("cls_02", "Kelas 2 Wustho", "Ruang 2", 20)
    )

    @Test
    fun buildSnapshot_computesWeeklyRatesAndFiltersBySingleClassAccurately() {
        val students = listOf(
            makeStudent("s1", "1001", "Ahmad Fauzi", "Kelas 1 Ula", "cls_01"),
            makeStudent("s2", "1002", "Budi Santoso, S.Pd", "Kelas 2 Wustho", "cls_02")
        )
        val dailyRecords = listOf(
            // Week 1 (day 02): s1 Hadir Shalat Subuh
            AttendanceRecord("a1", "s1", "Ahmad Fauzi", "Shalat Subuh", AttendanceStatus.HADIR, "02 Des 2026"),
            // Week 2 (day 10): s1 Alpa Shalat Maghrib
            AttendanceRecord("a2", "s1", "Ahmad Fauzi", "Shalat Maghrib", AttendanceStatus.ALPA, "10 Des 2026"),
            // Week 1 (day 03): s2 Terlambat Shalat Subuh (counted present)
            AttendanceRecord("a3", "s2", "Budi Santoso, S.Pd", "Shalat Subuh", AttendanceStatus.TERLAMBAT, "2026-12-03")
        )
        val madinRecords = listOf(
            // Week 3 (day 16): s1 Izin Madin
            MadinAttendanceRecord(
                id = "m1",
                studentId = "s1",
                studentName = "Ahmad Fauzi",
                className = "Kelas 1 Ula",
                sessionId = "ses_1",
                sessionName = "Ba'da Ashar",
                timeRange = "15:30 - 16:30",
                kitabTitle = "Fiqih",
                teacherName = "Ust. Hasan",
                status = AttendanceStatus.IZIN,
                date = "16 Des 2026"
            ),
            // Week 4 (day 25): s2 Hadir Madin
            MadinAttendanceRecord(
                id = "m2",
                studentId = "s2",
                studentName = "Budi Santoso, S.Pd",
                className = "Kelas 2 Wustho",
                sessionId = "ses_2",
                sessionName = "Ba'da Maghrib",
                timeRange = "18:15 - 19:15",
                kitabTitle = "Nahwu",
                teacherName = "Ust. Ali",
                status = AttendanceStatus.HADIR,
                date = "25 Des 2026"
            )
        )
        val schoolRecords = listOf(
            // Week 4 (day 24): s1 Sakit Sekolah
            SchoolAttendanceRecord(
                id = "sc1",
                studentId = "s1",
                studentName = "Ahmad Fauzi",
                className = "Kelas 1 Ula",
                subjectName = "Bahasa Arab",
                periodName = "Jam 1",
                teacherName = "Ust. Ahmad",
                status = AttendanceStatus.SAKIT,
                date = "24 Des 2026"
            )
        )

        val allSnapshot = AttendanceClassRecapExporter.buildSnapshot(
            monthLabel = "Desember 2026",
            students = students,
            madinClasses = classes,
            attendanceRecords = dailyRecords,
            madinAttendanceRecords = madinRecords,
            schoolAttendanceRecords = schoolRecords,
            selectedClassFilter = "Semua Kelas"
        )

        assertEquals("Semua Kelas", allSnapshot.selectedClassScope)
        assertEquals(2, allSnapshot.totalStudents)
        assertEquals(2, allSnapshot.classSummaries.size)

        val ulaSummary = allSnapshot.classSummaries.first { it.className == "Kelas 1 Ula" }
        assertEquals(1, ulaSummary.hadirCount)
        assertEquals(1, ulaSummary.izinCount)
        assertEquals(1, ulaSummary.sakitCount)
        assertEquals(1, ulaSummary.alpaCount)
        assertEquals(100f, ulaSummary.week1Rate, 0.01f)
        assertEquals(0f, ulaSummary.week2Rate, 0.01f)
        assertEquals(0f, ulaSummary.week3Rate, 0.01f)
        assertEquals(0f, ulaSummary.week4Rate, 0.01f)

        val wusthoOnly = AttendanceClassRecapExporter.buildSnapshot(
            monthLabel = "Desember 2026",
            students = students,
            madinClasses = classes,
            attendanceRecords = dailyRecords,
            madinAttendanceRecords = madinRecords,
            schoolAttendanceRecords = schoolRecords,
            selectedClassFilter = "Kelas 2 Wustho"
        )

        assertEquals("Kelas 2 Wustho", wusthoOnly.selectedClassScope)
        assertEquals(1, wusthoOnly.classSummaries.size)
        assertEquals(1, wusthoOnly.studentRows.size)
        assertEquals("Budi Santoso, S.Pd", wusthoOnly.studentRows.first().fullName)
        assertEquals(1, wusthoOnly.studentRows.first().jamaahHadir)
        assertEquals(1, wusthoOnly.studentRows.first().madinKegiatanHadir)
        assertEquals(100, wusthoOnly.studentRows.first().attendancePercent)
    }

    @Test
    fun buildCsvContent_escapesCommasAndQuotesWithUtf8Bom() {
        val students = listOf(
            makeStudent("s1", "1001", "Ahmad \"Al-Hafidz\", Jr", "Kelas 1 Ula", "cls_01")
        )
        val records = listOf(
            AttendanceRecord("a1", "s1", "Ahmad \"Al-Hafidz\", Jr", "Shalat Subuh", AttendanceStatus.HADIR, "05 Des 2026")
        )

        val snapshot = AttendanceClassRecapExporter.buildSnapshot(
            monthLabel = "Desember 2026",
            students = students,
            madinClasses = classes,
            attendanceRecords = records,
            selectedClassFilter = "Kelas 1 Ula"
        )

        val csv = AttendanceClassRecapExporter.buildMonthlyClassAttendanceCsvContent(
            snapshot = snapshot,
            institution = InstitutionSettings(institutionName = "PP Al-Mustaqim, Timpik"),
            officerName = "Ustadz Ridwan",
            printedAtLabel = "01 Des 2026 10:00"
        )

        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("\"PP Al-Mustaqim, Timpik\""))
        assertTrue(csv.contains("\"Ahmad \"\"Al-Hafidz\"\", Jr\""))
        assertTrue(csv.contains("BAGIAN I: REKAPITULASI PRESENSI PER KELAS"))
        assertTrue(csv.contains("BAGIAN II: RINCIAN KEHADIRAN SANTRI PER KELAS"))
        assertFalse(csv.contains("Kelas 2 Wustho"))
    }

    @Test
    fun writeCsvAndStageForSharing_producesNonEmptyCsvInSharedCache() {
        val exportDir = tempFolder.newFolder("exports")
        val cacheDir = tempFolder.newFolder("cache")
        val file = AttendanceClassRecapExporter.writeCsvContentToFile(
            targetDir = exportDir,
            fileName = "Rekap Absensi Kelas 1 Ula.csv",
            csvContent = "\uFEFFNo,Kelas,Nama\n1,Kelas 1 Ula,Ahmad\n"
        )

        assertNotNull(file)
        assertTrue(file!!.exists())
        assertTrue(file.name.endsWith(".csv"))
        val readBack = file.readText(StandardCharsets.UTF_8)
        assertTrue(readBack.contains("Kelas 1 Ula"))

        val staged = PdfReportGenerator.stageGenericFileForSharing(file, cacheDir, "csv")
        assertNotNull(staged)
        assertTrue(staged!!.exists())
        assertTrue(staged.name.endsWith(".csv"))
        assertEquals(file.length(), staged.length())
    }
}
