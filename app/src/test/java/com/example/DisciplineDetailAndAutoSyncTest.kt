package com.example

import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.DisciplineActivityCategories
import com.example.data.model.DormPiketAssignment
import com.example.data.model.Gender
import com.example.data.model.MadinAttendanceRecord
import com.example.data.model.PiketAreaCategory
import com.example.data.model.PiketBuildingFloor
import com.example.data.model.SchoolAttendanceRecord
import com.example.data.model.Student
import com.example.data.model.TakziranSanctionStatus
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.DisciplineLeaveRepository
import com.example.data.repository.SimpRepository
import com.example.ui.components.WaMessageTemplateStore
import com.example.ui.components.WaNotificationCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit test verifikasi modul Takziran & Kedisiplinan Santri:
 * - Pencatatan otomatis dari presensi Alfa / Terlambat (Jamaah, Madin, Sekolah, Absen Malam) & Piket
 * - Pengabaian catatan Auto-Fill / Otomatis Hadir agar tidak memicu takziran
 * - Deduplikasi ID deterministik (studentId_date_sessionId) saat edit ulang sesi yang sama
 * - Penghapusan otomatis takzir belum selesai jika absensi dikoreksi ke Hadir/Izin/Sakit
 * - Verifikasi "Tandai Takzir Selesai" (completedAt, verifiedBy, sinkronisasi ke _disciplineRecords)
 * - Agregasi rekap jumlah ketidakhadiran per kegiatan (menyembunyikan 0 & mengurangi tanggungan saat Selesai)
 * - Format pesan WA Pembinaan Wali & Rekap PDF serta konstanta koleksi pesantren_data/al_mustaqim/discipline_records
 */
class DisciplineDetailAndAutoSyncTest {

    private val santri = Student(
        id = "san_test_disc_1",
        nis = "2026101",
        nisn = "0099887766",
        fullName = "Muhammad Zidan Al-Farisi",
        nickName = "Zidan",
        gender = Gender.PUTRA,
        birthPlaceDate = "Semarang, 10 Mei 2011",
        address = "Timpik, Semarang",
        className = "Kelas Ula A",
        roomName = "Kamar Abu Bakar 01",
        halaqahGroup = "Halaqah A",
        guardianId = "grd_test_1",
        guardianName = "H. Ahmad Fauzi",
        guardianPhone = "081234567899",
        guardianRelation = "Ayah",
        entryYear = "2026"
    )

    private val pengurusKeamanan = UserProfile(
        id = "usr_keamanan_1",
        email = "keamanan@almustaqim.id",
        name = "Ust. Hasan Keamanan",
        phone = "081111222333",
        role = UserRole.STUDENT_OFFICER
    )

    private val adminVerifier = UserProfile(
        id = "usr_admin_verif",
        email = "admin@almustaqim.id",
        name = "Usth. Nova Admin",
        phone = "081111222444",
        role = UserRole.ADMIN
    )

    private fun createConfiguredRepo(): SimpRepository {
        val repo = SimpRepository()
        repo._students.value = listOf(santri)
        repo.activateAuthenticatedSessionUser(pengurusKeamanan)
        return repo
    }

    @Test
    fun attendanceAlpaAndLateAcrossModulesAutoCreateDetailedDisciplineRecordsAndSkipAutoFill() {
        val repo = createConfiguredRepo()

        // 1. Jamaah 5 Waktu (ALPA)
        repo.attendanceRepository.upsertPermanentAttendanceStatus(
            AttendanceRecord(
                id = "att_subuh_1",
                studentId = santri.id,
                studentName = santri.fullName,
                sessionName = "Shalat Subuh",
                status = AttendanceStatus.ALPA,
                date = "29 Nov 2026",
                notes = "Tidak berada di saf masjid"
            )
        )

        // 2. Madin 4 Sesi (TERLAMBAT)
        repo.attendanceRepository.recordMadinAttendance(
            listOf(
                MadinAttendanceRecord(
                    id = "madin_1",
                    studentId = santri.id,
                    studentName = santri.fullName,
                    className = "Kelas Ula",
                    sessionId = "ses_03",
                    sessionName = "Sorogan Malam",
                    kitabTitle = "Safinatun Najah",
                    teacherName = "Ust. Rahmat",
                    timeRange = "18:15 WIB",
                    date = "29 Nov 2026",
                    status = AttendanceStatus.TERLAMBAT,
                    notes = "Datang terlambat 15 menit"
                )
            )
        )

        // 3. Absen Malam (ALPA)
        repo.attendanceRepository.recordAttendance(
            listOf(
                AttendanceRecord(
                    id = "night_1",
                    studentId = santri.id,
                    studentName = santri.fullName,
                    sessionName = "Absen Malam Asrama",
                    status = AttendanceStatus.ALPA,
                    date = "29 Nov 2026",
                    notes = "Belum berada di kamar saat apel malam"
                )
            )
        )

        // 4. Sekolah Formal (ALPA)
        repo.attendanceRepository.recordSchoolAttendance(
            listOf(
                SchoolAttendanceRecord(
                    id = "sch_1",
                    studentId = santri.id,
                    studentName = santri.fullName,
                    className = "Kelas VII MTs A",
                    subjectName = "Fiqih & Ushul Fiqih",
                    periodName = "Jam Ke 1-2 (07:15 - 08:45)",
                    teacherName = "Ust. Ali",
                    date = "29 Nov 2026",
                    status = AttendanceStatus.ALPA,
                    notes = "Tanpa keterangan"
                )
            )
        )

        // 5. Auto-Fill ALPA (harus diabaikan oleh auto-takziran)
        repo.attendanceRepository.recordAttendance(
            listOf(
                AttendanceRecord(
                    id = "autofill_1",
                    studentId = santri.id,
                    studentName = santri.fullName,
                    sessionName = "Shalat Dhuha",
                    status = AttendanceStatus.ALPA,
                    date = "29 Nov 2026",
                    notes = "Auto-Fill WorkManager"
                )
            )
        )

        val violations = repo.disciplineViolations.value
        assertEquals(4, violations.size)
        assertFalse(violations.any { it.effectiveActivityName.contains("Dhuha") })

        val subuhViol = violations.first { it.effectiveActivityName == "Shalat Subuh" }
        assertEquals(DisciplineActivityCategories.IBADAH_JAMAAH, subuhViol.activityCategory)
        assertEquals("Masjid Pondok Al-Mustaqim", subuhViol.location)
        assertTrue(subuhViol.incidentTime.contains("29 Nov 2026"))
        assertTrue(subuhViol.chronologyNote.contains("Tidak berada di saf masjid"))
        assertTrue(subuhViol.recordedBy.contains("Ust. Hasan Keamanan"))
        assertTrue(subuhViol.effectiveSanctionDescription.contains("Surat Al-Mulk"))
        assertEquals(TakziranSanctionStatus.PENDING, subuhViol.sanctionStatus)

        val madinViol = violations.first { it.activityCategory == DisciplineActivityCategories.MADRASAH_DINIYAH && it.location.contains("Kelas Madin") }
        assertTrue(madinViol.effectiveActivityName.contains("Sorogan Malam"))
        assertTrue(madinViol.chronologyNote.contains("Ust. Rahmat"))

        val nightViol = violations.first { it.effectiveActivityName == "Absen Malam Asrama" }
        assertEquals("Asrama / Kamar Santri", nightViol.location)

        // Mirror ke StateFlow _disciplineRecords harus identik jumlah dan detailnya
        val mirrored = repo.disciplineRecords.value
        assertEquals(violations.size, mirrored.size)
        assertTrue(mirrored.all { it.activityName.isNotBlank() && it.sanctionDescription.isNotBlank() })
    }

    @Test
    fun deterministicIdDeduplicatesSessionReEditAndResolvesOnHadirCorrection() {
        val repo = createConfiguredRepo()

        // Simpan Alpa pada Shalat Subuh
        repo.attendanceRepository.upsertPermanentAttendanceStatus(
            AttendanceRecord(
                id = "att_1",
                studentId = santri.id,
                studentName = santri.fullName,
                sessionName = "Shalat Subuh",
                status = AttendanceStatus.ALPA,
                date = "29 Nov 2026",
                notes = "Catatan awal Alpa"
            )
        )
        assertEquals(1, repo.disciplineViolations.value.size)
        val firstId = repo.disciplineViolations.value.first().id
        val expectedId = DisciplineLeaveRepository.buildDeterministicAttendanceViolationId(
            studentId = santri.id,
            date = "29 Nov 2026",
            sessionId = repo.attendanceRepository.canonicalAttendanceSessionKey("Shalat Subuh")
        )
        assertEquals(expectedId, firstId)
        assertEquals(15, repo.disciplineViolations.value.first().points)

        // Pengurus mengedit ulang sesi yang sama menjadi TERLAMBAT -> harus replace ID deterministik, tidak duplikat
        repo.attendanceRepository.upsertPermanentAttendanceStatus(
            AttendanceRecord(
                id = "att_1",
                studentId = santri.id,
                studentName = santri.fullName,
                sessionName = "Shalat Subuh",
                status = AttendanceStatus.TERLAMBAT,
                date = "29 Nov 2026",
                notes = "Masbuk rakaat kedua"
            )
        )
        assertEquals(1, repo.disciplineViolations.value.size)
        assertEquals(firstId, repo.disciplineViolations.value.first().id)
        assertEquals(5, repo.disciplineViolations.value.first().points)
        assertTrue(repo.disciplineViolations.value.first().chronologyNote.contains("Masbuk rakaat kedua"))

        // Jika dikoreksi ke HADIR sebelum takzir selesai -> catatan pelanggaran otomatis terhapus
        repo.attendanceRepository.upsertPermanentAttendanceStatus(
            AttendanceRecord(
                id = "att_1",
                studentId = santri.id,
                studentName = santri.fullName,
                sessionName = "Shalat Subuh",
                status = AttendanceStatus.HADIR,
                date = "29 Nov 2026",
                notes = "Ternyata hadir di shaf belakang"
            )
        )
        assertEquals(0, repo.disciplineViolations.value.size)
        assertEquals(0, repo.disciplineRecords.value.size)
    }

    @Test
    fun piketReportingAndMarkSanctionCompletedUpdateStatusVerifierAndPreserveCompletedRecord() {
        val repo = createConfiguredRepo()

        val piketAssignment = DormPiketAssignment(
            id = "pkt_asrama_01",
            dayName = "Senin",
            floorLevel = PiketBuildingFloor.LANTAI_1,
            areaCategory = PiketAreaCategory.ASRAMA,
            roomName = "Kamar Abu Bakar 01",
            gender = Gender.PUTRA,
            areaTask = "Menyapu & mengepel teras asrama",
            assignedStudents = listOf(santri.fullName),
            supervisorName = "Ust. Hasan",
            isCompleted = false
        )

        val created = repo.reportPiketViolation(
            assignment = piketAssignment,
            absentStudentNames = listOf(santri.fullName),
            notes = "Tidak piket pagi sebelum berangkat madin"
        )
        assertEquals(1, created.size)
        val piketViol = created.first()
        assertEquals(DisciplineActivityCategories.KEBERSIHAN_PIKET, piketViol.activityCategory)
        assertTrue(piketViol.location.contains("Kamar Abu Bakar 01"))
        assertTrue(piketViol.sanctionDescription.contains("Kamar Abu Bakar 01"))
        assertEquals(TakziranSanctionStatus.PENDING, piketViol.sanctionStatus)

        // Tandai Takzir Selesai oleh Admin Verifikator
        repo.activateAuthenticatedSessionUser(adminVerifier)
        val completed = repo.markDisciplineSanctionCompleted(
            recordId = piketViol.id,
            completionNote = "Sudah membersihkan teras dengan rapi"
        )
        assertNotNull(completed)
        assertEquals(TakziranSanctionStatus.COMPLETED, completed!!.sanctionStatus)
        assertTrue(completed.isSanctionCompleted)
        assertTrue(completed.verifiedBy.contains("Usth. Nova Admin"))
        assertTrue(completed.completedAt.isNotBlank())
        assertTrue(completed.chronologyNote.contains("Sudah membersihkan teras dengan rapi"))

        val mirroredRecord = repo.disciplineRecords.value.first { it.id == piketViol.id }
        assertEquals(TakziranSanctionStatus.COMPLETED, mirroredRecord.sanctionStatus)
        assertTrue(mirroredRecord.verifiedBy.contains("Usth. Nova Admin"))
    }

    @Test
    fun waCoachingFormatterAndCollectionPathContractAreValid() {
        assertEquals(
            "pesantren_data/al_mustaqim/discipline_records",
            DisciplineLeaveRepository.DISCIPLINE_RECORDS_COLLECTION_PATH
        )
        assertEquals(15, WaNotificationCategory.entries.size)

        val message = WaMessageTemplateStore.formatDisciplineCoachingWhatsAppMessage(
            studentName = santri.fullName,
            nis = santri.nis,
            activityName = "Jamaah Salat Subuh",
            activityCategory = DisciplineActivityCategories.IBADAH_JAMAAH,
            incidentTime = "29 Nov 2026 • 04:45 WIB",
            location = "Masjid Pondok Al-Mustaqim",
            chronologyNote = "Tercatat Alpa tidak hadir berjamaah",
            sanctionDescription = "Membaca & menyetorkan Surat Al-Mulk",
            sanctionStatusLabel = TakziranSanctionStatus.COMPLETED.label,
            recordedBy = "Ust. Hasan Keamanan",
            verifiedBy = "Usth. Nova Admin (Admin)",
            completedAt = "29 Nov 2026 • 08:15 WIB"
        )

        assertTrue(message.contains(santri.fullName))
        assertTrue(message.contains(santri.nis))
        assertTrue(message.contains("Jamaah Salat Subuh"))
        assertTrue(message.contains(DisciplineActivityCategories.IBADAH_JAMAAH))
        assertTrue(message.contains("Masjid Pondok Al-Mustaqim"))
        assertTrue(message.contains("Membaca & menyetorkan Surat Al-Mulk"))
        assertTrue(message.contains("Usth. Nova Admin (Admin)"))
    }

    @Test
    fun maklumatImtihanTemplateAndWhatsAppValidationAreAccurate() {
        val renderedDefault = WaMessageTemplateStore.formatMaklumatImtihanWhatsAppMessage(student = santri)
        assertTrue(renderedDefault.contains("*MAKLUMAT RESMI PONDOK PESANTREN AL-MUSTAQIM TIMPIK*"))
        assertTrue(renderedDefault.contains("*Evaluasi Pembelajaran / Imtihan Semester Madrasah Diniyah*"))
        assertTrue(renderedDefault.contains("• *Hari / Tanggal:* Senin – Jumat, 7 – 11 Desember 2026"))
        assertTrue(renderedDefault.contains("• *Waktu Pelaksanaan:* Ba'da Ashar & Ba'da Isya' _(Rabu malam Kamis Qoriah)_"))
        assertTrue(renderedDefault.contains("• *Materi Ujian:* Kitab Kuning sesuai tingkatan kelas masing-masing"))
        assertTrue(renderedDefault.contains("*Dewan Pengurus*"))
        assertTrue(renderedDefault.contains("*Pondok Pesantren Al-Mustaqim Timpik*"))
        assertFalse(renderedDefault.contains("[JADWAL_IMTIHAN]"))
        assertFalse(renderedDefault.contains("[WAKTU_IMTIHAN]"))
        assertFalse(renderedDefault.contains("[MATERI_UJIAN]"))

        val renderedCustom = WaMessageTemplateStore.formatMaklumatImtihanWhatsAppMessage(
            student = santri,
            imtihanSchedule = "Senin – Kamis, 14 – 17 Desember 2026",
            imtihanTime = "08.00 – 11.00 WIB",
            imtihanSubjects = "Nahwu & Fiqih"
        )
        assertTrue(renderedCustom.contains("• *Hari / Tanggal:* Senin – Kamis, 14 – 17 Desember 2026"))
        assertTrue(renderedCustom.contains("• *Waktu Pelaksanaan:* 08.00 – 11.00 WIB"))
        assertTrue(renderedCustom.contains("• *Materi Ujian:* Nahwu & Fiqih"))

        val utc = java.util.TimeZone.getTimeZone("UTC")
        val startMillis = java.util.Calendar.getInstance(utc).apply {
            clear()
            set(2026, java.util.Calendar.DECEMBER, 7)
        }.timeInMillis
        val endMillis = java.util.Calendar.getInstance(utc).apply {
            clear()
            set(2026, java.util.Calendar.DECEMBER, 11)
        }.timeInMillis
        assertEquals(
            "Senin – Jumat, 7 – 11 Desember 2026",
            WaMessageTemplateStore.formatIndonesianImtihanDateRange(startMillis, endMillis)
        )
        assertEquals(
            "Senin, 7 Desember 2026",
            WaMessageTemplateStore.formatIndonesianImtihanDateRange(startMillis, null)
        )

        assertEquals("6281234567899", com.example.util.WhatsAppIntentDispatcher.normalizePhoneNumber("0812-3456-7899"))
        assertEquals("6281234567899", com.example.util.WhatsAppIntentDispatcher.normalizePhoneNumber("+62 812 3456 7899"))
        assertFalse(com.example.util.WhatsAppIntentDispatcher.validatePhoneNumber("").isValid)
        assertFalse(com.example.util.WhatsAppIntentDispatcher.validatePhoneNumber("0812").isValid)
        assertTrue(com.example.util.WhatsAppIntentDispatcher.validatePhoneNumber("081234567899").isValid)
    }

    @Test
    fun activityRecapAggregatesCountsPerActivityHidesZeroAndDecrementsOnCompletion() {
        val repo = createConfiguredRepo()

        // 3x Jamaah Salat Subuh (ALPA)
        listOf("25 Nov 2026", "26 Nov 2026", "27 Nov 2026").forEachIndexed { idx, dateStr ->
            repo.attendanceRepository.upsertPermanentAttendanceStatus(
                AttendanceRecord(
                    id = "att_subuh_$idx",
                    studentId = santri.id,
                    studentName = santri.fullName,
                    sessionName = "Shalat Subuh",
                    status = AttendanceStatus.ALPA,
                    date = dateStr
                )
            )
        }

        // 1x Jamaah Salat Maghrib / Isya (ALPA)
        repo.attendanceRepository.upsertPermanentAttendanceStatus(
            AttendanceRecord(
                id = "att_maghrib_1",
                studentId = santri.id,
                studentName = santri.fullName,
                sessionName = "Shalat Maghrib",
                status = AttendanceStatus.ALPA,
                date = "27 Nov 2026"
            )
        )

        // 2x Madrasah Diniyah (Madin) (ALPA)
        listOf("26 Nov 2026", "27 Nov 2026").forEachIndexed { idx, dateStr ->
            repo.attendanceRepository.recordMadinAttendance(
                listOf(
                    MadinAttendanceRecord(
                        id = "madin_alpa_$idx",
                        studentId = santri.id,
                        studentName = santri.fullName,
                        className = "Kelas Ula",
                        sessionId = "ses_01",
                        sessionName = "Sorogan Pagi",
                        kitabTitle = "Safinatun Najah",
                        teacherName = "Ust. Rahmat",
                        timeRange = "08:00 WIB",
                        date = dateStr,
                        status = AttendanceStatus.ALPA
                    )
                )
            )
        }

        // 1x Pelajaran Harian / Sekolah (ALPA)
        repo.attendanceRepository.recordSchoolAttendance(
            listOf(
                SchoolAttendanceRecord(
                    id = "sch_alpa_1",
                    studentId = santri.id,
                    studentName = santri.fullName,
                    className = "Kelas VII MTs A",
                    subjectName = "Matematika",
                    periodName = "Jam Ke 1-2",
                    teacherName = "Ust. Ali",
                    date = "27 Nov 2026",
                    status = AttendanceStatus.ALPA
                )
            )
        )

        // 4x Absen Malam Asrama (ALPA)
        listOf("24 Nov 2026", "25 Nov 2026", "26 Nov 2026", "27 Nov 2026").forEachIndexed { idx, dateStr ->
            repo.attendanceRepository.recordAttendance(
                listOf(
                    AttendanceRecord(
                        id = "night_alpa_$idx",
                        studentId = santri.id,
                        studentName = santri.fullName,
                        sessionName = "Absen Malam Asrama",
                        status = AttendanceStatus.ALPA,
                        date = dateStr
                    )
                )
            )
        }

        // 2x Piket Kebersihan / Roan
        listOf("Senin", "Rabu").forEachIndexed { idx, dayName ->
            repo.reportPiketViolation(
                assignment = DormPiketAssignment(
                    id = "pkt_recap_$idx",
                    dayName = dayName,
                    floorLevel = PiketBuildingFloor.LANTAI_1,
                    areaCategory = PiketAreaCategory.ASRAMA,
                    roomName = "Kamar Abu Bakar 01",
                    gender = Gender.PUTRA,
                    areaTask = "Menyapu teras",
                    assignedStudents = listOf(santri.fullName),
                    supervisorName = "Ust. Hasan",
                    isCompleted = false
                ),
                absentStudentNames = listOf(santri.fullName)
            )
        }

        val initialRecap = com.example.data.model.DisciplineActivityRecapAggregator.aggregateForStudent(
            studentId = santri.id,
            studentName = santri.fullName,
            className = santri.className,
            roomName = santri.roomName,
            violations = repo.disciplineViolations.value,
            attendanceRecords = repo.attendanceRecords.value,
            madinAttendanceRecords = repo.madinAttendanceRecords.value,
            schoolAttendanceRecords = repo.schoolAttendanceRecords.value
        )

        // Pastikan tidak ada duplikasi antara attendance_records & discipline_records
        val byLabel = initialRecap.items.associateBy { it.activityLabel }
        assertEquals(3, byLabel[com.example.data.model.DisciplineActivityRecapAggregator.LABEL_JAMAAH_SUBUH]?.activeCount)
        assertEquals(1, byLabel[com.example.data.model.DisciplineActivityRecapAggregator.LABEL_JAMAAH_MAGHRIB_ISYA]?.activeCount)
        assertEquals(2, byLabel[com.example.data.model.DisciplineActivityRecapAggregator.LABEL_MADIN]?.activeCount)
        assertEquals(1, byLabel[com.example.data.model.DisciplineActivityRecapAggregator.LABEL_SEKOLAH]?.activeCount)
        assertEquals(4, byLabel[com.example.data.model.DisciplineActivityRecapAggregator.LABEL_ABSEN_MALAM]?.activeCount)
        assertEquals(2, byLabel[com.example.data.model.DisciplineActivityRecapAggregator.LABEL_PIKET_ROAN]?.activeCount)
        assertEquals(13, initialRecap.totalActiveCount)

        // Kegiatan dengan jumlah 0 (misal Dzuhur/Ashar, Perizinan Telat) harus disembunyikan
        assertFalse(byLabel.containsKey(com.example.data.model.DisciplineActivityRecapAggregator.LABEL_JAMAAH_DZUHUR_ASHAR))
        assertFalse(byLabel.containsKey(com.example.data.model.DisciplineActivityRecapAggregator.LABEL_PERIZINAN_TELAT))
        assertTrue(initialRecap.items.all { it.totalCount > 0 })

        // Verifikasi format ringkas WhatsApp & PDF
        val compactSummary = com.example.data.model.DisciplineActivityRecapAggregator.formatCompactRecapSummary(initialRecap)
        assertTrue(compactSummary.startsWith("Rekap Ketidakhadiran Takzir:"))
        assertTrue(compactSummary.contains("Jamaah Salat Subuh (3x)"))
        assertTrue(compactSummary.contains("Jamaah Salat Maghrib / Isya (1x)"))
        assertTrue(compactSummary.contains("Madrasah Diniyah (Madin) (2x)"))
        assertTrue(compactSummary.contains("Pelajaran Harian / Sekolah (1x)"))
        assertTrue(compactSummary.contains("Absen Malam Asrama (4x)"))
        assertTrue(compactSummary.contains("Piket Kebersihan / Roan (2x)"))

        val waRecapMsg = WaMessageTemplateStore.formatDisciplineActivityRecapWhatsAppMessage(
            studentName = santri.fullName,
            nis = santri.nis,
            recap = initialRecap,
            recordedBy = "Ust. Hasan Keamanan"
        )
        assertTrue(waRecapMsg.contains(compactSummary))
        assertTrue(waRecapMsg.contains("• Jamaah Salat Subuh : *3x*"))
        assertTrue(waRecapMsg.contains("• Absen Malam Asrama : *4x*"))

        // Tandai 1 catatan Subuh sebagai Selesai Pembinaan -> tanggungan aktif Subuh turun dari 3x ke 2x!
        val oneSubuhId = byLabel[com.example.data.model.DisciplineActivityRecapAggregator.LABEL_JAMAAH_SUBUH]!!.pendingViolationIds.first()
        repo.activateAuthenticatedSessionUser(adminVerifier)
        repo.markDisciplineSanctionCompleted(oneSubuhId, "Sudah setor Surat Al-Mulk")

        val updatedRecap = com.example.data.model.DisciplineActivityRecapAggregator.aggregateForStudent(
            studentId = santri.id,
            studentName = santri.fullName,
            className = santri.className,
            roomName = santri.roomName,
            violations = repo.disciplineViolations.value,
            attendanceRecords = repo.attendanceRecords.value,
            madinAttendanceRecords = repo.madinAttendanceRecords.value,
            schoolAttendanceRecords = repo.schoolAttendanceRecords.value
        )
        val updatedSubuh = updatedRecap.items.first {
            it.activityLabel == com.example.data.model.DisciplineActivityRecapAggregator.LABEL_JAMAAH_SUBUH
        }
        assertEquals(2, updatedSubuh.activeCount)
        assertEquals(1, updatedSubuh.completedCount)
        assertEquals(12, updatedRecap.totalActiveCount)
        assertEquals(1, updatedRecap.totalCompletedCount)

        // Ringkasan aktif WA/PDF langsung mencerminkan penurunan ke (2x)
        val updatedSummary = com.example.data.model.DisciplineActivityRecapAggregator.formatCompactRecapSummary(updatedRecap, activeOnly = true)
        assertTrue(updatedSummary.contains("Jamaah Salat Subuh (2x)"))
    }
}
