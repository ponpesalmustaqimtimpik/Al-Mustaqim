package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.data.local.entity.InvoiceEntity
import kotlinx.coroutines.flow.Flow

/**
 * DAO for offline local persistence of student syahriah invoices.
 */
@Dao
interface InvoiceDao {

    @Query("SELECT * FROM invoices ORDER BY updated_at DESC")
    fun getAllInvoices(): Flow<List<InvoiceEntity>>

    @Query("SELECT * FROM invoices ORDER BY updated_at DESC")
    suspend fun getAllInvoicesSync(): List<InvoiceEntity>

    @Query("SELECT * FROM invoices WHERE student_id = :studentId ORDER BY updated_at DESC")
    fun getInvoicesByStudent(studentId: String): Flow<List<InvoiceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInvoice(invoice: InvoiceEntity)

    @Transaction
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(invoices: List<InvoiceEntity>)

    @Query("SELECT * FROM invoices WHERE is_synced = 0 ORDER BY updated_at ASC")
    suspend fun getUnsyncedInvoices(): List<InvoiceEntity>

    @Query("SELECT COUNT(*) FROM invoices WHERE is_synced = 0")
    fun observeUnsyncedCount(): Flow<Int>

    @Query("UPDATE invoices SET is_synced = 1 WHERE id IN (:ids)")
    suspend fun markAsSynced(ids: List<String>)

    @Query("DELETE FROM invoices WHERE id = :id")
    suspend fun deleteById(id: String)

    @Transaction
    @Query("DELETE FROM invoices")
    suspend fun deleteAll()
}
