package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.CanteenMenuItem
import com.example.data.model.CanteenOrderItem
import com.example.data.model.Gender
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.PocketMoneyType
import com.example.data.model.Student
import com.example.data.model.StudentRfidCard
import com.example.data.model.TapTransactionResult
import com.example.data.repository.SimpRepository
import com.example.service.RfidCanteenTerminalService
import com.example.service.RfidLowBalanceAlertService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
class RfidLowBalanceAlertServiceTest {

    private lateinit var alertService: RfidLowBalanceAlertService
    private lateinit var sampleStudent: Student
    private lateinit var sampleCard: StudentRfidCard

    @Before
    fun setUp() {
        alertService = RfidLowBalanceAlertService()
        alertService.clearAlertEvent()

        sampleStudent = Student(
            id = "san_001",
            nis = "2024.01.001",
            nisn = "001",
            fullName = "Farhan Al-Habsyi",
            nickName = "Farhan",
            gender = Gender.PUTRA,
            birthPlaceDate = "Semarang, 10 Mei 2010",
            address = "Semarang",
            className = "Kelas 1 Ula",
            roomName = "Kamar Al-Fatih 01",
            halaqahGroup = "Halaqah Ula",
            guardianId = "grd_01",
            guardianName = "Bpk. Bambang Santoso",
            guardianPhone = "081298765432",
            guardianRelation = "Ayah Kandung",
            entryYear = "2024"
        )

        sampleCard = StudentRfidCard(
            cardId = "RFID-TEST-01",
            studentId = sampleStudent.id,
            studentName = sampleStudent.fullName,
            studentNis = sampleStudent.nis,
            rfidUid = "A1:B2:C3:D4",
            dailySpendingLimit = 25_000L,
            singleTransactionLimit = 15_000L,
            minimumBalanceThreshold = 15_000L,
            notifyOnLowBalance = true
        )
    }

    @Test
    fun evaluateAndNotify_whenBalanceAboveThreshold_returnsFalse() {
        val currentBalance = 20_000L // Di atas 15.000L
        val triggered = alertService.evaluateAndNotify(null, sampleStudent, sampleCard, currentBalance)

        assertFalse("Alert should not trigger when balance > threshold", triggered)
        assertNull(alertService.lastAlertEvent.value)
    }

    @Test
    fun evaluateAndNotify_whenBalanceAtOrBelowThreshold_returnsTrueAndUpdatesState() {
        val currentBalance = 12_000L // Di bawah 15.000L
        val triggered = alertService.evaluateAndNotify(null, sampleStudent, sampleCard, currentBalance)

        assertTrue("Alert should trigger when balance <= threshold", triggered)
        val event = alertService.lastAlertEvent.value
        assertNotNull(event)
        assertEquals(sampleStudent.id, event?.studentId)
        assertEquals(12_000L, event?.currentBalance)
        assertEquals(15_000L, event?.threshold)
    }

    @Test
    fun evaluateAndNotify_whenNotifyDisabled_returnsFalse() {
        val disabledCard = sampleCard.copy(notifyOnLowBalance = false)
        val currentBalance = 5_000L

        val triggered = alertService.evaluateAndNotify(null, sampleStudent, disabledCard, currentBalance)

        assertFalse("Alert should not trigger when notifyOnLowBalance is false", triggered)
        assertNull(alertService.lastAlertEvent.value)
    }

    @Test
    fun evaluateAndNotify_debouncePreventsDuplicateAlertForSameBalance() {
        val balance = 10_000L

        // Panggilan pertama
        val firstTrigger = alertService.evaluateAndNotify(null, sampleStudent, sampleCard, balance)
        assertTrue(firstTrigger)

        // Panggilan kedua dengan nominal saldo yang persis sama
        val duplicateTrigger = alertService.evaluateAndNotify(null, sampleStudent, sampleCard, balance)
        assertFalse("Duplicate alert should be debounced for the exact same balance", duplicateTrigger)

        // Panggilan ketiga dengan saldo yang berkurang lebih jauh
        val lowerBalance = 7_000L
        val newTrigger = alertService.evaluateAndNotify(null, sampleStudent, sampleCard, lowerBalance)
        assertTrue("New alert should trigger when balance drops further", newTrigger)
        assertEquals(7_000L, alertService.lastAlertEvent.value?.currentBalance)
    }

    @Test
    fun canteenTerminalTap_triggersLowBalanceAlert_whenBalanceDropsBelowThreshold() {
        val repository = SimpRepository()
        val terminalService = RfidCanteenTerminalService(repository)

        // Berikan saldo awal 200.000L agar cukup belanja 12.000L tapi berada di bawah threshold 250.000L
        repository.topUpPocketMoneyViaDana("san_001", 200_000L, "Wali Santri")

        // Pastikan kartu san_001 memiliki threshold 250.000 agar saldo berikutnya memicu alert
        repository.updateRfidDailyLimit(
            studentId = "san_001",
            dailyLimit = 50_000L,
            singleLimit = 50_000L,
            allowCanteen = true,
            allowCooperative = true,
            allowLaundry = true,
            notifyGuardian = true,
            minimumBalanceThreshold = 250_000L, // Threshold tinggi untuk verifikasi pemotongan memicu alert
            notifyOnLowBalance = true
        )

        val items = listOf(
            CanteenOrderItem(CanteenMenuItem("menu_01", "Nasi Uduk Komplit", 12_000L, "Makanan"), 1)
        )

        val result = terminalService.processCardTapByStudentId(
            studentId = "san_001",
            amount = 12_000L,
            orderedItems = items,
            cashierName = "Kasir Kantin Test",
            context = null
        )

        assertTrue(result is TapTransactionResult.Success)
        val success = result as TapTransactionResult.Success
        assertTrue("isLowBalanceAlertTriggered should be true when balance <= threshold", success.isLowBalanceAlertTriggered)
    }
}
