package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.local.AppDatabase
import com.example.data.local.entity.PocketMoneyTransactionEntity
import com.example.data.model.*
import com.example.service.PocketMoneyNotification
import com.example.service.PocketMoneyNotificationService
import com.example.service.PocketMoneyNotificationType
import com.google.firebase.auth.FirebaseAuth
import com.example.util.PasswordHasher
import java.security.MessageDigest
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.atomic.AtomicBoolean

class PocketMoneyRepository(
    private val core: SimpRepository
) {
    // POCKET MONEY (UANG SAKU SANTRI)
    internal val _pocketMoneyTransactions = MutableStateFlow<List<PocketMoneyTransaction>>(emptyList())
    val pocketMoneyTransactions: StateFlow<List<PocketMoneyTransaction>> = _pocketMoneyTransactions.asStateFlow()

    internal val _pocketMoneyAuditLogs = MutableStateFlow<List<PocketMoneyAuditLog>>(emptyList())
    val pocketMoneyAuditLogs: StateFlow<List<PocketMoneyAuditLog>> = _pocketMoneyAuditLogs.asStateFlow()

    internal val _pocketMoneyControlPolicy = MutableStateFlow(PocketMoneyControlPolicyConfig())
    val pocketMoneyControlPolicy: StateFlow<PocketMoneyControlPolicyConfig> = _pocketMoneyControlPolicy.asStateFlow()

    internal val _studentPocketMoneyControlPolicies =
        MutableStateFlow<Map<String, PocketMoneyControlPolicyConfig>>(emptyMap())
    val studentPocketMoneyControlPolicies: StateFlow<Map<String, PocketMoneyControlPolicyConfig>> =
        _studentPocketMoneyControlPolicies.asStateFlow()

    // RFID SMART CARDS & DAILY LIMITS
    internal val _rfidCards = MutableStateFlow<Map<String, StudentRfidCard>>(emptyMap())
    val rfidCards: StateFlow<Map<String, StudentRfidCard>> = _rfidCards.asStateFlow()

    // Potongan otomatis mingguan Rp 2.000
    internal val _weeklyAutoDeduct2rbEnabled = MutableStateFlow(true)
    val weeklyAutoDeduct2rbEnabled: StateFlow<Boolean> = _weeklyAutoDeduct2rbEnabled.asStateFlow()

    // Daftar ID santri yang disetel mode MANUAL untuk Uang Saku -> Kas Mingguan (default semua santri OTOMATIS)
    internal val _manualWeeklyKasStudentIds = MutableStateFlow<Set<String>>(emptySet())
    val manualWeeklyKasStudentIds: StateFlow<Set<String>> = _manualWeeklyKasStudentIds.asStateFlow()

    internal val dirtyPocketMoneyRoom = AtomicBoolean(false)
    internal val pocketMoneyMutationLock = Any()

    internal fun seedInitialData() {
        _pocketMoneyTransactions.value = emptyList()
        _pocketMoneyAuditLogs.value = emptyList()
        _rfidCards.value = emptyMap()
    }

    // PIN awal kartu yang dibuat otomatis; disimpan sebagai hash PBKDF2 (bukan plaintext)
    // dan dapat diganti wali/petugas kapan saja lewat resetRfidPin.
    private fun hashRfidPin(pin: String): String = PasswordHasher.hashPbkdf2(pin.trim())

    private fun isLegacyPlaintextRfidPin(storedPinHash: String): Boolean =
        storedPinHash.isNotBlank() && !PasswordHasher.isStoredPasswordHash(storedPinHash)

    /**
     * Verifikasi PIN kartu terhadap nilai tersimpan: format hash (PBKDF2) lewat PasswordHasher,
     * plaintext legacy lewat perbandingan waktu-konstan (transisi). Sukses pada plaintext legacy
     * langsung meng-upgrade penyimpanan lokal + cloud ke PBKDF2 (beserta panjang PIN), sehingga
     * plaintext berangsur hilang dari perangkat dan Firestore tanpa memutus kartu lama.
     */
    fun verifyRfidPinAndUpgrade(studentId: String, candidatePin: String): Boolean {
        val card = _rfidCards.value[studentId] ?: return false
        val stored = card.pinHash.trim()
        if (stored.isEmpty()) return false
        val matches = if (PasswordHasher.isStoredPasswordHash(stored)) {
            PasswordHasher.verifyPassword(candidatePin, stored)
        } else {
            MessageDigest.isEqual(
                candidatePin.trim().toByteArray(Charsets.UTF_8),
                stored.toByteArray(Charsets.UTF_8)
            )
        }
        if (!matches) return false
        if (isLegacyPlaintextRfidPin(stored)) {
            val upgraded = card.copy(
                pinHash = hashRfidPin(candidatePin),
                pinLength = candidatePin.trim().length
            )
            val current = _rfidCards.value.toMutableMap()
            current[studentId] = upgraded
            _rfidCards.value = current
            syncRfidCardToCloud(upgraded)
        }
        return true
    }

    fun ensureRfidCardForStudent(student: Student): StudentRfidCard {
        val currentMap = _rfidCards.value.toMutableMap()
        val existing = currentMap[student.id]
        if (existing != null) return existing

        val hexHash = student.id.hashCode()
        val b1 = String.format(Locale.ROOT, "%02X", (hexHash ushr 24) and 0xFF)
        val b2 = String.format(Locale.ROOT, "%02X", (hexHash ushr 16) and 0xFF)
        val b3 = String.format(Locale.ROOT, "%02X", (hexHash ushr 8) and 0xFF)
        val b4 = String.format(Locale.ROOT, "%02X", hexHash and 0xFF)
        val defaultCard = StudentRfidCard(
            cardId = "RFID-2026-${student.id.takeLast(4).uppercase()}",
            studentId = student.id,
            studentName = student.fullName,
            studentNis = student.nis,
            dailySpendingLimit = student.dailyCanteenSpendingLimit.takeIf { it > 0L } ?: 25_000L,
            singleTransactionLimit = 20_000L,
            todaySpentAmount = 0L,
            lastSpentDate = "",
            isBlocked = false,
            rfidUid = "$b1:$b2:$b3:$b4",
            pinHash = hashRfidPin("1234"),
            pinLength = 4
        )
        currentMap[student.id] = defaultCard
        _rfidCards.value = currentMap
        syncRfidCardToCloud(defaultCard)
        return defaultCard
    }

    internal fun ensureRfidCardsForAllStudents(studentsList: List<Student>) {
        if (studentsList.isEmpty()) return
        val currentMap = _rfidCards.value.toMutableMap()
        var modified = false
        studentsList.forEach { student ->
            if (!currentMap.containsKey(student.id)) {
                val hexHash = student.id.hashCode()
                val b1 = String.format(Locale.ROOT, "%02X", (hexHash ushr 24) and 0xFF)
                val b2 = String.format(Locale.ROOT, "%02X", (hexHash ushr 16) and 0xFF)
                val b3 = String.format(Locale.ROOT, "%02X", (hexHash ushr 8) and 0xFF)
                val b4 = String.format(Locale.ROOT, "%02X", hexHash and 0xFF)
                val card = StudentRfidCard(
                    cardId = "RFID-2026-${student.id.takeLast(4).uppercase()}",
                    studentId = student.id,
                    studentName = student.fullName,
                    studentNis = student.nis,
                    dailySpendingLimit = student.dailyCanteenSpendingLimit.takeIf { it > 0L } ?: 25_000L,
                    singleTransactionLimit = 20_000L,
                    todaySpentAmount = 0L,
                    lastSpentDate = "",
                    isBlocked = false,
                    rfidUid = "$b1:$b2:$b3:$b4",
                    pinHash = hashRfidPin("1234"),
            pinLength = 4
                )
                currentMap[student.id] = card
                syncRfidCardToCloud(card)
                modified = true
            }
        }
        if (modified) {
            _rfidCards.value = currentMap
        }
    }

    fun getStudentBalance(studentId: String): Long {
        val studentTxs = _pocketMoneyTransactions.value
            .filter { it.studentId == studentId }
            .filterActivePocketMoneyCycle()
        val studentModelBalance = (core._students.value.find { it.id == studentId }?.pocketMoney ?: 0L).coerceAtLeast(0L)
        if (studentTxs.isEmpty()) {
            return studentModelBalance
        }
        val inAmt = studentTxs.filter { it.type == PocketMoneyType.IN }.sumOf { it.amount }
        val outAmt = studentTxs.filter { it.type == PocketMoneyType.OUT }.sumOf { it.amount }
        return if (inAmt == 0L && studentModelBalance > 0L) {
            (studentModelBalance - outAmt).coerceAtLeast(0L)
        } else {
            (inAmt - outAmt).coerceAtLeast(0L)
        }
    }

    fun getStudentDebt(studentId: String): Long {
        val studentTxs = _pocketMoneyTransactions.value.filter { it.studentId == studentId }
        val pendingDebtFromTxs = studentTxs
            .filter { it.status == PocketMoneyTransaction.STATUS_PENDING_REPAYMENT }
            .sumOf { it.remainingDebt }
        if (studentTxs.isNotEmpty()) {
            return pendingDebtFromTxs
        }
        return (core._students.value.find { it.id == studentId }?.debtAmount ?: 0L).coerceAtLeast(0L)
    }

    internal fun reconcileCoveredPendingDebtsIfNeeded(
        studentId: String,
        context: Context? = core.appContext
    ) {
        val activeTxs = _pocketMoneyTransactions.value
            .filter { it.studentId == studentId }
            .filterActivePocketMoneyCycle()
        if (activeTxs.isEmpty()) return
        val inAmt = activeTxs.filter { it.type == PocketMoneyType.IN }.sumOf { it.amount }
        val outAmt = activeTxs.filter { it.type == PocketMoneyType.OUT }.sumOf { it.amount }
        if (inAmt <= 0L || inAmt < outAmt) return

        val pendingTxs = _pocketMoneyTransactions.value.filter {
            it.studentId == studentId &&
                it.status == PocketMoneyTransaction.STATUS_PENDING_REPAYMENT &&
                it.remainingDebt > 0L &&
                it.amount >= it.debtAmount
        }
        if (pendingTxs.isEmpty()) return

        val nowStr = SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", Locale.getDefault()).format(Date())
        val updatedById = pendingTxs.associate { tx ->
            tx.id to tx.copy(
                status = PocketMoneyTransaction.STATUS_REPAID,
                repaidAmount = tx.debtAmount,
                repaidAt = tx.repaidAt.ifBlank { nowStr }
            )
        }
        _pocketMoneyTransactions.value = _pocketMoneyTransactions.value.map { tx ->
            updatedById[tx.id] ?: tx
        }
        persistPocketMoneyToRoom(updatedById.values.toList(), context ?: core.appContext)
    }

    internal fun refreshStudentPocketMoneyAndDebtState(studentId: String) {
        val studentTxs = _pocketMoneyTransactions.value
            .filter { it.studentId == studentId }
            .filterActivePocketMoneyCycle()
        val currentBal = if (studentTxs.isEmpty()) {
            (core._students.value.find { it.id == studentId }?.pocketMoney ?: 0L).coerceAtLeast(0L)
        } else {
            val inAmt = studentTxs.filter { it.type == PocketMoneyType.IN }.sumOf { it.amount }
            val outAmt = studentTxs.filter { it.type == PocketMoneyType.OUT }.sumOf { it.amount }
            val modelBal = (core._students.value.find { it.id == studentId }?.pocketMoney ?: 0L).coerceAtLeast(0L)
            if (inAmt == 0L && modelBal > 0L) {
                (modelBal - outAmt).coerceAtLeast(0L)
            } else {
                (inAmt - outAmt).coerceAtLeast(0L)
            }
        }
        val pendingDebt = getStudentDebt(studentId)
        core._students.value = core._students.value.map { st ->
            if (st.id == studentId) {
                st.copy(
                    pocketMoney = currentBal,
                    debtAmount = pendingDebt
                )
            } else {
                st
            }
        }
    }

    fun reconcileDebtAfterDeposit(
        depositTransaction: PocketMoneyTransaction,
        context: Context? = core.appContext
    ): List<PocketMoneyTransaction> {
        return reconcileDebtAfterDeposit(
            studentId = depositTransaction.studentId,
            depositAmount = depositTransaction.amount,
            actorName = depositTransaction.recordedBy,
            depositTxToPersist = depositTransaction,
            context = context
        )
    }

    fun reconcileDebtAfterDeposit(
        studentId: String,
        depositAmount: Long,
        actorName: String = core._currentUser.value.name,
        depositTxToPersist: PocketMoneyTransaction? = null,
        context: Context? = core.appContext
    ): List<PocketMoneyTransaction> = synchronized(pocketMoneyMutationLock) {
        if (depositAmount <= 0L) return@synchronized emptyList()
        val nowStr = SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", Locale.getDefault()).format(Date())

        val pendingAscending = _pocketMoneyTransactions.value
            .filter {
                it.studentId == studentId &&
                    it.status == PocketMoneyTransaction.STATUS_PENDING_REPAYMENT &&
                    it.remainingDebt > 0L
            }
            .asReversed()

        var availableCredit = depositAmount
        val updatedById = LinkedHashMap<String, PocketMoneyTransaction>()

        for (pendingTx in pendingAscending) {
            if (availableCredit <= 0L) break
            val needed = pendingTx.remainingDebt
            val paymentTowardDebt = minOf(availableCredit, needed)
            val newRepaidAmount = pendingTx.repaidAmount + paymentTowardDebt
            availableCredit -= paymentTowardDebt

            val isQueuedDeferredDeduction = pendingTx.amount < pendingTx.debtAmount
            val nextEffectiveAmount = if (isQueuedDeferredDeduction) {
                (pendingTx.amount + paymentTowardDebt).coerceAtMost(pendingTx.debtAmount)
            } else {
                pendingTx.amount
            }

            val isFullyRepaid = newRepaidAmount >= pendingTx.debtAmount
            val newStatus = if (isFullyRepaid) {
                PocketMoneyTransaction.STATUS_REPAID
            } else {
                PocketMoneyTransaction.STATUS_PENDING_REPAYMENT
            }
            val repaymentNote = if (isFullyRepaid) {
                "Tunggakan Rp ${SimpRepository.formatRupiah(pendingTx.debtAmount)} (Ref: ${pendingTx.referenceNo}, Jadwal: ${pendingTx.date}) LUNAS otomatis dari setoran baru ($actorName) pada $nowStr"
            } else {
                "Cicilan tunggakan Rp ${SimpRepository.formatRupiah(newRepaidAmount)}/${SimpRepository.formatRupiah(pendingTx.debtAmount)} (Sisa: Rp ${SimpRepository.formatRupiah(pendingTx.debtAmount - newRepaidAmount)})"
            }

            updatedById[pendingTx.id] = pendingTx.copy(
                amount = nextEffectiveAmount,
                status = newStatus,
                repaidAmount = newRepaidAmount,
                repaidAt = nowStr,
                notes = if (pendingTx.notes.isBlank()) repaymentNote else "${pendingTx.notes} • $repaymentNote"
            )
        }

        if (updatedById.isNotEmpty()) {
            _pocketMoneyTransactions.value = _pocketMoneyTransactions.value.map { tx ->
                updatedById[tx.id] ?: tx
            }
        }
        val toPersistInRoom = buildList {
            if (depositTxToPersist != null) add(depositTxToPersist)
            addAll(updatedById.values)
        }
        if (toPersistInRoom.isNotEmpty()) {
            persistPocketMoneyToRoom(toPersistInRoom, context ?: core.appContext, isSynced = false)
        }
        refreshStudentPocketMoneyAndDebtState(studentId)

        val updatedBalanceAfterReconcile = getStudentBalance(studentId)
        val updatedDebtAfterReconcile = getStudentDebt(studentId)

        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        val db = if (hasAuth) core.getNamedFirestore(context ?: core.appContext) else null
        if (db != null) {
            val studentDocRef = db.collection("students").document(studentId)
            val depositDocRef = depositTxToPersist?.let { db.collection("pocket_money_transactions").document(it.id) }
            val pendingDocRefs = pendingAscending.map { tx ->
                tx.id to db.collection("pocket_money_transactions").document(tx.id)
            }

            db.runTransaction { firestoreTx ->
                val studentSnap = firestoreTx.get(studentDocRef)
                val depositSnap = depositDocRef?.let { firestoreTx.get(it) }
                val pendingSnaps = pendingDocRefs.map { (txId, docRef) ->
                    txId to firestoreTx.get(docRef)
                }

                val isDuplicateDeposit = depositSnap != null && depositSnap.exists()
                var txCreditPool = if (isDuplicateDeposit) 0L else depositAmount
                var totalRemainingDebtInTx = 0L
                val firestoreUpdatedPayloads = mutableListOf<Pair<DocumentReference, Map<String, Any>>>()
                val reconciledResults = mutableListOf<PocketMoneyTransaction>()

                for ((txId, snap) in pendingSnaps) {
                    val localFallback = pendingAscending.first { it.id == txId }
                    val docStatus = if (snap.exists()) {
                        snap.getString("status") ?: localFallback.status
                    } else {
                        localFallback.status
                    }
                    if (docStatus != PocketMoneyTransaction.STATUS_PENDING_REPAYMENT) continue

                    val docDebt = if (snap.exists()) {
                        snap.getLong("debtAmount") ?: localFallback.debtAmount
                    } else {
                        localFallback.debtAmount
                    }
                    val docRepaid = if (snap.exists()) {
                        snap.getLong("repaidAmount") ?: localFallback.repaidAmount
                    } else {
                        localFallback.repaidAmount
                    }
                    val docRemainingDebt = (docDebt - docRepaid).coerceAtLeast(0L)
                    if (docRemainingDebt <= 0L) continue

                    if (txCreditPool <= 0L) {
                        totalRemainingDebtInTx += docRemainingDebt
                        continue
                    }

                    val payAmt = minOf(txCreditPool, docRemainingDebt)
                    val nextRepaid = docRepaid + payAmt
                    txCreditPool -= payAmt
                    val nextRemaining = (docDebt - nextRepaid).coerceAtLeast(0L)
                    totalRemainingDebtInTx += nextRemaining

                    val fullySettled = nextRepaid >= docDebt
                    val nextStatus = if (fullySettled) {
                        PocketMoneyTransaction.STATUS_REPAID
                    } else {
                        PocketMoneyTransaction.STATUS_PENDING_REPAYMENT
                    }
                    val txNote = if (fullySettled) {
                        "Hutang Rp ${SimpRepository.formatRupiah(docDebt)} LUNAS otomatis dari setoran baru ($actorName)"
                    } else {
                        "Cicilan hutang Rp ${SimpRepository.formatRupiah(nextRepaid)}/${SimpRepository.formatRupiah(docDebt)} (Sisa hutang: Rp ${SimpRepository.formatRupiah(nextRemaining)})"
                    }
                    val mergedNotes = if (localFallback.notes.isBlank()) txNote else "${localFallback.notes} • $txNote"

                    val reconciledTx = (updatedById[txId] ?: localFallback).copy(
                        status = nextStatus,
                        debtAmount = docDebt,
                        repaidAmount = nextRepaid,
                        repaidAt = nowStr,
                        notes = mergedNotes
                    )
                    reconciledResults.add(reconciledTx)

                    val targetRef = db.collection("pocket_money_transactions").document(txId)
                    firestoreUpdatedPayloads.add(
                        targetRef to mapOf(
                            "status" to nextStatus,
                            "debtAmount" to docDebt,
                            "repaidAmount" to nextRepaid,
                            "repaidAt" to nowStr,
                            "notes" to reconciledTx.notes,
                            "updatedAt" to System.currentTimeMillis(),
                            "serverTimestamp" to FieldValue.serverTimestamp()
                        )
                    )
                }

                if (depositTxToPersist != null && depositDocRef != null && !isDuplicateDeposit) {
                    val depositMap = mapOf(
                        "id" to depositTxToPersist.id,
                        "studentId" to depositTxToPersist.studentId,
                        "studentName" to depositTxToPersist.studentName,
                        "type" to depositTxToPersist.type.name,
                        "amount" to depositTxToPersist.amount,
                        "categoryPurpose" to depositTxToPersist.categoryPurpose,
                        "date" to depositTxToPersist.date,
                        "referenceNo" to depositTxToPersist.referenceNo,
                        "recordedBy" to depositTxToPersist.recordedBy,
                        "notes" to depositTxToPersist.notes,
                        "cycleNumber" to depositTxToPersist.cycleNumber,
                        "isArchivedDepleted" to depositTxToPersist.isArchivedDepleted,
                        "status" to depositTxToPersist.status,
                        "debtAmount" to depositTxToPersist.debtAmount,
                        "repaidAmount" to depositTxToPersist.repaidAmount,
                        "repaidAt" to depositTxToPersist.repaidAt,
                        "updatedAt" to System.currentTimeMillis(),
                        "serverTimestamp" to FieldValue.serverTimestamp()
                    )
                    firestoreTx.set(depositDocRef, depositMap, SetOptions.merge())
                }

                for ((docRef, payload) in firestoreUpdatedPayloads) {
                    firestoreTx.set(docRef, payload, SetOptions.merge())
                }

                val prevFirestoreBalance = if (studentSnap.exists()) {
                    studentSnap.getLong("pocketMoneyBalance")
                        ?: studentSnap.getLong("pocketMoney")
                        ?: (updatedBalanceAfterReconcile - txCreditPool).coerceAtLeast(0L)
                } else {
                    (updatedBalanceAfterReconcile - txCreditPool).coerceAtLeast(0L)
                }
                val atomicNextBalance = if (studentSnap.exists() &&
                    (studentSnap.getLong("pocketMoneyBalance") != null || studentSnap.getLong("pocketMoney") != null)
                ) {
                    (prevFirestoreBalance + txCreditPool).coerceAtLeast(0L)
                } else {
                    updatedBalanceAfterReconcile
                }
                val atomicNextDebt = if (pendingSnaps.isNotEmpty()) totalRemainingDebtInTx else updatedDebtAfterReconcile

                val studentUpdateMap = mapOf(
                    "pocketMoneyBalance" to atomicNextBalance,
                    "pocketMoney" to atomicNextBalance,
                    "debtAmount" to atomicNextDebt,
                    "updatedAt" to System.currentTimeMillis(),
                    "serverTimestamp" to FieldValue.serverTimestamp()
                )
                if (studentSnap.exists()) {
                    firestoreTx.update(studentDocRef, studentUpdateMap)
                } else {
                    firestoreTx.set(studentDocRef, studentUpdateMap, SetOptions.merge())
                }

                reconciledResults.toList()
            }.addOnSuccessListener { txSettledList ->
                val syncedIds = buildList {
                    if (depositTxToPersist != null) add(depositTxToPersist.id)
                    txSettledList?.forEach { add(it.id) }
                }
                if (syncedIds.isNotEmpty()) {
                    markPocketMoneySyncedInRoom(syncedIds, context ?: core.appContext)
                }
                if (!txSettledList.isNullOrEmpty()) {
                    val settledById = txSettledList.associateBy { it.id }
                    synchronized(pocketMoneyMutationLock) {
                        _pocketMoneyTransactions.value = _pocketMoneyTransactions.value.map { tx ->
                            settledById[tx.id] ?: tx
                        }
                        refreshStudentPocketMoneyAndDebtState(studentId)
                    }
                }
            }.addOnFailureListener { e ->
                Log.e(
                    "SimpRepository",
                    "reconcileDebtAfterDeposit Firestore Transaction gagal untuk santri $studentId",
                    e
                )
                (context ?: core.appContext)?.let { ctx ->
                    com.example.service.FirestoreTransactionSyncWorker.enqueueImmediateWhenOnline(ctx, "deposit_tx_retry")
                }
            }
        }

        updatedById.values.toList()
    }

    fun reconcileStudentPendingRepayments(
        studentId: String,
        depositAmount: Long,
        actorName: String = core._currentUser.value.name,
        context: Context? = core.appContext
    ): List<PocketMoneyTransaction> {
        return reconcileDebtAfterDeposit(
            studentId = studentId,
            depositAmount = depositAmount,
            actorName = actorName,
            context = context
        )
    }

    fun addPocketMoneyAudit(
        studentId: String,
        amount: Long,
        type: PocketMoneyType,
        categoryPurpose: String,
        actorName: String,
        actorRole: String,
        refNo: String,
        notes: String = ""
    ) {
        val prevBal = getStudentBalance(studentId)
        val pendingDebtBefore = getStudentDebt(studentId)
        val newBal = if (type == PocketMoneyType.IN) {
            val debtPaid = minOf(pendingDebtBefore, amount.coerceAtLeast(0L))
            prevBal + (amount - debtPaid).coerceAtLeast(0L)
        } else {
            (prevBal - amount).coerceAtLeast(0L)
        }
        val student = core._students.value.find { it.id == studentId }
        val stName = student?.fullName ?: "Santri"
        val stNis = student?.nis ?: "2024.01.001"
        val stClass = student?.className ?: "Kelas 2 Wustho A"
        val nowStr = SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", Locale.getDefault()).format(Date())

        val auditLog = PocketMoneyAuditLog(
            id = "aud_pm_" + UUID.randomUUID().toString().take(6),
            timestamp = nowStr,
            studentId = studentId,
            studentName = stName,
            studentNis = stNis,
            className = stClass,
            actorName = actorName,
            actorRole = actorRole,
            transactionType = type,
            categoryPurpose = categoryPurpose,
            amount = amount,
            previousBalance = prevBal,
            newBalance = newBal,
            referenceNo = refNo,
            notes = notes
        )

        _pocketMoneyAuditLogs.value = listOf(auditLog) + _pocketMoneyAuditLogs.value
    }

    fun processTransactionAtomic(
        studentId: String,
        amount: Long,
        type: PocketMoneyType = PocketMoneyType.OUT,
        purpose: String = "Transaksi Uang Saku",
        recordedBy: String = core._currentUser.value.name,
        context: Context? = core.appContext
    ): PocketMoneyTransaction {
        val student = core._students.value.find { it.id == studentId }
        val studentName = student?.fullName ?: "Santri"
        val studentNis = student?.nis.orEmpty().ifBlank { studentId }
        val ref = "INV/STR/${System.currentTimeMillis()}/$studentNis"
        val nowStr = SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", Locale.getDefault()).format(Date())
        val activeCycle = _pocketMoneyTransactions.value
            .filter { it.studentId == studentId }
            .maxOfOrNull { it.cycleNumber } ?: 1

        val initialTx = PocketMoneyTransaction(
            id = DeterministicSyncIdGenerator.pocketMoneyManualTxId(studentId, type, amount, ref),
            studentId = studentId,
            studentName = studentName,
            type = type,
            amount = amount,
            categoryPurpose = purpose,
            date = nowStr,
            referenceNo = ref,
            recordedBy = recordedBy,
            notes = purpose,
            cycleNumber = activeCycle,
            isArchivedDepleted = false
        )
        return processTransactionAtomic(initialTx, context)
    }

    fun processTransactionAtomic(
        transaction: PocketMoneyTransaction,
        context: Context? = core.appContext
    ): PocketMoneyTransaction = synchronized(pocketMoneyMutationLock) {
        val existingDeterministic = _pocketMoneyTransactions.value.find { it.id == transaction.id }
        if (existingDeterministic != null &&
            (transaction.id.startsWith("pmt_w2k_") ||
                transaction.id.startsWith("pmt_sch_") ||
                transaction.id.startsWith("pmt_canteen_"))
        ) {
            return@synchronized existingDeterministic
        }

        val studentId = transaction.studentId
        val activeBefore = _pocketMoneyTransactions.value
            .filter { it.studentId == studentId && it.id != transaction.id }
            .filterActivePocketMoneyCycle()
        val hasActiveInTx = activeBefore.any { it.type == PocketMoneyType.IN }
        val alreadyHasActiveInitTx = activeBefore.any { it.id.startsWith("pmt_init_${studentId}") }
        var createdSeedTx: PocketMoneyTransaction? = null
        if (!hasActiveInTx && !alreadyHasActiveInitTx) {
            val studentObj = core._students.value.find { it.id == studentId }
            val initialSeededPocketMoney = studentObj?.pocketMoney ?: 0L
            if (initialSeededPocketMoney > 0L) {
                val targetCycle = maxOf(
                    transaction.cycleNumber,
                    activeBefore.maxOfOrNull { it.cycleNumber } ?: 1
                )
                val seedId = if (_pocketMoneyTransactions.value.none { it.id == "pmt_init_${studentId}" }) {
                    "pmt_init_${studentId}"
                } else {
                    "pmt_init_${studentId}_c${targetCycle}"
                }
                val seedTx = PocketMoneyTransaction(
                    id = seedId,
                    studentId = studentId,
                    studentName = studentObj?.fullName ?: transaction.studentName,
                    type = PocketMoneyType.IN,
                    amount = initialSeededPocketMoney,
                    categoryPurpose = "Saldo Awal Uang Saku",
                    date = transaction.date,
                    referenceNo = "INIT/$studentId",
                    recordedBy = "Sistem",
                    notes = "Saldo awal uang saku santri",
                    cycleNumber = targetCycle,
                    isArchivedDepleted = false,
                    status = PocketMoneyTransaction.STATUS_COMPLETED
                )
                createdSeedTx = seedTx
                _pocketMoneyTransactions.value = _pocketMoneyTransactions.value + seedTx
                persistPocketMoneyToRoom(listOf(seedTx), context ?: core.appContext, isSynced = false)
            }
        }

        reconcileCoveredPendingDebtsIfNeeded(studentId, context)
        val currentAvailable = getStudentBalance(studentId)

        val finalizedTx = if (transaction.type == PocketMoneyType.OUT) {
            if (currentAvailable < transaction.amount) {
                val shortfall = (transaction.amount - currentAvailable.coerceAtLeast(0L)).coerceAtLeast(0L)
                val debtNote = if (transaction.notes.isBlank()) {
                    "Saldo kurang: Tercatat hutang Rp ${SimpRepository.formatRupiah(shortfall)} (PENDING_REPAYMENT)"
                } else {
                    "${transaction.notes} • Saldo kurang: Tercatat hutang Rp ${SimpRepository.formatRupiah(shortfall)} (PENDING_REPAYMENT)"
                }
                transaction.copy(
                    status = PocketMoneyTransaction.STATUS_PENDING_REPAYMENT,
                    debtAmount = shortfall,
                    repaidAmount = 0L,
                    notes = debtNote
                )
            } else {
                transaction.copy(
                    status = PocketMoneyTransaction.STATUS_COMPLETED,
                    debtAmount = 0L,
                    repaidAmount = 0L
                )
            }
        } else {
            transaction.copy(
                status = PocketMoneyTransaction.STATUS_COMPLETED,
                debtAmount = 0L,
                repaidAmount = 0L
            )
        }

        val alreadyExists = _pocketMoneyTransactions.value.any { it.id == finalizedTx.id }
        if (alreadyExists) {
            _pocketMoneyTransactions.value = _pocketMoneyTransactions.value.map {
                if (it.id == finalizedTx.id) finalizedTx else it
            }
        } else {
            _pocketMoneyTransactions.value = listOf(finalizedTx) + _pocketMoneyTransactions.value
        }
        persistPocketMoneyToRoom(listOf(finalizedTx), context ?: core.appContext, isSynced = false)

        if (finalizedTx.type == PocketMoneyType.IN) {
            reconcileDebtAfterDeposit(
                depositTransaction = finalizedTx,
                context = context
            )
            return@synchronized _pocketMoneyTransactions.value.find { it.id == finalizedTx.id } ?: finalizedTx
        }

        refreshStudentPocketMoneyAndDebtState(studentId)
        val expectedPostBalance = getStudentBalance(studentId)
        val expectedPostDebt = getStudentDebt(studentId)

        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        val db = if (hasAuth) core.getNamedFirestore(context ?: core.appContext) else null
        if (db != null) {
            val txDocRef = db.collection("pocket_money_transactions").document(finalizedTx.id)
            val studentDocRef = db.collection("students").document(studentId)

            db.runTransaction { firestoreTx ->
                val studentSnap = firestoreTx.get(studentDocRef)
                val existingTxSnap = firestoreTx.get(txDocRef)
                if (existingTxSnap.exists()) {
                    return@runTransaction false
                }

                createdSeedTx?.let { seed ->
                    val seedDocRef = db.collection("pocket_money_transactions").document(seed.id)
                    firestoreTx.set(
                        seedDocRef,
                        mapOf(
                            "id" to seed.id,
                            "studentId" to seed.studentId,
                            "studentName" to seed.studentName,
                            "type" to seed.type.name,
                            "amount" to seed.amount,
                            "categoryPurpose" to seed.categoryPurpose,
                            "date" to seed.date,
                            "referenceNo" to seed.referenceNo,
                            "recordedBy" to seed.recordedBy,
                            "notes" to seed.notes,
                            "cycleNumber" to seed.cycleNumber,
                            "isArchivedDepleted" to seed.isArchivedDepleted,
                            "status" to seed.status,
                            "debtAmount" to seed.debtAmount,
                            "repaidAmount" to seed.repaidAmount,
                            "repaidAt" to seed.repaidAt,
                            "updatedAt" to System.currentTimeMillis(),
                            "serverTimestamp" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    )
                }

                val txMap = mapOf(
                    "id" to finalizedTx.id,
                    "studentId" to finalizedTx.studentId,
                    "studentName" to finalizedTx.studentName,
                    "type" to finalizedTx.type.name,
                    "amount" to finalizedTx.amount,
                    "categoryPurpose" to finalizedTx.categoryPurpose,
                    "date" to finalizedTx.date,
                    "referenceNo" to finalizedTx.referenceNo,
                    "recordedBy" to finalizedTx.recordedBy,
                    "notes" to finalizedTx.notes,
                    "cycleNumber" to finalizedTx.cycleNumber,
                    "isArchivedDepleted" to finalizedTx.isArchivedDepleted,
                    "status" to finalizedTx.status,
                    "debtAmount" to finalizedTx.debtAmount,
                    "repaidAmount" to finalizedTx.repaidAmount,
                    "repaidAt" to finalizedTx.repaidAt,
                    "updatedAt" to System.currentTimeMillis(),
                    "serverTimestamp" to FieldValue.serverTimestamp()
                )
                firestoreTx.set(txDocRef, txMap, SetOptions.merge())

                val hasServerBal = studentSnap.exists() &&
                    (studentSnap.getLong("pocketMoneyBalance") != null || studentSnap.getLong("pocketMoney") != null)
                val serverBal = studentSnap.getLong("pocketMoneyBalance")
                    ?: studentSnap.getLong("pocketMoney")
                    ?: expectedPostBalance
                val serverDebt = studentSnap.getLong("debtAmount") ?: 0L
                val (atomicPostBalance, atomicPostDebt) = if (!hasServerBal) {
                    expectedPostBalance to expectedPostDebt
                } else {
                    val computed = computeAtomicPocketMoneyBalanceUpdate(
                        serverBalance = serverBal,
                        serverDebt = serverDebt,
                        tx = finalizedTx,
                        txAlreadyExists = false
                    )
                    computed.nextBalance to computed.nextDebt
                }

                val studentBalanceMap = mapOf(
                    "pocketMoneyBalance" to atomicPostBalance,
                    "pocketMoney" to atomicPostBalance,
                    "debtAmount" to atomicPostDebt,
                    "updatedAt" to System.currentTimeMillis(),
                    "serverTimestamp" to FieldValue.serverTimestamp()
                )
                if (studentSnap.exists()) {
                    firestoreTx.update(studentDocRef, studentBalanceMap)
                } else {
                    firestoreTx.set(studentDocRef, studentBalanceMap, SetOptions.merge())
                }
                true
            }.addOnSuccessListener {
                markPocketMoneySyncedInRoom(
                    listOfNotNull(finalizedTx.id, createdSeedTx?.id),
                    context ?: core.appContext
                )
            }.addOnFailureListener { e ->
                Log.e("SimpRepository", "Transaksi atomik Firestore gagal untuk: ${finalizedTx.id}", e)
                (context ?: core.appContext)?.let { ctx ->
                    com.example.service.FirestoreTransactionSyncWorker.enqueueImmediateWhenOnline(ctx, "atomic_pm_tx_retry")
                }
            }
        }

        _pocketMoneyTransactions.value.find { it.id == finalizedTx.id } ?: finalizedTx
    }

    /**
     * Transaksi kantin RFID/NFC atomik lintas perangkat:
     * Mencatat mutasi uang saku, memperbarui saldo santri, dan memperbarui akumulasi belanja harian kartu RFID
     * dalam satu `FirebaseFirestore.runTransaction` + `FieldValue.serverTimestamp()` dan UUID deterministik.
     */
    fun executeRfidCanteenPurchaseAtomic(
        studentId: String,
        amount: Long,
        itemsSummary: String,
        todayIso: String,
        spentTodayBefore: Long,
        updatedCard: StudentRfidCard,
        cashierName: String,
        referenceNo: String,
        context: Context? = core.appContext
    ): PocketMoneyTransaction = synchronized(pocketMoneyMutationLock) {
        val student = core._students.value.find { it.id == studentId }
        val studentName = student?.fullName ?: updatedCard.studentName.ifBlank { "Santri" }
        val nowStr = SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", Locale.getDefault()).format(Date())
        val activeCycle = _pocketMoneyTransactions.value
            .filter { it.studentId == studentId }
            .maxOfOrNull { it.cycleNumber } ?: 1
        val purposeLabel = "[Konsumsi] Jajan Kantin: $itemsSummary a.n $studentName"
        val deterministicTxId = DeterministicSyncIdGenerator.pocketMoneyCanteenTapId(
            studentId = studentId,
            amount = amount,
            todayIso = todayIso,
            spentTodayBefore = spentTodayBefore,
            itemsSummary = itemsSummary
        )

        val existingTx = _pocketMoneyTransactions.value.find { it.id == deterministicTxId }
        if (existingTx != null) {
            return@synchronized existingTx
        }

        val tx = PocketMoneyTransaction(
            id = deterministicTxId,
            studentId = studentId,
            studentName = studentName,
            type = PocketMoneyType.OUT,
            amount = amount,
            categoryPurpose = purposeLabel,
            date = nowStr,
            referenceNo = referenceNo,
            recordedBy = cashierName,
            notes = purposeLabel,
            cycleNumber = activeCycle,
            isArchivedDepleted = false,
            status = PocketMoneyTransaction.STATUS_COMPLETED
        )

        // Pastikan saldo awal santri (seed) tercatat bila belum ada transaksi masuk aktif
        val activeBefore = _pocketMoneyTransactions.value
            .filter { it.studentId == studentId && it.id != deterministicTxId }
            .filterActivePocketMoneyCycle()
        val hasActiveInTx = activeBefore.any { it.type == PocketMoneyType.IN }
        val alreadyHasInit = activeBefore.any { it.id.startsWith("pmt_init_${studentId}") }
        var createdSeedTx: PocketMoneyTransaction? = null
        if (!hasActiveInTx && !alreadyHasInit) {
            val initialSeeded = student?.pocketMoney ?: 0L
            if (initialSeeded > 0L) {
                val seedTx = PocketMoneyTransaction(
                    id = if (_pocketMoneyTransactions.value.none { it.id == "pmt_init_${studentId}" }) {
                        "pmt_init_${studentId}"
                    } else {
                        "pmt_init_${studentId}_c${activeCycle}"
                    },
                    studentId = studentId,
                    studentName = studentName,
                    type = PocketMoneyType.IN,
                    amount = initialSeeded,
                    categoryPurpose = "Saldo Awal Uang Saku",
                    date = nowStr,
                    referenceNo = "INIT/$studentId",
                    recordedBy = "Sistem",
                    notes = "Saldo awal uang saku santri",
                    cycleNumber = activeCycle,
                    isArchivedDepleted = false,
                    status = PocketMoneyTransaction.STATUS_COMPLETED
                )
                createdSeedTx = seedTx
                _pocketMoneyTransactions.value = _pocketMoneyTransactions.value + seedTx
                persistPocketMoneyToRoom(listOf(seedTx), context ?: core.appContext, isSynced = false)
            }
        }

        // 1. Update lokal instan + simpan ke Room (`is_synced = false`)
        _pocketMoneyTransactions.value = listOf(tx) + _pocketMoneyTransactions.value
        persistPocketMoneyToRoom(listOf(tx), context ?: core.appContext, isSynced = false)
        refreshStudentPocketMoneyAndDebtState(studentId)
        val expectedPostBalance = getStudentBalance(studentId)
        val expectedPostDebt = getStudentDebt(studentId)

        val cardsMutable = _rfidCards.value.toMutableMap()
        cardsMutable[studentId] = updatedCard
        _rfidCards.value = cardsMutable

        addPocketMoneyAudit(
            studentId = studentId,
            amount = amount,
            type = PocketMoneyType.OUT,
            categoryPurpose = purposeLabel,
            actorName = cashierName,
            actorRole = "Kasir Kantin",
            refNo = referenceNo,
            notes = "Tap RFID Kantin: $itemsSummary"
        )

        // 2. Satu transaksi atomik Firestore untuk `pocket_money_transactions` + `students` + `rfid_cards`
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        val db = if (hasAuth) core.getNamedFirestore(context ?: core.appContext) else null
        if (db != null) {
            val txDocRef = db.collection("pocket_money_transactions").document(tx.id)
            val seedDocRef = createdSeedTx?.let { db.collection("pocket_money_transactions").document(it.id) }
            val studentDocRef = db.collection("students").document(studentId)
            val cardDocRef = db.collection("rfid_cards").document(studentId)
            val nowMs = System.currentTimeMillis()

            db.runTransaction { firestoreTx ->
                val existingTxSnap = firestoreTx.get(txDocRef)
                val existingSeedSnap = seedDocRef?.let { firestoreTx.get(it) }
                val studentSnap = firestoreTx.get(studentDocRef)
                val cardSnap = firestoreTx.get(cardDocRef)

                if (existingTxSnap.exists()) {
                    return@runTransaction false
                }

                val hasServerBal = studentSnap.exists() &&
                    (studentSnap.getLong("pocketMoneyBalance") != null || studentSnap.getLong("pocketMoney") != null)
                val serverBal = studentSnap.getLong("pocketMoneyBalance")
                    ?: studentSnap.getLong("pocketMoney")
                    ?: expectedPostBalance
                val serverDebt = studentSnap.getLong("debtAmount") ?: expectedPostDebt
                val computed = if (!hasServerBal) {
                    AtomicBalanceResult(true, expectedPostBalance, expectedPostDebt)
                } else {
                    computeAtomicPocketMoneyBalanceUpdate(serverBal, serverDebt, tx, txAlreadyExists = false)
                }

                if (createdSeedTx != null && seedDocRef != null && existingSeedSnap?.exists() != true) {
                    val seedMap = mapOf(
                        "id" to createdSeedTx.id,
                        "studentId" to createdSeedTx.studentId,
                        "studentName" to createdSeedTx.studentName,
                        "type" to createdSeedTx.type.name,
                        "amount" to createdSeedTx.amount,
                        "categoryPurpose" to createdSeedTx.categoryPurpose,
                        "date" to createdSeedTx.date,
                        "referenceNo" to createdSeedTx.referenceNo,
                        "recordedBy" to createdSeedTx.recordedBy,
                        "notes" to createdSeedTx.notes,
                        "cycleNumber" to createdSeedTx.cycleNumber,
                        "isArchivedDepleted" to createdSeedTx.isArchivedDepleted,
                        "status" to createdSeedTx.status,
                        "debtAmount" to createdSeedTx.debtAmount,
                        "repaidAmount" to createdSeedTx.repaidAmount,
                        "repaidAt" to createdSeedTx.repaidAt,
                        "updatedAt" to nowMs,
                        "serverTimestamp" to FieldValue.serverTimestamp()
                    )
                    firestoreTx.set(seedDocRef, seedMap, SetOptions.merge())
                }

                val txMap = mapOf(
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
                    "updatedAt" to nowMs,
                    "serverTimestamp" to FieldValue.serverTimestamp()
                )
                firestoreTx.set(txDocRef, txMap, SetOptions.merge())

                val studentUpdateMap = mapOf(
                    "pocketMoneyBalance" to computed.nextBalance,
                    "pocketMoney" to computed.nextBalance,
                    "debtAmount" to computed.nextDebt,
                    "updatedAt" to nowMs,
                    "serverTimestamp" to FieldValue.serverTimestamp()
                )
                if (studentSnap.exists()) {
                    firestoreTx.update(studentDocRef, studentUpdateMap)
                } else {
                    firestoreTx.set(studentDocRef, studentUpdateMap + ("id" to studentId), SetOptions.merge())
                }

                val serverLastSpentDate = cardSnap.getString("lastSpentDate") ?: ""
                val serverTodaySpent = if (serverLastSpentDate == todayIso) {
                    cardSnap.getLong("todaySpentAmount") ?: 0L
                } else {
                    0L
                }
                val atomicTodaySpent = maxOf(serverTodaySpent + amount, updatedCard.todaySpentAmount)
                val cardPayload = mapOf(
                    "cardId" to updatedCard.cardId,
                    "studentId" to updatedCard.studentId,
                    "studentName" to updatedCard.studentName,
                    "studentNis" to updatedCard.studentNis,
                    "dailySpendingLimit" to updatedCard.dailySpendingLimit,
                    "singleTransactionLimit" to updatedCard.singleTransactionLimit,
                    "todaySpentAmount" to atomicTodaySpent,
                    "lastSpentDate" to todayIso,
                    "isBlocked" to updatedCard.isBlocked,
                    "rfidUid" to updatedCard.rfidUid,
                    "pinHash" to updatedCard.pinHash,
                    "pinLength" to updatedCard.pinLength,
                    "allowCanteen" to updatedCard.allowCanteen,
                    "allowCooperative" to updatedCard.allowCooperative,
                    "allowLaundry" to updatedCard.allowLaundry,
                    "notifyGuardianOnEveryTransaction" to updatedCard.notifyGuardianOnEveryTransaction,
                    "minimumBalanceThreshold" to updatedCard.minimumBalanceThreshold,
                    "notifyOnLowBalance" to updatedCard.notifyOnLowBalance,
                    "lastLowBalanceNotifiedAmount" to updatedCard.lastLowBalanceNotifiedAmount,
                    "lastTransactionAt" to updatedCard.lastTransactionAt,
                    "updatedAt" to nowMs,
                    "serverTimestamp" to FieldValue.serverTimestamp()
                )
                firestoreTx.set(cardDocRef, cardPayload, SetOptions.merge())
                true
            }.addOnSuccessListener {
                markPocketMoneySyncedInRoom(listOfNotNull(tx.id, createdSeedTx?.id), context ?: core.appContext)
            }.addOnFailureListener { e ->
                Log.w("SimpRepository", "Atomic RFID canteen tx pending retry (${tx.id}): ${e.message}")
                (context ?: core.appContext)?.let { ctx ->
                    com.example.service.FirestoreTransactionSyncWorker.enqueueImmediateWhenOnline(ctx, "rfid_canteen_tx_retry")
                }
            }
        }

        core.triggerAutoSyncSnapshot("Auto-sync tap RFID kantin: $studentName")
        tx
    }

    private fun syncQueuedPendingTxToFirestoreAtomic(
        pendingTx: PocketMoneyTransaction,
        context: Context? = core.appContext
    ) {
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = core.getNamedFirestore(context ?: core.appContext) ?: return
        val txDocRef = db.collection("pocket_money_transactions").document(pendingTx.id)
        val studentDocRef = db.collection("students").document(pendingTx.studentId)
        db.runTransaction { firestoreTx ->
            val studentSnap = firestoreTx.get(studentDocRef)
            val txSnap = firestoreTx.get(txDocRef)
            if (txSnap.exists()) return@runTransaction false
            val txMap = mapOf(
                "id" to pendingTx.id,
                "studentId" to pendingTx.studentId,
                "studentName" to pendingTx.studentName,
                "type" to pendingTx.type.name,
                "amount" to pendingTx.amount,
                "categoryPurpose" to pendingTx.categoryPurpose,
                "date" to pendingTx.date,
                "referenceNo" to pendingTx.referenceNo,
                "recordedBy" to pendingTx.recordedBy,
                "notes" to pendingTx.notes,
                "cycleNumber" to pendingTx.cycleNumber,
                "isArchivedDepleted" to pendingTx.isArchivedDepleted,
                "status" to pendingTx.status,
                "debtAmount" to pendingTx.debtAmount,
                "repaidAmount" to pendingTx.repaidAmount,
                "repaidAt" to pendingTx.repaidAt,
                "updatedAt" to System.currentTimeMillis(),
                "serverTimestamp" to FieldValue.serverTimestamp()
            )
            firestoreTx.set(txDocRef, txMap, SetOptions.merge())
            val serverDebt = if (studentSnap.exists()) (studentSnap.getLong("debtAmount") ?: 0L) else 0L
            val studentUpdate = mapOf(
                "debtAmount" to (serverDebt + pendingTx.debtAmount),
                "updatedAt" to System.currentTimeMillis(),
                "serverTimestamp" to FieldValue.serverTimestamp()
            )
            if (studentSnap.exists()) {
                firestoreTx.update(studentDocRef, studentUpdate)
            } else {
                firestoreTx.set(studentDocRef, studentUpdate, SetOptions.merge())
            }
            true
        }.addOnSuccessListener {
            markPocketMoneySyncedInRoom(listOf(pendingTx.id), context ?: core.appContext)
        }.addOnFailureListener { e ->
            Log.w("SimpRepository", "Queued pending tx sync tertunda untuk ${pendingTx.id}: ${e.message}")
            (context ?: core.appContext)?.let { ctx ->
                com.example.service.FirestoreTransactionSyncWorker.enqueueImmediateWhenOnline(ctx, "pending_debt_tx_retry")
            }
        }
    }

    fun syncPocketMoneyTransactionAtomic(transaction: PocketMoneyTransaction, context: Context? = core.appContext) {
        processTransactionAtomic(transaction, context)
    }

    fun topUpPocketMoneyViaDana(studentId: String, amount: Long, payerName: String): PocketMoneyTransaction = synchronized(pocketMoneyMutationLock) {
        val student = core._students.value.find { it.id == studentId }
        val studentName = student?.fullName ?: "Santri"
        val studentNis = student?.nis.orEmpty().ifBlank { studentId }
        val ref = "INV/STR/${System.currentTimeMillis()}/$studentNis"
        val nowStr = SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", Locale.getDefault()).format(Date())

        val prevBal = getStudentBalance(studentId)
        val activeDebt = getStudentDebt(studentId)
        val existingStudentTxs = _pocketMoneyTransactions.value.filter { it.studentId == studentId }
        val isStartingNewCycleAfterDepleted = existingStudentTxs.isNotEmpty() && prevBal <= 0L && activeDebt <= 0L
        val currentCycle = existingStudentTxs.maxOfOrNull { it.cycleNumber } ?: 1
        val targetCycle = if (isStartingNewCycleAfterDepleted) currentCycle + 1 else currentCycle

        val hasExplicitStudentName = payerName.contains("a.n", ignoreCase = true) || payerName.contains(studentName, ignoreCase = true)
        val purposeLabel = if (isStartingNewCycleAfterDepleted) {
            if (hasExplicitStudentName) {
                "Setoran Baru #${targetCycle} ($payerName)"
            } else {
                "Setoran Baru #${targetCycle} ($payerName a.n $studentName)"
            }
        } else {
            if (hasExplicitStudentName) {
                payerName
            } else {
                "$payerName a.n $studentName"
            }
        }
        val notesLabel = if (isStartingNewCycleAfterDepleted) {
            "Periode Uang Saku Baru #${targetCycle} a.n $studentName (Saldo sebelumnya Rp 0 / Habis — histori lama dipisah otomatis)"
        } else {
            "Setoran Uang Saku a.n $studentName terverifikasi otomatis"
        }

        val actorRoleTitle = core._currentUser.value.role.title.ifBlank { "Wali Santri" }
        addPocketMoneyAudit(
            studentId = studentId,
            amount = amount,
            type = PocketMoneyType.IN,
            categoryPurpose = purposeLabel,
            actorName = payerName,
            actorRole = actorRoleTitle,
            refNo = ref,
            notes = notesLabel
        )

        val updatedExistingList = if (isStartingNewCycleAfterDepleted) {
            _pocketMoneyTransactions.value.map { tx ->
                if (tx.studentId == studentId && !tx.isArchivedDepleted) {
                    tx.copy(isArchivedDepleted = true)
                } else {
                    tx
                }
            }
        } else {
            _pocketMoneyTransactions.value
        }

        val transaction = PocketMoneyTransaction(
            id = DeterministicSyncIdGenerator.pocketMoneyManualTxId(studentId, PocketMoneyType.IN, amount, ref),
            studentId = studentId,
            studentName = studentName,
            type = PocketMoneyType.IN,
            amount = amount,
            categoryPurpose = purposeLabel,
            date = nowStr,
            referenceNo = ref,
            recordedBy = payerName,
            notes = notesLabel,
            cycleNumber = targetCycle,
            isArchivedDepleted = false
        )

        _pocketMoneyTransactions.value = updatedExistingList
        if (isStartingNewCycleAfterDepleted) {
            persistPocketMoneyToRoom(updatedExistingList.filter { it.studentId == studentId })
        }
        val processedTx = processTransactionAtomic(transaction)
        core.addAuditLog(
            payerName,
            actorRoleTitle,
            "POCKET_MONEY_TOPUP",
            if (isStartingNewCycleAfterDepleted) {
                "Penerimaan Setoran Periode Baru #${targetCycle} a.n ${studentName} Rp ${SimpRepository.formatRupiah(amount)} (Histori lama saat saldo Rp 0 dipisah otomatis)"
            } else {
                "Penerimaan Setoran Uang Saku a.n ${studentName} Rp ${SimpRepository.formatRupiah(amount)} ($purposeLabel)"
            }
        )
        core.triggerAutoSyncSnapshot("Auto-sync setoran uang saku: $studentName")
        processedTx
    }

    fun withdrawPocketMoney(studentId: String, amount: Long, purpose: String, recordedBy: String): PocketMoneyTransaction = synchronized(pocketMoneyMutationLock) {
        val student = core._students.value.find { it.id == studentId }
        val studentName = student?.fullName ?: "Santri"
        val studentNis = student?.nis.orEmpty().ifBlank { studentId }
        val ref = "INV/STR/${System.currentTimeMillis()}/$studentNis"
        val nowStr = SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", Locale.getDefault()).format(Date())
        val activeCycle = _pocketMoneyTransactions.value
            .filter { it.studentId == studentId }
            .maxOfOrNull { it.cycleNumber } ?: 1

        val hasExplicitStudentName = purpose.contains("a.n", ignoreCase = true) || purpose.contains(studentName, ignoreCase = true)
        val finalPurposeLabel = if (hasExplicitStudentName) purpose else "$purpose a.n $studentName"

        addPocketMoneyAudit(
            studentId = studentId,
            amount = amount,
            type = PocketMoneyType.OUT,
            categoryPurpose = finalPurposeLabel,
            actorName = recordedBy,
            actorRole = core._currentUser.value.role.title,
            refNo = ref,
            notes = "Penarikan/Pengeluaran Tunai Uang Saku a.n $studentName"
        )

        val transaction = PocketMoneyTransaction(
            id = DeterministicSyncIdGenerator.pocketMoneyManualTxId(studentId, PocketMoneyType.OUT, amount, ref),
            studentId = studentId,
            studentName = studentName,
            type = PocketMoneyType.OUT,
            amount = amount,
            categoryPurpose = finalPurposeLabel,
            date = nowStr,
            referenceNo = ref,
            recordedBy = recordedBy,
            notes = finalPurposeLabel,
            cycleNumber = activeCycle,
            isArchivedDepleted = false
        )

        val processedTx = processTransactionAtomic(transaction)
        core.addAuditLog(recordedBy, "Pengurus / Bendahara", "POCKET_MONEY_WITHDRAW", "Pengeluaran Uang Saku a.n ${studentName} Rp ${SimpRepository.formatRupiah(amount)} untuk ${finalPurposeLabel}")
        core.triggerAutoSyncSnapshot("Auto-sync transaksi uang saku: $studentName")
        processedTx
    }

    fun getEffectiveDailySpendingLimitForStudent(
        studentId: String,
        balanceOverride: Long? = null
    ): Long {
        val config = getEffectiveControlPolicyForStudent(studentId)
        val bal = balanceOverride ?: getStudentBalance(studentId)
        val customCardLimit = _rfidCards.value[studentId]?.dailySpendingLimit?.takeIf { it > 0L }
        return computeDynamicDailyLimit(
            currentBalance = bal,
            config = config,
            customCardDailyLimit = customCardLimit
        )
    }

    fun getEffectiveWeeklySpendingLimitForStudent(studentId: String): Pair<Long, String> {
        val config = getEffectiveControlPolicyForStudent(studentId)
        return config.weeklySpendingLimit to config.resolvedWeeklyLimitStatusLabel()
    }

    fun updateStudentWeeklySpendingLimit(
        studentId: String,
        weeklyLimit: Long,
        isCustomGuardianLimit: Boolean = weeklyLimit != PocketMoneyControlPolicyConfig.DEFAULT_WEEKLY_SPENDING_LIMIT
    ) {
        val sanitizedLimit = weeklyLimit.coerceAtLeast(5_000L)
        val current = getEffectiveControlPolicyForStudent(studentId)
        val actor = core._currentUser.value
        val stampedRole = if (actor.role == UserRole.GUARDIAN || isCustomGuardianLimit) {
            PocketMoneyControlPolicyConfig.ROLE_LABEL_GUARDIAN
        } else {
            PocketMoneyControlPolicyConfig.normalizeSetterRoleLabel(roleEnum = actor.role)
        }
        val stampedAt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.forLanguageTag("id-ID")).format(Date())
        val updated = current.copy(
            weeklySpendingLimit = sanitizedLimit,
            isCustomGuardianWeeklyLimit = isCustomGuardianLimit || actor.role == UserRole.GUARDIAN,
            limitSetByRole = stampedRole,
            limitSetByName = actor.name,
            limitUpdatedAt = stampedAt
        )
        updateStudentPocketMoneyControlPolicy(studentId, updated)
    }

    fun updatePocketMoneyControlPolicy(config: PocketMoneyControlPolicyConfig) {
        val actor = core._currentUser.value
        val stampedAt = config.limitUpdatedAt.ifBlank {
            SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.forLanguageTag("id-ID")).format(Date())
        }
        val stampedConfig = config.copy(
            limitSetByRole = config.limitSetByRole.ifBlank {
                PocketMoneyControlPolicyConfig.normalizeSetterRoleLabel(roleEnum = actor.role)
            },
            limitSetByName = config.limitSetByName.ifBlank { actor.name },
            limitUpdatedAt = stampedAt
        )
        _pocketMoneyControlPolicy.value = stampedConfig
        syncPocketMoneyPolicyToCloud()
        val nowMillis = System.currentTimeMillis()
        val customIds = _studentPocketMoneyControlPolicies.value.keys
        val affectedStudents = core._students.value.filter { it.id !in customIds }
        if (affectedStudents.isNotEmpty()) {
            val notifs = affectedStudents.mapIndexed { idx, st ->
                val bal = getStudentBalance(st.id)
                val effectiveLimit = getEffectiveDailySpendingLimitForStudent(st.id, bal)
                PocketMoneyNotificationService.instance.buildDailyLimitUpdatedNotification(
                    studentId = st.id,
                    nis = st.nis,
                    studentName = st.fullName,
                    dailyLimit = effectiveLimit,
                    currentBalance = bal,
                    mondayAmount = stampedConfig.mondayDeductionAmount,
                    fridayAmount = stampedConfig.fridayDeductionAmount,
                    weeklyLimit = stampedConfig.weeklySpendingLimit,
                    weeklyLimitStatusLabel = stampedConfig.resolvedWeeklyLimitStatusLabel(),
                    recordedBy = actor.name,
                    recordedByRole = actor.role.title,
                    nowMillis = nowMillis + idx
                )
            }
            PocketMoneyNotificationService.instance.recordDailyLimitUpdatedNotifications(
                context = core.appContext,
                entries = notifs,
                currentUser = actor
            )
        }
        core.addAuditLog(
            actor = actor.name,
            role = actor.role.title,
            actionType = "POCKET_MONEY_CONTROL_POLICY_UPDATE",
            description = "Pengaturan Kontrol Pengeluaran (Default) diperbarui oleh ${stampedConfig.resolvedSetterRoleLabel()}: ${stampedConfig.shortagePolicy.shortLabel}, " +
                "Limit Mingguan ${SimpRepository.formatRupiah(stampedConfig.weeklySpendingLimit)}/mgg (${stampedConfig.resolvedWeeklyLimitStatusLabel()}), " +
                "Limit Normal ${SimpRepository.formatRupiah(stampedConfig.normalDailyLimit)}/hr, Limit Menipis ${SimpRepository.formatRupiah(stampedConfig.lowBalanceDailyLimit)}/hr, " +
                "Safety Buffer ${SimpRepository.formatRupiah(stampedConfig.safetyBufferAmount)}, Maks Overdraft ${SimpRepository.formatRupiah(stampedConfig.maxControlledOverdraft)}"
        )
    }

    fun getEffectiveControlPolicyForStudent(studentId: String?): PocketMoneyControlPolicyConfig {
        if (studentId.isNullOrBlank()) return _pocketMoneyControlPolicy.value
        return _studentPocketMoneyControlPolicies.value[studentId] ?: _pocketMoneyControlPolicy.value
    }

    fun hasCustomControlPolicyForStudent(studentId: String): Boolean {
        return studentId in _studentPocketMoneyControlPolicies.value
    }

    fun updateStudentPocketMoneyControlPolicy(
        studentId: String,
        config: PocketMoneyControlPolicyConfig
    ) {
        val student = core._students.value.find { it.id == studentId }
        val studentName = student?.fullName ?: studentId
        val actor = core._currentUser.value
        val stampedAt = config.limitUpdatedAt.ifBlank {
            SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.forLanguageTag("id-ID")).format(Date())
        }
        val resolvedRole = when {
            actor.role == UserRole.GUARDIAN -> PocketMoneyControlPolicyConfig.ROLE_LABEL_GUARDIAN
            config.limitSetByRole.isNotBlank() -> PocketMoneyControlPolicyConfig.normalizeSetterRoleLabel(rawRole = config.limitSetByRole)
            config.isCustomGuardianWeeklyLimit -> PocketMoneyControlPolicyConfig.ROLE_LABEL_GUARDIAN
            else -> PocketMoneyControlPolicyConfig.normalizeSetterRoleLabel(roleEnum = actor.role)
        }
        val stampedConfig = config.copy(
            limitSetByRole = resolvedRole,
            limitSetByName = config.limitSetByName.ifBlank { actor.name },
            limitUpdatedAt = stampedAt,
            isCustomGuardianWeeklyLimit = config.isCustomGuardianWeeklyLimit || actor.role == UserRole.GUARDIAN
        )
        _studentPocketMoneyControlPolicies.value = _studentPocketMoneyControlPolicies.value + (studentId to stampedConfig)
        syncStudentPocketMoneyLimitToCloud(studentId, stampedConfig)
        if (actor.role != UserRole.GUARDIAN) {
            syncPocketMoneyPolicyToCloud()
        }
        val bal = getStudentBalance(studentId)
        val effectiveLimit = getEffectiveDailySpendingLimitForStudent(studentId, bal)
        val notif = PocketMoneyNotificationService.instance.buildDailyLimitUpdatedNotification(
            studentId = studentId,
            nis = student?.nis.orEmpty().ifBlank { studentId },
            studentName = studentName,
            dailyLimit = effectiveLimit,
            currentBalance = bal,
            mondayAmount = stampedConfig.mondayDeductionAmount,
            fridayAmount = stampedConfig.fridayDeductionAmount,
            weeklyLimit = stampedConfig.weeklySpendingLimit,
            weeklyLimitStatusLabel = stampedConfig.resolvedWeeklyLimitStatusLabel(),
            recordedBy = actor.name,
            recordedByRole = stampedConfig.resolvedSetterRoleLabel()
        )
        PocketMoneyNotificationService.instance.recordDailyLimitUpdatedNotifications(
            context = core.appContext,
            entries = listOf(notif),
            currentUser = actor
        )
        core.addAuditLog(
            actor = actor.name,
            role = actor.role.title,
            actionType = "POCKET_MONEY_STUDENT_POLICY_UPDATE",
            description = "Kebijakan Kontrol Uang Saku khusus a.n $studentName diperbarui (${stampedConfig.resolvedSetterRoleLabel()}): ${stampedConfig.shortagePolicy.shortLabel}, " +
                "Limit Mingguan ${SimpRepository.formatRupiah(stampedConfig.weeklySpendingLimit)}/mgg (${stampedConfig.resolvedWeeklyLimitStatusLabel()}), " +
                "Limit Normal ${SimpRepository.formatRupiah(stampedConfig.normalDailyLimit)}/hr, Limit Menipis ${SimpRepository.formatRupiah(stampedConfig.lowBalanceDailyLimit)}/hr, " +
                "Safety Buffer ${SimpRepository.formatRupiah(stampedConfig.safetyBufferAmount)}"
        )
    }

    fun resetStudentPocketMoneyControlPolicy(studentId: String) {
        if (studentId !in _studentPocketMoneyControlPolicies.value) return
        val studentName = core._students.value.find { it.id == studentId }?.fullName ?: studentId
        _studentPocketMoneyControlPolicies.value = _studentPocketMoneyControlPolicies.value - studentId
        deleteStudentPocketMoneyLimitFromCloud(studentId)
        if (core._currentUser.value.role != UserRole.GUARDIAN) {
            syncPocketMoneyPolicyToCloud()
        }
        core.addAuditLog(
            actor = core._currentUser.value.name,
            role = core._currentUser.value.role.title,
            actionType = "POCKET_MONEY_STUDENT_POLICY_RESET",
            description = "Kebijakan Kontrol Uang Saku a.n $studentName dikembalikan mengikuti Default Pesantren"
        )
    }

    fun evaluateSpendingGuardrailForStudent(
        studentId: String,
        requestedAmount: Long,
        category: PocketMoneySpendingCategory,
        hasUksOrMusyrifApprovalNote: Boolean = false,
        now: Date = Date()
    ): SpendingGuardrailEvaluation {
        val config = getEffectiveControlPolicyForStudent(studentId)
        val currentBal = getStudentBalance(studentId)
        val pendingDebt = getStudentDebt(studentId)
        val spentToday = computeTodayFreeSpending(studentId, _pocketMoneyTransactions.value, now)
        val card = _rfidCards.value[studentId]
        val customLimit = card?.dailySpendingLimit?.takeIf { it > 0L }
        return evaluatePocketMoneySpendingGuardrail(
            currentBalance = currentBal,
            pendingDebt = pendingDebt,
            spentTodayFree = spentToday,
            requestedAmount = requestedAmount,
            category = category,
            hasUksOrMusyrifApprovalNote = hasUksOrMusyrifApprovalNote,
            config = config,
            customCardDailyLimit = customLimit
        )
    }

    fun isScheduledSchemeAlreadyExecuted(studentId: String, cycleKey: String): Boolean {
        return _pocketMoneyTransactions.value.any { tx ->
            tx.studentId == studentId &&
                tx.type == PocketMoneyType.OUT &&
                !tx.isArchivedDepleted &&
                (tx.referenceNo.startsWith("$cycleKey/") || tx.id.contains("_${cycleKey}_${studentId}"))
        }
    }

    fun executeScheduledDeductionWithPolicy(
        studentId: String,
        scheme: ScheduledDeductionScheme,
        recordedBy: String = core._currentUser.value.name,
        cycleKey: String = scheme.resolveCycleKey(),
        scheduledDateOverride: String? = null,
        policyOverride: ShortageHandlingPolicy? = null,
        context: Context? = core.appContext
    ): ScheduledDeductionExecutionResult = synchronized(pocketMoneyMutationLock) {
        val config = getEffectiveControlPolicyForStudent(studentId)
        val activePolicy = policyOverride ?: config.shortagePolicy
        val targetAmount = config.amountForScheme(scheme)
        val student = core._students.value.find { it.id == studentId }
        val studentName = student?.fullName ?: "Santri"
        val studentNis = student?.nis.orEmpty().ifBlank { studentId }

        if (isScheduledSchemeAlreadyExecuted(studentId, cycleKey)) {
            return@synchronized ScheduledDeductionExecutionResult(
                scheme = scheme,
                cycleKey = cycleKey,
                policyUsed = activePolicy,
                deductedNow = 0L,
                queuedPendingDebt = 0L,
                skippedAsDuplicate = true,
                summaryMessage = "${scheme.label} ($cycleKey) untuk $studentName sudah pernah diproses (anti-ganda aktif)."
            )
        }

        val scheduledDate = scheduledDateOverride?.takeIf { it.isNotBlank() }
            ?: SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", Locale.getDefault()).format(Date())
        val baseRef = "$cycleKey/$studentNis"
        val activeCycle = _pocketMoneyTransactions.value
            .filter { it.studentId == studentId }
            .maxOfOrNull { it.cycleNumber } ?: 1

        val currentAvailable = getStudentBalance(studentId)
        val existingDebt = getStudentDebt(studentId)

        if (currentAvailable >= targetAmount) {
            val tx = PocketMoneyTransaction(
                id = DeterministicSyncIdGenerator.pocketMoneyScheduledId(cycleKey, studentId, "full"),
                studentId = studentId,
                studentName = studentName,
                type = PocketMoneyType.OUT,
                amount = targetAmount,
                categoryPurpose = "[Potongan Rutin] ${scheme.label} (${SimpRepository.formatRupiah(targetAmount)}) a.n $studentName",
                date = scheduledDate,
                referenceNo = baseRef,
                recordedBy = recordedBy,
                notes = "Potongan terjadwal wajib (${scheme.scheduleDayLabel}) • Ref: $baseRef • Lunas penuh dari saldo aktif.",
                cycleNumber = activeCycle,
                isArchivedDepleted = false,
                status = PocketMoneyTransaction.STATUS_COMPLETED,
                debtAmount = 0L,
                repaidAmount = 0L
            )
            val saved = processTransactionAtomic(tx, context)
            val newBal = getStudentBalance(studentId)
            val effectiveDailyLimit = getEffectiveDailySpendingLimitForStudent(studentId, newBal)
            PocketMoneyNotificationService.instance.recordWeeklyDisbursementNotification(
                context = context ?: core.appContext,
                studentId = studentId,
                nis = studentNis,
                studentName = studentName,
                scheduleLabel = scheme.label,
                amount = targetAmount,
                dailyLimit = effectiveDailyLimit,
                currentBalance = newBal,
                cycleKey = cycleKey,
                recordedBy = recordedBy,
                recordedByRole = core._currentUser.value.role.title,
                weeklyLimit = config.weeklySpendingLimit,
                weeklyLimitStatusLabel = config.resolvedWeeklyLimitStatusLabel(),
                currentUser = core._currentUser.value
            )
            return@synchronized ScheduledDeductionExecutionResult(
                scheme = scheme,
                cycleKey = cycleKey,
                policyUsed = activePolicy,
                deductedNow = targetAmount,
                queuedPendingDebt = 0L,
                createdTransactions = listOf(saved),
                summaryMessage = "${scheme.label} ${SimpRepository.formatRupiah(targetAmount)} a.n $studentName berhasil dipotong penuh."
            )
        }

        val created = mutableListOf<PocketMoneyTransaction>()
        when (activePolicy) {
            ShortageHandlingPolicy.PENDING_DEDUCTION -> {
                val queuedTx = PocketMoneyTransaction(
                    id = DeterministicSyncIdGenerator.pocketMoneyScheduledId(cycleKey, studentId, "pend"),
                    studentId = studentId,
                    studentName = studentName,
                    type = PocketMoneyType.OUT,
                    amount = 0L,
                    categoryPurpose = "[Potongan Rutin] ${scheme.label} (${SimpRepository.formatRupiah(targetAmount)}) [Tertunda]",
                    date = scheduledDate,
                    referenceNo = baseRef,
                    recordedBy = recordedBy,
                    notes = "Mode A (Antrean Tagihan): Saldo tersedia ${SimpRepository.formatRupiah(currentAvailable)} < ${SimpRepository.formatRupiah(targetAmount)}. " +
                        "Dicatat sebagai tunggakan tertunda (Jadwal Asli: $scheduledDate, Ref: $baseRef) untuk dilunasi otomatis saat top-up terverifikasi.",
                    cycleNumber = activeCycle,
                    isArchivedDepleted = false,
                    status = PocketMoneyTransaction.STATUS_PENDING_REPAYMENT,
                    debtAmount = targetAmount,
                    repaidAmount = 0L
                )
                _pocketMoneyTransactions.value = listOf(queuedTx) + _pocketMoneyTransactions.value
                persistPocketMoneyToRoom(listOf(queuedTx), context ?: core.appContext, isSynced = false)
                refreshStudentPocketMoneyAndDebtState(studentId)
                syncQueuedPendingTxToFirestoreAtomic(queuedTx, context)
                addPocketMoneyAudit(
                    studentId = studentId,
                    amount = targetAmount,
                    type = PocketMoneyType.OUT,
                    categoryPurpose = queuedTx.categoryPurpose,
                    actorName = recordedBy,
                    actorRole = core._currentUser.value.role.title,
                    refNo = baseRef,
                    notes = queuedTx.notes
                )
                created.add(queuedTx)
                ScheduledDeductionExecutionResult(
                    scheme = scheme,
                    cycleKey = cycleKey,
                    policyUsed = activePolicy,
                    deductedNow = 0L,
                    queuedPendingDebt = targetAmount,
                    createdTransactions = created,
                    summaryMessage = "Mode A (Antrean): ${scheme.label} ${SimpRepository.formatRupiah(targetAmount)} a.n $studentName dicatat sebagai tunggakan tertunda (saldo tetap ${SimpRepository.formatRupiah(currentAvailable)})."
                )
            }

            ShortageHandlingPolicy.PARTIAL_SWEEP -> {
                val sweepNow = currentAvailable.coerceAtLeast(0L)
                val remainder = (targetAmount - sweepNow).coerceAtLeast(0L)

                if (sweepNow > 0L) {
                    val parentTx = PocketMoneyTransaction(
                        id = DeterministicSyncIdGenerator.pocketMoneyScheduledId(cycleKey, studentId, "part"),
                        studentId = studentId,
                        studentName = studentName,
                        type = PocketMoneyType.OUT,
                        amount = sweepNow,
                        categoryPurpose = "[Potongan Rutin] ${scheme.label} (Potong Parsial ${SimpRepository.formatRupiah(sweepNow)}/${SimpRepository.formatRupiah(targetAmount)})",
                        date = scheduledDate,
                        referenceNo = baseRef,
                        recordedBy = recordedBy,
                        notes = "Mode B (Potong Parsial - Parent): Mengambil saldo tersedia ${SimpRepository.formatRupiah(sweepNow)} dari kewajiban ${SimpRepository.formatRupiah(targetAmount)} (Sisa ${SimpRepository.formatRupiah(remainder)} ditagihkan terpisah).",
                        cycleNumber = activeCycle,
                        isArchivedDepleted = false,
                        status = PocketMoneyTransaction.STATUS_COMPLETED,
                        debtAmount = 0L,
                        repaidAmount = 0L
                    )
                    val savedParent = processTransactionAtomic(parentTx, context)
                    created.add(savedParent)
                }

                if (remainder > 0L) {
                    val childRef = "$baseRef-REM"
                    val childTx = PocketMoneyTransaction(
                        id = DeterministicSyncIdGenerator.pocketMoneyScheduledId(cycleKey, studentId, "rem"),
                        studentId = studentId,
                        studentName = studentName,
                        type = PocketMoneyType.OUT,
                        amount = 0L,
                        categoryPurpose = "[Potongan Rutin] Sisa ${scheme.label} (${SimpRepository.formatRupiah(remainder)}) [Tertunda]",
                        date = scheduledDate,
                        referenceNo = childRef,
                        recordedBy = recordedBy,
                        notes = "Mode B (Potong Parsial - Child dari $baseRef): Sisa tagihan ${SimpRepository.formatRupiah(remainder)} dari jadwal asli $scheduledDate. Lunas otomatis saat top-up berikutnya.",
                        cycleNumber = activeCycle,
                        isArchivedDepleted = false,
                        status = PocketMoneyTransaction.STATUS_PENDING_REPAYMENT,
                        debtAmount = remainder,
                        repaidAmount = 0L
                    )
                    _pocketMoneyTransactions.value = listOf(childTx) + _pocketMoneyTransactions.value
                    persistPocketMoneyToRoom(listOf(childTx), context ?: core.appContext, isSynced = false)
                    refreshStudentPocketMoneyAndDebtState(studentId)
                    syncQueuedPendingTxToFirestoreAtomic(childTx, context)
                    created.add(childTx)
                }

                ScheduledDeductionExecutionResult(
                    scheme = scheme,
                    cycleKey = cycleKey,
                    policyUsed = activePolicy,
                    deductedNow = sweepNow,
                    queuedPendingDebt = remainder,
                    createdTransactions = created,
                    summaryMessage = "Mode B (Parsial): ${scheme.label} mengambil ${SimpRepository.formatRupiah(sweepNow)} (saldo Rp 0) & menyisakan tagihan ${SimpRepository.formatRupiah(remainder)}."
                )
            }

            ShortageHandlingPolicy.CONTROLLED_OVERDRAFT -> {
                val shortfall = (targetAmount - currentAvailable.coerceAtLeast(0L)).coerceAtLeast(0L)
                val remainingOverdraftAllowance = (config.maxControlledOverdraft - existingDebt).coerceAtLeast(0L)
                val allowedOverdraft = minOf(shortfall, remainingOverdraftAllowance)
                val immediateTotal = currentAvailable.coerceAtLeast(0L) + allowedOverdraft
                val excessBeyondCap = (targetAmount - immediateTotal).coerceAtLeast(0L)

                if (immediateTotal > 0L) {
                    val overdraftTx = PocketMoneyTransaction(
                        id = DeterministicSyncIdGenerator.pocketMoneyScheduledId(cycleKey, studentId, "ovd"),
                        studentId = studentId,
                        studentName = studentName,
                        type = PocketMoneyType.OUT,
                        amount = immediateTotal,
                        categoryPurpose = "[Potongan Rutin] ${scheme.label} (Overdraft Terbatas)",
                        date = scheduledDate,
                        referenceNo = baseRef,
                        recordedBy = recordedBy,
                        notes = "Mode C (Saldo Minus Terbatas maks -${SimpRepository.formatRupiah(config.maxControlledOverdraft)}): Dipotong ${SimpRepository.formatRupiah(immediateTotal)} (minus ${SimpRepository.formatRupiah(allowedOverdraft)}, Jadwal Asli: $scheduledDate).",
                        cycleNumber = activeCycle,
                        isArchivedDepleted = false,
                        status = if (allowedOverdraft > 0L) PocketMoneyTransaction.STATUS_PENDING_REPAYMENT else PocketMoneyTransaction.STATUS_COMPLETED,
                        debtAmount = allowedOverdraft,
                        repaidAmount = 0L
                    )
                    val savedOvd = processTransactionAtomic(overdraftTx, context)
                    created.add(savedOvd)
                }

                if (excessBeyondCap > 0L) {
                    val excessRef = "$baseRef-CAP"
                    val excessTx = PocketMoneyTransaction(
                        id = DeterministicSyncIdGenerator.pocketMoneyScheduledId(cycleKey, studentId, "cap"),
                        studentId = studentId,
                        studentName = studentName,
                        type = PocketMoneyType.OUT,
                        amount = 0L,
                        categoryPurpose = "[Potongan Rutin] Sisa ${scheme.label} (${SimpRepository.formatRupiah(excessBeyondCap)}) [Batas Overdraft]",
                        date = scheduledDate,
                        referenceNo = excessRef,
                        recordedBy = recordedBy,
                        notes = "Mode C (Batas Minus Tercapai -${SimpRepository.formatRupiah(config.maxControlledOverdraft)}): Sisa ${SimpRepository.formatRupiah(excessBeyondCap)} ditahan di antrean tertunda agar minus tidak menumpuk.",
                        cycleNumber = activeCycle,
                        isArchivedDepleted = false,
                        status = PocketMoneyTransaction.STATUS_PENDING_REPAYMENT,
                        debtAmount = excessBeyondCap,
                        repaidAmount = 0L
                    )
                    _pocketMoneyTransactions.value = listOf(excessTx) + _pocketMoneyTransactions.value
                    persistPocketMoneyToRoom(listOf(excessTx), context ?: core.appContext, isSynced = false)
                    refreshStudentPocketMoneyAndDebtState(studentId)
                    syncQueuedPendingTxToFirestoreAtomic(excessTx, context)
                    created.add(excessTx)
                }

                ScheduledDeductionExecutionResult(
                    scheme = scheme,
                    cycleKey = cycleKey,
                    policyUsed = activePolicy,
                    deductedNow = currentAvailable.coerceAtLeast(0L),
                    queuedPendingDebt = allowedOverdraft + excessBeyondCap,
                    createdTransactions = created,
                    summaryMessage = if (excessBeyondCap > 0L) {
                        "Mode C (Overdraft Terbatas): minus ${SimpRepository.formatRupiah(allowedOverdraft)} (batas maks tercapai), sisa ${SimpRepository.formatRupiah(excessBeyondCap)} masuk antrean."
                    } else {
                        "Mode C (Overdraft Terbatas): ${scheme.label} berjalan dengan saldo minus terbatas -${SimpRepository.formatRupiah(allowedOverdraft)}."
                    }
                )
            }
        }.also { execResult ->
            if (!execResult.skippedAsDuplicate) {
                val newBal = getStudentBalance(studentId)
                val effectiveDailyLimit = getEffectiveDailySpendingLimitForStudent(studentId, newBal)
                PocketMoneyNotificationService.instance.recordWeeklyDisbursementNotification(
                    context = context ?: core.appContext,
                    studentId = studentId,
                    nis = studentNis,
                    studentName = studentName,
                    scheduleLabel = scheme.label,
                    amount = targetAmount,
                    dailyLimit = effectiveDailyLimit,
                    currentBalance = newBal,
                    cycleKey = cycleKey,
                    recordedBy = recordedBy,
                    recordedByRole = core._currentUser.value.role.title,
                    weeklyLimit = config.weeklySpendingLimit,
                    weeklyLimitStatusLabel = config.resolvedWeeklyLimitStatusLabel(),
                    currentUser = core._currentUser.value
                )
            }
        }
    }

    fun executeScheduledDeductionBatch(
        scheme: ScheduledDeductionScheme,
        genderFilter: Gender? = null,
        recordedBy: String = core._currentUser.value.name,
        cycleKey: String = scheme.resolveCycleKey(),
        context: Context? = core.appContext
    ): Int = synchronized(pocketMoneyMutationLock) {
        val targetStudents = if (genderFilter == null) {
            core._students.value
        } else {
            core._students.value.filter { it.gender == genderFilter }
        }
        var executedCount = 0
        targetStudents.forEach { st ->
            val res = executeScheduledDeductionWithPolicy(
                studentId = st.id,
                scheme = scheme,
                recordedBy = recordedBy,
                cycleKey = cycleKey,
                context = context
            )
            if (!res.skippedAsDuplicate) {
                executedCount++
            }
        }
        if (executedCount > 0) {
            core.triggerAutoSyncSnapshot("Auto-sync penyaluran rutin ${scheme.label}: $executedCount santri")
        }
        executedCount
    }

    fun executeOverlappingScheduledDeductions(
        studentId: String,
        schemes: List<ScheduledDeductionScheme>,
        recordedBy: String = core._currentUser.value.name,
        cycleKeysByScheme: Map<ScheduledDeductionScheme, String> = emptyMap(),
        policyOverride: ShortageHandlingPolicy? = null,
        context: Context? = core.appContext
    ): List<ScheduledDeductionExecutionResult> = synchronized(pocketMoneyMutationLock) {
        schemes
            .distinct()
            .sortedBy { it.executionOrder }
            .map { scheme ->
                executeScheduledDeductionWithPolicy(
                    studentId = studentId,
                    scheme = scheme,
                    recordedBy = recordedBy,
                    cycleKey = cycleKeysByScheme[scheme] ?: scheme.resolveCycleKey(),
                    policyOverride = policyOverride,
                    context = context
                )
            }
    }

    fun cancelScheduledPocketMoneyWithdrawal(
        studentId: String,
        scheduleLabel: String,
        recordedBy: String
    ): Long = synchronized(pocketMoneyMutationLock) {
        val currentList = _pocketMoneyTransactions.value
        val todayPrefix = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
        val activeCycle = currentList
            .filter { it.studentId == studentId }
            .maxOfOrNull { it.cycleNumber } ?: 1

        val targetTx = currentList.firstOrNull { tx ->
            tx.studentId == studentId &&
                tx.type == PocketMoneyType.OUT &&
                !tx.isArchivedDepleted &&
                tx.cycleNumber == activeCycle &&
                tx.date.startsWith(todayPrefix) &&
                tx.categoryPurpose.contains(scheduleLabel, ignoreCase = true)
        } ?: currentList.firstOrNull { tx ->
            tx.studentId == studentId &&
                tx.type == PocketMoneyType.OUT &&
                !tx.isArchivedDepleted &&
                tx.cycleNumber == activeCycle &&
                tx.categoryPurpose.contains(scheduleLabel, ignoreCase = true)
        } ?: return@synchronized 0L

        val studentName = core._students.value.find { it.id == studentId }?.fullName ?: targetTx.studentName
        val ref = "TRX-PM-REV-${SimpleDateFormat("yyyyMMdd-HHmm", Locale.getDefault()).format(Date())}"

        addPocketMoneyAudit(
            studentId = studentId,
            amount = targetTx.amount,
            type = PocketMoneyType.IN,
            categoryPurpose = "Batal Tandai $scheduleLabel (Saldo Dikembalikan)",
            actorName = recordedBy,
            actorRole = core._currentUser.value.role.title,
            refNo = ref,
            notes = "Pembatalan tanda pengambilan uang saku $scheduleLabel (${targetTx.referenceNo}) — saldo dikembalikan ke tabungan"
        )

        _pocketMoneyTransactions.value = currentList.filterNot { it.id == targetTx.id }
        deletePocketMoneyFromRoom(targetTx.id)
        refreshStudentPocketMoneyAndDebtState(studentId)
        deletePocketMoneyTransactionsInFirestoreAtomic(listOf(targetTx), setOf(studentId))
        core.addAuditLog(
            recordedBy,
            "Pengurus / Bendahara",
            "POCKET_MONEY_UNMARK",
            "Batal Tandai Pengambilan Uang Saku $scheduleLabel ${studentName}: Rp ${SimpRepository.formatRupiah(targetTx.amount)} dikembalikan ke tabungan"
        )
        core.triggerAutoSyncSnapshot("Auto-sync batal tandai uang saku: $studentName")
        targetTx.amount
    }

    // POTONG SALDO OTOMATIS MINGGUAN RP 2.000 (SETIAP HARI MINGGU MALAM SENIN)
    fun setWeeklyAutoDeduct2rbEnabled(enabled: Boolean) {
        _weeklyAutoDeduct2rbEnabled.value = enabled
        syncPocketMoneyPolicyToCloud()
        core.addAuditLog(
            actor = core._currentUser.value.name,
            role = core._currentUser.value.role.title,
            actionType = "WEEKLY_2RB_AUTO_TOGGLE",
            description = if (enabled) {
                "Potong Saldo Otomatis Rp 2.000 (Setiap Minggu Malam Senin untuk Santri Putra & Putri) DIAKTIFKAN"
            } else {
                "Potong Saldo Otomatis Rp 2.000 (Setiap Minggu Malam Senin) DINONAKTIFKAN"
            }
        )
    }

    private fun resolveAnchorSundayCalendar(now: Calendar = Calendar.getInstance()): Calendar {
        val anchor = now.clone() as Calendar
        val dayOfWeek = anchor.get(Calendar.DAY_OF_WEEK)
        val daysSinceSunday = (dayOfWeek - Calendar.SUNDAY + 7) % 7
        anchor.add(Calendar.DAY_OF_YEAR, -daysSinceSunday)
        anchor.set(Calendar.HOUR_OF_DAY, 19)
        anchor.set(Calendar.MINUTE, 0)
        anchor.set(Calendar.SECOND, 0)
        anchor.set(Calendar.MILLISECOND, 0)
        return anchor
    }

    fun getCurrentMingguMalamSeninCycleKey(now: Calendar = Calendar.getInstance()): String {
        val anchor = resolveAnchorSundayCalendar(now)
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return "MMS-${fmt.format(anchor.time)}"
    }

    fun getCurrentMingguMalamSeninDisplayLabel(now: Calendar = Calendar.getInstance()): String {
        val anchor = resolveAnchorSundayCalendar(now)
        val fmt = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
        return "Minggu Malam Senin, ${fmt.format(anchor.time)}"
    }

    fun getNextMingguMalamSeninDisplayLabel(now: Calendar = Calendar.getInstance()): String {
        val dayOfWeek = now.get(Calendar.DAY_OF_WEEK)
        val hour = now.get(Calendar.HOUR_OF_DAY)
        val isCurrentlyMingguMalamSenin = dayOfWeek == Calendar.SUNDAY || (dayOfWeek == Calendar.MONDAY && hour < 5)
        if (isCurrentlyMingguMalamSenin) {
            return "Aktif Malam Ini (Hari Minggu Malam Senin)"
        }
        val nextSunday = now.clone() as Calendar
        val daysUntilSunday = (Calendar.SUNDAY - dayOfWeek + 7) % 7
        val offset = if (daysUntilSunday == 0) 7 else daysUntilSunday
        nextSunday.add(Calendar.DAY_OF_YEAR, offset)
        val fmt = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
        return "Minggu Malam Senin, ${fmt.format(nextSunday.time)} ($offset hari lagi)"
    }

    fun isStudentWeeklyKasAutoEnabled(studentId: String): Boolean {
        return studentId !in _manualWeeklyKasStudentIds.value
    }

    fun setStudentWeeklyKasAutoEnabled(studentId: String, autoEnabled: Boolean) {
        val current = _manualWeeklyKasStudentIds.value
        _manualWeeklyKasStudentIds.value = if (autoEnabled) current - studentId else current + studentId
        syncPocketMoneyPolicyToCloud()
        val studentName = core._students.value.find { it.id == studentId }?.fullName ?: studentId
        core.addAuditLog(
            actor = core._currentUser.value.name,
            role = core._currentUser.value.role.title,
            actionType = "WEEKLY_KAS_MODE_TOGGLE",
            description = if (autoEnabled) {
                "Mode Uang Saku -> Kas Mingguan a.n $studentName diubah menjadi OTOMATIS (Minggu Malam Senin)"
            } else {
                "Mode Uang Saku -> Kas Mingguan a.n $studentName diubah menjadi MANUAL"
            }
        )
    }

    fun isStudentDeductedWeekly2rb(
        studentId: String,
        cycleKey: String = getCurrentMingguMalamSeninCycleKey()
    ): Boolean {
        return _pocketMoneyTransactions.value.any { tx ->
            tx.studentId == studentId &&
                tx.type == PocketMoneyType.OUT &&
                !tx.isArchivedDepleted &&
                (tx.referenceNo.contains("AUTO2RB/$cycleKey") ||
                    (tx.categoryPurpose.contains("Potong Otomatis Mingguan", ignoreCase = true) &&
                        tx.notes.contains(cycleKey)) ||
                    (tx.categoryPurpose.contains("Kas Mingguan", ignoreCase = true) &&
                        tx.notes.contains(cycleKey)))
        }
    }

    fun deductWeekly2rbForStudent(
        studentId: String,
        recordedBy: String = core._currentUser.value.name,
        cycleKey: String = getCurrentMingguMalamSeninCycleKey(),
        isManual: Boolean = false
    ): PocketMoneyTransaction? = synchronized(pocketMoneyMutationLock) {
        if (isStudentDeductedWeekly2rb(studentId, cycleKey)) {
            return@synchronized null
        }
        val student = core._students.value.find { it.id == studentId } ?: return@synchronized null
        val studentName = student.fullName
        val studentNis = student.nis.ifBlank { studentId }
        val amount = 2_000L
        val periodLabel = getCurrentMingguMalamSeninDisplayLabel()
        val ref = if (isManual) "AUTO2RB/$cycleKey/MANUAL/$studentNis" else "AUTO2RB/$cycleKey/$studentNis"
        val nowStr = SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", Locale.getDefault()).format(Date())
        val activeCycle = _pocketMoneyTransactions.value
            .filter { it.studentId == studentId }
            .maxOfOrNull { it.cycleNumber } ?: 1
        val purposeLabel = if (isManual) {
            "Kas Mingguan Manual (Uang Saku -> Kas Mingguan) [Rp 2.000] a.n $studentName"
        } else {
            "Potong Otomatis Mingguan (Minggu Malam Senin) [Rp 2.000] a.n $studentName"
        }
        val notesLabel = if (isManual) {
            "Setoran manual Uang Saku ke Kas Mingguan Rp 2.000/minggu ($periodLabel • $cycleKey) — Santri ${student.gender.label}"
        } else {
            "Potong saldo otomatis Rp 2.000/minggu ($periodLabel • $cycleKey) — Santri ${student.gender.label}"
        }

        val transaction = PocketMoneyTransaction(
            id = DeterministicSyncIdGenerator.pocketMoneyWeekly2rbId(cycleKey, studentId),
            studentId = studentId,
            studentName = studentName,
            type = PocketMoneyType.OUT,
            amount = amount,
            categoryPurpose = purposeLabel,
            date = nowStr,
            referenceNo = ref,
            recordedBy = recordedBy,
            notes = notesLabel,
            cycleNumber = activeCycle,
            isArchivedDepleted = false
        )

        val result = processTransactionAtomic(transaction)
        addPocketMoneyAudit(
            studentId = studentId,
            amount = amount,
            type = PocketMoneyType.OUT,
            categoryPurpose = purposeLabel,
            actorName = recordedBy,
            actorRole = core._currentUser.value.role.title,
            refNo = ref,
            notes = notesLabel
        )
        val newBal = getStudentBalance(studentId)
        val effectiveDailyLimit = getEffectiveDailySpendingLimitForStudent(studentId, newBal)
        val studentPolicy = getEffectiveControlPolicyForStudent(studentId)
        PocketMoneyNotificationService.instance.recordWeeklyDisbursementNotification(
            context = core.appContext,
            studentId = studentId,
            nis = studentNis,
            studentName = studentName,
            scheduleLabel = "Potong Mingguan Rp 2.000 ($periodLabel)",
            amount = amount,
            dailyLimit = effectiveDailyLimit,
            currentBalance = newBal,
            cycleKey = "2rb_$cycleKey",
            recordedBy = recordedBy,
            recordedByRole = core._currentUser.value.role.title,
            weeklyLimit = studentPolicy.weeklySpendingLimit,
            weeklyLimitStatusLabel = studentPolicy.resolvedWeeklyLimitStatusLabel(),
            currentUser = core._currentUser.value
        )
        result
    }

    fun executeWeeklyAutoDeduction2rbBatch(
        genderFilter: Gender? = null,
        recordedBy: String = core._currentUser.value.name,
        cycleKey: String = getCurrentMingguMalamSeninCycleKey(),
        onlyAutoEnabledStudents: Boolean = false
    ): Int = synchronized(pocketMoneyMutationLock) {
        val baseStudents = if (genderFilter == null) {
            core._students.value
        } else {
            core._students.value.filter { it.gender == genderFilter }
        }
        val targetStudents = if (onlyAutoEnabledStudents) {
            baseStudents.filter { isStudentWeeklyKasAutoEnabled(it.id) }
        } else {
            baseStudents
        }
        var deductedCount = 0
        targetStudents.forEach { st ->
            if (deductWeekly2rbForStudent(st.id, recordedBy, cycleKey, isManual = false) != null) {
                deductedCount++
            }
        }
        if (deductedCount > 0) {
            val scopeLabel = when (genderFilter) {
                Gender.PUTRA -> "Santri Putra"
                Gender.PUTRI -> "Santri Putri"
                null -> "Santri Putra & Putri"
            }
            core.addAuditLog(
                actor = recordedBy,
                role = core._currentUser.value.role.title,
                actionType = "WEEKLY_2RB_BATCH_DEDUCT",
                description = "Potong Saldo Otomatis Mingguan Rp 2.000 (Minggu Malam Senin • $cycleKey) berhasil untuk $deductedCount $scopeLabel (Total: Rp ${SimpRepository.formatRupiah(deductedCount * 2_000L)})"
            )
            core.triggerAutoSyncSnapshot("Auto-sync potong otomatis mingguan Rp 2.000: $deductedCount santri")
        }
        deductedCount
    }

    fun cancelWeekly2rbForStudent(
        studentId: String,
        recordedBy: String = core._currentUser.value.name,
        cycleKey: String = getCurrentMingguMalamSeninCycleKey()
    ): Boolean = synchronized(pocketMoneyMutationLock) {
        val currentList = _pocketMoneyTransactions.value
        val targetTx = currentList.firstOrNull { tx ->
            tx.studentId == studentId &&
                tx.type == PocketMoneyType.OUT &&
                !tx.isArchivedDepleted &&
                (tx.referenceNo.contains("AUTO2RB/$cycleKey") ||
                    (tx.categoryPurpose.contains("Potong Otomatis Mingguan", ignoreCase = true) &&
                        tx.notes.contains(cycleKey)) ||
                    (tx.categoryPurpose.contains("Kas Mingguan", ignoreCase = true) &&
                        tx.notes.contains(cycleKey)))
        } ?: return@synchronized false

        val studentName = core._students.value.find { it.id == studentId }?.fullName ?: targetTx.studentName
        _pocketMoneyTransactions.value = currentList.filterNot { it.id == targetTx.id }
        deletePocketMoneyFromRoom(targetTx.id)
        refreshStudentPocketMoneyAndDebtState(studentId)
        deletePocketMoneyTransactionsInFirestoreAtomic(listOf(targetTx), setOf(studentId))
        addPocketMoneyAudit(
            studentId = studentId,
            amount = targetTx.amount,
            type = PocketMoneyType.IN,
            categoryPurpose = "Batal Potong Mingguan Rp 2.000 (Minggu Malam Senin)",
            actorName = recordedBy,
            actorRole = core._currentUser.value.role.title,
            refNo = "REV-${targetTx.referenceNo}",
            notes = "Pengembalian kas mingguan Rp 2.000 a.n $studentName"
        )
        true
    }

    fun cancelWeekly2rbBatch(
        genderFilter: Gender? = null,
        recordedBy: String = core._currentUser.value.name,
        cycleKey: String = getCurrentMingguMalamSeninCycleKey()
    ): Int = synchronized(pocketMoneyMutationLock) {
        val targetStudents = if (genderFilter == null) {
            core._students.value
        } else {
            core._students.value.filter { it.gender == genderFilter }
        }
        var restoredCount = 0
        targetStudents.forEach { st ->
            if (cancelWeekly2rbForStudent(st.id, recordedBy, cycleKey)) {
                restoredCount++
            }
        }
        if (restoredCount > 0) {
            core.addAuditLog(
                actor = recordedBy,
                role = core._currentUser.value.role.title,
                actionType = "WEEKLY_2RB_BATCH_CANCEL",
                description = "Pembatalan Potong Saldo Mingguan Rp 2.000 ($cycleKey) untuk $restoredCount santri — saldo dikembalikan"
            )
            core.triggerAutoSyncSnapshot("Auto-sync batal potong mingguan Rp 2.000: $restoredCount santri")
        }
        restoredCount
    }

    fun checkAndRunAutoWeekly2rbIfMingguMalamSenin(now: Calendar = Calendar.getInstance()): Int =
        synchronized(pocketMoneyMutationLock) {
            if (!_weeklyAutoDeduct2rbEnabled.value) return@synchronized 0
            val dayOfWeek = now.get(Calendar.DAY_OF_WEEK)
            val hour = now.get(Calendar.HOUR_OF_DAY)
            val isMingguMalamSenin = (dayOfWeek == Calendar.SUNDAY && hour >= 18) ||
                (dayOfWeek == Calendar.MONDAY && hour < 5)
            if (!isMingguMalamSenin) return@synchronized 0
            val cycleKey = getCurrentMingguMalamSeninCycleKey(now)
            executeWeeklyAutoDeduction2rbBatch(
                genderFilter = null,
                recordedBy = "Sistem Otomatis (Minggu Malam Senin)",
                cycleKey = cycleKey,
                onlyAutoEnabledStudents = true
            )
        }

    fun toggleWeekly2rbForStudent(
        studentId: String,
        recordedBy: String = core._currentUser.value.name,
        cycleKey: String = getCurrentMingguMalamSeninCycleKey(),
        isManual: Boolean = false
    ): Boolean = synchronized(pocketMoneyMutationLock) {
        if (isStudentDeductedWeekly2rb(studentId, cycleKey)) {
            cancelWeekly2rbForStudent(studentId, recordedBy, cycleKey)
            false
        } else {
            deductWeekly2rbForStudent(studentId, recordedBy, cycleKey, isManual = isManual) != null
        }
    }

    fun deletePocketMoneyTransaction(
        transactionId: String,
        deletedBy: String = core._currentUser.value.name
    ): Boolean = synchronized(pocketMoneyMutationLock) {
        val targetTx = _pocketMoneyTransactions.value.find { it.id == transactionId } ?: return@synchronized false
        val studentId = targetTx.studentId

        _pocketMoneyTransactions.value = _pocketMoneyTransactions.value.filterNot { it.id == targetTx.id }
        if (targetTx.referenceNo.isNotBlank()) {
            _pocketMoneyAuditLogs.value = _pocketMoneyAuditLogs.value.filterNot {
                it.referenceNo == targetTx.referenceNo || it.id == targetTx.id
            }
        }

        deletePocketMoneyFromRoom(targetTx.id)

        val hasRemainingTxs = _pocketMoneyTransactions.value.any { it.studentId == studentId }
        if (!hasRemainingTxs) {
            core._students.value = core._students.value.map { st ->
                if (st.id == studentId) st.copy(pocketMoney = 0L, debtAmount = 0L) else st
            }
        } else {
            val remainingActive = _pocketMoneyTransactions.value
                .filter { it.studentId == studentId }
                .filterActivePocketMoneyCycle()
            val remIn = remainingActive.filter { it.type == PocketMoneyType.IN }.sumOf { it.amount }
            val remOut = remainingActive.filter { it.type == PocketMoneyType.OUT }.sumOf { it.amount }
            core._students.value = core._students.value.map { st ->
                if (st.id == studentId) st.copy(pocketMoney = (remIn - remOut).coerceAtLeast(0L)) else st
            }
            refreshStudentPocketMoneyAndDebtState(studentId)
        }

        deletePocketMoneyTransactionsInFirestoreAtomic(listOf(targetTx), setOf(studentId))

        val typeLabel = if (targetTx.type == PocketMoneyType.IN) "Uang Masuk" else "Uang Keluar"
        core.addAuditLog(
            actor = deletedBy,
            role = core._currentUser.value.role.title,
            actionType = "DELETE_POCKET_MONEY_HISTORY",
            description = "Hapus riwayat $typeLabel (${targetTx.categoryPurpose}) Rp ${SimpRepository.formatRupiah(targetTx.amount)} milik ${targetTx.studentName}"
        )
        true
    }

    fun deletePocketMoneyAuditLog(
        auditLogId: String,
        deletedBy: String = core._currentUser.value.name
    ): Boolean = synchronized(pocketMoneyMutationLock) {
        val targetLog = _pocketMoneyAuditLogs.value.find { it.id == auditLogId } ?: return@synchronized false
        _pocketMoneyAuditLogs.value = _pocketMoneyAuditLogs.value.filterNot { it.id == auditLogId }

        val linkedTx = _pocketMoneyTransactions.value.find {
            (targetLog.referenceNo.isNotBlank() && it.referenceNo == targetLog.referenceNo) ||
                (it.studentId == targetLog.studentId && it.amount == targetLog.amount && it.date == targetLog.timestamp)
        }
        if (linkedTx != null) {
            deletePocketMoneyTransaction(linkedTx.id, deletedBy)
        }
        true
    }

    fun deleteAllPocketMoneyHistory(
        studentId: String? = null,
        typeFilter: PocketMoneyType? = null,
        deletedBy: String = core._currentUser.value.name
    ): Int = synchronized(pocketMoneyMutationLock) {
        val toDelete = _pocketMoneyTransactions.value.filter { tx ->
            (studentId == null || tx.studentId == studentId) &&
                (typeFilter == null || tx.type == typeFilter)
        }
        val logsToDelete = _pocketMoneyAuditLogs.value.filter { log ->
            (studentId == null || log.studentId == studentId) &&
                (typeFilter == null || log.transactionType == typeFilter)
        }
        if (toDelete.isEmpty() && logsToDelete.isEmpty()) return@synchronized 0

        val affectedStudentIds = (toDelete.map { it.studentId } + logsToDelete.map { it.studentId }).toSet()
        val deleteIds = toDelete.map { it.id }.toSet()

        _pocketMoneyTransactions.value = _pocketMoneyTransactions.value.filterNot { it.id in deleteIds }
        val logDeleteIds = logsToDelete.map { it.id }.toSet()
        _pocketMoneyAuditLogs.value = _pocketMoneyAuditLogs.value.filterNot { it.id in logDeleteIds }

        toDelete.forEach { tx ->
            deletePocketMoneyFromRoom(tx.id)
        }

        affectedStudentIds.forEach { stId ->
            val hasRemaining = _pocketMoneyTransactions.value.any { it.studentId == stId }
            if (!hasRemaining) {
                core._students.value = core._students.value.map { st ->
                    if (st.id == stId) st.copy(pocketMoney = 0L, debtAmount = 0L) else st
                }
            } else {
                val deletedAnyIn = toDelete.any { it.studentId == stId && it.type == PocketMoneyType.IN }
                if (deletedAnyIn) {
                    val remainingActive = _pocketMoneyTransactions.value
                        .filter { it.studentId == stId }
                        .filterActivePocketMoneyCycle()
                    val remIn = remainingActive.filter { it.type == PocketMoneyType.IN }.sumOf { it.amount }
                    val remOut = remainingActive.filter { it.type == PocketMoneyType.OUT }.sumOf { it.amount }
                    core._students.value = core._students.value.map { st ->
                        if (st.id == stId) st.copy(pocketMoney = (remIn - remOut).coerceAtLeast(0L)) else st
                    }
                }
                refreshStudentPocketMoneyAndDebtState(stId)
            }
        }

        deletePocketMoneyTransactionsInFirestoreAtomic(toDelete, affectedStudentIds)

        core.addAuditLog(
            actor = deletedBy,
            role = core._currentUser.value.role.title,
            actionType = "CLEAR_POCKET_MONEY_HISTORY",
            description = "Menghapus ${maxOf(toDelete.size, logsToDelete.size)} riwayat transaksi uang saku masuk/keluar"
        )
        maxOf(toDelete.size, logsToDelete.size)
    }

    private fun deletePocketMoneyTransactionsInFirestoreAtomic(
        txsToDelete: List<PocketMoneyTransaction>,
        affectedStudentIds: Set<String>,
        context: Context? = core.appContext
    ) {
        if (txsToDelete.isEmpty() && affectedStudentIds.isEmpty()) return
        val hasAuth = runCatching {
            FirebaseAuth.getInstance().currentUser != null
        }.getOrDefault(false)
        if (!hasAuth) return
        val db = core.getNamedFirestore(context) ?: return

        val studentSnapshots = affectedStudentIds.mapNotNull { stId ->
            val st = core._students.value.find { it.id == stId } ?: return@mapNotNull null
            Triple(stId, st.pocketMoney, st.debtAmount)
        }

        val maxAtomicOps = (450 - studentSnapshots.size).coerceAtLeast(50)
        val preBatchDeletes = if (txsToDelete.size > maxAtomicOps) {
            txsToDelete.dropLast(maxAtomicOps)
        } else {
            emptyList()
        }
        val txDeletes = if (txsToDelete.size > maxAtomicOps) {
            txsToDelete.takeLast(maxAtomicOps)
        } else {
            txsToDelete
        }

        if (preBatchDeletes.isNotEmpty()) {
            preBatchDeletes.chunked(400).forEach { chunk ->
                runCatching {
                    val batch = db.batch()
                    chunk.forEach { tx ->
                        batch.delete(db.collection("pocket_money_transactions").document(tx.id))
                    }
                    batch.commit()
                }
            }
        }

        val now = System.currentTimeMillis()
        val txDeletesByStudent = txDeletes.groupBy { it.studentId }
        db.runTransaction { transaction ->
            val existingStudentDocs = studentSnapshots.associate { (stId, _, _) ->
                stId to transaction.get(db.collection("students").document(stId))
            }
            val existingTxDocs = txDeletes.associate { tx ->
                tx.id to transaction.get(db.collection("pocket_money_transactions").document(tx.id))
            }

            txDeletes.forEach { tx ->
                if (existingTxDocs[tx.id]?.exists() == true) {
                    transaction.delete(db.collection("pocket_money_transactions").document(tx.id))
                }
            }

            studentSnapshots.forEach { (stId, fallbackBalance, fallbackDebt) ->
                val studentRef = db.collection("students").document(stId)
                val snap = existingStudentDocs[stId]
                val existingDeletedForStudent = txDeletesByStudent[stId].orEmpty().filter { tx ->
                    existingTxDocs[tx.id]?.exists() == true
                }
                val hasServerBal = snap != null && snap.exists() &&
                    (snap.getLong("pocketMoneyBalance") != null || snap.getLong("pocketMoney") != null)
                val (atomicBalance, atomicDebt) = if (hasServerBal && preBatchDeletes.isEmpty()) {
                    val serverBal = snap?.getLong("pocketMoneyBalance")
                        ?: snap?.getLong("pocketMoney")
                        ?: fallbackBalance
                    val serverDebt = snap?.getLong("debtAmount") ?: fallbackDebt
                    val res = computeAtomicPocketMoneyDeletionUpdate(
                        serverBalance = serverBal,
                        serverDebt = serverDebt,
                        existingDeletedTxsOnServer = existingDeletedForStudent
                    )
                    res.nextBalance to res.nextDebt
                } else {
                    fallbackBalance to fallbackDebt
                }

                val studentPayload = mapOf(
                    "pocketMoneyBalance" to atomicBalance,
                    "pocketMoney" to atomicBalance,
                    "debtAmount" to atomicDebt,
                    "updatedAt" to now,
                    "serverTimestamp" to FieldValue.serverTimestamp()
                )
                if (snap != null && snap.exists()) {
                    transaction.update(studentRef, studentPayload)
                } else {
                    transaction.set(
                        studentRef,
                        studentPayload + ("id" to stId),
                        SetOptions.merge()
                    )
                }
            }
            null
        }.addOnFailureListener { e ->
            Log.w("SimpRepository", "Atomic delete pocket money in Firestore gagal: ${e.message}")
        }
    }

    fun updateRfidCard(card: StudentRfidCard) {
        val current = _rfidCards.value.toMutableMap()
        current[card.studentId] = card
        _rfidCards.value = current
        syncRfidCardToCloud(card)
        core.addAuditLog(
            actor = "Wali Santri / Admin",
            role = "Wali",
            actionType = "RFID_LIMIT_UPDATED",
            description = "Pembaruan limit harian kartu RFID ${card.studentName}: ${SimpRepository.formatRupiah(card.dailySpendingLimit)}"
        )
        core.triggerAutoSyncSnapshot("Auto-sync kartu RFID: ${card.studentName}")
    }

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
    ) {
        val current = _rfidCards.value.toMutableMap()
        val existing = current[studentId] ?: StudentRfidCard(
            cardId = "RFID-2026-${studentId.takeLast(4)}",
            studentId = studentId,
            studentName = core._students.value.find { it.id == studentId }?.fullName ?: "Santri",
            studentNis = core._students.value.find { it.id == studentId }?.nis ?: "-"
        )
        val updated = existing.copy(
            dailySpendingLimit = dailyLimit,
            singleTransactionLimit = singleLimit,
            allowCanteen = allowCanteen,
            allowCooperative = allowCooperative,
            allowLaundry = allowLaundry,
            notifyGuardianOnEveryTransaction = notifyGuardian,
            minimumBalanceThreshold = minimumBalanceThreshold,
            notifyOnLowBalance = notifyOnLowBalance
        )
        current[studentId] = updated
        _rfidCards.value = current
        syncRfidCardToCloud(updated)
        core.addAuditLog(
            actor = "Wali Santri",
            role = "Wali",
            actionType = "RFID_LIMIT_UPDATED",
            description = "Ubah limit kartu santri ${updated.studentName}: Harian ${SimpRepository.formatRupiah(dailyLimit)}, Peringatan Saldo < ${SimpRepository.formatRupiah(minimumBalanceThreshold)}"
        )
        core.triggerAutoSyncSnapshot("Auto-sync limit RFID: ${updated.studentName}")
    }

    fun toggleRfidCardBlock(studentId: String, isBlocked: Boolean) {
        val current = _rfidCards.value.toMutableMap()
        val existing = current[studentId] ?: StudentRfidCard(
            cardId = "RFID-2026-${studentId.takeLast(4)}",
            studentId = studentId,
            studentName = core._students.value.find { it.id == studentId }?.fullName ?: "Santri",
            studentNis = core._students.value.find { it.id == studentId }?.nis ?: "-"
        )
        val updated = existing.copy(isBlocked = isBlocked)
        current[studentId] = updated
        _rfidCards.value = current
        syncRfidCardToCloud(updated)
        val statusText = if (isBlocked) "DIBLOKIR" else "DIAKTIFKAN KEMBALI"
        core.addAuditLog(
            actor = "Wali Santri",
            role = "Wali",
            actionType = if (isBlocked) "RFID_BLOCKED" else "RFID_UNBLOCKED",
            description = "Kartu RFID ${updated.studentName} ($statusText) oleh wali santri."
        )
        core.triggerAutoSyncSnapshot("Auto-sync blokir RFID: ${updated.studentName}")
    }

    fun resetRfidPin(studentId: String, newPin: String) {
        val normalizedPin = newPin.trim()
        if (normalizedPin.length != 4 || !normalizedPin.all(Char::isDigit)) {
            core.addAuditLog(
                actor = "Wali Santri",
                role = "Wali",
                actionType = "RFID_PIN_RESET_REJECTED",
                description = "Reset PIN kartu RFID untuk santri $studentId ditolak: PIN harus tepat 4 digit angka."
            )
            return
        }
        val current = _rfidCards.value.toMutableMap()
        val existing = current[studentId] ?: StudentRfidCard(
            cardId = "RFID-2026-${studentId.takeLast(4)}",
            studentId = studentId,
            studentName = core._students.value.find { it.id == studentId }?.fullName ?: "Santri",
            studentNis = core._students.value.find { it.id == studentId }?.nis ?: "-"
        )
        val updated = existing.copy(pinHash = hashRfidPin(normalizedPin), pinLength = normalizedPin.length)
        current[studentId] = updated
        _rfidCards.value = current
        syncRfidCardToCloud(updated)
        core.addAuditLog(
            actor = "Wali Santri",
            role = "Wali",
            actionType = "RFID_PIN_RESET",
            description = "Reset PIN kartu RFID ${updated.studentName} berhasil diperbarui."
        )
        core.triggerAutoSyncSnapshot("Auto-sync PIN RFID: ${updated.studentName}")
    }

    fun deletePocketMoneyAuditLogsPermanent(logIds: Set<String>): Int {
        if (logIds.isEmpty()) return 0
        val current = _pocketMoneyAuditLogs.value
        val remaining = current.filterNot { it.id in logIds }
        val removedCount = current.size - remaining.size
        if (removedCount <= 0) return 0

        _pocketMoneyAuditLogs.value = remaining
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        val db = if (hasAuth) core.getNamedFirestore(core.appContext) else null
        logIds.forEach { id ->
            runCatching { db?.collection("pocket_money_audit_logs")?.document(id)?.delete() }
        }
        core.triggerAutoSyncSnapshot("Hapus permanen $removedCount log aktivitas uang saku")
        return removedCount
    }

    fun deleteAllPocketMoneyAuditLogsPermanent(): Int {
        val current = _pocketMoneyAuditLogs.value
        if (current.isEmpty()) return 0
        val count = current.size
        val ids = current.map { it.id }
        _pocketMoneyAuditLogs.value = emptyList()
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        val db = if (hasAuth) core.getNamedFirestore(core.appContext) else null
        ids.forEach { id ->
            runCatching { db?.collection("pocket_money_audit_logs")?.document(id)?.delete() }
        }
        core.triggerAutoSyncSnapshot("Hapus permanen seluruh ($count) log aktivitas uang saku")
        return count
    }

    fun updateStudentDailyCanteenLimit(studentId: String, newLimit: Long): Boolean {
        val student = core._students.value.find { it.id == studentId } ?: return false
        val updatedStudent = student.copy(dailyCanteenSpendingLimit = newLimit)
        core._students.value = core._students.value.map {
            if (it.id == studentId) updatedStudent else it
        }
        core.persistStudentsToRoom(listOf(updatedStudent), isSynced = false)
        core.syncStudentToCloud(updatedStudent)
        val rfidCard = _rfidCards.value[studentId]
        if (rfidCard != null) {
            val updatedCard = rfidCard.copy(dailySpendingLimit = newLimit)
            _rfidCards.value = _rfidCards.value + (studentId to updatedCard)
            syncRfidCardToCloud(updatedCard)
        }
        core.addAuditLog(
            actor = core._currentUser.value.name.ifBlank { "Wali Santri / Bendahara" },
            role = core._currentUser.value.role.title,
            actionType = "UPDATE_CANTEEN_DAILY_LIMIT",
            description = "Update Limit Belanja Kantin Santri ${student.fullName}: ${SimpRepository.formatRupiah(newLimit)}/hari."
        )
        core.refreshAutoSyncMetrics("Update limit belanja harian ${student.fullName}")
        return true
    }

    fun syncRfidCardToCloud(card: StudentRfidCard) {
        if (!core._autoSyncState.value.isAutoSyncEnabled) return
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = core.getNamedFirestore() ?: return
        val data = mapOf(
            "cardId" to card.cardId,
            "studentId" to card.studentId,
            "studentName" to card.studentName,
            "studentNis" to card.studentNis,
            "dailySpendingLimit" to card.dailySpendingLimit,
            "singleTransactionLimit" to card.singleTransactionLimit,
            "todaySpentAmount" to card.todaySpentAmount,
            "lastSpentDate" to card.lastSpentDate,
            "isBlocked" to card.isBlocked,
            "rfidUid" to card.rfidUid,
            "pinHash" to card.pinHash,
            "pinLength" to card.pinLength,
            "allowCanteen" to card.allowCanteen,
            "allowCooperative" to card.allowCooperative,
            "allowLaundry" to card.allowLaundry,
            "notifyGuardianOnEveryTransaction" to card.notifyGuardianOnEveryTransaction,
            "minimumBalanceThreshold" to card.minimumBalanceThreshold,
            "notifyOnLowBalance" to card.notifyOnLowBalance,
            "lastLowBalanceNotifiedAmount" to card.lastLowBalanceNotifiedAmount,
            "lastTransactionAt" to card.lastTransactionAt,
            "updatedAt" to System.currentTimeMillis(),
            "serverTimestamp" to FieldValue.serverTimestamp()
        )
        runCatching {
            db.collection("rfid_cards").document(card.studentId).set(data, SetOptions.merge())
        }
    }

    private fun serializeControlPolicyMap(cfg: PocketMoneyControlPolicyConfig): Map<String, Any> = mapOf(
        "shortagePolicy" to cfg.shortagePolicy.name,
        "normalDailyLimit" to cfg.normalDailyLimit,
        "mediumBalanceDailyLimit" to cfg.mediumBalanceDailyLimit,
        "lowBalanceDailyLimit" to cfg.lowBalanceDailyLimit,
        "normalBalanceThreshold" to cfg.normalBalanceThreshold,
        "safetyBufferAmount" to cfg.safetyBufferAmount,
        "maxControlledOverdraft" to cfg.maxControlledOverdraft,
        "blockFreeSpendingOnZeroOrDebt" to cfg.blockFreeSpendingOnZeroOrDebt,
        "weeklyDeductionAmount" to cfg.weeklyDeductionAmount,
        "mondayDeductionAmount" to cfg.mondayDeductionAmount,
        "fridayDeductionAmount" to cfg.fridayDeductionAmount,
        "weeklySpendingLimit" to cfg.weeklySpendingLimit,
        "isCustomGuardianWeeklyLimit" to cfg.isCustomGuardianWeeklyLimit,
        "limitSetByRole" to cfg.limitSetByRole,
        "limitSetByName" to cfg.limitSetByName,
        "limitUpdatedAt" to cfg.limitUpdatedAt
    )

    private fun parseControlPolicyMap(map: Map<*, *>?): PocketMoneyControlPolicyConfig? {
        if (map == null) return null
        val policyStr = map["shortagePolicy"] as? String ?: ShortageHandlingPolicy.PENDING_DEDUCTION.name
        val policy = runCatching { ShortageHandlingPolicy.valueOf(policyStr) }
            .getOrDefault(ShortageHandlingPolicy.PENDING_DEDUCTION)
        return PocketMoneyControlPolicyConfig(
            shortagePolicy = policy,
            normalDailyLimit = (map["normalDailyLimit"] as? Number)?.toLong() ?: 15_000L,
            mediumBalanceDailyLimit = (map["mediumBalanceDailyLimit"] as? Number)?.toLong() ?: 10_000L,
            lowBalanceDailyLimit = (map["lowBalanceDailyLimit"] as? Number)?.toLong() ?: 5_000L,
            normalBalanceThreshold = (map["normalBalanceThreshold"] as? Number)?.toLong() ?: 50_000L,
            safetyBufferAmount = (map["safetyBufferAmount"] as? Number)?.toLong() ?: 25_000L,
            maxControlledOverdraft = (map["maxControlledOverdraft"] as? Number)?.toLong() ?: 20_000L,
            blockFreeSpendingOnZeroOrDebt = (map["blockFreeSpendingOnZeroOrDebt"] as? Boolean) ?: true,
            weeklyDeductionAmount = (map["weeklyDeductionAmount"] as? Number)?.toLong() ?: 2_000L,
            mondayDeductionAmount = (map["mondayDeductionAmount"] as? Number)?.toLong() ?: 20_000L,
            fridayDeductionAmount = (map["fridayDeductionAmount"] as? Number)?.toLong() ?: 15_000L,
            weeklySpendingLimit = (map["weeklySpendingLimit"] as? Number)?.toLong()
                ?: PocketMoneyControlPolicyConfig.DEFAULT_WEEKLY_SPENDING_LIMIT,
            isCustomGuardianWeeklyLimit = (map["isCustomGuardianWeeklyLimit"] as? Boolean) ?: false,
            limitSetByRole = (map["limitSetByRole"] as? String).orEmpty(),
            limitSetByName = (map["limitSetByName"] as? String).orEmpty(),
            limitUpdatedAt = (map["limitUpdatedAt"] as? String).orEmpty()
        )
    }

    private fun syncStudentPocketMoneyLimitToCloud(
        studentId: String,
        config: PocketMoneyControlPolicyConfig
    ) {
        if (!core._autoSyncState.value.isAutoSyncEnabled) return
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = core.getNamedFirestore() ?: return
        val payload = serializeControlPolicyMap(config) + mapOf(
            "studentId" to studentId,
            "updatedAtMillis" to System.currentTimeMillis(),
            "serverTimestamp" to FieldValue.serverTimestamp()
        )
        runCatching {
            db.collection(PocketMoneyNotificationService.ROOT_COLLECTION)
                .document(PocketMoneyNotificationService.INSTITUTION_DOC_ID)
                .collection("student_pocket_money_limits")
                .document(studentId)
                .set(payload, SetOptions.merge())
        }
    }

    private fun deleteStudentPocketMoneyLimitFromCloud(studentId: String) {
        if (!core._autoSyncState.value.isAutoSyncEnabled) return
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = core.getNamedFirestore() ?: return
        runCatching {
            db.collection(PocketMoneyNotificationService.ROOT_COLLECTION)
                .document(PocketMoneyNotificationService.INSTITUTION_DOC_ID)
                .collection("student_pocket_money_limits")
                .document(studentId)
                .delete()
        }
    }

    fun syncPocketMoneyPolicyToCloud() {
        if (!core._autoSyncState.value.isAutoSyncEnabled) return
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = core.getNamedFirestore() ?: return
        val payload = mapOf(
            "defaultPolicy" to serializeControlPolicyMap(_pocketMoneyControlPolicy.value),
            "studentPolicies" to _studentPocketMoneyControlPolicies.value.mapValues { serializeControlPolicyMap(it.value) },
            "weeklyAutoDeduct2rbEnabled" to _weeklyAutoDeduct2rbEnabled.value,
            "manualWeeklyKasStudentIds" to _manualWeeklyKasStudentIds.value.toList(),
            "updatedBy" to core._currentUser.value.name,
            "updatedByRole" to core._currentUser.value.role.title,
            "updatedAt" to System.currentTimeMillis(),
            "serverTimestamp" to FieldValue.serverTimestamp()
        )
        runCatching {
            db.collection("institution_settings").document("pocket_money_policy")
                .set(payload, SetOptions.merge())
            // Mirror kebijakan limit mingguan & harian ke Cloud bersama pesantren_data/al_mustaqim
            db.collection(PocketMoneyNotificationService.ROOT_COLLECTION)
                .document(PocketMoneyNotificationService.INSTITUTION_DOC_ID)
                .collection("pocket_money_policies")
                .document("global_config")
                .set(payload, SetOptions.merge())
        }
    }

    internal fun persistPocketMoneyToRoom(
        transactions: List<PocketMoneyTransaction>,
        context: Context? = core.appContext,
        isSynced: Boolean = false
    ) {
        if (transactions.isEmpty()) return
        val ctx = context?.applicationContext ?: core.appContext ?: return
        val now = System.currentTimeMillis()
        core.ioScope.launch {
            runCatching {
                val entities = transactions.map {
                    PocketMoneyTransactionEntity.fromDomain(it, isSynced = isSynced, updatedAt = now)
                }
                AppDatabase.getDatabase(ctx).pocketMoneyDao().upsertAll(entities)
                if (!isSynced) {
                    com.example.service.FirestoreTransactionSyncWorker.enqueueImmediateWhenOnline(ctx, "pocket_money_tx")
                }
            }.onFailure { e ->
                Log.w("SimpRepository", "Gagal menyimpan cadangan Room pocket_money_transactions: ${e.message}")
            }
        }
    }

    internal fun persistMissingPocketMoneyToRoom(
        transactions: List<PocketMoneyTransaction>,
        context: Context? = core.appContext
    ) {
        if (transactions.isEmpty()) return
        val ctx = context?.applicationContext ?: core.appContext ?: return
        val now = System.currentTimeMillis()
        core.ioScope.launch {
            runCatching {
                val dao = AppDatabase.getDatabase(ctx).pocketMoneyDao()
                val existingIds = dao.getAllTransactionsSync().map { it.id }.toSet()
                val missing = transactions.filter { it.id !in existingIds }
                if (missing.isNotEmpty()) {
                    dao.upsertAll(
                        missing.map {
                            PocketMoneyTransactionEntity.fromDomain(it, isSynced = false, updatedAt = now)
                        }
                    )
                }
            }.onFailure { e ->
                Log.w("SimpRepository", "Gagal menyimpan missing pocket_money Room: ${e.message}")
            }
        }
    }

    internal fun markPocketMoneySyncedInRoom(
        ids: List<String>,
        context: Context? = core.appContext
    ) {
        if (ids.isEmpty()) return
        val ctx = context?.applicationContext ?: core.appContext ?: return
        core.ioScope.launch {
            runCatching {
                AppDatabase.getDatabase(ctx).pocketMoneyDao().markAsSynced(ids)
            }.onFailure { e ->
                Log.w("SimpRepository", "Gagal update is_synced pocket_money Room: ${e.message}")
            }
        }
    }

    internal fun deletePocketMoneyFromRoom(id: String, context: Context? = core.appContext) {
        val ctx = context?.applicationContext ?: core.appContext ?: return
        core.ioScope.launch {
            runCatching {
                AppDatabase.getDatabase(ctx).pocketMoneyDao().deleteById(id)
            }.onFailure { e ->
                Log.w("SimpRepository", "Gagal menghapus transaksi uang saku di Room ($id): ${e.message}")
            }
        }
    }

    internal fun pushAllToCloud() {
        _rfidCards.value.values.forEach { syncRfidCardToCloud(it) }
        syncPocketMoneyPolicyToCloud()
    }

    internal fun attachListeners(
        db: FirebaseFirestore,
        activeListeners: MutableList<ListenerRegistration>
    ) {
        val activeUser = core._currentUser.value
        val isPersonalScope = core.isPersonalScopeFirestoreQuery()
        val linkedStudentId = activeUser.linkedStudentId?.takeIf { it.isNotBlank() }

        // 11. Real-time listener for Pocket Money Transactions collection (scoped by studentId for Guardian/Student)
        val pocketMoneyQuery = if (isPersonalScope) {
            linkedStudentId?.let { db.collection("pocket_money_transactions").whereEqualTo("studentId", it) }
        } else {
            db.collection("pocket_money_transactions")
        }
        pocketMoneyQuery?.addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                core.reportCloudPendingWrites(snapshot.metadata.hasPendingWrites())
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val remoteTxs = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    if (id in core.legacyDemoIds) return@mapNotNull null
                    val studentId = doc.getString("studentId") ?: return@mapNotNull null
                    if (studentId in core.legacyDemoIds) return@mapNotNull null
                    val studentName = doc.getString("studentName") ?: "Santri"
                    val amount = doc.getLong("amount") ?: 0L
                    val typeStr = doc.getString("type") ?: "IN"
                    val type = runCatching { PocketMoneyType.valueOf(typeStr) }.getOrDefault(PocketMoneyType.IN)
                    val purpose = doc.getString("categoryPurpose") ?: doc.getString("purpose") ?: "Setoran Uang Saku"
                    val recipientName = doc.getString("recordedBy") ?: doc.getString("recipientName") ?: "Bendahara"
                    val date = doc.getString("date") ?: ""
                    val cycleNum = (doc.getLong("cycleNumber") ?: 1L).toInt()
                    val isArchived = doc.getBoolean("isArchivedDepleted") ?: false
                    val status = doc.getString("status") ?: PocketMoneyTransaction.STATUS_COMPLETED
                    val debtAmount = doc.getLong("debtAmount") ?: 0L
                    val repaidAmount = doc.getLong("repaidAmount") ?: 0L
                    val repaidAt = doc.getString("repaidAt") ?: ""
                    PocketMoneyTransaction(
                        id = id,
                        studentId = studentId,
                        studentName = studentName,
                        type = type,
                        amount = amount,
                        categoryPurpose = purpose,
                        date = date,
                        referenceNo = doc.getString("referenceNo") ?: id,
                        recordedBy = recipientName,
                        notes = doc.getString("notes") ?: purpose,
                        cycleNumber = cycleNum,
                        isArchivedDepleted = isArchived,
                        status = status,
                        debtAmount = debtAmount,
                        repaidAmount = repaidAmount,
                        repaidAt = repaidAt
                    )
                }
                val ctx = core.appContext
                core.ioScope.launch {
                    val unsyncedTxIds = ctx?.let { appCtx ->
                        runCatching {
                            AppDatabase.getDatabase(appCtx).pocketMoneyDao().getUnsyncedTransactions().map { it.id }.toSet()
                        }.onFailure { err ->
                            Log.w("PocketMoneyRepository", "Failed reading unsynced pocket money transactions", err)
                        }.getOrDefault(emptySet())
                    } ?: emptySet()
                    val affectedStudentIds = mutableSetOf<String>()
                    synchronized(pocketMoneyMutationLock) {
                        val prevList = _pocketMoneyTransactions.value
                        prevList.forEach { affectedStudentIds.add(it.studentId) }
                        remoteTxs.forEach { affectedStudentIds.add(it.studentId) }
                        val reconciled = reconcileCollectionSnapshot(
                            localItems = prevList,
                            remoteItems = remoteTxs,
                            unsyncedLocalIds = unsyncedTxIds,
                            isAuthoritativeFullSnapshot = isAuthoritative,
                            idSelector = { it.id }
                        )
                        _pocketMoneyTransactions.value = reconciled.sortedWith(
                            compareByDescending<PocketMoneyTransaction> { it.cycleNumber }
                                .thenByDescending { extractPocketMoneySortKey(it) }
                                .thenByDescending { it.id }
                        )
                        affectedStudentIds.forEach { stId ->
                            reconcileCoveredPendingDebtsIfNeeded(stId)
                            refreshStudentPocketMoneyAndDebtState(stId)
                        }
                    }
                    core.getOrCreateFirestoreSimpRepo(ctx)?.reconcileRemotePocketMoneyToRoom(
                        remoteTxs = remoteTxs,
                        pruneDeletedSynced = !isPersonalScope && isAuthoritative
                    ) ?: persistMissingPocketMoneyToRoom(remoteTxs)
                    core.refreshAutoSyncMetrics("Transaksi uang saku realtime tersinkron (${_pocketMoneyTransactions.value.size})")
                }
            } catch (e: Exception) {
                Log.w("PocketMoneyRepository", "Pocket money snapshot parse error", e)
            }
        }?.let { activeListeners.add(it) }

        // 17. Real-time RFID Cards Listener (scoped by studentId for Guardian/Student)
        val rfidQuery = if (isPersonalScope) {
            linkedStudentId?.let { db.collection("rfid_cards").whereEqualTo("studentId", it) }
        } else {
            db.collection("rfid_cards")
        }
        rfidQuery?.addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val remoteCards = snapshot.documents.mapNotNull { doc ->
                    val stId = doc.getString("studentId") ?: doc.id
                    if (stId in core.legacyDemoIds) return@mapNotNull null
                    StudentRfidCard(
                        cardId = doc.getString("cardId") ?: "RFID-$stId",
                        studentId = stId,
                        studentName = doc.getString("studentName") ?: "Santri",
                        studentNis = doc.getString("studentNis") ?: "",
                        dailySpendingLimit = doc.getLong("dailySpendingLimit") ?: 25_000L,
                        singleTransactionLimit = doc.getLong("singleTransactionLimit") ?: 20_000L,
                        todaySpentAmount = doc.getLong("todaySpentAmount") ?: 0L,
                        lastSpentDate = doc.getString("lastSpentDate") ?: "",
                        isBlocked = doc.getBoolean("isBlocked") ?: false,
                        rfidUid = doc.getString("rfidUid") ?: "",
                        pinHash = doc.getString("pinHash") ?: "",
                        pinLength = doc.getLong("pinLength")?.toInt() ?: 0,
                        allowCanteen = doc.getBoolean("allowCanteen") ?: true,
                        allowCooperative = doc.getBoolean("allowCooperative") ?: true,
                        allowLaundry = doc.getBoolean("allowLaundry") ?: true,
                        notifyGuardianOnEveryTransaction = doc.getBoolean("notifyGuardianOnEveryTransaction") ?: true,
                        minimumBalanceThreshold = doc.getLong("minimumBalanceThreshold") ?: 15_000L,
                        notifyOnLowBalance = doc.getBoolean("notifyOnLowBalance") ?: true,
                        lastLowBalanceNotifiedAmount = doc.getLong("lastLowBalanceNotifiedAmount") ?: 0L,
                        lastTransactionAt = doc.getString("lastTransactionAt") ?: SimpRepository.currentDateFormatted()
                    )
                }
                val reconciledCards = reconcileCollectionSnapshot(
                    localItems = _rfidCards.value.values.toList(),
                    remoteItems = remoteCards,
                    isAuthoritativeFullSnapshot = isAuthoritative && remoteCards.isNotEmpty(),
                    idSelector = { it.studentId }
                )
                _rfidCards.value = reconciledCards.associateBy { it.studentId }
                core.refreshAutoSyncMetrics("Kartu RFID tersinkron (${_rfidCards.value.size})")
            } catch (e: Exception) {
                Log.w("PocketMoneyRepository", "RFID cards snapshot parse error", e)
            }
        }?.let { activeListeners.add(it) }

        // 17b. Real-time Pocket Money Control Policy & Weekly 2rb Settings Listener
        val policyReg = db.collection("institution_settings").document("pocket_money_policy")
            .addSnapshotListener(core.firestoreListenerExecutor) { doc, error ->
                if (error != null || doc == null || !doc.exists()) return@addSnapshotListener
                try {
                    parseControlPolicyMap(doc.get("defaultPolicy") as? Map<*, *>)?.let {
                        _pocketMoneyControlPolicy.value = it
                    }
                    val rawStudentPolicies = doc.get("studentPolicies") as? Map<*, *>
                    if (rawStudentPolicies != null) {
                        val parsedMap = buildMap<String, PocketMoneyControlPolicyConfig> {
                            rawStudentPolicies.forEach { (k, v) ->
                                val stId = k as? String ?: return@forEach
                                val parsed = parseControlPolicyMap(v as? Map<*, *>) ?: return@forEach
                                put(stId, parsed)
                            }
                        }
                        _studentPocketMoneyControlPolicies.value = parsedMap
                    }
                    doc.getBoolean("weeklyAutoDeduct2rbEnabled")?.let {
                        _weeklyAutoDeduct2rbEnabled.value = it
                    }
                    val rawManualIds = doc.get("manualWeeklyKasStudentIds") as? List<*>
                    if (rawManualIds != null) {
                        _manualWeeklyKasStudentIds.value = rawManualIds.mapNotNull { it as? String }.toSet()
                    }
                    core.refreshAutoSyncMetrics("Kebijakan uang saku tersinkron dari Cloud")
                } catch (e: Exception) {
                    Log.w("PocketMoneyRepository", "Pocket money policy snapshot parse error", e)
                }
            }
        activeListeners.add(policyReg)

        // 17b-2. Real-time Per-Student Outgoing Limit Overrides (ditetapkan Wali Santri / Pengurus / Bendahara / Super Admin)
        val studentLimitsReg = db.collection(PocketMoneyNotificationService.ROOT_COLLECTION)
            .document(PocketMoneyNotificationService.INSTITUTION_DOC_ID)
            .collection("student_pocket_money_limits")
            .addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                try {
                    val isAuthoritative = !snapshot.metadata.isFromCache
                    if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                    val remoteOverrides = buildMap<String, PocketMoneyControlPolicyConfig> {
                        snapshot.documents.forEach { doc ->
                            val stId = doc.getString("studentId")?.ifBlank { doc.id } ?: doc.id
                            val parsed = parseControlPolicyMap(doc.data) ?: return@forEach
                            put(stId, parsed)
                        }
                    }
                    if (remoteOverrides.isNotEmpty() || isAuthoritative) {
                        _studentPocketMoneyControlPolicies.value = remoteOverrides
                        core.refreshAutoSyncMetrics("Batas keluar uang saku per santri tersinkron (${remoteOverrides.size})")
                    }
                } catch (e: Exception) {
                    Log.w("PocketMoneyRepository", "Student pocket money limits snapshot parse error", e)
                }
            }
        activeListeners.add(studentLimitsReg)

        // 17c. Real-time Pocket Money Audit Logs Listener (Staff / Treasurer / Admin only)
        if (!isPersonalScope) {
            val auditReg = db.collection("pocket_money_audit_logs")
                .addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
                    if (error != null || snapshot == null) return@addSnapshotListener
                    try {
                        val isAuthoritative = !snapshot.metadata.isFromCache
                        if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                        val remoteLogs = snapshot.documents.mapNotNull { doc ->
                            val id = doc.getString("id") ?: doc.id
                            val stId = doc.getString("studentId") ?: return@mapNotNull null
                            val typeStr = doc.getString("transactionType") ?: "OUT"
                            val type = runCatching { PocketMoneyType.valueOf(typeStr) }.getOrDefault(PocketMoneyType.OUT)
                            PocketMoneyAuditLog(
                                id = id,
                                timestamp = doc.getString("timestamp") ?: "",
                                studentId = stId,
                                studentName = doc.getString("studentName") ?: "Santri",
                                studentNis = doc.getString("studentNis") ?: "",
                                className = doc.getString("className") ?: "",
                                actorName = doc.getString("actorName") ?: "Bendahara",
                                actorRole = doc.getString("actorRole") ?: "Bendahara",
                                transactionType = type,
                                categoryPurpose = doc.getString("categoryPurpose") ?: "",
                                amount = doc.getLong("amount") ?: 0L,
                                previousBalance = doc.getLong("previousBalance") ?: 0L,
                                newBalance = doc.getLong("newBalance") ?: 0L,
                                referenceNo = doc.getString("referenceNo") ?: "",
                                notes = doc.getString("notes") ?: ""
                            )
                        }
                        _pocketMoneyAuditLogs.value = reconcileCollectionSnapshot(
                            localItems = _pocketMoneyAuditLogs.value,
                            remoteItems = remoteLogs,
                            isAuthoritativeFullSnapshot = isAuthoritative,
                            idSelector = { it.id }
                        )
                    } catch (e: Exception) {
                        Log.w("PocketMoneyRepository", "Pocket money audit log snapshot parse error", e)
                    }
                }
            activeListeners.add(auditReg)
        }

        // 17d. Real-time Pocket Money Weekly Schedule & Daily Limit Notifications Listener
        // (pesantren_data/al_mustaqim/pocket_money_notifications)
        val pmNotifCol = PocketMoneyNotificationService.collectionRef(db)
        val pmNotifQuery = if (isPersonalScope) {
            linkedStudentId?.let { pmNotifCol.whereEqualTo("studentId", it) }
        } else {
            pmNotifCol
        }
        pmNotifQuery?.addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val remoteItems = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    val stId = doc.getString("studentId") ?: return@mapNotNull null
                    PocketMoneyNotification(
                        id = id,
                        studentId = stId,
                        nis = doc.getString("nis") ?: "-",
                        studentName = doc.getString("studentName") ?: "Santri",
                        eventType = doc.getString("eventType") ?: PocketMoneyNotificationType.WEEKLY_DISBURSEMENT.code,
                        title = doc.getString("title") ?: "Info Uang Saku",
                        message = doc.getString("message") ?: "",
                        scheduleLabel = doc.getString("scheduleLabel") ?: "Malam Senin Rp 20.000 & Hari Jumat Rp 15.000",
                        amount = doc.getLong("amount") ?: 0L,
                        weeklyLimit = doc.getLong("weeklyLimit") ?: PocketMoneyControlPolicyConfig.DEFAULT_WEEKLY_SPENDING_LIMIT,
                        weeklyLimitStatusLabel = doc.getString("weeklyLimitStatusLabel")
                            ?: PocketMoneyControlPolicyConfig.STANDARD_WEEKLY_LIMIT_STATUS_LABEL,
                        dailyLimit = doc.getLong("dailyLimit") ?: 15_000L,
                        currentBalance = doc.getLong("currentBalance") ?: 0L,
                        recordedBy = doc.getString("recordedBy") ?: "Pengurus Keuangan Santri",
                        recordedByRole = doc.getString("recordedByRole") ?: "Pengurus",
                        date = doc.getString("date") ?: "",
                        timestamp = doc.getString("timestamp") ?: "",
                        isRead = doc.getBoolean("isRead") ?: false,
                        recordedAtMillis = doc.getLong("recordedAtMillis") ?: 0L
                    )
                }
                PocketMoneyNotificationService.instance.reconcileRemoteNotifications(
                    remoteItems = remoteItems,
                    currentUser = core._currentUser.value,
                    context = core.appContext,
                    isAuthoritativeFullSnapshot = isAuthoritative && !isPersonalScope
                )
            } catch (e: Exception) {
                Log.w("PocketMoneyRepository", "Pocket money notifications snapshot parse error", e)
            }
        }?.let { activeListeners.add(it) }
    }
}
