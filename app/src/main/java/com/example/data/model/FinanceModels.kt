package com.example.data.model

enum class InvoiceStatus(val label: String) {
    BELUM_LUNAS("Belum Lunas"),
    LUNAS("Lunas"),
    SEBAGIAN("Cicilan"),
    KEDALUWARSA("Kedaluwarsa")
}

data class FeeType(
    val id: String,
    val name: String,
    val standardAmount: Long,
    val category: String, // "Syahriah Bulanan", "Makan", "Sekolah", "Uang Saku", "Kas Kamar"
    val isRecurring: Boolean = true
)

private object InvoiceDateParserCache {
    private val ID_LOCALE = java.util.Locale.forLanguageTag("id-ID")
    private val MISSING_MARKER = Long.MIN_VALUE

    private val idFormatters = ThreadLocal.withInitial {
        listOf("dd MMM yyyy", "dd MMMM yyyy", "yyyy-MM-dd", "dd/MM/yyyy", "dd-MM-yyyy").map { pattern ->
            java.text.SimpleDateFormat(pattern, ID_LOCALE).apply { isLenient = true }
        }
    }
    private val enFormatters = ThreadLocal.withInitial {
        listOf("dd MMM yyyy", "dd MMMM yyyy").map { pattern ->
            java.text.SimpleDateFormat(pattern, java.util.Locale.ENGLISH).apply { isLenient = true }
        }
    }
    private val monthToEnglishRules: List<Pair<Regex, String>> = listOf(
        Regex("(?i)\\bJanuari\\b") to "Jan",
        Regex("(?i)\\bFebruari\\b|\\bPebruari\\b|\\bPeb\\b") to "Feb",
        Regex("(?i)\\bMaret\\b") to "Mar",
        Regex("(?i)\\bApril\\b") to "Apr",
        Regex("(?i)\\bMei\\b") to "May",
        Regex("(?i)\\bJuni\\b") to "Jun",
        Regex("(?i)\\bJuli\\b") to "Jul",
        Regex("(?i)\\bAgustus\\b|\\bAgu\\b|\\bAgs\\b|\\bAgt\\b") to "Aug",
        Regex("(?i)\\bSeptember\\b|\\bSept\\b") to "Sep",
        Regex("(?i)\\bOktober\\b|\\bOkt\\b") to "Oct",
        Regex("(?i)\\bNovember\\b|\\bNopember\\b|\\bNop\\b") to "Nov",
        Regex("(?i)\\bDesember\\b|\\bDes\\b") to "Dec"
    )
    private val parsedCache = java.util.concurrent.ConcurrentHashMap<String, Long>()

    fun parseDueDateMillis(raw: String): Long? {
        val cached = parsedCache[raw]
        if (cached != null) return if (cached == MISSING_MARKER) null else cached

        var result: Long? = null
        val localIdFmts = idFormatters.get().orEmpty()
        for (fmt in localIdFmts) {
            try {
                val parsed = fmt.parse(raw)
                if (parsed != null) {
                    result = parsed.time
                    break
                }
            } catch (_: Exception) {
                // Expected mismatch when probing multiple Indonesian date formats
            }
        }

        if (result == null) {
            var normalizedEnglish = raw
            for ((regex, replacement) in monthToEnglishRules) {
                normalizedEnglish = normalizedEnglish.replace(regex, replacement)
            }
            val localEnFmts = enFormatters.get().orEmpty()
            for (fmt in localEnFmts) {
                try {
                    val parsed = fmt.parse(normalizedEnglish)
                    if (parsed != null) {
                        result = parsed.time
                        break
                    }
                } catch (_: Exception) {
                    // Expected mismatch when probing multiple English date formats
                }
            }
        }

        if (parsedCache.size > 256) parsedCache.clear()
        parsedCache[raw] = result ?: MISSING_MARKER
        return result
    }
}

data class Invoice(
    val id: String,
    val invoiceNumber: String, // e.g. "INV-202610-0012"
    val studentId: String,
    val studentName: String,
    val guardianName: String,
    val title: String, // e.g. "Syahriah"
    val category: String,
    val amount: Long,
    val paidAmount: Long = 0L,
    val dueDate: String,
    val createdAt: String,
    val status: InvoiceStatus = InvoiceStatus.BELUM_LUNAS,
    val description: String = ""
) {
    val remainingBalance: Long get() = (amount - paidAmount).coerceAtLeast(0L)

    private fun parseDueDateMillis(): Long? {
        val raw = dueDate.trim()
        if (raw.isEmpty()) return null
        return InvoiceDateParserCache.parseDueDateMillis(raw)
    }

    val isApproachingDueDate: Boolean
        get() {
            if (status == InvoiceStatus.LUNAS) return false
            val lower = dueDate.lowercase().trim()
            if (lower.contains("hari ini") || lower.contains("besok") || lower.contains("segera")) return true

            return try {
                val targetTime = parseDueDateMillis()
                if (targetTime != null) {
                    val now = System.currentTimeMillis()
                    val diffDays = (targetTime - now) / (1000L * 60L * 60L * 24L)
                    diffDays in -30..7
                } else {
                    false
                }
            } catch (e: Exception) {
                false
            }
        }

    val dueUrgencyLabel: String
        get() {
            if (status == InvoiceStatus.LUNAS) return "Lunas"
            val lower = dueDate.lowercase().trim()
            if (lower.contains("hari ini")) return "Jatuh Tempo Hari Ini"
            if (lower.contains("besok")) return "Jatuh Tempo Besok"
            return try {
                val targetTime = parseDueDateMillis()
                if (targetTime != null) {
                    val now = System.currentTimeMillis()
                    val diffDays = (targetTime - now) / (1000L * 60L * 60L * 24L)
                    when {
                        diffDays < 0 -> "Terlambat ${-diffDays} hari"
                        diffDays == 0L -> "Jatuh Tempo Hari Ini"
                        diffDays == 1L -> "Jatuh Tempo Besok"
                        else -> "Jatuh Tempo $diffDays hari lagi"
                    }
                } else {
                    "Mendekati Jatuh Tempo"
                }
            } catch (e: Exception) {
                "Mendekati Jatuh Tempo"
            }
        }
}

enum class PaymentMethod(
    val label: String,
    val providerName: String,
    val bankCode: String = "",
    val accountNumber: String = "",
    val accountHolder: String = "PP Al-Mustaqim"
) {
    TRANSFER_BRI(
        label = "Bank BRI (Rek. Resmi Bendahara)",
        providerName = "Bank BRI (6042-01-032699-53-0 a.n. Diyah Mitakur Raifah)",
        bankCode = "002",
        accountNumber = "6042-01-032699-53-0",
        accountHolder = "Diyah Mitakur Raifah"
    ),
    DANA_EWALLET(
        label = "Wallet DANA (085700220282 a/n widodo)",
        providerName = "Wallet DANA (085700220282 a/n widodo)",
        bankCode = "DANA",
        accountNumber = "085700220282",
        accountHolder = "widodo"
    ),
    TUNAI_KASIR(
        label = "Cash Kantor Bendahara",
        providerName = "Kasir Keuangan Pondok",
        bankCode = "CASH",
        accountNumber = "LOKET-01",
        accountHolder = "Kantor Bendahara Pesantren"
    ),
    SALDO_TABUNGAN(
        label = "Potong Otomatis Saldo Tabungan",
        providerName = "Dompet & Buku Tabungan Santri",
        bankCode = "TABUNGAN",
        accountNumber = "INTERNAL-WALLET",
        accountHolder = "Saldo Tabungan Santri"
    ),
    MIDTRANS_GATEWAY(
        label = "Payment Gateway Otomatis",
        providerName = "Midtrans Snap & Core API",
        bankCode = "MIDTRANS",
        accountNumber = "AUTO-CHECKOUT",
        accountHolder = "PP Al-Mustaqim Gateway"
    ),
    // Backward compatibility aliases
    QRIS_DANA(
        label = "QRIS Dinamis (DANA / M-Banking)",
        providerName = "DANA Merchant QRIS",
        bankCode = "QRIS",
        accountNumber = "NMID: ID1020023849182",
        accountHolder = "PP Al-Mustaqim"
    ),
    
}

enum class PaymentStatus(val label: String) {
    PENDING("Menunggu Pembayaran"),
    PROCESSING("Verifikasi DANA Gateway"),
    SUCCESS("Berhasil"),
    FAILED("Gagal")
}

enum class GatewayChannel(val label: String, val midtransPaymentType: String) {
    SNAP_ALL("Snap All-In-One (QRIS, VA, E-Wallet)", "snap"),
    QRIS_CORE("QRIS Instan Core API", "qris"),
    BRI_VA("BRI Virtual Account", "bank_transfer")
}

enum class GatewayTransactionStatus(val label: String) {
    PENDING("Menunggu Pembayaran"),
    SETTLEMENT("Terbayar (Settled)"),
    EXPIRE("Kedaluwarsa"),
    CANCEL("Dibatalkan"),
    FAILURE("Gagal")
}

data class PaymentGatewayTransaction(
    val id: String,
    val orderId: String,
    val invoiceId: String,
    val invoiceNumber: String,
    val studentId: String,
    val studentName: String,
    val grossAmount: Long,
    val channel: GatewayChannel = GatewayChannel.SNAP_ALL,
    val provider: String = "Midtrans",
    val snapToken: String = "",
    val redirectUrl: String = "",
    val qrStringOrUrl: String = "",
    val vaNumber: String = "",
    val status: GatewayTransactionStatus = GatewayTransactionStatus.PENDING,
    val paymentTypeRaw: String = "",
    val isSandbox: Boolean = true,
    val isReconciled: Boolean = false,
    val createdAt: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

data class PaymentTransaction(
    val id: String,
    val transactionRef: String, // e.g. "TRX-DANA-20261028-9842"
    val invoiceId: String,
    val invoiceTitle: String,
    val studentName: String,
    val payerName: String,
    val payerPhone: String,
    val amount: Long,
    val paymentMethod: PaymentMethod,
    val status: PaymentStatus,
    val createdAt: String,
    val paidAt: String? = null,
    val receiptNumber: String? = null,
    val qrPayload: String? = null, // for QRIS representation
    val idempotencyKey: String
)

data class Receipt(
    val receiptNumber: String, // e.g. "KWT-ALMUSTAQIM-202610-0891"
    val transactionRef: String,
    val invoiceNumber: String,
    val studentName: String,
    val studentNis: String,
    val guardianName: String,
    val paymentTitle: String,
    val amount: Long,
    val paymentMethod: String,
    val issuedDate: String,
    val treasurerName: String = "Diyah Mitakur Raifah (Bendahara)",
    val notes: String = "Pembayaran dinyatakan sah terverifikasi sistem SIMP Al-Mustaqim."
)

/**
 * Konfigurasi Komponen Biaya Bulanan yang ditentukan oleh Bendahara Pesantren:
 * - Uang Makan (Rp 350.000)
 * - Infaq Sekolah (Rp 100.000)
 * - Kas Kamar (Rp 8.000)
 * Dapat diatur ulang nominalnya oleh Admin / Bendahara jika terjadi kenaikan tarif di masa mendatang.
 */
data class MonthlyFeeConfig(
    val id: String = "cfg_syahriah_default",
    val targetMonth: String = "November",
    val targetYear: Int = 2026,
    // Tiga Komponen Iuran Utama
    val uangMakan: Long = 350_000L,
    val infaqSekolah: Long = 100_000L,
    val kasKamar: Long = 2_000L,
    // Kompatibilitas properti lama
    val syahriahPokok: Long = 0L,
    val cateringAsrama: Long = 350_000L,
    val madinKitab: Long = 100_000L,
    val healthCleanliness: Long = 8_000L,
    val extraActivity: Long = 0L,
    val dueDate: String = "10 November 2026",
    val notes: String = "Syahriah bulanan resmi: Uang Makan Rp 350.000, Infaq Sekolah Rp 100.000, Kas Kamar Rp 8.000 (Rek BRI: 6042-01-032699-53-0 a.n. Diyah Mitakur Raifah).",
    val targetClass: String = "Semua Jenjang"
) {
    val totalMonthlyFee: Long
        get() = uangMakan + infaqSekolah + kasKamar

    val monthYearLabel: String
        get() = "$targetMonth $targetYear"
}

/**
 * Pilihan nominal Infak Operasional Sekolah per santri:
 * 25k, 50k, 75k, 100k, 125k, 150k (dan Lainnya untuk nominal kustom).
 */
enum class SchoolInfaqOption(val label: String, val amount: Long?) {
    INFAQ_25K("25k", 25_000L),
    INFAQ_50K("50k", 50_000L),
    INFAQ_75K("75k", 75_000L),
    INFAQ_100K("100k", 100_000L),
    INFAQ_125K("125k", 125_000L),
    INFAQ_150K("150k", 150_000L),
    LAINNYA("Lainnya", null);

    companion object {
        val standardPresets: List<SchoolInfaqOption> = listOf(
            INFAQ_25K,
            INFAQ_50K,
            INFAQ_75K,
            INFAQ_100K,
            INFAQ_125K,
            INFAQ_150K
        )

        fun fromAmount(amount: Long): SchoolInfaqOption =
            entries.firstOrNull { it.amount == amount } ?: LAINNYA
    }
}

/**
 * Payload data input penerimaan transferan manual dari Bendahara.
 */
data class ManualTransferReceiptRequest(
    val studentId: String,
    val invoiceId: String? = null,
    val purposeType: String = "TAGIHAN", // "TAGIHAN" or "TOPUP_SALDO"
    val paymentMethod: PaymentMethod = PaymentMethod.TRANSFER_BRI,
    val senderBankName: String = "Bank BRI",
    val senderAccountName: String,
    val senderAccountNumber: String = "",
    val targetPesantrenBank: String = "Bank BRI (6042-01-032699-53-0 a.n. Diyah Mitakur Raifah)",
    val bankReferenceNumber: String,
    val amount: Long,
    val transferDate: String,
    val notes: String = "",
    val proofUri: String? = null
)

