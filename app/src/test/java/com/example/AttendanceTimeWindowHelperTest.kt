package com.example

import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.Student
import com.example.data.model.UserRole
import com.example.data.repository.SimpRepository
import com.example.service.PrayerTimeScheduler
import com.example.util.ActivityTimeRange
import com.example.util.AttendanceTimeWindowHelper
import com.example.util.AttendanceWindowPhase
import com.example.util.AttendanceWindowSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AttendanceTimeWindowHelperTest {

    @Test
    fun durationClamping_enforcesMin15AndMax120Minutes() {
        assertEquals(15, AttendanceTimeWindowHelper.clampDurationMinutes(0))
        assertEquals(15, AttendanceTimeWindowHelper.clampDurationMinutes(10))
        assertEquals(60, AttendanceTimeWindowHelper.clampDurationMinutes(60))
        assertEquals(120, AttendanceTimeWindowHelper.clampDurationMinutes(120))
        assertEquals(120, AttendanceTimeWindowHelper.clampDurationMinutes(180))
        assertEquals(120, AttendanceWindowSettings(durationMinutes = 300).clampedDurationMinutes)
    }

    @Test
    fun evaluate_allowsDuringActivityAndWithin2HoursAfter_thenLocksAt121Minutes() {
        val schedule = AttendanceTimeWindowHelper.parseTimeRangeOrFallback("04:30 - 05:30 WIB")
        val settings = AttendanceWindowSettings(isEnabled = true, durationMinutes = 120, allowAdminOverride = false)

        // 04:15 -> belum dimulai
        val before = AttendanceTimeWindowHelper.evaluate(
            activityName = "Waktu 1 (Subuh)",
            schedule = schedule,
            settings = settings,
            nowMinutes = 4 * 60 + 15
        )
        assertFalse(before.canRecord)
        assertEquals(AttendanceWindowPhase.NOT_STARTED, before.phase)

        // 05:00 -> sedang berlangsung
        val inProgress = AttendanceTimeWindowHelper.evaluate(
            activityName = "Waktu 1 (Subuh)",
            schedule = schedule,
            settings = settings,
            nowMinutes = 5 * 60
        )
        assertTrue(inProgress.canRecord)
        assertEquals(AttendanceWindowPhase.OPEN_IN_PROGRESS, inProgress.phase)

        // 07:30 -> tepat 2 jam (120 menit) setelah selesai 05:30 (masih dibuka)
        val exactDeadline = AttendanceTimeWindowHelper.evaluate(
            activityName = "Waktu 1 (Subuh)",
            schedule = schedule,
            settings = settings,
            nowMinutes = 7 * 60 + 30
        )
        assertTrue(exactDeadline.canRecord)
        assertEquals(AttendanceWindowPhase.OPEN_GRACE_PERIOD, exactDeadline.phase)
        assertEquals(0, exactDeadline.minutesRemaining)

        // 07:31 -> lewat batas 2 jam (terkunci)
        val expired = AttendanceTimeWindowHelper.evaluate(
            activityName = "Waktu 1 (Subuh)",
            schedule = schedule,
            settings = settings,
            nowMinutes = 7 * 60 + 31
        )
        assertFalse(expired.canRecord)
        assertEquals(AttendanceWindowPhase.EXPIRED, expired.phase)
    }

    @Test
    fun evaluate_respectsCustomShorterDurationAndAdminOverride() {
        val schedule = ActivityTimeRange(startMinutes = 16 * 60, endMinutes = 17 * 60)
        val settings = AttendanceWindowSettings(isEnabled = true, durationMinutes = 60, allowAdminOverride = true)

        // 18:10 -> melewati batas 1 jam untuk pengurus biasa
        val officerResult = AttendanceTimeWindowHelper.evaluate(
            activityName = "Waktu 2 (Ashar)",
            schedule = schedule,
            settings = settings,
            userRole = UserRole.STUDENT_OFFICER,
            nowMinutes = 18 * 60 + 10
        )
        assertFalse(officerResult.canRecord)
        assertEquals(AttendanceWindowPhase.EXPIRED, officerResult.phase)

        // 18:10 -> Admin diizinkan karena allowAdminOverride = true
        val adminResult = AttendanceTimeWindowHelper.evaluate(
            activityName = "Waktu 2 (Ashar)",
            schedule = schedule,
            settings = settings,
            userRole = UserRole.ADMIN,
            nowMinutes = 18 * 60 + 10
        )
        assertTrue(adminResult.canRecord)
        assertEquals(AttendanceWindowPhase.ADMIN_OVERRIDE, adminResult.phase)
    }

    @Test
    fun evaluate_handlesDisabledWindowAndPastOrFutureDates() {
        val schedule = AttendanceTimeWindowHelper.resolveNightAttendanceSchedule() // 21:00 - 22:00
        val disabled = AttendanceTimeWindowHelper.evaluate(
            activityName = "Absen Malam",
            schedule = schedule,
            settings = AttendanceWindowSettings(isEnabled = false, durationMinutes = 60),
            nowMinutes = 10 * 60,
            dayOffsetFromToday = -1
        )
        assertTrue(disabled.canRecord)
        assertEquals(AttendanceWindowPhase.DISABLED, disabled.phase)

        val pastLocked = AttendanceTimeWindowHelper.evaluate(
            activityName = "Absen Malam",
            schedule = schedule,
            settings = AttendanceWindowSettings(isEnabled = true, durationMinutes = 120),
            nowMinutes = 22 * 60 + 30,
            dayOffsetFromToday = -1
        )
        assertFalse(pastLocked.canRecord)
        assertEquals(AttendanceWindowPhase.EXPIRED, pastLocked.phase)
    }

    @Test
    fun isSameDate_matchesEnglishAndIndonesianMonthAbbreviations() {
        assertTrue(AttendanceTimeWindowHelper.isSameDate("23 Oct 2026", "23 Okt 2026"))
        assertTrue(AttendanceTimeWindowHelper.isSameDate("05 May 2026", "05 Mei 2026"))
        assertTrue(AttendanceTimeWindowHelper.isSameDate("17 Aug 2026", "17 Agu 2026"))
        assertTrue(AttendanceTimeWindowHelper.isSameDate("12 Dec 2026", "12 Des 2026"))
        assertFalse(AttendanceTimeWindowHelper.isSameDate("22 Nov 2026", "23 Nov 2026"))
    }

    @Test
    fun findBestInitialIndex_selectsCurrentlyOpenOrGracePeriodSession() {
        val schedules = listOf(
            AttendanceTimeWindowHelper.resolveJamaahSchedule("Shalat Subuh"),   // 03:45 - 04:15
            AttendanceTimeWindowHelper.resolveJamaahSchedule("Shalat Dzuhur"),  // 12:00 - 12:30
            AttendanceTimeWindowHelper.resolveJamaahSchedule("Shalat Ashar"),   // 15:45 - 16:15
            AttendanceTimeWindowHelper.resolveJamaahSchedule("Shalat Maghrib")  // 17:45 - 18:15
        )
        val settings = AttendanceWindowSettings(isEnabled = true, durationMinutes = 120, allowAdminOverride = true)

        // Pukul 13:15 WIB -> dalam masa tenggang Shalat Dzuhur (index 1), bukan Subuh (index 0)
        assertEquals(
            1,
            AttendanceTimeWindowHelper.findBestInitialIndex(
                schedules = schedules,
                settings = settings,
                userRole = UserRole.ADMIN,
                nowMinutes = 13 * 60 + 15
            )
        )

        // Pukul 15:55 WIB -> Shalat Ashar berlangsung (index 2)
        assertEquals(
            2,
            AttendanceTimeWindowHelper.findBestInitialIndex(
                schedules = schedules,
                settings = settings,
                userRole = UserRole.STUDENT_OFFICER,
                nowMinutes = 15 * 60 + 55
            )
        )
    }

    @Test
    fun defaultPrayerAndJamaahSchedules_matchPesantrenSchedule() {
        val expectedTimes = mapOf(
            "Subuh" to "03:45",
            "Dzuhur" to "12:00",
            "Ashar" to "15:45",
            "Maghrib" to "17:45",
            "Isya'" to "19:50"
        )
        assertEquals(expectedTimes.size, PrayerTimeScheduler.defaultPrayerTimes.size)
        PrayerTimeScheduler.defaultPrayerTimes.forEach { prayer ->
            assertEquals(expectedTimes[prayer.prayerName], prayer.time)
        }

        assertEquals(ActivityTimeRange(3 * 60 + 45, 4 * 60 + 15), AttendanceTimeWindowHelper.resolveJamaahSchedule("Shalat Subuh"))
        assertEquals(ActivityTimeRange(12 * 60, 12 * 60 + 30), AttendanceTimeWindowHelper.resolveJamaahSchedule("Shalat Dzuhur"))
        assertEquals(ActivityTimeRange(15 * 60 + 45, 16 * 60 + 15), AttendanceTimeWindowHelper.resolveJamaahSchedule("Shalat Ashar"))
        assertEquals(ActivityTimeRange(17 * 60 + 45, 18 * 60 + 15), AttendanceTimeWindowHelper.resolveJamaahSchedule("Shalat Maghrib"))
        assertEquals(ActivityTimeRange(19 * 60 + 50, 20 * 60 + 20), AttendanceTimeWindowHelper.resolveJamaahSchedule("Shalat Isya'"))
    }

    @Test
    fun ensureTodayDefaultHadirAttendance_fillsAllTodayActivitiesAndNeverOverwritesOfficerRecord() {
        val repo = SimpRepository()
        val testStudent = Student(
            id = "st_auto_hadir_test_1",
            nis = "2026.999",
            nisn = "0099999991",
            fullName = "Santri Uji Otomatis Hadir",
            nickName = "Uji",
            gender = com.example.data.model.Gender.PUTRA,
            birthPlaceDate = "Semarang, 10 Jan 2010",
            address = "Tengaran, Semarang",
            className = "Kelas 1 Ula",
            roomName = "Asrama Al-Falah 01",
            halaqahGroup = "Halaqah Tahfidz",
            guardianId = "g_test_1",
            guardianName = "Bapak Uji",
            guardianPhone = "0812-0000-0001",
            guardianRelation = "Ayah Kandung",
            entryYear = "2026"
        )
        repo.addStudent(testStudent)
        val todayStr = AttendanceTimeWindowHelper.formatDateShort()

        // Pastikan seluruh 14 kegiatan hari ini (10 Jamaah/Kegiatan/Malam + 4 Madin) otomatis terisi HADIR
        val todayDailyRecords = repo.attendanceRecords.value.filter {
            it.studentId == testStudent.id && AttendanceTimeWindowHelper.isSameDate(it.date, todayStr)
        }
        val todayMadinRecords = repo.madinAttendanceRecords.value.filter {
            it.studentId == testStudent.id && AttendanceTimeWindowHelper.isSameDate(it.date, todayStr)
        }
        assertEquals(10, todayDailyRecords.size)
        assertEquals(4, todayMadinRecords.size)
        assertTrue(todayDailyRecords.all { it.status == AttendanceStatus.HADIR })
        assertTrue(todayMadinRecords.all { it.status == AttendanceStatus.HADIR })

        // Pemanggilan ulang ensureTodayDefaultHadirAttendance bersifat idempoten (tidak menduplikasi)
        val secondRunFilled = repo.ensureTodayDefaultHadirAttendance("Unit Test Idempoten")
        assertEquals(0, secondRunFilled)

        // Pastikan Shalat Dzuhur, Absen Malam, dan Madin Waktu 1 otomatis terisi HADIR
        val dzuhurAuto = repo.attendanceRecords.value.find {
            it.studentId == testStudent.id &&
                AttendanceTimeWindowHelper.isSameDate(it.date, todayStr) &&
                SimpRepository.canonicalSessionKey(it.sessionName) == SimpRepository.canonicalSessionKey("Shalat Dzuhur")
        }
        assertNotNull(dzuhurAuto)
        assertEquals(AttendanceStatus.HADIR, dzuhurAuto?.status)
        assertTrue(AttendanceTimeWindowHelper.isAutoFillAttendanceNote(dzuhurAuto?.notes.orEmpty()))

        val madinAuto = repo.madinAttendanceRecords.value.find {
            it.studentId == testStudent.id &&
                AttendanceTimeWindowHelper.isSameDate(it.date, todayStr) &&
                it.sessionId == "ses_01"
        }
        assertNotNull(madinAuto)
        assertEquals(AttendanceStatus.HADIR, madinAuto?.status)
        assertTrue(AttendanceTimeWindowHelper.isAutoFillAttendanceNote(madinAuto?.notes.orEmpty()))

        // Pengurus mengabsen Shalat Dzuhur -> ubah menjadi IZIN
        repo.upsertPermanentAttendanceStatus(
            AttendanceRecord(
                id = repo.buildPermanentAttendanceId(testStudent.id, "Shalat Dzuhur", todayStr),
                studentId = testStudent.id,
                studentName = testStudent.fullName,
                sessionName = "Shalat Dzuhur",
                status = AttendanceStatus.IZIN,
                date = todayStr,
                notes = "Diabsen Pengurus • Shalat Dzuhur"
            )
        )

        // Jalankan kembali ensureTodayDefaultHadirAttendance -> TIDAK boleh menimpa status IZIN pengurus
        repo.ensureTodayDefaultHadirAttendance("Unit Test Re-Run")

        val dzuhurAfter = repo.attendanceRecords.value.find {
            it.studentId == testStudent.id &&
                AttendanceTimeWindowHelper.isSameDate(it.date, todayStr) &&
                SimpRepository.canonicalSessionKey(it.sessionName) == SimpRepository.canonicalSessionKey("Shalat Dzuhur")
        }
        assertNotNull(dzuhurAfter)
        assertEquals(AttendanceStatus.IZIN, dzuhurAfter?.status)
        assertFalse(AttendanceTimeWindowHelper.isAutoFillAttendanceNote(dzuhurAfter?.notes.orEmpty()))
    }

    @Test
    fun repository_updateAttendanceWindowSettings_clampsToTwoHoursMax() {
        val repo = SimpRepository.getInstance()
        val previous = repo.attendanceWindowSettings.value
        try {
            repo.updateAttendanceWindowSettings(
                isEnabled = true,
                durationMinutes = 240,
                allowAdminOverride = true
            )
            val updated = repo.attendanceWindowSettings.value
            assertTrue(updated.isEnabled)
            assertEquals(120, updated.clampedDurationMinutes)
            assertTrue(updated.allowAdminOverride)
        } finally {
            repo.updateAttendanceWindowSettings(
                isEnabled = previous.isEnabled,
                durationMinutes = previous.clampedDurationMinutes,
                allowAdminOverride = previous.allowAdminOverride
            )
        }
    }
}
