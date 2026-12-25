package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.repository.DapurSantriStore
import com.example.data.repository.PpdbRepository
import com.example.data.repository.SimpRepository
import com.example.util.PasswordHasher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HardeningRegressionTest {

    @Test
    fun passwordHasher_supportsSaltedPbkdf2LegacySha256AndSecureRandomGeneration() {
        val raw = "SandiAman#2026"
        val pbkdf2A = PasswordHasher.hashPbkdf2(raw, iterations = 1_000)
        val pbkdf2B = PasswordHasher.hashPbkdf2(raw, iterations = 1_000)

        assertTrue(PasswordHasher.isPbkdf2Hash(pbkdf2A))
        assertNotEquals("Salt acak harus menghasilkan hash berbeda", pbkdf2A, pbkdf2B)
        assertTrue(PasswordHasher.verifyPassword(raw, pbkdf2A))
        assertFalse(PasswordHasher.verifyPassword("SandiSalah", pbkdf2A))

        val legacySha256 = PasswordHasher.hashSha256Hex(raw)
        assertTrue(PasswordHasher.isSha256Hex(legacySha256))
        assertTrue(PasswordHasher.verifyPassword(raw, legacySha256))
        assertFalse(PasswordHasher.verifyPassword("SandiSalah", legacySha256))

        val currentHash = SimpRepository.hashPassword(raw)
        assertTrue(PasswordHasher.isPbkdf2Hash(currentHash))
        assertTrue(PasswordHasher.verifyPassword(raw, currentHash))
        assertFalse(
            "Nilai tersimpan non-hash tidak boleh pernah terverifikasi sebagai kata sandi",
            PasswordHasher.verifyPassword(raw, raw)
        )

        val generated1 = PasswordHasher.generateSecurePassword(12)
        val generated2 = PasswordHasher.generateSecurePassword(12)
        assertEquals(12, generated1.length)
        assertNotEquals(generated1, generated2)
        assertFalse(generated1.contains("123"))
        assertFalse(generated1.contains("135"))
    }

    @Test
    fun dapurSantriStore_reportsDefaultPasswordStatusAccurately() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("dapur_santri_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        val store = DapurSantriStore(context)
        assertTrue(store.isUsingDefaultPassword())
        assertTrue(store.changeAccessPassword(" ", "DapurKuat2026!").isSuccess)
        assertFalse(store.isUsingDefaultPassword())
        assertTrue(store.verifyAccessPassword("DapurKuat2026!"))
        assertFalse(store.verifyAccessPassword(" "))
    }

    @Test
    fun ppdbSeedApplicants_doNotContainHardcodedLocalUserFilePaths() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("ppdb_storage_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        val repo = PpdbRepository(context)
        val applicants = repo.applicants.value
        assertTrue(applicants.isNotEmpty())
        assertTrue(
            "Seed data PPDB tidak boleh berisi path file hardcoded /data/user/0/...",
            applicants.none { app ->
                listOf(
                    app.kkUri,
                    app.aktaUri,
                    app.photoUri,
                    app.ijazahOrSklUri,
                    app.suratSehatUri,
                    app.sertifikatOrSktmUri
                ).any { it.contains("/data/user/0/") }
            }
        )
    }

    @Test
    fun ppdbRulesFile_explicitlyProtectsTblPpdbAndHardenedConstraints() {
        val rules = java.io.File("../firestore.rules").takeIf { it.exists() }
            ?: java.io.File("firestore.rules")
        assertTrue("firestore.rules harus ditemukan", rules.exists())
        val content = rules.readText()
        assertTrue(content.contains("match /tbl_ppdb/{applicantId}"))
        assertTrue(content.contains("return hasUserDoc() && getUserData().get('isActive', false) == true;"))
        assertTrue(content.contains("isLinkedStudent(request.resource.data.get('studentId', ''))"))
        assertTrue(content.contains("request.resource.data.get('status', '') == 'PENDING'"))
    }
}
