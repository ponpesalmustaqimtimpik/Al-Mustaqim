package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.data.local.entity.MonthlyFeeTariffEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object (DAO) for persisting and retrieving custom monthly fee tariff nominals.
 */
@Dao
interface MonthlyFeeTariffDao {

    @Query("SELECT * FROM monthly_fee_tariff WHERE id = 1 LIMIT 1")
    fun getActiveTariff(): Flow<MonthlyFeeTariffEntity?>

    @Query("SELECT * FROM monthly_fee_tariff WHERE id = 1 LIMIT 1")
    suspend fun getActiveTariffSync(): MonthlyFeeTariffEntity?

    @Transaction
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateTariff(tariff: MonthlyFeeTariffEntity)

    @Transaction
    @Query("DELETE FROM monthly_fee_tariff")
    suspend fun clearTariff()
}
