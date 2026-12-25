package com.example.data.model

/**
 * Model data kartu RFID pintar siswa untuk identitas, presensi tap, dan dompet saku santri.
 * Wali santri memiliki kontrol penuh untuk menentukan limit belanja harian, limit per transaksi,
 * izin kategori merchant, serta blokir instan kartu.
 */
data class StudentRfidCard(
    val cardId: String,
    val studentId: String,
    val studentName: String,
    val studentNis: String,
    val dailySpendingLimit: Long = 25_000L,
    val singleTransactionLimit: Long = 20_000L,
    val todaySpentAmount: Long = 0L,
    val lastSpentDate: String = "",
    val isBlocked: Boolean = false,
    // UID fisik kartu; kosong untuk representasi sementara sebelum kartu dibuat/dipasangkan.
    val rfidUid: String = "",
    // Hash PBKDF2 atas PIN kartu (tidak pernah plaintext). Kosong = PIN belum diatur (fail-closed:
    // verifikasi selalu gagal) hingga wali/petugas menetapkan PIN lewat resetRfidPin.
    val pinHash: String = "",
    // Panjang PIN asli (4-6) yang diperlukan pad verifikasi setelah PIN di-hash; 0 = belum diketahui
    // (data legacy: panjang diturunkan dari plaintext sebelum upgrade).
    val pinLength: Int = 0,
    val allowCanteen: Boolean = true,
    val allowCooperative: Boolean = true,
    val allowLaundry: Boolean = true,
    val notifyGuardianOnEveryTransaction: Boolean = true,
    val minimumBalanceThreshold: Long = 15_000L,
    val notifyOnLowBalance: Boolean = true,
    val lastLowBalanceNotifiedAmount: Long = 0L,
    val lastTransactionAt: String = "Hari ini, 10:15 WIB"
) {
    fun effectiveTodaySpent(
        todayDate: String = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
    ): Long = if (lastSpentDate == todayDate) todaySpentAmount else 0L

    val remainingDailyLimit: Long
        get() = (dailySpendingLimit - effectiveTodaySpent()).coerceAtLeast(0L)

    val spendingPercentage: Float
        get() = if (dailySpendingLimit > 0) {
            (effectiveTodaySpent().toFloat() / dailySpendingLimit.toFloat()).coerceIn(0f, 1f)
        } else 0f

    val isLimitExceeded: Boolean
        get() = effectiveTodaySpent() >= dailySpendingLimit
}

