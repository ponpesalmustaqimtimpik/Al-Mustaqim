package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Aturan Kurikulum & Standar Pembobotan Tahfidz MTsT Al-Mustaqim:
 * - Pace Santriwan: 0.5 Halaman/hari
 * - Pace Santriwati: 0.75 Halaman/hari
 * - Pembobotan Rubrik: Kelancaran 40%, Makhraj 30%, Tajwid 30%
 * - Urutan Juz Kurikulum: Tahun 1 (30 & 29), Tahun 2 (1 & 2), Tahun 3 (3, 4, 5)
 */
object TahfidzCurriculumConstants {
    const val PACE_SANTRIWAN = 0.5
    const val PACE_SANTRIWATI = 0.75

    const val BOBOT_KELANCARAN = 0.40
    const val BOBOT_MAKHRAJ = 0.30
    const val BOBOT_TAJWID = 0.30

    const val PASSING_GRADE = 75.0

    val JUZ_TAHUN_1 = listOf(30, 29)
    val JUZ_TAHUN_2 = listOf(1, 2)
    val JUZ_TAHUN_3 = listOf(3, 4, 5)

    fun targetJuzForYear(year: Int): List<Int> = when (year) {
        1 -> JUZ_TAHUN_1
        2 -> JUZ_TAHUN_2
        3 -> JUZ_TAHUN_3
        else -> JUZ_TAHUN_1
    }

    fun calculateFinalScore(kelancaran: Double, makhraj: Double, tajwid: Double): Double {
        val score = (kelancaran * BOBOT_KELANCARAN) + (makhraj * BOBOT_MAKHRAJ) + (tajwid * BOBOT_TAJWID)
        return (score * 100.0).toLong() / 100.0
    }

    fun determineGraduationStatus(finalScore: Double): String {
        return if (finalScore >= PASSING_GRADE) "LULUS" else "MENGULANG"
    }

    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_ITERATIONS = 120_000
    private const val PBKDF2_KEY_LENGTH_BITS = 256
    private const val PBKDF2_PREFIX = "pbkdf2_sha256$"

    fun generateSalt(): String {
        val random = SecureRandom()
        val saltBytes = ByteArray(16)
        random.nextBytes(saltBytes)
        return saltBytes.joinToString("") { String.format(Locale.ROOT, "%02x", it) }
    }

    fun hashPinWithSalt(pin: String, salt: String): String {
        val spec = PBEKeySpec(pin.toCharArray(), salt.toByteArray(Charsets.UTF_8), PBKDF2_ITERATIONS, PBKDF2_KEY_LENGTH_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
            val hashBytes = factory.generateSecret(spec).encoded
            val hex = hashBytes.joinToString("") { String.format(Locale.ROOT, "%02x", it) }
            "$PBKDF2_PREFIX$PBKDF2_ITERATIONS$$hex"
        } finally {
            spec.clearPassword()
        }
    }

    fun verifyPinWithSalt(pin: String, salt: String, storedHash: String): Boolean {
        if (pin.isEmpty() || salt.isEmpty() || storedHash.isEmpty()) return false
        return if (storedHash.startsWith(PBKDF2_PREFIX)) {
            val parts = storedHash.removePrefix(PBKDF2_PREFIX).split("$")
            if (parts.size != 2) return false
            val iterations = parts[0].toIntOrNull() ?: return false
            if (iterations <= 0 || iterations > 500_000) return false
            val expectedHex = parts[1].lowercase(Locale.ROOT)
            val spec = PBEKeySpec(pin.toCharArray(), salt.toByteArray(Charsets.UTF_8), iterations, PBKDF2_KEY_LENGTH_BITS)
            val computedHex = try {
                SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
                    .generateSecret(spec)
                    .encoded
                    .joinToString("") { String.format(Locale.ROOT, "%02x", it) }
            } finally {
                spec.clearPassword()
            }
            MessageDigest.isEqual(
                computedHex.toByteArray(Charsets.UTF_8),
                expectedHex.toByteArray(Charsets.UTF_8)
            )
        } else {
            // Backward compatibility for legacy single-round salted SHA-256 hashes (constant-time check)
            val digest = MessageDigest.getInstance("SHA-256")
            val salted = "$salt:$pin:AlMustaqimSecureTahfidz2026"
            val computedHex = digest.digest(salted.toByteArray(Charsets.UTF_8))
                .joinToString("") { String.format(Locale.ROOT, "%02x", it) }
            MessageDigest.isEqual(
                computedHex.toByteArray(Charsets.UTF_8),
                storedHash.lowercase(Locale.ROOT).toByteArray(Charsets.UTF_8)
            )
        }
    }

    fun isPbkdf2PinHash(storedPinHash: String): Boolean = storedPinHash.startsWith(PBKDF2_PREFIX)

    /**
     * Bila [storedPinHash] masih format legacy (SHA-256 salted satu putaran), kembalikan hash
     * PBKDF2 dari [plainPin] dengan salt yang sama agar penyimpanan dapat langsung di-upgrade
     * setelah verifikasi berhasil; null bila sudah PBKDF2 (tidak perlu upgrade).
     */
    fun upgradedPinHashIfLegacy(plainPin: String, salt: String, storedPinHash: String): String? =
        if (isPbkdf2PinHash(storedPinHash)) null else hashPinWithSalt(plainPin, salt)
}

/**
 * Entitas Santri (tbl_santri)
 * Menggunakan primary key UUID String untuk mencegah tabrakan ID saat sinkronisasi offline-first.
 * Mendukung autentikasi role SANTRI berbasis santri.pin (terenkripsi SHA-256 + Salt).
 */
@Entity(
    tableName = "tbl_santri",
    indices = [
        Index(value = ["nis"], unique = true),
        Index(value = ["nama"]),
        Index(value = ["is_synced"])
    ]
)
data class SantriTahfidzEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String = UUID.randomUUID().toString(),

    @ColumnInfo(name = "nis")
    val nis: String,

    @ColumnInfo(name = "nama")
    val nama: String,

    @ColumnInfo(name = "gender")
    val gender: String = "PUTRA", // "PUTRA" atau "PUTRI"

    @ColumnInfo(name = "kelas")
    val kelas: String = "Kelas 1 MTsT",

    @ColumnInfo(name = "halaqah")
    val halaqah: String = "Halaqah Utama",

    @ColumnInfo(name = "target_juz")
    val targetJuz: Int = 30,

    @ColumnInfo(name = "total_halaman")
    val totalHalaman: Double = 0.0,

    @ColumnInfo(name = "pin")
    val pin: String, // SHA-256 Salted Hash

    @ColumnInfo(name = "salt")
    val salt: String = TahfidzCurriculumConstants.generateSalt(),

    @ColumnInfo(name = "tahun_kurikulum")
    val tahunKurikulum: Int = 1, // 1 (Juz 30 & 29), 2 (Juz 1 & 2), 3 (Juz 3, 4, 5)

    @ColumnInfo(name = "pace_harian")
    val paceHarian: Double = if (gender.equals("PUTRI", ignoreCase = true)) {
        TahfidzCurriculumConstants.PACE_SANTRIWATI
    } else {
        TahfidzCurriculumConstants.PACE_SANTRIWAN
    },

    @ColumnInfo(name = "is_synced")
    val isSynced: Boolean = false,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Entitas Ustadz / Musyrif Tahfidz (tbl_ustadz)
 * Verifikasi PIN dinamis tersendiri tanpa master backdoor PIN hardcoded.
 */
@Entity(
    tableName = "tbl_ustadz",
    indices = [
        Index(value = ["username"], unique = true),
        Index(value = ["nip"], unique = true),
        Index(value = ["is_synced"])
    ]
)
data class UstadzEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String = UUID.randomUUID().toString(),

    @ColumnInfo(name = "nip")
    val nip: String,

    @ColumnInfo(name = "nama")
    val nama: String,

    @ColumnInfo(name = "username")
    val username: String,

    @ColumnInfo(name = "pin")
    val pin: String, // Dynamic SHA-256 Salted Hash (bukan hardcoded 135790)

    @ColumnInfo(name = "salt")
    val salt: String = TahfidzCurriculumConstants.generateSalt(),

    @ColumnInfo(name = "halaqah_binaan")
    val halaqahBinaan: String = "Halaqah Tahfidz",

    @ColumnInfo(name = "no_hp")
    val noHp: String = "",

    @ColumnInfo(name = "is_active")
    val isActive: Boolean = true,

    @ColumnInfo(name = "is_synced")
    val isSynced: Boolean = false,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Entitas Wali Santri (tbl_wali)
 * Terhubung langsung ke santri_id via UUID String.
 * Memvalidasi autentikasi berdasarkan wali.pin yang dinamis.
 */
@Entity(
    tableName = "tbl_wali",
    indices = [
        Index(value = ["santri_id"]),
        Index(value = ["no_hp"]),
        Index(value = ["is_synced"])
    ]
)
data class WaliEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String = UUID.randomUUID().toString(),

    @ColumnInfo(name = "santri_id")
    val santriId: String,

    @ColumnInfo(name = "nama_wali")
    val namaWali: String,

    @ColumnInfo(name = "no_hp")
    val noHp: String,

    @ColumnInfo(name = "pin")
    val pin: String, // Dynamic SHA-256 Salted Hash

    @ColumnInfo(name = "salt")
    val salt: String = TahfidzCurriculumConstants.generateSalt(),

    @ColumnInfo(name = "hubungan")
    val hubungan: String = "Orang Tua",

    @ColumnInfo(name = "is_synced")
    val isSynced: Boolean = false,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Entitas Setoran Harian Tahfidz (tbl_setoran_harian)
 * Menyimpan riwayat setoran hafalan dengan bobot rubrik:
 * - Kelancaran (40%)
 * - Makhraj (30%)
 * - Tajwid (30%)
 * Primary Key UUID String & Pelacakan Sinkronisasi Offline-First (isSynced, updatedAt).
 */
@Entity(
    tableName = "tbl_setoran_harian",
    indices = [
        Index(value = ["santri_id"]),
        Index(value = ["ustadz_id"]),
        Index(value = ["tanggal"]),
        Index(value = ["is_synced"])
    ]
)
data class SetoranHarianEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String = UUID.randomUUID().toString(),

    @ColumnInfo(name = "santri_id")
    val santriId: String,

    @ColumnInfo(name = "ustadz_id")
    val ustadzId: String,

    @ColumnInfo(name = "tanggal")
    val tanggal: String, // Format: YYYY-MM-DD

    @ColumnInfo(name = "juz")
    val juz: Int,

    @ColumnInfo(name = "halaman")
    val halaman: Double,

    @ColumnInfo(name = "surah_nama")
    val surahNama: String,

    @ColumnInfo(name = "ayat_mulai")
    val ayatMulai: Int,

    @ColumnInfo(name = "ayat_selesai")
    val ayatSelesai: Int,

    @ColumnInfo(name = "skor_kelancaran")
    val skorKelancaran: Double, // 0 - 100 (Bobot 40%)

    @ColumnInfo(name = "skor_makhraj")
    val skorMakhraj: Double, // 0 - 100 (Bobot 30%)

    @ColumnInfo(name = "skor_tajwid")
    val skorTajwid: Double, // 0 - 100 (Bobot 30%)

    @ColumnInfo(name = "nilai_akhir")
    val nilaiAkhir: Double = TahfidzCurriculumConstants.calculateFinalScore(
        kelancaran = skorKelancaran,
        makhraj = skorMakhraj,
        tajwid = skorTajwid
    ),

    @ColumnInfo(name = "status_kelulusan")
    val statusKelulusan: String = TahfidzCurriculumConstants.determineGraduationStatus(nilaiAkhir),

    @ColumnInfo(name = "catatan")
    val catatan: String = "",

    @ColumnInfo(name = "is_synced")
    val isSynced: Boolean = false,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Entitas Diskusi Privat (tbl_diskusi_privat)
 * Komunikasi santri/wali dengan Ustadz halaqah terkait evaluasi setoran dan muroja'ah.
 */
@Entity(
    tableName = "tbl_diskusi_privat",
    indices = [
        Index(value = ["santri_id"]),
        Index(value = ["ustadz_id"]),
        Index(value = ["is_synced"])
    ]
)
data class DiskusiPrivatEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String = UUID.randomUUID().toString(),

    @ColumnInfo(name = "santri_id")
    val santriId: String,

    @ColumnInfo(name = "ustadz_id")
    val ustadzId: String,

    @ColumnInfo(name = "pengirim_role")
    val pengirimRole: String, // "USTADZ", "WALI", "SANTRI"

    @ColumnInfo(name = "pengirim_nama")
    val pengirimNama: String,

    @ColumnInfo(name = "pesan")
    val pesan: String,

    @ColumnInfo(name = "is_synced")
    val isSynced: Boolean = false,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis()
)
