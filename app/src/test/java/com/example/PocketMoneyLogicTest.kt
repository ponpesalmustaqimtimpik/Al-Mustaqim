package com.example

import com.example.data.model.FinanceMonitoringCategory
import com.example.data.model.Gender
import com.example.data.model.Invoice
import com.example.data.model.InvoiceStatus
import com.example.data.model.MonthlyFeeConfig
import com.example.data.model.PocketMoneyAuditLog
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.PocketMoneyType
import com.example.data.model.Receipt
import com.example.data.model.SchoolInfaqOption
import com.example.data.model.Student
import com.example.data.model.UserRole
import com.example.data.model.calculateFinanceMonitoringBreakdown
import com.example.data.model.classifyFinanceEntry
import com.example.data.model.computeAllStudentPocketMoneyBalances
import com.example.data.model.computeEffectiveStudentPendingDebt
import com.example.data.model.computeEffectiveStudentPocketMoneyBalance
import com.example.data.model.computeStudentScheduledDeductionDebt
import com.example.data.model.computeStudentScheduledDeductionDebtMap
import com.example.data.model.filterActivePocketMoneyCycle
import com.example.data.model.filterArchivedDepletedCycle
import com.example.data.model.financeCategory
import com.example.data.model.GuardrailStatusLevel
import com.example.data.model.PocketMoneyControlPolicyConfig
import com.example.data.model.PocketMoneySpendingCategory
import com.example.data.model.ScheduledDeductionScheme
import com.example.data.model.ShortageHandlingPolicy
import com.example.data.model.ExpenseCategory
import com.example.data.model.calculateSpendingCategoryBreakdown
import com.example.data.model.classifySpendingCategory
import com.example.data.model.computeTodayFreeSpending
import com.example.data.model.computeTodayFreeSpendingByStudent
import com.example.data.model.evaluatePocketMoneySpendingGuardrail
import com.example.data.model.isKamisMalamJumatScheduleDay
import com.example.data.model.isMingguMalamSeninScheduleDay
import com.example.data.repository.SimpRepository
import com.example.ui.PocketMoneyViewModel
import com.example.ui.SimpUiState
import com.example.ui.components.LazyPaginationState
import java.util.Calendar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Unit test otomatis untuk memverifikasi logika inti keuangan Uang Saku Santri pada [SimpRepository].
 */
class PocketMoneyLogicTest {

    private lateinit var repository: SimpRepository
    private val testStudentId = "san_test_001"

    @Before
    fun setUp() {
        repository = SimpRepository()
        repository.addStudent(
            Student(
                id = testStudentId,
                nis = "2026.01.101",
                nisn = "0099887766",
                fullName = "Muhammad Zaky Al-Fatih",
                nickName = "Zaky",
                gender = Gender.PUTRA,
                birthPlaceDate = "Semarang, 10 Mei 2011",
                address = "Timpik, Susukan, Kab. Semarang",
                className = "Kelas 1 Ula",
                roomName = "Kamar Abu Bakar",
                halaqahGroup = "Halaqah Tahfidz 1",
                guardianId = "grd_test_001",
                guardianName = "H. Ahmad Fauzi",
                guardianPhone = "081234567890",
                guardianRelation = "Ayah",
                entryYear = "2026"
            )
        )
    }

    @Test
    fun getStudentBalance_calculatesAccurateBalanceAfterDepositsAndWithdrawals() = runTest {
        assertEquals(0L, repository.getStudentBalance(testStudentId))

        // Setoran pertama Rp 150.000
        val deposit1 = repository.topUpPocketMoneyViaDana(
            studentId = testStudentId,
            amount = 150_000L,
            payerName = "Wali Santri"
        )
        assertEquals(PocketMoneyType.IN, deposit1.type)
        assertEquals(150_000L, repository.getStudentBalance(testStudentId))

        // Penarikan pertama Rp 35.000 (jajan kantin)
        val withdraw1 = repository.withdrawPocketMoney(
            studentId = testStudentId,
            amount = 35_000L,
            purpose = "Jajan Kantin",
            recordedBy = "Pengurus Putra"
        )
        assertEquals(PocketMoneyType.OUT, withdraw1.type)
        assertEquals(115_000L, repository.getStudentBalance(testStudentId))

        // Setoran kedua Rp 50.000 dan penarikan kedua Rp 15.000
        repository.topUpPocketMoneyViaDana(testStudentId, 50_000L, "Bendahara")
        repository.withdrawPocketMoney(testStudentId, 15_000L, "Laundry Asrama", "Pengurus Putra")

        assertEquals(150_000L, repository.getStudentBalance(testStudentId))

        val studentTxs = repository.pocketMoneyTransactions.first().filter { it.studentId == testStudentId }
        assertEquals(4, studentTxs.size)
        assertEquals(200_000L, studentTxs.filter { it.type == PocketMoneyType.IN }.sumOf { it.amount })
        assertEquals(50_000L, studentTxs.filter { it.type == PocketMoneyType.OUT }.sumOf { it.amount })
    }

    @Test
    fun cycleSeparation_archivesDepletedHistoryWhenBalanceHitsZeroAndNewDepositArrives() = runTest {
        // Siklus 1: Setor Rp 50.000 lalu tarik habis Rp 50.000 -> saldo Rp 0
        val cycle1In = repository.topUpPocketMoneyViaDana(testStudentId, 50_000L, "Wali Santri")
        val cycle1Out = repository.withdrawPocketMoney(testStudentId, 50_000L, "Kebutuhan Kitab", "Bendahara")
        assertEquals(0L, repository.getStudentBalance(testStudentId))

        // Sebelum setoran baru, kedua transaksi masih di siklus aktif
        val allBeforeNewDeposit = repository.pocketMoneyTransactions.first().filter { it.studentId == testStudentId }
        assertEquals(2, allBeforeNewDeposit.filterActivePocketMoneyCycle().size)
        assertTrue(allBeforeNewDeposit.filterArchivedDepletedCycle().isEmpty())

        // Setoran baru Rp 80.000 setelah saldo Rp 0 -> harus memulai siklus #2 dan mengarsipkan siklus #1
        val cycle2In = repository.topUpPocketMoneyViaDana(testStudentId, 80_000L, "Wali Santri")
        assertEquals(2, cycle2In.cycleNumber)
        assertEquals(80_000L, repository.getStudentBalance(testStudentId))

        val allAfterNewDeposit = repository.pocketMoneyTransactions.first().filter { it.studentId == testStudentId }
        val activeCycle = allAfterNewDeposit.filterActivePocketMoneyCycle()
        val archivedCycle = allAfterNewDeposit.filterArchivedDepletedCycle()

        assertEquals(1, activeCycle.size)
        assertEquals(cycle2In.id, activeCycle.first().id)

        assertEquals(2, archivedCycle.size)
        val archivedIds = archivedCycle.map { it.id }.toSet()
        assertTrue(cycle1In.id in archivedIds)
        assertTrue(cycle1Out.id in archivedIds)
    }

    @Test
    fun overdraftAndDebtSettlement_recordsPendingRepaymentAndAutoRepaysOnNewDeposit() = runTest {
        // Setoran awal Rp 20.000
        repository.topUpPocketMoneyViaDana(testStudentId, 20_000L, "Wali Santri")
        assertEquals(20_000L, repository.getStudentBalance(testStudentId))
        assertEquals(0L, repository.getStudentDebt(testStudentId))

        // Penarikan melebihi saldo: Rp 50.000 (kekurangan Rp 30.000 menjadi hutang PENDING_REPAYMENT)
        val overdraftTx = repository.withdrawPocketMoney(
            studentId = testStudentId,
            amount = 50_000L,
            purpose = "Berobat Klinik",
            recordedBy = "Pengurus UKS"
        )

        assertEquals(PocketMoneyTransaction.STATUS_PENDING_REPAYMENT, overdraftTx.status)
        assertEquals(30_000L, overdraftTx.debtAmount)
        assertEquals(0L, overdraftTx.repaidAmount)
        assertEquals(0L, repository.getStudentBalance(testStudentId))
        assertEquals(30_000L, repository.getStudentDebt(testStudentId))

        // Setoran parsial Rp 10.000 -> sebagian hutang terbayar (10.000/30.000), masih PENDING_REPAYMENT
        val partialDeposit = PocketMoneyTransaction(
            id = "pmt_partial_01",
            studentId = testStudentId,
            studentName = "Muhammad Zaky Al-Fatih",
            type = PocketMoneyType.IN,
            amount = 10_000L,
            categoryPurpose = "Setoran Cicilan Hutang",
            date = "16 Nov 2026, 09:00 WIB",
            referenceNo = "REF-PARTIAL-01",
            recordedBy = "Wali Santri"
        )
        val partialReconciled = repository.reconcileDebtAfterDeposit(partialDeposit)
        assertEquals(1, partialReconciled.size)
        assertEquals(PocketMoneyTransaction.STATUS_PENDING_REPAYMENT, partialReconciled.first().status)
        assertEquals(10_000L, partialReconciled.first().repaidAmount)
        assertEquals(20_000L, repository.getStudentDebt(testStudentId))

        // Setoran pelunasan Rp 50.000 (total IN=80.000, OUT=50.000 -> hutang 30.000 LUNAS & sisa saldo 30.000)
        val fullDeposit = repository.topUpPocketMoneyViaDana(
            studentId = testStudentId,
            amount = 50_000L,
            payerName = "Wali Santri"
        )
        assertEquals(PocketMoneyType.IN, fullDeposit.type)

        val updatedOverdraftTx = repository.pocketMoneyTransactions.first().find { it.id == overdraftTx.id }
        assertNotNull(updatedOverdraftTx)
        assertEquals(PocketMoneyTransaction.STATUS_REPAID, updatedOverdraftTx?.status)
        assertEquals(30_000L, updatedOverdraftTx?.repaidAmount)
        assertEquals(0L, updatedOverdraftTx?.remainingDebt)
        assertEquals(0L, repository.getStudentDebt(testStudentId))
        // Total IN aktif (20.000 + 50.000) - OUT aktif (50.000) = 20.000 (partialDeposit tidak dimasukkan via processTransactionAtomic sehingga hanya IN tercatat 70.000)
        assertEquals(20_000L, repository.getStudentBalance(testStudentId))
    }

    @Test
    fun weekly2rbDeduction_deductsOncePerCycleAndPreventsDoubleDeduction() = runTest {
        val cycleWeek1 = "MMS-2026-11-15"
        val cycleWeek2 = "MMS-2026-11-22"

        repository.topUpPocketMoneyViaDana(testStudentId, 30_000L, "Wali Santri")
        assertFalse(repository.isStudentDeductedWeekly2rb(testStudentId, cycleWeek1))

        // Potongan pertama di siklus Minggu Malam Senin #1 harus berhasil memotong Rp 2.000
        val firstDeduction = repository.deductWeekly2rbForStudent(
            studentId = testStudentId,
            recordedBy = "Sistem Otomatis",
            cycleKey = cycleWeek1
        )
        assertNotNull(firstDeduction)
        assertEquals(2_000L, firstDeduction?.amount)
        assertEquals(PocketMoneyType.OUT, firstDeduction?.type)
        assertTrue(repository.isStudentDeductedWeekly2rb(testStudentId, cycleWeek1))
        assertEquals(28_000L, repository.getStudentBalance(testStudentId))

        // Pemanggilan kedua di siklus yang sama wajib ditolak (null) agar tidak terjadi double deduction
        val duplicateDeduction = repository.deductWeekly2rbForStudent(
            studentId = testStudentId,
            recordedBy = "Sistem Otomatis",
            cycleKey = cycleWeek1
        )
        assertNull(duplicateDeduction)
        assertEquals(28_000L, repository.getStudentBalance(testStudentId))

        // Memasuki siklus Minggu Malam Senin berikutnya harus dapat memotong lagi Rp 2.000
        assertFalse(repository.isStudentDeductedWeekly2rb(testStudentId, cycleWeek2))
        val nextWeekDeduction = repository.deductWeekly2rbForStudent(
            studentId = testStudentId,
            recordedBy = "Sistem Otomatis",
            cycleKey = cycleWeek2
        )
        assertNotNull(nextWeekDeduction)
        assertTrue(repository.isStudentDeductedWeekly2rb(testStudentId, cycleWeek2))
        assertEquals(26_000L, repository.getStudentBalance(testStudentId))
    }

    @Test
    fun withdrawalWithExistingStudentModelBalance_deductsBalanceInsteadOfCreatingDebt() = runTest {
        val seededStudentId = "san_seeded_bal_001"
        val seededStudent = Student(
            id = seededStudentId,
            nis = "2026.01.202",
            nisn = "0099887755",
            fullName = "Ahmad Rayhan",
            nickName = "Rayhan",
            gender = Gender.PUTRA,
            birthPlaceDate = "Semarang, 12 Jan 2012",
            address = "Susukan, Kab. Semarang",
            className = "Kelas 1 Ula",
            roomName = "Kamar Umar",
            halaqahGroup = "Halaqah 2",
            guardianId = "grd_seeded_001",
            guardianName = "Bapak Hasan",
            guardianPhone = "081234567891",
            guardianRelation = "Ayah",
            entryYear = "2026",
            pocketMoney = 100_000L,
            debtAmount = 0L
        )
        repository.addStudent(seededStudent)

        // Sebelum ada transaksi IN pun, saldo harus terbaca Rp 100.000 di Repository & helper UI
        assertEquals(100_000L, repository.getStudentBalance(seededStudentId))
        assertEquals(
            100_000L,
            computeEffectiveStudentPocketMoneyBalance(seededStudent, repository.pocketMoneyTransactions.first())
        )

        // Penarikan Rp 25.000 wajib memotong saldo (COMPLETED, debtAmount = 0), BUKAN membuat hutang
        val withdrawTx = repository.withdrawPocketMoney(
            studentId = seededStudentId,
            amount = 25_000L,
            purpose = "Jatah Malam Jumat",
            recordedBy = "Pengurus Putra"
        )
        assertEquals(PocketMoneyTransaction.STATUS_COMPLETED, withdrawTx.status)
        assertEquals(0L, withdrawTx.debtAmount)
        assertEquals(75_000L, repository.getStudentBalance(seededStudentId))
        assertEquals(0L, repository.getStudentDebt(seededStudentId))
    }

    @Test
    fun withdrawalAfterDebtRepayment_deductsRemainingBalanceWithZeroNewDebt() = runTest {
        // 1. Tarik Rp 15.000 saat saldo Rp 0 -> tercipta hutang Rp 15.000
        val initialDebtTx = repository.withdrawPocketMoney(
            studentId = testStudentId,
            amount = 15_000L,
            purpose = "Kebutuhan Darurat",
            recordedBy = "Bendahara"
        )
        assertEquals(PocketMoneyTransaction.STATUS_PENDING_REPAYMENT, initialDebtTx.status)
        assertEquals(15_000L, repository.getStudentDebt(testStudentId))

        // 2. Setor Rp 65.000 -> melunasi hutang Rp 15.000 dan meninggalkan saldo Rp 50.000
        repository.topUpPocketMoneyViaDana(testStudentId, 65_000L, "Wali Santri")
        assertEquals(0L, repository.getStudentDebt(testStudentId))
        assertEquals(50_000L, repository.getStudentBalance(testStudentId))

        // 3. Penarikan berikutnya Rp 20.000 harus memotong saldo Rp 50.000 -> sisa Rp 30.000 tanpa hutang baru
        val nextWithdraw = repository.withdrawPocketMoney(
            studentId = testStudentId,
            amount = 20_000L,
            purpose = "Jatah Malam Jumat",
            recordedBy = "Pengurus Putra"
        )
        assertEquals(PocketMoneyTransaction.STATUS_COMPLETED, nextWithdraw.status)
        assertEquals(0L, nextWithdraw.debtAmount)
        assertEquals(30_000L, repository.getStudentBalance(testStudentId))
        assertEquals(0L, repository.getStudentDebt(testStudentId))

        val currentStudent = repository.students.first().first { it.id == testStudentId }
        val allTxs = repository.pocketMoneyTransactions.first()
        assertEquals(30_000L, computeEffectiveStudentPocketMoneyBalance(currentStudent, allTxs))
        assertEquals(0L, computeEffectiveStudentPendingDebt(currentStudent, allTxs))
    }

    @Test
    fun filterActivePocketMoneyCycle_doesNotWipeActiveDepositWhenArchivedTransactionsAppearOutOfOrder() {
        val archivedIn = PocketMoneyTransaction(
            id = "pmt_1700000001000_old",
            studentId = testStudentId,
            studentName = "Muhammad Zaky Al-Fatih",
            type = PocketMoneyType.IN,
            amount = 50_000L,
            categoryPurpose = "Setoran Lama",
            date = "01 Nov 2026, 08:00 WIB",
            referenceNo = "INV/STR/1700000001000/2026",
            recordedBy = "Wali",
            cycleNumber = 1,
            isArchivedDepleted = true
        )
        val activeIn = PocketMoneyTransaction(
            id = "pmt_1700000050000_new",
            studentId = testStudentId,
            studentName = "Muhammad Zaky Al-Fatih",
            type = PocketMoneyType.IN,
            amount = 100_000L,
            categoryPurpose = "Setoran Baru #2",
            date = "10 Nov 2026, 09:00 WIB",
            referenceNo = "INV/STR/1700000050000/2026",
            recordedBy = "Wali",
            cycleNumber = 2,
            isArchivedDepleted = false
        )
        val archivedOut = PocketMoneyTransaction(
            id = "pmt_1700000002000_old_out",
            studentId = testStudentId,
            studentName = "Muhammad Zaky Al-Fatih",
            type = PocketMoneyType.OUT,
            amount = 50_000L,
            categoryPurpose = "Tarik Lama",
            date = "02 Nov 2026, 08:00 WIB",
            referenceNo = "INV/STR/1700000002000/2026",
            recordedBy = "Pengurus",
            cycleNumber = 1,
            isArchivedDepleted = true
        )

        // Simulasi urutan tercampur antara transaksi arsip dan aktif
        val mixedList = listOf(archivedOut, activeIn, archivedIn)
        val activeOnly = mixedList.filterActivePocketMoneyCycle()

        assertEquals(1, activeOnly.size)
        assertEquals(activeIn.id, activeOnly.first().id)
    }

    @Test
    fun scheduleDayVisibility_showsKamisJumatAndMingguSeninOnlyOnRespectiveDays() {
        val allDays = listOf(
            Calendar.SUNDAY,
            Calendar.MONDAY,
            Calendar.TUESDAY,
            Calendar.WEDNESDAY,
            Calendar.THURSDAY,
            Calendar.FRIDAY,
            Calendar.SATURDAY
        )

        allDays.forEach { dayOfWeek ->
            val cal = Calendar.getInstance().apply {
                set(Calendar.DAY_OF_WEEK, dayOfWeek)
            }
            if (dayOfWeek == Calendar.THURSDAY) {
                assertTrue(isKamisMalamJumatScheduleDay(cal))
                assertFalse(isMingguMalamSeninScheduleDay(cal))
            } else if (dayOfWeek == Calendar.SUNDAY) {
                assertFalse(isKamisMalamJumatScheduleDay(cal))
                assertTrue(isMingguMalamSeninScheduleDay(cal))
            } else {
                assertFalse(isKamisMalamJumatScheduleDay(cal))
                assertFalse(isMingguMalamSeninScheduleDay(cal))
            }
        }
    }

    @Test
    fun financeMonitoringClassification_separatesUangSakuPotonganRutinAndPemasukanLainnya() {
        // 1. Uang Saku reguler
        assertEquals(
            FinanceMonitoringCategory.UANG_SAKU,
            classifyFinanceEntry(isIncoming = true, categoryPurpose = "Top Up Uang Saku")
        )
        assertEquals(
            FinanceMonitoringCategory.UANG_SAKU,
            classifyFinanceEntry(isIncoming = false, categoryPurpose = "Jajan Kantin")
        )

        // 2. Potongan Rutin (2rb mingguan, Malam Jumat/Senin, auto-debit)
        assertEquals(
            FinanceMonitoringCategory.POTONGAN_RUTIN,
            classifyFinanceEntry(
                isIncoming = false,
                categoryPurpose = "Potong Saldo Mingguan",
                referenceNo = "AUTO2RB/202611/001"
            )
        )
        assertEquals(
            FinanceMonitoringCategory.POTONGAN_RUTIN,
            classifyFinanceEntry(isIncoming = false, categoryPurpose = "Jatah Malam Jumat")
        )
        assertEquals(
            FinanceMonitoringCategory.POTONGAN_RUTIN,
            classifyFinanceEntry(isIncoming = false, categoryPurpose = "Jatah Malam Senin")
        )

        // 3. Pemasukan Lainnya (Uang Sekolah, Uang Pondok, uang KAS, Infaq, Syahriyah)
        assertEquals(
            FinanceMonitoringCategory.PEMASUKAN_LAINNYA,
            classifyFinanceEntry(isIncoming = true, categoryPurpose = "Uang Sekolah")
        )
        assertEquals(
            FinanceMonitoringCategory.PEMASUKAN_LAINNYA,
            classifyFinanceEntry(isIncoming = true, categoryPurpose = "Uang Pondok")
        )
        assertEquals(
            FinanceMonitoringCategory.PEMASUKAN_LAINNYA,
            classifyFinanceEntry(isIncoming = true, categoryPurpose = "uang KAS")
        )
        assertEquals(
            FinanceMonitoringCategory.PEMASUKAN_LAINNYA,
            classifyFinanceEntry(isIncoming = true, categoryPurpose = "SPP Sekolah")
        )
        assertEquals(
            FinanceMonitoringCategory.PEMASUKAN_LAINNYA,
            classifyFinanceEntry(isIncoming = true, categoryPurpose = "Infaq / Donasi")
        )

        // AuditLog, Invoice, dan Receipt extension check
        val auditRoutine = PocketMoneyAuditLog(
            id = "aud_01",
            timestamp = "16 Nov 2026",
            studentId = testStudentId,
            studentName = "Zaky",
            studentNis = "2026.01.101",
            className = "Kelas 1 Ula",
            actorName = "Bendahara",
            actorRole = "Bendahara",
            transactionType = PocketMoneyType.OUT,
            categoryPurpose = "Potong 2rb Mingguan",
            amount = 2_000L,
            previousBalance = 50_000L,
            newBalance = 48_000L,
            referenceNo = "AUTO2RB/WEEK1"
        )
        assertEquals(FinanceMonitoringCategory.POTONGAN_RUTIN, auditRoutine.financeCategory())

        val syahriyahInvoice = Invoice(
            id = "inv_01",
            invoiceNumber = "INV-202611-001",
            studentId = testStudentId,
            studentName = "Zaky",
            guardianName = "H. Ahmad Fauzi",
            title = "Syahriah November 2026",
            category = "Syahriah Bulanan",
            amount = 458_000L,
            paidAmount = 458_000L,
            dueDate = "10 Nov 2026",
            createdAt = "01 Nov 2026",
            status = InvoiceStatus.LUNAS
        )
        assertEquals(FinanceMonitoringCategory.PEMASUKAN_LAINNYA, syahriyahInvoice.financeCategory())

        val topUpReceipt = Receipt(
            receiptNumber = "KWT-001",
            transactionRef = "TRX-001",
            invoiceNumber = "TOPUP-202611-001",
            studentName = "Zaky",
            studentNis = "2026.01.101",
            guardianName = "H. Ahmad Fauzi",
            paymentTitle = "Top Up Saldo Santri",
            amount = 100_000L,
            paymentMethod = "Wallet DANA",
            issuedDate = "10 Nov 2026"
        )
        assertEquals(FinanceMonitoringCategory.UANG_SAKU, topUpReceipt.financeCategory())
    }

    @Test
    fun calculateFinanceMonitoringBreakdown_aggregatesEachCategoryWithoutCrossContamination() {
        val unseededStudent = Student(
            id = "san_unseeded_01",
            nis = "2026.01.999",
            nisn = "0099112233",
            fullName = "Zaid Al-Khair",
            nickName = "Zaid",
            gender = Gender.PUTRA,
            birthPlaceDate = "Semarang, 01 Jan 2012",
            address = "Semarang",
            className = "Kelas 1 Ula",
            roomName = "Kamar Umar",
            halaqahGroup = "Halaqah 1",
            guardianId = "grd_999",
            guardianName = "Pak Zaid",
            guardianPhone = "08120000000",
            guardianRelation = "Ayah",
            entryYear = "2026",
            pocketMoney = 50_000L
        )

        val txs = listOf(
            PocketMoneyTransaction(
                id = "pmt_1700000100000_1",
                studentId = testStudentId,
                studentName = "Zaky",
                type = PocketMoneyType.IN,
                amount = 200_000L,
                categoryPurpose = "Uang Saku",
                date = "10 Nov 2026",
                referenceNo = "INV/STR/1",
                recordedBy = "Wali"
            ),
            PocketMoneyTransaction(
                id = "pmt_1700000101000_2",
                studentId = testStudentId,
                studentName = "Zaky",
                type = PocketMoneyType.OUT,
                amount = 25_000L,
                categoryPurpose = "Jajan Kantin",
                date = "11 Nov 2026",
                referenceNo = "INV/OUT/1",
                recordedBy = "Pengurus"
            ),
            PocketMoneyTransaction(
                id = "pmt_1700000102000_3",
                studentId = testStudentId,
                studentName = "Zaky",
                type = PocketMoneyType.OUT,
                amount = 2_000L,
                categoryPurpose = "Potong Saldo Mingguan",
                date = "12 Nov 2026",
                referenceNo = "AUTO2RB/1",
                recordedBy = "Sistem"
            ),
            PocketMoneyTransaction(
                id = "pmt_1700000103000_4",
                studentId = testStudentId,
                studentName = "Zaky",
                type = PocketMoneyType.OUT,
                amount = 15_000L,
                categoryPurpose = "Jatah Malam Jumat",
                date = "13 Nov 2026",
                referenceNo = "JTH/JM/1",
                recordedBy = "Pengurus"
            ),
            PocketMoneyTransaction(
                id = "pmt_1700000104000_5",
                studentId = testStudentId,
                studentName = "Zaky",
                type = PocketMoneyType.IN,
                amount = 120_000L,
                categoryPurpose = "Uang Sekolah",
                date = "14 Nov 2026",
                referenceNo = "INV/SCH/1",
                recordedBy = "Bendahara"
            )
        )

        val invoices = listOf(
            Invoice(
                id = "inv_lunas_01",
                invoiceNumber = "INV-01",
                studentId = testStudentId,
                studentName = "Zaky",
                guardianName = "H. Ahmad Fauzi",
                title = "Syahriah Bulanan",
                category = "Syahriah",
                amount = 458_000L,
                paidAmount = 458_000L,
                dueDate = "10 Nov 2026",
                createdAt = "01 Nov 2026",
                status = InvoiceStatus.LUNAS
            ),
            Invoice(
                id = "inv_topup_01",
                invoiceNumber = "TOPUP-01",
                studentId = testStudentId,
                studentName = "Zaky",
                guardianName = "H. Ahmad Fauzi",
                title = "Top Up Uang Saku",
                category = "Uang Saku",
                amount = 100_000L,
                paidAmount = 100_000L,
                dueDate = "10 Nov 2026",
                createdAt = "01 Nov 2026",
                status = InvoiceStatus.LUNAS
            )
        )

        val breakdown = calculateFinanceMonitoringBreakdown(
            transactions = txs,
            invoices = invoices,
            students = listOf(unseededStudent)
        )

        // Uang saku IN = 200.000 (tx) + 50.000 (unseeded student) = 250.000; OUT = 25.000; Net = 225.000
        assertEquals(250_000L, breakdown.uangSakuIn)
        assertEquals(25_000L, breakdown.uangSakuOut)
        assertEquals(225_000L, breakdown.uangSakuNet)
        assertEquals(2, breakdown.uangSakuCount)

        // Potongan rutin = 2.000 + 15.000 = 17.000 (2 transaksi)
        assertEquals(17_000L, breakdown.potonganRutinTotal)
        assertEquals(2, breakdown.potonganRutinCount)

        // Pemasukan lainnya = 120.000 (Uang Sekolah tx) + 458.000 (Syahriah LUNAS), TOPUP-01 tidak ikut terhitung di Pemasukan Lainnya
        assertEquals(120_000L, breakdown.otherIncomePocketTxTotal)
        assertEquals(458_000L, breakdown.otherIncomeInvoicePaidTotal)
        assertEquals(578_000L, breakdown.pemasukanLainnyaTotal)
        assertEquals(2, breakdown.pemasukanLainnyaCount)
    }

    @Test
    fun pocketMoneyRolePermissions_enforceFinanceTabVisibilityWithdrawAndDepositRoles() {
        UserRole.entries.forEach { role ->
            val expectedDeposit = role == UserRole.TREASURER || role == UserRole.GUARDIAN
            val expectedWithdraw = role == UserRole.TREASURER ||
                role == UserRole.SUPER_ADMIN ||
                role == UserRole.STUDENT_OFFICER
            val expectedViewPocketMoney = role == UserRole.TREASURER ||
                role == UserRole.STUDENT_OFFICER ||
                role == UserRole.SUPER_ADMIN ||
                role == UserRole.GUARDIAN ||
                role == UserRole.STUDENT
            val expectedSyahriyahAndReceipts = role == UserRole.TREASURER
            val expectedCashbook = role == UserRole.TREASURER ||
                role == UserRole.STUDENT_OFFICER ||
                role == UserRole.SUPER_ADMIN ||
                role == UserRole.ADMIN ||
                role == UserRole.DIRECTOR

            assertEquals(
                "Role ${role.name} seharusnya canDepositPocketMoney=$expectedDeposit",
                expectedDeposit,
                role.canDepositPocketMoney
            )
            assertEquals(
                "Role ${role.name} seharusnya canWithdrawPocketMoney=$expectedWithdraw",
                expectedWithdraw,
                role.canWithdrawPocketMoney
            )
            assertEquals(
                "Role ${role.name} seharusnya canViewPocketMoney=$expectedViewPocketMoney",
                expectedViewPocketMoney,
                role.canViewPocketMoney
            )
            assertEquals(
                "Role ${role.name} seharusnya canViewSyahriyahAndReceiptsInFinance=$expectedSyahriyahAndReceipts",
                expectedSyahriyahAndReceipts,
                role.canViewSyahriyahAndReceiptsInFinance
            )
            assertEquals(
                "Role ${role.name} seharusnya canViewCashbookInFinance=$expectedCashbook",
                expectedCashbook,
                role.canViewCashbookInFinance
            )
        }

        // Khusus Pengurus (STUDENT_OFFICER): hanya tampil Uang Saku & Kas (tanpa Syahriyah/Bukti/Kuitansi)
        assertTrue(UserRole.STUDENT_OFFICER.canViewPocketMoney)
        assertTrue(UserRole.STUDENT_OFFICER.canViewCashbookInFinance)
        assertFalse(UserRole.STUDENT_OFFICER.canViewSyahriyahAndReceiptsInFinance)
        assertTrue(UserRole.STUDENT_OFFICER.canWithdrawPocketMoney)
        assertFalse(UserRole.STUDENT_OFFICER.canDepositPocketMoney)

        // Khusus Wali Santri (GUARDIAN): hanya setor uang saku, tidak bisa menarik
        assertTrue(UserRole.GUARDIAN.canDepositPocketMoney)
        assertFalse(UserRole.GUARDIAN.canWithdrawPocketMoney)
        assertFalse(UserRole.GUARDIAN.canViewSyahriyahAndReceiptsInFinance)
    }

    @Test
    fun perStudentWeeklyKas_supportsAutoAndManualModesIndependently() {
        val manualStudentId = "san_manual_kas_002"
        repository.addStudent(
            Student(
                id = manualStudentId,
                nis = "2026.01.992",
                nisn = "0099887792",
                fullName = "Zaidan Manual Kas",
                nickName = "Zaidan",
                gender = Gender.PUTRA,
                birthPlaceDate = "Semarang, 14 Feb 2012",
                address = "Susukan, Kab. Semarang",
                className = "Kelas 1 Ula",
                roomName = "Kamar Ali",
                halaqahGroup = "Halaqah 1",
                guardianId = "grd_manual_002",
                guardianName = "Bapak Karim",
                guardianPhone = "081234567892",
                guardianRelation = "Ayah",
                entryYear = "2026",
                pocketMoney = 50_000L,
                debtAmount = 0L
            )
        )
        repository.topUpPocketMoneyViaDana(testStudentId, 50_000L, "Wali Santri")

        val testCycleKey = "MMS-TEST-AUTO-MANUAL-99"

        // Bersihkan kondisi awal untuk siklus uji
        repository.cancelWeekly2rbForStudent(testStudentId, "Test", testCycleKey)
        repository.cancelWeekly2rbForStudent(manualStudentId, "Test", testCycleKey)
        repository.setStudentWeeklyKasAutoEnabled(testStudentId, true)
        repository.setStudentWeeklyKasAutoEnabled(manualStudentId, false)

        assertTrue(repository.isStudentWeeklyKasAutoEnabled(testStudentId))
        assertFalse(repository.isStudentWeeklyKasAutoEnabled(manualStudentId))

        // Jalankan batch otomatis (onlyAutoEnabledStudents = true): santri mode manual TIDAK ikut terpotong
        repository.executeWeeklyAutoDeduction2rbBatch(
            genderFilter = null,
            recordedBy = "Sistem Otomatis",
            cycleKey = testCycleKey,
            onlyAutoEnabledStudents = true
        )
        assertTrue("Santri mode otomatis harus terpotong ke Kas Mingguan", repository.isStudentDeductedWeekly2rb(testStudentId, testCycleKey))
        assertFalse("Santri mode manual tidak boleh terpotong otomatis", repository.isStudentDeductedWeekly2rb(manualStudentId, testCycleKey))

        // Jalankan kirim manual Rp 2.000 untuk santri mode manual
        val manualTx = repository.deductWeekly2rbForStudent(
            studentId = manualStudentId,
            recordedBy = "Bendahara",
            cycleKey = testCycleKey,
            isManual = true
        )
        assertNotNull("Transaksi manual Kas Mingguan harus tercatat", manualTx)
        assertTrue(manualTx!!.referenceNo.contains("AUTO2RB/$testCycleKey/MANUAL/"))
        assertTrue(repository.isStudentDeductedWeekly2rb(manualStudentId, testCycleKey))

        // Pastikan masuk ke rekap pool Kas Mingguan 2rb
        val poolSummary = repository.getWeekly2rbMalamSeninPoolSummary()
        assertTrue(poolSummary.totalCollected >= 4_000L)

        // Cleanup state agar tidak mempengaruhi test lain
        repository.cancelWeekly2rbForStudent(testStudentId, "Cleanup", testCycleKey)
        repository.cancelWeekly2rbForStudent(manualStudentId, "Cleanup", testCycleKey)
        repository.setStudentWeeklyKasAutoEnabled(manualStudentId, true)
    }

    @Test
    fun schoolInfaqOptions_providesSixStandardChoicesAndLainnya() {
        assertEquals(
            listOf("25k", "50k", "75k", "100k", "125k", "150k"),
            SchoolInfaqOption.standardPresets.map { it.label }
        )
        assertEquals(7, SchoolInfaqOption.entries.size)
        assertEquals(
            listOf("25k", "50k", "75k", "100k", "125k", "150k", "Lainnya"),
            SchoolInfaqOption.entries.map { it.label }
        )
        assertEquals(SchoolInfaqOption.INFAQ_25K, SchoolInfaqOption.fromAmount(25_000L))
        assertEquals(SchoolInfaqOption.INFAQ_50K, SchoolInfaqOption.fromAmount(50_000L))
        assertEquals(SchoolInfaqOption.INFAQ_75K, SchoolInfaqOption.fromAmount(75_000L))
        assertEquals(SchoolInfaqOption.INFAQ_100K, SchoolInfaqOption.fromAmount(100_000L))
        assertEquals(SchoolInfaqOption.INFAQ_125K, SchoolInfaqOption.fromAmount(125_000L))
        assertEquals(SchoolInfaqOption.INFAQ_150K, SchoolInfaqOption.fromAmount(150_000L))
        assertEquals(SchoolInfaqOption.LAINNYA, SchoolInfaqOption.fromAmount(90_000L))
        assertNull(SchoolInfaqOption.LAINNYA.amount)
    }

    @Test
    fun generateBatchMonthlyInvoices_usesPerStudentSchoolInfaqAmount() {
        val student75k = Student(
            id = "san_infaq_75k_test",
            nis = "2026.99.751",
            nisn = "0099000751",
            fullName = "Santri Uji Infak 75k",
            nickName = "Uji75k",
            gender = Gender.PUTRA,
            birthPlaceDate = "Semarang, 01 Jan 2012",
            address = "Semarang",
            className = "Kelas 1 Ula A",
            roomName = "Kamar Abu Bakar",
            halaqahGroup = "Halaqah Uji",
            guardianId = "grd_uji_75k",
            guardianName = "Wali 75k",
            guardianPhone = "081200000751",
            guardianRelation = "Ayah",
            entryYear = "2026",
            status = "Aktif",
            schoolInfaqAmount = 75_000L
        )
        val student125k = student75k.copy(
            id = "san_infaq_125k_test",
            nis = "2026.99.125",
            nisn = "0099000125",
            fullName = "Santri Uji Infak 125k",
            nickName = "Uji125k",
            guardianId = "grd_uji_125k",
            guardianName = "Wali 125k",
            schoolInfaqAmount = 125_000L
        )
        repository.addStudent(student75k)
        repository.addStudent(student125k)

        val config = MonthlyFeeConfig(
            targetMonth = "Agustus",
            targetYear = 2029,
            uangMakan = 350_000L,
            infaqSekolah = 100_000L,
            kasKamar = 2_000L,
            dueDate = "10 Agustus 2029",
            targetClass = "Semua Jenjang"
        )
        val created = repository.generateMonthlyInvoicesBatch(config, "Semua Jenjang")
        assertTrue(created >= 2)

        val inv75k = repository.invoices.value.firstOrNull {
            it.studentId == student75k.id && it.title.contains("Agustus 2029")
        }
        val inv125k = repository.invoices.value.firstOrNull {
            it.studentId == student125k.id && it.title.contains("Agustus 2029")
        }
        assertNotNull(inv75k)
        assertNotNull(inv125k)
        assertEquals(350_000L + 75_000L + 2_000L, inv75k!!.amount)
        assertEquals(350_000L + 125_000L + 2_000L, inv125k!!.amount)
    }

    @Test
    fun spendingCategoryClassification_mapsAllSixOfficialCategoriesAccurately() {
        assertEquals(
            PocketMoneySpendingCategory.POTONGAN_TERJADWAL,
            classifySpendingCategory("Potongan Senin Rp 20.000", "SCH-SENIN-2026-11-16")
        )
        assertEquals(
            PocketMoneySpendingCategory.KESEHATAN_KEBERSIHAN,
            classifySpendingCategory("[Kesehatan] Obat Ringan / UKS (Catatan UKS/Musyrif)")
        )
        assertEquals(
            PocketMoneySpendingCategory.PERLENGKAPAN_PRIBADI,
            classifySpendingCategory("[Perlengkapan Mandi] Sabun, Sampo & Pasta Gigi")
        )
        assertEquals(
            PocketMoneySpendingCategory.PENDIDIKAN_ATK,
            classifySpendingCategory("[Pendidikan & ATK] Kitab / Modul Tambahan")
        )
        assertEquals(
            PocketMoneySpendingCategory.KEGIATAN_SOSIAL,
            classifySpendingCategory("[Kegiatan & Sosial] Infak / Sedekah Tambahan")
        )
        assertEquals(
            PocketMoneySpendingCategory.KONSUMSI_JAJAN,
            classifySpendingCategory("[Konsumsi] Jajan / Snack Kantin")
        )

        // Pastikan prioritas mengikuti aturan: P1 Wajib, P2 Pokok/Kesehatan/KBM/Pondok, P3 Konsumsi Harian
        assertEquals(1, PocketMoneySpendingCategory.POTONGAN_TERJADWAL.priority)
        assertEquals(2, PocketMoneySpendingCategory.KESEHATAN_KEBERSIHAN.priority)
        assertEquals(3, PocketMoneySpendingCategory.KONSUMSI_JAJAN.priority)
        assertTrue(PocketMoneySpendingCategory.KESEHATAN_KEBERSIHAN.canBypassDailyLimitWithUksNote)
        assertTrue(PocketMoneySpendingCategory.KONSUMSI_JAJAN.blockedWhenZeroOrDebt)
    }

    @Test
    fun shortagePolicyModeA_pendingDeductionKeepsBalanceNonNegativeAndSettlesAtomicallyOnTopUp() = runTest {
        repository.updatePocketMoneyControlPolicy(
            PocketMoneyControlPolicyConfig(shortagePolicy = ShortageHandlingPolicy.PENDING_DEDUCTION)
        )
        repository.topUpPocketMoneyViaDana(testStudentId, 12_000L, "Wali Santri")
        assertEquals(12_000L, repository.getStudentBalance(testStudentId))

        // Jadwal potong Senin Rp 20.000 saat saldo Rp 12.000 -> Mode A: saldo tetap Rp 12.000, tunggakan tertunda Rp 20.000
        val res = repository.executeScheduledDeductionWithPolicy(
            studentId = testStudentId,
            scheme = ScheduledDeductionScheme.SENIN_20RB,
            recordedBy = "Sistem Otomatis",
            cycleKey = "SCH-SENIN-MODE-A-01"
        )
        assertFalse(res.skippedAsDuplicate)
        assertEquals(ShortageHandlingPolicy.PENDING_DEDUCTION, res.policyUsed)
        assertEquals(0L, res.deductedNow)
        assertEquals(20_000L, res.queuedPendingDebt)
        assertEquals(12_000L, repository.getStudentBalance(testStudentId))
        assertEquals(20_000L, repository.getStudentDebt(testStudentId))

        val pendingTx = res.createdTransactions.single()
        val originalDate = pendingTx.date
        val originalRef = pendingTx.referenceNo
        assertEquals(PocketMoneyTransaction.STATUS_PENDING_REPAYMENT, pendingTx.status)

        // Top-up terverifikasi Rp 50.000 -> lunasi tunggakan Rp 20.000 dulu secara atomic, sisa saldo akhir 12rb + 50rb - 20rb = Rp 42.000
        repository.topUpPocketMoneyViaDana(testStudentId, 50_000L, "Wali Santri")
        assertEquals(0L, repository.getStudentDebt(testStudentId))
        assertEquals(42_000L, repository.getStudentBalance(testStudentId))

        // Tanggal jadwal asli & reference_code unik harus tetap terjaga
        val settledTx = repository.pocketMoneyTransactions.first().first { it.id == pendingTx.id }
        assertEquals(PocketMoneyTransaction.STATUS_REPAID, settledTx.status)
        assertEquals(20_000L, settledTx.amount)
        assertEquals(20_000L, settledTx.repaidAmount)
        assertEquals(originalDate, settledTx.date)
        assertEquals(originalRef, settledTx.referenceNo)
        assertNotNull(settledTx.repaidAt)
    }

    @Test
    fun shortagePolicyModeB_partialSweepDeductsAvailableAndQueuesRemainderAsLinkedChild() = runTest {
        repository.updatePocketMoneyControlPolicy(
            PocketMoneyControlPolicyConfig(shortagePolicy = ShortageHandlingPolicy.PARTIAL_SWEEP)
        )
        repository.topUpPocketMoneyViaDana(testStudentId, 12_000L, "Wali Santri")

        // Jadwal potong Senin Rp 20.000 saat saldo Rp 12.000 -> Mode B: potong Rp 12.000 (saldo Rp 0) + child pending Rp 8.000
        val res = repository.executeScheduledDeductionWithPolicy(
            studentId = testStudentId,
            scheme = ScheduledDeductionScheme.SENIN_20RB,
            recordedBy = "Sistem Otomatis",
            cycleKey = "SCH-SENIN-MODE-B-01"
        )
        assertFalse(res.skippedAsDuplicate)
        assertEquals(ShortageHandlingPolicy.PARTIAL_SWEEP, res.policyUsed)
        assertEquals(12_000L, res.deductedNow)
        assertEquals(8_000L, res.queuedPendingDebt)
        assertEquals(2, res.createdTransactions.size)
        assertEquals(0L, repository.getStudentBalance(testStudentId))
        assertEquals(8_000L, repository.getStudentDebt(testStudentId))

        val parentTx = res.createdTransactions[0]
        val childPendingTx = res.createdTransactions[1]
        assertEquals(PocketMoneyTransaction.STATUS_COMPLETED, parentTx.status)
        assertEquals(12_000L, parentTx.amount)
        assertEquals(PocketMoneyTransaction.STATUS_PENDING_REPAYMENT, childPendingTx.status)
        assertEquals(8_000L, childPendingTx.debtAmount)
        assertTrue(childPendingTx.referenceNo.endsWith("-REM"))

        // Top-up Rp 50.000 -> lunasi sisa tagihan Rp 8.000, saldo aktif menjadi Rp 42.000
        repository.topUpPocketMoneyViaDana(testStudentId, 50_000L, "Wali Santri")
        assertEquals(0L, repository.getStudentDebt(testStudentId))
        assertEquals(42_000L, repository.getStudentBalance(testStudentId))

        val settledChild = repository.pocketMoneyTransactions.first().first { it.id == childPendingTx.id }
        assertEquals(PocketMoneyTransaction.STATUS_REPAID, settledChild.status)
        assertEquals(8_000L, settledChild.amount)
        assertEquals(8_000L, settledChild.repaidAmount)
    }

    @Test
    fun shortagePolicyModeC_controlledOverdraftEnforcesStrictCapAndQueuesExcess() = runTest {
        repository.updatePocketMoneyControlPolicy(
            PocketMoneyControlPolicyConfig(
                shortagePolicy = ShortageHandlingPolicy.CONTROLLED_OVERDRAFT,
                maxControlledOverdraft = 20_000L
            )
        )
        repository.topUpPocketMoneyViaDana(testStudentId, 12_000L, "Wali Santri")

        // Potongan Senin Rp 20.000 saat saldo Rp 12.000 -> overdraft -Rp 8.000 (dalam batas cap Rp 20.000)
        val res1 = repository.executeScheduledDeductionWithPolicy(
            studentId = testStudentId,
            scheme = ScheduledDeductionScheme.SENIN_20RB,
            recordedBy = "Sistem Otomatis",
            cycleKey = "SCH-SENIN-MODE-C-01"
        )
        assertEquals(12_000L, res1.deductedNow)
        assertEquals(20_000L, res1.createdTransactions.single().amount)
        assertEquals(8_000L, res1.queuedPendingDebt)
        assertEquals(0L, repository.getStudentBalance(testStudentId))
        assertEquals(8_000L, repository.getStudentDebt(testStudentId))

        // Potongan Jumat Rp 15.000 berikutnya -> sisa ruang overdraft hanya Rp 12.000 (20rb - 8rb), sehingga Rp 3.000 masuk antrean tertunda
        val res2 = repository.executeScheduledDeductionWithPolicy(
            studentId = testStudentId,
            scheme = ScheduledDeductionScheme.JUMAT_15RB,
            recordedBy = "Sistem Otomatis",
            cycleKey = "SCH-JUMAT-MODE-C-01"
        )
        assertEquals(0L, res2.deductedNow)
        assertEquals(2, res2.createdTransactions.size)
        assertEquals(12_000L, res2.createdTransactions[0].amount)
        assertEquals(3_000L, res2.createdTransactions[1].debtAmount)
        assertEquals(15_000L, res2.queuedPendingDebt)
        assertEquals(23_000L, repository.getStudentDebt(testStudentId))

        // Top-up Rp 50.000 -> melunasi seluruh hutang Rp 23.000 (8rb + 12rb + 3rb), sisa saldo akhir 12rb + 50rb - 35rb = Rp 27.000
        repository.topUpPocketMoneyViaDana(testStudentId, 50_000L, "Wali Santri")
        assertEquals(0L, repository.getStudentDebt(testStudentId))
        assertEquals(27_000L, repository.getStudentBalance(testStudentId))
    }

    @Test
    fun scheduledDeduction_preventsDoubleDeductionAndPrioritizesLargestNominalOnOverlap() = runTest {
        repository.updatePocketMoneyControlPolicy(
            PocketMoneyControlPolicyConfig(shortagePolicy = ShortageHandlingPolicy.PENDING_DEDUCTION)
        )
        repository.topUpPocketMoneyViaDana(testStudentId, 20_000L, "Wali Santri")

        // Jadwal tumpang tindih (Mingguan Rp 2rb & Senin Rp 20rb): Senin Rp 20rb wajib dieksekusi lebih dulu!
        val results = repository.executeOverlappingScheduledDeductions(
            studentId = testStudentId,
            schemes = listOf(ScheduledDeductionScheme.MINGGUAN_2RB, ScheduledDeductionScheme.SENIN_20RB),
            recordedBy = "Sistem Otomatis"
        )
        assertEquals(2, results.size)
        assertEquals(ScheduledDeductionScheme.SENIN_20RB, results[0].scheme)
        assertEquals(20_000L, results[0].deductedNow)
        assertEquals(0L, results[0].queuedPendingDebt)

        assertEquals(ScheduledDeductionScheme.MINGGUAN_2RB, results[1].scheme)
        assertEquals(0L, results[1].deductedNow)
        assertEquals(2_000L, results[1].queuedPendingDebt)

        // Pemicuan ulang manual di siklus yang sama wajib terkunci anti-ganda
        val duplicate = repository.executeScheduledDeductionWithPolicy(
            studentId = testStudentId,
            scheme = ScheduledDeductionScheme.SENIN_20RB,
            recordedBy = "Pengurus"
        )
        assertTrue(duplicate.skippedAsDuplicate)
        assertEquals(0L, duplicate.deductedNow)
        assertEquals(0L, duplicate.queuedPendingDebt)
    }

    @Test
    fun spendingGuardrails_enforcesDynamicDailyLimitZeroDebtLockAndUksHealthOverride() {
        val config = PocketMoneyControlPolicyConfig(
            normalDailyLimit = 15_000L,
            mediumBalanceDailyLimit = 10_000L,
            lowBalanceDailyLimit = 5_000L,
            normalBalanceThreshold = 50_000L,
            safetyBufferAmount = 25_000L,
            blockFreeSpendingOnZeroOrDebt = true
        )

        // 1. Saldo normal (> Rp 50rb): batas harian Rp 15.000, saldo bebas jajan = 80rb - 25rb = 55rb
        val normalEval = evaluatePocketMoneySpendingGuardrail(
            currentBalance = 80_000L,
            pendingDebt = 0L,
            spentTodayFree = 0L,
            requestedAmount = 15_000L,
            category = PocketMoneySpendingCategory.KONSUMSI_JAJAN,
            config = config
        )
        assertTrue(normalEval.isAllowed)
        assertEquals(GuardrailStatusLevel.SAFE, normalEval.statusLevel)
        assertEquals(15_000L, normalEval.effectiveDailyLimit)
        assertEquals(55_000L, normalEval.freeSpendableBalance)

        // 2. Saldo menipis (<= Rp 25rb): batas harian otomatis turun jadi Rp 5.000 -> jajan Rp 8.000 ditolak
        val lowBalBlocked = evaluatePocketMoneySpendingGuardrail(
            currentBalance = 20_000L,
            pendingDebt = 0L,
            spentTodayFree = 0L,
            requestedAmount = 8_000L,
            category = PocketMoneySpendingCategory.KONSUMSI_JAJAN,
            config = config
        )
        assertFalse(lowBalBlocked.isAllowed)
        assertEquals(GuardrailStatusLevel.SAFETY_BUFFER, lowBalBlocked.statusLevel)
        assertEquals(5_000L, lowBalBlocked.effectiveDailyLimit)
        assertNotNull(lowBalBlocked.blockReason)

        // 3. Ada tunggakan potongan terjadwal -> jajan reguler terkunci walau saldo tersedia
        val debtLocked = evaluatePocketMoneySpendingGuardrail(
            currentBalance = 12_000L,
            pendingDebt = 20_000L,
            spentTodayFree = 0L,
            requestedAmount = 3_000L,
            category = PocketMoneySpendingCategory.KONSUMSI_JAJAN,
            config = config
        )
        assertFalse(debtLocked.isAllowed)
        assertEquals(GuardrailStatusLevel.LOCKED_CRITICAL, debtLocked.statusLevel)
        assertTrue(debtLocked.blockReason!!.contains("tunggakan", ignoreCase = true))

        // 4. Kesehatan & Kebersihan dengan catatan UKS/Musyrif boleh melampaui batas harian
        val uksOverride = evaluatePocketMoneySpendingGuardrail(
            currentBalance = 20_000L,
            pendingDebt = 0L,
            spentTodayFree = 5_000L,
            requestedAmount = 15_000L,
            category = PocketMoneySpendingCategory.KESEHATAN_KEBERSIHAN,
            hasUksOrMusyrifApprovalNote = true,
            config = config
        )
        assertTrue(uksOverride.isAllowed)
        assertTrue(uksOverride.isUksOverrideApplied)

        // 5. Rekap 6 Kategori Pengeluaran menjumlahkan per kategori tanpa tercampur
        val sampleOutTxs = listOf(
            PocketMoneyTransaction("t1", testStudentId, "Zaky", PocketMoneyType.OUT, 10_000L, "[Konsumsi] Jajan Kantin", "20 Nov 2026", "R1", "Pengurus"),
            PocketMoneyTransaction("t2", testStudentId, "Zaky", PocketMoneyType.OUT, 20_000L, "[Potongan Rutin] Potongan Senin", "20 Nov 2026", "SCH-SENIN-1", "Sistem"),
            PocketMoneyTransaction("t3", testStudentId, "Zaky", PocketMoneyType.OUT, 12_000L, "[Kesehatan] Obat UKS", "20 Nov 2026", "R3", "Pengurus")
        )
        val recap = calculateSpendingCategoryBreakdown(sampleOutTxs)
        assertEquals(10_000L, recap[PocketMoneySpendingCategory.KONSUMSI_JAJAN])
        assertEquals(20_000L, recap[PocketMoneySpendingCategory.POTONGAN_TERJADWAL])
        assertEquals(12_000L, recap[PocketMoneySpendingCategory.KESEHATAN_KEBERSIHAN])
        assertEquals(0L, recap[PocketMoneySpendingCategory.PENDIDIKAN_ATK])
    }

    @Test
    fun cashExpenseCategories_onlyExposeSantriNeedsInActiveChoices() {
        val activeChoices = ExpenseCategory.santriCategories
        assertTrue(activeChoices.isNotEmpty())
        assertTrue(activeChoices.all { it.isSantriNeed })
        assertTrue(ExpenseCategory.DAPUR_SANTRI in activeChoices)
        assertTrue(ExpenseCategory.KESEHATAN_SANTRI in activeChoices)
        assertTrue(ExpenseCategory.PENDIDIKAN_SANTRI in activeChoices)
        assertTrue(ExpenseCategory.KEBERSIHAN_ASRAMA_SANTRI in activeChoices)
        assertTrue(ExpenseCategory.KEGIATAN_SANTRI in activeChoices)
        assertTrue(ExpenseCategory.KEPERLUAN_SANTRI_LAIN in activeChoices)

        // Pastikan kategori non-santri tidak muncul pada pilihan pengeluaran kas
        assertFalse(ExpenseCategory.LISTRIK_AIR in activeChoices)
        assertFalse(ExpenseCategory.PEMELIHARAAN in activeChoices)
        assertFalse(ExpenseCategory.BISYARAH_ASATIDZ in activeChoices)
        assertFalse(ExpenseCategory.OPERASIONAL_LAIN in activeChoices)
    }

    @Test
    fun performanceHelpers_batchTodaySpendingAndCachedFormatterWorkAccurately() {
        val now = java.util.Date()
        val todayStr = java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault()).format(now)
        val txs = listOf(
            PocketMoneyTransaction("b1", "st_a", "Ahmad", PocketMoneyType.OUT, 7_000L, "[Konsumsi] Jajan Kantin", todayStr, "R1", "Pengurus"),
            PocketMoneyTransaction("b2", "st_a", "Ahmad", PocketMoneyType.OUT, 5_000L, "Snack Sore", todayStr, "R2", "Pengurus"),
            PocketMoneyTransaction("b3", "st_a", "Ahmad", PocketMoneyType.OUT, 20_000L, "[Potongan Rutin] Potongan Senin", todayStr, "SCH-SENIN-1", "Sistem"),
            PocketMoneyTransaction("b4", "st_b", "Fatimah", PocketMoneyType.OUT, 8_000L, "Minuman Kantin", todayStr, "R4", "Pengurus")
        )
        val batchMap = computeTodayFreeSpendingByStudent(txs, now)
        assertEquals(12_000L, batchMap["st_a"])
        assertEquals(8_000L, batchMap["st_b"])
        assertEquals(computeTodayFreeSpending("st_a", txs, now), batchMap["st_a"])
        assertEquals(computeTodayFreeSpending("st_b", txs, now), batchMap["st_b"])

        val formatted = SimpRepository.formatRupiah(150_000L)
        assertTrue(formatted.startsWith("Rp "))
        assertTrue(formatted.contains("150"))
    }

    @Test
    fun lazyPaginationState_loadsIncrementallyAndSyncsTotalSafely() {
        val state = LazyPaginationState(initialPageSize = 20, pageStep = 15, totalCount = 48)
        assertEquals(20, state.visibleCount)
        assertTrue(state.hasMore)
        assertEquals(28, state.remainingCount)

        // Batch ke-2 -> 20 + 15 = 35
        state.loadMore()
        assertEquals(35, state.visibleCount)
        assertTrue(state.hasMore)
        assertEquals(13, state.remainingCount)

        // Batch ke-3 -> 35 + 15 = 48 (terpotong sesuai totalCount)
        state.loadMore()
        assertEquals(48, state.visibleCount)
        assertFalse(state.hasMore)
        assertEquals(0, state.remainingCount)

        // Filter mempersempit daftar menjadi 10 item -> visibleCount ikut menyesuaikan tanpa out-of-bounds
        state.syncTotal(newTotal = 10, initialPageSize = 20)
        assertEquals(10, state.visibleCount)
        assertFalse(state.hasMore)
        assertEquals(0, state.remainingCount)

        // Daftar kosong lalu terisi lagi -> mulai dari initialPageSize
        state.syncTotal(newTotal = 0, initialPageSize = 20)
        assertEquals(0, state.visibleCount)
        state.syncTotal(newTotal = 60, initialPageSize = 20)
        assertEquals(20, state.visibleCount)
        assertTrue(state.hasMore)

        // Muat semua sekaligus
        state.loadAll()
        assertEquals(60, state.visibleCount)
        assertFalse(state.hasMore)
    }

    @Test
    fun scheduledDeductionDebtMap_aggregatesOnlyPendingScheduledDeductionsAndClearsAfterRepayment() = runTest {
        // 1. Pastikan role Bendahara (TREASURER) berhak melihat dan mengelola tindakan keuangan
        assertTrue(UserRole.TREASURER.canManageFinance)
        assertTrue(UserRole.SUPER_ADMIN.canManageFinance)
        assertFalse(UserRole.TEACHER.canManageFinance)

        // 2. Jalankan potongan terjadwal Senin (Rp 20rb) & Jumat (Rp 15rb) saat saldo testStudentId Rp 0 -> tercipta tunggakan tertunda
        repository.updatePocketMoneyControlPolicy(
            PocketMoneyControlPolicyConfig(shortagePolicy = ShortageHandlingPolicy.PENDING_DEDUCTION)
        )
        repository.executeScheduledDeductionWithPolicy(
            studentId = testStudentId,
            scheme = ScheduledDeductionScheme.SENIN_20RB,
            recordedBy = "Sistem",
            cycleKey = "SCH-SENIN-BADGE-01"
        )
        repository.executeScheduledDeductionWithPolicy(
            studentId = testStudentId,
            scheme = ScheduledDeductionScheme.JUMAT_15RB,
            recordedBy = "Sistem",
            cycleKey = "SCH-JUMAT-BADGE-01"
        )

        // Tambahkan 1 hutang jajan non-terjadwal pada santri lain -> tidak boleh masuk indikator tunggakan potongan terjadwal
        val nonScheduledDebtTx = PocketMoneyTransaction(
            id = "pmt_jajan_debt_other",
            studentId = "san_other_non_scheduled",
            studentName = "Santri Lain",
            type = PocketMoneyType.OUT,
            amount = 10_000L,
            categoryPurpose = "[Konsumsi] Jajan Kantin",
            date = "20 Nov 2026",
            referenceNo = "OUT-JAJAN-01",
            recordedBy = "Pengurus",
            status = PocketMoneyTransaction.STATUS_PENDING_REPAYMENT,
            debtAmount = 10_000L,
            repaidAmount = 0L
        )

        val allTxs = repository.pocketMoneyTransactions.first() + nonScheduledDebtTx
        val debtMap = computeStudentScheduledDeductionDebtMap(allTxs)

        val summary = debtMap[testStudentId]
        assertNotNull(summary)
        assertTrue(summary!!.hasDebt)
        assertEquals(35_000L, summary.totalAmount)
        assertEquals(2, summary.pendingCount)
        assertTrue("Potongan Senin" in summary.schemeLabels)
        assertTrue("Potongan Jumat" in summary.schemeLabels)
        assertNull(debtMap["san_other_non_scheduled"])

        // 3. Setelah wali/bendahara melakukan top-up Rp 50.000, tunggakan otomatis lunas & badge hilang
        repository.topUpPocketMoneyViaDana(testStudentId, 50_000L, "Bendahara")
        val afterRepayment = computeStudentScheduledDeductionDebt(
            testStudentId,
            repository.pocketMoneyTransactions.first()
        )
        assertFalse(afterRepayment.hasDebt)
        assertEquals(0L, afterRepayment.totalAmount)
        assertEquals(0, afterRepayment.pendingCount)
    }

    @Test
    fun computeAllStudentPocketMoneyBalances_matchesIndividualBalanceAcrossActiveAndUnseededStudents() {
        val stUnseeded = Student(
            id = "san_unseeded",
            nis = "2026.01.201",
            nisn = "0011223344",
            fullName = "Santri Unseeded",
            nickName = "Unseeded",
            gender = Gender.PUTRA,
            birthPlaceDate = "Semarang, 1 Jan 2012",
            address = "Timpik",
            className = "Kelas 1 Ula",
            roomName = "Kamar Abu Bakar",
            halaqahGroup = "Halaqah 1",
            guardianId = "grd_u",
            guardianName = "Wali U",
            guardianPhone = "0811111111",
            guardianRelation = "Ayah",
            entryYear = "2026",
            pocketMoney = 45_000L
        )
        val stActive = stUnseeded.copy(id = "san_active", fullName = "Santri Active", pocketMoney = 10_000L)
        val stOutOnly = stUnseeded.copy(id = "san_out_only", fullName = "Santri OutOnly", pocketMoney = 30_000L)
        val studentsList = listOf(stUnseeded, stActive, stOutOnly)

        val txs = listOf(
            PocketMoneyTransaction(
                id = "pmt_1700000001000_1",
                studentId = stActive.id,
                studentName = stActive.fullName,
                type = PocketMoneyType.IN,
                amount = 50_000L,
                categoryPurpose = "Setoran Awal",
                date = "10 Nov 2026",
                referenceNo = "REF-1",
                recordedBy = "Bendahara",
                cycleNumber = 1
            ),
            PocketMoneyTransaction(
                id = "pmt_1700000002000_2",
                studentId = stActive.id,
                studentName = stActive.fullName,
                type = PocketMoneyType.OUT,
                amount = 50_000L,
                categoryPurpose = "Jajan",
                date = "11 Nov 2026",
                referenceNo = "REF-2",
                recordedBy = "Pengurus",
                cycleNumber = 1
            ),
            PocketMoneyTransaction(
                id = "pmt_1700000003000_3",
                studentId = stActive.id,
                studentName = stActive.fullName,
                type = PocketMoneyType.IN,
                amount = 80_000L,
                categoryPurpose = "Topup Siklus 2",
                date = "12 Nov 2026",
                referenceNo = "REF-3",
                recordedBy = "Wali",
                cycleNumber = 2
            ),
            PocketMoneyTransaction(
                id = "pmt_1700000004000_4",
                studentId = stOutOnly.id,
                studentName = stOutOnly.fullName,
                type = PocketMoneyType.OUT,
                amount = 12_000L,
                categoryPurpose = "ATK",
                date = "12 Nov 2026",
                referenceNo = "REF-4",
                recordedBy = "Pengurus",
                cycleNumber = 1
            )
        )

        val batchMap = computeAllStudentPocketMoneyBalances(studentsList, txs)
        studentsList.forEach { st ->
            assertEquals(
                computeEffectiveStudentPocketMoneyBalance(st, txs),
                batchMap[st.id]
            )
        }
        assertEquals(45_000L, batchMap[stUnseeded.id])
        assertEquals(80_000L, batchMap[stActive.id])
        assertEquals(18_000L, batchMap[stOutOnly.id])
    }

    @Test
    fun auditLogOnDepositWithActiveDebt_recordsDebtAdjustedNewBalanceAndActualActorRole() = runTest {
        repository.loginWithCredentials("widodo", "135790") // Sesi Super Admin terautentikasi (default sesi baru = tamu tanpa privilege)
        repository.switchUserByRole(UserRole.TREASURER)
        // Buat hutang Rp 20.000 saat saldo Rp 0
        repository.withdrawPocketMoney(
            studentId = testStudentId,
            amount = 20_000L,
            purpose = "[Kesehatan] Obat Ringan UKS",
            recordedBy = "Bendahara"
        )
        assertEquals(0L, repository.getStudentBalance(testStudentId))
        assertEquals(20_000L, repository.getStudentDebt(testStudentId))

        // Bendahara mencatat setoran Rp 50.000 -> Rp 20.000 otomatis melunasi hutang, saldo bersih jadi Rp 30.000
        val depositTx = repository.topUpPocketMoneyViaDana(
            studentId = testStudentId,
            amount = 50_000L,
            payerName = "Setoran Tunai (Bendahara)"
        )
        assertEquals(0L, repository.getStudentDebt(testStudentId))
        assertEquals(30_000L, repository.getStudentBalance(testStudentId))

        val depositAudit = repository.pocketMoneyAuditLogs.first().first { it.referenceNo == depositTx.referenceNo }
        assertEquals(0L, depositAudit.previousBalance)
        assertEquals(30_000L, depositAudit.newBalance)
        assertEquals(UserRole.TREASURER.title, depositAudit.actorRole)
    }

    @Test
    fun pocketMoneyViewModel_withdrawZeroOrNegativeAmount_isRejectedWithoutMutatingBalance() = runTest {
        repository.loginWithCredentials("widodo", "135790") // Sesi Super Admin terautentikasi (default sesi baru = tamu tanpa privilege)
        repository.switchUserByRole(UserRole.TREASURER)
        repository.topUpPocketMoneyViaDana(testStudentId, 100_000L, "Bendahara")
        val uiState = MutableStateFlow(SimpUiState())
        val viewModel = PocketMoneyViewModel(
            repository = repository,
            sharedUiState = uiState,
            externalScope = backgroundScope
        )

        val txCountBefore = repository.pocketMoneyTransactions.first().size
        viewModel.withdrawPocketMoney(testStudentId, 0L, "Jajan", "Bendahara")
        assertEquals(100_000L, repository.getStudentBalance(testStudentId))
        assertEquals(txCountBefore, repository.pocketMoneyTransactions.first().size)
        assertTrue(uiState.value.snackbarMessage?.contains("lebih dari Rp 0", ignoreCase = true) == true)

        viewModel.withdrawPocketMoney(testStudentId, -10_000L, "Jajan", "Bendahara")
        assertEquals(100_000L, repository.getStudentBalance(testStudentId))
        assertEquals(txCountBefore, repository.pocketMoneyTransactions.first().size)
    }

    @Test
    fun deletePocketMoneyTransaction_recalculatesBalanceAndDebtAccurately() = runTest {
        val depositTx = repository.topUpPocketMoneyViaDana(testStudentId, 40_000L, "Wali Santri")
        val overdraftTx = repository.withdrawPocketMoney(testStudentId, 60_000L, "Kebutuhan Klinik", "Bendahara")
        assertEquals(0L, repository.getStudentBalance(testStudentId))
        assertEquals(20_000L, repository.getStudentDebt(testStudentId))

        // Hapus transaksi overdraft -> saldo kembali Rp 40.000 dan hutang bersih Rp 0
        assertTrue(repository.deletePocketMoneyTransaction(overdraftTx.id, "Bendahara"))
        assertEquals(40_000L, repository.getStudentBalance(testStudentId))
        assertEquals(0L, repository.getStudentDebt(testStudentId))

        // Hapus setoran awal -> saldo kembali Rp 0
        assertTrue(repository.deletePocketMoneyTransaction(depositTx.id, "Bendahara"))
        assertEquals(0L, repository.getStudentBalance(testStudentId))
        assertEquals(0L, repository.getStudentDebt(testStudentId))
    }

    @Test
    fun perStudentControlPolicy_overridesGlobalDefaultIndependentlyForGuardrailsAndScheduledDeduction() = runTest {
        val secondStudentId = "san_test_policy_002"
        repository.addStudent(
            Student(
                id = secondStudentId,
                nis = "2026.01.302",
                nisn = "0099887702",
                fullName = "Ahmad Fikri Santoso",
                nickName = "Fikri",
                gender = Gender.PUTRA,
                birthPlaceDate = "Semarang, 14 Mei 2011",
                address = "Susukan, Kab. Semarang",
                className = "Kelas 1 Ula",
                roomName = "Kamar Umar",
                halaqahGroup = "Halaqah Tahfidz 2",
                guardianId = "grd_test_002",
                guardianName = "Bapak Santoso",
                guardianPhone = "081234567892",
                guardianRelation = "Ayah",
                entryYear = "2026"
            )
        )

        // Kebijakan global default: Mode A (PENDING_DEDUCTION), batas normal Rp 15.000
        repository.updatePocketMoneyControlPolicy(
            PocketMoneyControlPolicyConfig(
                shortagePolicy = ShortageHandlingPolicy.PENDING_DEDUCTION,
                normalDailyLimit = 15_000L,
                safetyBufferAmount = 25_000L
            )
        )

        // Kebijakan khusus untuk testStudentId: Mode B (PARTIAL_SWEEP), batas normal Rp 25.000
        repository.updateStudentPocketMoneyControlPolicy(
            studentId = testStudentId,
            config = PocketMoneyControlPolicyConfig(
                shortagePolicy = ShortageHandlingPolicy.PARTIAL_SWEEP,
                normalDailyLimit = 25_000L,
                safetyBufferAmount = 25_000L
            )
        )

        assertTrue(repository.hasCustomControlPolicyForStudent(testStudentId))
        assertFalse(repository.hasCustomControlPolicyForStudent(secondStudentId))
        assertEquals(ShortageHandlingPolicy.PARTIAL_SWEEP, repository.getEffectiveControlPolicyForStudent(testStudentId).shortagePolicy)
        assertEquals(25_000L, repository.getEffectiveControlPolicyForStudent(testStudentId).normalDailyLimit)
        assertEquals(ShortageHandlingPolicy.PENDING_DEDUCTION, repository.getEffectiveControlPolicyForStudent(secondStudentId).shortagePolicy)
        assertEquals(15_000L, repository.getEffectiveControlPolicyForStudent(secondStudentId).normalDailyLimit)

        // Top-up saldo Rp 80.000 ke kedua santri -> uji guardrail harian Rp 20.000
        repository.topUpPocketMoneyViaDana(testStudentId, 80_000L, "Uang Saku • Dari: H. Ahmad Fauzi (Verifikasi Bendahara)")
        repository.topUpPocketMoneyViaDana(secondStudentId, 80_000L, "Uang Saku • Dari: Bapak Santoso (Verifikasi Bendahara)")

        val customStudentGuardrail = repository.evaluateSpendingGuardrailForStudent(
            studentId = testStudentId,
            requestedAmount = 20_000L,
            category = PocketMoneySpendingCategory.KONSUMSI_JAJAN
        )
        val defaultStudentGuardrail = repository.evaluateSpendingGuardrailForStudent(
            studentId = secondStudentId,
            requestedAmount = 20_000L,
            category = PocketMoneySpendingCategory.KONSUMSI_JAJAN
        )
        assertTrue("Santri dengan limit khusus Rp 25rb harus diizinkan belanja Rp 20rb", customStudentGuardrail.isAllowed)
        assertEquals(25_000L, customStudentGuardrail.effectiveDailyLimit)
        assertFalse("Santri dengan limit default Rp 15rb harus ditolak belanja Rp 20rb", defaultStudentGuardrail.isAllowed)
        assertEquals(15_000L, defaultStudentGuardrail.effectiveDailyLimit)

        // Turunkan saldo kedua santri menjadi Rp 12.000 untuk menguji Mode B vs Mode A saat jadwal potong Senin Rp 20.000
        repository.withdrawPocketMoney(testStudentId, 68_000L, "[Pendidikan & ATK] Kitab", "Bendahara")
        repository.withdrawPocketMoney(secondStudentId, 68_000L, "[Pendidikan & ATK] Kitab", "Bendahara")
        assertEquals(12_000L, repository.getStudentBalance(testStudentId))
        assertEquals(12_000L, repository.getStudentBalance(secondStudentId))

        val resCustom = repository.executeScheduledDeductionWithPolicy(
            studentId = testStudentId,
            scheme = ScheduledDeductionScheme.SENIN_20RB,
            recordedBy = "Sistem",
            cycleKey = "SCH-PER-STUDENT-01"
        )
        val resDefault = repository.executeScheduledDeductionWithPolicy(
            studentId = secondStudentId,
            scheme = ScheduledDeductionScheme.SENIN_20RB,
            recordedBy = "Sistem",
            cycleKey = "SCH-PER-STUDENT-01"
        )

        // testStudentId memakai Mode B (PARTIAL_SWEEP): potong 12rb, antre 8rb, saldo jadi 0
        assertEquals(ShortageHandlingPolicy.PARTIAL_SWEEP, resCustom.policyUsed)
        assertEquals(12_000L, resCustom.deductedNow)
        assertEquals(8_000L, resCustom.queuedPendingDebt)
        assertEquals(0L, repository.getStudentBalance(testStudentId))
        assertEquals(8_000L, repository.getStudentDebt(testStudentId))

        // secondStudentId memakai Mode A (PENDING_DEDUCTION): saldo tetap 12rb, antre 20rb
        assertEquals(ShortageHandlingPolicy.PENDING_DEDUCTION, resDefault.policyUsed)
        assertEquals(0L, resDefault.deductedNow)
        assertEquals(20_000L, resDefault.queuedPendingDebt)
        assertEquals(12_000L, repository.getStudentBalance(secondStudentId))
        assertEquals(20_000L, repository.getStudentDebt(secondStudentId))

        // Reset kebijakan santri -> kembali mengikuti default global (Mode A & Rp 15rb)
        repository.resetStudentPocketMoneyControlPolicy(testStudentId)
        assertFalse(repository.hasCustomControlPolicyForStudent(testStudentId))
        assertEquals(ShortageHandlingPolicy.PENDING_DEDUCTION, repository.getEffectiveControlPolicyForStudent(testStudentId).shortagePolicy)
        assertEquals(15_000L, repository.getEffectiveControlPolicyForStudent(testStudentId).normalDailyLimit)
    }
}


