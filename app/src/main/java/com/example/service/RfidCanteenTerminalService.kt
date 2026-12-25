package com.example.service

import com.example.data.model.*
import com.example.data.repository.SimpRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Service untuk menangani pembacaan kartu NFC/RFID fisik maupun simulasi tap kartu santri
 * pada terminal kasir kantin pesantren (POS Canteen Terminal).
 *
 * Menerapkan business logic ketat sesuai pengaturan wali santri:
 * - Validasi UID kartu
 * - Validasi status blokir kartu
 * - Validasi izin kategori merchant (Kantin)
 * - Validasi batas maksimum satu kali transaksi
 * - Validasi sisa limit belanja harian
 * - Validasi kecukupan saldo dompet uang saku santri
 * - Pencatatan mutasi otomatis & simulasi pengiriman notifikasi ke wali santri
 */
class RfidCanteenTerminalService(
    private val repository: SimpRepository = SimpRepository.getInstance()
) {
    constructor(context: android.content.Context?) : this(SimpRepository.getInstance(context))

    private val tapLock = Any()
    private val recentTapTimestamps = ConcurrentHashMap<String, Long>()

    companion object {
        private const val DOUBLE_TAP_DEBOUNCE_MS = 2500L
    }

    private val _lastTransactionResult = MutableStateFlow<TapTransactionResult?>(null)
    val lastTransactionResult: StateFlow<TapTransactionResult?> = _lastTransactionResult.asStateFlow()

    private val _isTerminalBusy = MutableStateFlow(false)
    val isTerminalBusy: StateFlow<Boolean> = _isTerminalBusy.asStateFlow()

    val canteenMenu: List<CanteenMenuItem> = listOf(
        CanteenMenuItem("menu_01", "Nasi Soto Ayam Santri", 12000L, "Makanan", "Makanan"),
        CanteenMenuItem("menu_02", "Nasi Rames Telur & Sayur", 10000L, "Makanan", "Makanan"),
        CanteenMenuItem("menu_03", "Roti Bakar Cokelat Keju", 7000L, "Makanan", "Roti"),
        CanteenMenuItem("menu_04", "Es Teh Manis Jumbo", 3000L, "Minuman", "Minuman"),
        CanteenMenuItem("menu_05", "Susu Segar Pasteurisasi", 5000L, "Minuman", "Susu"),
        CanteenMenuItem("menu_06", "Air Mineral Botol 600ml", 3500L, "Minuman", "Air"),
        CanteenMenuItem("menu_07", "Paket Snack Keripik & Buah", 4000L, "Snack", "Snack"),
        CanteenMenuItem("menu_08", "Gorengan Tempe & Bakwan (2 pcs)", 3000L, "Snack", "Snack")
    )

    /**
     * Mengonversi byte array tag UID dari sensor NFC Android ke format heksadesimal standar (misal: "53:A2:89:1B").
     */
    fun parseNfcTagUid(tagBytes: ByteArray?): String {
        if (tagBytes == null || tagBytes.isEmpty()) return ""
        return tagBytes.joinToString(":") { String.format(Locale.ROOT, "%02X", it) }
    }

    /**
     * Memproses transaksi tap kartu berdasarkan UID NFC/RFID fisik atau simulasi secara atomik.
     */
    fun processCardTapByUid(
        rfidUid: String,
        amount: Long,
        orderedItems: List<CanteenOrderItem>,
        cashierName: String = "Kasir Kantin Pesantren #01",
        context: android.content.Context? = null
    ): TapTransactionResult = synchronized(tapLock) {
        val normalizedUid = rfidUid.trim().uppercase()
        if (_isTerminalBusy.value) {
            return@synchronized TapTransactionResult.Rejected(
                studentName = null,
                rfidUid = normalizedUid,
                reasonTitle = "TERMINAL SIBUK",
                reasonMessage = "Transaksi sebelumnya sedang diproses. Mohon tunggu sesaat sebelum tap ulang.",
                rejectCode = RejectCode.SINGLE_TRANSACTION_LIMIT_EXCEEDED
            )
        }
        _isTerminalBusy.value = true
        try {
            // Cari kartu berdasarkan UID
            val cardsMap = repository.rfidCards.value
            val card = cardsMap.values.find {
                it.rfidUid.equals(normalizedUid, ignoreCase = true) ||
                    it.studentNis.equals(normalizedUid, ignoreCase = true) ||
                    it.studentId.equals(normalizedUid, ignoreCase = true)
            }

            val result = if (card == null) {
                TapTransactionResult.Rejected(
                    studentName = null,
                    rfidUid = normalizedUid,
                    reasonTitle = "Kartu Tidak Dikenali",
                    reasonMessage = "UID Kartu '$normalizedUid' belum terdaftar di sistem SIMP Pesantren Al-Mustaqim.",
                    rejectCode = RejectCode.CARD_NOT_FOUND
                )
            } else {
                validateAndExecuteTap(card, amount, orderedItems, cashierName, context)
            }

            _lastTransactionResult.value = result
            result
        } finally {
            _isTerminalBusy.value = false
        }
    }

    /**
     * Memproses tap cepat berdasarkan data santri (simulasi di terminal kantin) secara atomik.
     */
    fun processCardTapByStudentId(
        studentId: String,
        amount: Long,
        orderedItems: List<CanteenOrderItem>,
        cashierName: String = "Kasir Kantin Pesantren #01",
        context: android.content.Context? = null
    ): TapTransactionResult = synchronized(tapLock) {
        if (_isTerminalBusy.value) {
            return@synchronized TapTransactionResult.Rejected(
                studentName = null,
                rfidUid = studentId,
                reasonTitle = "TERMINAL SIBUK",
                reasonMessage = "Transaksi sebelumnya sedang diproses. Mohon tunggu sesaat sebelum tap ulang.",
                rejectCode = RejectCode.SINGLE_TRANSACTION_LIMIT_EXCEEDED
            )
        }
        _isTerminalBusy.value = true
        try {
            val cardsMap = repository.rfidCards.value
            val card = cardsMap[studentId] ?: run {
                val student = repository.students.value.find { it.id == studentId }
                if (student != null) {
                    repository.ensureRfidCardForStudent(student)
                } else {
                    null
                }
            }

            val result = if (card == null) {
                TapTransactionResult.Rejected(
                    studentName = null,
                    rfidUid = studentId,
                    reasonTitle = "Kartu Santri Belum Dibuat",
                    reasonMessage = "Santri dengan ID '$studentId' belum memiliki kartu RFID terdaftar.",
                    rejectCode = RejectCode.CARD_NOT_FOUND
                )
            } else {
                validateAndExecuteTap(card, amount, orderedItems, cashierName, context)
            }

            _lastTransactionResult.value = result
            result
        } finally {
            _isTerminalBusy.value = false
        }
    }

    /**
     * Validasi aturan bisnis limit harian, blokir kartu, izin kantin, dan saldo dompet saku.
     */
    private fun validateAndExecuteTap(
        card: StudentRfidCard,
        amount: Long,
        orderedItems: List<CanteenOrderItem>,
        cashierName: String,
        context: android.content.Context? = null
    ): TapTransactionResult {
        val dedupKey = "${card.studentId}|$amount"
        val nowMs = System.currentTimeMillis()
        val lastSameTapMs = recentTapTimestamps[dedupKey]
        if (lastSameTapMs != null && (nowMs - lastSameTapMs) < DOUBLE_TAP_DEBOUNCE_MS) {
            return TapTransactionResult.Rejected(
                studentName = card.studentName,
                rfidUid = card.rfidUid,
                reasonTitle = "TAP GANDA DICEGAH",
                reasonMessage = "Kartu ${card.studentName} baru saja terdeteksi untuk nominal yang sama. Tunggu sebentar untuk mencegah potongan ganda.",
                rejectCode = RejectCode.SINGLE_TRANSACTION_LIMIT_EXCEEDED
            )
        }

        val student = repository.students.value.find { it.id == card.studentId }
        val guardianName = student?.guardianName ?: "Bpk. Bambang Santoso"
        val guardianPhone = student?.guardianPhone ?: "0812-9876-5432"
        val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val spentToday = card.effectiveTodaySpent(todayIso)

        // 1. Validasi Status Blokir Kartu
        if (card.isBlocked) {
            return TapTransactionResult.Rejected(
                studentName = card.studentName,
                rfidUid = card.rfidUid,
                reasonTitle = "KARTU TERBLOKIR",
                reasonMessage = "Kartu santri ${card.studentName} sedang DIBLOKIR oleh wali santri. Transaksi ditolak demi keamanan dana.",
                rejectCode = RejectCode.CARD_BLOCKED
            )
        }

        // 2. Validasi Izin Kategori Merchant Kantin
        if (!card.allowCanteen) {
            return TapTransactionResult.Rejected(
                studentName = card.studentName,
                rfidUid = card.rfidUid,
                reasonTitle = "IZIN KANTIN DIBATASI",
                reasonMessage = "Wali santri menonaktifkan izin berbelanja di Kantin Pesantren untuk kartu ${card.studentName}.",
                rejectCode = RejectCode.CANTEEN_DISALLOWED_BY_PARENT
            )
        }

        // 3. Validasi Limit Sekali Transaksi (Single Transaction Limit)
        if (card.singleTransactionLimit > 0L && amount > card.singleTransactionLimit) {
            return TapTransactionResult.Rejected(
                studentName = card.studentName,
                rfidUid = card.rfidUid,
                reasonTitle = "MELEBIHI LIMIT SEKALI TRANSAKSI",
                reasonMessage = "Nominal transaksi (${SimpRepository.formatRupiah(amount)}) melampaui batas sekali belanja yang diizinkan wali santri (${SimpRepository.formatRupiah(card.singleTransactionLimit)}).",
                rejectCode = RejectCode.SINGLE_TRANSACTION_LIMIT_EXCEEDED
            )
        }

        // 4. Validasi Spending Guardrails (Kunci Belanja Saat Saldo Rp 0 / Ada Tunggakan & Limit Harian Dinamis)
        val currentBalance = repository.getStudentBalance(card.studentId)
        val pendingDebt = repository.getStudentDebt(card.studentId)
        val controlConfig = repository.getEffectiveControlPolicyForStudent(card.studentId)

        if (controlConfig.blockFreeSpendingOnZeroOrDebt && (currentBalance <= 0L || pendingDebt > 0L)) {
            val lockDetail = if (pendingDebt > 0L) {
                "Masih terdapat tunggakan potongan terjadwal sebesar ${SimpRepository.formatRupiah(pendingDebt)}. Belanja jajan reguler terkunci otomatis hingga top-up terverifikasi."
            } else {
                "Saldo uang saku Rp 0. Belanja jajan reguler terkunci otomatis hingga top-up terverifikasi."
            }
            return TapTransactionResult.Rejected(
                studentName = card.studentName,
                rfidUid = card.rfidUid,
                reasonTitle = "BELANJA JAJAN TERKUNCI",
                reasonMessage = lockDetail,
                rejectCode = RejectCode.INSUFFICIENT_BALANCE
            )
        }

        val guardianDailyLimit = student?.dailyCanteenSpendingLimit?.takeIf { it > 0L } ?: card.dailySpendingLimit
        val baseDailyLimit = if (card.dailySpendingLimit > 0L) {
            minOf(card.dailySpendingLimit, guardianDailyLimit)
        } else {
            guardianDailyLimit
        }
        val effectiveDailyLimit = if (currentBalance <= controlConfig.safetyBufferAmount) {
            minOf(baseDailyLimit, controlConfig.lowBalanceDailyLimit)
        } else {
            baseDailyLimit
        }
        val remainingDaily = (effectiveDailyLimit - spentToday).coerceAtLeast(0L)

        // Validasi jika total belanja hari ini sudah mencapai limit dinamis
        if (spentToday >= effectiveDailyLimit) {
            val tierLabel = if (currentBalance <= controlConfig.safetyBufferAmount) " (Mode Saldo Menipis)" else ""
            return TapTransactionResult.Rejected(
                studentName = card.studentName,
                rfidUid = card.rfidUid,
                reasonTitle = "LIMIT BELANJA HARIAN HABIS",
                reasonMessage = "Total belanja santri ${card.studentName} hari ini (${SimpRepository.formatRupiah(spentToday)}) telah mencapai batas limit harian$tierLabel (${SimpRepository.formatRupiah(effectiveDailyLimit)}). Transaksi ditolak.",
                rejectCode = RejectCode.DAILY_LIMIT_EXCEEDED
            )
        }

        // Validasi jika nominal transaksi melebihi sisa limit harian dinamis
        if (amount > remainingDaily) {
            val tierLabel = if (currentBalance <= controlConfig.safetyBufferAmount) " (Mode Saldo Menipis)" else ""
            return TapTransactionResult.Rejected(
                studentName = card.studentName,
                rfidUid = card.rfidUid,
                reasonTitle = "MELEBIHI LIMIT BELANJA HARIAN",
                reasonMessage = "Transaksi sebesar ${SimpRepository.formatRupiah(amount)} melampaui sisa kuota belanja harian hari ini (${SimpRepository.formatRupiah(remainingDaily)} dari total limit$tierLabel ${SimpRepository.formatRupiah(effectiveDailyLimit)}).",
                rejectCode = RejectCode.DAILY_LIMIT_EXCEEDED
            )
        }

        // 5. Validasi Kecukupan Saldo Dompet Uang Saku
        if (currentBalance < amount) {
            return TapTransactionResult.Rejected(
                studentName = card.studentName,
                rfidUid = card.rfidUid,
                reasonTitle = "SALDO UANG SAKU KURANG",
                reasonMessage = "Saldo uang saku santri saat ini ${SimpRepository.formatRupiah(currentBalance)}, tidak mencukupi untuk pembayaran ${SimpRepository.formatRupiah(amount)}.",
                rejectCode = RejectCode.INSUFFICIENT_BALANCE
            )
        }

        // === EKSEKUSI TRANSAKSI BERHASIL ===
        val itemsSummary = if (orderedItems.isNotEmpty()) {
            orderedItems.joinToString(", ") { "${it.item.name} (${it.quantity}x)" }
        } else {
            "Menu Kantin Pesantren"
        }

        val nowWib = SimpleDateFormat("HH:mm 'WIB'", Locale.getDefault()).format(Date())
        val fullDate = SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", Locale.getDefault()).format(Date())
        val transactionId = "TRX-NFC-CANTEEN-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.getDefault()).format(Date())}"

        // 1. Perbarui akumulasi pengeluaran harian kartu RFID santri (reset otomatis bila hari berganti)
        val updatedSpentToday = spentToday + amount
        val updatedCard = card.copy(
            todaySpentAmount = updatedSpentToday,
            lastSpentDate = todayIso,
            lastTransactionAt = "Hari ini, $nowWib (Kantin)"
        )

        // 2. Eksekusi potongan saldo + mutasi + update kartu RFID secara atomik (Firestore runTransaction + serverTimestamp + deterministic UUID)
        repository.executeRfidCanteenPurchaseAtomic(
            studentId = card.studentId,
            amount = amount,
            itemsSummary = itemsSummary,
            todayIso = todayIso,
            spentTodayBefore = spentToday,
            updatedCard = updatedCard,
            cashierName = cashierName,
            referenceNo = transactionId,
            context = context
        )

        val newBalance = (currentBalance - amount).coerceAtLeast(0L)
        val remainingLimitAfter = (effectiveDailyLimit - updatedSpentToday).coerceAtLeast(0L)

        // 3. Catat audit trail spesifik tap RFID
        repository.addAuditLog(
            actor = cashierName,
            role = "Kasir Kantin",
            actionType = "RFID_CANTEEN_TAP_PAYMENT",
            description = "Tap RFID Sukses: ${card.studentName} (${card.rfidUid}) membayar ${SimpRepository.formatRupiah(amount)} untuk $itemsSummary. Sisa limit harian: ${SimpRepository.formatRupiah(remainingLimitAfter)}."
        )

        // 4. Periksa apakah saldo uang saku santri menipis di bawah ambang batas (low balance threshold)
        val currentUser = repository.currentUser.value
        val isLowBalancePrefEnabled = currentUser?.lowBalanceNotificationEnabled ?: true
        val isCanteenPrefEnabled = currentUser?.canteenTxNotificationEnabled ?: true

        val isLowBalance = newBalance <= card.minimumBalanceThreshold && card.notifyOnLowBalance && isLowBalancePrefEnabled
        if (isLowBalance && context != null && student != null) {
            RfidLowBalanceAlertService.instance.evaluateAndNotify(context, student, updatedCard, newBalance, currentUser)
        }

        recentTapTimestamps[dedupKey] = nowMs

        return TapTransactionResult.Success(
            transactionId = transactionId,
            studentId = card.studentId,
            studentName = card.studentName,
            studentNis = card.studentNis,
            amount = amount,
            itemsSummary = itemsSummary,
            previousBalance = currentBalance,
            remainingBalance = newBalance,
            dailySpendingLimit = card.dailySpendingLimit,
            todaySpentAmount = updatedSpentToday,
            remainingDailyLimit = remainingLimitAfter,
            timestamp = fullDate,
            isNotificationSentToGuardian = card.notifyGuardianOnEveryTransaction && isCanteenPrefEnabled,
            guardianName = guardianName,
            guardianPhone = guardianPhone,
            isLowBalanceAlertTriggered = isLowBalance
        )
    }

    fun clearLastResult() {
        _lastTransactionResult.value = null
        recentTapTimestamps.clear()
    }
}
