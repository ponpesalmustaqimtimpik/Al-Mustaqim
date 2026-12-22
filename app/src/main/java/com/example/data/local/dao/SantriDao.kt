package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.local.entity.SantriClassEntity
import com.example.data.local.entity.SantriEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object (DAO) for Santri management and SantriClass grouping.
 * Follows Room reactive patterns with Kotlin Flow and coroutines.
 */
@Dao
interface SantriDao {

    /**
     * Observes all Santri ordered by registration date descending.
     */
    @Query("SELECT * FROM santri ORDER BY registration_date DESC, name ASC")
    fun getAllSantri(): Flow<List<SantriEntity>>

    @Query("SELECT * FROM santri ORDER BY registration_date DESC, name ASC")
    suspend fun getAllSantriSync(): List<SantriEntity>

    @Query("SELECT * FROM santri WHERE is_synced = 0 ORDER BY updated_at ASC")
    suspend fun getUnsyncedSantri(): List<SantriEntity>

    @Query("SELECT COUNT(*) FROM santri WHERE is_synced = 0")
    fun observeUnsyncedCount(): Flow<Int>

    @Query("UPDATE santri SET is_synced = 1 WHERE id IN (:ids)")
    suspend fun markAsSynced(ids: List<String>)

    /**
     * Observes Santri filtered by class_id or class_name or group_name.
     */
    @Query("SELECT * FROM santri WHERE class_id = :classId OR class_name = :className OR group_name = :groupName ORDER BY name ASC")
    fun getSantriByClass(classId: String, className: String, groupName: String): Flow<List<SantriEntity>>

    /**
     * Observes all registered Madin Classes.
     */
    @Query("SELECT * FROM santri_class ORDER BY class_name ASC")
    fun getAllClasses(): Flow<List<SantriClassEntity>>

    /**
     * Inserts a Madin Class record.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClass(santriClass: SantriClassEntity)

    /**
     * Inserts multiple Madin Class records in batch with transactional guarantee.
     */
    @Transaction
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllClasses(classList: List<SantriClassEntity>)

    /**
     * Deletes a Madin Class record.
     */
    @Delete
    suspend fun deleteClass(santriClass: SantriClassEntity)

    /**
     * Observes a single Santri by primary key ID.
     */
    @Query("SELECT * FROM santri WHERE id = :id LIMIT 1")
    fun getSantriById(id: String): Flow<SantriEntity?>

    /**
     * Observes a single Santri by unique Student ID / NIS.
     */
    @Query("SELECT * FROM santri WHERE student_id = :studentId LIMIT 1")
    fun getSantriByStudentId(studentId: String): Flow<SantriEntity?>

    /**
     * Suspended lookup for a Santri by Student ID / NIS.
     */
    @Query("SELECT * FROM santri WHERE student_id = :studentId LIMIT 1")
    suspend fun findSantriByStudentId(studentId: String): SantriEntity?

    /**
     * Searches Santri by name or Student ID keyword.
     */
    @Query("SELECT * FROM santri WHERE name LIKE '%' || :query || '%' OR student_id LIKE '%' || :query || '%' ORDER BY name ASC")
    fun searchSantriByName(query: String): Flow<List<SantriEntity>>

    /**
     * Filters Santri by status (e.g. "Aktif", "Lulus").
     */
    @Query("SELECT * FROM santri WHERE status = :status ORDER BY name ASC")
    fun getSantriByStatus(status: String): Flow<List<SantriEntity>>

    /**
     * Returns total count of registered Santri.
     */
    @Query("SELECT COUNT(*) FROM santri")
    fun getSantriCount(): Flow<Int>

    /**
     * Inserts a single Santri. Replaces if collision occurs.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSantri(santri: SantriEntity)

    /**
     * Inserts multiple Santri records in a batch with transactional guarantee.
     */
    @Transaction
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(santriList: List<SantriEntity>)

    /**
     * Updates existing Santri information.
     */
    @Update
    suspend fun updateSantri(santri: SantriEntity)

    /**
     * Deletes a Santri record.
     */
    @Delete
    suspend fun deleteSantri(santri: SantriEntity)

    /**
     * Deletes a Santri by unique ID.
     */
    @Query("DELETE FROM santri WHERE id = :id")
    suspend fun deleteSantriById(id: String)

    /**
     * Deletes a Santri by Student ID / NIS.
     */
    @Query("DELETE FROM santri WHERE student_id = :studentId")
    suspend fun deleteSantriByStudentId(studentId: String)

    /**
     * Clears all Santri records from local database in atomic transaction.
     */
    @Transaction
    @Query("DELETE FROM santri")
    suspend fun deleteAllSantri()

    /**
     * Replaces all santri records atomically in a single transaction.
     */
    @Transaction
    suspend fun replaceAllSantri(santriList: List<SantriEntity>) {
        deleteAllSantri()
        insertAll(santriList)
    }
}
