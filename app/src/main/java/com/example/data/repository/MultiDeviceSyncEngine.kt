package com.example.data.repository

import com.example.BuildConfig
import com.example.data.model.AutoSyncStatus
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.PocketMoneyType
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID

/**
 * Konfigurasi tunggal (Single Source of Truth) Akun Cloud, Database Firestore, Cluster Sync,
 * dan cache lokal Room yang WAJIB digunakan secara identik oleh seluruh peran (SUPER_ADMIN,
 * ADMIN, TREASURER, TEACHER, DIRECTOR, STUDENT_OFFICER, GUARDIAN, STUDENT) di semua perangkat.
 */
object UnifiedCloudConfig {
    // Literal fallback SATU-SATUNYA untuk email akun cloud bootstrap. Nilai normal dibaca dari
    // BuildConfig.SIMP_BOOTSTRAP_ACCOUNT_EMAIL (.env / .env.example via secrets-gradle-plugin)
    // agar rotasi akun tidak memerlukan perubahan tersebar di banyak file.
    private const val FALLBACK_CLOUD_ACCOUNT_EMAIL = "ponpesalmustaqimtimpik@gmail.com"

    val CANONICAL_CLOUD_ACCOUNT_EMAIL: String =
        runCatching { BuildConfig.SIMP_BOOTSTRAP_ACCOUNT_EMAIL }.getOrDefault("")
            .trim()
            .ifBlank { FALLBACK_CLOUD_ACCOUNT_EMAIL }
    const val CANONICAL_CLOUD_ACCOUNT_LABEL = "Cloud Utama PP Al-Mustaqim"
    const val CANONICAL_SYNC_CLUSTER_CODE = "NISWA-ALMUSTAQIM-SYNC"
    const val CANONICAL_FIRESTORE_PROJECT_ID = "gen-lang-client-0194287220"
    const val CANONICAL_FIRESTORE_DATABASE_ID = "ai-studio-android-simpalmu-978df446-9cd1-43f1-86fd-e6c0fbc784b8"
    const val CANONICAL_ROOM_DATABASE_NAME = "santri_database.db"

    fun isCanonicalCloudAccountEmail(email: String?): Boolean {
        val normalized = email?.trim()?.lowercase(Locale.ROOT) ?: return false
        return normalized == CANONICAL_CLOUD_ACCOUNT_EMAIL
    }

    fun resolveCanonicalCloudAccountEmail(rawEmail: String? = null): String {
        return CANONICAL_CLOUD_ACCOUNT_EMAIL
    }

    fun resolveCanonicalSyncClusterCode(rawCluster: String? = null): String {
        return CANONICAL_SYNC_CLUSTER_CODE
    }
}

/**
 * Generator ID dokumen deterministik berbasis UUID v3 (`UUID.nameUUIDFromBytes`)
 * agar pengiriman ulang antrean offline oleh `FirestoreTransactionSyncWorker` atau eksekusi
 * serentak dari beberapa perangkat tidak pernah menghasilkan transaksi duplikat.
 */
object DeterministicSyncIdGenerator {

    private fun uuidFromKey(namespace: String, rawKey: String): String {
        val normalized = "$namespace|${rawKey.trim().lowercase(Locale.ROOT)}"
        return UUID.nameUUIDFromBytes(normalized.toByteArray(StandardCharsets.UTF_8)).toString()
    }

    fun pocketMoneyWeekly2rbId(cycleKey: String, studentId: String): String {
        val uuid = uuidFromKey("pmt_w2k", "$cycleKey|$studentId")
        return "pmt_w2k_$uuid"
    }

    fun pocketMoneyScheduledId(
        cycleKey: String,
        studentId: String,
        variant: String = "full"
    ): String {
        val shortUuid = uuidFromKey("pmt_sch", "$cycleKey|$studentId|$variant").take(12)
        return "pmt_sch_${cycleKey}_${studentId}_${variant}_$shortUuid"
    }

    fun pocketMoneyCanteenTapId(
        studentId: String,
        amount: Long,
        todayIso: String,
        spentTodayBefore: Long,
        itemsSummary: String
    ): String {
        val uuid = uuidFromKey(
            "pmt_canteen",
            "$studentId|$todayIso|$spentTodayBefore|$amount|${itemsSummary.trim()}"
        )
        return "pmt_canteen_$uuid"
    }

    fun pocketMoneyManualTxId(
        studentId: String,
        type: PocketMoneyType,
        amount: Long,
        referenceNo: String
    ): String {
        val uuid = uuidFromKey("pmt_manual", "$studentId|${type.name}|$amount|$referenceNo")
        return "pmt_$uuid"
    }

    fun invoiceId(studentId: String, month: String, year: Int, category: String): String {
        val uuid = uuidFromKey("invoice", "$studentId|$month|$year|$category")
        return "inv_$uuid"
    }

    fun attendanceId(studentId: String, date: String, sessionName: String): String {
        val uuid = uuidFromKey("attendance", "$studentId|$date|$sessionName")
        return "att_$uuid"
    }
}

/**
 * Mesin rekonsiliasi snapshot lintas perangkat berbasis **Keseluruhan Data Terakhir (Full Latest Replacement)**.
 *
 * - Tidak menggabungkan (no merge/union) data lokal lama dengan data snapshot terbaru.
 * - Jika snapshot dari server/terbaru tersedia (atau `isAuthoritativeFullSnapshot == true`), seluruh
 *   koleksi lokal langsung digantikan oleh keseluruhan `remoteItems` terbaru (terdeduplikasi per ID).
 * - Hanya mempertahankan `localItems` jika `remoteItems.isEmpty() && !isAuthoritativeFullSnapshot`
 *   (misalnya cache awal kosong sebelum respons server pertama diterima).
 */
fun <T> reconcileCollectionSnapshot(
    localItems: List<T>,
    remoteItems: List<T>,
    unsyncedLocalIds: Set<String> = emptySet(),
    isAuthoritativeFullSnapshot: Boolean,
    idSelector: (T) -> String,
    mergeExisting: (local: T, remote: T) -> T = { _, remote -> remote }
): List<T> {
    if (remoteItems.isEmpty() && !isAuthoritativeFullSnapshot) {
        return localItems
    }

    val localById = localItems.associateBy(idSelector)
    val latestById = linkedMapOf<String, T>()

    for (remote in remoteItems) {
        val id = idSelector(remote)
        val existingLocal = localById[id]
        latestById[id] = if (existingLocal != null) {
            mergeExisting(existingLocal, remote)
        } else {
            remote
        }
    }

    return latestById.values.toList()
}

/**
 * Menentukan apakah snapshot penuh masuk (`incomingUpdatedAt`) lebih baru dibanding snapshot
 * terakhir yang sudah diterapkan (`lastAppliedUpdatedAt`) agar aplikasi selalu memakai
 * keseluruhan data terakhir dan tidak pernah menimpa balik dengan snapshot lama.
 */
fun shouldApplyLatestFullSnapshot(
    incomingUpdatedAt: Long,
    lastAppliedUpdatedAt: Long
): Boolean {
    if (lastAppliedUpdatedAt <= 0L) return true
    if (incomingUpdatedAt <= 0L) return false
    return incomingUpdatedAt > lastAppliedUpdatedAt
}

data class AtomicBalanceResult(
    val applied: Boolean,
    val nextBalance: Long,
    val nextDebt: Long
)

/**
 * Menghitung perubahan saldo dan hutang uang saku secara deterministik & idempoten
 * sesuai semantik `FirebaseFirestore.runTransaction`.
 */
fun computeAtomicPocketMoneyBalanceUpdate(
    serverBalance: Long,
    serverDebt: Long,
    tx: PocketMoneyTransaction,
    txAlreadyExists: Boolean
): AtomicBalanceResult {
    if (txAlreadyExists) {
        return AtomicBalanceResult(
            applied = false,
            nextBalance = serverBalance.coerceAtLeast(0L),
            nextDebt = serverDebt.coerceAtLeast(0L)
        )
    }

    val safeBal = serverBalance.coerceAtLeast(0L)
    val safeDebt = serverDebt.coerceAtLeast(0L)
    val safeAmount = tx.amount.coerceAtLeast(0L)

    return when (tx.type) {
        PocketMoneyType.IN -> {
            val debtPaid = minOf(safeDebt, safeAmount)
            val remainingDebt = (safeDebt - debtPaid).coerceAtLeast(0L)
            val netCredit = (safeAmount - debtPaid).coerceAtLeast(0L)
            AtomicBalanceResult(
                applied = true,
                nextBalance = safeBal + netCredit,
                nextDebt = remainingDebt
            )
        }

        PocketMoneyType.OUT -> {
            if (safeAmount == 0L && tx.debtAmount > 0L) {
                AtomicBalanceResult(
                    applied = true,
                    nextBalance = safeBal,
                    nextDebt = safeDebt + tx.debtAmount.coerceAtLeast(0L)
                )
            } else {
                val nextBal = (safeBal - safeAmount).coerceAtLeast(0L)
                val shortfall = if (tx.debtAmount > 0L || tx.status == PocketMoneyTransaction.STATUS_PENDING_REPAYMENT) {
                    maxOf(
                        (safeAmount - safeBal).coerceAtLeast(0L),
                        if (safeAmount == 0L) tx.debtAmount.coerceAtLeast(0L) else 0L
                    )
                } else {
                    0L
                }
                AtomicBalanceResult(
                    applied = true,
                    nextBalance = nextBal,
                    nextDebt = safeDebt + shortfall
                )
            }
        }
    }
}

/**
 * Menghitung penyesuaian saldo & hutang server secara atomik saat satu atau lebih transaksi
 * dihapus di Firestore, agar tidak menimpa saldo dari transaksi paralel perangkat lain.
 */
fun computeAtomicPocketMoneyDeletionUpdate(
    serverBalance: Long,
    serverDebt: Long,
    existingDeletedTxsOnServer: List<PocketMoneyTransaction>
): AtomicBalanceResult {
    if (existingDeletedTxsOnServer.isEmpty()) {
        return AtomicBalanceResult(
            applied = false,
            nextBalance = serverBalance.coerceAtLeast(0L),
            nextDebt = serverDebt.coerceAtLeast(0L)
        )
    }

    var bal = serverBalance.coerceAtLeast(0L)
    var debt = serverDebt.coerceAtLeast(0L)

    for (tx in existingDeletedTxsOnServer) {
        when (tx.type) {
            PocketMoneyType.IN -> {
                bal = (bal - tx.amount.coerceAtLeast(0L)).coerceAtLeast(0L)
            }

            PocketMoneyType.OUT -> {
                bal += tx.amount.coerceAtLeast(0L)
                val unpaidDebt = (tx.debtAmount - tx.repaidAmount).coerceAtLeast(0L)
                if (unpaidDebt > 0L) {
                    debt = (debt - unpaidDebt).coerceAtLeast(0L)
                }
            }
        }
    }

    return AtomicBalanceResult(
        applied = true,
        nextBalance = bal.coerceAtLeast(0L),
        nextDebt = debt.coerceAtLeast(0L)
    )
}

enum class LiveSyncStatusMode {
    LIVE_SYNCED,
    SYNCING,
    OFFLINE_WITH_QUEUE,
    OFFLINE,
    LOCAL_STANDBY
}

data class LiveSyncIndicatorState(
    val mode: LiveSyncStatusMode,
    val label: String,
    val compactLabel: String,
    val contentDescription: String,
    val pendingQueueCount: Int
)

/**
 * Menentukan status indikator sinkronisasi live di TopAppBar berdasarkan kondisi jaringan,
 * antrean lokal Room, status AutoSync, dan metadata pending writes Firestore.
 */
fun resolveLiveSyncIndicatorState(
    isOnline: Boolean,
    pendingLocalQueueCount: Int,
    autoSyncStatus: AutoSyncStatus,
    isFirebaseAuthConnected: Boolean,
    hasPendingCloudWrites: Boolean = false
): LiveSyncIndicatorState {
    val safePending = pendingLocalQueueCount.coerceAtLeast(0)
    return when {
        !isOnline && safePending > 0 -> LiveSyncIndicatorState(
            mode = LiveSyncStatusMode.OFFLINE_WITH_QUEUE,
            label = "Mode Offline - $safePending Antrean",
            compactLabel = "Offline·$safePending",
            contentDescription = "Mode Offline, $safePending antrean data lokal menunggu koneksi untuk disinkronkan ke Firestore",
            pendingQueueCount = safePending
        )

        !isOnline -> LiveSyncIndicatorState(
            mode = LiveSyncStatusMode.OFFLINE,
            label = "Mode Offline",
            compactLabel = "Offline",
            contentDescription = "Mode Offline, data tersimpan di cache lokal dan akan tersinkronisasi saat online",
            pendingQueueCount = 0
        )

        autoSyncStatus == AutoSyncStatus.SYNCING || safePending > 0 || hasPendingCloudWrites -> LiveSyncIndicatorState(
            mode = LiveSyncStatusMode.SYNCING,
            label = if (safePending > 0) "Menyinkronkan ($safePending)..." else "Menyinkronkan...",
            compactLabel = if (safePending > 0) "Sync·$safePending" else "Sync...",
            contentDescription = if (safePending > 0) {
                "Sedang menyinkronkan $safePending antrean data lokal ke Cloud Firestore"
            } else {
                "Sedang menyinkronkan data secara real-time dengan Cloud Firestore"
            },
            pendingQueueCount = safePending
        )

        isFirebaseAuthConnected ||
            autoSyncStatus == AutoSyncStatus.REALTIME_ACTIVE ||
            autoSyncStatus == AutoSyncStatus.SYNCED -> LiveSyncIndicatorState(
            mode = LiveSyncStatusMode.LIVE_SYNCED,
            label = "Tersinkronisasi Live",
            compactLabel = "Live",
            contentDescription = "Terhubung Online, seluruh data tersinkronisasi secara real-time antar perangkat",
            pendingQueueCount = 0
        )

        else -> LiveSyncIndicatorState(
            mode = LiveSyncStatusMode.LOCAL_STANDBY,
            label = "Siap Sinkron",
            compactLabel = "Lokal",
            contentDescription = "Terhubung ke jaringan, menunggu sesi autentikasi cloud untuk sinkronisasi live",
            pendingQueueCount = 0
        )
    }
}
