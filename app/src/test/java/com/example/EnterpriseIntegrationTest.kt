package com.example

import com.example.data.model.GatewayChannel
import com.example.data.model.GatewayTransactionStatus
import com.example.data.model.MudikFleet
import com.example.data.model.PaymentGatewayTransaction
import com.example.service.LiveLocationTracker
import com.example.service.PaymentGatewayService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnterpriseIntegrationTest {

    @Test
    fun mudikFleet_hasValidCoordinates_rejectsNullAndZeroOrigin() {
        val noCoords = MudikFleet(
            id = "flt_1",
            consulateId = "con_1",
            namaArmada = "Bus 01",
            namaSopir = "Sopir 1",
            kontakSopir = "08123",
            titikTurunAkhir = "Jakarta"
        )
        assertFalse(noCoords.hasValidCoordinates())

        val zeroIsland = noCoords.copy(currentLat = 0.0, currentLng = 0.0)
        assertFalse(zeroIsland.hasValidCoordinates())

        val validPondok = noCoords.copy(
            currentLat = LiveLocationTracker.PONDOK_LAT,
            currentLng = LiveLocationTracker.PONDOK_LNG
        )
        assertTrue(validPondok.hasValidCoordinates())
    }

    @Test
    fun liveLocationTracker_haversineDistance_calculatesAccurateKm() {
        // Distance from Pondok (Semarang) to itself must be 0 km
        val samePoint = LiveLocationTracker.calculateDistanceKm(
            lat1 = LiveLocationTracker.PONDOK_LAT,
            lon1 = LiveLocationTracker.PONDOK_LNG
        )
        assertEquals(0.0, samePoint, 0.01)

        // Approximate distance from Timpik Kab. Semarang (-7.3506, 110.5015) to Jakarta (-6.2088, 106.8456) ~ 420-430 km
        val toJakartaKm = LiveLocationTracker.calculateDistanceKm(
            lat1 = -6.2088,
            lon1 = 106.8456
        )
        assertTrue("Expected ~423 km to Jakarta, got $toJakartaKm", toJakartaKm in 400.0..450.0)
    }

    @Test
    fun paymentGatewayTransaction_enumAndModelDefaultsAreValid() {
        val tx = PaymentGatewayTransaction(
            id = "NISWA-123",
            orderId = "NISWA-123",
            invoiceId = "inv_01",
            invoiceNumber = "INV-01",
            studentId = "san_01",
            studentName = "Ahmad",
            grossAmount = 452_000L,
            channel = GatewayChannel.QRIS_CORE,
            status = GatewayTransactionStatus.PENDING
        )
        assertEquals("QRIS Instan Core API", tx.channel.label)
        assertEquals("qris", tx.channel.midtransPaymentType)
        assertEquals("Menunggu Pembayaran", tx.status.label)
        assertTrue(PaymentGatewayService.instance.getEnvironmentLabel().contains("Midtrans"))
    }
}
