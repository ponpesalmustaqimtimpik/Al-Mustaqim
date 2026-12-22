package com.example.service

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.MainActivity
import com.example.data.model.PrayerTime
import java.util.Calendar
import java.util.concurrent.TimeUnit

enum class AlarmScheduleMode {
    EXACT,
    INEXACT_FALLBACK
}

class AdzanNotificationService {

    companion object {
        const val CHANNEL_ID = "simp_adzan_reminder_channel"
        const val CHANNEL_NAME = "Pengingat Waktu Sholat & Adzan"
        const val ACTION_OPEN_PRAYER_REMINDER = "com.example.action.OPEN_PRAYER_REMINDER"
        const val EXTRA_PRAYER_NAME = "extra_prayer_name"
        private const val PREFS_NAME = "adzan_notification_debounce_prefs"
        private const val SAME_DAY_COOLDOWN_MS = 20L * 60L * 60L * 1000L
        private val adzanLock = Any()
        val instance: AdzanNotificationService by lazy { AdzanNotificationService() }
    }

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, importance).apply {
                description = "Notifikasi pengingat waktu sholat dan adzan di lingkungan pesantren."
                enableVibration(true)
                setShowBadge(true)
            }
            val notificationManager: NotificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    fun sendPrayerReminder(context: Context, prayerName: String, force: Boolean = false) {
        val appCtx = context.applicationContext ?: context
        if (!PrayerTimeScheduler.hasPostNotificationsPermission(appCtx)) {
            return
        }

        val todayStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        val debounceKey = "adzan_${todayStr}_$prayerName"
        val cooldownKey = "adzan_24h_$prayerName"

        synchronized(adzanLock) {
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (!force) {
                val alreadySentToday = prefs.getBoolean(debounceKey, false)
                val cooldownBlocked = !NotificationCooldownManager.isAllowed(
                    context = appCtx,
                    key = cooldownKey,
                    windowMs = SAME_DAY_COOLDOWN_MS
                )
                if (alreadySentToday || cooldownBlocked) {
                    return
                }
            }
            NotificationCooldownManager.markSent(appCtx, cooldownKey)
            prefs.edit().putBoolean(debounceKey, true).apply()
        }

        createNotificationChannel(appCtx)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_PRAYER_REMINDER
            data = Uri.parse("niswa://notification/prayer/${Uri.encode(prayerName)}")
            putExtra(EXTRA_PRAYER_NAME, prayerName)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

        val pendingIntentFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        val pendingIntent = PendingIntent.getActivity(
            context,
            ("adzan_$prayerName").hashCode(),
            openIntent,
            pendingIntentFlags
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("🕌 Waktu Sholat $prayerName")
            .setContentText("Saatnya sholat $prayerName. Ketuk untuk membuka aplikasi.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(
                android.R.drawable.ic_menu_compass,
                "🕌 Buka Presensi Jamaah",
                pendingIntent
            )
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            NotificationManagerCompat.from(context).notify(("adzan_$prayerName").hashCode(), notification)
        } catch (_: SecurityException) {
            // Permission revoked at runtime
        }
    }
}

object PrayerTimeScheduler {
    private const val PRAYER_PREFS_NAME = "prayer_times_prefs"
    private const val KEY_TIME_PREFIX = "time_"
    private const val KEY_ENABLED_PREFIX = "enabled_"
    private const val KEY_SCHEDULE_VERSION = "prayer_schedule_version"
    private const val CURRENT_SCHEDULE_VERSION = 2
    const val PRAYER_WORK_NAME = "prayer_reminder_work"

    val defaultPrayerTimes = listOf(
        PrayerTime("1", "Subuh", "03:45"),
        PrayerTime("2", "Dzuhur", "12:00"),
        PrayerTime("3", "Ashar", "15:45"),
        PrayerTime("4", "Maghrib", "17:45"),
        PrayerTime("5", "Isya'", "19:50")
    )

    private fun isValidTimeFormat(time: String): Boolean {
        val parts = time.trim().split(":")
        if (parts.size != 2) return false
        val hour = parts[0].toIntOrNull() ?: return false
        val minute = parts[1].toIntOrNull() ?: return false
        return hour in 0..23 && minute in 0..59
    }

    /**
     * Memeriksa apakah aplikasi memiliki izin SCHEDULE_EXACT_ALARM pada Android 12+ (API 31+).
     */
    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.applicationContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return false
        return runCatching { alarmManager.canScheduleExactAlarms() }.getOrDefault(false)
    }

    /**
     * Memeriksa izin POST_NOTIFICATIONS pada Android 13+ (API 33+).
     */
    fun hasPostNotificationsPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return runCatching {
            ActivityCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
    }

    /**
     * Membentuk Intent menuju layar pengaturan sistem Exact Alarm (Android 12+).
     */
    fun createExactAlarmSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    /**
     * Mengambil daftar jam sholat dinamis dari SharedPreferences, dengan fallback ke [defaultPrayerTimes].
     */
    fun getPrayerTimes(context: Context): List<PrayerTime> {
        val prefs = runCatching {
            context.applicationContext.getSharedPreferences(PRAYER_PREFS_NAME, Context.MODE_PRIVATE)
        }.getOrNull() ?: return defaultPrayerTimes
        val savedVersion = runCatching { prefs.getInt(KEY_SCHEDULE_VERSION, 1) }.getOrDefault(1)
        if (savedVersion < CURRENT_SCHEDULE_VERSION) {
            runCatching {
                val editor = prefs.edit()
                val legacyDefaultsById = mapOf(
                    "1" to setOf("04:30"),
                    "3" to setOf("15:15"),
                    "4" to setOf("18:00"),
                    "5" to setOf("19:00", "19:15")
                )
                defaultPrayerTimes.forEach { base ->
                    val savedTime = runCatching { prefs.getString("$KEY_TIME_PREFIX${base.id}", null)?.trim() }.getOrNull()
                    val legacySet = legacyDefaultsById[base.id].orEmpty()
                    if (savedTime != null && savedTime in legacySet) {
                        editor.putString("$KEY_TIME_PREFIX${base.id}", base.time)
                    }
                }
                editor.putInt(KEY_SCHEDULE_VERSION, CURRENT_SCHEDULE_VERSION).apply()
            }
        }
        return defaultPrayerTimes.map { base ->
            val savedTime = runCatching { prefs.getString("$KEY_TIME_PREFIX${base.id}", null) }.getOrNull()
            val resolvedTime = if (!savedTime.isNullOrBlank() && isValidTimeFormat(savedTime)) {
                savedTime.trim()
            } else {
                base.time
            }
            val isEnabled = runCatching {
                prefs.getBoolean("$KEY_ENABLED_PREFIX${base.id}", base.isEnabled)
            }.getOrDefault(base.isEnabled)
            base.copy(time = resolvedTime, isEnabled = isEnabled)
        }
    }

    /**
     * Menyimpan seluruh daftar jadwal waktu sholat ke SharedPreferences dan menjadwalkan ulang alarm.
     */
    fun savePrayerTimes(
        context: Context,
        prayerTimes: List<PrayerTime>,
        syncToCloud: Boolean = true
    ): AlarmScheduleMode {
        val appCtx = context.applicationContext
        val editor = appCtx.getSharedPreferences(PRAYER_PREFS_NAME, Context.MODE_PRIVATE).edit()
        prayerTimes.forEach { prayer ->
            if (isValidTimeFormat(prayer.time)) {
                editor.putString("$KEY_TIME_PREFIX${prayer.id}", prayer.time.trim())
            }
            editor.putBoolean("$KEY_ENABLED_PREFIX${prayer.id}", prayer.isEnabled)
        }
        editor.putInt(KEY_SCHEDULE_VERSION, CURRENT_SCHEDULE_VERSION)
        editor.apply()
        val mode = scheduleDailyAlarms(appCtx)
        if (syncToCloud) {
            com.example.data.repository.SimpRepository.getInstanceOrNull()
                ?.syncPrayerTimesToCloud(getPrayerTimes(appCtx))
        }
        return mode
    }

    /**
     * Mengembalikan jadwal waktu sholat ke nilai bawaan pesantren.
     */
    fun resetDefaultPrayerTimes(context: Context, syncToCloud: Boolean = true): AlarmScheduleMode {
        val appCtx = context.applicationContext
        appCtx.getSharedPreferences(PRAYER_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .putInt(KEY_SCHEDULE_VERSION, CURRENT_SCHEDULE_VERSION)
            .apply()
        val mode = scheduleDailyAlarms(appCtx)
        if (syncToCloud) {
            com.example.data.repository.SimpRepository.getInstanceOrNull()
                ?.syncPrayerTimesToCloud(getPrayerTimes(appCtx))
        }
        return mode
    }

    /**
     * Titik masuk tunggal konsolidasi penjadwalan alarm sholat + worker cadangan.
     */
    fun ensureScheduled(context: Context): AlarmScheduleMode {
        val appCtx = context.applicationContext
        val mode = scheduleDailyAlarms(appCtx)
        runCatching { schedulePeriodicPrayerWorker(appCtx) }
        return mode
    }

    /**
     * Menjadwalkan WorkManager pengingat sholat berkala setiap 1 jam sebagai cadangan alarm.
     */
    fun schedulePeriodicPrayerWorker(context: Context) {
        runCatching {
            val prayerWorkRequest = PeriodicWorkRequestBuilder<PrayerTimeReminderWorker>(1, TimeUnit.HOURS)
                .addTag("ADZAN_FALLBACK_WORKER")
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                PRAYER_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                prayerWorkRequest
            )
        }
    }

    fun scheduleDailyAlarms(context: Context): AlarmScheduleMode {
        val appCtx = context.applicationContext
        val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return AlarmScheduleMode.INEXACT_FALLBACK
        val now = Calendar.getInstance()
        val configuredPrayerTimes = getPrayerTimes(appCtx)
        val canExact = canScheduleExactAlarms(appCtx)
        var usedFallback = !canExact

        configuredPrayerTimes.forEach { prayer ->
            try {
                val intent = Intent(appCtx, PrayerTimeAlarmReceiver::class.java).apply {
                    data = Uri.parse("niswa://alarm/prayer/${Uri.encode(prayer.id)}")
                    putExtra(PrayerTimeAlarmReceiver.EXTRA_PRAYER_NAME, prayer.prayerName)
                }

                val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

                val pendingIntent = PendingIntent.getBroadcast(
                    appCtx,
                    ("alarm_${prayer.id}").hashCode(),
                    intent,
                    flags
                )

                if (!prayer.isEnabled) {
                    alarmManager.cancel(pendingIntent)
                    return@forEach
                }

                val parts = prayer.time.split(":")
                if (parts.size == 2) {
                    val hour = parts[0].toInt()
                    val minute = parts[1].toInt()

                    val targetCalendar = Calendar.getInstance().apply {
                        set(Calendar.HOUR_OF_DAY, hour)
                        set(Calendar.MINUTE, minute)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }

                    if (targetCalendar.before(now)) {
                        targetCalendar.add(Calendar.DAY_OF_YEAR, 1)
                    }

                    if (canExact) {
                        try {
                            alarmManager.setExactAndAllowWhileIdle(
                                AlarmManager.RTC_WAKEUP,
                                targetCalendar.timeInMillis,
                                pendingIntent
                            )
                        } catch (_: SecurityException) {
                            usedFallback = true
                            alarmManager.setAndAllowWhileIdle(
                                AlarmManager.RTC_WAKEUP,
                                targetCalendar.timeInMillis,
                                pendingIntent
                            )
                        }
                    } else {
                        alarmManager.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            targetCalendar.timeInMillis,
                            pendingIntent
                        )
                    }
                }
            } catch (_: SecurityException) {
                usedFallback = true
            } catch (_: Exception) {
                usedFallback = true
            }
        }

        return if (usedFallback) AlarmScheduleMode.INEXACT_FALLBACK else AlarmScheduleMode.EXACT
    }
}
