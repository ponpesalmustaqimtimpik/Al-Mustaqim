package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room Entity for storing customizable monthly fee tariff components:
 * - Uang Makan (default Rp 350.000)
 * - Infaq Sekolah (default Rp 100.000)
 * - Kas Kamar (default Rp 2.000)
 * Total default = Rp 452.000
 * Allows administrators and treasurers to input and persist custom nominal values across app restarts.
 */
@Entity(tableName = "monthly_fee_tariff")
data class MonthlyFeeTariffEntity(
    @PrimaryKey
    val id: Int = 1, // Single active tariff record for current settings

    @ColumnInfo(name = "uang_makan")
    val uangMakan: Long = 350_000L,

    @ColumnInfo(name = "infaq_sekolah")
    val infaqSekolah: Long = 100_000L,

    @ColumnInfo(name = "kas_kamar")
    val kasKamar: Long = 2_000L,

    @ColumnInfo(name = "effective_month")
    val effectiveMonth: String = "November",

    @ColumnInfo(name = "effective_year")
    val effectiveYear: Int = 2026,

    @ColumnInfo(name = "due_date")
    val dueDate: String = "10 November 2026",

    @ColumnInfo(name = "updated_by")
    val updatedBy: String = "Bendahara (Diyah Mitakur Raifah)",

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "bank_account_info")
    val bankAccountInfo: String = "Bank BRI 6042-01-032699-53-0 a.n. Diyah Mitakur Raifah",

    @ColumnInfo(name = "notes")
    val notes: String = "Rincian iuran resmi Pesantren: Uang Makan Rp 350.000, Infaq Sekolah Rp 100.000, Kas Kamar Rp 2.000"
) {
    val totalTariff: Long
        get() = uangMakan + infaqSekolah + kasKamar
}
