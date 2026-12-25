package com.example.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.data.model.Gender
import com.example.data.model.LeaveDeadlineEvaluation
import com.example.data.model.LeaveRequest
import com.example.data.model.LeaveReturnStatus
import com.example.data.model.LeaveStatus
import com.example.data.model.Student
import com.example.data.model.UserProfile
import com.example.data.repository.SimpRepository
import com.example.ui.components.WaMessageTemplateStore
import com.example.ui.components.WaNotificationCategory
import com.example.ui.components.renderWaMessageTemplate
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Mengirimkan notifikasi sistem Android untuk:
 * 1. Pengajuan surat izin baru (khusus Pengurus, Admin, Super Admin).
 * 2. Pengingat otomatis 2 jam sebelum batas waktu izin berakhir.
 * 3. Peringatan merah Overstay apabila santri terlambat kembali melewati batas izin.
 */
class LeaveRequestNotificationService {

    companion object {
        const val CHANNEL_ID = "niswa_leave_request_channel"
        const val CHANNEL_NAME = "Pengajuan & Batas Waktu Izin Santri"
        const val ACTION_OPEN_LEAVE_REQUESTS = "com.example.action.OPEN_LEAVE_REQUESTS"
        const val EXTRA_LEAVE_REQUEST_ID = "extra_leave_request_id"
        const val TWO_HOURS_MILLIS = 2L * 60L * 60L * 1000L
        const val DEFAULT_OVERSTAY_TOLERANCE_MINUTES = 30
        private const val PREFS_NAME = "leave_request_notified_prefs"
        private val WIB_TIME_ZONE: TimeZone = TimeZone.getTimeZone("Asia/Jakarta")
        private val ID_LOCALE: Locale = Locale.forLanguageTag("id-ID")

        val instance: LeaveRequestNotificationService by lazy { LeaveRequestNotificationService() }

        /**
         * Mem-parsing batas akhir kepulangan dari [LeaveRequest.returnDeadlineMillis] atau [LeaveRequest.endDate].
         * Jika hanya tanggal yang tersedia, batas kepulangan standar adalah pukul 17:00 WIB pada tanggal kembali.
         */
        fun resolveReturnDeadlineMillis(request: LeaveRequest): Long {
            if (request.returnDeadlineMillis > 0L) return request.returnDeadlineMillis
            val cleaned = request.endDate.trim()
            if (cleaned.isEmpty()) return 0L

            val candidate = cleaned
                .substringAfter(", ", cleaned)
                .replace("WIB", "", ignoreCase = true)
                .trim()

            val formatsWithTime = listOf(
                SimpleDateFormat("dd MMM yyyy HH:mm", ID_LOCALE),
                SimpleDateFormat("dd MMM yyyy, HH:mm", ID_LOCALE),
                SimpleDateFormat("dd MMMM yyyy HH:mm", ID_LOCALE),
                SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US),
                SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
            )
            for (fmt in formatsWithTime) {
                fmt.timeZone = WIB_TIME_ZONE
                fmt.isLenient = false
                val parsed = runCatching { fmt.parse(candidate) }.getOrNull()
                if (parsed != null) return parsed.time
            }

            val dateOnlyFormats = listOf(
                SimpleDateFormat("dd MMM yyyy", ID_LOCALE),
                SimpleDateFormat("dd MMMM yyyy", ID_LOCALE),
                SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH),
                SimpleDateFormat("dd MMMM yyyy", Locale.ENGLISH),
                SimpleDateFormat("dd/MM/yyyy", Locale.US),
                SimpleDateFormat("yyyy-MM-dd", Locale.US)
            )
            for (fmt in dateOnlyFormats) {
                fmt.timeZone = WIB_TIME_ZONE
                fmt.isLenient = false
                val parsed = runCatching { fmt.parse(candidate) }.getOrNull()
                if (parsed != null) {
                    return Calendar.getInstance(WIB_TIME_ZONE).apply {
                        time = parsed
                        set(Calendar.HOUR_OF_DAY, 17)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }.timeInMillis
                }
            }
            return 0L
        }

        /**
         * Mengevaluasi status kepulangan izin santri secara deterministik:
         * - RETURNED jika sudah dikonfirmasi kembali ke pondok
         * - OVERSTAY jika waktu sekarang melewati deadline
         * - REMINDER_2_HOURS jika sisa waktu <= 2 jam sebelum batas izin habis
         * - ON_TIME_SCHEDULED jika masih dalam masa izin aman
         */
        fun evaluateLeaveReturnStatus(
            request: LeaveRequest,
            nowMillis: Long = System.currentTimeMillis(),
            toleranceMinutes: Int = DEFAULT_OVERSTAY_TOLERANCE_MINUTES
        ): LeaveDeadlineEvaluation {
            val deadline = resolveReturnDeadlineMillis(request)
            if (request.returnedAtMillis != null && request.returnedAtMillis > 0L) {
                return LeaveDeadlineEvaluation(
                    request = request,
                    returnStatus = LeaveReturnStatus.RETURNED,
                    deadlineMillis = deadline
                )
            }
            if (request.status != LeaveStatus.APPROVED || deadline <= 0L) {
                return LeaveDeadlineEvaluation(
                    request = request,
                    returnStatus = LeaveReturnStatus.ON_TIME_SCHEDULED,
                    deadlineMillis = deadline
                )
            }

            val diff = deadline - nowMillis
            return when {
                diff < 0L -> {
                    val overdueMinutes = ((-diff) / 60_000L).coerceAtLeast(1L)
                    LeaveDeadlineEvaluation(
                        request = request,
                        returnStatus = LeaveReturnStatus.OVERSTAY,
                        deadlineMillis = deadline,
                        remainingMinutes = 0L,
                        overdueMinutes = overdueMinutes,
                        exceedsTolerance = overdueMinutes >= toleranceMinutes.coerceAtLeast(0)
                    )
                }
                diff <= TWO_HOURS_MILLIS -> {
                    val remainingMinutes = (diff / 60_000L).coerceAtLeast(1L)
                    LeaveDeadlineEvaluation(
                        request = request,
                        returnStatus = LeaveReturnStatus.REMINDER_2_HOURS,
                        deadlineMillis = deadline,
                        remainingMinutes = remainingMinutes,
                        overdueMinutes = 0L,
                        exceedsTolerance = false
                    )
                }
                else -> {
                    LeaveDeadlineEvaluation(
                        request = request,
                        returnStatus = LeaveReturnStatus.ON_TIME_SCHEDULED,
                        deadlineMillis = deadline,
                        remainingMinutes = diff / 60_000L,
                        overdueMinutes = 0L,
                        exceedsTolerance = false
                    )
                }
            }
        }

        fun formatDurationBadge(minutes: Long): String {
            val safe = minutes.coerceAtLeast(1L)
            val days = safe / (60L * 24L)
            val hours = (safe % (60L * 24L)) / 60L
            val remMin = safe % 60L
            return when {
                days > 0L && hours > 0L -> "${days}h ${hours}j"
                days > 0L -> "$days hari"
                hours > 0L && remMin > 0L -> "${hours}j ${remMin}m"
                hours > 0L -> "$hours jam"
                else -> "$remMin menit"
            }
        }
    }

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifikasi pengajuan surat izin, pengingat 2 jam batas izin, dan peringatan Overstay santri."
                enableVibration(true)
                setShowBadge(true)
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.createNotificationChannel(channel)
        }
    }

    private fun hasPostNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return runCatching {
            ActivityCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
    }

    private fun buildOpenLeavePendingIntent(context: Context, requestId: String, tagPrefix: String): PendingIntent {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_LEAVE_REQUESTS
            data = Uri.parse("niswa://notification/$tagPrefix/${Uri.encode(requestId)}")
            putExtra(EXTRA_LEAVE_REQUEST_ID, requestId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getActivity(
            context,
            ("${tagPrefix}_$requestId").hashCode(),
            openIntent,
            pendingFlags
        )
    }

    fun notifyNewLeaveRequest(
        context: Context?,
        request: LeaveRequest,
        user: UserProfile? = null
    ) {
        if (context == null) return
        if (request.status != LeaveStatus.PENDING) return
        val activeUser = user ?: SimpRepository.getInstanceOrNull()?.currentUser?.value
        if (activeUser != null) {
            if (!activeUser.role.canReceiveLeaveRequests) return
            if (!activeUser.dailyAttendanceNotificationEnabled) return
        }

        if (!NotificationCooldownManager.isAllowed(context, "leave_req_notif_24h")) return

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val prefKey = "leave_${request.id}"
        if (prefs.getBoolean(prefKey, false)) return
        NotificationCooldownManager.markSent(context, "leave_req_notif_24h")
        prefs.edit().putBoolean(prefKey, true).apply()

        runCatching { createNotificationChannel(context) }
        if (!hasPostNotificationPermission(context)) return

        runCatching {
            val pendingIntent = buildOpenLeavePendingIntent(context, request.id, "leave")

            val matchedStudent = SimpRepository.getInstanceOrNull()?.students?.value?.firstOrNull {
                it.id == request.studentId
            } ?: Student(
                id = request.studentId,
                nis = request.studentId,
                nisn = "",
                fullName = request.studentName,
                nickName = request.studentName.substringBefore(" "),
                gender = Gender.PUTRA,
                birthPlaceDate = "",
                address = "",
                className = "Madrasah Diniyah",
                roomName = "Asrama Pesantren",
                halaqahGroup = "",
                guardianId = "",
                guardianName = "Bapak/Ibu Wali Santri",
                guardianPhone = "",
                guardianRelation = "Wali",
                entryYear = ""
            )
            val walletBalance = SimpRepository.getInstanceOrNull()
                ?.getStudentBalance(request.studentId)
                ?: matchedStudent.pocketMoney
            val rawTemplate = WaMessageTemplateStore.resolveEffectiveTemplate(
                context = context,
                category = WaNotificationCategory.IZIN_PULANG
            )
            val renderedWaMessage = renderWaMessageTemplate(
                template = rawTemplate,
                category = WaNotificationCategory.IZIN_PULANG,
                student = matchedStudent,
                walletBalance = walletBalance,
                unpaidInvoice = null,
                topicOrSchedule = "${request.leaveType} ke ${request.destination} (${request.startDate} s.d ${request.endDate})",
                additionalNote = request.reason.takeIf { it.isNotBlank() }?.let { "Alasan: $it" }.orEmpty()
            )
            val bigTextContent = WaMessageTemplateStore.toPlainNotificationText(renderedWaMessage)
                .ifBlank {
                    "${request.studentName} mengajukan ${request.leaveType} ke ${request.destination} (${request.startDate} s.d ${request.endDate}). Ketuk untuk memverifikasi."
                }

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Pengajuan Izin: ${request.studentName}")
                .setContentText("${request.leaveType} • ${request.destination} (${request.startDate} - ${request.endDate})")
                .setStyle(NotificationCompat.BigTextStyle().bigText(bigTextContent))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .addAction(
                    android.R.drawable.ic_menu_view,
                    "Verifikasi Izin",
                    pendingIntent
                )
                .build()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ActivityCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return@runCatching
            }
            try {
                NotificationManagerCompat.from(context).notify(
                    ("leave_${request.id}").hashCode(),
                    notification
                )
            } catch (_: SecurityException) {
                // Permission may have been revoked between check and notify.
            }
        }
    }

    /**
     * Mengevaluasi seluruh izin aktif (APPROVED & belum kembali):
     * - Mengirim pengingat otomatis 2 jam sebelum batas waktu izin habis.
     * - Mengirim peringatan merah (Overstay) jika santri terlambat kembali, serta memicu
     *   [onOverstayDetected] jika keterlambatan melampaui batas toleransi.
     */
    fun evaluateAndNotifyLeaveDeadlineReminders(
        context: Context?,
        requests: List<LeaveRequest>,
        user: UserProfile? = null,
        nowMillis: Long = System.currentTimeMillis(),
        toleranceMinutes: Int = DEFAULT_OVERSTAY_TOLERANCE_MINUTES,
        onOverstayDetected: ((LeaveRequest, Long) -> Unit)? = null
    ): List<LeaveDeadlineEvaluation> {
        val evaluations = requests.map { req ->
            evaluateLeaveReturnStatus(
                request = req,
                nowMillis = nowMillis,
                toleranceMinutes = toleranceMinutes
            )
        }

        val activeUser = user ?: SimpRepository.getInstanceOrNull()?.currentUser?.value
        val canReceiveAlerts = activeUser == null ||
            activeUser.role.canReceiveLeaveRequests ||
            activeUser.linkedStudentId != null

        val prefs = context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (context != null) {
            runCatching { createNotificationChannel(context) }
        }
        val canPostSystemNotif = context != null && canReceiveAlerts && hasPostNotificationPermission(context)

        evaluations.forEach { eval ->
            val req = eval.request
            val isUserConcerned = activeUser == null ||
                activeUser.role.canReceiveLeaveRequests ||
                activeUser.linkedStudentId == req.studentId

            if (!isUserConcerned) return@forEach

            when (eval.returnStatus) {
                LeaveReturnStatus.REMINDER_2_HOURS -> {
                    val prefKey = "leave_2h_${req.id}"
                    if (canPostSystemNotif && prefs != null && !prefs.getBoolean(prefKey, false)) {
                        prefs.edit().putBoolean(prefKey, true).apply()
                        val remainingLabel = formatDurationBadge(eval.remainingMinutes)
                        runCatching {
                            val pendingIntent = buildOpenLeavePendingIntent(context!!, req.id, "leave_2h")
                            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                                .setSmallIcon(android.R.drawable.ic_dialog_info)
                                .setContentTitle("Pengingat Batas Izin (< 2 Jam): ${req.studentName}")
                                .setContentText("Sisa waktu izin $remainingLabel (${req.leaveType} • Batas ${req.endDate}).")
                                .setStyle(
                                    NotificationCompat.BigTextStyle().bigText(
                                        "Batas waktu ${req.leaveType} ananda ${req.studentName} ke ${req.destination} " +
                                            "akan berakhir dalam $remainingLabel (Batas kembali: ${req.endDate}). " +
                                            "Mohon bersiap kembali ke pondok tepat waktu agar terhindar dari status Overstay."
                                    )
                                )
                                .setPriority(NotificationCompat.PRIORITY_HIGH)
                                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                                .setAutoCancel(true)
                                .setContentIntent(pendingIntent)
                                .build()
                            NotificationManagerCompat.from(context).notify(
                                ("leave_2h_${req.id}").hashCode(),
                                notification
                            )
                        }
                    }
                }
                LeaveReturnStatus.OVERSTAY -> {
                    val prefKey = "leave_overstay_${req.id}"
                    if (canPostSystemNotif && prefs != null && !prefs.getBoolean(prefKey, false)) {
                        prefs.edit().putBoolean(prefKey, true).apply()
                        val overdueLabel = formatDurationBadge(eval.overdueMinutes)
                        runCatching {
                            val pendingIntent = buildOpenLeavePendingIntent(context!!, req.id, "leave_overstay")
                            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                                .setContentTitle("PERINGATAN OVERSTAY IZIN: ${req.studentName}")
                                .setContentText("Terlambat kembali $overdueLabel dari batas ${req.endDate}.")
                                .setStyle(
                                    NotificationCompat.BigTextStyle().bigText(
                                        "PERINGATAN MERAH (OVERSTAY): Ananda ${req.studentName} terlambat kembali " +
                                            "$overdueLabel dari batas ${req.leaveType} (${req.endDate}). " +
                                            "Pengurus dapat menandai kepulangan atau mencatat otomatis ke buku Takziran Kedisiplinan."
                                    )
                                )
                                .setPriority(NotificationCompat.PRIORITY_HIGH)
                                .setCategory(NotificationCompat.CATEGORY_ALARM)
                                .setAutoCancel(true)
                                .setContentIntent(pendingIntent)
                                .build()
                            NotificationManagerCompat.from(context).notify(
                                ("leave_overstay_${req.id}").hashCode(),
                                notification
                            )
                        }
                    }
                    if (eval.exceedsTolerance && !req.isOverstayRecordedToTakziran) {
                        onOverstayDetected?.invoke(req, eval.overdueMinutes)
                    }
                }
                else -> Unit
            }
        }
        return evaluations
    }
}
