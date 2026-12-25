package com.example.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.example.data.model.DapurBudgetCycle
import com.example.data.model.DapurBudgetStatus
import com.example.data.model.DapurCategoryBreakdown
import com.example.data.model.DapurIngredientCategory
import com.example.data.model.DapurIngredientItem
import com.example.data.model.DapurMealTime
import com.example.data.model.DapurMenuSlot
import com.example.data.model.DapurPeriodComparisonRow
import com.example.data.model.DapurSantriSnapshot
import com.example.data.model.DapurSantriUiState
import com.example.data.model.DapurShoppingEntry
import com.example.data.model.ExpenseCategory
import com.example.data.model.OperationalExpense
import com.example.util.PasswordHasher
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong
import kotlin.random.Random
import java.lang.ref.WeakReference
import java.util.concurrent.CopyOnWriteArrayList

object DapurSantriCalculator {

    const val KEY_GAS_LPG = "GAS_LPG|gas lpg 3 kg (alokasi dapur)|tabung"

    fun calculateScaleFactor(jumlahSantri: Int): Double {
        return jumlahSantri.coerceAtLeast(1) / 50.0
    }

    fun calculateBudgetStatus(anggaran: Long, totalEstimasi: Long): DapurBudgetStatus {
        if (anggaran <= 0L) return DapurBudgetStatus.OVERBUDGET
        val ratio = totalEstimasi.toDouble() / anggaran.toDouble()
        return when {
            ratio > 1.0 -> DapurBudgetStatus.OVERBUDGET
            ratio > 0.85 -> DapurBudgetStatus.HAMPIR_HABIS
            else -> DapurBudgetStatus.AMAN
        }
    }

    fun shoppingKeyFor(item: DapurIngredientItem): String {
        val normName = item.name.trim().lowercase().replace(Regex("\\s+"), " ")
        val normUnit = item.unit.trim().lowercase().replace(Regex("\\s+"), " ")
        return "${item.category.name}|$normName|$normUnit"
    }

    fun countDuplicateMenus(menuSlots: List<DapurMenuSlot>): Int {
        val normalized = menuSlots.map { it.menuName.trim().lowercase() }.filter { it.isNotEmpty() }
        return normalized.size - normalized.toSet().size
    }

    fun validateMenuNameUnique(
        menuSlots: List<DapurMenuSlot>,
        targetSlotId: String,
        candidateName: String
    ): String? {
        val trimmed = candidateName.trim()
        if (trimmed.isEmpty()) {
            return "Nama menu wajib diisi dan tidak boleh kosong."
        }
        val duplicateSlot = menuSlots.firstOrNull { slot ->
            slot.slotId != targetSlotId &&
                slot.menuName.trim().equals(trimmed, ignoreCase = true)
        }
        if (duplicateSlot != null) {
            return "Menu \"$trimmed\" sudah ada di jadwal ${duplicateSlot.dayName} (${duplicateSlot.mealTime.label}). Pilih nama menu yang berbeda agar 16 waktu makan tetap bervariasi."
        }
        return null
    }

    fun calculateGasScaleFactor(jumlahSantri: Int): Double {
        return maxOf(0.5, calculateScaleFactor(jumlahSantri))
    }

    fun shuffleUniqueMenus(
        menuSlots: List<DapurMenuSlot>,
        random: Random = Random.Default
    ): List<DapurMenuSlot> {
        if (menuSlots.size <= 1) return menuSlots
        val payloads = menuSlots.map { Triple(it.menuName, it.ingredients, it.notes) }
        var shuffledPayloads = payloads.shuffled(random)
        if (shuffledPayloads.map { it.first } == payloads.map { it.first } && payloads.size > 1) {
            shuffledPayloads = payloads.drop(1) + payloads.first()
        }
        return menuSlots.mapIndexed { index, slot ->
            val (newMenuName, newIngredients, newNotes) = shuffledPayloads[index]
            slot.copy(
                menuName = newMenuName,
                ingredients = newIngredients,
                notes = newNotes
            )
        }
    }

    fun buildUiState(snapshot: DapurSantriSnapshot): DapurSantriUiState {
        val safeSantri = snapshot.jumlahSantri.coerceIn(1, 2000)
        val safeAnggaran = snapshot.anggaran.coerceAtLeast(0L)
        val safeBaseGas = snapshot.baseBiayaGas.coerceAtLeast(0L)
        val cycle = snapshot.budgetCycle
        val cycleMultiplier = cycle.weekMultiplier
        val slots = snapshot.menuSlots.ifEmpty { DapurSantriDefaults.defaultMenuSlots() }
        val spices = snapshot.weeklySpices.ifEmpty { DapurSantriDefaults.defaultWeeklySpices() }
        val scaleFactor = calculateScaleFactor(safeSantri)
        val periodScaleFactor = scaleFactor * cycleMultiplier

        data class Accumulator(
            val key: String,
            val displayName: String,
            val category: DapurIngredientCategory,
            val unit: String,
            var weeklyScaledQty: Double,
            var weeklyEstimatedCost: Long,
            var isWeeklyBulk: Boolean
        )

        val grouped = linkedMapOf<String, Accumulator>()

        // 1. Agregasi bahan sayuran & pelengkap dari 16 menu (basis 1 minggu)
        slots.forEach { slot ->
            slot.ingredients.forEach { item ->
                val key = shoppingKeyFor(item)
                val scaledQty = item.scaledQuantity(scaleFactor)
                val cost = item.estimatedCost(scaleFactor)
                val existing = grouped[key]
                if (existing == null) {
                    grouped[key] = Accumulator(
                        key = key,
                        displayName = item.name.trim(),
                        category = item.category,
                        unit = item.unit.trim(),
                        weeklyScaledQty = scaledQty,
                        weeklyEstimatedCost = cost,
                        isWeeklyBulk = item.category == DapurIngredientCategory.BUMBU
                    )
                } else {
                    existing.weeklyScaledQty += scaledQty
                    existing.weeklyEstimatedCost += cost
                }
            }
        }

        // 2. Paket stok bumbu dapur sekaligus untuk kebutuhan 1 minggu
        spices.forEach { rawSpice ->
            val spiceItem = rawSpice.copy(category = DapurIngredientCategory.BUMBU)
            val key = shoppingKeyFor(spiceItem)
            val scaledQty = spiceItem.scaledQuantity(scaleFactor)
            val cost = spiceItem.estimatedCost(scaleFactor)
            val existing = grouped[key]
            if (existing == null) {
                grouped[key] = Accumulator(
                    key = key,
                    displayName = spiceItem.name.trim(),
                    category = DapurIngredientCategory.BUMBU,
                    unit = spiceItem.unit.trim(),
                    weeklyScaledQty = scaledQty,
                    weeklyEstimatedCost = cost,
                    isWeeklyBulk = true
                )
            } else {
                existing.weeklyScaledQty += scaledQty
                existing.weeklyEstimatedCost += cost
                existing.isWeeklyBulk = true
            }
        }

        val gasScaleFactor = calculateGasScaleFactor(safeSantri)
        val weeklyGasCost = (safeBaseGas * gasScaleFactor).roundToLong().coerceAtLeast(0L)
        val weeklyGasTabung =
            (safeBaseGas.toDouble() / DapurSantriDefaults.DEFAULT_GAS_HARGA_PER_TABUNG.toDouble()) * gasScaleFactor

        val scaledGasCost = weeklyGasCost * cycleMultiplier
        val scaledGasTabung = weeklyGasTabung * cycleMultiplier

        val gasName = when (cycle) {
            DapurBudgetCycle.MINGGUAN -> "Gas LPG 3 Kg (Alokasi Dapur 1 Minggu)"
            DapurBudgetCycle.DUA_MINGGUAN -> "Gas LPG 3 Kg (Alokasi Dapur 2 Minggu)"
            DapurBudgetCycle.BULANAN -> "Gas LPG 3 Kg (Alokasi Dapur 1 Bulan)"
        }

        val shoppingEntries = grouped.values
            .sortedWith(compareBy<Accumulator> { it.category.ordinal }.thenBy { it.displayName })
            .map { acc ->
                DapurShoppingEntry(
                    key = acc.key,
                    name = acc.displayName,
                    category = acc.category,
                    scaledQuantity = acc.weeklyScaledQty * cycleMultiplier,
                    unit = acc.unit,
                    estimatedCost = acc.weeklyEstimatedCost * cycleMultiplier,
                    actualCost = snapshot.actualPrices[acc.key],
                    isPurchased = acc.key in snapshot.checkedItemKeys,
                    isWeeklyBulk = acc.isWeeklyBulk
                )
            } + DapurShoppingEntry(
            key = KEY_GAS_LPG,
            name = gasName,
            category = DapurIngredientCategory.GAS_LPG,
            scaledQuantity = scaledGasTabung.coerceAtLeast(0.0),
            unit = "tabung",
            estimatedCost = scaledGasCost,
            actualCost = snapshot.actualPrices[KEY_GAS_LPG],
            isPurchased = KEY_GAS_LPG in snapshot.checkedItemKeys,
            isWeeklyBulk = true
        )

        val weeklySayuran = grouped.values
            .filter { it.category == DapurIngredientCategory.SAYURAN }
            .sumOf { it.weeklyEstimatedCost }
        val weeklyBumbu = grouped.values
            .filter { it.category == DapurIngredientCategory.BUMBU }
            .sumOf { it.weeklyEstimatedCost }
        val weeklyTotalEstimasi = weeklySayuran + weeklyBumbu + weeklyGasCost

        val totalSayuran = shoppingEntries
            .filter { it.category == DapurIngredientCategory.SAYURAN }
            .sumOf { it.estimatedCost }
        val totalBumbu = shoppingEntries
            .filter { it.category == DapurIngredientCategory.BUMBU }
            .sumOf { it.estimatedCost }
        val totalEstimasi = totalSayuran + totalBumbu + scaledGasCost
        val sisaAnggaran = safeAnggaran - totalEstimasi
        val sisaPersen = if (safeAnggaran > 0L) {
            (sisaAnggaran.toDouble() / safeAnggaran.toDouble()) * 100.0
        } else {
            0.0
        }
        val terpakaiPersen = if (safeAnggaran > 0L) {
            (totalEstimasi.toDouble() / safeAnggaran.toDouble()) * 100.0
        } else {
            100.0
        }
        val status = calculateBudgetStatus(safeAnggaran, totalEstimasi)

        val breakdowns = DapurIngredientCategory.entries.map { cat ->
            val itemsInCat = shoppingEntries.filter { it.category == cat }
            val catCost = itemsInCat.sumOf { it.estimatedCost }
            val share = if (totalEstimasi > 0L) (catCost.toDouble() / totalEstimasi.toDouble()) * 100.0 else 0.0
            DapurCategoryBreakdown(
                category = cat,
                label = cat.label,
                estimatedCost = catCost,
                itemCount = itemsInCat.size,
                sharePercent = share
            )
        }

        val totalRealisasi = shoppingEntries.sumOf { entry ->
            entry.actualCost ?: if (entry.isPurchased) entry.estimatedCost else 0L
        }
        val totalChecked = shoppingEntries.count { it.isPurchased }
        val weeklySessions = slots.size.coerceAtLeast(1)
        val totalSesiMakan = weeklySessions * cycleMultiplier
        val totalPorsi = totalSesiMakan * safeSantri
        val biayaPerPorsi = if (totalPorsi > 0) {
            (totalEstimasi.toDouble() / totalPorsi.toDouble()).roundToLong()
        } else {
            0L
        }

        val weeklyBudgetTarget = (safeAnggaran.toDouble() / cycleMultiplier.toDouble()).roundToLong()
        val weekRows = (1..4).map { weekNum ->
            val explicitActual = snapshot.weeklyActuals[weekNum]
            val trackedActual = explicitActual ?: if (weekNum == 1 && totalRealisasi > 0L && cycle == DapurBudgetCycle.MINGGUAN) {
                totalRealisasi
            } else {
                null
            }
            DapurPeriodComparisonRow(
                periodLabel = "Minggu $weekNum",
                weekNumber = weekNum,
                mealSessions = weeklySessions,
                estimatedSayuran = weeklySayuran,
                estimatedBumbu = weeklyBumbu,
                estimatedGas = weeklyGasCost,
                totalEstimated = weeklyTotalEstimasi,
                budgetTarget = weeklyBudgetTarget,
                difference = weeklyBudgetTarget - weeklyTotalEstimasi,
                actualTracked = trackedActual,
                isHighlighted = false
            )
        }
        val monthlyActualSum = if (weekRows.any { it.actualTracked != null }) {
            weekRows.sumOf { it.actualTracked ?: it.totalEstimated }
        } else if (cycle == DapurBudgetCycle.BULANAN && totalRealisasi > 0L) {
            totalRealisasi
        } else {
            null
        }
        val monthlyBudgetTarget = weeklyBudgetTarget * 4L
        val monthlyTotalEstimasi = weeklyTotalEstimasi * 4L
        val monthlyRow = DapurPeriodComparisonRow(
            periodLabel = "Total Bulanan (4 Siklus)",
            weekNumber = null,
            mealSessions = weeklySessions * 4,
            estimatedSayuran = weeklySayuran * 4L,
            estimatedBumbu = weeklyBumbu * 4L,
            estimatedGas = weeklyGasCost * 4L,
            totalEstimated = monthlyTotalEstimasi,
            budgetTarget = monthlyBudgetTarget,
            difference = monthlyBudgetTarget - monthlyTotalEstimasi,
            actualTracked = monthlyActualSum,
            isHighlighted = true
        )

        return DapurSantriUiState(
            anggaran = safeAnggaran,
            jumlahSantri = safeSantri,
            baseBiayaGas = safeBaseGas,
            budgetCycle = cycle,
            scaleFactor = scaleFactor,
            periodScaleFactor = periodScaleFactor,
            totalSayuranCost = totalSayuran,
            totalBumbuCost = totalBumbu,
            scaledBiayaGas = scaledGasCost,
            totalEstimasiBelanja = totalEstimasi,
            sisaAnggaran = sisaAnggaran,
            sisaPersen = sisaPersen,
            terpakaiPersen = terpakaiPersen,
            totalSesiMakan = totalSesiMakan,
            totalPorsi = totalPorsi,
            estimasiBiayaPerPorsi = biayaPerPorsi,
            budgetStatus = status,
            menuSlots = slots,
            weeklySpices = spices,
            shoppingList = shoppingEntries,
            categoryBreakdowns = breakdowns,
            periodComparisons = weekRows + monthlyRow,
            totalRealisasiAktual = totalRealisasi,
            totalItemTercentang = totalChecked,
            duplicateMenuCount = countDuplicateMenus(slots)
        )
    }
}

class DapurSantriStore(context: Context) {

    private val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences = openDapurPrefs(appContext)

    private var snapshot: DapurSantriSnapshot = loadSnapshot()
    private val _uiState = MutableStateFlow(DapurSantriCalculator.buildUiState(snapshot))
    val uiState: StateFlow<DapurSantriUiState> = _uiState.asStateFlow()

    init {
        _pendingCloudSyncCount.value = if (isPendingCloudSync()) 1 else 0
        registerLiveInstance(this)
    }

    fun getUpdatedAt(): Long = prefs.getLong(KEY_UPDATED_AT, 0L)

    fun isPendingCloudSync(): Boolean = prefs.getBoolean(KEY_PENDING_CLOUD_SYNC, false)

    fun exportSnapshotJson(): String = serializeSnapshotToJson(snapshot)

    fun markCloudSynced(syncedAt: Long = getUpdatedAt().coerceAtLeast(System.currentTimeMillis())) {
        val currentUpdatedAt = getUpdatedAt()
        if (currentUpdatedAt <= syncedAt) {
            prefs.edit().putBoolean(KEY_PENDING_CLOUD_SYNC, false).apply()
            _pendingCloudSyncCount.value = 0
        }
    }

    /**
     * Rekonsiliasi snapshot DapurSantri dari Cloud Firestore (Last-Write-Wins).
     * Tidak menimpa perubahan lokal yang masih menunggu sinkronisasi (`pendingCloudSync == true`)
     * apabila timestamp lokal lebih baru dari timestamp remote.
     */
    fun reconcileRemoteSnapshotJson(rawJson: String, remoteUpdatedAt: Long): Boolean {
        if (rawJson.isBlank()) return false
        val localUpdatedAt = getUpdatedAt()
        val hasPendingLocal = isPendingCloudSync()
        if (hasPendingLocal && localUpdatedAt > remoteUpdatedAt) {
            return false
        }
        val parsed = parseSnapshotJson(rawJson) ?: return false
        snapshot = parsed
        val resolvedUpdatedAt = maxOf(remoteUpdatedAt, System.currentTimeMillis())
        persistSnapshot(
            state = parsed,
            markPendingCloud = false,
            overrideUpdatedAt = resolvedUpdatedAt
        )
        _uiState.value = DapurSantriCalculator.buildUiState(parsed)
        notifyOtherInstancesChanged(source = this)
        return true
    }

    fun refreshFromPrefs() {
        val reloaded = loadSnapshot()
        snapshot = reloaded
        _uiState.value = DapurSantriCalculator.buildUiState(reloaded)
    }

    fun updateAnggaran(newAnggaran: Long) {
        val sanitized = newAnggaran.coerceIn(100_000L, 200_000_000L)
        commitSnapshot(snapshot.copy(anggaran = sanitized))
    }

    fun updateBudgetCycle(newCycle: DapurBudgetCycle) {
        val oldCycle = snapshot.budgetCycle
        if (newCycle == oldCycle) return
        val cycleRatio = newCycle.weekMultiplier.toDouble() / oldCycle.weekMultiplier.toDouble()
        val rescaledAnggaran = (snapshot.anggaran * cycleRatio).roundToLong().coerceIn(100_000L, 200_000_000L)
        val rescaledActuals = snapshot.actualPrices.mapValues { (_, price) ->
            (price * cycleRatio).roundToLong().coerceAtLeast(0L)
        }
        commitSnapshot(
            snapshot.copy(
                budgetCycle = newCycle,
                anggaran = rescaledAnggaran,
                actualPrices = rescaledActuals
            )
        )
    }

    fun updateWeeklyActual(weekNumber: Int, amount: Long?) {
        if (weekNumber !in 1..4) return
        val next = snapshot.weeklyActuals.toMutableMap()
        if (amount == null || amount < 0L) {
            next.remove(weekNumber)
        } else {
            next[weekNumber] = amount
        }
        commitSnapshot(snapshot.copy(weeklyActuals = next))
    }

    fun updateJumlahSantri(newCount: Int) {
        val sanitized = newCount.coerceIn(1, 1000)
        val oldSantri = snapshot.jumlahSantri.coerceAtLeast(1)
        if (sanitized == oldSantri) return
        val ratio = sanitized.toDouble() / oldSantri.toDouble()
        val rescaledActualPrices = snapshot.actualPrices.mapValues { (_, price) ->
            (price * ratio).roundToLong().coerceAtLeast(0L)
        }
        commitSnapshot(
            snapshot.copy(
                jumlahSantri = sanitized,
                actualPrices = rescaledActualPrices
            )
        )
    }

    fun updateBaseBiayaGas(newGasCost: Long) {
        val sanitized = newGasCost.coerceIn(0L, 10_000_000L)
        commitSnapshot(snapshot.copy(baseBiayaGas = sanitized))
    }

    fun updateScaledBiayaGas(newScaledGasCost: Long) {
        val sanitizedScaled = newScaledGasCost.coerceIn(0L, 200_000_000L)
        val gasScale = DapurSantriCalculator.calculateGasScaleFactor(snapshot.jumlahSantri) *
            snapshot.budgetCycle.weekMultiplier
        val equivalentBase = (sanitizedScaled / gasScale).roundToLong().coerceAtLeast(0L)
        commitSnapshot(snapshot.copy(baseBiayaGas = equivalentBase))
    }

    fun resetDefaultCalculator() {
        commitSnapshot(
            snapshot.copy(
                anggaran = DapurSantriDefaults.DEFAULT_ANGGARAN,
                jumlahSantri = DapurSantriDefaults.DEFAULT_JUMLAH_SANTRI,
                baseBiayaGas = DapurSantriDefaults.DEFAULT_BASE_BIAYA_GAS,
                budgetCycle = DapurBudgetCycle.MINGGUAN,
                weeklyActuals = emptyMap()
            )
        )
    }

    fun shuffleAllMenus(): Result<Unit> {
        val currentSlots = snapshot.menuSlots.ifEmpty { DapurSantriDefaults.defaultMenuSlots() }
        if (DapurSantriCalculator.countDuplicateMenus(currentSlots) > 0) {
            return Result.failure(
                IllegalStateException("Terdapat nama menu duplikat. Perbaiki atau reset menu terlebih dahulu.")
            )
        }
        val shuffled = DapurSantriCalculator.shuffleUniqueMenus(currentSlots)
        commitSnapshot(snapshot.copy(menuSlots = shuffled))
        return Result.success(Unit)
    }

    fun resetDefaultMenus() {
        commitSnapshot(
            snapshot.copy(
                menuSlots = DapurSantriDefaults.defaultMenuSlots(),
                weeklySpices = DapurSantriDefaults.defaultWeeklySpices()
            )
        )
    }

    fun updateWeeklySpices(updatedSpices: List<DapurIngredientItem>): Result<Unit> {
        if (updatedSpices.isEmpty()) {
            return Result.failure(IllegalArgumentException("Minimal harus ada 1 bahan bumbu mingguan."))
        }
        val sanitized = updatedSpices.mapIndexed { idx, ing ->
            ing.copy(
                id = ing.id.ifBlank { "wk_custom_$idx" },
                name = ing.name.trim().ifEmpty { "Bumbu Tambahan" },
                category = DapurIngredientCategory.BUMBU,
                baseQuantityFor50 = ing.baseQuantityFor50.coerceAtLeast(0.05),
                unit = ing.unit.trim().ifEmpty { "kg" },
                unitPrice = ing.unitPrice.coerceAtLeast(0L)
            )
        }
        commitSnapshot(snapshot.copy(weeklySpices = sanitized))
        return Result.success(Unit)
    }

    fun resetWeeklySpices() {
        commitSnapshot(snapshot.copy(weeklySpices = DapurSantriDefaults.defaultWeeklySpices()))
    }

    fun updateMenuSlot(
        slotId: String,
        newName: String,
        updatedIngredients: List<DapurIngredientItem>,
        notes: String = ""
    ): Result<Unit> {
        val currentSlots = snapshot.menuSlots.ifEmpty { DapurSantriDefaults.defaultMenuSlots() }
        val validationError = DapurSantriCalculator.validateMenuNameUnique(
            menuSlots = currentSlots,
            targetSlotId = slotId,
            candidateName = newName
        )
        if (validationError != null) {
            return Result.failure(IllegalArgumentException(validationError))
        }
        if (updatedIngredients.isEmpty()) {
            return Result.failure(IllegalArgumentException("Minimal harus ada 1 bahan sayuran/pelengkap pada menu ini."))
        }
        val sanitizedIngredients = updatedIngredients.map { ing ->
            ing.copy(
                name = ing.name.trim().ifEmpty { "Bahan Tambahan" },
                baseQuantityFor50 = ing.baseQuantityFor50.coerceAtLeast(0.05),
                unit = ing.unit.trim().ifEmpty { "kg" },
                unitPrice = ing.unitPrice.coerceAtLeast(0L)
            )
        }
        val newSlots = currentSlots.map { slot ->
            if (slot.slotId == slotId) {
                slot.copy(
                    menuName = newName.trim(),
                    ingredients = sanitizedIngredients,
                    notes = notes.trim()
                )
            } else {
                slot
            }
        }
        commitSnapshot(snapshot.copy(menuSlots = newSlots))
        return Result.success(Unit)
    }

    fun toggleShoppingItem(key: String) {
        val nextChecked = snapshot.checkedItemKeys.toMutableSet()
        if (!nextChecked.add(key)) {
            nextChecked.remove(key)
        }
        commitSnapshot(snapshot.copy(checkedItemKeys = nextChecked))
    }

    fun updateActualPrice(key: String, actualPrice: Long?) {
        val nextPrices = snapshot.actualPrices.toMutableMap()
        if (actualPrice == null || actualPrice < 0L) {
            nextPrices.remove(key)
        } else {
            nextPrices[key] = actualPrice
        }
        commitSnapshot(snapshot.copy(actualPrices = nextPrices))
    }

    fun resetShoppingChecks() {
        commitSnapshot(
            snapshot.copy(
                checkedItemKeys = emptySet(),
                actualPrices = emptyMap()
            )
        )
    }

    fun clearHistoryAndSyncState(nowMillis: Long = System.currentTimeMillis()) {
        val cleaned = snapshot.copy(
            checkedItemKeys = emptySet(),
            actualPrices = emptyMap(),
            weeklyActuals = emptyMap()
        )
        snapshot = cleaned
        persistSnapshot(cleaned, markPendingCloud = false, overrideUpdatedAt = nowMillis)
        _uiState.value = DapurSantriCalculator.buildUiState(cleaned)
        notifyOtherInstancesChanged(source = this)
    }

    private fun commitSnapshot(newSnapshot: DapurSantriSnapshot) {
        snapshot = newSnapshot
        persistSnapshot(newSnapshot, markPendingCloud = true)
        _uiState.value = DapurSantriCalculator.buildUiState(newSnapshot)
        notifyOtherInstancesChanged(source = this)
    }

    private fun defaultSnapshot(): DapurSantriSnapshot = DapurSantriSnapshot(
        anggaran = DapurSantriDefaults.DEFAULT_ANGGARAN,
        jumlahSantri = DapurSantriDefaults.DEFAULT_JUMLAH_SANTRI,
        baseBiayaGas = DapurSantriDefaults.DEFAULT_BASE_BIAYA_GAS,
        menuSlots = DapurSantriDefaults.defaultMenuSlots(),
        weeklySpices = DapurSantriDefaults.defaultWeeklySpices()
    )

    private fun loadSnapshot(): DapurSantriSnapshot {
        val raw = prefs.getString(KEY_SNAPSHOT_JSON, null)
        if (raw.isNullOrBlank()) {
            return defaultSnapshot()
        }
        return parseSnapshotJson(raw) ?: defaultSnapshot()
    }

    private fun parseSnapshotJson(raw: String): DapurSantriSnapshot? {
        return runCatching {
            val root = JSONObject(raw)
            val schemaVersion = root.optInt("schemaVersion", 1)
            val anggaran = root.optLong("anggaran", DapurSantriDefaults.DEFAULT_ANGGARAN)
            val santri = root.optInt("jumlahSantri", DapurSantriDefaults.DEFAULT_JUMLAH_SANTRI)
            val gas = root.optLong("baseBiayaGas", DapurSantriDefaults.DEFAULT_BASE_BIAYA_GAS)
            val cycleName = root.optString("budgetCycle", DapurBudgetCycle.MINGGUAN.name)
            val parsedCycle = DapurBudgetCycle.entries.firstOrNull { it.name == cycleName } ?: DapurBudgetCycle.MINGGUAN

            val menusArr = root.optJSONArray("menuSlots")
            val parsedSlots = mutableListOf<DapurMenuSlot>()
            if (menusArr != null) {
                for (i in 0 until menusArr.length()) {
                    val slotObj = menusArr.getJSONObject(i)
                    val mealTime = DapurMealTime.entries.firstOrNull {
                        it.name == slotObj.optString("mealTime")
                    } ?: DapurMealTime.SIANG
                    val ingArr = slotObj.optJSONArray("ingredients") ?: JSONArray()
                    val ingredients = mutableListOf<DapurIngredientItem>()
                    for (j in 0 until ingArr.length()) {
                        val ingObj = ingArr.getJSONObject(j)
                        val category = DapurIngredientCategory.entries.firstOrNull {
                            it.name == ingObj.optString("category")
                        } ?: DapurIngredientCategory.SAYURAN
                        // Migrasi otomatis v1 -> v2: pisahkan bumbu lama dari tiap menu ke stok bumbu 1 minggu
                        if (schemaVersion < 3 && category == DapurIngredientCategory.BUMBU) {
                            continue
                        }
                        ingredients.add(
                            DapurIngredientItem(
                                id = ingObj.optString("id", "ing_${i}_$j"),
                                name = ingObj.optString("name", "Bahan"),
                                category = category,
                                baseQuantityFor50 = ingObj.optDouble("baseQuantityFor50", 1.0),
                                unit = ingObj.optString("unit", "kg"),
                                unitPrice = ingObj.optLong("unitPrice", 0L)
                            )
                        )
                    }
                    parsedSlots.add(
                        DapurMenuSlot(
                            slotId = slotObj.optString("slotId"),
                            dayName = slotObj.optString("dayName"),
                            dayOrder = slotObj.optInt("dayOrder", i + 1),
                            mealTime = mealTime,
                            menuName = slotObj.optString("menuName"),
                            ingredients = ingredients,
                            notes = slotObj.optString("notes", "")
                        )
                    )
                }
            }

            val spicesArr = root.optJSONArray("weeklySpices")
            val parsedSpices = mutableListOf<DapurIngredientItem>()
            if (spicesArr != null) {
                for (i in 0 until spicesArr.length()) {
                    val spObj = spicesArr.getJSONObject(i)
                    parsedSpices.add(
                        DapurIngredientItem(
                            id = spObj.optString("id", "wk_b_$i"),
                            name = spObj.optString("name", "Bumbu"),
                            category = DapurIngredientCategory.BUMBU,
                            baseQuantityFor50 = spObj.optDouble("baseQuantityFor50", 1.0),
                            unit = spObj.optString("unit", "kg"),
                            unitPrice = spObj.optLong("unitPrice", 0L)
                        )
                    )
                }
            }

            val pricesObj = root.optJSONObject("actualPrices")
            val actualPrices = mutableMapOf<String, Long>()
            if (pricesObj != null) {
                val keys = pricesObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    actualPrices[k] = pricesObj.optLong(k)
                }
            }

            val checkedArr = root.optJSONArray("checkedItemKeys")
            val checkedKeys = mutableSetOf<String>()
            if (checkedArr != null) {
                for (i in 0 until checkedArr.length()) {
                    checkedKeys.add(checkedArr.getString(i))
                }
            }

            val weeklyActualsObj = root.optJSONObject("weeklyActuals")
            val weeklyActuals = mutableMapOf<Int, Long>()
            if (weeklyActualsObj != null) {
                val wKeys = weeklyActualsObj.keys()
                while (wKeys.hasNext()) {
                    val wk = wKeys.next()
                    wk.toIntOrNull()?.let { wNum ->
                        weeklyActuals[wNum] = weeklyActualsObj.optLong(wk)
                    }
                }
            }

            val effectiveSlots = if (schemaVersion < 3) {
                DapurSantriDefaults.defaultMenuSlots()
            } else if (parsedSlots.size == 16 && parsedSlots.all { it.ingredients.isNotEmpty() }) {
                parsedSlots
            } else {
                DapurSantriDefaults.defaultMenuSlots()
            }

            // Migrasi v3 -> v4: pemilih siklus dihapus dari tampilan, kembalikan ke Mingguan agar tidak terkunci di 2x/4x
            val needsCycleReset = schemaVersion < CURRENT_SCHEMA_VERSION && parsedCycle != DapurBudgetCycle.MINGGUAN
            val effectiveCycle = if (needsCycleReset) DapurBudgetCycle.MINGGUAN else parsedCycle
            val effectiveAnggaran = if (needsCycleReset) {
                (anggaran.toDouble() / parsedCycle.weekMultiplier.toDouble())
                    .roundToLong()
                    .coerceAtLeast(100_000L)
            } else {
                anggaran
            }
            val effectivePrices = if (needsCycleReset) {
                actualPrices.mapValues { (_, v) ->
                    (v.toDouble() / parsedCycle.weekMultiplier.toDouble())
                        .roundToLong()
                        .coerceAtLeast(0L)
                }
            } else {
                actualPrices
            }

            DapurSantriSnapshot(
                anggaran = effectiveAnggaran,
                jumlahSantri = santri,
                baseBiayaGas = gas,
                budgetCycle = effectiveCycle,
                menuSlots = effectiveSlots,
                weeklySpices = parsedSpices.ifEmpty { DapurSantriDefaults.defaultWeeklySpices() },
                actualPrices = effectivePrices,
                checkedItemKeys = checkedKeys,
                weeklyActuals = weeklyActuals
            )
        }.getOrNull()
    }

    private fun serializeSnapshotToJson(state: DapurSantriSnapshot): String {
        val root = JSONObject().apply {
            put("schemaVersion", CURRENT_SCHEMA_VERSION)
            put("anggaran", state.anggaran)
            put("jumlahSantri", state.jumlahSantri)
            put("baseBiayaGas", state.baseBiayaGas)
            put("budgetCycle", state.budgetCycle.name)

            val slotsArr = JSONArray()
            state.menuSlots.forEach { slot ->
                val ingArr = JSONArray()
                slot.ingredients.forEach { ing ->
                    ingArr.put(
                        JSONObject().apply {
                            put("id", ing.id)
                            put("name", ing.name)
                            put("category", ing.category.name)
                            put("baseQuantityFor50", ing.baseQuantityFor50)
                            put("unit", ing.unit)
                            put("unitPrice", ing.unitPrice)
                        }
                    )
                }
                slotsArr.put(
                    JSONObject().apply {
                        put("slotId", slot.slotId)
                        put("dayName", slot.dayName)
                        put("dayOrder", slot.dayOrder)
                        put("mealTime", slot.mealTime.name)
                        put("menuName", slot.menuName)
                        put("notes", slot.notes)
                        put("ingredients", ingArr)
                    }
                )
            }
            put("menuSlots", slotsArr)

            val spicesArr = JSONArray()
            state.weeklySpices.forEach { sp ->
                spicesArr.put(
                    JSONObject().apply {
                        put("id", sp.id)
                        put("name", sp.name)
                        put("category", DapurIngredientCategory.BUMBU.name)
                        put("baseQuantityFor50", sp.baseQuantityFor50)
                        put("unit", sp.unit)
                        put("unitPrice", sp.unitPrice)
                    }
                )
            }
            put("weeklySpices", spicesArr)

            val pricesObj = JSONObject()
            state.actualPrices.forEach { (k, v) -> pricesObj.put(k, v) }
            put("actualPrices", pricesObj)

            val checkedArr = JSONArray()
            state.checkedItemKeys.forEach { checkedArr.put(it) }
            put("checkedItemKeys", checkedArr)

            val weeklyActualsObj = JSONObject()
            state.weeklyActuals.forEach { (wk, v) -> weeklyActualsObj.put(wk.toString(), v) }
            put("weeklyActuals", weeklyActualsObj)
        }
        return root.toString()
    }

    private fun persistSnapshot(
        state: DapurSantriSnapshot,
        markPendingCloud: Boolean = true,
        overrideUpdatedAt: Long? = null
    ) {
        val now = overrideUpdatedAt ?: System.currentTimeMillis()
        prefs.edit()
            .putString(KEY_SNAPSHOT_JSON, serializeSnapshotToJson(state))
            .putLong(KEY_UPDATED_AT, now)
            .putBoolean(KEY_PENDING_CLOUD_SYNC, markPendingCloud)
            .apply()
        _pendingCloudSyncCount.value = if (markPendingCloud) 1 else 0
    }

    /**
     * Verifikasi sandi akses dengan format hash aktif (PBKDF2 bila tersedia, legacy SHA-256 bila
     * belum dimigrasi) dan perbandingan waktu-konstan. Kegagalan beruntun dicatat: setelah
     * [MAX_FAILED_ATTEMPTS] percobaan, akses dikunci sementara ([LOCKOUT_DURATION_MS]) — termasuk
     * terhadap sandi yang benar — agar kunci tidak sekadar dekoratif.
     */
    fun verifyAccessPassword(candidate: String): Boolean {
        val now = System.currentTimeMillis()
        if (prefs.getLong(KEY_LOCK_UNTIL_MS, 0L) > now) return false

        val storedHash = prefs.getString(KEY_PASSWORD_HASH, null) ?: DEFAULT_PASSWORD_HASH
        val matches = if (PasswordHasher.isPbkdf2Hash(storedHash)) {
            PasswordHasher.verifyPassword(candidate, storedHash)
        } else {
            MessageDigest.isEqual(
                hashPassword(candidate).toByteArray(Charsets.UTF_8),
                storedHash.toByteArray(Charsets.UTF_8)
            )
        }
        if (matches) {
            prefs.edit()
                .putInt(KEY_FAILED_ATTEMPTS, 0)
                .putLong(KEY_LOCK_UNTIL_MS, 0L)
                .apply()
            // Migrasi transparan hash legacy -> PBKDF2 untuk sandi non-blank. Sandi default
            // lama (" ") sengaja tetap legacy karena PasswordHasher menolak sandi blank,
            // sehingga status "masih default" tetap terdeteksi untuk memaksa penggantian.
            // Hanya migrasi bila kandidat tanpa spasi tepi: PasswordHasher.verifyPassword
            // mem-trim kandidat sebelum derivasi, sehingga migrasi sandi berspasi tepi akan
            // menghasilkan hash yang tidak pernah terverifikasi pada login berikutnya.
            if (!PasswordHasher.isPbkdf2Hash(storedHash) && candidate.isNotBlank() && candidate == candidate.trim()) {
                val upgraded = PasswordHasher.hashPbkdf2(candidate)
                if (upgraded.isNotEmpty()) {
                    prefs.edit().putString(KEY_PASSWORD_HASH, upgraded).apply()
                }
            }
            return true
        }

        val failures = prefs.getInt(KEY_FAILED_ATTEMPTS, 0) + 1
        val editor = prefs.edit().putInt(KEY_FAILED_ATTEMPTS, failures)
        if (failures >= MAX_FAILED_ATTEMPTS) {
            editor
                .putLong(KEY_LOCK_UNTIL_MS, now + LOCKOUT_DURATION_MS)
                .putInt(KEY_FAILED_ATTEMPTS, 0)
        }
        editor.apply()
        return false
    }

    /** Sisa waktu kunci sementara akibat terlalu banyak percobaan gagal (detik; 0 = tidak terkunci). */
    fun accessLockRemainingSeconds(): Long {
        val remainingMs = prefs.getLong(KEY_LOCK_UNTIL_MS, 0L) - System.currentTimeMillis()
        return if (remainingMs <= 0L) 0L else (remainingMs + 999L) / 1000L
    }

    fun isUsingDefaultPassword(): Boolean {
        val storedHash = prefs.getString(KEY_PASSWORD_HASH, null) ?: return true
        // Format PBKDF2 tidak pernah menyimpan sandi blank bawaan (" "), sehingga
        // keberadaannya berarti sandi sudah ditetapkan pengguna.
        if (PasswordHasher.isPbkdf2Hash(storedHash)) return false
        return MessageDigest.isEqual(
            storedHash.toByteArray(Charsets.UTF_8),
            DEFAULT_PASSWORD_HASH.toByteArray(Charsets.UTF_8)
        )
    }

    fun changeAccessPassword(currentPassword: String, newPassword: String): Result<Unit> {
        if (!verifyAccessPassword(currentPassword)) {
            return Result.failure(IllegalArgumentException("Sandi lama tidak sesuai."))
        }
        // Normalisasi trim agar konsisten dengan PasswordHasher.verifyPassword yang mem-trim
        // kandidat; sandi berspasi tepi yang disimpan apa adanya tidak akan pernah cocok.
        val normalizedPassword = newPassword.trim()
        if (normalizedPassword.isEmpty()) {
            return Result.failure(IllegalArgumentException("Sandi baru tidak boleh kosong atau hanya berisi spasi."))
        }
        if (normalizedPassword.length < MIN_ACCESS_PASSWORD_LENGTH) {
            return Result.failure(
                IllegalArgumentException("Sandi baru minimal $MIN_ACCESS_PASSWORD_LENGTH karakter.")
            )
        }
        val hashed = PasswordHasher.hashPbkdf2(normalizedPassword)
        if (hashed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Sandi baru tidak valid."))
        }
        prefs.edit().putString(KEY_PASSWORD_HASH, hashed).apply()
        return Result.success(Unit)
    }

    companion object {
        const val SHARED_CLOUD_COLLECTION_PATH = "pesantren_data/al_mustaqim/dapur_santri"
        const val SHARED_CLOUD_DOCUMENT_ID = "active_plan"

        fun sharedDapurCollectionRef(db: com.google.firebase.firestore.FirebaseFirestore) =
            db.collection("pesantren_data")
                .document("al_mustaqim")
                .collection("dapur_santri")

        fun sharedDapurDocRef(db: com.google.firebase.firestore.FirebaseFirestore) =
            sharedDapurCollectionRef(db).document(SHARED_CLOUD_DOCUMENT_ID)

        private const val PREFS_NAME = "dapur_santri_prefs"
        private const val ENCRYPTED_PREFS_NAME = "dapur_santri_prefs_enc"
        private const val KEY_PREFS_MIGRATED = "dapur_prefs_migrated_to_encrypted_v1"
        private const val KEY_SNAPSHOT_JSON = "dapur_snapshot_v1"
        private const val KEY_UPDATED_AT = "dapur_snapshot_updated_at"
        private const val KEY_PENDING_CLOUD_SYNC = "dapur_pending_cloud_sync"
        private const val KEY_PASSWORD_HASH = "dapur_access_password_hash_v1"
        private const val KEY_FAILED_ATTEMPTS = "dapur_access_failed_attempts_v1"
        private const val KEY_LOCK_UNTIL_MS = "dapur_access_lock_until_ms_v1"
        const val MIN_ACCESS_PASSWORD_LENGTH = 6
        private const val MAX_FAILED_ATTEMPTS = 5
        private const val LOCKOUT_DURATION_MS = 60_000L
        private const val CURRENT_SCHEMA_VERSION = 4
        private const val PASSWORD_SALT = "dapur_santri_lock_v1:"
        // Sandi default sesuai permintaan pengguna: 1 karakter spasi (" ")
        private val DEFAULT_PASSWORD_HASH: String = hashPassword(" ")

        private val _pendingCloudSyncCount = MutableStateFlow(0)
        val pendingCloudSyncCount: StateFlow<Int> = _pendingCloudSyncCount.asStateFlow()

        private val _snapshotRevision = MutableStateFlow(0L)
        val snapshotRevision: StateFlow<Long> = _snapshotRevision.asStateFlow()

        private val liveInstances = CopyOnWriteArrayList<WeakReference<DapurSantriStore>>()

        private fun registerLiveInstance(store: DapurSantriStore) {
            liveInstances.removeAll { it.get() == null }
            liveInstances.add(WeakReference(store))
        }

        private fun notifyOtherInstancesChanged(source: DapurSantriStore) {
            _snapshotRevision.value = _snapshotRevision.value + 1L
            val stale = mutableListOf<WeakReference<DapurSantriStore>>()
            for (ref in liveInstances) {
                val target = ref.get()
                if (target == null) {
                    stale.add(ref)
                } else if (target !== source) {
                    target.refreshFromPrefs()
                }
            }
            if (stale.isNotEmpty()) {
                liveInstances.removeAll(stale.toSet())
            }
        }

        fun refreshPendingCloudSyncFlag(context: Context) {
            val prefs = openDapurPrefs(context)
            _pendingCloudSyncCount.value = if (prefs.getBoolean(KEY_PENDING_CLOUD_SYNC, false)) 1 else 0
        }

        /**
         * Membuka penyimpanan preferensi DapurSantri: EncryptedSharedPreferences (AES256-GCM)
         * sebagai jalur utama, dengan fallback ke SharedPreferences biasa bila keystore/enkripsi
         * tidak tersedia di perangkat (mis. unit test). Pemakai lama yang masih membaca berkas
         * plaintext dimigrasi satu kali ke berkas terenkripsi lalu kunci plaintext dihapus;
         * kegagalan pada langkah mana pun tidak boleh menggagalkan pembukaan store.
         */
        internal fun openDapurPrefs(context: Context): SharedPreferences {
            val appContext = context.applicationContext
            val encrypted = runCatching {
                val masterKey = MasterKey.Builder(appContext)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                EncryptedSharedPreferences.create(
                    appContext,
                    ENCRYPTED_PREFS_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            }.getOrNull()
            if (encrypted == null) {
                return appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            }
            migratePlainPrefsOnce(appContext, encrypted)
            return encrypted
        }

        private fun migratePlainPrefsOnce(appContext: Context, encrypted: SharedPreferences) {
            runCatching {
                if (encrypted.contains(KEY_PREFS_MIGRATED)) return
                val plain = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val keys = listOf(
                    KEY_SNAPSHOT_JSON,
                    KEY_UPDATED_AT,
                    KEY_PENDING_CLOUD_SYNC,
                    KEY_PASSWORD_HASH,
                    KEY_FAILED_ATTEMPTS,
                    KEY_LOCK_UNTIL_MS
                )
                val editor = encrypted.edit()
                var copiedAny = false
                for (key in keys) {
                    if (!plain.contains(key)) continue
                    when (val value = plain.all[key]) {
                        is String -> editor.putString(key, value)
                        is Long -> editor.putLong(key, value)
                        is Boolean -> editor.putBoolean(key, value)
                        is Int -> editor.putInt(key, value)
                        is Float -> editor.putFloat(key, value)
                        is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
                        else -> null
                    }
                    copiedAny = true
                }
                editor.putBoolean(KEY_PREFS_MIGRATED, true).apply()
                if (copiedAny) {
                    val plainEditor = plain.edit()
                    for (key in keys) {
                        plainEditor.remove(key)
                    }
                    plainEditor.apply()
                }
            }
        }

        fun buildOperationalExpense(
            state: DapurSantriUiState,
            recordedBy: String = "Pengelola Dapur Santri",
            calendar: Calendar = Calendar.getInstance()
        ): OperationalExpense? {
            if (state.totalRealisasiAktual <= 0L) return null
            val localeId = Locale.forLanguageTag("id-ID")
            val year = calendar.get(Calendar.YEAR)
            val weekOfYear = calendar.get(Calendar.WEEK_OF_YEAR)
            val monthNum = calendar.get(Calendar.MONTH) + 1
            val dateStr = SimpleDateFormat("dd MMM yyyy", localeId).format(calendar.time)
            val rpFmt = NumberFormat.getNumberInstance(localeId)
            val deterministicId = "ope_dapur_auto_${year}_m${monthNum}_w${weekOfYear}_${state.budgetCycle.name.lowercase(Locale.ROOT)}"
            return OperationalExpense(
                id = deterministicId,
                title = "Belanja Dapur Santri (${state.jumlahSantri} Santri · ${state.budgetCycle.shortLabel})",
                category = ExpenseCategory.DAPUR_SANTRI,
                amount = state.totalRealisasiAktual,
                date = dateStr,
                timestamp = calendar.timeInMillis,
                recordedBy = recordedBy.ifBlank { "Pengelola Dapur Santri" },
                notes = "Sinkronisasi otomatis DapurSantri: ${state.totalItemTercentang}/${state.shoppingList.size} item terbeli. " +
                    "Pagu anggaran Rp ${rpFmt.format(state.anggaran)}, estimasi rencana Rp ${rpFmt.format(state.totalEstimasiBelanja)} (Tidak Termasuk Beras).",
                receiptReference = "DAPUR-$year-W$weekOfYear",
                fundSource = OperationalExpense.FUND_SOURCE_GENERAL
            )
        }

        private fun hashPassword(raw: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val bytes = digest.digest((PASSWORD_SALT + raw).toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }
}
