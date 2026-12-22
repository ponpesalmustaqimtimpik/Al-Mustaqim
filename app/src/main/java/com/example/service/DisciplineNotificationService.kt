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
import com.example.data.model.Student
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

@Keep
enum class DisciplineNotificationEventType(
    val code: String,
    val badgeLabel: String
) {
    TAKZIRAN_RECAP(
        code = "TAKZIRAN_RECAP",
        badgeLabel = "Rekap Takziran"
    ),
    SANCTION_COMPLETED(
        code = "SANCTION_COMPLETED",
        badgeLabel = "Selesai Pembinaan"
    ),
    TAKZIRAN_ASSIGNED(
        code = "TAKZIRAN_ASSIGNED",
        badgeLabel = "Penetapan Takzir"
    );

    companion object {
        fun fromCode(raw: String?): DisciplineNotificationEventType =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: TAKZIRAN_RECAP
    }
}

@Keep
@IgnoreExtraProperties
data class DisciplineNotification(
    val id: String = "",
    val studentId: String = "",
    val nis: String = "",
    val studentName: String = "",
    val className: String = "",
    val eventType: String = DisciplineNotificationEventType.TAKZIRAN_RECAP.code,
    val title: String = "",
    val message: String = "",
    val activitySummary: String = "",
    val activeViolationCount: Int = 0,
    val completedCount: Int = 0,
    val points: Int = 0,
    val statusLabel: String = "",
    val recordedBy: String = "",
    val recordedByRole: String = "",
    val date: String = "",
    val timestamp: String = "",
    val isRead: Boolean = false,
    val recordedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Layanan real-time pemberitahuan rekap ketidakhadiran takziran & penyelesaian pembinaan
 * untuk Pengurus, Guru/Ustadz, Pengasuh, Admin, dan Wali Santri/Santri (difilter per anak)
 * dengan penyimpanan Cloud Firestore bersama pada `pesantren_data/al_mustaqim/discipline_notifications`.
 */
class DisciplineNotificationService {

    companion object {
        const val ROOT_COLLECTION = "pesantren_data"
        const val INSTITUTION_DOC_ID = "al_mustaqim"
        const val SUBCOLLECTION_NAME = "discipline_notifications"
        const val CLOUD_COLLECTION_PATH = "pesantren_data/al_mustaqim/discipline_notifications"

        const val CHANNEL_ID = "niswa_discipline_takziran_channel"
        const val CHANNEL_NAME = "Pemberitahuan Takziran & Kedisiplinan"
        const val ACTION_OPEN_DISCIPLINE_NOTIF = "com.example.action.OPEN_DISCIPLINE_NOTIF"
        const val EXTRA_STUDENT_ID = "extra_disc_notif_student_id"
        const val EXTRA_NOTIFICATION_ID = "extra_disc_notif_id"

        const val READ_RETENTION_DAYS = 45L
        const val READ_RETENTION_MILLIS = READ_RETENTION_DAYS * 24L * 60L * 60L * 1000L

        private const val PREFS_NAME = "discipline_takziran_notif_prefs"
        private const val KEY_CACHED_NOTIFS_JSON = "cached_discipline_notifs_json"
        private const val KEY_READ_IDS = "locally_read_discipline_notif_ids"
        private const val KEY_PUSHED_SIG_PREFIX = "pushed_disc_sig_"
        private const val MAX_RETAINED_NOTIFICATIONS = 250

        val instance: DisciplineNotificationService by lazy {
            DisciplineNotificationService()
        }

        fun collectionRef(db: FirebaseFirestore): CollectionReference =
            db.collection(ROOT_COLLECTION)
                .document(INSTITUTION_DOC_ID)
                .collection(SUBCOLLECTION_NAME)
    }

    private val _notifications = MutableStateFlow<List<DisciplineNotification>>(emptyList())
    val notifications: StateFlow<List<DisciplineNotification>> = _notifications.asStateFlow()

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
        items: List<DisciplineNotification>,
        user: UserProfile
    ): List<DisciplineNotification> {
        val scoped = when (user.role) {
            UserRole.GUARDIAN, UserRole.STUDENT -> {
                val linkedId = user.linkedStudentId?.trim().orEmpty()
                if (linkedId.isBlank()) emptyList()
                else items.filter { it.studentId == linkedId }
            }
            UserRole.TEACHER,
            UserRole.STUDENT_OFFICER,
            UserRole.DIRECTOR,
            UserRole.ADMIN,
            UserRole.SUPER_ADMIN -> items
            UserRole.TREASURER -> emptyList()
        }
        return scoped.sortedByDescending { it.recordedAtMillis }
    }

    fun recordViolationRecapNotification(
        student: Student?,
        studentId: String,
        studentName: String,
        activitySummary: String,
        activeViolationCount: Int,
        completedCount: Int,
        points: Int,
        latestReason: String,
        recordedBy: String,
        recordedByRole: String,
        date: String,
        context: Context? = null,
        currentUser: UserProfile? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): DisciplineNotification? {
        if (studentId.isBlank()) return null
        val resolvedName = studentName.ifBlank { student?.fullName ?: "Santri" }
        val resolvedNis = student?.nis?.ifBlank { "-" } ?: "-"
        val resolvedClass = student?.className.orEmpty()
        val timeText = AttendanceTimeWindowHelper.formatCurrentWibTime()
        val dateText = date.ifBlank { AttendanceTimeWindowHelper.formatDateShort() }
        val summaryText = activitySummary.ifBlank { latestReason.ifBlank { "Pembaruan catatan takzir" } }
        val message = "Rekap Ketidakhadiran Takzir: $summaryText. " +
            "Sisa tanggungan aktif: $activeViolationCount catatan ($points poin) • Selesai pembinaan: $completedCount."
        val notif = DisciplineNotification(
            id = "discnotif_recap_${studentId}_${nowMillis}",
            studentId = studentId,
            nis = resolvedNis,
            studentName = resolvedName,
            className = resolvedClass,
            eventType = DisciplineNotificationEventType.TAKZIRAN_RECAP.code,
            title = "Rekap Takziran: $resolvedName",
            message = message,
            activitySummary = summaryText,
            activeViolationCount = activeViolationCount,
            completedCount = completedCount,
            points = points,
            statusLabel = if (activeViolationCount > 0) "Aktif Pembinaan" else "Tuntas",
            recordedBy = recordedBy.ifBlank { currentUser?.name ?: "Pengurus Keamanan" },
            recordedByRole = recordedByRole.ifBlank { currentUser?.role?.title ?: "Pengurus" },
            date = dateText,
            timestamp = timeText,
            isRead = false,
            recordedAtMillis = nowMillis
        )
        recordNotifications(context, listOf(notif), currentUser)
        return notif
    }

    fun recordSanctionCompletedNotification(
        student: Student?,
        studentId: String,
        studentName: String,
        completedTitle: String,
        remainingActivitySummary: String,
        activeViolationCount: Int,
        completedCount: Int,
        recordedBy: String,
        recordedByRole: String,
        date: String,
        context: Context? = null,
        currentUser: UserProfile? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): DisciplineNotification? {
        if (studentId.isBlank()) return null
        val resolvedName = studentName.ifBlank { student?.fullName ?: "Santri" }
        val resolvedNis = student?.nis?.ifBlank { "-" } ?: "-"
        val resolvedClass = student?.className.orEmpty()
        val timeText = AttendanceTimeWindowHelper.formatCurrentWibTime()
        val dateText = date.ifBlank { AttendanceTimeWindowHelper.formatDateShort() }
        val cleanTitle = completedTitle.ifBlank { "Pembinaan Kedisiplinan" }
        val summaryText = remainingActivitySummary.ifBlank {
            if (activeViolationCount == 0) "Semua tanggungan takzir selesai" else "$activeViolationCount tanggungan aktif"
        }
        val message = if (activeViolationCount > 0) {
            "Pembinaan \"$cleanTitle\" telah selesai diverifikasi oleh ${recordedBy.ifBlank { "Pengurus" }}. " +
                "Sisa tanggungan takzir: $summaryText ($activeViolationCount catatan aktif)."
        } else {
            "Pembinaan \"$cleanTitle\" telah selesai diverifikasi oleh ${recordedBy.ifBlank { "Pengurus" }}. " +
                "Seluruh tanggungan takziran aktif ananda $resolvedName telah tuntas."
        }
        val notif = DisciplineNotification(
            id = "discnotif_done_${studentId}_${nowMillis}",
            studentId = studentId,
            nis = resolvedNis,
            studentName = resolvedName,
            className = resolvedClass,
            eventType = DisciplineNotificationEventType.SANCTION_COMPLETED.code,
            title = "Selesai Pembinaan: $resolvedName",
            message = message,
            activitySummary = summaryText,
            activeViolationCount = activeViolationCount,
            completedCount = completedCount,
            points = 0,
            statusLabel = "Selesai Pembinaan",
            recordedBy = recordedBy.ifBlank { currentUser?.name ?: "Pengurus Keamanan" },
            recordedByRole = recordedByRole.ifBlank { currentUser?.role?.title ?: "Pengurus" },
            date = dateText,
            timestamp = timeText,
            isRead = false,
            recordedAtMillis = nowMillis
        )
        recordNotifications(context, listOf(notif), currentUser)
        return notif
    }

    fun recordTakziranAssignedNotification(
        student: Student?,
        studentId: String,
        studentName: String,
        punishmentDescription: String,
        activitySummary: String,
        activeViolationCount: Int,
        completedCount: Int,
        recordedBy: String,
        recordedByRole: String,
        date: String,
        context: Context? = null,
        currentUser: UserProfile? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): DisciplineNotification? {
        if (studentId.isBlank()) return null
        val resolvedName = studentName.ifBlank { student?.fullName ?: "Santri" }
        val resolvedNis = student?.nis?.ifBlank { "-" } ?: "-"
        val resolvedClass = student?.className.orEmpty()
        val timeText = AttendanceTimeWindowHelper.formatCurrentWibTime()
        val dateText = date.ifBlank { AttendanceTimeWindowHelper.formatDateShort() }
        val summaryText = activitySummary.ifBlank { punishmentDescription }
        val message = "Penetapan takziran: $punishmentDescription" +
            if (activitySummary.isNotBlank()) " • Rekap Ketidakhadiran Takzir: $activitySummary." else "."
        val notif = DisciplineNotification(
            id = "discnotif_assign_${studentId}_${nowMillis}",
            studentId = studentId,
            nis = resolvedNis,
            studentName = resolvedName,
            className = resolvedClass,
            eventType = DisciplineNotificationEventType.TAKZIRAN_ASSIGNED.code,
            title = "Penetapan Takziran: $resolvedName",
            message = message,
            activitySummary = summaryText,
            activeViolationCount = activeViolationCount,
            completedCount = completedCount,
            points = 0,
            statusLabel = "Aktif Pembinaan",
            recordedBy = recordedBy.ifBlank { currentUser?.name ?: "Pengurus Keamanan" },
            recordedByRole = recordedByRole.ifBlank { currentUser?.role?.title ?: "Pengurus" },
            date = dateText,
            timestamp = timeText,
            isRead = false,
            recordedAtMillis = nowMillis
        )
        recordNotifications(context, listOf(notif), currentUser)
        return notif
    }

    fun recordNotifications(
        context: Context?,
        items: List<DisciplineNotification>,
        currentUser: UserProfile? = null
    ): List<DisciplineNotification> {
        val valid = items.filter { it.id.isNotBlank() && it.studentId.isNotBlank() }
        if (valid.isEmpty()) return emptyList()

        val existingById = _notifications.value.associateBy { it.id }.toMutableMap()
        val changedOrNew = mutableListOf<DisciplineNotification>()
        valid.forEach { notif ->
            val prev = existingById[notif.id]
            val sig = "${notif.eventType}|${notif.title}|${notif.activitySummary}|${notif.activeViolationCount}|${notif.completedCount}|${notif.statusLabel}"
            val prevSig = prev?.let { "${it.eventType}|${it.title}|${it.activitySummary}|${it.activeViolationCount}|${it.completedCount}|${it.statusLabel}" }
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
        remoteItems: List<DisciplineNotification>,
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

        val freshArrivals = mutableListOf<DisciplineNotification>()
        remoteItems.forEach { remote ->
            if (remote.id.isBlank() || remote.studentId.isBlank()) return@forEach
            val existing = mergedMap[remote.id]
            val resolvedRead = remote.isRead || (remote.id in locallyReadIds)
            val normalized = remote.copy(isRead = resolvedRead)
            val isNewArrival = !resolvedRead && (
                existing == null ||
                    existing.eventType != normalized.eventType ||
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
                description = "Pemberitahuan real-time rekap ketidakhadiran takziran dan penyelesaian pembinaan santri."
                enableVibration(true)
                setShowBadge(true)
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.createNotificationChannel(channel)
        }
    }

    private fun maybeNotifyGuardianLocally(
        context: Context,
        candidates: List<DisciplineNotification>,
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
        notification: DisciplineNotification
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
                action = ACTION_OPEN_DISCIPLINE_NOTIF
                data = Uri.parse("niswa://notification/discipline/${Uri.encode(notification.studentId)}")
                putExtra(EXTRA_STUDENT_ID, notification.studentId)
                putExtra(EXTRA_NOTIFICATION_ID, notification.id)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                ("discnotif_${notification.id}").hashCode(),
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val built = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(
                    if (notification.eventType == DisciplineNotificationEventType.SANCTION_COMPLETED.code) {
                        android.R.drawable.ic_dialog_info
                    } else {
                        android.R.drawable.ic_dialog_alert
                    }
                )
                .setContentTitle(notification.title)
                .setContentText(notification.activitySummary.ifBlank { notification.statusLabel })
                .setStyle(NotificationCompat.BigTextStyle().bigText(notification.message))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            NotificationManagerCompat.from(context).notify(
                ("discnotif_push_${notification.id}").hashCode(),
                built
            )
        }
    }

    private fun pushToFirestore(
        context: Context,
        items: List<DisciplineNotification>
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
                        "className" to item.className,
                        "eventType" to item.eventType,
                        "title" to item.title,
                        "message" to item.message,
                        "activitySummary" to item.activitySummary,
                        "activeViolationCount" to item.activeViolationCount,
                        "completedCount" to item.completedCount,
                        "points" to item.points,
                        "statusLabel" to item.statusLabel,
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
                    Log.w("DisciplineNotif", "Gagal sync discipline_notifications ke Firestore: ${e.message}")
                }
            }
        }.onFailure { e ->
            Log.w("DisciplineNotif", "Gagal menyiapkan batch discipline_notifications: ${e.message}")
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
                    Log.w("DisciplineNotif", "Gagal batch update isRead discipline_notifications: ${e.message}")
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
                    Log.w("DisciplineNotif", "Gagal membersihkan discipline_notifications kadaluarsa di Firestore: ${e.message}")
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

    private fun persistCache(context: Context?, list: List<DisciplineNotification>) {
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

    private fun serializeNotificationsJson(list: List<DisciplineNotification>): String {
        val arr = JSONArray()
        list.forEach { item ->
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("studentId", item.studentId)
            obj.put("nis", item.nis)
            obj.put("studentName", item.studentName)
            obj.put("className", item.className)
            obj.put("eventType", item.eventType)
            obj.put("title", item.title)
            obj.put("message", item.message)
            obj.put("activitySummary", item.activitySummary)
            obj.put("activeViolationCount", item.activeViolationCount)
            obj.put("completedCount", item.completedCount)
            obj.put("points", item.points)
            obj.put("statusLabel", item.statusLabel)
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

    private fun parseNotificationsJson(raw: String): List<DisciplineNotification> {
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val studentId = obj.optString("studentId")
                    if (id.isBlank() || studentId.isBlank()) continue
                    add(
                        DisciplineNotification(
                            id = id,
                            studentId = studentId,
                            nis = obj.optString("nis", "-"),
                            studentName = obj.optString("studentName", "Santri"),
                            className = obj.optString("className", ""),
                            eventType = obj.optString("eventType", DisciplineNotificationEventType.TAKZIRAN_RECAP.code),
                            title = obj.optString("title", "Info Takziran"),
                            message = obj.optString("message", ""),
                            activitySummary = obj.optString("activitySummary", ""),
                            activeViolationCount = obj.optInt("activeViolationCount", 0),
                            completedCount = obj.optInt("completedCount", 0),
                            points = obj.optInt("points", 0),
                            statusLabel = obj.optString("statusLabel", "Aktif Pembinaan"),
                            recordedBy = obj.optString("recordedBy", "Pengurus Keamanan"),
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
