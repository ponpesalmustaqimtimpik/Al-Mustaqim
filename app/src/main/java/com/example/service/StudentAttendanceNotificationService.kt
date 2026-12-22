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
import com.example.data.model.AttendanceStatus
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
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

enum class AttendanceNotificationFilterMode(
    val code: String,
    val label: String,
    val description: String
) {
    ALL_STATUS(
        code = "ALL_STATUS",
        label = "Semua Status",
        description = "Notifikasi dikirim untuk Hadir, Izin, Sakit, Terlambat, dan Alfa"
    ),
    ALPA_AND_SAKIT_ONLY(
        code = "ALPA_AND_SAKIT_ONLY",
        label = "Khusus Alfa & Sakit",
        description = "Hanya tampilkan & beri push prioritas saat santri Alfa/Ghoib atau Sakit"
    );

    companion object {
        fun fromCode(raw: String?): AttendanceNotificationFilterMode =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: ALL_STATUS
    }
}

@Keep
@IgnoreExtraProperties
data class StudentAttendanceNotification(
    val id: String = "",
    val studentId: String = "",
    val nis: String = "",
    val studentName: String = "",
    val sessionName: String = "",
    val status: String = "Hadir",
    val statusCode: String = "HADIR",
    val date: String = "",
    val timestamp: String = "",
    val recordedBy: String = "",
    val recordedByRole: String = "",
    val isRead: Boolean = false,
    val recordedAtMillis: Long = System.currentTimeMillis()
)

data class AttendanceNotificationInput(
    val studentId: String,
    val nis: String,
    val studentName: String,
    val sessionName: String,
    val status: AttendanceStatus,
    val date: String,
    val recordedBy: String,
    val recordedByRole: String = "",
    val notes: String = ""
)

fun AttendanceStatus.toNotificationDisplayStatus(): String = when (this) {
    AttendanceStatus.HADIR -> "Hadir"
    AttendanceStatus.IZIN -> "Izin"
    AttendanceStatus.SAKIT -> "Sakit"
    AttendanceStatus.TERLAMBAT -> "Terlambat"
    AttendanceStatus.ALPA -> "Alfa"
}

/**
 * Layanan real-time pemberitahuan kehadiran absensi per santri untuk seluruh peran
 * (Wali Santri, Pengurus, Guru, dan SuperAdmin) dengan penyimpanan Cloud Firestore bersama
 * pada `pesantren_data/al_mustaqim/attendance_notifications` serta push notification lokal.
 */
class StudentAttendanceNotificationService {

    companion object {
        const val ROOT_COLLECTION = "pesantren_data"
        const val INSTITUTION_DOC_ID = "al_mustaqim"
        const val SUBCOLLECTION_NAME = "attendance_notifications"
        const val CLOUD_COLLECTION_PATH = "pesantren_data/al_mustaqim/attendance_notifications"

        const val CHANNEL_ID = "niswa_student_attendance_channel"
        const val CHANNEL_NAME = "Pemberitahuan Kehadiran Santri"
        const val ACTION_OPEN_STUDENT_ATTENDANCE_NOTIF = "com.example.action.OPEN_STUDENT_ATTENDANCE_NOTIF"
        const val EXTRA_STUDENT_ID = "extra_attendance_notif_student_id"
        const val EXTRA_NOTIFICATION_ID = "extra_attendance_notif_id"

        private const val PREFS_NAME = "student_attendance_notif_prefs"
        private const val KEY_ENABLED = "attendance_notif_enabled"
        private const val KEY_FILTER_MODE = "attendance_notif_filter_mode"
        private const val KEY_CACHED_NOTIFS_JSON = "cached_attendance_notifs_json"
        private const val KEY_READ_IDS = "locally_read_attendance_notif_ids"
        private const val KEY_PUSHED_SIG_PREFIX = "pushed_sig_"
        private const val MAX_RETAINED_NOTIFICATIONS = 250
        const val READ_RETENTION_DAYS = 45L
        const val READ_RETENTION_MILLIS = READ_RETENTION_DAYS * 24L * 60L * 60L * 1000L

        val instance: StudentAttendanceNotificationService by lazy {
            StudentAttendanceNotificationService()
        }

        fun collectionRef(db: FirebaseFirestore): CollectionReference =
            db.collection(ROOT_COLLECTION)
                .document(INSTITUTION_DOC_ID)
                .collection(SUBCOLLECTION_NAME)
    }

    private val _notifications = MutableStateFlow<List<StudentAttendanceNotification>>(emptyList())
    val notifications: StateFlow<List<StudentAttendanceNotification>> = _notifications.asStateFlow()

    private val _isAttendanceNotifEnabled = MutableStateFlow(true)
    val isAttendanceNotifEnabled: StateFlow<Boolean> = _isAttendanceNotifEnabled.asStateFlow()

    private val _filterMode = MutableStateFlow(AttendanceNotificationFilterMode.ALL_STATUS)
    val filterMode: StateFlow<AttendanceNotificationFilterMode> = _filterMode.asStateFlow()

    private val lastDispatchedSignatures = mutableMapOf<String, String>()
    private val locallyReadIds = mutableSetOf<String>()

    fun loadPreferences(context: Context?) {
        if (context == null) return
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            _isAttendanceNotifEnabled.value = prefs.getBoolean(KEY_ENABLED, true)
            _filterMode.value = AttendanceNotificationFilterMode.fromCode(
                prefs.getString(KEY_FILTER_MODE, AttendanceNotificationFilterMode.ALL_STATUS.code)
            )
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

    fun setAttendanceNotificationSettings(
        context: Context?,
        enabled: Boolean,
        mode: AttendanceNotificationFilterMode
    ) {
        _isAttendanceNotifEnabled.value = enabled
        _filterMode.value = mode
        if (context != null) {
            runCatching {
                context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
                    putBoolean(KEY_ENABLED, enabled)
                    putString(KEY_FILTER_MODE, mode.code)
                }
            }
        }
    }

    fun isUrgentAttendanceStatus(statusLabelOrCode: String): Boolean {
        val norm = statusLabelOrCode.trim().uppercase(Locale.ROOT)
        return norm == "A" ||
            norm == "S" ||
            norm.contains("ALPA") ||
            norm.contains("ALFA") ||
            norm.contains("GHOIB") ||
            norm.contains("SAKIT")
    }

    fun shouldPushNotifyGuardian(
        statusLabelOrCode: String,
        enabled: Boolean = _isAttendanceNotifEnabled.value,
        mode: AttendanceNotificationFilterMode = _filterMode.value
    ): Boolean {
        if (!enabled) return false
        return when (mode) {
            AttendanceNotificationFilterMode.ALL_STATUS -> true
            AttendanceNotificationFilterMode.ALPA_AND_SAKIT_ONLY -> isUrgentAttendanceStatus(statusLabelOrCode)
        }
    }

    fun filterForRole(
        items: List<StudentAttendanceNotification>,
        user: UserProfile,
        mode: AttendanceNotificationFilterMode = _filterMode.value,
        applyModeFilter: Boolean = false
    ): List<StudentAttendanceNotification> {
        val scoped = if (user.role == UserRole.GUARDIAN || user.role == UserRole.STUDENT) {
            val linkedId = user.linkedStudentId?.trim().orEmpty()
            if (linkedId.isBlank()) emptyList()
            else items.filter { it.studentId == linkedId }
        } else {
            items
        }
        val filteredByMode = if (applyModeFilter && mode == AttendanceNotificationFilterMode.ALPA_AND_SAKIT_ONLY) {
            scoped.filter { isUrgentAttendanceStatus(it.statusCode.ifBlank { it.status }) }
        } else {
            scoped
        }
        return filteredByMode.sortedByDescending { it.recordedAtMillis }
    }

    fun buildNotificationId(studentId: String, sessionName: String, date: String): String {
        val cleanSession = sessionName.trim().lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "kegiatan" }
        val cleanDate = date.trim().lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "hari_ini" }
        val cleanStudent = studentId.trim().ifBlank { "santri" }
        return "attnotif_${cleanDate}_${cleanSession}_${cleanStudent}"
    }

    fun recordAttendanceNotifications(
        context: Context?,
        inputs: List<AttendanceNotificationInput>,
        currentUser: UserProfile? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): List<StudentAttendanceNotification> {
        val manualInputs = inputs.filter { input ->
            input.studentId.isNotBlank() &&
                !AttendanceTimeWindowHelper.isAutoFillAttendanceNote(input.notes)
        }
        if (manualInputs.isEmpty()) return emptyList()

        val timeText = AttendanceTimeWindowHelper.formatCurrentWibTime()
        val created = manualInputs.mapIndexed { idx, input ->
            val id = buildNotificationId(input.studentId, input.sessionName, input.date)
            StudentAttendanceNotification(
                id = id,
                studentId = input.studentId,
                nis = input.nis.ifBlank { "-" },
                studentName = input.studentName.ifBlank { "Santri" },
                sessionName = input.sessionName.ifBlank { "Kegiatan Pesantren" },
                status = input.status.toNotificationDisplayStatus(),
                statusCode = input.status.name,
                date = input.date.ifBlank { AttendanceTimeWindowHelper.formatDateShort() },
                timestamp = timeText,
                recordedBy = input.recordedBy.ifBlank { currentUser?.name ?: "Pengurus Pesantren" },
                recordedByRole = input.recordedByRole.ifBlank { currentUser?.role?.title ?: "Pengurus" },
                isRead = false,
                recordedAtMillis = nowMillis + idx
            )
        }

        val existingById = _notifications.value.associateBy { it.id }.toMutableMap()
        val changedOrNew = mutableListOf<StudentAttendanceNotification>()
        created.forEach { notif ->
            val prev = existingById[notif.id]
            val signature = "${notif.statusCode}|${notif.sessionName}|${notif.date}"
            val prevSignature = prev?.let { "${it.statusCode}|${it.sessionName}|${it.date}" }
            if (prev == null || prevSignature != signature) {
                locallyReadIds.remove(notif.id)
                existingById[notif.id] = notif
                changedOrNew.add(notif)
            } else {
                // Tetap perbarui jam pencatatan dan pencatat terbaru namun pertahankan status baca jika sama persis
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
        remoteItems: List<StudentAttendanceNotification>,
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

        val freshArrivals = mutableListOf<StudentAttendanceNotification>()
        remoteItems.forEach { remote ->
            if (remote.id.isBlank() || remote.studentId.isBlank()) return@forEach
            val existing = mergedMap[remote.id]
            val resolvedRead = remote.isRead || (remote.id in locallyReadIds)
            val normalized = remote.copy(isRead = resolvedRead)
            val isNewArrival = !resolvedRead && (
                existing == null ||
                    existing.statusCode != normalized.statusCode ||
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
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Pemberitahuan real-time kehadiran, sakit, izin, dan alfa santri untuk Wali Santri."
                enableVibration(true)
                setShowBadge(true)
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.createNotificationChannel(channel)
        }
    }

    private fun maybeNotifyGuardianLocally(
        context: Context,
        candidates: List<StudentAttendanceNotification>,
        guardianUser: UserProfile
    ) {
        if (guardianUser.role != UserRole.GUARDIAN) return
        if (!guardianUser.dailyAttendanceNotificationEnabled) return
        val linkedId = guardianUser.linkedStudentId?.takeIf { it.isNotBlank() } ?: return

        val enabled = _isAttendanceNotifEnabled.value
        val mode = _filterMode.value
        val prefs = runCatching {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }.getOrNull()

        val eligible = candidates.filter { item ->
            item.studentId == linkedId &&
                !item.isRead &&
                shouldPushNotifyGuardian(item.statusCode.ifBlank { item.status }, enabled, mode)
        }
        eligible.forEach { notif ->
            val signature = "${notif.statusCode}|${notif.recordedAtMillis}"
            val inMemoryPrev = lastDispatchedSignatures[notif.id]
            val persistedPrev = prefs?.getString(KEY_PUSHED_SIG_PREFIX + notif.id, null)
            if (inMemoryPrev == signature || persistedPrev == signature) return@forEach

            lastDispatchedSignatures[notif.id] = signature
            prefs?.edit { putString(KEY_PUSHED_SIG_PREFIX + notif.id, signature) }
            dispatchLocalGuardianPushNotification(context, notif)
        }
    }

    fun dispatchLocalGuardianPushNotification(
        context: Context?,
        notification: StudentAttendanceNotification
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
            val isUrgent = isUrgentAttendanceStatus(notification.statusCode.ifBlank { notification.status })
            val openIntent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_OPEN_STUDENT_ATTENDANCE_NOTIF
                data = Uri.parse("niswa://notification/attendance/${Uri.encode(notification.studentId)}")
                putExtra(EXTRA_STUDENT_ID, notification.studentId)
                putExtra(EXTRA_NOTIFICATION_ID, notification.id)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                ("attnotif_${notification.id}").hashCode(),
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val titlePrefix = if (isUrgent) "Perhatian Absensi" else "Info Kehadiran Santri"
            val title = "$titlePrefix: ${notification.studentName} (${notification.status})"
            val summaryText = "${notification.sessionName} • Pukul ${notification.timestamp}"
            val bigText = "${notification.studentName} (NIS: ${notification.nis}) tercatat *${notification.status}* pada kegiatan ${notification.sessionName} tanggal ${notification.date} pukul ${notification.timestamp}. Pengurus: ${notification.recordedBy}."

            val built = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(
                    if (isUrgent) android.R.drawable.ic_dialog_alert
                    else android.R.drawable.ic_dialog_info
                )
                .setContentTitle(title)
                .setContentText(summaryText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(bigText.replace("*", "")))
                .setPriority(if (isUrgent) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            NotificationManagerCompat.from(context).notify(
                ("attnotif_push_${notification.id}").hashCode(),
                built
            )
        }
    }

    private fun pushToFirestore(
        context: Context,
        items: List<StudentAttendanceNotification>
    ) {
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth || items.isEmpty()) return
        runCatching {
            val dbId = context.applicationContext.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(dbId)
            val col = collectionRef(db)
            val batch = db.batch()
            items.forEach { item ->
                val docData = mapOf(
                    "id" to item.id,
                    "studentId" to item.studentId,
                    "nis" to item.nis,
                    "studentName" to item.studentName,
                    "sessionName" to item.sessionName,
                    "status" to item.status,
                    "statusCode" to item.statusCode,
                    "date" to item.date,
                    "timestamp" to item.timestamp,
                    "recordedBy" to item.recordedBy,
                    "recordedByRole" to item.recordedByRole,
                    "isRead" to item.isRead,
                    "recordedAtMillis" to item.recordedAtMillis,
                    "serverTimestamp" to FieldValue.serverTimestamp()
                )
                batch.set(col.document(item.id), docData, SetOptions.merge())
            }
            batch.commit().addOnFailureListener { e ->
                Log.w("StudentAttendanceNotif", "Gagal sync attendance_notifications ke Firestore: ${e.message}")
            }
        }.onFailure { e ->
            Log.w("StudentAttendanceNotif", "Gagal menyiapkan batch attendance_notifications: ${e.message}")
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
                    Log.w("StudentAttendanceNotif", "Gagal batch update isRead attendance_notifications: ${e.message}")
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
                    Log.w("StudentAttendanceNotif", "Gagal membersihkan attendance_notifications kadaluarsa: ${e.message}")
                }
            }
        }
    }

    private var prefsInitialized = false
    private fun loadPreferencesIfNeeded(context: Context) {
        if (!prefsInitialized) {
            prefsInitialized = true
            loadPreferences(context)
        }
    }

    private fun persistCache(context: Context?, list: List<StudentAttendanceNotification>) {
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

    private fun serializeNotificationsJson(list: List<StudentAttendanceNotification>): String {
        val arr = JSONArray()
        list.forEach { item ->
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("studentId", item.studentId)
            obj.put("nis", item.nis)
            obj.put("studentName", item.studentName)
            obj.put("sessionName", item.sessionName)
            obj.put("status", item.status)
            obj.put("statusCode", item.statusCode)
            obj.put("date", item.date)
            obj.put("timestamp", item.timestamp)
            obj.put("recordedBy", item.recordedBy)
            obj.put("recordedByRole", item.recordedByRole)
            obj.put("isRead", item.isRead)
            obj.put("recordedAtMillis", item.recordedAtMillis)
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun parseNotificationsJson(raw: String): List<StudentAttendanceNotification> {
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val studentId = obj.optString("studentId")
                    if (id.isBlank() || studentId.isBlank()) continue
                    add(
                        StudentAttendanceNotification(
                            id = id,
                            studentId = studentId,
                            nis = obj.optString("nis", "-"),
                            studentName = obj.optString("studentName", "Santri"),
                            sessionName = obj.optString("sessionName", "Kegiatan"),
                            status = obj.optString("status", "Hadir"),
                            statusCode = obj.optString("statusCode", "HADIR"),
                            date = obj.optString("date", ""),
                            timestamp = obj.optString("timestamp", ""),
                            recordedBy = obj.optString("recordedBy", "Pengurus"),
                            recordedByRole = obj.optString("recordedByRole", "Pengurus"),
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
        _isAttendanceNotifEnabled.value = true
        _filterMode.value = AttendanceNotificationFilterMode.ALL_STATUS
        lastDispatchedSignatures.clear()
        locallyReadIds.clear()
        prefsInitialized = false
    }
}
