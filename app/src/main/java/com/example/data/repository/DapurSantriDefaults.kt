package com.example.data.repository

import com.example.data.model.DapurIngredientCategory
import com.example.data.model.DapurIngredientItem
import com.example.data.model.DapurMealTime
import com.example.data.model.DapurMenuSlot

object DapurSantriDefaults {

    const val DEFAULT_ANGGARAN: Long = 1_900_000L
    const val DEFAULT_JUMLAH_SANTRI: Int = 50
    const val DEFAULT_BASE_BIAYA_GAS: Long = 176_000L
    const val DEFAULT_GAS_TABUNG_FOR_50: Double = 8.0
    const val DEFAULT_GAS_HARGA_PER_TABUNG: Long = 22_000L

    private fun veg(
        id: String,
        name: String,
        qty50: Double,
        unit: String,
        unitPrice: Long
    ) = DapurIngredientItem(
        id = id,
        name = name,
        category = DapurIngredientCategory.SAYURAN,
        baseQuantityFor50 = qty50,
        unit = unit,
        unitPrice = unitPrice
    )

    private fun weeklySpice(
        id: String,
        name: String,
        qty50: Double,
        unit: String,
        unitPrice: Long
    ) = DapurIngredientItem(
        id = id,
        name = name,
        category = DapurIngredientCategory.BUMBU,
        baseQuantityFor50 = qty50,
        unit = unit,
        unitPrice = unitPrice
    )

    /**
     * Paket belanja bumbu dapur sekaligus untuk kebutuhan 1 minggu penuh (16 kali masak, basis 50 santri).
     * Otomatis terskala proporsional mengikuti faktor jumlahSantri / 50.0.
     */
    fun defaultWeeklySpices(): List<DapurIngredientItem> = listOf(
        weeklySpice("wk_b1", "Bawang Merah", 1.5, "kg", 36_000L),
        weeklySpice("wk_b2", "Bawang Putih", 1.0, "kg", 38_000L),
        weeklySpice("wk_b3", "Cabai Merah Keriting", 1.0, "kg", 38_000L),
        weeklySpice("wk_b4", "Cabai Rawit Merah", 0.5, "kg", 42_000L),
        weeklySpice("wk_b5", "Minyak Goreng", 4.0, "liter", 16_000L),
        weeklySpice("wk_b6", "Kecap Manis", 2.0, "botol", 16_000L),
        weeklySpice("wk_b7", "Garam Halus", 2.0, "bungkus", 4_000L),
        weeklySpice("wk_b8", "Gula Pasir & Gula Merah", 1.5, "kg", 18_000L),
        weeklySpice("wk_b9", "Kaldu Bubuk / Penyedap", 2.0, "pack", 12_000L),
        weeklySpice("wk_b10", "Kemiri, Ketumbar & Merica", 0.5, "kg", 44_000L),
        weeklySpice("wk_b11", "Kunyit, Jahe, Lengkuas & Salam", 1.0, "paket", 18_000L),
        weeklySpice("wk_b12", "Santan Kelapa & Asam Jawa", 1.0, "paket", 28_000L),
        weeklySpice("wk_b13", "Saus Tiram & Tepung Bumbu", 1.0, "paket", 26_000L)
    )

    /**
     * 16 menu default unik (Senin–Jumat: Siang & Malam; Sabtu–Minggu: Pagi, Siang, Malam).
     * Mengombinasikan lauk hewani ekonomis (telur, ikan, ayam, bakso, ati ampela, teri, udang),
     * lauk nabati (tempe/tahu), dan sayuran segar dengan menjaga total minggu tetap aman di bawah Rp 1.900.000.
     */
    fun defaultMenuSlots(): List<DapurMenuSlot> = listOf(
        // SENIN (2 kali makan: Siang, Malam)
        DapurMenuSlot(
            slotId = "senin_siang",
            dayName = "Senin",
            dayOrder = 1,
            mealTime = DapurMealTime.SIANG,
            menuName = "Sayur Sop Wortel, Kentang & Bakso + Tempe Mendoan",
            ingredients = listOf(
                veg("s1_v1", "Wortel Segar", 1.2, "kg", 10_000L),
                veg("s1_v2", "Kentang & Kol", 2.0, "kg", 8_000L),
                veg("s1_v3", "Bakso Sapi/Ayam", 1.25, "kg", 18_000L),
                veg("s1_v4", "Tempe Papan", 4.0, "papan", 3_500L)
            )
        ),
        DapurMenuSlot(
            slotId = "senin_malam",
            dayName = "Senin",
            dayOrder = 1,
            mealTime = DapurMealTime.MALAM,
            menuName = "Tumis Buncis & Jagung Muda + Telur Balado & Tahu Goreng",
            ingredients = listOf(
                veg("s2_v1", "Buncis Segar", 1.5, "kg", 10_000L),
                veg("s2_v2", "Jagung Muda / Putren", 1.0, "kg", 10_000L),
                veg("s2_v3", "Telur Ayam Negeri", 1.0, "kg", 26_000L),
                veg("s2_v4", "Tahu Putih", 25.0, "buah", 500L)
            )
        ),

        // SELASA (2 kali makan: Siang, Malam)
        DapurMenuSlot(
            slotId = "selasa_siang",
            dayName = "Selasa",
            dayOrder = 2,
            mealTime = DapurMealTime.SIANG,
            menuName = "Sayur Lodeh Labu Siam & Kacang Panjang + Tongkol Suwir & Tahu",
            ingredients = listOf(
                veg("sl1_v1", "Labu Siam", 2.0, "kg", 7_000L),
                veg("sl1_v2", "Kacang Panjang", 1.0, "kg", 10_000L),
                veg("sl1_v3", "Ikan Tongkol Segar", 1.25, "kg", 24_000L),
                veg("sl1_v4", "Tahu Kuning", 25.0, "buah", 500L)
            )
        ),
        DapurMenuSlot(
            slotId = "selasa_malam",
            dayName = "Selasa",
            dayOrder = 2,
            mealTime = DapurMealTime.MALAM,
            menuName = "Tumis Sawi Hijau & Tauge + Orek Tempe Teri Medan",
            ingredients = listOf(
                veg("sl2_v1", "Sawi Hijau", 5.0, "ikat", 3_000L),
                veg("sl2_v2", "Tauge Segar", 1.0, "kg", 9_000L),
                veg("sl2_v3", "Ikan Teri Nasi/Jengki", 0.6, "kg", 40_000L),
                veg("sl2_v4", "Tempe Papan", 4.0, "papan", 3_500L)
            )
        ),

        // RABU (2 kali makan: Siang, Malam)
        DapurMenuSlot(
            slotId = "rabu_siang",
            dayName = "Rabu",
            dayOrder = 3,
            mealTime = DapurMealTime.SIANG,
            menuName = "Sayur Bening Bayam & Jagung + Ikan Pindang & Tempe Tepung",
            ingredients = listOf(
                veg("r1_v1", "Bayam Segar", 6.0, "ikat", 2_500L),
                veg("r1_v2", "Jagung Manis", 1.5, "kg", 7_000L),
                veg("r1_v3", "Ikan Pindang Cue", 15.0, "keranjang", 2_000L),
                veg("r1_v4", "Tempe Papan", 4.0, "papan", 3_500L)
            )
        ),
        DapurMenuSlot(
            slotId = "rabu_malam",
            dayName = "Rabu",
            dayOrder = 3,
            mealTime = DapurMealTime.MALAM,
            menuName = "Capcay Sayur Bakso Ikan + Tahu Crispy",
            ingredients = listOf(
                veg("r2_v1", "Wortel & Sawi Putih", 2.0, "kg", 8_000L),
                veg("r2_v2", "Kol Putih", 1.5, "kg", 7_000L),
                veg("r2_v3", "Bakso Ikan", 1.25, "kg", 20_000L),
                veg("r2_v4", "Tahu Putih", 25.0, "buah", 500L)
            )
        ),

        // KAMIS (2 kali makan: Siang, Malam)
        DapurMenuSlot(
            slotId = "kamis_siang",
            dayName = "Kamis",
            dayOrder = 4,
            mealTime = DapurMealTime.SIANG,
            menuName = "Sayur Asem Kacang Panjang & Labu + Ikan Lele & Tempe Bacem",
            ingredients = listOf(
                veg("k1_v1", "Kacang Panjang & Labu", 2.0, "kg", 8_000L),
                veg("k1_v2", "Ikan Lele Segar", 1.75, "kg", 20_000L),
                veg("k1_v3", "Tempe Papan", 4.0, "papan", 3_500L)
            )
        ),
        DapurMenuSlot(
            slotId = "kamis_malam",
            dayName = "Kamis",
            dayOrder = 4,
            mealTime = DapurMealTime.MALAM,
            menuName = "Tumis Kangkung Terasi + Telur Dadar Sayur & Tahu Balado",
            ingredients = listOf(
                veg("k2_v1", "Kangkung Segar", 7.0, "ikat", 2_500L),
                veg("k2_v2", "Telur Ayam Negeri", 1.0, "kg", 26_000L),
                veg("k2_v3", "Tahu Putih", 25.0, "buah", 500L)
            )
        ),

        // JUMAT (2 kali makan: Siang, Malam)
        DapurMenuSlot(
            slotId = "jumat_siang",
            dayName = "Jumat",
            dayOrder = 5,
            mealTime = DapurMealTime.SIANG,
            menuName = "Sup Makaroni Wortel Ayam Suwir + Tahu Isi Sayur",
            ingredients = listOf(
                veg("j1_v1", "Wortel & Buncis", 1.5, "kg", 10_000L),
                veg("j1_v2", "Makaroni Rebus", 0.75, "kg", 12_000L),
                veg("j1_v3", "Ayam Fillet Suwir", 1.0, "kg", 34_000L),
                veg("j1_v4", "Tahu Kulit Isi", 25.0, "buah", 500L)
            )
        ),
        DapurMenuSlot(
            slotId = "jumat_malam",
            dayName = "Jumat",
            dayOrder = 5,
            mealTime = DapurMealTime.MALAM,
            menuName = "Tumis Labu Siam & Wortel + Sambal Ati Ampela & Tempe",
            ingredients = listOf(
                veg("j2_v1", "Labu Siam & Wortel", 2.5, "kg", 8_000L),
                veg("j2_v2", "Ati Ampela Ayam", 1.0, "kg", 26_000L),
                veg("j2_v3", "Tempe Papan", 4.0, "papan", 3_500L)
            )
        ),

        // SABTU (3 kali makan: Pagi, Siang, Malam)
        DapurMenuSlot(
            slotId = "sabtu_pagi",
            dayName = "Sabtu",
            dayOrder = 6,
            mealTime = DapurMealTime.PAGI,
            menuName = "Orak-Arik Sayur Telur + Tempe Kering",
            ingredients = listOf(
                veg("sb1_v1", "Wortel & Kol", 2.0, "kg", 8_000L),
                veg("sb1_v2", "Telur Ayam Negeri", 1.0, "kg", 26_000L),
                veg("sb1_v3", "Tempe Papan", 3.0, "papan", 3_500L)
            )
        ),
        DapurMenuSlot(
            slotId = "sabtu_siang",
            dayName = "Sabtu",
            dayOrder = 6,
            mealTime = DapurMealTime.SIANG,
            menuName = "Sayur Lodeh Terong & Kacang Panjang + Bandeng Goreng & Tempe",
            ingredients = listOf(
                veg("sb2_v1", "Terong Ungu", 2.0, "kg", 8_000L),
                veg("sb2_v2", "Kacang Panjang", 1.0, "kg", 10_000L),
                veg("sb2_v3", "Ikan Bandeng Segar", 1.5, "kg", 22_000L),
                veg("sb2_v4", "Tempe Papan", 3.0, "papan", 3_500L)
            )
        ),
        DapurMenuSlot(
            slotId = "sabtu_malam",
            dayName = "Sabtu",
            dayOrder = 6,
            mealTime = DapurMealTime.MALAM,
            menuName = "Sayur Sop Telur Puyuh & Tahu Sutra",
            ingredients = listOf(
                veg("sb3_v1", "Wortel & Kol", 2.0, "kg", 8_000L),
                veg("sb3_v2", "Kentang", 1.0, "kg", 12_000L),
                veg("sb3_v3", "Telur Puyuh Rebus", 0.75, "kg", 32_000L),
                veg("sb3_v4", "Tahu Putih", 25.0, "buah", 500L)
            )
        ),

        // MINGGU (3 kali makan: Pagi, Siang, Malam)
        DapurMenuSlot(
            slotId = "minggu_pagi",
            dayName = "Minggu",
            dayOrder = 7,
            mealTime = DapurMealTime.PAGI,
            menuName = "Tumis Tauge Wortel Kucai + Telur Ceplok Kecap & Tempe",
            ingredients = listOf(
                veg("m1_v1", "Tauge Segar", 1.5, "kg", 8_000L),
                veg("m1_v2", "Wortel & Daun Kucai", 1.5, "kg", 9_000L),
                veg("m1_v3", "Telur Ayam Negeri", 1.0, "kg", 26_000L),
                veg("m1_v4", "Tempe Papan", 3.0, "papan", 3_500L)
            )
        ),
        DapurMenuSlot(
            slotId = "minggu_siang",
            dayName = "Minggu",
            dayOrder = 7,
            mealTime = DapurMealTime.SIANG,
            menuName = "Sayur Asem Melinjo + Ayam Goreng Ungkep & Tahu Kuning",
            ingredients = listOf(
                veg("m2_v1", "Labu Siam & Melinjo", 2.0, "kg", 8_000L),
                veg("m2_v2", "Ayam Potong Segar", 1.25, "kg", 30_000L),
                veg("m2_v3", "Tahu Kuning", 25.0, "buah", 500L)
            )
        ),
        DapurMenuSlot(
            slotId = "minggu_malam",
            dayName = "Minggu",
            dayOrder = 7,
            mealTime = DapurMealTime.MALAM,
            menuName = "Tumis Sawi Putih & Wortel + Udang Rebon Crispy & Tempe Kecap",
            ingredients = listOf(
                veg("m3_v1", "Sawi Putih", 2.0, "kg", 7_500L),
                veg("m3_v2", "Wortel Segar", 1.0, "kg", 10_000L),
                veg("m3_v3", "Udang Rebon Segar", 0.5, "kg", 32_000L),
                veg("m3_v4", "Tempe Papan", 4.0, "papan", 3_500L)
            )
        )
    )
}
