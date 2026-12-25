package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Test migrasi Room [AppDatabase] (jalur 1 -> 7) yang berjalan sebagai unit test Robolectric.
 *
 * Setiap test menanam (seed) berkas database pada versi lama beserta baris penanda, lalu membuka
 * berkas yang sama melalui [FrameworkSQLiteOpenHelperFactory] dengan versi target sehingga
 * callback `onUpgrade` menjalankan objek Migration produksi yang sebenarnya. Migrasi 1->2 dan
 * 2->3 adalah no-op yang disengaja; sisanya diverifikasi menambah tabel/kolom yang benar tanpa
 * menghilangkan data lama. Kegagalan di sini berarti upgrade aplikasi akan crash atau kehilangan
 * data offline-first pengguna.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppDatabaseMigrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val seededNames = mutableSetOf<String>()

    @After
    fun cleanupSeededDatabases() {
        seededNames.forEach { runCatching { context.deleteDatabase(it) } }
    }

    private fun seedDatabase(name: String, version: Int, statements: List<String>): String {
        seededNames += name
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            statements.forEach { db.execSQL(it) }
            db.version = version
        }
        return file.absolutePath
    }

    private fun openMigrated(
        path: String,
        targetVersion: Int,
        migrate: (SupportSQLiteDatabase) -> Unit
    ): SupportSQLiteDatabase {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(path)
                .callback(object : SupportSQLiteOpenHelper.Callback(targetVersion) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {}
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        migrate(db)
                    }
                })
                .build()
        )
        return helper.writableDatabase
    }

    private fun columnsOf(db: SupportSQLiteDatabase, table: String): Set<String> {
        val result = mutableSetOf<String>()
        db.query("PRAGMA table_info(`$table`)").use { cursor ->
            val nameIndex = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                result += cursor.getString(nameIndex)
            }
        }
        return result
    }

    private fun tableExists(db: SupportSQLiteDatabase, table: String): Boolean =
        queryLong(db, "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = '$table'") > 0L

    private fun indexExists(db: SupportSQLiteDatabase, index: String): Boolean =
        queryLong(db, "SELECT COUNT(*) FROM sqlite_master WHERE type = 'index' AND name = '$index'") > 0L

    private fun queryLong(db: SupportSQLiteDatabase, sql: String): Long =
        db.query(sql).use { cursor ->
            cursor.moveToFirst()
            cursor.getLong(0)
        }

    private fun queryString(db: SupportSQLiteDatabase, sql: String): String? =
        db.query(sql).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }

    private val minimalSantriCreate =
        "CREATE TABLE `santri` (`id` TEXT NOT NULL, `student_id` TEXT NOT NULL, " +
            "`name` TEXT NOT NULL, PRIMARY KEY(`id`))"
    private val sentinelSantriInsert =
        "INSERT INTO `santri` (`id`, `student_id`, `name`) VALUES ('s1', 'SAN-001', 'Ahmad Sentinel')"

    private fun assertSentinelPreserved(db: SupportSQLiteDatabase) {
        assertEquals(
            "Ahmad Sentinel",
            queryString(db, "SELECT `name` FROM `santri` WHERE `id` = 's1'")
        )
    }

    @Test
    fun migration1To2_noOp_preservesExistingData() {
        val path = seedDatabase("mig_1_2.db", 1, listOf(minimalSantriCreate, sentinelSantriInsert))
        val db = openMigrated(path, 2) { AppDatabase.MIGRATION_1_2.migrate(it) }
        assertSentinelPreserved(db)
        db.close()
    }

    @Test
    fun migration2To3_noOp_preservesExistingData() {
        val path = seedDatabase("mig_2_3.db", 2, listOf(minimalSantriCreate, sentinelSantriInsert))
        val db = openMigrated(path, 3) { AppDatabase.MIGRATION_2_3.migrate(it) }
        assertSentinelPreserved(db)
        db.close()
    }

    @Test
    fun migration3To4_createsPocketMoneyInvoiceAndAttendanceTables() {
        val path = seedDatabase("mig_3_4.db", 3, listOf(minimalSantriCreate, sentinelSantriInsert))
        val db = openMigrated(path, 4) { AppDatabase.MIGRATION_3_4.migrate(it) }

        assertTrue(tableExists(db, "pocket_money_transactions"))
        assertTrue(tableExists(db, "invoices"))
        assertTrue(tableExists(db, "attendance_records"))
        assertTrue(indexExists(db, "index_pocket_money_transactions_student_id"))
        assertTrue(indexExists(db, "index_invoices_student_id"))
        assertTrue(indexExists(db, "index_attendance_records_student_id"))
        assertSentinelPreserved(db)
        db.close()
    }

    @Test
    fun migration4To5_addsSyncColumnsWithZeroDefaults() {
        val path = seedDatabase(
            "mig_4_5.db", 4,
            listOf(
                minimalSantriCreate,
                sentinelSantriInsert,
                // Tabel-tabel ini dibuat oleh MIGRATION_3_4 yang sudah menyertakan `updated_at`;
                // MIGRATION_4_5 karenanya hanya menambahkan `is_synced` ke ketiganya.
                "CREATE TABLE `pocket_money_transactions` (`id` TEXT NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                "CREATE TABLE `invoices` (`id` TEXT NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                "CREATE TABLE `attendance_records` (`id` TEXT NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`))"
            )
        )
        val db = openMigrated(path, 5) { AppDatabase.MIGRATION_4_5.migrate(it) }

        // `santri` memperoleh updated_at sekaligus is_synced dari migrasi ini.
        val santriColumns = columnsOf(db, "santri")
        assertTrue("santri.updated_at harus ada", "updated_at" in santriColumns)
        assertTrue("santri.is_synced harus ada", "is_synced" in santriColumns)
        // Ketiga tabel lain mempertahankan updated_at bawaan skema 3->4 dan memperoleh is_synced.
        for (table in listOf("pocket_money_transactions", "invoices", "attendance_records")) {
            val columns = columnsOf(db, table)
            assertTrue("$table.updated_at harus tetap ada", "updated_at" in columns)
            assertTrue("$table.is_synced harus ada", "is_synced" in columns)
        }
        assertEquals(
            0L,
            queryLong(db, "SELECT `updated_at` FROM `santri` WHERE `id` = 's1'")
        )
        assertEquals(
            0L,
            queryLong(db, "SELECT `is_synced` FROM `santri` WHERE `id` = 's1'")
        )
        assertSentinelPreserved(db)
        db.close()
    }

    @Test
    fun migration5To6_addsSchoolInfaqAmountWithDefault100000() {
        val path = seedDatabase(
            "mig_5_6.db", 5,
            listOf(
                "CREATE TABLE `santri` (`id` TEXT NOT NULL, `student_id` TEXT NOT NULL, " +
                    "`name` TEXT NOT NULL, `updated_at` INTEGER NOT NULL DEFAULT 0, " +
                    "`is_synced` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))",
                sentinelSantriInsert
            )
        )
        val db = openMigrated(path, 6) { AppDatabase.MIGRATION_5_6.migrate(it) }

        assertTrue("school_infaq_amount" in columnsOf(db, "santri"))
        assertEquals(
            100_000L,
            queryLong(db, "SELECT `school_infaq_amount` FROM `santri` WHERE `id` = 's1'")
        )
        assertSentinelPreserved(db)
        db.close()
    }

    @Test
    fun migration6To7_createsTahfidzTablesWithIndexes() {
        val path = seedDatabase("mig_6_7.db", 6, listOf(minimalSantriCreate, sentinelSantriInsert))
        val db = openMigrated(path, 7) { AppDatabase.MIGRATION_6_7.migrate(it) }

        for (table in listOf("tbl_santri", "tbl_ustadz", "tbl_wali", "tbl_setoran_harian", "tbl_diskusi_privat")) {
            assertTrue("tabel $table harus dibuat migrasi 6->7", tableExists(db, table))
        }
        assertTrue(indexExists(db, "index_tbl_santri_nis"))
        assertTrue(indexExists(db, "index_tbl_ustadz_username"))
        assertTrue(indexExists(db, "index_tbl_setoran_harian_tanggal"))
        assertSentinelPreserved(db)
        db.close()
    }

    @Test
    fun migrationChain3To7_endToEnd_preservesDataAndAppliesEveryStep() {
        val path = seedDatabase("mig_chain_3_7.db", 3, listOf(minimalSantriCreate, sentinelSantriInsert))
        val db = openMigrated(path, 7) { sqlite ->
            AppDatabase.MIGRATION_3_4.migrate(sqlite)
            AppDatabase.MIGRATION_4_5.migrate(sqlite)
            AppDatabase.MIGRATION_5_6.migrate(sqlite)
            AppDatabase.MIGRATION_6_7.migrate(sqlite)
        }

        val santriColumns = columnsOf(db, "santri")
        assertTrue("updated_at" in santriColumns)
        assertTrue("is_synced" in santriColumns)
        assertTrue("school_infaq_amount" in santriColumns)
        assertTrue(tableExists(db, "pocket_money_transactions"))
        assertTrue(tableExists(db, "invoices"))
        assertTrue(tableExists(db, "attendance_records"))
        assertTrue(tableExists(db, "tbl_santri"))
        assertTrue(tableExists(db, "tbl_setoran_harian"))
        assertEquals(
            100_000L,
            queryLong(db, "SELECT `school_infaq_amount` FROM `santri` WHERE `id` = 's1'")
        )
        assertSentinelPreserved(db)
        db.close()
    }

    @Test
    fun currentSchema_containsAllEntityTables() {
        val expectedTables = setOf(
            "santri",
            "santri_class",
            "monthly_fee_tariff",
            "pocket_money_transactions",
            "invoices",
            "attendance_records",
            "tbl_santri",
            "tbl_ustadz",
            "tbl_wali",
            "tbl_setoran_harian",
            "tbl_diskusi_privat"
        )
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val sqlite = db.openHelper.writableDatabase
            val missing = expectedTables.filterNot { tableExists(sqlite, it) }
            assertTrue("Tabel entitas hilang dari skema saat ini: $missing", missing.isEmpty())
        } finally {
            db.close()
        }
    }
}
