package com.example.util

import android.content.Context
import android.util.Log
import androidx.security.crypto.EncryptedFile
import androidx.security.crypto.MasterKey
import androidx.work.*
import com.example.BuildConfig
import com.example.data.local.entity.MonthlyFeeTariffEntity
import com.example.data.model.*
import com.example.service.AutoBackupWorker
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Comprehensive Data Backup model encompassing ALL dataset tables across SIMP Al-Mustaqim.
 */
data class DatabaseBackup(
    val santri: List<Student> = emptyList(),
    val transactions: List<PocketMoneyTransaction> = emptyList(),
    val pocketMoneyAuditLogs: List<PocketMoneyAuditLog> = emptyList(),
    val attendanceRecords: List<AttendanceRecord> = emptyList(),
    val madinAttendanceRecords: List<MadinAttendanceRecord> = emptyList(),
    val schoolAttendanceRecords: List<SchoolAttendanceRecord> = emptyList(),
    val leaveRequests: List<LeaveRequest> = emptyList(),
    val auditLogs: List<AuditLog> = emptyList(),
    val invoices: List<Invoice> = emptyList(),
    val hafalanRecords: List<HafalanRecord> = emptyList(),
    val announcements: List<Announcement> = emptyList(),
    val takziranList: List<TakziranItem> = emptyList(),
    val disciplineViolations: List<DisciplineViolationItem> = emptyList(),
    val disciplineAchievements: List<DisciplineAchievementItem> = emptyList(),
    val piketAssignments: List<DormPiketAssignment> = emptyList(),
    val customScoreModifiers: Map<String, Double> = emptyMap(),
    val healthRecords: List<HealthRecord> = emptyList(),
    val laundryItems: List<LaundryItem> = emptyList(),
    val paymentProofs: List<PaymentProofSubmission> = emptyList(),
    val managedUsers: List<UserProfile> = emptyList(),
    val receipts: List<Receipt> = emptyList(),
    val rfidCards: Map<String, StudentRfidCard> = emptyMap(),
    val dormRooms: List<DormRoom> = emptyList(),
    val madinScores: List<MadinScoreRecord> = emptyList(),
    val operationalExpenses: List<OperationalExpense> = emptyList(),
    val consulateRegions: List<ConsulateRegion> = emptyList(),
    val mudikFleets: List<MudikFleet> = emptyList(),
    val mudikPassengers: List<MudikPassenger> = emptyList(),
    val masterTeachers: List<MasterTeacher> = emptyList(),
    val masterKitabs: List<MasterKitab> = emptyList(),
    val madinClassConfigs: List<MadinClassConfig> = emptyList(),
    val weeklyAttendanceArchives: List<WeeklyAttendanceArchive> = emptyList(),
    val sambanganTickets: List<SambanganVisitTicket> = emptyList(),
    val completedMutabaahIds: List<String> = emptyList(),
    val studentDailyDays: Map<String, List<Int>> = emptyMap(),
    val superAdminWidgetConfigs: List<com.example.ui.components.SuperAdminWidgetConfig> = emptyList(),
    val institutionSettings: InstitutionSettings? = null,
    val monthlyFeeTariff: MonthlyFeeTariffEntity? = null,
    val monthlyFeeConfig: MonthlyFeeConfig? = null,
    val dailyLessons: List<DailyLesson> = emptyList(),
    val madinSessions: List<MadinSession> = emptyList(),
    val paymentGatewayTransactions: List<PaymentGatewayTransaction> = emptyList(),
    val paymentTransactions: List<PaymentTransaction> = emptyList(),
    val disciplineRecords: List<DisciplineRecord> = emptyList(),
    val prayerTimes: List<PrayerTime> = emptyList(),
    val isAutoFillAttendanceEnabled: Boolean = true,
    val weeklyAutoDeduct2rbEnabled: Boolean = true,
    val snapshotVersion: Int = 2,
    val timestamp: Long = System.currentTimeMillis()
) {
    val totalRecordsCount: Int
        get() = santri.size + transactions.size + attendanceRecords.size +
                madinAttendanceRecords.size + schoolAttendanceRecords.size +
                leaveRequests.size + auditLogs.size + invoices.size +
                hafalanRecords.size + takziranList.size + disciplineViolations.size +
                disciplineAchievements.size + piketAssignments.size + healthRecords.size +
                laundryItems.size + paymentProofs.size + managedUsers.size +
                receipts.size + rfidCards.size + dormRooms.size + madinScores.size +
                operationalExpenses.size + consulateRegions.size + mudikFleets.size +
                mudikPassengers.size + masterTeachers.size + masterKitabs.size +
                madinClassConfigs.size + weeklyAttendanceArchives.size + sambanganTickets.size
}

class BackupManager(private val context: Context) {
    private val adapter get() = sharedDatabaseBackupAdapter

    fun toJson(backup: DatabaseBackup): String = adapter.toJson(backup)

    fun fromJson(json: String): DatabaseBackup? = runCatching { adapter.fromJson(json) }.getOrNull()

    private val appContext: Context = context.applicationContext ?: context

    private fun getBackupDir(): File {
        val dir = File(appContext.getExternalFilesDir(null) ?: appContext.filesDir, "backups")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    private val cachedMasterKey: MasterKey by lazy {
        MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
    }

    private fun getMasterKey(): MasterKey = cachedMasterKey

    private fun getEncryptedFile(file: File): EncryptedFile {
        return EncryptedFile.Builder(
            appContext,
            file,
            getMasterKey(),
            EncryptedFile.FileEncryptionScheme.AES256_GCM_HKDF_4KB
        ).build()
    }

    /**
     * Exports and secures the full JSON backup dataset using AndroidX Security Crypto (EncryptedFile).
     * Prevents sensitive student and financial data from being exposed as plaintext in device storage.
     */
    fun exportBackup(backup: DatabaseBackup, fileName: String): File {
        return exportBackupJson(adapter.toJson(backup), fileName)
    }

    internal fun resolveSafeBackupFile(fileName: String): File {
        val cleaned = fileName.trim()
        require(cleaned.isNotEmpty()) { "Nama file backup tidak boleh kosong." }
        require(!cleaned.contains("/") && !cleaned.contains("\\") && !cleaned.contains("..")) {
            "Nama file backup tidak valid: path traversal ditolak."
        }
        val baseDir = getBackupDir().canonicalFile
        val resolved = File(baseDir, cleaned).canonicalFile
        require(resolved.parentFile == baseDir && resolved.path.startsWith(baseDir.path + File.separator)) {
            "Lokasi file backup berada di luar direktori backups."
        }
        return resolved
    }

    fun exportBackupJson(json: String, fileName: String): File {
        val file = resolveSafeBackupFile(fileName)
        if (file.exists()) {
            file.delete()
        }
        val bytes = json.toByteArray(Charsets.UTF_8)
        try {
            val encryptedFile = getEncryptedFile(file)
            encryptedFile.openFileOutput().use { output ->
                output.write(bytes)
            }
            return file
        } catch (t: Throwable) {
            Log.e("BackupManager", "Failed to write encrypted backup file ${file.name}", t)
            if (BuildConfig.DEBUG) {
                FileOutputStream(file).use { it.write(bytes) }
                return file
            }
            throw SecurityException("Gagal mengenkripsi berkas cadangan lokal. Penyimpanan plaintext dibatalkan.", t)
        }
    }

    fun performAutoBackup(backup: DatabaseBackup, keepMaxFiles: Int = 15): File {
        return performAutoBackupJson(adapter.toJson(backup), keepMaxFiles)
    }

    fun performAutoBackupJson(json: String, keepMaxFiles: Int = 15): File {
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val fileName = "auto_backup_SIMP_$timeStamp.json"
        val file = exportBackupJson(json, fileName)

        // Always write latest auto-sync snapshot as well
        exportBackupJson(json, AUTO_SYNC_SNAPSHOT_FILENAME)

        // Automatically clean up old backup archives to prevent storage clutter
        cleanupOldAutoBackups(keepMaxFiles)

        return file
    }

    fun saveAutoSyncSnapshotJson(json: String): File {
        return exportBackupJson(json, AUTO_SYNC_SNAPSHOT_FILENAME)
    }

    fun loadLatestAutoSyncSnapshot(): DatabaseBackup? {
        return try {
            val file = File(getBackupDir(), AUTO_SYNC_SNAPSHOT_FILENAME)
            if (!file.exists()) return null
            importBackup(file)
        } catch (_: Throwable) {
            null
        }
    }

    fun listBackupFiles(): List<File> {
        val dir = getBackupDir()
        val primaryFiles = dir.listFiles { file ->
            file.isFile && file.name.endsWith(".json")
        }?.toList() ?: emptyList()

        val parentDir = context.getExternalFilesDir(null) ?: context.filesDir
        val rootFiles = parentDir.listFiles { file ->
            file.isFile && file.name.endsWith(".json")
        }?.toList() ?: emptyList()

        return (primaryFiles + rootFiles).distinctBy { it.name }.sortedByDescending { it.lastModified() }
    }

    fun cleanupOldAutoBackups(keepMaxFiles: Int = 15) {
        val autoBackupFiles = listBackupFiles().filter { it.name.startsWith("auto_backup_SIMP_") }
        if (autoBackupFiles.size > keepMaxFiles) {
            val toDelete = autoBackupFiles.drop(keepMaxFiles)
            toDelete.forEach { file ->
                runCatching { file.delete() }
            }
        }
    }

    fun deleteBackupFile(file: File): Boolean {
        return runCatching { file.delete() }.getOrDefault(false)
    }

    fun deleteAllBackupHistoryFiles(excludeAutoSyncSnapshot: Boolean = true): Int {
        var deleted = 0
        listBackupFiles().forEach { file ->
            if (excludeAutoSyncSnapshot && file.name == AUTO_SYNC_SNAPSHOT_FILENAME) {
                return@forEach
            }
            if (runCatching { file.delete() }.getOrDefault(false)) {
                deleted++
            }
        }
        return deleted
    }

    /**
     * Imports a backup file, seamlessly supporting both AES-256 EncryptedFile backups
     * and legacy unencrypted JSON backup archives for backward compatibility.
     */
    fun importBackup(file: File): DatabaseBackup? {
        if (!file.exists()) return null
        return try {
            val json = runCatching {
                val encryptedFile = getEncryptedFile(file)
                encryptedFile.openFileInput().use { input ->
                    input.readBytes().toString(Charsets.UTF_8)
                }
            }.getOrElse {
                file.readText(Charsets.UTF_8)
            }
            adapter.fromJson(json)
        } catch (_: Throwable) {
            null
        }
    }

    fun scheduleWorkManagerAutoBackup(intervalHours: Long) {
        runCatching {
            if (intervalHours <= 0) {
                WorkManager.getInstance(appContext).cancelUniqueWork(AutoBackupWorker.WORK_NAME)
                return
            }

            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()

            val periodicWork = PeriodicWorkRequestBuilder<AutoBackupWorker>(
                intervalHours, TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
                AutoBackupWorker.WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                periodicWork
            )
        }
    }

    fun cancelWorkManagerAutoBackup() {
        runCatching {
            WorkManager.getInstance(appContext).cancelUniqueWork(AutoBackupWorker.WORK_NAME)
        }
    }

    companion object {
        const val AUTO_SYNC_SNAPSHOT_FILENAME = "auto_sync_snapshot_latest.json"

        private val sharedMoshi: Moshi by lazy {
            Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
        }

        private val sharedDatabaseBackupAdapter by lazy {
            sharedMoshi.adapter(DatabaseBackup::class.java)
        }
    }
}
