package com.example

import com.example.data.model.*
import com.example.data.repository.SimpRepository
import com.example.data.repository.reconcileCollectionSnapshot
import com.example.data.repository.shouldApplyLatestFullSnapshot
import com.example.util.DatabaseBackup
import com.example.util.ImtihanAttendanceBreakdown
import com.example.util.ImtihanManualOverride
import com.example.util.ImtihanReportPdfGenerator
import com.example.util.ImtihanSubjectRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImtihanReportAndLatestSyncTest {

    private fun sampleStudent(
        id: String,
        nis: String,
        name: String,
        classId: String = "cls_01",
        className: String = "Kelas 1 Ula"
    ) = Student(
        id = id,
        nis = nis,
        nisn = "009$nis",
        fullName = name,
        nickName = name.substringBefore(" "),
        gender = Gender.PUTRA,
        birthPlaceDate = "Semarang, 01 Jan 2012",
        address = "Timpik, Susukan",
        classId = classId,
        className = className,
        roomName = "Kamar Abu Bakar",
        halaqahGroup = "Halaqah 1",
        guardianId = "grd_$id",
        guardianName = "Wali $name",
        guardianPhone = "081234567890",
        guardianRelation = "Ayah",
        entryYear = "2026"
    )

    // =========================================================================
    // 1. RAPOR IMTIHAN SUMMARY, PREDIKAT & PERINGKAT KELAS
    // =========================================================================

    @Test
    fun computeClassImtihanRankings_calculatesExactWeightsPredicatesAndTieSafeRanks() {
        val s1 = sampleStudent("st_a", "101", "Ahmad Zaki")
        val s2 = sampleStudent("st_b", "102", "Budi Santoso")
        val s3 = sampleStudent("st_c", "103", "Cahyo Nugroho")
        val s4 = sampleStudent("st_d", "104", "Dafa Belum Dinilai")

        val kitabs = listOf(
            MasterKitab("ktb_1", "Mabadi' Fiqih Juz 1", "Umar Abdul Jabbar", "Fiqih", "Kelas 1 Ula"),
            MasterKitab("ktb_2", "Akhlaq Lil Banin 1", "Umar Baradja", "Akhlak", "Kelas 1 Ula"),
            MasterKitab("ktb_3", "Aqidatul Awam", "Ahmad Al-Marzuqi", "Tauhid", "Kelas 1 Ula")
        )
        val classConfigs = listOf(
            MadinClassConfig(
                id = "cls_01",
                className = "Kelas 1 Ula",
                room = "Ruang 1",
                waliKelasName = "Ust. M. Syafi'i",
                session1Kitab = "Mabadi' Fiqih Juz 1",
                session1Teacher = "Ust. M. Syafi'i",
                session2Kitab = "Akhlaq Lil Banin 1",
                session2Teacher = "Ust. M. Syafi'i",
                session4Kitab = "Aqidatul Awam",
                session4Teacher = "Ust. M. Syafi'i"
            )
        )

        val scores = listOf(
            // s1: (90*0.4 + 95*0.6)=93, (85*0.4 + 90*0.6)=88 -> avg 90.5 (Mumtaz)
            MadinScoreRecord("m1", "st_a", s1.fullName, s1.nis, "cls_01", "Kelas 1 Ula", "ktb_1", "Mabadi' Fiqih Juz 1", "Fiqih", dailyScore = 90, examScore = 95),
            MadinScoreRecord("m2", "st_a", s1.fullName, s1.nis, "cls_01", "Kelas 1 Ula", "ktb_2", "Akhlaq Lil Banin 1", "Akhlak", dailyScore = 85, examScore = 90),
            // s2: identical scores as s1 -> tie Rank #1
            MadinScoreRecord("m3", "st_b", s2.fullName, s2.nis, "cls_01", "Kelas 1 Ula", "ktb_1", "Mabadi' Fiqih Juz 1", "Fiqih", dailyScore = 90, examScore = 95),
            MadinScoreRecord("m4", "st_b", s2.fullName, s2.nis, "cls_01", "Kelas 1 Ula", "ktb_2", "Akhlaq Lil Banin 1", "Akhlak", dailyScore = 85, examScore = 90),
            // s3: lower score (70*0.4 + 75*0.6)=73 -> Rank #3
            MadinScoreRecord("m5", "st_c", s3.fullName, s3.nis, "cls_01", "Kelas 1 Ula", "ktb_1", "Mabadi' Fiqih Juz 1", "Fiqih", dailyScore = 70, examScore = 75)
        )

        val ranked = ImtihanReportPdfGenerator.computeClassImtihanRankings(
            classStudents = listOf(s1, s2, s3, s4),
            allMadinScores = scores,
            masterKitabs = kitabs,
            madinClassConfigs = classConfigs,
            imtihanSchedule = "Senin – Jumat, 7 – 11 Desember 2026"
        )

        assertEquals(4, ranked.size)
        val byId = ranked.associateBy { it.student.id }

        // s1 & s2 tie for rank 1
        assertEquals(1, byId["st_a"]!!.rankInClass)
        assertEquals(1, byId["st_b"]!!.rankInClass)
        assertEquals(3, byId["st_c"]!!.rankInClass)
        assertEquals(0, byId["st_d"]!!.rankInClass)

        val aSummary = byId["st_a"]!!
        assertEquals(2, aSummary.scoredSubjectCount)
        assertEquals(3, aSummary.rows.size) // 2 scored + 1 unscored curriculum kitab
        assertEquals(181, aSummary.totalScore)
        assertEquals(90.5, aSummary.averageScore, 0.01)
        assertEquals("Mumtaz (A)", aSummary.overallPredikat)
        assertEquals("Ust. M. Syafi'i", aSummary.waliKelas)

        // Kitab yang belum dinilai tidak boleh diisi angka palsu
        val unscoredRow = aSummary.rows.first { it.kitabTitle == "Aqidatul Awam" }
        assertNull(unscoredRow.dailyScore)
        assertNull(unscoredRow.examScore)
        assertNull(unscoredRow.finalScore)
        assertEquals("Belum Dinilai", unscoredRow.predikat)

        // Santri tanpa nilai sama sekali tetap tampil dengan 0 mapel dinilai
        val dSummary = byId["st_d"]!!
        assertEquals(0, dSummary.scoredSubjectCount)
        assertEquals("PROSES PENILAIAN", dSummary.decisionLabel)
    }

    @Test
    fun buildStudentImtihanSummary_separatesAutomaticJamaahAndMadinAttendanceAndAppliesManualOverrides() {
        val s1 = sampleStudent("st_a", "101", "Ahmad Zaki")
        val s2 = sampleStudent("st_b", "102", "Budi Santoso")

        val jamaahRecords = listOf(
            AttendanceRecord("j1", "st_a", s1.fullName, "Subuh", AttendanceStatus.HADIR, "2026-12-01", ""),
            AttendanceRecord("j2", "st_a", s1.fullName, "Dzuhur", AttendanceStatus.TERLAMBAT, "2026-12-01", ""),
            AttendanceRecord("j3", "st_a", s1.fullName, "Ashar", AttendanceStatus.ALPA, "2026-12-01", ""),
            AttendanceRecord("j4", "st_b", s2.fullName, "Subuh", AttendanceStatus.HADIR, "2026-12-01", "")
        )
        val madinRecords = listOf(
            MadinAttendanceRecord("m1", "st_a", s1.fullName, "Kelas 1 Ula", "s1", "Ashar", "16:00", "Fiqih", "Ust", AttendanceStatus.HADIR, "2026-12-01", ""),
            MadinAttendanceRecord("m2", "st_a", s1.fullName, "Kelas 1 Ula", "s2", "Isya", "19:30", "Akhlak", "Ust", AttendanceStatus.SAKIT, "2026-12-01", ""),
            MadinAttendanceRecord("m3", "st_a", s1.fullName, "Kelas 1 Ula", "s3", "Subuh", "05:30", "Nahwu", "Ust", AttendanceStatus.IZIN, "2026-12-02", ""),
            MadinAttendanceRecord("m4", "st_a", s1.fullName, "Kelas 1 Ula", "s4", "Ashar", "16:00", "Fiqih", "Ust", AttendanceStatus.HADIR, "2026-12-02", "")
        )
        val existingScores = listOf(
            MadinScoreRecord("sc_b", "st_b", s2.fullName, s2.nis, "cls_01", "Kelas 1 Ula", "ktb_1", "Fiqih", "Fiqih", dailyScore = 80, examScore = 80)
        )

        val autoSummary = ImtihanReportPdfGenerator.buildStudentImtihanSummary(
            student = s1,
            allStudents = listOf(s1, s2),
            allMadinScores = existingScores,
            attendanceRecords = jamaahRecords,
            madinAttendanceRecords = madinRecords
        )
        assertEquals(2, autoSummary.attendance.jamaah.hadir)
        assertEquals(1, autoSummary.attendance.jamaah.alpa)
        assertEquals(67, autoSummary.attendance.jamaah.presentPercent)
        assertEquals(2, autoSummary.attendance.madin.hadir)
        assertEquals(1, autoSummary.attendance.madin.sakit)
        assertEquals(1, autoSummary.attendance.madin.izin)
        assertEquals(50, autoSummary.attendance.madin.presentPercent)

        // Manual override: nilai manual membuat rata-rata 92.0 -> naik ke peringkat #1 mengalahkan Budi (80.0)
        val manual = ImtihanManualOverride(
            semester = "Semester Genap",
            academicYear = "2026/2027",
            waliKelas = "Ust. Hasan Basri",
            teacherNote = "Ananda tekun muthola'ah.",
            customRows = listOf(
                ImtihanSubjectRow(1, "Fiqih", "Safinatun Najah", "Ust. Hasan", 90, 95, null, "", ""),
                ImtihanSubjectRow(2, "Nahwu", "Jurumiyah", "Ust. Hasan", 90, 92, null, "", "")
            ),
            jamaahAttendance = ImtihanAttendanceBreakdown(hadir = 10, sakit = 0, izin = 0, alpa = 0)
        )
        val manualSummary = ImtihanReportPdfGenerator.buildStudentImtihanSummary(
            student = s1,
            allStudents = listOf(s1, s2),
            allMadinScores = existingScores,
            attendanceRecords = jamaahRecords,
            madinAttendanceRecords = madinRecords,
            manualOverride = manual
        )
        assertEquals(2, manualSummary.scoredSubjectCount)
        assertEquals(93, manualSummary.rows[0].finalScore)
        assertEquals(91, manualSummary.rows[1].finalScore)
        assertEquals(92.0, manualSummary.averageScore, 0.01)
        assertEquals("Mumtaz (A)", manualSummary.overallPredikat)
        assertEquals(1, manualSummary.rankInClass)
        assertEquals("Semester Genap", manualSummary.semester)
        assertEquals("Ust. Hasan Basri", manualSummary.waliKelas)
        assertEquals("Ananda tekun muthola'ah.", manualSummary.teacherNote)
        assertEquals(100, manualSummary.attendance.jamaah.presentPercent)
        assertEquals(50, manualSummary.attendance.madin.presentPercent)
    }

    @Test
    fun userRole_canCreateAndManageRapor_isRestrictedToAdminPesantrenOnly() {
        assertTrue(UserRole.ADMIN.canCreateAndManageRapor)

        assertFalse(UserRole.SUPER_ADMIN.canCreateAndManageRapor)
        assertFalse(UserRole.TEACHER.canCreateAndManageRapor)
        assertFalse(UserRole.TREASURER.canCreateAndManageRapor)
        assertFalse(UserRole.GUARDIAN.canCreateAndManageRapor)
        assertFalse(UserRole.STUDENT.canCreateAndManageRapor)
        assertFalse(UserRole.DIRECTOR.canCreateAndManageRapor)
        assertFalse(UserRole.STUDENT_OFFICER.canCreateAndManageRapor)
    }

    // =========================================================================
    // 2. SINKRONISASI KESELURUHAN DATA TERAKHIR (TIDAK GABUNGAN)
    // =========================================================================

    @Test
    fun reconcileCollectionSnapshot_usesOnlyLatestCompleteDataset_neverCombinesOldLocal() {
        val oldLocal = listOf(
            sampleStudent("st_old_1", "001", "Santri Lama 1"),
            sampleStudent("st_old_2", "002", "Santri Lama 2"),
            sampleStudent("st_shared", "003", "Santri Versi Lama")
        )
        val latestRemote = listOf(
            sampleStudent("st_shared", "003", "Santri Versi Terakhir"),
            sampleStudent("st_new_1", "004", "Santri Baru Terakhir")
        )

        val result = reconcileCollectionSnapshot(
            localItems = oldLocal,
            remoteItems = latestRemote,
            unsyncedLocalIds = setOf("st_old_2"),
            isAuthoritativeFullSnapshot = false,
            idSelector = { it.id }
        )

        val ids = result.map { it.id }.toSet()
        assertEquals(setOf("st_shared", "st_new_1"), ids)
        assertFalse("Data lokal lama tidak boleh digabungkan", "st_old_1" in ids)
        assertFalse("Data lokal lama tidak boleh digabungkan meski unsynced", "st_old_2" in ids)
        assertEquals("Santri Versi Terakhir", result.first { it.id == "st_shared" }.fullName)
    }

    @Test
    fun reconcileCollectionSnapshot_keepsLocalOnlyOnEmptyNonAuthoritativeCache() {
        val local = listOf(sampleStudent("st_1", "001", "Santri Lokal"))
        val emptyCacheResult = reconcileCollectionSnapshot(
            localItems = local,
            remoteItems = emptyList(),
            isAuthoritativeFullSnapshot = false,
            idSelector = { it.id }
        )
        assertEquals(1, emptyCacheResult.size)

        val authoritativeEmptyResult = reconcileCollectionSnapshot(
            localItems = local,
            remoteItems = emptyList(),
            isAuthoritativeFullSnapshot = true,
            idSelector = { it.id }
        )
        assertTrue(authoritativeEmptyResult.isEmpty())
    }

    @Test
    fun shouldApplyLatestFullSnapshot_onlyAcceptsNewerTimestamps() {
        assertTrue(shouldApplyLatestFullSnapshot(incomingUpdatedAt = 1_000L, lastAppliedUpdatedAt = 0L))
        assertTrue(shouldApplyLatestFullSnapshot(incomingUpdatedAt = 2_000L, lastAppliedUpdatedAt = 1_000L))
        assertFalse(shouldApplyLatestFullSnapshot(incomingUpdatedAt = 1_000L, lastAppliedUpdatedAt = 1_000L))
        assertFalse(shouldApplyLatestFullSnapshot(incomingUpdatedAt = 500L, lastAppliedUpdatedAt = 1_000L))
        assertFalse(shouldApplyLatestFullSnapshot(incomingUpdatedAt = 0L, lastAppliedUpdatedAt = 1_000L))
    }

    @Test
    fun restoreFromBackup_replacesAttendanceAndStudentsCompletelyWithoutMergingOldLocal() {
        val repo = SimpRepository.getInstance()
        val originalBackup = repo.getFullDatabaseSnapshot()
        try {
            val oldSnapshot = DatabaseBackup(
                santri = listOf(sampleStudent("st_old", "901", "Santri Lama")),
                attendanceRecords = listOf(
                    AttendanceRecord(
                        id = "att_old",
                        studentId = "st_old",
                        studentName = "Santri Lama",
                        sessionName = "Jamaah Subuh",
                        status = AttendanceStatus.HADIR,
                        date = "2026-12-01",
                        notes = ""
                    )
                ),
                madinAttendanceRecords = listOf(
                    MadinAttendanceRecord(
                        id = "mda_old",
                        studentId = "st_old",
                        studentName = "Santri Lama",
                        className = "Kelas 1 Ula",
                        sessionId = "ses_01",
                        sessionName = "Ashar",
                        timeRange = "16:00",
                        kitabTitle = "Fiqih",
                        teacherName = "Ust",
                        status = AttendanceStatus.HADIR,
                        date = "2026-12-01",
                        notes = ""
                    )
                ),
                snapshotVersion = 2,
                timestamp = 10_000L
            )
            repo.restoreFromBackup(oldSnapshot, logRestore = false)
            assertEquals(listOf("st_old"), repo.students.value.map { it.id })
            assertEquals(listOf("att_old"), repo.attendanceRecords.value.map { it.id })
            assertEquals(listOf("mda_old"), repo.madinAttendanceRecords.value.map { it.id })

            // Terapkan keseluruhan data terakhir -> harus MENGGANTIKAN, bukan menggabungkan!
            val latestSnapshot = DatabaseBackup(
                santri = listOf(sampleStudent("st_latest", "902", "Santri Terakhir")),
                attendanceRecords = listOf(
                    AttendanceRecord(
                        id = "att_latest",
                        studentId = "st_latest",
                        studentName = "Santri Terakhir",
                        sessionName = "Jamaah Maghrib",
                        status = AttendanceStatus.IZIN,
                        date = "2026-12-02",
                        notes = ""
                    )
                ),
                madinAttendanceRecords = listOf(
                    MadinAttendanceRecord(
                        id = "mda_latest",
                        studentId = "st_latest",
                        studentName = "Santri Terakhir",
                        className = "Kelas 1 Ula",
                        sessionId = "ses_02",
                        sessionName = "Isya",
                        timeRange = "19:30",
                        kitabTitle = "Akhlak",
                        teacherName = "Ust",
                        status = AttendanceStatus.SAKIT,
                        date = "2026-12-02",
                        notes = ""
                    )
                ),
                snapshotVersion = 2,
                timestamp = 20_000L
            )
            repo.restoreFromBackup(latestSnapshot, logRestore = false)

            assertEquals(listOf("st_latest"), repo.students.value.map { it.id })
            assertEquals(listOf("att_latest"), repo.attendanceRecords.value.map { it.id })
            assertEquals(listOf("mda_latest"), repo.madinAttendanceRecords.value.map { it.id })
        } finally {
            repo.restoreFromBackup(originalBackup, logRestore = false)
        }
    }
}
