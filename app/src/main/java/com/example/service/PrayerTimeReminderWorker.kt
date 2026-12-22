package com.example.service

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.model.PrayerTime
import java.util.Calendar
import java.util.Locale

class PrayerTimeReminderWorker(
    context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        // Enforce scheduling exact alarms via AlarmManager
        PrayerTimeScheduler.scheduleDailyAlarms(applicationContext)

        val prayerTimes = PrayerTimeScheduler.getPrayerTimes(applicationContext).filter { it.isEnabled }
        val calendar = Calendar.getInstance()
        val currentTime = String.format(
            Locale.getDefault(),
            "%02d:%02d",
            calendar.get(Calendar.HOUR_OF_DAY),
            calendar.get(Calendar.MINUTE)
        )

        for (prayer in prayerTimes) {
            // Hanya bertindak sebagai fallback apabila AlarmManager terlewat (0..15 menit SETELAH waktu sholat)
            if (isWithinMissedFallbackWindow(currentTime, prayer.time, windowMinutes = 15)) {
                AdzanNotificationService.instance.sendPrayerReminder(applicationContext, prayer.prayerName)
            }
        }
        return Result.success()
    }

    /**
     * Memeriksa apakah waktu saat ini berada 0..windowMinutes menit SETELAH waktu sholat,
     * sehingga worker tidak pernah memicu adzan terlalu dini sebelum AlarmManager utama berbunyi.
     */
    private fun isWithinMissedFallbackWindow(
        currentTime: String,
        prayerTime: String,
        windowMinutes: Int = 15
    ): Boolean {
        return try {
            val currentParts = currentTime.split(":").map { it.trim().toInt() }
            val prayerParts = prayerTime.split(":").map { it.trim().toInt() }
            if (currentParts.size != 2 || prayerParts.size != 2) return false
            val currentTotalMinutes = currentParts[0] * 60 + currentParts[1]
            val prayerTotalMinutes = prayerParts[0] * 60 + prayerParts[1]
            val elapsedSincePrayer = (currentTotalMinutes - prayerTotalMinutes + 1440) % 1440
            elapsedSincePrayer in 0..windowMinutes
        } catch (_: Exception) {
            false
        }
    }
}

