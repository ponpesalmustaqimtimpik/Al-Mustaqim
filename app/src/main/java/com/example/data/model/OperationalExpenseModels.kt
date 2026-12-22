package com.example.data.model

/**
 * Kategori pengeluaran kas pondok pesantren.
 * Pilihan aktif di UI khusus untuk Keperluan Santri (`isSantriNeed = true`).
 * Kategori lama dipertahankan (`isSantriNeed = false`) hanya demi kompatibilitas data/riwayat lama.
 */
enum class ExpenseCategory(
    val label: String,
    val iconName: String,
    val isSantriNeed: Boolean = true
) {
    DAPUR_SANTRI("Logistik Dapur", "Restaurant", isSantriNeed = true),
    KESEHATAN_SANTRI("Kesehatan & Obat Santri (UKS)", "MedicalServices", isSantriNeed = true),
    PENDIDIKAN_SANTRI("Kitab, Buku & ATK Santri", "MenuBook", isSantriNeed = true),
    KEBERSIHAN_ASRAMA_SANTRI("Kebersihan & Kamar Santri", "CleanHands", isSantriNeed = true),
    KEGIATAN_SANTRI("Kegiatan & Pembinaan Santri", "Groups", isSantriNeed = true),
    KEPERLUAN_SANTRI_LAIN("Keperluan Santri Lainnya", "VolunteerActivism", isSantriNeed = true),

    // Kategori legacy (tidak ditampilkan di pilihan input/filter baru)
    LISTRIK_AIR("Listrik & Air", "Bolt", isSantriNeed = false),
    PEMELIHARAAN("Pemeliharaan Bangunan", "Build", isSantriNeed = false),
    BISYARAH_ASATIDZ("Bisyarah Asatidz", "Payments", isSantriNeed = false),
    OPERASIONAL_LAIN("Operasional Lainnya", "MoreHoriz", isSantriNeed = false);

    companion object {
        val santriCategories: List<ExpenseCategory> = entries.filter { it.isSantriNeed }

        fun fromLabel(label: String): ExpenseCategory {
            if (label.equals("Logistik Dapur", ignoreCase = true) ||
                label.equals("Konsumsi & Dapur Santri", ignoreCase = true) ||
                label.equals("Belanja Dapur Santri", ignoreCase = true)
            ) {
                return DAPUR_SANTRI
            }
            return entries.find { it.label.equals(label, ignoreCase = true) } ?: KEPERLUAN_SANTRI_LAIN
        }
    }
}

/**
 * Entitas data pengeluaran kas operasional pondok
 */
data class OperationalExpense(
    val id: String,
    val title: String,
    val category: ExpenseCategory,
    val amount: Long,
    val date: String, // e.g. "11 Nov 2026"
    val timestamp: Long = System.currentTimeMillis(),
    val recordedBy: String = "Bendahara (Ustzh. Diyah)",
    val notes: String = "",
    val receiptReference: String = "",
    val fundSource: String = FUND_SOURCE_GENERAL
) {
    companion object {
        const val FUND_SOURCE_GENERAL = "KAS_UMUM"
        const val FUND_SOURCE_WEEKLY_2RB_MALAM_SENIN = "KAS_2RB_MALAM_SENIN"
    }
}

/**
 * Rekapitulasi per siklus Minggu Malam Senin untuk penampungan dana Rp 2.000 ke Menu Kas
 */
data class Weekly2rbCycleBreakdown(
    val cycleKey: String,
    val label: String,
    val santriCount: Int,
    val totalAmount: Long
)

/**
 * Ringkasan Menu Khusus Penampungan Dana Potongan Rp 2.000 Setiap Minggu Malam Senin di Menu Kas
 */
data class Weekly2rbPoolSummary(
    val totalCollected: Long,
    val totalTransactionsCount: Int,
    val totalDisbursed: Long,
    val remainingBalance: Long,
    val poolTransactions: List<PocketMoneyTransaction>,
    val poolExpenses: List<OperationalExpense>,
    val cycleBreakdowns: List<Weekly2rbCycleBreakdown>
)

fun PocketMoneyTransaction.isWeekly2rbMalamSeninTransaction(): Boolean {
    return type == PocketMoneyType.OUT &&
        !isArchivedDepleted &&
        (referenceNo.startsWith("AUTO2RB/") ||
            categoryPurpose.contains("Potong Otomatis Mingguan", ignoreCase = true))
}

fun calculateWeekly2rbPoolSummary(
    transactions: List<PocketMoneyTransaction>,
    expenses: List<OperationalExpense>
): Weekly2rbPoolSummary {
    val poolTxs = transactions
        .filter { it.isWeekly2rbMalamSeninTransaction() }

    val poolExpenses = expenses
        .filter { it.fundSource == OperationalExpense.FUND_SOURCE_WEEKLY_2RB_MALAM_SENIN }
        .sortedByDescending { it.timestamp }

    val totalCollected = poolTxs.sumOf { it.amount }
    val totalDisbursed = poolExpenses.sumOf { it.amount }
    val remaining = totalCollected - totalDisbursed

    val groupedByCycle = poolTxs.groupBy { tx ->
        if (tx.referenceNo.startsWith("AUTO2RB/")) {
            val parts = tx.referenceNo.split("/")
            parts.getOrNull(1)?.ifBlank { tx.date.substringAfterLast(",").trim() } ?: tx.date
        } else {
            tx.date.substringBefore(",").trim().ifBlank { "Minggu Malam Senin" }
        }
    }

    val cycleBreakdowns = groupedByCycle.map { (cycleKey, list) ->
        val niceLabel = if (cycleKey.startsWith("MMS-")) {
            "Siklus Malam Senin (${cycleKey.removePrefix("MMS-")})"
        } else {
            cycleKey
        }
        Weekly2rbCycleBreakdown(
            cycleKey = cycleKey,
            label = niceLabel,
            santriCount = list.map { it.studentId }.distinct().size,
            totalAmount = list.sumOf { it.amount }
        )
    }

    return Weekly2rbPoolSummary(
        totalCollected = totalCollected,
        totalTransactionsCount = poolTxs.size,
        totalDisbursed = totalDisbursed,
        remainingBalance = remaining,
        poolTransactions = poolTxs,
        poolExpenses = poolExpenses,
        cycleBreakdowns = cycleBreakdowns
    )
}

/**
 * Ringkasan Kas Operasional vs Penerimaan Syahriyah Bulan Berjalan
 */
data class OperationalCashflowSummary(
    val totalSyahriyahIncome: Long,
    val totalOperationalExpense: Long,
    val netBalance: Long, // Income - Expense
    val expenseByCategory: Map<ExpenseCategory, Long>,
    val periodMonth: String = "November 2026"
)
