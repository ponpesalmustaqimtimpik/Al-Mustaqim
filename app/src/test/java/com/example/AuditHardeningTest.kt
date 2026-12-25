package com.example

import com.example.data.local.entity.TahfidzCurriculumConstants
import com.example.data.model.GatewayChannel
import com.example.data.model.GatewayTransactionStatus
import com.example.data.model.Invoice
import com.example.data.model.InvoiceStatus
import com.example.service.PaymentGatewayService
import com.example.util.BackupManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.security.MessageDigest
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AuditHardeningTest {

    @Test
    fun tahfidzPinHashing_usesSaltedPbkdf2AndVerifiesConstantTime() {
        val salt = TahfidzCurriculumConstants.generateSalt()
        val hash1 = TahfidzCurriculumConstants.hashPinWithSalt("246810", salt)
        val hash2 = TahfidzCurriculumConstants.hashPinWithSalt("246810", salt)

        assertTrue("PBKDF2 prefix must be present", hash1.startsWith("pbkdf2_sha256$"))
        assertEquals(hash1, hash2)
        assertTrue(TahfidzCurriculumConstants.verifyPinWithSalt("246810", salt, hash1))
        assertFalse(TahfidzCurriculumConstants.verifyPinWithSalt("135790", salt, hash1))
        assertFalse(TahfidzCurriculumConstants.verifyPinWithSalt("246810", salt, ""))
    }

    @Test
    fun tahfidzPinVerify_supportsLegacySaltedSha256() {
        val salt = "legacySalt123"
        val pin = "654321"
        val md = MessageDigest.getInstance("SHA-256")
        val legacyHex = md.digest("$salt:$pin:AlMustaqimSecureTahfidz2026".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(Locale.ROOT, it) }

        assertTrue(TahfidzCurriculumConstants.verifyPinWithSalt(pin, salt, legacyHex))
        assertFalse(TahfidzCurriculumConstants.verifyPinWithSalt("000000", salt, legacyHex))
    }

    @Test
    fun paymentGateway_mapMidtransStatus_handlesCaptureFraudStatus() {
        val service = PaymentGatewayService.instance
        assertEquals(
            GatewayTransactionStatus.SETTLEMENT,
            service.mapMidtransStatus("capture", "accept")
        )
        assertEquals(
            GatewayTransactionStatus.PENDING,
            service.mapMidtransStatus("capture", "challenge")
        )
        assertEquals(
            GatewayTransactionStatus.CANCEL,
            service.mapMidtransStatus("capture", "deny")
        )
        assertEquals(
            GatewayTransactionStatus.SETTLEMENT,
            service.mapMidtransStatus("settlement", null)
        )
    }

    @Test
    fun paymentGateway_buildCheckoutRequest_generatesUniqueOrderIds() {
        val service = PaymentGatewayService.instance
        val invoice = Invoice(
            id = "inv_01",
            invoiceNumber = "INV/SPP/2026/001",
            studentId = "st_01",
            studentName = "Santri Uji",
            guardianName = "Wali Uji",
            title = "Syahriah",
            category = "Syahriah",
            amount = 350_000L,
            paidAmount = 0L,
            dueDate = "10 Mei 2026",
            status = InvoiceStatus.BELUM_LUNAS,
            createdAt = "01 Mei 2026"
        )

        val (orderId1, _) = service.buildCheckoutRequest(invoice, "081234567890", GatewayChannel.SNAP_ALL)
        val (orderId2, _) = service.buildCheckoutRequest(invoice, "081234567890", GatewayChannel.SNAP_ALL)
        assertNotEquals(orderId1, orderId2)
    }

    @Test
    fun backupManager_rejectsPathTraversalOnExport() {
        val context = RuntimeEnvironment.getApplication()
        val manager = BackupManager(context)
        val result1 = runCatching { manager.exportBackupJson("{}", "../shared_prefs/secret.xml") }
        assertTrue(result1.isFailure)
        val result2 = runCatching { manager.exportBackupJson("{}", "sub/backup.json") }
        assertTrue(result2.isFailure)
    }
}
