package com.example.data.local.dao

import androidx.room.*
import com.example.data.local.entity.DiskusiPrivatEntity
import com.example.data.local.entity.SantriTahfidzEntity
import com.example.data.local.entity.SetoranHarianEntity
import com.example.data.local.entity.UstadzEntity
import com.example.data.local.entity.WaliEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object untuk Modul Tahfidz MTsT Al-Mustaqim.
 * Menyediakan operasi Room CRUD, pemantauan Flow reaktif,
 * query transaksi offline-first, dan metode update flag isSynced.
 */
@Dao
interface TahfidzDao {

    // =========================================================================
    // 1. TBL_SANTRI OPERATIONS
    // =========================================================================

    @Upsert
    suspend fun upsertSantri(santri: SantriTahfidzEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSantriList(list: List<SantriTahfidzEntity>)

    @Query("SELECT * FROM tbl_santri WHERE id = :id LIMIT 1")
    suspend fun getSantriById(id: String): SantriTahfidzEntity?

    @Query("SELECT * FROM tbl_santri WHERE nis = :nis LIMIT 1")
    suspend fun getSantriByNis(nis: String): SantriTahfidzEntity?

    @Query("SELECT * FROM tbl_santri ORDER BY nama ASC")
    fun getAllSantriFlow(): Flow<List<SantriTahfidzEntity>>

    @Query("SELECT * FROM tbl_santri WHERE gender = :gender ORDER BY nama ASC")
    fun getSantriByGenderFlow(gender: String): Flow<List<SantriTahfidzEntity>>

    @Query("UPDATE tbl_santri SET total_halaman = :totalHalaman, is_synced = :isSynced, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateSantriProgress(
        id: String,
        totalHalaman: Double,
        isSynced: Boolean,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE tbl_santri SET pin = :pin, salt = :salt, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateSantriPin(
        id: String,
        pin: String,
        salt: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("SELECT * FROM tbl_santri WHERE is_synced = 0")
    suspend fun getUnsyncedSantri(): List<SantriTahfidzEntity>

    @Query("UPDATE tbl_santri SET is_synced = 1, updated_at = :timestamp WHERE id = :id")
    suspend fun markSantriSynced(id: String, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE tbl_santri SET is_synced = 0 WHERE id = :id")
    suspend fun markSantriUnsynced(id: String)

    // =========================================================================
    // 2. TBL_USTADZ OPERATIONS
    // =========================================================================

    @Upsert
    suspend fun upsertUstadz(ustadz: UstadzEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUstadzList(list: List<UstadzEntity>)

    @Query("SELECT * FROM tbl_ustadz WHERE id = :id LIMIT 1")
    suspend fun getUstadzById(id: String): UstadzEntity?

    @Query("SELECT * FROM tbl_ustadz WHERE username = :username LIMIT 1")
    suspend fun getUstadzByUsername(username: String): UstadzEntity?

    @Query("SELECT * FROM tbl_ustadz WHERE nip = :nip LIMIT 1")
    suspend fun getUstadzByNip(nip: String): UstadzEntity?

    @Query("SELECT * FROM tbl_ustadz WHERE is_active = 1 ORDER BY nama ASC")
    fun getAllActiveUstadzFlow(): Flow<List<UstadzEntity>>

    @Query("UPDATE tbl_ustadz SET pin = :pin, salt = :salt, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateUstadzPin(
        id: String,
        pin: String,
        salt: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("SELECT * FROM tbl_ustadz WHERE is_synced = 0")
    suspend fun getUnsyncedUstadz(): List<UstadzEntity>

    @Query("UPDATE tbl_ustadz SET is_synced = 1, updated_at = :timestamp WHERE id = :id")
    suspend fun markUstadzSynced(id: String, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE tbl_ustadz SET is_synced = 0 WHERE id = :id")
    suspend fun markUstadzUnsynced(id: String)

    // =========================================================================
    // 3. TBL_WALI OPERATIONS
    // =========================================================================

    @Upsert
    suspend fun upsertWali(wali: WaliEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWaliList(list: List<WaliEntity>)

    @Query("SELECT * FROM tbl_wali WHERE id = :id LIMIT 1")
    suspend fun getWaliById(id: String): WaliEntity?

    @Query("SELECT * FROM tbl_wali WHERE santri_id = :santriId LIMIT 1")
    suspend fun getWaliBySantriId(santriId: String): WaliEntity?

    @Query("SELECT * FROM tbl_wali WHERE no_hp = :noHp LIMIT 1")
    suspend fun getWaliByNoHp(noHp: String): WaliEntity?

    @Query("UPDATE tbl_wali SET pin = :pin, salt = :salt, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateWaliPin(
        id: String,
        pin: String,
        salt: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("SELECT * FROM tbl_wali WHERE is_synced = 0")
    suspend fun getUnsyncedWali(): List<WaliEntity>

    @Query("UPDATE tbl_wali SET is_synced = 1, updated_at = :timestamp WHERE id = :id")
    suspend fun markWaliSynced(id: String, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE tbl_wali SET is_synced = 0 WHERE id = :id")
    suspend fun markWaliUnsynced(id: String)

    // =========================================================================
    // 4. TBL_SETORAN_HARIAN OPERATIONS
    // =========================================================================

    @Upsert
    suspend fun upsertSetoran(setoran: SetoranHarianEntity)

    @Query("SELECT * FROM tbl_setoran_harian WHERE id = :id LIMIT 1")
    suspend fun getSetoranById(id: String): SetoranHarianEntity?

    @Query("SELECT * FROM tbl_setoran_harian WHERE santri_id = :santriId ORDER BY created_at DESC")
    fun getSetoranBySantriFlow(santriId: String): Flow<List<SetoranHarianEntity>>

    @Query("SELECT * FROM tbl_setoran_harian ORDER BY created_at DESC")
    fun getAllSetoranFlow(): Flow<List<SetoranHarianEntity>>

    @Query("SELECT * FROM tbl_setoran_harian WHERE is_synced = 0")
    suspend fun getUnsyncedSetoran(): List<SetoranHarianEntity>

    @Query("UPDATE tbl_setoran_harian SET is_synced = 1, updated_at = :timestamp WHERE id = :id")
    suspend fun markSetoranSynced(id: String, timestamp: Long = System.currentTimeMillis())

    @Query("SELECT COALESCE(SUM(halaman), 0.0) FROM tbl_setoran_harian WHERE santri_id = :santriId AND status_kelulusan = 'LULUS'")
    suspend fun getTotalHalamanLulusBySantri(santriId: String): Double

    @Query("SELECT COUNT(*) FROM tbl_setoran_harian WHERE is_synced = 0")
    fun observeUnsyncedSetoranCount(): Flow<Int>

    // =========================================================================
    // 5. TBL_DISKUSI_PRIVAT OPERATIONS
    // =========================================================================

    @Upsert
    suspend fun upsertDiskusi(diskusi: DiskusiPrivatEntity)

    @Query("SELECT * FROM tbl_diskusi_privat WHERE santri_id = :santriId ORDER BY created_at ASC")
    fun getDiskusiBySantriFlow(santriId: String): Flow<List<DiskusiPrivatEntity>>

    @Query("SELECT * FROM tbl_diskusi_privat WHERE is_synced = 0")
    suspend fun getUnsyncedDiskusi(): List<DiskusiPrivatEntity>

    @Query("UPDATE tbl_diskusi_privat SET is_synced = 1, updated_at = :timestamp WHERE id = :id")
    suspend fun markDiskusiSynced(id: String, timestamp: Long = System.currentTimeMillis())
}
