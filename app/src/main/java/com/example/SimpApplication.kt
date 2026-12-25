package com.example

import android.app.Application
import android.graphics.Bitmap
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.example.data.repository.SimpRepository
import com.example.service.AdzanNotificationService
import com.example.service.AutoFillAttendanceNotificationService
import com.example.service.AutoFillAttendanceWorker
import com.example.service.FirestoreTransactionSyncWorker
import com.example.service.LeaveRequestNotificationService
import com.example.service.PaymentDueReminderNotificationService
import com.example.service.PaymentDueReminderWorker
import com.example.service.PrayerTimeScheduler
import com.example.service.RfidLowBalanceAlertService
import com.example.service.StudentAttendanceNotificationService
import com.example.util.CrashReporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Central Android Application class for NISWA (SIMP Al-Mustaqim).
 * Consolidates lifecycle initializations, background WorkManager schedules,
 * Coil sRGB software bitmap decoding (to prevent HWUI Unknown dataspace 0 / 101010-2 warnings),
 * and centralized Application Context initialization.
 */
class SimpApplication : Application(), ImageLoaderFactory {

    private val appInitExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e("SimpApplication", "Background init coroutine failed safely", throwable)
        CrashReporter.record(throwable, "SimpApplication.backgroundInit")
    }

    private val appInitScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + appInitExceptionHandler)

    override fun onCreate() {
        super.onCreate()

        // 0. Crashlytics: aktifkan pengumpulan + catat crash fatal/non-fatal (tidak fatal bila
        // Firebase belum terkonfigurasi; CrashReporter membungkus semua panggilan dengan aman).
        CrashReporter.init()

        // 1. Inisialisasi Repository singleton + muat data offline Room secara asinkron (IO)
        runCatching {
            SimpRepository.getInstance(this)
        }.onFailure { e ->
            Log.e("SimpApplication", "Failed to initialize SimpRepository", e)
            CrashReporter.record(e, "SimpApplication.repositoryInit")
        }

        // 2. Jadwalkan Notification Channels, WorkManager & AlarmManager di background thread
        // agar main thread segera bebas untuk merender frame UI pertama tanpa frame drop berlebih.
        appInitScope.launch {
            try {
                runCatching { PaymentDueReminderNotificationService.instance.createNotificationChannel(this@SimpApplication) }
                runCatching { AutoFillAttendanceNotificationService.instance.createNotificationChannel(this@SimpApplication) }
                runCatching { RfidLowBalanceAlertService.instance.createNotificationChannel(this@SimpApplication) }
                runCatching { AdzanNotificationService.instance.createNotificationChannel(this@SimpApplication) }
                runCatching { LeaveRequestNotificationService.instance.createNotificationChannel(this@SimpApplication) }
                runCatching {
                    StudentAttendanceNotificationService.instance.createNotificationChannel(this@SimpApplication)
                    StudentAttendanceNotificationService.instance.loadPreferences(this@SimpApplication)
                }
                runCatching {
                    com.example.service.PocketMoneyNotificationService.instance.createNotificationChannel(this@SimpApplication)
                    com.example.service.PocketMoneyNotificationService.instance.loadPreferences(this@SimpApplication)
                }
                runCatching {
                    com.example.service.DisciplineNotificationService.instance.createNotificationChannel(this@SimpApplication)
                    com.example.service.DisciplineNotificationService.instance.loadPreferences(this@SimpApplication)
                }
                scheduleBackgroundWorkers()
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.e("SimpApplication", "Failed during startup worker/channel initialization", t)
                CrashReporter.record(t, "SimpApplication.backgroundWorkers")
            }
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .allowHardware(false)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .memoryCache {
                coil.memory.MemoryCache.Builder(this)
                    .maxSizePercent(0.18)
                    .build()
            }
            .diskCache {
                coil.disk.DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_image_cache"))
                    .maxSizeBytes(30L * 1024L * 1024L)
                    .build()
            }
            .crossfade(false)
            .build()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN) {
            runCatching { coil.Coil.imageLoader(this).memoryCache?.trimMemory(level) }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        runCatching { coil.Coil.imageLoader(this).memoryCache?.clear() }
    }

    private fun scheduleBackgroundWorkers() {
        // Background Worker Pengingat Iuran Jatuh Tempo
        runCatching { PaymentDueReminderWorker.schedule(this) }

        // Background Worker Pengecekan Absensi Santri Setiap 2 Jam
        runCatching { AutoFillAttendanceWorker.schedulePeriodicEveryTwoHours(this) }

        // Penjadwalan Terkonsolidasi AlarmManager per Waktu Sholat + Fallback WorkManager
        runCatching { PrayerTimeScheduler.ensureScheduled(this) }

        // Sinkronisasi Background Transaksi Offline -> Cloud Firestore (WorkManager NetworkType.CONNECTED)
        runCatching { FirestoreTransactionSyncWorker.schedulePeriodicSafetyNet(this) }
        runCatching { FirestoreTransactionSyncWorker.enqueueImmediateWhenOnline(this, "app_startup_pending_check") }
    }
}
