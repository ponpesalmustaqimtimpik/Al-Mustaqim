package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.entity.MonthlyFeeTariffEntity
import com.example.data.model.GatewayChannel
import com.example.data.model.GatewayTransactionStatus
import com.example.data.model.Invoice
import com.example.data.model.ManualTransferReceiptRequest
import com.example.data.model.MonthlyFeeConfig
import com.example.data.model.OperationalExpense
import com.example.data.model.PaymentGatewayTransaction
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentProofSubmission
import com.example.data.model.PaymentTransaction
import com.example.data.model.Receipt
import com.example.data.model.Student
import com.example.data.repository.BillingFinanceRepository
import com.example.data.repository.SimpRepository
import com.example.service.PaymentDueReminderNotificationService
import com.example.service.PaymentGatewayService
import com.example.service.PaymentGatewayUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Domain ViewModel khusus Syahriyah, Tagihan Bulanan, Kwitansi, Bukti Pembayaran, Midtrans Gateway, dan Kas Operasional.
 */
class BillingFinanceViewModel(
    private val repository: SimpRepository = SimpRepository.getInstance(),
    private val sharedUiState: MutableStateFlow<SimpUiState> = MutableStateFlow(SimpUiState()),
    private val externalScope: CoroutineScope? = null
) : ViewModel() {

    constructor() : this(SimpRepository.getInstance())

    private val billingRepo: BillingFinanceRepository get() = repository.billingFinanceRepository
    private val scope: CoroutineScope get() = externalScope ?: viewModelScope

    val invoices: StateFlow<List<Invoice>> = billingRepo.invoices
    val transactions: StateFlow<List<PaymentTransaction>> = billingRepo.transactions
    val paymentGatewayTransactions: StateFlow<List<PaymentGatewayTransaction>> = billingRepo.paymentGatewayTransactions
    val receipts: StateFlow<List<Receipt>> = billingRepo.receipts
    val paymentProofs: StateFlow<List<PaymentProofSubmission>> = billingRepo.paymentProofs
    val operationalExpenses: StateFlow<List<OperationalExpense>> = billingRepo.operationalExpenses
    val monthlyFeeConfig: StateFlow<MonthlyFeeConfig> = billingRepo.monthlyFeeConfig

    private val _paymentGatewayUiState = MutableStateFlow<PaymentGatewayUiState>(PaymentGatewayUiState.Idle)
    val paymentGatewayUiState: StateFlow<PaymentGatewayUiState> = _paymentGatewayUiState.asStateFlow()

    fun addOperationalExpense(expense: OperationalExpense) {
        billingRepo.addOperationalExpense(expense)
        sharedUiState.update {
            it.copy(snackbarMessage = "Pengeluaran ${expense.category.label} (${SimpRepository.formatRupiah(expense.amount)}) dicatat.")
        }
    }

    fun upsertOperationalExpense(expense: OperationalExpense, showSnackbar: Boolean = false) {
        billingRepo.upsertOperationalExpense(expense, recordAuditLog = showSnackbar)
        if (showSnackbar) {
            sharedUiState.update {
                it.copy(snackbarMessage = "Realisasi ${expense.title} (${SimpRepository.formatRupiah(expense.amount)}) disinkronkan ke Buku Kas Operasional.")
            }
        }
    }

    fun deleteOperationalExpense(id: String) {
        billingRepo.deleteOperationalExpense(id)
        sharedUiState.update {
            it.copy(snackbarMessage = "Catatan pengeluaran operasional dihapus.")
        }
    }

    fun setCreateInvoiceDialog(show: Boolean) {
        sharedUiState.update { it.copy(showCreateInvoiceDialog = show) }
    }

    fun createInvoice(invoice: Invoice) {
        billingRepo.createInvoice(invoice)
        sharedUiState.update {
            it.copy(
                showCreateInvoiceDialog = false,
                snackbarMessage = "🔔 [${repository.currentUser.value.role.title}] Tagihan '${invoice.title}' diterbitkan untuk ${invoice.studentName} (Notifikasi dikirim ke Wali Santri).",
                snackbarActionLabel = "Lihat Tagihan",
                snackbarActionType = SnackbarActionType.NAVIGATE_TO_TAB,
                snackbarTargetTab = MainNavigationTab.BILLING_PROOF,
                isAlertSnackbar = true
            )
        }
    }

    fun setInvoiceFilterStatus(status: String) {
        sharedUiState.update { it.copy(invoiceFilterStatus = status) }
    }

    fun setManualTransferInputDialog(show: Boolean) {
        sharedUiState.update { it.copy(showManualTransferInputDialog = show) }
    }

    fun setMonthlyFeeConfigDialog(show: Boolean) {
        sharedUiState.update { it.copy(showMonthlyFeeConfigDialog = show) }
    }

    fun setMonthlyFeeTariffAdminScreen(show: Boolean) {
        sharedUiState.update { it.copy(showMonthlyFeeTariffAdminScreen = show) }
    }

    fun saveTariffToRoom(entity: MonthlyFeeTariffEntity, context: Context? = null) {
        scope.launch {
            try {
                billingRepo.saveTariffToRoom(context, entity)
                sharedUiState.update {
                    it.copy(
                        snackbarMessage = "Tarif tersimpan permanen di Room Database: Uang Makan ${SimpRepository.formatRupiah(entity.uangMakan)}, Infaq ${SimpRepository.formatRupiah(entity.infaqSekolah)}, Kas ${SimpRepository.formatRupiah(entity.kasKamar)} (Total: ${SimpRepository.formatRupiah(entity.totalTariff)})"
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                sharedUiState.update {
                    it.copy(snackbarMessage = "Gagal menyimpan tarif: ${t.localizedMessage ?: "kesalahan internal"}")
                }
            }
        }
    }

    fun saveTariffToRoom(context: Context, entity: MonthlyFeeTariffEntity) {
        saveTariffToRoom(entity, context)
    }

    fun loadTariffFromRoom(context: Context? = null) {
        scope.launch {
            try {
                billingRepo.loadTariffFromRoom(context)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
            }
        }
    }

    fun updateMonthlyFeeConfig(config: MonthlyFeeConfig) {
        billingRepo.updateMonthlyFeeConfig(config)
        sharedUiState.update {
            it.copy(
                snackbarMessage = "Tarif Syahriah ${config.monthYearLabel} berhasil diperbarui: ${SimpRepository.formatRupiah(config.totalMonthlyFee)}/santri."
            )
        }
    }

    fun generateMonthlyInvoicesBatch(config: MonthlyFeeConfig, targetClass: String = "Semua Jenjang") {
        val count = billingRepo.generateMonthlyInvoicesBatch(config, targetClass)
        sharedUiState.update {
            it.copy(
                showMonthlyFeeConfigDialog = false,
                snackbarMessage = if (count > 0) {
                    "Alhamdulillah! Berhasil menerbitkan $count tagihan bulanan ${config.monthYearLabel} ke santri aktif ($targetClass)."
                } else {
                    "Tagihan ${config.monthYearLabel} sudah pernah diterbitkan sebelumnya untuk semua santri target."
                },
                snackbarActionLabel = "Lihat Tagihan",
                snackbarActionType = SnackbarActionType.NAVIGATE_TO_TAB,
                snackbarTargetTab = MainNavigationTab.FINANCE,
                isAlertSnackbar = true
            )
        }
    }

    fun recordManualTransferReceiptByTreasurer(request: ManualTransferReceiptRequest) {
        val receipt = billingRepo.recordManualTransferReceiptByTreasurer(request, repository.currentUser.value.name)
        sharedUiState.update {
            it.copy(
                showManualTransferInputDialog = false,
                activeReceipt = receipt,
                snackbarMessage = "Alhamdulillah! Penerimaan transfer ${request.paymentMethod.label} ${SimpRepository.formatRupiah(request.amount)} berhasil dicatat. Kuitansi resmi diterbitkan.",
                snackbarActionLabel = "Lihat Kuitansi",
                snackbarActionType = SnackbarActionType.NAVIGATE_TO_TAB,
                snackbarTargetTab = MainNavigationTab.FINANCE,
                isAlertSnackbar = true
            )
        }
    }

    fun startPaymentForInvoice(invoice: Invoice) {
        sharedUiState.update {
            it.copy(
                selectedInvoiceForPayment = invoice,
                activePaymentTransaction = null,
                paymentProcessing = false
            )
        }
    }

    fun dismissPaymentDialog() {
        sharedUiState.update {
            it.copy(
                selectedInvoiceForPayment = null,
                activePaymentTransaction = null,
                paymentProcessing = false
            )
        }
    }

    fun processPaymentWithDana(method: PaymentMethod, phone: String) {
        val invoice = sharedUiState.value.selectedInvoiceForPayment ?: return
        val transaction = billingRepo.initiateDanaPayment(invoice, method, phone)
        sharedUiState.update {
            it.copy(
                activePaymentTransaction = transaction,
                paymentProcessing = true
            )
        }

        scope.launch {
            try {
                delay(2200)
                val receipt = billingRepo.completePayment(transaction.id)
                sharedUiState.update {
                    it.copy(
                        paymentProcessing = false,
                        selectedInvoiceForPayment = null,
                        activePaymentTransaction = null,
                        activeReceipt = receipt,
                        snackbarMessage = "Alhamdulillah! Pembayaran ${method.label} BERHASIL. Kuitansi resmi diterbitkan."
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                sharedUiState.update {
                    it.copy(
                        paymentProcessing = false,
                        snackbarMessage = "Pembayaran tertunda: ${t.localizedMessage ?: "silakan coba kembali"}"
                    )
                }
            }
        }
    }

    fun showReceipt(receipt: Receipt?) {
        sharedUiState.update { it.copy(activeReceipt = receipt) }
    }

    fun showPaymentQrForStudent(student: Student?) {
        sharedUiState.update { it.copy(selectedStudentForQrPayment = student) }
    }

    fun showReminderNotificationForInvoice(invoice: Invoice?) {
        sharedUiState.update { it.copy(selectedInvoiceForReminderNotification = invoice) }
    }

    fun setUploadProofDialog(show: Boolean, invoice: Invoice? = null) {
        sharedUiState.update {
            it.copy(
                showUploadProofDialog = show,
                selectedInvoiceForProofUpload = invoice
            )
        }
    }

    fun submitPaymentProof(proof: PaymentProofSubmission) {
        if (proof.proofPurposeType == "TOPUP_SALDO") {
            if (!repository.currentUser.value.role.canDepositPocketMoney) {
                sharedUiState.update {
                    it.copy(
                        showUploadProofDialog = false,
                        snackbarMessage = "Akses ditolak: Penyetoran Uang Saku hanya untuk Wali Santri & Bendahara."
                    )
                }
                return
            }
            val methodLower = proof.paymentMethod.lowercase()
            val isOfficialDanaOrBri = methodLower.contains("dana") || methodLower.contains("bri")
            if (!isOfficialDanaOrBri) {
                sharedUiState.update {
                    it.copy(
                        snackbarMessage = "Pengiriman uang saku hanya melalui Wallet DANA atau Bank BRI yang tersedia."
                    )
                }
                return
            }
        }
        billingRepo.submitPaymentProof(proof)
        val msg = if (proof.autoVerifiedBySystem) {
            if (proof.proofPurposeType == "TOPUP_SALDO") {
                "🔔 Bukti Setoran Saldo DANA terverifikasi otomatis! Saldo ${proof.studentName} bertambah ${SimpRepository.formatRupiah(proof.amount)}."
            } else {
                "🔔 Bukti pembayaran DANA terverifikasi otomatis! Tagihan ${proof.studentName} menjadi LUNAS."
            }
        } else {
            "🔔 Bukti pembayaran ${proof.studentName} diunggah! Notifikasi verifikasi dikirim ke Bendahara & Super Admin."
        }
        sharedUiState.update {
            it.copy(
                showUploadProofDialog = false,
                selectedInvoiceForProofUpload = null,
                snackbarMessage = msg,
                snackbarActionLabel = "Cek Bukti",
                snackbarActionType = SnackbarActionType.NAVIGATE_TO_TAB,
                snackbarTargetTab = MainNavigationTab.BILLING_PROOF,
                isAlertSnackbar = true
            )
        }
    }

    fun verifyPaymentProof(proofId: String, isApproved: Boolean) {
        val target = paymentProofs.value.find { it.id == proofId }
        billingRepo.verifyPaymentProof(proofId, isApproved, repository.currentUser.value.name)
        val msg = if (isApproved) {
            if (target?.proofPurposeType == "TOPUP_SALDO") {
                "🔔 [Bendahara] Bukti Setoran Uang Saku disetujui! Saldo ${target.studentName} bertambah ${SimpRepository.formatRupiah(target.amount)} (Notifikasi terkirim ke Wali)."
            } else {
                "🔔 [Bendahara] Bukti pembayaran disetujui! Tagihan lunas & kuitansi dikirim ke Wali Santri."
            }
        } else {
            "🔔 [Bendahara] Bukti pembayaran ditolak. Notifikasi revisi dikirim ke Wali Santri."
        }
        sharedUiState.update {
            it.copy(
                snackbarMessage = msg,
                snackbarActionLabel = "Lihat Tagihan",
                snackbarActionType = SnackbarActionType.NAVIGATE_TO_TAB,
                snackbarTargetTab = MainNavigationTab.BILLING_PROOF,
                isAlertSnackbar = true
            )
        }
    }

    fun payInvoiceWithPocketMoneyBalance(invoiceId: String) {
        val receipt = billingRepo.payInvoiceWithPocketMoneyBalance(invoiceId, repository.currentUser.value.name)
        if (receipt != null) {
            sharedUiState.update {
                it.copy(
                    activeReceipt = receipt,
                    snackbarMessage = "Potong Saldo Otomatis berhasil (${SimpRepository.formatRupiah(receipt.amount)})! Kuitansi resmi diterbitkan."
                )
            }
        } else {
            sharedUiState.update {
                it.copy(snackbarMessage = "Saldo tabungan santri belum mencukupi atau tagihan sudah lunas.")
            }
        }
    }

    fun autoDebitAllEligibleInvoices() {
        val count = billingRepo.autoDebitAllEligibleInvoices(repository.currentUser.value.name)
        val msg = if (count > 0) {
            "Otomatisasi Bendahara: $count tagihan berhasil dipotong otomatis dari Saldo Tabungan Santri!"
        } else {
            "Tidak ada tagihan belum lunas dengan saldo tabungan santri yang dapat dipotong saat ini."
        }
        sharedUiState.update { it.copy(snackbarMessage = msg) }
    }

    fun approveAllPendingPaymentProofs() {
        val count = billingRepo.approveAllPendingPaymentProofs(repository.currentUser.value.name)
        val msg = if (count > 0) {
            "Rekonsiliasi Bendahara: $count bukti pembayaran/setoran uang saku disetujui & saldo otomatis diperbarui!"
        } else {
            "Semua bukti pembayaran sudah terverifikasi."
        }
        sharedUiState.update { it.copy(snackbarMessage = msg) }
    }

    fun checkPaymentDueInvoices(context: Context, forceNotify: Boolean = false) {
        val appCtx = context.applicationContext
        val currentInvoices = invoices.value
        scope.launch(Dispatchers.IO) {
            try {
                val triggered = PaymentDueReminderNotificationService.instance
                    .evaluateAndNotifyDueInvoices(appCtx, currentInvoices, forceNotify)
                if (forceNotify) {
                    sharedUiState.update {
                        it.copy(
                            snackbarMessage = if (triggered.isNotEmpty()) {
                                "🔔 Pengingat Otomatis Terkirim: ${triggered.size} tagihan mendekati jatuh tempo telah diberitahukan via Push Notification!"
                            } else {
                                "Semua tagihan santri berstatus aman / belum ada yang mendekati batas jatuh tempo."
                            },
                            isAlertSnackbar = triggered.isNotEmpty()
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
            }
        }
    }

    fun resetGatewayUiState() {
        _paymentGatewayUiState.value = PaymentGatewayUiState.Idle
    }

    fun createGatewayCheckout(
        invoice: Invoice,
        payerPhone: String,
        channel: GatewayChannel = GatewayChannel.SNAP_ALL
    ) {
        scope.launch {
            _paymentGatewayUiState.value = PaymentGatewayUiState.Loading("Membuat transaksi ${channel.label}...")
            val result = PaymentGatewayService.instance.createGatewayCheckout(
                invoice = invoice,
                payerPhone = payerPhone,
                channel = channel
            )
            result.fold(
                onSuccess = { gwTx ->
                    billingRepo.recordGatewayTransaction(gwTx)
                    _paymentGatewayUiState.value = PaymentGatewayUiState.CheckoutReady(gwTx)
                    sharedUiState.update {
                        it.copy(snackbarMessage = "Sesi Payment Gateway (${gwTx.orderId}) berhasil dibuat!")
                    }
                },
                onFailure = { err ->
                    val errMsg = err.localizedMessage ?: "Gagal menghubungi server Payment Gateway."
                    _paymentGatewayUiState.value = PaymentGatewayUiState.Error(errMsg)
                    sharedUiState.update {
                        it.copy(snackbarMessage = errMsg, isAlertSnackbar = true)
                    }
                }
            )
        }
    }

    fun refreshGatewayTransactionStatus(orderId: String) {
        scope.launch {
            _paymentGatewayUiState.value = PaymentGatewayUiState.Loading("Memeriksa status order $orderId di Midtrans...")
            val result = PaymentGatewayService.instance.fetchTransactionStatus(orderId)
            result.fold(
                onSuccess = { status ->
                    val receipt = billingRepo.reconcileSettledGatewayTransaction(orderId, status)
                    val updatedTx = paymentGatewayTransactions.value.find { it.orderId == orderId }
                    if (status == GatewayTransactionStatus.SETTLEMENT && updatedTx != null) {
                        _paymentGatewayUiState.value = PaymentGatewayUiState.Settled(updatedTx)
                        sharedUiState.update {
                            it.copy(
                                selectedInvoiceForPayment = null,
                                activeReceipt = receipt,
                                snackbarMessage = "Pembayaran Gateway ($orderId) LUNAS & Kuitansi diterbitkan!"
                            )
                        }
                    } else if (updatedTx != null) {
                        _paymentGatewayUiState.value = PaymentGatewayUiState.CheckoutReady(updatedTx)
                        sharedUiState.update {
                            it.copy(snackbarMessage = "Status Order $orderId saat ini: ${status.label}")
                        }
                    } else {
                        _paymentGatewayUiState.value = PaymentGatewayUiState.Idle
                    }
                },
                onFailure = { err ->
                    val errMsg = err.localizedMessage ?: "Gagal mengecek status pembayaran."
                    _paymentGatewayUiState.value = PaymentGatewayUiState.Error(errMsg)
                    sharedUiState.update {
                        it.copy(snackbarMessage = errMsg, isAlertSnackbar = true)
                    }
                }
            )
        }
    }
}
