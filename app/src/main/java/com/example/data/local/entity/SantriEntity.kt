package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.Gender
import com.example.data.model.Student
import java.util.UUID

/**
 * Room Entity representing a Santri (student) in the Pesantren local database.
 *
 * Mandatory fields requested:
 * - name: Full name of the santri
 * - studentId: Unique Student ID / NIS (Nomor Induk Santri)
 * - registrationDate: Date when the santri was registered (e.g., "2024-07-15" or formatted date)
 */
@Entity(
    tableName = "santri",
    indices = [
        Index(value = ["student_id"], unique = true),
        Index(value = ["name"])
    ]
)
data class SantriEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),

    @ColumnInfo(name = "student_id")
    val studentId: String,

    @ColumnInfo(name = "name")
    val name: String,

    @ColumnInfo(name = "registration_date")
    val registrationDate: String,

    @ColumnInfo(name = "nick_name")
    val nickName: String = "",

    @ColumnInfo(name = "gender")
    val gender: String = "Putra",

    @ColumnInfo(name = "class_name")
    val className: String = "Kelas 1 Ula",

    @ColumnInfo(name = "class_id")
    val classId: String = "cls_01",

    @ColumnInfo(name = "group_name")
    val groupName: String = "Kelas 1 Ula",

    @ColumnInfo(name = "room_name")
    val roomName: String = "Kamar Asrama",

    @ColumnInfo(name = "halaqah_group")
    val halaqahGroup: String = "Halaqah Tahfidz",

    @ColumnInfo(name = "address")
    val address: String = "",

    @ColumnInfo(name = "guardian_name")
    val guardianName: String = "",

    @ColumnInfo(name = "guardian_phone")
    val guardianPhone: String = "",

    @ColumnInfo(name = "guardian_relation")
    val guardianRelation: String = "Orang Tua",

    @ColumnInfo(name = "status")
    val status: String = "Aktif",

    @ColumnInfo(name = "current_juz")
    val currentJuz: Double = 0.0,

    @ColumnInfo(name = "target_juz")
    val targetJuz: Int = 30,

    @ColumnInfo(name = "created_at_millis")
    val createdAtMillis: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "is_synced")
    val isSynced: Boolean = false,

    @ColumnInfo(name = "school_infaq_amount")
    val schoolInfaqAmount: Long = 100_000L
) {
    /**
     * Converts Room [SantriEntity] to Domain [Student] model for UI and domain logic.
     */
    fun toDomainStudent(): Student {
        return Student(
            id = id,
            nis = studentId,
            nisn = "",
            fullName = name,
            nickName = nickName.ifBlank { name.substringBefore(" ") },
            gender = if (gender.equals("Putri", ignoreCase = true)) Gender.PUTRI else Gender.PUTRA,
            birthPlaceDate = "",
            address = address,
            className = className,
            classId = classId.ifBlank {
                when {
                    className.contains("1", ignoreCase = true) || className.contains("Ula", ignoreCase = true) -> "cls_01"
                    className.contains("2", ignoreCase = true) || className.contains("Wustho", ignoreCase = true) -> "cls_02"
                    className.contains("3", ignoreCase = true) || className.contains("Ulya", ignoreCase = true) -> "cls_03"
                    className.contains("4", ignoreCase = true) || className.contains("Jami", ignoreCase = true) -> "cls_04"
                    else -> "cls_01"
                }
            },
            groupName = groupName.ifBlank { className },
            roomName = roomName,
            halaqahGroup = halaqahGroup,
            guardianId = "grd_$id",
            guardianName = guardianName,
            guardianPhone = guardianPhone,
            guardianRelation = guardianRelation,
            entryYear = registrationDate.take(4).ifBlank { "2024" },
            status = status,
            currentJuz = currentJuz,
            totalHafalanTarget = targetJuz,
            roomId = when {
                roomName.contains("Abu Bakar", ignoreCase = true) -> "room_01"
                roomName.contains("Umar", ignoreCase = true) -> "room_02"
                roomName.contains("Utsman", ignoreCase = true) -> "room_03"
                roomName.contains("Ali", ignoreCase = true) -> "room_04"
                roomName.contains("Khadijah", ignoreCase = true) -> "room_05"
                roomName.contains("Aisyah", ignoreCase = true) -> "room_06"
                roomName.contains("Hafshah", ignoreCase = true) -> "room_07"
                roomName.contains("Salamah", ignoreCase = true) -> "room_08"
                else -> "room_01"
            },
            dailyCanteenSpendingLimit = 25_000L,
            schoolInfaqAmount = schoolInfaqAmount.takeIf { it > 0L } ?: 100_000L
        )
    }

    companion object {
        /**
         * Creates a [SantriEntity] from domain [Student].
         */
        fun fromDomain(
            student: Student,
            registrationDate: String? = null,
            isSynced: Boolean = false,
            updatedAt: Long = System.currentTimeMillis()
        ): SantriEntity {
            return SantriEntity(
                id = student.id,
                studentId = student.nis,
                name = student.fullName,
                registrationDate = registrationDate ?: "${student.entryYear}-07-15",
                nickName = student.nickName,
                gender = student.gender.label,
                className = student.className,
                classId = student.classId,
                groupName = student.groupName,
                roomName = student.roomName,
                halaqahGroup = student.halaqahGroup,
                address = student.address,
                guardianName = student.guardianName,
                guardianPhone = student.guardianPhone,
                guardianRelation = student.guardianRelation,
                status = student.status,
                currentJuz = student.currentJuz,
                targetJuz = student.totalHafalanTarget,
                updatedAt = updatedAt,
                isSynced = isSynced,
                schoolInfaqAmount = student.schoolInfaqAmount.takeIf { it > 0L } ?: 100_000L
            )
        }
    }
}
