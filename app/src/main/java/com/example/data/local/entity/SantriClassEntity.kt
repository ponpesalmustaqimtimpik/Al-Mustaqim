package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room Entity representing a Madin Class / Group in the Pesantren local database.
 * Used for categorizing students into specific Madin classes (e.g. Kelas 1 Ula, Kelas 2 Wustho, etc.)
 */
@Entity(tableName = "santri_class")
data class SantriClassEntity(
    @PrimaryKey
    @ColumnInfo(name = "class_id")
    val classId: String,

    @ColumnInfo(name = "class_name")
    val className: String,

    @ColumnInfo(name = "group_name")
    val groupName: String = "",

    @ColumnInfo(name = "room_name")
    val roomName: String = "",

    @ColumnInfo(name = "teacher_name")
    val teacherName: String = "",

    @ColumnInfo(name = "student_count")
    val studentCount: Int = 0
)
