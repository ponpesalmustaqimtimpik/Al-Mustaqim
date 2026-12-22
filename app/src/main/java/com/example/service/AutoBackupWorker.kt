package com.example.service

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.repository.SimpRepository

/**
 * Background WorkManager Worker responsible for scheduled periodic auto backups of all SIMP Al-Mustaqim data.
 */
class AutoBackupWorker(
    context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val repository = SimpRepository.getInstance(applicationContext)
            repository.performAutoBackup("Auto Backup Latar Belakang Periodik (WorkManager)")
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        const val WORK_NAME = "SIMP_AUTO_BACKUP_PERIODIC_WORK"
    }
}
