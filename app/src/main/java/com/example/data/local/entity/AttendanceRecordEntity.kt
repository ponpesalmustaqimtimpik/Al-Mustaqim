package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus

/**
 * Room Entity for persistent offline backup of daily & jamaah attendance records.
 */
@Entity(
    tableName = "attendance_records",
    indices = [Index(value = ["student_id"])]
)
data class AttendanceRecordEntity(
    @PrimaryKey
    val id: String,

    @ColumnInfo(name = "student_id")
    val studentId: String,

    @ColumnInfo(name = "student_name")
    val studentName: String,

    @ColumnInfo(name = "session_name")
    val sessionName: String,

    @ColumnInfo(name = "status")
    val status: String,

    @ColumnInfo(name = "date")
    val date: String,

    @ColumnInfo(name = "notes")
    val notes: String = "",

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "is_synced")
    val isSynced: Boolean = false
) {
    fun toDomain(): AttendanceRecord {
        val resolvedStatus = runCatching { AttendanceStatus.valueOf(status) }.getOrDefault(AttendanceStatus.HADIR)
        return AttendanceRecord(
            id = id,
            studentId = studentId,
            studentName = studentName,
            sessionName = sessionName,
            status = resolvedStatus,
            date = date,
            notes = notes
        )
    }

    companion object {
        fun fromDomain(
            record: AttendanceRecord,
            isSynced: Boolean = false,
            updatedAt: Long = System.currentTimeMillis()
        ): AttendanceRecordEntity {
            return AttendanceRecordEntity(
                id = record.id,
                studentId = record.studentId,
                studentName = record.studentName,
                sessionName = record.sessionName,
                status = record.status.name,
                date = record.date,
                notes = record.notes,
                updatedAt = updatedAt,
                isSynced = isSynced
            )
        }
    }
}
