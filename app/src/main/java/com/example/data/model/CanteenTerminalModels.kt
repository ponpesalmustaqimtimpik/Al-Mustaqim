package com.example.data.model

/**
 * Model data untuk menu kantin dan transaksi tap terminal NFC/RFID kasir kantin.
 */
data class CanteenMenuItem(
    val id: String,
    val name: String,
    val price: Long,
    val category: String, // "Makanan", "Minuman", "Snack"
    val iconDescription: String = "Makanan"
)

data class CanteenOrderItem(
    val item: CanteenMenuItem,
    val quantity: Int = 1
) {
    val subtotal: Long get() = item.price * quantity
}

/**
 * Hasil proses pembacaan dan validasi tap kartu RFID/NFC di terminal kasir.
 */
sealed class TapTransactionResult {
    data class Success(
        val transactionId: String,
        val studentId: String,
        val studentName: String,
        val studentNis: String,
        val amount: Long,
        val itemsSummary: String,
        val previousBalance: Long,
        val remainingBalance: Long,
        val dailySpendingLimit: Long,
        val todaySpentAmount: Long,
        val remainingDailyLimit: Long,
        val timestamp: String,
        val isNotificationSentToGuardian: Boolean,
        val guardianName: String,
        val guardianPhone: String,
        val isLowBalanceAlertTriggered: Boolean = false
    ) : TapTransactionResult()

    data class Rejected(
        val studentName: String?,
        val rfidUid: String,
        val reasonTitle: String,
        val reasonMessage: String,
        val rejectCode: RejectCode
    ) : TapTransactionResult()
}

enum class RejectCode {
    CARD_NOT_FOUND,
    CARD_BLOCKED,
    CANTEEN_DISALLOWED_BY_PARENT,
    SINGLE_TRANSACTION_LIMIT_EXCEEDED,
    DAILY_LIMIT_EXCEEDED,
    INSUFFICIENT_BALANCE
}
