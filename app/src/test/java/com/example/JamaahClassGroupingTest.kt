package com.example

import com.example.data.model.Gender
import com.example.data.model.MadinClass
import com.example.data.model.Student
import com.example.ui.screens.AttendanceClassGrouping
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JamaahClassGroupingTest {

    private fun makeStudent(
        id: String,
        name: String,
        className: String,
        classId: String = ""
    ) = Student(
        id = id,
        nis = "NIS-$id",
        nisn = "000$id",
        fullName = name,
        nickName = name.substringBefore(" "),
        gender = Gender.PUTRA,
        birthPlaceDate = "Semarang, 01 Jan 2010",
        address = "Susukan",
        className = className,
        roomName = "Kamar 01",
        halaqahGroup = "Halaqah 1",
        guardianId = "g_$id",
        guardianName = "Wali $name",
        guardianPhone = "08123456789",
        guardianRelation = "Ayah",
        entryYear = "2024",
        classId = classId
    )

    private val officialClasses = listOf(
        MadinClass("cls_01", "Kelas 1 Ula", "Ruang 1", 25),
        MadinClass("cls_02", "Kelas 2 Wustho", "Ruang 2", 25),
        MadinClass("cls_03", "Kelas 3 'Ulya", "Ruang 3", 25),
        MadinClass("cls_04", "Kelas 4 Al-Jami'ah", "Ruang 4", 25)
    )

    @Test
    fun filterAndGroupStudents_allClassesGroupsInOfficialClassOrder() {
        val students = listOf(
            makeStudent("s4", "Zaidan", "Kelas 4 Al-Jami'ah", "cls_04"),
            makeStudent("s2", "Budi", "Kelas 2 Wustho", "cls_02"),
            makeStudent("s1b", "Ahmad", "Kelas 1 Ula", "cls_01"),
            makeStudent("s1a", "Bilal", "Kelas 1 Ula", "cls_01"),
            makeStudent("s3", "Fauzan", "Kelas 3 'Ulya", "cls_03")
        )

        val classes = AttendanceClassGrouping.resolveAvailableClasses(officialClasses, students)
        val grouped = AttendanceClassGrouping.filterAndGroupStudents(students, classes, selectedClassFilterIndex = 0)

        assertEquals(
            listOf(
                "Kelas 1 Ula" to "Ahmad",
                "Kelas 1 Ula" to "Bilal",
                "Kelas 2 Wustho" to "Budi",
                "Kelas 3 'Ulya" to "Fauzan",
                "Kelas 4 Al-Jami'ah" to "Zaidan"
            ),
            grouped.map { it.first to it.second.fullName }
        )
    }

    @Test
    fun filterAndGroupStudents_specificClassFiltersStrictlyWithoutMixingOtherClasses() {
        val students = listOf(
            makeStudent("s1", "Ahmad", "Kelas 1 Ula", "cls_01"),
            makeStudent("s2", "Budi", "Kelas 2 Wustho", "cls_02"),
            makeStudent("s3", "Fauzan", "Kelas 3 'Ulya", "cls_03")
        )

        val classes = AttendanceClassGrouping.resolveAvailableClasses(officialClasses, students)
        val onlyWustho = AttendanceClassGrouping.filterAndGroupStudents(students, classes, selectedClassFilterIndex = 2)
        val emptyJamiah = AttendanceClassGrouping.filterAndGroupStudents(students, classes, selectedClassFilterIndex = 4)

        assertEquals(1, onlyWustho.size)
        assertEquals("Kelas 2 Wustho", onlyWustho.first().first)
        assertEquals("Budi", onlyWustho.first().second.fullName)
        assertTrue(emptyJamiah.isEmpty())
    }

    @Test
    fun resolveAvailableClasses_appendsCustomClassNamesSafely() {
        val students = listOf(
            makeStudent("s1", "Ahmad", "Kelas 1 Ula", "cls_01"),
            makeStudent("s5", "Salman", "Kelas 5 Takhossus", "")
        )

        val classes = AttendanceClassGrouping.resolveAvailableClasses(officialClasses, students)
        assertTrue(classes.any { it.name == "Kelas 5 Takhossus" })

        val customIndex = classes.indexOfFirst { it.name == "Kelas 5 Takhossus" } + 1
        val filtered = AttendanceClassGrouping.filterAndGroupStudents(students, classes, selectedClassFilterIndex = customIndex)
        assertEquals(listOf("Salman"), filtered.map { it.second.fullName })
    }
}
