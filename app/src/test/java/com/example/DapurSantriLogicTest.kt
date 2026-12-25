package com.example

import android.content.Context
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.DapurBudgetCycle
import com.example.data.model.DapurBudgetStatus
import com.example.data.model.DapurIngredientCategory
import com.example.data.model.DapurIngredientItem
import com.example.data.model.DapurMealTime
import com.example.data.model.DapurSantriSnapshot
import com.example.data.model.UserRole
import com.example.data.model.formatRupiahDapur
import com.example.data.repository.DapurSantriCalculator
import com.example.data.repository.DapurSantriDefaults
import com.example.data.repository.DapurSantriStore
import com.example.ui.MainNavigationTab
import com.example.ui.allowedTabsForRole
import com.example.util.DapurSantriPdfGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DapurSantriLogicTest {

    @Test
    fun formatRupiahUsesDotThousandSeparators() {
        assertEquals("Rp 1.900.000", formatRupiahDapur(1_900_000L))
        assertEquals("Rp 0", formatRupiahDapur(0L))
        assertEquals("-Rp 250.000", formatRupiahDapur(-250_000L))
    }

    @Test
    fun defaultMenusHave16UniqueSlotsAndSpicesAreBundledWeekly() {
        val slots = DapurSantriDefaults.defaultMenuSlots()
        val weeklySpices = DapurSantriDefaults.defaultWeeklySpices()

        assertEquals(16, slots.size)
        assertEquals(0, DapurSantriCalculator.countDuplicateMenus(slots))
        assertTrue(slots.all { slot -> slot.ingredients.all { it.category == DapurIngredientCategory.SAYURAN } })
        val hewaniKeywords = listOf("telur", "ikan", "tongkol", "teri", "pindang", "lele", "bandeng", "ayam", "bakso", "ati", "udang")
        val nabatiKeywords = listOf("tempe", "tahu")
        assertTrue(
            "Setiap menu harus mengombinasikan lauk hewani",
            slots.all { slot ->
                slot.ingredients.any { ing ->
                    hewaniKeywords.any { kw -> ing.name.contains(kw, ignoreCase = true) }
                }
            }
        )
        assertTrue(
            "Setiap menu harus mengombinasikan lauk nabati",
            slots.all { slot ->
                slot.ingredients.any { ing ->
                    nabatiKeywords.any { kw -> ing.name.contains(kw, ignoreCase = true) }
                }
            }
        )
        assertTrue(weeklySpices.isNotEmpty())
        assertTrue(weeklySpices.all { it.category == DapurIngredientCategory.BUMBU })

        val monToFri = slots.filter { it.dayOrder in 1..5 }
        val satToSun = slots.filter { it.dayOrder in 6..7 }
        assertEquals(10, monToFri.size)
        assertEquals(6, satToSun.size)
        assertTrue(monToFri.none { it.mealTime == DapurMealTime.PAGI })
        assertEquals(2, satToSun.count { it.mealTime == DapurMealTime.PAGI })
    }

    @Test
    fun defaultCalculationStartsInAmanStatusWithWeeklySpicesIncluded() {
        val state = DapurSantriCalculator.buildUiState(
            DapurSantriSnapshot(
                anggaran = DapurSantriDefaults.DEFAULT_ANGGARAN,
                jumlahSantri = DapurSantriDefaults.DEFAULT_JUMLAH_SANTRI,
                baseBiayaGas = DapurSantriDefaults.DEFAULT_BASE_BIAYA_GAS,
                menuSlots = DapurSantriDefaults.defaultMenuSlots(),
                weeklySpices = DapurSantriDefaults.defaultWeeklySpices()
            )
        )
        assertEquals(1.0, state.scaleFactor, 0.0001)
        assertEquals(1_900_000L, state.anggaran)
        assertEquals(50, state.jumlahSantri)
        assertEquals(DapurBudgetStatus.AMAN, state.budgetStatus)
        assertTrue(state.totalSayuranCost > 0L)
        assertEquals(400_000L, state.totalBumbuCost)
        assertEquals(176_000L, state.scaledBiayaGas)
        assertEquals(
            state.totalSayuranCost + state.totalBumbuCost + state.scaledBiayaGas,
            state.totalEstimasiBelanja
        )
        val spiceEntries = state.shoppingList.filter { it.category == DapurIngredientCategory.BUMBU }
        assertEquals(DapurSantriDefaults.defaultWeeklySpices().size, spiceEntries.size)
        assertTrue(spiceEntries.all { it.isWeeklyBulk })
        assertTrue(state.shoppingList.any { it.category == DapurIngredientCategory.GAS_LPG })
        assertTrue(state.shoppingList.none { it.name.contains("Beras", ignoreCase = true) })
    }

    @Test
    fun scalingByStudentCountUpdatesVegetablesWeeklySpicesAndGasProportionally() {
        val slots = DapurSantriDefaults.defaultMenuSlots()
        val spices = DapurSantriDefaults.defaultWeeklySpices()
        val baseState = DapurSantriCalculator.buildUiState(
            DapurSantriSnapshot(
                anggaran = 1_900_000L,
                jumlahSantri = 50,
                baseBiayaGas = 176_000L,
                menuSlots = slots,
                weeklySpices = spices
            )
        )
        val doubleState = DapurSantriCalculator.buildUiState(
            DapurSantriSnapshot(
                anggaran = 1_900_000L,
                jumlahSantri = 100,
                baseBiayaGas = 176_000L,
                menuSlots = slots,
                weeklySpices = spices
            )
        )

        assertEquals(2.0, doubleState.scaleFactor, 0.0001)
        assertEquals(baseState.totalBumbuCost * 2, doubleState.totalBumbuCost)
        assertEquals(baseState.scaledBiayaGas * 2, doubleState.scaledBiayaGas)
        assertEquals(DapurBudgetStatus.OVERBUDGET, doubleState.budgetStatus)
        assertTrue(doubleState.sisaAnggaran < 0L)

        val baseOil = baseState.shoppingList.first { it.name == "Minyak Goreng" }
        val doubleOil = doubleState.shoppingList.first { it.name == "Minyak Goreng" }
        assertEquals(baseOil.scaledQuantity * 2.0, doubleOil.scaledQuantity, 0.001)
    }

    @Test
    fun budgetStatusThresholdsMatchSpecification() {
        assertEquals(DapurBudgetStatus.AMAN, DapurSantriCalculator.calculateBudgetStatus(1_000_000L, 850_000L))
        assertEquals(DapurBudgetStatus.HAMPIR_HABIS, DapurSantriCalculator.calculateBudgetStatus(1_000_000L, 851_000L))
        assertEquals(DapurBudgetStatus.HAMPIR_HABIS, DapurSantriCalculator.calculateBudgetStatus(1_000_000L, 1_000_000L))
        assertEquals(DapurBudgetStatus.OVERBUDGET, DapurSantriCalculator.calculateBudgetStatus(1_000_000L, 1_000_001L))
    }

    @Test
    fun shuffleMenusGuarantees16UniqueMenusAndValidateRejectsDuplicates() {
        val defaults = DapurSantriDefaults.defaultMenuSlots()
        val shuffled = DapurSantriCalculator.shuffleUniqueMenus(defaults, Random(42))
        assertEquals(16, shuffled.size)
        assertEquals(0, DapurSantriCalculator.countDuplicateMenus(shuffled))
        assertNotEquals(defaults.map { it.menuName }, shuffled.map { it.menuName })

        val duplicateErr = DapurSantriCalculator.validateMenuNameUnique(
            menuSlots = defaults,
            targetSlotId = "senin_siang",
            candidateName = "  ${defaults[1].menuName.uppercase()}  "
        )
        assertNotNull(duplicateErr)
        assertNull(
            DapurSantriCalculator.validateMenuNameUnique(
                menuSlots = defaults,
                targetSlotId = "senin_siang",
                candidateName = "Sayur Bening Kelor & Tempe Mendoan"
            )
        )
    }

    @Test
    fun sharedPreferencesPersistsSettingsWeeklySpicesMenuEditsPricesAndCheckStates() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("dapur_santri_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        val store1 = DapurSantriStore(context)
        store1.updateAnggaran(2_200_000L)
        store1.updateJumlahSantri(75)
        store1.updateBaseBiayaGas(200_000L)

        val customSpices = store1.uiState.value.weeklySpices + DapurIngredientItem(
            id = "wk_extra",
            name = "Terasi Udang 1 Minggu",
            category = DapurIngredientCategory.BUMBU,
            baseQuantityFor50 = 1.0,
            unit = "pack",
            unitPrice = 15_000L
        )
        assertTrue(store1.updateWeeklySpices(customSpices).isSuccess)

        val targetSlot = store1.uiState.value.menuSlots.first()
        val updateResult = store1.updateMenuSlot(
            slotId = targetSlot.slotId,
            newName = "Sayur Bening Bayam & Tahu Kuning Spesial",
            updatedIngredients = targetSlot.ingredients
        )
        assertTrue(updateResult.isSuccess)

        val firstShoppingKey = store1.uiState.value.shoppingList.first().key
        store1.toggleShoppingItem(firstShoppingKey)
        store1.updateActualPrice(firstShoppingKey, 95_000L)

        // Muat ulang instance baru dari SharedPreferences
        val store2 = DapurSantriStore(context)
        val restored = store2.uiState.value
        assertEquals(2_200_000L, restored.anggaran)
        assertEquals(75, restored.jumlahSantri)
        assertEquals(200_000L, restored.baseBiayaGas)
        assertEquals("Sayur Bening Bayam & Tahu Kuning Spesial", restored.menuSlots.first().menuName)
        assertTrue(restored.weeklySpices.any { it.name == "Terasi Udang 1 Minggu" })
        val restoredItem = restored.shoppingList.first { it.key == firstShoppingKey }
        assertTrue(restoredItem.isPurchased)
        assertEquals(95_000L, restoredItem.actualCost)
    }

    @Test
    fun raisingStudentCountRescalesActualPricesAndScaledGasAccurately() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("dapur_santri_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        val store = DapurSantriStore(context)
        val firstKey = store.uiState.value.shoppingList.first().key
        store.updateActualPrice(firstKey, 50_000L)

        // Naikkan jumlah santri dari 50 menjadi 100 (2x)
        store.updateJumlahSantri(100)
        val doubled = store.uiState.value
        assertEquals(352_000L, doubled.scaledBiayaGas)
        assertEquals(100_000L, doubled.shoppingList.first { it.key == firstKey }.actualCost)

        // Ubah biaya gas pada 100 santri menjadi Rp 400.000 -> basis 50 santri menjadi Rp 200.000
        store.updateScaledBiayaGas(400_000L)
        assertEquals(400_000L, store.uiState.value.scaledBiayaGas)
        assertEquals(200_000L, store.uiState.value.baseBiayaGas)
    }

    @Test
    fun accessPasswordDefaultsToSingleSpaceAndRejectsEmptyOrWrongInput() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("dapur_santri_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        val store = DapurSantriStore(context)
        assertTrue(store.verifyAccessPassword(" "))
        assertFalse(store.verifyAccessPassword(""))
        assertFalse(store.verifyAccessPassword("  "))
        assertFalse(store.verifyAccessPassword("1234"))

        assertTrue(store.changeAccessPassword("salah", "baru").isFailure)
        assertTrue(store.changeAccessPassword(" ", "dapur2026").isSuccess)

        val reloaded = DapurSantriStore(context)
        assertFalse(reloaded.verifyAccessPassword(" "))
        assertTrue(reloaded.verifyAccessPassword("dapur2026"))
    }

    @Test
    fun changeAccessPassword_rejectsShortOrBlankNewPasswordAndStoresPbkdf2() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("dapur_santri_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val store = DapurSantriStore(context)
        assertTrue(store.isUsingDefaultPassword())
        assertTrue(store.changeAccessPassword(" ", "abc").isFailure)
        assertTrue(store.changeAccessPassword(" ", "      ").isFailure)
        assertTrue(store.changeAccessPassword(" ", " ").isFailure)
        assertTrue(store.changeAccessPassword(" ", "dapurBaru1").isSuccess)

        assertFalse(store.isUsingDefaultPassword())
        val stored = prefs.getString("dapur_access_password_hash_v1", "") ?: ""
        assertTrue(stored.startsWith("pbkdf2_sha256$"))
        assertTrue(store.verifyAccessPassword("dapurBaru1"))
        assertFalse(store.verifyAccessPassword(" "))
    }

    @Test
    fun legacyHashPassword_isMigratedToPbkdf2OnSuccessfulVerify() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("dapur_santri_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        // Suntikkan hash legacy SHA-256(salt tetap + sandi) seperti yang tersimpan di versi lama.
        val legacyPlain = "s3cr3tKuat!"
        val legacyHash = MessageDigest.getInstance("SHA-256")
            .digest(("dapur_santri_lock_v1:" + legacyPlain).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        prefs.edit().putString("dapur_access_password_hash_v1", legacyHash).commit()

        val store = DapurSantriStore(context)
        assertTrue(store.verifyAccessPassword(legacyPlain))

        val upgraded = prefs.getString("dapur_access_password_hash_v1", "") ?: ""
        assertTrue(upgraded.startsWith("pbkdf2_sha256$"))
        assertFalse(store.isUsingDefaultPassword())
        assertTrue(DapurSantriStore(context).verifyAccessPassword(legacyPlain))
        assertFalse(DapurSantriStore(context).verifyAccessPassword("salah-sandi"))
    }

    @Test
    fun accessLock_locksOutAfterRepeatedFailuresIncludingCorrectPassword() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("dapur_santri_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        val store = DapurSantriStore(context)
        repeat(5) { attempt ->
            assertFalse("percobaan gagal ke-${attempt + 1} harus ditolak", store.verifyAccessPassword("tebakan-$attempt"))
        }
        assertTrue(store.accessLockRemainingSeconds() > 0L)
        // Bahkan sandi bawaan yang benar tidak membuka selama masa kunci.
        assertFalse(store.verifyAccessPassword(" "))
    }

    @Test
    fun rolePermissionsExposeDapurSantriToAuthorizedStaffOnly() {
        assertTrue(MainNavigationTab.DAPUR_SANTRI in allowedTabsForRole(UserRole.SUPER_ADMIN))
        assertTrue(MainNavigationTab.DAPUR_SANTRI in allowedTabsForRole(UserRole.ADMIN))
        assertTrue(MainNavigationTab.DAPUR_SANTRI in allowedTabsForRole(UserRole.TREASURER))
        assertTrue(MainNavigationTab.DAPUR_SANTRI in allowedTabsForRole(UserRole.DIRECTOR))
        assertTrue(MainNavigationTab.DAPUR_SANTRI in allowedTabsForRole(UserRole.STUDENT_OFFICER))
        assertFalse(MainNavigationTab.DAPUR_SANTRI in allowedTabsForRole(UserRole.STUDENT))
        assertFalse(MainNavigationTab.DAPUR_SANTRI in allowedTabsForRole(UserRole.GUARDIAN))
    }

    @Test
    fun shoppingListPdfSectionsFileProviderUriAndWhatsAppSummaryWorkCorrectly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("dapur_santri_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        val store = DapurSantriStore(context)
        store.updateJumlahSantri(75)
        val firstKey = store.uiState.value.shoppingList.first().key
        store.toggleShoppingItem(firstKey)
        store.updateActualPrice(firstKey, 80_000L)

        val state = store.uiState.value
        val sections = DapurSantriPdfGenerator.buildCategorySections(state)
        assertEquals(3, sections.size)
        assertEquals(DapurIngredientCategory.SAYURAN, sections[0].category)
        assertEquals(DapurIngredientCategory.BUMBU, sections[1].category)
        assertEquals(DapurIngredientCategory.GAS_LPG, sections[2].category)
        assertEquals(state.totalSayuranCost, sections[0].subtotalEstimated)
        assertEquals(state.totalBumbuCost, sections[1].subtotalEstimated)
        assertEquals(state.scaledBiayaGas, sections[2].subtotalEstimated)
        assertTrue(sections[0].hasAnyActual)
        assertEquals(80_000L, sections[0].subtotalActual)

        val targetPdfFile = DapurSantriPdfGenerator.resolveShoppingListPdfFile(context, state.jumlahSantri)
        assertTrue(targetPdfFile.name.startsWith("Daftar_Belanja_DapurSantri_75Santri_"))
        assertTrue(targetPdfFile.name.endsWith(".pdf"))
        targetPdfFile.writeText("%PDF-1.4\n%Test\n")

        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            targetPdfFile
        )
        assertNotNull(contentUri)
        assertTrue(contentUri.toString().startsWith("content://"))

        // Pada JVM Robolectric tanpa native libandroid_runtime PdfDocument mengembalikan null secara aman (tidak crash)
        val generated = DapurSantriPdfGenerator.generateShoppingListPdf(context, state)
        if (generated != null) {
            assertTrue(generated.exists())
            assertTrue(generated.length() > 100L)
        }

        val waText = DapurSantriPdfGenerator.buildWhatsAppSummaryText(state)
        assertTrue(waText.contains("DAFTAR BELANJA DAPUR SANTRI"))
        assertTrue(waText.contains("Mingguan (16x Makan)"))
        assertTrue(waText.contains("75 Anak"))
        assertTrue(waText.contains(formatRupiahDapur(state.totalEstimasiBelanja)))
        assertTrue(waText.contains("Sayuran & Pelengkap"))
        assertTrue(waText.contains("Bumbu Dapur"))
        assertTrue(waText.contains("Gas LPG"))
    }

    @Test
    fun gasScaleFloorPerPortionCostAndMenuNotesPersistCorrectly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("dapur_santri_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        val store = DapurSantriStore(context)
        // Kecilkan jumlah santri ke 10 (scaleFactor = 0.2), gas tetap minimal 50% (88.000)
        store.updateJumlahSantri(10)
        val smallState = store.uiState.value
        assertEquals(0.2, smallState.scaleFactor, 0.0001)
        assertEquals(88_000L, smallState.scaledBiayaGas)
        assertEquals(160, smallState.totalPorsi)
        assertTrue(smallState.estimasiBiayaPerPorsi > 0L)

        // Simpan catatan alternatif pada slot pertama
        val slot = smallState.menuSlots.first()
        val res = store.updateMenuSlot(
            slotId = slot.slotId,
            newName = slot.menuName,
            updatedIngredients = slot.ingredients,
            notes = "Ganti sawi putih jika kol habis"
        )
        assertTrue(res.isSuccess)

        val reloaded = DapurSantriStore(context)
        assertEquals("Ganti sawi putih jika kol habis", reloaded.uiState.value.menuSlots.first().notes)
    }

    @Test
    fun budgetCycleSwitchingRescalesTotalsAndBuildsWeeklyToMonthlyComparison() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("dapur_santri_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        val store = DapurSantriStore(context)
        val weekly = store.uiState.value
        assertEquals(DapurBudgetCycle.MINGGUAN, weekly.budgetCycle)
        assertEquals(16, weekly.totalSesiMakan)
        assertEquals(800, weekly.totalPorsi)
        assertEquals(5, weekly.periodComparisons.size)
        assertEquals(
            listOf("Minggu 1", "Minggu 2", "Minggu 3", "Minggu 4", "Total Bulanan (4 Siklus)"),
            weekly.periodComparisons.map { it.periodLabel }
        )

        // Pindah ke 2 Mingguan (32x Makan)
        store.updateBudgetCycle(DapurBudgetCycle.DUA_MINGGUAN)
        val biWeekly = store.uiState.value
        assertEquals(DapurBudgetCycle.DUA_MINGGUAN, biWeekly.budgetCycle)
        assertEquals(3_800_000L, biWeekly.anggaran)
        assertEquals(32, biWeekly.totalSesiMakan)
        assertEquals(1600, biWeekly.totalPorsi)
        assertEquals(2.0, biWeekly.periodScaleFactor, 0.0001)
        assertEquals(weekly.totalSayuranCost * 2, biWeekly.totalSayuranCost)
        assertEquals(weekly.totalBumbuCost * 2, biWeekly.totalBumbuCost)
        assertEquals(weekly.scaledBiayaGas * 2, biWeekly.scaledBiayaGas)
        assertEquals(weekly.estimasiBiayaPerPorsi, biWeekly.estimasiBiayaPerPorsi)
        assertEquals(DapurBudgetStatus.AMAN, biWeekly.budgetStatus)

        // Pindah ke Bulanan (4 Siklus)
        store.updateBudgetCycle(DapurBudgetCycle.BULANAN)
        val monthly = store.uiState.value
        assertEquals(DapurBudgetCycle.BULANAN, monthly.budgetCycle)
        assertEquals(7_600_000L, monthly.anggaran)
        assertEquals(64, monthly.totalSesiMakan)
        assertEquals(3200, monthly.totalPorsi)
        assertEquals(4.0, monthly.periodScaleFactor, 0.0001)
        assertEquals(weekly.totalEstimasiBelanja * 4, monthly.totalEstimasiBelanja)

        val monthlyRow = monthly.periodComparisons.last()
        assertEquals("Total Bulanan (4 Siklus)", monthlyRow.periodLabel)
        assertTrue(monthlyRow.isHighlighted)
        assertEquals(64, monthlyRow.mealSessions)
        assertEquals(monthly.totalEstimasiBelanja, monthlyRow.totalEstimated)
        assertEquals(7_600_000L, monthlyRow.budgetTarget)

        // Catat aktual Minggu 1 dan Minggu 2, lalu verifikasi persistensi & agregasi bulanan
        store.updateWeeklyActual(1, 1_500_000L)
        store.updateWeeklyActual(2, 1_650_000L)

        val reloaded = DapurSantriStore(context).uiState.value
        assertEquals(DapurBudgetCycle.BULANAN, reloaded.budgetCycle)
        assertEquals(1_500_000L, reloaded.periodComparisons[0].actualTracked)
        assertEquals(1_650_000L, reloaded.periodComparisons[1].actualTracked)
        assertNull(reloaded.periodComparisons[2].actualTracked)
        val expectedMonthlyTracked = 1_500_000L + 1_650_000L + (weekly.totalEstimasiBelanja * 2)
        assertEquals(expectedMonthlyTracked, reloaded.periodComparisons.last().actualTracked)
    }

    @Test
    fun v3MonthlySnapshotMigratesBackToWeeklyWhilePreservingMenu() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("dapur_santri_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val legacyJson = org.json.JSONObject().apply {
            put("schemaVersion", 3)
            put("anggaran", 7_600_000L)
            put("jumlahSantri", 50)
            put("baseBiayaGas", 176_000L)
            put("budgetCycle", DapurBudgetCycle.BULANAN.name)
            put(
                "actualPrices",
                org.json.JSONObject().apply {
                    put("SAYURAN|telur ayam ras|kg", 400_000L)
                }
            )
        }.toString()
        prefs.edit().putString("dapur_snapshot_v1", legacyJson).commit()

        val store = DapurSantriStore(context)
        val migrated = store.uiState.value
        assertEquals(DapurBudgetCycle.MINGGUAN, migrated.budgetCycle)
        assertEquals(1_900_000L, migrated.anggaran)
        assertEquals(16, migrated.totalSesiMakan)
    }
}
