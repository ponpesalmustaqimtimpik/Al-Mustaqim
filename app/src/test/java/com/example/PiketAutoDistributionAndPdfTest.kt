package com.example

import com.example.data.model.Gender
import com.example.data.model.InstitutionSettings
import com.example.data.model.PiketAutoGenerator
import com.example.data.model.PiketPosterPaperSize
import com.example.data.model.Student
import com.example.data.repository.AcademicDormRepository
import com.example.util.PiketPosterPdfGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PiketAutoDistributionAndPdfTest {

    private fun buildStudent(
        id: String,
        fullName: String,
        roomName: String,
        gender: Gender = Gender.PUTRA,
        status: String = "Aktif"
    ): Student = Student(
        id = id,
        nis = "NIS-$id",
        nisn = "0099$id",
        fullName = fullName,
        nickName = fullName.substringBefore(" "),
        gender = gender,
        birthPlaceDate = "Semarang, 10 Jan 2010",
        address = "Susukan, Kab. Semarang",
        className = "Kelas 1 Ula",
        roomName = roomName,
        halaqahGroup = "Halaqah 1",
        guardianId = "grd_$id",
        guardianName = "Wali $fullName",
        guardianPhone = "081234567890",
        guardianRelation = "Ayah",
        entryYear = "2025",
        status = status
    )

    private fun sampleBaseStudents(): List<Student> = listOf(
        buildStudent("st_01", "Ahmad Fauzan", "Kamar Abu Bakar", Gender.PUTRA),
        buildStudent("st_02", "Muhammad Rizky", "Kamar Abu Bakar", Gender.PUTRA),
        buildStudent("st_03", "Zaidan Nabil", "Kamar Umar", Gender.PUTRA),
        buildStudent("st_04", "Luthfi Hakim", "Kamar Umar", Gender.PUTRA),
        buildStudent("st_05", "Dimas Arya", "Kamar Utsman", Gender.PUTRA),
        buildStudent("st_06", "Siti Aisyah", "Kamar Khadijah", Gender.PUTRI),
        buildStudent("st_07", "Fatimah Az-Zahra", "Kamar Khadijah", Gender.PUTRI),
        buildStudent("st_08", "Nabila Khairunnisa", "Kamar Aisyah", Gender.PUTRI),
        buildStudent("st_09", "Syifa Maulida", "Kamar Aisyah", Gender.PUTRI),
        buildStudent("st_10", "Salma Nur Fadilah", "Kamar Hafshah", Gender.PUTRI)
    )

    @Test
    fun addingNewActiveStudentAutomaticallyEntersPiketAndRoanWithoutSameDayDuplicates() {
        val initialStudents = sampleBaseStudents()
        val initialSchedules = PiketAutoGenerator.autoDistributeByActiveStudents(initialStudents)

        // 6 hari piket x 5 area = 30 slot + 1 hari Roan x 5 kelompok = 5 slot -> 35 slot
        assertEquals(35, initialSchedules.size)

        // Tambahkan santri baru secara dinamis
        val newStudent = buildStudent("st_11", "Hafidz Abdurrahman", "Kamar Ali", Gender.PUTRA)
        val updatedStudents = initialStudents + newStudent
        val updatedSchedules = PiketAutoGenerator.autoDistributeByActiveStudents(updatedStudents)

        // Pastikan seluruh 5 area utama ada di setiap hari Senin-Sabtu
        PiketAutoGenerator.DAILY_DAYS.forEach { day ->
            val slotsForDay = updatedSchedules.filter { it.dayName == day && !it.isSundayRoan }
            assertEquals("Harus ada 5 area tugas pada hari $day", 5, slotsForDay.size)
            val areaSet = slotsForDay.map { it.areaCategory }.toSet()
            assertEquals(PiketAutoGenerator.CORE_DAILY_AREAS.toSet(), areaSet)

            // Kritis: TIDAK ADA duplikasi nama santri pada hari yang sama
            val allNamesForDay = slotsForDay.flatMap { it.assignedStudents }
            assertEquals(
                "Tidak boleh ada duplikasi nama santri di hari $day",
                allNamesForDay.distinct().size,
                allNamesForDay.size
            )
            // Santri baru wajib masuk jadwal pada setiap hari
            assertTrue(
                "Santri baru '${newStudent.fullName}' harus masuk jadwal hari $day",
                newStudent.fullName in allNamesForDay
            )
            // Seluruh santri aktif tercakup tepat 1 kali per hari
            assertEquals(updatedStudents.size, allNamesForDay.size)
        }

        // Verifikasi Roan Akbar Mingguan (Ahad 07.00 - 08.30 WIB)
        val roanSlots = updatedSchedules.filter { it.isSundayRoan }
        assertEquals(5, roanSlots.size)
        roanSlots.forEach { slot ->
            assertEquals(PiketAutoGenerator.SUNDAY_ROAN_TIME_WINDOW, slot.scheduleTimeWindow)
            assertTrue("Koordinator kelompok Roan wajib terisi", slot.coordinatorName.isNotBlank())
            assertTrue("Nama kelompok Roan wajib terisi", slot.roanGroupName.startsWith("Kelompok"))
        }

        val allRoanNames = roanSlots.flatMap { it.assignedStudents }
        assertEquals(
            "Tidak boleh ada duplikasi nama santri pada Roan Akbar Mingguan",
            allRoanNames.distinct().size,
            allRoanNames.size
        )
        assertTrue(
            "Santri baru '${newStudent.fullName}' harus otomatis masuk kelompok Roan Akbar",
            newStudent.fullName in allRoanNames
        )
        assertEquals(updatedStudents.size, allRoanNames.size)
    }

    @Test
    fun inactiveStudentsAreExcludedAndNameEditsReconcileAutomatically() {
        val activeList = sampleBaseStudents()
        val inactiveStudent = buildStudent("st_99", "Alumni Nonaktif", "Kamar Lama", status = "Nonaktif")
        val graduatedStudent = buildStudent("st_98", "Santri Lulus", "Kamar Lama", status = "Lulus")

        val generated = PiketAutoGenerator.autoDistributeByActiveStudents(
            activeList + inactiveStudent + graduatedStudent
        )
        val allNames = generated.flatMap { it.assignedStudents }
        assertFalse("Santri Nonaktif tidak boleh masuk jadwal", inactiveStudent.fullName in allNames)
        assertFalse("Santri Lulus tidak boleh masuk jadwal", graduatedStudent.fullName in allNames)

        // Simulasikan edit nama santri st_01 dan nonaktifkan st_02 di menu Data Santri
        val mutatedStudents = activeList.map { st ->
            when (st.id) {
                "st_01" -> st.copy(fullName = "Ahmad Fauzan Al-Hafidz")
                "st_02" -> st.copy(status = "Boyong")
                else -> st
            }
        }
        val reconciled = PiketAutoGenerator.reconcileSchedulesWithActiveStudents(generated, mutatedStudents)
        val reconciledNames = reconciled.flatMap { it.assignedStudents }

        assertTrue("Nama santri yang diedit harus otomatis terbarui", "Ahmad Fauzan Al-Hafidz" in reconciledNames)
        assertFalse("Nama lama tidak boleh tersisa", "Ahmad Fauzan" in reconciledNames)
        assertFalse("Santri berstatus Boyong harus otomatis dikeluarkan", "Muhammad Rizky" in reconciledNames)
    }

    @Test
    fun manualSwapBetweenDaysMaintainsZeroDuplicatesPerDay() {
        val students = sampleBaseStudents()
        val schedules = PiketAutoGenerator.autoDistributeByActiveStudents(students)

        val mondaySlot = schedules.first { it.dayName == "Senin" && it.assignedStudents.isNotEmpty() }
        val tuesdaySlot = schedules.first { it.dayName == "Selasa" && it.assignedStudents.isNotEmpty() }

        val studentA = mondaySlot.assignedStudents.first()
        val studentB = tuesdaySlot.assignedStudents.first { !it.equals(studentA, ignoreCase = true) }

        val swapped = PiketAutoGenerator.swapOrMoveStudentBetweenSlots(
            schedules = schedules,
            sourceSlotId = mondaySlot.id,
            studentName = studentA,
            targetSlotId = tuesdaySlot.id,
            targetStudentToSwap = studentB,
            allStudents = students
        )

        val updatedMonday = swapped.first { it.id == mondaySlot.id }
        val updatedTuesday = swapped.first { it.id == tuesdaySlot.id }

        assertTrue(studentB in updatedMonday.assignedStudents)
        assertTrue(studentA in updatedTuesday.assignedStudents)

        // Cek zero duplicates di setiap hari setelah tukar manual
        PiketAutoGenerator.DAYS_OF_WEEK.forEach { day ->
            val dayNames = swapped.filter { it.dayName == day }.flatMap { it.assignedStudents }
            assertEquals(
                "Tidak boleh ada duplikasi setelah tukar manual pada hari $day",
                dayNames.distinct().size,
                dayNames.size
            )
        }
    }

    @Test
    fun wallPosterModelSupportsA4AndF4WithOfficialKopAndCloudPaths() {
        val students = sampleBaseStudents() + buildStudent("st_11", "Hafidz Abdurrahman", "Kamar Ali")
        val schedules = PiketAutoGenerator.autoDistributeByActiveStudents(students)
        val institution = InstitutionSettings(
            institutionName = "Pondok Pesantren Al-Mustaqim Timpik",
            address = "Dsn. Timpik, Kec. Susukan, Kab. Semarang",
            leaderName = "KH. Ahmad Mustaqim"
        )

        val a4Model = PiketPosterPdfGenerator.buildPosterDocumentModel(
            schedules = schedules,
            activeStudentsCount = students.size,
            paperSize = PiketPosterPaperSize.A4,
            periodLabel = "November 2026",
            institution = institution,
            officerName = "Ust. Pengurus Kebersihan"
        )
        assertEquals("PONDOK PESANTREN AL-MUSTAQIM TIMPIK", a4Model.institutionTitle)
        assertTrue(a4Model.institutionAddress.contains("Timpik"))
        assertEquals(595, a4Model.paperSize.widthPt)
        assertEquals(842, a4Model.paperSize.heightPt)
        assertEquals(30, a4Model.dailySchedules.size)
        assertEquals(5, a4Model.roanSchedules.size)
        assertEquals(4, a4Model.rulesLines.size)
        assertTrue(a4Model.rulesLines.any { it.contains("Takzir", ignoreCase = true) })

        val f4Model = PiketPosterPdfGenerator.buildPosterDocumentModel(
            schedules = schedules,
            activeStudentsCount = students.size,
            paperSize = PiketPosterPaperSize.F4,
            periodLabel = "November 2026",
            institution = institution,
            officerName = "Ust. Pengurus Kebersihan"
        )
        assertEquals(610, f4Model.paperSize.widthPt)
        assertEquals(935, f4Model.paperSize.heightPt)
        assertEquals("Senin", f4Model.dailySchedules.first().dayName)
        assertEquals("Sabtu", f4Model.dailySchedules.last().dayName)

        // Pastikan konstanta koleksi Cloud bersama sinkron dengan firestore.rules
        assertEquals(
            "pesantren_data/al_mustaqim/piket_schedules",
            AcademicDormRepository.SHARED_PIKET_COLLECTION_PATH
        )
        assertEquals(
            "pesantren_data/al_mustaqim/students",
            PiketAutoGenerator.CLOUD_STUDENTS_COLLECTION_PATH
        )
    }
}
