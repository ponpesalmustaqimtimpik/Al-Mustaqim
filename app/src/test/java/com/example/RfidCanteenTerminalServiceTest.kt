package com.example

import com.example.data.model.CanteenMenuItem
import com.example.data.model.CanteenOrderItem
import com.example.data.model.RejectCode
import com.example.data.model.TapTransactionResult
import com.example.data.repository.SimpRepository
import com.example.service.RfidCanteenTerminalService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RfidCanteenTerminalServiceTest {

    private lateinit var repository: SimpRepository
    private lateinit var terminalService: RfidCanteenTerminalService

    @Before
    fun setUp() {
        repository = SimpRepository()
        val todayIso = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        repository.updateRfidCard(
            com.example.data.model.StudentRfidCard(
                cardId = "RFID-2026-0001",
                studentId = "san_001",
                studentName = "Farhan Al-Habsyi",
                studentNis = "2024.01.001",
                dailySpendingLimit = 25000L,
                singleTransactionLimit = 20000L,
                todaySpentAmount = 8500L,
                lastSpentDate = todayIso
            )
        )
        repository.topUpPocketMoneyViaDana("san_001", 300000L, "Wali Santri")
        terminalService = RfidCanteenTerminalService(repository)
    }

    @Test
    fun rfidUid_newCardsGetRandomWellFormedAndDistinctUids() {
        fun sampleStudent(id: String, nis: String, name: String) = com.example.data.model.Student(
            id = id,
            nis = nis,
            nisn = "",
            fullName = name,
            nickName = name.substringBefore(" "),
            gender = com.example.data.model.Gender.PUTRA,
            birthPlaceDate = "2010-01-01",
            address = "Timpik",
            className = "Kelas 1 Ula",
            roomName = "Kamar Asrama",
            halaqahGroup = "Halaqah Tahfidz",
            guardianId = "grd_$id",
            guardianName = "Wali $name",
            guardianPhone = "081200000000",
            guardianRelation = "Ayah",
            entryYear = "2024"
        )

        val first = repository.ensureRfidCardForStudent(sampleStudent("san_uid_1", "2024.09.001", "Santri Satu"))
        val second = repository.ensureRfidCardForStudent(sampleStudent("san_uid_2", "2024.09.002", "Santri Dua"))

        val uidRegex = Regex("^[0-9A-F]{2}(:[0-9A-F]{2}){3}$")
        assertTrue("UID pertama tidak berformat fisik: ${first.rfidUid}", uidRegex.matches(first.rfidUid))
        assertTrue("UID kedua tidak berformat fisik: ${second.rfidUid}", uidRegex.matches(second.rfidUid))
        assertTrue(
            "UID kartu baru tidak boleh sama/deterministik: ${first.rfidUid} vs ${second.rfidUid}",
            first.rfidUid != second.rfidUid
        )
    }

    @Test
    fun rfidPin_resetStoresPbkdf2HashAndVerifyAcceptsOnlyCorrectPin() {
        repository.resetRfidPin("san_001", "7890")

        val card = repository.rfidCards.value["san_001"]
        assertNotNull(card)
        card!!
        assertTrue("PIN tersimpan harus PBKDF2: ${card.pinHash}", card.pinHash.startsWith("pbkdf2_sha256$"))
        assertEquals(4, card.pinLength)
        assertTrue(repository.pocketMoneyRepository.verifyRfidPinAndUpgrade("san_001", "7890"))
        assertFalse(repository.pocketMoneyRepository.verifyRfidPinAndUpgrade("san_001", "0000"))

        // PIN tidak valid (bukan 4 digit angka) ditolak dan hash lama tetap berlaku.
        repository.resetRfidPin("san_001", "12ab")
        assertTrue(repository.pocketMoneyRepository.verifyRfidPinAndUpgrade("san_001", "7890"))
    }

    @Test
    fun rfidPin_legacyPlaintextUpgradesToPbkdf2OnSuccessfulVerify() {
        // Kartu legacy dengan PIN plaintext tersimpan (data lama sebelum hashing diaktifkan).
        repository.updateRfidCard(
            com.example.data.model.StudentRfidCard(
                cardId = "RFID-2026-0001",
                studentId = "san_001",
                studentName = "Farhan Al-Habsyi",
                studentNis = "2024.01.001",
                pinHash = "4321",
                pinLength = 0
            )
        )

        assertTrue(repository.pocketMoneyRepository.verifyRfidPinAndUpgrade("san_001", "4321"))

        val upgraded = repository.rfidCards.value["san_001"]
        assertNotNull(upgraded)
        upgraded!!
        assertTrue("plaintext harus ter-upgrade ke PBKDF2: ${upgraded.pinHash}", upgraded.pinHash.startsWith("pbkdf2_sha256$"))
        assertEquals(4, upgraded.pinLength)
        assertFalse(repository.pocketMoneyRepository.verifyRfidPinAndUpgrade("san_001", "9999"))
    }

    @Test
    fun parseNfcTagUid_convertsByteArrayToStandardHexFormat() {
        val rawBytes = byteArrayOf(0x53.toByte(), 0xA2.toByte(), 0x89.toByte(), 0x1B.toByte())
        val uid = terminalService.parseNfcTagUid(rawBytes)
        assertEquals("53:A2:89:1B", uid)
    }

    @Test
    fun processCardTap_successfulTransaction_deductsBalanceAndUpdatesDailySpent() {
        // Farhan has balance >= 200.000, daily limit 25.000, today spent 8.500 -> remaining limit 16.500
        val items = listOf(
            CanteenOrderItem(CanteenMenuItem("m1", "Nasi Soto Ayam", 12000L, "Makanan"), 1)
        )

        val result = terminalService.processCardTapByStudentId("san_001", 12000L, items, "Kasir Kantin")

        assertTrue("Expected TapTransactionResult.Success", result is TapTransactionResult.Success)
        val success = result as TapTransactionResult.Success
        assertEquals("san_001", success.studentId)
        assertEquals(12000L, success.amount)
        assertEquals(20500L, success.todaySpentAmount) // 8500 + 12000
        assertEquals(4500L, success.remainingDailyLimit) // 25000 - 20500
        assertTrue(success.isNotificationSentToGuardian)
    }

    @Test
    fun processCardTap_rejectedWhenBlocked() {
        // Block Farhan's card
        repository.toggleRfidCardBlock("san_001", true)

        val items = listOf(CanteenOrderItem(CanteenMenuItem("m1", "Es Teh", 3000L, "Minuman"), 1))
        val result = terminalService.processCardTapByStudentId("san_001", 3000L, items, "Kasir Kantin")

        assertTrue("Expected TapTransactionResult.Rejected", result is TapTransactionResult.Rejected)
        val rejected = result as TapTransactionResult.Rejected
        assertEquals(RejectCode.CARD_BLOCKED, rejected.rejectCode)
    }

    @Test
    fun processCardTap_rejectedWhenDailyLimitExceeded() {
        // Farhan daily limit 25.000, already spent 8.500 -> remaining limit 16.500
        // Attempting to buy 20.000 should exceed remaining daily limit
        val items = listOf(CanteenOrderItem(CanteenMenuItem("m1", "Menu Jumbo", 20000L, "Makanan"), 1))
        val result = terminalService.processCardTapByStudentId("san_001", 20000L, items, "Kasir Kantin")

        assertTrue("Expected TapTransactionResult.Rejected", result is TapTransactionResult.Rejected)
        val rejected = result as TapTransactionResult.Rejected
        assertEquals(RejectCode.DAILY_LIMIT_EXCEEDED, rejected.rejectCode)
    }

    @Test
    fun processCardTap_rejectedWhenCanteenDisallowedByParent() {
        // Zaki (san_002) has canteen allowed, but laundry disallowed. Let's disallow canteen for Farhan.
        repository.updateRfidDailyLimit(
            studentId = "san_001",
            dailyLimit = 25000L,
            singleLimit = 20000L,
            allowCanteen = false, // Disallow canteen
            allowCooperative = true,
            allowLaundry = true,
            notifyGuardian = true
        )

        val items = listOf(CanteenOrderItem(CanteenMenuItem("m1", "Es Teh", 3000L, "Minuman"), 1))
        val result = terminalService.processCardTapByStudentId("san_001", 3000L, items, "Kasir Kantin")

        assertTrue("Expected TapTransactionResult.Rejected", result is TapTransactionResult.Rejected)
        val rejected = result as TapTransactionResult.Rejected
        assertEquals(RejectCode.CANTEEN_DISALLOWED_BY_PARENT, rejected.rejectCode)
    }

    @Test
    fun processCardTap_debouncesImmediateDuplicateTap() {
        val items = listOf(CanteenOrderItem(CanteenMenuItem("m1", "Air Mineral", 3000L, "Minuman"), 1))
        val initialBalance = repository.getStudentBalance("san_001")

        val firstResult = terminalService.processCardTapByStudentId("san_001", 3000L, items, "Kasir Kantin")
        assertTrue("First tap should succeed", firstResult is TapTransactionResult.Success)

        val secondResult = terminalService.processCardTapByStudentId("san_001", 3000L, items, "Kasir Kantin")
        assertTrue("Immediate duplicate tap should be debounced/rejected", secondResult is TapTransactionResult.Rejected)
        val rejected = secondResult as TapTransactionResult.Rejected
        assertEquals(RejectCode.SINGLE_TRANSACTION_LIMIT_EXCEEDED, rejected.rejectCode)
        assertEquals("Balance must only be deducted once", initialBalance - 3000L, repository.getStudentBalance("san_001"))
    }

    @Test
    fun deductWeekly2rbForStudent_concurrentCallsDeductOnlyOnce() {
        repository.addStudent(
            com.example.data.model.Student(
                id = "san_001",
                nis = "2024.01.001",
                nisn = "0099112233",
                fullName = "Farhan Al-Habsyi",
                nickName = "Farhan",
                gender = com.example.data.model.Gender.PUTRA,
                birthPlaceDate = "Semarang, 01 Jan 2011",
                address = "Semarang",
                className = "Kelas 1 Ula",
                roomName = "Kamar 1",
                halaqahGroup = "Halaqah 1",
                guardianId = "grd_001",
                guardianName = "Wali Farhan",
                guardianPhone = "081234567890",
                guardianRelation = "Ayah",
                entryYear = "2024"
            )
        )
        val cycleKey = "MMS-TEST-CONCURRENT-2026"
        val initialBalance = repository.getStudentBalance("san_001")
        val pool = java.util.concurrent.Executors.newFixedThreadPool(4)
        val startLatch = java.util.concurrent.CountDownLatch(1)
        val doneLatch = java.util.concurrent.CountDownLatch(4)
        val successCount = java.util.concurrent.atomic.AtomicInteger(0)

        repeat(4) {
            pool.submit {
                try {
                    startLatch.await()
                    val tx = repository.deductWeekly2rbForStudent(
                        studentId = "san_001",
                        recordedBy = "Test Concurrent",
                        cycleKey = cycleKey,
                        isManual = true
                    )
                    if (tx != null) successCount.incrementAndGet()
                } finally {
                    doneLatch.countDown()
                }
            }
        }
        startLatch.countDown()
        doneLatch.await()
        pool.shutdown()

        assertEquals("Only 1 deduction should succeed per cycle", 1, successCount.get())
        assertEquals(initialBalance - 2000L, repository.getStudentBalance("san_001"))
    }
}
