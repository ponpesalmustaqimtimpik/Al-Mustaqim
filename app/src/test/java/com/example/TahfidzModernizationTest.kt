package com.example

import com.example.data.local.entity.SantriTahfidzEntity
import com.example.data.local.entity.SetoranHarianEntity
import com.example.data.local.entity.TahfidzCurriculumConstants
import com.example.data.local.entity.UstadzEntity
import com.example.data.local.entity.WaliEntity
import com.example.data.repository.ProjectedGraduationInfo
import com.example.service.AudioPlayerService
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class TahfidzModernizationTest {

    @Test
    fun testCurriculumRubricWeighting_40_30_30() {
        // Kelancaran 80 (40%), Makhraj 90 (30%), Tajwid 70 (30%)
        // Expected: (80 * 0.4) + (90 * 0.3) + (70 * 0.3) = 32 + 27 + 21 = 80.0
        val finalScore = TahfidzCurriculumConstants.calculateFinalScore(
            kelancaran = 80.0,
            makhraj = 90.0,
            tajwid = 70.0
        )
        assertEquals(80.0, finalScore, 0.01)
        assertEquals("LULUS", TahfidzCurriculumConstants.determineGraduationStatus(finalScore))

        // Nilai di bawah 75.0 harus MENGULANG
        val failingScore = TahfidzCurriculumConstants.calculateFinalScore(
            kelancaran = 60.0,
            makhraj = 70.0,
            tajwid = 65.0
        )
        // 24 + 21 + 19.5 = 64.5
        assertEquals(64.5, failingScore, 0.01)
        assertEquals("MENGULANG", TahfidzCurriculumConstants.determineGraduationStatus(failingScore))
    }

    @Test
    fun testCurriculumPaceAndJuzSequence() {
        assertEquals(0.5, TahfidzCurriculumConstants.PACE_SANTRIWAN, 0.001)
        assertEquals(0.75, TahfidzCurriculumConstants.PACE_SANTRIWATI, 0.001)

        assertEquals(listOf(30, 29), TahfidzCurriculumConstants.targetJuzForYear(1))
        assertEquals(listOf(1, 2), TahfidzCurriculumConstants.targetJuzForYear(2))
        assertEquals(listOf(3, 4, 5), TahfidzCurriculumConstants.targetJuzForYear(3))
    }

    @Test
    fun testSaltedHashPinSecurity_noBackdoor() {
        val salt = TahfidzCurriculumConstants.generateSalt()
        assertNotNull(salt)
        assertTrue(salt.length >= 16)

        val realPin = "246810"
        val hashedReal = TahfidzCurriculumConstants.hashPinWithSalt(realPin, salt)

        // Verifikasi PIN benar cocok
        val hashedInputCorrect = TahfidzCurriculumConstants.hashPinWithSalt("246810", salt)
        assertEquals(hashedReal, hashedInputCorrect)

        // Verifikasi percobaan backdoor 135790 ditolak
        val hashedBackdoor = TahfidzCurriculumConstants.hashPinWithSalt("135790", salt)
        assertNotEquals(hashedReal, hashedBackdoor)
    }

    @Test
    fun testUUIDPrimaryKeyFormatAndSyncFields() {
        val santri = SantriTahfidzEntity(
            nis = "2024001",
            nama = "Ahmad",
            pin = "hash",
            salt = "salt"
        )
        // Memastikan ID bukan integer auto-generate melainkan valid UUID
        assertNotNull(UUID.fromString(santri.id))
        assertFalse(santri.isSynced)
        assertTrue(santri.updatedAt > 0L)

        val setoran = SetoranHarianEntity(
            santriId = santri.id,
            ustadzId = "ust_001",
            tanggal = "2026-12-09",
            juz = 30,
            halaman = 1.0,
            surahNama = "An-Naba",
            ayatMulai = 1,
            ayatSelesai = 40,
            skorKelancaran = 85.0,
            skorMakhraj = 80.0,
            skorTajwid = 85.0
        )
        assertNotNull(UUID.fromString(setoran.id))
        assertFalse(setoran.isSynced)
        assertEquals(83.5, setoran.nilaiAkhir, 0.01)
        assertEquals("LULUS", setoran.statusKelulusan)
    }

    @Test
    fun testIstimaHaidhDurationConstant_45Minutes() {
        // Target mutlak: 45 Menit = 2.700.000 ms
        val expectedMs = 45L * 60L * 1000L
        assertEquals(2_700_000L, AudioPlayerService.ISTIMA_HAIDH_TARGET_DURATION_MS)
        assertEquals(expectedMs, AudioPlayerService.ISTIMA_HAIDH_TARGET_DURATION_MS)
    }
}
