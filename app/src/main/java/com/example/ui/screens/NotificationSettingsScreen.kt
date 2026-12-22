package com.example.ui.screens

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.PrayerTime
import com.example.data.model.Student
import com.example.data.model.UserProfile
import com.example.data.repository.SimpRepository
import com.example.service.AlarmScheduleMode
import com.example.service.AttendanceNotificationFilterMode
import com.example.service.PrayerTimeScheduler
import com.example.service.StudentAttendanceNotificationService
import androidx.compose.foundation.horizontalScroll
import com.example.ui.RoleNotificationCardItem
import com.example.ui.RoleNotificationCategory
import com.example.ui.RoleNotificationGenerator
import com.example.ui.RoleNotificationItem
import com.example.ui.RoleNotificationPreferenceBinding
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSettingsScreen(
    currentUser: UserProfile,
    linkedStudent: Student? = null,
    roleNotifications: List<RoleNotificationItem> = emptyList(),
    onSelectNotification: (RoleNotificationItem) -> Unit = {},
    onSimulateRoleSnackbar: () -> Unit = {},
    onSavePreferences: (lowBalanceEnabled: Boolean, minThreshold: Long, canteenEnabled: Boolean, billingEnabled: Boolean, attendanceEnabled: Boolean, onComplete: (Boolean) -> Unit) -> Unit,
    onNavigateBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val roleProfile = remember(currentUser.role) {
        RoleNotificationGenerator.getResponsibilityProfile(currentUser.role)
    }
    val allowedCategories = remember(currentUser.role) {
        RoleNotificationGenerator.getAllowedCategoriesForRole(currentUser.role)
    }
    val roleNotificationOptions = remember(currentUser.role) {
        RoleNotificationGenerator.getNotificationOptionsForRole(currentUser.role)
    }
    val showLowBalanceCard = remember(currentUser.role) {
        RoleNotificationGenerator.shouldShowLowBalanceCardForRole(currentUser.role)
    }
    val disabledRoleCategoryKeys by RoleNotificationGenerator.disabledRoleCategoryKeys.collectAsState()
    var selectedActiveNotifCategory by remember(currentUser.role) {
        mutableStateOf<RoleNotificationCategory?>(null)
    }

    LaunchedEffect(currentUser.id) {
        RoleNotificationGenerator.loadReadNotificationIds(context, currentUser.id)
    }

    var lowBalanceEnabled by remember(currentUser) { mutableStateOf(currentUser.lowBalanceNotificationEnabled) }
    var minThreshold by remember(currentUser) { mutableLongStateOf(currentUser.minimumBalanceThreshold) }
    var canteenEnabled by remember(currentUser) { mutableStateOf(currentUser.canteenTxNotificationEnabled) }
    var billingEnabled by remember(currentUser) { mutableStateOf(currentUser.monthlyBillingNotificationEnabled) }
    var attendanceEnabled by remember(currentUser) { mutableStateOf(currentUser.dailyAttendanceNotificationEnabled) }

    val serviceAttEnabled by StudentAttendanceNotificationService.instance.isAttendanceNotifEnabled.collectAsState()
    val serviceAttFilterMode by StudentAttendanceNotificationService.instance.filterMode.collectAsState()
    var studentAttendanceNotifEnabled by remember(serviceAttEnabled) { mutableStateOf(serviceAttEnabled) }
    var studentAttendanceFilterMode by remember(serviceAttFilterMode) { mutableStateOf(serviceAttFilterMode) }

    val roleScopedNotifications = remember(
        roleNotifications,
        currentUser.role,
        allowedCategories,
        disabledRoleCategoryKeys,
        lowBalanceEnabled,
        canteenEnabled,
        billingEnabled,
        attendanceEnabled
    ) {
        roleNotifications.filter { item ->
            item.role == currentUser.role &&
                item.category in allowedCategories &&
                RoleNotificationGenerator.isRoleCategoryOptionEnabled(currentUser.role, item.category)
        }
    }

    val displayedActiveNotifications = remember(roleScopedNotifications, selectedActiveNotifCategory) {
        if (selectedActiveNotifCategory == null) roleScopedNotifications
        else roleScopedNotifications.filter { it.category == selectedActiveNotifCategory }
    }

    var prayerTimes by remember { mutableStateOf(PrayerTimeScheduler.getPrayerTimes(context)) }
    var canExactAlarm by remember { mutableStateOf(PrayerTimeScheduler.canScheduleExactAlarms(context)) }
    var hasPostNotifications by remember { mutableStateOf(PrayerTimeScheduler.hasPostNotificationsPermission(context)) }
    var showExactAlarmDialog by remember { mutableStateOf(false) }
    var editingPrayerTime by remember { mutableStateOf<PrayerTime?>(null) }
    var editTimeInput by remember { mutableStateOf("") }

    var isSavingToFirestore by remember { mutableStateOf(false) }
    var saveStatusMessage by remember { mutableStateOf<String?>(null) }

    val postNotifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPostNotifications = granted
        if (!granted) {
            Toast.makeText(context, "Izin notifikasi ditolak; pengingat hanya tampil di aplikasi.", Toast.LENGTH_SHORT).show()
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val updatedExact = PrayerTimeScheduler.canScheduleExactAlarms(context)
                val becameExact = !canExactAlarm && updatedExact
                canExactAlarm = updatedExact
                hasPostNotifications = PrayerTimeScheduler.hasPostNotificationsPermission(context)
                prayerTimes = PrayerTimeScheduler.getPrayerTimes(context)
                if (becameExact && prayerTimes.any { it.isEnabled }) {
                    PrayerTimeScheduler.scheduleDailyAlarms(context)
                    Toast.makeText(context, "Alarm sholat tepat waktu aktif.", Toast.LENGTH_SHORT).show()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun applyPrayerTimesUpdate(updatedList: List<PrayerTime>, enablingReminder: Boolean) {
        prayerTimes = updatedList
        val mode = PrayerTimeScheduler.savePrayerTimes(context, updatedList)
        canExactAlarm = PrayerTimeScheduler.canScheduleExactAlarms(context)

        if (enablingReminder) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasPostNotifications) {
                postNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && (!canExactAlarm || mode == AlarmScheduleMode.INEXACT_FALLBACK)) {
                showExactAlarmDialog = true
            }
        }
    }

    val presetThresholds = listOf(10000L, 15000L, 25000L, 50000L, 100000L)
    val anyPrayerEnabled = prayerTimes.any { it.isEnabled }

    if (showExactAlarmDialog) {
        AlertDialog(
            onDismissRequest = { showExactAlarmDialog = false },
            modifier = Modifier.testTag("exact_alarm_permission_dialog"),
            icon = {
                Icon(
                    imageVector = Icons.Default.Alarm,
                    contentDescription = "Izin Alarm Tepat Waktu",
                    tint = EmeraldPrimary
                )
            },
            title = {
                Text(
                    text = "Izin Alarm Tepat Waktu",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = {
                Text(
                    text = "Aktifkan izin Alarm & Pengingat di pengaturan sistem agar notifikasi waktu sholat berbunyi tepat waktu. Jika belum diizinkan, pengingat tetap berjalan dengan mode standar.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showExactAlarmDialog = false
                        runCatching {
                            context.startActivity(PrayerTimeScheduler.createExactAlarmSettingsIntent(context))
                        }.onFailure {
                            Toast.makeText(context, "Gagal membuka pengaturan alarm sistem.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    modifier = Modifier.testTag("open_exact_alarm_settings_button")
                ) {
                    Text("Buka Pengaturan", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showExactAlarmDialog = false
                        PrayerTimeScheduler.scheduleDailyAlarms(context)
                        Toast.makeText(context, "Pengingat sholat aktif (Mode Standar).", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.testTag("use_inexact_alarm_fallback_button")
                ) {
                    Text("Gunakan Mode Standar")
                }
            }
        )
    }

    editingPrayerTime?.let { target ->
        AlertDialog(
            onDismissRequest = { editingPrayerTime = null },
            title = { Text("Ubah Waktu ${target.prayerName}", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = editTimeInput,
                    onValueChange = { editTimeInput = it },
                    label = { Text("Format HH:mm (contoh 03:45)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = editTimeInput.trim()
                        val parts = trimmed.split(":")
                        val hour = parts.getOrNull(0)?.toIntOrNull()
                        val minute = parts.getOrNull(1)?.toIntOrNull()
                        if (parts.size == 2 && hour in 0..23 && minute in 0..59) {
                            val normalized = String.format(java.util.Locale.US, "%02d:%02d", hour, minute)
                            val updated = prayerTimes.map {
                                if (it.id == target.id) it.copy(time = normalized, isEnabled = true) else it
                            }
                            editingPrayerTime = null
                            applyPrayerTimesUpdate(updated, enablingReminder = true)
                        } else {
                            Toast.makeText(context, "Format jam harus HH:mm.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingPrayerTime = null }) {
                    Text("Batal")
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
            .testTag("notification_settings_screen"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header Profile Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = EmeraldContainer)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(EmeraldPrimary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = "Pengaturan Notifikasi",
                        tint = GoldAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "NOTIFIKASI (${currentUser.role.title.uppercase()})",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        color = EmeraldPrimary
                    )
                    Text(
                        text = currentUser.name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (currentUser.role.isPersonalScopeOnly && linkedStudent != null) {
                            "${linkedStudent.fullName} • ${linkedStudent.className}"
                        } else {
                            roleProfile.scopeBadge
                        },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Card Daftar Notifikasi Aktif Sesuai Peran
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "NOTIFIKASI AKTIF (${currentUser.role.title.uppercase()})",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = EmeraldPrimary
                        )
                        Text(
                            text = "${displayedActiveNotifications.size} notifikasi sesuai peran ${currentUser.role.title}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    val urgentCount = roleScopedNotifications.count { it.isUrgent }
                    if (urgentCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = StatusError
                        ) {
                            Text(
                                text = "$urgentCount Prioritas",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // Filter chip kategori yang hanya tersedia untuk peran (role) saat ini
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = selectedActiveNotifCategory == null,
                        onClick = { selectedActiveNotifCategory = null },
                        label = {
                            Text(
                                text = "Semua (${roleScopedNotifications.size})",
                                fontSize = 11.sp,
                                fontWeight = if (selectedActiveNotifCategory == null) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldPrimary,
                            selectedLabelColor = Color.White
                        )
                    )
                    allowedCategories.forEach { category ->
                        val catCount = roleScopedNotifications.count { it.category == category }
                        val isSelected = selectedActiveNotifCategory == category
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedActiveNotifCategory = if (isSelected) null else category
                            },
                            label = {
                                Text(
                                    text = "${category.label} ($catCount)",
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(category.badgeColorHex),
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }

                if (displayedActiveNotifications.isEmpty()) {
                    Text(
                        text = "Belum ada notifikasi baru untuk kategori peran ini.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    displayedActiveNotifications.forEach { notif ->
                        RoleNotificationCardItem(
                            item = notif,
                            onClick = { onSelectNotification(notif) }
                        )
                    }
                }
            }
        }

        // Compact Cloud Sync Status Row
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.CloudSync,
                    contentDescription = null,
                    tint = StatusInfo,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Sinkronisasi Cloud Aktif",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Info Pembatasan Frekuensi Notifikasi (1 Kali Dalam 24 Jam)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("notification_24h_cooldown_banner"),
            shape = RoundedCornerShape(12.dp),
            color = EmeraldContainer.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Timer,
                    contentDescription = null,
                    tint = EmeraldPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Batas Cerdas: Maks. 1x dalam 24 Jam",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary
                    )
                    Text(
                        text = "Setiap notifikasi otomatis hanya muncul 1 kali dalam 24 jam agar tidak mengganggu.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Card Pengingat Sholat & Adzan (Exact Alarm API 31+ Aware)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("prayer_alarm_settings_card"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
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
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(EmeraldContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccessAlarm,
                                contentDescription = "Pengingat Sholat",
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Pengingat Sholat & Adzan",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = if (canExactAlarm) "Mode Tepat Waktu" else "Mode Standar",
                                fontSize = 11.sp,
                                color = if (canExactAlarm) EmeraldPrimary else Color(0xFFB45309),
                                modifier = Modifier.testTag("exact_alarm_status_badge")
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = {
                                PrayerTimeScheduler.resetDefaultPrayerTimes(context)
                                prayerTimes = PrayerTimeScheduler.getPrayerTimes(context)
                                Toast.makeText(context, "Jadwal sholat dikembalikan ke default.", Toast.LENGTH_SHORT).show()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("reset_default_prayer_times_button")
                        ) {
                            Text("Reset", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                        }
                        Switch(
                            checked = anyPrayerEnabled,
                            onCheckedChange = { enableAll ->
                                val updated = prayerTimes.map { it.copy(isEnabled = enableAll) }
                                applyPrayerTimesUpdate(updated, enablingReminder = enableAll)
                            },
                            modifier = Modifier.testTag("toggle_master_prayer_alarms")
                        )
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !canExactAlarm && anyPrayerEnabled) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFFF8E1),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Izin alarm tepat waktu belum aktif",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF78350F),
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { showExactAlarmDialog = true },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("request_exact_alarm_inline_button")
                            ) {
                                Text("Aktifkan", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                prayerTimes.forEachIndexed { idx, prayer ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = prayer.prayerName,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier
                                .clickable {
                                    editingPrayerTime = prayer
                                    editTimeInput = prayer.time
                                }
                                .padding(horizontal = 2.dp)
                        ) {
                            Text(
                                text = prayer.time,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = prayer.isEnabled,
                            onCheckedChange = { checked ->
                                val updated = prayerTimes.map {
                                    if (it.id == prayer.id) it.copy(isEnabled = checked) else it
                                }
                                applyPrayerTimesUpdate(updated, enablingReminder = checked)
                            },
                            modifier = Modifier.testTag("toggle_prayer_${prayer.id}")
                        )
                    }
                    if (idx < prayerTimes.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                }
            }
        }

        // Card 1: Pengaturan Batas Saldo Kartu RFID Santri (Hanya muncul untuk peran yang terkait saldo RFID: Wali Santri, Santri, Bendahara, Super Admin)
        if (showLowBalanceCard) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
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
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFFF3E0)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.AccountBalanceWallet,
                                    contentDescription = null,
                                    tint = Color(0xFFE65100),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = RoleNotificationGenerator.getLowBalanceCardTitleForRole(currentUser.role),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = RoleNotificationGenerator.getLowBalanceCardSubtitleForRole(currentUser.role),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Switch(
                            checked = lowBalanceEnabled,
                            onCheckedChange = { lowBalanceEnabled = it },
                            modifier = Modifier.testTag("toggle_low_balance_alert")
                        )
                    }

                    if (lowBalanceEnabled) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Text(
                            text = "Batas Saldo Minimum (${currentUser.role.title})",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = DanaBlueContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Batas Minimum:",
                                    fontSize = 12.sp,
                                    color = DanaBlue
                                )
                                Text(
                                    text = SimpRepository.formatRupiah(minThreshold),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = DanaBlue
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            presetThresholds.forEach { thresholdVal ->
                                val isSelected = minThreshold == thresholdVal
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { minThreshold = thresholdVal },
                                    label = {
                                        Text(
                                            text = SimpRepository.formatRupiah(thresholdVal).replace(",00", ""),
                                            fontSize = 10.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = EmeraldPrimary,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }

                        Slider(
                            value = minThreshold.toFloat(),
                            onValueChange = { minThreshold = (it / 5000).toInt() * 5000L },
                            valueRange = 5000f..100000f,
                            steps = 18,
                            modifier = Modifier.testTag("threshold_slider")
                        )
                    }
                }
            }
        }

        // Card 2: Pilihan Notifikasi Aktivitas Sesuai Peran Masing-Masing Role
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("role_specific_notification_options_card"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "PILIHAN NOTIFIKASI (${currentUser.role.title.uppercase()})",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = EmeraldPrimary
                        )
                        Text(
                            text = "Hanya menampilkan jenis notifikasi yang relevan dengan tugas ${currentUser.role.title}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = currentUser.role.roleColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "${roleNotificationOptions.size} Opsi",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = currentUser.role.roleColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                roleNotificationOptions.forEachIndexed { index, option ->
                    val isChecked = when (option.binding) {
                        RoleNotificationPreferenceBinding.CANTEEN_POCKET_MONEY -> canteenEnabled
                        RoleNotificationPreferenceBinding.BILLING_SYAHRIAH -> billingEnabled
                        RoleNotificationPreferenceBinding.ATTENDANCE_LEAVE -> attendanceEnabled
                        RoleNotificationPreferenceBinding.ROLE_CATEGORY_TOGGLE -> {
                            val token = "${currentUser.role.name}_${option.category.name}"
                            token !in disabledRoleCategoryKeys
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("notif_option_${option.key}"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = Color(option.category.badgeColorHex).copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = option.category.label,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(option.category.badgeColorHex),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = option.title,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = option.subtitle,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = isChecked,
                            onCheckedChange = { newValue ->
                                when (option.binding) {
                                    RoleNotificationPreferenceBinding.CANTEEN_POCKET_MONEY -> {
                                        canteenEnabled = newValue
                                    }
                                    RoleNotificationPreferenceBinding.BILLING_SYAHRIAH -> {
                                        billingEnabled = newValue
                                    }
                                    RoleNotificationPreferenceBinding.ATTENDANCE_LEAVE -> {
                                        attendanceEnabled = newValue
                                    }
                                    RoleNotificationPreferenceBinding.ROLE_CATEGORY_TOGGLE -> {
                                        RoleNotificationGenerator.setRoleCategoryOptionEnabled(
                                            context = context,
                                            userId = currentUser.id,
                                            role = currentUser.role,
                                            category = option.category,
                                            enabled = newValue
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.testTag("switch_notif_option_${option.key}")
                        )
                    }

                    if (index < roleNotificationOptions.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    }
                }
            }
        }

        // Card 2B: Pengaturan Notifikasi Kehadiran Absensi Per Santri (Semua Status vs Khusus Alfa & Sakit)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("student_attendance_notif_settings_card"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "NOTIFIKASI KEHADIRAN SANTRI",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = EmeraldPrimary
                        )
                        Text(
                            text = "Aktifkan pemberitahuan real-time absensi Jamaah, Madin, Pelajaran, & Malam",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = studentAttendanceNotifEnabled,
                        onCheckedChange = { checked ->
                            studentAttendanceNotifEnabled = checked
                            StudentAttendanceNotificationService.instance.setAttendanceNotificationSettings(
                                context = context,
                                enabled = checked,
                                mode = studentAttendanceFilterMode
                            )
                        },
                        modifier = Modifier.testTag("toggle_student_attendance_notif")
                    )
                }

                if (studentAttendanceNotifEnabled) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = "Filter Notifikasi Kehadiran Santri:",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isAll = studentAttendanceFilterMode == AttendanceNotificationFilterMode.ALL_STATUS
                        FilterChip(
                            selected = isAll,
                            onClick = {
                                studentAttendanceFilterMode = AttendanceNotificationFilterMode.ALL_STATUS
                                StudentAttendanceNotificationService.instance.setAttendanceNotificationSettings(
                                    context = context,
                                    enabled = studentAttendanceNotifEnabled,
                                    mode = AttendanceNotificationFilterMode.ALL_STATUS
                                )
                            },
                            label = {
                                Text(
                                    text = AttendanceNotificationFilterMode.ALL_STATUS.label,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isAll) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldPrimary,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("attendance_notif_mode_all")
                        )
                        val isAlphaSakit = studentAttendanceFilterMode == AttendanceNotificationFilterMode.ALPA_AND_SAKIT_ONLY
                        FilterChip(
                            selected = isAlphaSakit,
                            onClick = {
                                studentAttendanceFilterMode = AttendanceNotificationFilterMode.ALPA_AND_SAKIT_ONLY
                                StudentAttendanceNotificationService.instance.setAttendanceNotificationSettings(
                                    context = context,
                                    enabled = studentAttendanceNotifEnabled,
                                    mode = AttendanceNotificationFilterMode.ALPA_AND_SAKIT_ONLY
                                )
                            },
                            label = {
                                Text(
                                    text = AttendanceNotificationFilterMode.ALPA_AND_SAKIT_ONLY.label,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isAlphaSakit) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StatusError,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("attendance_notif_mode_alpha_sakit")
                        )
                    }

                    Text(
                        text = studentAttendanceFilterMode.description,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Info Auto-Cleanup 45 Hari
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("notif_auto_cleanup_info_card")
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AutoDelete,
                    contentDescription = "Pembersihan Otomatis Riwayat Notifikasi",
                    tint = EmeraldPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Riwayat pemberitahuan yang sudah dibaca dan berusia lebih dari 45 hari dibersihkan otomatis untuk menjaga performa aplikasi.",
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Save Status Feedback Message
        saveStatusMessage?.let { msg ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = EmeraldContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = msg,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary
                    )
                }
            }
        }

        Button(
            onClick = {
                isSavingToFirestore = true
                saveStatusMessage = null
                StudentAttendanceNotificationService.instance.setAttendanceNotificationSettings(
                    context = context,
                    enabled = studentAttendanceNotifEnabled,
                    mode = studentAttendanceFilterMode
                )
                onSavePreferences(
                    lowBalanceEnabled,
                    minThreshold,
                    canteenEnabled,
                    billingEnabled,
                    attendanceEnabled
                ) { success ->
                    isSavingToFirestore = false
                    if (success) {
                        saveStatusMessage = "Pengaturan disimpan"
                        Toast.makeText(context, "Pengaturan disimpan!", Toast.LENGTH_SHORT).show()
                    } else {
                        saveStatusMessage = "Pengaturan disimpan lokal"
                        Toast.makeText(context, "Pengaturan disimpan lokal.", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            enabled = !isSavingToFirestore,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("save_notification_settings_button"),
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
            shape = RoundedCornerShape(12.dp)
        ) {
            if (isSavingToFirestore) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = Color.White,
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Menyimpan...", fontWeight = FontWeight.Bold)
            } else {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Simpan Pengaturan", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }
    }
}

