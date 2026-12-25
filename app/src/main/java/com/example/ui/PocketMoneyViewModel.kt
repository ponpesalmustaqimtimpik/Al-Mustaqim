package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.CanteenOrderItem
import com.example.data.model.PocketMoneyAuditLog
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.Student
import com.example.data.model.StudentRfidCard
import com.example.data.model.TapTransactionResult
import com.example.data.model.computeAllStudentPocketMoneyBalances
import com.example.data.repository.PocketMoneyRepository
import com.example.data.repository.SimpRepository
import com.example.service.NotificationCooldownManager
import com.example.service.RfidCanteenTerminalService
import com.example.service.RfidLowBalanceAlertService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Domain ViewModel khusus Uang Saku Santri, Kartu RFID Kantin, Limit Belanja, dan Potongan Terjadwal.
 */
class PocketMoneyViewModel(
    private val repository: SimpRepository = SimpRepository.getInstance(),
    private val sharedUiState: MutableStateFlow<SimpUiState> = MutableStateFlow(SimpUiState()),
    private val externalScope: CoroutineScope? = null
) : ViewModel() {

    constructor() : this(SimpRepository.getInstance())

    private val pocketMoneyRepo: PocketMoneyRepository get() = repository.pocketMoneyRepository
    private val scope: CoroutineScope get() = externalScope ?: viewModelScope

    val pocketMoneyTransactions: StateFlow<List<PocketMoneyTransaction>> = pocketMoneyRepo.pocketMoneyTransactions
    val pocketMoneyAuditLogs: StateFlow<List<PocketMoneyAuditLog>> = pocketMoneyRepo.pocketMoneyAuditLogs
    val rfidCards: StateFlow<Map<String, StudentRfidCard>> = pocketMoneyRepo.rfidCards

    val canteenTerminalService = RfidCanteenTerminalService(repository)
    val canteenMenu = canteenTerminalService.canteenMenu

    val studentBalances: StateFlow<Map<String, Long>> = combine(
        repository.students,
        pocketMoneyRepo.pocketMoneyTransactions
    ) { studentList, txList ->
        computeAllStudentPocketMoneyBalances(studentList, txList)
    }
        .catch { t ->
            if (t is CancellationException) throw t
            Log.w("PocketMoneyViewModel", "studentBalances flow failed safely", t)
            emit(emptyMap())
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyMap()
        )

    fun getStudentBalance(studentId: String): Long {
        return studentBalances.value[studentId] ?: pocketMoneyRepo.getStudentBalance(studentId)
    }

    fun updateStudentDailyCanteenLimit(studentId: String, newLimit: Long) {
        pocketMoneyRepo.updateStudentDailyCanteenLimit(studentId, newLimit)
        sharedUiState.update {
            it.copy(snackbarMessage = "Batas belanja harian santri diatur ke ${SimpRepository.formatRupiah(newLimit)}.")
        }
    }

    fun deletePocketMoneyAuditLogsPermanent(logIds: Set<String>) {
        val removed = pocketMoneyRepo.deletePocketMoneyAuditLogsPermanent(logIds)
        val msg = if (removed > 0) {
            "🗑️ $removed log aktivitas uang saku dihapus secara permanen."
        } else {
            "Tidak ada log aktivitas uang saku yang dipilih untuk dihapus."
        }
        sharedUiState.update { it.copy(snackbarMessage = msg) }
    }

    fun deleteAllPocketMoneyAuditLogsPermanent() {
        val removed = pocketMoneyRepo.deleteAllPocketMoneyAuditLogsPermanent()
        val msg = if (removed > 0) {
            "🗑️ Seluruh ($removed) log aktivitas uang saku berhasil dihapus permanen."
        } else {
            "Log aktivitas uang saku sudah kosong."
        }
        sharedUiState.update { it.copy(snackbarMessage = msg) }
    }

    fun topUpPocketMoneyViaDana(studentId: String, amount: Long, payerName: String) {
        if (!repository.currentUser.value.role.canDepositPocketMoney) {
            sharedUiState.update {
                it.copy(snackbarMessage = "Akses ditolak: Penyetoran Uang Saku hanya untuk Wali Santri & Bendahara.")
            }
            return
        }
        if (amount <= 0L) {
            sharedUiState.update {
                it.copy(snackbarMessage = "Nominal setoran harus lebih dari Rp 0.")
            }
            return
        }
        pocketMoneyRepo.topUpPocketMoneyViaDana(studentId, amount, payerName)
        sharedUiState.update {
            it.copy(
                paymentProcessing = false,
                snackbarMessage = "Setoran Uang Saku ${SimpRepository.formatRupiah(amount)} ($payerName) berhasil disimpan!"
            )
        }
    }

    fun withdrawPocketMoney(studentId: String, amount: Long, categoryPurpose: String, recordedBy: String) {
        if (!repository.currentUser.value.role.canWithdrawPocketMoney) {
            sharedUiState.update {
                it.copy(snackbarMessage = "Akses ditolak: Penarikan Uang Saku hanya untuk Bendahara, Super Admin, & Pengurus.")
            }
            return
        }
        if (amount <= 0L) {
            sharedUiState.update {
                it.copy(snackbarMessage = "Nominal penarikan harus lebih dari Rp 0.")
            }
            return
        }
        pocketMoneyRepo.withdrawPocketMoney(studentId, amount, categoryPurpose, recordedBy)
        sharedUiState.update {
            it.copy(snackbarMessage = "Catatan pengeluaran ${SimpRepository.formatRupiah(amount)} ($categoryPurpose) tersimpan.")
        }
    }

    fun cancelScheduledPocketMoneyWithdrawal(studentId: String, scheduleLabel: String, recordedBy: String) {
        if (!repository.currentUser.value.role.canWithdrawPocketMoney) {
            sharedUiState.update {
                it.copy(snackbarMessage = "Akses ditolak: Penarikan Uang Saku hanya untuk Bendahara, Super Admin, & Pengurus.")
            }
            return
        }
        val restoredAmount = pocketMoneyRepo.cancelScheduledPocketMoneyWithdrawal(studentId, scheduleLabel, recordedBy)
        if (restoredAmount > 0L) {
            sharedUiState.update {
                it.copy(snackbarMessage = "Batal tandai $scheduleLabel berhasil. Saldo ${SimpRepository.formatRupiah(restoredAmount)} dikembalikan ke tabungan.")
            }
        }
    }

    fun openRfidSettings(student: Student?) {
        sharedUiState.update { it.copy(selectedStudentForRfidSettings = student) }
    }

    fun updateRfidDailyLimit(
        studentId: String,
        dailyLimit: Long,
        singleLimit: Long,
        allowCanteen: Boolean,
        allowCooperative: Boolean,
        allowLaundry: Boolean,
        notifyGuardian: Boolean,
        minimumBalanceThreshold: Long = 15_000L,
        notifyOnLowBalance: Boolean = true
    ) {
        pocketMoneyRepo.updateRfidDailyLimit(
            studentId = studentId,
            dailyLimit = dailyLimit,
            singleLimit = singleLimit,
            allowCanteen = allowCanteen,
            allowCooperative = allowCooperative,
            allowLaundry = allowLaundry,
            notifyGuardian = notifyGuardian,
            minimumBalanceThreshold = minimumBalanceThreshold,
            notifyOnLowBalance = notifyOnLowBalance
        )
        sharedUiState.update {
            it.copy(
                selectedStudentForRfidSettings = null,
                snackbarMessage = "Pengaturan kartu RFID berhasil disimpan (Limit: ${SimpRepository.formatRupiah(dailyLimit)}, Peringatan: ${SimpRepository.formatRupiah(minimumBalanceThreshold)})!"
            )
        }
    }

    fun checkLowBalances(context: Context? = null) {
        val ctx = context?.applicationContext ?: repository.getAppContext() ?: return
        val allowed = runCatching {
            NotificationCooldownManager.canNotifyAndMark(ctx, "auto_low_bal_sweep_24h")
        }.getOrDefault(false)
        if (!allowed) {
            return
        }
        scope.launch(Dispatchers.IO) {
            try {
                val stList = repository.students.value
                val cardMap = rfidCards.value

                stList.forEach { student ->
                    val card = cardMap[student.id]
                    if (card != null && card.notifyOnLowBalance) {
                        val balance = getStudentBalance(student.id)
                        val sent = RfidLowBalanceAlertService.instance.evaluateAndNotify(ctx, student, card, balance)
                        if (sent) {
                            return@launch
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.w("PocketMoneyViewModel", "checkLowBalances failed safely: ${t.message}")
            }
        }
    }

    fun toggleRfidCardBlock(studentId: String, isBlocked: Boolean) {
        pocketMoneyRepo.toggleRfidCardBlock(studentId, isBlocked)
        val msg = if (isBlocked) "Kartu RFID santri berhasil DIBLOKIR demi keamanan." else "Kartu RFID santri berhasil DIAKTIFKAN kembali."
        sharedUiState.update { it.copy(snackbarMessage = msg) }
    }

    fun verifyRfidPinAndUpgrade(studentId: String, candidatePin: String): Boolean =
        pocketMoneyRepo.verifyRfidPinAndUpgrade(studentId, candidatePin)

    fun resetRfidPin(studentId: String, newPin: String) {
        pocketMoneyRepo.resetRfidPin(studentId, newPin)
        sharedUiState.update { it.copy(snackbarMessage = "PIN 4-digit kartu RFID santri berhasil diperbarui!") }
    }

    fun openCanteenTerminal(show: Boolean) {
        if (!show) {
            canteenTerminalService.clearLastResult()
        }
        sharedUiState.update { it.copy(showCanteenTerminalDialog = show) }
    }

    fun processCanteenTapByStudent(
        studentId: String,
        amount: Long,
        orderedItems: List<CanteenOrderItem>,
        cashierName: String = "Kasir Kantin Pesantren #01",
        context: Context? = null
    ): TapTransactionResult {
        val result = canteenTerminalService.processCardTapByStudentId(studentId, amount, orderedItems, cashierName, context)
        when (result) {
            is TapTransactionResult.Success -> {
                val alertMsg = if (result.isLowBalanceAlertTriggered) " (⚠️ Saldo santri menipis, notifikasi terkirim)" else ""
                sharedUiState.update {
                    it.copy(snackbarMessage = "Pembayaran tap RFID berhasil: ${result.studentName} ${SimpRepository.formatRupiah(amount)}$alertMsg")
                }
            }
            is TapTransactionResult.Rejected -> {
                sharedUiState.update {
                    it.copy(snackbarMessage = "Transaksi ditolak: ${result.reasonTitle}")
                }
            }
        }
        return result
    }

    fun processCanteenTapByUid(
        rfidUid: String,
        amount: Long,
        orderedItems: List<CanteenOrderItem>,
        cashierName: String = "Kasir Kantin Pesantren #01",
        context: Context? = null
    ): TapTransactionResult {
        val result = canteenTerminalService.processCardTapByUid(rfidUid, amount, orderedItems, cashierName, context)
        when (result) {
            is TapTransactionResult.Success -> {
                val alertMsg = if (result.isLowBalanceAlertTriggered) " (⚠️ Saldo santri menipis, notifikasi terkirim)" else ""
                sharedUiState.update {
                    it.copy(snackbarMessage = "Pembayaran tap RFID berhasil: ${result.studentName} ${SimpRepository.formatRupiah(amount)}$alertMsg")
                }
            }
            is TapTransactionResult.Rejected -> {
                sharedUiState.update {
                    it.copy(snackbarMessage = "Transaksi ditolak: ${result.reasonTitle}")
                }
            }
        }
        return result
    }
}
