package com.example

import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.ExpenseCategory
import com.example.data.model.Gender
import com.example.data.model.Invoice
import com.example.data.model.InvoiceStatus
import com.example.data.model.MadinAttendanceRecord
import com.example.data.model.OperationalExpense
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.PocketMoneyType
import com.example.data.model.SchoolAttendanceRecord
import com.example.data.model.Student
import com.example.data.model.WeeklyAttendanceArchive
import com.example.data.model.WeeklyStudentAttendanceSummary
import com.example.service.HistoricalInsightAggregator
import com.example.service.PredictiveInsightFocus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PredictiveInsightAggregationTest {

    private fun sampleStudent(
        id: String,
        name: String,
        pocketMoney: Long = 0L,
        debtAmount: Long = 0L
    ) = Student(
        id = id,
        nis = "NIS-$id",
        nisn = "001$id",
        fullName = name,
        nickName = name.substringBefore(" "),
        gender = Gender.PUTRA,
        birthPlaceDate = "Semarang, 01 Jan 2012",
        address = "Semarang",
        className = "Kelas 1 Ula",
        roomName = "Kamar Abu Bakar",
        halaqahGroup = "Halaqah 1",
        guardianId = "g_$id",
        guardianName = "Wali $name",
        guardianPhone = "08123456789",
        guardianRelation = "Ayah",
        entryYear = "2025",
        pocketMoney = pocketMoney,
        debtAmount = debtAmount
    )

    @Test
    fun aggregate_combinesAttendanceAndSpendingHistoriesAccurately() {
        val st1 = sampleStudent("st1", "Ahmad Fauzi", debtAmount = 5_000L)
        val st2 = sampleStudent("st2", "Zainal Abidin")

        val dailyAttendance = listOf(
            AttendanceRecord("a1", "st1", "Ahmad Fauzi", "Subuh Jamaah", AttendanceStatus.HADIR, "10 Nov 2026"),
            AttendanceRecord("a2", "st2", "Zainal Abidin", "Subuh Jamaah", AttendanceStatus.ALPA, "10 Nov 2026"),
            AttendanceRecord("a3", "st1", "Ahmad Fauzi", "Subuh Jamaah", AttendanceStatus.HADIR, "11 Nov 2026")
        )
        val madinAttendance = listOf(
            MadinAttendanceRecord(
                id = "m1",
                studentId = "st2",
                studentName = "Zainal Abidin",
                className = "Kelas 1 Ula",
                sessionId = "s2",
                sessionName = "Dhuha",
                timeRange = "08:00-10:00",
                kitabTitle = "Safinatun Najah",
                teacherName = "Ust. Ali",
                status = AttendanceStatus.SAKIT,
                date = "11 Nov 2026"
            )
        )
        val schoolAttendance = listOf(
            SchoolAttendanceRecord(
                id = "sc1",
                studentId = "st1",
                studentName = "Ahmad Fauzi",
                className = "7 MTs A",
                subjectName = "Matematika",
                periodName = "Jam 1",
                teacherName = "Pak Budi",
                status = AttendanceStatus.HADIR,
                date = "11 Nov 2026"
            )
        )
        val archives = listOf(
            WeeklyAttendanceArchive(
                weekPeriodLabel = "Pekan 1 Nov",
                sundayResetDate = "08 Nov 2026",
                totalRecordsArchived = 14,
                totalStudentsEvaluated = 2,
                totalTakziranIssued = 1,
                studentSummaries = listOf(
                    WeeklyStudentAttendanceSummary("st1", "Ahmad Fauzi", hadirCount = 7, alpaCount = 0, finalWeeklyScore = 100.0),
                    WeeklyStudentAttendanceSummary("st2", "Zainal Abidin", hadirCount = 5, alpaCount = 2, finalWeeklyScore = 80.0)
                )
            )
        )

        val txs = listOf(
            PocketMoneyTransaction("tx1", "st1", "Ahmad Fauzi", PocketMoneyType.IN, 100_000L, "Top Up DANA", "09 Nov 2026", "REF1", "Bendahara"),
            PocketMoneyTransaction("tx2", "st1", "Ahmad Fauzi", PocketMoneyType.OUT, 20_000L, "Jajan Kantin", "10 Nov 2026", "REF2", "Kasir"),
            PocketMoneyTransaction("tx3", "st1", "Ahmad Fauzi", PocketMoneyType.OUT, 15_000L, "Laundry Asrama", "11 Nov 2026", "REF3", "Petugas"),
            PocketMoneyTransaction("tx4", "st2", "Zainal Abidin", PocketMoneyType.IN, 20_000L, "Top Up Tunai", "10 Nov 2026", "REF4", "Bendahara"),
            PocketMoneyTransaction("tx5", "st2", "Zainal Abidin", PocketMoneyType.OUT, 15_000L, "Kitab & Alat Tulis", "11 Nov 2026", "REF5", "Koperasi")
        )
        val invoices = listOf(
            Invoice("inv1", "INV-1", "st1", "Ahmad Fauzi", "Wali 1", "Syahriah Nov", "Syahriah", 452_000L, 100_000L, "10 Nov 2026", "01 Nov 2026", InvoiceStatus.SEBAGIAN)
        )
        val expenses = listOf(
            OperationalExpense("op1", "Belanja Beras", ExpenseCategory.DAPUR_SANTRI, 1_500_000L, "10 Nov 2026")
        )

        val summary = HistoricalInsightAggregator.aggregate(
            scopeLabel = "Seluruh Santri Pondok",
            students = listOf(st1, st2),
            attendanceRecords = dailyAttendance,
            madinAttendanceRecords = madinAttendance,
            schoolAttendanceRecords = schoolAttendance,
            weeklyAttendanceArchives = archives,
            pocketMoneyTransactions = txs,
            invoices = invoices,
            operationalExpenses = expenses
        )

        assertEquals(5, summary.totalAttendanceRecords)
        assertEquals(3, summary.presentCount)
        assertEquals(1, summary.alphaCount)
        assertEquals(1, summary.sickCount)
        assertEquals(60.0, summary.overallAttendanceRatePercent, 0.01)
        assertEquals(2, summary.dailyTrendPoints.size)
        assertTrue(summary.highAbsenceSessionsOrClasses.isNotEmpty())
        assertEquals(1, summary.weeklyArchivesSummary.size)

        assertEquals(120_000L, summary.totalTopUpIn)
        assertEquals(50_000L, summary.totalSpendingOut)
        assertEquals(70_000L, summary.netPocketMoneyBalance)
        assertEquals(3, summary.spendingTransactionCount)
        assertEquals(2, summary.distinctSpendingDays)
        assertEquals(25_000L, summary.averageDailyOutflow)
        assertEquals(1, summary.lowBalanceStudentCount) // st2 has 20k - 15k = 5k < 25k
        assertEquals(5_000L, summary.pendingDebtTotal)
        assertEquals(1, summary.unpaidInvoicesCount)
        assertEquals(352_000L, summary.unpaidInvoicesAmount)
        assertEquals(1_500_000L, summary.operationalExpenseTotal)
        assertEquals("Kantin & Konsumsi", summary.spendingByCategory.first().categoryLabel)
    }

    @Test
    fun aggregate_respectsScopedStudentsForGuardianRole() {
        val st1 = sampleStudent("st1", "Ahmad Fauzi")
        val st2 = sampleStudent("st2", "Zainal Abidin")

        val txs = listOf(
            PocketMoneyTransaction("tx1", "st1", "Ahmad Fauzi", PocketMoneyType.OUT, 12_000L, "Jajan Kantin", "11 Nov 2026", "R1", "Kasir"),
            PocketMoneyTransaction("tx2", "st2", "Zainal Abidin", PocketMoneyType.OUT, 90_000L, "Tarik Tunai", "11 Nov 2026", "R2", "Kasir")
        )
        val att = listOf(
            AttendanceRecord("a1", "st1", "Ahmad Fauzi", "Subuh", AttendanceStatus.HADIR, "11 Nov 2026"),
            AttendanceRecord("a2", "st2", "Zainal Abidin", "Subuh", AttendanceStatus.ALPA, "11 Nov 2026")
        )

        val guardianScoped = HistoricalInsightAggregator.aggregate(
            scopeLabel = "Santri: Ahmad Fauzi",
            students = listOf(st1),
            attendanceRecords = att,
            madinAttendanceRecords = emptyList(),
            schoolAttendanceRecords = emptyList(),
            weeklyAttendanceArchives = emptyList(),
            pocketMoneyTransactions = txs,
            invoices = emptyList(),
            operationalExpenses = emptyList()
        )

        assertEquals(1, guardianScoped.studentCount)
        assertEquals(1, guardianScoped.totalAttendanceRecords)
        assertEquals(0, guardianScoped.alphaCount)
        assertEquals(100.0, guardianScoped.overallAttendanceRatePercent, 0.01)
        assertEquals(12_000L, guardianScoped.totalSpendingOut)
    }

    @Test
    fun aggregate_emptyDataReturnsExactZerosWithoutMocking() {
        val emptySummary = HistoricalInsightAggregator.aggregate(
            scopeLabel = "Seluruh Santri Pondok",
            students = emptyList(),
            attendanceRecords = emptyList(),
            madinAttendanceRecords = emptyList(),
            schoolAttendanceRecords = emptyList(),
            weeklyAttendanceArchives = emptyList(),
            pocketMoneyTransactions = emptyList(),
            invoices = emptyList(),
            operationalExpenses = emptyList()
        )

        assertFalse(emptySummary.hasAttendanceHistory)
        assertFalse(emptySummary.hasFinanceHistory)
        assertEquals(0, emptySummary.totalAttendanceRecords)
        assertEquals(0L, emptySummary.totalSpendingOut)
        assertEquals(0L, emptySummary.averageDailyOutflow)
    }

    @Test
    fun parsePredictiveInsightJson_parsesStructuredSchemaOutput() {
        val summary = HistoricalInsightAggregator.aggregate(
            scopeLabel = "Seluruh Santri Pondok",
            students = listOf(sampleStudent("st1", "Ahmad")),
            attendanceRecords = emptyList(),
            madinAttendanceRecords = emptyList(),
            schoolAttendanceRecords = emptyList(),
            weeklyAttendanceArchives = emptyList(),
            pocketMoneyTransactions = emptyList(),
            invoices = emptyList(),
            operationalExpenses = emptyList()
        )
        val rawJson = """
            {
              "headlineStatus": "Perlu Antisipasi",
              "executiveSummary": "Kehadiran cukup baik namun belanja kantin meningkat jelang akhir pekan.",
              "projectedAttendanceRateNextWeek": 91.5,
              "attendanceTrendDirection": "Stabil",
              "attendancePeakRiskWindow": "Madin Waktu Dhuha (08:00 WIB)",
              "attendancePredictionDetail": "Diprediksi 91.5% santri hadir konsisten pekan depan.",
              "projectedWeeklySpendingTotal": 350000,
              "projectedMonthlySpendingTotal": 1450000,
              "recommendedWeeklyAllowancePerStudent": 35000,
              "topPredictedSpendingNeed": "Kantin & Konsumsi",
              "spendingPredictionDetail": "Kebutuhan makan tambahan dan alat tulis meningkat.",
              "priorityRecommendations": [
                "Ingatkan wali santri dengan saldo < Rp 25.000",
                "Pantau presensi Madin Waktu Dhuha",
                "Siapkan stok kantin dan koperasi"
              ]
            }
        """.trimIndent()

        val parsed = HistoricalInsightAggregator.parsePredictiveInsightJson(
            jsonString = rawJson,
            summary = summary,
            focus = PredictiveInsightFocus.COMBINED,
            generatedAtLabel = "14 Nov 2026 • 10:00 WIB"
        )

        assertEquals("Perlu Antisipasi", parsed.headlineStatus)
        assertEquals(91.5, parsed.projectedAttendanceRateNextWeek, 0.01)
        assertEquals("Stabil", parsed.attendanceTrendDirection)
        assertEquals(350_000L, parsed.projectedWeeklySpendingTotal)
        assertEquals(1_450_000L, parsed.projectedMonthlySpendingTotal)
        assertEquals(35_000L, parsed.recommendedWeeklyAllowancePerStudent)
        assertEquals("Kantin & Konsumsi", parsed.topPredictedSpendingNeed)
        assertEquals(3, parsed.priorityRecommendations.size)
    }
}
