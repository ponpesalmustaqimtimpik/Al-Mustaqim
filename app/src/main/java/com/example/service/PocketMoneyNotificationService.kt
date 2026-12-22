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
import android.util.Log
import androidx.annotation.Keep
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import com.example.MainActivity
import com.example.R
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.SimpRepository
import com.example.util.AttendanceTimeWindowHelper
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

@Keep
enum class PocketMoneyNotificationType(
    val code: String,
    val badgeLabel: String
) {
    WEEKLY_DISBURSEMENT(
        code = "WEEKLY_DISBURSEMENT",
        badgeLabel = "Jatah Mingguan"
    ),
    DAILY_LIMIT_UPDATED(
        code = "DAILY_LIMIT_UPDATED",
        badgeLabel = "Limit Jajan"
    );

    companion object {
        fun fromCode(raw: String?): PocketMoneyNotificationType =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: WEEKLY_DISBURSEMENT
    }
}

@Keep
@IgnoreExtraProperties
data class PocketMoneyNotification(
    val id: String = "",
    val studentId: String = "",
    val nis: String = "",
    val studentName: String = "",
    val eventType: String = PocketMoneyNotificationType.WEEKLY_DISBURSEMENT.code,
    val title: String = "",
    val message: String = "",
    val scheduleLabel: String = "Malam Senin Rp 20.000 & Hari Jumat Rp 15.000",
    val amount: Long = 0L,
    val weeklyLimit: Long = 35_000L,
    val weeklyLimitStatusLabel: String = "Standar Pondok (Rp 35.000/minggu)",
    val dailyLimit: Long = 15_000L,
    val currentBalance: Long = 0L,
    val recordedBy: String = "",
    val recordedByRole: String = "",
    val date: String = "",
    val timestamp: String = "",
    val isRead: Boolean = false,
    val recordedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Layanan real-time pemberitahuan pembatasan jajan harian & penyaluran rutin mingguan
 * untuk Wali Santri, Pengurus, Bendahara, dan Admin dengan penyimpanan Cloud Firestore bersama
 * pada `pesantren_data/al_mustaqim/pocket_money_notifications` serta push notification lokal.
 */
class PocketMoneyNotificationService {

    companion object {
        const val ROOT_COLLECTION = "pesantren_data"
        const val INSTITUTION_DOC_ID = "al_mustaqim"
        const val SUBCOLLECTION_NAME = "pocket_money_notifications"
        const val CLOUD_COLLECTION_PATH = "pesantren_data/al_mustaqim/pocket_money_notifications"

        const val CHANNEL_ID = "niswa_pocket_money_policy_channel"
        const val CHANNEL_NAME = "Info Jatah Mingguan & Limit Jajan"
        const val ACTION_OPEN_POCKET_MONEY_NOTIF = "com.example.action.OPEN_POCKET_MONEY_NOTIF"
        const val EXTRA_STUDENT_ID = "extra_pm_notif_student_id"
        const val EXTRA_NOTIFICATION_ID = "extra_pm_notif_id"

        private const val PREFS_NAME = "pocket_money_policy_notif_prefs"
        private const val KEY_CACHED_NOTIFS_JSON = "cached_pm_notifs_json"
        private const val KEY_READ_IDS = "locally_read_pm_notif_ids"
        private const val KEY_PUSHED_SIG_PREFIX = "pushed_pm_sig_"
        private const val MAX_RETAINED_NOTIFICATIONS = 250
        const val READ_RETENTION_DAYS = 45L
        const val READ_RETENTION_MILLIS = READ_RETENTION_DAYS * 24L * 60L * 60L * 1000L

        val instance: PocketMoneyNotificationService by lazy {
            PocketMoneyNotificationService()
        }

        fun collectionRef(db: FirebaseFirestore): CollectionReference =
            db.collection(ROOT_COLLECTION)
                .document(INSTITUTION_DOC_ID)
                .collection(SUBCOLLECTION_NAME)
    }

    private val _notifications = MutableStateFlow<List<PocketMoneyNotification>>(emptyList())
    val notifications: StateFlow<List<PocketMoneyNotification>> = _notifications.asStateFlow()

    private val lastDispatchedSignatures = mutableMapOf<String, String>()
    private val locallyReadIds = mutableSetOf<String>()
    private var prefsInitialized = false

    fun loadPreferences(context: Context?) {
        if (context == null) return
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            locallyReadIds.clear()
            locallyReadIds.addAll(prefs.getStringSet(KEY_READ_IDS, emptySet()) ?: emptySet())
            val rawJson = prefs.getString(KEY_CACHED_NOTIFS_JSON, null)
            if (!rawJson.isNullOrBlank() && _notifications.value.isEmpty()) {
                val cached = parseNotificationsJson(rawJson).map { item ->
                    if (item.id in locallyReadIds) item.copy(isRead = true) else item
                }
                _notifications.value = cached.sortedByDescending { it.recordedAtMillis }
            }
        }
    }

    fun filterForRole(
        items: List<PocketMoneyNotification>,
        user: UserProfile
    ): List<PocketMoneyNotification> {
        val scoped = if (user.role == UserRole.GUARDIAN || user.role == UserRole.STUDENT) {
            val linkedId = user.linkedStudentId?.trim().orEmpty()
            if (linkedId.isBlank()) emptyList()
            else items.filter { it.studentId == linkedId }
        } else {
            items
        }
        return scoped.sortedByDescending { it.recordedAtMillis }
    }

    fun buildDeterministicNotificationId(
        eventType: PocketMoneyNotificationType,
        studentId: String,
        cycleOrKey: String
    ): String {
        val cleanType = eventType.code.lowercase(Locale.ROOT)
        val cleanKey = cycleOrKey.trim().lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { System.currentTimeMillis().toString() }
        val cleanStudent = studentId.trim().ifBlank { "santri" }
        return "pmnotif_${cleanType}_${cleanKey}_${cleanStudent}"
    }

    fun recordWeeklyDisbursementNotification(
        context: Context?,
        studentId: String,
        nis: String,
        studentName: String,
        scheduleLabel: String,
        amount: Long,
        dailyLimit: Long,
        currentBalance: Long,
        cycleKey: String,
        recordedBy: String,
        recordedByRole: String = "Pengurus Keuangan",
        weeklyLimit: Long = 35_000L,
        weeklyLimitStatusLabel: String = if (weeklyLimit == 35_000L) "Standar Pondok (Rp 35.000/minggu)" else "Pembatasan Khusus Permintaan Wali",
        currentUser: UserProfile? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): PocketMoneyNotification? {
        if (studentId.isBlank()) return null
        val timeText = AttendanceTimeWindowHelper.formatCurrentWibTime()
        val dateText = AttendanceTimeWindowHelper.formatDateShort()
        val id = buildDeterministicNotificationId(
            eventType = PocketMoneyNotificationType.WEEKLY_DISBURSEMENT,
            studentId = studentId,
            cycleOrKey = cycleKey
        )
        val title = "Penyaluran Rutin: $scheduleLabel (${SimpRepository.formatRupiah(amount)})"
        val message = "Ananda $studentName (NIS: ${nis.ifBlank { "-" }}) menerima penyaluran $scheduleLabel sebesar ${SimpRepository.formatRupiah(amount)}. " +
            "Jadwal rutin: Malam Senin Rp 20.000 & Hari Jumat Rp 15.000 • Limit mingguan: ${SimpRepository.formatRupiah(weeklyLimit)}/minggu ($weeklyLimitStatusLabel) • " +
            "Limit harian: ${SimpRepository.formatRupiah(dailyLimit)}/hari • Sisa saldo: ${SimpRepository.formatRupiah(currentBalance)}."

        val notif = PocketMoneyNotification(
            id = id,
            studentId = studentId,
            nis = nis.ifBlank { "-" },
            studentName = studentName.ifBlank { "Santri" },
            eventType = PocketMoneyNotificationType.WEEKLY_DISBURSEMENT.code,
            title = title,
            message = message,
            scheduleLabel = scheduleLabel,
            amount = amount,
            weeklyLimit = weeklyLimit,
            weeklyLimitStatusLabel = weeklyLimitStatusLabel,
            dailyLimit = dailyLimit,
            currentBalance = currentBalance,
            recordedBy = recordedBy.ifBlank { currentUser?.name ?: "Pengurus Keuangan Santri" },
            recordedByRole = recordedByRole.ifBlank { currentUser?.role?.title ?: "Pengurus" },
            date = dateText,
            timestamp = timeText,
            isRead = false,
            recordedAtMillis = nowMillis
        )
        recordNotifications(context, listOf(notif), currentUser)
        return notif
    }

    fun recordDailyLimitUpdatedNotifications(
        context: Context?,
        entries: List<PocketMoneyNotification>,
        currentUser: UserProfile? = null
    ): List<PocketMoneyNotification> {
        if (entries.isEmpty()) return emptyList()
        return recordNotifications(context, entries, currentUser)
    }

    fun buildDailyLimitUpdatedNotification(
        studentId: String,
        nis: String,
        studentName: String,
        dailyLimit: Long,
        currentBalance: Long,
        mondayAmount: Long = 20_000L,
        fridayAmount: Long = 15_000L,
        weeklyLimit: Long = 35_000L,
        weeklyLimitStatusLabel: String = if (weeklyLimit == 35_000L) "Standar Pondok (Rp 35.000/minggu)" else "Pembatasan Khusus Permintaan Wali",
        recordedBy: String,
        recordedByRole: String = "Pengurus Keuangan",
        nowMillis: Long = System.currentTimeMillis()
    ): PocketMoneyNotification {
        val timeText = AttendanceTimeWindowHelper.formatCurrentWibTime()
        val dateText = AttendanceTimeWindowHelper.formatDateShort()
        val scheduleLabel = "Malam Senin ${SimpRepository.formatRupiah(mondayAmount)} & Hari Jumat ${SimpRepository.formatRupiah(fridayAmount)}"
        val id = buildDeterministicNotificationId(
            eventType = PocketMoneyNotificationType.DAILY_LIMIT_UPDATED,
            studentId = studentId,
            cycleOrKey = "${dateText}_w${weeklyLimit}_d${dailyLimit}"
        )
        val title = "Batas Jajan Diperbarui: Maks. ${SimpRepository.formatRupiah(weeklyLimit)}/mgg • ${SimpRepository.formatRupiah(dailyLimit)}/hr"
        val message = "Kebijakan pembatasan jajan ananda $studentName (NIS: ${nis.ifBlank { "-" }}) diatur maksimal ${SimpRepository.formatRupiah(weeklyLimit)}/minggu ($weeklyLimitStatusLabel) dan ${SimpRepository.formatRupiah(dailyLimit)}/hari. " +
            "Jadwal pencairan rutin: $scheduleLabel • Sisa saldo saat ini: ${SimpRepository.formatRupiah(currentBalance)}."

        return PocketMoneyNotification(
            id = id,
            studentId = studentId,
            nis = nis.ifBlank { "-" },
            studentName = studentName.ifBlank { "Santri" },
            eventType = PocketMoneyNotificationType.DAILY_LIMIT_UPDATED.code,
            title = title,
            message = message,
            scheduleLabel = scheduleLabel,
            amount = 0L,
            weeklyLimit = weeklyLimit,
            weeklyLimitStatusLabel = weeklyLimitStatusLabel,
            dailyLimit = dailyLimit,
            currentBalance = currentBalance,
            recordedBy = recordedBy.ifBlank { "Pengurus Keuangan Santri" },
            recordedByRole = recordedByRole.ifBlank { "Pengurus" },
            date = dateText,
            timestamp = timeText,
            isRead = false,
            recordedAtMillis = nowMillis
        )
    }

    fun recordNotifications(
        context: Context?,
        items: List<PocketMoneyNotification>,
        currentUser: UserProfile? = null
    ): List<PocketMoneyNotification> {
        val valid = items.filter { it.id.isNotBlank() && it.studentId.isNotBlank() }
        if (valid.isEmpty()) return emptyList()

        val existingById = _notifications.value.associateBy { it.id }.toMutableMap()
        val changedOrNew = mutableListOf<PocketMoneyNotification>()
        valid.forEach { notif ->
            val prev = existingById[notif.id]
            val sig = "${notif.eventType}|${notif.weeklyLimit}|${notif.weeklyLimitStatusLabel}|${notif.dailyLimit}|${notif.amount}|${notif.currentBalance}|${notif.scheduleLabel}"
            val prevSig = prev?.let { "${it.eventType}|${it.weeklyLimit}|${it.weeklyLimitStatusLabel}|${it.dailyLimit}|${it.amount}|${it.currentBalance}|${it.scheduleLabel}" }
            if (prev == null || prevSig != sig) {
                locallyReadIds.remove(notif.id)
                existingById[notif.id] = notif
                changedOrNew.add(notif)
            } else {
                existingById[notif.id] = notif.copy(isRead = prev.isRead)
            }
        }

        val merged = existingById.values
            .sortedByDescending { it.recordedAtMillis }
            .take(MAX_RETAINED_NOTIFICATIONS)
        _notifications.value = merged
        persistCache(context, merged)

        if (changedOrNew.isNotEmpty() && context != null) {
            pushToFirestore(context, changedOrNew)
            if (currentUser != null && currentUser.role == UserRole.GUARDIAN) {
                maybeNotifyGuardianLocally(context, changedOrNew, currentUser)
            }
        }
        return changedOrNew
    }

    fun reconcileRemoteNotifications(
        remoteItems: List<PocketMoneyNotification>,
        currentUser: UserProfile?,
        context: Context?,
        isAuthoritativeFullSnapshot: Boolean = false
    ) {
        if (context != null) {
            loadPreferencesIfNeeded(context)
        }
        val mergedMap = if (isAuthoritativeFullSnapshot) {
            mutableMapOf()
        } else {
            _notifications.value.associateBy { it.id }.toMutableMap()
        }

        val freshArrivals = mutableListOf<PocketMoneyNotification>()
        remoteItems.forEach { remote ->
            if (remote.id.isBlank() || remote.studentId.isBlank()) return@forEach
            val existing = mergedMap[remote.id]
            val resolvedRead = remote.isRead || (remote.id in locallyReadIds)
            val normalized = remote.copy(isRead = resolvedRead)
            val isNewArrival = !resolvedRead && (
                existing == null ||
                    existing.dailyLimit != normalized.dailyLimit ||
                    existing.amount != normalized.amount ||
                    normalized.recordedAtMillis > existing.recordedAtMillis
                )
            mergedMap[remote.id] = normalized
            if (isNewArrival) {
                freshArrivals.add(normalized)
            }
        }

        val sorted = mergedMap.values
            .sortedByDescending { it.recordedAtMillis }
            .take(MAX_RETAINED_NOTIFICATIONS)
        _notifications.value = sorted
        persistCache(context, sorted)

        if (context != null && currentUser != null && currentUser.role == UserRole.GUARDIAN && freshArrivals.isNotEmpty()) {
            maybeNotifyGuardianLocally(context, freshArrivals, currentUser)
        }
    }

    fun markAsRead(notificationId: String, context: Context?) {
        locallyReadIds.add(notificationId)
        val updated = _notifications.value.map { item ->
            if (item.id == notificationId) item.copy(isRead = true) else item
        }
        _notifications.value = updated
        persistCache(context, updated)
        persistReadIds(context)
        syncReadStateToCloud(context, listOf(notificationId))
    }

    fun markAllAsRead(studentId: String?, context: Context?) {
        val targetIds = _notifications.value
            .filter { !it.isRead && (studentId.isNullOrBlank() || it.studentId == studentId) }
            .map { it.id }
        if (targetIds.isEmpty()) return
        locallyReadIds.addAll(targetIds)
        val targetSet = targetIds.toSet()
        val updated = _notifications.value.map { item ->
            if (item.id in targetSet) item.copy(isRead = true) else item
        }
        _notifications.value = updated
        persistCache(context, updated)
        persistReadIds(context)
        syncReadStateToCloud(context, targetIds)
    }

    fun purgeExpiredReadNotifications(
        nowMillis: Long = System.currentTimeMillis(),
        context: Context? = null,
        allowCloudDelete: Boolean = false
    ): Int {
        val cutoffMillis = nowMillis - READ_RETENTION_MILLIS
        val current = _notifications.value
        val expiredIds = current
            .filter { item ->
                item.isRead && item.recordedAtMillis > 0L && item.recordedAtMillis < cutoffMillis
            }
            .map { it.id }
        if (expiredIds.isEmpty()) return 0

        val expiredSet = expiredIds.toSet()
        val retained = current.filterNot { it.id in expiredSet }
        _notifications.value = retained
        locallyReadIds.removeAll(expiredSet)
        persistCache(context, retained)
        persistReadIds(context)
        if (allowCloudDelete && context != null) {
            deleteExpiredFromFirestore(context, expiredIds)
        }
        return expiredIds.size
    }

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Pemberitahuan penyaluran jatah mingguan & pembatasan jajan harian santri untuk Wali Santri."
                enableVibration(true)
                setShowBadge(true)
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.createNotificationChannel(channel)
        }
    }

    private fun maybeNotifyGuardianLocally(
        context: Context,
        candidates: List<PocketMoneyNotification>,
        guardianUser: UserProfile
    ) {
        if (guardianUser.role != UserRole.GUARDIAN) return
        val linkedId = guardianUser.linkedStudentId?.takeIf { it.isNotBlank() } ?: return
        val prefs = runCatching {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }.getOrNull()

        candidates
            .filter { it.studentId == linkedId && !it.isRead }
            .forEach { notif ->
                val sig = "${notif.eventType}|${notif.recordedAtMillis}"
                val inMem = lastDispatchedSignatures[notif.id]
                val saved = prefs?.getString(KEY_PUSHED_SIG_PREFIX + notif.id, null)
                if (inMem == sig || saved == sig) return@forEach

                lastDispatchedSignatures[notif.id] = sig
                prefs?.edit { putString(KEY_PUSHED_SIG_PREFIX + notif.id, sig) }
                dispatchLocalGuardianPushNotification(context, notif)
            }
    }

    fun dispatchLocalGuardianPushNotification(
        context: Context?,
        notification: PocketMoneyNotification
    ) {
        if (context == null) return
        runCatching { createNotificationChannel(context) }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = runCatching {
                ActivityCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
            if (!granted) return
        }

        runCatching {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_OPEN_POCKET_MONEY_NOTIF
                data = Uri.parse("niswa://notification/pocket_money/${Uri.encode(notification.studentId)}")
                putExtra(EXTRA_STUDENT_ID, notification.studentId)
                putExtra(EXTRA_NOTIFICATION_ID, notification.id)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                ("pmnotif_${notification.id}").hashCode(),
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val built = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(notification.title)
                .setContentText("Limit: ${SimpRepository.formatRupiah(notification.dailyLimit)}/hr • Saldo: ${SimpRepository.formatRupiah(notification.currentBalance)}")
                .setStyle(NotificationCompat.BigTextStyle().bigText(notification.message))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            NotificationManagerCompat.from(context).notify(
                ("pmnotif_push_${notification.id}").hashCode(),
                built
            )
        }
    }

    private fun pushToFirestore(
        context: Context,
        items: List<PocketMoneyNotification>
    ) {
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth || items.isEmpty()) return
        runCatching {
            val dbId = context.applicationContext.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(dbId)
            val col = collectionRef(db)
            items.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { item ->
                    val docData = mapOf(
                        "id" to item.id,
                        "studentId" to item.studentId,
                        "nis" to item.nis,
                        "studentName" to item.studentName,
                        "eventType" to item.eventType,
                        "title" to item.title,
                        "message" to item.message,
                        "scheduleLabel" to item.scheduleLabel,
                        "amount" to item.amount,
                        "weeklyLimit" to item.weeklyLimit,
                        "weeklyLimitStatusLabel" to item.weeklyLimitStatusLabel,
                        "dailyLimit" to item.dailyLimit,
                        "currentBalance" to item.currentBalance,
                        "recordedBy" to item.recordedBy,
                        "recordedByRole" to item.recordedByRole,
                        "date" to item.date,
                        "timestamp" to item.timestamp,
                        "isRead" to item.isRead,
                        "recordedAtMillis" to item.recordedAtMillis,
                        "serverTimestamp" to FieldValue.serverTimestamp()
                    )
                    batch.set(col.document(item.id), docData, SetOptions.merge())
                }
                batch.commit().addOnFailureListener { e ->
                    Log.w("PocketMoneyNotif", "Gagal sync pocket_money_notifications ke Firestore: ${e.message}")
                }
            }
        }.onFailure { e ->
            Log.w("PocketMoneyNotif", "Gagal menyiapkan batch pocket_money_notifications: ${e.message}")
        }
    }

    private fun syncReadStateToCloud(context: Context?, notificationIds: List<String>) {
        if (context == null || notificationIds.isEmpty()) return
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        runCatching {
            val dbId = context.applicationContext.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(dbId)
            val col = collectionRef(db)
            notificationIds.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { id ->
                    batch.set(col.document(id), mapOf("isRead" to true), SetOptions.merge())
                }
                batch.commit().addOnFailureListener { e ->
                    Log.w("PocketMoneyNotif", "Gagal batch update isRead pocket_money_notifications: ${e.message}")
                }
            }
        }
    }

    private fun deleteExpiredFromFirestore(context: Context, notificationIds: List<String>) {
        if (notificationIds.isEmpty()) return
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        runCatching {
            val dbId = context.applicationContext.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(dbId)
            val col = collectionRef(db)
            notificationIds.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { id ->
                    batch.delete(col.document(id))
                }
                batch.commit().addOnFailureListener { e ->
                    Log.w("PocketMoneyNotif", "Gagal membersihkan pocket_money_notifications kadaluarsa: ${e.message}")
                }
            }
        }
    }

    private fun loadPreferencesIfNeeded(context: Context) {
        if (!prefsInitialized) {
            prefsInitialized = true
            loadPreferences(context)
        }
    }

    private fun persistCache(context: Context?, list: List<PocketMoneyNotification>) {
        if (context == null) return
        runCatching {
            val json = serializeNotificationsJson(list)
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
                putString(KEY_CACHED_NOTIFS_JSON, json)
            }
        }
    }

    private fun persistReadIds(context: Context?) {
        if (context == null) return
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
                putStringSet(KEY_READ_IDS, locallyReadIds.toSet())
            }
        }
    }

    private fun serializeNotificationsJson(list: List<PocketMoneyNotification>): String {
        val arr = JSONArray()
        list.forEach { item ->
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("studentId", item.studentId)
            obj.put("nis", item.nis)
            obj.put("studentName", item.studentName)
            obj.put("eventType", item.eventType)
            obj.put("title", item.title)
            obj.put("message", item.message)
            obj.put("scheduleLabel", item.scheduleLabel)
            obj.put("amount", item.amount)
            obj.put("weeklyLimit", item.weeklyLimit)
            obj.put("weeklyLimitStatusLabel", item.weeklyLimitStatusLabel)
            obj.put("dailyLimit", item.dailyLimit)
            obj.put("currentBalance", item.currentBalance)
            obj.put("recordedBy", item.recordedBy)
            obj.put("recordedByRole", item.recordedByRole)
            obj.put("date", item.date)
            obj.put("timestamp", item.timestamp)
            obj.put("isRead", item.isRead)
            obj.put("recordedAtMillis", item.recordedAtMillis)
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun parseNotificationsJson(raw: String): List<PocketMoneyNotification> {
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val studentId = obj.optString("studentId")
                    if (id.isBlank() || studentId.isBlank()) continue
                    add(
                        PocketMoneyNotification(
                            id = id,
                            studentId = studentId,
                            nis = obj.optString("nis", "-"),
                            studentName = obj.optString("studentName", "Santri"),
                            eventType = obj.optString("eventType", PocketMoneyNotificationType.WEEKLY_DISBURSEMENT.code),
                            title = obj.optString("title", "Info Uang Saku"),
                            message = obj.optString("message", ""),
                            scheduleLabel = obj.optString("scheduleLabel", "Malam Senin Rp 20.000 & Hari Jumat Rp 15.000"),
                            amount = obj.optLong("amount", 0L),
                            weeklyLimit = obj.optLong("weeklyLimit", 35_000L),
                            weeklyLimitStatusLabel = obj.optString("weeklyLimitStatusLabel", "Standar Pondok (Rp 35.000/minggu)"),
                            dailyLimit = obj.optLong("dailyLimit", 15_000L),
                            currentBalance = obj.optLong("currentBalance", 0L),
                            recordedBy = obj.optString("recordedBy", "Pengurus Keuangan"),
                            recordedByRole = obj.optString("recordedByRole", "Pengurus"),
                            date = obj.optString("date", ""),
                            timestamp = obj.optString("timestamp", ""),
                            isRead = obj.optBoolean("isRead", false),
                            recordedAtMillis = obj.optLong("recordedAtMillis", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun clearAllLocalHistory(context: Context?) {
        _notifications.value = emptyList()
        lastDispatchedSignatures.clear()
        locallyReadIds.clear()
        if (context != null) {
            runCatching {
                context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
                    remove(KEY_CACHED_NOTIFS_JSON)
                    remove(KEY_READ_IDS)
                }
            }
        }
    }

    internal fun clearForTesting() {
        _notifications.value = emptyList()
        lastDispatchedSignatures.clear()
        locallyReadIds.clear()
        prefsInitialized = false
    }
}
