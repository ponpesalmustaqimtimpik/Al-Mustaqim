package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.local.AppDatabase
import com.example.data.local.entity.InvoiceEntity
import com.example.data.local.entity.MonthlyFeeTariffEntity
import com.example.data.model.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.atomic.AtomicBoolean

class BillingFinanceRepository(
    private val core: SimpRepository,
    private val pocketMoneyRepo: PocketMoneyRepository
) {
    internal val _invoices = MutableStateFlow<List<Invoice>>(emptyList())
    val invoices: StateFlow<List<Invoice>> = _invoices.asStateFlow()

    internal val _transactions = MutableStateFlow<List<PaymentTransaction>>(emptyList())
    val transactions: StateFlow<List<PaymentTransaction>> = _transactions.asStateFlow()

    internal val _paymentGatewayTransactions = MutableStateFlow<List<PaymentGatewayTransaction>>(emptyList())
    val paymentGatewayTransactions: StateFlow<List<PaymentGatewayTransaction>> = _paymentGatewayTransactions.asStateFlow()

    internal val _autoSettledGatewayTx = MutableStateFlow<PaymentGatewayTransaction?>(null)
    val autoSettledGatewayTx: StateFlow<PaymentGatewayTransaction?> = _autoSettledGatewayTx.asStateFlow()
    internal val notifiedAutoSettledOrderIds = mutableSetOf<String>()

    internal val _receipts = MutableStateFlow<List<Receipt>>(emptyList())
    val receipts: StateFlow<List<Receipt>> = _receipts.asStateFlow()

    internal val _monthlyFeeConfig = MutableStateFlow(MonthlyFeeConfig())
    val monthlyFeeConfig: StateFlow<MonthlyFeeConfig> = _monthlyFeeConfig.asStateFlow()

    // FINANCE BILLING & BUKTI PEMBAYARAN
    internal val _paymentProofs = MutableStateFlow<List<PaymentProofSubmission>>(emptyList())
    val paymentProofs: StateFlow<List<PaymentProofSubmission>> = _paymentProofs.asStateFlow()

    // BUKU KAS OPERASIONAL DAPUR & PESANTREN
    internal val _operationalExpenses = MutableStateFlow<List<OperationalExpense>>(emptyList())
    val operationalExpenses: StateFlow<List<OperationalExpense>> = _operationalExpenses.asStateFlow()

    internal val dirtyInvoicesRoom = AtomicBoolean(false)

    internal fun seedInitialData() {
        _invoices.value = emptyList()
        _receipts.value = emptyList()
        _operationalExpenses.value = emptyList()
        _paymentProofs.value = emptyList()
    }

    fun consumeAutoSettledGatewayEvent() {
        _autoSettledGatewayTx.value = null
    }

    // Invoicing
    fun createInvoice(invoice: Invoice) {
        _invoices.value = listOf(invoice) + _invoices.value
        persistInvoicesToRoom(listOf(invoice))
        core.addAuditLog(
            core._currentUser.value.name,
            core._currentUser.value.role.title,
            "INVOICE_CREATED",
            "Menerbitkan tagihan ${invoice.invoiceNumber} sebesar Rp ${SimpRepository.formatRupiah(invoice.amount)}"
        )
        syncInvoiceToCloud(invoice)
        core.triggerAutoSyncSnapshot("Auto-sync tagihan baru: ${invoice.invoiceNumber}")
    }

    /**
     * Konfigurasi tarif bulanan oleh Bendahara Pesantren (tersinkronisasi ke Cloud Firestore).
     */
    fun updateMonthlyFeeConfig(config: MonthlyFeeConfig) {
        _monthlyFeeConfig.value = config
        syncMonthlyTariffToCloud(config)
        core.addAuditLog(
            actor = core._currentUser.value.name,
            role = core._currentUser.value.role.title,
            actionType = "MONTHLY_FEE_CONFIG_UPDATED",
            description = "Memperbarui tarif iuran bulanan ${config.monthYearLabel}: Total Rp ${SimpRepository.formatRupiah(config.totalMonthlyFee)}"
        )
        core.triggerAutoSyncSnapshot("Auto-sync tarif bulanan: ${config.monthYearLabel}")
    }

    /**
     * Menyimpan tarif iuran bulanan ke Database Room secara lokal dan permanen serta menyinkronkannya ke Firestore.
     */
    suspend fun saveTariffToRoom(context: Context? = core.appContext, entity: MonthlyFeeTariffEntity) {
        val ctx = context?.applicationContext ?: core.appContext ?: return
        withContext(Dispatchers.IO) {
            val db = AppDatabase.getDatabase(ctx)
            db.monthlyFeeTariffDao().insertOrUpdateTariff(entity)
            val updatedConfig = MonthlyFeeConfig(
                id = "cfg_tariff_${entity.id}",
                targetMonth = entity.effectiveMonth,
                targetYear = entity.effectiveYear,
                uangMakan = entity.uangMakan,
                infaqSekolah = entity.infaqSekolah,
                kasKamar = entity.kasKamar,
                cateringAsrama = entity.uangMakan,
                madinKitab = entity.infaqSekolah,
                healthCleanliness = entity.kasKamar,
                dueDate = entity.dueDate,
                notes = entity.notes
            )
            withContext(Dispatchers.Main.immediate) {
                _monthlyFeeConfig.value = updatedConfig
            }
            syncMonthlyTariffToCloud(updatedConfig)
            core.addAuditLog(
                actor = entity.updatedBy,
                role = "Bendahara",
                actionType = "ROOM_TARIFF_UPDATED",
                description = "Menyimpan tarif ke Database Room & Cloud: Uang Makan Rp ${SimpRepository.formatRupiah(entity.uangMakan)}, Infaq Rp ${SimpRepository.formatRupiah(entity.infaqSekolah)}, Kas Rp ${SimpRepository.formatRupiah(entity.kasKamar)}. Total: Rp ${SimpRepository.formatRupiah(entity.totalTariff)}"
            )
            core.triggerAutoSyncSnapshot("Auto-sync tarif Room: ${updatedConfig.monthYearLabel}")
        }
    }

    /**
     * Memuat tarif iuran bulanan dari Database Room jika ada record yang tersimpan.
     */
    suspend fun loadTariffFromRoom(context: Context? = core.appContext) {
        val ctx = context?.applicationContext ?: core.appContext ?: return
        withContext(Dispatchers.IO) {
            try {
                val db = AppDatabase.getDatabase(ctx)
                val entity = db.monthlyFeeTariffDao().getActiveTariffSync()
                if (entity != null) {
                    val loadedConfig = MonthlyFeeConfig(
                        id = "cfg_tariff_${entity.id}",
                        targetMonth = entity.effectiveMonth,
                        targetYear = entity.effectiveYear,
                        uangMakan = entity.uangMakan,
                        infaqSekolah = entity.infaqSekolah,
                        kasKamar = entity.kasKamar,
                        cateringAsrama = entity.uangMakan,
                        madinKitab = entity.infaqSekolah,
                        healthCleanliness = entity.kasKamar,
                        dueDate = entity.dueDate,
                        notes = entity.notes
                    )
                    withContext(Dispatchers.Main.immediate) {
                        _monthlyFeeConfig.value = loadedConfig
                    }
                }
            } catch (_: Exception) {
                // Fallback graceful
            }
        }
    }

    fun syncMonthlyTariffToCloud(config: MonthlyFeeConfig) {
        if (!core._autoSyncState.value.isAutoSyncEnabled) return
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = core.getNamedFirestore() ?: return
        val data = mapOf(
            "id" to config.id,
            "targetMonth" to config.targetMonth,
            "targetYear" to config.targetYear,
            "uangMakan" to config.uangMakan,
            "infaqSekolah" to config.infaqSekolah,
            "kasKamar" to config.kasKamar,
            "totalMonthlyFee" to config.totalMonthlyFee,
            "dueDate" to config.dueDate,
            "notes" to config.notes,
            "targetClass" to config.targetClass,
            "updatedBy" to core._currentUser.value.name,
            "updatedAt" to System.currentTimeMillis(),
            "serverTimestamp" to FieldValue.serverTimestamp()
        )
        runCatching {
            db.collection("institution_settings").document("monthly_tariff").set(data, SetOptions.merge())
        }
    }

    /**
     * Batch generator tagihan bulanan oleh Bendahara.
     * Menerbitkan tagihan resmi ke santri aktif berdasarkan jenjang target dan rincian komponen biaya yang ditentukan bendahara.
     */
    fun generateMonthlyInvoicesBatch(config: MonthlyFeeConfig, targetClass: String = "Semua Jenjang"): Int {
        _monthlyFeeConfig.value = config
        val activeStudents = core._students.value.filter { it.status.equals("Aktif", ignoreCase = true) }
        val eligibleStudents = if (targetClass == "Semua Jenjang") {
            activeStudents
        } else {
            activeStudents.filter { st ->
                when (targetClass) {
                    "Jenjang Ula (SMP)" -> st.className.contains("Ula", ignoreCase = true) || st.className.contains("MTs", ignoreCase = true) || st.className.contains("SMP", ignoreCase = true)
                    "Jenjang Wustho (SMA)" -> st.className.contains("Wustho", ignoreCase = true) || st.className.contains("MA", ignoreCase = true) || st.className.contains("SMA", ignoreCase = true)
                    "Jenjang Ulya/Mahasiswa" -> st.className.contains("Ulya", ignoreCase = true)
                    else -> true
                }
            }
        }

        var createdCount = 0
        val newInvoices = mutableListOf<Invoice>()
        val monthCode = when (config.targetMonth.lowercase()) {
            "januari" -> "01"
            "februari" -> "02"
            "maret" -> "03"
            "april" -> "04"
            "mei" -> "05"
            "juni" -> "06"
            "juli" -> "07"
            "agustus" -> "08"
            "september" -> "09"
            "oktober" -> "10"
            "november" -> "11"
            "desember" -> "12"
            else -> "11"
        }

        val existingInvoices = _invoices.value
        val nowStr = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())

        eligibleStudents.forEach { student ->
            val alreadyExists = existingInvoices.any { inv ->
                inv.studentId == student.id &&
                    inv.category == "Syahriah Bulanan" &&
                    inv.title.contains(config.targetMonth, ignoreCase = true) &&
                    inv.title.contains(config.targetYear.toString())
            }

            if (!alreadyExists) {
                val nisCode = student.nis.filter { it.isDigit() }.takeLast(4).ifEmpty { "0001" }
                val invNumber = "INV-SYAH-${config.targetYear}$monthCode-$nisCode"
                val studentInfaq = student.schoolInfaqAmount.takeIf { it > 0L } ?: config.infaqSekolah
                val studentTotalFee = config.uangMakan + studentInfaq + config.kasKamar
                val invoice = Invoice(
                    id = "inv_syah_${student.id}_${config.targetYear}$monthCode",
                    invoiceNumber = invNumber,
                    studentId = student.id,
                    studentName = student.fullName,
                    guardianName = student.guardianName,
                    title = "Syahriah & Asrama ${config.monthYearLabel}",
                    category = "Syahriah Bulanan",
                    amount = studentTotalFee,
                    paidAmount = 0L,
                    dueDate = config.dueDate,
                    createdAt = nowStr,
                    status = InvoiceStatus.BELUM_LUNAS,
                    description = "Rincian Iuran Resmi: Uang Makan Rp ${SimpRepository.formatRupiah(config.uangMakan)}, Infaq Sekolah Rp ${SimpRepository.formatRupiah(studentInfaq)}, Kas Kamar Rp ${SimpRepository.formatRupiah(config.kasKamar)}. Transfer ke Bank BRI Rek. 6042-01-032699-53-0 a.n. Diyah Mitakur Raifah."
                )
                newInvoices.add(invoice)
                createdCount++
            }
        }

        if (newInvoices.isNotEmpty()) {
            _invoices.value = newInvoices + _invoices.value
            persistInvoicesToRoom(newInvoices)
            newInvoices.forEach { syncInvoiceToCloud(it) }
            core.addAuditLog(
                actor = core._currentUser.value.name,
                role = "Bendahara",
                actionType = "BATCH_INVOICES_GENERATED",
                description = "Menerbitkan $createdCount tagihan bulanan ${config.monthYearLabel} (sesuai Infak Operasional Sekolah masing-masing santri)"
            )
            core.triggerAutoSyncSnapshot("Batch terbit $createdCount tagihan ${config.monthYearLabel}")
        }

        return createdCount
    }

    /**
     * Input penerimaan transferan masuk secara manual oleh Bendahara.
     * Mencatat mutasi bank masuk resmi, melunasi tagihan atau menambah saldo tabungan santri,
     * dan langsung menerbitkan Kuitansi Pembayaran Sah.
     */
    fun recordManualTransferReceiptByTreasurer(
        request: ManualTransferReceiptRequest,
        treasurerName: String = core._currentUser.value.name
    ): Receipt {
        val student = core._students.value.find { it.id == request.studentId }
        val studentName = student?.fullName ?: "Santri Al-Mustaqim"
        val guardianName = student?.guardianName ?: request.senderAccountName
        val nis = student?.nis ?: "2024.01.001"
        val nowStr = SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", Locale.getDefault()).format(Date())
        val receiptNumber = "KWT-TRF-${SimpleDateFormat("yyyyMM", Locale.getDefault()).format(Date())}-${(1000..9999).random()}"
        val transactionRef = request.bankReferenceNumber.ifBlank {
            "REF-MANUAL-${SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())}-${(1000..9999).random()}"
        }

        val matchedInvoice = if (!request.invoiceId.isNullOrBlank()) {
            _invoices.value.find { it.id == request.invoiceId }
        } else null

        val isTopUp = request.purposeType == "TOPUP_SALDO"

        if (isTopUp) {
            pocketMoneyRepo.topUpPocketMoneyViaDana(
                studentId = request.studentId,
                amount = request.amount,
                payerName = "${request.senderAccountName} (Manual Transfer ${request.paymentMethod.label})"
            )
        } else if (matchedInvoice != null) {
            val newPaid = (matchedInvoice.paidAmount + request.amount).coerceAtMost(matchedInvoice.amount)
            val newStatus = if (newPaid >= matchedInvoice.amount) InvoiceStatus.LUNAS else InvoiceStatus.SEBAGIAN
            _invoices.value = _invoices.value.map { inv ->
                if (inv.id == matchedInvoice.id) {
                    inv.copy(paidAmount = newPaid, status = newStatus)
                } else inv
            }
            _invoices.value.find { it.id == matchedInvoice.id }?.let {
                persistInvoicesToRoom(listOf(it))
                syncInvoiceToCloud(it)
            }
        }

        val invoiceNumber = matchedInvoice?.invoiceNumber ?: (if (isTopUp) "TOPUP-$nis" else "MANUAL-$nis")
        val paymentTitle = matchedInvoice?.title ?: (if (isTopUp) "Penerimaan Setoran Saldo Tabungan Santri" else "Pembayaran Syahriah / Transfer Langsung")

        val receipt = Receipt(
            receiptNumber = receiptNumber,
            transactionRef = transactionRef,
            invoiceNumber = invoiceNumber,
            studentName = studentName,
            studentNis = nis,
            guardianName = guardianName,
            paymentTitle = paymentTitle,
            amount = request.amount,
            paymentMethod = "${request.paymentMethod.label} (${request.senderBankName} -> ${request.targetPesantrenBank})",
            issuedDate = request.transferDate.ifBlank { nowStr },
            treasurerName = "$treasurerName (Bendahara)",
            notes = "Penerimaan transfer divalidasi & diinput manual oleh Bendahara Pesantren. No Ref Bank: $transactionRef. ${request.notes}"
        )

        _receipts.value = listOf(receipt) + _receipts.value
        syncReceiptToCloud(receipt)

        val proof = PaymentProofSubmission(
            id = "proof_manual_${UUID.randomUUID().toString().take(8)}",
            invoiceId = matchedInvoice?.id ?: (if (isTopUp) "topup_${request.studentId}" else "manual_pay"),
            invoiceTitle = paymentTitle,
            studentId = request.studentId,
            studentName = studentName,
            guardianName = guardianName,
            amount = request.amount,
            paymentMethod = "${request.paymentMethod.label} (Input Manual Bendahara)",
            senderAccountName = "${request.senderAccountName} (${request.senderBankName} Rek. ${request.senderAccountNumber})",
            transferDate = request.transferDate.ifBlank { nowStr },
            notes = request.notes,
            proofFileName = "bukti_manual_bendahara.jpg",
            proofImageUri = request.proofUri ?: "",
            danaReferenceId = transactionRef,
            proofPurposeType = if (isTopUp) "TOPUP_SALDO" else "TAGIHAN",
            autoVerifiedBySystem = true,
            status = PaymentProofStatus.DITERIMA,
            submittedAt = nowStr,
            verifiedBy = treasurerName
        )
        _paymentProofs.value = listOf(proof) + _paymentProofs.value
        syncPaymentProofToCloud(proof)

        core.addAuditLog(
            actor = treasurerName,
            role = "Bendahara",
            actionType = "MANUAL_TRANSFER_INPUT",
            description = "Input manual transfer ${request.paymentMethod.label} dari ${request.senderAccountName} (${request.senderBankName}) sebesar Rp ${SimpRepository.formatRupiah(request.amount)} untuk $studentName. Kuitansi: $receiptNumber"
        )
        core.triggerAutoSyncSnapshot("Auto-sync input transfer manual: $studentName")

        return receipt
    }

    // DANA & QRIS Payment Simulator
    fun initiateDanaPayment(invoice: Invoice, method: PaymentMethod, payerPhone: String): PaymentTransaction {
        val refNumber = "TRX-DANA-${SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())}-${(1000..9999).random()}"
        val idempotencyKey = UUID.randomUUID().toString()
        val qrPayload = "00020101021226670016ID.DANA.WWW01189360091100202699885204481453033605802ID5919PP AL-MUSTAQIM6008SEMARANG62${invoice.amount}6304E8A1"

        val transaction = PaymentTransaction(
            id = UUID.randomUUID().toString(),
            transactionRef = refNumber,
            invoiceId = invoice.id,
            invoiceTitle = invoice.title,
            studentName = invoice.studentName,
            payerName = core._currentUser.value.name,
            payerPhone = payerPhone,
            amount = invoice.remainingBalance,
            paymentMethod = method,
            status = PaymentStatus.PENDING,
            createdAt = SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", Locale.getDefault()).format(Date()),
            qrPayload = qrPayload,
            idempotencyKey = idempotencyKey
        )

        _transactions.value = listOf(transaction) + _transactions.value
        core.addAuditLog(
            core._currentUser.value.name,
            core._currentUser.value.role.title,
            "PAYMENT_INITIATED",
            "Memulai pembayaran ${method.label} untuk tagihan ${invoice.invoiceNumber}"
        )
        return transaction
    }

    fun completePayment(transactionId: String): Receipt? {
        val transaction = _transactions.value.find { it.id == transactionId } ?: return null
        val existingInvoice = _invoices.value.find { it.id == transaction.invoiceId }
        val isTopUpInvoice = transaction.invoiceId.startsWith("inv_topup_") ||
            transaction.invoiceTitle.contains("Top Up", ignoreCase = true) ||
            transaction.invoiceTitle.contains("Setoran", ignoreCase = true) ||
            transaction.invoiceTitle.contains("Setor", ignoreCase = true) ||
            existingInvoice?.category?.contains("Uang Saku", ignoreCase = true) == true

        val nowStr = SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", Locale.getDefault()).format(Date())
        val receiptNumber = "KWT-ALMUSTAQIM-${SimpleDateFormat("yyyyMM", Locale.getDefault()).format(Date())}-${(1000..9999).random()}"

        _transactions.value = _transactions.value.map {
            if (it.id == transactionId) {
                it.copy(
                    status = PaymentStatus.SUCCESS,
                    paidAt = nowStr,
                    receiptNumber = receiptNumber
                )
            } else it
        }

        val studentIdFromTopUp = transaction.invoiceId.removePrefix("inv_topup_")
        val student = core._students.value.find {
            it.id == existingInvoice?.studentId ||
                it.id == studentIdFromTopUp ||
                it.fullName.equals(transaction.studentName, ignoreCase = true)
        } ?: core._students.value.firstOrNull()

        val studentId = existingInvoice?.studentId ?: student?.id ?: "san_001"
        val studentName = existingInvoice?.studentName ?: student?.fullName ?: transaction.studentName
        val guardianName = existingInvoice?.guardianName ?: student?.guardianName ?: transaction.payerName
        val nis = student?.nis ?: "2024.01.001"
        val invoiceNumber = existingInvoice?.invoiceNumber ?: "INV-TOPUP-$nis"

        if (isTopUpInvoice) {
            pocketMoneyRepo.topUpPocketMoneyViaDana(
                studentId = studentId,
                amount = transaction.amount,
                payerName = "${transaction.payerName} (${transaction.paymentMethod.providerName})"
            )
        } else if (existingInvoice != null) {
            if (transaction.paymentMethod == PaymentMethod.SALDO_TABUNGAN) {
                val availableBalance = pocketMoneyRepo.getStudentBalance(studentId)
                val debitAmount = transaction.amount.coerceAtMost(availableBalance)
                if (debitAmount > 0L) {
                    pocketMoneyRepo.withdrawPocketMoney(
                        studentId = studentId,
                        amount = debitAmount,
                        purpose = "Auto-Debit Pelunasan: ${existingInvoice.title} (${existingInvoice.invoiceNumber})",
                        recordedBy = "${transaction.payerName} (Auto-Debit Saldo)"
                    )
                }
            }

            val newPaid = (existingInvoice.paidAmount + transaction.amount).coerceAtMost(existingInvoice.amount)
            val newStatus = if (newPaid >= existingInvoice.amount) InvoiceStatus.LUNAS else InvoiceStatus.SEBAGIAN
            _invoices.value = _invoices.value.map {
                if (it.id == existingInvoice.id) {
                    it.copy(paidAmount = newPaid, status = newStatus)
                } else it
            }
            _invoices.value.find { it.id == existingInvoice.id }?.let {
                persistInvoicesToRoom(listOf(it))
                syncInvoiceToCloud(it)
            }
        }

        val activeTreasurerName = core._managedUsers.value
            .find { it.role == UserRole.TREASURER && it.isActive }
            ?.name?.takeIf { it.isNotBlank() }
            ?.let { if (it.contains("Bendahara", ignoreCase = true)) it else "$it (Bendahara)" }
            ?: "Usth. Diyah Mitakur Raifah (Bendahara)"
        val receipt = Receipt(
            receiptNumber = receiptNumber,
            transactionRef = transaction.transactionRef,
            invoiceNumber = invoiceNumber,
            studentName = studentName,
            studentNis = nis,
            guardianName = guardianName,
            paymentTitle = transaction.invoiceTitle,
            amount = transaction.amount,
            paymentMethod = "${transaction.paymentMethod.label} (${transaction.paymentMethod.providerName})",
            issuedDate = nowStr,
            treasurerName = activeTreasurerName,
            notes = if (isTopUpInvoice) {
                "Penerimaan Setoran Saldo DANA otomatis ditambahkan ke Buku Tabungan & Kartu RFID Santri."
            } else if (transaction.paymentMethod == PaymentMethod.SALDO_TABUNGAN) {
                "Tagihan lunas melalui pemotongan otomatis Saldo Buku Tabungan Santri."
            } else {
                "Transaksi sah dan terverifikasi secara instan melalui integrasi DANA Indonesia Al-Mustaqim."
            }
        )

        _receipts.value = listOf(receipt) + _receipts.value
        syncReceiptToCloud(receipt)
        core.addAuditLog(
            "Gateway DANA Indonesia",
            "Sistem",
            "PAYMENT_SUCCESS",
            "Pembayaran sukses ${transaction.transactionRef} ${SimpRepository.formatRupiah(transaction.amount)} diterbitkan kuitansi $receiptNumber"
        )
        core.triggerAutoSyncSnapshot("Auto-sync pembayaran DANA: $studentName")
        return receipt
    }

    internal fun syncPaymentProofToCloud(proof: PaymentProofSubmission) {
        core.ioScope.launch {
            try {
                val ctx = core.appContext
                val rawUri = proof.proofImageUri.trim()
                val remoteProofUrl: String? = when {
                    rawUri.isBlank() -> ""
                    rawUri.startsWith("https://", ignoreCase = true) ||
                        rawUri.startsWith("http://", ignoreCase = true) -> rawUri
                    ctx != null && !rawUri.startsWith("data:image", ignoreCase = true) -> {
                        val jpegBytes = com.example.ui.components.compressImageUriToJpegBytes(ctx, rawUri)
                        if (jpegBytes != null && jpegBytes.isNotEmpty()) {
                            runCatching {
                                val storageRef = com.google.firebase.storage.FirebaseStorage.getInstance()
                                    .reference
                                    .child("payment_proofs/${proof.id}.jpg")
                                val metadata = com.google.firebase.storage.StorageMetadata.Builder()
                                    .setContentType("image/jpeg")
                                    .build()
                                com.google.android.gms.tasks.Tasks.await(storageRef.putBytes(jpegBytes, metadata))
                                com.google.android.gms.tasks.Tasks.await(storageRef.downloadUrl).toString()
                            }.onFailure { err ->
                                Log.w(
                                    "SimpStorage",
                                    "Perangkat offline atau unggah bukti transfer ${proof.id} ke Firebase Storage gagal; fallback lokal dipertahankan.",
                                    err
                                )
                            }.getOrNull()
                        } else {
                            null
                        }
                    }
                    else -> null
                }

                if (!remoteProofUrl.isNullOrBlank() && remoteProofUrl != proof.proofImageUri) {
                    _paymentProofs.value = _paymentProofs.value.map {
                        if (it.id == proof.id) it.copy(proofImageUri = remoteProofUrl) else it
                    }
                }
                val data = hashMapOf<String, Any>(
                    "id" to proof.id,
                    "invoiceId" to proof.invoiceId,
                    "invoiceTitle" to proof.invoiceTitle,
                    "studentId" to proof.studentId,
                    "studentName" to proof.studentName,
                    "guardianName" to proof.guardianName,
                    "amount" to proof.amount,
                    "paymentMethod" to proof.paymentMethod,
                    "senderAccountName" to proof.senderAccountName,
                    "transferDate" to proof.transferDate,
                    "notes" to proof.notes,
                    "proofFileName" to proof.proofFileName,
                    "submittedAt" to proof.submittedAt,
                    "status" to proof.status.name,
                    "verifiedBy" to (proof.verifiedBy ?: ""),
                    "danaReferenceId" to proof.danaReferenceId,
                    "proofPurposeType" to proof.proofPurposeType,
                    "autoVerifiedBySystem" to proof.autoVerifiedBySystem,
                    "updatedAt" to System.currentTimeMillis()
                )
                if (remoteProofUrl != null) {
                    data["proofImageUri"] = remoteProofUrl
                }
                core.getNamedFirestore()?.collection("payment_proofs")?.document(proof.id)?.set(data, SetOptions.merge())
            } catch (e: Exception) {
                Log.w("BillingFinanceRepo", "Gagal menyinkronkan bukti pembayaran ke Firestore", e)
            }
        }
    }

    // Payment Proof Upload & Verification + Automatic Balance Addition/Deduction
    fun submitPaymentProof(proof: PaymentProofSubmission) {
        _paymentProofs.value = listOf(proof) + _paymentProofs.value
        syncPaymentProofToCloud(proof)

        core.addAuditLog(
            actor = proof.guardianName,
            role = "Wali Santri",
            actionType = "PAYMENT_PROOF_SUBMITTED",
            description = "Unggah bukti ${proof.paymentMethod} (${proof.proofPurposeType}) untuk ${proof.invoiceTitle} sebesar ${SimpRepository.formatRupiah(proof.amount)}"
        )
        if (proof.autoVerifiedBySystem) {
            verifyPaymentProof(
                proofId = proof.id,
                isApproved = true,
                verifiedBy = "Otomatisasi Sistem DANA & Bendahara"
            )
        } else {
            core.triggerAutoSyncSnapshot("Auto-sync bukti pembayaran: ${proof.studentName}")
        }
    }

    fun verifyPaymentProof(proofId: String, isApproved: Boolean, verifiedBy: String = "Bendahara") {
        val targetProof = _paymentProofs.value.find { it.id == proofId } ?: return
        if (targetProof.status == PaymentProofStatus.DITERIMA && isApproved) return

        val newStatus = if (isApproved) PaymentProofStatus.DITERIMA else PaymentProofStatus.DITOLAK
        _paymentProofs.value = _paymentProofs.value.map {
            if (it.id == proofId) it.copy(status = newStatus, verifiedBy = verifiedBy) else it
        }

        if (isApproved) {
            val nowStr = SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", Locale.getDefault()).format(Date())
            val receiptNumber = "KWT-DANA-${SimpleDateFormat("yyyyMM", Locale.getDefault()).format(Date())}-${(1000..9999).random()}"
            val refNumber = targetProof.danaReferenceId.ifBlank {
                "TRX-PRF-${SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())}-${(1000..9999).random()}"
            }
            val student = core._students.value.find { it.id == targetProof.studentId }
            val nis = student?.nis ?: "2024.01.001"

            val isTopUp = targetProof.proofPurposeType == "TOPUP_SALDO" ||
                targetProof.invoiceId.startsWith("topup_") ||
                targetProof.invoiceTitle.contains("Top Up", ignoreCase = true) ||
                targetProof.invoiceTitle.contains("Setoran", ignoreCase = true) ||
                targetProof.invoiceTitle.contains("Setor", ignoreCase = true)

            if (isTopUp) {
                pocketMoneyRepo.topUpPocketMoneyViaDana(
                    studentId = targetProof.studentId,
                    amount = targetProof.amount,
                    payerName = "${targetProof.senderAccountName} (${targetProof.paymentMethod})"
                )

                val receipt = Receipt(
                    receiptNumber = receiptNumber,
                    transactionRef = refNumber,
                    invoiceNumber = "TOPUP-$nis",
                    studentName = targetProof.studentName,
                    studentNis = nis,
                    guardianName = targetProof.guardianName,
                    paymentTitle = targetProof.invoiceTitle,
                    amount = targetProof.amount,
                    paymentMethod = "${targetProof.paymentMethod} (Terverifikasi)",
                    issuedDate = nowStr,
                    treasurerName = "$verifiedBy (Bendahara)",
                    notes = "Bukti Setoran Saldo DANA disetujui. Saldo tabungan & kartu RFID santri bertambah otomatis sebesar ${SimpRepository.formatRupiah(targetProof.amount)}."
                )
                _receipts.value = listOf(receipt) + _receipts.value
                syncReceiptToCloud(receipt)
            } else {
                if (targetProof.paymentMethod.contains("Saldo Tabungan", ignoreCase = true)) {
                    val availableBal = pocketMoneyRepo.getStudentBalance(targetProof.studentId)
                    val deductAmt = targetProof.amount.coerceAtMost(availableBal)
                    if (deductAmt > 0L) {
                        pocketMoneyRepo.withdrawPocketMoney(
                            studentId = targetProof.studentId,
                            amount = deductAmt,
                            purpose = "Auto-Debit Tagihan: ${targetProof.invoiceTitle}",
                            recordedBy = verifiedBy
                        )
                    }
                }

                var matchedInvoiceNumber = "INV-${targetProof.invoiceId.uppercase()}"
                _invoices.value = _invoices.value.map { inv ->
                    if (inv.id == targetProof.invoiceId) {
                        matchedInvoiceNumber = inv.invoiceNumber
                        val newPaid = (inv.paidAmount + targetProof.amount).coerceAtMost(inv.amount)
                        val invStatus = if (newPaid >= inv.amount) InvoiceStatus.LUNAS else InvoiceStatus.SEBAGIAN
                        inv.copy(status = invStatus, paidAmount = newPaid)
                    } else inv
                }
                _invoices.value.find { it.id == targetProof.invoiceId }?.let {
                    persistInvoicesToRoom(listOf(it))
                    syncInvoiceToCloud(it)
                }

                val receipt = Receipt(
                    receiptNumber = receiptNumber,
                    transactionRef = refNumber,
                    invoiceNumber = matchedInvoiceNumber,
                    studentName = targetProof.studentName,
                    studentNis = nis,
                    guardianName = targetProof.guardianName,
                    paymentTitle = targetProof.invoiceTitle,
                    amount = targetProof.amount,
                    paymentMethod = "${targetProof.paymentMethod} (Bukti Terverifikasi)",
                    issuedDate = nowStr,
                    treasurerName = "$verifiedBy (Bendahara)",
                    notes = "Bukti pembayaran terverifikasi sah oleh $verifiedBy. Tagihan otomatis diperbarui menjadi LUNAS."
                )
                _receipts.value = listOf(receipt) + _receipts.value
                syncReceiptToCloud(receipt)
            }
            _paymentProofs.value.find { it.id == proofId }?.let { syncPaymentProofToCloud(it) }
            core.triggerAutoSyncSnapshot("Auto-sync verifikasi pembayaran: ${targetProof.studentName}")
        }

        core.addAuditLog(
            actor = verifiedBy,
            role = "Bendahara",
            actionType = "PAYMENT_PROOF_VERIFIED",
            description = "Verifikasi bukti pembayaran ID $proofId (${targetProof.invoiceTitle}): ${newStatus.label}"
        )
    }

    /**
     * Otomatisasi Pengurangan Saldo: Membayar tagihan santri secara otomatis dengan memotong
     * Saldo Tabungan / Uang Saku DANA santri.
     */
    fun payInvoiceWithPocketMoneyBalance(
        invoiceId: String,
        actorName: String = core._currentUser.value.name
    ): Receipt? {
        val invoice = _invoices.value.find { it.id == invoiceId } ?: return null
        if (invoice.status == InvoiceStatus.LUNAS) return null

        val availableBalance = pocketMoneyRepo.getStudentBalance(invoice.studentId)
        if (availableBalance <= 0L) return null

        val payAmount = invoice.remainingBalance.coerceAtMost(availableBalance)
        val transaction = initiateDanaPayment(
            invoice = invoice.copy(paidAmount = invoice.amount - payAmount),
            method = PaymentMethod.SALDO_TABUNGAN,
            payerPhone = "AUTO-DEBIT-${invoice.studentId}"
        )
        return completePayment(transaction.id)
    }

    /**
     * Otomatisasi Bendahara: Memotong saldo tabungan secara otomatis untuk semua tagihan aktif
     * yang santrinya memiliki saldo tabungan mencukupi (atau sebagian).
     */
    fun autoDebitAllEligibleInvoices(actorName: String = core._currentUser.value.name): Int {
        var processedCount = 0
        val unpaidInvoices = _invoices.value.filter { it.status != InvoiceStatus.LUNAS && it.remainingBalance > 0L }
        for (inv in unpaidInvoices) {
            val available = pocketMoneyRepo.getStudentBalance(inv.studentId)
            if (available > 0L) {
                val receipt = payInvoiceWithPocketMoneyBalance(inv.id, actorName)
                if (receipt != null) {
                    processedCount++
                }
            }
        }
        if (processedCount > 0) {
            core.addAuditLog(
                actor = actorName,
                role = core._currentUser.value.role.title,
                actionType = "AUTO_DEBIT_BATCH",
                description = "Otomatisasi potong saldo tabungan berhasil melunasi/mencicil $processedCount tagihan santri"
            )
        }
        return processedCount
    }

    /**
     * Otomatisasi Bendahara: Menyetujui seluruh bukti pembayaran & setoran uang saku yang berstatus
     * MENUNGGU_VERIFIKASI sekaligus dan memperbarui saldo/tagihan secara otomatis.
     */
    fun approveAllPendingPaymentProofs(verifiedBy: String = core._currentUser.value.name): Int {
        val pendingList = _paymentProofs.value.filter { it.status == PaymentProofStatus.MENUNGGU_VERIFIKASI }
        pendingList.forEach { proof ->
            verifyPaymentProof(proof.id, isApproved = true, verifiedBy = verifiedBy)
        }
        return pendingList.size
    }

    // BUKU KAS OPERASIONAL DAPUR & PESANTREN
    fun addOperationalExpense(expense: OperationalExpense) {
        _operationalExpenses.value = listOf(expense) + _operationalExpenses.value
        syncOperationalExpenseToCloud(expense)
        core.addAuditLog(
            actor = core._currentUser.value.name.ifBlank { "Bendahara" },
            role = core._currentUser.value.role.title,
            actionType = "ADD_OPERATIONAL_EXPENSE",
            description = "Catat Kas Operasional: ${expense.title} (${expense.category.label}) senilai ${SimpRepository.formatRupiah(expense.amount)}."
        )
        core.triggerAutoSyncSnapshot("Tambah pengeluaran kas operasional ${SimpRepository.formatRupiah(expense.amount)}")
    }

    /**
     * Upsert idempoten untuk pengeluaran kas operasional (mis. sinkronisasi otomatis dari modul DapurSantri).
     * Mengganti item ber-ID sama agar tidak terjadi duplikasi entri di Buku Kas Operasional.
     */
    fun upsertOperationalExpense(
        expense: OperationalExpense,
        recordAuditLog: Boolean = false
    ) {
        val existingIndex = _operationalExpenses.value.indexOfFirst { it.id == expense.id }
        val existing = if (existingIndex >= 0) _operationalExpenses.value[existingIndex] else null
        if (existing != null &&
            existing.amount == expense.amount &&
            existing.title == expense.title &&
            existing.notes == expense.notes &&
            existing.category == expense.category &&
            existing.fundSource == expense.fundSource
        ) {
            return
        }
        _operationalExpenses.value = listOf(expense) + _operationalExpenses.value.filterNot { it.id == expense.id }
        syncOperationalExpenseToCloud(expense)
        if (recordAuditLog) {
            core.addAuditLog(
                actor = core._currentUser.value.name.ifBlank { expense.recordedBy },
                role = core._currentUser.value.role.title,
                actionType = "SYNC_DAPUR_EXPENSE",
                description = "Sinkronisasi DapurSantri ke Kas Operasional: ${expense.title} senilai ${SimpRepository.formatRupiah(expense.amount)}."
            )
        }
        core.triggerAutoSyncSnapshot("Sinkronisasi kas operasional: ${expense.title}")
    }

    fun deleteOperationalExpense(id: String) {
        val target = _operationalExpenses.value.find { it.id == id } ?: return
        _operationalExpenses.value = _operationalExpenses.value.filterNot { it.id == id }
        runCatching {
            core.getNamedFirestore()?.collection("operational_expenses")?.document(id)?.delete()
        }
        core.addAuditLog(
            actor = core._currentUser.value.name.ifBlank { "Bendahara" },
            role = core._currentUser.value.role.title,
            actionType = "DELETE_OPERATIONAL_EXPENSE",
            description = "Hapus Kas Operasional: ${target.title} (${SimpRepository.formatRupiah(target.amount)})."
        )
        core.triggerAutoSyncSnapshot("Hapus pengeluaran operasional")
    }

    fun getOperationalCashflowSummary(): OperationalCashflowSummary {
        val totalSyahriyahIncome = _invoices.value.sumOf {
            if (it.status == InvoiceStatus.LUNAS) {
                it.paidAmount.takeIf { p -> p > 0L } ?: it.amount
            } else {
                it.paidAmount.coerceAtLeast(0L)
            }
        }

        val totalOperationalExpense = _operationalExpenses.value.sumOf { it.amount }
        val netBalance = totalSyahriyahIncome - totalOperationalExpense

        val categoryMap = _operationalExpenses.value
            .groupBy { it.category }
            .mapValues { entry -> entry.value.sumOf { it.amount } }

        return OperationalCashflowSummary(
            totalSyahriyahIncome = totalSyahriyahIncome,
            totalOperationalExpense = totalOperationalExpense,
            netBalance = netBalance,
            expenseByCategory = categoryMap
        )
    }

    fun getWeekly2rbMalamSeninPoolSummary(): Weekly2rbPoolSummary {
        return calculateWeekly2rbPoolSummary(
            transactions = pocketMoneyRepo._pocketMoneyTransactions.value,
            expenses = _operationalExpenses.value
        )
    }

    /**
     * Memulai checkout otomatis 100% melalui Cloud Functions (`createTransaction` / `checkout`).
     * Tidak ada simulasi pembayaran lokal di sini.
     */
    suspend fun createMidtransGatewayCheckout(
        invoice: Invoice,
        payerPhone: String,
        payerEmail: String = "",
        channel: GatewayChannel = GatewayChannel.SNAP_ALL
    ): Result<PaymentGatewayTransaction> {
        val resolvedEmail = payerEmail.trim().ifBlank {
            core._currentUser.value.email.takeIf { it.contains("@") }.orEmpty()
        }
        val result = com.example.service.PaymentGatewayService.instance.createGatewayCheckout(
            invoice = invoice,
            payerPhone = payerPhone,
            channel = channel,
            payerEmail = resolvedEmail
        )
        result.onSuccess { gwTx ->
            recordGatewayTransaction(gwTx)
        }
        return result
    }

    /**
     * Mengecek status transaksi Midtrans langsung ke backend Cloud Function dan merekonsiliasi
     * apabila berstatus SETTLEMENT.
     */
    suspend fun refreshMidtransGatewayStatus(
        orderId: String
    ): Result<Pair<GatewayTransactionStatus, Receipt?>> {
        val result = com.example.service.PaymentGatewayService.instance.fetchTransactionStatus(orderId)
        return result.map { status ->
            val receipt = reconcileSettledGatewayTransaction(orderId, status)
            status to receipt
        }
    }

    /**
     * Menyimpan transaksi checkout Payment Gateway baru (Midtrans Snap/QRIS/VA).
     */
    fun recordGatewayTransaction(tx: PaymentGatewayTransaction) {
        val merged = _paymentGatewayTransactions.value.filterNot { it.orderId == tx.orderId }
        _paymentGatewayTransactions.value = listOf(tx) + merged
        syncPaymentGatewayTransactionToCloud(tx)
        core.addAuditLog(
            actor = core._currentUser.value.name.ifBlank { "Wali / Sistem" },
            role = core._currentUser.value.role.title,
            actionType = "PAYMENT_GATEWAY_CHECKOUT",
            description = "Membuat sesi ${tx.provider} (${tx.orderId}) sebesar ${SimpRepository.formatRupiah(tx.grossAmount)} untuk ${tx.studentName}."
        )
    }

    /**
     * Memperbarui status transaksi Payment Gateway dari server Midtrans secara idempoten.
     * Menjamin tidak terjadi kredit ganda antara Webhook otomatis Firestore dan polling manual client.
     */
    fun reconcileSettledGatewayTransaction(
        orderId: String,
        newStatus: GatewayTransactionStatus
    ): Receipt? {
        val existingTx = _paymentGatewayTransactions.value.find { it.orderId == orderId } ?: return null
        val deterministicReceiptNo = "KWT-GW-$orderId"
        val existingReceipt = _receipts.value.find {
            it.receiptNumber == deterministicReceiptNo || it.transactionRef == orderId
        }
        if (existingTx.isReconciled) {
            if (existingTx.studentId.isNotBlank()) {
                pocketMoneyRepo.refreshStudentPocketMoneyAndDebtState(existingTx.studentId)
            }
            return existingReceipt
        }

        var issuedReceipt: Receipt? = existingReceipt
        val shouldReconcile = newStatus == GatewayTransactionStatus.SETTLEMENT

        if (shouldReconcile) {
            val matchedInvoice = _invoices.value.find { it.id == existingTx.invoiceId }
            val isTopUp = existingTx.invoiceId.startsWith("inv_topup_") ||
                existingTx.invoiceNumber.startsWith("INV/STR/") ||
                matchedInvoice?.category?.contains("Uang Saku", ignoreCase = true) == true ||
                matchedInvoice?.title?.contains("Top Up", ignoreCase = true) == true ||
                matchedInvoice?.title?.contains("Setoran", ignoreCase = true) == true

            val student = core._students.value.find {
                it.id == existingTx.studentId ||
                    it.fullName.equals(existingTx.studentName, ignoreCase = true)
            }
            val resolvedStudentId = existingTx.studentId.ifBlank { student?.id.orEmpty() }
            val resolvedStudentName = student?.fullName ?: existingTx.studentName.ifBlank { "Santri" }
            val resolvedStudentNis = student?.nis.orEmpty()
            val resolvedGuardianName = matchedInvoice?.guardianName
                ?: student?.guardianName
                ?: core._currentUser.value.name.ifBlank { "Wali Santri" }
            val todayFormatted = SimpRepository.currentDateFormatted()

            if (isTopUp && resolvedStudentId.isNotBlank()) {
                val deterministicPmId = "pm_gw_$orderId"
                val alreadyCredited = pocketMoneyRepo._pocketMoneyTransactions.value.any { it.id == deterministicPmId }
                if (!alreadyCredited) {
                    val prevBal = pocketMoneyRepo.getStudentBalance(resolvedStudentId)
                    val activeDebt = pocketMoneyRepo.getStudentDebt(resolvedStudentId)
                    val existingStudentTxs = pocketMoneyRepo._pocketMoneyTransactions.value.filter { it.studentId == resolvedStudentId }
                    val isNewCycle = existingStudentTxs.isNotEmpty() && prevBal <= 0L && activeDebt <= 0L
                    val currentCycle = existingStudentTxs.maxOfOrNull { it.cycleNumber } ?: 1
                    val targetCycle = if (isNewCycle) currentCycle + 1 else currentCycle

                    val baseList = if (isNewCycle) {
                        pocketMoneyRepo._pocketMoneyTransactions.value.map { tx ->
                            if (tx.studentId == resolvedStudentId && !tx.isArchivedDepleted) {
                                tx.copy(isArchivedDepleted = true)
                            } else tx
                        }
                    } else {
                        pocketMoneyRepo._pocketMoneyTransactions.value
                    }

                    val topUpTx = PocketMoneyTransaction(
                        id = deterministicPmId,
                        studentId = resolvedStudentId,
                        studentName = resolvedStudentName,
                        type = PocketMoneyType.IN,
                        amount = existingTx.grossAmount,
                        categoryPurpose = "Top Up Uang Saku ${existingTx.provider}",
                        date = todayFormatted,
                        referenceNo = orderId,
                        recordedBy = "Midtrans Gateway (${existingTx.provider})",
                        notes = "Setoran otomatis Midtrans ($orderId) terverifikasi",
                        cycleNumber = targetCycle,
                        isArchivedDepleted = false
                    )
                    pocketMoneyRepo._pocketMoneyTransactions.value = baseList
                    if (isNewCycle) {
                        pocketMoneyRepo.persistPocketMoneyToRoom(baseList.filter { it.studentId == resolvedStudentId })
                    }
                    pocketMoneyRepo.processTransactionAtomic(topUpTx)
                } else {
                    pocketMoneyRepo.refreshStudentPocketMoneyAndDebtState(resolvedStudentId)
                }
            } else if (matchedInvoice != null) {
                val nextPaid = (matchedInvoice.paidAmount + existingTx.grossAmount).coerceAtMost(matchedInvoice.amount)
                val nextStatus = if (nextPaid >= matchedInvoice.amount) InvoiceStatus.LUNAS else InvoiceStatus.SEBAGIAN
                val updatedInvoice = matchedInvoice.copy(paidAmount = nextPaid, status = nextStatus)
                _invoices.value = _invoices.value.map {
                    if (it.id == matchedInvoice.id) updatedInvoice else it
                }
                persistInvoicesToRoom(listOf(updatedInvoice))
                syncInvoiceToCloud(updatedInvoice)
            }

            if (issuedReceipt == null) {
                val receipt = Receipt(
                    receiptNumber = deterministicReceiptNo,
                    transactionRef = orderId,
                    invoiceNumber = existingTx.invoiceNumber.ifBlank { orderId },
                    studentName = resolvedStudentName,
                    studentNis = resolvedStudentNis,
                    guardianName = resolvedGuardianName,
                    paymentTitle = matchedInvoice?.title ?: if (isTopUp) "Top Up Uang Saku (${existingTx.provider})" else "Pembayaran ${existingTx.provider}",
                    amount = existingTx.grossAmount,
                    paymentMethod = "${existingTx.provider} (${existingTx.paymentTypeRaw.ifBlank { "snap" }})",
                    issuedDate = todayFormatted,
                    treasurerName = "Sistem Otomatis Midtrans",
                    notes = if (isTopUp) {
                        "Setoran uang saku otomatis via Midtrans ($orderId) telah ditambahkan ke saldo santri."
                    } else {
                        "Tagihan terverifikasi otomatis oleh Midtrans Payment Gateway ($orderId)."
                    }
                )
                _receipts.value = listOf(receipt) + _receipts.value
                syncReceiptToCloud(receipt)
                issuedReceipt = receipt
            }
        }

        val updatedTx = existingTx.copy(
            status = newStatus,
            isReconciled = shouldReconcile,
            updatedAt = System.currentTimeMillis()
        )
        _paymentGatewayTransactions.value = _paymentGatewayTransactions.value.map {
            if (it.orderId == orderId) updatedTx else it
        }
        syncPaymentGatewayTransactionToCloud(updatedTx)

        if (shouldReconcile) {
            core.addAuditLog(
                actor = "Midtrans Gateway API",
                role = "Sistem",
                actionType = "PAYMENT_GATEWAY_SETTLED",
                description = "Order $orderId terkonfirmasi SETTLEMENT (${SimpRepository.formatRupiah(existingTx.grossAmount)}) & kuitansi diterbitkan."
            )
            core.triggerAutoSyncSnapshot("Auto-rekonsiliasi Midtrans $orderId")
        }
        return issuedReceipt
    }

    internal fun persistInvoicesToRoom(
        invoices: List<Invoice>,
        context: Context? = core.appContext,
        isSynced: Boolean = false
    ) {
        if (invoices.isEmpty()) return
        val ctx = context?.applicationContext ?: core.appContext ?: return
        val now = System.currentTimeMillis()
        core.ioScope.launch {
            runCatching {
                val entities = invoices.map {
                    InvoiceEntity.fromDomain(it, isSynced = isSynced, updatedAt = now)
                }
                AppDatabase.getDatabase(ctx).invoiceDao().upsertAll(entities)
                if (!isSynced) {
                    com.example.service.FirestoreTransactionSyncWorker.enqueueImmediateWhenOnline(ctx, "invoice_tx")
                }
            }.onFailure { e ->
                Log.w("SimpRepository", "Gagal menyimpan cadangan Room invoices: ${e.message}")
            }
        }
    }

    internal fun persistMissingInvoicesToRoom(
        invoices: List<Invoice>,
        context: Context? = core.appContext
    ) {
        if (invoices.isEmpty()) return
        val ctx = context?.applicationContext ?: core.appContext ?: return
        val now = System.currentTimeMillis()
        core.ioScope.launch {
            runCatching {
                val dao = AppDatabase.getDatabase(ctx).invoiceDao()
                val existingIds = dao.getAllInvoicesSync().map { it.id }.toSet()
                val missing = invoices.filter { it.id !in existingIds }
                if (missing.isNotEmpty()) {
                    dao.upsertAll(
                        missing.map {
                            InvoiceEntity.fromDomain(it, isSynced = false, updatedAt = now)
                        }
                    )
                }
            }.onFailure { e ->
                Log.w("SimpRepository", "Gagal menyimpan missing invoices Room: ${e.message}")
            }
        }
    }

    internal fun markInvoicesSyncedInRoom(
        ids: List<String>,
        context: Context? = core.appContext
    ) {
        if (ids.isEmpty()) return
        val ctx = context?.applicationContext ?: core.appContext ?: return
        core.ioScope.launch {
            runCatching {
                AppDatabase.getDatabase(ctx).invoiceDao().markAsSynced(ids)
            }.onFailure { e ->
                Log.w("SimpRepository", "Gagal update is_synced invoices Room: ${e.message}")
            }
        }
    }

    internal fun syncInvoiceToCloud(invoice: Invoice) {
        if (!core._autoSyncState.value.isAutoSyncEnabled) return
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = core.getNamedFirestore() ?: return
        val data = mapOf(
            "id" to invoice.id,
            "invoiceNumber" to invoice.invoiceNumber,
            "studentId" to invoice.studentId,
            "studentName" to invoice.studentName,
            "guardianName" to invoice.guardianName,
            "title" to invoice.title,
            "category" to invoice.category,
            "amount" to invoice.amount,
            "paidAmount" to invoice.paidAmount,
            "dueDate" to invoice.dueDate,
            "createdAt" to invoice.createdAt,
            "status" to invoice.status.name,
            "description" to invoice.description,
            "updatedAt" to System.currentTimeMillis(),
            "serverTimestamp" to FieldValue.serverTimestamp()
        )
        runCatching {
            db.collection("invoices").document(invoice.id).set(data, SetOptions.merge())
                .addOnSuccessListener { markInvoicesSyncedInRoom(listOf(invoice.id)) }
                .addOnFailureListener { e ->
                    Log.w("SimpRepository", "Invoice sync pending retry (${invoice.id}): ${e.message}")
                    core.appContext?.let { ctx ->
                        com.example.service.FirestoreTransactionSyncWorker.enqueueImmediateWhenOnline(ctx, "invoice_sync_retry")
                    }
                }
        }
    }

    fun syncOperationalExpenseToCloud(expense: OperationalExpense) {
        if (!core._autoSyncState.value.isAutoSyncEnabled) return
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = core.getNamedFirestore() ?: return
        val data = mapOf(
            "id" to expense.id,
            "title" to expense.title,
            "category" to expense.category.name,
            "amount" to expense.amount,
            "date" to expense.date,
            "timestamp" to expense.timestamp,
            "recordedBy" to expense.recordedBy,
            "notes" to expense.notes,
            "receiptReference" to expense.receiptReference,
            "fundSource" to expense.fundSource,
            "updatedAt" to System.currentTimeMillis(),
            "serverTimestamp" to FieldValue.serverTimestamp()
        )
        runCatching {
            db.collection("operational_expenses").document(expense.id).set(data, SetOptions.merge())
        }
    }

    fun syncReceiptToCloud(receipt: Receipt) {
        if (!core._autoSyncState.value.isAutoSyncEnabled) return
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = core.getNamedFirestore() ?: return
        val resolvedStudentId = core._students.value.firstOrNull {
            (receipt.studentNis.isNotBlank() && it.nis == receipt.studentNis) ||
                it.fullName.equals(receipt.studentName, ignoreCase = true)
        }?.id.orEmpty()
        val data = mapOf(
            "receiptNumber" to receipt.receiptNumber,
            "transactionRef" to receipt.transactionRef,
            "invoiceNumber" to receipt.invoiceNumber,
            "studentId" to resolvedStudentId,
            "studentName" to receipt.studentName,
            "studentNis" to receipt.studentNis,
            "guardianName" to receipt.guardianName,
            "paymentTitle" to receipt.paymentTitle,
            "amount" to receipt.amount,
            "paymentMethod" to receipt.paymentMethod,
            "issuedDate" to receipt.issuedDate,
            "treasurerName" to receipt.treasurerName,
            "notes" to receipt.notes,
            "updatedAt" to System.currentTimeMillis(),
            "serverTimestamp" to FieldValue.serverTimestamp()
        )
        runCatching {
            val docId = receipt.receiptNumber.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            db.collection("receipts").document(docId).set(data, SetOptions.merge())
        }
    }

    fun syncPaymentGatewayTransactionToCloud(tx: PaymentGatewayTransaction) {
        if (!core._autoSyncState.value.isAutoSyncEnabled) return
        val hasAuth = runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        if (!hasAuth) return
        val db = core.getNamedFirestore() ?: return
        val data = mapOf(
            "id" to tx.id,
            "orderId" to tx.orderId,
            "invoiceId" to tx.invoiceId,
            "invoiceNumber" to tx.invoiceNumber,
            "studentId" to tx.studentId,
            "studentName" to tx.studentName,
            "grossAmount" to tx.grossAmount,
            "channel" to tx.channel.name,
            "provider" to tx.provider,
            "snapToken" to tx.snapToken,
            "redirectUrl" to tx.redirectUrl,
            "qrStringOrUrl" to tx.qrStringOrUrl,
            "vaNumber" to tx.vaNumber,
            "status" to tx.status.name,
            "paymentTypeRaw" to tx.paymentTypeRaw,
            "isSandbox" to tx.isSandbox,
            "isReconciled" to tx.isReconciled,
            "createdAt" to tx.createdAt,
            "updatedAt" to tx.updatedAt,
            "serverTimestamp" to FieldValue.serverTimestamp()
        )
        runCatching {
            db.collection("payment_gateway_transactions").document(tx.orderId).set(data, SetOptions.merge())
        }
    }

    internal fun pushAllToCloud() {
        _invoices.value.forEach { syncInvoiceToCloud(it) }
        _operationalExpenses.value.forEach { syncOperationalExpenseToCloud(it) }
        _receipts.value.forEach { syncReceiptToCloud(it) }
    }

    internal fun attachListeners(
        db: FirebaseFirestore,
        activeListeners: MutableList<ListenerRegistration>
    ) {
        val activeUser = core._currentUser.value
        val isPersonalScope = core.isPersonalScopeFirestoreQuery()
        val linkedStudentId = activeUser.linkedStudentId?.takeIf { it.isNotBlank() }

        // 2. Real-time listener for Invoices collection (scoped to linkedStudentId for Guardian/Student)
        val invoicesQuery = if (isPersonalScope) {
            linkedStudentId?.let { db.collection("invoices").whereEqualTo("studentId", it) }
        } else {
            db.collection("invoices")
        }
        invoicesQuery?.addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                core.reportCloudPendingWrites(snapshot.metadata.hasPendingWrites())
                val isAuthoritative = !snapshot.metadata.isFromCache
                if (snapshot.isEmpty && !isAuthoritative) return@addSnapshotListener
                val remoteInvoices = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    if (id in core.legacyDemoIds) return@mapNotNull null
                    val studentId = doc.getString("studentId") ?: ""
                    if (studentId in core.legacyDemoIds) return@mapNotNull null
                    val title = doc.getString("title") ?: return@mapNotNull null
                    val statusStr = doc.getString("status") ?: "BELUM_LUNAS"
                    val status = runCatching { InvoiceStatus.valueOf(statusStr) }.getOrDefault(InvoiceStatus.BELUM_LUNAS)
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
                if (remoteInvoices.isNotEmpty() || isAuthoritative) {
                    core.ioScope.launch {
                        val unsyncedInvoiceIds = core.appContext?.let { ctx ->
                            runCatching {
                                AppDatabase.getDatabase(ctx).invoiceDao().getUnsyncedInvoices().map { it.id }.toSet()
                            }.onFailure { err ->
                                Log.w("BillingFinanceRepo", "Gagal membaca antrean unsynced tagihan lokal", err)
                            }.getOrDefault(emptySet())
                        } ?: emptySet()
                        _invoices.value = reconcileCollectionSnapshot(
                            localItems = _invoices.value,
                            remoteItems = remoteInvoices,
                            unsyncedLocalIds = unsyncedInvoiceIds,
                            isAuthoritativeFullSnapshot = !isPersonalScope && isAuthoritative,
                            idSelector = { it.id }
                        )
                        core.getOrCreateFirestoreSimpRepo(core.appContext)?.reconcileRemoteInvoicesToRoom(
                            remoteInvoices = remoteInvoices,
                            pruneDeletedSynced = !isPersonalScope && isAuthoritative
                        ) ?: persistMissingInvoicesToRoom(remoteInvoices)
                        core.refreshAutoSyncMetrics("Sinkronisasi real-time tagihan dari Cloud (${_invoices.value.size} tagihan)")
                    }
                }
            } catch (e: Exception) {
                Log.w("BillingFinanceRepo", "Gagal memproses snapshot koleksi tagihan", e)
            }
        }?.let { activeListeners.add(it) }

        // 16. Real-time Operational Expenses Listener (Staff/Treasurer/Admin only)
        if (!isPersonalScope) {
            val expensesReg = db.collection("operational_expenses").addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                try {
                    core.reportCloudPendingWrites(snapshot.metadata.hasPendingWrites())
                    val isAuthoritative = !snapshot.metadata.isFromCache
                    val remoteList = snapshot.documents.mapNotNull { doc ->
                        val id = doc.getString("id") ?: doc.id
                        val title = doc.getString("title") ?: return@mapNotNull null
                        val catStr = doc.getString("category") ?: "DAPUR_SANTRI"
                        val category = runCatching { ExpenseCategory.valueOf(catStr) }.getOrDefault(ExpenseCategory.DAPUR_SANTRI)
                        OperationalExpense(
                            id = id,
                            title = title,
                            category = category,
                            amount = doc.getLong("amount") ?: 0L,
                            date = doc.getString("date") ?: SimpRepository.currentDateFormatted(),
                            timestamp = doc.getLong("timestamp") ?: System.currentTimeMillis(),
                            recordedBy = doc.getString("recordedBy") ?: "Bendahara",
                            notes = doc.getString("notes") ?: "",
                            receiptReference = doc.getString("receiptReference") ?: "",
                            fundSource = doc.getString("fundSource") ?: OperationalExpense.FUND_SOURCE_GENERAL
                        )
                    }
                    if (remoteList.isNotEmpty() || isAuthoritative) {
                        _operationalExpenses.value = reconcileCollectionSnapshot(
                            localItems = _operationalExpenses.value,
                            remoteItems = remoteList,
                            isAuthoritativeFullSnapshot = isAuthoritative,
                            idSelector = { it.id }
                        )
                        core.refreshAutoSyncMetrics("Kas Operasional tersinkron (${_operationalExpenses.value.size})")
                    }
                } catch (e: Exception) {
                    Log.w("BillingFinanceRepo", "Gagal memproses snapshot kas operasional", e)
                }
            }
            activeListeners.add(expensesReg)
        }

        // 18. Real-time Digital Receipts Listener (scoped to linkedStudentId for Guardian/Student)
        val receiptsQuery = if (isPersonalScope) {
            linkedStudentId?.let { db.collection("receipts").whereEqualTo("studentId", it) }
        } else {
            db.collection("receipts")
        }
        receiptsQuery?.addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                core.reportCloudPendingWrites(snapshot.metadata.hasPendingWrites())
                val isAuthoritative = !snapshot.metadata.isFromCache
                val remoteReceipts = snapshot.documents.mapNotNull { doc ->
                    val receiptNum = doc.getString("receiptNumber") ?: doc.id
                    if (receiptNum in core.legacyDemoIds) return@mapNotNull null
                    Receipt(
                        receiptNumber = receiptNum,
                        transactionRef = doc.getString("transactionRef") ?: "",
                        invoiceNumber = doc.getString("invoiceNumber") ?: "",
                        studentName = doc.getString("studentName") ?: "Santri",
                        studentNis = doc.getString("studentNis") ?: "",
                        guardianName = doc.getString("guardianName") ?: "",
                        paymentTitle = doc.getString("paymentTitle") ?: "Pembayaran Syahriyah",
                        amount = doc.getLong("amount") ?: 0L,
                        paymentMethod = doc.getString("paymentMethod") ?: "DANA",
                        issuedDate = doc.getString("issuedDate") ?: "",
                        treasurerName = doc.getString("treasurerName") ?: "Diyah Mitakur Raifah (Bendahara)",
                        notes = doc.getString("notes") ?: ""
                    )
                }
                if (remoteReceipts.isNotEmpty() || isAuthoritative) {
                    _receipts.value = reconcileCollectionSnapshot(
                        localItems = _receipts.value,
                        remoteItems = remoteReceipts,
                        isAuthoritativeFullSnapshot = !isPersonalScope && isAuthoritative,
                        idSelector = { it.receiptNumber }
                    )
                    core.refreshAutoSyncMetrics("Kwitansi Digital tersinkron (${_receipts.value.size})")
                }
            } catch (e: Exception) {
                Log.w("BillingFinanceRepo", "Gagal memproses snapshot kwitansi digital", e)
            }
        }?.let { activeListeners.add(it) }

        // 19. Real-time Payment Proofs Listener (scoped to linkedStudentId for Guardian/Student)
        val proofsQuery = if (isPersonalScope) {
            linkedStudentId?.let { db.collection("payment_proofs").whereEqualTo("studentId", it) }
        } else {
            db.collection("payment_proofs")
        }
        proofsQuery?.addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                core.reportCloudPendingWrites(snapshot.metadata.hasPendingWrites())
                val isAuthoritative = !snapshot.metadata.isFromCache
                val remoteProofs = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    if (id in core.legacyDemoIds) return@mapNotNull null
                    val stId = doc.getString("studentId") ?: return@mapNotNull null
                    if (stId in core.legacyDemoIds) return@mapNotNull null
                    val statusStr = doc.getString("status") ?: "MENUNGGU_VERIFIKASI"
                    val status = runCatching { PaymentProofStatus.valueOf(statusStr) }.getOrDefault(PaymentProofStatus.MENUNGGU_VERIFIKASI)
                    PaymentProofSubmission(
                        id = id,
                        invoiceId = doc.getString("invoiceId") ?: "",
                        invoiceTitle = doc.getString("invoiceTitle") ?: "",
                        studentId = stId,
                        studentName = doc.getString("studentName") ?: "Santri",
                        guardianName = doc.getString("guardianName") ?: "Wali Santri",
                        amount = doc.getLong("amount") ?: 0L,
                        paymentMethod = doc.getString("paymentMethod") ?: "Transfer Bank",
                        senderAccountName = doc.getString("senderAccountName") ?: "",
                        transferDate = doc.getString("transferDate") ?: SimpRepository.currentDateFormatted(),
                        notes = doc.getString("notes") ?: "",
                        proofFileName = doc.getString("proofFileName") ?: "bukti_transfer_dana.jpg",
                        proofImageUri = doc.getString("proofImageUri") ?: "",
                        danaReferenceId = doc.getString("danaReferenceId") ?: "",
                        proofPurposeType = doc.getString("proofPurposeType") ?: "TAGIHAN",
                        autoVerifiedBySystem = doc.getBoolean("autoVerifiedBySystem") ?: false,
                        status = status,
                        submittedAt = doc.getString("submittedAt") ?: "",
                        verifiedBy = doc.getString("verifiedBy"),
                        rejectionReason = doc.getString("rejectionReason")
                    )
                }
                if (remoteProofs.isNotEmpty() || isAuthoritative) {
                    _paymentProofs.value = reconcileCollectionSnapshot(
                        localItems = _paymentProofs.value,
                        remoteItems = remoteProofs,
                        isAuthoritativeFullSnapshot = !isPersonalScope && isAuthoritative,
                        idSelector = { it.id }
                    )
                    core.refreshAutoSyncMetrics("Bukti Bayar tersinkron (${_paymentProofs.value.size})")
                }
            } catch (e: Exception) {
                Log.w("BillingFinanceRepo", "Gagal memproses snapshot bukti bayar", e)
            }
        }?.let { activeListeners.add(it) }

        // 20c. Payment Gateway Transactions Listener (scoped to linkedStudentId for Guardian/Student)
        val gatewayQuery = if (isPersonalScope) {
            linkedStudentId?.let { db.collection("payment_gateway_transactions").whereEqualTo("studentId", it) }
        } else {
            db.collection("payment_gateway_transactions")
        }
        gatewayQuery?.addSnapshotListener(core.firestoreListenerExecutor) { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            try {
                core.reportCloudPendingWrites(snapshot.metadata.hasPendingWrites())
                val isAuthoritative = !snapshot.metadata.isFromCache
                val remoteList = snapshot.documents.mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    val orderId = doc.getString("orderId") ?: return@mapNotNull null
                    val channel = runCatching {
                        GatewayChannel.valueOf(doc.getString("channel") ?: "SNAP_ALL")
                    }.getOrDefault(GatewayChannel.SNAP_ALL)
                    val status = runCatching {
                        GatewayTransactionStatus.valueOf(doc.getString("status") ?: "PENDING")
                    }.getOrDefault(GatewayTransactionStatus.PENDING)
                    PaymentGatewayTransaction(
                        id = id,
                        orderId = orderId,
                        invoiceId = doc.getString("invoiceId") ?: "",
                        invoiceNumber = doc.getString("invoiceNumber") ?: "",
                        studentId = doc.getString("studentId") ?: "",
                        studentName = doc.getString("studentName") ?: "",
                        grossAmount = doc.getLong("grossAmount") ?: 0L,
                        channel = channel,
                        provider = doc.getString("provider") ?: "Midtrans",
                        snapToken = doc.getString("snapToken") ?: "",
                        redirectUrl = doc.getString("redirectUrl") ?: "",
                        qrStringOrUrl = doc.getString("qrStringOrUrl") ?: "",
                        vaNumber = doc.getString("vaNumber") ?: "",
                        status = status,
                        paymentTypeRaw = doc.getString("paymentTypeRaw") ?: "",
                        isSandbox = doc.getBoolean("isSandbox") ?: true,
                        isReconciled = doc.getBoolean("isReconciled") ?: false,
                        createdAt = doc.getString("createdAt") ?: "",
                        updatedAt = doc.getLong("updatedAt") ?: 0L
                    )
                }
                if (remoteList.isNotEmpty() || isAuthoritative) {
                    val previousByOrder = _paymentGatewayTransactions.value.associateBy { it.orderId }
                    _paymentGatewayTransactions.value = reconcileCollectionSnapshot(
                        localItems = _paymentGatewayTransactions.value,
                        remoteItems = remoteList,
                        isAuthoritativeFullSnapshot = !isPersonalScope && isAuthoritative,
                        idSelector = { it.orderId }
                    ).sortedByDescending { it.updatedAt }

                    val nowMs = System.currentTimeMillis()
                    remoteList.forEach { remoteTx ->
                        if (remoteTx.status == GatewayTransactionStatus.SETTLEMENT) {
                            val prevTx = previousByOrder[remoteTx.orderId]
                            val transitionedLive = prevTx != null && prevTx.status != GatewayTransactionStatus.SETTLEMENT
                            val recentWebhookArrival = prevTx == null && (nowMs - remoteTx.updatedAt in 0L..300_000L)
                            if (!remoteTx.isReconciled) {
                                reconcileSettledGatewayTransaction(remoteTx.orderId, GatewayTransactionStatus.SETTLEMENT)
                            }
                            if (remoteTx.studentId.isNotBlank()) {
                                pocketMoneyRepo.refreshStudentPocketMoneyAndDebtState(remoteTx.studentId)
                            }
                            if ((transitionedLive || recentWebhookArrival) && notifiedAutoSettledOrderIds.add(remoteTx.orderId)) {
                                _autoSettledGatewayTx.value = remoteTx
                            }
                        }
                    }
                    core.refreshAutoSyncMetrics("Status Midtrans Payment Gateway realtime tersinkron (${_paymentGatewayTransactions.value.size})")
                }
            } catch (e: Exception) {
                Log.w("BillingFinanceRepo", "Gagal memproses snapshot transaksi payment gateway", e)
            }
        }?.let { activeListeners.add(it) }

        // 24. Real-time Monthly Tariff Listener
        val monthlyTariffReg = db.collection("institution_settings").document("monthly_tariff")
            .addSnapshotListener(core.firestoreListenerExecutor) { doc, error ->
                if (error != null || doc == null || !doc.exists()) return@addSnapshotListener
                try {
                    core.reportCloudPendingWrites(doc.metadata.hasPendingWrites())
                    val uangMakan = doc.getLong("uangMakan") ?: return@addSnapshotListener
                    val infaqSekolah = doc.getLong("infaqSekolah") ?: return@addSnapshotListener
                    val kasKamar = doc.getLong("kasKamar") ?: return@addSnapshotListener
                    val targetMonth = doc.getString("targetMonth") ?: "November"
                    val targetYear = (doc.getLong("targetYear") ?: 2026L).toInt()
                    val dueDate = doc.getString("dueDate") ?: "10 $targetMonth $targetYear"
                    val notes = doc.getString("notes") ?: _monthlyFeeConfig.value.notes
                    val targetClass = doc.getString("targetClass") ?: "Semua Jenjang"
                    val id = doc.getString("id") ?: "cfg_tariff_cloud"

                    val remoteConfig = MonthlyFeeConfig(
                        id = id,
                        targetMonth = targetMonth,
                        targetYear = targetYear,
                        uangMakan = uangMakan,
                        infaqSekolah = infaqSekolah,
                        kasKamar = kasKamar,
                        cateringAsrama = uangMakan,
                        madinKitab = infaqSekolah,
                        healthCleanliness = kasKamar,
                        dueDate = dueDate,
                        notes = notes,
                        targetClass = targetClass
                    )
                    _monthlyFeeConfig.value = remoteConfig

                    core.appContext?.let { ctx ->
                        core.ioScope.launch {
                            runCatching {
                                val entity = MonthlyFeeTariffEntity(
                                    id = 1,
                                    uangMakan = uangMakan,
                                    infaqSekolah = infaqSekolah,
                                    kasKamar = kasKamar,
                                    effectiveMonth = targetMonth,
                                    effectiveYear = targetYear,
                                    dueDate = dueDate,
                                    updatedBy = doc.getString("updatedBy") ?: "Sinkronisasi Cloud",
                                    updatedAt = doc.getLong("updatedAt") ?: System.currentTimeMillis(),
                                    notes = notes
                                )
                                AppDatabase.getDatabase(ctx).monthlyFeeTariffDao().insertOrUpdateTariff(entity)
                            }
                        }
                    }
                    core.refreshAutoSyncMetrics("Tarif bulanan tersinkron dari Cloud (${remoteConfig.monthYearLabel})")
                } catch (e: Exception) {
                    Log.w("BillingFinanceRepo", "Gagal memproses snapshot tarif bulanan", e)
                }
            }
        activeListeners.add(monthlyTariffReg)
    }
}
