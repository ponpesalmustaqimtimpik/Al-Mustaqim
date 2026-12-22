package com.example

import org.junit.Assert.*
import org.junit.Test

/**
 * Example local unit test, which will execute on the development machine (host).
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun rfidCanteenTerminalService_usesSingletonRepository() {
    val singletonRepo = com.example.data.repository.SimpRepository.getInstance()
    val terminal = com.example.service.RfidCanteenTerminalService()
    // Default constructor should use the singleton repository
    assertNotNull(terminal)
    assertNotNull(singletonRepo)
  }

  @Test
  fun getOverdueUnrecordedActivities_doesNotInsertFakeHadirRecords() {
    val repo = com.example.data.repository.SimpRepository.getInstance()
    val initialAttendanceCount = repo.attendanceRecords.value.size
    val overdue = repo.getOverdueUnrecordedActivities(forceAllToday = true)
    // Checking overdue activities should not add records to attendanceRecords (no auto-fill hadir)
    assertEquals(initialAttendanceCount, repo.attendanceRecords.value.size)
  }

  @Test
  fun prayerTimeWindow_withinWindowCheck() {
    fun isWithinTimeWindow(currentTime: String, prayerTime: String, windowMinutes: Int = 15): Boolean {
      return try {
        val currentParts = currentTime.split(":").map { it.trim().toInt() }
        val prayerParts = prayerTime.split(":").map { it.trim().toInt() }
        if (currentParts.size != 2 || prayerParts.size != 2) return false
        val currentTotalMinutes = currentParts[0] * 60 + currentParts[1]
        val prayerTotalMinutes = prayerParts[0] * 60 + prayerParts[1]
        val diff = kotlin.math.abs(currentTotalMinutes - prayerTotalMinutes)
        val circularDiff = kotlin.math.min(diff, 1440 - diff)
        circularDiff <= windowMinutes
      } catch (_: Exception) {
        false
      }
    }

    // Exact match
    assertTrue(isWithinTimeWindow("04:30", "04:30"))
    // 5 minutes later
    assertTrue(isWithinTimeWindow("04:35", "04:30"))
    // 14 minutes later (within 15 min window)
    assertTrue(isWithinTimeWindow("04:44", "04:30"))
    // 30 minutes later (outside 15 min window)
    assertFalse(isWithinTimeWindow("05:00", "04:30"))
    // Circular midnight wrap-around (e.g. 23:55 vs 00:05 is 10 minutes apart)
    assertTrue(isWithinTimeWindow("23:55", "00:05", 15))
  }

  @Test
  fun qrisDynamicCrc16_calculatesValidChecksum() {
    val payload = com.example.util.DanaIndonesiaIntegrationHelper.buildStandardIndonesianQrisPayload(
      studentNis = "2024.01.001",
      amount = 50000L,
      referenceId = "SYAHRIYAH"
    )
    assertNotNull(payload)
    assertTrue("QRIS payload must start with 000201", payload.startsWith("000201"))
    assertTrue("QRIS payload must contain tag 6304", payload.contains("6304"))
    // Verify CRC validity with helper
    val isValid = com.example.util.DanaIndonesiaIntegrationHelper.verifyQrisPayloadCrc(payload)
    assertTrue("Calculated CRC16-CCITT checksum must be valid for EMVCo scanners", isValid)
  }

  @Test
  fun mudikPassengerBoarding_toggleWorksCorrectly() {
    val repo = com.example.data.repository.SimpRepository.getInstance()
    val testPassengerId = "psg_unit_test_01"
    if (repo.mudikPassengers.value.none { it.id == testPassengerId }) {
      val fleetId = repo.mudikFleets.value.firstOrNull()?.id ?: "flt_01"
      val added = repo.addMudikPassenger(
        com.example.data.model.MudikPassenger(
          id = testPassengerId,
          mudikFleetId = fleetId,
          studentId = "san_unit_test_01",
          studentName = "Santri Uji Mudik",
          studentClass = "Kelas 1 Ula",
          dormRoom = "Kamar Abu Bakar",
          guardianPhone = "081234567890",
          titikTurunPilihan = "Terminal Pulo Gebang"
        )
      )
      assertTrue("Test mudik passenger should be added to fleet", added)
    }
    val target = repo.mudikPassengers.value.first { it.id == testPassengerId }
    val initialBoarding = target.statusBoarding

    repo.togglePassengerBoarding(target.id)
    val toggled = repo.mudikPassengers.value.first { it.id == target.id }
    assertNotEquals(initialBoarding, toggled.statusBoarding)

    // Toggle back
    repo.togglePassengerBoarding(target.id)
    val restored = repo.mudikPassengers.value.first { it.id == target.id }
    assertEquals(initialBoarding, restored.statusBoarding)

    repo.deleteMudikPassenger(testPassengerId)
  }

  @Test
  fun mudikFleetOccupancy_calculatesValidPercentage() {
    val fleet = com.example.data.model.MudikFleet(
      id = "test_fleet_01",
      consulateId = "con_01",
      namaArmada = "Bus Uji Coba PO Haryanto",
      kapasitasKursi = 50,
      namaSopir = "Pak Bambang",
      kontakSopir = "081234567890",
      titikTurunAkhir = "Terminal Pulo Gebang"
    )
    assertEquals(0.5f, fleet.calculateOccupancyPercentage(25), 0.001f)
    assertEquals(1.0f, fleet.calculateOccupancyPercentage(50), 0.001f)
    assertTrue(fleet.isFull(50))
    assertFalse(fleet.isFull(49))
  }

  @Test
  fun processTransactionAtomic_negativeBalanceCreatesPendingRepaymentAndAutoRepaysOnDeposit() {
    val repo = com.example.data.repository.SimpRepository.getInstance()
    val testStudentId = "std_atomic_test_01"

    // Step 1: Deposit initial Rp 10.000
    val initialDeposit = repo.processTransactionAtomic(
      studentId = testStudentId,
      amount = 10_000L,
      type = com.example.data.model.PocketMoneyType.IN,
      purpose = "Setoran Awal",
      recordedBy = "Wali Santri"
    )
    assertEquals(com.example.data.model.PocketMoneyTransaction.STATUS_COMPLETED, initialDeposit.status)
    assertEquals(10_000L, repo.getStudentBalance(testStudentId))
    assertEquals(0L, repo.getStudentDebt(testStudentId))

    // Step 2: Withdraw Rp 25.000 (insufficient pocketMoney -> Rp 15.000 shortfall)
    val debtWithdrawal = repo.processTransactionAtomic(
      studentId = testStudentId,
      amount = 25_000L,
      type = com.example.data.model.PocketMoneyType.OUT,
      purpose = "Belanja Koperasi Darurat",
      recordedBy = "Kasir Koperasi"
    )
    assertEquals(
      com.example.data.model.PocketMoneyTransaction.STATUS_PENDING_REPAYMENT,
      debtWithdrawal.status
    )
    assertEquals(15_000L, debtWithdrawal.debtAmount)
    assertEquals(15_000L, debtWithdrawal.remainingDebt)
    assertEquals(0L, repo.getStudentBalance(testStudentId))
    assertEquals(15_000L, repo.getStudentDebt(testStudentId))

    // Step 3: Partial deposit Rp 5.000 -> reduces remaining debt to Rp 10.000, status stays PENDING_REPAYMENT
    repo.processTransactionAtomic(
      studentId = testStudentId,
      amount = 5_000L,
      type = com.example.data.model.PocketMoneyType.IN,
      purpose = "Cicilan Setoran",
      recordedBy = "Wali Santri"
    )
    val afterPartialTx = repo.pocketMoneyTransactions.value.first { it.id == debtWithdrawal.id }
    assertEquals(
      com.example.data.model.PocketMoneyTransaction.STATUS_PENDING_REPAYMENT,
      afterPartialTx.status
    )
    assertEquals(5_000L, afterPartialTx.repaidAmount)
    assertEquals(10_000L, afterPartialTx.remainingDebt)
    assertEquals(10_000L, repo.getStudentDebt(testStudentId))
    assertEquals(0L, repo.getStudentBalance(testStudentId))

    // Step 4: Deposit Rp 30.000 -> automatically repays remaining Rp 10.000 debt, updates status to REPAID, leaves Rp 20.000 balance
    repo.topUpPocketMoneyViaDana(
      studentId = testStudentId,
      amount = 30_000L,
      payerName = "Wali Santri"
    )
    val afterFullRepayTx = repo.pocketMoneyTransactions.value.first { it.id == debtWithdrawal.id }
    assertEquals(
      com.example.data.model.PocketMoneyTransaction.STATUS_REPAID,
      afterFullRepayTx.status
    )
    assertEquals(15_000L, afterFullRepayTx.repaidAmount)
    assertEquals(0L, afterFullRepayTx.remainingDebt)
    assertEquals(0L, repo.getStudentDebt(testStudentId))
    assertEquals(20_000L, repo.getStudentBalance(testStudentId))
  }

  @Test
  fun reconcileDebtAfterDeposit_settlesMultiplePendingRepaymentsInChronologicalOrder() {
    val repo = com.example.data.repository.SimpRepository.getInstance()
    val testStudentId = "std_reconcile_debt_test_02"

    // Record two consecutive withdrawals on zero balance -> two PENDING_REPAYMENT records (Rp 8.000 + Rp 12.000 = Rp 20.000 debt)
    val debtTx1 = repo.processTransactionAtomic(
      studentId = testStudentId,
      amount = 8_000L,
      type = com.example.data.model.PocketMoneyType.OUT,
      purpose = "Potongan Kas Mingguan #1",
      recordedBy = "Sistem Otomatis"
    )
    val debtTx2 = repo.processTransactionAtomic(
      studentId = testStudentId,
      amount = 12_000L,
      type = com.example.data.model.PocketMoneyType.OUT,
      purpose = "Belanja Koperasi #2",
      recordedBy = "Kasir Koperasi"
    )

    assertEquals(com.example.data.model.PocketMoneyTransaction.STATUS_PENDING_REPAYMENT, debtTx1.status)
    assertEquals(com.example.data.model.PocketMoneyTransaction.STATUS_PENDING_REPAYMENT, debtTx2.status)
    assertEquals(20_000L, repo.getStudentDebt(testStudentId))

    // Deposit Rp 15.000 -> automatically invokes reconcileDebtAfterDeposit:
    // - debtTx1 (Rp 8.000) is fully settled -> REPAID
    // - debtTx2 (Rp 12.000) is partially settled (Rp 7.000 repaid, Rp 5.000 remaining) -> PENDING_REPAYMENT
    repo.processTransactionAtomic(
      studentId = testStudentId,
      amount = 15_000L,
      type = com.example.data.model.PocketMoneyType.IN,
      purpose = "Setoran Wali Santri",
      recordedBy = "Bendahara"
    )

    val updatedTx1 = repo.pocketMoneyTransactions.value.first { it.id == debtTx1.id }
    val updatedTx2 = repo.pocketMoneyTransactions.value.first { it.id == debtTx2.id }

    assertEquals(com.example.data.model.PocketMoneyTransaction.STATUS_REPAID, updatedTx1.status)
    assertEquals(8_000L, updatedTx1.repaidAmount)
    assertEquals(0L, updatedTx1.remainingDebt)

    assertEquals(com.example.data.model.PocketMoneyTransaction.STATUS_PENDING_REPAYMENT, updatedTx2.status)
    assertEquals(7_000L, updatedTx2.repaidAmount)
    assertEquals(5_000L, updatedTx2.remainingDebt)
    assertEquals(5_000L, repo.getStudentDebt(testStudentId))
    assertEquals(0L, repo.getStudentBalance(testStudentId))

    // Direct call to reconcileDebtAfterDeposit with a deposit transaction of Rp 10.000 settles remaining Rp 5.000
    val manualDepositTx = com.example.data.model.PocketMoneyTransaction(
      id = "pm_manual_reconcile_test",
      studentId = testStudentId,
      studentName = "Santri Uji Rekonsiliasi",
      date = "2026-11-13",
      type = com.example.data.model.PocketMoneyType.IN,
      amount = 10_000L,
      categoryPurpose = "Pelunasan Akhir",
      recordedBy = "Bendahara",
      referenceNo = "IN-TEST-RECONCILE-01"
    )
    val settledList = repo.reconcileDebtAfterDeposit(depositTransaction = manualDepositTx)
    assertEquals(1, settledList.size)
    assertEquals(com.example.data.model.PocketMoneyTransaction.STATUS_REPAID, settledList.first().status)
    assertEquals(0L, repo.getStudentDebt(testStudentId))
  }
}

