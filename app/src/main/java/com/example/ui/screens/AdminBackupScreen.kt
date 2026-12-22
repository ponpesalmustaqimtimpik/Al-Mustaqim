package com.example.ui.screens

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AutoBackupConfig
import com.example.data.model.AutoBackupInterval
import com.example.data.model.AutoSyncState
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.FirestoreDatabaseExporter
import com.example.ui.LastFirestoreExportSummary
import com.example.ui.components.FirestoreExportAdminCard
import com.example.ui.theme.*
import com.example.util.BackupManager
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminBackupScreen(
    currentUser: UserProfile = UserProfile(
        id = "admin",
        name = "Admin",
        role = UserRole.ADMIN,
        email = "",
        phone = ""
    ),
    autoSyncState: AutoSyncState = AutoSyncState(),
    autoBackupConfig: AutoBackupConfig = AutoBackupConfig(),
    isClearingCloudHistory: Boolean = false,
    isExportingFirestoreJson: Boolean = false,
    lastFirestoreExportSummary: LastFirestoreExportSummary? = null,
    onToggleAutoSync: (Boolean) -> Unit = {},
    onToggleAutoBackup: (Boolean) -> Unit = {},
    onSetAutoBackupInterval: (AutoBackupInterval) -> Unit = {},
    onTriggerImmediateAutoBackup: () -> Unit = {},
    onTriggerManualSync: () -> Unit = {},
    onOpenFirestoreAccountDialog: () -> Unit = {},
    onExportDatabase: (Context) -> Unit = {},
    onExportFullFirestoreJson: (Context, Boolean) -> Unit = { _, _ -> },
    onSaveFirestoreExportToUri: (Context, File, Uri) -> Unit = { _, _, _ -> },
    onShareFirestoreExportFile: (Context, File) -> Unit = { _, _ -> },
    onDeleteFirestoreExportFile: (Context, File) -> Unit = { _, _ -> },
    onImportDatabase: (Context, File) -> Unit = { _, _ -> },
    onClearCloudHistory: (includeStudents: Boolean, includeLocalBackups: Boolean, exportFirestoreBeforeReset: Boolean) -> Unit = { _, _, _ -> }
) {
    val context = LocalContext.current
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var selectedFileToRestore by remember { mutableStateOf<File?>(null) }
    var fileToDelete by remember { mutableStateOf<File?>(null) }
    var showClearCloudHistoryDialog by remember { mutableStateOf(false) }
    var includeStudentsInWipe by remember { mutableStateOf(false) }
    var includeLocalBackupsInWipe by remember { mutableStateOf(true) }
    var exportFirestoreBeforeWipe by remember { mutableStateOf(true) }

    LaunchedEffect(isClearingCloudHistory, isExportingFirestoreJson) {
        if (!isClearingCloudHistory && !isExportingFirestoreJson) {
            refreshTrigger++
        }
    }

    val backupFiles = remember(refreshTrigger, autoSyncState.totalSyncEvents, autoBackupConfig.lastBackupTimestamp) {
        BackupManager(context).listBackupFiles()
    }
    val firestoreExportFiles = remember(refreshTrigger, lastFirestoreExportSummary) {
        FirestoreDatabaseExporter.listExportedJsonFiles(context)
    }
    val dateFormatter = remember {
        SimpleDateFormat("dd MMM yyyy, HH:mm:ss", Locale.forLanguageTag("id-ID"))
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .testTag("admin_backup_screen"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Backup",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = EmeraldPrimary
                )
                Text(
                    text = "Sinkronisasi",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // AUTO BACKUP ALL DATA CONTROL CARD
        item {
            val isAutoBackupOn = autoBackupConfig.isAutoBackupEnabled
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auto_backup_main_card"),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isAutoBackupOn) EmeraldContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.surfaceVariant
                ),
                border = androidx.compose.foundation.BorderStroke(
                    1.5.dp,
                    if (isAutoBackupOn) EmeraldPrimary else MaterialTheme.colorScheme.outline
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(if (isAutoBackupOn) EmeraldPrimary else MaterialTheme.colorScheme.outline),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isAutoBackupOn) Icons.Default.CloudUpload else Icons.Default.CloudOff,
                                    contentDescription = null,
                                    tint = if (isAutoBackupOn) GoldAccent else Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Auto Backup",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (isAutoBackupOn) EmeraldPrimary else Color.Gray
                                    ) {
                                        Text(
                                            text = if (isAutoBackupOn) "AKTIF" else "OFF",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "Cadangkan semua",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Switch(
                            checked = isAutoBackupOn,
                            onCheckedChange = {
                                onToggleAutoBackup(it)
                                refreshTrigger++
                            },
                            modifier = Modifier.testTag("auto_backup_toggle_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = EmeraldPrimary
                            )
                        )
                    }

                    HorizontalDivider(color = EmeraldPrimary.copy(alpha = 0.25f))

                    // Schedule / Interval Selection
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Interval Backup:",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AutoBackupInterval.values().forEach { interval ->
                                val isSelected = autoBackupConfig.interval == interval
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            onSetAutoBackupInterval(interval)
                                            refreshTrigger++
                                        }
                                        .testTag("interval_chip_${interval.name}"),
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.surface,
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.outline
                                    )
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = interval.label,
                                            fontSize = 10.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Metrics Banner
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BackupStatChip(
                            label = "Terakhir",
                            value = autoBackupConfig.lastBackupFormattedAt,
                            icon = Icons.Default.Schedule,
                            modifier = Modifier.weight(1.2f)
                        )
                        BackupStatChip(
                            label = "File",
                            value = "${backupFiles.size} File",
                            icon = Icons.Default.FolderZip,
                            modifier = Modifier.weight(1f)
                        )
                        BackupStatChip(
                            label = "Lokasi",
                            value = "Lokal & Cloud",
                            icon = Icons.Default.Storage,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Instant Auto Backup Trigger Button
                    Button(
                        onClick = {
                            onTriggerImmediateAutoBackup()
                            refreshTrigger++
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("trigger_instant_auto_backup_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(20.dp), tint = GoldAccent)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Backup Semua Data Sekarang", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // REAL-TIME CLOUD SYNC & FIRESTORE ACCOUNT CONTROL
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("backup_autosync_control_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.CloudSync, contentDescription = null, tint = EmeraldPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Satu Database & Akun Cloud (Semua Role)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = "${autoSyncState.firestoreAccountEmail} (${autoSyncState.totalAllRecordsCount} Data)",
                                    fontSize = 11.sp,
                                    color = EmeraldPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${autoSyncState.status.label} • ${autoSyncState.connectedDevices.size} HP",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = EmeraldPrimary.copy(alpha = 0.16f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)),
                            modifier = Modifier.testTag("backup_autosync_locked_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VerifiedUser,
                                    contentDescription = "Auto-simpan dan sinkronisasi selalu aktif",
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "AUTO AKTIF",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = EmeraldPrimary
                                )
                            }
                        }
                    }

                    // Synced Data Breakdown Chips
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SyncStatChip(
                            label = "Santri",
                            value = "${autoSyncState.syncedStudentsCount}",
                            color = Color(0xFF1565C0),
                            modifier = Modifier.weight(1f)
                        )
                        SyncStatChip(
                            label = "Tagihan",
                            value = "${autoSyncState.syncedInvoicesCount}",
                            color = EmeraldPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        SyncStatChip(
                            label = "Tahfidz",
                            value = "${autoSyncState.syncedHafalanCount}",
                            color = GoldDark,
                            modifier = Modifier.weight(1f)
                        )
                        SyncStatChip(
                            label = "Absen",
                            value = "${autoSyncState.syncedAttendanceCount}",
                            color = Color(0xFF6A1B9A),
                            modifier = Modifier.weight(1f)
                        )
                        SyncStatChip(
                            label = "Piket",
                            value = "${autoSyncState.syncedPiketCount}",
                            color = Color(0xFFEA580C),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onOpenFirestoreAccountDialog,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("backup_open_firestore_account_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.ManageAccounts, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Akun Cloud", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = {
                                onTriggerManualSync()
                                refreshTrigger++
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sync Semua", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // DEDICATED SECURE ADMIN FIRESTORE JSON EXPORT COMPONENT
        item {
            FirestoreExportAdminCard(
                currentUser = currentUser,
                isFirebaseAuthConnected = autoSyncState.isFirebaseAuthConnected,
                isExportingFirestoreJson = isExportingFirestoreJson,
                isBusyWithReset = isClearingCloudHistory,
                lastFirestoreExportSummary = lastFirestoreExportSummary,
                exportedFiles = firestoreExportFiles,
                onTriggerExportFirestoreJson = { redact ->
                    onExportFullFirestoreJson(context, redact)
                },
                onSaveExportToUri = { sourceFile, uri ->
                    onSaveFirestoreExportToUri(context, sourceFile, uri)
                },
                onShareExportFile = { file ->
                    onShareFirestoreExportFile(context, file)
                },
                onDeleteExportFile = { file ->
                    onDeleteFirestoreExportFile(context, file)
                    refreshTrigger++
                },
                onRequestConnectCloud = onOpenFirestoreAccountDialog,
                onRefreshArchives = { refreshTrigger++ }
            )
        }

        // LOCAL SNAPSHOT JSON EXPORT CARD
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Ekspor Snapshot Lokal",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Simpan state perangkat lokal saat ini ke berkas JSON terenkripsi.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    OutlinedButton(
                        onClick = {
                            onExportDatabase(context)
                            refreshTrigger++
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("export_json_backup_button"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FileDownload,
                            contentDescription = "Unduh Snapshot Lokal",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Snapshot", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }
                }
            }
        }

        // BERSIHKAN DATA HISTORY CLOUD CARD (SEPARATE DATABASE RESET)
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("clear_cloud_history_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f)
                ),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = "Bersihkan History Cloud",
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Bersihkan Data History Cloud",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Text(
                        text = "Hapus seluruh riwayat transaksi, presensi, hafalan, izin, takziran, notifikasi & snapshot lama di Cloud agar data baru tidak tertumpang.",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (lastFirestoreExportSummary != null) {
                            EmeraldContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
                        },
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (lastFirestoreExportSummary != null) {
                                EmeraldPrimary.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pre_reset_export_readiness_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (lastFirestoreExportSummary != null) {
                                    Icons.Default.VerifiedUser
                                } else {
                                    Icons.Default.Info
                                },
                                contentDescription = null,
                                tint = if (lastFirestoreExportSummary != null) EmeraldPrimary else GoldDark,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (lastFirestoreExportSummary != null) {
                                    "Ekspor pra-reset aktif: ${lastFirestoreExportSummary.fileName} (${lastFirestoreExportSummary.documentCount} dok)."
                                } else {
                                    "Disarankan ekspor Firestore JSON di kartu atas sebelum melakukan reset."
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (lastFirestoreExportSummary != null) {
                                    EmeraldPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                    if (!autoSyncState.isFirebaseAuthConnected) {
                        Text(
                            text = "Hubungkan Akun Google Cloud terlebih dahulu untuk menghapus data di server.",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Button(
                        onClick = { showClearCloudHistoryDialog = true },
                        enabled = !isClearingCloudHistory && autoSyncState.isFirebaseAuthConnected,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("clear_cloud_history_button")
                    ) {
                        if (isClearingCloudHistory) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Menghapus History Cloud...", fontWeight = FontWeight.Bold)
                        } else {
                            Icon(
                                imageVector = Icons.Default.DeleteForever,
                                contentDescription = "Hapus Semua History Cloud",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Hapus Semua History Cloud", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // BACKUP HISTORY & RESTORE LIST SECTION
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Riwayat File Auto Backup & Snapshot (${backupFiles.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = { refreshTrigger++ }) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Refresh", fontSize = 12.sp)
                }
            }
        }

        if (backupFiles.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Belum ada file cadangan.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(backupFiles, key = { it.name }) { file ->
                val isAutoBackup = file.name.startsWith("auto_backup_SIMP_")
                val isAutoSnapshot = file.name == BackupManager.AUTO_SYNC_SNAPSHOT_FILENAME

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backup_file_item_${file.name}"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (isAutoBackup) EmeraldPrimary else if (isAutoSnapshot) GoldDark else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (isAutoBackup) Icons.Default.AutoMode else if (isAutoSnapshot) Icons.Default.CloudSync else Icons.Default.Description,
                                    contentDescription = null,
                                    tint = if (isAutoBackup) EmeraldPrimary else if (isAutoSnapshot) GoldDark else Color(0xFF1565C0),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isAutoSnapshot) "Snapshot Real-Time Terakhir" else file.name,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = if (isAutoBackup) EmeraldPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "Dibuat: ${dateFormatter.format(Date(file.lastModified()))} • ${(file.length() / 1024).coerceAtLeast(1)} KB",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = {
                                    selectedFileToRestore = file
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("restore_backup_button_${file.name}")
                            ) {
                                Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Pulihkan", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }

                            IconButton(
                                onClick = { fileToDelete = file },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    // CONFIRMATION DIALOG FOR RESTORE
    selectedFileToRestore?.let { file ->
        AlertDialog(
            onDismissRequest = { selectedFileToRestore = null },
            icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = GoldDark) },
            title = { Text("Konfirmasi Pulihkan Database", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Apakah Anda yakin ingin memulihkan seluruh data aplikasi dari berkas '${file.name}'? Data memori saat ini akan diganti dengan data dari salinan cadangan ini.",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onImportDatabase(context, file)
                        selectedFileToRestore = null
                        refreshTrigger++
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Text("Ya, Pulihkan Sekarang", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { selectedFileToRestore = null }) {
                    Text("Batal")
                }
            }
        )
    }

    // CONFIRMATION DIALOG FOR DELETE
    fileToDelete?.let { file ->
        AlertDialog(
            onDismissRequest = { fileToDelete = null },
            icon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Hapus Berkas Cadangan", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Apakah Anda yakin ingin menghapus berkas cadangan '${file.name}' dari penyimpanan lokal?",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        BackupManager(context).deleteBackupFile(file)
                        fileToDelete = null
                        refreshTrigger++
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Hapus Berkas", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { fileToDelete = null }) {
                    Text("Batal")
                }
            }
        )
    }

    // CONFIRMATION DIALOG FOR CLEARING ALL CLOUD HISTORY
    if (showClearCloudHistoryDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!isClearingCloudHistory) showClearCloudHistoryDialog = false
            },
            icon = {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = "Peringatan Hapus History Cloud",
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = {
                Text("Hapus Semua History Cloud?", fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Seluruh riwayat presensi, uang saku, tagihan, hafalan, nilai Madin, izin, takziran, notifikasi, dan snapshot sync di Cloud serta perangkat ini akan dihapus permanen.",
                        fontSize = 12.5.sp
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { exportFirestoreBeforeWipe = !exportFirestoreBeforeWipe }
                            .minimumInteractiveComponentSize()
                            .testTag("clear_cloud_export_before_wipe_checkbox"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = exportFirestoreBeforeWipe,
                            onCheckedChange = { exportFirestoreBeforeWipe = it }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Ekspor JSON seluruh Firestore terlebih dahulu (Disarankan)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = EmeraldPrimary
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { includeLocalBackupsInWipe = !includeLocalBackupsInWipe }
                            .minimumInteractiveComponentSize()
                            .testTag("clear_cloud_include_local_backups_checkbox"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = includeLocalBackupsInWipe,
                            onCheckedChange = { includeLocalBackupsInWipe = it }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Hapus juga file backup JSON lokal",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { includeStudentsInWipe = !includeStudentsInWipe }
                            .minimumInteractiveComponentSize()
                            .testTag("clear_cloud_include_students_checkbox"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = includeStudentsInWipe,
                            onCheckedChange = { includeStudentsInWipe = it }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Reset Total: hapus juga Master Data Santri & Kartu RFID",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Text(
                        text = if (includeStudentsInWipe) {
                            "Catatan: Akun login, kelas Madin, kitab & jadwal tetap dipertahankan."
                        } else {
                            "Master Data Santri tetap aman; saldo uang saku, hutang & capaian juz direset ke 0."
                        },
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearCloudHistoryDialog = false
                        onClearCloudHistory(
                            includeStudentsInWipe,
                            includeLocalBackupsInWipe,
                            exportFirestoreBeforeWipe
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("confirm_clear_cloud_history_button")
                ) {
                    Text("Ya, Hapus History Cloud", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showClearCloudHistoryDialog = false },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun BackupStatChip(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                fontSize = 9.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SyncStatChip(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.sp,
                color = color
            )
            Text(
                text = label,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
