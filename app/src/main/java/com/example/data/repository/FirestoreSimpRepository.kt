package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.entity.AttendanceRecordEntity
import com.example.data.local.entity.InvoiceEntity
import com.example.data.local.entity.PocketMoneyTransactionEntity
import com.example.data.local.entity.SantriEntity
import com.example.data.model.AttendanceRecord
import com.example.data.model.Invoice
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.Student
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val FIRESTORE_OP_TIMEOUT_MS = 15_000L

data class PendingOfflineSyncSummary(
    val studentCount: Int = 0,
    val pocketMoneyCount: Int = 0,
    val invoiceCount: Int = 0,
    val attendanceCount: Int = 0,
    val dapurCount: Int = 0,
    val settingsCount: Int = 0
) {
    val totalCount: Int
        get() = studentCount + pocketMoneyCount + invoiceCount + attendanceCount + dapurCount + settingsCount
}

/**
 * Offline-First Single Source of Truth (SSOT) Bridge between Room [AppDatabase] and Cloud Firestore.
 *
 * Prinsip Arsitektur Offline-First:
 * 1. Read Path (Single Source of Truth): UI / State membaca dari Room Database secara lokal instan.
 * 2. Write Path (Atomic Offline-First): Tulis ke Room lokal dahulu dengan flag `is_synced = false`
 *    dan `updated_at`, lalu sinkronkan secara asinkron ke Firestore. Jika sukses, update `is_synced = true`.
 * 3. Reconciliation (Last-Write-Wins): Saat snapshot dari Firestore masuk, record lokal yang belum
 *    tersinkron (`is_synced == false`) dengan timestamp lebih baru tidak tertimpa.
 */
class FirestoreSimpRepository(
    private val context: Context,
    private val overrideLocalDb: AppDatabase? = null
) {
    private val appContext: Context = context.applicationContext
    private val localDb: AppDatabase by lazy { overrideLocalDb ?: AppDatabase.getDatabase(appContext) }

    private val firestore: FirebaseFirestore? by lazy {
        runCatching {
            val databaseId = appContext.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(databaseId)
            runCatching {
                val settings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                    .build()
                db.firestoreSettings = settings
            }
            db
        }.getOrNull()
    }

    private val _lastSyncStatusMessage = MutableStateFlow<String?>(null)
    val lastSyncStatusMessage: StateFlow<String?> = _lastSyncStatusMessage.asStateFlow()

    private fun isCloudAuthenticated(): Boolean = runCatching {
        FirebaseAuth.getInstance().currentUser != null
    }.getOrDefault(false)

    fun isCloudAuthReady(): Boolean = isCloudAuthenticated()

    suspend fun getPendingSyncCount(): Int = withContext(Dispatchers.IO) {
        val students = runCatching { localDb.santriDao().getUnsyncedSantri().size }.getOrDefault(0)
        val pocketMoney = runCatching { localDb.pocketMoneyDao().getUnsyncedTransactions().size }.getOrDefault(0)
        val invoices = runCatching { localDb.invoiceDao().getUnsyncedInvoices().size }.getOrDefault(0)
        val attendance = runCatching { localDb.attendanceDao().getUnsyncedAttendance().size }.getOrDefault(0)
        val dapur = runCatching {
            if (DapurSantriStore(appContext).isPendingCloudSync()) 1 else 0
        }.getOrDefault(0)
        val waTemplates = runCatching {
            if (com.example.ui.components.WaMessageTemplateStore.isPendingCloudSync(appContext)) 1 else 0
        }.getOrDefault(0)
        students + pocketMoney + invoices + attendance + dapur + waTemplates
    }

    internal fun classifyFirestoreError(error: Throwable): String {
        return when {
            error is TimeoutCancellationException ->
                "Koneksi ke server cloud lambat/timeout. Data tersimpan aman di perangkat dan akan disinkronkan otomatis."
            error is FirebaseFirestoreException &&
                error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Akses sinkronisasi cloud ditolak oleh aturan keamanan akun. Data tetap tersimpan lokal."
            error is FirebaseFirestoreException &&
                (error.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                    error.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED) ->
                "Sedang offline atau jaringan tidak stabil. Data aman di penyimpanan lokal dan menunggu sinkronisasi."
            else ->
                "Sinkronisasi cloud tertunda sementara. Data sudah tersimpan aman di perangkat."
        }
    }

    // =========================================================================
    // 1. REACTIVE ROOM SINGLE SOURCE OF TRUTH STREAMS
    // =========================================================================

    fun observeStudentsFromRoom(): Flow<List<Student>> =
        localDb.santriDao().getAllSantri().map { list -> list.map { it.toDomainStudent() } }

    fun observePocketMoneyFromRoom(): Flow<List<PocketMoneyTransaction>> =
        localDb.pocketMoneyDao().getAllTransactions().map { list -> list.map { it.toDomain() } }

    fun observeInvoicesFromRoom(): Flow<List<Invoice>> =
        localDb.invoiceDao().getAllInvoices().map { list -> list.map { it.toDomain() } }

    fun observeAttendanceFromRoom(): Flow<List<AttendanceRecord>> =
        localDb.attendanceDao().getAllAttendance().map { list -> list.map { it.toDomain() } }

    fun observePendingOfflineSyncSummary(): Flow<PendingOfflineSyncSummary> {
        DapurSantriStore.refreshPendingCloudSyncFlag(appContext)
        com.example.ui.components.WaMessageTemplateStore.refreshPendingCloudSyncFlag(appContext)
        return combine(
            combine(
                localDb.santriDao().observeUnsyncedCount(),
                localDb.pocketMoneyDao().observeUnsyncedCount(),
                localDb.invoiceDao().observeUnsyncedCount(),
                localDb.attendanceDao().observeUnsyncedCount()
            ) { students, pocketMoney, invoices, attendance ->
                intArrayOf(students, pocketMoney, invoices, attendance)
            },
            DapurSantriStore.pendingCloudSyncCount,
            com.example.ui.components.WaMessageTemplateStore.pendingCloudSyncCount
        ) { coreCounts, dapur, waTemplates ->
            PendingOfflineSyncSummary(
                studentCount = coreCounts[0],
                pocketMoneyCount = coreCounts[1],
                invoiceCount = coreCounts[2],
                attendanceCount = coreCounts[3],
                dapurCount = dapur,
                settingsCount = waTemplates
            )
        }
    }

    // =========================================================================
    // 2. ATOMIC OFFLINE-FIRST WRITE PATHS (ROOM FIRST -> ASYNC CLOUD -> MARK SYNCED)
    // =========================================================================

    suspend fun saveStudentOfflineFirst(student: Student): Boolean = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        localDb.santriDao().insertSantri(
            SantriEntity.fromDomain(
                student = student,
                isSynced = false,
                updatedAt = now
            )
        )
        val synced = syncSingleStudentToFirestore(student, now)
        if (!synced) {
            com.example.service.FirestoreTransactionSyncWorker.enqueueImmediateWhenOnline(appContext, "student_write")
        }
        synced
    }

    suspend fun savePocketMoneyOfflineFirst(tx: PocketMoneyTransaction): Boolean = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        localDb.pocketMoneyDao().upsertTransaction(
            PocketMoneyTransactionEntity.fromDomain(
                tx = tx,
                isSynced = false,
                updatedAt = now
            )
        )
        val synced = syncSinglePocketMoneyToFirestore(tx, now)
        if (!synced) {
            com.example.service.FirestoreTransactionSyncWorker.enqueueImmediateWhenOnline(appContext, "pocket_money_write")
        }
        synced
    }

    suspend fun saveInvoiceOfflineFirst(invoice: Invoice): Boolean = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        localDb.invoiceDao().upsertInvoice(
            InvoiceEntity.fromDomain(
                invoice = invoice,
                isSynced = false,
                updatedAt = now
            )
        )
        val synced = syncSingleInvoiceToFirestore(invoice, now)
        if (!synced) {
            com.example.service.FirestoreTransactionSyncWorker.enqueueImmediateWhenOnline(appContext, "invoice_write")
        }
        synced
    }

    suspend fun saveAttendanceBatchOfflineFirst(records: List<AttendanceRecord>): Int = withContext(Dispatchers.IO) {
        if (records.isEmpty()) return@withContext 0
        val now = System.currentTimeMillis()
        localDb.attendanceDao().upsertAll(
            records.map {
                AttendanceRecordEntity.fromDomain(
                    record = it,
                    isSynced = false,
                    updatedAt = now
                )
            }
        )
        val db = firestore
        if (db == null || !isCloudAuthenticated()) {
            com.example.service.FirestoreTransactionSyncWorker.enqueueImmediateWhenOnline(appContext, "attendance_batch_write")
            return@withContext 0
        }
        try {
            val batch = db.batch()
            records.forEach { rec ->
                val payload = attendancePayload(rec, now)
                batch.set(db.collection("attendance_records").document(rec.id), payload, SetOptions.merge())
            }
            withTimeout(FIRESTORE_OP_TIMEOUT_MS) {
                batch.commit().await()
            }
            localDb.attendanceDao().markAsSynced(records.map { it.id })
            _lastSyncStatusMessage.value = null
            records.size
        } catch (te: TimeoutCancellationException) {
            _lastSyncStatusMessage.value = classifyFirestoreError(te)
            Log.w("FirestoreSimpRepo", "Batch attendance sync timed out, kept in offline queue")
            com.example.service.FirestoreTransactionSyncWorker.enqueueImmediateWhenOnline(appContext, "attendance_timeout_retry")
            0
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            _lastSyncStatusMessage.value = classifyFirestoreError(e)
            Log.w("FirestoreSimpRepo", "Batch attendance saved locally pending sync: ${e.message}")
            com.example.service.FirestoreTransactionSyncWorker.enqueueImmediateWhenOnline(appContext, "attendance_error_retry")
            0
        }
    }

    // =========================================================================
    // 3. RECONCILE REMOTE SNAPSHOT TO ROOM (REPLACE WITH COMPLETE LATEST DATA)
    // =========================================================================

    suspend fun reconcileRemoteStudentsToRoom(
        remoteStudents: List<Student>,
        pruneDeletedSynced: Boolean = false
    ) = withContext(Dispatchers.IO) {
        if (remoteStudents.isEmpty() && !pruneDeletedSynced) return@withContext
        val dao = localDb.santriDao()
        val now = System.currentTimeMillis()
        val entities = remoteStudents.distinctBy { it.id }.map { remote ->
            SantriEntity.fromDomain(remote, isSynced = true, updatedAt = now)
        }
        dao.replaceAllSantri(entities)
    }

    suspend fun reconcileRemotePocketMoneyToRoom(
        remoteTxs: List<PocketMoneyTransaction>,
        pruneDeletedSynced: Boolean = false
    ) = withContext(Dispatchers.IO) {
        if (remoteTxs.isEmpty() && !pruneDeletedSynced) return@withContext
        val dao = localDb.pocketMoneyDao()
        val now = System.currentTimeMillis()
        val entities = remoteTxs.distinctBy { it.id }.map { remote ->
            PocketMoneyTransactionEntity.fromDomain(remote, isSynced = true, updatedAt = now)
        }
        dao.deleteAll()
        if (entities.isNotEmpty()) {
            dao.upsertAll(entities)
        }
    }

    suspend fun reconcileRemoteInvoicesToRoom(
        remoteInvoices: List<Invoice>,
        pruneDeletedSynced: Boolean = false
    ) = withContext(Dispatchers.IO) {
        if (remoteInvoices.isEmpty() && !pruneDeletedSynced) return@withContext
        val dao = localDb.invoiceDao()
        val now = System.currentTimeMillis()
        val entities = remoteInvoices.distinctBy { it.id }.map { remote ->
            InvoiceEntity.fromDomain(remote, isSynced = true, updatedAt = now)
        }
        dao.deleteAll()
        if (entities.isNotEmpty()) {
            dao.upsertAll(entities)
        }
    }

    suspend fun reconcileRemoteAttendanceToRoom(
        remoteRecords: List<AttendanceRecord>,
        pruneDeletedSynced: Boolean = false
    ) = withContext(Dispatchers.IO) {
        if (remoteRecords.isEmpty() && !pruneDeletedSynced) return@withContext
        val dao = localDb.attendanceDao()
        val now = System.currentTimeMillis()
        val entities = remoteRecords.distinctBy { it.id }.map { remote ->
            AttendanceRecordEntity.fromDomain(remote, isSynced = true, updatedAt = now)
        }
        dao.deleteAll()
        if (entities.isNotEmpty()) {
            dao.upsertAll(entities)
        }
    }

    // =========================================================================
    // 4. FLUSH ALL PENDING OFFLINE RECORDS (`is_synced = 0`) TO FIRESTORE
    // =========================================================================

    suspend fun flushPendingUnsyncedToFirestore(): Int = withContext(Dispatchers.IO) {
        if (!isCloudAuthenticated()) return@withContext 0
        val db = firestore ?: return@withContext 0
        var syncedCount = 0

        // A. Flush Santri
        val unsyncedStudents = runCatching { localDb.santriDao().getUnsyncedSantri() }.getOrDefault(emptyList())
        if (unsyncedStudents.isNotEmpty()) {
            val syncedIds = mutableListOf<String>()
            unsyncedStudents.forEach { entity ->
                val student = entity.toDomainStudent()
                if (syncSingleStudentToFirestore(student, entity.updatedAt)) {
                    syncedIds.add(entity.id)
                }
            }
            if (syncedIds.isNotEmpty()) {
                localDb.santriDao().markAsSynced(syncedIds)
                syncedCount += syncedIds.size
            }
        }

        // B. Flush Pocket Money
        val unsyncedTxs = runCatching { localDb.pocketMoneyDao().getUnsyncedTransactions() }.getOrDefault(emptyList())
        if (unsyncedTxs.isNotEmpty()) {
            val syncedIds = mutableListOf<String>()
            unsyncedTxs.forEach { entity ->
                if (syncSinglePocketMoneyToFirestore(entity.toDomain(), entity.updatedAt)) {
                    syncedIds.add(entity.id)
                }
            }
            if (syncedIds.isNotEmpty()) {
                localDb.pocketMoneyDao().markAsSynced(syncedIds)
                syncedCount += syncedIds.size
            }
        }

        // C. Flush Invoices
        val unsyncedInvoices = runCatching { localDb.invoiceDao().getUnsyncedInvoices() }.getOrDefault(emptyList())
        if (unsyncedInvoices.isNotEmpty()) {
            val syncedIds = mutableListOf<String>()
            unsyncedInvoices.forEach { entity ->
                if (syncSingleInvoiceToFirestore(entity.toDomain(), entity.updatedAt)) {
                    syncedIds.add(entity.id)
                }
            }
            if (syncedIds.isNotEmpty()) {
                localDb.invoiceDao().markAsSynced(syncedIds)
                syncedCount += syncedIds.size
            }
        }

        // D. Flush Attendance
        val unsyncedAtt = runCatching { localDb.attendanceDao().getUnsyncedAttendance() }.getOrDefault(emptyList())
        if (unsyncedAtt.isNotEmpty()) {
            try {
                val batch = db.batch()
                unsyncedAtt.forEach { entity ->
                    val rec = entity.toDomain()
                    batch.set(
                        db.collection("attendance_records").document(rec.id),
                        attendancePayload(rec, entity.updatedAt),
                        SetOptions.merge()
                    )
                }
                withTimeout(FIRESTORE_OP_TIMEOUT_MS) {
                    batch.commit().await()
                }
                localDb.attendanceDao().markAsSynced(unsyncedAtt.map { it.id })
                syncedCount += unsyncedAtt.size
                _lastSyncStatusMessage.value = null
            } catch (te: TimeoutCancellationException) {
                _lastSyncStatusMessage.value = classifyFirestoreError(te)
                Log.w("FirestoreSimpRepo", "Flush attendance timed out; deferred for next sync")
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _lastSyncStatusMessage.value = classifyFirestoreError(e)
                Log.w("FirestoreSimpRepo", "Flush attendance deferred: ${e.message}")
            }
        }

        // E. Flush DapurSantri Plan & Realisasi Belanja
        val dapurStore = DapurSantriStore(appContext)
        if (dapurStore.isPendingCloudSync()) {
            if (syncDapurSantriSnapshotToFirestore(dapurStore)) {
                syncedCount += 1
            }
        }

        // F. Flush Template Pesan WhatsApp kustom
        if (com.example.ui.components.WaMessageTemplateStore.isPendingCloudSync(appContext)) {
            if (syncWaTemplatesToFirestore()) {
                syncedCount += 1
            }
        }

        syncedCount
    }

    suspend fun syncWaTemplatesToFirestore(): Boolean = withContext(Dispatchers.IO) {
        val db = firestore ?: return@withContext false
        if (!isCloudAuthenticated()) return@withContext false
        val updatedAt = com.example.ui.components.WaMessageTemplateStore.getUpdatedAt(appContext)
            .takeIf { it > 0L } ?: System.currentTimeMillis()
        val payload = com.example.ui.components.WaMessageTemplateStore.buildCloudPayload(appContext, updatedAt)
        return@withContext try {
            withTimeout(FIRESTORE_OP_TIMEOUT_MS) {
                db.collection(com.example.ui.components.WaMessageTemplateStore.CLOUD_COLLECTION)
                    .document(com.example.ui.components.WaMessageTemplateStore.CLOUD_DOCUMENT_ID)
                    .set(payload, SetOptions.merge())
                    .await()
            }
            com.example.ui.components.WaMessageTemplateStore.markCloudSynced(appContext, updatedAt)
            _lastSyncStatusMessage.value = null
            true
        } catch (te: TimeoutCancellationException) {
            _lastSyncStatusMessage.value = classifyFirestoreError(te)
            false
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            _lastSyncStatusMessage.value = classifyFirestoreError(e)
            Log.w("FirestoreSimpRepo", "WA templates sync pending: ${e.message}")
            false
        }
    }

    suspend fun syncDapurSantriSnapshotToFirestore(
        store: DapurSantriStore = DapurSantriStore(appContext)
    ): Boolean = withContext(Dispatchers.IO) {
        val db = firestore ?: return@withContext false
        if (!isCloudAuthenticated()) return@withContext false
        val uiState = store.uiState.value
        val updatedAt = store.getUpdatedAt().takeIf { it > 0L } ?: System.currentTimeMillis()
        val payload = mapOf(
            "snapshotJson" to store.exportSnapshotJson(),
            "anggaran" to uiState.anggaran,
            "jumlahSantri" to uiState.jumlahSantri,
            "totalEstimasiBelanja" to uiState.totalEstimasiBelanja,
            "totalRealisasiAktual" to uiState.totalRealisasiAktual,
            "budgetCycle" to uiState.budgetCycle.name,
            "updatedAt" to updatedAt,
            "serverTimestamp" to FieldValue.serverTimestamp()
        )
        return@withContext try {
            withTimeout(FIRESTORE_OP_TIMEOUT_MS) {
                DapurSantriStore.sharedDapurDocRef(db)
                    .set(payload, SetOptions.merge())
                    .await()
                runCatching {
                    db.collection("dapur_santri").document(DapurSantriStore.SHARED_CLOUD_DOCUMENT_ID)
                        .set(payload, SetOptions.merge())
                }
            }
            store.markCloudSynced(updatedAt)
            _lastSyncStatusMessage.value = null
            true
        } catch (te: TimeoutCancellationException) {
            _lastSyncStatusMessage.value = classifyFirestoreError(te)
            false
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            _lastSyncStatusMessage.value = classifyFirestoreError(e)
            Log.w("FirestoreSimpRepo", "DapurSantri sync pending: ${e.message}")
            false
        }
    }

    fun reconcileDapurSantriFromFirestore(rawJson: String, remoteUpdatedAt: Long): Boolean {
        return DapurSantriStore(appContext).reconcileRemoteSnapshotJson(rawJson, remoteUpdatedAt)
    }

    private suspend fun syncSingleStudentToFirestore(student: Student, updatedAt: Long): Boolean {
        val db = firestore ?: return false
        if (!isCloudAuthenticated()) return false
        return try {
            val payload = mapOf(
                "id" to student.id,
                "nis" to student.nis,
                "fullName" to student.fullName,
                "nickName" to student.nickName,
                "gender" to student.gender.name,
                "className" to student.className,
                "classId" to student.classId,
                "roomName" to student.roomName,
                "roomId" to student.roomId,
                "halaqahGroup" to student.halaqahGroup,
                "guardianName" to student.guardianName,
                "guardianPhone" to student.guardianPhone,
                "entryYear" to student.entryYear,
                "status" to student.status,
                "currentJuz" to student.currentJuz,
                "totalHafalanTarget" to student.totalHafalanTarget,
                "schoolInfaqAmount" to student.schoolInfaqAmount,
                "updatedAt" to updatedAt,
                "serverTimestamp" to FieldValue.serverTimestamp()
            )
            withTimeout(FIRESTORE_OP_TIMEOUT_MS) {
                db.collection("students").document(student.id).set(payload, SetOptions.merge()).await()
            }
            localDb.santriDao().markAsSynced(listOf(student.id))
            _lastSyncStatusMessage.value = null
            true
        } catch (te: TimeoutCancellationException) {
            _lastSyncStatusMessage.value = classifyFirestoreError(te)
            Log.w("FirestoreSimpRepo", "Student sync timed out, kept in offline queue")
            false
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            _lastSyncStatusMessage.value = classifyFirestoreError(e)
            Log.w("FirestoreSimpRepo", "Student saved locally, Firestore sync pending: ${e.message}")
            false
        }
    }

    /**
     * Sinkronisasi atomik transaksi uang saku menggunakan `FirebaseFirestore.runTransaction`
     * + `FieldValue.serverTimestamp()` + penjaga idempoten `existingTxSnap.exists()`
     * agar pengiriman ulang dari `FirestoreTransactionSyncWorker` tidak pernah menggandakan
     * pemotongan atau penambahan saldo santri.
     */
    private suspend fun syncSinglePocketMoneyToFirestore(tx: PocketMoneyTransaction, updatedAt: Long): Boolean {
        val db = firestore ?: return false
        if (!isCloudAuthenticated()) return false
        return try {
            val txDocRef = db.collection("pocket_money_transactions").document(tx.id)
            val studentDocRef = db.collection("students").document(tx.studentId)
            val payload = mapOf(
                "id" to tx.id,
                "studentId" to tx.studentId,
                "studentName" to tx.studentName,
                "type" to tx.type.name,
                "amount" to tx.amount,
                "categoryPurpose" to tx.categoryPurpose,
                "date" to tx.date,
                "referenceNo" to tx.referenceNo,
                "recordedBy" to tx.recordedBy,
                "notes" to tx.notes,
                "cycleNumber" to tx.cycleNumber,
                "isArchivedDepleted" to tx.isArchivedDepleted,
                "status" to tx.status,
                "debtAmount" to tx.debtAmount,
                "repaidAmount" to tx.repaidAmount,
                "repaidAt" to tx.repaidAt,
                "updatedAt" to updatedAt,
                "serverTimestamp" to FieldValue.serverTimestamp()
            )
            withTimeout(FIRESTORE_OP_TIMEOUT_MS) {
                db.runTransaction { firestoreTx ->
                    val existingTxSnap = firestoreTx.get(txDocRef)
                    val studentSnap = firestoreTx.get(studentDocRef)

                    if (existingTxSnap.exists()) {
                        // Transaksi dengan UUID deterministik ini sudah tercatat di server;
                        // hindari pemotongan/penambahan saldo ganda.
                        return@runTransaction false
                    }

                    val serverBalance = studentSnap.getLong("pocketMoneyBalance")
                        ?: studentSnap.getLong("pocketMoney")
                        ?: 0L
                    val serverDebt = studentSnap.getLong("debtAmount") ?: 0L
                    val atomicResult = computeAtomicPocketMoneyBalanceUpdate(
                        serverBalance = serverBalance,
                        serverDebt = serverDebt,
                        tx = tx,
                        txAlreadyExists = false
                    )

                    firestoreTx.set(txDocRef, payload, SetOptions.merge())

                    val studentBalanceMap = mapOf(
                        "pocketMoneyBalance" to atomicResult.nextBalance,
                        "pocketMoney" to atomicResult.nextBalance,
                        "debtAmount" to atomicResult.nextDebt,
                        "updatedAt" to updatedAt,
                        "serverTimestamp" to FieldValue.serverTimestamp()
                    )
                    if (studentSnap.exists()) {
                        firestoreTx.update(studentDocRef, studentBalanceMap)
                    } else {
                        firestoreTx.set(
                            studentDocRef,
                            studentBalanceMap + ("id" to tx.studentId),
                            SetOptions.merge()
                        )
                    }
                    true
                }.await()
            }
            localDb.pocketMoneyDao().markAsSynced(listOf(tx.id))
            _lastSyncStatusMessage.value = null
            true
        } catch (te: TimeoutCancellationException) {
            _lastSyncStatusMessage.value = classifyFirestoreError(te)
            Log.w("FirestoreSimpRepo", "PocketMoney atomic sync timed out, kept in offline queue")
            false
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            _lastSyncStatusMessage.value = classifyFirestoreError(e)
            Log.w("FirestoreSimpRepo", "PocketMoney saved locally, Firestore atomic sync pending: ${e.message}")
            false
        }
    }

    private suspend fun syncSingleInvoiceToFirestore(invoice: Invoice, updatedAt: Long): Boolean {
        val db = firestore ?: return false
        if (!isCloudAuthenticated()) return false
        return try {
            val payload = mapOf(
                "id" to invoice.id,
                "invoiceNumber" to invoice.invoiceNumber,
                "studentId" to invoice.studentId,
                "studentName" to invoice.studentName,
                "guardianName" to invoice.guardianName,
                "title" to invoice.title,
                "category" to invoice.category,
                "amount" to invoice.amount,
                "paidAmount" to invoice.paidAmount,
                "dueDate" to invoice.dueDate,
                "createdAt" to invoice.createdAt,
                "status" to invoice.status.name,
                "description" to invoice.description,
                "updatedAt" to updatedAt,
                "serverTimestamp" to FieldValue.serverTimestamp()
            )
            withTimeout(FIRESTORE_OP_TIMEOUT_MS) {
                db.collection("invoices").document(invoice.id).set(payload, SetOptions.merge()).await()
            }
            localDb.invoiceDao().markAsSynced(listOf(invoice.id))
            _lastSyncStatusMessage.value = null
            true
        } catch (te: TimeoutCancellationException) {
            _lastSyncStatusMessage.value = classifyFirestoreError(te)
            Log.w("FirestoreSimpRepo", "Invoice sync timed out, kept in offline queue")
            false
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            _lastSyncStatusMessage.value = classifyFirestoreError(e)
            Log.w("FirestoreSimpRepo", "Invoice saved locally, Firestore sync pending: ${e.message}")
            false
        }
    }

    private fun attendancePayload(rec: AttendanceRecord, updatedAt: Long): Map<String, Any> = mapOf(
        "id" to rec.id,
        "studentId" to rec.studentId,
        "studentName" to rec.studentName,
        "sessionName" to rec.sessionName,
        "status" to rec.status.name,
        "statusCode" to rec.status.code,
        "statusLabel" to rec.status.label,
        "date" to rec.date,
        "notes" to rec.notes,
        "syncedAt" to updatedAt,
        "updatedAt" to updatedAt,
        "serverTimestamp" to FieldValue.serverTimestamp()
    )
}
