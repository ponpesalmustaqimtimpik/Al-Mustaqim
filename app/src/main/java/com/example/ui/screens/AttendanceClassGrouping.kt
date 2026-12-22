package com.example.ui.screens

import com.example.data.model.MadinClass
import com.example.data.model.Student

internal val DEFAULT_PESANTREN_CLASSES: List<MadinClass> = listOf(
    MadinClass("cls_01", "Kelas 1 Ula", "Ruang Ibnu Sina 01", 28),
    MadinClass("cls_02", "Kelas 2 Wustho", "Ruang Al-Ghazali 02", 30),
    MadinClass("cls_03", "Kelas 3 'Ulya", "Ruang Asy-Syafi'i 03", 25),
    MadinClass("cls_04", "Kelas 4 Al-Jami'ah", "Ruang An-Nawawi 04", 22)
)

internal object AttendanceClassGrouping {

    private val numberOneRegex = Regex("\\b1\\b")
    private val numberTwoRegex = Regex("\\b2\\b")
    private val numberThreeRegex = Regex("\\b3\\b")
    private val numberFourRegex = Regex("\\b4\\b")

    /**
     * Menghasilkan daftar kelas resmi untuk filter & pengelompokan presensi.
     * Menggunakan [madinClasses] (atau fallback 4 kelas resmi pesantren) serta
     * menambahkan kelas kustom yang ada pada data [students] agar seluruh santri tercakup.
     */
    fun resolveAvailableClasses(
        madinClasses: List<MadinClass>,
        students: List<Student>
    ): List<MadinClass> {
        val baseClasses = if (madinClasses.isNotEmpty()) {
            madinClasses
        } else {
            DEFAULT_PESANTREN_CLASSES
        }.distinctBy { it.name.trim().lowercase() }.toMutableList()

        val extraClassNames = students
            .map { it.className.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }

        extraClassNames.forEach { rawName ->
            val alreadyRepresented = baseClasses.any { cls ->
                cls.name.equals(rawName, ignoreCase = true) ||
                    matchesClassNameOrCode(className = rawName, classId = "", groupName = "", targetClass = cls)
            }
            if (!alreadyRepresented) {
                val slug = rawName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
                baseClasses.add(
                    MadinClass(
                        id = "cls_custom_$slug",
                        name = rawName,
                        room = "Kelas $rawName",
                        totalStudents = 0
                    )
                )
            }
        }
        return baseClasses
    }

    fun matchesStudentClass(student: Student, targetClass: MadinClass): Boolean =
        matchesClassNameOrCode(
            className = student.className,
            classId = student.classId,
            groupName = student.groupName,
            targetClass = targetClass
        )

    private fun matchesClassNameOrCode(
        className: String,
        classId: String,
        groupName: String,
        targetClass: MadinClass
    ): Boolean {
        val trimmedClassName = className.trim()
        val trimmedGroupName = groupName.trim()
        val trimmedClassId = classId.trim()
        val targetName = targetClass.name.trim()
        val targetId = targetClass.id.trim()

        if (trimmedClassId.isNotBlank() && targetId.isNotBlank() && trimmedClassId.equals(targetId, ignoreCase = true)) {
            return true
        }
        if (trimmedGroupName.isNotBlank() && trimmedGroupName.equals(targetName, ignoreCase = true)) {
            return true
        }
        if (trimmedClassName.isNotBlank() && trimmedClassName.equals(targetName, ignoreCase = true)) {
            return true
        }

        val normalizedTarget = targetName.lowercase()
        val normalizedStudentClass = trimmedClassName.lowercase()
        return when {
            normalizedTarget == "kelas 1 ula" || targetId.equals("cls_01", ignoreCase = true) ->
                normalizedStudentClass.contains("ula") || numberOneRegex.containsMatchIn(normalizedStudentClass)
            normalizedTarget == "kelas 2 wustho" || targetId.equals("cls_02", ignoreCase = true) ->
                normalizedStudentClass.contains("wustho") || numberTwoRegex.containsMatchIn(normalizedStudentClass)
            normalizedTarget == "kelas 3 'ulya" || normalizedTarget == "kelas 3 ulya" || targetId.equals("cls_03", ignoreCase = true) ->
                normalizedStudentClass.contains("ulya") || numberThreeRegex.containsMatchIn(normalizedStudentClass)
            normalizedTarget == "kelas 4 al-jami'ah" || normalizedTarget == "kelas 4 al-jamiah" || targetId.equals("cls_04", ignoreCase = true) ->
                normalizedStudentClass.contains("jami") || normalizedStudentClass.contains("mahasiswa") || numberFourRegex.containsMatchIn(normalizedStudentClass)
            else -> {
                val strippedTarget = normalizedTarget.removePrefix("kelas ").trim()
                strippedTarget.isNotBlank() && normalizedStudentClass == strippedTarget
            }
        }
    }

    fun resolveStudentClassLabel(
        student: Student,
        availableClasses: List<MadinClass>
    ): String {
        val matched = availableClasses.firstOrNull { matchesStudentClass(student, it) }
        return matched?.name ?: student.className.trim().ifBlank { "Kelas Belum Diatur" }
    }

    fun filterAndGroupStudents(
        students: List<Student>,
        availableClasses: List<MadinClass>,
        selectedClassFilterIndex: Int
    ): List<Pair<String, Student>> {
        if (selectedClassFilterIndex > 0) {
            val selectedClass = availableClasses.getOrNull(selectedClassFilterIndex - 1)
            if (selectedClass != null) {
                return students
                    .filter { matchesStudentClass(it, selectedClass) }
                    .sortedBy { it.fullName.lowercase() }
                    .map { selectedClass.name to it }
            }
        }

        val classOrderMap = availableClasses.mapIndexed { idx, cls -> cls.name to idx }.toMap()
        return students
            .map { st ->
                val label = resolveStudentClassLabel(st, availableClasses)
                label to st
            }
            .sortedWith(
                compareBy<Pair<String, Student>>(
                    { classOrderMap[it.first] ?: Int.MAX_VALUE },
                    { it.first.lowercase() },
                    { it.second.fullName.lowercase() }
                )
            )
    }
}
