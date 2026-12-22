package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AuditLog
import com.example.data.model.InstitutionSettings
import com.example.data.model.Student
import com.example.data.model.UserRole
import com.example.data.model.StudentRfidCard
import com.example.data.model.UserProfile
import com.example.data.repository.SimpRepository
import com.example.ui.components.AttendanceWindowSettingsCard
import com.example.ui.theme.*
import com.example.util.AttendanceWindowSettings

@Composable
fun SettingsScreen(
    currentUser: UserProfile,
    institution: InstitutionSettings,
    allUsers: List<UserProfile>,
    auditLogs: List<AuditLog>,
    students: List<Student> = emptyList(),
    rfidCards: Map<String, StudentRfidCard> = emptyMap(),
    autoSyncState: com.example.data.model.AutoSyncState = com.example.data.model.AutoSyncState(),
    attendanceWindowSettings: AttendanceWindowSettings = AttendanceWindowSettings(),
    onUpdateAttendanceWindowSettings: (Boolean, Int, Boolean) -> Unit = { _, _, _ -> },
    onToggleAutoSync: (Boolean) -> Unit = {},
    onTriggerManualSync: () -> Unit = {},
    onOpenBackupSync: () -> Unit = {},
    onOpenRfidSettings: (Student) -> Unit = {},
    onOpenNotificationSettings: () -> Unit = {},
    onOpenMasterData: () -> Unit = {},
    onOpenAuditLog: () -> Unit = {},
    onOpenCredentialManager: () -> Unit = {},
    onOpenFirestoreAccountDialog: () -> Unit = {},
    onOpenSuperAdminRoleHub: () -> Unit = {},
    isClassicTheme: Boolean = false,
    visualMode: AppVisualMode = LocalAppVisualMode.current,
    onToggleThemePalette: () -> Unit = {},
    onSelectVisualMode: (AppVisualMode) -> Unit = {},
    onDeleteSystemLogsPermanent: (Set<String>) -> Unit = {},
    onDeleteAllSystemLogsPermanent: () -> Unit = {},
    onOpenRoleSwitcher: () -> Unit
) {
    var isPinSecurityEnabled by remember { mutableStateOf(true) }
    var showPinVerifyModal by remember { mutableStateOf(false) }
    var showBiometricEnrollModal by remember { mutableStateOf(false) }
    var isMarkingLogs by remember { mutableStateOf(false) }
    var markedLogIds by remember { mutableStateOf(setOf<String>()) }
    var pendingDeleteKey by remember { mutableStateOf<String?>(null) }
    val haptic = com.example.util.rememberHapticFeedback()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_screen"),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Real-Time Automatic Synchronization & Firestore Account Settings Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (currentUser.role.canAccessBackup) {
                            Modifier.clickable { onOpenBackupSync() }
                        } else {
                            Modifier
                        }
                    )
                    .testTag("settings_autosync_card"),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (autoSyncState.isAutoSyncEnabled) EmeraldContainer else MaterialTheme.colorScheme.surfaceVariant
                ),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (autoSyncState.isAutoSyncEnabled) EmeraldPrimary else MaterialTheme.colorScheme.outline
                )
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(if (autoSyncState.isAutoSyncEnabled) EmeraldPrimary else MaterialTheme.colorScheme.outline),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (autoSyncState.isAutoSyncEnabled) Icons.Default.CloudSync else Icons.Default.CloudOff,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Satu Database & Akun Cloud (Semua Role)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = if (autoSyncState.isAutoSyncEnabled) EmeraldPrimary else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${autoSyncState.firestoreAccountEmail} (${autoSyncState.totalAllRecordsCount} Data)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = EmeraldPrimary
                            )
                            Text(
                                text = "${autoSyncState.status.label} • ${autoSyncState.lastSyncedAt}",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = EmeraldPrimary.copy(alpha = 0.16f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)),
                            modifier = Modifier.testTag("settings_autosync_locked_badge")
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

                    HorizontalDivider(color = EmeraldPrimary.copy(alpha = 0.25f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = autoSyncState.currentDeviceName,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${autoSyncState.connectedDevices.size} HP Terhubung",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = onOpenFirestoreAccountDialog,
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .height(30.dp)
                                    .testTag("settings_open_firestore_account_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ManageAccounts,
                                    contentDescription = "Akun Cloud",
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Akun", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = onTriggerManualSync,
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .height(30.dp)
                                    .testTag("settings_manual_sync_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Sync,
                                    contentDescription = "Sync Semua",
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Sync Semua", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Theme Aesthetic & Accessibility Toggle Card
        item {
            val haptic = com.example.util.rememberHapticFeedback()
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        haptic()
                        onToggleThemePalette()
                    }
                    .testTag("settings_theme_toggle_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(CyberOrangePrimary, GenZPurple, ColorfulNeonCyan)
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when (visualMode) {
                                    AppVisualMode.MODE_GELAP -> Icons.Default.DarkMode
                                    AppVisualMode.MODE_GRADIAN -> Icons.Default.AutoAwesome
                                    AppVisualMode.MODE_WARNA_WARNI -> Icons.Default.Palette
                                    AppVisualMode.MODE_FULL_HITAM -> Icons.Default.Contrast
                                },
                                contentDescription = "Mode Tampilan",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Mode Tampilan Aplikasi",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${visualMode.title} • ${visualMode.subtitle}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                haptic()
                                onToggleThemePalette()
                            },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(32.dp)
                                .testTag("settings_theme_switch")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Autorenew,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Ganti", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    // 4 Pilihan Mode Visual: Mode Gelap, Gradian, Warna-Warni, Full Hitam
                    val modeRows = remember { AppVisualMode.entries.chunked(2) }
                    modeRows.forEach { rowModes ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowModes.forEach { modeItem ->
                                val isSelectedMode = visualMode == modeItem
                                val cardBrush = when (modeItem) {
                                    AppVisualMode.MODE_GELAP -> Brush.linearGradient(
                                        listOf(Color(0xFF0F172A), Color(0xFF1E293B), Color(0xFF431407))
                                    )
                                    AppVisualMode.MODE_GRADIAN -> Brush.linearGradient(
                                        listOf(Color(0xFF1E1B4B), Color(0xFF6B21A8), Color(0xFFEA580C))
                                    )
                                    AppVisualMode.MODE_WARNA_WARNI -> Brush.linearGradient(
                                        listOf(Color(0xFFFF2E93), Color(0xFF8B5CF6), Color(0xFF06B6D4), Color(0xFFF59E0B))
                                    )
                                    AppVisualMode.MODE_FULL_HITAM -> Brush.linearGradient(
                                        listOf(Color(0xFF000000), Color(0xFF0A0A0E), Color(0xFF18181B))
                                    )
                                }
                                val accentBorder = when (modeItem) {
                                    AppVisualMode.MODE_GELAP -> CyberOrangePrimary
                                    AppVisualMode.MODE_GRADIAN -> Color(0xFFC084FC)
                                    AppVisualMode.MODE_WARNA_WARNI -> ColorfulNeonCyan
                                    AppVisualMode.MODE_FULL_HITAM -> GoldAccent
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(brush = cardBrush)
                                        .border(
                                            width = if (isSelectedMode) 2.dp else 1.dp,
                                            color = if (isSelectedMode) accentBorder else Color.White.copy(alpha = 0.2f),
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .clickable {
                                            haptic()
                                            onSelectVisualMode(modeItem)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 9.dp)
                                        .testTag("visual_mode_option_${modeItem.name.lowercase()}")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = modeItem.title,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color.White
                                            )
                                            Text(
                                                text = modeItem.subtitle,
                                                fontSize = 9.sp,
                                                color = Color.White.copy(alpha = 0.82f),
                                                maxLines = 1
                                            )
                                        }
                                        if (isSelectedMode) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = "Aktif",
                                                tint = accentBorder,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Security PIN & Biometric Fingerprint Lock Card
        item {
            val context = androidx.compose.ui.platform.LocalContext.current
            val biometricAuthManager = com.example.util.rememberBiometricAuthManager()
            val binding = remember(context, showBiometricEnrollModal) { biometricAuthManager.getBiometricBinding() }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_pin_biometric_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.6f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(EmeraldContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Fingerprint,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Kunci PIN & Biometrik",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = EmeraldPrimary
                            )
                            Text(
                                text = if (binding != null)
                                    "Aktif: ${binding.userName} (${binding.userRole})"
                                else if (isPinSecurityEnabled)
                                    "PIN Aktif (Biometrik belum direkam)"
                                else "Nonaktif",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Switch(
                            checked = isPinSecurityEnabled,
                            onCheckedChange = { showPinVerifyModal = true },
                            modifier = Modifier.testTag("settings_pin_biometric_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = EmeraldPrimary
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                haptic()
                                showBiometricEnrollModal = true
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = CyberOrangePrimary),
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .testTag("settings_rekam_biometric_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Fingerprint,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (binding != null) "Atur Ulang Biometrik" else "Daftar Biometrik",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (binding != null) {
                            OutlinedButton(
                                onClick = {
                                    haptic()
                                    biometricAuthManager.clearBiometricBinding()
                                    showBiometricEnrollModal = false
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .height(38.dp)
                                    .testTag("settings_clear_biometric_button")
                            ) {
                                Text("Hapus", fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }

        // Notification & Low Balance Threshold Settings Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenNotificationSettings() }
                    .testTag("settings_notification_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = EmeraldContainer),
                border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(EmeraldPrimary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.NotificationsActive,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        val showLowBalance = com.example.ui.RoleNotificationGenerator.shouldShowLowBalanceCardForRole(currentUser.role)
                        val roleOptionsCount = com.example.ui.RoleNotificationGenerator.getNotificationOptionsForRole(currentUser.role).size
                        Text(
                            text = if (showLowBalance) "Notifikasi & Batas Saldo (${currentUser.role.title})"
                            else "Pengaturan Notifikasi (${currentUser.role.title})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = EmeraldPrimary
                        )
                        Text(
                            text = if (showLowBalance) {
                                "$roleOptionsCount pilihan notifikasi ${currentUser.role.title} • Batas saldo min. ${SimpRepository.formatRupiah(currentUser.minimumBalanceThreshold)}"
                            } else {
                                "$roleOptionsCount pilihan notifikasi khusus tugas ${currentUser.role.title}"
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Icon(
                        Icons.Default.ChevronRight,
                        contentDescription = "Buka Pengaturan Notifikasi",
                        tint = EmeraldPrimary
                    )
                }
            }
        }

        // Pengaturan Durasi Waktu Mengabsen Kegiatan (Maksimal 2 Jam Setelah Kegiatan)
        item(key = "settings_attendance_window") {
            val canEditAttendanceWindow = currentUser.role.canManageAttendance ||
                currentUser.role == UserRole.SUPER_ADMIN ||
                currentUser.role == UserRole.ADMIN ||
                currentUser.role == UserRole.DIRECTOR
            AttendanceWindowSettingsCard(
                settings = attendanceWindowSettings,
                canEdit = canEditAttendanceWindow,
                onUpdateSettings = onUpdateAttendanceWindowSettings
            )
        }

        // Otoritas Khusus SUPER_ADMIN: Manajemen Role & Kredensial Santri / Wali Santri
        if (currentUser.role.canManageUserCredentials) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenSuperAdminRoleHub() }
                        .testTag("settings_superadmin_credentials_card"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, GenZPurple)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(GenZPurple),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Manajemen Akun",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = GenZPurple.copy(alpha = 0.2f)
                                    ) {
                                        Text(
                                            text = "Super Admin",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = GenZPurple,
                                            softWrap = false,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "Kelola akun (${students.size} pasang)",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onOpenSuperAdminRoleHub,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_open_role_hub_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6B21A8)),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.ManageAccounts, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Kelola Akun", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onOpenCredentialManager,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_open_quick_cred_dialog_button"),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF6B21A8)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF6B21A8)),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Reset Sandi", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Admin Master Data Guru, Kitab & Kelas Madin Card (Khusus Super Admin & Admin Pesantren)
        if (currentUser.role.canManageMadinCurriculum) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenMasterData() }
                        .testTag("settings_master_data_card"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = GenZSecondaryContainer),
                    border = androidx.compose.foundation.BorderStroke(1.dp, GenZSecondary)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(GenZSecondary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.AdminPanelSettings,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Master Kurikulum",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = GenZSecondary,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = GenZSecondary.copy(alpha = 0.2f)
                                ) {
                                    Text(
                                        text = "Admin",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = GenZSecondary,
                                        softWrap = false,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Guru, Kitab & Kelas Madin",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = "Buka Master Data",
                            tint = GenZSecondary
                        )
                    }
                }
            }
        }

        // Audit Log System & Cash Flow Verification Card (Khusus Super Admin, Admin, Bendahara & Pengasuh)
        if (currentUser.role.canAccessAuditLog) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenAuditLog() }
                        .testTag("settings_audit_log_card"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = GoldContainer),
                    border = androidx.compose.foundation.BorderStroke(1.dp, GoldAccent)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(GoldAccent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ReceiptLong,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Audit Log & Rekonsiliasi",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = OnGoldContainer,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = GoldAccent.copy(alpha = 0.2f)
                                ) {
                                    Text(
                                        text = "Audit",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = OnGoldContainer,
                                        softWrap = false,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "audit lengkap",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = "Buka Audit Log",
                            tint = GoldDark
                        )
                    }
                }
            }
        }
        // Institution Profile Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(EmeraldContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Mosque, contentDescription = null, tint = EmeraldPrimary)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = institution.institutionName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary
                            )
                            Text(
                                text = institution.motto,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(10.dp))

                    SettingInfoRow("Pengasuh Pondok", institution.leaderName)
                    SettingInfoRow("Alamat", institution.address)
                    SettingInfoRow("Email Resmi", institution.email)
                    SettingInfoRow("Tahun Ajaran", institution.academicYear)
                }
            }
        }

        // DANA Merchant Settings Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DanaBlueContainer.copy(alpha = 0.35f)),
                border = androidx.compose.foundation.BorderStroke(1.dp, DanaBlue.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(DanaBlue),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = "D", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Konfigurasi Gateway DANA & QRIS",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = DanaBlue
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    SettingInfoRow("Nama Merchant", institution.danaMerchantName)
                    SettingInfoRow("Merchant ID", institution.danaMerchantId)
                    SettingInfoRow("QRIS NMID", institution.qrisMid)
                    SettingInfoRow("Status Gateway", "Aktif & Siap Menerima Pembayaran")
                }
            }
        }

        // Student Smart RFID Card & Daily Spending Limit Section
        item {
            val targetStudent = remember(currentUser, students) {
                students.find { currentUser.linkedStudentId != null && it.id == currentUser.linkedStudentId }
                    ?: students.find { it.id == currentUser.id }
                    ?: students.find { currentUser.phone.isNotBlank() && it.guardianPhone == currentUser.phone }
                    ?: if (currentUser.role != UserRole.GUARDIAN && currentUser.role != UserRole.STUDENT) students.firstOrNull() else null
            }

            if (targetStudent != null) {
                val studentCard = rfidCards[targetStudent.id] ?: StudentRfidCard(
                    cardId = "RFID-2026-${targetStudent.nis.takeLast(4)}",
                    studentId = targetStudent.id,
                    studentName = targetStudent.fullName,
                    studentNis = targetStudent.nis
                )

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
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
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(if (studentCard.isBlocked) StatusErrorContainer else EmeraldContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CreditCard,
                                        contentDescription = null,
                                        tint = if (studentCard.isBlocked) StatusError else EmeraldPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Kartu Siswa RFID & Limit Harian",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${targetStudent.fullName} · ${targetStudent.className}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (studentCard.isBlocked) StatusErrorContainer else EmeraldContainer
                            ) {
                                Text(
                                    text = if (studentCard.isBlocked) "TERBLOKIR" else "AKTIF",
                                    color = if (studentCard.isBlocked) StatusError else EmeraldPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    softWrap = false,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Limit & Spending Information
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("Limit Belanja Harian", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = SimpRepository.formatRupiah(studentCard.dailySpendingLimit),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldPrimary
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Terpakai Hari Ini", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = SimpRepository.formatRupiah(studentCard.todaySpentAmount),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Sisa Kuota Hari Ini", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = SimpRepository.formatRupiah(studentCard.remainingDailyLimit),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (studentCard.isLimitExceeded) Color(0xFFC62828) else Color(0xFF06B6D4)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { studentCard.spendingPercentage },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = if (studentCard.spendingPercentage >= 0.9f) Color(0xFFD32F2F) else EmeraldPrimary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { onOpenRfidSettings(targetStudent) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("open_rfid_settings_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Atur Limit Belanja & Keamanan Kartu", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Current Session & Role Switcher
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Sesi Akun & Hak Akses (RBAC)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SettingInfoRow("Pengguna Aktif", currentUser.name)
                    SettingInfoRow("Peran Aktif", currentUser.role.title)
                    SettingInfoRow("Email Akun", currentUser.email)
                    SettingInfoRow("Wewenang", currentUser.titleOrSubject ?: "-")
                    SettingInfoRow("Menu Utama", currentUser.role.bottomBarMenuLabels.joinToString(", "))
                    SettingInfoRow("Menu Tambahan", "${currentUser.role.additionalMenuLabels.size} Modul Aktif")
                    SettingInfoRow(
                        "Kredensial Santri & Wali",
                        if (currentUser.role.canManageUserCredentials) "Berwenang Penuh" else "Dikelola Super Admin"
                    )
                }
            }
        }

        // Audit Trail Logs
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Audit Log & Jejak Aktivitas Sistem (${auditLogs.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    if (auditLogs.isNotEmpty()) {
                        FilterChip(
                            selected = isMarkingLogs,
                            onClick = {
                                isMarkingLogs = !isMarkingLogs
                                if (!isMarkingLogs) markedLogIds = emptySet()
                            },
                            label = {
                                Text(
                                    text = if (isMarkingLogs) "Selesai (${markedLogIds.size})" else "Tandai",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isMarkingLogs) Icons.Default.CheckBox else Icons.Default.BookmarkBorder,
                                    contentDescription = "Tandai Log",
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            modifier = Modifier.testTag("settings_toggle_mark_logs_btn")
                        )
                    }
                }

                if (auditLogs.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isMarkingLogs) {
                            val allSelected = auditLogs.all { it.id in markedLogIds }
                            OutlinedButton(
                                onClick = {
                                    markedLogIds = if (allSelected) emptySet() else auditLogs.map { it.id }.toSet()
                                },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 40.dp)
                                    .testTag("settings_select_all_logs_btn")
                            ) {
                                Text(if (allSelected) "Batal Semua" else "Pilih Semua", fontSize = 11.sp)
                            }
                        }
                        if (markedLogIds.isNotEmpty()) {
                            Button(
                                onClick = { pendingDeleteKey = "SELECTED" },
                                colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 40.dp)
                                    .testTag("settings_delete_marked_logs_btn")
                            ) {
                                Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Hapus Terpilih (${markedLogIds.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        TextButton(
                            onClick = { pendingDeleteKey = "ALL" },
                            colors = ButtonDefaults.textButtonColors(contentColor = StatusError),
                            modifier = Modifier.testTag("settings_delete_all_logs_btn")
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Hapus Semua Permanen", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        items(auditLogs, key = { it.id }) { log ->
            val isMarked = log.id in markedLogIds
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (isMarkingLogs) {
                            markedLogIds = if (isMarked) markedLogIds - log.id else markedLogIds + log.id
                        }
                    },
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isMarked) GoldAccent.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surface
                ),
                border = androidx.compose.foundation.BorderStroke(
                    width = if (isMarked) 1.5.dp else 1.dp,
                    color = if (isMarked) GoldAccent else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isMarkingLogs) {
                        Checkbox(
                            checked = isMarked,
                            onCheckedChange = {
                                markedLogIds = if (isMarked) markedLogIds - log.id else markedLogIds + log.id
                            },
                            modifier = Modifier.testTag("settings_mark_log_${log.id}")
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(text = log.actorName, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = EmeraldPrimary)
                            Text(text = log.timestamp, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(text = "${log.actorRole} · ${log.actionType}", fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(text = log.description, fontSize = 11.sp)
                    }
                    IconButton(
                        onClick = {
                            markedLogIds = if (isMarked) markedLogIds - log.id else markedLogIds + log.id
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("settings_pin_log_${log.id}")
                    ) {
                        Icon(
                            imageVector = if (isMarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = "Tandai Log",
                            tint = if (isMarked) GoldAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { pendingDeleteKey = "SINGLE:${log.id}" },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("settings_delete_log_${log.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteForever,
                            contentDescription = "Hapus Log Permanen",
                            tint = StatusError,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    pendingDeleteKey?.let { delKey ->
        AlertDialog(
            onDismissRequest = { pendingDeleteKey = null },
            icon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = StatusError) },
            title = { Text("Hapus Log Permanen?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    when {
                        delKey == "SELECTED" -> "${markedLogIds.size} log aktivitas yang ditandai akan dihapus secara permanen."
                        delKey == "ALL" -> "Seluruh (${auditLogs.size}) log aktivitas sistem akan dihapus secara permanen."
                        else -> "Log aktivitas ini akan dihapus secara permanen."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        when {
                            delKey == "SELECTED" -> {
                                onDeleteSystemLogsPermanent(markedLogIds)
                                markedLogIds = emptySet()
                                isMarkingLogs = false
                            }
                            delKey == "ALL" -> {
                                onDeleteAllSystemLogsPermanent()
                                markedLogIds = emptySet()
                                isMarkingLogs = false
                            }
                            delKey.startsWith("SINGLE:") -> {
                                val id = delKey.removePrefix("SINGLE:")
                                onDeleteSystemLogsPermanent(setOf(id))
                                markedLogIds = markedLogIds - id
                            }
                        }
                        pendingDeleteKey = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                    modifier = Modifier.testTag("settings_confirm_delete_log_btn")
                ) {
                    Text("Hapus Permanen", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteKey = null }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showPinVerifyModal) {
        com.example.ui.components.UnifiedAuthorizationDialog(
            mode = com.example.ui.components.AuthorizationMode.PIN_OR_BIOMETRIC,
            title = "Kunci PIN & Biometrik SIMP",
            subtitle = "Otorisasi Pengaturan Kritis & Limit Kartu RFID Santri",
            expectedPin = currentUser.effectivePassword,
            onVerified = {
                isPinSecurityEnabled = !isPinSecurityEnabled
                showPinVerifyModal = false
            },
            onDismiss = { showPinVerifyModal = false }
        )
    }

    if (showBiometricEnrollModal) {
        com.example.ui.components.BiometricEnrollmentDialog(
            currentUser = currentUser,
            availableUsers = allUsers,
            onDismissRequest = { showBiometricEnrollModal = false },
            onEnrollmentSuccess = {
                showBiometricEnrollModal = false
            }
        )
    }
}

@Composable
private fun SettingInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.42f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            modifier = Modifier.weight(0.58f)
        )
    }
}
