package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.entity.AttendanceRecordEntity
import com.example.data.local.entity.InvoiceEntity
import com.example.data.local.entity.MonthlyFeeTariffEntity
import com.example.data.local.entity.PocketMoneyTransactionEntity
import com.example.data.local.entity.SantriEntity
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.AutoSyncStatus
import com.example.data.model.Gender
import com.example.data.model.Invoice
import com.example.data.model.InvoiceStatus
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.PocketMoneyType
import com.example.data.model.Student
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.DapurSantriStore
import com.example.data.repository.DeterministicSyncIdGenerator
import com.example.data.repository.FirestoreSimpRepository
import com.example.data.repository.LiveSyncStatusMode
import com.example.data.repository.SimpRepository
import com.example.data.repository.UnifiedCloudConfig
import com.example.data.repository.computeAtomicPocketMoneyBalanceUpdate
import com.example.data.repository.computeAtomicPocketMoneyDeletionUpdate
import com.example.data.repository.reconcileCollectionSnapshot
import com.example.data.repository.resolveLiveSyncIndicatorState
import com.example.ui.components.CustomWaTemplate
import com.example.ui.components.WaMessageTemplateStore
import com.example.ui.components.WaNotificationCategory
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Unit test konsistensi Real-Time Multi-Device Synchronization (Single Source of Truth)
 * antara cache Room lokal, snapshot Firestore lintas perangkat, transaksi atomik saldo,
 * sinkronisasi pengaturan/template, dan indikator status sinkronisasi live.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MultiDeviceSyncConsistencyTest {

    private lateinit var context: Context
    private lateinit var localDb: AppDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        localDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        // Bersihkan SharedPreferences pengujian agar setiap test deterministik
        context.getSharedPreferences("niswa_wa_message_templates_v1", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("niswa_dapur_santri_prefs_v2", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @After
    fun tearDown() {
        localDb.close()
    }

    private fun sampleStudent(
        id: String,
        fullName: String,
        balance: Long = 50_000L
    ) = Student(
        id = id,
        nis = "2026.$id",
        nisn = "00112233",
        fullName = fullName,
        nickName = fullName.substringBefore(" "),
        gender = Gender.PUTRA,
        birthPlaceDate = "Semarang, 01 Jan 2012",
        address = "Timpik, Semarang",
        className = "Kelas 1 Ula",
        roomName = "Asrama Al-Fatih",
        halaqahGroup = "Halaqah A",
        guardianId = "grd_$id",
        guardianName = "Wali $fullName",
        guardianPhone = "081234567890",
        guardianRelation = "Ayah",
        entryYear = "2026",
        pocketMoney = balance
    )

    private fun samplePocketTx(
        id: String,
        studentId: String,
        type: PocketMoneyType,
        amount: Long,
        debtAmount: Long = 0L,
        repaidAmount: Long = 0L,
        status: String = PocketMoneyTransaction.STATUS_COMPLETED
    ) = PocketMoneyTransaction(
        id = id,
        studentId = studentId,
        studentName = "Santri $studentId",
        type = type,
        amount = amount,
        categoryPurpose = if (type == PocketMoneyType.IN) "Setoran Uang Saku" else "Belanja Kantin",
        date = "25 Nov 2026, 10:00 WIB",
        referenceNo = "REF/$id",
        recordedBy = "Bendahara",
        notes = "Test tx $id",
        cycleNumber = 1,
        isArchivedDepleted = false,
        status = status,
        debtAmount = debtAmount,
        repaidAmount = repaidAmount
    )

    // =========================================================================
    // 1. DETERMINISTIC UUID IDEMPOTENCY (ANTI-DUPLIKASI RETRY WORKMANAGER)
    // =========================================================================

    @Test
    fun deterministicSyncIdGenerator_producesStableIdsAcrossOfflineRetries() {
        val w2kFirst = DeterministicSyncIdGenerator.pocketMoneyWeekly2rbId("2026-W48", "st_01")
        val w2kRetry = DeterministicSyncIdGenerator.pocketMoneyWeekly2rbId("2026-W48", "st_01")
        val w2kOtherStudent = DeterministicSyncIdGenerator.pocketMoneyWeekly2rbId("2026-W48", "st_02")
        assertEquals(w2kFirst, w2kRetry)
        assertNotEquals(w2kFirst, w2kOtherStudent)
        assertTrue(w2kFirst.startsWith("pmt_w2k_"))

        val schFirst = DeterministicSyncIdGenerator.pocketMoneyScheduledId("2026-11-26-KAMIS", "st_01", "full")
        val schRetry = DeterministicSyncIdGenerator.pocketMoneyScheduledId("2026-11-26-KAMIS", "st_01", "full")
        val schDebt = DeterministicSyncIdGenerator.pocketMoneyScheduledId("2026-11-26-KAMIS", "st_01", "debt")
        assertEquals(schFirst, schRetry)
        assertNotEquals(schFirst, schDebt)

        val tapFirst = DeterministicSyncIdGenerator.pocketMoneyCanteenTapId("st_01", 8_000L, "2026-11-25", 0L, "Nasi Goreng x1")
        val tapRetry = DeterministicSyncIdGenerator.pocketMoneyCanteenTapId("st_01", 8_000L, "2026-11-25", 0L, "Nasi Goreng x1")
        val tapNextPurchase = DeterministicSyncIdGenerator.pocketMoneyCanteenTapId("st_01", 8_000L, "2026-11-25", 8_000L, "Nasi Goreng x1")
        assertEquals(tapFirst, tapRetry)
        assertNotEquals(tapFirst, tapNextPurchase)

        val manual1 = DeterministicSyncIdGenerator.pocketMoneyManualTxId("st_01", PocketMoneyType.OUT, 15_000L, "WD/2026/001")
        val manualRetry = DeterministicSyncIdGenerator.pocketMoneyManualTxId("st_01", PocketMoneyType.OUT, 15_000L, "WD/2026/001")
        assertEquals(manual1, manualRetry)

        val inv1 = DeterministicSyncIdGenerator.invoiceId("st_01", "November", 2026, "Syahriah Bulanan")
        val invRetry = DeterministicSyncIdGenerator.invoiceId("st_01", "November", 2026, "Syahriah Bulanan")
        assertEquals(inv1, invRetry)

        val att1 = DeterministicSyncIdGenerator.attendanceId("st_01", "2026-11-25", "Shubuh")
        val attRetry = DeterministicSyncIdGenerator.attendanceId("st_01", "2026-11-25", "Shubuh")
        assertEquals(att1, attRetry)
    }

    // =========================================================================
    // 2. TRANSAKSI ATOMIK SALDO MULTI-PERANGKAT (ANTI-SELISIH SALDO)
    // =========================================================================

    @Test
    fun atomicBalanceUpdate_preventsDriftUnderConcurrentMultiDeviceTransactionsAndRetries() {
        // Awal saldo di server Firestore = Rp 100.000, hutang = Rp 0
        var serverBalance = 100_000L
        var serverDebt = 0L

        // Device 1 (Kasir Kantin): potong Rp 15.000
        val txDevice1 = samplePocketTx("pmt_canteen_d1", "st_01", PocketMoneyType.OUT, 15_000L)
        val res1 = computeAtomicPocketMoneyBalanceUpdate(serverBalance, serverDebt, txDevice1, txAlreadyExists = false)
        assertTrue(res1.applied)
        serverBalance = res1.nextBalance
        serverDebt = res1.nextDebt
        assertEquals(85_000L, serverBalance)

        // Device 2 (Bendahara di HP lain secara bersamaan): potong mingguan Rp 2.000
        val txDevice2 = samplePocketTx("pmt_w2k_d2", "st_01", PocketMoneyType.OUT, 2_000L)
        val res2 = computeAtomicPocketMoneyBalanceUpdate(serverBalance, serverDebt, txDevice2, txAlreadyExists = false)
        assertTrue(res2.applied)
        serverBalance = res2.nextBalance
        serverDebt = res2.nextDebt
        assertEquals(83_000L, serverBalance)

        // WorkManager di Device 1 mengirim ulang txDevice1 karena timeout jaringan -> dokumen sudah ada (idempoten!)
        val res1Retry = computeAtomicPocketMoneyBalanceUpdate(serverBalance, serverDebt, txDevice1, txAlreadyExists = true)
        assertFalse(res1Retry.applied)
        assertEquals(83_000L, res1Retry.nextBalance)
        assertEquals(0L, res1Retry.nextDebt)

        // Device 3 (Wali/Bendahara Top-up saat saldo kurang / ada hutang):
        // Simulasikan pengeluaran melebihi saldo dengan mode hutang (kurang Rp 17.000)
        val txShortfall = samplePocketTx(
            id = "pmt_sch_shortfall",
            studentId = "st_01",
            type = PocketMoneyType.OUT,
            amount = 100_000L,
            debtAmount = 17_000L,
            status = PocketMoneyTransaction.STATUS_PENDING_REPAYMENT
        )
        val resShort = computeAtomicPocketMoneyBalanceUpdate(serverBalance, serverDebt, txShortfall, txAlreadyExists = false)
        assertEquals(0L, resShort.nextBalance)
        assertEquals(17_000L, resShort.nextDebt)
        serverBalance = resShort.nextBalance
        serverDebt = resShort.nextDebt

        // Setoran baru Rp 50.000 otomatis melunasi hutang Rp 17.000 dan menyisakan saldo Rp 33.000
        val txTopUp = samplePocketTx("pmt_in_topup", "st_01", PocketMoneyType.IN, 50_000L)
        val resTopUp = computeAtomicPocketMoneyBalanceUpdate(serverBalance, serverDebt, txTopUp, txAlreadyExists = false)
        assertEquals(33_000L, resTopUp.nextBalance)
        assertEquals(0L, resTopUp.nextDebt)
    }

    @Test
    fun atomicBalanceDeletion_adjustsServerDeltaWithoutClobberingOtherDevices() {
        // Server memiliki saldo Rp 83.000 setelah Device 1 (-15.000) dan Device 2 (-2.000)
        // Bendahara menghapus transaksi Device 1 (-15.000) -> saldo server harus kembali tepat Rp 98.000 (menjaga -2.000 milik Device 2)
        val deletedTx = samplePocketTx("pmt_canteen_d1", "st_01", PocketMoneyType.OUT, 15_000L)
        val result = computeAtomicPocketMoneyDeletionUpdate(
            serverBalance = 83_000L,
            serverDebt = 0L,
            existingDeletedTxsOnServer = listOf(deletedTx)
        )
        assertTrue(result.applied)
        assertEquals(98_000L, result.nextBalance)
        assertEquals(0L, result.nextDebt)

        // Jika transaksi sudah terhapus lebih dulu oleh perangkat lain -> no-op
        val secondDelete = computeAtomicPocketMoneyDeletionUpdate(98_000L, 0L, emptyList())
        assertFalse(secondDelete.applied)
        assertEquals(98_000L, secondDelete.nextBalance)
    }

    // =========================================================================
    // 3. REKONSILIASI SNAPSHOT LINTAS PERANGKAT & PROPAGASI PENGHAPUSAN
    // =========================================================================

    @Test
    fun reconcileCollectionSnapshot_replacesWithLatestFullDatasetWithoutMergingOldLocalRecords() {
        val localSyncedKept = sampleStudent("st_1", "Ahmad (Lama)", balance = 50_000L)
        val localSyncedDeletedRemotely = sampleStudent("st_2", "Budi (Dihapus di Device 1)", balance = 20_000L)
        val localOldStale = sampleStudent("st_3", "Chandra (Data Lama Lokal)", balance = 75_000L)

        val remoteUpdated = sampleStudent("st_1", "Ahmad (Update dari Device 1)", balance = 90_000L)
        val remoteAdded = sampleStudent("st_4", "Dafa (Input Baru Device 1)", balance = 60_000L)

        // Snapshot terbaru menggantikan keseluruhan koleksi lokal tanpa menggabungkan record lama
        val reconciled = reconcileCollectionSnapshot(
            localItems = listOf(localSyncedKept, localSyncedDeletedRemotely, localOldStale),
            remoteItems = listOf(remoteUpdated, remoteAdded),
            unsyncedLocalIds = setOf("st_3"),
            isAuthoritativeFullSnapshot = true,
            idSelector = { it.id }
        )

        val byId = reconciled.associateBy { it.id }
        assertEquals(2, byId.size)
        assertEquals("Ahmad (Update dari Device 1)", byId["st_1"]?.fullName)
        assertFalse("st_2 tidak ada di snapshot terakhir sehingga harus hilang", byId.containsKey("st_2"))
        assertFalse("st_3 lokal lama tidak boleh digabungkan dengan snapshot terakhir", byId.containsKey("st_3"))
        assertEquals("Dafa (Input Baru Device 1)", byId["st_4"]?.fullName)
    }

    // =========================================================================
    // 4. KONSISTENSI ROOM DATABASE SEBAGAI SINGLE SOURCE OF TRUTH
    // =========================================================================

    @Test
    fun roomCacheReconciliation_replacesWithExactLatestCloudSnapshot() = runBlocking {
        // Seed Device 2 Room cache dengan data lama yang berbeda dari snapshot terbaru
        val s1 = sampleStudent("st_1", "Ahmad Awal", 50_000L)
        val s2 = sampleStudent("st_2", "Santri Dihapus", 10_000L)
        val s3Old = sampleStudent("st_3", "Santri Lama Lokal", 30_000L)

        localDb.santriDao().insertAll(
            listOf(
                SantriEntity.fromDomain(s1, isSynced = true, updatedAt = 1_000L),
                SantriEntity.fromDomain(s2, isSynced = true, updatedAt = 1_000L),
                SantriEntity.fromDomain(s3Old, isSynced = false, updatedAt = 2_000L)
            )
        )

        val txSynced = samplePocketTx("tx_1", "st_1", PocketMoneyType.IN, 50_000L)
        val txDeletedRemote = samplePocketTx("tx_2", "st_1", PocketMoneyType.OUT, 5_000L)
        val txOld = samplePocketTx("tx_3", "st_1", PocketMoneyType.OUT, 10_000L)
        localDb.pocketMoneyDao().upsertAll(
            listOf(
                PocketMoneyTransactionEntity.fromDomain(txSynced, isSynced = true, updatedAt = 1_000L),
                PocketMoneyTransactionEntity.fromDomain(txDeletedRemote, isSynced = true, updatedAt = 1_000L),
                PocketMoneyTransactionEntity.fromDomain(txOld, isSynced = false, updatedAt = 2_000L)
            )
        )

        val invSynced = Invoice(
            id = "inv_1", invoiceNumber = "INV-01", studentId = "st_1", studentName = "Ahmad",
            guardianName = "Wali", title = "Syahriyah Nov", category = "Syahriah Bulanan",
            amount = 400_000L, paidAmount = 0L, dueDate = "10 Nov", createdAt = "01 Nov",
            status = InvoiceStatus.BELUM_LUNAS, description = ""
        )
        val invDeletedRemote = invSynced.copy(id = "inv_2", invoiceNumber = "INV-02")
        val invOld = invSynced.copy(id = "inv_3", invoiceNumber = "INV-03")
        localDb.invoiceDao().upsertAll(
            listOf(
                InvoiceEntity.fromDomain(invSynced, isSynced = true, updatedAt = 1_000L),
                InvoiceEntity.fromDomain(invDeletedRemote, isSynced = true, updatedAt = 1_000L),
                InvoiceEntity.fromDomain(invOld, isSynced = false, updatedAt = 2_000L)
            )
        )

        val attSynced = AttendanceRecord(
            id = "att_1", studentId = "st_1", studentName = "Ahmad", date = "2026-11-25",
            sessionName = "Shubuh", status = AttendanceStatus.HADIR, notes = ""
        )
        val attOld = attSynced.copy(id = "att_2", sessionName = "Maghrib")
        localDb.attendanceDao().upsertAll(
            listOf(
                AttendanceRecordEntity.fromDomain(attSynced, isSynced = true, updatedAt = 1_000L),
                AttendanceRecordEntity.fromDomain(attOld, isSynced = false, updatedAt = 2_000L)
            )
        )

        val repo = FirestoreSimpRepository(context = context, overrideLocalDb = localDb)

        // Simulasikan keseluruhan snapshot terbaru masuk dari Firestore ke Room (tanpa gabungan)
        repo.reconcileRemoteStudentsToRoom(
            remoteStudents = listOf(s1.copy(fullName = "Ahmad Update Cloud", schoolInfaqAmount = 125_000L)),
            pruneDeletedSynced = true
        )
        repo.reconcileRemotePocketMoneyToRoom(
            remoteTxs = listOf(txSynced),
            pruneDeletedSynced = true
        )
        repo.reconcileRemoteInvoicesToRoom(
            remoteInvoices = listOf(invSynced.copy(status = InvoiceStatus.LUNAS, paidAmount = 400_000L)),
            pruneDeletedSynced = true
        )
        repo.reconcileRemoteAttendanceToRoom(
            remoteRecords = listOf(attSynced.copy(status = AttendanceStatus.IZIN)),
            pruneDeletedSynced = true
        )

        // Verifikasi Santri Room: hanya memuat keseluruhan data terakhir
        val roomStudents = localDb.santriDao().getAllSantriSync().associateBy { it.id }
        assertEquals(1, roomStudents.size)
        assertEquals("Ahmad Update Cloud", roomStudents["st_1"]?.name)
        assertEquals(125_000L, roomStudents["st_1"]?.schoolInfaqAmount)
        assertFalse(roomStudents.containsKey("st_2"))
        assertFalse(roomStudents.containsKey("st_3"))

        // Verifikasi PocketMoney Room
        val roomTxs = localDb.pocketMoneyDao().getAllTransactionsSync().associateBy { it.id }
        assertEquals(1, roomTxs.size)
        assertTrue(roomTxs.containsKey("tx_1"))
        assertFalse(roomTxs.containsKey("tx_2"))
        assertFalse(roomTxs.containsKey("tx_3"))

        // Verifikasi Invoice Room
        val roomInvoices = localDb.invoiceDao().getAllInvoicesSync().associateBy { it.id }
        assertEquals(1, roomInvoices.size)
        assertEquals(InvoiceStatus.LUNAS.name, roomInvoices["inv_1"]?.status)
        assertFalse(roomInvoices.containsKey("inv_2"))
        assertFalse(roomInvoices.containsKey("inv_3"))

        // Verifikasi Attendance Room
        val roomAtt = localDb.attendanceDao().getAllAttendanceSync().associateBy { it.id }
        assertEquals(1, roomAtt.size)
        assertEquals(AttendanceStatus.IZIN.name, roomAtt["att_1"]?.status)
        assertFalse(roomAtt.containsKey("att_2"))

        // Verifikasi sinkronisasi tarif bulanan Room (MonthlyFeeTariffDao)
        localDb.monthlyFeeTariffDao().insertOrUpdateTariff(
            MonthlyFeeTariffEntity(
                id = 1,
                uangMakan = 350_000L,
                infaqSekolah = 100_000L,
                kasKamar = 25_000L,
                effectiveMonth = "Desember",
                effectiveYear = 2026,
                dueDate = "10 Desember 2026",
                updatedBy = "Bendahara Device 1",
                updatedAt = 5_000L,
                notes = "Tarif terbaru cloud"
            )
        )
        val savedTariff = localDb.monthlyFeeTariffDao().getActiveTariffSync()
        assertNotNull(savedTariff)
        assertEquals(350_000L, savedTariff?.uangMakan)
        assertEquals("Desember", savedTariff?.effectiveMonth)
    }

    // =========================================================================
    // 5. SINKRONISASI PENGATURAN & TEMPLATE ANTAR PERANGKAT
    // =========================================================================

    @Test
    fun dapurSantriStore_liveReconcileUpdatesAllOpenStoreInstances() {
        val storeDeviceA = DapurSantriStore(context)
        val storeScreenObserver = DapurSantriStore(context)

        // Device 1 mengubah anggaran & jumlah santri -> ekspor JSON seperti payload Firestore
        storeDeviceA.updateAnggaran(2_750_000L)
        storeDeviceA.updateJumlahSantri(120)
        val cloudJsonFromDevice1 = storeDeviceA.exportSnapshotJson()
        val cloudTimestamp = System.currentTimeMillis() + 60_000L

        // Reset lokal seolah-olah ini Device 2 dengan nilai lama yang sudah tersinkron
        storeDeviceA.markCloudSynced(syncedAt = 1_000L)
        storeScreenObserver.updateAnggaran(1_500_000L)
        storeScreenObserver.markCloudSynced(syncedAt = 1_000L)
        assertEquals(1_500_000L, storeScreenObserver.uiState.value.anggaran)

        // Snapshot real-time Firestore masuk -> reconcileRemoteSnapshotJson harus memperbarui storeScreenObserver secara langsung!
        val applied = storeDeviceA.reconcileRemoteSnapshotJson(cloudJsonFromDevice1, cloudTimestamp)
        assertTrue(applied)
        assertEquals(2_750_000L, storeScreenObserver.uiState.value.anggaran)
        assertEquals(120, storeScreenObserver.uiState.value.jumlahSantri)
        assertFalse(storeScreenObserver.isPendingCloudSync())

        // Jika Device 2 punya edit offline lokal yang lebih baru, snapshot cloud lama tidak boleh menimpa
        storeScreenObserver.updateAnggaran(3_100_000L)
        val staleApplied = storeDeviceA.reconcileRemoteSnapshotJson(cloudJsonFromDevice1, remoteUpdatedAt = 500L)
        assertFalse(staleApplied)
        assertEquals(3_100_000L, storeScreenObserver.uiState.value.anggaran)
    }

    @Test
    fun waMessageTemplateStore_reconcilesRemoteTemplatesAndBumpsReactiveVersion() {
        val initialVersion = WaMessageTemplateStore.templatesVersion.value
        val remoteNamed = WaMessageTemplateStore.serializeNamedTemplatesJson(
            listOf(
                CustomWaTemplate(
                    id = "tpl_cloud_1",
                    name = "Pengingat Syahriyah Resmi",
                    content = "Assalamu'alaikum {wali}, mohon pelunasan {tagihan} untuk {santri}.",
                    updatedAt = 10_000L
                )
            )
        )

        val applied = WaMessageTemplateStore.reconcileRemoteTemplates(
            context = context,
            remoteCategoryTemplates = mapOf(
                WaNotificationCategory.SYAHRIYAH.id to "Template Cloud Syahriyah untuk {santri} ({tagihan})"
            ),
            remoteNamedTemplatesJson = remoteNamed,
            remoteUpdatedAt = System.currentTimeMillis() + 5_000L
        )
        assertTrue(applied)
        assertTrue(WaMessageTemplateStore.templatesVersion.value > initialVersion)
        assertEquals(0, WaMessageTemplateStore.pendingCloudSyncCount.value)
        assertEquals(
            "Template Cloud Syahriyah untuk {santri} ({tagihan})",
            WaMessageTemplateStore.getCategoryTemplate(context, WaNotificationCategory.SYAHRIYAH)
        )
        assertEquals(1, WaMessageTemplateStore.getSavedCustomTemplates(context).size)
        assertEquals("Pengingat Syahriyah Resmi", WaMessageTemplateStore.getSavedCustomTemplates(context).first().name)

        // Edit lokal offline yang lebih baru tidak boleh tertimpa snapshot lama dari cloud
        WaMessageTemplateStore.saveCategoryTemplate(
            context,
            WaNotificationCategory.SYAHRIYAH,
            "Draft Lokal Offline Terbaru {santri}"
        )
        assertTrue(WaMessageTemplateStore.isPendingCloudSync(context))
        val staleApplied = WaMessageTemplateStore.reconcileRemoteTemplates(
            context = context,
            remoteCategoryTemplates = mapOf(WaNotificationCategory.SYAHRIYAH.id to "Snapshot Lama"),
            remoteNamedTemplatesJson = "[]",
            remoteUpdatedAt = 100L
        )
        assertFalse(staleApplied)
        assertEquals(
            "Draft Lokal Offline Terbaru {santri}",
            WaMessageTemplateStore.getCategoryTemplate(context, WaNotificationCategory.SYAHRIYAH)
        )
    }

    // =========================================================================
    // 6. INDIKATOR STATUS SINKRONISASI LIVE DI TOP APP BAR
    // =========================================================================

    @Test
    fun resolveLiveSyncIndicatorState_returnsExactStatusLabelsAcrossAllStates() {
        val liveSynced = resolveLiveSyncIndicatorState(
            isOnline = true,
            pendingLocalQueueCount = 0,
            autoSyncStatus = AutoSyncStatus.SYNCED,
            isFirebaseAuthConnected = true,
            hasPendingCloudWrites = false
        )
        assertEquals(LiveSyncStatusMode.LIVE_SYNCED, liveSynced.mode)
        assertEquals("Tersinkronisasi Live", liveSynced.label)

        val syncingCloudWrites = resolveLiveSyncIndicatorState(
            isOnline = true,
            pendingLocalQueueCount = 0,
            autoSyncStatus = AutoSyncStatus.SYNCED,
            isFirebaseAuthConnected = true,
            hasPendingCloudWrites = true
        )
        assertEquals(LiveSyncStatusMode.SYNCING, syncingCloudWrites.mode)
        assertEquals("Menyinkronkan...", syncingCloudWrites.label)

        val syncingQueue = resolveLiveSyncIndicatorState(
            isOnline = true,
            pendingLocalQueueCount = 2,
            autoSyncStatus = AutoSyncStatus.SYNCING,
            isFirebaseAuthConnected = true,
            hasPendingCloudWrites = false
        )
        assertEquals(LiveSyncStatusMode.SYNCING, syncingQueue.mode)
        assertEquals("Menyinkronkan (2)...", syncingQueue.label)

        val offlineQueue = resolveLiveSyncIndicatorState(
            isOnline = false,
            pendingLocalQueueCount = 3,
            autoSyncStatus = AutoSyncStatus.OFFLINE_CACHE,
            isFirebaseAuthConnected = false,
            hasPendingCloudWrites = false
        )
        assertEquals(LiveSyncStatusMode.OFFLINE_WITH_QUEUE, offlineQueue.mode)
        assertEquals("Mode Offline - 3 Antrean", offlineQueue.label)

        val offlineIdle = resolveLiveSyncIndicatorState(
            isOnline = false,
            pendingLocalQueueCount = 0,
            autoSyncStatus = AutoSyncStatus.OFFLINE_CACHE,
            isFirebaseAuthConnected = false,
            hasPendingCloudWrites = false
        )
        assertEquals(LiveSyncStatusMode.OFFLINE, offlineIdle.mode)
        assertEquals("Mode Offline", offlineIdle.label)

        val localStandby = resolveLiveSyncIndicatorState(
            isOnline = true,
            pendingLocalQueueCount = 0,
            autoSyncStatus = AutoSyncStatus.ACCOUNT_CONFIGURED_PENDING_AUTH,
            isFirebaseAuthConnected = false,
            hasPendingCloudWrites = false
        )
        assertEquals(LiveSyncStatusMode.LOCAL_STANDBY, localStandby.mode)
        assertEquals("Siap Sinkron", localStandby.label)
    }

    // =========================================================================
    // 7. SATU DATABASE & SATU AKUN CLOUD UNTUK SELURUH ROLE
    // =========================================================================

    @Test
    fun unifiedCloudConfig_enforcesSingleCanonicalAccountClusterAndDatabaseAcrossAllRoles() {
        assertTrue(UnifiedCloudConfig.isCanonicalCloudAccountEmail("ponpesalmustaqimtimpik@gmail.com"))
        assertTrue(UnifiedCloudConfig.isCanonicalCloudAccountEmail("  PONPESALMUSTAQIMTIMPIK@GMAIL.COM "))
        assertFalse(UnifiedCloudConfig.isCanonicalCloudAccountEmail("akun.lain@gmail.com"))
        assertFalse(UnifiedCloudConfig.isCanonicalCloudAccountEmail(null))

        val repo = SimpRepository()
        // Percobaan mengganti email Cloud atau kode cluster ke nilai berbeda harus tetap dikunci ke konfigurasi tunggal
        repo.saveFirestoreAccountConfig(
            email = "bendahara.pribadi@gmail.com",
            label = "HP Bendahara",
            deviceName = "Samsung Bendahara",
            clusterCode = "CLUSTER-BERBEDA-99",
            context = context
        )
        assertEquals(
            UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL,
            repo.autoSyncState.value.firestoreAccountEmail
        )
        assertEquals(
            UnifiedCloudConfig.CANONICAL_SYNC_CLUSTER_CODE,
            repo.autoSyncState.value.syncClusterCode
        )
        assertEquals(
            UnifiedCloudConfig.CANONICAL_FIRESTORE_DATABASE_ID,
            repo.autoSyncState.value.firestoreDatabaseId
        )

        // Tambahkan 1 santri nyata oleh Super Admin -> pastikan seluruh 8 role melihat SATU sumber data & akun Cloud yang persis sama
        val student = sampleStudent("st_unified_01", "Ahmad Satu Data", balance = 125_000L)
        repo.addStudent(student)

        for (role in UserRole.entries) {
            val profile = UserProfile(
                id = "usr_test_${role.name.lowercase()}",
                email = "${role.name.lowercase()}@almustaqim.id",
                name = "Pengguna ${role.title}",
                phone = "081234567890",
                role = role,
                linkedStudentId = if (role.isPersonalScopeOnly) student.id else null
            )
            repo.activateAuthenticatedSessionUser(profile)
            assertEquals(role, repo.currentUser.value.role)
            assertEquals(
                "Akun Cloud harus sama untuk role $role",
                UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL,
                repo.autoSyncState.value.firestoreAccountEmail
            )
            assertEquals(
                "Cluster sync harus sama untuk role $role",
                UnifiedCloudConfig.CANONICAL_SYNC_CLUSTER_CODE,
                repo.autoSyncState.value.syncClusterCode
            )
            assertEquals(
                "Database Firestore harus sama untuk role $role",
                UnifiedCloudConfig.CANONICAL_FIRESTORE_DATABASE_ID,
                repo.autoSyncState.value.firestoreDatabaseId
            )
            assertTrue(
                "Data santri tunggal harus tetap konsisten saat beralih ke role $role",
                repo.students.value.any { it.id == student.id && it.fullName == "Ahmad Satu Data" }
            )
        }

        // Pastikan setelah logout dari GUARDIAN/STUDENT, login ulang sebagai SUPER_ADMIN / TREASURER tidak terblokir
        repo.onUserSessionSignedOut()
        val treasurer = repo.sampleUsers.first { it.role == UserRole.TREASURER }
        repo.activateAuthenticatedSessionUser(treasurer)
        assertEquals(UserRole.TREASURER, repo.currentUser.value.role)
        assertEquals(
            UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL,
            repo.autoSyncState.value.firestoreAccountEmail
        )
    }
}
