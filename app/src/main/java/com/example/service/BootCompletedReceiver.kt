package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * BroadcastReceiver untuk memulihkan jadwal alarm waktu sholat harian dan background WorkManager
 * ketika perangkat selesai melakukan booting ulang atau aplikasi baru diperbarui.
 */
class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        val action = intent.action ?: return

        val shouldReschedule = action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED

        if (!shouldReschedule) return

        val appCtx = context.applicationContext
        runCatching {
            AdzanNotificationService.instance.createNotificationChannel(appCtx)
            PrayerTimeScheduler.ensureScheduled(appCtx)
        }
        runCatching {
            PaymentDueReminderWorker.schedule(appCtx)
        }
        runCatching {
            AutoFillAttendanceWorker.schedulePeriodicEveryTwoHours(appCtx)
        }
        runCatching {
            FirestoreTransactionSyncWorker.schedulePeriodicSafetyNet(appCtx)
            FirestoreTransactionSyncWorker.enqueueImmediateWhenOnline(appCtx, "boot_completed")
        }
    }
}
