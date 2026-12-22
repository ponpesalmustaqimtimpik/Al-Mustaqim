package com.example

import androidx.work.BackoffPolicy
import androidx.work.NetworkType
import com.example.service.FirestoreTransactionSyncWorker
import com.example.service.SyncWorkerOutcome
import com.example.service.decideSyncWorkerOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FirestoreTransactionSyncWorkerTest {

    @Test
    fun workRequests_requireConnectedNetworkAndExponentialBackoff() {
        val oneTime = FirestoreTransactionSyncWorker.buildOneTimeRequest("pocket_money_tx")
        assertEquals(NetworkType.CONNECTED, oneTime.workSpec.constraints.requiredNetworkType)
        assertEquals(BackoffPolicy.EXPONENTIAL, oneTime.workSpec.backoffPolicy)
        assertEquals(
            FirestoreTransactionSyncWorker.INITIAL_BACKOFF_SECONDS * 1000L,
            oneTime.workSpec.backoffDelayDuration
        )
        assertEquals(
            "pocket_money_tx",
            oneTime.workSpec.input.getString(FirestoreTransactionSyncWorker.KEY_TRIGGER_REASON)
        )
        assertTrue(oneTime.tags.contains(FirestoreTransactionSyncWorker.WORK_TAG))

        val periodic = FirestoreTransactionSyncWorker.buildPeriodicRequest()
        assertEquals(NetworkType.CONNECTED, periodic.workSpec.constraints.requiredNetworkType)
        assertEquals(BackoffPolicy.EXPONENTIAL, periodic.workSpec.backoffPolicy)
        assertTrue(periodic.tags.contains(FirestoreTransactionSyncWorker.WORK_TAG))
    }

    @Test
    fun decideOutcome_returnsNoPendingWhenQueueIsEmpty() {
        val outcome = decideSyncWorkerOutcome(
            pendingBefore = 0,
            isAuthenticated = true,
            syncedCount = 0,
            remainingAfter = 0,
            runAttemptCount = 0
        )
        assertEquals(SyncWorkerOutcome.SUCCESS_NO_PENDING, outcome)
    }

    @Test
    fun decideOutcome_defersSafelyWhenCloudAuthNotActive() {
        val outcome = decideSyncWorkerOutcome(
            pendingBefore = 3,
            isAuthenticated = false,
            syncedCount = 0,
            remainingAfter = 3,
            runAttemptCount = 0
        )
        assertEquals(SyncWorkerOutcome.SUCCESS_AUTH_REQUIRED, outcome)
    }

    @Test
    fun decideOutcome_returnsSuccessWhenAllPendingRecordsFlushed() {
        val outcome = decideSyncWorkerOutcome(
            pendingBefore = 4,
            isAuthenticated = true,
            syncedCount = 4,
            remainingAfter = 0,
            runAttemptCount = 0
        )
        assertEquals(SyncWorkerOutcome.SUCCESS_SYNCED, outcome)
    }

    @Test
    fun decideOutcome_retriesWhenPartialSyncHasRemainingWithinLimit() {
        val outcome = decideSyncWorkerOutcome(
            pendingBefore = 5,
            isAuthenticated = true,
            syncedCount = 2,
            remainingAfter = 3,
            runAttemptCount = 2,
            maxRetryAttempts = 5
        )
        assertEquals(SyncWorkerOutcome.RETRY_PARTIAL_OR_TRANSIENT, outcome)
    }

    @Test
    fun decideOutcome_failsGracefullyWhenMaxRetriesReached() {
        val outcome = decideSyncWorkerOutcome(
            pendingBefore = 5,
            isAuthenticated = true,
            syncedCount = 0,
            remainingAfter = 5,
            runAttemptCount = 5,
            maxRetryAttempts = 5
        )
        assertEquals(SyncWorkerOutcome.FAILURE_MAX_RETRIES, outcome)
    }
}
