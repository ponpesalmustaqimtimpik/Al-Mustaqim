package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.data.local.entity.AttendanceRecordEntity
import kotlinx.coroutines.flow.Flow

/**
 * DAO for offline local persistence of daily and jamaah attendance records.
 */
@Dao
interface AttendanceDao {

    @Query("SELECT * FROM attendance_records ORDER BY updated_at DESC")
    fun getAllAttendance(): Flow<List<AttendanceRecordEntity>>

    @Query("SELECT * FROM attendance_records ORDER BY updated_at DESC")
    suspend fun getAllAttendanceSync(): List<AttendanceRecordEntity>

    @Query("SELECT * FROM attendance_records WHERE student_id = :studentId ORDER BY updated_at DESC")
    fun getAttendanceByStudent(studentId: String): Flow<List<AttendanceRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecord(record: AttendanceRecordEntity)

    @Transaction
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(records: List<AttendanceRecordEntity>)

    @Query("SELECT * FROM attendance_records WHERE is_synced = 0 ORDER BY updated_at ASC")
    suspend fun getUnsyncedAttendance(): List<AttendanceRecordEntity>

    @Query("SELECT COUNT(*) FROM attendance_records WHERE is_synced = 0")
    fun observeUnsyncedCount(): Flow<Int>

    @Query("UPDATE attendance_records SET is_synced = 1 WHERE id IN (:ids)")
    suspend fun markAsSynced(ids: List<String>)

    @Query("DELETE FROM attendance_records WHERE id = :id")
    suspend fun deleteById(id: String)

    @Transaction
    @Query("DELETE FROM attendance_records")
    suspend fun deleteAll()
}
