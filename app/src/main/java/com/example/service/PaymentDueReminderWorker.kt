package com.example.service

import android.content.Context
import androidx.work.*
import com.example.data.model.Invoice
import com.example.data.model.InvoiceStatus
import com.example.data.repository.SimpRepository
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

/**
 * Background WorkManager Worker yang secara periodik (setiap 12 jam) memeriksa
 * seluruh tagihan syahriah santri dan memicu push notification jika terdapat
 * tagihan yang belum lunas dan mendekati batas jatuh tempo.
 */
class PaymentDueReminderWorker(
    context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val repository = SimpRepository.getInstance(applicationContext)
            var invoices = repository.invoices.value

            // Fallback pertama ke Room Database lokal agar pekerja latar tetap akurat saat offline
            if (invoices.isEmpty()) {
                invoices = runCatching {
                    com.example.data.local.AppDatabase
                        .getDatabase(applicationContext)
                        .invoiceDao()
                        .getAllInvoicesSync()
                        .map { it.toDomain() }
                }.getOrDefault(emptyList())
            }

            // Fallback kedua ke Firestore named database jika Room belum terisi
            if (invoices.isEmpty()) {
                invoices = fetchInvoicesFromFirestore()
            }

            if (invoices.isNotEmpty()) {
                PaymentDueReminderNotificationService.instance.evaluateAndNotifyDueInvoices(
                    context = applicationContext,
                    invoices = invoices,
                    forceNotify = false
                )
            }
            Result.success()
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (_: Throwable) {
            Result.retry()
        }
    }

    private suspend fun fetchInvoicesFromFirestore(): List<Invoice> {
        return try {
            val dbId = runCatching {
                applicationContext.getString(com.example.R.string.firestore_database_id).trim()
            }.getOrDefault("")
            if (dbId.isBlank() || dbId == "(default)") return emptyList()
            val firestore = FirebaseFirestore.getInstance(dbId)
            val snapshot = firestore
                .collection("invoices")
                .limit(100)
                .get()
                .await()

            snapshot.documents.mapNotNull { doc ->
                val id = doc.getString("id") ?: doc.id
                val studentId = doc.getString("studentId") ?: ""
                val title = doc.getString("title") ?: return@mapNotNull null
                val statusStr = doc.getString("status") ?: "BELUM_LUNAS"
                val status = runCatching { InvoiceStatus.valueOf(statusStr) }
                    .getOrDefault(InvoiceStatus.BELUM_LUNAS)

                Invoice(
                    id = id,
                    invoiceNumber = doc.getString("invoiceNumber") ?: id,
                    studentId = studentId,
                    studentName = doc.getString("studentName") ?: "Santri",
                    guardianName = doc.getString("guardianName") ?: "Wali Santri",
                    title = title,
                    category = doc.getString("category") ?: "Syahriah Bulanan",
                    amount = doc.getLong("amount") ?: 0L,
                    paidAmount = doc.getLong("paidAmount") ?: 0L,
                    dueDate = doc.getString("dueDate") ?: "Hari ini",
                    createdAt = doc.getString("createdAt") ?: "Hari ini",
                    status = status,
                    description = doc.getString("description") ?: ""
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        const val WORK_NAME = "SIMP_PAYMENT_DUE_PERIODIC_WORK"

        /**
         * Mendaftarkan jadwal pemeriksaan rutin latar belakang setiap 12 jam ke WorkManager.
         */
        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                .build()

            val periodicRequest = PeriodicWorkRequestBuilder<PaymentDueReminderWorker>(
                12, TimeUnit.HOURS,
                1, TimeUnit.HOURS // 1-hour flex window
            )
                .setConstraints(constraints)
                .addTag("PAYMENT_DUE_REMINDER")
                .build()

            runCatching {
                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    periodicRequest
                )
            }
        }
    }
}

