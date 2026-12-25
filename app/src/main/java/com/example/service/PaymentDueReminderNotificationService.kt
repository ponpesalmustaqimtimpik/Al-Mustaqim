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
import com.example.data.model.Gender
import com.example.data.model.Invoice
import com.example.data.model.InvoiceStatus
import com.example.data.model.Student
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

data class PaymentDueAlertEvent(
    val invoiceId: String,
    val invoiceNumber: String,
    val studentName: String,
    val guardianName: String,
    val title: String,
    val remainingAmount: Long,
    val dueDate: String,
    val urgencyLabel: String,
    val timestamp: String,
    val formattedWhatsAppMessage: String = ""
)

/**
 * Service pengingat otomatis (push notification) untuk pembayaran iuran dan syahriah
 * santri yang mendekati jatuh tempo atau telah lewat jatuh tempo.
 */
class PaymentDueReminderNotificationService {

    companion object {
        const val CHANNEL_ID = "simp_payment_due_reminder_channel"
        const val CHANNEL_NAME = "Pengingat Iuran & Tagihan Santri"
        const val ACTION_OPEN_INVOICE_REMINDER = "com.example.action.OPEN_INVOICE_REMINDER"
        const val EXTRA_INVOICE_ID = "extra_invoice_id"
        const val EXTRA_STUDENT_ID = "extra_student_id"
        private const val PREFS_NAME = "payment_due_notified_prefs"

        val instance: PaymentDueReminderNotificationService by lazy { PaymentDueReminderNotificationService() }
    }

    private val _lastReminderEvent = MutableStateFlow<PaymentDueAlertEvent?>(null)
    val lastReminderEvent: StateFlow<PaymentDueAlertEvent?> = _lastReminderEvent.asStateFlow()

    private val _recentAlertsList = MutableStateFlow<List<PaymentDueAlertEvent>>(emptyList())
    val recentAlertsList: StateFlow<List<PaymentDueAlertEvent>> = _recentAlertsList.asStateFlow()

    // Cache invoice IDs that have already been notified at a specific remaining balance
    // to prevent spamming multiple notifications for the same invoice.
    private val notifiedInvoices = mutableMapOf<String, Long>()
    private val evalLock = Any()

    /**
     * Membuat NotificationChannel Android dengan prioritas tinggi.
     */
    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, importance).apply {
                description = "Notifikasi otomatis pengingat pembayaran syahriah & iuran santri yang mendekati jatuh tempo."
                enableVibration(true)
                setShowBadge(true)
            }
            val notificationManager: NotificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    /**
     * Memeriksa daftar tagihan dan mengirimkan notifikasi sistem untuk tagihan yang
     * belum lunas dan mendekati tanggal jatuh tempo.
     *
     * @param context Android Application Context
     * @param invoices List tagihan yang ada di sistem
     * @param forceNotify Jika true, mengabaikan anti-spam cache (misal dipicu manual oleh Bendahara/Wali)
     * @param user UserProfile opsional (jika null, mengambil dari SimpRepository)
     * @return List event notifikasi yang berhasil dipicu
     */
    fun evaluateAndNotifyDueInvoices(
        context: Context?,
        invoices: List<Invoice>,
        forceNotify: Boolean = false,
        user: UserProfile? = null
    ): List<PaymentDueAlertEvent> = synchronized(evalLock) {
        val currentUser = user ?: SimpRepository.getInstanceOrNull()?.currentUser?.value
        // Cek preferensi pengguna untuk notifikasi tagihan bulanan
        if (currentUser != null && !currentUser.monthlyBillingNotificationEnabled && !forceNotify) {
            return emptyList()
        }

        if (!forceNotify && context != null) {
            if (!NotificationCooldownManager.isAllowed(context, "payment_due_sweep_24h")) {
                return emptyList()
            }
        }

        val triggeredEvents = mutableListOf<PaymentDueAlertEvent>()

        // 1. Filter tagihan yang belum lunas dan mendekati jatuh tempo
        val dueInvoices = invoices.filter { inv ->
            (inv.status == InvoiceStatus.BELUM_LUNAS || inv.status == InvoiceStatus.SEBAGIAN) &&
            inv.remainingBalance > 0L &&
            inv.isApproachingDueDate
        }

        if (dueInvoices.isEmpty()) {
            return emptyList()
        }

        if (context != null) {
            try {
                createNotificationChannel(context)
                // Load cached notified invoices from SharedPreferences to RAM cache
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                prefs.all.forEach { (key, value) ->
                    if (key.startsWith("inv_") && value is Long) {
                        val invId = key.removePrefix("inv_")
                        notifiedInvoices[invId] = value
                    }
                }
            } catch (e: Exception) {
                Log.w("PaymentDueReminder", "Failed initializing notification cache", e)
            }
        }

        val hasNotificationPermission = if (context != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                ActivityCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } catch (e: Exception) {
                Log.w("PaymentDueReminder", "Failed checking POST_NOTIFICATIONS permission", e)
                false
            }
        } else {
            true
        }

        val dateFormat = SimpleDateFormat("HH:mm 'WIB', dd MMM yyyy", Locale.forLanguageTag("id-ID"))
        val nowStr = dateFormat.format(Date())

        for (invoice in dueInvoices) {
            // Anti-spam 24 jam & debounce: maksimal 1 notifikasi otomatis dalam 24 jam
            if (!forceNotify) {
                if (context != null &&
                    !NotificationCooldownManager.isAllowed(context, "payment_due_inv_${invoice.id}")
                ) {
                    continue
                }
                val lastBalance = notifiedInvoices[invoice.id]
                if (lastBalance != null && lastBalance == invoice.remainingBalance) {
                    continue
                }
            }

            val matchedStudent = SimpRepository.getInstanceOrNull()?.students?.value?.firstOrNull {
                it.id == invoice.studentId
            } ?: Student(
                id = invoice.studentId,
                nis = invoice.invoiceNumber,
                nisn = "",
                fullName = invoice.studentName,
                nickName = invoice.studentName.substringBefore(" "),
                gender = Gender.PUTRA,
                birthPlaceDate = "",
                address = "",
                className = "Madrasah Diniyah",
                roomName = "Asrama Pesantren",
                halaqahGroup = "",
                guardianId = "",
                guardianName = invoice.guardianName.ifBlank { "Bapak/Ibu Wali Santri" },
                guardianPhone = "",
                guardianRelation = "Wali",
                entryYear = ""
            )
            val walletBalance = SimpRepository.getInstanceOrNull()
                ?.getStudentBalance(invoice.studentId)
                ?: matchedStudent.pocketMoney
            val rawTemplate = WaMessageTemplateStore.resolveEffectiveTemplate(
                context = context,
                category = WaNotificationCategory.SYAHRIYAH
            )
            val renderedWaMessage = renderWaMessageTemplate(
                template = rawTemplate,
                category = WaNotificationCategory.SYAHRIYAH,
                student = matchedStudent,
                walletBalance = walletBalance,
                unpaidInvoice = invoice,
                topicOrSchedule = "Jatuh Tempo: ${invoice.dueDate} (${invoice.dueUrgencyLabel})",
                additionalNote = "No. Invoice: ${invoice.invoiceNumber}"
            )

            val event = PaymentDueAlertEvent(
                invoiceId = invoice.id,
                invoiceNumber = invoice.invoiceNumber,
                studentName = invoice.studentName,
                guardianName = invoice.guardianName,
                title = invoice.title,
                remainingAmount = invoice.remainingBalance,
                dueDate = invoice.dueDate,
                urgencyLabel = invoice.dueUrgencyLabel,
                timestamp = nowStr,
                formattedWhatsAppMessage = renderedWaMessage
            )

            // Simpan ke cache pencegahan spam RAM & SharedPreferences + Cooldown 24 Jam
            notifiedInvoices[invoice.id] = invoice.remainingBalance
            if (context != null) {
                NotificationCooldownManager.markSent(context, "payment_due_inv_${invoice.id}")
                if (!forceNotify) {
                    NotificationCooldownManager.markSent(context, "payment_due_sweep_24h")
                }
                try {
                    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    prefs.edit().putLong("inv_${invoice.id}", invoice.remainingBalance).apply()
                } catch (e: Exception) {
                    Log.w("PaymentDueReminder", "Failed saving notified invoice balance", e)
                }
            }
            triggeredEvents.add(event)

            if (context != null) {
                try {
                    // Intent membuka aplikasi dan langsung menuju rincian tagihan / pembayaran
                    val openIntent = Intent(context, MainActivity::class.java).apply {
                        action = ACTION_OPEN_INVOICE_REMINDER
                        data = android.net.Uri.parse("niswa://notification/invoice/${android.net.Uri.encode(invoice.id)}")
                        putExtra(EXTRA_INVOICE_ID, invoice.id)
                        putExtra(EXTRA_STUDENT_ID, invoice.studentId)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }

                    val pendingIntent = PendingIntent.getActivity(
                        context,
                        ("invoice_${invoice.id}").hashCode(),
                        openIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )

                    val formattedAmount = SimpRepository.formatRupiah(invoice.remainingBalance)
                    val bigTextContent = WaMessageTemplateStore.toPlainNotificationText(renderedWaMessage)
                        .ifBlank {
                            "Yth. Bapak/Ibu Wali Santri dari ${invoice.studentName},\n" +
                                "Tagihan \"${invoice.title}\" sebesar $formattedAmount ${invoice.dueUrgencyLabel.lowercase()}.\n" +
                                "• Jatuh Tempo: ${invoice.dueDate}\n" +
                                "• No. Invoice: ${invoice.invoiceNumber}"
                        }

                    val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                        .setSmallIcon(android.R.drawable.ic_dialog_alert)
                        .setContentTitle("⚠️ Pengingat Iuran: ${invoice.studentName}")
                        .setContentText("${invoice.dueUrgencyLabel} • ${invoice.title}: $formattedAmount")
                        .setStyle(NotificationCompat.BigTextStyle().bigText(bigTextContent))
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setCategory(NotificationCompat.CATEGORY_REMINDER)
                        .setAutoCancel(true)
                        .setContentIntent(pendingIntent)
                        .addAction(
                            android.R.drawable.ic_menu_send,
                            "💳 Bayar via DANA/QRIS",
                            pendingIntent
                        )

                    if (matchedStudent.guardianPhone.isNotBlank()) {
                        val waUrl = WhatsAppIntentDispatcher.buildWhatsAppUrl(
                            phoneNumber = matchedStudent.guardianPhone,
                            message = renderedWaMessage
                        )
                        val waIntent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(waUrl)).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        val waPendingIntent = PendingIntent.getActivity(
                            context,
                            ("wa_inv_${invoice.id}").hashCode(),
                            waIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        builder.addAction(
                            android.R.drawable.ic_menu_share,
                            "💬 Kirim WA",
                            waPendingIntent
                        )
                    }

                    val notification = builder.build()

                    if (hasNotificationPermission) {
                        NotificationManagerCompat.from(context).notify(
                            invoice.id.hashCode(),
                            notification
                        )
                    }
                } catch (e: Exception) {
                    Log.w("PaymentDueReminder", "Unable to dispatch payment due notification", e)
                }
            }

            if (!forceNotify && context != null) {
                break
            }
        }

        if (triggeredEvents.isNotEmpty()) {
            _lastReminderEvent.value = triggeredEvents.first()
            _recentAlertsList.value = (_recentAlertsList.value + triggeredEvents).takeLast(10)
        }

        return triggeredEvents
    }

    /**
     * Membersihkan riwayat cache pencegah spam untuk keperluan pengujian / reset.
     */
    fun clearNotificationDebounceCache(context: Context? = null) = synchronized(evalLock) {
        notifiedInvoices.clear()
        if (context != null) {
            try {
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
            } catch (e: Exception) {
                Log.w("PaymentDueReminder", "Failed clearing notification debounce cache", e)
            }
        }
    }
}

