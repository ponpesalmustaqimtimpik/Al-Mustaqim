package com.example.ui.scaffold

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.model.*
import com.example.data.repository.SimpRepository
import com.example.service.AutoFillAttendanceNotificationService
import com.example.service.AutoFillAttendanceWorker
import com.example.service.LeaveRequestNotificationService
import com.example.service.RfidLowBalanceAlertService
import com.example.ui.MainNavigationTab
import com.example.ui.RoleNotificationCenterDialog
import com.example.ui.RoleNotificationGenerator
import com.example.ui.SimpUiState
import com.example.ui.SimpViewModel
import com.example.ui.SnackbarActionType
import com.example.ui.allowedTabsForRole
import com.example.ui.components.*
import com.example.ui.navigation.SimpNavGraph
import com.example.ui.navigation.rememberScopedRoleNotifications
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.example.util.WhatsAppPhoneWarningDialogHost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimpApp(
    viewModel: SimpViewModel = viewModel(),
    pendingTopUpStudentId: String? = null,
    pendingReminderInvoiceId: String? = null,
    pendingOpenAutoFillAttendance: Boolean = false,
    pendingPrayerReminderName: String? = null,
    pendingLeaveRequestId: String? = null,
    pendingIntentNonce: Long = 0L,
    onClearPendingTopUp: () -> Unit = {},
    onClearPendingReminderInvoice: () -> Unit = {},
    onClearPendingOpenAutoFillAttendance: () -> Unit = {},
    onClearPendingPrayerReminder: () -> Unit = {},
    onClearPendingLeaveRequest: () -> Unit = {},
    onSignOut: () -> Unit = {}
) {
    val context = LocalContext.current
    // Hanya 3 flow inti (uiState, currentUser, institution) yang diamati di root agar perubahan data tab
    // tidak pernah memicu re-render Scaffold atau layar lain yang tidak terkait.
    val appState = rememberSimpAppState(viewModel)
    val uiState = appState.uiState
    val currentUser = appState.currentUser
    val institution = appState.institution
    val snackbarHostState = appState.snackbarHostState

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            val permPrefs = context.applicationContext.getSharedPreferences("niswa_permission_prefs", Context.MODE_PRIVATE)
            val alreadyPrompted = permPrefs.getBoolean("has_prompted_post_notifications", false)
            if (!hasPermission && !alreadyPrompted) {
                permPrefs.edit().putBoolean("has_prompted_post_notifications", true).apply()
                runCatching {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
        // Beri jeda singkat agar animasi transisi login & IME_INSETS_HIDE_ANIMATION selesai mulus tanpa frame drop
        kotlinx.coroutines.delay(250L)
        withContext(Dispatchers.IO) {
            val appCtx = context.applicationContext
            runCatching { RfidLowBalanceAlertService.instance.createNotificationChannel(appCtx) }
            runCatching { LeaveRequestNotificationService.instance.createNotificationChannel(appCtx) }
            runCatching { AutoFillAttendanceNotificationService.instance.createNotificationChannel(appCtx) }

            // Aktifkan sinkronisasi otomatis real-time & muat konfigurasi tarif Room di IO thread
            runCatching { viewModel.startAutoSync(appCtx) }
            runCatching { viewModel.checkLowBalances(appCtx) }
            runCatching { viewModel.checkPaymentDueInvoices(appCtx, forceNotify = false) }
            runCatching { viewModel.loadTariffFromRoom(appCtx) }

            // Jadwalkan background service WorkManager pengecekan absensi setiap 2 jam
            runCatching {
                if (viewModel.isAutoFillAttendanceEnabled.value) {
                    AutoFillAttendanceWorker.schedulePeriodicEveryTwoHours(appCtx)
                }
            }
        }
    }

    // Tangani aksi deep link / intent dari Notifikasi Ringkasan Auto-Fill Absensi (2 Jam)
    LaunchedEffect(pendingOpenAutoFillAttendance, pendingIntentNonce) {
        if (pendingOpenAutoFillAttendance) {
            val allowed = allowedTabsForRole(currentUser.role)
            if (MainNavigationTab.ATTENDANCE in allowed) {
                viewModel.navigateToAttendanceSubTab(0)
            } else {
                viewModel.openRoleNotificationCenter(true)
            }
            onClearPendingOpenAutoFillAttendance()
        }
    }

    // Tangani aksi deep link / intent dari Notifikasi Pengingat Waktu Sholat & Adzan
    LaunchedEffect(pendingPrayerReminderName, pendingIntentNonce) {
        pendingPrayerReminderName?.let { prayerName ->
            val allowed = allowedTabsForRole(currentUser.role)
            if (MainNavigationTab.ATTENDANCE in allowed) {
                viewModel.navigateToAttendanceSubTab(0)
            } else {
                viewModel.setTab(MainNavigationTab.DASHBOARD)
            }
            viewModel.showInstantRoleMessage("🕌 Waktu Sholat $prayerName — Mari segera tunaikan sholat berjamaah.")
            onClearPendingPrayerReminder()
        }
    }

    // Tangani aksi deep link / intent Notifikasi Pengajuan Surat Izin Santri
    LaunchedEffect(pendingLeaveRequestId, pendingIntentNonce, currentUser.role) {
        if (pendingLeaveRequestId != null) {
            val allowed = allowedTabsForRole(currentUser.role)
            when {
                currentUser.role.canReceiveLeaveRequests && MainNavigationTab.ATTENDANCE in allowed -> {
                    viewModel.openLeaveRequestsSection()
                }
                currentUser.role.canSubmitLeaveRequests && MainNavigationTab.ATTENDANCE in allowed -> {
                    viewModel.navigateToAttendanceSubTab(4)
                }
                else -> {
                    viewModel.openRoleNotificationCenter(true)
                }
            }
            onClearPendingLeaveRequest()
        }
    }

    // Tangani aksi deep link / intent Setoran via DANA dari Push Notification (baca snapshot tanpa subscribe di root)
    LaunchedEffect(pendingTopUpStudentId, pendingIntentNonce, currentUser.role) {
        pendingTopUpStudentId?.let { stId ->
            val allowed = allowedTabsForRole(currentUser.role)
            // MainActivity bersifat exported sehingga aplikasi lain dapat mengirim intent aksi
            // ini. Tunggu daftar santri termuat, lalu validasi ID tujuan benar-benar ada sebelum
            // navigasi/tagihan apa pun dibuat; ID tak dikenal dibuang diam-diam tanpa navigasi.
            val loadedStudents = withTimeoutOrNull(10_000L) {
                viewModel.students.first { it.isNotEmpty() }
            } ?: viewModel.students.value
            val targetStudent = loadedStudents.find { it.id == stId }
            if (targetStudent == null) {
                onClearPendingTopUp()
                return@LaunchedEffect
            }
            if (targetStudent != null) {
                when {
                    MainNavigationTab.FINANCE in allowed -> viewModel.setTab(MainNavigationTab.FINANCE)
                    MainNavigationTab.BILLING_PROOF in allowed -> viewModel.setTab(MainNavigationTab.BILLING_PROOF)
                }
                if (currentUser.role.canAccessQrisDana) {
                    val studentNis = targetStudent.nis.ifBlank { targetStudent.id }
                    val invNum = "INV/STR/${System.currentTimeMillis()}/$studentNis"
                    val topUpInvoice = Invoice(
                        id = invNum,
                        invoiceNumber = invNum,
                        studentId = targetStudent.id,
                        studentName = targetStudent.fullName,
                        guardianName = targetStudent.guardianName,
                        title = "Penerimaan Setoran Saldo Kartu RFID (DANA)",
                        category = "Uang Saku (Setoran Saldo DANA)",
                        amount = 50_000L,
                        dueDate = SimpRepository.currentDateFormatted(),
                        createdAt = SimpRepository.currentDateFormatted(),
                        status = InvoiceStatus.BELUM_LUNAS,
                        description = "Setoran saldo kartu santri."
                    )
                    viewModel.startPaymentForInvoice(topUpInvoice)
                } else {
                    viewModel.openRoleNotificationCenter(true)
                }
                onClearPendingTopUp()
            }
        }
    }

    // Tangani aksi deep link / intent Pengingat Pembayaran Iuran dari Push Notification (baca snapshot tanpa subscribe di root)
    LaunchedEffect(pendingReminderInvoiceId, pendingIntentNonce, currentUser.role) {
        pendingReminderInvoiceId?.let { invId ->
            val allowed = allowedTabsForRole(currentUser.role)
            // Sama seperti intent top-up: validasi invoice tujuan ada sebelum navigasi apa pun.
            val loadedInvoices = withTimeoutOrNull(10_000L) {
                viewModel.invoices.first { it.isNotEmpty() }
            } ?: viewModel.invoices.value
            val targetInvoice = loadedInvoices.find { it.id == invId }
            if (targetInvoice == null) {
                onClearPendingReminderInvoice()
                return@LaunchedEffect
            }
            if (targetInvoice != null) {
                when {
                    MainNavigationTab.FINANCE in allowed -> viewModel.setTab(MainNavigationTab.FINANCE)
                    MainNavigationTab.BILLING_PROOF in allowed -> viewModel.setTab(MainNavigationTab.BILLING_PROOF)
                }
                viewModel.showReminderNotificationForInvoice(targetInvoice)
                onClearPendingReminderInvoice()
            }
        }
    }

    // Synchronize user session to named Firestore database asynchronously via ViewModel/Repository layer
    LaunchedEffect(currentUser) {
        viewModel.syncUserSessionToFirestore(context.getString(R.string.firestore_database_id), currentUser)
    }

    // Muat ID notifikasi terbaca & bersihkan riwayat terbaca > 45 hari saat user berganti
    LaunchedEffect(currentUser.id) {
        withContext(Dispatchers.IO) {
            RoleNotificationGenerator.loadReadNotificationIds(context.applicationContext, currentUser.id)
        }
        viewModel.cleanupExpiredReadNotifications(context.applicationContext)
    }

    // Penjaga RBAC real-time: setiap perubahan peran dari RoleSwitcherDialog, SuperAdminUserManagementScreen,
    // atau sinkronisasi Firestore langsung mencabut rute terlarang dan mengarahkan ulang ke tab yang diizinkan.
    LaunchedEffect(currentUser.id, currentUser.role, uiState.currentTab) {
        if (uiState.currentTab !in allowedTabsForRole(currentUser.role)) {
            viewModel.enforceActiveRoleRouteAccess(currentUser)
        }
    }

    // Handle back button when not on Dashboard
    if (uiState.currentTab != MainNavigationTab.DASHBOARD) {
        BackHandler {
            viewModel.setTab(MainNavigationTab.DASHBOARD)
        }
    }

    // Show Snackbar when message triggers (including instant Role-Based Responsibility notifications)
    var activeAlertSnackbar by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.snackbarMessage) {
        uiState.snackbarMessage?.let { msg ->
            val actionLabel = uiState.snackbarActionLabel
            val actionType = uiState.snackbarActionType
            val targetTab = uiState.snackbarTargetTab
            activeAlertSnackbar = uiState.isAlertSnackbar
            val result = snackbarHostState.showSnackbar(
                message = msg,
                actionLabel = actionLabel,
                withDismissAction = true,
                duration = if (actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                when (actionType) {
                    SnackbarActionType.OPEN_LEAVE_REQUESTS -> {
                        viewModel.openLeaveRequestsSection()
                    }
                    SnackbarActionType.NAVIGATE_TO_TAB -> {
                        targetTab?.let { viewModel.setTab(it) }
                    }
                    SnackbarActionType.OPEN_ROLE_NOTIFICATIONS -> {
                        viewModel.openRoleNotificationCenter(true)
                    }
                    null -> {}
                }
            }
            viewModel.clearSnackbar()
        }
    }

    val appBackgroundBrush = rememberAppBackgroundBrush(uiState.visualMode)
    val density = androidx.compose.ui.platform.LocalDensity.current
    var isCompactWidth by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(brush = appBackgroundBrush)
            .onSizeChanged { size ->
                val compact = with(density) { size.width.toDp() < 400.dp }
                if (compact != isCompactWidth) isCompactWidth = compact
            }
    ) {
        val topBarScrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
        LaunchedEffect(uiState.currentTab) {
            topBarScrollBehavior.state.heightOffset = 0f
        }

        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(topBarScrollBehavior.nestedScrollConnection)
                .testTag("simp_main_scaffold"),
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            topBar = {
                SimpScopedTopBarHost(
                    viewModel = viewModel,
                    currentUser = currentUser,
                    activeTab = uiState.currentTab,
                    isDarkMode = uiState.isDarkMode,
                    isCompactWidth = isCompactWidth,
                    onSignOut = onSignOut,
                    scrollBehavior = topBarScrollBehavior
                )
            },
            floatingActionButton = {
                TreasurerRouteAwareFab(
                    role = currentUser.role,
                    uiState = uiState,
                    onAddNewStudentClick = {
                        if (currentUser.role.canAddNewStudent) {
                            viewModel.setTab(MainNavigationTab.STUDENTS)
                            viewModel.setAddStudentDialog(true)
                        }
                    }
                )
            },
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("simp_snackbar_host")
                ) { snackbarData ->
                    Snackbar(
                        modifier = Modifier
                            .then(
                                if (snackbarData.visuals.actionLabel != null) {
                                    Modifier.clickable { snackbarData.performAction() }
                                } else {
                                    Modifier
                                }
                            )
                            .testTag("simp_instant_snackbar"),
                        shape = RoundedCornerShape(14.dp),
                        containerColor = if (activeAlertSnackbar) EmeraldPrimary else MaterialTheme.colorScheme.inverseSurface,
                        contentColor = if (activeAlertSnackbar) Color.White else MaterialTheme.colorScheme.inverseOnSurface,
                        actionContentColor = if (activeAlertSnackbar) GoldAccent else MaterialTheme.colorScheme.inversePrimary,
                        dismissActionContentColor = if (activeAlertSnackbar) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.inverseOnSurface,
                        action = snackbarData.visuals.actionLabel?.let { label ->
                            {
                                TextButton(
                                    onClick = { snackbarData.performAction() },
                                    modifier = Modifier.testTag("snackbar_action_button")
                                ) {
                                    Text(
                                        text = label,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (activeAlertSnackbar) GoldAccent else MaterialTheme.colorScheme.inversePrimary
                                    )
                                }
                            }
                        },
                        dismissAction = if (snackbarData.visuals.withDismissAction) {
                            {
                                IconButton(
                                    onClick = { snackbarData.dismiss() },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Tutup Notifikasi",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        } else null
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (activeAlertSnackbar) Icons.Default.NotificationsActive else Icons.Default.Info,
                                contentDescription = null,
                                tint = if (activeAlertSnackbar) GoldAccent else EmeraldPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = snackbarData.visuals.message,
                                fontSize = 12.sp,
                                fontWeight = if (activeAlertSnackbar) FontWeight.SemiBold else FontWeight.Medium,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                SimpNavGraph(
                    uiState = uiState,
                    currentUser = currentUser,
                    institution = institution,
                    viewModel = viewModel,
                    context = context
                )
            }
        }
    }

    // Semua dialog kondisional dipisahkan ke host terisolasi agar hanya subscribe StateFlow saat dialog dibuka
    SimpModalDialogsHost(
        uiState = uiState,
        currentUser = currentUser,
        viewModel = viewModel,
        context = context
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SimpScopedTopBarHost(
    viewModel: SimpViewModel,
    currentUser: UserProfile,
    activeTab: MainNavigationTab,
    isDarkMode: Boolean?,
    isCompactWidth: Boolean,
    onSignOut: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior
) {
    val context = LocalContext.current
    val roleNotificationBadgeCount by viewModel.roleNotificationBadgeCount.collectAsStateWithLifecycle()
    val isDeviceOnline by viewModel.isDeviceOnline.collectAsStateWithLifecycle()
    val pendingOfflineSyncSummary by viewModel.pendingOfflineSyncSummary.collectAsStateWithLifecycle()
    val autoSyncState by viewModel.autoSyncState.collectAsStateWithLifecycle()
    val hasPendingCloudWrites by viewModel.hasPendingCloudWrites.collectAsStateWithLifecycle()
    SimpTopAppBar(
        currentUser = currentUser,
        activeTab = activeTab,
        isDarkMode = isDarkMode,
        isCompactWidth = isCompactWidth,
        roleNotificationCount = roleNotificationBadgeCount,
        isOnline = isDeviceOnline,
        pendingSyncCount = pendingOfflineSyncSummary.totalCount,
        autoSyncStatus = autoSyncState.status,
        isFirebaseAuthConnected = autoSyncState.isFirebaseAuthConnected,
        hasPendingCloudWrites = hasPendingCloudWrites,
        onSyncIndicatorClick = { viewModel.triggerManualSync(context) },
        onNavigateBackToDashboard = { viewModel.setTab(MainNavigationTab.DASHBOARD) },
        onOpenRoleNotifications = { viewModel.openRoleNotificationCenter(true) },
        onOpenGlobalSearch = { viewModel.setGlobalSearchDialog(true) },
        onToggleDarkMode = { viewModel.toggleDarkMode(context) },
        onTogglePalette = { viewModel.toggleThemePalette(context) },
        onSignOut = onSignOut,
        scrollBehavior = scrollBehavior
    )
}

@Composable
private fun SimpModalDialogsHost(
    uiState: SimpUiState,
    currentUser: UserProfile,
    viewModel: SimpViewModel,
    context: Context
) {
    // Dialog Konfigurasi Akun Cloud Firestore & Sinkronisasi Antar HP
    if (uiState.showFirestoreAccountDialog) {
        val autoSyncState by viewModel.autoSyncState.collectAsStateWithLifecycle()
        FirestoreAccountSyncDialog(
            currentUser = currentUser,
            autoSyncState = autoSyncState,
            onSaveAccountAndSync = { email, label, devName, cluster ->
                viewModel.saveFirestoreAccountAndSync(email, label, devName, cluster, context)
            },
            onTriggerImmediateSync = { viewModel.triggerManualSync(context) },
            onDisconnectAccount = { viewModel.disconnectFirestoreAccount(context) },
            onDismiss = { viewModel.setShowFirestoreAccountDialog(false) }
        )
    }

    // Super Admin Credential Manager Dialog Modal
    if (uiState.showCredentialManagerDialog && currentUser.role.canManageUserCredentials) {
        val students by viewModel.students.collectAsStateWithLifecycle()
        SuperAdminCredentialManagerDialog(
            students = students,
            currentUser = currentUser,
            onSaveCredentials = { studentId, stUser, stPass, grdUser, grdPass ->
                viewModel.updateStudentAndGuardianCredentials(studentId, stUser, stPass, grdUser, grdPass)
            },
            onGenerateCredentials = { studentId, useRandomPin ->
                viewModel.generateStudentAndGuardianCredentials(studentId, useRandomPin)
            },
            onResetCredentialsToDefault = { studentId ->
                viewModel.resetStudentAndGuardianCredentialsToDefault(studentId)
            },
            onBatchGenerateOrResetAll = { useRandomPin ->
                viewModel.batchGenerateOrResetAllStudentCredentials(useRandomPin)
            },
            onOpenFullManagementScreen = {
                viewModel.setTab(MainNavigationTab.SUPER_ADMIN_USER_MANAGEMENT)
            },
            onDismiss = { viewModel.setCredentialManagerDialog(false) }
        )
    }

    // Role Switcher Dialog Modal
    if (uiState.showRoleSwitcher) {
        if (currentUser.role != UserRole.SUPER_ADMIN && currentUser.role != UserRole.ADMIN) {
            LaunchedEffect(Unit) {
                viewModel.openRoleSwitcher(false)
            }
        } else {
            val managedUsers by viewModel.managedUsers.collectAsStateWithLifecycle()
            RoleSwitcherDialog(
                currentUser = currentUser,
                allUsers = managedUsers,
                onSelectUser = { viewModel.switchUser(it) },
                onDismiss = { viewModel.openRoleSwitcher(false) }
            )
        }
    }

    // Role Responsibility Notification Center Dialog Modal
    if (uiState.showRoleNotificationDialog) {
        val roleNotifications = rememberScopedRoleNotifications(viewModel, currentUser)
        RoleNotificationCenterDialog(
            currentUser = currentUser,
            notifications = roleNotifications,
            onSelectNotification = { viewModel.handleRoleNotificationAction(it) },
            onSimulateRoleSnackbar = { viewModel.simulateRoleNotification() },
            onOpenNotificationSettings = { viewModel.setTab(MainNavigationTab.NOTIFICATION_SETTINGS) },
            onDismiss = { viewModel.openRoleNotificationCenter(false) }
        )
    }

    // Global Pengajuan Izin Santri Dialog Modal
    if (uiState.showLeaveRequestDialog && currentUser.role.canSubmitLeaveRequests) {
        val students by viewModel.students.collectAsStateWithLifecycle()
        AddLeaveRequestDialog(
            currentUser = currentUser,
            students = students,
            onDismiss = { viewModel.setLeaveRequestDialog(false) },
            onSave = { request -> viewModel.submitLeaveRequest(request) }
        )
    }

    // Global Quick Search Dialog Modal
    if (uiState.showGlobalSearchDialog) {
        val accessibleStudents by viewModel.accessibleStudents.collectAsStateWithLifecycle()
        val invoices by viewModel.invoices.collectAsStateWithLifecycle()
        val hafalanRecords by viewModel.hafalanRecords.collectAsStateWithLifecycle()
        val allowedTabs = remember(currentUser.role) { allowedTabsForRole(currentUser.role) }
        val isRestrictedPersonalRole = currentUser.role == UserRole.GUARDIAN || currentUser.role == UserRole.STUDENT
        val searchScopedStudents = remember(accessibleStudents, currentUser, isRestrictedPersonalRole) {
            if (!isRestrictedPersonalRole) accessibleStudents
            else accessibleStudents.filter {
                (currentUser.linkedStudentId != null && it.id == currentUser.linkedStudentId) ||
                    it.id == currentUser.id ||
                    it.guardianId == currentUser.id ||
                    (currentUser.phone.isNotBlank() && it.guardianPhone == currentUser.phone)
            }
        }
        val searchScopedStudentIds = remember(searchScopedStudents) {
            searchScopedStudents.map { it.id }.toSet()
        }
        val searchScopedInvoices = remember(invoices, searchScopedStudentIds, isRestrictedPersonalRole) {
            if (!isRestrictedPersonalRole) invoices
            else invoices.filter { it.studentId in searchScopedStudentIds }
        }
        val searchScopedHafalan = remember(hafalanRecords, searchScopedStudentIds, isRestrictedPersonalRole) {
            if (!isRestrictedPersonalRole) hafalanRecords
            else hafalanRecords.filter { it.studentId in searchScopedStudentIds }
        }

        GlobalQuickSearchDialog(
            students = searchScopedStudents,
            invoices = searchScopedInvoices,
            hafalanRecords = searchScopedHafalan,
            allowedTabs = allowedTabs,
            onSelectStudent = { student ->
                if (MainNavigationTab.STUDENTS in allowedTabs) {
                    viewModel.setTab(MainNavigationTab.STUDENTS)
                    viewModel.selectStudentDetail(student)
                } else {
                    viewModel.setTab(MainNavigationTab.DASHBOARD)
                }
            },
            onSelectInvoice = { _ ->
                if (MainNavigationTab.FINANCE in allowedTabs) {
                    viewModel.setTab(MainNavigationTab.FINANCE)
                } else if (MainNavigationTab.BILLING_PROOF in allowedTabs) {
                    viewModel.setTab(MainNavigationTab.BILLING_PROOF)
                }
            },
            onNavigateToTab = { tab -> viewModel.setTab(tab) },
            onDismiss = { viewModel.setGlobalSearchDialog(false) }
        )
    }

    // Unified Checkout & QRIS DANA Dialog Modal
    if (currentUser.role.canAccessQrisDana) {
        val paymentGatewayUiState by viewModel.paymentGatewayUiState.collectAsStateWithLifecycle()
        val paymentGatewayTransactions by viewModel.paymentGatewayTransactions.collectAsStateWithLifecycle()
        val isFinanceStaff = currentUser.role == UserRole.TREASURER ||
            currentUser.role == UserRole.ADMIN ||
            currentUser.role == UserRole.SUPER_ADMIN

        uiState.selectedStudentForQrPayment?.let { student ->
            val targetInvoice = viewModel.invoices.value.find {
                it.studentId == student.id && it.status == InvoiceStatus.BELUM_LUNAS
            } ?: Invoice(
                id = "inv_topup_${student.id}",
                invoiceNumber = "INV-TOPUP-${student.nis}",
                studentId = student.id,
                studentName = student.fullName,
                guardianName = student.guardianName,
                title = "Terima Setoran Uang Saku Santri",
                category = "Uang Saku",
                amount = 100000L,
                dueDate = "Hari Ini",
                createdAt = SimpRepository.currentDateFormatted(),
                status = InvoiceStatus.BELUM_LUNAS
            )
            UnifiedCheckoutDialog(
                invoice = targetInvoice,
                student = student,
                initialTab = CheckoutTabMode.QRIS,
                isProcessing = uiState.paymentProcessing,
                availableSavingsBalance = viewModel.getStudentBalance(targetInvoice.studentId),
                isStaff = isFinanceStaff,
                paymentGatewayUiState = paymentGatewayUiState,
                paymentGatewayTransactions = paymentGatewayTransactions,
                onCreateGatewayCheckout = { inv, phone, channel ->
                    viewModel.createGatewayCheckout(inv, phone, channel)
                },
                onCheckGatewayStatus = { orderId ->
                    viewModel.refreshGatewayTransactionStatus(orderId)
                },
                onConfirmPayment = { method, phone ->
                    viewModel.showPaymentQrForStudent(null)
                    viewModel.startPaymentForInvoice(targetInvoice)
                    viewModel.processPaymentWithDana(method, phone)
                },
                onSubmitProof = { proof ->
                    viewModel.submitPaymentProof(proof)
                },
                onDismiss = {
                    viewModel.resetGatewayUiState()
                    viewModel.showPaymentQrForStudent(null)
                }
            )
        }

        uiState.selectedInvoiceForPayment?.let { invoice ->
            val targetStudent = viewModel.students.value.find { it.id == invoice.studentId }
            UnifiedCheckoutDialog(
                invoice = invoice,
                student = targetStudent,
                initialTab = CheckoutTabMode.PAYMENT_AND_PROOF,
                isProcessing = uiState.paymentProcessing,
                availableSavingsBalance = viewModel.getStudentBalance(invoice.studentId),
                isStaff = isFinanceStaff,
                paymentGatewayUiState = paymentGatewayUiState,
                paymentGatewayTransactions = paymentGatewayTransactions,
                onCreateGatewayCheckout = { inv, phone, channel ->
                    viewModel.createGatewayCheckout(inv, phone, channel)
                },
                onCheckGatewayStatus = { orderId ->
                    viewModel.refreshGatewayTransactionStatus(orderId)
                },
                onConfirmPayment = { method, phone ->
                    viewModel.processPaymentWithDana(method, phone)
                },
                onSubmitProof = { proof ->
                    viewModel.submitPaymentProof(proof)
                },
                onDismiss = {
                    viewModel.resetGatewayUiState()
                    viewModel.dismissPaymentDialog()
                }
            )
        }
    }

    // Payment Arrears Reminder Dialog Modal
    uiState.selectedInvoiceForReminderNotification?.let { invoice ->
        PaymentReminderNotificationDialog(
            invoice = invoice,
            canAccessQrisDana = currentUser.role.canAccessQrisDana,
            onDismiss = { viewModel.showReminderNotificationForInvoice(null) },
            onPayWithDana = { inv ->
                viewModel.showReminderNotificationForInvoice(null)
                if (currentUser.role.canAccessQrisDana) {
                    viewModel.startPaymentForInvoice(inv)
                }
            },
            onShowQrCode = {
                val studentList = viewModel.students.value
                val student = studentList.find { it.id == invoice.studentId } ?: studentList.firstOrNull()
                viewModel.showReminderNotificationForInvoice(null)
                if (currentUser.role.canAccessQrisDana && student != null) {
                    viewModel.showPaymentQrForStudent(student)
                }
            },
            onCopyWhatsAppMessage = { _ ->
                viewModel.showReminderNotificationForInvoice(null)
            }
        )
    }

    WhatsAppPhoneWarningDialogHost()

    // Digital Receipt Dialog Modal
    uiState.activeReceipt?.let { receipt ->
        ReceiptDialog(
            receipt = receipt,
            onDismiss = { viewModel.showReceipt(null) },
            onShareOrSave = { viewModel.showReceipt(null) }
        )
    }

    // RFID Card & Spending Limit Settings Dialog Modal
    uiState.selectedStudentForRfidSettings?.let { student ->
        val rfidCards by viewModel.rfidCards.collectAsStateWithLifecycle()
        val studentBalances by viewModel.studentBalances.collectAsStateWithLifecycle()
        val card = rfidCards[student.id] ?: StudentRfidCard(
            cardId = "RFID-2026-${student.nis.takeLast(4)}",
            studentId = student.id,
            studentName = student.fullName,
            studentNis = student.nis
        )
        val balance = studentBalances[student.id] ?: viewModel.getStudentBalance(student.id)

        RfidCardSettingsDialog(
            student = student,
            rfidCard = card,
            currentWalletBalance = balance,
            onDismiss = { viewModel.openRfidSettings(null) },
            onSaveSettings = { dailyLimit, singleLimit, allowCanteen, allowCoop, allowLaundry, notifyGuardian, threshold, notifyLowBalance ->
                viewModel.updateRfidDailyLimit(
                    studentId = student.id,
                    dailyLimit = dailyLimit,
                    singleLimit = singleLimit,
                    allowCanteen = allowCanteen,
                    allowCooperative = allowCoop,
                    allowLaundry = allowLaundry,
                    notifyGuardian = notifyGuardian,
                    minimumBalanceThreshold = threshold,
                    notifyOnLowBalance = notifyLowBalance
                )
            },
            onToggleBlock = { isBlocked -> viewModel.toggleRfidCardBlock(student.id, isBlocked) },
            onResetPin = { newPin -> viewModel.resetRfidPin(student.id, newPin) }
        )
    }

    // NFC / RFID Canteen Cashier Terminal POS Dialog Modal
    if (uiState.showCanteenTerminalDialog) {
        val students by viewModel.students.collectAsStateWithLifecycle()
        val rfidCards by viewModel.rfidCards.collectAsStateWithLifecycle()
        CanteenTerminalDialog(
            menuItems = viewModel.canteenMenu,
            students = students,
            rfidCards = rfidCards,
            onDismiss = { viewModel.openCanteenTerminal(false) },
            onProcessTap = { studentId, amount, items, cashier ->
                viewModel.processCanteenTapByStudent(studentId, amount, items, cashier, context)
            },
            onVerifyRfidPin = { studentId, candidatePin ->
                viewModel.verifyRfidPinAndUpgrade(studentId, candidatePin)
            }
        )
    }

    // Modal Peringatan Saldo Kartu RFID Menipis (In-App Alert)
    SimpLowBalanceAlertDialogHost(
        currentUser = currentUser,
        viewModel = viewModel
    )

    // Unified Monthly Fee Tariff Admin Screen (Room Database Persistence)
    if (uiState.showMonthlyFeeTariffAdminScreen) {
        val monthlyFeeConfig by viewModel.monthlyFeeConfig.collectAsStateWithLifecycle()
        val accessibleStudents by viewModel.accessibleStudents.collectAsStateWithLifecycle()
        UnifiedTariffAdminScreen(
            currentUser = currentUser,
            currentConfig = monthlyFeeConfig,
            activeStudents = accessibleStudents,
            onBack = { viewModel.setMonthlyFeeTariffAdminScreen(false) },
            onSaveTariffToRoom = { entity -> viewModel.saveTariffToRoom(context, entity) },
            onGenerateBatchInvoices = { cfg, targetClass -> viewModel.generateMonthlyInvoicesBatch(cfg, targetClass) }
        )
    }

    // One-Time Credential Reveal Dialog
    uiState.oneTimeCredentialReveal?.let { reveal ->
        Dialog(onDismissRequest = { viewModel.dismissOneTimeCredentialReveal() }) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("one_time_credential_reveal_dialog")
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(EmeraldContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Key,
                                contentDescription = "Kredensial Sementara",
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = reveal.title,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp,
                                color = EmeraldPrimary
                            )
                            Text(
                                text = reveal.subtitle,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = StatusWarningContainer,
                        border = BorderStroke(1.dp, StatusWarning.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Sandi sementara hanya tampil satu kali. Segera salin sebelum menutup.",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = StatusWarning,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(reveal.entries) { entry ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = "${entry.roleLabel} • ${entry.accountName}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Username: ${entry.username}",
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = EmeraldPrimary
                                    )
                                    Text(
                                        text = "Sandi Sementara: ${entry.temporaryPassword ?: "(tidak diubah)"}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val summaryText = buildString {
                                    appendLine(reveal.title)
                                    reveal.entries.forEach { entry ->
                                        appendLine("- ${entry.roleLabel} (${entry.accountName}) | User: ${entry.username} | Sandi: ${entry.temporaryPassword ?: "(tetap)"}")
                                    }
                                }.trim()
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("Kredensial_Sementara_NISWA", summaryText))
                                Toast.makeText(context, "Kredensial sementara disalin ke clipboard.", Toast.LENGTH_SHORT).show()
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("copy_one_time_credentials_button")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Salin Semua", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }

                        Button(
                            onClick = { viewModel.dismissOneTimeCredentialReveal() },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dismiss_one_time_credentials_button")
                        ) {
                            Text("Saya Sudah Catat", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    // Dialog Sandi Khusus Pengurus Santri untuk mengakses Menu Keuangan
    if (uiState.showOfficerFinancePasswordDialog && currentUser.role == UserRole.STUDENT_OFFICER) {
        UnifiedAuthorizationDialog(
            mode = AuthorizationMode.PASSWORD,
            title = "Kunci Menu Keuangan",
            subtitle = "Khusus Pengurus Santri • Masukkan sandi akses",
            onVerifyPassword = { enteredPassword ->
                viewModel.verifyOfficerFinancePassword(enteredPassword)
            },
            onDismiss = {
                viewModel.dismissOfficerFinancePasswordDialog()
            }
        )
    }
}

@Composable
private fun SimpLowBalanceAlertDialogHost(
    currentUser: UserProfile,
    viewModel: SimpViewModel
) {
    val lowBalanceAlert by RfidLowBalanceAlertService.instance.lastAlertEvent.collectAsStateWithLifecycle()
    lowBalanceAlert?.let { alert ->
        AlertDialog(
            onDismissRequest = { RfidLowBalanceAlertService.instance.clearAlertEvent() },
            icon = {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFFF3E0)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Warning,
                        contentDescription = "Peringatan",
                        tint = Color(0xFFE65100),
                        modifier = Modifier.size(28.dp)
                    )
                }
            },
            title = {
                Text(
                    text = "Saldo Kartu Santri Menipis!",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Saldo kartu ${alert.studentName}: ${SimpRepository.formatRupiah(alert.currentBalance)}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFC62828)
                    )
                    Text(
                        text = "Batas minimum: ${SimpRepository.formatRupiah(alert.threshold)}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                if (currentUser.role.canDepositPocketMoney) {
                    Button(
                        onClick = {
                            val targetStudent = viewModel.students.value.find { it.id == alert.studentId }
                            RfidLowBalanceAlertService.instance.clearAlertEvent()
                            if (targetStudent != null) {
                                val topUpInvoice = Invoice(
                                    id = "INV-TOPUP-${System.currentTimeMillis().toString().takeLast(6)}",
                                    invoiceNumber = "INV/TOPUP/${System.currentTimeMillis().toString().takeLast(5)}",
                                    studentId = targetStudent.id,
                                    studentName = targetStudent.fullName,
                                    guardianName = targetStudent.guardianName,
                                    title = "Terima Setoran Uang Saku",
                                    category = "Uang Saku (Setoran Saldo DANA)",
                                    amount = 50_000L,
                                    dueDate = SimpRepository.currentDateFormatted(),
                                    createdAt = SimpRepository.currentDateFormatted(),
                                    status = InvoiceStatus.BELUM_LUNAS,
                                    description = "Pemberitahuan setoran uang saku kartu RFID santri via DANA karena saldo menipis."
                                )
                                viewModel.startPaymentForInvoice(topUpInvoice)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DanaBlue)
                    ) {
                        Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Terima Setoran Uang Saku")
                    }
                } else {
                    Button(
                        onClick = { RfidLowBalanceAlertService.instance.clearAlertEvent() },
                        colors = ButtonDefaults.buttonColors(containerColor = DanaBlue)
                    ) {
                        Text("Tutup")
                    }
                }
            },
            dismissButton = {
                if (currentUser.role.canDepositPocketMoney) {
                    OutlinedButton(
                        onClick = { RfidLowBalanceAlertService.instance.clearAlertEvent() }
                    ) {
                        Text("Nanti Saja")
                    }
                }
            }
        )
    }
}
