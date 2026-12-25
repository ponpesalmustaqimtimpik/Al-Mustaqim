package com.example.data.model

import com.example.data.repository.UnifiedCloudConfig

data class AuditLog(
    val id: String,
    val timestamp: String,
    val actorName: String,
    val actorRole: String,
    val actionType: String, // e.g. "SETORAN_HAFALAN_APPROVED", "DANA_PAYMENT_VERIFIED", "INVOICE_CREATED", "LEAVE_REQUEST_APPROVED"
    val description: String
)

data class PocketMoneyAuditLog(
    val id: String,
    val timestamp: String,
    val studentId: String,
    val studentName: String,
    val studentNis: String,
    val className: String,
    val actorName: String,
    val actorRole: String,
    val transactionType: PocketMoneyType, // IN (Top Up) / OUT (Pengeluaran)
    val categoryPurpose: String, // "Top Up DANA Wali", "Jajan Kantin NFC", "Penarikan Tunai"
    val amount: Long,
    val previousBalance: Long,
    val newBalance: Long,
    val referenceNo: String,
    val notes: String = ""
)

data class Announcement(
    val id: String,
    val title: String,
    val content: String,
    val date: String,
    val author: String,
    val category: String, // "Pengumuman Umum", "Kajian Akbar", "Jadwal Libur"
    val isImportant: Boolean = false
)

data class InstitutionSettings(
    val institutionName: String = "Pondok Pesantren Al-Mustaqim",
    val motto: String = "Mencetak Generasi Qur'ani, Berakhlak Mulia & Mandiri",
    val address: String = "Dusun Timpik, RT 03 / RW 09, Kec. Susukan, Kab. Semarang, Jawa Tengah 50777",
    val email: String = UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL,
    val phone: String = "+62 813-2890-4412",
    val leaderName: String = "Dr. K.H. Ahmad Mustaqim",
    val academicYear: String = "2026/2027",
    val danaMerchantId: String = "DANA-MERCHANT-ALMUSTAQIM-ID",
    val danaMerchantName: String = "PP AL-MUSTAQIM OFFICIAL",
    val qrisMid: String = "ID1020269988771"
)

enum class AutoSyncStatus(val label: String) {
    REALTIME_ACTIVE("Sync Aktif"),
    SYNCING("Proses Sync..."),
    SYNCED("Tersinkron"),
    ACCOUNT_CONFIGURED_PENDING_AUTH("Akun Siap"),
    PAUSED("Dijeda"),
    OFFLINE_CACHE("Mode Lokal")
}

data class ConnectedSyncDevice(
    val deviceId: String = "",
    val deviceName: String = "",
    val accountEmail: String = "",
    val userRole: String = "",
    val lastSyncedAt: String = ""
)

data class AutoSyncState(
    val isAutoSyncEnabled: Boolean = true,
    val status: AutoSyncStatus = AutoSyncStatus.SYNCED,
    val lastSyncedAt: String = "Baru saja",
    val syncedStudentsCount: Int = 0,
    val syncedPutraCount: Int = 0,
    val syncedPutriCount: Int = 0,
    val syncedInvoicesCount: Int = 0,
    val syncedHafalanCount: Int = 0,
    val syncedLeavesCount: Int = 0,
    val syncedAttendanceCount: Int = 0,
    val syncedPiketCount: Int = 0,
    val totalAllRecordsCount: Int = 0,
    val totalSyncEvents: Int = 1,
    val lastSyncSummary: String = "Semua data tersinkron",
    val isFirestoreAccountConfigured: Boolean = true,
    val isFirebaseAuthConnected: Boolean = false,
    val firestoreAccountEmail: String = UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL,
    val firestoreAccountLabel: String = "Cloud Al-Mustaqim",
    val firestoreProjectId: String = "gen-lang-client-0194287220",
    val firestoreDatabaseId: String = "ai-studio-android-simpalmu-978df446-9cd1-43f1-86fd-e6c0fbc784b8",
    val syncClusterCode: String = "NISWA-ALMUSTAQIM-SYNC",
    val currentDeviceName: String = "HP Pengurus",
    val connectedDevices: List<ConnectedSyncDevice> = emptyList()
)

enum class AutoBackupInterval(val label: String, val intervalHours: Long) {
    ON_DATA_CHANGE("Otomatis", 0L),
    HOURLY("1 Jam", 1L),
    DAILY("Harian", 24L),
    WEEKLY("Mingguan", 168L)
}

data class AutoBackupConfig(
    val isAutoBackupEnabled: Boolean = true,
    val interval: AutoBackupInterval = AutoBackupInterval.ON_DATA_CHANGE,
    val lastBackupFormattedAt: String = "Baru Saja",
    val lastBackupTimestamp: Long = System.currentTimeMillis(),
    val totalAutoBackupsCreated: Int = 1,
    val maxRetainedFiles: Int = 15,
    val backupStorageLabel: String = "Lokal & Cloud",
    val lastBackupFileName: String = "auto_backup_latest.json",
    val lastBackupSizeBytes: Long = 0L
)


