package com.example.data.model

/**
 * Status pembayaran tiket mudik rombongan santri
 */
enum class MudikPaymentStatus(val title: String) {
    LUNAS("Lunas"),
    BELUM_LUNAS("Belum Lunas")
}

/**
 * Status boarding / absensi naik bus mudik di lapangan pesantren
 */
enum class MudikBoardingStatus(val title: String) {
    SUDAH_NAIK_BUS("Sudah Naik Bus"),
    BELUM("Belum Naik")
}

/**
 * Status operasional armada bus mudik
 */
enum class MudikFleetStatus(val label: String) {
    PERSIAPAN("Persiapan"),
    SIAP_BERANGKAT("Siap Berangkat"),
    PERJALANAN("Dalam Perjalanan"),
    TIBA_DI_TUJUAN("Tiba di Tujuan")
}

/**
 * Master data konsulat kedaerahan santri (organisasi asal daerah santri)
 */
data class ConsulateRegion(
    val id: String,
    val namaKonsulat: String, // e.g. "Konsulat Jabodetabek", "Konsulat Jawa Barat", "Konsulat Sumatera"
    val ketuaKonsulatSantri: String,
    val nomorKontakKoordinator: String,
    val wilayahCakupan: String = "",
    val description: String = ""
)

/**
 * Data armada bus mudik bersama per konsulat
 */
data class MudikFleet(
    val id: String,
    val consulateId: String,
    val namaArmada: String, // e.g. "Bus Pariwisata PO Haryanto 01"
    val kapasitasKursi: Int = 50,
    val namaSopir: String,
    val kontakSopir: String,
    val titikKumpulKeberangkatan: String = "Lapangan Utama Ponpes Al-Mustaqim",
    val titikTurunAkhir: String, // e.g. "Terminal Pulo Gebang, Jakarta Timur"
    val tanggalKeberangkatan: String = "12 April 2026, 08:00 WIB",
    val estimasiBiayaPerSantri: Long = 250_000L,
    val statusKeberangkatan: MudikFleetStatus = MudikFleetStatus.SIAP_BERANGKAT,
    val nomorPolisi: String = "B 7123 KAA",
    // Real-Time GPS Tracking Telemetry (disinkronkan via Firestore mudik_fleets)
    val currentLat: Double? = null,
    val currentLng: Double? = null,
    val speedKmh: Double = 0.0,
    val headingDeg: Float = 0f,
    val accuracyMeters: Float = 0f,
    val currentCheckpoint: String = "",
    val isGpsLive: Boolean = false,
    val gpsUpdatedAt: Long = 0L,
    val trackedByUser: String = "",
    val destLat: Double? = null,
    val destLng: Double? = null
) {
    /**
     * Menghitung persentase keterisian kursi bus (0.0f - 1.0f)
     */
    fun calculateOccupancyPercentage(passengerCount: Int): Float {
        if (kapasitasKursi <= 0) return 0f
        return (passengerCount.toFloat() / kapasitasKursi.toFloat()).coerceIn(0f, 1f)
    }

    /**
     * Memeriksa apakah armada bus sudah penuh
     */
    fun isFull(passengerCount: Int): Boolean = passengerCount >= kapasitasKursi

    /**
     * Memeriksa apakah armada memiliki koordinat GPS valid dari perangkat
     */
    fun hasValidCoordinates(): Boolean {
        val lat = currentLat ?: return false
        val lng = currentLng ?: return false
        return lat in -90.0..90.0 && lng in -180.0..180.0 && (lat != 0.0 || lng != 0.0)
    }
}

/**
 * Manifest data santri penumpang bus mudik
 */
data class MudikPassenger(
    val id: String,
    val mudikFleetId: String,
    val studentId: String,
    val studentName: String,
    val studentClass: String,
    val dormRoom: String,
    val guardianPhone: String,
    val titikTurunPilihan: String, // e.g. "Rest Area KM 57 Tol Cikampek"
    val statusPembayaran: MudikPaymentStatus = MudikPaymentStatus.LUNAS,
    val statusBoarding: MudikBoardingStatus = MudikBoardingStatus.BELUM,
    val nomorKursi: String = "",
    val catatanBarangBawaan: String = "1 Koper / Tas Besar"
)
