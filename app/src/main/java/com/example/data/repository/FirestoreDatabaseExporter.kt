package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.google.firebase.Timestamp
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.TreeMap

data class FirestoreExportResult(
    val success: Boolean,
    val file: File? = null,
    val fileName: String = "",
    val totalCollectionsRead: Int = 0,
    val totalDocumentsExported: Int = 0,
    val sha256Checksum: String = "",
    val failedCollections: List<String> = emptyList(),
    val credentialsRedacted: Boolean = true,
    val exportedAtEpochMs: Long = 0L,
    val message: String = ""
)

/**
 * Utilitas ekspor aman khusus Admin untuk mencadangkan seluruh koleksi dan subkoleksi
 * live Cloud Firestore ke berkas JSON lokal terkurung di penyimpanan internal aplikasi
 * sebelum melakukan penghapusan atau reset history Cloud.
 */
object FirestoreDatabaseExporter {

    private const val TAG = "FirestoreDbExporter"
    const val EXPORT_DIR_NAME = "firestore_exports"
    const val EXPORT_FORMAT_VERSION = "simp_firestore_full_export_v1"
    const val REDACTED_PLACEHOLDER = "[REDACTED]"
    const val PESANTREN_ROOT_COLLECTION = "pesantren_data"
    const val PESANTREN_ROOT_DOC_ID = "al_mustaqim"
    private const val COLLECTION_READ_TIMEOUT_MS = 20_000L

    /**
     * Seluruh koleksi root Firestore (operasional, keuangan, presensi, master, log, pengaturan)
     * disusun konsisten sesuai firestore.rules & CloudHistoryCleaner.
     */
    val ALL_ROOT_COLLECTIONS: List<String> = listOf(
        "absensi_madin",
        "announcements",
        "attendance_records",
        "audit_logs",
        "consulate_regions",
        "dapur_santri",
        "discipline_achievements",
        "discipline_violations",
        "dorm_rooms",
        "hafalan_records",
        "health_records",
        "institution_settings",
        "invoices",
        "jamaah_attendance",
        "kitab_list",
        "laundry_items",
        "leave_requests",
        "madin_attendance",
        "madin_classes",
        "madin_scores",
        "mudik_fleets",
        "mudik_passengers",
        "operational_expenses",
        "payment_gateway_transactions",
        "payment_proofs",
        "permanent_attendance_states",
        "piket_assignments",
        "pocket_money_audit_logs",
        "pocket_money_transactions",
        "receipts",
        "rfid_cards",
        "santri",
        "school_attendance",
        "students",
        "sync_devices",
        "takziran_list",
        "teachers",
        "transaksi_keuangan",
        "users",
        "wa_message_templates",
        "weekly_attendance_archives"
    )

    /**
     * Seluruh subkoleksi di bawah `pesantren_data/al_mustaqim`.
     */
    val ALL_PESANTREN_SUBCOLLECTIONS: List<String> = listOf(
        "attendance_notifications",
        "dapur_santri",
        "discipline_notifications",
        "discipline_records",
        "piket_schedules",
        "pocket_money_notifications",
        "pocket_money_policies",
        "student_pocket_money_limits",
        "students",
        "wa_message_templates"
    )

    private val SENSITIVE_EXACT_NORMALIZED_KEYS: Set<String> = setOf(
        "salt",
        "password",
        "passcode",
        "pin",
        "pinhash",
        "passwordhash",
        "studentpassword",
        "guardianpassword",
        "token",
        "fcmtoken",
        "idtoken",
        "accesstoken",
        "refreshtoken",
        "serverkey",
        "apikey",
        "secret",
        "secretkey",
        "signaturekey",
        "privatekey"
    )

    private val SAFE_FILENAME_CHARS_REGEX = Regex("[^a-zA-Z0-9._-]")

    private val sharedMoshi: Moshi by lazy {
        Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    }

    private val mapAdapter by lazy {
        val type = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        sharedMoshi.adapter<Map<String, Any?>>(type).serializeNulls().indent("  ")
    }

    fun getExportDirectory(context: Context): File =
        File(context.filesDir, EXPORT_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    fun listExportedJsonFiles(context: Context): List<File> {
        val dir = getExportDirectory(context)
        return (dir.listFiles()?.toList().orEmpty())
            .filter { it.isFile && it.name.endsWith(".json", ignoreCase = true) }
            .sortedByDescending { it.lastModified() }
    }

    fun resolveSafeExportFile(
        exportDir: File,
        requestedFileName: String? = null,
        epochMs: Long = System.currentTimeMillis()
    ): File {
        if (!exportDir.exists()) exportDir.mkdirs()
        val defaultName = buildDefaultFileName(epochMs)
        val rawName = requestedFileName?.trim()?.substringAfterLast('/')?.substringAfterLast('\\')
        val sanitizedBase = (rawName ?: defaultName)
            .replace("..", "_")
            .replace(SAFE_FILENAME_CHARS_REGEX, "_")
            .trimStart('.')
            .ifBlank { defaultName }
            .take(96)
        val finalName = if (sanitizedBase.endsWith(".json", ignoreCase = true)) {
            sanitizedBase
        } else {
            "$sanitizedBase.json"
        }

        val canonicalDir = exportDir.canonicalFile
        val candidate = File(canonicalDir, finalName)
        val canonicalCandidate = candidate.canonicalFile
        val expectedPrefix = canonicalDir.path + File.separator
        require(canonicalCandidate.path.startsWith(expectedPrefix)) {
            "Path ekspor tidak valid: keluar dari direktori terkurung."
        }
        return canonicalCandidate
    }

    fun buildDefaultFileName(epochMs: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Jakarta")
        }
        return "firestore_full_export_${fmt.format(Date(epochMs))}.json"
    }

    fun isSensitiveFieldKey(key: String): Boolean {
        val normalized = key.trim().lowercase(Locale.ROOT).replace("_", "").replace("-", "")
        if (normalized in SENSITIVE_EXACT_NORMALIZED_KEYS) return true
        // Salt PIN/password (mis. "salt", "pinSalt", "password_salt", "saltValue") wajib ikut
        // diredaksi: pasangan salt + hash memungkinkan brute-force offline PIN pendek.
        return normalized.endsWith("salt") ||
            normalized.startsWith("salt") ||
            normalized.endsWith("password") ||
            normalized.endsWith("passcode") ||
            normalized.endsWith("pinhash") ||
            normalized.endsWith("passwordhash") ||
            normalized.endsWith("secret") ||
            normalized.endsWith("secretkey") ||
            normalized.endsWith("apikey") ||
            normalized.endsWith("serverkey") ||
            normalized.endsWith("privatekey") ||
            normalized.endsWith("fcmtoken") ||
            normalized.endsWith("accesstoken") ||
            normalized.endsWith("refreshtoken")
    }

    fun sanitizeDocumentMap(
        raw: Map<String, Any?>,
        redactSensitiveCredentials: Boolean = true
    ): Map<String, Any?> {
        val sorted = TreeMap<String, Any?>()
        for ((key, value) in raw) {
            if (redactSensitiveCredentials && isSensitiveFieldKey(key)) {
                sorted[key] = REDACTED_PLACEHOLDER
            } else {
                sorted[key] = sanitizeValue(value, redactSensitiveCredentials)
            }
        }
        return sorted
    }

    fun sanitizeValue(
        value: Any?,
        redactSensitiveCredentials: Boolean = true
    ): Any? = when (value) {
        null -> null
        is Boolean, is Int, is Long, is Double, is Float, is String -> value
        is Number -> value.toDouble()
        is Timestamp -> formatUtcIso8601(value.toDate())
        is Date -> formatUtcIso8601(value)
        is GeoPoint -> TreeMap<String, Any?>().apply {
            put("_type", "geopoint")
            put("latitude", value.latitude)
            put("longitude", value.longitude)
        }
        is DocumentReference -> value.path
        is Blob -> TreeMap<String, Any?>().apply {
            put("_type", "blob_hex")
            put("hex", value.toBytes().joinToString("") { "%02x".format(it) })
        }
        is Map<*, *> -> {
            val nested = TreeMap<String, Any?>()
            value.entries.forEach { (k, v) ->
                val keyStr = k?.toString() ?: return@forEach
                if (redactSensitiveCredentials && isSensitiveFieldKey(keyStr)) {
                    nested[keyStr] = REDACTED_PLACEHOLDER
                } else {
                    nested[keyStr] = sanitizeValue(v, redactSensitiveCredentials)
                }
            }
            nested
        }
        is Iterable<*> -> value.map { sanitizeValue(it, redactSensitiveCredentials) }
        is Array<*> -> value.map { sanitizeValue(it, redactSensitiveCredentials) }
        else -> value.toString()
    }

    fun serializeExportEnvelopeToJson(
        actor: UserProfile,
        databaseId: String,
        rootCollectionsData: Map<String, Map<String, Map<String, Any?>>>,
        pesantrenRootDocData: Map<String, Any?>?,
        pesantrenSubcollectionsData: Map<String, Map<String, Map<String, Any?>>>,
        failedCollections: List<String>,
        redactSensitiveCredentials: Boolean,
        exportedAtEpochMs: Long = System.currentTimeMillis()
    ): String {
        val sortedRootCollections = TreeMap<String, Map<String, Map<String, Any?>>>()
        var totalDocuments = if (pesantrenRootDocData != null) 1 else 0

        rootCollectionsData.forEach { (colName, docsMap) ->
            val sortedDocs = TreeMap<String, Map<String, Any?>>()
            docsMap.forEach { (docId, fields) ->
                sortedDocs[docId] = sanitizeDocumentMap(fields, redactSensitiveCredentials)
                totalDocuments++
            }
            sortedRootCollections[colName] = sortedDocs
        }

        val sortedSubcollections = TreeMap<String, Map<String, Map<String, Any?>>>()
        pesantrenSubcollectionsData.forEach { (subName, docsMap) ->
            val sortedDocs = TreeMap<String, Map<String, Any?>>()
            docsMap.forEach { (docId, fields) ->
                sortedDocs[docId] = sanitizeDocumentMap(fields, redactSensitiveCredentials)
                totalDocuments++
            }
            sortedSubcollections["$PESANTREN_ROOT_COLLECTION/$PESANTREN_ROOT_DOC_ID/$subName"] = sortedDocs
        }

        val metadata = TreeMap<String, Any?>().apply {
            put("credentialsRedacted", redactSensitiveCredentials)
            put("databaseId", databaseId.ifBlank { "(default)" })
            put("exportedAtEpochMs", exportedAtEpochMs)
            put("exportedAtIsoUtc", formatUtcIso8601(Date(exportedAtEpochMs)))
            put("exportedByName", actor.name)
            put("exportedByRole", actor.role.name)
            put("exportedByUserId", actor.id)
            put("failedCollections", failedCollections.sorted())
            put("format", EXPORT_FORMAT_VERSION)
            put("rootCollectionsScanned", rootCollectionsData.size)
            put("subcollectionsScanned", pesantrenSubcollectionsData.size)
            put("totalDocuments", totalDocuments)
        }

        val envelope = TreeMap<String, Any?>().apply {
            put("metadata", metadata)
            if (pesantrenRootDocData != null) {
                put(
                    "pesantrenRootDocument",
                    mapOf(
                        "$PESANTREN_ROOT_COLLECTION/$PESANTREN_ROOT_DOC_ID" to sanitizeDocumentMap(
                            pesantrenRootDocData,
                            redactSensitiveCredentials
                        )
                    )
                )
            }
            put("pesantrenSubcollections", sortedSubcollections)
            put("rootCollections", sortedRootCollections)
        }

        return mapAdapter.toJson(envelope)
    }

    fun computeSha256Hex(content: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest(content.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun canExportDatabase(actor: UserProfile): Boolean =
        actor.role == UserRole.SUPER_ADMIN || actor.role == UserRole.ADMIN

    suspend fun exportAllCollectionsToLocalJson(
        db: FirebaseFirestore,
        context: Context,
        actor: UserProfile,
        hasFirebaseAuth: Boolean,
        databaseId: String,
        redactSensitiveCredentials: Boolean = true,
        customFileName: String? = null
    ): FirestoreExportResult {
        if (!canExportDatabase(actor)) {
            return FirestoreExportResult(
                success = false,
                credentialsRedacted = redactSensitiveCredentials,
                message = "Akses ditolak: Hanya Super Admin atau Admin Pesantren yang diizinkan mengekspor database Firestore."
            )
        }
        if (!hasFirebaseAuth) {
            return FirestoreExportResult(
                success = false,
                credentialsRedacted = redactSensitiveCredentials,
                message = "Akun Google Cloud belum terhubung. Masuk dengan Google terlebih dahulu sebelum mengekspor Firestore."
            )
        }

        val nowMs = System.currentTimeMillis()
        val failedCollections = mutableListOf<String>()
        val rootCollectionsData = LinkedHashMap<String, Map<String, Map<String, Any?>>>()
        var collectionsRead = 0

        for (colName in ALL_ROOT_COLLECTIONS) {
            val docs = readCollectionSafely(
                collectionRef = db.collection(colName),
                collectionLabel = colName,
                failedCollections = failedCollections
            )
            if (docs != null) {
                rootCollectionsData[colName] = docs
                collectionsRead++
            }
        }

        // Baca dokumen akar pesantren_data/al_mustaqim jika memiliki field
        val rootDocRef = db.collection(PESANTREN_ROOT_COLLECTION).document(PESANTREN_ROOT_DOC_ID)
        val pesantrenRootDocData: Map<String, Any?>? = try {
            withTimeout(COLLECTION_READ_TIMEOUT_MS) {
                val snap = rootDocRef.get().await()
                if (snap.exists()) snap.data else null
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Gagal membaca $PESANTREN_ROOT_COLLECTION/$PESANTREN_ROOT_DOC_ID: ${e.message}")
            failedCollections.add("$PESANTREN_ROOT_COLLECTION/$PESANTREN_ROOT_DOC_ID")
            null
        }

        val subcollectionsData = LinkedHashMap<String, Map<String, Map<String, Any?>>>()
        for (subName in ALL_PESANTREN_SUBCOLLECTIONS) {
            val label = "$PESANTREN_ROOT_COLLECTION/$PESANTREN_ROOT_DOC_ID/$subName"
            val docs = readCollectionSafely(
                collectionRef = rootDocRef.collection(subName),
                collectionLabel = label,
                failedCollections = failedCollections
            )
            if (docs != null) {
                subcollectionsData[subName] = docs
                collectionsRead++
            }
        }

        // Pastikan tidak menghasilkan ekspor kosong semu apabila seluruh koleksi gagal dibaca
        if (collectionsRead == 0 && failedCollections.isNotEmpty()) {
            return FirestoreExportResult(
                success = false,
                failedCollections = failedCollections,
                credentialsRedacted = redactSensitiveCredentials,
                exportedAtEpochMs = nowMs,
                message = "Gagal membaca seluruh koleksi Firestore (${failedCollections.size} koleksi gagal). Periksa koneksi dan hak akses admin."
            )
        }

        val jsonPayload = serializeExportEnvelopeToJson(
            actor = actor,
            databaseId = databaseId,
            rootCollectionsData = rootCollectionsData,
            pesantrenRootDocData = pesantrenRootDocData,
            pesantrenSubcollectionsData = subcollectionsData,
            failedCollections = failedCollections,
            redactSensitiveCredentials = redactSensitiveCredentials,
            exportedAtEpochMs = nowMs
        )
        val sha256 = computeSha256Hex(jsonPayload)

        val exportDir = getExportDirectory(context)
        val targetFile = resolveSafeExportFile(exportDir, customFileName, nowMs)
        val tempFile = File(exportDir.canonicalFile, "${targetFile.name}.tmp")
        require(tempFile.canonicalFile.path.startsWith(exportDir.canonicalFile.path + File.separator)) {
            "Path staging ekspor tidak valid."
        }

        try {
            tempFile.writeText(jsonPayload, Charsets.UTF_8)
            if (targetFile.exists()) targetFile.delete()
            val renamed = tempFile.renameTo(targetFile)
            if (!renamed) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
        } catch (e: Exception) {
            runCatching { tempFile.delete() }
            Log.e(TAG, "Gagal menulis berkas ekspor JSON Firestore", e)
            return FirestoreExportResult(
                success = false,
                failedCollections = failedCollections,
                credentialsRedacted = redactSensitiveCredentials,
                exportedAtEpochMs = nowMs,
                message = "Gagal menyimpan file ekspor lokal: ${e.localizedMessage ?: "Kesalahan I/O"}"
            )
        }

        val totalDocs = rootCollectionsData.values.sumOf { it.size } +
            subcollectionsData.values.sumOf { it.size } +
            (if (pesantrenRootDocData != null) 1 else 0)

        val warningSuffix = if (failedCollections.isEmpty()) {
            ""
        } else {
            " (${failedCollections.size} koleksi gagal dibaca: ${failedCollections.take(3).joinToString()})"
        }

        return FirestoreExportResult(
            success = true,
            file = targetFile,
            fileName = targetFile.name,
            totalCollectionsRead = collectionsRead,
            totalDocumentsExported = totalDocs,
            sha256Checksum = sha256,
            failedCollections = failedCollections,
            credentialsRedacted = redactSensitiveCredentials,
            exportedAtEpochMs = nowMs,
            message = "Ekspor Firestore selesai: $totalDocs dokumen dari $collectionsRead koleksi tersimpan ke ${targetFile.name}$warningSuffix."
        )
    }

    fun resolveConfinedExistingFile(exportDir: File, file: File): File? {
        return try {
            val canonicalDir = exportDir.canonicalFile
            val canonicalFile = file.canonicalFile
            val expectedPrefix = canonicalDir.path + File.separator
            if (canonicalFile.exists() && canonicalFile.isFile && canonicalFile.path.startsWith(expectedPrefix)) {
                canonicalFile
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun copyExportedFileToUri(context: Context, sourceFile: File, destinationUri: Uri): Result<Long> {
        val confined = resolveConfinedExistingFile(getExportDirectory(context), sourceFile)
            ?: return Result.failure(SecurityException("Berkas ekspor tidak ditemukan atau berada di luar direktori terkurung."))
        return try {
            val outStream = context.contentResolver.openOutputStream(destinationUri)
                ?: return Result.failure(IllegalStateException("Tidak dapat membuka tujuan penyimpanan perangkat."))
            val bytesWritten = confined.inputStream().use { input ->
                outStream.use { output ->
                    input.copyTo(output)
                }
            }
            Result.success(bytesWritten)
        } catch (e: Exception) {
            Log.e(TAG, "Gagal menyalin file ekspor ke URI tujuan", e)
            Result.failure(e)
        }
    }

    fun readExportPreview(exportDir: File, file: File, maxChars: Int = 8_000): String? {
        val confined = resolveConfinedExistingFile(exportDir, file) ?: return null
        return try {
            val sb = StringBuilder()
            confined.bufferedReader(Charsets.UTF_8).use { reader ->
                val buffer = CharArray(1024)
                while (sb.length < maxChars) {
                    val remaining = maxChars - sb.length
                    val read = reader.read(buffer, 0, minOf(buffer.size, remaining))
                    if (read <= 0) break
                    sb.append(buffer, 0, read)
                }
            }
            if (confined.length() > maxChars) {
                sb.append("\n\n... (pratinjau dibatasi hingga $maxChars karakter dari total ${confined.length()} byte)")
            }
            sb.toString()
        } catch (e: Exception) {
            Log.w(TAG, "Gagal membaca pratinjau ekspor JSON", e)
            null
        }
    }

    fun readExportPreview(context: Context, file: File, maxChars: Int = 8_000): String? =
        readExportPreview(getExportDirectory(context), file, maxChars)

    fun deleteExportedJsonFile(exportDir: File, file: File): Boolean {
        val confined = resolveConfinedExistingFile(exportDir, file) ?: return false
        if (!confined.name.endsWith(".json", ignoreCase = true)) return false
        return runCatching { confined.delete() }.getOrDefault(false)
    }

    fun deleteExportedJsonFile(context: Context, file: File): Boolean =
        deleteExportedJsonFile(getExportDirectory(context), file)

    fun shareExportedJsonFile(context: Context, file: File): Boolean {
        return try {
            val canonicalFile = resolveConfinedExistingFile(getExportDirectory(context), file)
                ?: return false
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                canonicalFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Backup JSON Firestore - ${canonicalFile.name}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Bagikan / Simpan File Ekspor Firestore")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Gagal membagikan file ekspor JSON", e)
            false
        }
    }

    private suspend fun readCollectionSafely(
        collectionRef: CollectionReference,
        collectionLabel: String,
        failedCollections: MutableList<String>
    ): Map<String, Map<String, Any?>>? {
        return try {
            withTimeout(COLLECTION_READ_TIMEOUT_MS) {
                val snapshot = collectionRef.get().await()
                val docs = LinkedHashMap<String, Map<String, Any?>>(snapshot.documents.size)
                snapshot.documents.forEach { doc ->
                    docs[doc.id] = doc.data ?: emptyMap()
                }
                docs
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Gagal membaca koleksi '$collectionLabel': ${e.message}")
            failedCollections.add(collectionLabel)
            null
        }
    }

    private fun formatUtcIso8601(date: Date): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(date)
    }
}
