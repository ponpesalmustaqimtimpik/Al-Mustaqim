package com.example.data.model

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

enum class DapurIngredientCategory(val label: String) {
    SAYURAN("Sayuran & Pelengkap (Hewani & Nabati)"),
    BUMBU("Bumbu Dapur (1 Minggu)"),
    GAS_LPG("Gas LPG")
}

enum class DapurMealTime(val label: String, val sortOrder: Int) {
    PAGI("Pagi", 0),
    SIANG("Siang", 1),
    MALAM("Malam", 2)
}

enum class DapurBudgetStatus(val label: String) {
    AMAN("Aman"),
    HAMPIR_HABIS("Hampir Habis (>85%)"),
    OVERBUDGET("Overbudget")
}

enum class DapurBudgetCycle(
    val label: String,
    val shortLabel: String,
    val weekMultiplier: Int,
    val mealSessionCount: Int
) {
    MINGGUAN("Mingguan (16x Makan)", "Mingguan", 1, 16),
    DUA_MINGGUAN("2 Mingguan (32x Makan)", "2 Mingguan", 2, 32),
    BULANAN("Bulanan (4 Siklus)", "Bulanan", 4, 64)
}

data class DapurPeriodComparisonRow(
    val periodLabel: String,
    val weekNumber: Int?,
    val mealSessions: Int,
    val estimatedSayuran: Long,
    val estimatedBumbu: Long,
    val estimatedGas: Long,
    val totalEstimated: Long,
    val budgetTarget: Long,
    val difference: Long,
    val actualTracked: Long? = null,
    val isHighlighted: Boolean = false
)

data class DapurIngredientItem(
    val id: String,
    val name: String,
    val category: DapurIngredientCategory,
    val baseQuantityFor50: Double,
    val unit: String,
    val unitPrice: Long
) {
    fun scaledQuantity(scaleFactor: Double): Double = baseQuantityFor50 * scaleFactor

    fun estimatedCost(scaleFactor: Double): Long {
        return (scaledQuantity(scaleFactor) * unitPrice).roundToLong().coerceAtLeast(0L)
    }
}

data class DapurMenuSlot(
    val slotId: String,
    val dayName: String,
    val dayOrder: Int,
    val mealTime: DapurMealTime,
    val menuName: String,
    val ingredients: List<DapurIngredientItem>,
    val notes: String = ""
) {
    val slotLabel: String
        get() = "$dayName • ${mealTime.label}"
}

data class DapurShoppingEntry(
    val key: String,
    val name: String,
    val category: DapurIngredientCategory,
    val scaledQuantity: Double,
    val unit: String,
    val estimatedCost: Long,
    val actualCost: Long?,
    val isPurchased: Boolean,
    val isWeeklyBulk: Boolean = false
)

data class DapurCategoryBreakdown(
    val category: DapurIngredientCategory,
    val label: String,
    val estimatedCost: Long,
    val itemCount: Int,
    val sharePercent: Double
)

data class DapurSantriSnapshot(
    val anggaran: Long = 1_900_000L,
    val jumlahSantri: Int = 50,
    val baseBiayaGas: Long = 176_000L,
    val budgetCycle: DapurBudgetCycle = DapurBudgetCycle.MINGGUAN,
    val menuSlots: List<DapurMenuSlot> = emptyList(),
    val weeklySpices: List<DapurIngredientItem> = emptyList(),
    val actualPrices: Map<String, Long> = emptyMap(),
    val checkedItemKeys: Set<String> = emptySet(),
    val weeklyActuals: Map<Int, Long> = emptyMap()
)

data class DapurSantriUiState(
    val anggaran: Long = 1_900_000L,
    val jumlahSantri: Int = 50,
    val baseBiayaGas: Long = 176_000L,
    val budgetCycle: DapurBudgetCycle = DapurBudgetCycle.MINGGUAN,
    val scaleFactor: Double = 1.0,
    val periodScaleFactor: Double = 1.0,
    val totalSayuranCost: Long = 0L,
    val totalBumbuCost: Long = 0L,
    val scaledBiayaGas: Long = 176_000L,
    val totalEstimasiBelanja: Long = 0L,
    val sisaAnggaran: Long = 1_900_000L,
    val sisaPersen: Double = 100.0,
    val terpakaiPersen: Double = 0.0,
    val totalSesiMakan: Int = 16,
    val totalPorsi: Int = 800,
    val estimasiBiayaPerPorsi: Long = 0L,
    val budgetStatus: DapurBudgetStatus = DapurBudgetStatus.AMAN,
    val menuSlots: List<DapurMenuSlot> = emptyList(),
    val weeklySpices: List<DapurIngredientItem> = emptyList(),
    val shoppingList: List<DapurShoppingEntry> = emptyList(),
    val categoryBreakdowns: List<DapurCategoryBreakdown> = emptyList(),
    val periodComparisons: List<DapurPeriodComparisonRow> = emptyList(),
    val totalRealisasiAktual: Long = 0L,
    val totalItemTercentang: Int = 0,
    val duplicateMenuCount: Int = 0
)

fun formatRupiahDapur(amount: Long): String {
    val symbols = DecimalFormatSymbols(Locale.forLanguageTag("id-ID")).apply {
        groupingSeparator = '.'
        decimalSeparator = ','
    }
    val formatter = DecimalFormat("#,##0", symbols)
    val absFormatted = formatter.format(abs(amount))
    return if (amount < 0) "-Rp $absFormatted" else "Rp $absFormatted"
}

fun formatQuantityDapur(qty: Double, unit: String): String {
    val roundedTwo = (qty * 100.0).roundToLong() / 100.0
    val formattedNum = if (abs(roundedTwo - roundedTwo.roundToLong().toDouble()) < 0.005) {
        roundedTwo.roundToLong().toString()
    } else {
        val oneDecimal = (qty * 10.0).roundToLong() / 10.0
        if (abs(roundedTwo - oneDecimal) < 0.01) {
            String.format(Locale.forLanguageTag("id-ID"), "%.1f", oneDecimal)
        } else {
            String.format(Locale.forLanguageTag("id-ID"), "%.2f", roundedTwo)
        }
    }
    return "$formattedNum $unit"
}
