package com.example.data.repository

import android.util.Log
import com.example.data.model.Student
import com.example.data.model.StudentRfidCard
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

data class CloudHistoryWipeOptions(
    val includeStudents: Boolean = false,
    val includeLocalBackupFiles: Boolean = true,
    val exportFirestoreBeforeReset: Boolean = false
)

data class CloudHistoryWipeResult(
    val success: Boolean,
    val deletedCloudDocs: Int = 0,
    val clearedCollections: Int = 0,
    val failedCollections: List<String> = emptyList(),
    val preWipeExportResult: FirestoreExportResult? = null,
    val message: String = ""
)

/**
 * Pembersih terpusat untuk seluruh data history transaksi, presensi, setoran, perizinan,
 * takziran, keuangan, notifikasi cloud, serta snapshot penuh (`sync_devices/cluster_full_snapshot`)
 * di Cloud Firestore agar tidak menimpa atau bertumpuk dengan data baru.
 */
object CloudHistoryCleaner {

    private const val BATCH_DELETE_LIMIT = 400L
    private const val FIRESTORE_DELETE_TIMEOUT_MS = 20_000L

    /**
     * Koleksi root yang berisi data history / transaksi / operasional dinamis.
     * Koleksi master statis (`users`, `teachers`, `kitab_list`, `madin_classes`, `dorm_rooms`,
     * `institution_settings`, `wa_message_templates`, `consulate_regions`, `mudik_fleets`) TIDAK dihapus.
     */
    val HISTORY_TOP_LEVEL_COLLECTIONS: List<String> = listOf(
        "attendance_records",
        "jamaah_attendance",
        "madin_attendance",
        "school_attendance",
        "absensi_madin",
        "permanent_attendance_states",
        "weekly_attendance_archives",
        "hafalan_records",
        "madin_scores",
        "pocket_money_transactions",
        "pocket_money_audit_logs",
        "transaksi_keuangan",
        "invoices",
        "payment_proofs",
        "payment_gateway_transactions",
        "receipts",
        "operational_expenses",
        "leave_requests",
        "discipline_violations",
        "discipline_achievements",
        "takziran_list",
        "health_records",
        "laundry_items",
        "piket_assignments",
        "mudik_passengers",
        "announcements",
        "dapur_santri",
        "audit_logs"
    )

    /**
     * Subkoleksi bersama di `pesantren_data/al_mustaqim/...` yang menyimpan history operasional & notifikasi.
     */
    val HISTORY_PESANTREN_SUBCOLLECTIONS: List<String> = listOf(
        "attendance_notifications",
        "discipline_records",
        "discipline_notifications",
        "pocket_money_notifications",
        "dapur_santri",
        "piket_schedules"
    )

    /**
     * Koleksi master santri & kartu RFID yang hanya ikut dihapus bila user memilih Reset Total.
     */
    val STUDENT_TOP_LEVEL_COLLECTIONS: List<String> = listOf(
        "students",
        "santri",
        "rfid_cards"
    )

    val STUDENT_PESANTREN_SUBCOLLECTIONS: List<String> = listOf(
        "students",
        "student_pocket_money_limits"
    )

    fun resolveTargetTopLevelCollections(includeStudents: Boolean): List<String> =
        if (includeStudents) HISTORY_TOP_LEVEL_COLLECTIONS + STUDENT_TOP_LEVEL_COLLECTIONS
        else HISTORY_TOP_LEVEL_COLLECTIONS

    fun resolveTargetPesantrenSubcollections(includeStudents: Boolean): List<String> =
        if (includeStudents) HISTORY_PESANTREN_SUBCOLLECTIONS + STUDENT_PESANTREN_SUBCOLLECTIONS
        else HISTORY_PESANTREN_SUBCOLLECTIONS

    /**
     * Mereset field riwayat/akumulasi transaksi pada daftar santri yang dipertahankan
     * agar saldo uang saku, hutang, dan capaian hafalan kembali bersih ke nol setelah history dihapus.
     */
    fun resetStudentTransactionalFields(students: List<Student>): List<Student> =
        students.map { st ->
            st.copy(
                pocketMoney = 0L,
                debtAmount = 0L,
                currentJuz = 0.0
            )
        }

    fun resetRfidCardTransactionalFields(cards: Map<String, StudentRfidCard>): Map<String, StudentRfidCard> =
        cards.mapValues { (_, card) ->
            card.copy(
                todaySpentAmount = 0L,
                lastSpentDate = "",
                lastLowBalanceNotifiedAmount = 0L,
                lastTransactionAt = "-"
            )
        }

    suspend fun deleteCollectionDocumentsInBatches(
        colRef: CollectionReference,
        batchSize: Long = BATCH_DELETE_LIMIT
    ): Int {
        var deletedTotal = 0
        while (true) {
            val snapshot = withTimeout(FIRESTORE_DELETE_TIMEOUT_MS) {
                colRef.limit(batchSize).get().await()
            }
            if (snapshot.isEmpty) break
            val batch = colRef.firestore.batch()
            snapshot.documents.forEach { doc ->
                batch.delete(doc.reference)
            }
            withTimeout(FIRESTORE_DELETE_TIMEOUT_MS) {
                batch.commit().await()
            }
            deletedTotal += snapshot.size()
            if (snapshot.size() < batchSize) break
        }
        return deletedTotal
    }

    suspend fun wipeCloudCollections(
        db: FirebaseFirestore,
        options: CloudHistoryWipeOptions
    ): CloudHistoryWipeResult {
        var totalDeleted = 0
        var clearedCollections = 0
        val failedCollections = mutableListOf<String>()

        val topLevel = resolveTargetTopLevelCollections(options.includeStudents)
        for (colName in topLevel) {
            try {
                val count = deleteCollectionDocumentsInBatches(db.collection(colName))
                totalDeleted += count
                clearedCollections++
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                // audit_logs delete hanya diizinkan untuk Super Admin; jangan hentikan koleksi lain
                val isExpectedAuditRestriction = colName == "audit_logs" &&
                    e is FirebaseFirestoreException &&
                    e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
                if (!isExpectedAuditRestriction) {
                    failedCollections.add(colName)
                }
                Log.w("CloudHistoryCleaner", "Gagal membersihkan koleksi $colName: ${e.message}")
            }
        }

        val alMustaqimDoc = db.collection("pesantren_data").document("al_mustaqim")
        val subcollections = resolveTargetPesantrenSubcollections(options.includeStudents)
        for (subName in subcollections) {
            try {
                val count = deleteCollectionDocumentsInBatches(alMustaqimDoc.collection(subName))
                totalDeleted += count
                clearedCollections++
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                failedCollections.add("pesantren_data/al_mustaqim/$subName")
                Log.w("CloudHistoryCleaner", "Gagal membersihkan subkoleksi $subName: ${e.message}")
            }
        }

        val success = failedCollections.isEmpty()
        val message = if (success) {
            "Berhasil menghapus $totalDeleted data history dari $clearedCollections koleksi Cloud."
        } else {
            "Menghapus $totalDeleted data history ($clearedCollections koleksi berhasil, ${failedCollections.size} koleksi terkendala: ${failedCollections.joinToString(", ")})."
        }

        return CloudHistoryWipeResult(
            success = success,
            deletedCloudDocs = totalDeleted,
            clearedCollections = clearedCollections,
            failedCollections = failedCollections,
            message = message
        )
    }
}
