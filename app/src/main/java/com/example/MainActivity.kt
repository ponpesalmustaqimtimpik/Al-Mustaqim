package com.example

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.service.AdzanNotificationService
import com.example.service.AutoFillAttendanceNotificationService
import com.example.service.LeaveRequestNotificationService
import com.example.service.PaymentDueReminderNotificationService
import com.example.service.RfidLowBalanceAlertService
import com.example.ui.SimpViewModel
import com.example.ui.scaffold.SimpApp
import com.example.ui.screens.SignInScreen
import com.example.ui.theme.SimpTheme
import com.example.util.configureAppCheck
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * MainActivity handles Android lifecycle, hardware deep-link intents,
 * AppCheck initialization, and session authentication routing.
 * Background workers and notification channels are managed centrally in SimpApplication.
 */
class MainActivity : FragmentActivity() {
    private var pendingTopUpStudentId by mutableStateOf<String?>(null)
    private var pendingReminderInvoiceId by mutableStateOf<String?>(null)
    private var pendingOpenAutoFillAttendance by mutableStateOf(false)
    private var pendingPrayerReminderName by mutableStateOf<String?>(null)
    private var pendingLeaveRequestId by mutableStateOf<String?>(null)
    private var pendingIntentNonce by mutableLongStateOf(0L)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure App Check for Firebase AI Logic and zero-trust security
        runCatching { configureAppCheck(this, intent) }
        if (savedInstanceState == null) {
            runCatching { handleIntent(intent) }
        }
        runCatching { enableEdgeToEdge() }
        setContent {
            AppRoot(
                pendingTopUpStudentId = pendingTopUpStudentId,
                pendingReminderInvoiceId = pendingReminderInvoiceId,
                pendingOpenAutoFillAttendance = pendingOpenAutoFillAttendance,
                pendingPrayerReminderName = pendingPrayerReminderName,
                pendingLeaveRequestId = pendingLeaveRequestId,
                pendingIntentNonce = pendingIntentNonce,
                onClearPendingTopUp = { pendingTopUpStudentId = null },
                onClearPendingReminderInvoice = { pendingReminderInvoiceId = null },
                onClearPendingOpenAutoFillAttendance = { pendingOpenAutoFillAttendance = false },
                onClearPendingPrayerReminder = { pendingPrayerReminderName = null },
                onClearPendingLeaveRequest = { pendingLeaveRequestId = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        runCatching { handleIntent(intent) }
    }

    private fun handleIntent(intent: Intent?) {
        val action = runCatching { intent?.action }.getOrNull() ?: return
        var handled = false
        when (action) {
            RfidLowBalanceAlertService.ACTION_TOP_UP_DANA -> {
                val studentId = runCatching { intent?.getStringExtra(RfidLowBalanceAlertService.EXTRA_STUDENT_ID) }.getOrNull()
                if (!studentId.isNullOrBlank()) {
                    pendingTopUpStudentId = studentId
                    handled = true
                }
            }
            PaymentDueReminderNotificationService.ACTION_OPEN_INVOICE_REMINDER -> {
                val invoiceId = runCatching { intent?.getStringExtra(PaymentDueReminderNotificationService.EXTRA_INVOICE_ID) }.getOrNull()
                if (!invoiceId.isNullOrBlank()) {
                    pendingReminderInvoiceId = invoiceId
                    handled = true
                }
            }
            AutoFillAttendanceNotificationService.ACTION_OPEN_AUTOFILL_ATTENDANCE_SUMMARY -> {
                pendingOpenAutoFillAttendance = true
                handled = true
            }
            AdzanNotificationService.ACTION_OPEN_PRAYER_REMINDER -> {
                pendingPrayerReminderName =
                    runCatching { intent?.getStringExtra(AdzanNotificationService.EXTRA_PRAYER_NAME) }.getOrNull() ?: "Sholat"
                handled = true
            }
            LeaveRequestNotificationService.ACTION_OPEN_LEAVE_REQUESTS -> {
                pendingLeaveRequestId =
                    runCatching { intent?.getStringExtra(LeaveRequestNotificationService.EXTRA_LEAVE_REQUEST_ID) }.getOrNull()
                        ?: "open_leave"
                handled = true
            }
        }
        if (handled) {
            pendingIntentNonce += 1L
        }
    }
}

@Composable
fun AppRoot(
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
    onClearPendingLeaveRequest: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val sessionPrefs = remember(context) {
        context.getSharedPreferences("niswa_login_prefs", Context.MODE_PRIVATE)
    }

    SimpTheme(
        visualMode = uiState.visualMode,
        darkTheme = true,
        isClassicTheme = uiState.isClassicTheme
    ) {
        // Sesi login dikelola strictly di memori (fail-closed pada cold launch).
        var isAuthenticatedSession by remember { mutableStateOf(false) }
        var logoutStatusMessage by remember { mutableStateOf<String?>(null) }

        // Hapus sisa kunci sesi/password lama dari SharedPreferences plaintext.
        LaunchedEffect(Unit) {
            runCatching {
                sessionPrefs.edit()
                    .remove("is_authenticated_session")
                    .remove("active_session_user_id")
                    .remove("saved_password")
                    .apply()
            }
        }

        // Pulihkan preferensi tema saat aplikasi dibuka; sinkronisasi cloud baru dimulai setelah sesi terautentikasi.
        LaunchedEffect(Unit) {
            runCatching {
                viewModel.restoreThemePaletteFromPrefs(context)
            }
        }

        if (!isAuthenticatedSession) {
            SignInScreenHost(
                viewModel = viewModel,
                visualMode = uiState.visualMode,
                logoutStatusMessage = logoutStatusMessage,
                onDismissLogoutStatus = { logoutStatusMessage = null },
                context = context,
                onAuthenticated = {
                    logoutStatusMessage = null
                    isAuthenticatedSession = true
                }
            )
        } else {
            LaunchedEffect(isAuthenticatedSession) {
                runCatching {
                    viewModel.startAutoSync(context)
                }
            }
            SimpApp(
                viewModel = viewModel,
                pendingTopUpStudentId = pendingTopUpStudentId,
                pendingReminderInvoiceId = pendingReminderInvoiceId,
                pendingOpenAutoFillAttendance = pendingOpenAutoFillAttendance,
                pendingPrayerReminderName = pendingPrayerReminderName,
                pendingLeaveRequestId = pendingLeaveRequestId,
                pendingIntentNonce = pendingIntentNonce,
                onClearPendingTopUp = onClearPendingTopUp,
                onClearPendingReminderInvoice = onClearPendingReminderInvoice,
                onClearPendingOpenAutoFillAttendance = onClearPendingOpenAutoFillAttendance,
                onClearPendingPrayerReminder = onClearPendingPrayerReminder,
                onClearPendingLeaveRequest = onClearPendingLeaveRequest,
                onSignOut = {
                    val signOutResult = runCatching {
                        viewModel.onUserSessionSignedOut()
                    }
                    val prefsCleanupResult = runCatching {
                        sessionPrefs.edit()
                            .remove("is_authenticated_session")
                            .remove("active_session_user_id")
                            .remove("saved_password")
                            .apply()
                    }
                    isAuthenticatedSession = false
                    logoutStatusMessage = when {
                        signOutResult.isFailure ->
                            "Sesi lokal ditutup, namun terjadi kendala saat logout: ${signOutResult.exceptionOrNull()?.localizedMessage ?: "gagal menutup sesi"}."
                        prefsCleanupResult.isFailure ->
                            "Sesi lokal ditutup, namun gagal membersihkan preferensi lokal."
                        else ->
                            "Anda telah keluar dari sesi lokal."
                    }
                }
            )
        }
    }
}

@Composable
private fun SignInScreenHost(
    viewModel: SimpViewModel,
    visualMode: com.example.ui.theme.AppVisualMode,
    logoutStatusMessage: String?,
    onDismissLogoutStatus: () -> Unit,
    context: Context,
    onAuthenticated: () -> Unit
) {
    val signInStudents by viewModel.students.collectAsStateWithLifecycle()
    val signInManagedUsers by viewModel.managedUsers.collectAsStateWithLifecycle()

    SignInScreen(
        sampleUsers = signInManagedUsers,
        students = signInStudents,
        visualMode = visualMode,
        statusMessage = logoutStatusMessage,
        onDismissStatusMessage = onDismissLogoutStatus,
        onSelectVisualMode = { mode ->
            viewModel.selectVisualMode(mode, context)
        },
        onDemoLogin = { _ ->
            // Fail-closed: tidak mengizinkan bypass login demo langsung ke sesi Admin tanpa kredensial.
        },
        onCredentialsLogin = { username, password ->
            val success = viewModel.loginWithCredentials(
                username,
                password,
                context.getString(R.string.firestore_database_id)
            )
            if (success) {
                onAuthenticated()
            }
            success
        },
        onGoogleSignInSuccess = { user ->
            viewModel.activateAuthenticatedSessionUser(user)
            onAuthenticated()
        },
        onBiometricSignInSuccess = { user ->
            viewModel.activateAuthenticatedSessionUser(user)
            onAuthenticated()
        }
    )
}
