package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.entity.TahfidzCurriculumConstants
import com.example.data.local.entity.UstadzEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.security.MessageDigest

/**
 * PIN Tahfidz berhash legacy SHA-256 (satu putaran) harus ter-upgrade transparan ke PBKDF2
 * setelah verifikasi berhasil: repository menghitung ulang hash lewat
 * [TahfidzCurriculumConstants.upgradedPinHashIfLegacy], menyimpannya lewat DAO updatePin, lalu
 * menandai entitas belum-sync agar hash baru ikut tersinkron. Test ini menjalankan langkah yang
 * sama terhadap Room in-memory untuk membuktikan hasil akhirnya.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TahfidzPinUpgradeTest {

    private lateinit var db: AppDatabase

    @Before
    fun createDb() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    @Throws(IOException::class)
    fun closeDb() {
        if (::db.isInitialized) db.close()
    }

    private fun legacySha256PinHash(plainPin: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest("$salt:$plainPin:AlMustaqimSecureTahfidz2026".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    @Test
    fun upgradedPinHashIfLegacy_returnsNullForPbkdf2AndHashForLegacy() {
        val salt = TahfidzCurriculumConstants.generateSalt()
        val pbkdf2Hash = TahfidzCurriculumConstants.hashPinWithSalt("246810", salt)
        assertTrue(TahfidzCurriculumConstants.isPbkdf2PinHash(pbkdf2Hash))
        assertNull(TahfidzCurriculumConstants.upgradedPinHashIfLegacy("246810", salt, pbkdf2Hash))

        val legacyHash = legacySha256PinHash("246810", salt)
        assertFalse(TahfidzCurriculumConstants.isPbkdf2PinHash(legacyHash))
        val upgraded = TahfidzCurriculumConstants.upgradedPinHashIfLegacy("246810", salt, legacyHash)
        assertNotNull(upgraded)
        assertTrue(TahfidzCurriculumConstants.isPbkdf2PinHash(upgraded!!))
        assertTrue(TahfidzCurriculumConstants.verifyPinWithSalt("246810", salt, upgraded))
        assertFalse(TahfidzCurriculumConstants.verifyPinWithSalt("135790", salt, upgraded))
    }

    @Test
    fun legacyUstadzPin_isUpgradedToPbkdf2AndMarkedUnsyncedAfterSuccessfulVerify() = runTest {
        val dao = db.tahfidzDao()
        val salt = TahfidzCurriculumConstants.generateSalt()
        val legacyHash = legacySha256PinHash("246810", salt)
        val ustadz = UstadzEntity(
            nip = "NIP-001",
            nama = "Ustadz Uji",
            username = "ustadz.uji",
            pin = legacyHash,
            salt = salt,
            isSynced = true
        )
        dao.upsertUstadz(ustadz)

        // Langkah yang sama dengan jalur sukses verifyUstadzCredential di TahfidzRepository.
        val stored = dao.getUstadzByUsername("ustadz.uji")!!
        assertTrue(TahfidzCurriculumConstants.verifyPinWithSalt("246810", stored.salt, stored.pin))
        val upgradedHash = TahfidzCurriculumConstants.upgradedPinHashIfLegacy("246810", stored.salt, stored.pin)
        assertNotNull(upgradedHash)
        dao.updateUstadzPin(stored.id, upgradedHash!!, stored.salt)
        dao.markUstadzUnsynced(stored.id)

        val reloaded = dao.getUstadzByUsername("ustadz.uji")!!
        assertTrue(TahfidzCurriculumConstants.isPbkdf2PinHash(reloaded.pin))
        assertEquals(salt, reloaded.salt)
        assertFalse(reloaded.isSynced)
        assertTrue(TahfidzCurriculumConstants.verifyPinWithSalt("246810", reloaded.salt, reloaded.pin))
        assertFalse(TahfidzCurriculumConstants.verifyPinWithSalt("salah1", reloaded.salt, reloaded.pin))
    }
}
