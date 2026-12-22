package com.example.service

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.data.repository.FirestoreSimpRepository
import com.example.data.repository.SimpRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

internal enum class SyncWorkerOutcome {
    SUCCESS_NO_PENDING,
    SUCCESS_SYNCED,
    SUCCESS_AUTH_REQUIRED,
    RETRY_PARTIAL_OR_TRANSIENT,
    FAILURE_MAX_RETRIES
}

/**
 * Pure decision helper untuk menentukan hasil [FirestoreTransactionSyncWorker]
 * agar mudah diuji secara deterministik.
 */
internal fun decideSyncWorkerOutcome(
    pendingBefore: Int,
    isAuthenticated: Boolean,
    syncedCount: Int,
    remainingAfter: Int,
    runAttemptCount: Int,
    maxRetryAttempts: Int = FirestoreTransactionSyncWorker.MAX_RETRY_ATTEMPTS
): SyncWorkerOutcome {
    if (pendingBefore <= 0) return SyncWorkerOutcome.SUCCESS_NO_PENDING
    if (!isAuthenticated) return SyncWorkerOutcome.SUCCESS_AUTH_REQUIRED
    if (remainingAfter <= 0) return SyncWorkerOutcome.SUCCESS_SYNCED
    return if (runAttemptCount < maxRetryAttempts) {
        SyncWorkerOutcome.RETRY_PARTIAL_OR_TRANSIENT
    } else {
        SyncWorkerOutcome.FAILURE_MAX_RETRIES
    }
}

/**
 * Background WorkManager Worker berbasis [NetworkType.CONNECTED] yang memastikan seluruh
 * data transaksi offline (`is_synced = 0`) di Room Database (Uang Saku, Tagihan/Syahriyah,
 * Data Santri, Presensi, serta Dapur Santri) tersinkronisasi otomatis ke Cloud Firestore
 * begitu koneksi internet kembali stabil—bahkan setelah aplikasi ditutup atau perangkat restart.
 */
class FirestoreTransactionSyncWorker(
    context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val triggerReason = inputData.getString(KEY_TRIGGER_REASON) ?: "background_sync"
        try {
            val firestoreRepo = FirestoreSimpRepository(applicationContext)
            val pendingBefore = firestoreRepo.getPendingSyncCount()

            if (pendingBefore <= 0) {
                return@withContext Result.success(
                    buildOutputData(
                        status = STATUS_NO_PENDING,
                        syncedCount = 0,
                        remainingCount = 0,
                        triggerReason = triggerReason
                    )
                )
            }

            if (!firestoreRepo.isCloudAuthReady()) {
                Log.i(TAG, "Menunda background sync ($pendingBefore data tertunda): sesi Cloud Auth belum aktif.")
                return@withContext Result.success(
                    buildOutputData(
                        status = STATUS_AUTH_REQUIRED,
                        syncedCount = 0,
                        remainingCount = pendingBefore,
                        triggerReason = triggerReason
                    )
                )
            }

            val syncedRecords = firestoreRepo.flushPendingUnsyncedToFirestore()
            val simpRepo = runCatching { SimpRepository.getInstance(applicationContext) }.getOrNull()
            val syncedPhotos = runCatching {
                simpRepo?.syncPendingOfflineStudentPhotos(applicationContext) ?: 0
            }.getOrDefault(0)
            val totalSynced = syncedRecords + syncedPhotos
            val remainingAfter = firestoreRepo.getPendingSyncCount()

            if (totalSynced > 0) {
                runCatching {
                    simpRepo?.refreshAutoSyncMetrics(
                        summary = "Sinkronisasi latar WorkManager: $totalSynced data tersimpan ke Cloud",
                        incrementEvent = true
                    )
                }
            }

            when (
                decideSyncWorkerOutcome(
                    pendingBefore = pendingBefore,
                    isAuthenticated = true,
                    syncedCount = totalSynced,
                    remainingAfter = remainingAfter,
                    runAttemptCount = runAttemptCount
                )
            ) {
                SyncWorkerOutcome.SUCCESS_NO_PENDING,
                SyncWorkerOutcome.SUCCESS_SYNCED -> {
                    Log.i(TAG, "Background sync selesai ($triggerReason): $totalSynced data tersinkron ke Firestore.")
                    Result.success(
                        buildOutputData(
                            status = STATUS_SYNCED,
                            syncedCount = totalSynced,
                            remainingCount = remainingAfter,
                            triggerReason = triggerReason
                        )
                    )
                }
                SyncWorkerOutcome.SUCCESS_AUTH_REQUIRED -> Result.success(
                    buildOutputData(
                        status = STATUS_AUTH_REQUIRED,
                        syncedCount = totalSynced,
                        remainingCount = remainingAfter,
                        triggerReason = triggerReason
                    )
                )
                SyncWorkerOutcome.RETRY_PARTIAL_OR_TRANSIENT -> {
                    Log.w(
                        TAG,
                        "Background sync parsial ($triggerReason): $totalSynced tersinkron, $remainingAfter tersisa. Menjadwalkan retry (attempt ${runAttemptCount + 1}/$MAX_RETRY_ATTEMPTS)."
                    )
                    Result.retry()
                }
                SyncWorkerOutcome.FAILURE_MAX_RETRIES -> {
                    Log.w(
                        TAG,
                        "Background sync mencapai batas retry ($MAX_RETRY_ATTEMPTS); $remainingAfter data akan dilanjutkan oleh jadwal periodik."
                    )
                    Result.failure(
                        buildOutputData(
                            status = STATUS_DEFERRED_PERIODIC,
                            syncedCount = totalSynced,
                            remainingCount = remainingAfter,
                            triggerReason = triggerReason
                        )
                    )
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Gagal menjalankan background sync ($triggerReason): ${e.message}")
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                Result.retry()
            } else {
                Result.failure(
                    buildOutputData(
                        status = STATUS_ERROR,
                        syncedCount = 0,
                        remainingCount = -1,
                        triggerReason = triggerReason
                    )
                )
            }
        }
    }

    private fun buildOutputData(
        status: String,
        syncedCount: Int,
        remainingCount: Int,
        triggerReason: String
    ): Data = workDataOf(
        KEY_SYNC_STATUS to status,
        KEY_SYNCED_COUNT to syncedCount,
        KEY_REMAINING_COUNT to remainingCount,
        KEY_TRIGGER_REASON to triggerReason
    )

    companion object {
        private const val TAG = "FirestoreTxSyncWorker"

        const val UNIQUE_ONE_TIME_WORK_NAME = "SIMP_FIRESTORE_TX_SYNC_ONE_TIME"
        const val UNIQUE_PERIODIC_WORK_NAME = "SIMP_FIRESTORE_TX_SYNC_PERIODIC"
        const val WORK_TAG = "simp_firestore_tx_sync"

        const val KEY_TRIGGER_REASON = "trigger_reason"
        const val KEY_SYNC_STATUS = "sync_status"
        const val KEY_SYNCED_COUNT = "synced_count"
        const val KEY_REMAINING_COUNT = "remaining_count"

        const val STATUS_NO_PENDING = "NO_PENDING"
        const val STATUS_SYNCED = "SYNCED"
        const val STATUS_AUTH_REQUIRED = "AUTH_REQUIRED"
        const val STATUS_DEFERRED_PERIODIC = "DEFERRED_PERIODIC"
        const val STATUS_ERROR = "ERROR"

        const val MAX_RETRY_ATTEMPTS = 5
        const val INITIAL_BACKOFF_SECONDS = 30L
        const val PERIODIC_INTERVAL_MINUTES = 15L

        fun buildConnectedConstraints(): Constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        fun buildOneTimeRequest(triggerReason: String = "transaction_mutation"): OneTimeWorkRequest =
            OneTimeWorkRequestBuilder<FirestoreTransactionSyncWorker>()
                .setConstraints(buildConnectedConstraints())
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    INITIAL_BACKOFF_SECONDS,
                    TimeUnit.SECONDS
                )
                .setInputData(workDataOf(KEY_TRIGGER_REASON to triggerReason))
                .addTag(WORK_TAG)
                .build()

        fun buildPeriodicRequest(): PeriodicWorkRequest =
            PeriodicWorkRequestBuilder<FirestoreTransactionSyncWorker>(
                PERIODIC_INTERVAL_MINUTES,
                TimeUnit.MINUTES
            )
                .setConstraints(buildConnectedConstraints())
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    INITIAL_BACKOFF_SECONDS,
                    TimeUnit.SECONDS
                )
                .setInputData(workDataOf(KEY_TRIGGER_REASON to "periodic_safety_net"))
                .addTag(WORK_TAG)
                .build()

        /**
         * Menjadwalkan sinkronisasi satu kali yang otomatis dieksekusi WorkManager
         * begitu koneksi internet perangkat aktif kembali.
         */
        fun enqueueImmediateWhenOnline(
            context: Context,
            triggerReason: String = "transaction_mutation"
        ) {
            runCatching {
                WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                    UNIQUE_ONE_TIME_WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    buildOneTimeRequest(triggerReason)
                )
            }.onFailure { err ->
                Log.w(TAG, "Gagal mendaftarkan one-time WorkManager sync: ${err.message}")
            }
        }

        /**
         * Menjadwalkan sinkronisasi periodik setiap 15 menit (dengan syarat jaringan aktif)
         * sebagai jaring pengaman latar belakang untuk antrean transaksi offline.
         */
        fun schedulePeriodicSafetyNet(context: Context) {
            runCatching {
                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    UNIQUE_PERIODIC_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    buildPeriodicRequest()
                )
            }.onFailure { err ->
                Log.w(TAG, "Gagal menjadwalkan periodic WorkManager sync: ${err.message}")
            }
        }
    }
}
