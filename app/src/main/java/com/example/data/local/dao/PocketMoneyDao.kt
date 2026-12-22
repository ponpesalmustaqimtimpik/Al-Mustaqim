package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.data.local.entity.PocketMoneyTransactionEntity
import kotlinx.coroutines.flow.Flow

/**
 * DAO for offline local persistence of student pocket money transactions.
 */
@Dao
interface PocketMoneyDao {

    @Query("SELECT * FROM pocket_money_transactions ORDER BY updated_at DESC")
    fun getAllTransactions(): Flow<List<PocketMoneyTransactionEntity>>

    @Query("SELECT * FROM pocket_money_transactions ORDER BY updated_at DESC")
    suspend fun getAllTransactionsSync(): List<PocketMoneyTransactionEntity>

    @Query("SELECT * FROM pocket_money_transactions WHERE student_id = :studentId ORDER BY updated_at DESC")
    fun getTransactionsByStudent(studentId: String): Flow<List<PocketMoneyTransactionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransaction(transaction: PocketMoneyTransactionEntity)

    @Transaction
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(transactions: List<PocketMoneyTransactionEntity>)

    @Query("SELECT * FROM pocket_money_transactions WHERE is_synced = 0 ORDER BY updated_at ASC")
    suspend fun getUnsyncedTransactions(): List<PocketMoneyTransactionEntity>

    @Query("SELECT COUNT(*) FROM pocket_money_transactions WHERE is_synced = 0")
    fun observeUnsyncedCount(): Flow<Int>

    @Query("UPDATE pocket_money_transactions SET is_synced = 1 WHERE id IN (:ids)")
    suspend fun markAsSynced(ids: List<String>)

    @Query("DELETE FROM pocket_money_transactions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Transaction
    @Query("DELETE FROM pocket_money_transactions")
    suspend fun deleteAll()
}
