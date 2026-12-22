package com.example.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.data.model.AutoFillAttendanceSummaryEvent
import com.example.data.model.UserProfile
import com.example.data.repository.SimpRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Service pengirim notifikasi ringkasan otomatis (System Push Notification & In-App)
 * kepada pengurus terkait saat WorkManager mengisi otomatis absensi kegiatan yang
 * melewati batas waktu 2 jam tanpa diabsen pengurus.
 */
class AutoFillAttendanceNotificationService {

    companion object {
        const val CHANNEL_ID = "niswa_autofill_attendance_channel"
        const val CHANNEL_NAME = "Auto-Fill Presensi & Ringkasan Pengurus"
        const val ACTION_OPEN_AUTOFILL_ATTENDANCE_SUMMARY = "com.example.action.OPEN_AUTOFILL_ATTENDANCE_SUMMARY"
        const val EXTRA_SUMMARY_ID = "extra_autofill_summary_id"
        private const val PREFS_NAME = "autofill_attendance_notified_prefs"

        val instance: AutoFillAttendanceNotificationService by lazy {
            AutoFillAttendanceNotificationService()
        }
    }

    private val _lastSummaryEvent = MutableStateFlow<AutoFillAttendanceSummaryEvent?>(null)
    val lastSummaryEvent: StateFlow<AutoFillAttendanceSummaryEvent?> = _lastSummaryEvent.asStateFlow()

    private val _recentSummaryEvents = MutableStateFlow<List<AutoFillAttendanceSummaryEvent>>(emptyList())
    val recentSummaryEvents: StateFlow<List<AutoFillAttendanceSummaryEvent>> = _recentSummaryEvents.asStateFlow()

    /**
     * Membuat NotificationChannel Android dengan prioritas tinggi untuk Pengurus Pesantren.
     */
    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, importance).apply {
                description = "Notifikasi ringkasan otomatis kepada pengurus saat kegiatan pesantren diisi otomatis oleh WorkManager setelah 2 jam."
                enableVibration(true)
                setShowBadge(true)
            }
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    /**
     * Mengirimkan push notification ringkasan kepada pengurus terkait serta menyimpan
     * event ke dalam riwayat ringkasan aplikasi.
     */
    fun sendAutoFillSummaryNotification(
        context: Context?,
        summaryEvent: AutoFillAttendanceSummaryEvent,
        user: UserProfile? = null
    ) {
        val currentUser = user ?: SimpRepository.getInstanceOrNull()?.currentUser?.value
        if (currentUser != null && !currentUser.dailyAttendanceNotificationEnabled) {
            return
        }

        _lastSummaryEvent.value = summaryEvent
        _recentSummaryEvents.value = (listOf(summaryEvent) + _recentSummaryEvents.value)
            .distinctBy { it.id }
            .take(15)

        if (context == null) return

        if (!NotificationCooldownManager.isAllowed(context, "autofill_summary_24h")) {
            return
        }

        val summaryKey = "summary_${summaryEvent.id}"
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(summaryKey, false)) {
            return
        }
        NotificationCooldownManager.markSent(context, "autofill_summary_24h")
        prefs.edit().putBoolean(summaryKey, true).apply()

        try {
            createNotificationChannel(context)
        } catch (_: Throwable) {
        }

        val hasNotificationPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                ActivityCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } catch (_: Throwable) {
                false
            }
        } else {
            true
        }

        if (!hasNotificationPermission) return

        try {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_OPEN_AUTOFILL_ATTENDANCE_SUMMARY
                data = android.net.Uri.parse("niswa://notification/autofill/${android.net.Uri.encode(summaryEvent.id)}")
                putExtra(EXTRA_SUMMARY_ID, summaryEvent.id)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }

            val pendingIntentFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

            val pendingIntent = PendingIntent.getActivity(
                context,
                ("autofill_${summaryEvent.id}").hashCode(),
                openIntent,
                pendingIntentFlags
            )

            val activitiesBulletList = summaryEvent.filledActivities
                .take(6)
                .joinToString("\n") { "• $it" } +
                if (summaryEvent.filledActivities.size > 6) {
                    "\n• ...dan ${summaryEvent.filledActivities.size - 6} kegiatan lainnya"
                } else ""

            val officersText = summaryEvent.targetOfficers.joinToString(", ")

            val statusBreakdown = buildString {
                append("${summaryEvent.hadirCountPerSession} Hadir")
                if (summaryEvent.sakitCountPerSession > 0) {
                    append(", ${summaryEvent.sakitCountPerSession} Sakit (UKS)")
                }
                if (summaryEvent.izinCountPerSession > 0) {
                    append(", ${summaryEvent.izinCountPerSession} Izin")
                }
            }

            val bigTextContent = buildString {
                append("Yth. $officersText,\n")
                append("WorkManager mendeteksi ${summaryEvent.filledActivities.size} kegiatan belum diabsen > 2 jam dan telah mengisi otomatis presensi (${summaryEvent.totalStudentsPerSession} santri/sesi: $statusBreakdown):\n")
                append(activitiesBulletList)
                append("\n\nKetuk untuk meninjau atau memperbarui presensi manual di aplikasi NISWA.")
            }

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle("⚡ Ringkasan Auto-Fill Absensi (${summaryEvent.filledActivities.size} Kegiatan)")
                .setContentText("Kepada: $officersText • $statusBreakdown")
                .setStyle(NotificationCompat.BigTextStyle().bigText(bigTextContent))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .addAction(
                    android.R.drawable.ic_menu_edit,
                    "📋 Buka Presensi Pengurus",
                    pendingIntent
                )
                .build()

            NotificationManagerCompat.from(context).notify(
                summaryEvent.id.hashCode(),
                notification
            )
        } catch (_: Throwable) {
            // Ignored in unit testing or when system notification manager is unavailable
        }
    }

    /**
     * Mengirimkan push notification pengingat darurat kepada pengurus piket pesantren
     * apabila terdapat sesi kegiatan yang telah melewati batas 2 jam tanpa diabsen.
     */
    fun sendEmergencyAttendanceReminderNotification(
        context: Context?,
        overdueActivities: List<String>,
        triggerSource: String = "Pemeriksaan 2 Jam",
        user: UserProfile? = null
    ) {
        val currentUser = user ?: SimpRepository.getInstanceOrNull()?.currentUser?.value
        if (currentUser != null && !currentUser.dailyAttendanceNotificationEnabled) {
            return
        }

        if (context == null || overdueActivities.isEmpty()) return

        if (!NotificationCooldownManager.isAllowed(context, "autofill_emergency_24h")) {
            return
        }

        val todayStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())
        val activitiesHash = overdueActivities.sorted().joinToString(",").hashCode()
        val key = "emerg_${todayStr}_$activitiesHash"
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        if (prefs.getBoolean(key, false)) {
            return
        }
        NotificationCooldownManager.markSent(context, "autofill_emergency_24h")
        prefs.edit().putBoolean(key, true).apply()

        try {
            createNotificationChannel(context)
        } catch (_: Throwable) {
        }

        val hasNotificationPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                ActivityCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } catch (_: Throwable) {
                false
            }
        } else {
            true
        }

        if (!hasNotificationPermission) return

        try {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_OPEN_AUTOFILL_ATTENDANCE_SUMMARY
                data = android.net.Uri.parse("niswa://notification/autofill/emergency")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }

            val pendingIntentFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

            val pendingIntent = PendingIntent.getActivity(
                context,
                991122,
                openIntent,
                pendingIntentFlags
            )

            val activitiesBulletList = overdueActivities
                .take(6)
                .joinToString("\n") { "• $it" } +
                if (overdueActivities.size > 6) {
                    "\n• ...dan ${overdueActivities.size - 6} kegiatan lainnya"
                } else ""

            val bigTextContent = buildString {
                append("⚠️ Peringatan Darurat untuk Pengurus Piket Pesantren!\n")
                append(activitiesBulletList)
            }

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle("⚠️ Peringatan Piket: ${overdueActivities.size} Sesi Belum Diabsen (>2 Jam)")
                .setContentText("Kepada Pengurus Piket: ${overdueActivities.firstOrNull() ?: ""} belum diselesaikan.")
                .setStyle(NotificationCompat.BigTextStyle().bigText(bigTextContent))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setColor(0xFFFF5722.toInt())
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .addAction(
                    android.R.drawable.ic_menu_edit,
                    "📝 Input Presensi Sekarang",
                    pendingIntent
                )
                .build()

            NotificationManagerCompat.from(context).notify(
                991122,
                notification
            )
        } catch (_: Throwable) {
            // Ignored in unit testing or when system notification manager is unavailable
        }
    }
}

