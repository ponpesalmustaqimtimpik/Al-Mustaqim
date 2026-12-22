package com.example.service

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.data.repository.SimpRepository
import java.util.concurrent.TimeUnit

/**
 * Background WorkManager Worker yang berjalan secara periodik setiap 2 jam untuk
 * memeriksa seluruh kegiatan harian pesantren (Shalat Jamaah 5 Waktu, Madrasah Diniyah
 * 4 Sesi, dan Kegiatan Harian & Asrama).
 *
 * Apabila terdapat kegiatan yang belum diabsen oleh pengurus dalam batas waktu 2 jam,
 * worker ini secara otomatis mengisi absensi santri dengan status 'Hadir' (atau 'Sakit'/'Izin'
 * sesuai data UKS & Perizinan aktif) dan mengirimkan notifikasi ringkasan kepada pengurus terkait.
 */
class AutoFillAttendanceWorker(
    context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val repository = SimpRepository.getInstance(applicationContext)
            val forceAllToday = inputData.getBoolean(KEY_FORCE_ALL_TODAY, false)
            val triggerSource = inputData.getString(KEY_TRIGGER_SOURCE)
                ?: "WorkManager Periodik (Setiap 2 Jam)"

            if (!repository.isAutoFillAttendanceEnabled.value && !forceAllToday) {
                repository.recordWorkManagerCheckResult(
                    filledSessionsCount = 0,
                    triggerSource = triggerSource,
                    customMessage = "Pemeriksaan WorkManager dilewati karena pengingat absensi sedang dinonaktifkan."
                )
                return Result.success(
                    workDataOf(KEY_AUTO_FILLED_COUNT to 0)
                )
            }

            // Pastikan seluruh kegiatan hari ini yang belum diabsen pengurus tetap otomatis terisi Hadir
            val defaultAutoFilledCount = repository.ensureTodayDefaultHadirAttendance(triggerSource = triggerSource)

            // Periksa daftar kegiatan yang belum diabsen manual pengurus setelah batas waktu
            val overdueActivities = repository.getOverdueUnrecordedActivities(forceAllToday = forceAllToday)

            if (overdueActivities.isNotEmpty()) {
                AutoFillAttendanceNotificationService.instance.sendEmergencyAttendanceReminderNotification(
                    context = applicationContext,
                    overdueActivities = overdueActivities,
                    triggerSource = triggerSource
                )

                repository.recordWorkManagerCheckResult(
                    filledSessionsCount = defaultAutoFilledCount.coerceAtLeast(overdueActivities.size),
                    triggerSource = triggerSource,
                    customMessage = "Otomatis Hadir aktif ($defaultAutoFilledCount sesi). ${overdueActivities.size} kegiatan masih menunggu konfirmasi pengurus."
                )
            } else {
                repository.recordWorkManagerCheckResult(
                    filledSessionsCount = defaultAutoFilledCount,
                    triggerSource = triggerSource,
                    customMessage = if (defaultAutoFilledCount > 0) {
                        "Otomatis terisi Hadir untuk $defaultAutoFilledCount kegiatan hari ini sambil menunggu pengurus."
                    } else {
                        "Pemeriksaan selesai: Seluruh kegiatan hari ini sudah terisi."
                    }
                )
            }

            val resultCount = defaultAutoFilledCount.coerceAtLeast(overdueActivities.size)
            Result.success(
                workDataOf(
                    KEY_AUTO_FILLED_COUNT to resultCount
                )
            )
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (_: Throwable) {
            Result.retry()
        }
    }

    companion object {
        const val WORK_NAME = "NISWA_AUTO_FILL_ATTENDANCE_2H_PERIODIC_WORK"
        const val IMMEDIATE_WORK_NAME = "NISWA_AUTO_FILL_ATTENDANCE_IMMEDIATE_WORK"
        const val TAG_PERIODIC = "AUTO_FILL_ATTENDANCE_PERIODIC_2H"
        const val TAG_IMMEDIATE = "AUTO_FILL_ATTENDANCE_IMMEDIATE"

        const val KEY_FORCE_ALL_TODAY = "key_force_all_today"
        const val KEY_TRIGGER_SOURCE = "key_trigger_source"
        const val KEY_AUTO_FILLED_COUNT = "key_auto_filled_count"
        const val KEY_SUMMARY_ID = "key_summary_id"

        /**
         * Menjadwalkan background service WorkManager untuk mengecek status absensi setiap 2 jam.
         */
        fun schedulePeriodicEveryTwoHours(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                .build()

            val periodicRequest = PeriodicWorkRequestBuilder<AutoFillAttendanceWorker>(
                2, TimeUnit.HOURS,
                15, TimeUnit.MINUTES // 15-minute flex window
            )
                .setConstraints(constraints)
                .setInputData(
                    workDataOf(
                        KEY_FORCE_ALL_TODAY to false,
                        KEY_TRIGGER_SOURCE to "WorkManager Periodik (Setiap 2 Jam)"
                    )
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .addTag(TAG_PERIODIC)
                .build()

            runCatching {
                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    periodicRequest
                )
            }
        }

        /**
         * Membatalkan jadwal periodik WorkManager apabila dinonaktifkan.
         */
        fun cancelPeriodicWork(context: Context) {
            runCatching {
                WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
            }
        }
    }
}
