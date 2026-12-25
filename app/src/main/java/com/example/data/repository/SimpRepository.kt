package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.entity.MonthlyFeeTariffEntity
import com.example.data.local.entity.SantriEntity
import com.example.data.model.*
import com.example.util.CrashReporter
import com.example.util.PasswordHasher
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

data class StudentPhotoUploadOutcome(
    val studentId: String,
    val finalPhotoUri: String,
    val syncedToCloud: Boolean,
    val savedOfflineForPendingSync: Boolean,
    val message: String
)

/**
 * Core coordinator & facade repository SIMP Al-Mustaqim.
 * Mendelegasikan domain bisnis ke 4 sub-repository terpisah:
 * - [AcademicDormRepository] (Tahfidz, Madin, Asrama, Piket, Sambangan, Mutaba'ah)
 * - [PocketMoneyRepository] (Uang Saku, RFID Kantin, Auto-Deduct, Pelunasan Hutang)
 * - [BillingFinanceRepository] (Syahriyah, Tagihan, Kwitansi, Midtrans Gateway, Kas Operasional)
 * - [AttendanceDisciplineRepository] (Presensi, Perizinan/Mudik, Disiplin/Takziran, UKS, Laundry)
 */
class SimpRepository {

    private val ioExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e("SimpRepository", "Background IO coroutine error prevented", throwable)
    }

    internal val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + ioExceptionHandler)
    internal val firestoreListenerExecutor: java.util.concurrent.ExecutorService =
        java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "SimpFirestoreListener").apply { isDaemon = true }
        }
    private val syncTimeFormatter: ThreadLocal<SimpleDateFormat> = ThreadLocal.withInitial {
        SimpleDateFormat("dd MMM yyyy, HH:mm:ss 'WIB'", Locale.forLanguageTag("id-ID")).apply {
            timeZone = JAKARTA_TIME_ZONE
        }
    }

    // Akun staf bawaan hanya diberi kata sandi awal di BuildConfig.DEBUG (dev/unit test).
    // Pada build rilis, password wajib kosong (fail-closed) hingga ditetapkan oleh Admin/Firestore.
    private fun devOnlyPasswordHash(plain: String): String =
        if (BuildConfig.DEBUG) hashPassword(plain) else ""

    val sampleUsers = listOf(
        UserProfile(
            id = "usr_superadmin",
            email = UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL,
            name = "Ust. widodo",
            phone = "0857-0022-0282",
            role = UserRole.SUPER_ADMIN,
            titleOrSubject = "Administrator",
            username = "widodo",
            password = devOnlyPasswordHash("135790")
        ),
        UserProfile(
            id = "usr_admin",
            email = "admin.kesantrian@almustaqim.id",
            name = "Usth. Nova Zakiyatun Niswa",
            phone = "0881-0368-15670",
            role = UserRole.ADMIN,
            titleOrSubject = " Kesantrian",
            username = "nova",
            password = devOnlyPasswordHash("nova")
        ),
        UserProfile(
            id = "usr_teacher",
            email = "musyrif.tahfidz@almustaqim.id",
            name = "Ust. widodo",
            phone = "0857-0022-0282",
            role = UserRole.TEACHER,
            titleOrSubject = "Musyrif Tahfidz",
            username = "musyrif.tahfidz",
            password = devOnlyPasswordHash("admin123")
        ),
        UserProfile(
            id = "usr_treasurer",
            email = "keuangan@almustaqim.id",
            name = "Usth. Diyah Raifah",
            phone = "0838-6693-0794",
            role = UserRole.TREASURER,
            titleOrSubject = "Bendahara",
            username = "bendahara",
            password = devOnlyPasswordHash("admin123")
        ),
        UserProfile(
            id = "usr_nurse",
            email = "uks.kesehatan@almustaqim.id",
            name = "Usth. Diyah Raifah",
            phone = "0838-6693-0794",
            role = UserRole.ADMIN,
            titleOrSubject = "Koordinator UKS & Poskestren Al-Mustaqim",
            username = "uks",
            password = devOnlyPasswordHash("admin123")
        ),
        UserProfile(
            id = "usr_director",
            email = "pengasuh@almustaqim.id",
            name = "Dr. K.H. Ahmad Mustaqim, M.Pd.I.",
            phone = "0811-2233-4455",
            role = UserRole.DIRECTOR,
            titleOrSubject = "Pengasuh & Pimpinan Pondok Pesantren",
            username = "pengasuh",
            password = devOnlyPasswordHash("admin123")
        ),
        UserProfile(
            id = "usr_officer",
            email = "pengurus.putri@almustaqim.id",
            name = "Usth. Nova Zakiyatun Niswa",
            phone = "0881-0368-15670",
            role = UserRole.STUDENT_OFFICER,
            titleOrSubject = "Pengurus Putri",
            username = "pengurus.putri",
            password = devOnlyPasswordHash("nova")
        ),
        UserProfile(
            id = "usr_teacher_putra",
            email = "pengurus.putra@almustaqim.id",
            name = "Ust. widodo",
            phone = "0857-0022-0282",
            role = UserRole.STUDENT_OFFICER,
            titleOrSubject = "Pengurus Putra",
            username = "pengurus.putra",
            password = devOnlyPasswordHash("widodo")
        ),
        UserProfile(
            id = "usr_pengurus_santri",
            email = "pengurussantri@almustaqim.id",
            name = "Pengurus Santri",
            phone = "0857-0022-0282",
            role = UserRole.STUDENT_OFFICER,
            titleOrSubject = "Pengurus Santri Pondok Pesantren Al-Mustaqim",
            username = "pengurussantri",
            password = devOnlyPasswordHash("pengurus")
        )
    )

    internal val _managedUsers = MutableStateFlow<List<UserProfile>>(sampleUsers)
    val managedUsers: StateFlow<List<UserProfile>> = _managedUsers.asStateFlow()

    // Kredensial tidak lagi di-hardcode (kredensial login dikelola dinamis & aman oleh SUPER_ADMIN)
    val userCredentials: Map<String, Pair<String, UserProfile>> = emptyMap()

    /**
     * Profil tamu untuk kondisi "belum ada sesi login". Sengaja tanpa hak
     * istimewa apa pun (peran personal-scope, nonaktif, tanpa tautan santri)
     * agar panggilan repository sebelum login — instalasi baru maupun setelah
     * logout — tidak pernah berjalan sebagai Super Admin.
     */
    val guestUserProfile = UserProfile(
        id = "",
        email = "",
        name = "Belum Login",
        phone = "",
        role = UserRole.STUDENT,
        linkedStudentId = null,
        titleOrSubject = "Belum masuk",
        username = "",
        password = "",
        isActive = false
    )

    internal val _currentUser = MutableStateFlow<UserProfile>(guestUserProfile)
    val currentUser: StateFlow<UserProfile> = _currentUser.asStateFlow()

    private val _institution = MutableStateFlow(InstitutionSettings())
    val institution: StateFlow<InstitutionSettings> = _institution.asStateFlow()

    internal val _students = MutableStateFlow<List<Student>>(emptyList())
    val students: StateFlow<List<Student>> = _students.asStateFlow()

    @Volatile
    private var lastAppliedFullSnapshotUpdatedAt: Long = 0L

    private val _prayerTimes = MutableStateFlow(com.example.service.PrayerTimeScheduler.defaultPrayerTimes)
    val prayerTimes: StateFlow<List<PrayerTime>> = _prayerTimes.asStateFlow()

    private val _auditLogs = MutableStateFlow<List<AuditLog>>(emptyList())
    val auditLogs: StateFlow<List<AuditLog>> = _auditLogs.asStateFlow()

    private val _announcements = MutableStateFlow<List<Announcement>>(emptyList())
    val announcements: StateFlow<List<Announcement>> = _announcements.asStateFlow()

    private val _superAdminWidgetConfigs = MutableStateFlow<List<com.example.ui.components.SuperAdminWidgetConfig>>(
        com.example.ui.components.SuperAdminWidgetConfig.defaultList()
    )
    val superAdminWidgetConfigs: StateFlow<List<com.example.ui.components.SuperAdminWidgetConfig>> =
        _superAdminWidgetConfigs.asStateFlow()

    internal val _autoSyncState = MutableStateFlow(AutoSyncState())
    val autoSyncState: StateFlow<AutoSyncState> = _autoSyncState.asStateFlow()

    private val _autoBackupConfig = MutableStateFlow(AutoBackupConfig())
    val autoBackupConfig: StateFlow<AutoBackupConfig> = _autoBackupConfig.asStateFlow()

    private val _uploadingPhotoStudentIds = MutableStateFlow<Set<String>>(emptySet())
    val uploadingPhotoStudentIds: StateFlow<Set<String>> = _uploadingPhotoStudentIds.asStateFlow()

    private val _pendingOfflinePhotoStudentIds = MutableStateFlow<Set<String>>(emptySet())
    val pendingOfflinePhotoStudentIds: StateFlow<Set<String>> = _pendingOfflinePhotoStudentIds.asStateFlow()

    private val _isDeviceOnline = MutableStateFlow(true)
    val isDeviceOnline: StateFlow<Boolean> = _isDeviceOnline.asStateFlow()

    private val _pendingOfflineSyncSummary = MutableStateFlow(PendingOfflineSyncSummary())
    val pendingOfflineSyncSummary: StateFlow<PendingOfflineSyncSummary> = _pendingOfflineSyncSummary.asStateFlow()

    private val _hasPendingCloudWrites = MutableStateFlow(false)
    val hasPendingCloudWrites: StateFlow<Boolean> = _hasPendingCloudWrites.asStateFlow()

    internal fun reportCloudPendingWrites(hasPending: Boolean) {
        _hasPendingCloudWrites.value = hasPending
    }

    private val photoPrefsName = "niswa_pending_photo_sync_prefs"

    internal var appContext: Context? = null
    private val activeListeners = mutableListOf<com.google.firebase.firestore.ListenerRegistration>()
    private var authStateListenerRegistered = false
    private val hasBootstrappedPersistence = AtomicBoolean(false)
    private val hasStartedAutoSync = AtomicBoolean(false)
    private val universalObserverStarted = AtomicBoolean(false)
    private val externalRestoreDepth = AtomicInteger(0)
    private var debouncedAutoSaveSyncJob: Job? = null
    private var debouncedAutoBackupArchiveJob: Job? = null
    @Volatile
    private var cachedBackupManager: com.example.util.BackupManager? = null
    @Volatile
    private var cachedFirestoreSimpRepo: FirestoreSimpRepository? = null
    @Volatile
    private var lastPersistedSnapshotSignature: Int = 0

    internal val legacyDemoIds = setOf(
        "san_001", "san_002", "san_003", "san_004", "san_005", "san_006", "san_007", "san_008",
        "haf_001", "haf_002", "haf_003",
        "att_01", "att_02", "att_03", "att_04", "att_05", "att_06",
        "dis_01", "lev_01",
        "inv_001", "inv_002", "inv_003", "inv_004",
        "mda_01", "mda_02", "mda_03", "mda_04", "mda_05", "mda_06",
        "mds_001", "mds_002", "mds_003", "mds_004", "mds_005", "mds_006", "mds_007", "mds_008", "mds_009", "mds_010",
        "ope_001", "ope_002", "ope_003", "ope_004", "ope_005", "ope_006",
        "psg_001", "psg_002", "psg_003", "psg_004", "psg_005", "psg_006", "psg_007", "psg_008",
        "pmt_01", "pmt_02", "pmt_03", "pmt_04", "pmt_05", "pmt_06",
        "pmt_07", "pmt_08", "pmt_09", "pmt_10", "pmt_11", "pmt_12",
        "aud_pm_01", "aud_pm_02", "aud_pm_03", "aud_pm_04", "aud_pm_05", "aud_pm_06",
        "aud_01", "aud_02", "aud_03", "aud_04",
        "anc_01", "anc_02",
        "hlth_001", "hlth_002", "hlth_003",
        "viol_001", "viol_002", "viol_003",
        "achv_001", "achv_002", "achv_003",
        "lnd_001", "lnd_002", "lnd_003", "lnd_004", "lnd_005",
        "prf_001", "prf_002"
    )

    // =========================================================================
    // DOMAIN SUB-REPOSITORIES (diinisialisasi setelah seluruh core state siap)
    // =========================================================================
    val academicDormRepository = AcademicDormRepository(this)
    val pocketMoneyRepository = PocketMoneyRepository(this)
    val billingFinanceRepository = BillingFinanceRepository(this, pocketMoneyRepository)
    val attendanceDisciplineRepository = AttendanceDisciplineRepository(this, academicDormRepository)
    val attendanceRepository: AttendanceRepository get() = attendanceDisciplineRepository.attendanceRepository
    val disciplineLeaveRepository: DisciplineLeaveRepository get() = attendanceDisciplineRepository.disciplineLeaveRepository

    // Delegated domain constants & StateFlows (kompatibilitas penuh dengan seluruh layar & test)
    val formalSchoolClasses: List<String> get() = attendanceDisciplineRepository.formalSchoolClasses
    val formalSchoolSubjects: List<String> get() = attendanceDisciplineRepository.formalSchoolSubjects
    val formalSchoolPeriods: List<String> get() = attendanceDisciplineRepository.formalSchoolPeriods

    val madinClasses: List<MadinClass> get() = academicDormRepository.madinClasses
    val madinWeeklySchedule: List<MadinDailyScheduleItem> get() = academicDormRepository.madinWeeklySchedule

    val hafalanRecords: StateFlow<List<HafalanRecord>> get() = academicDormRepository.hafalanRecords
    val dailyLessons: StateFlow<List<DailyLesson>> get() = academicDormRepository.dailyLessons
    val madinSessions: StateFlow<List<MadinSession>> get() = academicDormRepository.madinSessions
    val masterTeachers: StateFlow<List<MasterTeacher>> get() = academicDormRepository.masterTeachers
    val masterKitabs: StateFlow<List<MasterKitab>> get() = academicDormRepository.masterKitabs
    val madinClassConfigs: StateFlow<List<MadinClassConfig>> get() = academicDormRepository.madinClassConfigs
    val dormRooms: StateFlow<List<DormRoom>> get() = academicDormRepository.dormRooms
    val madinScores: StateFlow<List<MadinScoreRecord>> get() = academicDormRepository.madinScores
    val piketAssignments: StateFlow<List<DormPiketAssignment>> get() = academicDormRepository.piketAssignments
    val sambanganTickets: StateFlow<List<SambanganVisitTicket>> get() = academicDormRepository.sambanganTickets
    val completedMutabaahIds: StateFlow<Set<String>> get() = academicDormRepository.completedMutabaahIds
    val studentDailyDays: StateFlow<Map<String, Set<Int>>> get() = academicDormRepository.studentDailyDays

    val pocketMoneyTransactions: StateFlow<List<PocketMoneyTransaction>> get() = pocketMoneyRepository.pocketMoneyTransactions
    val pocketMoneyAuditLogs: StateFlow<List<PocketMoneyAuditLog>> get() = pocketMoneyRepository.pocketMoneyAuditLogs
    val pocketMoneyControlPolicy: StateFlow<PocketMoneyControlPolicyConfig> get() = pocketMoneyRepository.pocketMoneyControlPolicy
    val studentPocketMoneyControlPolicies: StateFlow<Map<String, PocketMoneyControlPolicyConfig>> get() = pocketMoneyRepository.studentPocketMoneyControlPolicies
    val rfidCards: StateFlow<Map<String, StudentRfidCard>> get() = pocketMoneyRepository.rfidCards
    val weeklyAutoDeduct2rbEnabled: StateFlow<Boolean> get() = pocketMoneyRepository.weeklyAutoDeduct2rbEnabled
    val manualWeeklyKasStudentIds: StateFlow<Set<String>> get() = pocketMoneyRepository.manualWeeklyKasStudentIds

    val invoices: StateFlow<List<Invoice>> get() = billingFinanceRepository.invoices
    val transactions: StateFlow<List<PaymentTransaction>> get() = billingFinanceRepository.transactions
    val paymentGatewayTransactions: StateFlow<List<PaymentGatewayTransaction>> get() = billingFinanceRepository.paymentGatewayTransactions
    val autoSettledGatewayTx: StateFlow<PaymentGatewayTransaction?> get() = billingFinanceRepository.autoSettledGatewayTx
    val receipts: StateFlow<List<Receipt>> get() = billingFinanceRepository.receipts
    val monthlyFeeConfig: StateFlow<MonthlyFeeConfig> get() = billingFinanceRepository.monthlyFeeConfig
    val paymentProofs: StateFlow<List<PaymentProofSubmission>> get() = billingFinanceRepository.paymentProofs
    val operationalExpenses: StateFlow<List<OperationalExpense>> get() = billingFinanceRepository.operationalExpenses

    val attendanceRecords: StateFlow<List<AttendanceRecord>> get() = attendanceDisciplineRepository.attendanceRecords
    val permanentAttendanceStatuses: StateFlow<Map<String, AttendanceStatus>> get() = attendanceDisciplineRepository.permanentAttendanceStatuses
    val permanentMadinStatuses: StateFlow<Map<String, AttendanceStatus>> get() = attendanceDisciplineRepository.permanentMadinStatuses
    val madinAttendanceRecords: StateFlow<List<MadinAttendanceRecord>> get() = attendanceDisciplineRepository.madinAttendanceRecords
    val schoolAttendanceRecords: StateFlow<List<SchoolAttendanceRecord>> get() = attendanceDisciplineRepository.schoolAttendanceRecords
    val weeklyAttendanceArchives: StateFlow<List<WeeklyAttendanceArchive>> get() = attendanceDisciplineRepository.weeklyAttendanceArchives
    val isAutoFillAttendanceEnabled: StateFlow<Boolean> get() = attendanceDisciplineRepository.isAutoFillAttendanceEnabled
    val autoFillActivityStatuses: StateFlow<List<ScheduledActivityAutoFillStatus>> get() = attendanceDisciplineRepository.autoFillActivityStatuses
    val autoFillWorkManagerStatus: StateFlow<AutoFillWorkManagerStatus> get() = attendanceDisciplineRepository.autoFillWorkManagerStatus
    val autoFillSummaryHistory: StateFlow<List<AutoFillAttendanceSummaryEvent>> get() = attendanceDisciplineRepository.autoFillSummaryHistory
    val attendanceWindowSettings: StateFlow<com.example.util.AttendanceWindowSettings> get() = attendanceDisciplineRepository.attendanceWindowSettings
    val disciplineRecords: StateFlow<List<DisciplineRecord>> get() = attendanceDisciplineRepository.disciplineRecords
    val leaveRequests: StateFlow<List<LeaveRequest>> get() = attendanceDisciplineRepository.leaveRequests
    val healthRecords: StateFlow<List<HealthRecord>> get() = attendanceDisciplineRepository.healthRecords
    val disciplineViolations: StateFlow<List<DisciplineViolationItem>> get() = attendanceDisciplineRepository.disciplineViolations
    val disciplineAchievements: StateFlow<List<DisciplineAchievementItem>> get() = attendanceDisciplineRepository.disciplineAchievements
    val takziranList: StateFlow<List<TakziranItem>> get() = attendanceDisciplineRepository.takziranList
    val customScoreModifiers: StateFlow<Map<String, Double>> get() = attendanceDisciplineRepository.customScoreModifiers
    val laundryItems: StateFlow<List<LaundryItem>> get() = attendanceDisciplineRepository.laundryItems
    val consulateRegions: StateFlow<List<ConsulateRegion>> get() = attendanceDisciplineRepository.consulateRegions
    val mudikFleets: StateFlow<List<MudikFleet>> get() = attendanceDisciplineRepository.mudikFleets
    val mudikPassengers: StateFlow<List<MudikPassenger>> get() = attendanceDisciplineRepository.mudikPassengers

    init {
        seedInitialData()
        refreshAutoSyncMetrics("Inisialisasi data SIMP Al-Mustaqim selesai")
    }

    private fun seedInitialData() {
        _students.value = emptyList()
        _auditLogs.value = emptyList()
        _announcements.value = emptyList()
        academicDormRepository.seedInitialData()
        pocketMoneyRepository.seedInitialData()
        billingFinanceRepository.seedInitialData()
        attendanceDisciplineRepository.seedInitialData()
    }

    private fun getOrCreateBackupManager(ctx: Context): com.example.util.BackupManager {
        val existing = cachedBackupManager
        if (existing != null) return existing
        return synchronized(this) {
            cachedBackupManager ?: com.example.util.BackupManager(ctx.applicationContext).also {
                cachedBackupManager = it
            }
        }
    }

    internal fun getOrCreateFirestoreSimpRepo(context: Context? = appContext): FirestoreSimpRepository? {
        val ctx = context?.applicationContext ?: appContext ?: return null
        val existing = cachedFirestoreSimpRepo
        if (existing != null) return existing
        return synchronized(this) {
            cachedFirestoreSimpRepo ?: FirestoreSimpRepository(ctx).also {
                cachedFirestoreSimpRepo = it
            }
        }
    }

    private inline fun <T> withExternalRestoreGuard(block: () -> T): T {
        externalRestoreDepth.incrementAndGet()
        return try {
            block()
        } finally {
            externalRestoreDepth.decrementAndGet()
        }
    }

    private fun startUniversalAutoSaveAndSyncObserver() {
        if (!universalObserverStarted.compareAndSet(false, true)) return
        ioScope.launch {
            try {
                merge(
                    _managedUsers.drop(1).map { "Akun Pengguna" },
                    _institution.drop(1).map { "Profil Lembaga" },
                    _students.drop(1).map { "Data Santri" },
                    academicDormRepository._hafalanRecords.drop(1).map { "Data Tahfidz" },
                    attendanceDisciplineRepository._attendanceRecords.drop(1).map { "Presensi Pondok" },
                    attendanceDisciplineRepository._schoolAttendanceRecords.drop(1).map { "Presensi Sekolah" },
                    attendanceDisciplineRepository._weeklyAttendanceArchives.drop(1).map { "Arsip Presensi Mingguan" },
                    attendanceDisciplineRepository._isAutoFillAttendanceEnabled.drop(1).map { "Pengaturan Auto-Fill Presensi" },
                    attendanceDisciplineRepository._disciplineRecords.drop(1).map { "Catatan Disiplin" },
                    attendanceDisciplineRepository._leaveRequests.drop(1).map { "Data Perizinan" },
                    billingFinanceRepository._invoices.drop(1).map { "Tagihan Syahriyah" },
                    billingFinanceRepository._transactions.drop(1).map { "Transaksi Pembayaran" },
                    billingFinanceRepository._paymentGatewayTransactions.drop(1).map { "Pembayaran Gateway" },
                    billingFinanceRepository._receipts.drop(1).map { "Kwitansi Digital" },
                    billingFinanceRepository._monthlyFeeConfig.drop(1).map { "Tarif Bulanan" },
                    _prayerTimes.drop(1).map { "Jadwal Sholat" },
                    _announcements.drop(1).map { "Pengumuman" },
                    academicDormRepository._dailyLessons.drop(1).map { "Jadwal Diniyah" },
                    academicDormRepository._madinSessions.drop(1).map { "Sesi Madin" },
                    attendanceDisciplineRepository._madinAttendanceRecords.drop(1).map { "Presensi Madin" },
                    pocketMoneyRepository._pocketMoneyTransactions.drop(1).map { "Transaksi Uang Saku" },
                    pocketMoneyRepository._pocketMoneyAuditLogs.drop(1).map { "Log Uang Saku" },
                    pocketMoneyRepository._rfidCards.drop(1).map { "Kartu RFID Santri" },
                    attendanceDisciplineRepository._healthRecords.drop(1).map { "Kesehatan UKS" },
                    attendanceDisciplineRepository._disciplineViolations.drop(1).map { "Pelanggaran Santri" },
                    attendanceDisciplineRepository._disciplineAchievements.drop(1).map { "Prestasi Santri" },
                    attendanceDisciplineRepository._takziranList.drop(1).map { "Data Takziran" },
                    attendanceDisciplineRepository._customScoreModifiers.drop(1).map { "Poin Karakter" },
                    attendanceDisciplineRepository._laundryItems.drop(1).map { "Data Laundry" },
                    academicDormRepository._masterTeachers.drop(1).map { "Master Asatidz" },
                    academicDormRepository._masterKitabs.drop(1).map { "Master Kitab" },
                    academicDormRepository._madinClassConfigs.drop(1).map { "Konfigurasi Kelas Madin" },
                    billingFinanceRepository._paymentProofs.drop(1).map { "Bukti Pembayaran" },
                    academicDormRepository._dormRooms.drop(1).map { "Kamar Asrama" },
                    academicDormRepository._madinScores.drop(1).map { "Nilai Madin" },
                    billingFinanceRepository._operationalExpenses.drop(1).map { "Kas Operasional" },
                    attendanceDisciplineRepository._consulateRegions.drop(1).map { "Wilayah Konsulat" },
                    attendanceDisciplineRepository._mudikFleets.drop(1).map { "Armada Mudik" },
                    attendanceDisciplineRepository._mudikPassengers.drop(1).map { "Penumpang Mudik" },
                    academicDormRepository._piketAssignments.drop(1).map { "Jadwal Piket" },
                    academicDormRepository._sambanganTickets.drop(1).map { "Tiket Sambangan" },
                    academicDormRepository._completedMutabaahIds.drop(1).map { "Mutaba'ah Mingguan" },
                    academicDormRepository._studentDailyDays.drop(1).map { "Checklist Harian Mutaba'ah" },
                    _superAdminWidgetConfigs.drop(1).map { "Tata Letak Widget" },
                    pocketMoneyRepository._weeklyAutoDeduct2rbEnabled.drop(1).map { "Potongan Mingguan Rp 2.000" }
                ).collect { changeLabel ->
                    if (externalRestoreDepth.get() > 0) return@collect
                    when (changeLabel) {
                        "Transaksi Uang Saku", "Log Uang Saku", "Potongan Mingguan Rp 2.000" ->
                            pocketMoneyRepository.dirtyPocketMoneyRoom.set(true)
                        "Tagihan Syahriyah", "Transaksi Pembayaran", "Bukti Pembayaran" ->
                            billingFinanceRepository.dirtyInvoicesRoom.set(true)
                        "Presensi Pondok", "Presensi Madin", "Presensi Sekolah" ->
                            attendanceDisciplineRepository.dirtyAttendanceRoom.set(true)
                    }
                    debouncedAutoSaveSyncJob?.cancel()
                    debouncedAutoSaveSyncJob = ioScope.launch {
                        delay(4000L)
                        if (externalRestoreDepth.get() > 0) return@launch
                        val ctx = appContext ?: return@launch
                        runCatching {
                            val snapshot = getFullDatabaseSnapshot()
                            val backupManager = getOrCreateBackupManager(ctx)
                            val jsonWithoutTimestamp = backupManager.toJson(snapshot.copy(timestamp = 0L))
                            val signature = jsonWithoutTimestamp.hashCode()
                            if (signature == lastPersistedSnapshotSignature) return@launch
                            lastPersistedSnapshotSignature = signature

                            backupManager.saveAutoSyncSnapshotJson(jsonWithoutTimestamp)

                            if (pocketMoneyRepository.dirtyPocketMoneyRoom.compareAndSet(true, false) &&
                                snapshot.transactions.isNotEmpty()
                            ) {
                                pocketMoneyRepository.persistMissingPocketMoneyToRoom(snapshot.transactions, ctx)
                            }
                            if (billingFinanceRepository.dirtyInvoicesRoom.compareAndSet(true, false) &&
                                snapshot.invoices.isNotEmpty()
                            ) {
                                billingFinanceRepository.persistMissingInvoicesToRoom(snapshot.invoices, ctx)
                            }
                            if (attendanceDisciplineRepository.dirtyAttendanceRoom.compareAndSet(true, false) &&
                                snapshot.attendanceRecords.isNotEmpty()
                            ) {
                                attendanceDisciplineRepository.persistMissingAttendanceToRoom(snapshot.attendanceRecords, ctx)
                            }

                            val hasCloudAuth = runCatching {
                                com.google.firebase.auth.FirebaseAuth.getInstance().currentUser != null
                            }.getOrDefault(false)
                            if (hasCloudAuth) {
                                registerCurrentDeviceToCloud()
                                val firestoreRepo = getOrCreateFirestoreSimpRepo(ctx)
                                runCatching { firestoreRepo?.flushPendingUnsyncedToFirestore() }
                                pushUnifiedFullSnapshotToCloud(
                                    precomputedBackup = snapshot,
                                    precomputedJson = jsonWithoutTimestamp
                                )
                                val stillPending = runCatching { firestoreRepo?.getPendingSyncCount() ?: 0 }.getOrDefault(0)
                                if (stillPending > 0) {
                                    com.example.service.FirestoreTransactionSyncWorker.enqueueImmediateWhenOnline(ctx, "auto_sync_remaining")
                                }
                            } else {
                                com.example.service.FirestoreTransactionSyncWorker.enqueueImmediateWhenOnline(ctx, "auto_sync_offline_deferred")
                            }

                            refreshAutoSyncMetrics("Otomatis simpan & sync ($changeLabel)", incrementEvent = true)
                        }.onFailure { err ->
                            Log.w("SimpRepository", "Auto-simpan & sync ($changeLabel) terkendala: ${err.message}")
                            com.example.service.FirestoreTransactionSyncWorker.enqueueImmediateWhenOnline(ctx, "auto_sync_failure_retry")
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w("SimpRepository", "Observer auto-simpan berhenti aman: ${e.message}")
            }
        }
    }

    private fun refreshPendingOfflinePhotoIds(context: Context?) {
        val ctx = context ?: appContext ?: return
        val prefs = ctx.getSharedPreferences(photoPrefsName, Context.MODE_PRIVATE)
        val pendingIds = prefs.all.entries
            .filter { (it.value as? String)?.isNotBlank() == true }
            .map { it.key }
            .toSet()
        _pendingOfflinePhotoStudentIds.value = pendingIds
    }

    private fun markPendingOfflinePhoto(context: Context?, studentId: String, localUri: String) {
        val ctx = context ?: appContext
        if (ctx != null) {
            ctx.getSharedPreferences(photoPrefsName, Context.MODE_PRIVATE)
                .edit()
                .putString(studentId, localUri)
                .apply()
        }
        _pendingOfflinePhotoStudentIds.value = _pendingOfflinePhotoStudentIds.value + studentId
    }

    private fun clearPendingOfflinePhoto(context: Context?, studentId: String) {
        val ctx = context ?: appContext
        if (ctx != null) {
            ctx.getSharedPreferences(photoPrefsName, Context.MODE_PRIVATE)
                .edit()
                .remove(studentId)
                .apply()
        }
        _pendingOfflinePhotoStudentIds.value = _pendingOfflinePhotoStudentIds.value - studentId
    }

    fun updateSuperAdminWidgetConfigs(configs: List<com.example.ui.components.SuperAdminWidgetConfig>) {
        _superAdminWidgetConfigs.value = configs
        triggerAutoSyncSnapshot("Update tata letak widget dashboard Super Admin")
    }

    internal fun isSha256HexString(value: String): Boolean =
        value.length == 64 && value.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }

    internal fun isStoredPasswordHashString(value: String): Boolean =
        PasswordHasher.isStoredPasswordHash(value)

    /**
     * Normalizes a credential value for storage.
     * Existing PBKDF2 hashes are kept as-is, legacy SHA-256 hashes are kept
     * lowercase for backward-compatible verification, and plaintext values are
     * hashed with PBKDF2 for all newly written credentials.
     */
    internal fun normalizeStoredPasswordHash(value: String): String {
        val cleanValue = value.trim()
        return when {
            cleanValue.isEmpty() -> ""
            PasswordHasher.isPbkdf2Hash(cleanValue) -> cleanValue
            isSha256HexString(cleanValue) -> cleanValue.lowercase()
            else -> hashPassword(cleanValue)
        }
    }

    // =========================================================================
    // AUTHENTICATION, RBAC & STUDENT CORE CRUD
    // =========================================================================

    fun loginWithCredentials(username: String, password: String): UserProfile? {
        val cleanUser = username.trim().lowercase()
        val cleanPass = password.trim()
        if (cleanUser.isEmpty() || cleanPass.isEmpty()) return null

        for (student in _students.value) {
            if (cleanUser == student.effectiveStudentUsername.trim().lowercase() &&
                PasswordHasher.verifyPassword(cleanPass, student.effectiveStudentPassword)
            ) {
                val studentProfile = UserProfile(
                    id = "usr_student_${student.id}",
                    email = "${student.effectiveStudentUsername}@almustaqim.id",
                    name = student.fullName,
                    phone = student.guardianPhone,
                    role = UserRole.STUDENT,
                    linkedStudentId = student.id,
                    titleOrSubject = "Santri ${student.className} - ${student.roomName} (Sesi lokal)"
                )
                _currentUser.value = studentProfile
                addAuditLog(
                    studentProfile.name,
                    studentProfile.role.title,
                    "LOGIN_CREDENTIALS_STUDENT",
                    "Santri ${student.fullName} login via verifikasi hash ($cleanUser)"
                )
                onActiveRoleChangedForUnifiedCloud()
                return studentProfile
            }

            if (cleanUser == student.effectiveGuardianUsername.trim().lowercase() &&
                PasswordHasher.verifyPassword(cleanPass, student.effectiveGuardianPassword)
            ) {
                val guardianProfile = UserProfile(
                    id = student.guardianId.ifBlank { "usr_guardian_${student.id}" },
                    email = "${student.effectiveGuardianUsername}@almustaqim.id",
                    name = "${student.guardianName} (Wali)",
                    phone = student.guardianPhone,
                    role = UserRole.GUARDIAN,
                    linkedStudentId = student.id,
                    titleOrSubject = "Wali dari ${student.fullName} (${student.className}) — Sesi lokal"
                )
                _currentUser.value = guardianProfile
                addAuditLog(
                    guardianProfile.name,
                    guardianProfile.role.title,
                    "LOGIN_CREDENTIALS_GUARDIAN",
                    "Wali Santri (${student.guardianName}) login via verifikasi hash ($cleanUser)"
                )
                onActiveRoleChangedForUnifiedCloud()
                return guardianProfile
            }
        }

        val managedMatch = _managedUsers.value.find { user ->
            user.isActive &&
                user.role != UserRole.STUDENT &&
                user.role != UserRole.GUARDIAN &&
                user.effectiveUsername.trim().lowercase() == cleanUser &&
                PasswordHasher.verifyPassword(cleanPass, user.password)
        }
        if (managedMatch != null) {
            _currentUser.value = managedMatch
            addAuditLog(
                managedMatch.name,
                managedMatch.role.title,
                "LOGIN_CREDENTIALS_STAFF",
                "Staf ${managedMatch.name} (${managedMatch.role.title}) login menggunakan kredensial resmi ($cleanUser)"
            )
            onActiveRoleChangedForUnifiedCloud()
            return managedMatch
        }

        return null
    }

    /**
     * Memulihkan UserProfile berdasarkan ID sesi tersimpan, termasuk profil dinamis
     * Santri (`usr_student_<id>`) dan Wali Santri (`guardianId` / `usr_guardian_<id>`).
     */
    fun resolveSessionUserProfile(userId: String): UserProfile? {
        val cleanId = userId.trim()
        if (cleanId.isEmpty()) return null

        val managed = _managedUsers.value.find { it.id == cleanId && it.isActive }
        if (managed != null) return managed

        for (student in _students.value) {
            if (cleanId == "usr_student_${student.id}") {
                return UserProfile(
                    id = "usr_student_${student.id}",
                    email = "${student.effectiveStudentUsername}@almustaqim.id",
                    name = student.fullName,
                    phone = student.guardianPhone,
                    role = UserRole.STUDENT,
                    linkedStudentId = student.id,
                    titleOrSubject = "Santri ${student.className} - ${student.roomName} (Akun terenkripsi)"
                )
            }
            val guardianAccountId = student.guardianId.ifBlank { "usr_guardian_${student.id}" }
            if (cleanId == guardianAccountId || cleanId == "usr_guardian_${student.id}") {
                return UserProfile(
                    id = guardianAccountId,
                    email = "${student.effectiveGuardianUsername}@almustaqim.id",
                    name = "${student.guardianName} (Wali)",
                    phone = student.guardianPhone,
                    role = UserRole.GUARDIAN,
                    linkedStudentId = student.id,
                    titleOrSubject = "Wali dari ${student.fullName} (${student.className}) — Akun terenkripsi"
                )
            }
        }
        return null
    }

    /**
     * Mengaktifkan sesi pengguna baru dari layar Login (Google Sign-In / Biometrik / Restore Sesi)
     * tanpa terblokir oleh peran sesi sebelumnya (misal setelah Wali/Santri logout) serta tetap
     * mempertahankan satu database & satu Akun Cloud tunggal untuk seluruh peran.
     */
    fun activateAuthenticatedSessionUser(user: UserProfile) {
        _currentUser.value = user
        addAuditLog(
            user.name,
            user.role.title,
            "SESSION_AUTHENTICATED",
            "Sesi peran aktif: ${user.role.title} (${user.name}) pada database tunggal ${UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL}"
        )
        onActiveRoleChangedForUnifiedCloud()
    }

    /**
     * Menutup sesi peran lokal (kembali ke layar masuk) tanpa pernah memutus Akun Cloud
     * atau menghapus satu database lokal Room/Firestore yang dipakai bersama seluruh peran.
     */
    fun onUserSessionSignedOut() {
        val prev = _currentUser.value
        addAuditLog(
            prev.name,
            prev.role.title,
            "SESSION_LOCAL_LOGOUT",
            "Keluar dari sesi peran lokal ${prev.role.title}; Akun Cloud & database tunggal tetap terhubung."
        )
        // Tutup sesi Firebase Auth (termasuk sesi custom-token dari login
        // kredensial) dan kembalikan sesi lokal ke profil tamu tanpa hak
        // istimewa, agar tidak ada operasi yang berjalan sebagai pengguna lama.
        runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().signOut() }
        _currentUser.value = guestUserProfile
        CrashReporter.setUserRole(null)
    }

    internal fun isUnifiedInstitutionalCloudSession(): Boolean {
        val cloudEmail = runCatching {
            com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.email
        }.getOrNull()
        return UnifiedCloudConfig.isCanonicalCloudAccountEmail(cloudEmail)
    }

    internal fun isPersonalScopeFirestoreQuery(): Boolean {
        return _currentUser.value.role.isPersonalScopeOnly && !isUnifiedInstitutionalCloudSession()
    }

    private fun onActiveRoleChangedForUnifiedCloud() {
        // Kunci konteks Crashlytics hanya memakai nama peran (non-PII) untuk pengelompokan crash.
        CrashReporter.setUserRole(_currentUser.value.role.name)
        val hasCloudAuth = runCatching {
            com.google.firebase.auth.FirebaseAuth.getInstance().currentUser != null
        }.getOrDefault(false)
        if (hasCloudAuth) {
            registerCurrentDeviceToCloud()
            attachRealtimeFirestoreListeners()
        }
        refreshAutoSyncMetrics(
            "Satu database aktif untuk peran ${_currentUser.value.role.title} (${UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL})"
        )
    }

    /**
     * Dipanggil setelah jembatan custom-token berhasil membuat sesi Firebase
     * Auth dari login kredensial: tulis dokumen sesi ke Firestore (memicu
     * sinkronisasi custom claims oleh trigger `syncStorageClaims`) lalu
     * aktifkan listener cloud seperti pada sesi Google Sign-In.
     */
    suspend fun onCloudAuthSessionEstablished(databaseId: String, user: UserProfile) {
        runCatching { syncUserSessionToFirestore(databaseId, user) }
        onActiveRoleChangedForUnifiedCloud()
    }

    fun switchUser(user: UserProfile) {
        val currentRole = _currentUser.value.role
        if (currentRole == UserRole.STUDENT || currentRole == UserRole.GUARDIAN) {
            addAuditLog(
                _currentUser.value.name,
                currentRole.title,
                "UNAUTHORIZED_ROLE_SWITCH_BLOCKED",
                "Akses ditolak: Peran ${currentRole.title} tidak memiliki izin untuk beralih ke ${user.role.title}."
            )
            return
        }
        if (user.role in listOf(UserRole.SUPER_ADMIN, UserRole.TREASURER) && currentRole != UserRole.SUPER_ADMIN) {
            addAuditLog(
                _currentUser.value.name,
                currentRole.title,
                "PRIVILEGED_ROLE_SWITCH_BLOCKED",
                "Akses ditolak: Peran ${currentRole.title} tidak memiliki izin untuk beralih ke ${user.role.title}."
            )
            return
        }
        _currentUser.value = user
        addAuditLog(user.name, user.role.title, "ROLE_SWITCH", "Beralih peran aktif ke ${user.role.title}")
        onActiveRoleChangedForUnifiedCloud()
    }

    fun switchUserByRole(role: UserRole) {
        val currentRole = _currentUser.value.role
        if (currentRole == UserRole.STUDENT || currentRole == UserRole.GUARDIAN) return
        if (role in listOf(UserRole.SUPER_ADMIN, UserRole.TREASURER) && currentRole != UserRole.SUPER_ADMIN) return
        val target = _managedUsers.value.find { u -> u.role == role }
            ?: sampleUsers.find { u -> u.role == role }
            ?: when (role) {
                UserRole.GUARDIAN -> {
                    val sampleStudent = _students.value.firstOrNull()
                    UserProfile(
                        id = "sim_guardian_${sampleStudent?.id ?: "preview"}",
                        email = "wali.preview@almustaqim.id",
                        name = sampleStudent?.guardianName?.ifBlank { "Wali Santri (Simulasi)" } ?: "Wali Santri (Simulasi)",
                        phone = sampleStudent?.guardianPhone ?: "0812-0000-0000",
                        role = UserRole.GUARDIAN,
                        titleOrSubject = "Simulasi Wali Santri",
                        linkedStudentId = sampleStudent?.id,
                        username = "wali.preview"
                    )
                }
                UserRole.STUDENT -> {
                    val sampleStudent = _students.value.firstOrNull()
                    UserProfile(
                        id = "sim_student_${sampleStudent?.id ?: "preview"}",
                        email = "santri.preview@almustaqim.id",
                        name = sampleStudent?.fullName?.ifBlank { "Santri (Simulasi)" } ?: "Santri (Simulasi)",
                        phone = sampleStudent?.guardianPhone ?: "0812-0000-0000",
                        role = UserRole.STUDENT,
                        titleOrSubject = "Simulasi Santri",
                        linkedStudentId = sampleStudent?.id,
                        username = "santri.preview"
                    )
                }
                else -> return
            }
        switchUser(target)
    }

    fun addStudent(student: Student): OneTimeCredentialReveal {
        val nowFormatted = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.forLanguageTag("id-ID")).format(Date())
        val resolvedClassId = resolveClassIdFromName(student.className)
        val resolvedRoomId = resolveRoomIdFromName(student.roomName, student.gender)
        val slug = student.defaultCredentialSlug
        val rawStPass = student.studentPassword.trim()
        val rawGrdPass = student.guardianPassword.trim()

        val tempStPass = if (rawStPass.isNotBlank() && !isStoredPasswordHashString(rawStPass)) {
            rawStPass
        } else if (rawStPass.isBlank()) {
            "$slug${(1000..9999).random()}"
        } else {
            null
        }
        val tempGrdPass = if (rawGrdPass.isNotBlank() && !isStoredPasswordHashString(rawGrdPass)) {
            rawGrdPass
        } else if (rawGrdPass.isBlank()) {
            "wali${(1000..9999).random()}"
        } else {
            null
        }

        val hashedStPass = if (tempStPass != null) hashPassword(tempStPass) else normalizeStoredPasswordHash(rawStPass)
        val hashedGrdPass = if (tempGrdPass != null) hashPassword(tempGrdPass) else normalizeStoredPasswordHash(rawGrdPass)

        val provisionedStudent = student.copy(
            classId = resolvedClassId,
            groupName = student.groupName.ifBlank { student.className },
            roomId = resolvedRoomId,
            studentUsername = student.effectiveStudentUsername,
            studentPassword = hashedStPass,
            guardianUsername = student.effectiveGuardianUsername,
            guardianPassword = hashedGrdPass,
            credentialsCreatedBy = if (_currentUser.value.role == UserRole.SUPER_ADMIN) {
                "Super Admin (${_currentUser.value.name})"
            } else {
                student.credentialsCreatedBy
            },
            credentialsUpdatedAt = nowFormatted
        )
        _students.value = listOf(provisionedStudent) + _students.value
        pocketMoneyRepository.ensureRfidCardForStudent(provisionedStudent)

        val guardianProfile = UserProfile(
            id = provisionedStudent.guardianId.ifBlank { "usr_guardian_${provisionedStudent.id}" },
            email = "${provisionedStudent.effectiveGuardianUsername}@almustaqim.id",
            name = "${provisionedStudent.guardianName} (Wali)",
            phone = provisionedStudent.guardianPhone,
            role = UserRole.GUARDIAN,
            titleOrSubject = "Wali dari ${provisionedStudent.fullName} (${provisionedStudent.className})",
            username = provisionedStudent.effectiveGuardianUsername,
            password = hashedGrdPass,
            linkedStudentId = provisionedStudent.id,
            updatedBy = "Otomatis Saat Input Santri",
            updatedAt = nowFormatted
        )

        val studentProfile = UserProfile(
            id = "usr_student_${provisionedStudent.id}",
            email = "${provisionedStudent.effectiveStudentUsername}@almustaqim.id",
            name = provisionedStudent.fullName,
            phone = provisionedStudent.guardianPhone,
            role = UserRole.STUDENT,
            titleOrSubject = "Santri ${provisionedStudent.className} - ${provisionedStudent.roomName}",
            username = provisionedStudent.effectiveStudentUsername,
            password = hashedStPass,
            linkedStudentId = provisionedStudent.id,
            updatedBy = "Otomatis Saat Input Santri",
            updatedAt = nowFormatted
        )

        _managedUsers.value = _managedUsers.value.filter { it.id != guardianProfile.id && it.id != studentProfile.id } +
            listOf(guardianProfile, studentProfile)
        syncManagedUserToCloud(guardianProfile)
        syncManagedUserToCloud(studentProfile)

        addAuditLog(
            _currentUser.value.name,
            _currentUser.value.role.title,
            "STUDENT_ADDED",
            "Menambahkan santri ${provisionedStudent.fullName} (NIS: ${provisionedStudent.nis}) serta akun Wali [${provisionedStudent.effectiveGuardianUsername}] & Santri [${provisionedStudent.effectiveStudentUsername}]"
        )
        persistStudentsToRoom(listOf(provisionedStudent), isSynced = false)
        syncStudentToCloud(provisionedStudent)
        attendanceDisciplineRepository.checkAndAutoFillOverdueAttendance()
        triggerAutoSyncSnapshot("Auto-sync santri baru & kredensial terenkripsi wali/santri: ${provisionedStudent.fullName}")

        val entries = buildList {
            if (tempStPass != null) {
                add(
                    OneTimeCredentialEntry(
                        roleLabel = "Santri",
                        accountName = provisionedStudent.fullName,
                        username = provisionedStudent.effectiveStudentUsername,
                        temporaryPassword = tempStPass
                    )
                )
            }
            if (tempGrdPass != null) {
                add(
                    OneTimeCredentialEntry(
                        roleLabel = "Wali Santri",
                        accountName = provisionedStudent.guardianName,
                        username = provisionedStudent.effectiveGuardianUsername,
                        temporaryPassword = tempGrdPass
                    )
                )
            }
        }
        return OneTimeCredentialReveal(
            title = "Kredensial Sementara Akun Baru",
            subtitle = "Santri '${provisionedStudent.fullName}' berhasil didaftarkan. Sandi disimpan terenkripsi PBKDF2.",
            entries = entries
        )
    }

    fun updateStudent(student: Student) {
        val resolvedStudent = student.copy(
            classId = resolveClassIdFromName(student.className),
            roomId = resolveRoomIdFromName(student.roomName, student.gender)
        )
        _students.value = _students.value.map { if (it.id == resolvedStudent.id) resolvedStudent else it }
        pocketMoneyRepository.ensureRfidCardForStudent(resolvedStudent)
        addAuditLog(_currentUser.value.name, _currentUser.value.role.title, "STUDENT_UPDATED", "Memperbarui data santri ${resolvedStudent.fullName}")
        persistStudentsToRoom(listOf(resolvedStudent), isSynced = false)
        syncStudentToCloud(resolvedStudent)
        academicDormRepository.reconcilePiketWithActiveStudents(_students.value, syncIfChanged = true)
        triggerAutoSyncSnapshot("Auto-sync pembaruan santri: ${resolvedStudent.fullName}")
    }

    fun updateStudentAndGuardianCredentials(
        studentId: String,
        studentUsername: String,
        studentPassword: String,
        guardianUsername: String,
        guardianPassword: String
    ): OneTimeCredentialReveal? {
        if (!_currentUser.value.role.canManageUserCredentials) return null
        val cleanStUser = studentUsername.trim().lowercase().replace(" ", "")
        val cleanStPass = studentPassword.trim()
        val cleanGrdUser = guardianUsername.trim().lowercase().replace(" ", "")
        val cleanGrdPass = guardianPassword.trim()
        if (cleanStUser.isBlank() || cleanGrdUser.isBlank()) return null

        val existingStudent = _students.value.find { it.id == studentId } ?: return null
        val resolvedStHash = if (cleanStPass.isNotBlank()) normalizeStoredPasswordHash(cleanStPass) else existingStudent.effectiveStudentPassword
        val resolvedGrdHash = if (cleanGrdPass.isNotBlank()) normalizeStoredPasswordHash(cleanGrdPass) else existingStudent.effectiveGuardianPassword
        if (resolvedStHash.isBlank() || resolvedGrdHash.isBlank()) return null

        val nowFormatted = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.forLanguageTag("id-ID")).format(Date())
        val updated = existingStudent.copy(
            studentUsername = cleanStUser,
            studentPassword = resolvedStHash,
            guardianUsername = cleanGrdUser,
            guardianPassword = resolvedGrdHash,
            credentialsCreatedBy = "Super Admin (${_currentUser.value.name})",
            credentialsUpdatedAt = nowFormatted
        )
        _students.value = _students.value.map { st -> if (st.id == studentId) updated else st }
        persistStudentsToRoom(listOf(updated), isSynced = false)

        val guardianProfile = UserProfile(
            id = updated.guardianId.ifBlank { "usr_guardian_${updated.id}" },
            email = "$cleanGrdUser@almustaqim.id",
            name = "${updated.guardianName} (Wali)",
            phone = updated.guardianPhone,
            role = UserRole.GUARDIAN,
            titleOrSubject = "Wali dari ${updated.fullName} (${updated.className})",
            username = cleanGrdUser,
            password = resolvedGrdHash,
            linkedStudentId = updated.id,
            updatedBy = "Super Admin (${_currentUser.value.name})",
            updatedAt = nowFormatted
        )
        val studentProfile = UserProfile(
            id = "usr_student_${updated.id}",
            email = "$cleanStUser@almustaqim.id",
            name = updated.fullName,
            phone = updated.guardianPhone,
            role = UserRole.STUDENT,
            titleOrSubject = "Santri ${updated.className} - ${updated.roomName}",
            username = cleanStUser,
            password = resolvedStHash,
            linkedStudentId = updated.id,
            updatedBy = "Super Admin (${_currentUser.value.name})",
            updatedAt = nowFormatted
        )
        _managedUsers.value = _managedUsers.value.filter { it.id != guardianProfile.id && it.id != studentProfile.id } +
            listOf(guardianProfile, studentProfile)
        syncManagedUserToCloud(guardianProfile)
        syncManagedUserToCloud(studentProfile)

        addAuditLog(
            actor = _currentUser.value.name,
            role = _currentUser.value.role.title,
            actionType = "CREDENTIALS_PROVISIONED_BY_SUPERADMIN",
            description = "Super Admin memperbarui username & hash kredensial Santri '${updated.fullName}' [$cleanStUser] dan Wali '${updated.guardianName}' [$cleanGrdUser]"
        )
        syncStudentToCloud(updated)
        triggerAutoSyncSnapshot("Auto-sync: ${updated.fullName}")

        val revealEntries = buildList {
            if (cleanStPass.isNotBlank() && !isStoredPasswordHashString(cleanStPass)) {
                add(OneTimeCredentialEntry("Santri", updated.fullName, cleanStUser, cleanStPass))
            }
            if (cleanGrdPass.isNotBlank() && !isStoredPasswordHashString(cleanGrdPass)) {
                add(OneTimeCredentialEntry("Wali Santri", updated.guardianName, cleanGrdUser, cleanGrdPass))
            }
        }
        return OneTimeCredentialReveal(
            title = "Kredensial Berhasil Ditetapkan",
            subtitle = "Perubahan kredensial untuk '${updated.fullName}' tersimpan dalam bentuk hash PBKDF2.",
            entries = revealEntries
        )
    }

    fun generateStudentAndGuardianCredentials(
        studentId: String,
        useRandomPin: Boolean = true
    ): OneTimeCredentialReveal? {
        if (!_currentUser.value.role.canManageUserCredentials) return null
        val target = _students.value.find { it.id == studentId } ?: return null
        val slug = target.defaultCredentialSlug
        val stSuffix = ((1000..9999).random()).toString()
        val grdSuffix = ((1000..9999).random()).toString()
        val stUser = "santri.$slug"
        val stPass = if (useRandomPin) "$slug$stSuffix" else "Niswa$stSuffix"
        val grdUser = "wali.$slug"
        val grdPass = "wali$grdSuffix"
        return updateStudentAndGuardianCredentials(studentId, stUser, stPass, grdUser, grdPass)
    }

    fun resetStudentAndGuardianCredentialsToDefault(studentId: String): OneTimeCredentialReveal? {
        if (!_currentUser.value.role.canManageUserCredentials) return null
        val target = _students.value.find { it.id == studentId } ?: return null
        val slug = target.defaultCredentialSlug
        val stUser = "santri.$slug"
        val stPass = "Niswa${(1000..9999).random()}"
        val grdUser = "wali.$slug"
        val grdPass = "Wali${(1000..9999).random()}"
        val reveal = updateStudentAndGuardianCredentials(studentId, stUser, stPass, grdUser, grdPass)
        if (reveal != null) {
            addAuditLog(
                actor = _currentUser.value.name,
                role = _currentUser.value.role.title,
                actionType = "CREDENTIALS_RESET_TEMPORARY",
                description = "Super Admin mereset sandi Santri '${target.fullName}' dan Wali '${target.guardianName}' ke sandi sementara baru ($stUser / $grdUser)"
            )
            return reveal.copy(
                title = "Sandi Sementara Reset Akun (Tampil Sekali)",
                subtitle = "Catat atau salin sandi sementara untuk '${target.fullName}' & Wali sekarang. Sandi tidak disimpan di database."
            )
        }
        return null
    }

    fun batchGenerateOrResetAllStudentCredentials(useRandomPin: Boolean): OneTimeCredentialReveal? {
        if (!_currentUser.value.role.canManageUserCredentials) return null
        if (_students.value.isEmpty()) return null
        val nowFormatted = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.forLanguageTag("id-ID")).format(Date())
        val updatedManagedProfiles = mutableListOf<UserProfile>()
        val updatedProfileIds = mutableSetOf<String>()
        val revealEntries = mutableListOf<OneTimeCredentialEntry>()

        val updatedList = _students.value.map { st ->
            val slug = st.defaultCredentialSlug
            val stSuffix = ((1000..9999).random()).toString()
            val grdSuffix = ((1000..9999).random()).toString()
            val stUser = "santri.$slug"
            val tempStPass = if (useRandomPin) "$slug$stSuffix" else "Niswa$stSuffix"
            val grdUser = "wali.$slug"
            val tempGrdPass = if (useRandomPin) "wali$grdSuffix" else "Wali$grdSuffix"
            val hashedStPass = hashPassword(tempStPass)
            val hashedGrdPass = hashPassword(tempGrdPass)

            revealEntries.add(OneTimeCredentialEntry("Santri", st.fullName, stUser, tempStPass))
            revealEntries.add(OneTimeCredentialEntry("Wali Santri", st.guardianName, grdUser, tempGrdPass))

            val updatedSt = st.copy(
                studentUsername = stUser,
                studentPassword = hashedStPass,
                guardianUsername = grdUser,
                guardianPassword = hashedGrdPass,
                credentialsCreatedBy = "Super Admin (${_currentUser.value.name})",
                credentialsUpdatedAt = nowFormatted
            )

            val guardianId = updatedSt.guardianId.ifBlank { "usr_guardian_${updatedSt.id}" }
            val studentUserId = "usr_student_${updatedSt.id}"
            val guardianProfile = UserProfile(
                id = guardianId,
                email = "$grdUser@almustaqim.id",
                name = "${updatedSt.guardianName} (Wali)",
                phone = updatedSt.guardianPhone,
                role = UserRole.GUARDIAN,
                titleOrSubject = "Wali dari ${updatedSt.fullName} (${updatedSt.className})",
                username = grdUser,
                password = hashedGrdPass,
                linkedStudentId = updatedSt.id,
                updatedBy = "Super Admin (${_currentUser.value.name})",
                updatedAt = nowFormatted
            )
            val studentProfile = UserProfile(
                id = studentUserId,
                email = "$stUser@almustaqim.id",
                name = updatedSt.fullName,
                phone = updatedSt.guardianPhone,
                role = UserRole.STUDENT,
                titleOrSubject = "Santri ${updatedSt.className} - ${updatedSt.roomName}",
                username = stUser,
                password = hashedStPass,
                linkedStudentId = updatedSt.id,
                updatedBy = "Super Admin (${_currentUser.value.name})",
                updatedAt = nowFormatted
            )
            updatedProfileIds.add(guardianId)
            updatedProfileIds.add(studentUserId)
            updatedManagedProfiles.add(guardianProfile)
            updatedManagedProfiles.add(studentProfile)

            updatedSt
        }
        val count = updatedList.size
        _students.value = updatedList
        persistStudentsToRoom(updatedList, isSynced = false)
        _managedUsers.value = _managedUsers.value.filterNot { it.id in updatedProfileIds } + updatedManagedProfiles
        updatedList.forEach { syncStudentToCloud(it) }
        updatedManagedProfiles.forEach { syncManagedUserToCloud(it) }

        val actionLabel = if (useRandomPin) "Generate Ulang" else "Reset Sandi Sementara"
        addAuditLog(
            actor = _currentUser.value.name,
            role = _currentUser.value.role.title,
            actionType = if (useRandomPin) "BATCH_GENERATE_CREDENTIALS" else "BATCH_RESET_CREDENTIALS",
            description = "Super Admin melakukan $actionLabel untuk $count pasang akun Santri & Wali Santri."
        )
        triggerAutoSyncSnapshot("Auto-sync $actionLabel ($count pasang akun Santri & Wali)")
        return OneTimeCredentialReveal(
            title = "Kredensial Sementara Massal ($count Santri)",
            subtitle = "Salin atau catat daftar sandi sementara berikut sebelum menutup dialog. Hanya hash PBKDF2 yang disimpan.",
            entries = revealEntries
        )
    }

    fun updateManagedUserRoleAndCredentials(
        userId: String,
        newRole: UserRole,
        newTitle: String,
        newUsername: String,
        newPassword: String,
        isActive: Boolean
    ): OneTimeCredentialReveal? {
        if (!_currentUser.value.role.canManageUserCredentials) return null
        val cleanUser = newUsername.trim().lowercase().replace(" ", "")
        val cleanPass = newPassword.trim()
        if (cleanUser.isBlank()) return null

        val existingUser = _managedUsers.value.find { it.id == userId } ?: return null
        val resolvedHash = if (cleanPass.isNotBlank()) normalizeStoredPasswordHash(cleanPass) else existingUser.password.trim()
        if (resolvedHash.isBlank()) return null

        val nowFormatted = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.forLanguageTag("id-ID")).format(Date())
        val updated = existingUser.copy(
            role = newRole,
            titleOrSubject = newTitle.trim().ifBlank { newRole.description },
            username = cleanUser,
            password = resolvedHash,
            isActive = isActive,
            updatedBy = "Super Admin (${_currentUser.value.name})",
            updatedAt = nowFormatted
        )
        _managedUsers.value = _managedUsers.value.map { u -> if (u.id == userId) updated else u }
        if (_currentUser.value.id == updated.id) {
            _currentUser.value = updated
        }
        addAuditLog(
            actor = _currentUser.value.name,
            role = _currentUser.value.role.title,
            actionType = "USER_ROLE_AND_CREDENTIALS_UPDATED",
            description = "Super Admin memperbarui akun '${updated.name}' -> Role: ${newRole.title}, User: $cleanUser, Status: ${if (isActive) "Aktif" else "Nonaktif"}"
        )
        syncManagedUserToCloud(updated)

        val entries = if (cleanPass.isNotBlank() && !isStoredPasswordHashString(cleanPass)) {
            listOf(OneTimeCredentialEntry(newRole.title, updated.name, cleanUser, cleanPass))
        } else {
            emptyList()
        }
        return OneTimeCredentialReveal(
            title = "Pembaruan Kredensial Staf",
            subtitle = "Akun '${updated.name}' (${newRole.title}) berhasil diperbarui. Sandi disimpan terenkripsi PBKDF2.",
            entries = entries
        )
    }

    fun addManagedUser(
        name: String,
        email: String,
        phone: String,
        role: UserRole,
        titleOrSubject: String,
        username: String,
        password: String
    ): Pair<UserProfile, OneTimeCredentialReveal>? {
        if (!_currentUser.value.role.canManageUserCredentials) return null
        val cleanName = name.trim()
        val cleanUser = username.trim().lowercase().replace(" ", "")
        val cleanPass = password.trim()
        if (cleanName.isBlank() || cleanUser.isBlank() || cleanPass.isBlank()) return null
        val hashedPassword = normalizeStoredPasswordHash(cleanPass)

        val nowFormatted = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.forLanguageTag("id-ID")).format(Date())
        val newUser = UserProfile(
            id = "usr_${System.currentTimeMillis().toString().takeLast(6)}",
            email = email.trim().ifBlank { "$cleanUser@almustaqim.id" },
            name = cleanName,
            phone = phone.trim().ifBlank { "0812-0000-0000" },
            role = role,
            titleOrSubject = titleOrSubject.trim().ifBlank { role.description },
            username = cleanUser,
            password = hashedPassword,
            isActive = true,
            updatedBy = "Super Admin (${_currentUser.value.name})",
            updatedAt = nowFormatted
        )
        _managedUsers.value = listOf(newUser) + _managedUsers.value
        addAuditLog(
            actor = _currentUser.value.name,
            role = _currentUser.value.role.title,
            actionType = "USER_ACCOUNT_CREATED_BY_SUPERADMIN",
            description = "Membuat akun baru '${newUser.name}' dengan Role ${role.title} [User: $cleanUser]"
        )
        syncManagedUserToCloud(newUser)
        val reveal = OneTimeCredentialReveal(
            title = "Kredensial Sementara Akun Baru",
            subtitle = "Akun '${newUser.name}' (${role.title}) berhasil dibuat. Salin sandi sementara sebelum menutup dialog.",
            entries = listOf(OneTimeCredentialEntry(role.title, newUser.name, cleanUser, cleanPass))
        )
        return newUser to reveal
    }

    private fun syncManagedUserToCloud(user: UserProfile) {
        if (!_autoSyncState.value.isAutoSyncEnabled) return
        val hasAuth = runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = getNamedFirestore() ?: return
        val rawPassword = user.effectivePassword.trim()
        val passwordHashToSync = normalizeStoredPasswordHash(rawPassword)
        runCatching {
            db.collection("users").document(user.id).set(
                mapOf(
                    "id" to user.id,
                    "name" to user.name,
                    "email" to user.email,
                    "phone" to user.phone,
                    "role" to user.role.name,
                    "roleTitle" to user.role.title,
                    "titleOrSubject" to (user.titleOrSubject ?: ""),
                    "username" to user.effectiveUsername,
                    "password" to passwordHashToSync,
                    "linkedStudentId" to (user.linkedStudentId ?: ""),
                    "isActive" to user.isActive,
                    "updatedBy" to user.updatedBy,
                    "updatedAt" to user.updatedAt
                ),
                SetOptions.merge()
            )
        }
    }

    fun updateStudentPhoto(
        studentId: String,
        photoUri: String,
        context: Context? = appContext,
        onComplete: ((StudentPhotoUploadOutcome) -> Unit)? = null
    ) {
        if (context != null) appContext = context.applicationContext
        var updatedStudent: Student? = null
        _students.value = _students.value.map { student ->
            if (student.id == studentId) {
                val updated = student.copy(photoUri = photoUri)
                updatedStudent = updated
                updated
            } else {
                student
            }
        }
        val target = updatedStudent ?: run {
            onComplete?.invoke(
                StudentPhotoUploadOutcome(studentId, photoUri, false, false, "Data santri tidak ditemukan.")
            )
            return
        }
        addAuditLog(
            actor = _currentUser.value.name,
            role = _currentUser.value.role.title,
            actionType = "STUDENT_PHOTO_CAPTURED",
            description = "Memperbarui foto profil santri ${target.fullName} (NIS: ${target.nis})"
        )
        val ctx = context?.applicationContext ?: appContext
        val cleanInput = photoUri.trim()

        if (cleanInput.isBlank()) {
            clearPendingOfflinePhoto(ctx, studentId)
            ioScope.launch {
                val isOnline = ctx?.let { com.example.util.NetworkMonitor(it).isCurrentlyConnected() } ?: false
                if (isOnline) {
                    val db = getNamedFirestore(ctx)
                    if (db != null) {
                        runCatching {
                            db.collection("students").document(target.id).set(
                                mapOf("id" to target.id, "photoUri" to "", "updatedAt" to System.currentTimeMillis()),
                                SetOptions.merge()
                            )
                        }
                    }
                    syncStudentToCloud(target)
                }
                onComplete?.invoke(StudentPhotoUploadOutcome(studentId, "", isOnline, false, "Foto profil santri dihapus."))
            }
            return
        }

        _uploadingPhotoStudentIds.value = _uploadingPhotoStudentIds.value + studentId
        ioScope.launch {
            val outcome = try {
                val isAlreadyRemote = cleanInput.startsWith("https://", ignoreCase = true) ||
                    cleanInput.startsWith("http://", ignoreCase = true)
                val isOnline = ctx?.let { com.example.util.NetworkMonitor(it).isCurrentlyConnected() } ?: false

                if (isAlreadyRemote) {
                    clearPendingOfflinePhoto(ctx, studentId)
                    if (isOnline) {
                        val db = getNamedFirestore(ctx)
                        if (db != null) {
                            runCatching {
                                db.collection("students").document(target.id).set(
                                    mapOf(
                                        "id" to target.id,
                                        "nis" to target.nis,
                                        "fullName" to target.fullName,
                                        "photoUri" to cleanInput,
                                        "updatedAt" to System.currentTimeMillis()
                                    ),
                                    SetOptions.merge()
                                )
                            }
                        }
                        syncStudentToCloud(target)
                    }
                    StudentPhotoUploadOutcome(
                        studentId = studentId,
                        finalPhotoUri = cleanInput,
                        syncedToCloud = isOnline,
                        savedOfflineForPendingSync = !isOnline,
                        message = if (isOnline) "Foto ${target.fullName} tersinkron ke Cloud."
                        else "Foto disimpan lokal & akan disinkronkan saat online."
                    )
                } else if (ctx == null || !isOnline) {
                    markPendingOfflinePhoto(ctx, studentId, cleanInput)
                    StudentPhotoUploadOutcome(
                        studentId = studentId,
                        finalPhotoUri = cleanInput,
                        syncedToCloud = false,
                        savedOfflineForPendingSync = true,
                        message = "Offline: foto ${target.fullName} disimpan lokal & akan tersinkron otomatis saat online."
                    )
                } else {
                    val jpegBytes = com.example.ui.components.compressImageUriToJpegBytes(ctx, cleanInput)
                    val remoteDownloadUrl: String? = if (jpegBytes != null && jpegBytes.isNotEmpty()) {
                        withTimeoutOrNull(20_000L) {
                            runCatching {
                                val storageRef = com.google.firebase.storage.FirebaseStorage.getInstance()
                                    .reference
                                    .child("students/$studentId/profile.jpg")
                                val metadata = com.google.firebase.storage.StorageMetadata.Builder()
                                    .setContentType("image/jpeg")
                                    .build()
                                com.google.android.gms.tasks.Tasks.await(storageRef.putBytes(jpegBytes, metadata))
                                com.google.android.gms.tasks.Tasks.await(storageRef.downloadUrl).toString()
                            }.onFailure { err ->
                                Log.w("SimpStorage", "Unggah foto santri $studentId gagal; fallback URI lokal.", err)
                            }.getOrNull()
                        }
                    } else null

                    if (!remoteDownloadUrl.isNullOrBlank()) {
                        val syncedTarget = target.copy(photoUri = remoteDownloadUrl)
                        _students.value = _students.value.map { st -> if (st.id == studentId) syncedTarget else st }
                        clearPendingOfflinePhoto(ctx, studentId)
                        val db = getNamedFirestore(ctx)
                        var firestoreSynced = false
                        if (db != null) {
                            val photoPayload = mapOf(
                                "id" to syncedTarget.id,
                                "nis" to syncedTarget.nis,
                                "fullName" to syncedTarget.fullName,
                                "photoUri" to remoteDownloadUrl,
                                "updatedAt" to System.currentTimeMillis()
                            )
                            firestoreSynced = withTimeoutOrNull(10_000L) {
                                runCatching {
                                    com.google.android.gms.tasks.Tasks.await(
                                        db.collection("students").document(syncedTarget.id).set(photoPayload, SetOptions.merge())
                                    )
                                    true
                                }.getOrDefault(false)
                            } ?: false
                        }
                        syncStudentToCloud(syncedTarget)
                        triggerAutoSyncSnapshot("Auto-sync foto profil santri: ${syncedTarget.fullName}")
                        StudentPhotoUploadOutcome(
                            studentId = studentId,
                            finalPhotoUri = remoteDownloadUrl,
                            syncedToCloud = true,
                            savedOfflineForPendingSync = false,
                            message = if (firestoreSynced) "Foto ${syncedTarget.fullName} berhasil diunggah & tersinkron ke Cloud."
                            else "Foto ${syncedTarget.fullName} diunggah ke Storage & disinkronkan."
                        )
                    } else {
                        markPendingOfflinePhoto(ctx, studentId, cleanInput)
                        StudentPhotoUploadOutcome(
                            studentId = studentId,
                            finalPhotoUri = cleanInput,
                            syncedToCloud = false,
                            savedOfflineForPendingSync = true,
                            message = "Koneksi tidak stabil: foto ${target.fullName} disimpan lokal & akan tersinkron saat online."
                        )
                    }
                }
            } finally {
                _uploadingPhotoStudentIds.value = _uploadingPhotoStudentIds.value - studentId
            }
            onComplete?.invoke(outcome)
        }
    }

    suspend fun syncPendingOfflineStudentPhotos(context: Context? = appContext): Int {
        val ctx = context?.applicationContext ?: appContext ?: return 0
        if (!com.example.util.NetworkMonitor(ctx).isCurrentlyConnected()) return 0
        val prefs = ctx.getSharedPreferences(photoPrefsName, Context.MODE_PRIVATE)
        val pendingEntries = prefs.all.entries.mapNotNull { entry ->
            val uri = entry.value as? String
            if (!uri.isNullOrBlank()) entry.key to uri else null
        }
        if (pendingEntries.isEmpty()) {
            refreshPendingOfflinePhotoIds(ctx)
            return 0
        }
        var syncedCount = 0
        for ((studentId, localUri) in pendingEntries) {
            val target = _students.value.find { it.id == studentId } ?: continue
            val jpegBytes = com.example.ui.components.compressImageUriToJpegBytes(ctx, localUri) ?: continue
            if (jpegBytes.isEmpty()) continue
            val remoteUrl = withTimeoutOrNull(20_000L) {
                runCatching {
                    val storageRef = com.google.firebase.storage.FirebaseStorage.getInstance()
                        .reference
                        .child("students/$studentId/profile.jpg")
                    val metadata = com.google.firebase.storage.StorageMetadata.Builder()
                        .setContentType("image/jpeg")
                        .build()
                    com.google.android.gms.tasks.Tasks.await(storageRef.putBytes(jpegBytes, metadata))
                    com.google.android.gms.tasks.Tasks.await(storageRef.downloadUrl).toString()
                }.getOrNull()
            }
            if (!remoteUrl.isNullOrBlank()) {
                val syncedTarget = target.copy(photoUri = remoteUrl)
                _students.value = _students.value.map { st -> if (st.id == studentId) syncedTarget else st }
                clearPendingOfflinePhoto(ctx, studentId)
                getNamedFirestore(ctx)?.let { db ->
                    runCatching {
                        db.collection("students").document(syncedTarget.id).set(
                            mapOf("id" to syncedTarget.id, "photoUri" to remoteUrl, "updatedAt" to System.currentTimeMillis()),
                            SetOptions.merge()
                        )
                    }
                }
                syncStudentToCloud(syncedTarget)
                syncedCount++
            }
        }
        refreshPendingOfflinePhotoIds(ctx)
        return syncedCount
    }

    // =========================================================================
    // AUDIT LOGS, NOTIFICATIONS, PRAYER TIMES & ANNOUNCEMENTS
    // =========================================================================

    fun addAuditLog(actor: String, role: String, actionType: String, description: String) {
        val log = AuditLog(
            id = UUID.randomUUID().toString(),
            timestamp = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date()),
            actorName = actor,
            actorRole = role,
            actionType = actionType,
            description = description
        )
        _auditLogs.value = listOf(log) + _auditLogs.value
    }

    fun deleteSystemAuditLogsPermanent(logIds: Set<String>): Int {
        if (logIds.isEmpty()) return 0
        val current = _auditLogs.value
        val remaining = current.filterNot { it.id in logIds }
        val removedCount = current.size - remaining.size
        if (removedCount <= 0) return 0

        _auditLogs.value = remaining
        val hasAuth = runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        val db = if (hasAuth) getNamedFirestore(appContext) else null
        logIds.forEach { id -> runCatching { db?.collection("audit_logs")?.document(id)?.delete() } }
        triggerAutoSyncSnapshot("Hapus permanen $removedCount log aktivitas sistem")
        return removedCount
    }

    fun deleteAllSystemAuditLogsPermanent(): Int {
        val current = _auditLogs.value
        if (current.isEmpty()) return 0
        val count = current.size
        val ids = current.map { it.id }
        _auditLogs.value = emptyList()
        val hasAuth = runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        val db = if (hasAuth) getNamedFirestore(appContext) else null
        ids.forEach { id -> runCatching { db?.collection("audit_logs")?.document(id)?.delete() } }
        triggerAutoSyncSnapshot("Hapus permanen seluruh ($count) log aktivitas sistem")
        return count
    }

    fun updateNotificationSettings(
        userId: String,
        lowBalanceEnabled: Boolean,
        minThreshold: Long,
        canteenEnabled: Boolean,
        billingEnabled: Boolean,
        attendanceEnabled: Boolean,
        context: Context,
        onComplete: (Boolean) -> Unit
    ) {
        val updatedProfile = _currentUser.value.copy(
            lowBalanceNotificationEnabled = lowBalanceEnabled,
            minimumBalanceThreshold = minThreshold,
            canteenTxNotificationEnabled = canteenEnabled,
            monthlyBillingNotificationEnabled = billingEnabled,
            dailyAttendanceNotificationEnabled = attendanceEnabled
        )
        _currentUser.value = updatedProfile

        val linkedId = updatedProfile.linkedStudentId
        if (!linkedId.isNullOrBlank()) {
            val currentMap = pocketMoneyRepository._rfidCards.value.toMutableMap()
            val card = currentMap[linkedId]
            if (card != null) {
                currentMap[linkedId] = card.copy(
                    minimumBalanceThreshold = minThreshold,
                    notifyOnLowBalance = lowBalanceEnabled
                )
                pocketMoneyRepository._rfidCards.value = currentMap
            }
        }

        try {
            val db = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
            val updates = mapOf(
                "id" to userId,
                "name" to updatedProfile.name,
                "email" to updatedProfile.email,
                "role" to updatedProfile.role.name,
                "roleTitle" to updatedProfile.role.title,
                "linkedStudentId" to (updatedProfile.linkedStudentId ?: ""),
                "lowBalanceNotificationEnabled" to lowBalanceEnabled,
                "minimumBalanceThreshold" to minThreshold,
                "canteenTxNotificationEnabled" to canteenEnabled,
                "monthlyBillingNotificationEnabled" to billingEnabled,
                "dailyAttendanceNotificationEnabled" to attendanceEnabled,
                "updatedAt" to System.currentTimeMillis()
            )
            db.collection("users").document(userId)
                .set(updates, SetOptions.merge())
                .addOnSuccessListener {
                    addAuditLog(
                        actor = updatedProfile.name,
                        role = updatedProfile.role.title,
                        actionType = "NOTIFICATION_SETTINGS_UPDATED",
                        description = "Memperbarui preferensi notifikasi & threshold saldo (${formatRupiah(minThreshold)}) di Firestore."
                    )
                    onComplete(true)
                }
                .addOnFailureListener {
                    addAuditLog(
                        actor = updatedProfile.name,
                        role = updatedProfile.role.title,
                        actionType = "NOTIFICATION_SETTINGS_LOCAL_SAVED",
                        description = "Gagal memperbarui Firestore, pengaturan disimpan lokal."
                    )
                    onComplete(false)
                }
        } catch (_: Exception) {
            onComplete(false)
        }
    }

    fun syncPrayerTimesToCloud(prayerTimes: List<PrayerTime>) {
        _prayerTimes.value = prayerTimes
        if (!_autoSyncState.value.isAutoSyncEnabled) return
        val hasAuth = runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = getNamedFirestore() ?: return
        val payload = mapOf(
            "prayers" to prayerTimes.map { p ->
                mapOf("id" to p.id, "prayerName" to p.prayerName, "time" to p.time, "isEnabled" to p.isEnabled)
            },
            "updatedBy" to _currentUser.value.name,
            "updatedAt" to System.currentTimeMillis()
        )
        runCatching {
            db.collection("institution_settings").document("prayer_times").set(payload, SetOptions.merge())
        }
    }

    fun syncAnnouncementToCloud(announcement: Announcement) {
        if (!_autoSyncState.value.isAutoSyncEnabled) return
        val hasAuth = runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = getNamedFirestore() ?: return
        val data = mapOf(
            "id" to announcement.id,
            "title" to announcement.title,
            "content" to announcement.content,
            "date" to announcement.date,
            "author" to announcement.author,
            "category" to announcement.category,
            "isImportant" to announcement.isImportant,
            "updatedAt" to System.currentTimeMillis()
        )
        runCatching { db.collection("announcements").document(announcement.id).set(data, SetOptions.merge()) }
    }

    fun fetchAnnouncementsFromFirestore(onComplete: (Boolean) -> Unit = {}) {
        val db = getNamedFirestore() ?: run {
            onComplete(false)
            return
        }
        db.collection("announcements").get().addOnSuccessListener { snapshot ->
            if (snapshot != null && !snapshot.isEmpty) {
                val remoteList = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    if (id in legacyDemoIds) return@mapNotNull null
                    val title = doc.getString("title") ?: return@mapNotNull null
                    Announcement(
                        id = id,
                        title = title,
                        content = doc.getString("content") ?: "",
                        date = doc.getString("date") ?: "",
                        author = doc.getString("author") ?: "Pengasuh Pondok",
                        category = doc.getString("category") ?: "Pengumuman Umum",
                        isImportant = doc.getBoolean("isImportant") ?: false
                    )
                }
                if (remoteList.isNotEmpty()) {
                    val mergedMap = _announcements.value.associateBy { it.id }.toMutableMap()
                    remoteList.forEach { mergedMap[it.id] = it }
                    _announcements.value = mergedMap.values.toList()
                }
                onComplete(true)
            } else {
                _announcements.value.forEach { syncAnnouncementToCloud(it) }
                onComplete(true)
            }
        }.addOnFailureListener { onComplete(false) }
    }

    fun addAnnouncement(
        title: String,
        content: String,
        category: String,
        isImportant: Boolean,
        author: String
    ): Announcement {
        val cleanTitle = title.trim()
        val cleanContent = content.trim()
        val cleanCategory = category.trim().ifBlank { "Pengumuman Umum" }
        val cleanAuthor = author.trim().ifBlank { "Pengurus Pondok" }
        val announcement = Announcement(
            id = "anc_${UUID.randomUUID()}",
            title = cleanTitle,
            content = cleanContent,
            date = currentDateFormatted(),
            author = cleanAuthor,
            category = cleanCategory,
            isImportant = isImportant
        )
        _announcements.value = listOf(announcement) + _announcements.value
        syncAnnouncementToCloud(announcement)
        addAuditLog(
            actor = cleanAuthor,
            role = "Pengurus / Staff",
            actionType = "ANNOUNCEMENT_PUBLISHED",
            description = "Menerbitkan pemberitahuan ($cleanCategory): $cleanTitle"
        )
        triggerAutoSyncSnapshot("Pemberitahuan baru: $cleanTitle")
        return announcement
    }

    fun deleteAnnouncement(announcementId: String, deletedBy: String = "Pengurus"): Boolean {
        val target = _announcements.value.find { it.id == announcementId } ?: return false
        _announcements.value = _announcements.value.filterNot { it.id == announcementId }
        val hasAuth = runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (_autoSyncState.value.isAutoSyncEnabled && hasAuth) {
            runCatching { getNamedFirestore()?.collection("announcements")?.document(announcementId)?.delete() }
        }
        addAuditLog(
            actor = deletedBy,
            role = "Pengurus / Staff",
            actionType = "ANNOUNCEMENT_DELETED",
            description = "Menghapus pemberitahuan: ${target.title}"
        )
        triggerAutoSyncSnapshot("Hapus pemberitahuan: ${target.title}")
        return true
    }

    // =========================================================================
    // SINKRONISASI OTOMATIS DUA ARAH, ROOM PERSISTENCE & BACKUP COORDINATOR
    // =========================================================================

    private fun currentSyncTimeFormatted(): String {
        val formatter = syncTimeFormatter.get()
            ?: SimpleDateFormat("dd MMM yyyy, HH:mm:ss 'WIB'", Locale.forLanguageTag("id-ID"))
        return formatter.format(Date())
    }

    internal fun getNamedFirestore(context: Context? = appContext): FirebaseFirestore? {
        val ctx = context ?: appContext ?: return null
        return try {
            val dbId = ctx.getString(R.string.firestore_database_id)
            FirebaseFirestore.getInstance(dbId)
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun syncUserSessionToFirestore(databaseId: String, user: UserProfile): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val authUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
                if (authUser != null) {
                    val db = FirebaseFirestore.getInstance(databaseId)
                    val userMap = mapOf(
                        "id" to user.id,
                        "uid" to authUser.uid,
                        "name" to user.name,
                        "email" to user.email,
                        "role" to user.role.name,
                        "roleTitle" to user.role.title,
                        "titleOrSubject" to (user.titleOrSubject ?: ""),
                        "username" to user.effectiveUsername,
                        "linkedStudentId" to (user.linkedStudentId ?: ""),
                        "isActive" to user.isActive,
                        "phone" to user.phone,
                        "updatedAt" to user.updatedAt
                    )
                    com.google.android.gms.tasks.Tasks.await(
                        db.collection("users").document(authUser.uid).set(userMap, SetOptions.merge())
                    )
                    if (user.id.isNotBlank() && user.id != authUser.uid) {
                        com.google.android.gms.tasks.Tasks.await(
                            db.collection("users").document(user.id).set(userMap, SetOptions.merge())
                        )
                    }
                    // Best-effort: ask Firebase Auth to mint a fresh ID token. The
                    // syncStorageClaims function may still be converging, so a
                    // later token refresh will pick up role/linkedStudentId claims
                    // if this one races the trigger.
                    runCatching { authUser.getIdToken(true).await() }
                }
                Unit
            }
        }

    private fun purgeLegacyDemoFromFirestore(db: FirebaseFirestore) {
        val hasAuth = runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val collections = listOf(
            "students", "santri", "invoices", "attendance_records", "jamaah_attendance",
            "announcements", "hafalan_records", "discipline_violations", "discipline_achievements", "leave_requests"
        )
        runCatching {
            val batch = db.batch()
            collections.forEach { col ->
                legacyDemoIds.forEach { demoId ->
                    batch.delete(db.collection(col).document(demoId))
                }
            }
            batch.commit()
        }
    }

    internal fun persistStudentsToRoom(
        students: List<Student>,
        context: Context? = appContext,
        isSynced: Boolean = false
    ) {
        if (students.isEmpty()) return
        val ctx = context?.applicationContext ?: appContext ?: return
        val now = System.currentTimeMillis()
        ioScope.launch {
            runCatching {
                val entities = students.map { SantriEntity.fromDomain(it, isSynced = isSynced, updatedAt = now) }
                AppDatabase.getDatabase(ctx).santriDao().insertAll(entities)
                if (!isSynced) {
                    com.example.service.FirestoreTransactionSyncWorker.enqueueImmediateWhenOnline(ctx, "student_tx")
                }
            }.onFailure { e ->
                Log.w("SimpRepository", "Gagal menyimpan cadangan Room santri: ${e.message}")
            }
        }
    }

    private fun markStudentsSyncedInRoom(ids: List<String>, context: Context? = appContext) {
        if (ids.isEmpty()) return
        val ctx = context?.applicationContext ?: appContext ?: return
        ioScope.launch {
            runCatching {
                AppDatabase.getDatabase(ctx).santriDao().markAsSynced(ids)
            }.onFailure { e ->
                Log.w("SimpRepository", "Gagal update is_synced santri di Room: ${e.message}")
            }
        }
    }

    internal fun syncStudentToCloud(student: Student) {
        if (!_autoSyncState.value.isAutoSyncEnabled) return
        val hasAuth = runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = getNamedFirestore() ?: return
        val data = mutableMapOf<String, Any>(
            "id" to student.id,
            "nis" to student.nis,
            "nisn" to student.nisn,
            "fullName" to student.fullName,
            "nickName" to student.nickName,
            "gender" to student.gender.name,
            "birthPlaceDate" to student.birthPlaceDate,
            "address" to student.address,
            "className" to student.className,
            "classId" to student.classId.ifBlank { resolveClassIdFromName(student.className) },
            "groupName" to student.groupName.ifBlank { student.className },
            "roomName" to student.roomName,
            "roomId" to student.roomId.ifBlank { resolveRoomIdFromName(student.roomName, student.gender) },
            "halaqahGroup" to student.halaqahGroup,
            "guardianId" to student.guardianId,
            "guardianName" to student.guardianName,
            "guardianPhone" to student.guardianPhone,
            "guardianRelation" to student.guardianRelation,
            "entryYear" to student.entryYear,
            "status" to student.status,
            "isBoarding" to student.isBoarding,
            "currentJuz" to student.currentJuz,
            "totalHafalanTarget" to student.totalHafalanTarget,
            "studentUsername" to student.effectiveStudentUsername,
            "studentPassword" to normalizeStoredPasswordHash(student.effectiveStudentPassword),
            "guardianUsername" to student.effectiveGuardianUsername,
            "guardianPassword" to normalizeStoredPasswordHash(student.effectiveGuardianPassword),
            "credentialsCreatedBy" to student.credentialsCreatedBy,
            "credentialsUpdatedAt" to student.credentialsUpdatedAt,
            "pocketMoneyBalance" to student.pocketMoney,
            "debtAmount" to student.debtAmount,
            "schoolInfaqAmount" to student.schoolInfaqAmount,
            "updatedAt" to System.currentTimeMillis()
        )
        val trimmedPhoto = student.photoUri.trim()
        if (trimmedPhoto.isBlank() ||
            trimmedPhoto.startsWith("https://", ignoreCase = true) ||
            trimmedPhoto.startsWith("http://", ignoreCase = true)
        ) {
            data["photoUri"] = trimmedPhoto
        }
        runCatching {
            db.collection("students").document(student.id).set(data, SetOptions.merge())
                .addOnSuccessListener { markStudentsSyncedInRoom(listOf(student.id)) }
        }
        runCatching {
            db.collection("pesantren_data")
                .document("al_mustaqim")
                .collection("students")
                .document(student.id)
                .set(data, SetOptions.merge())
        }
    }

    private suspend fun loadCoreTransactionsFromRoom(context: Context) {
        withContext(Dispatchers.IO) {
            runCatching {
                val db = AppDatabase.getDatabase(context.applicationContext)
                val roomTxs = db.pocketMoneyDao().getAllTransactionsSync()
                    .map { it.toDomain() }
                    .filterNot { it.id in legacyDemoIds || it.studentId in legacyDemoIds }
                val roomInvoices = db.invoiceDao().getAllInvoicesSync()
                    .map { it.toDomain() }
                    .filterNot { it.id in legacyDemoIds || it.studentId in legacyDemoIds }
                val roomAttendance = db.attendanceDao().getAllAttendanceSync()
                    .map { it.toDomain() }
                    .filterNot { it.id in legacyDemoIds || it.studentId in legacyDemoIds }

                withContext(Dispatchers.Main.immediate) {
                    if (roomTxs.isNotEmpty()) {
                        val merged = LinkedHashMap<String, PocketMoneyTransaction>()
                        roomTxs.forEach { merged[it.id] = it }
                        pocketMoneyRepository._pocketMoneyTransactions.value.forEach { merged[it.id] = it }
                        pocketMoneyRepository._pocketMoneyTransactions.value = merged.values.sortedWith(
                            compareByDescending<PocketMoneyTransaction> { it.cycleNumber }
                                .thenByDescending { extractPocketMoneySortKey(it) }
                                .thenByDescending { it.id }
                        )
                        pocketMoneyRepository._pocketMoneyTransactions.value.map { it.studentId }.distinct().forEach { stId ->
                            pocketMoneyRepository.reconcileCoveredPendingDebtsIfNeeded(stId, context)
                            pocketMoneyRepository.refreshStudentPocketMoneyAndDebtState(stId)
                        }
                    }
                    if (roomInvoices.isNotEmpty()) {
                        val merged = LinkedHashMap<String, Invoice>()
                        roomInvoices.forEach { merged[it.id] = it }
                        billingFinanceRepository._invoices.value.forEach { merged[it.id] = it }
                        billingFinanceRepository._invoices.value = merged.values.toList()
                    }
                    if (roomAttendance.isNotEmpty()) {
                        attendanceDisciplineRepository._attendanceRecords.value =
                            attendanceDisciplineRepository.mergeAttendanceRecordsSafely(
                                baseRecords = roomAttendance,
                                incomingRecords = attendanceDisciplineRepository._attendanceRecords.value,
                                preferIncoming = true
                            )
                        val updatedPermanent = attendanceDisciplineRepository._permanentAttendanceStatuses.value.toMutableMap()
                        roomAttendance.forEach { rec ->
                            if (!attendanceDisciplineRepository.isAutoFillNote(rec.notes)) {
                                val k = attendanceDisciplineRepository.permanentAttendanceStatusKey(rec.studentId, rec.sessionName)
                                if (k !in updatedPermanent) updatedPermanent[k] = rec.status
                            }
                        }
                        attendanceDisciplineRepository._permanentAttendanceStatuses.value = updatedPermanent
                    }
                }
            }.onFailure { e ->
                Log.w("SimpRepository", "Gagal memuat cadangan offline dari Room: ${e.message}")
            }
        }
    }

    fun initializeContext(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        ioScope.launch {
            try {
                runCatching { attendanceDisciplineRepository.loadPermanentAttendanceFromLocal(ctx) }
                runCatching { _prayerTimes.value = com.example.service.PrayerTimeScheduler.getPrayerTimes(ctx) }
                runCatching { refreshPendingOfflinePhotoIds(ctx) }
                runCatching { loadCoreTransactionsFromRoom(ctx) }
                runCatching { billingFinanceRepository.loadTariffFromRoom(ctx) }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w("SimpRepository", "initializeContext error handled safely: ${e.message}")
            }
        }
    }

    fun startAutoSync(context: Context? = null) {
        context?.applicationContext?.let { appContext = it }
        startUniversalAutoSaveAndSyncObserver()
        if (!hasStartedAutoSync.compareAndSet(false, true)) return

        ioScope.launch {
            try {
                appContext?.let { ctx ->
                    runCatching { loadFirestoreAccountPrefs(ctx) }
                    runCatching {
                        withExternalRestoreGuard {
                            _prayerTimes.value = com.example.service.PrayerTimeScheduler.getPrayerTimes(ctx)
                        }
                    }
                    // Pantau jumlah transaksi Room & DapurSantri yang belum tersinkron ke Firestore
                    ioScope.launch {
                        runCatching {
                            getOrCreateFirestoreSimpRepo(ctx)
                                ?.observePendingOfflineSyncSummary()
                                ?.collect { summary ->
                                    _pendingOfflineSyncSummary.value = summary
                                }
                        }
                    }
                    // Pantau status jaringan real-time & lakukan auto-flush saat kembali online
                    ioScope.launch {
                        try {
                            val monitor = com.example.util.NetworkMonitor(ctx)
                            _isDeviceOnline.value = monitor.isCurrentlyConnected()
                            var wasOnline = _isDeviceOnline.value
                            monitor.isOnlineFlow.collect { isNowOnline ->
                                _isDeviceOnline.value = isNowOnline
                                if (!wasOnline && isNowOnline && _pendingOfflineSyncSummary.value.totalCount > 0) {
                                    performFullSync("Sinkronisasi otomatis saat kembali online", ctx)
                                }
                                wasOnline = isNowOnline
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (t: Throwable) {
                            Log.w("SimpRepository", "NetworkMonitor observer stopped safely: ${t.message}")
                        }
                    }
                }

                if (hasBootstrappedPersistence.compareAndSet(false, true)) {
                    appContext?.let { ctx ->
                        runCatching {
                            withExternalRestoreGuard {
                                loadCoreTransactionsFromRoom(ctx)
                                billingFinanceRepository.loadTariffFromRoom(ctx)
                            }
                        }
                        try {
                            val backupManager = getOrCreateBackupManager(ctx)
                            val savedSnapshot = backupManager.loadLatestAutoSyncSnapshot()
                            if (savedSnapshot != null) {
                                withContext(Dispatchers.Main.immediate) {
                                    withExternalRestoreGuard {
                                        restoreFromBackup(savedSnapshot, logRestore = false)
                                    }
                                }
                            }
                            val currentSnapshot = getFullDatabaseSnapshot()
                            lastPersistedSnapshotSignature = backupManager.toJson(currentSnapshot.copy(timestamp = 0L)).hashCode()
                        } catch (_: Throwable) {
                        }
                    }
                }

                val db = getNamedFirestore(appContext)
                if (db != null) {
                    try {
                        val settings = com.google.firebase.firestore.FirebaseFirestoreSettings.Builder()
                            .setLocalCacheSettings(com.google.firebase.firestore.PersistentCacheSettings.newBuilder().build())
                            .build()
                        db.firestoreSettings = settings
                    } catch (_: Throwable) {
                    }
                    purgeLegacyDemoFromFirestore(db)
                }

                _autoSyncState.value = _autoSyncState.value.copy(isAutoSyncEnabled = true)

                if (!authStateListenerRegistered) {
                    authStateListenerRegistered = true
                    runCatching {
                        com.google.firebase.auth.FirebaseAuth.getInstance().addAuthStateListener { auth ->
                            runCatching {
                                val firebaseUser = auth.currentUser
                                val current = _autoSyncState.value
                                val canonicalEmail = UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL
                                val canonicalCluster = UnifiedCloudConfig.CANONICAL_SYNC_CLUSTER_CODE
                                if (firebaseUser != null) {
                                    appContext?.getSharedPreferences("niswa_firestore_account_prefs", Context.MODE_PRIVATE)
                                        ?.edit()
                                        ?.putString("account_email", canonicalEmail)
                                        ?.putString("cluster_code", canonicalCluster)
                                        ?.putBoolean("is_configured", true)
                                        ?.putBoolean("is_cloud_account_locked", true)
                                        ?.apply()
                                }
                                _autoSyncState.value = current.copy(
                                    isAutoSyncEnabled = true,
                                    isFirebaseAuthConnected = firebaseUser != null,
                                    isFirestoreAccountConfigured = true,
                                    firestoreAccountEmail = canonicalEmail,
                                    syncClusterCode = canonicalCluster
                                )
                                if (firebaseUser != null) {
                                    registerCurrentDeviceToCloud()
                                    attachRealtimeFirestoreListeners()
                                    performFullSync("Akun Google Cloud Firestore ($canonicalEmail) terkunci & sinkronisasi otomatis aktif", appContext)
                                } else {
                                    refreshAutoSyncMetrics("Akun Cloud ($canonicalEmail) siap • Auto-simpan lokal aktif")
                                }
                            }.onFailure { err ->
                                Log.w("SimpRepository", "AuthStateListener callback handled safely: ${err.message}")
                            }
                        }
                    }
                }

                runCatching { attendanceDisciplineRepository.checkAndAutoFillOverdueAttendance() }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.w("SimpRepository", "startAutoSync error handled safely: ${t.message}")
            }
        }
    }

    private fun resolveStableDeviceId(context: Context? = appContext, fallbackName: String = "android_device"): String {
        val prefs = context?.getSharedPreferences("niswa_firestore_account_prefs", Context.MODE_PRIVATE)
        val existing = prefs?.getString("stable_device_id", null)?.takeIf { it.isNotBlank() }
        if (existing != null) return existing

        val manufacturer = android.os.Build.MANUFACTURER ?: "android"
        val model = android.os.Build.MODEL ?: fallbackName
        val fingerprint = "$manufacturer|$model|${UnifiedCloudConfig.CANONICAL_SYNC_CLUSTER_CODE}"
        val generated = "dev_${fingerprint.hashCode().toUInt()}"
        prefs?.edit()?.putString("stable_device_id", generated)?.apply()
        return generated
    }

    private fun loadFirestoreAccountPrefs(context: Context) {
        val prefs = context.getSharedPreferences("niswa_firestore_account_prefs", Context.MODE_PRIVATE)
        val firebaseUser = runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser }.getOrNull()
        val canonicalEmail = UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL
        val canonicalCluster = UnifiedCloudConfig.CANONICAL_SYNC_CLUSTER_CODE
        val savedLabel = prefs.getString("account_label", null)
            ?.takeIf { it.isNotBlank() }
            ?: UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_LABEL
        val defaultManufacturer = android.os.Build.MANUFACTURER?.replaceFirstChar { it.uppercase() } ?: "Android"
        val defaultModel = android.os.Build.MODEL ?: "Smartphone"
        val defaultDeviceName = if (defaultModel.startsWith(defaultManufacturer, ignoreCase = true)) {
            defaultModel
        } else {
            "$defaultManufacturer $defaultModel"
        }
        val savedDeviceName = prefs.getString("device_name", null)?.takeIf { it.isNotBlank() } ?: defaultDeviceName
        val stableDeviceId = resolveStableDeviceId(context, savedDeviceName)
        val dbId = runCatching { context.getString(R.string.firestore_database_id) }
            .getOrDefault(UnifiedCloudConfig.CANONICAL_FIRESTORE_DATABASE_ID)

        prefs.edit()
            .putString("account_email", canonicalEmail)
            .putString("cluster_code", canonicalCluster)
            .putString("stable_device_id", stableDeviceId)
            .putBoolean("is_configured", true)
            .putBoolean("is_cloud_account_locked", true)
            .apply()

        val localDeviceEntry = ConnectedSyncDevice(
            deviceId = stableDeviceId,
            deviceName = savedDeviceName,
            accountEmail = canonicalEmail,
            userRole = _currentUser.value.role.title,
            lastSyncedAt = currentSyncTimeFormatted()
        )
        val existingDevices = _autoSyncState.value.connectedDevices
        val mergedDevices = listOf(localDeviceEntry) + existingDevices.filterNot { it.deviceId == localDeviceEntry.deviceId }

        _autoSyncState.value = _autoSyncState.value.copy(
            isAutoSyncEnabled = true,
            isFirestoreAccountConfigured = true,
            isFirebaseAuthConnected = firebaseUser != null,
            firestoreAccountEmail = canonicalEmail,
            firestoreAccountLabel = savedLabel,
            firestoreProjectId = UnifiedCloudConfig.CANONICAL_FIRESTORE_PROJECT_ID,
            firestoreDatabaseId = dbId,
            syncClusterCode = canonicalCluster,
            currentDeviceName = savedDeviceName,
            connectedDevices = mergedDevices
        )
    }

    fun saveFirestoreAccountConfig(
        email: String,
        label: String,
        deviceName: String,
        clusterCode: String,
        context: Context? = appContext
    ) {
        val ctx = context ?: appContext
        val prefs = ctx?.getSharedPreferences("niswa_firestore_account_prefs", Context.MODE_PRIVATE)
        val firebaseUser = runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser }.getOrNull()
        // Selalu kunci ke SATU Akun Cloud & SATU Cluster Sync resmi untuk seluruh role
        val cleanEmail = UnifiedCloudConfig.resolveCanonicalCloudAccountEmail(email)
        val cleanLabel = label.trim().ifBlank { UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_LABEL }
        val cleanDevice = deviceName.trim().ifBlank { "HP Pengurus PP Al-Mustaqim" }
        val cleanCluster = UnifiedCloudConfig.resolveCanonicalSyncClusterCode(clusterCode)
        val stableDeviceId = resolveStableDeviceId(ctx, cleanDevice)
        val dbId = ctx?.let { c ->
            runCatching { c.getString(R.string.firestore_database_id) }.getOrNull()
        }?.takeIf { it.isNotBlank() } ?: UnifiedCloudConfig.CANONICAL_FIRESTORE_DATABASE_ID

        prefs?.edit()
            ?.putString("account_email", cleanEmail)
            ?.putString("account_label", cleanLabel)
            ?.putString("device_name", cleanDevice)
            ?.putString("cluster_code", cleanCluster)
            ?.putString("stable_device_id", stableDeviceId)
            ?.putBoolean("is_configured", true)
            ?.putBoolean("is_cloud_account_locked", true)
            ?.apply()

        val devEntry = ConnectedSyncDevice(
            deviceId = stableDeviceId,
            deviceName = cleanDevice,
            accountEmail = cleanEmail,
            userRole = _currentUser.value.role.title,
            lastSyncedAt = currentSyncTimeFormatted()
        )
        val updatedDevices = listOf(devEntry) + _autoSyncState.value.connectedDevices.filterNot { it.deviceId == devEntry.deviceId }

        _autoSyncState.value = _autoSyncState.value.copy(
            isAutoSyncEnabled = true,
            isFirestoreAccountConfigured = true,
            isFirebaseAuthConnected = firebaseUser != null,
            firestoreAccountEmail = cleanEmail,
            firestoreAccountLabel = cleanLabel,
            firestoreProjectId = UnifiedCloudConfig.CANONICAL_FIRESTORE_PROJECT_ID,
            firestoreDatabaseId = dbId,
            currentDeviceName = cleanDevice,
            syncClusterCode = cleanCluster,
            connectedDevices = updatedDevices
        )

        addAuditLog(
            actor = _currentUser.value.name,
            role = _currentUser.value.role.title,
            actionType = "FIRESTORE_ACCOUNT_LINKED",
            description = "Menautkan & mengunci permanen Akun Cloud Firestore tunggal ($cleanEmail) pada perangkat '$cleanDevice' (Cluster: $cleanCluster) untuk seluruh peran."
        )

        registerCurrentDeviceToCloud()
        attachRealtimeFirestoreListeners()
        performFullSync("Sinkronisasi otomatis terkunci pada database tunggal $cleanEmail", ctx)
    }

    fun disconnectFirestoreAccount(context: Context? = appContext) {
        val hasAuth = runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        _autoSyncState.value = _autoSyncState.value.copy(
            isAutoSyncEnabled = true,
            isFirebaseAuthConnected = hasAuth,
            firestoreAccountEmail = UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL,
            syncClusterCode = UnifiedCloudConfig.CANONICAL_SYNC_CLUSTER_CODE,
            status = if (hasAuth) AutoSyncStatus.SYNCED else AutoSyncStatus.ACCOUNT_CONFIGURED_PENDING_AUTH,
            lastSyncSummary = "Akun Cloud tunggal terkunci permanen • Auto-simpan & sync tetap aktif"
        )
    }

    private fun registerCurrentDeviceToCloud() {
        val hasAuth = runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = getNamedFirestore() ?: return
        val state = _autoSyncState.value
        val deviceId = resolveStableDeviceId(appContext, state.currentDeviceName)
        val data = mapOf(
            "deviceId" to deviceId,
            "deviceName" to state.currentDeviceName,
            "accountEmail" to UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL,
            "accountLabel" to state.firestoreAccountLabel,
            "syncClusterCode" to UnifiedCloudConfig.CANONICAL_SYNC_CLUSTER_CODE,
            "userRole" to _currentUser.value.role.title,
            "userName" to _currentUser.value.name,
            "lastSyncedAt" to currentSyncTimeFormatted(),
            "updatedAt" to System.currentTimeMillis()
        )
        runCatching { db.collection("sync_devices").document(deviceId).set(data, SetOptions.merge()) }
    }

    fun setAutoSyncEnabled(enabled: Boolean, context: Context? = appContext) {
        if (context != null) appContext = context.applicationContext
        _autoSyncState.value = _autoSyncState.value.copy(
            isAutoSyncEnabled = true,
            status = AutoSyncStatus.REALTIME_ACTIVE,
            lastSyncSummary = "Auto-simpan & sinkronisasi otomatis selalu aktif"
        )
        attachRealtimeFirestoreListeners()
        performFullSync("Sinkronisasi otomatis selalu aktif", appContext)
    }

    private fun detachRealtimeFirestoreListeners() {
        activeListeners.forEach { runCatching { it.remove() } }
        activeListeners.clear()
    }

    private fun attachRealtimeFirestoreListeners() {
        detachRealtimeFirestoreListeners()
        if (!_autoSyncState.value.isAutoSyncEnabled) return
        val currentUserAuth = runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser }.getOrNull()
        if (currentUserAuth == null) return
        val db = getNamedFirestore() ?: return
        val activeUser = _currentUser.value
        val isPersonalScope = isPersonalScopeFirestoreQuery()
        val linkedStudentId = activeUser.linkedStudentId?.takeIf { it.isNotBlank() }
        if (!isPersonalScope) {
            purgeLegacyDemoFromFirestore(db)
        }

        // Core Listener #1: Students (scoped to linkedStudentId for Guardian/Student to match Firestore rules)
        val studentsQuery = if (isPersonalScope) {
            linkedStudentId?.let { db.collection("students").whereEqualTo("id", it) }
        } else {
            db.collection("students")
        }
        studentsQuery?.addSnapshotListener(firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                reportCloudPendingWrites(snapshot.metadata.hasPendingWrites())
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val remoteStudents = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    if (id in legacyDemoIds) return@mapNotNull null
                    val fullName = doc.getString("fullName") ?: return@mapNotNull null
                    val genderStr = doc.getString("gender") ?: "PUTRA"
                    val gender = if (genderStr.equals("PUTRI", ignoreCase = true) || genderStr.contains("Putri", ignoreCase = true)) {
                        Gender.PUTRI
                    } else {
                        Gender.PUTRA
                    }
                    val parsedClassName = doc.getString("className") ?: "Kelas 1 Ula"
                    val parsedRoomName = doc.getString("roomName") ?: "Asrama Al-Mustaqim"
                    Student(
                        id = id,
                        nis = doc.getString("nis") ?: "-",
                        nisn = doc.getString("nisn") ?: "-",
                        fullName = fullName,
                        nickName = doc.getString("nickName") ?: fullName.substringBefore(" "),
                        gender = gender,
                        birthPlaceDate = doc.getString("birthPlaceDate") ?: "-",
                        address = doc.getString("address") ?: "-",
                        className = parsedClassName,
                        classId = doc.getString("classId")?.takeIf { it.isNotBlank() } ?: resolveClassIdFromName(parsedClassName),
                        groupName = doc.getString("groupName")?.takeIf { it.isNotBlank() } ?: parsedClassName,
                        roomName = parsedRoomName,
                        roomId = doc.getString("roomId")?.takeIf { it.isNotBlank() } ?: resolveRoomIdFromName(parsedRoomName, gender),
                        halaqahGroup = doc.getString("halaqahGroup") ?: "Halaqah Tahfidz",
                        guardianId = doc.getString("guardianId") ?: "usr_guardian",
                        guardianName = doc.getString("guardianName") ?: "-",
                        guardianPhone = doc.getString("guardianPhone") ?: "-",
                        guardianRelation = doc.getString("guardianRelation") ?: "Wali",
                        entryYear = doc.getString("entryYear") ?: "2026",
                        status = doc.getString("status") ?: "Aktif",
                        isBoarding = doc.getBoolean("isBoarding") ?: true,
                        currentJuz = doc.getDouble("currentJuz") ?: 0.0,
                        totalHafalanTarget = (doc.getLong("totalHafalanTarget") ?: 30L).toInt(),
                        photoUri = doc.getString("photoUri") ?: "",
                        studentUsername = doc.getString("studentUsername") ?: "",
                        studentPassword = doc.getString("studentPassword") ?: "",
                        guardianUsername = doc.getString("guardianUsername") ?: "",
                        guardianPassword = doc.getString("guardianPassword") ?: "",
                        credentialsCreatedBy = doc.getString("credentialsCreatedBy") ?: "Super Admin (Ust. WIDODO)",
                        credentialsUpdatedAt = doc.getString("credentialsUpdatedAt") ?: currentDateFormatted(),
                        pocketMoney = doc.getLong("pocketMoneyBalance") ?: doc.getLong("pocketMoney") ?: 0L,
                        debtAmount = doc.getLong("debtAmount") ?: 0L,
                        schoolInfaqAmount = doc.getLong("schoolInfaqAmount")?.takeIf { it > 0L } ?: 100_000L
                    )
                }
                if (remoteStudents.isNotEmpty() || isAuthoritative) {
                    ioScope.launch {
                        val unsyncedStudentIds = appContext?.let { ctx ->
                            runCatching {
                                AppDatabase.getDatabase(ctx).santriDao().getUnsyncedSantri().map { it.id }.toSet()
                            }.onFailure { err ->
                                Log.w("SimpRepository", "Gagal membaca antrean unsynced santri lokal", err)
                            }.getOrDefault(emptySet())
                        } ?: emptySet()
                        _students.value = reconcileCollectionSnapshot(
                            localItems = _students.value,
                            remoteItems = remoteStudents,
                            unsyncedLocalIds = unsyncedStudentIds,
                            isAuthoritativeFullSnapshot = !isPersonalScope && isAuthoritative,
                            idSelector = { it.id },
                            mergeExisting = { existing, remote ->
                                val resolvedPhoto = if (remote.photoUri.isNotBlank()) remote.photoUri else (existing?.photoUri ?: "")
                                val resolvedStUser = if (remote.studentUsername.isNotBlank()) remote.studentUsername
                                else (existing?.effectiveStudentUsername ?: remote.effectiveStudentUsername)
                                val resolvedStPass = when {
                                    remote.studentPassword.isBlank() -> existing?.effectiveStudentPassword ?: ""
                                    else -> normalizeStoredPasswordHash(remote.studentPassword)
                                }
                                val resolvedGrdUser = if (remote.guardianUsername.isNotBlank()) remote.guardianUsername
                                else (existing?.effectiveGuardianUsername ?: remote.effectiveGuardianUsername)
                                val resolvedGrdPass = when {
                                    remote.guardianPassword.isBlank() -> existing?.effectiveGuardianPassword ?: ""
                                    else -> normalizeStoredPasswordHash(remote.guardianPassword)
                                }
                                val hasSyncedTxs = pocketMoneyRepository._pocketMoneyTransactions.value.any { it.studentId == remote.id }
                                val resolvedPocketMoney = if (hasSyncedTxs) pocketMoneyRepository.getStudentBalance(remote.id) else remote.pocketMoney
                                val resolvedDebt = if (hasSyncedTxs) pocketMoneyRepository.getStudentDebt(remote.id) else remote.debtAmount
                                remote.copy(
                                    photoUri = resolvedPhoto,
                                    studentUsername = resolvedStUser,
                                    studentPassword = resolvedStPass,
                                    guardianUsername = resolvedGrdUser,
                                    guardianPassword = resolvedGrdPass,
                                    pocketMoney = resolvedPocketMoney,
                                    debtAmount = resolvedDebt
                                )
                            }
                        )
                        academicDormRepository.reconcilePiketWithActiveStudents(_students.value, syncIfChanged = false)
                        getOrCreateFirestoreSimpRepo(appContext)?.reconcileRemoteStudentsToRoom(
                            remoteStudents = remoteStudents,
                            pruneDeletedSynced = !isPersonalScope && isAuthoritative
                        )
                        pocketMoneyRepository.ensureRfidCardsForAllStudents(_students.value)
                        refreshAutoSyncMetrics("Sinkronisasi real-time data santri dari Cloud (${_students.value.size} santri)")
                    }
                }
            } catch (e: Exception) {
                Log.w("SimpRepository", "Gagal memproses snapshot koleksi santri", e)
            }
        }?.let { activeListeners.add(it) }

        // Core Listener #4: Announcements
        val announcementsReg = db.collection("announcements").addSnapshotListener(firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                reportCloudPendingWrites(snapshot.metadata.hasPendingWrites())
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val remoteAnnouncements = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    if (id in legacyDemoIds) return@mapNotNull null
                    val title = doc.getString("title") ?: return@mapNotNull null
                    Announcement(
                        id = id,
                        title = title,
                        content = doc.getString("content") ?: "",
                        date = doc.getString("date") ?: "",
                        author = doc.getString("author") ?: "Pengasuh Pondok",
                        category = doc.getString("category") ?: "Pengumuman Umum",
                        isImportant = doc.getBoolean("isImportant") ?: false
                    )
                }
                if (remoteAnnouncements.isNotEmpty() || isAuthoritative) {
                    _announcements.value = reconcileCollectionSnapshot(
                        localItems = _announcements.value,
                        remoteItems = remoteAnnouncements,
                        isAuthoritativeFullSnapshot = isAuthoritative,
                        idSelector = { it.id }
                    )
                    refreshAutoSyncMetrics("Sinkronisasi real-time pengumuman dari Cloud (${_announcements.value.size} data)")
                }
            } catch (e: Exception) {
                Log.w("SimpRepository", "Gagal memproses snapshot pengumuman", e)
            }
        }
        activeListeners.add(announcementsReg)

        // Core Listener #10: Connected Phones & Unified Full Snapshot (Staff/Admin/Treasurer only)
        if (!isPersonalScope) {
        val devicesReg = db.collection("sync_devices").addSnapshotListener(firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null || snapshot.isEmpty) return@addSnapshotListener
            try {
                val fullSnapshotDoc = snapshot.documents.find { it.id == "cluster_full_snapshot" }
                val snapshotJson = fullSnapshotDoc?.getString("backupJson")
                val snapshotUpdatedAt = fullSnapshotDoc?.getLong("updatedAt") ?: 0L
                val snapshotSourceDevice = fullSnapshotDoc?.getString("sourceDeviceName") ?: ""
                val snapshotSourceDeviceId = fullSnapshotDoc?.getString("sourceDeviceId") ?: ""
                val myDeviceId = resolveStableDeviceId(appContext, _autoSyncState.value.currentDeviceName)
                val isFromSameDevice = (snapshotSourceDeviceId.isNotBlank() && snapshotSourceDeviceId == myDeviceId) ||
                    (snapshotSourceDeviceId.isBlank() && snapshotSourceDevice == _autoSyncState.value.currentDeviceName)
                if (!snapshotJson.isNullOrBlank() &&
                    !isFromSameDevice &&
                    shouldApplyLatestFullSnapshot(snapshotUpdatedAt, lastAppliedFullSnapshotUpdatedAt)
                ) {
                    appContext?.let { ctx ->
                        val backupManager = getOrCreateBackupManager(ctx)
                        val parsed = backupManager.fromJson(snapshotJson)
                        if (parsed != null) {
                            lastAppliedFullSnapshotUpdatedAt = maxOf(
                                lastAppliedFullSnapshotUpdatedAt,
                                snapshotUpdatedAt.takeIf { it > 0L } ?: parsed.timestamp
                            )
                            withExternalRestoreGuard { restoreFromBackup(parsed, logRestore = false) }
                            ioScope.launch { runCatching { backupManager.saveAutoSyncSnapshotJson(snapshotJson) } }
                        }
                    }
                }
                val remoteDevices = snapshot.documents.mapNotNull { doc ->
                    if (doc.id == "cluster_full_snapshot") return@mapNotNull null
                    val devId = doc.getString("deviceId") ?: doc.id
                    val devName = doc.getString("deviceName") ?: return@mapNotNull null
                    ConnectedSyncDevice(
                        deviceId = devId,
                        deviceName = devName,
                        accountEmail = doc.getString("accountEmail") ?: UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL,
                        userRole = doc.getString("userRole") ?: "Pengurus",
                        lastSyncedAt = doc.getString("lastSyncedAt") ?: "Baru saja"
                    )
                }
                if (remoteDevices.isNotEmpty()) {
                    _autoSyncState.value = _autoSyncState.value.copy(connectedDevices = remoteDevices)
                }
            } catch (e: Exception) {
                Log.w("SimpRepository", "Gagal memproses snapshot perangkat tersinkron", e)
            }
        }
        activeListeners.add(devicesReg)

        // Core Listener #21d: Managed Users (Staff/Admin/Treasurer only)
        val usersReg = db.collection("users").addSnapshotListener(firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                val remoteUsers = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    val name = doc.getString("name") ?: return@mapNotNull null
                    val roleStr = doc.getString("role") ?: "TEACHER"
                    val role = runCatching { UserRole.valueOf(roleStr) }.getOrDefault(UserRole.TEACHER)
                    UserProfile(
                        id = id,
                        email = doc.getString("email") ?: "",
                        name = name,
                        phone = doc.getString("phone") ?: "",
                        role = role,
                        linkedStudentId = doc.getString("linkedStudentId")?.takeIf { it.isNotBlank() },
                        titleOrSubject = doc.getString("titleOrSubject"),
                        username = doc.getString("username") ?: "",
                        password = doc.getString("password")?.trim()?.let { raw ->
                            if (raw.isEmpty()) "" else normalizeStoredPasswordHash(raw)
                        } ?: "",
                        isActive = doc.getBoolean("isActive") ?: true,
                        updatedBy = doc.getString("updatedBy") ?: "Super Admin",
                        updatedAt = doc.getString("updatedAt") ?: ""
                    )
                }
                if (remoteUsers.isNotEmpty()) {
                    _managedUsers.value = reconcileCollectionSnapshot(
                        localItems = _managedUsers.value,
                        remoteItems = remoteUsers,
                        isAuthoritativeFullSnapshot = !snapshot.metadata.isFromCache,
                        idSelector = { it.id },
                        mergeExisting = { existing, remote ->
                            remote.copy(password = remote.password.ifBlank { existing.password })
                        }
                    )
                }
            } catch (e: Exception) {
                Log.w("SimpRepository", "Gagal memproses snapshot pengguna terkelola", e)
            }
        }
        activeListeners.add(usersReg)
        }

        // Core Listener #25: Prayer Times
        val prayerTimesReg = db.collection("institution_settings").document("prayer_times")
            .addSnapshotListener(firestoreListenerExecutor) { doc, error ->
                if (error != null || doc == null || !doc.exists()) return@addSnapshotListener
                try {
                    val rawList = doc.get("prayers") as? List<*> ?: return@addSnapshotListener
                    val parsedById = rawList.mapNotNull { item ->
                        val map = item as? Map<*, *> ?: return@mapNotNull null
                        val id = map["id"] as? String ?: return@mapNotNull null
                        val name = map["prayerName"] as? String ?: return@mapNotNull null
                        val time = map["time"] as? String ?: return@mapNotNull null
                        val isEnabled = map["isEnabled"] as? Boolean ?: true
                        PrayerTime(id = id, prayerName = name, time = time, isEnabled = isEnabled)
                    }.associateBy { it.id }

                    if (parsedById.isNotEmpty()) {
                        val mergedPrayers = com.example.service.PrayerTimeScheduler.defaultPrayerTimes.map { base ->
                            parsedById[base.id] ?: base
                        }
                        _prayerTimes.value = mergedPrayers
                        appContext?.let { ctx ->
                            com.example.service.PrayerTimeScheduler.savePrayerTimes(
                                context = ctx,
                                prayerTimes = mergedPrayers,
                                syncToCloud = false
                            )
                        }
                        refreshAutoSyncMetrics("Jadwal waktu sholat tersinkron dari Cloud")
                    }
                } catch (e: Exception) {
                    Log.w("SimpRepository", "Gagal memproses snapshot jadwal sholat", e)
                }
            }
        activeListeners.add(prayerTimesReg)

        // Core Listener #26: DapurSantri active plan & realization sync (pesantren_data/al_mustaqim/dapur_santri)
        if (!isPersonalScope) {
            val dapurReg = DapurSantriStore.sharedDapurDocRef(db)
                .addSnapshotListener(firestoreListenerExecutor) { doc, error ->
                    if (error != null || doc == null || !doc.exists()) return@addSnapshotListener
                    try {
                        reportCloudPendingWrites(doc.metadata.hasPendingWrites())
                        val snapshotJson = doc.getString("snapshotJson") ?: return@addSnapshotListener
                        val remoteUpdatedAt = doc.getLong("updatedAt") ?: 0L
                        val ctx = appContext ?: return@addSnapshotListener
                        val updated = getOrCreateFirestoreSimpRepo(ctx)
                            ?.reconcileDapurSantriFromFirestore(snapshotJson, remoteUpdatedAt)
                            ?: false
                        if (updated) {
                            DapurSantriStore(ctx).let { store ->
                                DapurSantriStore.buildOperationalExpense(store.uiState.value)?.let { exp ->
                                    billingFinanceRepository.upsertOperationalExpense(exp, recordAuditLog = false)
                                }
                            }
                            refreshAutoSyncMetrics("Data belanja Logistik Dapur tersinkron real-time dari Cloud")
                        }
                    } catch (e: Exception) {
                        Log.w("SimpRepository", "Gagal memproses snapshot dapur santri", e)
                    }
                }
            activeListeners.add(dapurReg)

            // Core Listener #27: WhatsApp Broadcast Message Templates real-time cross-device sync
            val waTemplatesReg = db.collection(com.example.ui.components.WaMessageTemplateStore.CLOUD_COLLECTION)
                .document(com.example.ui.components.WaMessageTemplateStore.CLOUD_DOCUMENT_ID)
                .addSnapshotListener(firestoreListenerExecutor) { doc, error ->
                    if (error != null || doc == null || !doc.exists()) return@addSnapshotListener
                    try {
                        reportCloudPendingWrites(doc.metadata.hasPendingWrites())
                        val ctx = appContext ?: return@addSnapshotListener
                        val rawCategoryMap = doc.get("categoryTemplates") as? Map<*, *>
                        val categoryTemplates = rawCategoryMap?.entries
                            ?.mapNotNull { (k, v) ->
                                val key = k as? String ?: return@mapNotNull null
                                val value = v as? String ?: return@mapNotNull null
                                key to value
                            }
                            ?.toMap()
                            ?: emptyMap()
                        val namedTemplatesJson = doc.getString("namedTemplatesJson")
                        val remoteUpdatedAt = doc.getLong("updatedAt") ?: 0L
                        val updated = com.example.ui.components.WaMessageTemplateStore.reconcileRemoteTemplates(
                            context = ctx,
                            remoteCategoryTemplates = categoryTemplates,
                            remoteNamedTemplatesJson = namedTemplatesJson,
                            remoteUpdatedAt = remoteUpdatedAt
                        )
                        if (updated) {
                            refreshAutoSyncMetrics("Template pesan WhatsApp tersinkron otomatis dari Cloud")
                        }
                    } catch (e: Exception) {
                        Log.w("SimpRepository", "Gagal memproses snapshot template WhatsApp", e)
                    }
                }
            activeListeners.add(waTemplatesReg)
        }

        // Delegate domain real-time Firestore listeners
        academicDormRepository.attachListeners(db, activeListeners)
        pocketMoneyRepository.attachListeners(db, activeListeners)
        billingFinanceRepository.attachListeners(db, activeListeners)
        attendanceDisciplineRepository.attachListeners(db, activeListeners)
    }

    fun getFullDatabaseSnapshot(): com.example.util.DatabaseBackup {
        return com.example.util.DatabaseBackup(
            santri = _students.value,
            transactions = pocketMoneyRepository._pocketMoneyTransactions.value,
            pocketMoneyAuditLogs = pocketMoneyRepository._pocketMoneyAuditLogs.value,
            attendanceRecords = attendanceDisciplineRepository._attendanceRecords.value,
            madinAttendanceRecords = attendanceDisciplineRepository._madinAttendanceRecords.value,
            schoolAttendanceRecords = attendanceDisciplineRepository._schoolAttendanceRecords.value,
            leaveRequests = attendanceDisciplineRepository._leaveRequests.value,
            auditLogs = _auditLogs.value,
            invoices = billingFinanceRepository._invoices.value,
            hafalanRecords = academicDormRepository._hafalanRecords.value,
            announcements = _announcements.value,
            takziranList = attendanceDisciplineRepository._takziranList.value,
            disciplineViolations = attendanceDisciplineRepository._disciplineViolations.value,
            disciplineAchievements = attendanceDisciplineRepository._disciplineAchievements.value,
            piketAssignments = academicDormRepository._piketAssignments.value,
            customScoreModifiers = attendanceDisciplineRepository._customScoreModifiers.value,
            healthRecords = attendanceDisciplineRepository._healthRecords.value,
            laundryItems = attendanceDisciplineRepository._laundryItems.value,
            paymentProofs = billingFinanceRepository._paymentProofs.value,
            managedUsers = _managedUsers.value,
            receipts = billingFinanceRepository._receipts.value,
            rfidCards = pocketMoneyRepository._rfidCards.value,
            dormRooms = academicDormRepository._dormRooms.value,
            madinScores = academicDormRepository._madinScores.value,
            operationalExpenses = billingFinanceRepository._operationalExpenses.value,
            consulateRegions = attendanceDisciplineRepository._consulateRegions.value,
            mudikFleets = attendanceDisciplineRepository._mudikFleets.value,
            mudikPassengers = attendanceDisciplineRepository._mudikPassengers.value,
            masterTeachers = academicDormRepository._masterTeachers.value,
            masterKitabs = academicDormRepository._masterKitabs.value,
            madinClassConfigs = academicDormRepository._madinClassConfigs.value,
            weeklyAttendanceArchives = attendanceDisciplineRepository._weeklyAttendanceArchives.value,
            sambanganTickets = academicDormRepository._sambanganTickets.value,
            completedMutabaahIds = academicDormRepository._completedMutabaahIds.value.toList(),
            studentDailyDays = academicDormRepository._studentDailyDays.value.mapValues { it.value.toList() },
            superAdminWidgetConfigs = _superAdminWidgetConfigs.value,
            institutionSettings = _institution.value,
            monthlyFeeConfig = billingFinanceRepository._monthlyFeeConfig.value,
            dailyLessons = academicDormRepository._dailyLessons.value,
            madinSessions = academicDormRepository._madinSessions.value,
            paymentGatewayTransactions = billingFinanceRepository._paymentGatewayTransactions.value,
            paymentTransactions = billingFinanceRepository._transactions.value,
            disciplineRecords = attendanceDisciplineRepository._disciplineRecords.value,
            prayerTimes = _prayerTimes.value,
            isAutoFillAttendanceEnabled = attendanceDisciplineRepository._isAutoFillAttendanceEnabled.value,
            weeklyAutoDeduct2rbEnabled = pocketMoneyRepository._weeklyAutoDeduct2rbEnabled.value,
            snapshotVersion = 2,
            timestamp = System.currentTimeMillis()
        )
    }

    private fun computeTotalRecordsCount(): Int {
        return _students.value.size +
            pocketMoneyRepository._pocketMoneyTransactions.value.size +
            pocketMoneyRepository._pocketMoneyAuditLogs.value.size +
            attendanceDisciplineRepository._attendanceRecords.value.size +
            attendanceDisciplineRepository._madinAttendanceRecords.value.size +
            attendanceDisciplineRepository._schoolAttendanceRecords.value.size +
            attendanceDisciplineRepository._leaveRequests.value.size +
            _auditLogs.value.size +
            billingFinanceRepository._invoices.value.size +
            academicDormRepository._hafalanRecords.value.size +
            _announcements.value.size +
            attendanceDisciplineRepository._takziranList.value.size +
            attendanceDisciplineRepository._disciplineViolations.value.size +
            attendanceDisciplineRepository._disciplineAchievements.value.size +
            academicDormRepository._piketAssignments.value.size +
            attendanceDisciplineRepository._customScoreModifiers.value.size +
            attendanceDisciplineRepository._healthRecords.value.size +
            attendanceDisciplineRepository._laundryItems.value.size +
            billingFinanceRepository._paymentProofs.value.size +
            _managedUsers.value.size +
            billingFinanceRepository._receipts.value.size +
            pocketMoneyRepository._rfidCards.value.size +
            academicDormRepository._dormRooms.value.size +
            academicDormRepository._madinScores.value.size +
            billingFinanceRepository._operationalExpenses.value.size +
            attendanceDisciplineRepository._consulateRegions.value.size +
            attendanceDisciplineRepository._mudikFleets.value.size +
            attendanceDisciplineRepository._mudikPassengers.value.size +
            academicDormRepository._masterTeachers.value.size +
            academicDormRepository._masterKitabs.value.size +
            academicDormRepository._madinClassConfigs.value.size +
            attendanceDisciplineRepository._weeklyAttendanceArchives.value.size +
            academicDormRepository._sambanganTickets.value.size
    }

    fun performAutoBackup(
        summary: String = "Auto Backup Data",
        precomputedBackup: com.example.util.DatabaseBackup? = null,
        precomputedJson: String? = null
    ) {
        appContext?.let { ctx ->
            val fullBackup = precomputedBackup ?: getFullDatabaseSnapshot()
            val maxRetained = _autoBackupConfig.value.maxRetainedFiles
            ioScope.launch {
                runCatching {
                    val backupManager = getOrCreateBackupManager(ctx)
                    val json = precomputedJson ?: backupManager.toJson(fullBackup)
                    val file = backupManager.performAutoBackupJson(json, maxRetained)

                    _autoBackupConfig.value = _autoBackupConfig.value.copy(
                        lastBackupFormattedAt = currentSyncTimeFormatted(),
                        lastBackupTimestamp = System.currentTimeMillis(),
                        totalAutoBackupsCreated = _autoBackupConfig.value.totalAutoBackupsCreated + 1,
                        lastBackupFileName = file.name,
                        lastBackupSizeBytes = file.length()
                    )
                }
            }
        }
    }

    fun setAutoBackupEnabled(enabled: Boolean) {
        _autoBackupConfig.value = _autoBackupConfig.value.copy(isAutoBackupEnabled = enabled)
        appContext?.let { ctx ->
            val backupManager = getOrCreateBackupManager(ctx)
            if (enabled) {
                if (_autoBackupConfig.value.interval != AutoBackupInterval.ON_DATA_CHANGE) {
                    backupManager.scheduleWorkManagerAutoBackup(_autoBackupConfig.value.interval.intervalHours)
                }
                performAutoBackup("Auto Backup aktif")
            } else {
                backupManager.cancelWorkManagerAutoBackup()
            }
        }
    }

    fun setAutoBackupInterval(interval: AutoBackupInterval) {
        _autoBackupConfig.value = _autoBackupConfig.value.copy(interval = interval)
        appContext?.let { ctx ->
            val backupManager = getOrCreateBackupManager(ctx)
            if (interval == AutoBackupInterval.ON_DATA_CHANGE) {
                backupManager.cancelWorkManagerAutoBackup()
            } else {
                backupManager.scheduleWorkManagerAutoBackup(interval.intervalHours)
            }
        }
    }

    private fun pushUnifiedFullSnapshotToCloud(
        precomputedBackup: com.example.util.DatabaseBackup? = null,
        precomputedJson: String? = null
    ) {
        if (!_autoSyncState.value.isAutoSyncEnabled) return
        val hasAuth = runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = getNamedFirestore() ?: return
        val ctx = appContext ?: return
        val fullBackup = precomputedBackup ?: getFullDatabaseSnapshot()
        val deviceName = _autoSyncState.value.currentDeviceName
        val deviceId = resolveStableDeviceId(ctx, deviceName)
        val accountEmail = UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL
        ioScope.launch {
            runCatching {
                val backupJson = precomputedJson ?: getOrCreateBackupManager(ctx).toJson(fullBackup)
                val nowMs = System.currentTimeMillis()
                lastAppliedFullSnapshotUpdatedAt = maxOf(lastAppliedFullSnapshotUpdatedAt, nowMs)
                val data = mapOf(
                    "deviceId" to "cluster_full_snapshot",
                    "backupJson" to backupJson,
                    "sourceDeviceId" to deviceId,
                    "sourceDeviceName" to deviceName,
                    "accountEmail" to accountEmail,
                    "syncClusterCode" to UnifiedCloudConfig.CANONICAL_SYNC_CLUSTER_CODE,
                    "totalRecordsCount" to fullBackup.totalRecordsCount,
                    "lastSyncedAt" to currentSyncTimeFormatted(),
                    "updatedAt" to nowMs
                )
                db.collection("sync_devices").document("cluster_full_snapshot").set(data)
            }
        }
    }

    internal fun triggerAutoSyncSnapshot(summary: String) {
        if (_autoSyncState.value.isAutoSyncEnabled) {
            if (_autoBackupConfig.value.isAutoBackupEnabled) {
                debouncedAutoBackupArchiveJob?.cancel()
                debouncedAutoBackupArchiveJob = ioScope.launch {
                    delay(6000L)
                    performAutoBackup(summary)
                }
            }
            refreshAutoSyncMetrics(summary, incrementEvent = true)
        }
    }

    internal fun refreshAutoSyncMetrics(summary: String, incrementEvent: Boolean = false) {
        val current = _autoSyncState.value
        val stList = _students.value
        var putra = 0
        var putri = 0
        for (st in stList) {
            if (st.gender == Gender.PUTRA) putra++ else putri++
        }
        val totalAtt = attendanceDisciplineRepository._attendanceRecords.value.size +
            attendanceDisciplineRepository._madinAttendanceRecords.value.size +
            attendanceDisciplineRepository._schoolAttendanceRecords.value.size
        val totalAll = computeTotalRecordsCount()
        val nextEvents = if (incrementEvent) current.totalSyncEvents + 1 else current.totalSyncEvents
        val firebaseUser = runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser }.getOrNull()
        val hasFirebaseUser = firebaseUser != null
        val effectiveEmail = UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL

        val newStatus = when {
            !current.isAutoSyncEnabled -> AutoSyncStatus.PAUSED
            hasFirebaseUser -> AutoSyncStatus.SYNCED
            current.isFirestoreAccountConfigured -> AutoSyncStatus.ACCOUNT_CONFIGURED_PENDING_AUTH
            else -> AutoSyncStatus.OFFLINE_CACHE
        }

        _autoSyncState.value = current.copy(
            status = newStatus,
            lastSyncedAt = currentSyncTimeFormatted(),
            syncedStudentsCount = stList.size,
            syncedPutraCount = putra,
            syncedPutriCount = putri,
            syncedInvoicesCount = billingFinanceRepository._invoices.value.size,
            syncedHafalanCount = academicDormRepository._hafalanRecords.value.size,
            syncedLeavesCount = attendanceDisciplineRepository._leaveRequests.value.size,
            syncedAttendanceCount = totalAtt,
            syncedPiketCount = academicDormRepository._piketAssignments.value.size,
            totalAllRecordsCount = totalAll,
            totalSyncEvents = nextEvents,
            lastSyncSummary = summary,
            isFirebaseAuthConnected = hasFirebaseUser,
            firestoreAccountEmail = effectiveEmail,
            syncClusterCode = UnifiedCloudConfig.CANONICAL_SYNC_CLUSTER_CODE
        )
    }

    fun performFullSync(reason: String = "Semua data tersinkron", context: Context? = appContext) {
        if (context != null) appContext = context.applicationContext
        _autoSyncState.value = _autoSyncState.value.copy(status = AutoSyncStatus.SYNCING)

        ioScope.launch {
            try {
                registerCurrentDeviceToCloud()
                appContext?.let { ctx ->
                    runCatching { getOrCreateFirestoreSimpRepo(ctx)?.flushPendingUnsyncedToFirestore() }
                }

                _students.value.forEach { syncStudentToCloud(it) }
                _announcements.value.forEach { syncAnnouncementToCloud(it) }
                academicDormRepository.pushAllToCloud()
                pocketMoneyRepository.pushAllToCloud()
                billingFinanceRepository.pushAllToCloud()
                attendanceDisciplineRepository.pushAllToCloud()
                appContext?.let { ctx ->
                    runCatching { getOrCreateFirestoreSimpRepo(ctx)?.syncDapurSantriSnapshotToFirestore() }
                    runCatching { getOrCreateFirestoreSimpRepo(ctx)?.syncWaTemplatesToFirestore() }
                }
                syncPendingOfflineStudentPhotos(appContext)

                val fullBackup = getFullDatabaseSnapshot()
                val preSerializedJson = appContext?.let { getOrCreateBackupManager(it).toJson(fullBackup) }
                pushUnifiedFullSnapshotToCloud(fullBackup, preSerializedJson)
                performAutoBackup(reason, fullBackup, preSerializedJson)
                refreshAutoSyncMetrics(reason, incrementEvent = true)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w("SimpRepository", "performFullSync error handled safely: ${e.message}")
                appContext?.let { ctx ->
                    com.example.service.FirestoreTransactionSyncWorker.enqueueImmediateWhenOnline(ctx, "full_sync_failure_retry")
                }
                refreshAutoSyncMetrics("Mode lokal aktif (${e.localizedMessage ?: "offline"})")
            }
        }
    }

    fun restoreFromBackup(backup: com.example.util.DatabaseBackup, logRestore: Boolean = true) {
        val isV2Snapshot = backup.snapshotVersion >= 2
        val cleanSantri = backup.santri.filterNot { it.id in legacyDemoIds }
        val cleanTransactions = backup.transactions.filterNot { it.id in legacyDemoIds || it.studentId in legacyDemoIds }
        val cleanAttendance = backup.attendanceRecords.filterNot { it.id in legacyDemoIds || it.studentId in legacyDemoIds }
        val cleanLeaves = backup.leaveRequests.filterNot { it.id in legacyDemoIds || it.studentId in legacyDemoIds }
        val cleanLogs = backup.auditLogs.filterNot { it.id in legacyDemoIds }
        val cleanInvoices = backup.invoices.filterNot { it.id in legacyDemoIds || it.studentId in legacyDemoIds }
        val cleanHafalan = backup.hafalanRecords.filterNot { it.id in legacyDemoIds || it.studentId in legacyDemoIds }
        val cleanMadinAtt = backup.madinAttendanceRecords.filterNot { it.id in legacyDemoIds || it.studentId in legacyDemoIds }
        val cleanSchoolAtt = backup.schoolAttendanceRecords.filterNot { it.id in legacyDemoIds || it.studentId in legacyDemoIds }
        val cleanTakziran = backup.takziranList.filterNot { it.id in legacyDemoIds || it.studentId in legacyDemoIds }
        val cleanViolations = backup.disciplineViolations.filterNot { it.id in legacyDemoIds || it.studentId in legacyDemoIds }
        val cleanAchievements = backup.disciplineAchievements.filterNot { it.id in legacyDemoIds || it.studentId in legacyDemoIds }
        val cleanAnnouncements = backup.announcements.filterNot { it.id in legacyDemoIds }
        val cleanHealth = backup.healthRecords.filterNot { it.id in legacyDemoIds || it.studentId in legacyDemoIds }
        val cleanLaundry = backup.laundryItems.filterNot { it.id in legacyDemoIds || it.studentId in legacyDemoIds }
        val cleanMadinScores = backup.madinScores.filterNot { it.id in legacyDemoIds || it.studentId in legacyDemoIds }
        val cleanMudikPassengers = backup.mudikPassengers.filterNot { it.id in legacyDemoIds || it.studentId in legacyDemoIds }

        withExternalRestoreGuard {
            if (cleanSantri.isNotEmpty() || isV2Snapshot) {
                val latestSantri = cleanSantri.distinctBy { it.id }
                _students.value = latestSantri
                getOrCreateFirestoreSimpRepo(appContext)?.let { repo ->
                    ioScope.launch {
                        runCatching { repo.reconcileRemoteStudentsToRoom(latestSantri, pruneDeletedSynced = true) }
                    }
                }
            }
            if (cleanTransactions.isNotEmpty() || isV2Snapshot) {
                val latestTransactions = cleanTransactions.distinctBy { it.id }.sortedWith(
                    compareByDescending<PocketMoneyTransaction> { it.cycleNumber }
                        .thenByDescending { extractPocketMoneySortKey(it) }
                        .thenByDescending { it.id }
                )
                pocketMoneyRepository._pocketMoneyTransactions.value = latestTransactions
                val pmRepo = getOrCreateFirestoreSimpRepo(appContext)
                if (pmRepo != null) {
                    ioScope.launch {
                        runCatching { pmRepo.reconcileRemotePocketMoneyToRoom(latestTransactions, pruneDeletedSynced = true) }
                    }
                } else if (latestTransactions.isNotEmpty()) {
                    pocketMoneyRepository.persistPocketMoneyToRoom(latestTransactions)
                }
                pocketMoneyRepository._pocketMoneyTransactions.value.map { it.studentId }.distinct().forEach { stId ->
                    pocketMoneyRepository.reconcileCoveredPendingDebtsIfNeeded(stId)
                    pocketMoneyRepository.refreshStudentPocketMoneyAndDebtState(stId)
                }
            }
            if (cleanAttendance.isNotEmpty() || isV2Snapshot) {
                // Gunakan keseluruhan data presensi terakhir dari snapshot (tidak digabung dengan data lama lokal)
                val latestAttendance = cleanAttendance.distinctBy { it.id }
                attendanceDisciplineRepository._attendanceRecords.value = latestAttendance
                getOrCreateFirestoreSimpRepo(appContext)?.let { repo ->
                    ioScope.launch {
                        runCatching { repo.reconcileRemoteAttendanceToRoom(latestAttendance, pruneDeletedSynced = true) }
                    }
                } ?: attendanceDisciplineRepository.persistAttendanceToRoom(latestAttendance)
                val rebuiltPerm = linkedMapOf<String, AttendanceStatus>()
                latestAttendance.forEach { rec ->
                    if (!attendanceDisciplineRepository.isAutoFillNote(rec.notes)) {
                        val k = attendanceDisciplineRepository.permanentAttendanceStatusKey(rec.studentId, rec.sessionName)
                        rebuiltPerm[k] = rec.status
                    }
                }
                attendanceDisciplineRepository._permanentAttendanceStatuses.value = rebuiltPerm
            }
            if (cleanLeaves.isNotEmpty() || isV2Snapshot) attendanceDisciplineRepository._leaveRequests.value = cleanLeaves.distinctBy { it.id }
            if (cleanLogs.isNotEmpty() || isV2Snapshot) _auditLogs.value = cleanLogs.distinctBy { it.id }
            if (cleanInvoices.isNotEmpty() || isV2Snapshot) {
                val latestInvoices = cleanInvoices.distinctBy { it.id }
                billingFinanceRepository._invoices.value = latestInvoices
                val invRepo = getOrCreateFirestoreSimpRepo(appContext)
                if (invRepo != null) {
                    ioScope.launch {
                        runCatching { invRepo.reconcileRemoteInvoicesToRoom(latestInvoices, pruneDeletedSynced = true) }
                    }
                } else if (latestInvoices.isNotEmpty()) {
                    billingFinanceRepository.persistInvoicesToRoom(latestInvoices)
                }
            }
            if (cleanHafalan.isNotEmpty() || isV2Snapshot) academicDormRepository._hafalanRecords.value = cleanHafalan.distinctBy { it.id }
            if (cleanMadinAtt.isNotEmpty() || isV2Snapshot) {
                // Gunakan keseluruhan data presensi Madin terakhir dari snapshot (tidak gabungan)
                val latestMadinAtt = cleanMadinAtt.distinctBy { it.id }
                attendanceDisciplineRepository._madinAttendanceRecords.value = latestMadinAtt
                val rebuiltMadinPerm = linkedMapOf<String, AttendanceStatus>()
                latestMadinAtt.forEach { rec ->
                    if (!attendanceDisciplineRepository.isAutoFillNote(rec.notes)) {
                        val k = attendanceDisciplineRepository.permanentMadinStatusKey(rec.studentId, rec.className, rec.sessionId)
                        rebuiltMadinPerm[k] = rec.status
                    }
                }
                attendanceDisciplineRepository._permanentMadinStatuses.value = rebuiltMadinPerm
            }
            if (cleanAttendance.isNotEmpty() || cleanMadinAtt.isNotEmpty() || isV2Snapshot) {
                attendanceDisciplineRepository.savePermanentAttendanceToLocal()
            }
            if (cleanSchoolAtt.isNotEmpty() || isV2Snapshot) attendanceDisciplineRepository._schoolAttendanceRecords.value = cleanSchoolAtt.distinctBy { it.id }
            if (cleanTakziran.isNotEmpty() || isV2Snapshot) attendanceDisciplineRepository._takziranList.value = cleanTakziran.distinctBy { it.id }
            if (cleanViolations.isNotEmpty() || isV2Snapshot) attendanceDisciplineRepository._disciplineViolations.value = cleanViolations.distinctBy { it.id }
            if (cleanAchievements.isNotEmpty() || isV2Snapshot) attendanceDisciplineRepository._disciplineAchievements.value = cleanAchievements.distinctBy { it.id }
            if (backup.piketAssignments.isNotEmpty() || isV2Snapshot) academicDormRepository._piketAssignments.value = backup.piketAssignments.distinctBy { it.id }
            if (cleanAnnouncements.isNotEmpty() || isV2Snapshot) _announcements.value = cleanAnnouncements.distinctBy { it.id }
            if (cleanHealth.isNotEmpty() || isV2Snapshot) attendanceDisciplineRepository._healthRecords.value = cleanHealth.distinctBy { it.id }
            if (cleanLaundry.isNotEmpty() || isV2Snapshot) attendanceDisciplineRepository._laundryItems.value = cleanLaundry.distinctBy { it.id }
            if (backup.customScoreModifiers.isNotEmpty() || isV2Snapshot) attendanceDisciplineRepository._customScoreModifiers.value = backup.customScoreModifiers
            if (backup.pocketMoneyAuditLogs.isNotEmpty() || isV2Snapshot) pocketMoneyRepository._pocketMoneyAuditLogs.value = backup.pocketMoneyAuditLogs.distinctBy { it.id }
            if (backup.paymentProofs.isNotEmpty() || isV2Snapshot) billingFinanceRepository._paymentProofs.value = backup.paymentProofs.distinctBy { it.id }
            if (backup.managedUsers.isNotEmpty()) {
                _managedUsers.value = backup.managedUsers.distinctBy { it.id }
            }
            if (backup.receipts.isNotEmpty() || isV2Snapshot) billingFinanceRepository._receipts.value = backup.receipts
            if (backup.rfidCards.isNotEmpty() || isV2Snapshot) pocketMoneyRepository._rfidCards.value = backup.rfidCards
            pocketMoneyRepository.ensureRfidCardsForAllStudents(_students.value)
            if (backup.dormRooms.isNotEmpty() || isV2Snapshot) academicDormRepository._dormRooms.value = backup.dormRooms
            if (cleanMadinScores.isNotEmpty() || isV2Snapshot) academicDormRepository._madinScores.value = cleanMadinScores.distinctBy { it.id }
            if (backup.operationalExpenses.isNotEmpty() || isV2Snapshot) billingFinanceRepository._operationalExpenses.value = backup.operationalExpenses
            if (backup.consulateRegions.isNotEmpty()) attendanceDisciplineRepository._consulateRegions.value = backup.consulateRegions
            if (backup.mudikFleets.isNotEmpty()) attendanceDisciplineRepository._mudikFleets.value = backup.mudikFleets
            if (cleanMudikPassengers.isNotEmpty() || isV2Snapshot) attendanceDisciplineRepository._mudikPassengers.value = cleanMudikPassengers
            if (backup.masterTeachers.isNotEmpty()) academicDormRepository._masterTeachers.value = backup.masterTeachers
            if (backup.masterKitabs.isNotEmpty()) academicDormRepository._masterKitabs.value = backup.masterKitabs
            if (backup.madinClassConfigs.isNotEmpty()) {
                academicDormRepository._madinClassConfigs.value = backup.madinClassConfigs
                academicDormRepository.applyMadinClassConfigsToSessionsAndLessons(backup.madinClassConfigs)
            }
            if (backup.weeklyAttendanceArchives.isNotEmpty() || isV2Snapshot) {
                attendanceDisciplineRepository._weeklyAttendanceArchives.value = backup.weeklyAttendanceArchives
            }
            if (backup.sambanganTickets.isNotEmpty() || isV2Snapshot) academicDormRepository._sambanganTickets.value = backup.sambanganTickets
            if (backup.completedMutabaahIds.isNotEmpty() || isV2Snapshot) {
                academicDormRepository._completedMutabaahIds.value = backup.completedMutabaahIds.toSet()
            }
            if (backup.studentDailyDays.isNotEmpty() || isV2Snapshot) {
                academicDormRepository._studentDailyDays.value = backup.studentDailyDays.mapValues { it.value.toSet() }
            }
            if (backup.superAdminWidgetConfigs.isNotEmpty()) _superAdminWidgetConfigs.value = backup.superAdminWidgetConfigs
            backup.institutionSettings?.let { _institution.value = it }
            backup.monthlyFeeConfig?.let { billingFinanceRepository._monthlyFeeConfig.value = it }
            if (backup.dailyLessons.isNotEmpty()) academicDormRepository._dailyLessons.value = backup.dailyLessons
            if (backup.madinSessions.isNotEmpty()) {
                academicDormRepository._madinSessions.value = backup.madinSessions.map { session ->
                    if (session.id == "ses_02" && session.sessionName.contains("Dhuha", ignoreCase = true)) {
                        session.copy(sessionName = "Waktu 2 (Ashar)", timeRange = "16:00 - 17:00 WIB")
                    } else {
                        session
                    }
                }
            }
            if (backup.paymentGatewayTransactions.isNotEmpty() || isV2Snapshot) {
                billingFinanceRepository._paymentGatewayTransactions.value = backup.paymentGatewayTransactions
            }
            if (backup.paymentTransactions.isNotEmpty() || isV2Snapshot) {
                billingFinanceRepository._transactions.value = backup.paymentTransactions
            }
            if (backup.disciplineRecords.isNotEmpty() || isV2Snapshot) {
                attendanceDisciplineRepository._disciplineRecords.value = backup.disciplineRecords
            }
            if (backup.prayerTimes.isNotEmpty()) _prayerTimes.value = backup.prayerTimes
            backup.isAutoFillAttendanceEnabled?.let { attendanceDisciplineRepository._isAutoFillAttendanceEnabled.value = it }
            backup.weeklyAutoDeduct2rbEnabled?.let { pocketMoneyRepository._weeklyAutoDeduct2rbEnabled.value = it }
        }

        appContext?.let { ctx ->
            ioScope.launch {
                runCatching {
                    val snapshot = getFullDatabaseSnapshot()
                    lastPersistedSnapshotSignature = getOrCreateBackupManager(ctx)
                        .toJson(snapshot.copy(timestamp = 0L))
                        .hashCode()
                }
            }
        }

        if (logRestore) {
            addAuditLog(
                actor = _currentUser.value.name,
                role = _currentUser.value.role.title,
                actionType = "DATABASE_RESTORED",
                description = "Pulihkan & sinkronkan semua data (${cleanSantri.size} santri)."
            )
            performFullSync("Semua data dipulihkan & disinkronkan")
        } else {
            refreshAutoSyncMetrics("Semua data tersinkron")
        }
    }

    suspend fun exportFullFirestoreDatabaseToLocalJson(
        context: Context? = appContext,
        redactSensitiveCredentials: Boolean = true,
        customFileName: String? = null
    ): FirestoreExportResult = withContext(Dispatchers.IO) {
        val actor = _currentUser.value
        if (!FirestoreDatabaseExporter.canExportDatabase(actor)) {
            addAuditLog(
                actor = actor.name,
                role = actor.role.title,
                actionType = "FIRESTORE_FULL_EXPORT_DENIED",
                description = "Percobaan ekspor penuh Firestore ditolak (peran ${actor.role.title})."
            )
            return@withContext FirestoreExportResult(
                success = false,
                credentialsRedacted = redactSensitiveCredentials,
                message = "Akses ditolak: Hanya Super Admin atau Admin Pesantren yang dapat mengekspor database Firestore."
            )
        }
        val ctx = context?.applicationContext ?: appContext
            ?: return@withContext FirestoreExportResult(
                success = false,
                credentialsRedacted = redactSensitiveCredentials,
                message = "Konteks aplikasi tidak tersedia untuk menyimpan ekspor JSON lokal."
            )
        val hasAuth = runCatching {
            com.google.firebase.auth.FirebaseAuth.getInstance().currentUser != null
        }.getOrDefault(false)
        if (!hasAuth) {
            return@withContext FirestoreExportResult(
                success = false,
                credentialsRedacted = redactSensitiveCredentials,
                message = "Akun Google Cloud belum terhubung. Silakan masuk dengan Google terlebih dahulu sebelum mengekspor Firestore."
            )
        }
        val db = getNamedFirestore(ctx)
            ?: return@withContext FirestoreExportResult(
                success = false,
                credentialsRedacted = redactSensitiveCredentials,
                message = "Konfigurasi Cloud Firestore belum tersedia."
            )
        val dbId = runCatching { ctx.getString(R.string.firestore_database_id) }.getOrDefault("")

        val result = FirestoreDatabaseExporter.exportAllCollectionsToLocalJson(
            db = db,
            context = ctx,
            actor = actor,
            hasFirebaseAuth = hasAuth,
            databaseId = dbId,
            redactSensitiveCredentials = redactSensitiveCredentials,
            customFileName = customFileName
        )

        addAuditLog(
            actor = actor.name,
            role = actor.role.title,
            actionType = if (result.success) "FIRESTORE_FULL_EXPORT_SUCCESS" else "FIRESTORE_FULL_EXPORT_FAILED",
            description = if (result.success) {
                "Ekspor JSON Firestore penuh: ${result.fileName} (${result.totalDocumentsExported} dokumen, SHA-256=${result.sha256Checksum.take(12)}...)."
            } else {
                "Gagal ekspor JSON Firestore penuh: ${result.message}"
            }
        )
        result
    }

    fun logFirestoreExportDownload(fileName: String, byteCount: Long): Boolean {
        val actor = _currentUser.value
        if (!FirestoreDatabaseExporter.canExportDatabase(actor)) return false
        val safeName = fileName.take(96)
        addAuditLog(
            actor = actor.name,
            role = actor.role.title,
            actionType = "FIRESTORE_FULL_EXPORT_DOWNLOADED",
            description = "Admin mengunduh berkas ekspor JSON Firestore: $safeName (${(byteCount / 1024).coerceAtLeast(1)} KB)."
        )
        return true
    }

    suspend fun clearAllCloudAndLocalHistory(
        options: CloudHistoryWipeOptions = CloudHistoryWipeOptions(),
        context: Context? = appContext
    ): CloudHistoryWipeResult = withContext(Dispatchers.IO) {
        if (!_currentUser.value.role.canAccessBackup) {
            return@withContext CloudHistoryWipeResult(
                success = false,
                message = "Akses ditolak: Hanya Super Admin atau Admin Pesantren yang dapat menghapus data history Cloud."
            )
        }
        val ctx = context?.applicationContext ?: appContext
            ?: return@withContext CloudHistoryWipeResult(
                success = false,
                message = "Konteks aplikasi tidak tersedia untuk membersihkan penyimpanan lokal."
            )
        val hasAuth = runCatching {
            com.google.firebase.auth.FirebaseAuth.getInstance().currentUser != null
        }.getOrDefault(false)
        if (!hasAuth) {
            return@withContext CloudHistoryWipeResult(
                success = false,
                message = "Akun Google Cloud belum terhubung. Silakan masuk dengan Google terlebih dahulu agar data di Cloud dapat dihapus."
            )
        }
        val db = getNamedFirestore(ctx)
            ?: return@withContext CloudHistoryWipeResult(
                success = false,
                message = "Konfigurasi Cloud Firestore belum tersedia."
            )

        var preWipeExport: FirestoreExportResult? = null
        if (options.exportFirestoreBeforeReset) {
            preWipeExport = exportFullFirestoreDatabaseToLocalJson(
                context = ctx,
                redactSensitiveCredentials = true
            )
            if (!preWipeExport.success) {
                return@withContext CloudHistoryWipeResult(
                    success = false,
                    preWipeExportResult = preWipeExport,
                    message = "Reset dibatalkan agar data tidak hilang: ${preWipeExport.message}"
                )
            }
        }

        debouncedAutoSaveSyncJob?.cancel()
        debouncedAutoBackupArchiveJob?.cancel()
        runCatching {
            androidx.work.WorkManager.getInstance(ctx).cancelUniqueWork(
                com.example.service.FirestoreTransactionSyncWorker.UNIQUE_ONE_TIME_WORK_NAME
            )
        }

        externalRestoreDepth.incrementAndGet()
        try {
            val cloudResult = CloudHistoryCleaner.wipeCloudCollections(db, options)
            val nowMs = System.currentTimeMillis()

            // Bersihkan seluruh state di memori & reset saldo transaksi santri bila dipertahankan
            _announcements.value = emptyList()
            _auditLogs.value = emptyList()

            attendanceDisciplineRepository._attendanceRecords.value = emptyList()
            attendanceDisciplineRepository._madinAttendanceRecords.value = emptyList()
            attendanceDisciplineRepository._schoolAttendanceRecords.value = emptyList()
            attendanceDisciplineRepository._weeklyAttendanceArchives.value = emptyList()
            attendanceDisciplineRepository._permanentAttendanceStatuses.value = emptyMap()
            attendanceDisciplineRepository._permanentMadinStatuses.value = emptyMap()
            attendanceDisciplineRepository._autoFillSummaryHistory.value = emptyList()
            attendanceDisciplineRepository._disciplineRecords.value = emptyList()
            attendanceDisciplineRepository._leaveRequests.value = emptyList()
            attendanceDisciplineRepository._healthRecords.value = emptyList()
            attendanceDisciplineRepository._disciplineViolations.value = emptyList()
            attendanceDisciplineRepository._disciplineAchievements.value = emptyList()
            attendanceDisciplineRepository._takziranList.value = emptyList()
            attendanceDisciplineRepository._customScoreModifiers.value = emptyMap()
            attendanceDisciplineRepository._laundryItems.value = emptyList()
            attendanceDisciplineRepository._mudikPassengers.value = emptyList()

            academicDormRepository._hafalanRecords.value = emptyList()
            academicDormRepository._madinScores.value = emptyList()
            academicDormRepository._piketAssignments.value = emptyList()
            academicDormRepository._sambanganTickets.value = emptyList()
            academicDormRepository._completedMutabaahIds.value = emptySet()
            academicDormRepository._studentDailyDays.value = emptyMap()

            pocketMoneyRepository._pocketMoneyTransactions.value = emptyList()
            pocketMoneyRepository._pocketMoneyAuditLogs.value = emptyList()
            pocketMoneyRepository._manualWeeklyKasStudentIds.value = emptySet()

            billingFinanceRepository._invoices.value = emptyList()
            billingFinanceRepository._transactions.value = emptyList()
            billingFinanceRepository._paymentGatewayTransactions.value = emptyList()
            billingFinanceRepository._autoSettledGatewayTx.value = null
            billingFinanceRepository.notifiedAutoSettledOrderIds.clear()
            billingFinanceRepository._receipts.value = emptyList()
            billingFinanceRepository._paymentProofs.value = emptyList()
            billingFinanceRepository._operationalExpenses.value = emptyList()

            if (options.includeStudents) {
                _students.value = emptyList()
                _pendingOfflinePhotoStudentIds.value = emptySet()
                _uploadingPhotoStudentIds.value = emptySet()
                pocketMoneyRepository._rfidCards.value = emptyMap()
                runCatching {
                    ctx.getSharedPreferences(photoPrefsName, Context.MODE_PRIVATE).edit().clear().apply()
                }
            } else {
                val resetStudents = CloudHistoryCleaner.resetStudentTransactionalFields(_students.value)
                _students.value = resetStudents
                val resetCards = CloudHistoryCleaner.resetRfidCardTransactionalFields(pocketMoneyRepository._rfidCards.value)
                pocketMoneyRepository._rfidCards.value = resetCards

                // Perbarui saldo & juz pada dokumen santri/RFID di Cloud agar tidak membawa akumulasi lama
                resetStudents.forEach { syncStudentToCloud(it) }
                resetCards.values.forEach { pocketMoneyRepository.syncRfidCardToCloud(it) }
            }

            // Bersihkan Room Database lokal
            runCatching {
                val roomDb = AppDatabase.getDatabase(ctx)
                roomDb.pocketMoneyDao().deleteAll()
                roomDb.invoiceDao().deleteAll()
                roomDb.attendanceDao().deleteAll()
                if (options.includeStudents) {
                    roomDb.santriDao().deleteAllSantri()
                } else {
                    val resetEntities = _students.value.map {
                        SantriEntity.fromDomain(it, isSynced = true, updatedAt = nowMs)
                    }
                    roomDb.santriDao().replaceAllSantri(resetEntities)
                }
            }

            // Bersihkan cache SharedPreferences presensi permanen, notifikasi & DapurSantri
            attendanceRepository.clearPermanentAttendanceLocal(ctx)
            com.example.service.StudentAttendanceNotificationService.instance.clearAllLocalHistory(ctx)
            com.example.service.PocketMoneyNotificationService.instance.clearAllLocalHistory(ctx)
            com.example.service.DisciplineNotificationService.instance.clearAllLocalHistory(ctx)
            com.example.ui.RoleNotificationGenerator.clearAllReadIds(ctx)
            runCatching { DapurSantriStore(ctx).clearHistoryAndSyncState(nowMs) }

            val backupManager = getOrCreateBackupManager(ctx)
            if (options.includeLocalBackupFiles) {
                backupManager.deleteAllBackupHistoryFiles(excludeAutoSyncSnapshot = true)
            }

            // Tulis snapshot V2 bersih (history kosong) ke lokal & cluster_full_snapshot agar semua HP lain ikut bersih
            val cleanBackup = getFullDatabaseSnapshot().copy(snapshotVersion = 2, timestamp = nowMs)
            val cleanJsonWithoutTs = backupManager.toJson(cleanBackup.copy(timestamp = 0L))
            val cleanJson = backupManager.toJson(cleanBackup)
            lastPersistedSnapshotSignature = cleanJsonWithoutTs.hashCode()
            lastAppliedFullSnapshotUpdatedAt = maxOf(lastAppliedFullSnapshotUpdatedAt, nowMs)
            backupManager.saveAutoSyncSnapshotJson(cleanJson)

            val deviceName = _autoSyncState.value.currentDeviceName
            val deviceId = resolveStableDeviceId(ctx, deviceName)
            val snapshotPayload = mapOf(
                "deviceId" to "cluster_full_snapshot",
                "backupJson" to cleanJson,
                "sourceDeviceId" to deviceId,
                "sourceDeviceName" to deviceName,
                "accountEmail" to UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL,
                "syncClusterCode" to UnifiedCloudConfig.CANONICAL_SYNC_CLUSTER_CODE,
                "totalRecordsCount" to cleanBackup.totalRecordsCount,
                "lastSyncedAt" to currentSyncTimeFormatted(),
                "updatedAt" to nowMs
            )
            runCatching {
                kotlinx.coroutines.withTimeout(15_000L) {
                    com.google.android.gms.tasks.Tasks.await(
                        db.collection("sync_devices").document("cluster_full_snapshot").set(snapshotPayload)
                    )
                }
            }.onFailure { err ->
                Log.w("SimpRepository", "Gagal memperbarui cluster_full_snapshot bersih: ${err.message}")
            }

            refreshAutoSyncMetrics("History Cloud & lokal dibersihkan", incrementEvent = true)
            val combinedMessage = if (preWipeExport != null && preWipeExport.success) {
                "Cadangan ${preWipeExport.fileName} (${preWipeExport.totalDocumentsExported} dok) tersimpan. ${cloudResult.message}"
            } else {
                cloudResult.message
            }
            cloudResult.copy(
                preWipeExportResult = preWipeExport,
                message = combinedMessage
            )
        } finally {
            externalRestoreDepth.decrementAndGet()
        }
    }

    fun getAppContext(): Context? = appContext

    // =========================================================================
    // DELEGATING FACADE METHODS — ACADEMIC & DORM DOMAIN
    // =========================================================================

    fun updateSambanganTickets(tickets: List<SambanganVisitTicket>) =
        academicDormRepository.updateSambanganTickets(tickets)

    fun updateCompletedMutabaahIds(ids: Set<String>) =
        academicDormRepository.updateCompletedMutabaahIds(ids)

    fun updateStudentDailyDays(days: Map<String, Set<Int>>) =
        academicDormRepository.updateStudentDailyDays(days)

    fun addHafalanRecord(record: HafalanRecord) =
        academicDormRepository.addHafalanRecord(record)

    fun approveHafalanRecord(recordId: String, newStatus: HafalanStatus) =
        academicDormRepository.approveHafalanRecord(recordId, newStatus)

    fun updateMadinSession(sessionId: String, newKitabTitle: String, newTeacherName: String, newCategory: String) =
        academicDormRepository.updateMadinSession(sessionId, newKitabTitle, newTeacherName, newCategory)

    fun addMadinSession(sessionName: String, timeRange: String, kitabTitle: String, teacherName: String, category: String) =
        academicDormRepository.addMadinSession(sessionName, timeRange, kitabTitle, teacherName, category)

    fun saveMasterTeacher(teacher: MasterTeacher, context: Context? = appContext, onComplete: (Boolean) -> Unit = {}) =
        academicDormRepository.saveMasterTeacher(teacher, context, onComplete)

    fun deleteMasterTeacher(teacherId: String, context: Context? = appContext, onComplete: (Boolean) -> Unit = {}) =
        academicDormRepository.deleteMasterTeacher(teacherId, context, onComplete)

    fun saveMasterKitab(kitab: MasterKitab, context: Context? = appContext, onComplete: (Boolean) -> Unit = {}) =
        academicDormRepository.saveMasterKitab(kitab, context, onComplete)

    fun deleteMasterKitab(kitabId: String, context: Context? = appContext, onComplete: (Boolean) -> Unit = {}) =
        academicDormRepository.deleteMasterKitab(kitabId, context, onComplete)

    fun saveMadinClassConfig(config: MadinClassConfig, context: Context? = appContext, onComplete: (Boolean) -> Unit = {}) =
        academicDormRepository.saveMadinClassConfig(config, context, onComplete)

    fun updatePiketAssignmentsAndSync(assignments: List<DormPiketAssignment>) =
        academicDormRepository.updatePiketAssignmentsAndSync(assignments)

    fun syncDormRoomToCloud(room: DormRoom) =
        academicDormRepository.syncDormRoomToCloud(room)

    fun syncMadinScoreToCloud(record: MadinScoreRecord) =
        academicDormRepository.syncMadinScoreToCloud(record)

    fun moveStudentRoom(studentId: String, targetRoomId: String, reason: String = "Pemerataan kapasitas asrama"): Boolean =
        academicDormRepository.moveStudentRoom(studentId, targetRoomId, reason)

    fun addDormRoom(room: DormRoom) =
        academicDormRepository.addDormRoom(room)

    fun updateDormRoom(room: DormRoom) =
        academicDormRepository.updateDormRoom(room)

    fun saveMadinScore(record: MadinScoreRecord) =
        academicDormRepository.saveMadinScore(record)

    fun batchSaveMadinScores(records: List<MadinScoreRecord>) =
        academicDormRepository.batchSaveMadinScores(records)

    fun getMadinScoresForStudent(studentId: String): List<MadinScoreRecord> =
        academicDormRepository.getMadinScoresForStudent(studentId)

    // =========================================================================
    // DELEGATING FACADE METHODS — POCKET MONEY & RFID DOMAIN
    // =========================================================================

    fun ensureRfidCardForStudent(student: Student): StudentRfidCard =
        pocketMoneyRepository.ensureRfidCardForStudent(student)

    fun getStudentBalance(studentId: String): Long =
        pocketMoneyRepository.getStudentBalance(studentId)

    fun getStudentDebt(studentId: String): Long =
        pocketMoneyRepository.getStudentDebt(studentId)

    fun reconcileDebtAfterDeposit(
        depositTransaction: PocketMoneyTransaction,
        context: Context? = appContext
    ): List<PocketMoneyTransaction> =
        pocketMoneyRepository.reconcileDebtAfterDeposit(depositTransaction, context)

    fun reconcileDebtAfterDeposit(
        studentId: String,
        depositAmount: Long,
        actorName: String = _currentUser.value.name,
        depositTxToPersist: PocketMoneyTransaction? = null,
        context: Context? = appContext
    ): List<PocketMoneyTransaction> =
        pocketMoneyRepository.reconcileDebtAfterDeposit(studentId, depositAmount, actorName, depositTxToPersist, context)

    fun reconcileStudentPendingRepayments(
        studentId: String,
        depositAmount: Long,
        actorName: String = _currentUser.value.name,
        context: Context? = appContext
    ): List<PocketMoneyTransaction> =
        pocketMoneyRepository.reconcileStudentPendingRepayments(studentId, depositAmount, actorName, context)

    fun addPocketMoneyAudit(
        studentId: String,
        amount: Long,
        type: PocketMoneyType,
        categoryPurpose: String,
        actorName: String,
        actorRole: String,
        refNo: String,
        notes: String = ""
    ) = pocketMoneyRepository.addPocketMoneyAudit(studentId, amount, type, categoryPurpose, actorName, actorRole, refNo, notes)

    fun processTransactionAtomic(
        studentId: String,
        amount: Long,
        type: PocketMoneyType = PocketMoneyType.OUT,
        purpose: String = "Transaksi Uang Saku",
        recordedBy: String = _currentUser.value.name,
        context: Context? = appContext
    ): PocketMoneyTransaction =
        pocketMoneyRepository.processTransactionAtomic(studentId, amount, type, purpose, recordedBy, context)

    fun processTransactionAtomic(
        transaction: PocketMoneyTransaction,
        context: Context? = appContext
    ): PocketMoneyTransaction =
        pocketMoneyRepository.processTransactionAtomic(transaction, context)

    fun syncPocketMoneyTransactionAtomic(transaction: PocketMoneyTransaction, context: Context? = appContext) =
        pocketMoneyRepository.syncPocketMoneyTransactionAtomic(transaction, context)

    fun topUpPocketMoneyViaDana(studentId: String, amount: Long, payerName: String): PocketMoneyTransaction =
        pocketMoneyRepository.topUpPocketMoneyViaDana(studentId, amount, payerName)

    fun withdrawPocketMoney(studentId: String, amount: Long, purpose: String, recordedBy: String): PocketMoneyTransaction =
        pocketMoneyRepository.withdrawPocketMoney(studentId, amount, purpose, recordedBy)

    fun executeRfidCanteenPurchaseAtomic(
        studentId: String,
        amount: Long,
        itemsSummary: String,
        todayIso: String,
        spentTodayBefore: Long,
        updatedCard: StudentRfidCard,
        cashierName: String,
        referenceNo: String,
        context: Context? = appContext
    ): PocketMoneyTransaction =
        pocketMoneyRepository.executeRfidCanteenPurchaseAtomic(
            studentId = studentId,
            amount = amount,
            itemsSummary = itemsSummary,
            todayIso = todayIso,
            spentTodayBefore = spentTodayBefore,
            updatedCard = updatedCard,
            cashierName = cashierName,
            referenceNo = referenceNo,
            context = context
        )

    fun updatePocketMoneyControlPolicy(config: PocketMoneyControlPolicyConfig) =
        pocketMoneyRepository.updatePocketMoneyControlPolicy(config)

    fun getEffectiveControlPolicyForStudent(studentId: String?): PocketMoneyControlPolicyConfig =
        pocketMoneyRepository.getEffectiveControlPolicyForStudent(studentId)

    fun getEffectiveDailySpendingLimitForStudent(studentId: String, balanceOverride: Long? = null): Long =
        pocketMoneyRepository.getEffectiveDailySpendingLimitForStudent(studentId, balanceOverride)

    fun getEffectiveWeeklySpendingLimitForStudent(studentId: String): Pair<Long, String> =
        pocketMoneyRepository.getEffectiveWeeklySpendingLimitForStudent(studentId)

    fun updateStudentWeeklySpendingLimit(
        studentId: String,
        weeklyLimit: Long,
        isCustomGuardianLimit: Boolean = weeklyLimit != PocketMoneyControlPolicyConfig.DEFAULT_WEEKLY_SPENDING_LIMIT
    ) = pocketMoneyRepository.updateStudentWeeklySpendingLimit(studentId, weeklyLimit, isCustomGuardianLimit)

    fun hasCustomControlPolicyForStudent(studentId: String): Boolean =
        pocketMoneyRepository.hasCustomControlPolicyForStudent(studentId)

    fun updateStudentPocketMoneyControlPolicy(studentId: String, config: PocketMoneyControlPolicyConfig) =
        pocketMoneyRepository.updateStudentPocketMoneyControlPolicy(studentId, config)

    fun resetStudentPocketMoneyControlPolicy(studentId: String) =
        pocketMoneyRepository.resetStudentPocketMoneyControlPolicy(studentId)

    fun evaluateSpendingGuardrailForStudent(
        studentId: String,
        requestedAmount: Long,
        category: PocketMoneySpendingCategory,
        hasUksOrMusyrifApprovalNote: Boolean = false,
        now: Date = Date()
    ): SpendingGuardrailEvaluation =
        pocketMoneyRepository.evaluateSpendingGuardrailForStudent(studentId, requestedAmount, category, hasUksOrMusyrifApprovalNote, now)

    fun isScheduledSchemeAlreadyExecuted(studentId: String, cycleKey: String): Boolean =
        pocketMoneyRepository.isScheduledSchemeAlreadyExecuted(studentId, cycleKey)

    fun executeScheduledDeductionWithPolicy(
        studentId: String,
        scheme: ScheduledDeductionScheme,
        recordedBy: String = _currentUser.value.name,
        cycleKey: String = scheme.resolveCycleKey(),
        scheduledDateOverride: String? = null,
        policyOverride: ShortageHandlingPolicy? = null,
        context: Context? = appContext
    ): ScheduledDeductionExecutionResult =
        pocketMoneyRepository.executeScheduledDeductionWithPolicy(
            studentId, scheme, recordedBy, cycleKey, scheduledDateOverride, policyOverride, context
        )

    fun executeScheduledDeductionBatch(
        scheme: ScheduledDeductionScheme,
        genderFilter: Gender? = null,
        recordedBy: String = _currentUser.value.name,
        cycleKey: String = scheme.resolveCycleKey(),
        context: Context? = appContext
    ): Int =
        pocketMoneyRepository.executeScheduledDeductionBatch(
            scheme, genderFilter, recordedBy, cycleKey, context
        )

    fun executeOverlappingScheduledDeductions(
        studentId: String,
        schemes: List<ScheduledDeductionScheme>,
        recordedBy: String = _currentUser.value.name,
        cycleKeysByScheme: Map<ScheduledDeductionScheme, String> = emptyMap(),
        policyOverride: ShortageHandlingPolicy? = null,
        context: Context? = appContext
    ): List<ScheduledDeductionExecutionResult> =
        pocketMoneyRepository.executeOverlappingScheduledDeductions(
            studentId, schemes, recordedBy, cycleKeysByScheme, policyOverride, context
        )

    fun cancelScheduledPocketMoneyWithdrawal(studentId: String, scheduleLabel: String, recordedBy: String): Long =
        pocketMoneyRepository.cancelScheduledPocketMoneyWithdrawal(studentId, scheduleLabel, recordedBy)

    fun setWeeklyAutoDeduct2rbEnabled(enabled: Boolean) =
        pocketMoneyRepository.setWeeklyAutoDeduct2rbEnabled(enabled)

    fun getCurrentMingguMalamSeninCycleKey(now: Calendar = Calendar.getInstance()): String =
        pocketMoneyRepository.getCurrentMingguMalamSeninCycleKey(now)

    fun getCurrentMingguMalamSeninDisplayLabel(now: Calendar = Calendar.getInstance()): String =
        pocketMoneyRepository.getCurrentMingguMalamSeninDisplayLabel(now)

    fun getNextMingguMalamSeninDisplayLabel(now: Calendar = Calendar.getInstance()): String =
        pocketMoneyRepository.getNextMingguMalamSeninDisplayLabel(now)

    fun isStudentWeeklyKasAutoEnabled(studentId: String): Boolean =
        pocketMoneyRepository.isStudentWeeklyKasAutoEnabled(studentId)

    fun setStudentWeeklyKasAutoEnabled(studentId: String, autoEnabled: Boolean) =
        pocketMoneyRepository.setStudentWeeklyKasAutoEnabled(studentId, autoEnabled)

    fun isStudentDeductedWeekly2rb(
        studentId: String,
        cycleKey: String = getCurrentMingguMalamSeninCycleKey()
    ): Boolean =
        pocketMoneyRepository.isStudentDeductedWeekly2rb(studentId, cycleKey)

    fun deductWeekly2rbForStudent(
        studentId: String,
        recordedBy: String = _currentUser.value.name,
        cycleKey: String = getCurrentMingguMalamSeninCycleKey(),
        isManual: Boolean = false
    ): PocketMoneyTransaction? =
        pocketMoneyRepository.deductWeekly2rbForStudent(studentId, recordedBy, cycleKey, isManual)

    fun executeWeeklyAutoDeduction2rbBatch(
        genderFilter: Gender? = null,
        recordedBy: String = _currentUser.value.name,
        cycleKey: String = getCurrentMingguMalamSeninCycleKey(),
        onlyAutoEnabledStudents: Boolean = false
    ): Int =
        pocketMoneyRepository.executeWeeklyAutoDeduction2rbBatch(genderFilter, recordedBy, cycleKey, onlyAutoEnabledStudents)

    fun cancelWeekly2rbForStudent(
        studentId: String,
        recordedBy: String = _currentUser.value.name,
        cycleKey: String = getCurrentMingguMalamSeninCycleKey()
    ): Boolean =
        pocketMoneyRepository.cancelWeekly2rbForStudent(studentId, recordedBy, cycleKey)

    fun cancelWeekly2rbBatch(
        genderFilter: Gender? = null,
        recordedBy: String = _currentUser.value.name,
        cycleKey: String = getCurrentMingguMalamSeninCycleKey()
    ): Int =
        pocketMoneyRepository.cancelWeekly2rbBatch(genderFilter, recordedBy, cycleKey)

    fun checkAndRunAutoWeekly2rbIfMingguMalamSenin(now: Calendar = Calendar.getInstance()): Int =
        pocketMoneyRepository.checkAndRunAutoWeekly2rbIfMingguMalamSenin(now)

    fun toggleWeekly2rbForStudent(
        studentId: String,
        recordedBy: String = _currentUser.value.name,
        cycleKey: String = getCurrentMingguMalamSeninCycleKey(),
        isManual: Boolean = false
    ): Boolean =
        pocketMoneyRepository.toggleWeekly2rbForStudent(studentId, recordedBy, cycleKey, isManual)

    fun deletePocketMoneyTransaction(
        transactionId: String,
        deletedBy: String = _currentUser.value.name
    ): Boolean =
        pocketMoneyRepository.deletePocketMoneyTransaction(transactionId, deletedBy)

    fun deletePocketMoneyAuditLog(
        auditLogId: String,
        deletedBy: String = _currentUser.value.name
    ): Boolean =
        pocketMoneyRepository.deletePocketMoneyAuditLog(auditLogId, deletedBy)

    fun deleteAllPocketMoneyHistory(
        studentId: String? = null,
        typeFilter: PocketMoneyType? = null,
        deletedBy: String = _currentUser.value.name
    ): Int =
        pocketMoneyRepository.deleteAllPocketMoneyHistory(studentId, typeFilter, deletedBy)

    fun updateRfidCard(card: StudentRfidCard) =
        pocketMoneyRepository.updateRfidCard(card)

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
    ) = pocketMoneyRepository.updateRfidDailyLimit(
        studentId, dailyLimit, singleLimit, allowCanteen, allowCooperative,
        allowLaundry, notifyGuardian, minimumBalanceThreshold, notifyOnLowBalance
    )

    fun toggleRfidCardBlock(studentId: String, isBlocked: Boolean) =
        pocketMoneyRepository.toggleRfidCardBlock(studentId, isBlocked)

    fun resetRfidPin(studentId: String, newPin: String) =
        pocketMoneyRepository.resetRfidPin(studentId, newPin)

    fun deletePocketMoneyAuditLogsPermanent(logIds: Set<String>): Int =
        pocketMoneyRepository.deletePocketMoneyAuditLogsPermanent(logIds)

    fun deleteAllPocketMoneyAuditLogsPermanent(): Int =
        pocketMoneyRepository.deleteAllPocketMoneyAuditLogsPermanent()

    fun updateStudentDailyCanteenLimit(studentId: String, newLimit: Long): Boolean =
        pocketMoneyRepository.updateStudentDailyCanteenLimit(studentId, newLimit)

    fun syncRfidCardToCloud(card: StudentRfidCard) =
        pocketMoneyRepository.syncRfidCardToCloud(card)

    // =========================================================================
    // DELEGATING FACADE METHODS — BILLING & OPERATIONAL FINANCE DOMAIN
    // =========================================================================

    fun consumeAutoSettledGatewayEvent() =
        billingFinanceRepository.consumeAutoSettledGatewayEvent()

    fun createInvoice(invoice: Invoice) =
        billingFinanceRepository.createInvoice(invoice)

    fun updateMonthlyFeeConfig(config: MonthlyFeeConfig) =
        billingFinanceRepository.updateMonthlyFeeConfig(config)

    suspend fun saveTariffToRoom(context: Context? = appContext, entity: MonthlyFeeTariffEntity) =
        billingFinanceRepository.saveTariffToRoom(context, entity)

    suspend fun loadTariffFromRoom(context: Context? = appContext) =
        billingFinanceRepository.loadTariffFromRoom(context)

    fun syncMonthlyTariffToCloud(config: MonthlyFeeConfig) =
        billingFinanceRepository.syncMonthlyTariffToCloud(config)

    fun generateMonthlyInvoicesBatch(config: MonthlyFeeConfig, targetClass: String = "Semua Jenjang"): Int =
        billingFinanceRepository.generateMonthlyInvoicesBatch(config, targetClass)

    fun recordManualTransferReceiptByTreasurer(
        request: ManualTransferReceiptRequest,
        treasurerName: String = _currentUser.value.name
    ): Receipt =
        billingFinanceRepository.recordManualTransferReceiptByTreasurer(request, treasurerName)

    fun initiateDanaPayment(invoice: Invoice, method: PaymentMethod, payerPhone: String): PaymentTransaction =
        billingFinanceRepository.initiateDanaPayment(invoice, method, payerPhone)

    fun completePayment(transactionId: String): Receipt? =
        billingFinanceRepository.completePayment(transactionId)

    fun submitPaymentProof(proof: PaymentProofSubmission) =
        billingFinanceRepository.submitPaymentProof(proof)

    fun verifyPaymentProof(proofId: String, isApproved: Boolean, verifiedBy: String = "Bendahara") =
        billingFinanceRepository.verifyPaymentProof(proofId, isApproved, verifiedBy)

    fun payInvoiceWithPocketMoneyBalance(
        invoiceId: String,
        actorName: String = _currentUser.value.name
    ): Receipt? =
        billingFinanceRepository.payInvoiceWithPocketMoneyBalance(invoiceId, actorName)

    fun autoDebitAllEligibleInvoices(actorName: String = _currentUser.value.name): Int =
        billingFinanceRepository.autoDebitAllEligibleInvoices(actorName)

    fun approveAllPendingPaymentProofs(verifiedBy: String = _currentUser.value.name): Int =
        billingFinanceRepository.approveAllPendingPaymentProofs(verifiedBy)

    fun addOperationalExpense(expense: OperationalExpense) =
        billingFinanceRepository.addOperationalExpense(expense)

    fun upsertOperationalExpense(
        expense: OperationalExpense,
        recordAuditLog: Boolean = false
    ) = billingFinanceRepository.upsertOperationalExpense(expense, recordAuditLog)

    fun syncDapurSantriPlanToFinanceAndCloud(
        context: Context? = appContext,
        dapurState: DapurSantriUiState,
        recordAuditLog: Boolean = false
    ) {
        val ctx = context?.applicationContext ?: appContext
        val actor = _currentUser.value.name.ifBlank { "Pengelola Dapur Santri" }
        DapurSantriStore.buildOperationalExpense(dapurState, recordedBy = actor)?.let { exp ->
            billingFinanceRepository.upsertOperationalExpense(exp, recordAuditLog = recordAuditLog)
        }
        if (ctx != null) {
            ioScope.launch {
                runCatching {
                    getOrCreateFirestoreSimpRepo(ctx)?.syncDapurSantriSnapshotToFirestore()
                }
            }
        }
    }

    fun deleteOperationalExpense(id: String) =
        billingFinanceRepository.deleteOperationalExpense(id)

    fun getOperationalCashflowSummary(): OperationalCashflowSummary =
        billingFinanceRepository.getOperationalCashflowSummary()

    fun getWeekly2rbMalamSeninPoolSummary(): Weekly2rbPoolSummary =
        billingFinanceRepository.getWeekly2rbMalamSeninPoolSummary()

    suspend fun createMidtransGatewayCheckout(
        invoice: Invoice,
        payerPhone: String,
        payerEmail: String = "",
        channel: GatewayChannel = GatewayChannel.SNAP_ALL
    ): Result<PaymentGatewayTransaction> =
        billingFinanceRepository.createMidtransGatewayCheckout(invoice, payerPhone, payerEmail, channel)

    suspend fun refreshMidtransGatewayStatus(
        orderId: String
    ): Result<Pair<GatewayTransactionStatus, Receipt?>> =
        billingFinanceRepository.refreshMidtransGatewayStatus(orderId)

    fun recordGatewayTransaction(tx: PaymentGatewayTransaction) =
        billingFinanceRepository.recordGatewayTransaction(tx)

    fun reconcileSettledGatewayTransaction(
        orderId: String,
        newStatus: GatewayTransactionStatus
    ): Receipt? =
        billingFinanceRepository.reconcileSettledGatewayTransaction(orderId, newStatus)

    fun syncOperationalExpenseToCloud(expense: OperationalExpense) =
        billingFinanceRepository.syncOperationalExpenseToCloud(expense)

    fun syncReceiptToCloud(receipt: Receipt) =
        billingFinanceRepository.syncReceiptToCloud(receipt)

    fun syncPaymentGatewayTransactionToCloud(tx: PaymentGatewayTransaction) =
        billingFinanceRepository.syncPaymentGatewayTransactionToCloud(tx)

    // =========================================================================
    // DELEGATING FACADE METHODS — ATTENDANCE, DISCIPLINE, LEAVE, HEALTH & MUDIK
    // =========================================================================

    fun canonicalAttendanceSessionKey(sessionName: String): String =
        attendanceDisciplineRepository.canonicalAttendanceSessionKey(sessionName)

    fun canonicalAttendanceDateKey(date: String): String =
        attendanceDisciplineRepository.canonicalAttendanceDateKey(date)

    fun buildPermanentAttendanceId(studentId: String, sessionName: String, date: String): String =
        attendanceDisciplineRepository.buildPermanentAttendanceId(studentId, sessionName, date)

    fun buildPermanentMadinAttendanceId(studentId: String, className: String, sessionId: String, date: String): String =
        attendanceDisciplineRepository.buildPermanentMadinAttendanceId(studentId, className, sessionId, date)

    fun permanentAttendanceStatusKey(studentId: String, sessionName: String): String =
        attendanceDisciplineRepository.permanentAttendanceStatusKey(studentId, sessionName)

    fun permanentMadinStatusKey(studentId: String, className: String, sessionId: String): String =
        attendanceDisciplineRepository.permanentMadinStatusKey(studentId, className, sessionId)

    fun resolvePermanentAttendanceStatus(studentId: String, sessionName: String, date: String): AttendanceStatus? =
        attendanceDisciplineRepository.resolvePermanentAttendanceStatus(studentId, sessionName, date)

    fun resolvePermanentMadinStatus(studentId: String, className: String, sessionId: String, date: String): AttendanceStatus? =
        attendanceDisciplineRepository.resolvePermanentMadinStatus(studentId, className, sessionId, date)

    fun upsertPermanentAttendanceStatus(record: AttendanceRecord, recordAuditLog: Boolean = false) =
        attendanceDisciplineRepository.upsertPermanentAttendanceStatus(record, recordAuditLog)

    fun upsertPermanentMadinAttendanceStatus(record: MadinAttendanceRecord, recordAuditLog: Boolean = false) =
        attendanceDisciplineRepository.upsertPermanentMadinAttendanceStatus(record, recordAuditLog)

    fun recordAttendance(records: List<AttendanceRecord>) =
        attendanceDisciplineRepository.recordAttendance(records)

    fun updateAttendanceStatus(recordId: String, newStatus: AttendanceStatus, notes: String? = null) =
        attendanceDisciplineRepository.updateAttendanceStatus(recordId, newStatus, notes)

    fun deleteAttendanceRecord(recordId: String) =
        attendanceDisciplineRepository.deleteAttendanceRecord(recordId)

    fun submitLeaveRequest(request: LeaveRequest) =
        attendanceDisciplineRepository.submitLeaveRequest(request)

    fun updateLeaveStatus(requestId: String, newStatus: LeaveStatus, notes: String?) =
        attendanceDisciplineRepository.updateLeaveStatus(requestId, newStatus, notes)

    fun markLeaveReturned(
        requestId: String,
        returnedAtMillis: Long = System.currentTimeMillis(),
        notes: String? = null
    ): LeaveRequest? = attendanceDisciplineRepository.markLeaveReturned(requestId, returnedAtMillis, notes)

    fun recordLeaveOverstayViolation(
        request: LeaveRequest,
        overdueMinutes: Long = 60L,
        recordedBy: String? = null
    ): DisciplineViolationItem = attendanceDisciplineRepository.recordLeaveOverstayViolation(request, overdueMinutes, recordedBy)

    fun evaluateActiveLeaveDeadlines(
        nowMillis: Long = System.currentTimeMillis(),
        toleranceMinutes: Int = com.example.service.LeaveRequestNotificationService.DEFAULT_OVERSTAY_TOLERANCE_MINUTES,
        autoRecordOverstayToTakziran: Boolean = false
    ): List<LeaveDeadlineEvaluation> = attendanceDisciplineRepository.evaluateActiveLeaveDeadlines(
        nowMillis = nowMillis,
        toleranceMinutes = toleranceMinutes,
        autoRecordOverstayToTakziran = autoRecordOverstayToTakziran
    )

    fun recordMadinAttendance(records: List<MadinAttendanceRecord>) =
        attendanceDisciplineRepository.recordMadinAttendance(records)

    fun recordJamaahAttendance(records: List<AttendanceRecord>) =
        attendanceDisciplineRepository.recordJamaahAttendance(records)

    fun setAutoFillAttendanceEnabled(enabled: Boolean) =
        attendanceDisciplineRepository.setAutoFillAttendanceEnabled(enabled)

    fun updateAttendanceWindowSettings(
        isEnabled: Boolean,
        durationMinutes: Int,
        allowAdminOverride: Boolean = attendanceWindowSettings.value.allowAdminOverride
    ) = attendanceDisciplineRepository.updateAttendanceWindowSettings(isEnabled, durationMinutes, allowAdminOverride)

    fun recordWorkManagerCheckResult(
        filledSessionsCount: Int,
        triggerSource: String = "WorkManager Periodik (Setiap 2 Jam)",
        customMessage: String? = null
    ) = attendanceDisciplineRepository.recordWorkManagerCheckResult(filledSessionsCount, triggerSource, customMessage)

    fun executeAutoFillOverdueAttendanceWithSummary(
        forceAllToday: Boolean = false,
        triggerSource: String = "WorkManager Periodik (Setiap 2 Jam)"
    ): AutoFillAttendanceSummaryEvent? =
        attendanceDisciplineRepository.executeAutoFillOverdueAttendanceWithSummary(forceAllToday, triggerSource)

    fun ensureTodayDefaultHadirAttendance(
        triggerSource: String = "Otomatis Hadir Hari Ini"
    ): Int =
        attendanceDisciplineRepository.ensureTodayDefaultHadirAttendance(triggerSource)

    fun getOverdueUnrecordedActivities(forceAllToday: Boolean = false): List<String> =
        attendanceDisciplineRepository.getOverdueUnrecordedActivities(forceAllToday)

    fun checkAndAutoFillOverdueAttendance(
        forceAllToday: Boolean = false,
        triggerSource: String = "Pemeriksaan Otomatis (Batas 2 Jam)"
    ): Int =
        attendanceDisciplineRepository.checkAndAutoFillOverdueAttendance(forceAllToday, triggerSource)

    fun autoFillSingleActivity(activityId: String): Boolean =
        attendanceDisciplineRepository.autoFillSingleActivity(activityId)

    fun refreshAutoFillActivityStatuses() =
        attendanceDisciplineRepository.refreshAutoFillActivityStatuses()

    fun addHealthRecord(record: HealthRecord) =
        attendanceDisciplineRepository.addHealthRecord(record)

    fun updateHealthRecordStatus(recordId: String, newStatus: HealthStatus, nurseNotes: String = "") =
        attendanceDisciplineRepository.updateHealthRecordStatus(recordId, newStatus, nurseNotes)

    fun addDisciplineViolation(violation: DisciplineViolationItem) =
        attendanceDisciplineRepository.addDisciplineViolation(violation)

    fun addDisciplineAchievement(achievement: DisciplineAchievementItem) =
        attendanceDisciplineRepository.addDisciplineAchievement(achievement)

    fun syncDisciplineViolationToCloud(violation: DisciplineViolationItem) =
        attendanceDisciplineRepository.syncDisciplineViolationToCloud(violation)

    fun syncDisciplineAchievementToCloud(achievement: DisciplineAchievementItem) =
        attendanceDisciplineRepository.syncDisciplineAchievementToCloud(achievement)

    fun fetchDisciplineRecordsFromFirestore(onComplete: (Boolean) -> Unit = {}) =
        attendanceDisciplineRepository.fetchDisciplineRecordsFromFirestore(onComplete)

    fun getStudentDisciplineSummary(studentId: String): StudentDisciplineSummary =
        attendanceDisciplineRepository.getStudentDisciplineSummary(studentId)

    fun getStudentActivityScore(studentId: String): StudentActivityScore =
        attendanceDisciplineRepository.getStudentActivityScore(studentId)

    fun getAllStudentActivityScores(): List<StudentActivityScore> =
        attendanceDisciplineRepository.getAllStudentActivityScores()

    fun assignTakziran(
        studentId: String,
        punishmentDescription: String,
        assignedBy: String = _currentUser.value.name,
        notes: String = ""
    ): TakziranItem =
        attendanceDisciplineRepository.assignTakziran(studentId, punishmentDescription, assignedBy, notes)

    fun updateTakziranStatus(takziranId: String, newStatus: TakziranStatus, notes: String = "") =
        attendanceDisciplineRepository.updateTakziranStatus(takziranId, newStatus, notes)

    fun updateDisciplineSanctionStatus(
        recordId: String,
        newStatus: TakziranSanctionStatus,
        verifierName: String = _currentUser.value.name,
        verifierRole: String = _currentUser.value.role.title,
        completionNote: String = ""
    ): DisciplineViolationItem? = attendanceDisciplineRepository.updateDisciplineSanctionStatus(
        recordId = recordId,
        newStatus = newStatus,
        verifierName = verifierName,
        verifierRole = verifierRole,
        completionNote = completionNote
    )

    fun markDisciplineSanctionCompleted(
        recordId: String,
        verifierName: String = _currentUser.value.name,
        verifierRole: String = _currentUser.value.role.title,
        completionNote: String = ""
    ): DisciplineViolationItem? = attendanceDisciplineRepository.markDisciplineSanctionCompleted(
        recordId = recordId,
        verifierName = verifierName,
        verifierRole = verifierRole,
        completionNote = completionNote
    )

    fun reportPiketViolation(
        assignment: DormPiketAssignment,
        absentStudentNames: List<String> = assignment.assignedStudents,
        notes: String = ""
    ): List<DisciplineViolationItem> = attendanceDisciplineRepository.reportPiketViolation(
        assignment = assignment,
        absentStudentNames = absentStudentNames,
        notes = notes
    )

    fun updateCustomScoreModifier(studentId: String, modifier: Double) =
        attendanceDisciplineRepository.updateCustomScoreModifier(studentId, modifier)

    fun updateLaundryStatus(itemId: String, newStatus: LaundryStatus) =
        attendanceDisciplineRepository.updateLaundryStatus(itemId, newStatus)

    fun addLaundryItem(item: LaundryItem) =
        attendanceDisciplineRepository.addLaundryItem(item)

    fun getGuardianAttendanceSummary(studentId: String): GuardianStudentAttendanceSummary =
        attendanceDisciplineRepository.getGuardianAttendanceSummary(studentId)

    fun recordSchoolAttendance(records: List<SchoolAttendanceRecord>) =
        attendanceDisciplineRepository.recordSchoolAttendance(records)

    fun addConsulateRegion(region: ConsulateRegion) =
        attendanceDisciplineRepository.addConsulateRegion(region)

    fun addMudikFleet(fleet: MudikFleet) =
        attendanceDisciplineRepository.addMudikFleet(fleet)

    fun updateMudikFleetStatus(fleetId: String, status: MudikFleetStatus) =
        attendanceDisciplineRepository.updateMudikFleetStatus(fleetId, status)

    fun addMudikPassenger(passenger: MudikPassenger): Boolean =
        attendanceDisciplineRepository.addMudikPassenger(passenger)

    fun deleteMudikPassenger(passengerId: String) =
        attendanceDisciplineRepository.deleteMudikPassenger(passengerId)

    fun togglePassengerBoarding(passengerId: String) =
        attendanceDisciplineRepository.togglePassengerBoarding(passengerId)

    fun togglePassengerPayment(passengerId: String) =
        attendanceDisciplineRepository.togglePassengerPayment(passengerId)

    fun getPassengersForFleet(fleetId: String): List<MudikPassenger> =
        attendanceDisciplineRepository.getPassengersForFleet(fleetId)

    fun updateMudikFleetLocation(
        fleetId: String,
        latitude: Double?,
        longitude: Double?,
        speedKmh: Double = 0.0,
        headingDeg: Float = 0f,
        accuracyMeters: Float = 0f,
        checkpoint: String? = null,
        isGpsLive: Boolean,
        trackedByUser: String = _currentUser.value.name
    ) = attendanceDisciplineRepository.updateMudikFleetLocation(
        fleetId, latitude, longitude, speedKmh, headingDeg, accuracyMeters, checkpoint, isGpsLive, trackedByUser
    )

    fun syncAttendanceToCloud(record: AttendanceRecord) =
        attendanceDisciplineRepository.syncAttendanceToCloud(record)

    fun syncAttendanceBatchToCloud(records: List<AttendanceRecord>, onComplete: (Boolean) -> Unit = {}) =
        attendanceDisciplineRepository.syncAttendanceBatchToCloud(records, onComplete)

    fun syncMadinAttendanceBatchToCloud(records: List<MadinAttendanceRecord>, onComplete: (Boolean) -> Unit = {}) =
        attendanceDisciplineRepository.syncMadinAttendanceBatchToCloud(records, onComplete)

    fun syncSchoolAttendanceBatchToCloud(records: List<SchoolAttendanceRecord>, onComplete: (Boolean) -> Unit = {}) =
        attendanceDisciplineRepository.syncSchoolAttendanceBatchToCloud(records, onComplete)

    fun syncWeeklyAttendanceArchiveToCloud(archive: WeeklyAttendanceArchive) =
        attendanceDisciplineRepository.syncWeeklyAttendanceArchiveToCloud(archive)

    fun syncTakziranToCloud(takziran: TakziranItem) =
        attendanceDisciplineRepository.syncTakziranToCloud(takziran)

    fun processSundayAttendanceResetAndTakziran(): WeeklyAttendanceArchive =
        attendanceDisciplineRepository.processSundayAttendanceResetAndTakziran()

    fun syncHealthRecordToCloud(record: HealthRecord) =
        attendanceDisciplineRepository.syncHealthRecordToCloud(record)

    fun syncLaundryItemToCloud(item: LaundryItem) =
        attendanceDisciplineRepository.syncLaundryItemToCloud(item)

    fun syncConsulateRegionToCloud(region: ConsulateRegion) =
        attendanceDisciplineRepository.syncConsulateRegionToCloud(region)

    fun syncMudikFleetToCloud(fleet: MudikFleet) =
        attendanceDisciplineRepository.syncMudikFleetToCloud(fleet)

    fun syncMudikPassengerToCloud(passenger: MudikPassenger) =
        attendanceDisciplineRepository.syncMudikPassengerToCloud(passenger)

    companion object {
        @Volatile
        private var INSTANCE: SimpRepository? = null

        fun getInstanceOrNull(): SimpRepository? = INSTANCE

        private val NON_ALNUM_SESSION_REGEX = Regex("[^a-z0-9]+")

        fun canonicalSessionKey(sessionName: String): String {
            val normalized = sessionName.trim().lowercase(Locale.ROOT)
            return when (normalized) {
                "absen malam", "absensi asrama malam" -> "absen_malam"
                "kajian malam", "kajian kitab malam" -> "kajian_malam"
                else -> normalized.replace(NON_ALNUM_SESSION_REGEX, "_").trim('_').ifBlank { "sesi" }
            }
        }

        fun getInstance(context: Context? = null): SimpRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: run {
                    val repo = SimpRepository()
                    INSTANCE = repo
                    context?.let { ctx: Context -> repo.initializeContext(ctx) }
                    repo
                }
            }
        }

        val JAKARTA_TIME_ZONE: java.util.TimeZone = java.util.TimeZone.getTimeZone("Asia/Jakarta")
        private val idLocale: Locale = Locale.forLanguageTag("id-ID")
        private val cachedDateFormatter: ThreadLocal<SimpleDateFormat> = ThreadLocal.withInitial {
            SimpleDateFormat("dd MMM yyyy", idLocale).apply {
                timeZone = JAKARTA_TIME_ZONE
            }
        }
        private val cachedIsoDateFormatter: ThreadLocal<SimpleDateFormat> = ThreadLocal.withInitial {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = JAKARTA_TIME_ZONE
            }
        }
        private val cachedRupiahFormatter: ThreadLocal<NumberFormat> = ThreadLocal.withInitial {
            NumberFormat.getNumberInstance(idLocale)
        }

        fun currentDateFormatted(): String {
            val fmt = cachedDateFormatter.get() ?: SimpleDateFormat("dd MMM yyyy", idLocale).apply {
                timeZone = JAKARTA_TIME_ZONE
            }
            return fmt.format(Date())
        }

        fun currentDateKeyJakarta(nowMillis: Long = System.currentTimeMillis()): String {
            val fmt = cachedIsoDateFormatter.get() ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = JAKARTA_TIME_ZONE
            }
            return fmt.format(Date(nowMillis))
        }

        fun relativeDateLabelJakarta(
            dateKey: String,
            nowMillis: Long = System.currentTimeMillis()
        ): String {
            val clean = dateKey.trim()
            if (clean.isEmpty()) return "-"
            val todayKey = currentDateKeyJakarta(nowMillis)
            val yesterdayCal = java.util.Calendar.getInstance(JAKARTA_TIME_ZONE).apply {
                timeInMillis = nowMillis
                add(java.util.Calendar.DAY_OF_YEAR, -1)
            }
            val yesterdayKey = currentDateKeyJakarta(yesterdayCal.timeInMillis)
            return when (clean) {
                todayKey -> "Hari ini"
                yesterdayKey -> "Kemarin"
                else -> runCatching {
                    val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                        isLenient = false
                        timeZone = JAKARTA_TIME_ZONE
                    }
                    val parsed = parser.parse(clean) ?: return@runCatching clean
                    SimpleDateFormat("dd MMM yyyy", idLocale).apply {
                        timeZone = JAKARTA_TIME_ZONE
                    }.format(parsed)
                }.getOrDefault(clean)
            }
        }

        fun resolveClassIdFromName(className: String): String {
            val clean = className.trim()
            return when {
                clean.contains("4", ignoreCase = true) || clean.contains("Jami", ignoreCase = true) -> "cls_04"
                clean.contains("3", ignoreCase = true) || clean.contains("Ulya", ignoreCase = true) -> "cls_03"
                clean.contains("2", ignoreCase = true) || clean.contains("Wustho", ignoreCase = true) -> "cls_02"
                clean.contains("1", ignoreCase = true) || clean.contains("Ula", ignoreCase = true) -> "cls_01"
                else -> "cls_01"
            }
        }

        fun resolveRoomIdFromName(roomName: String, gender: Gender = Gender.PUTRA): String {
            val clean = roomName.trim()
            return when {
                clean.contains("Abu Bakar", ignoreCase = true) -> "room_01"
                clean.contains("Umar", ignoreCase = true) && !clean.contains("Hafshah", ignoreCase = true) -> "room_02"
                clean.contains("Utsman", ignoreCase = true) || clean.contains("Usman", ignoreCase = true) -> "room_03"
                clean.contains("Ali", ignoreCase = true) -> "room_04"
                clean.contains("Khadijah", ignoreCase = true) || clean.contains("Fatimah", ignoreCase = true) -> "room_05"
                clean.contains("Aisyah", ignoreCase = true) -> "room_06"
                clean.contains("Hafshah", ignoreCase = true) -> "room_07"
                clean.contains("Salamah", ignoreCase = true) -> "room_08"
                gender == Gender.PUTRI -> "room_05"
                else -> "room_01"
            }
        }

        fun hashPassword(plainText: String): String = PasswordHasher.hashPbkdf2(plainText)

        fun formatRupiah(amount: Long): String {
            val formatter = cachedRupiahFormatter.get() ?: NumberFormat.getNumberInstance(idLocale)
            return "Rp " + formatter.format(amount)
        }
    }
}
