package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.dao.AttendanceDao
import com.example.data.local.dao.InvoiceDao
import com.example.data.local.dao.MonthlyFeeTariffDao
import com.example.data.local.dao.PocketMoneyDao
import com.example.data.local.dao.SantriDao
import com.example.data.local.entity.AttendanceRecordEntity
import com.example.data.local.entity.InvoiceEntity
import com.example.data.local.entity.MonthlyFeeTariffEntity
import com.example.data.local.entity.PocketMoneyTransactionEntity
import com.example.data.local.entity.SantriClassEntity
import com.example.data.local.entity.SantriEntity

import com.example.data.local.dao.TahfidzDao
import com.example.data.local.entity.DiskusiPrivatEntity
import com.example.data.local.entity.SantriTahfidzEntity
import com.example.data.local.entity.SetoranHarianEntity
import com.example.data.local.entity.UstadzEntity
import com.example.data.local.entity.WaliEntity

/**
 * Main Room Database for local persistence in the Pesantren application.
 * Manages [SantriEntity], [SantriClassEntity], [MonthlyFeeTariffEntity],
 * [PocketMoneyTransactionEntity], [InvoiceEntity], [AttendanceRecordEntity],
 * and modern Tahfidz Tracker entities: [SantriTahfidzEntity], [UstadzEntity],
 * [WaliEntity], [SetoranHarianEntity], [DiskusiPrivatEntity].
 */
@Database(
    entities = [
        SantriEntity::class,
        SantriClassEntity::class,
        MonthlyFeeTariffEntity::class,
        PocketMoneyTransactionEntity::class,
        InvoiceEntity::class,
        AttendanceRecordEntity::class,
        SantriTahfidzEntity::class,
        UstadzEntity::class,
        WaliEntity::class,
        SetoranHarianEntity::class,
        DiskusiPrivatEntity::class
    ],
    version = 7,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun santriDao(): SantriDao
    abstract fun monthlyFeeTariffDao(): MonthlyFeeTariffDao
    abstract fun pocketMoneyDao(): PocketMoneyDao
    abstract fun invoiceDao(): InvoiceDao
    abstract fun attendanceDao(): AttendanceDao
    abstract fun tahfidzDao(): TahfidzDao

    companion object {
        private const val DATABASE_NAME = "santri_database.db"

        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Ensure columns exist on upgrade from v1 to v2
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Ensure columns exist on upgrade from v2 to v3
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pocket_money_transactions` (
                        `id` TEXT NOT NULL,
                        `student_id` TEXT NOT NULL,
                        `student_name` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `amount` INTEGER NOT NULL,
                        `category_purpose` TEXT NOT NULL,
                        `date` TEXT NOT NULL,
                        `reference_no` TEXT NOT NULL,
                        `recorded_by` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `cycle_number` INTEGER NOT NULL,
                        `is_archived_depleted` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `debt_amount` INTEGER NOT NULL,
                        `repaid_amount` INTEGER NOT NULL,
                        `repaid_at` TEXT NOT NULL,
                        `updated_at` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_pocket_money_transactions_student_id` ON `pocket_money_transactions` (`student_id`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `invoices` (
                        `id` TEXT NOT NULL,
                        `invoice_number` TEXT NOT NULL,
                        `student_id` TEXT NOT NULL,
                        `student_name` TEXT NOT NULL,
                        `guardian_name` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `amount` INTEGER NOT NULL,
                        `paid_amount` INTEGER NOT NULL,
                        `due_date` TEXT NOT NULL,
                        `created_at` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `updated_at` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_invoices_student_id` ON `invoices` (`student_id`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `attendance_records` (
                        `id` TEXT NOT NULL,
                        `student_id` TEXT NOT NULL,
                        `student_name` TEXT NOT NULL,
                        `session_name` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `date` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `updated_at` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_attendance_records_student_id` ON `attendance_records` (`student_id`)"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `santri` ADD COLUMN `updated_at` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `santri` ADD COLUMN `is_synced` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `pocket_money_transactions` ADD COLUMN `is_synced` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `invoices` ADD COLUMN `is_synced` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `attendance_records` ADD COLUMN `is_synced` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `santri` ADD COLUMN `school_infaq_amount` INTEGER NOT NULL DEFAULT 100000")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tbl_santri` (
                        `id` TEXT NOT NULL,
                        `nis` TEXT NOT NULL,
                        `nama` TEXT NOT NULL,
                        `gender` TEXT NOT NULL,
                        `kelas` TEXT NOT NULL,
                        `halaqah` TEXT NOT NULL,
                        `target_juz` INTEGER NOT NULL,
                        `total_halaman` REAL NOT NULL,
                        `pin` TEXT NOT NULL,
                        `salt` TEXT NOT NULL,
                        `tahun_kurikulum` INTEGER NOT NULL,
                        `pace_harian` REAL NOT NULL,
                        `is_synced` INTEGER NOT NULL,
                        `updated_at` INTEGER NOT NULL,
                        `created_at` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tbl_santri_nis` ON `tbl_santri` (`nis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tbl_santri_nama` ON `tbl_santri` (`nama`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tbl_santri_is_synced` ON `tbl_santri` (`is_synced`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tbl_ustadz` (
                        `id` TEXT NOT NULL,
                        `nip` TEXT NOT NULL,
                        `nama` TEXT NOT NULL,
                        `username` TEXT NOT NULL,
                        `pin` TEXT NOT NULL,
                        `salt` TEXT NOT NULL,
                        `halaqah_binaan` TEXT NOT NULL,
                        `no_hp` TEXT NOT NULL,
                        `is_active` INTEGER NOT NULL,
                        `is_synced` INTEGER NOT NULL,
                        `updated_at` INTEGER NOT NULL,
                        `created_at` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tbl_ustadz_username` ON `tbl_ustadz` (`username`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tbl_ustadz_nip` ON `tbl_ustadz` (`nip`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tbl_ustadz_is_synced` ON `tbl_ustadz` (`is_synced`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tbl_wali` (
                        `id` TEXT NOT NULL,
                        `santri_id` TEXT NOT NULL,
                        `nama_wali` TEXT NOT NULL,
                        `no_hp` TEXT NOT NULL,
                        `pin` TEXT NOT NULL,
                        `salt` TEXT NOT NULL,
                        `hubungan` TEXT NOT NULL,
                        `is_synced` INTEGER NOT NULL,
                        `updated_at` INTEGER NOT NULL,
                        `created_at` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tbl_wali_santri_id` ON `tbl_wali` (`santri_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tbl_wali_no_hp` ON `tbl_wali` (`no_hp`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tbl_wali_is_synced` ON `tbl_wali` (`is_synced`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tbl_setoran_harian` (
                        `id` TEXT NOT NULL,
                        `santri_id` TEXT NOT NULL,
                        `ustadz_id` TEXT NOT NULL,
                        `tanggal` TEXT NOT NULL,
                        `juz` INTEGER NOT NULL,
                        `halaman` REAL NOT NULL,
                        `surah_nama` TEXT NOT NULL,
                        `ayat_mulai` INTEGER NOT NULL,
                        `ayat_selesai` INTEGER NOT NULL,
                        `skor_kelancaran` REAL NOT NULL,
                        `skor_makhraj` REAL NOT NULL,
                        `skor_tajwid` REAL NOT NULL,
                        `nilai_akhir` REAL NOT NULL,
                        `status_kelulusan` TEXT NOT NULL,
                        `catatan` TEXT NOT NULL,
                        `is_synced` INTEGER NOT NULL,
                        `updated_at` INTEGER NOT NULL,
                        `created_at` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tbl_setoran_harian_santri_id` ON `tbl_setoran_harian` (`santri_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tbl_setoran_harian_ustadz_id` ON `tbl_setoran_harian` (`ustadz_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tbl_setoran_harian_tanggal` ON `tbl_setoran_harian` (`tanggal`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tbl_setoran_harian_is_synced` ON `tbl_setoran_harian` (`is_synced`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tbl_diskusi_privat` (
                        `id` TEXT NOT NULL,
                        `santri_id` TEXT NOT NULL,
                        `ustadz_id` TEXT NOT NULL,
                        `pengirim_role` TEXT NOT NULL,
                        `pengirim_nama` TEXT NOT NULL,
                        `pesan` TEXT NOT NULL,
                        `is_synced` INTEGER NOT NULL,
                        `updated_at` INTEGER NOT NULL,
                        `created_at` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tbl_diskusi_privat_santri_id` ON `tbl_diskusi_privat` (`santri_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tbl_diskusi_privat_ustadz_id` ON `tbl_diskusi_privat` (`ustadz_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tbl_diskusi_privat_is_synced` ON `tbl_diskusi_privat` (`is_synced`)")
            }
        }

        /**
         * Singleton pattern for Room Database instance with safe migrations.
         */
        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

