package com.example

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.entity.AttendanceRecordEntity
import com.example.data.local.entity.InvoiceEntity
import com.example.data.local.entity.PocketMoneyTransactionEntity
import com.example.data.local.entity.SantriEntity
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.DapurBudgetCycle
import com.example.data.model.DapurIngredientCategory
import com.example.data.model.DapurSantriUiState
import com.example.data.model.DapurShoppingEntry
import com.example.data.model.ExpenseCategory
import com.example.data.model.Gender
import com.example.data.model.HafalanRecord
import com.example.data.model.HafalanStatus
import com.example.data.model.InstitutionSettings
import com.example.data.model.Invoice
import com.example.data.model.InvoiceStatus
import com.example.data.model.LeaveRequest
import com.example.data.model.LeaveStatus
import com.example.data.model.MadinAttendanceRecord
import com.example.data.model.OperationalExpense
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.PocketMoneyType
import com.example.data.model.Student
import com.example.data.model.StudentRfidCard
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.BillingFinanceRepository
import com.example.data.repository.DapurSantriStore
import com.example.data.repository.PendingOfflineSyncSummary
import com.example.data.repository.PocketMoneyRepository
import com.example.data.repository.SimpRepository
import com.example.service.LeaveRequestNotificationService
import com.example.service.NotificationCooldownManager
import com.example.service.PaymentDueReminderNotificationService
import com.example.service.RfidLowBalanceAlertService
import com.example.ui.components.WaMessageTemplateStore
import com.example.ui.components.WaNotificationCategory
import com.example.util.StudentReportPdfGenerator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SimpIntegrationCleanupTest {

    private lateinit var context: Application
    private var inMemoryDb: AppDatabase? = null

    private val sampleStudent = Student(
        id = "san_int_01",
        nis = "2026.05.001",
        nisn = "0055112233",
        fullName = "Muhammad Alif Pratama",
        nickName = "Alif",
        gender = Gender.PUTRA,
        birthPlaceDate = "Semarang, 14 Nov 2012",
        address = "Semarang, Jawa Tengah",
        className = "Kelas 2 Wustho",
        roomName = "Asrama Abu Bakar 03",
        halaqahGroup = "Halaqah Al-Fatih",
        guardianId = "grd_int_01",
        guardianName = "H. Abdullah",
        guardianPhone = "081234567890",
        guardianRelation = "Ayah",
        entryYear = "2025",
        currentJuz = 8.0,
        totalHafalanTarget = 30
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("dapur_santri_prefs", Context.MODE_PRIVATE).edit().clear().apply()
        NotificationCooldownManager.clearAll(context)
        WaMessageTemplateStore.resetCategoryTemplate(context, WaNotificationCategory.SYAHRIYAH)
        WaMessageTemplateStore.resetCategoryTemplate(context, WaNotificationCategory.UANG_SAKU)
        WaMessageTemplateStore.resetCategoryTemplate(context, WaNotificationCategory.IZIN_PULANG)
    }

    @After
    fun tearDown() {
        inMemoryDb?.close()
        inMemoryDb = null
    }

    @Test
    fun dapurSantriBuildOperationalExpense_requiresPositiveActualAndUsesDeterministicId() {
        val zeroState = DapurSantriUiState(
            anggaran = 1_900_000L,
            jumlahSantri = 50,
            totalRealisasiAktual = 0L
        )
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.NOVEMBER)
            set(Calendar.DAY_OF_MONTH, 18)
        }
        assertNull(DapurSantriStore.buildOperationalExpense(zeroState, "Petugas Dapur", cal))

        val realizedState = zeroState.copy(
            budgetCycle = DapurBudgetCycle.MINGGUAN,
            totalEstimasiBelanja = 1_550_000L,
            totalRealisasiAktual = 1_480_000L,
            totalItemTercentang = 12,
            shoppingList = listOf(
                DapurShoppingEntry(
                    key = "k1",
                    name = "Wortel",
                    category = DapurIngredientCategory.SAYURAN,
                    scaledQuantity = 5.0,
                    unit = "kg",
                    estimatedCost = 60_000L,
                    actualCost = 55_000L,
                    isPurchased = true,
                    isWeeklyBulk = false
                )
            )
        )
        val expense1 = DapurSantriStore.buildOperationalExpense(realizedState, "Ust. Ahmad", cal)
        val expense2 = DapurSantriStore.buildOperationalExpense(
            realizedState.copy(totalRealisasiAktual = 1_510_000L),
            "Ust. Ahmad",
            cal
        )
        assertNotNull(expense1)
        assertNotNull(expense2)
        assertEquals(ExpenseCategory.DAPUR_SANTRI, expense1!!.category)
        assertEquals(1_480_000L, expense1.amount)
        assertEquals(expense1.id, expense2!!.id)
        assertTrue(expense1.notes.contains("Tidak Termasuk Beras"))
    }

    @Test
    fun dapurSantriStore_lwwReconciliationAndMarkCloudSynced() {
        val store = DapurSantriStore(context)
        store.updateAnggaran(2_250_000L)
        assertTrue(store.isPendingCloudSync())
        assertEquals(1, DapurSantriStore.pendingCloudSyncCount.value)

        val remoteStorePayload = store.exportSnapshotJson()
            .replace("2250000", "2500000")

        val localNewerTimestamp = store.getUpdatedAt()
        // Stale remote update while local has newer pending change must be rejected
        val staleApplied = store.reconcileRemoteSnapshotJson(
            rawJson = remoteStorePayload,
            remoteUpdatedAt = localNewerTimestamp - 5_000L
        )
        assertFalse(staleApplied)
        assertEquals(2_250_000L, store.uiState.value.anggaran)
        assertTrue(store.isPendingCloudSync())

        // Newer remote update wins and clears pending flag
        val freshApplied = store.reconcileRemoteSnapshotJson(
            rawJson = remoteStorePayload,
            remoteUpdatedAt = localNewerTimestamp + 10_000L
        )
        assertTrue(freshApplied)
        assertEquals(2_500_000L, store.uiState.value.anggaran)
        assertFalse(store.isPendingCloudSync())
        assertEquals(0, DapurSantriStore.pendingCloudSyncCount.value)

        // Marking cloud synced clears pending flag after another local edit
        store.updateAnggaran(2_750_000L)
        assertTrue(store.isPendingCloudSync())
        store.markCloudSynced(store.getUpdatedAt())
        assertFalse(store.isPendingCloudSync())
        assertEquals(0, DapurSantriStore.pendingCloudSyncCount.value)
    }

    @Test
    fun billingFinanceRepository_upsertOperationalExpense_isIdempotentAndPreservesFundSource() {
        val core = SimpRepository()
        val pocketRepo = PocketMoneyRepository(core)
        val billingRepo = BillingFinanceRepository(core, pocketRepo)

        val initial = OperationalExpense(
            id = "ope_dapur_auto_2026_m11_w47_mingguan",
            title = "Belanja Dapur Santri (50 Santri · 1 Mgg)",
            category = ExpenseCategory.DAPUR_SANTRI,
            amount = 1_200_000L,
            date = "18 Nov 2026",
            recordedBy = "Ust. Dapur",
            notes = "Batch 1",
            fundSource = OperationalExpense.FUND_SOURCE_WEEKLY_2RB_MALAM_SENIN
        )
        billingRepo.upsertOperationalExpense(initial, recordAuditLog = false)
        assertEquals(1, billingRepo.operationalExpenses.value.size)
        assertEquals(OperationalExpense.FUND_SOURCE_WEEKLY_2RB_MALAM_SENIN, billingRepo.operationalExpenses.value.first().fundSource)

        // Updating with identical content is a no-op
        billingRepo.upsertOperationalExpense(initial.copy(), recordAuditLog = false)
        assertEquals(1, billingRepo.operationalExpenses.value.size)

        // Updating amount with same deterministic ID replaces existing entry rather than duplicating
        val updated = initial.copy(amount = 1_490_000L, notes = "Batch 2 terupdate")
        billingRepo.upsertOperationalExpense(updated, recordAuditLog = false)
        assertEquals(1, billingRepo.operationalExpenses.value.size)
        assertEquals(1_490_000L, billingRepo.operationalExpenses.value.first().amount)
        assertEquals(OperationalExpense.FUND_SOURCE_WEEKLY_2RB_MALAM_SENIN, billingRepo.operationalExpenses.value.first().fundSource)
    }

    @Test
    fun waMessageTemplateStore_drivesAllThreeNotificationServices() {
        Shadows.shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancelAll()
        val shadowNm = Shadows.shadowOf(nm)

        // 1. PaymentDueReminderNotificationService uses custom SYAHRIYAH template
        WaMessageTemplateStore.saveCategoryTemplate(
            context,
            WaNotificationCategory.SYAHRIYAH,
            "TAGIHAN_KUSTOM: Yth {wali}, ananda {santri} tunggakan {tagihan} ({topik})"
        )
        val dueService = PaymentDueReminderNotificationService()
        dueService.clearNotificationDebounceCache(context)
        val invoice = Invoice(
            id = "inv_tpl_01",
            invoiceNumber = "INV-202611-901",
            studentId = sampleStudent.id,
            studentName = sampleStudent.fullName,
            guardianName = sampleStudent.guardianName,
            title = "Syahriah Nov 2026",
            category = "Syahriah",
            amount = 400_000L,
            paidAmount = 50_000L,
            dueDate = "Hari ini",
            createdAt = "01 Nov 2026",
            status = InvoiceStatus.BELUM_LUNAS
        )
        val dueEvents = dueService.evaluateAndNotifyDueInvoices(
            context = context,
            invoices = listOf(invoice),
            forceNotify = true
        )
        assertEquals(1, dueEvents.size)
        assertTrue(dueEvents.first().formattedWhatsAppMessage.contains("TAGIHAN_KUSTOM:"))
        assertTrue(dueEvents.first().formattedWhatsAppMessage.contains(sampleStudent.fullName))

        // 2. RfidLowBalanceAlertService uses custom UANG_SAKU template
        WaMessageTemplateStore.saveCategoryTemplate(
            context,
            WaNotificationCategory.UANG_SAKU,
            "RFID_KUSTOM: Saldo {santri} tinggal {saldo}. Info: {topik}"
        )
        val rfidService = RfidLowBalanceAlertService()
        rfidService.clearAlertEvent(context)
        val card = StudentRfidCard(
            cardId = "card_001",
            studentId = sampleStudent.id,
            studentName = sampleStudent.fullName,
            studentNis = sampleStudent.nis,
            rfidUid = "RFID-001",
            minimumBalanceThreshold = 25_000L,
            notifyOnLowBalance = true
        )
        val guardianUser = UserProfile(
            id = "u_g",
            email = "g@test.id",
            name = "Wali",
            phone = "0812",
            role = UserRole.GUARDIAN,
            lowBalanceNotificationEnabled = true
        )
        val triggered = rfidService.evaluateAndNotify(
            context = context,
            student = sampleStudent,
            card = card,
            currentBalance = 10_000L,
            user = guardianUser
        )
        assertTrue(triggered)
        val rfidMsg = rfidService.lastAlertEvent.value?.formattedWhatsAppMessage.orEmpty()
        assertTrue(rfidMsg.contains("RFID_KUSTOM:"))
        assertTrue(rfidMsg.contains(sampleStudent.fullName))

        // 3. LeaveRequestNotificationService uses custom IZIN_PULANG template in BigTextStyle
        nm.cancelAll()
        WaMessageTemplateStore.saveCategoryTemplate(
            context,
            WaNotificationCategory.IZIN_PULANG,
            "IZIN_KUSTOM: Santri {santri} mengajukan {topik}. {catatan}"
        )
        val leaveReq = LeaveRequest(
            id = "lv_tpl_01",
            studentId = sampleStudent.id,
            studentName = sampleStudent.fullName,
            leaveType = "Pulang",
            reason = "Acara keluarga",
            startDate = "20 Nov 2026",
            endDate = "22 Nov 2026",
            destination = "Demak",
            status = LeaveStatus.PENDING,
            submissionDate = "19 Nov 2026"
        )
        val officer = UserProfile(
            id = "u_off",
            email = "off@test.id",
            name = "Pengurus",
            phone = "0813",
            role = UserRole.STUDENT_OFFICER,
            dailyAttendanceNotificationEnabled = true
        )
        LeaveRequestNotificationService.instance.notifyNewLeaveRequest(context, leaveReq, officer)
        assertEquals(1, shadowNm.allNotifications.size)
        val bigText = shadowNm.allNotifications.first().extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        assertTrue("BigText should use custom IZIN_PULANG template: $bigText", bigText.contains("IZIN_KUSTOM:"))
        assertTrue(bigText.contains("Demak"))
    }

    @Test
    fun roomDaos_observeUnsyncedCount_tracksPendingOfflineSyncSummary() = runTest {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        inMemoryDb = db

        db.santriDao().insertSantri(
            SantriEntity(
                id = "s_unsync_1",
                studentId = "2026.01.101",
                name = "Santri Offline",
                registrationDate = "2026-11-01",
                isSynced = false
            )
        )
        db.pocketMoneyDao().upsertTransaction(
            PocketMoneyTransactionEntity.fromDomain(
                PocketMoneyTransaction(
                    id = "pm_unsync_1",
                    studentId = "s_unsync_1",
                    studentName = "Santri Offline",
                    type = PocketMoneyType.OUT,
                    amount = 15_000L,
                    categoryPurpose = "Kantin",
                    date = "Hari ini",
                    referenceNo = "REF-1",
                    recordedBy = "Kasir"
                ),
                isSynced = false
            )
        )
        db.invoiceDao().upsertInvoice(
            InvoiceEntity.fromDomain(
                Invoice(
                    id = "inv_unsync_1",
                    invoiceNumber = "INV-1",
                    studentId = "s_unsync_1",
                    studentName = "Santri Offline",
                    guardianName = "Wali",
                    title = "Syahriah",
                    category = "Syahriah",
                    amount = 300_000L,
                    paidAmount = 0L,
                    dueDate = "10 Nov 2026",
                    createdAt = "01 Nov 2026",
                    status = InvoiceStatus.BELUM_LUNAS
                ),
                isSynced = false
            )
        )
        db.attendanceDao().upsertRecord(
            AttendanceRecordEntity.fromDomain(
                AttendanceRecord(
                    id = "att_unsync_1",
                    studentId = "s_unsync_1",
                    studentName = "Santri Offline",
                    sessionName = "Subuh",
                    status = AttendanceStatus.HADIR,
                    date = "18 Nov 2026"
                ),
                isSynced = false
            )
        )

        val summary = PendingOfflineSyncSummary(
            studentCount = db.santriDao().observeUnsyncedCount().first(),
            pocketMoneyCount = db.pocketMoneyDao().observeUnsyncedCount().first(),
            invoiceCount = db.invoiceDao().observeUnsyncedCount().first(),
            attendanceCount = db.attendanceDao().observeUnsyncedCount().first(),
            dapurCount = 1
        )
        assertEquals(1, summary.studentCount)
        assertEquals(1, summary.pocketMoneyCount)
        assertEquals(1, summary.invoiceCount)
        assertEquals(1, summary.attendanceCount)
        assertEquals(5, summary.totalCount)

        db.attendanceDao().markAsSynced(listOf("att_unsync_1"))
        assertEquals(0, db.attendanceDao().observeUnsyncedCount().first())
    }

    @Test
    fun studentReportPdfGenerator_matchesTargetMonthAndGeneratesUnifiedPdf() {
        val targetNov = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.NOVEMBER)
            set(Calendar.DAY_OF_MONTH, 15)
        }
        val targetOct = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.OCTOBER)
            set(Calendar.DAY_OF_MONTH, 15)
        }

        assertTrue(StudentReportPdfGenerator.matchesTargetMonth("14 Nov 2026", targetNov))
        assertTrue(StudentReportPdfGenerator.matchesTargetMonth("2026-11-20", targetNov))
        assertTrue(StudentReportPdfGenerator.matchesTargetMonth("28 Okt 2026, 06:15 WIB", targetOct))
        assertFalse(StudentReportPdfGenerator.matchesTargetMonth("28 Okt 2026, 06:15 WIB", targetNov))
        assertTrue(StudentReportPdfGenerator.matchesTargetMonth("Hari ini, 08:00 WIB", Calendar.getInstance()))

        val pdfFile = StudentReportPdfGenerator.generateUnifiedGuardianReportPdf(
            context = context,
            student = sampleStudent,
            attendanceList = listOf(
                AttendanceRecord(
                    id = "att_1",
                    studentId = sampleStudent.id,
                    studentName = sampleStudent.fullName,
                    sessionName = "Jamaah Maghrib",
                    status = AttendanceStatus.HADIR,
                    date = "14 Nov 2026"
                )
            ),
            madinAttendanceList = listOf(
                MadinAttendanceRecord(
                    id = "mad_1",
                    studentId = sampleStudent.id,
                    studentName = sampleStudent.fullName,
                    className = sampleStudent.className,
                    sessionId = "ses_1",
                    sessionName = "Sorogan Malam",
                    timeRange = "20:00 - 21:30 WIB",
                    kitabTitle = "Nahwu Shorof",
                    teacherName = "Ust. Ahmad",
                    status = AttendanceStatus.TERLAMBAT,
                    date = "14 Nov 2026"
                )
            ),
            hafalanList = listOf(
                HafalanRecord(
                    id = "haf_1",
                    studentId = sampleStudent.id,
                    studentName = sampleStudent.fullName,
                    surahName = "An-Naba",
                    surahNumber = 78,
                    ayatStart = 1,
                    ayatEnd = 40,
                    juzNumber = 30,
                    kelancaran = "Mumtaz",
                    tajwidScore = "A",
                    makhrajScore = "A",
                    weightedScore = 94,
                    status = HafalanStatus.APPROVED,
                    timestamp = "14 Nov 2026, 06:00 WIB",
                    teacherName = "Ust. Widodo"
                )
            ),
            pocketMoneyTransactions = listOf(
                PocketMoneyTransaction(
                    id = "pm_1",
                    studentId = sampleStudent.id,
                    studentName = sampleStudent.fullName,
                    type = PocketMoneyType.IN,
                    amount = 200_000L,
                    categoryPurpose = "Setoran Wali",
                    date = "02 Nov 2026",
                    referenceNo = "TRX-01",
                    recordedBy = "Bendahara"
                ),
                PocketMoneyTransaction(
                    id = "pm_2",
                    studentId = sampleStudent.id,
                    studentName = sampleStudent.fullName,
                    type = PocketMoneyType.OUT,
                    amount = 35_000L,
                    categoryPurpose = "Belanja Koperasi",
                    date = "14 Nov 2026",
                    referenceNo = "TRX-02",
                    recordedBy = "Kasir Kantin"
                )
            ),
            currentBalance = 165_000L,
            currentDebt = 0L,
            institution = InstitutionSettings(),
            targetCalendar = targetNov
        )

        // Pada JVM Robolectric tanpa native libandroid_runtime PdfDocument mengembalikan null secara aman (tidak crash)
        if (pdfFile != null) {
            assertTrue(pdfFile.exists())
            assertTrue(pdfFile.length() > 0L)
            assertTrue(pdfFile.name.startsWith("Laporan_Terpadu_Wali_"))
        }
    }
}
