package com.example.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.data.model.Student
import com.example.data.model.StudentRfidCard
import com.example.data.model.UserProfile
import com.example.data.repository.SimpRepository
import com.example.ui.components.WaMessageTemplateStore
import com.example.ui.components.WaNotificationCategory
import com.example.ui.components.renderWaMessageTemplate
import com.example.util.WhatsAppIntentDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LowBalanceAlertEvent(
    val studentId: String,
    val studentName: String,
    val studentNis: String,
    val currentBalance: Long,
    val threshold: Long,
    val timestamp: String,
    val formattedWhatsAppMessage: String = ""
)

/**
 * Service latar belakang yang mengelola pemantauan saldo kartu RFID santri
 * dan pengiriman Notifikasi Sistem Android (Push Notification) saat saldo
 * jatuh di bawah batas minimum threshold yang ditentukan wali santri.
 */
class RfidLowBalanceAlertService {

    companion object {
        const val CHANNEL_ID = "simp_rfid_low_balance_channel"
        const val CHANNEL_NAME = "Peringatan Saldo Kartu RFID Santri"
        const val ACTION_TOP_UP_DANA = "com.example.action.TOP_UP_DANA"
        const val EXTRA_STUDENT_ID = "extra_student_id"
        const val EXTRA_STUDENT_NAME = "extra_student_name"
        private const val PREFS_NAME = "rfid_low_balance_notified_prefs"

        val instance: RfidLowBalanceAlertService by lazy { RfidLowBalanceAlertService() }
    }

    private val _lastAlertEvent = MutableStateFlow<LowBalanceAlertEvent?>(null)
    val lastAlertEvent: StateFlow<LowBalanceAlertEvent?> = _lastAlertEvent.asStateFlow()

    // Cache UID santri yang sudah pernah dinotifikasi pada nominal saldo tertentu (mencegah spam berulang)
    private val notifiedBalances = mutableMapOf<String, Long>()

    /**
     * Membuat NotificationChannel Android dengan prioritas tinggi.
     */
    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, importance).apply {
                description = "Notifikasi sistem penting ketika saldo uang saku kartu santri di bawah batas minimum."
                enableVibration(true)
                setShowBadge(true)
            }
            val notificationManager: NotificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    /**
     * Memeriksa kondisi saldo dan mengirimkan notifikasi sistem jika saldo <= threshold.
     */
    fun evaluateAndNotify(
        context: Context?,
        student: Student,
        card: StudentRfidCard,
        currentBalance: Long,
        user: UserProfile? = null
    ): Boolean {
        val currentUser = user ?: SimpRepository.getInstanceOrNull()?.currentUser?.value
        // 1. Cek apakah pengguna/wali mengaktifkan notifikasi saldo menipis
        if (!card.notifyOnLowBalance || (currentUser != null && !currentUser.lowBalanceNotificationEnabled)) {
            return false
        }

        if (context != null) {
            try {
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                prefs.all.forEach { (key, value) ->
                    if (key.startsWith("bal_") && value is Long) {
                        notifiedBalances[key.removePrefix("bal_")] = value
                    }
                }
            } catch (e: Exception) {
                Log.w("RfidLowBalanceAlert", "Failed loading notified balances cache", e)
            }
        }

        // 2. Cek apakah saldo saat ini berada di bawah atau sama dengan threshold
        val threshold = card.minimumBalanceThreshold
        if (currentBalance > threshold) {
            // Saldo masih aman di atas batas, reset cache tracking jika sebelumnya ada
            notifiedBalances.remove(student.id)
            if (context != null) {
                try {
                    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .edit().remove("bal_${student.id}").apply()
                } catch (e: Exception) {
                    Log.w("RfidLowBalanceAlert", "Failed clearing notified balance cache", e)
                }
            }
            return false
        }

        // 3. Pencegahan spam: Maksimal 1 kali notifikasi dalam 24 jam per santri saat dijalankan di perangkat
        if (context != null) {
            if (!NotificationCooldownManager.isAllowed(context, "rfid_low_bal_${student.id}")) {
                return false
            }
        } else {
            val lastNotified = notifiedBalances[student.id]
            if (lastNotified != null && lastNotified == currentBalance) {
                return false
            }
        }

        // Simpan saldo terakhir & timestamp cooldown 24 jam ke RAM dan SharedPreferences
        notifiedBalances[student.id] = currentBalance
        if (context != null) {
            NotificationCooldownManager.markSent(context, "rfid_low_bal_${student.id}")
            try {
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putLong("bal_${student.id}", currentBalance).apply()
            } catch (e: Exception) {
                Log.w("RfidLowBalanceAlert", "Failed persisting notified balance", e)
            }
        }

        // 4. Render pesan WhatsApp dari WaMessageTemplateStore & catat event alert ke StateFlow
        val rawTemplate = WaMessageTemplateStore.resolveEffectiveTemplate(
            context = context,
            category = WaNotificationCategory.UANG_SAKU
        )
        val renderedWaMessage = renderWaMessageTemplate(
            template = rawTemplate,
            category = WaNotificationCategory.UANG_SAKU,
            student = student,
            walletBalance = currentBalance,
            unpaidInvoice = null,
            topicOrSchedule = "Saldo Kartu RFID Menipis (Batas Minimum: ${SimpRepository.formatRupiah(threshold)})",
            additionalNote = "NIS: ${student.nis}"
        )

        val nowStr = SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", Locale.forLanguageTag("id-ID")).format(Date())
        val alertEvent = LowBalanceAlertEvent(
            studentId = student.id,
            studentName = student.fullName,
            studentNis = student.nis,
            currentBalance = currentBalance,
            threshold = threshold,
            timestamp = nowStr,
            formattedWhatsAppMessage = renderedWaMessage
        )
        _lastAlertEvent.value = alertEvent

        // 5. Kirim Notifikasi Sistem Android
        if (context != null) {
            try {
                dispatchSystemPushNotification(context, alertEvent, student.guardianPhone)
            } catch (e: Exception) {
                Log.w("RfidLowBalanceAlert", "Failed dispatching low-balance notification", e)
            }
        }
        return true
    }

    /**
     * Membangun dan menayangkan push notification ke baki notifikasi sistem Android.
     */
    private fun dispatchSystemPushNotification(
        context: Context,
        event: LowBalanceAlertEvent,
        guardianPhone: String = ""
    ) {
        createNotificationChannel(context)

        // Cek izin notifikasi runtime (Android 13+ / API 33)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasPermission = ActivityCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasPermission) {
                // Izin belum diberikan di sistem OS; StateFlow tetap terisi untuk in-app banner/modal
                return
            }
        }

        // PendingIntent untuk membuka aplikasi langsung ke dialog Top Up DANA
        val topUpIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_TOP_UP_DANA
            data = android.net.Uri.parse("niswa://notification/topup/${android.net.Uri.encode(event.studentId)}")
            putExtra(EXTRA_STUDENT_ID, event.studentId)
            putExtra(EXTRA_STUDENT_NAME, event.studentName)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        val topUpPendingIntent = PendingIntent.getActivity(
            context,
            ("topup_${event.studentId}").hashCode(),
            topUpIntent,
            pendingFlags
        )

        val balanceStr = SimpRepository.formatRupiah(event.currentBalance)
        val thresholdStr = SimpRepository.formatRupiah(event.threshold)

        val bigText = WaMessageTemplateStore.toPlainNotificationText(event.formattedWhatsAppMessage)
            .ifBlank {
                "Saldo dompet uang saku ${event.studentName} (NIS: ${event.studentNis}) tersisa $balanceStr.\n\n" +
                    "Batas peringatan yang Anda tentukan: $thresholdStr."
            }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("⚠️ Saldo Santri Menipis!")
            .setContentText("Saldo ${event.studentName} tersisa $balanceStr (di bawah batas $thresholdStr).")
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(topUpPendingIntent)
            .addAction(
                android.R.drawable.ic_input_add,
                "💳 Setor via DANA",
                topUpPendingIntent
            )

        if (guardianPhone.isNotBlank()) {
            val waUrl = WhatsAppIntentDispatcher.buildWhatsAppUrl(
                phoneNumber = guardianPhone,
                message = event.formattedWhatsAppMessage
            )
            val waIntent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(waUrl)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val waPendingIntent = PendingIntent.getActivity(
                context,
                ("wa_bal_${event.studentId}").hashCode(),
                waIntent,
                pendingFlags
            )
            builder.addAction(
                android.R.drawable.ic_menu_share,
                "💬 Kirim WA",
                waPendingIntent
            )
        }

        val notification = builder.build()

        try {
            val notificationId = 1000 + (event.studentId.hashCode() % 1000)
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (e: SecurityException) {
            // Ditangani secara aman jika ada pembatasan OS
        }
    }

    fun clearAlertEvent(context: Context? = null) {
        _lastAlertEvent.value = null
        notifiedBalances.clear()
        if (context != null) {
            try {
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
            } catch (e: Exception) {
                Log.w("RfidLowBalanceAlert", "Failed clearing alert cache", e)
            }
        }
    }
}

