package com.example.service

import android.content.Context
import java.util.concurrent.ConcurrentHashMap

/**
 * Pengelola pembatasan frekuensi notifikasi global agar setiap jenis notifikasi
 * otomatis hanya muncul maksimal 1 kali dalam 24 jam (86.400.000 ms).
 * Menyimpan timestamp pengiriman terakhir di SharedPreferences agar tetap persisten
 * meskipun aplikasi ditutup atau WorkManager dijadwalkan ulang.
 */
object NotificationCooldownManager {

    const val TWENTY_FOUR_HOURS_MS: Long = 24L * 60L * 60L * 1000L
    private const val PREFS_NAME = "niswa_notification_24h_cooldown_prefs"
    private const val KEY_PREFIX = "notif_ts_"

    private val memoryTimestamps = ConcurrentHashMap<String, Long>()

    @Synchronized
    fun isAllowed(
        context: Context?,
        key: String,
        windowMs: Long = TWENTY_FOUR_HOURS_MS,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val lastSent = getLastSentTimestamp(context, key) ?: return true
        val elapsed = nowMs - lastSent
        return elapsed < 0L || elapsed >= windowMs
    }

    @Synchronized
    fun markSent(
        context: Context?,
        key: String,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val prefKey = "$KEY_PREFIX$key"
        memoryTimestamps[prefKey] = nowMs
        if (context != null) {
            runCatching {
                context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putLong(prefKey, nowMs)
                    .apply()
            }
        }
    }

    @Synchronized
    fun canNotifyAndMark(
        context: Context?,
        key: String,
        windowMs: Long = TWENTY_FOUR_HOURS_MS,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (!isAllowed(context, key, windowMs, nowMs)) {
            return false
        }
        markSent(context, key, nowMs)
        return true
    }

    @Synchronized
    fun getLastSentTimestamp(context: Context?, key: String): Long? {
        val prefKey = "$KEY_PREFIX$key"
        val memValue = memoryTimestamps[prefKey]
        if (memValue != null) return memValue
        if (context != null) {
            val stored = runCatching {
                val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                if (prefs.contains(prefKey)) prefs.getLong(prefKey, 0L) else null
            }.getOrNull()
            if (stored != null && stored > 0L) {
                memoryTimestamps[prefKey] = stored
                return stored
            }
        }
        return null
    }

    @Synchronized
    fun clearAll(context: Context? = null) {
        memoryTimestamps.clear()
        if (context != null) {
            runCatching {
                context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .clear()
                    .apply()
            }
        }
    }
}
