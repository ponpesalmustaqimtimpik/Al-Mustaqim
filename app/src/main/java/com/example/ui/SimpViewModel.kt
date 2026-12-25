package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.entity.MonthlyFeeTariffEntity
import com.example.data.model.*
import com.example.data.repository.SimpRepository
import com.example.service.AiDashboardAnalysisType
import com.example.service.GeminiAiUiState
import com.example.service.CredentialAuthBridge
import com.example.service.GeminiPesantrenService
import com.example.service.HistoricalAttendanceAndFinanceSummary
import com.example.service.HistoricalInsightAggregator
import com.example.service.LiveGpsPoint
import com.example.service.NotificationCooldownManager
import com.example.service.PaymentGatewayUiState
import com.example.service.PesantrenAiSnapshot
import com.example.service.AttendanceNotificationFilterMode
import com.example.service.DisciplineNotification
import com.example.service.DisciplineNotificationService
import com.example.service.PocketMoneyNotification
import com.example.service.PocketMoneyNotificationService
import com.example.service.PredictiveInsightFocus
import com.example.service.PredictiveInsightUiState
import com.example.service.RfidCanteenTerminalService
import com.example.service.StudentAttendanceNotification
import com.example.service.StudentAttendanceNotificationService
import com.example.ui.components.SuperAdminWidgetConfig
import com.example.ui.theme.AppVisualMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class MainNavigationTab(val title: String) {
    DASHBOARD("Beranda"),
    STUDENTS("Santri"),
    EDUCATION("Tahfidz"),
    ATTENDANCE("Presensi"),
    FINANCE("Keuangan"),
    HEALTH_DESK("UKS"),
    DISCIPLINE("Disiplin"),
    LAUNDRY("Cucian"),
    PIKET_SAMBANGAN("Piket"),
    BILLING_PROOF("Tagihan"),
    NOTIFICATION_SETTINGS("Notifikasi"),
    ANNOUNCEMENTS("Pemberitahuan"),
    ADMIN_MASTER_DATA("Kurikulum"),
    ADMIN_AUDIT_LOG("Audit"),
    ADMIN_BACKUP("Cadang"),
    SUPER_ADMIN_USER_MANAGEMENT("Akun"),
    REPORTS("Laporan"),
    SETTINGS("Setelan"),
    DORMITORY("Asrama"),
    MADIN_EVALUATION("Madin"),
    MUDIK_MANAGEMENT("Mudik"),
    DAPUR_SANTRI("Dapur"),
    ANALYTICS_DASHBOARD("Statistik"),
    PPDB("PPDB")
}

fun bottomNavTabsForRole(role: UserRole): List<MainNavigationTab> = when (role) {
    UserRole.SUPER_ADMIN -> listOf(
        MainNavigationTab.DASHBOARD,
        MainNavigationTab.SUPER_ADMIN_USER_MANAGEMENT,
        MainNavigationTab.STUDENTS,
        MainNavigationTab.ATTENDANCE,
        MainNavigationTab.FINANCE
    )
    UserRole.ADMIN -> listOf(
        MainNavigationTab.DASHBOARD,
        MainNavigationTab.STUDENTS,
        MainNavigationTab.ATTENDANCE,
        MainNavigationTab.HEALTH_DESK,
        MainNavigationTab.ADMIN_MASTER_DATA
    )
    UserRole.TEACHER -> listOf(
        MainNavigationTab.DASHBOARD,
        MainNavigationTab.EDUCATION,
        MainNavigationTab.ATTENDANCE,
        MainNavigationTab.STUDENTS,
        MainNavigationTab.DISCIPLINE
    )
    UserRole.TREASURER -> listOf(
        MainNavigationTab.DASHBOARD,
        MainNavigationTab.STUDENTS,
        MainNavigationTab.FINANCE,
        MainNavigationTab.REPORTS
    )
    UserRole.GUARDIAN -> listOf(
        MainNavigationTab.DASHBOARD,
        MainNavigationTab.ATTENDANCE,
        MainNavigationTab.BILLING_PROOF,
        MainNavigationTab.FINANCE,
        MainNavigationTab.EDUCATION
    )
    UserRole.STUDENT -> listOf(
        MainNavigationTab.DASHBOARD,
        MainNavigationTab.EDUCATION,
        MainNavigationTab.ATTENDANCE,
        MainNavigationTab.FINANCE,
        MainNavigationTab.DISCIPLINE
    )
    UserRole.DIRECTOR -> listOf(
        MainNavigationTab.DASHBOARD,
        MainNavigationTab.STUDENTS,
        MainNavigationTab.EDUCATION,
        MainNavigationTab.FINANCE,
        MainNavigationTab.REPORTS
    )
    UserRole.STUDENT_OFFICER -> listOf(
        MainNavigationTab.DASHBOARD,
        MainNavigationTab.ATTENDANCE,
        MainNavigationTab.STUDENTS,
        MainNavigationTab.DISCIPLINE,
        MainNavigationTab.PIKET_SAMBANGAN
    )
}

fun allowedTabsForRole(role: UserRole): Set<MainNavigationTab> = when (role) {
    UserRole.SUPER_ADMIN -> MainNavigationTab.entries.toSet()
    UserRole.ADMIN -> setOf(
        MainNavigationTab.DASHBOARD,
        MainNavigationTab.STUDENTS,
        MainNavigationTab.EDUCATION,
        MainNavigationTab.ATTENDANCE,
        MainNavigationTab.HEALTH_DESK,
        MainNavigationTab.DISCIPLINE,
        MainNavigationTab.LAUNDRY,
        MainNavigationTab.PIKET_SAMBANGAN,
        MainNavigationTab.ADMIN_MASTER_DATA,
        MainNavigationTab.ADMIN_AUDIT_LOG,
        MainNavigationTab.ADMIN_BACKUP,
        MainNavigationTab.REPORTS,
        MainNavigationTab.ANNOUNCEMENTS,
        MainNavigationTab.NOTIFICATION_SETTINGS,
        MainNavigationTab.SETTINGS,
        MainNavigationTab.DORMITORY,
        MainNavigationTab.MADIN_EVALUATION,
        MainNavigationTab.MUDIK_MANAGEMENT,
        MainNavigationTab.DAPUR_SANTRI,
        MainNavigationTab.ANALYTICS_DASHBOARD,
        MainNavigationTab.PPDB
    )
    UserRole.TEACHER -> setOf(
        MainNavigationTab.DASHBOARD,
        MainNavigationTab.EDUCATION,
        MainNavigationTab.ATTENDANCE,
        MainNavigationTab.STUDENTS,
        MainNavigationTab.DISCIPLINE,
        MainNavigationTab.HEALTH_DESK,
        MainNavigationTab.PIKET_SAMBANGAN,
        MainNavigationTab.REPORTS,
        MainNavigationTab.NOTIFICATION_SETTINGS,
        MainNavigationTab.SETTINGS,
        MainNavigationTab.DORMITORY,
        MainNavigationTab.MADIN_EVALUATION,
        MainNavigationTab.MUDIK_MANAGEMENT,
        MainNavigationTab.ANALYTICS_DASHBOARD,
        MainNavigationTab.PPDB
    )
    UserRole.TREASURER -> setOf(
        MainNavigationTab.DASHBOARD,
        MainNavigationTab.STUDENTS,
        MainNavigationTab.FINANCE,
        MainNavigationTab.REPORTS,
        MainNavigationTab.ANNOUNCEMENTS,
        MainNavigationTab.NOTIFICATION_SETTINGS,
        MainNavigationTab.SETTINGS,
        MainNavigationTab.MUDIK_MANAGEMENT,
        MainNavigationTab.DAPUR_SANTRI,
        MainNavigationTab.ANALYTICS_DASHBOARD,
        MainNavigationTab.PPDB
    )
    UserRole.GUARDIAN -> setOf(
        MainNavigationTab.DASHBOARD,
        MainNavigationTab.ATTENDANCE,
        MainNavigationTab.BILLING_PROOF,
        MainNavigationTab.FINANCE,
        MainNavigationTab.EDUCATION,
        MainNavigationTab.HEALTH_DESK,
        MainNavigationTab.DISCIPLINE,
        MainNavigationTab.LAUNDRY,
        MainNavigationTab.PIKET_SAMBANGAN,
        MainNavigationTab.NOTIFICATION_SETTINGS,
        MainNavigationTab.SETTINGS,
        MainNavigationTab.MUDIK_MANAGEMENT,
        MainNavigationTab.ANALYTICS_DASHBOARD,
        MainNavigationTab.PPDB
    )
    UserRole.STUDENT -> setOf(
        MainNavigationTab.DASHBOARD,
        MainNavigationTab.EDUCATION,
        MainNavigationTab.ATTENDANCE,
        MainNavigationTab.FINANCE,
        MainNavigationTab.BILLING_PROOF,
        MainNavigationTab.DISCIPLINE,
        MainNavigationTab.HEALTH_DESK,
        MainNavigationTab.LAUNDRY,
        MainNavigationTab.PIKET_SAMBANGAN,
        MainNavigationTab.NOTIFICATION_SETTINGS,
        MainNavigationTab.SETTINGS,
        MainNavigationTab.MUDIK_MANAGEMENT,
        MainNavigationTab.ANALYTICS_DASHBOARD,
        MainNavigationTab.PPDB
    )
    UserRole.DIRECTOR -> setOf(
        MainNavigationTab.DASHBOARD,
        MainNavigationTab.STUDENTS,
        MainNavigationTab.EDUCATION,
        MainNavigationTab.ATTENDANCE,
        MainNavigationTab.FINANCE,
        MainNavigationTab.BILLING_PROOF,
        MainNavigationTab.DISCIPLINE,
        MainNavigationTab.HEALTH_DESK,
        MainNavigationTab.PIKET_SAMBANGAN,
        MainNavigationTab.ADMIN_AUDIT_LOG,
        MainNavigationTab.REPORTS,
        MainNavigationTab.ANNOUNCEMENTS,
        MainNavigationTab.NOTIFICATION_SETTINGS,
        MainNavigationTab.SETTINGS,
        MainNavigationTab.DORMITORY,
        MainNavigationTab.MADIN_EVALUATION,
        MainNavigationTab.MUDIK_MANAGEMENT,
        MainNavigationTab.DAPUR_SANTRI,
        MainNavigationTab.ANALYTICS_DASHBOARD,
        MainNavigationTab.PPDB
    )
    UserRole.STUDENT_OFFICER -> setOf(
        MainNavigationTab.DASHBOARD,
        MainNavigationTab.ATTENDANCE,
        MainNavigationTab.STUDENTS,
        MainNavigationTab.DISCIPLINE,
        MainNavigationTab.PIKET_SAMBANGAN,
        MainNavigationTab.ANNOUNCEMENTS,
        MainNavigationTab.FINANCE,
        MainNavigationTab.HEALTH_DESK,
        MainNavigationTab.LAUNDRY,
        MainNavigationTab.NOTIFICATION_SETTINGS,
        MainNavigationTab.SETTINGS,
        MainNavigationTab.DORMITORY,
        MainNavigationTab.MUDIK_MANAGEMENT,
        MainNavigationTab.DAPUR_SANTRI,
        MainNavigationTab.ANALYTICS_DASHBOARD,
        MainNavigationTab.PPDB
    )
}

enum class SnackbarActionType {
    OPEN_LEAVE_REQUESTS,
    NAVIGATE_TO_TAB,
    OPEN_ROLE_NOTIFICATIONS
}

fun UserRole.isPengurusOrGuru(): Boolean = canReceiveLeaveRequests

data class LastFirestoreExportSummary(
    val filePath: String,
    val fileName: String,
    val documentCount: Int,
    val collectionCount: Int,
    val sha256Short: String,
    val credentialsRedacted: Boolean,
    val exportedAtEpochMs: Long
)

data class SimpUiState(
    val currentTab: MainNavigationTab = MainNavigationTab.DASHBOARD,
    val showGlobalSearchDialog: Boolean = false,
    val showRoleSwitcher: Boolean = false,
    val showAddStudentDialog: Boolean = false,
    val showAddHafalanDialog: Boolean = false,
    val showLeaveRequestDialog: Boolean = false,
    val attendanceInitialSubTab: Int? = null,
    val financeInitialSubTab: Int? = null,
    val focusedPocketMoneyStudentId: String? = null,
    val showCreateInvoiceDialog: Boolean = false,
    val selectedInvoiceForPayment: Invoice? = null,
    val activePaymentTransaction: PaymentTransaction? = null,
    val paymentProcessing: Boolean = false,
    val activeReceipt: Receipt? = null,
    val selectedStudentDetail: Student? = null,
    val selectedStudentForQrPayment: Student? = null,
    val selectedInvoiceForReminderNotification: Invoice? = null,
    val snackbarMessage: String? = null,
    val snackbarActionLabel: String? = null,
    val snackbarActionType: SnackbarActionType? = null,
    val snackbarTargetTab: MainNavigationTab? = null,
    val isAlertSnackbar: Boolean = false,
    val showRoleNotificationDialog: Boolean = false,
    val unreadLeaveNotifications: List<LeaveRequest> = emptyList(),
    val studentSearchQuery: String = "",
    val selectedClassFilter: String = "Semua",
    val invoiceFilterStatus: String = "Semua",
    val selectedStudentForRfidSettings: Student? = null,
    val showCanteenTerminalDialog: Boolean = false,
    val selectedStudentForDiscipline: Student? = null,
    val showAddHealthDialog: Boolean = false,
    val showAddLaundryDialog: Boolean = false,
    val showUploadProofDialog: Boolean = false,
    val selectedInvoiceForProofUpload: Invoice? = null,
    val showManualTransferInputDialog: Boolean = false,
    val showMonthlyFeeConfigDialog: Boolean = false,
    val showMonthlyFeeTariffAdminScreen: Boolean = false,
    val showCredentialManagerDialog: Boolean = false,
    val oneTimeCredentialReveal: OneTimeCredentialReveal? = null,
    val showFirestoreAccountDialog: Boolean = false,
    val isFinanceUnlockedForOfficer: Boolean = false,
    val showOfficerFinancePasswordDialog: Boolean = false,
    val pendingFinanceSubTab: Int? = null,
    val pendingFinanceFilterStatus: String? = null,
    val visualMode: AppVisualMode = AppVisualMode.MODE_GRADIAN,
    val isDarkMode: Boolean? = true,
    val isClassicTheme: Boolean = false,
    val isClearingCloudHistory: Boolean = false,
    val isExportingFirestoreJson: Boolean = false,
    val lastFirestoreExportSummary: LastFirestoreExportSummary? = null
)

/**
 * Coordinator & Facade ViewModel utama aplikasi SIMP Al-Mustaqim.
 * Mengorkestrasi 4 Domain ViewModel terpisah:
 * - [pocketMoneyViewModel] (Uang saku, RFID kantin, auto-deduct)
 * - [billingFinanceViewModel] (Syahriyah, tagihan, kuitansi, Midtrans, kas operasional)
 * - [attendanceDisciplineViewModel] (Presensi, perizinan/mudik GPS, poin pelanggaran, UKS, laundry)
 * - [academicDormViewModel] (Nilai Madin, tahfidz, kamar asrama, jadwal piket, sambangan)
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SimpViewModel(
    val repository: SimpRepository = SimpRepository.getInstance()
) : ViewModel() {

    private val _uiState = MutableStateFlow(SimpUiState())
    val uiState: StateFlow<SimpUiState> = _uiState.asStateFlow()

    val pocketMoneyViewModel = PocketMoneyViewModel(repository, _uiState, viewModelScope)
    val billingFinanceViewModel = BillingFinanceViewModel(repository, _uiState, viewModelScope)
    val attendanceDisciplineViewModel = AttendanceDisciplineViewModel(
        repository = repository,
        sharedUiState = _uiState,
        externalScope = viewModelScope,
        startWatchersImmediately = true
    )
    val academicDormViewModel = AcademicDormViewModel(repository, _uiState, viewModelScope)

    // =========================================================================
    // CORE STATEFLOWS (User, Santri, Instansi, Sync, Audit, Pengumuman)
    // =========================================================================
    val currentUser: StateFlow<UserProfile> = repository.currentUser
    val institution: StateFlow<InstitutionSettings> = repository.institution
    val students: StateFlow<List<Student>> = repository.students
    val auditLogs: StateFlow<List<AuditLog>> = repository.auditLogs
    val announcements: StateFlow<List<Announcement>> = repository.announcements
    val sampleUsers = repository.sampleUsers
    val managedUsers: StateFlow<List<UserProfile>> = repository.managedUsers
    val autoSyncState: StateFlow<AutoSyncState> = repository.autoSyncState
    val isDeviceOnline: StateFlow<Boolean> = repository.isDeviceOnline
    val pendingOfflineSyncSummary: StateFlow<com.example.data.repository.PendingOfflineSyncSummary> = repository.pendingOfflineSyncSummary
    val hasPendingCloudWrites: StateFlow<Boolean> = repository.hasPendingCloudWrites
    val autoBackupConfig: StateFlow<AutoBackupConfig> = repository.autoBackupConfig
    val superAdminWidgetConfigs: StateFlow<List<SuperAdminWidgetConfig>> = repository.superAdminWidgetConfigs
    val uploadingPhotoStudentIds: StateFlow<Set<String>> = repository.uploadingPhotoStudentIds
    val pendingOfflinePhotoStudentIds: StateFlow<Set<String>> = repository.pendingOfflinePhotoStudentIds

    // =========================================================================
    // DELEGATED STATEFLOWS — POCKET MONEY & RFID
    // =========================================================================
    val pocketMoneyTransactions: StateFlow<List<PocketMoneyTransaction>> get() = pocketMoneyViewModel.pocketMoneyTransactions
    val studentBalances: StateFlow<Map<String, Long>> get() = pocketMoneyViewModel.studentBalances
    val pocketMoneyAuditLogs: StateFlow<List<PocketMoneyAuditLog>> get() = pocketMoneyViewModel.pocketMoneyAuditLogs
    val rfidCards: StateFlow<Map<String, StudentRfidCard>> get() = pocketMoneyViewModel.rfidCards
    val canteenTerminalService: RfidCanteenTerminalService get() = pocketMoneyViewModel.canteenTerminalService
    val canteenMenu get() = pocketMoneyViewModel.canteenMenu

    // =========================================================================
    // DELEGATED STATEFLOWS — BILLING, SYAHRIYAH & KAS OPERASIONAL
    // =========================================================================
    val invoices: StateFlow<List<Invoice>> get() = billingFinanceViewModel.invoices
    val transactions: StateFlow<List<PaymentTransaction>> get() = billingFinanceViewModel.transactions
    val paymentGatewayTransactions: StateFlow<List<PaymentGatewayTransaction>> get() = billingFinanceViewModel.paymentGatewayTransactions
    val receipts: StateFlow<List<Receipt>> get() = billingFinanceViewModel.receipts
    val paymentProofs: StateFlow<List<PaymentProofSubmission>> get() = billingFinanceViewModel.paymentProofs
    val operationalExpenses: StateFlow<List<OperationalExpense>> get() = billingFinanceViewModel.operationalExpenses
    val monthlyFeeConfig: StateFlow<MonthlyFeeConfig> get() = billingFinanceViewModel.monthlyFeeConfig
    val paymentGatewayUiState: StateFlow<PaymentGatewayUiState> get() = billingFinanceViewModel.paymentGatewayUiState

    // =========================================================================
    // DELEGATED STATEFLOWS — ATTENDANCE, PERIZINAN, DISIPLIN, UKS, LAUNDRY, MUDIK
    // =========================================================================
    val attendanceRecords: StateFlow<List<AttendanceRecord>> get() = attendanceDisciplineViewModel.attendanceRecords
    val permanentAttendanceStatuses: StateFlow<Map<String, AttendanceStatus>> get() = attendanceDisciplineViewModel.permanentAttendanceStatuses
    val permanentMadinStatuses: StateFlow<Map<String, AttendanceStatus>> get() = attendanceDisciplineViewModel.permanentMadinStatuses
    val disciplineRecords: StateFlow<List<DisciplineRecord>> get() = attendanceDisciplineViewModel.disciplineRecords
    val leaveRequests: StateFlow<List<LeaveRequest>> get() = attendanceDisciplineViewModel.leaveRequests
    val madinAttendanceRecords: StateFlow<List<MadinAttendanceRecord>> get() = attendanceDisciplineViewModel.madinAttendanceRecords
    val schoolAttendanceRecords: StateFlow<List<SchoolAttendanceRecord>> get() = attendanceDisciplineViewModel.schoolAttendanceRecords
    val weeklyAttendanceArchives: StateFlow<List<WeeklyAttendanceArchive>> get() = attendanceDisciplineViewModel.weeklyAttendanceArchives
    val formalSchoolClasses: List<String> get() = attendanceDisciplineViewModel.formalSchoolClasses
    val formalSchoolSubjects: List<String> get() = attendanceDisciplineViewModel.formalSchoolSubjects
    val formalSchoolPeriods: List<String> get() = attendanceDisciplineViewModel.formalSchoolPeriods
    val healthRecords: StateFlow<List<HealthRecord>> get() = attendanceDisciplineViewModel.healthRecords
    val disciplineViolations: StateFlow<List<DisciplineViolationItem>> get() = attendanceDisciplineViewModel.disciplineViolations
    val disciplineAchievements: StateFlow<List<DisciplineAchievementItem>> get() = attendanceDisciplineViewModel.disciplineAchievements
    val studentDisciplineActivityRecaps: StateFlow<Map<String, StudentDisciplineActivityRecap>>
        get() = attendanceDisciplineViewModel.studentDisciplineActivityRecaps
    val takziranList: StateFlow<List<TakziranItem>> get() = attendanceDisciplineViewModel.takziranList
    val customScoreModifiers: StateFlow<Map<String, Double>> get() = attendanceDisciplineViewModel.customScoreModifiers
    val laundryItems: StateFlow<List<LaundryItem>> get() = attendanceDisciplineViewModel.laundryItems
    val consulateRegions: StateFlow<List<ConsulateRegion>> get() = attendanceDisciplineViewModel.consulateRegions
    val mudikFleets: StateFlow<List<MudikFleet>> get() = attendanceDisciplineViewModel.mudikFleets
    val mudikPassengers: StateFlow<List<MudikPassenger>> get() = attendanceDisciplineViewModel.mudikPassengers
    val isAutoFillAttendanceEnabled: StateFlow<Boolean> get() = attendanceDisciplineViewModel.isAutoFillAttendanceEnabled
    val autoFillActivityStatuses: StateFlow<List<ScheduledActivityAutoFillStatus>> get() = attendanceDisciplineViewModel.autoFillActivityStatuses
    val autoFillWorkManagerStatus: StateFlow<AutoFillWorkManagerStatus> get() = attendanceDisciplineViewModel.autoFillWorkManagerStatus
    val autoFillSummaryHistory: StateFlow<List<AutoFillAttendanceSummaryEvent>> get() = attendanceDisciplineViewModel.autoFillSummaryHistory
    val attendanceWindowSettings: StateFlow<com.example.util.AttendanceWindowSettings> get() = attendanceDisciplineViewModel.attendanceWindowSettings
    val activeGpsTrackingFleetId: StateFlow<String?> get() = attendanceDisciplineViewModel.activeGpsTrackingFleetId
    val liveGpsPoint: StateFlow<LiveGpsPoint?> get() = attendanceDisciplineViewModel.liveGpsPoint
    val attendanceNotifications: StateFlow<List<StudentAttendanceNotification>> =
        StudentAttendanceNotificationService.instance.notifications
    val attendanceNotifEnabled: StateFlow<Boolean> =
        StudentAttendanceNotificationService.instance.isAttendanceNotifEnabled
    val attendanceNotifFilterMode: StateFlow<AttendanceNotificationFilterMode> =
        StudentAttendanceNotificationService.instance.filterMode
    val pocketMoneyNotifications: StateFlow<List<PocketMoneyNotification>> =
        PocketMoneyNotificationService.instance.notifications
    val disciplineNotifications: StateFlow<List<DisciplineNotification>> =
        DisciplineNotificationService.instance.notifications

    // =========================================================================
    // DELEGATED STATEFLOWS — ACADEMIC, TAHFIDZ, ASRAMA, PIKET & SAMBANGAN
    // =========================================================================
    val hafalanRecords: StateFlow<List<HafalanRecord>> get() = academicDormViewModel.hafalanRecords
    val madinClasses: List<MadinClass> get() = academicDormViewModel.madinClasses
    val madinSessions: StateFlow<List<MadinSession>> get() = academicDormViewModel.madinSessions
    val madinWeeklySchedule: List<MadinDailyScheduleItem> get() = academicDormViewModel.madinWeeklySchedule
    val dailyLessons: StateFlow<List<DailyLesson>> get() = academicDormViewModel.dailyLessons
    val masterTeachers: StateFlow<List<MasterTeacher>> get() = academicDormViewModel.masterTeachers
    val masterKitabs: StateFlow<List<MasterKitab>> get() = academicDormViewModel.masterKitabs
    val madinClassConfigs: StateFlow<List<MadinClassConfig>> get() = academicDormViewModel.madinClassConfigs
    val dormRooms: StateFlow<List<DormRoom>> get() = academicDormViewModel.dormRooms
    val madinScores: StateFlow<List<MadinScoreRecord>> get() = academicDormViewModel.madinScores
    val piketAssignments: StateFlow<List<DormPiketAssignment>> get() = academicDormViewModel.piketAssignments
    val sambanganTickets: StateFlow<List<SambanganVisitTicket>> get() = academicDormViewModel.sambanganTickets
    val completedMutabaahIds: StateFlow<Set<String>> get() = academicDormViewModel.completedMutabaahIds
    val studentDailyDays: StateFlow<Map<String, Set<Int>>> get() = academicDormViewModel.studentDailyDays

    // =========================================================================
    // AI STATE & CROSS-DOMAIN AGGREGATED STATEFLOWS
    // =========================================================================
    private val _geminiUiState = MutableStateFlow<GeminiAiUiState>(GeminiAiUiState.Idle)
    val geminiUiState: StateFlow<GeminiAiUiState> = _geminiUiState.asStateFlow()

    private val _activeAiAnalysisType = MutableStateFlow(AiDashboardAnalysisType.EXECUTIVE_BRIEFING)
    val activeAiAnalysisType: StateFlow<AiDashboardAnalysisType> = _activeAiAnalysisType.asStateFlow()

    private var aiStreamJob: Job? = null

    private val _predictiveInsightState = MutableStateFlow<PredictiveInsightUiState>(PredictiveInsightUiState.Idle)
    val predictiveInsightState: StateFlow<PredictiveInsightUiState> = _predictiveInsightState.asStateFlow()

    private val _predictiveInsightFocus = MutableStateFlow(PredictiveInsightFocus.COMBINED)
    val predictiveInsightFocus: StateFlow<PredictiveInsightFocus> = _predictiveInsightFocus.asStateFlow()

    private var predictiveInsightJob: Job? = null

    init {
        viewModelScope.launch {
            repository.currentUser
                .map { it.id to it.role }
                .distinctUntilChanged()
                .drop(1)
                .catch { t ->
                    if (t is CancellationException) throw t
                    Log.w("SimpViewModel", "currentUser route guard failed safely", t)
                }
                .collect {
                    runCatching { enforceActiveRoleRouteAccess(repository.currentUser.value) }
                }
        }
    }

    val accessibleStudents: StateFlow<List<Student>> = combine(students, currentUser) { allStudents, user ->
        if (user.role == UserRole.GUARDIAN && !user.linkedStudentId.isNullOrBlank()) {
            allStudents.filter { it.id == user.linkedStudentId }
        } else if (user.role == UserRole.STUDENT && !user.linkedStudentId.isNullOrBlank()) {
            allStudents.filter { it.id == user.linkedStudentId }
        } else {
            allStudents
        }
    }
        .catch { t ->
            if (t is CancellationException) throw t
            Log.w("SimpViewModel", "accessibleStudents flow error handled safely", t)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val roleNotificationBadgeCount: StateFlow<Int> = combine(
        listOf(
            currentUser,
            students,
            leaveRequests,
            paymentProofs,
            invoices,
            healthRecords,
            hafalanRecords,
            disciplineViolations,
            laundryItems,
            pocketMoneyTransactions,
            rfidCards,
            managedUsers,
            autoFillSummaryHistory,
            RoleNotificationGenerator.readNotificationIds,
            RoleNotificationGenerator.disabledRoleCategoryKeys,
            attendanceNotifications,
            attendanceNotifEnabled,
            attendanceNotifFilterMode,
            pocketMoneyNotifications,
            disciplineNotifications
        )
    ) { values -> values }
        .mapLatest { values ->
            delay(500L)
            try {
                @Suppress("UNCHECKED_CAST")
                val user = values[0] as UserProfile
                @Suppress("UNCHECKED_CAST")
                val notifications = RoleNotificationGenerator.buildNotificationsForUser(
                    user = user,
                    students = values[1] as List<Student>,
                    leaveRequests = values[2] as List<LeaveRequest>,
                    paymentProofs = values[3] as List<PaymentProofSubmission>,
                    invoices = values[4] as List<Invoice>,
                    healthRecords = values[5] as List<HealthRecord>,
                    hafalanRecords = values[6] as List<HafalanRecord>,
                    disciplineViolations = values[7] as List<DisciplineViolationItem>,
                    laundryItems = values[8] as List<LaundryItem>,
                    pocketMoneyTransactions = values[9] as List<PocketMoneyTransaction>,
                    rfidCards = values[10] as Map<String, StudentRfidCard>,
                    managedUsers = values[11] as List<UserProfile>,
                    autoFillSummaries = values[12] as List<AutoFillAttendanceSummaryEvent>,
                    readIdsOverride = values[13] as Set<String>,
                    attendanceNotifications = values[15] as List<StudentAttendanceNotification>,
                    pocketMoneyNotifications = values[18] as List<PocketMoneyNotification>,
                    disciplineNotifications = values[19] as List<DisciplineNotification>,
                    disabledCategoryKeysOverride = values[14] as Set<String>
                )
                notifications.count { !it.isRead }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.w("SimpViewModel", "roleNotificationBadgeCount failed safely", t)
                0
            }
        }
        .catch { t ->
            if (t is CancellationException) throw t
            Log.w("SimpViewModel", "roleNotificationBadgeCount flow failed safely", t)
            emit(0)
        }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0
        )

    // =========================================================================
    // DELEGATED METHODS — POCKET MONEY & RFID
    // =========================================================================
    fun getStudentBalance(studentId: String): Long = pocketMoneyViewModel.getStudentBalance(studentId)
    fun updateStudentDailyCanteenLimit(studentId: String, newLimit: Long) = pocketMoneyViewModel.updateStudentDailyCanteenLimit(studentId, newLimit)
    fun deletePocketMoneyAuditLogsPermanent(logIds: Set<String>) = pocketMoneyViewModel.deletePocketMoneyAuditLogsPermanent(logIds)
    fun deleteAllPocketMoneyAuditLogsPermanent() = pocketMoneyViewModel.deleteAllPocketMoneyAuditLogsPermanent()
    fun topUpPocketMoneyViaDana(studentId: String, amount: Long, payerName: String) = pocketMoneyViewModel.topUpPocketMoneyViaDana(studentId, amount, payerName)
    fun withdrawPocketMoney(studentId: String, amount: Long, categoryPurpose: String, recordedBy: String) = pocketMoneyViewModel.withdrawPocketMoney(studentId, amount, categoryPurpose, recordedBy)
    fun cancelScheduledPocketMoneyWithdrawal(studentId: String, scheduleLabel: String, recordedBy: String) = pocketMoneyViewModel.cancelScheduledPocketMoneyWithdrawal(studentId, scheduleLabel, recordedBy)
    fun openRfidSettings(student: Student?) = pocketMoneyViewModel.openRfidSettings(student)
    fun updateRfidDailyLimit(
        studentId: String,
        dailyLimit: Long,
        singleLimit: Long,
        allowCanteen: Boolean,
        allowCooperative: Boolean,
        allowLaundry: Boolean,
        notifyGuardian: Boolean,
        minimumBalanceThreshold: Long = 15_000L,
        notifyOnLowBalance: Boolean = true
    ) = pocketMoneyViewModel.updateRfidDailyLimit(
        studentId, dailyLimit, singleLimit, allowCanteen, allowCooperative, allowLaundry,
        notifyGuardian, minimumBalanceThreshold, notifyOnLowBalance
    )
    fun checkLowBalances(context: Context? = null) = pocketMoneyViewModel.checkLowBalances(context)
    fun toggleRfidCardBlock(studentId: String, isBlocked: Boolean) = pocketMoneyViewModel.toggleRfidCardBlock(studentId, isBlocked)
    fun resetRfidPin(studentId: String, newPin: String) = pocketMoneyViewModel.resetRfidPin(studentId, newPin)
    fun verifyRfidPinAndUpgrade(studentId: String, candidatePin: String): Boolean =
        pocketMoneyViewModel.verifyRfidPinAndUpgrade(studentId, candidatePin)
    fun openCanteenTerminal(show: Boolean) = pocketMoneyViewModel.openCanteenTerminal(show)
    fun processCanteenTapByStudent(
        studentId: String,
        amount: Long,
        orderedItems: List<CanteenOrderItem>,
        cashierName: String = "Kasir Kantin Pesantren #01",
        context: Context? = null
    ): TapTransactionResult = pocketMoneyViewModel.processCanteenTapByStudent(studentId, amount, orderedItems, cashierName, context)
    fun processCanteenTapByUid(
        rfidUid: String,
        amount: Long,
        orderedItems: List<CanteenOrderItem>,
        cashierName: String = "Kasir Kantin Pesantren #01",
        context: Context? = null
    ): TapTransactionResult = pocketMoneyViewModel.processCanteenTapByUid(rfidUid, amount, orderedItems, cashierName, context)

    // =========================================================================
    // DELEGATED METHODS — BILLING, SYAHRIYAH, RECEIPTS & KAS OPERASIONAL
    // =========================================================================
    fun addOperationalExpense(expense: OperationalExpense) = billingFinanceViewModel.addOperationalExpense(expense)
    fun upsertOperationalExpense(expense: OperationalExpense, showSnackbar: Boolean = false) =
        billingFinanceViewModel.upsertOperationalExpense(expense, showSnackbar)
    fun syncDapurSantriToCashbookAndCloud(
        context: Context? = null,
        dapurState: DapurSantriUiState,
        showFeedback: Boolean = false
    ) {
        repository.syncDapurSantriPlanToFinanceAndCloud(
            context = context,
            dapurState = dapurState,
            recordAuditLog = showFeedback
        )
        if (showFeedback) {
            val msg = if (dapurState.totalRealisasiAktual > 0L) {
                "Belanja DapurSantri (${SimpRepository.formatRupiah(dapurState.totalRealisasiAktual)}) dicatat ke Kas Operasional & disinkronkan ke Cloud."
            } else {
                "Rencana DapurSantri disinkronkan ke Cloud (centang/isi realisasi belanja untuk mencatat ke Kas Operasional)."
            }
            _uiState.update { it.copy(snackbarMessage = msg) }
        }
    }
    fun deleteOperationalExpense(id: String) = billingFinanceViewModel.deleteOperationalExpense(id)
    fun setCreateInvoiceDialog(show: Boolean) = billingFinanceViewModel.setCreateInvoiceDialog(show)
    fun createInvoice(invoice: Invoice) = billingFinanceViewModel.createInvoice(invoice)
    fun setInvoiceFilterStatus(status: String) = billingFinanceViewModel.setInvoiceFilterStatus(status)
    fun setManualTransferInputDialog(show: Boolean) = billingFinanceViewModel.setManualTransferInputDialog(show)
    fun setMonthlyFeeConfigDialog(show: Boolean) = billingFinanceViewModel.setMonthlyFeeConfigDialog(show)
    fun setMonthlyFeeTariffAdminScreen(show: Boolean) = billingFinanceViewModel.setMonthlyFeeTariffAdminScreen(show)
    fun saveTariffToRoom(entity: MonthlyFeeTariffEntity, context: Context? = null) = billingFinanceViewModel.saveTariffToRoom(entity, context)
    fun saveTariffToRoom(context: Context, entity: MonthlyFeeTariffEntity) = billingFinanceViewModel.saveTariffToRoom(context, entity)
    fun loadTariffFromRoom(context: Context? = null) = billingFinanceViewModel.loadTariffFromRoom(context)
    fun updateMonthlyFeeConfig(config: MonthlyFeeConfig) = billingFinanceViewModel.updateMonthlyFeeConfig(config)
    fun generateMonthlyInvoicesBatch(config: MonthlyFeeConfig, targetClass: String = "Semua Jenjang") = billingFinanceViewModel.generateMonthlyInvoicesBatch(config, targetClass)
    fun recordManualTransferReceiptByTreasurer(request: ManualTransferReceiptRequest) = billingFinanceViewModel.recordManualTransferReceiptByTreasurer(request)
    fun startPaymentForInvoice(invoice: Invoice) = billingFinanceViewModel.startPaymentForInvoice(invoice)
    fun dismissPaymentDialog() = billingFinanceViewModel.dismissPaymentDialog()
    fun processPaymentWithDana(method: PaymentMethod, phone: String) = billingFinanceViewModel.processPaymentWithDana(method, phone)
    fun showReceipt(receipt: Receipt?) = billingFinanceViewModel.showReceipt(receipt)
    fun showPaymentQrForStudent(student: Student?) = billingFinanceViewModel.showPaymentQrForStudent(student)
    fun showReminderNotificationForInvoice(invoice: Invoice?) = billingFinanceViewModel.showReminderNotificationForInvoice(invoice)
    fun setUploadProofDialog(show: Boolean, invoice: Invoice? = null) = billingFinanceViewModel.setUploadProofDialog(show, invoice)
    fun submitPaymentProof(proof: PaymentProofSubmission) = billingFinanceViewModel.submitPaymentProof(proof)
    fun verifyPaymentProof(proofId: String, isApproved: Boolean) = billingFinanceViewModel.verifyPaymentProof(proofId, isApproved)
    fun payInvoiceWithPocketMoneyBalance(invoiceId: String) = billingFinanceViewModel.payInvoiceWithPocketMoneyBalance(invoiceId)
    fun autoDebitAllEligibleInvoices() = billingFinanceViewModel.autoDebitAllEligibleInvoices()
    fun approveAllPendingPaymentProofs() = billingFinanceViewModel.approveAllPendingPaymentProofs()
    fun checkPaymentDueInvoices(context: Context, forceNotify: Boolean = false) = billingFinanceViewModel.checkPaymentDueInvoices(context, forceNotify)
    fun resetGatewayUiState() = billingFinanceViewModel.resetGatewayUiState()
    fun createGatewayCheckout(invoice: Invoice, payerPhone: String, channel: GatewayChannel = GatewayChannel.SNAP_ALL) =
        billingFinanceViewModel.createGatewayCheckout(invoice, payerPhone, channel)
    fun refreshGatewayTransactionStatus(orderId: String) = billingFinanceViewModel.refreshGatewayTransactionStatus(orderId)

    // =========================================================================
    // DELEGATED METHODS — ATTENDANCE, DISIPLIN, PERIZINAN, UKS, LAUNDRY, MUDIK
    // =========================================================================
    fun getStudentActivityScore(studentId: String): StudentActivityScore = attendanceDisciplineViewModel.getStudentActivityScore(studentId)
    fun getAllStudentActivityScores(): List<StudentActivityScore> = attendanceDisciplineViewModel.getAllStudentActivityScores()
    fun assignTakziran(studentId: String, punishmentDescription: String, notes: String = "") = attendanceDisciplineViewModel.assignTakziran(studentId, punishmentDescription, notes)
    fun updateTakziranStatus(takziranId: String, newStatus: TakziranStatus, notes: String = "") = attendanceDisciplineViewModel.updateTakziranStatus(takziranId, newStatus, notes)
    fun updateDisciplineSanctionStatus(recordId: String, newStatus: TakziranSanctionStatus, completionNote: String = "") =
        attendanceDisciplineViewModel.updateDisciplineSanctionStatus(recordId, newStatus, completionNote)
    fun markDisciplineSanctionCompleted(recordId: String, completionNote: String = "") =
        attendanceDisciplineViewModel.markDisciplineSanctionCompleted(recordId, completionNote)
    fun getStudentDisciplineActivityRecap(studentId: String): StudentDisciplineActivityRecap =
        attendanceDisciplineViewModel.getStudentDisciplineActivityRecap(studentId)
    fun markActivityGroupSanctionsCompleted(studentId: String, activityLabel: String, completionNote: String = "") =
        attendanceDisciplineViewModel.markActivityGroupSanctionsCompleted(studentId, activityLabel, completionNote)
    fun markAllStudentSanctionsCompleted(studentId: String, completionNote: String = "") =
        attendanceDisciplineViewModel.markAllStudentSanctionsCompleted(studentId, completionNote)
    fun reportPiketViolation(assignment: DormPiketAssignment, absentStudentNames: List<String> = assignment.assignedStudents, notes: String = "") =
        attendanceDisciplineViewModel.reportPiketViolation(assignment, absentStudentNames, notes)
    fun updateCustomScoreModifier(studentId: String, modifier: Double) = attendanceDisciplineViewModel.updateCustomScoreModifier(studentId, modifier)
    fun checkAndAlertSuperAdminForTakziran(studentId: String) = attendanceDisciplineViewModel.checkAndAlertSuperAdminForTakziran(studentId)
    fun toggleAutoFillAttendance(enabled: Boolean) = attendanceDisciplineViewModel.toggleAutoFillAttendance(enabled)
    fun updateAttendanceWindowSettings(
        isEnabled: Boolean,
        durationMinutes: Int,
        allowAdminOverride: Boolean = attendanceWindowSettings.value.allowAdminOverride
    ) = attendanceDisciplineViewModel.updateAttendanceWindowSettings(isEnabled, durationMinutes, allowAdminOverride)
    fun triggerAutoFillOverdueAttendance(forceAllToday: Boolean = false) = attendanceDisciplineViewModel.triggerAutoFillOverdueAttendance(forceAllToday)
    fun triggerAutoFillSingleActivity(activityId: String) = attendanceDisciplineViewModel.triggerAutoFillSingleActivity(activityId)
    fun setLeaveRequestDialog(show: Boolean) = attendanceDisciplineViewModel.setLeaveRequestDialog(show)
    fun openLeaveRequestsSection() = attendanceDisciplineViewModel.openLeaveRequestsSection()
    fun clearAttendanceInitialSubTab() = attendanceDisciplineViewModel.clearAttendanceInitialSubTab()
    fun submitLeaveRequest(request: LeaveRequest) = attendanceDisciplineViewModel.submitLeaveRequest(request)
    fun triggerLeaveNotificationCheck() = attendanceDisciplineViewModel.triggerLeaveNotificationCheck()
    fun updateLeaveStatus(requestId: String, newStatus: LeaveStatus, notes: String?) = attendanceDisciplineViewModel.updateLeaveStatus(requestId, newStatus, notes)
    fun markLeaveReturned(requestId: String) = attendanceDisciplineViewModel.markLeaveReturned(requestId)
    fun recordLeaveOverstayToTakziran(request: LeaveRequest, overdueMinutes: Long) = attendanceDisciplineViewModel.recordLeaveOverstayToTakziran(request, overdueMinutes)
    fun evaluateActiveLeaveDeadlines(autoRecordOverstayToTakziran: Boolean = false) = attendanceDisciplineViewModel.evaluateActiveLeaveDeadlines(autoRecordOverstayToTakziran)
    fun recordMadinAttendance(records: List<MadinAttendanceRecord>) = attendanceDisciplineViewModel.recordMadinAttendance(records)
    fun recordAttendance(records: List<AttendanceRecord>) = attendanceDisciplineViewModel.recordAttendance(records)
    fun updateAttendanceRecord(recordId: String, newStatus: AttendanceStatus, notes: String? = null) = attendanceDisciplineViewModel.updateAttendanceRecord(recordId, newStatus, notes)
    fun deleteAttendanceRecord(recordId: String) = attendanceDisciplineViewModel.deleteAttendanceRecord(recordId)
    fun setAttendanceStatusPermanent(record: AttendanceRecord) = attendanceDisciplineViewModel.setAttendanceStatusPermanent(record)
    fun setMadinAttendanceStatusPermanent(record: MadinAttendanceRecord) = attendanceDisciplineViewModel.setMadinAttendanceStatusPermanent(record)
    fun recordJamaahAttendance(records: List<AttendanceRecord>) = attendanceDisciplineViewModel.recordJamaahAttendance(records)
    fun processSundayAttendanceResetAndTakziran() = attendanceDisciplineViewModel.processSundayAttendanceResetAndTakziran()
    fun refreshDisciplineFromFirestore() = attendanceDisciplineViewModel.refreshDisciplineFromFirestore()
    fun setAddHealthDialog(show: Boolean) = attendanceDisciplineViewModel.setAddHealthDialog(show)
    fun addHealthRecord(record: HealthRecord) = attendanceDisciplineViewModel.addHealthRecord(record)
    fun updateHealthStatus(recordId: String, newStatus: HealthStatus, nurseNotes: String = "") = attendanceDisciplineViewModel.updateHealthStatus(recordId, newStatus, nurseNotes)
    fun setSelectedStudentForDiscipline(student: Student?) = attendanceDisciplineViewModel.setSelectedStudentForDiscipline(student)
    fun getStudentDisciplineSummary(studentId: String): StudentDisciplineSummary = attendanceDisciplineViewModel.getStudentDisciplineSummary(studentId)
    fun addDisciplineViolation(violation: DisciplineViolationItem) = attendanceDisciplineViewModel.addDisciplineViolation(violation)
    fun addDisciplineAchievement(achievement: DisciplineAchievementItem) = attendanceDisciplineViewModel.addDisciplineAchievement(achievement)
    fun setAddLaundryDialog(show: Boolean) = attendanceDisciplineViewModel.setAddLaundryDialog(show)
    fun addLaundryItem(item: LaundryItem) = attendanceDisciplineViewModel.addLaundryItem(item)
    fun updateLaundryStatus(itemId: String, newStatus: LaundryStatus) = attendanceDisciplineViewModel.updateLaundryStatus(itemId, newStatus)
    fun getGuardianAttendanceSummary(studentId: String): GuardianStudentAttendanceSummary = attendanceDisciplineViewModel.getGuardianAttendanceSummary(studentId)
    fun recordSchoolAttendance(records: List<SchoolAttendanceRecord>) = attendanceDisciplineViewModel.recordSchoolAttendance(records)
    fun addConsulateRegion(region: ConsulateRegion) = attendanceDisciplineViewModel.addConsulateRegion(region)
    fun addMudikFleet(fleet: MudikFleet) = attendanceDisciplineViewModel.addMudikFleet(fleet)
    fun updateMudikFleetStatus(fleetId: String, status: MudikFleetStatus) = attendanceDisciplineViewModel.updateMudikFleetStatus(fleetId, status)
    fun addMudikPassenger(passenger: MudikPassenger): Boolean = attendanceDisciplineViewModel.addMudikPassenger(passenger)
    fun deleteMudikPassenger(passengerId: String) = attendanceDisciplineViewModel.deleteMudikPassenger(passengerId)
    fun togglePassengerBoarding(passengerId: String) = attendanceDisciplineViewModel.togglePassengerBoarding(passengerId)
    fun togglePassengerPayment(passengerId: String) = attendanceDisciplineViewModel.togglePassengerPayment(passengerId)
    fun startFleetGpsBroadcast(context: Context, fleetId: String, checkpoint: String = "") =
        attendanceDisciplineViewModel.startFleetGpsBroadcast(context, fleetId, checkpoint)
    fun stopFleetGpsBroadcast(fleetId: String? = activeGpsTrackingFleetId.value) =
        attendanceDisciplineViewModel.stopFleetGpsBroadcast(fleetId)
    fun updateMudikFleetCheckpoint(fleetId: String, checkpoint: String) =
        attendanceDisciplineViewModel.updateMudikFleetCheckpoint(fleetId, checkpoint)

    // =========================================================================
    // DELEGATED METHODS — ACADEMIC, TAHFIDZ, ASRAMA, PIKET & SAMBANGAN
    // =========================================================================
    fun updateSambanganTickets(tickets: List<SambanganVisitTicket>) = academicDormViewModel.updateSambanganTickets(tickets)
    fun updateCompletedMutabaahIds(ids: Set<String>) = academicDormViewModel.updateCompletedMutabaahIds(ids)
    fun updateStudentDailyDays(daysMap: Map<String, Set<Int>>) = academicDormViewModel.updateStudentDailyDays(daysMap)
    fun updatePiketAssignmentsAndSync(assignments: List<DormPiketAssignment>) = academicDormViewModel.updatePiketAssignmentsAndSync(assignments)
    fun saveMasterTeacher(teacher: MasterTeacher, context: Context? = null) = academicDormViewModel.saveMasterTeacher(teacher, context)
    fun deleteMasterTeacher(teacherId: String, context: Context? = null) = academicDormViewModel.deleteMasterTeacher(teacherId, context)
    fun saveMasterKitab(kitab: MasterKitab, context: Context? = null) = academicDormViewModel.saveMasterKitab(kitab, context)
    fun deleteMasterKitab(kitabId: String, context: Context? = null) = academicDormViewModel.deleteMasterKitab(kitabId, context)
    fun saveMadinClassConfig(config: MadinClassConfig, context: Context? = null) = academicDormViewModel.saveMadinClassConfig(config, context)
    fun moveStudentRoom(studentId: String, targetRoomId: String, reason: String = "") = academicDormViewModel.moveStudentRoom(studentId, targetRoomId, reason)
    fun addDormRoom(room: DormRoom) = academicDormViewModel.addDormRoom(room)
    fun updateDormRoom(room: DormRoom) = academicDormViewModel.updateDormRoom(room)
    fun saveMadinScore(record: MadinScoreRecord) = academicDormViewModel.saveMadinScore(record)
    fun batchSaveMadinScores(records: List<MadinScoreRecord>) = academicDormViewModel.batchSaveMadinScores(records)
    fun setAddHafalanDialog(show: Boolean) = academicDormViewModel.setAddHafalanDialog(show)
    fun recordHafalan(record: HafalanRecord) = academicDormViewModel.recordHafalan(record)
    fun approveHafalan(recordId: String, newStatus: HafalanStatus) = academicDormViewModel.approveHafalan(recordId, newStatus)
    fun updateMadinSession(sessionId: String, newKitabTitle: String, newTeacherName: String, newCategory: String) =
        academicDormViewModel.updateMadinSession(sessionId, newKitabTitle, newTeacherName, newCategory)
    fun addMadinSession(sessionName: String, timeRange: String, kitabTitle: String, teacherName: String, category: String) =
        academicDormViewModel.addMadinSession(sessionName, timeRange, kitabTitle, teacherName, category)

    // =========================================================================
    // CORE SYNC, BACKUP, AUDIT & ANNOUNCEMENTS
    // =========================================================================
    fun updateSuperAdminWidgetConfigs(configs: List<SuperAdminWidgetConfig>) {
        repository.updateSuperAdminWidgetConfigs(configs)
    }

    fun startAutoSync(context: Context? = null) {
        repository.startAutoSync(context)
    }

    fun setShowFirestoreAccountDialog(show: Boolean) {
        _uiState.update { it.copy(showFirestoreAccountDialog = show) }
    }

    fun saveFirestoreAccountAndSync(
        email: String,
        label: String,
        deviceName: String,
        clusterCode: String,
        context: Context? = null
    ) {
        repository.saveFirestoreAccountConfig(email, label, deviceName, clusterCode, context)
        _uiState.update {
            it.copy(snackbarMessage = "Akun Cloud ($email) aktif & semua data disinkronkan.")
        }
    }

    fun disconnectFirestoreAccount(context: Context? = null) {
        repository.disconnectFirestoreAccount(context)
        _uiState.update {
            it.copy(snackbarMessage = "Akun Cloud terkunci permanen & tetap aktif (tidak dapat keluar).")
        }
    }

    fun toggleAutoSync(enabled: Boolean, context: Context? = null) {
        repository.setAutoSyncEnabled(true, context)
        _uiState.update {
            it.copy(snackbarMessage = "Simpan & Sync Otomatis selalu aktif pada setiap perubahan data.")
        }
    }

    fun toggleAutoBackup(enabled: Boolean) {
        repository.setAutoBackupEnabled(enabled)
        val msg = if (enabled) "Auto Backup aktif." else "Auto Backup nonaktif."
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    fun setAutoBackupInterval(interval: AutoBackupInterval) {
        repository.setAutoBackupInterval(interval)
        _uiState.update { it.copy(snackbarMessage = "Interval Backup: ${interval.label}") }
    }

    fun triggerImmediateAutoBackup() {
        repository.performAutoBackup("Backup manual")
        _uiState.update { it.copy(snackbarMessage = "Semua data berhasil dicadangkan!") }
    }

    fun triggerManualSync(context: Context? = null) {
        repository.performFullSync("Semua data tersinkron", context)
        _uiState.update {
            it.copy(snackbarMessage = "Semua data (${autoSyncState.value.totalAllRecordsCount} record) berhasil disinkronkan!")
        }
    }

    fun exportFullFirestoreJson(
        context: Context,
        redactSensitiveCredentials: Boolean = true,
        onExportSuccessFile: ((java.io.File) -> Unit)? = null
    ) {
        if (_uiState.value.isExportingFirestoreJson) return
        viewModelScope.launch {
            _uiState.update { it.copy(isExportingFirestoreJson = true) }
            val result = repository.exportFullFirestoreDatabaseToLocalJson(
                context = context,
                redactSensitiveCredentials = redactSensitiveCredentials
            )
            val summary = if (result.success && result.file != null) {
                LastFirestoreExportSummary(
                    filePath = result.file.absolutePath,
                    fileName = result.fileName,
                    documentCount = result.totalDocumentsExported,
                    collectionCount = result.totalCollectionsRead,
                    sha256Short = result.sha256Checksum.take(16),
                    credentialsRedacted = result.credentialsRedacted,
                    exportedAtEpochMs = result.exportedAtEpochMs
                )
            } else {
                _uiState.value.lastFirestoreExportSummary
            }
            _uiState.update {
                it.copy(
                    isExportingFirestoreJson = false,
                    lastFirestoreExportSummary = summary,
                    snackbarMessage = result.message,
                    isAlertSnackbar = !result.success
                )
            }
            if (result.success && result.file != null) {
                onExportSuccessFile?.invoke(result.file)
            }
        }
    }

    fun shareFirestoreExportFile(context: Context, file: java.io.File) {
        if (!com.example.data.repository.FirestoreDatabaseExporter.canExportDatabase(currentUser.value)) {
            _uiState.update {
                it.copy(
                    snackbarMessage = "Akses ditolak: Hanya Super Admin atau Admin Pesantren yang dapat membagikan ekspor Firestore.",
                    isAlertSnackbar = true
                )
            }
            return
        }
        val shared = com.example.data.repository.FirestoreDatabaseExporter.shareExportedJsonFile(context, file)
        if (!shared) {
            _uiState.update {
                it.copy(
                    snackbarMessage = "Berkas ekspor JSON tidak ditemukan atau berada di luar direktori aman.",
                    isAlertSnackbar = true
                )
            }
        }
    }

    fun saveFirestoreExportToUri(
        context: Context,
        sourceFile: java.io.File,
        destinationUri: android.net.Uri
    ) {
        if (!com.example.data.repository.FirestoreDatabaseExporter.canExportDatabase(currentUser.value)) {
            _uiState.update {
                it.copy(
                    snackbarMessage = "Akses ditolak: Hanya Super Admin atau Admin Pesantren yang dapat mengunduh ekspor Firestore.",
                    isAlertSnackbar = true
                )
            }
            return
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val copyResult = com.example.data.repository.FirestoreDatabaseExporter.copyExportedFileToUri(
                context = context,
                sourceFile = sourceFile,
                destinationUri = destinationUri
            )
            copyResult.onSuccess { bytesWritten ->
                repository.logFirestoreExportDownload(sourceFile.name, bytesWritten)
                _uiState.update {
                    it.copy(
                        snackbarMessage = "Berkas ${sourceFile.name} (${(bytesWritten / 1024).coerceAtLeast(1)} KB) berhasil diunduh ke penyimpanan perangkat.",
                        isAlertSnackbar = false
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        snackbarMessage = "Gagal menyimpan berkas ekspor JSON: ${err.localizedMessage ?: "Kesalahan I/O"}",
                        isAlertSnackbar = true
                    )
                }
            }
        }
    }

    fun deleteFirestoreExportFile(context: Context, file: java.io.File) {
        if (!com.example.data.repository.FirestoreDatabaseExporter.canExportDatabase(currentUser.value)) {
            _uiState.update {
                it.copy(
                    snackbarMessage = "Akses ditolak: Hanya admin yang dapat menghapus arsip ekspor Firestore.",
                    isAlertSnackbar = true
                )
            }
            return
        }
        val deleted = com.example.data.repository.FirestoreDatabaseExporter.deleteExportedJsonFile(context, file)
        if (deleted) {
            _uiState.update { state ->
                val clearedSummary = if (state.lastFirestoreExportSummary?.fileName == file.name) {
                    null
                } else {
                    state.lastFirestoreExportSummary
                }
                state.copy(
                    lastFirestoreExportSummary = clearedSummary,
                    snackbarMessage = "Arsip ekspor ${file.name} dihapus dari penyimpanan internal.",
                    isAlertSnackbar = false
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    snackbarMessage = "Gagal menghapus berkas arsip ekspor JSON.",
                    isAlertSnackbar = true
                )
            }
        }
    }

    fun clearAllCloudAndLocalHistory(
        includeStudents: Boolean = false,
        includeLocalBackupFiles: Boolean = true,
        exportFirestoreBeforeReset: Boolean = true,
        context: Context? = null
    ) {
        if (_uiState.value.isClearingCloudHistory) return
        viewModelScope.launch {
            _uiState.update { it.copy(isClearingCloudHistory = true) }
            val result = repository.clearAllCloudAndLocalHistory(
                options = com.example.data.repository.CloudHistoryWipeOptions(
                    includeStudents = includeStudents,
                    includeLocalBackupFiles = includeLocalBackupFiles,
                    exportFirestoreBeforeReset = exportFirestoreBeforeReset
                ),
                context = context
            )
            val preExport = result.preWipeExportResult
            val summary = if (preExport != null && preExport.success && preExport.file != null) {
                LastFirestoreExportSummary(
                    filePath = preExport.file.absolutePath,
                    fileName = preExport.fileName,
                    documentCount = preExport.totalDocumentsExported,
                    collectionCount = preExport.totalCollectionsRead,
                    sha256Short = preExport.sha256Checksum.take(16),
                    credentialsRedacted = preExport.credentialsRedacted,
                    exportedAtEpochMs = preExport.exportedAtEpochMs
                )
            } else {
                _uiState.value.lastFirestoreExportSummary
            }
            _uiState.update {
                it.copy(
                    isClearingCloudHistory = false,
                    lastFirestoreExportSummary = summary,
                    snackbarMessage = result.message,
                    isAlertSnackbar = !result.success
                )
            }
        }
    }

    fun exportAuditReport(reportTitle: String, context: Context? = null) {
        if (context != null) {
            val pdfFile = com.example.util.PdfReportGenerator.generateAuditLogReportPdf(
                context = context,
                reportTitle = reportTitle,
                pocketMoneyAuditLogs = pocketMoneyAuditLogs.value,
                systemAuditLogs = auditLogs.value,
                adminUser = currentUser.value,
                institution = institution.value
            )
            if (pdfFile != null && pdfFile.exists()) {
                com.example.util.PdfReportGenerator.openPdfFile(context, pdfFile)
            }
        }
        _uiState.update {
            it.copy(
                snackbarMessage = "📄 Laporan Audit '$reportTitle' berhasil diekspor ke PDF oleh ${currentUser.value.name}."
            )
        }
    }

    fun deleteSystemAuditLogsPermanent(logIds: Set<String>) {
        val removed = repository.deleteSystemAuditLogsPermanent(logIds)
        val msg = if (removed > 0) {
            "🗑️ $removed log aktivitas sistem dihapus secara permanen."
        } else {
            "Tidak ada log aktivitas sistem yang dipilih untuk dihapus."
        }
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    fun deleteAllSystemAuditLogsPermanent() {
        val removed = repository.deleteAllSystemAuditLogsPermanent()
        val msg = if (removed > 0) {
            "🗑️ Seluruh ($removed) log aktivitas sistem berhasil dihapus permanen."
        } else {
            "Log aktivitas sistem sudah kosong."
        }
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    fun refreshAnnouncementsFromFirestore() {
        repository.fetchAnnouncementsFromFirestore { success ->
            _uiState.update {
                it.copy(snackbarMessage = if (success) "Pengumuman pesantren terbaru berhasil disinkronkan dari Cloud Firestore!" else "Gagal memuat pengumuman dari Cloud.")
            }
        }
    }

    fun addAnnouncement(
        title: String,
        content: String,
        category: String,
        isImportant: Boolean
    ) {
        val activeUser = currentUser.value
        if (!activeUser.role.canAccessBroadcastNotifications) {
            _uiState.update { it.copy(snackbarMessage = "Akses terbatas: hanya Pengurus, Bendahara, Admin, atau Pengasuh yang dapat membuat pemberitahuan.") }
            return
        }
        if (title.isBlank() || content.isBlank()) {
            _uiState.update { it.copy(snackbarMessage = "Judul dan isi pemberitahuan wajib diisi.") }
            return
        }
        val authorLabel = "${activeUser.name} (${activeUser.role.title})"
        repository.addAnnouncement(
            title = title,
            content = content,
            category = category,
            isImportant = isImportant,
            author = authorLabel
        )
        _uiState.update { it.copy(snackbarMessage = "Pemberitahuan \"$title\" berhasil diterbitkan.") }
    }

    fun deleteAnnouncement(announcementId: String) {
        val activeUser = currentUser.value
        if (!activeUser.role.canAccessBroadcastNotifications) {
            _uiState.update { it.copy(snackbarMessage = "Anda tidak memiliki izin menghapus pemberitahuan.") }
            return
        }
        val removed = repository.deleteAnnouncement(
            announcementId = announcementId,
            deletedBy = "${activeUser.name} (${activeUser.role.title})"
        )
        if (removed) {
            _uiState.update { it.copy(snackbarMessage = "Pemberitahuan berhasil dihapus.") }
        }
    }

    fun exportDatabase(context: Context) {
        val backupManager = com.example.util.BackupManager(context)
        val backup = repository.getFullDatabaseSnapshot()
        val timeStamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.getDefault()).format(java.util.Date())
        val file = backupManager.exportBackup(backup, "backup_SIMP_Full_$timeStamp.json")
        repository.performFullSync("Ekspor cadangan JSON & sinkronisasi selesai", context)
        _uiState.update { it.copy(snackbarMessage = "Database (${backup.totalRecordsCount} total data) berhasil diekspor ke ${file.name}") }
    }

    fun importDatabase(context: Context, file: java.io.File) {
        val backupManager = com.example.util.BackupManager(context)
        val backup = backupManager.importBackup(file)
        if (backup != null) {
            repository.restoreFromBackup(backup, logRestore = true)
            _uiState.update {
                it.copy(
                    snackbarMessage = "Backup (${file.name}) berhasil dipulihkan & disinkronkan (${backup.santri.size} santri)."
                )
            }
        } else {
            _uiState.update { it.copy(snackbarMessage = "Gagal mengimpor file backup.") }
        }
    }

    fun syncUserSessionToFirestore(databaseId: String, user: UserProfile) {
        viewModelScope.launch {
            val result = repository.syncUserSessionToFirestore(databaseId, user)
            result.onFailure { e ->
                Log.e("SimpFirestoreSync", "Gagal sinkronisasi sesi pengguna ${user.id} ke cloud Firestore", e)
                _uiState.update {
                    it.copy(
                        snackbarMessage = "Peringatan: Gagal sinkronisasi sesi akun ke cloud (${e.localizedMessage ?: "Koneksi bermasalah"}). Data tetap tersimpan lokal.",
                        isAlertSnackbar = true
                    )
                }
            }
        }
    }

    fun updateNotificationSettings(
        lowBalanceEnabled: Boolean,
        minThreshold: Long,
        canteenEnabled: Boolean,
        billingEnabled: Boolean,
        attendanceEnabled: Boolean,
        context: Context,
        onComplete: (Boolean) -> Unit
    ) {
        val user = currentUser.value
        repository.updateNotificationSettings(
            userId = user.id,
            lowBalanceEnabled = lowBalanceEnabled,
            minThreshold = minThreshold,
            canteenEnabled = canteenEnabled,
            billingEnabled = billingEnabled,
            attendanceEnabled = attendanceEnabled,
            context = context,
            onComplete = { success ->
                val msg = if (success) "Pengaturan notifikasi berhasil diperbarui di Firestore." else "Pengaturan notifikasi disimpan secara lokal."
                _uiState.update { it.copy(snackbarMessage = msg) }
                onComplete(success)
            }
        )
    }

    fun markAttendanceNotificationAsRead(
        notificationId: String,
        context: Context? = repository.getAppContext()
    ) {
        StudentAttendanceNotificationService.instance.markAsRead(notificationId, context)
    }

    fun markAllAttendanceNotificationsAsRead(
        studentId: String? = null,
        context: Context? = repository.getAppContext()
    ) {
        StudentAttendanceNotificationService.instance.markAllAsRead(studentId, context)
    }

    fun markPocketMoneyNotificationAsRead(
        notificationId: String,
        context: Context? = repository.getAppContext()
    ) {
        PocketMoneyNotificationService.instance.markAsRead(notificationId, context)
    }

    fun markAllPocketMoneyNotificationsAsRead(
        studentId: String? = null,
        context: Context? = repository.getAppContext()
    ) {
        PocketMoneyNotificationService.instance.markAllAsRead(studentId, context)
    }

    fun markDisciplineNotificationAsRead(
        notificationId: String,
        context: Context? = repository.getAppContext()
    ) {
        DisciplineNotificationService.instance.markAsRead(notificationId, context)
    }

    fun markAllDisciplineNotificationsAsRead(
        studentId: String? = null,
        context: Context? = repository.getAppContext()
    ) {
        DisciplineNotificationService.instance.markAllAsRead(studentId, context)
    }

    fun markAllNotificationsAsReadAcrossModules(
        context: Context? = repository.getAppContext()
    ) {
        val ctx = context ?: repository.getAppContext()
        val user = currentUser.value
        val scopedStudentId = if (user.role.isPersonalScopeOnly) user.linkedStudentId else null

        StudentAttendanceNotificationService.instance.markAllAsRead(scopedStudentId, ctx)
        PocketMoneyNotificationService.instance.markAllAsRead(scopedStudentId, ctx)
        DisciplineNotificationService.instance.markAllAsRead(scopedStudentId, ctx)

        val roleIds = getCurrentRoleNotifications(user).map { it.id }.toMutableSet()
        val scopedStudents = if (scopedStudentId != null) {
            students.value.filter { it.id == scopedStudentId }
        } else {
            students.value
        }
        invoices.value
            .filter { it.status != InvoiceStatus.LUNAS && (scopedStudentId == null || it.studentId == scopedStudentId) }
            .forEach { roleIds.add("action_inv_${it.id}") }
        scopedStudents.forEach { roleIds.add("action_lowbal_${it.id}") }
        if (user.role.canApproveLeaves) {
            leaveRequests.value
                .filter { it.status == LeaveStatus.PENDING }
                .forEach { roleIds.add("action_leave_${it.id}") }
        }
        RoleNotificationGenerator.markAllAsRead(ctx, user.id, roleIds)
        _uiState.update { it.copy(snackbarMessage = "Semua pemberitahuan ditandai sudah dibaca.") }
    }

    fun cleanupExpiredReadNotifications(
        context: Context? = repository.getAppContext()
    ): Int {
        val ctx = context ?: repository.getAppContext()
        val role = currentUser.value.role
        val allowAttendanceCloudDelete = role in setOf(
            UserRole.TEACHER, UserRole.STUDENT_OFFICER, UserRole.ADMIN, UserRole.SUPER_ADMIN
        )
        val allowPocketMoneyCloudDelete = role in setOf(
            UserRole.TREASURER, UserRole.STUDENT_OFFICER, UserRole.ADMIN, UserRole.SUPER_ADMIN
        )
        val allowDisciplineCloudDelete = role in setOf(
            UserRole.TEACHER, UserRole.STUDENT_OFFICER, UserRole.DIRECTOR, UserRole.ADMIN, UserRole.SUPER_ADMIN
        )
        val removedAtt = StudentAttendanceNotificationService.instance.purgeExpiredReadNotifications(
            context = ctx,
            allowCloudDelete = allowAttendanceCloudDelete
        )
        val removedPm = PocketMoneyNotificationService.instance.purgeExpiredReadNotifications(
            context = ctx,
            allowCloudDelete = allowPocketMoneyCloudDelete
        )
        val removedDisc = DisciplineNotificationService.instance.purgeExpiredReadNotifications(
            context = ctx,
            allowCloudDelete = allowDisciplineCloudDelete
        )
        return removedAtt + removedPm + removedDisc
    }

    fun updateAttendanceNotificationSettings(
        context: Context,
        enabled: Boolean,
        mode: AttendanceNotificationFilterMode
    ) {
        StudentAttendanceNotificationService.instance.setAttendanceNotificationSettings(
            context = context,
            enabled = enabled,
            mode = mode
        )
    }

    fun clearSnackbar() {
        _uiState.update {
            it.copy(
                snackbarMessage = null,
                snackbarActionLabel = null,
                snackbarActionType = null,
                snackbarTargetTab = null,
                isAlertSnackbar = false
            )
        }
    }

    // =========================================================================
    // NAVIGATION, ROLE SWITCHER, OFFICER FINANCE GATE & THEME
    // =========================================================================
    fun setTab(tab: MainNavigationTab) {
        val role = currentUser.value.role
        val allowed = allowedTabsForRole(role)
        if (tab in allowed) {
            if (tab == MainNavigationTab.FINANCE &&
                role == UserRole.STUDENT_OFFICER &&
                !_uiState.value.isFinanceUnlockedForOfficer
            ) {
                _uiState.update {
                    it.copy(
                        showOfficerFinancePasswordDialog = true,
                        pendingFinanceSubTab = null,
                        pendingFinanceFilterStatus = null
                    )
                }
                return
            }
            _uiState.update { it.copy(currentTab = tab) }
        } else {
            _uiState.update {
                it.copy(
                    snackbarMessage = "Akses dibatasi: Menu '${tab.title}' tidak tersedia untuk peran ${role.title}."
                )
            }
        }
    }

    fun requestOfficerFinanceAccess() {
        if (currentUser.value.role == UserRole.STUDENT_OFFICER && !_uiState.value.isFinanceUnlockedForOfficer) {
            _uiState.update { it.copy(showOfficerFinancePasswordDialog = true) }
        } else {
            setTab(MainNavigationTab.FINANCE)
        }
    }

    fun dismissOfficerFinancePasswordDialog() {
        _uiState.update {
            it.copy(
                showOfficerFinancePasswordDialog = false,
                pendingFinanceSubTab = null,
                pendingFinanceFilterStatus = null
            )
        }
    }

    fun verifyOfficerFinancePassword(rawInput: String): Boolean {
        if (rawInput.isEmpty()) return false
        val isMatch = sha256ExactRaw(rawInput) == OFFICER_FINANCE_PASSWORD_SHA256
        if (isMatch) {
            _uiState.update { state ->
                state.copy(
                    isFinanceUnlockedForOfficer = true,
                    showOfficerFinancePasswordDialog = false,
                    currentTab = MainNavigationTab.FINANCE,
                    financeInitialSubTab = state.pendingFinanceSubTab ?: state.financeInitialSubTab,
                    invoiceFilterStatus = state.pendingFinanceFilterStatus ?: state.invoiceFilterStatus,
                    pendingFinanceSubTab = null,
                    pendingFinanceFilterStatus = null
                )
            }
        }
        return isMatch
    }

    fun resetOfficerFinanceLock() {
        _uiState.update {
            it.copy(
                isFinanceUnlockedForOfficer = false,
                showOfficerFinancePasswordDialog = false,
                pendingFinanceSubTab = null,
                pendingFinanceFilterStatus = null
            )
        }
    }

    fun logoutOfficerFinance() {
        _uiState.update {
            it.copy(
                isFinanceUnlockedForOfficer = false,
                showOfficerFinancePasswordDialog = false,
                pendingFinanceSubTab = null,
                pendingFinanceFilterStatus = null,
                currentTab = MainNavigationTab.DASHBOARD,
                snackbarMessage = "Berhasil log out dari Menu Keuangan. Masukkan sandi kembali untuk membuka."
            )
        }
    }

    fun navigateToAttendanceSubTab(subTab: Int) {
        _uiState.update {
            it.copy(
                currentTab = MainNavigationTab.ATTENDANCE,
                attendanceInitialSubTab = subTab
            )
        }
    }

    fun setGlobalSearchDialog(show: Boolean) {
        _uiState.update { it.copy(showGlobalSearchDialog = show) }
    }

    fun openRoleSwitcher(show: Boolean) {
        _uiState.update { it.copy(showRoleSwitcher = show) }
    }

    fun openRoleNotificationCenter(show: Boolean) {
        _uiState.update { it.copy(showRoleNotificationDialog = show) }
    }

    fun getCurrentRoleNotifications(user: UserProfile = currentUser.value): List<RoleNotificationItem> {
        return RoleNotificationGenerator.buildNotificationsForUser(
            user = user,
            students = students.value,
            leaveRequests = leaveRequests.value,
            paymentProofs = paymentProofs.value,
            invoices = invoices.value,
            healthRecords = healthRecords.value,
            hafalanRecords = hafalanRecords.value,
            disciplineViolations = disciplineViolations.value,
            laundryItems = laundryItems.value,
            pocketMoneyTransactions = pocketMoneyTransactions.value,
            rfidCards = rfidCards.value,
            managedUsers = managedUsers.value,
            autoFillSummaries = autoFillSummaryHistory.value,
            attendanceNotifications = attendanceNotifications.value,
            pocketMoneyNotifications = pocketMoneyNotifications.value,
            disciplineNotifications = disciplineNotifications.value
        )
    }

    fun handleRoleNotificationAction(item: RoleNotificationItem) {
        val role = currentUser.value.role
        val allowed = allowedTabsForRole(role)
        val target = if (item.targetTab in allowed) item.targetTab else MainNavigationTab.DASHBOARD
        if (target == MainNavigationTab.FINANCE &&
            role == UserRole.STUDENT_OFFICER &&
            !_uiState.value.isFinanceUnlockedForOfficer
        ) {
            _uiState.update {
                it.copy(
                    showRoleNotificationDialog = false,
                    showOfficerFinancePasswordDialog = true,
                    pendingFinanceSubTab = null,
                    pendingFinanceFilterStatus = null
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                showRoleNotificationDialog = false,
                currentTab = target,
                attendanceInitialSubTab = item.targetAttendanceSubTab
            )
        }
    }

    fun simulateRoleNotification() {
        val user = currentUser.value
        val roleNotifs = getCurrentRoleNotifications(user)
        val topNotif = roleNotifs.firstOrNull { it.isUrgent } ?: roleNotifs.firstOrNull()
        if (topNotif != null) {
            val actionType = if (topNotif.targetAttendanceSubTab == 4 && topNotif.targetTab == MainNavigationTab.ATTENDANCE) {
                SnackbarActionType.OPEN_LEAVE_REQUESTS
            } else {
                SnackbarActionType.NAVIGATE_TO_TAB
            }
            _uiState.update {
                it.copy(
                    showRoleNotificationDialog = false,
                    snackbarMessage = "🔔 [${user.role.title}] ${topNotif.title} — ${topNotif.message}",
                    snackbarActionLabel = topNotif.actionLabel,
                    snackbarActionType = actionType,
                    snackbarTargetTab = topNotif.targetTab,
                    isAlertSnackbar = true
                )
            }
        } else {
            val profile = RoleNotificationGenerator.getResponsibilityProfile(user.role)
            _uiState.update {
                it.copy(
                    showRoleNotificationDialog = false,
                    snackbarMessage = "🔔 [${user.role.title}] ${profile.scopeBadge}: Seluruh tugas tanggung jawab terkendali.",
                    snackbarActionLabel = "Buka Notifikasi",
                    snackbarActionType = SnackbarActionType.OPEN_ROLE_NOTIFICATIONS,
                    snackbarTargetTab = null,
                    isAlertSnackbar = true
                )
            }
        }
    }

    fun showInstantRoleMessage(message: String) {
        val user = currentUser.value
        _uiState.update {
            it.copy(
                snackbarMessage = "🔔 [${user.role.title}] $message",
                snackbarActionLabel = "Notifikasi",
                snackbarActionType = SnackbarActionType.OPEN_ROLE_NOTIFICATIONS,
                snackbarTargetTab = null,
                isAlertSnackbar = true
            )
        }
    }

    private fun applyRoleSwitchNotification(state: SimpUiState, user: UserProfile, nextTab: MainNavigationTab): SimpUiState {
        val pendingUnread = if (user.role.canReceiveLeaveRequests) {
            repository.leaveRequests.value.filter { it.status == LeaveStatus.PENDING }
        } else {
            emptyList()
        }
        val appCtx = repository.getAppContext()
        val allowAutoRoleNotif = appCtx == null ||
            NotificationCooldownManager.canNotifyAndMark(appCtx, "role_auto_snackbar_${user.role.name}")
        if (!allowAutoRoleNotif) {
            return state.copy(
                currentTab = nextTab,
                showRoleSwitcher = false,
                unreadLeaveNotifications = pendingUnread
            )
        }
        val roleNotifs = getCurrentRoleNotifications(user)
        val topUrgent = roleNotifs.firstOrNull { it.isUrgent } ?: roleNotifs.firstOrNull()
        return if (topUrgent != null) {
            val actionType = if (topUrgent.targetAttendanceSubTab == 4 && topUrgent.targetTab == MainNavigationTab.ATTENDANCE) {
                SnackbarActionType.OPEN_LEAVE_REQUESTS
            } else {
                SnackbarActionType.NAVIGATE_TO_TAB
            }
            val urgentCount = roleNotifs.count { it.isUrgent }
            val countSuffix = if (urgentCount > 1) " (+${urgentCount - 1} tugas lainnya)" else ""
            state.copy(
                currentTab = nextTab,
                showRoleSwitcher = false,
                unreadLeaveNotifications = pendingUnread,
                snackbarMessage = "🔔 Tanggung Jawab ${user.role.title}: ${topUrgent.title}$countSuffix",
                snackbarActionLabel = topUrgent.actionLabel,
                snackbarActionType = actionType,
                snackbarTargetTab = topUrgent.targetTab,
                isAlertSnackbar = true
            )
        } else {
            state.copy(
                currentTab = nextTab,
                showRoleSwitcher = false,
                unreadLeaveNotifications = pendingUnread,
                snackbarMessage = "Peran aktif: ${user.role.title} (${user.name})",
                snackbarActionLabel = "Info Peran",
                snackbarActionType = SnackbarActionType.OPEN_ROLE_NOTIFICATIONS,
                snackbarTargetTab = null,
                isAlertSnackbar = false
            )
        }
    }

    fun resolveSessionUserProfile(userId: String): UserProfile? =
        repository.resolveSessionUserProfile(userId)

    fun activateAuthenticatedSessionUser(user: UserProfile) {
        repository.activateAuthenticatedSessionUser(user)
        val activeUser = repository.currentUser.value
        val allowed = allowedTabsForRole(activeUser.role)
        _uiState.update { state ->
            val resetState = state.copy(
                isFinanceUnlockedForOfficer = false,
                showOfficerFinancePasswordDialog = false,
                pendingFinanceSubTab = null,
                pendingFinanceFilterStatus = null
            )
            val nextTab = when {
                activeUser.role == UserRole.TREASURER -> MainNavigationTab.FINANCE
                resetState.currentTab in allowed &&
                    !(resetState.currentTab == MainNavigationTab.FINANCE && activeUser.role == UserRole.STUDENT_OFFICER) -> resetState.currentTab
                else -> MainNavigationTab.DASHBOARD
            }
            applyRoleSwitchNotification(resetState, activeUser, nextTab)
        }
    }

    fun onUserSessionSignedOut() {
        resetOfficerFinanceLock()
        repository.onUserSessionSignedOut()
    }

    fun switchUser(user: UserProfile) {
        repository.switchUser(user)
        val activeUser = repository.currentUser.value
        val allowed = allowedTabsForRole(activeUser.role)
        _uiState.update { state ->
            val resetState = state.copy(
                isFinanceUnlockedForOfficer = false,
                showOfficerFinancePasswordDialog = false,
                pendingFinanceSubTab = null,
                pendingFinanceFilterStatus = null
            )
            val nextTab = when {
                activeUser.role == UserRole.TREASURER -> MainNavigationTab.FINANCE
                resetState.currentTab in allowed &&
                    !(resetState.currentTab == MainNavigationTab.FINANCE && activeUser.role == UserRole.STUDENT_OFFICER) -> resetState.currentTab
                else -> MainNavigationTab.DASHBOARD
            }
            applyRoleSwitchNotification(resetState, activeUser, nextTab)
        }
    }

    fun switchUserByRole(role: UserRole) {
        repository.switchUserByRole(role)
        val user = repository.currentUser.value
        val allowed = allowedTabsForRole(user.role)
        _uiState.update { state ->
            val resetState = state.copy(
                isFinanceUnlockedForOfficer = false,
                showOfficerFinancePasswordDialog = false,
                pendingFinanceSubTab = null,
                pendingFinanceFilterStatus = null
            )
            val nextTab = when {
                user.role == UserRole.TREASURER -> MainNavigationTab.FINANCE
                resetState.currentTab in allowed &&
                    !(resetState.currentTab == MainNavigationTab.FINANCE && user.role == UserRole.STUDENT_OFFICER) -> resetState.currentTab
                else -> MainNavigationTab.DASHBOARD
            }
            applyRoleSwitchNotification(resetState, user, nextTab)
        }
    }

    /**
     * Penjaga RBAC real-time untuk memastikan rute aktif & dialog istimewa selalu selaras
     * dengan hak akses peran pengguna terkini (termasuk saat role diubah di SuperAdminUserManagementScreen,
     * RoleSwitcherDialog, atau melalui sinkronisasi Firestore).
     */
    fun enforceActiveRoleRouteAccess(user: UserProfile = currentUser.value) {
        val allowed = allowedTabsForRole(user.role)
        _uiState.update { state ->
            val tabStillAllowed = state.currentTab in allowed &&
                !(state.currentTab == MainNavigationTab.FINANCE &&
                    user.role == UserRole.STUDENT_OFFICER &&
                    !state.isFinanceUnlockedForOfficer)
            val safeTab = when {
                tabStillAllowed -> state.currentTab
                user.role == UserRole.TREASURER && MainNavigationTab.FINANCE in allowed -> MainNavigationTab.FINANCE
                else -> MainNavigationTab.DASHBOARD
            }
            val canSwitchRoles = user.role == UserRole.SUPER_ADMIN || user.role == UserRole.ADMIN
            val canManageCreds = user.role.canManageUserCredentials
            if (safeTab == state.currentTab &&
                (!state.showRoleSwitcher || canSwitchRoles) &&
                (!state.showCredentialManagerDialog || canManageCreds)
            ) {
                state
            } else {
                state.copy(
                    currentTab = safeTab,
                    showRoleSwitcher = state.showRoleSwitcher && canSwitchRoles,
                    showCredentialManagerDialog = state.showCredentialManagerDialog && canManageCreds,
                    isFinanceUnlockedForOfficer = if (user.role == UserRole.STUDENT_OFFICER) {
                        state.isFinanceUnlockedForOfficer
                    } else {
                        false
                    }
                )
            }
        }
    }

    fun openFinanceSection(subTab: Int, filterStatus: String? = null) {
        val role = currentUser.value.role
        if (MainNavigationTab.FINANCE !in allowedTabsForRole(role)) {
            _uiState.update {
                it.copy(
                    snackbarMessage = "Akses dibatasi: Menu 'Keuangan' tidak tersedia untuk peran ${role.title}."
                )
            }
            return
        }
        val resolvedSubTab = when {
            subTab == 0 && !role.canViewPocketMoney -> if (role.canViewSyahriyahAndReceiptsInFinance) 1 else 4
            subTab in listOf(1, 2, 3) && !role.canViewSyahriyahAndReceiptsInFinance ->
                if (role.canViewPocketMoney) 0 else 4
            subTab == 5 && role != UserRole.TREASURER ->
                if (role.canViewPocketMoney) 0 else 4
            else -> subTab
        }
        if (role == UserRole.STUDENT_OFFICER && !_uiState.value.isFinanceUnlockedForOfficer) {
            _uiState.update {
                it.copy(
                    showOfficerFinancePasswordDialog = true,
                    pendingFinanceSubTab = resolvedSubTab,
                    pendingFinanceFilterStatus = filterStatus
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                currentTab = MainNavigationTab.FINANCE,
                financeInitialSubTab = resolvedSubTab,
                invoiceFilterStatus = filterStatus ?: it.invoiceFilterStatus
            )
        }
    }

    fun clearFinanceInitialSubTab() {
        _uiState.update { it.copy(financeInitialSubTab = null) }
    }

    fun openPocketMoneyForStudentDebt(student: Student) {
        _uiState.update {
            it.copy(
                selectedStudentDetail = null,
                focusedPocketMoneyStudentId = student.id
            )
        }
        openFinanceSection(subTab = 0)
    }

    fun clearFocusedPocketMoneyStudentId() {
        _uiState.update { it.copy(focusedPocketMoneyStudentId = null) }
    }

    fun selectVisualMode(mode: AppVisualMode, context: Context? = null) {
        if (context != null) {
            try {
                val prefs = context.getSharedPreferences("simp_theme_prefs", Context.MODE_PRIVATE)
                prefs.edit().putString("visual_mode", mode.name).apply()
            } catch (e: Exception) {
                Log.w("SimpViewModel", "Failed persisting visual mode", e)
            }
        }
        _uiState.update {
            it.copy(
                visualMode = mode,
                isDarkMode = true,
                isClassicTheme = mode == AppVisualMode.MODE_FULL_HITAM,
                snackbarMessage = "Tampilan aktif: ${mode.title} (${mode.subtitle})"
            )
        }
    }

    fun toggleDarkMode(context: Context? = null) {
        val nextMode = _uiState.value.visualMode.next()
        selectVisualMode(nextMode, context)
    }

    fun toggleThemePalette(context: Context? = null) {
        val nextMode = _uiState.value.visualMode.next()
        selectVisualMode(nextMode, context)
    }

    fun restoreThemePaletteFromPrefs(context: Context? = null) {
        if (context != null) {
            try {
                val prefs = context.getSharedPreferences("simp_theme_prefs", Context.MODE_PRIVATE)
                val savedModeName = prefs.getString("visual_mode", null)
                val resolvedMode = AppVisualMode.entries.find { it.name == savedModeName }
                    ?: AppVisualMode.MODE_GRADIAN
                _uiState.update {
                    it.copy(
                        visualMode = resolvedMode,
                        isDarkMode = true,
                        isClassicTheme = resolvedMode == AppVisualMode.MODE_FULL_HITAM
                    )
                }
            } catch (e: Exception) {
                Log.w("SimpViewModel", "Failed restoring visual mode", e)
            }
        }
    }

    // =========================================================================
    // AUTHENTICATION, STUDENT CRUD & CREDENTIAL MANAGEMENT
    // =========================================================================
    fun loginWithCredentials(username: String, password: String, firestoreDatabaseId: String = ""): Boolean {
        val user = repository.loginWithCredentials(username, password)
        return if (user != null) {
            _uiState.update {
                it.copy(
                    isFinanceUnlockedForOfficer = false,
                    showOfficerFinancePasswordDialog = false,
                    pendingFinanceSubTab = null,
                    pendingFinanceFilterStatus = null,
                    currentTab = if (user.role == UserRole.TREASURER) MainNavigationTab.FINANCE else MainNavigationTab.DASHBOARD,
                    snackbarMessage = "Pripon Kabare, ${user.name} (${user.role.title})!"
                )
            }
            // Best-effort: tukarkan kredensial menjadi sesi Firebase Auth
            // (custom token) agar custom claims Storage & listener cloud aktif.
            // Kegagalan backend tidak pernah memblokir sesi lokal.
            if (firestoreDatabaseId.isNotBlank()) {
                viewModelScope.launch {
                    val bridgeResult = CredentialAuthBridge.exchangeAndSignIn(username, password)
                    if (bridgeResult.isSuccess) {
                        repository.onCloudAuthSessionEstablished(firestoreDatabaseId, user)
                    }
                }
            }
            true
        } else {
            _uiState.update {
                it.copy(snackbarMessage = "Login gagal. Username atau kata sandi tidak cocok.")
            }
            false
        }
    }

    fun setAddStudentDialog(show: Boolean) {
        if (show && !currentUser.value.role.canAddNewStudent) {
            _uiState.update {
                it.copy(
                    showAddStudentDialog = false,
                    snackbarMessage = "Akses ditolak: Hanya Bendahara dan Super Admin yang berwenang menambah santri baru!"
                )
            }
            return
        }
        _uiState.update { it.copy(showAddStudentDialog = show) }
    }

    fun addStudent(student: Student) {
        if (!currentUser.value.role.canAddNewStudent) {
            _uiState.update {
                it.copy(snackbarMessage = "Akses ditolak: Hanya Bendahara dan Super Admin yang berwenang menambah santri baru!")
            }
            return
        }
        val reveal = repository.addStudent(student)
        _uiState.update {
            it.copy(
                showAddStudentDialog = false,
                oneTimeCredentialReveal = reveal.takeIf { r -> r.entries.isNotEmpty() },
                snackbarMessage = "Santri baru berhasil didaftarkan: ${student.fullName} • KTS otomatis dibuat & diunduh ke HP"
            )
        }
        autoDownloadStudentKts(student, "KTS ${student.fullName} otomatis terunduh")
    }

    fun updateStudent(student: Student) {
        if (!currentUser.value.role.canEditStudentBiodata) {
            _uiState.update {
                it.copy(snackbarMessage = "Akses ditolak: Hanya Super Admin, Admin, dan Bendahara yang berwenang memperbarui biodata santri!")
            }
            return
        }
        repository.updateStudent(student)
        _uiState.update { current ->
            val nextDetail = if (current.selectedStudentDetail?.id == student.id) student else current.selectedStudentDetail
            current.copy(
                selectedStudentDetail = nextDetail,
                snackbarMessage = "Biodata santri '${student.fullName}' & KTS diperbarui!"
            )
        }
        autoDownloadStudentKts(student, "KTS terbaru ${student.fullName} terunduh")
    }

    private fun autoDownloadStudentKts(student: Student, toastPrefix: String) {
        val appCtx = repository.getAppContext() ?: return
        val institution = repository.institution.value
        viewModelScope.launch(Dispatchers.IO) {
            val result = com.example.util.PdfReportGenerator.generateAndDownloadKtsPdf(
                context = appCtx,
                students = listOf(student),
                institution = institution
            )
            if (result != null) {
                val pathLabel = result.downloadDisplayPath ?: "folder KTS"
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    runCatching {
                        android.widget.Toast.makeText(
                            appCtx,
                            "$toastPrefix ($pathLabel)",
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }
    }

    fun selectStudentDetail(student: Student?) {
        _uiState.update { it.copy(selectedStudentDetail = student) }
    }

    fun updateStudentPhoto(studentId: String, photoUri: String, context: Context? = null) {
        val currentTarget = repository.students.value.find { it.id == studentId }
        _uiState.update { current ->
            val nextDetail = if (current.selectedStudentDetail?.id == studentId) {
                (currentTarget ?: current.selectedStudentDetail).copy(photoUri = photoUri)
            } else {
                current.selectedStudentDetail
            }
            current.copy(selectedStudentDetail = nextDetail)
        }
        val appCtx = context?.applicationContext ?: repository.getAppContext()
        repository.updateStudentPhoto(studentId, photoUri, appCtx) { outcome ->
            val refreshed = repository.students.value.find { it.id == studentId }
            _uiState.update { current ->
                val nextDetail = if (current.selectedStudentDetail?.id == studentId) {
                    refreshed ?: current.selectedStudentDetail.copy(photoUri = outcome.finalPhotoUri)
                } else {
                    current.selectedStudentDetail
                }
                current.copy(
                    selectedStudentDetail = nextDetail,
                    snackbarMessage = outcome.message,
                    isAlertSnackbar = outcome.savedOfflineForPendingSync
                )
            }
            if (appCtx != null) {
                viewModelScope.launch(Dispatchers.Main) {
                    runCatching {
                        android.widget.Toast.makeText(
                            appCtx,
                            outcome.message,
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }
    }

    fun setStudentSearchQuery(query: String) {
        _uiState.update { it.copy(studentSearchQuery = query) }
    }

    fun setSelectedClassFilter(className: String) {
        _uiState.update { it.copy(selectedClassFilter = className) }
    }

    fun setCredentialManagerDialog(show: Boolean) {
        if (show && !currentUser.value.role.canManageUserCredentials) {
            _uiState.update {
                it.copy(snackbarMessage = "Akses ditolak: Hanya Super Admin yang berwenang!")
            }
            return
        }
        _uiState.update { it.copy(showCredentialManagerDialog = show) }
    }

    fun dismissOneTimeCredentialReveal() {
        _uiState.update { it.copy(oneTimeCredentialReveal = null) }
    }

    fun updateStudentAndGuardianCredentials(
        studentId: String,
        studentUsername: String,
        studentPassword: String,
        guardianUsername: String,
        guardianPassword: String
    ) {
        if (!currentUser.value.role.canManageUserCredentials) {
            _uiState.update {
                it.copy(
                    snackbarMessage = "Akses ditolak: Hanya Super Admin yang dapat menetapkan User & Password Santri dan Wali Santri!"
                )
            }
            return
        }
        val reveal = repository.updateStudentAndGuardianCredentials(
            studentId = studentId,
            studentUsername = studentUsername,
            studentPassword = studentPassword,
            guardianUsername = guardianUsername,
            guardianPassword = guardianPassword
        )
        if (reveal != null) {
            val updatedStudent = repository.students.value.find { it.id == studentId }
            _uiState.update { current ->
                val nextDetail = if (current.selectedStudentDetail?.id == studentId) updatedStudent else current.selectedStudentDetail
                current.copy(
                    selectedStudentDetail = nextDetail,
                    oneTimeCredentialReveal = reveal.takeIf { it.entries.isNotEmpty() },
                    snackbarMessage = "Kredensial Santri (${studentUsername.trim().lowercase()}) & Wali (${guardianUsername.trim().lowercase()}) tersimpan dengan hash PBKDF2."
                )
            }
        } else {
            _uiState.update {
                it.copy(snackbarMessage = "Gagal menyimpan kredensial. Pastikan Username Santri & Wali terisi (dan sandi awal terisi untuk akun baru).")
            }
        }
    }

    fun generateStudentAndGuardianCredentials(studentId: String, useRandomPin: Boolean = true) {
        if (!currentUser.value.role.canManageUserCredentials) {
            _uiState.update {
                it.copy(snackbarMessage = "Akses ditolak: Hanya Super Admin yang berwenang meng-generate kredensial Santri & Wali Santri!")
            }
            return
        }
        val reveal = repository.generateStudentAndGuardianCredentials(studentId, useRandomPin)
        val updated = repository.students.value.find { it.id == studentId }
        if (reveal != null && updated != null) {
            _uiState.update { current ->
                val nextDetail = if (current.selectedStudentDetail?.id == studentId) updated else current.selectedStudentDetail
                current.copy(
                    selectedStudentDetail = nextDetail,
                    oneTimeCredentialReveal = reveal.takeIf { it.entries.isNotEmpty() },
                    snackbarMessage = "Sandi sementara baru digenerate untuk ${updated.fullName} (PBKDF2)."
                )
            }
        }
    }

    fun resetStudentAndGuardianCredentialsToDefault(studentId: String) {
        if (!currentUser.value.role.canManageUserCredentials) {
            _uiState.update {
                it.copy(snackbarMessage = "Akses ditolak: Hanya Super Admin yang berwenang mereset kredensial Santri & Wali Santri!")
            }
            return
        }
        val reveal = repository.resetStudentAndGuardianCredentialsToDefault(studentId)
        val updated = repository.students.value.find { it.id == studentId }
        if (reveal != null && updated != null) {
            _uiState.update { current ->
                val nextDetail = if (current.selectedStudentDetail?.id == studentId) updated else current.selectedStudentDetail
                current.copy(
                    selectedStudentDetail = nextDetail,
                    oneTimeCredentialReveal = reveal.takeIf { it.entries.isNotEmpty() },
                    snackbarMessage = "Sandi Santri & Wali ${updated.fullName} direset ke sandi sementara baru (PBKDF2)."
                )
            }
        }
    }

    fun batchGenerateOrResetAllStudentCredentials(useRandomPin: Boolean) {
        if (!currentUser.value.role.canManageUserCredentials) {
            _uiState.update {
                it.copy(snackbarMessage = "Akses ditolak: Hanya Super Admin yang berwenang melakukan aksi massal kredensial!")
            }
            return
        }
        // PBKDF2 derivation runs per student/guardian pair; keep this mass
        // operation off the main thread so the credential dialog stays responsive.
        viewModelScope.launch(Dispatchers.Default) {
            val reveal = repository.batchGenerateOrResetAllStudentCredentials(useRandomPin)
            val count = students.value.size
            val label = if (useRandomPin) "di-generate ulang dengan PIN acak" else "di-reset ke sandi sementara baru"
            _uiState.update {
                it.copy(
                    oneTimeCredentialReveal = reveal?.takeIf { r -> r.entries.isNotEmpty() },
                    snackbarMessage = if (reveal != null) {
                        "Berhasil! $count pasang akun Santri & Wali Santri telah $label oleh Super Admin."
                    } else {
                        "Belum ada data santri yang dapat diproses."
                    }
                )
            }
        }
    }

    fun updateManagedUserRoleAndCredentials(
        userId: String,
        newRole: UserRole,
        newTitle: String,
        newUsername: String,
        newPassword: String,
        isActive: Boolean
    ) {
        if (!currentUser.value.role.canManageUserCredentials) {
            _uiState.update {
                it.copy(snackbarMessage = "Akses ditolak: Hanya Super Admin yang berwenang mengubah Role & Kredensial Pengguna!")
            }
            return
        }
        val wasActiveUser = currentUser.value.id == userId
        val reveal = repository.updateManagedUserRoleAndCredentials(
            userId = userId,
            newRole = newRole,
            newTitle = newTitle,
            newUsername = newUsername,
            newPassword = newPassword,
            isActive = isActive
        )
        if (reveal != null && wasActiveUser) {
            enforceActiveRoleRouteAccess(repository.currentUser.value)
        }
        _uiState.update {
            it.copy(
                oneTimeCredentialReveal = reveal?.takeIf { r -> r.entries.isNotEmpty() },
                snackbarMessage = if (reveal != null) {
                    "Role (${newRole.title}) & Kredensial [${newUsername.trim().lowercase()}] berhasil diperbarui oleh Super Admin!"
                } else {
                    "Gagal memperbarui Role & Kredensial pengguna."
                }
            )
        }
    }

    fun addManagedUser(
        name: String,
        email: String,
        phone: String,
        role: UserRole,
        titleOrSubject: String,
        username: String,
        password: String
    ) {
        if (!currentUser.value.role.canManageUserCredentials) {
            _uiState.update {
                it.copy(snackbarMessage = "Akses ditolak: Hanya Super Admin yang berwenang membuat akun pengguna baru!")
            }
            return
        }
        val result = repository.addManagedUser(name, email, phone, role, titleOrSubject, username, password)
        _uiState.update {
            it.copy(
                oneTimeCredentialReveal = result?.second?.takeIf { r -> r.entries.isNotEmpty() },
                snackbarMessage = if (result != null) {
                    "Akun baru '${result.first.name}' (${result.first.role.title}) dengan User '${result.first.effectiveUsername}' berhasil ditambahkan!"
                } else {
                    "Gagal membuat akun baru. Pastikan Nama, Username, dan Password terisi."
                }
            )
        }
    }

    // =========================================================================
    // GEMINI AI COMMAND CENTER & PREDICTIVE INSIGHTS
    // =========================================================================
    fun consultHealthWithGemini(
        studentName: String,
        className: String,
        complaint: String,
        temperature: Double,
        diagnosis: String
    ) {
        viewModelScope.launch {
            _geminiUiState.value = GeminiAiUiState.Loading
            val result = GeminiPesantrenService.instance.analyzeHealthSymptoms(
                studentName, className, complaint, temperature, diagnosis
            )
            result.fold(
                onSuccess = { _geminiUiState.value = GeminiAiUiState.Success(it) },
                onFailure = { _geminiUiState.value = GeminiAiUiState.Error(it.localizedMessage ?: "Gagal menganalisis gejala.") }
            )
        }
    }

    fun consultDisciplineWithGemini(
        studentName: String,
        currentPoints: Int,
        recentViolation: String
    ) {
        viewModelScope.launch {
            _geminiUiState.value = GeminiAiUiState.Loading
            val result = GeminiPesantrenService.instance.adviseDisciplineCounseling(
                studentName, currentPoints, recentViolation
            )
            result.fold(
                onSuccess = { _geminiUiState.value = GeminiAiUiState.Success(it) },
                onFailure = { _geminiUiState.value = GeminiAiUiState.Error(it.localizedMessage ?: "Gagal memuat konsultasi pembinaan.") }
            )
        }
    }

    fun generateAttendanceSummaryWithGemini(student: Student) {
        viewModelScope.launch {
            _geminiUiState.value = GeminiAiUiState.Loading
            val summary = getGuardianAttendanceSummary(student.id)
            val result = GeminiPesantrenService.instance.generateAttendanceSummaryForGuardian(
                student.fullName,
                summary.attendanceRatePercent,
                summary.sickCount,
                summary.permitCount,
                summary.alphaCount
            )
            result.fold(
                onSuccess = { _geminiUiState.value = GeminiAiUiState.Success(it) },
                onFailure = { _geminiUiState.value = GeminiAiUiState.Error(it.localizedMessage ?: "Gagal membuat ringkasan presensi.") }
            )
        }
    }

    fun generateAttendanceInsightsForPengurus(attendanceRecords: List<MadinAttendanceRecord>) {
        viewModelScope.launch {
            _geminiUiState.value = GeminiAiUiState.Loading
            val summaries = attendanceRecords.map {
                "${it.className} (${it.sessionName}): ${it.status.label} - ${it.studentName}"
            }
            val result = GeminiPesantrenService.instance.generateAttendanceInsights(summaries)
            result.fold(
                onSuccess = { _geminiUiState.value = GeminiAiUiState.Success(it) },
                onFailure = { _geminiUiState.value = GeminiAiUiState.Error(it.localizedMessage ?: "Gagal membuat wawasan presensi.") }
            )
        }
    }

    fun clearGeminiState() {
        _geminiUiState.value = GeminiAiUiState.Idle
    }

    val dashboardAiSnapshot: StateFlow<PesantrenAiSnapshot?> = combine(
        listOf(
            currentUser,
            accessibleStudents,
            students,
            invoices,
            pocketMoneyTransactions,
            hafalanRecords,
            attendanceRecords,
            healthRecords,
            disciplineViolations,
            mudikFleets
        )
    ) { values -> values }
        .mapLatest { values ->
            delay(350L)
            try {
                @Suppress("UNCHECKED_CAST")
                computePesantrenAiSnapshot(
                    user = values[0] as UserProfile,
                    accessible = values[1] as List<Student>,
                    allRawStudents = values[2] as List<Student>,
                    allInvoices = values[3] as List<Invoice>,
                    allPocketTxs = values[4] as List<PocketMoneyTransaction>,
                    allHafalan = values[5] as List<HafalanRecord>,
                    allAtt = values[6] as List<AttendanceRecord>,
                    allHealth = values[7] as List<HealthRecord>,
                    allViolations = values[8] as List<DisciplineViolationItem>,
                    allFleets = values[9] as List<MudikFleet>
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.w("SimpViewModel", "dashboardAiSnapshot failed safely", t)
                null
            }
        }
        .catch { t ->
            if (t is CancellationException) throw t
            Log.w("SimpViewModel", "dashboardAiSnapshot flow failed safely", t)
            emit(null)
        }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    fun buildPesantrenAiSnapshot(): PesantrenAiSnapshot {
        return computePesantrenAiSnapshot(
            user = currentUser.value,
            accessible = accessibleStudents.value,
            allRawStudents = students.value,
            allInvoices = invoices.value,
            allPocketTxs = pocketMoneyTransactions.value,
            allHafalan = hafalanRecords.value,
            allAtt = attendanceRecords.value,
            allHealth = healthRecords.value,
            allViolations = disciplineViolations.value,
            allFleets = mudikFleets.value
        )
    }

    private fun computePesantrenAiSnapshot(
        user: UserProfile,
        accessible: List<Student>,
        allRawStudents: List<Student>,
        allInvoices: List<Invoice>,
        allPocketTxs: List<PocketMoneyTransaction>,
        allHafalan: List<HafalanRecord>,
        allAtt: List<AttendanceRecord>,
        allHealth: List<HealthRecord>,
        allViolations: List<DisciplineViolationItem>,
        allFleets: List<MudikFleet>
    ): PesantrenAiSnapshot {
        val allStudents = accessible.ifEmpty { allRawStudents }
        val activeTxs = allPocketTxs.filterActivePocketMoneyCycle()
        val studentsWithActiveIn = HashSet<String>(activeTxs.size)
        var inSum = 0L
        var outSum = 0L
        for (tx in activeTxs) {
            if (tx.type == PocketMoneyType.IN) {
                studentsWithActiveIn.add(tx.studentId)
                inSum += tx.amount
            } else {
                outSum += tx.amount
            }
        }
        var unseededPocketMoney = 0L
        var putraCount = 0
        var putriCount = 0
        var juzSum = 0.0
        for (st in allStudents) {
            if (st.id !in studentsWithActiveIn && st.pocketMoney > 0L) {
                unseededPocketMoney += st.pocketMoney
            }
            if (st.gender == Gender.PUTRA) putraCount++ else putriCount++
            juzSum += st.currentJuz
        }
        val netPocketMoney = (inSum + unseededPocketMoney - outSum).coerceAtLeast(0L)
        val approvedHafalan = allHafalan.count { it.status == HafalanStatus.APPROVED }
        val avgJuz = if (allStudents.isNotEmpty()) juzSum / allStudents.size else 0.0
        val absentCount = allAtt.count { it.status != AttendanceStatus.HADIR }
        val totalViolationPts = allViolations.sumOf { it.points }
        val liveFleets = allFleets.count { it.isGpsLive }

        var unpaidCount = 0
        var paidTotal = 0L
        var unpaidTotal = 0L
        var overdueCount = 0
        for (inv in allInvoices) {
            paidTotal += inv.paidAmount
            if (inv.status == InvoiceStatus.BELUM_LUNAS) {
                unpaidCount++
                unpaidTotal += inv.remainingBalance
                if (inv.isApproachingDueDate) overdueCount++
            }
        }

        return PesantrenAiSnapshot(
            userRoleTitle = user.role.title,
            userName = user.name.ifBlank { "Pengguna" },
            totalStudents = allStudents.size,
            putraCount = putraCount,
            putriCount = putriCount,
            totalInvoices = allInvoices.size,
            unpaidInvoicesCount = unpaidCount,
            totalPaidAmount = paidTotal,
            totalUnpaidAmount = unpaidTotal,
            overdueInvoicesCount = overdueCount,
            pocketMoneyNetBalance = netPocketMoney,
            recentTransactionsCount = allPocketTxs.size,
            totalHafalanRecords = allHafalan.size,
            approvedHafalanCount = approvedHafalan,
            averageCurrentJuz = avgJuz,
            attendanceRecordsCount = allAtt.size,
            absentOrAlphaCount = absentCount,
            activeHealthCasesCount = allHealth.size,
            disciplineViolationPointsTotal = totalViolationPts,
            liveMudikFleetsCount = liveFleets
        )
    }

    fun runAiDashboardAnalysis(
        type: AiDashboardAnalysisType = _activeAiAnalysisType.value,
        customQuestion: String = ""
    ) {
        aiStreamJob?.cancel()
        _activeAiAnalysisType.value = type
        val snapshot = buildPesantrenAiSnapshot()

        if (type == AiDashboardAnalysisType.ATTENDANCE_COUNSELING) {
            generateAttendanceInsightsForPengurus(madinAttendanceRecords.value)
            return
        }

        aiStreamJob = viewModelScope.launch {
            _geminiUiState.value = GeminiAiUiState.Loading
            try {
                val flow = when (type) {
                    AiDashboardAnalysisType.EXECUTIVE_BRIEFING ->
                        GeminiPesantrenService.instance.generateExecutiveDashboardBriefingStream(snapshot)
                    AiDashboardAnalysisType.FINANCE_ANOMALY ->
                        GeminiPesantrenService.instance.analyzeFinancialAnomaliesStream(snapshot)
                    AiDashboardAnalysisType.TAHFIDZ_FORECAST -> {
                        val summaries = hafalanRecords.value.take(15).map {
                            "- ${it.studentName}: Juz ${it.juzNumber}, ${it.surahName} (${it.ayatStart}-${it.ayatEnd}) [${it.status.title}]"
                        }
                        GeminiPesantrenService.instance.forecastTahfidzProgressStream(snapshot, summaries)
                    }
                    AiDashboardAnalysisType.CUSTOM_QA -> {
                        val q = customQuestion.trim()
                        if (q.isBlank()) {
                            _geminiUiState.value = GeminiAiUiState.Error("Silakan ketik pertanyaan untuk Asisten AI terlebih dahulu.")
                            return@launch
                        }
                        GeminiPesantrenService.instance.askPesantrenAssistantStream(q, snapshot)
                    }
                    AiDashboardAnalysisType.ATTENDANCE_COUNSELING ->
                        GeminiPesantrenService.instance.generateExecutiveDashboardBriefingStream(snapshot)
                }

                var latestText = ""
                flow.collect { accumulated ->
                    latestText = accumulated
                    _geminiUiState.value = GeminiAiUiState.Streaming(accumulated)
                }
                if (latestText.isNotBlank()) {
                    _geminiUiState.value = GeminiAiUiState.Success(latestText)
                } else {
                    _geminiUiState.value = GeminiAiUiState.Error("AI tidak mengembalikan hasil analisis.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _geminiUiState.value = GeminiAiUiState.Error(
                    e.localizedMessage ?: "Gagal memuat analisis AI Dashboard."
                )
            }
        }
    }

    val dashboardHistoricalSummary: StateFlow<HistoricalAttendanceAndFinanceSummary?> = combine(
        listOf(
            currentUser,
            accessibleStudents,
            students,
            attendanceRecords,
            madinAttendanceRecords,
            schoolAttendanceRecords,
            weeklyAttendanceArchives,
            pocketMoneyTransactions,
            invoices,
            operationalExpenses
        )
    ) { values -> values }
        .mapLatest { values ->
            delay(200L)
            try {
                @Suppress("UNCHECKED_CAST")
                val user = values[0] as UserProfile
                @Suppress("UNCHECKED_CAST")
                val accessible = values[1] as List<Student>
                @Suppress("UNCHECKED_CAST")
                val allStudents = values[2] as List<Student>
                val scopedStudents = when (user.role) {
                    UserRole.GUARDIAN, UserRole.STUDENT -> accessible
                    else -> allStudents
                }
                val scopeLabel = when (user.role) {
                    UserRole.GUARDIAN, UserRole.STUDENT ->
                        scopedStudents.firstOrNull()?.fullName?.let { "Santri: $it" } ?: "Akun Pribadi"
                    else -> "Seluruh Santri Pondok"
                }
                @Suppress("UNCHECKED_CAST")
                HistoricalInsightAggregator.aggregate(
                    scopeLabel = scopeLabel,
                    students = scopedStudents,
                    attendanceRecords = values[3] as List<AttendanceRecord>,
                    madinAttendanceRecords = values[4] as List<MadinAttendanceRecord>,
                    schoolAttendanceRecords = values[5] as List<SchoolAttendanceRecord>,
                    weeklyAttendanceArchives = values[6] as List<WeeklyAttendanceArchive>,
                    pocketMoneyTransactions = values[7] as List<PocketMoneyTransaction>,
                    invoices = values[8] as List<Invoice>,
                    operationalExpenses = values[9] as List<OperationalExpense>
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.w("SimpViewModel", "dashboardHistoricalSummary failed safely", t)
                null
            }
        }
        .catch { t ->
            if (t is CancellationException) throw t
            Log.w("SimpViewModel", "dashboardHistoricalSummary flow failed safely", t)
            emit(null)
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    fun buildHistoricalAttendanceAndFinanceSummary(): HistoricalAttendanceAndFinanceSummary {
        val user = currentUser.value
        val scopedStudents = when (user.role) {
            UserRole.GUARDIAN, UserRole.STUDENT -> accessibleStudents.value
            else -> students.value
        }
        val scopeLabel = when (user.role) {
            UserRole.GUARDIAN, UserRole.STUDENT ->
                scopedStudents.firstOrNull()?.fullName?.let { "Santri: $it" } ?: "Akun Pribadi"
            else -> "Seluruh Santri Pondok"
        }
        return HistoricalInsightAggregator.aggregate(
            scopeLabel = scopeLabel,
            students = scopedStudents,
            attendanceRecords = attendanceRecords.value,
            madinAttendanceRecords = madinAttendanceRecords.value,
            schoolAttendanceRecords = schoolAttendanceRecords.value,
            weeklyAttendanceArchives = weeklyAttendanceArchives.value,
            pocketMoneyTransactions = pocketMoneyTransactions.value,
            invoices = invoices.value,
            operationalExpenses = operationalExpenses.value
        )
    }

    fun selectPredictiveInsightFocus(focus: PredictiveInsightFocus) {
        _predictiveInsightFocus.value = focus
    }

    fun clearPredictiveInsight() {
        predictiveInsightJob?.cancel()
        _predictiveInsightState.value = PredictiveInsightUiState.Idle
    }

    fun generatePredictiveAiInsights(focus: PredictiveInsightFocus = _predictiveInsightFocus.value) {
        predictiveInsightJob?.cancel()
        _predictiveInsightFocus.value = focus
        val summary = buildHistoricalAttendanceAndFinanceSummary()
        val user = currentUser.value
        val generatedAtLabel = "${SimpRepository.currentDateFormatted()} • ${
            java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
        } WIB"

        predictiveInsightJob = viewModelScope.launch {
            _predictiveInsightState.value = PredictiveInsightUiState.Loading
            try {
                val result = GeminiPesantrenService.instance.generatePredictiveInsight(
                    summary = summary,
                    focus = focus,
                    userName = user.name.ifBlank { "Pengguna" },
                    userRoleTitle = user.role.title,
                    generatedAtLabel = generatedAtLabel
                )
                result.fold(
                    onSuccess = { insight ->
                        _predictiveInsightState.value = PredictiveInsightUiState.Success(insight)
                    },
                    onFailure = { err ->
                        _predictiveInsightState.value = PredictiveInsightUiState.Error(
                            err.localizedMessage ?: "Gagal menghasilkan AI Insight prediktif."
                        )
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("SimpViewModel", "Predictive insight execution failed", e)
                _predictiveInsightState.value = PredictiveInsightUiState.Error(
                    e.localizedMessage ?: "Terjadi kesalahan saat menganalisis histori data."
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        attendanceDisciplineViewModel.cancelJobs()
        aiStreamJob?.cancel()
        predictiveInsightJob?.cancel()
    }

    companion object {
        // SHA-256 hex digest of exact single-space password (" ") for UserRole.STUDENT_OFFICER Menu Keuangan gate
        private const val OFFICER_FINANCE_PASSWORD_SHA256 =
            "36a9e7f1c95b82ffb99743e0c5c4ce95d83c9a430aac59f84ef3cbfab6145068"

        private fun sha256ExactRaw(rawInput: String): String {
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            val hashBytes = digest.digest(rawInput.toByteArray(Charsets.UTF_8))
            return hashBytes.joinToString("") { "%02x".format(it) }
        }
    }
}
