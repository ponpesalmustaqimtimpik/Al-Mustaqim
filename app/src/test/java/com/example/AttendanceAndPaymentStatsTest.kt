package com.example

import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.Gender
import com.example.data.model.Invoice
import com.example.data.model.InvoiceStatus
import com.example.data.model.MadinAttendanceRecord
import com.example.data.model.PaymentProofStatus
import com.example.data.model.PaymentProofSubmission
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.PocketMoneyType
import com.example.data.model.SchoolAttendanceRecord
import com.example.data.model.Student
import com.example.ui.analytics.AnalyticsGenderFilter
import com.example.ui.analytics.AnalyticsTimeRange
import com.example.ui.analytics.AttendanceAndPaymentStatsAggregator
import com.example.ui.analytics.AttendanceSourceChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AttendanceAndPaymentStatsTest {

    private fun sampleStudent(
        id: String,
        name: String,
        gender: Gender = Gender.PUTRA,
        className: String = "Kelas 1 Ula"
    ) = Student(
        id = id,
        nis = "NIS-$id",
        nisn = "001$id",
        fullName = name,
        nickName = name.substringBefore(" "),
        gender = gender,
        birthPlaceDate = "Semarang, 01 Jan 2012",
        address = "Semarang",
        className = className,
        roomName = "Kamar Abu Bakar",
        halaqahGroup = "Halaqah 1",
        guardianId = "g_$id",
        guardianName = "Wali $name",
        guardianPhone = "08123456789",
        guardianRelation = "Ayah",
        entryYear = "2025"
    )

    @Test
    fun aggregate_combinesAttendanceChannelsAndPaymentMetricsAccurately() {
        val st1 = sampleStudent("st1", "Ahmad Fauzi", Gender.PUTRA, "1 Ula")
        val st2 = sampleStudent("st2", "Siti Aisyah", Gender.PUTRI, "1 Wustho")
        val refTime = AttendanceAndPaymentStatsAggregator.parseDateMillis("20 Nov 2026")!!

        val attendance = listOf(
            AttendanceRecord("a1", "st1", "Ahmad Fauzi", "Subuh Jamaah", AttendanceStatus.HADIR, "18 Nov 2026"),
            AttendanceRecord("a2", "st2", "Siti Aisyah", "Subuh Jamaah", AttendanceStatus.TERLAMBAT, "18 Nov 2026")
        )
        val madinAttendance = listOf(
            MadinAttendanceRecord(
                id = "m1",
                studentId = "st1",
                studentName = "Ahmad Fauzi",
                className = "1 Ula",
                sessionId = "s1",
                sessionName = "Sorogan",
                timeRange = "14:00-15:30",
                kitabTitle = "Safinatun Najah",
                teacherName = "Ust. Ali",
                status = AttendanceStatus.HADIR,
                date = "19 Nov 2026"
            ),
            MadinAttendanceRecord(
                id = "m2",
                studentId = "st2",
                studentName = "Siti Aisyah",
                className = "1 Wustho",
                sessionId = "s1",
                sessionName = "Sorogan",
                timeRange = "14:00-15:30",
                kitabTitle = "Safinatun Najah",
                teacherName = "Ust. Ali",
                status = AttendanceStatus.SAKIT,
                date = "19 Nov 2026"
            )
        )
        val schoolAttendance = listOf(
            SchoolAttendanceRecord(
                id = "sc1",
                studentId = "st1",
                studentName = "Ahmad Fauzi",
                className = "7 MTs",
                subjectName = "Fiqih",
                periodName = "Jam 1",
                teacherName = "Ust. Budi",
                status = AttendanceStatus.ALPA,
                date = "19 Nov 2026"
            )
        )

        val invoices = listOf(
            Invoice("inv1", "INV-1", "st1", "Ahmad Fauzi", "Wali 1", "Syahriah Okt", "Syahriah", 400_000L, 400_000L, "10 Okt 2026", "01 Okt 2026", InvoiceStatus.LUNAS),
            Invoice("inv2", "INV-2", "st1", "Ahmad Fauzi", "Wali 1", "Syahriah Nov", "Syahriah", 400_000L, 150_000L, "10 Nov 2026", "01 Nov 2026", InvoiceStatus.SEBAGIAN),
            Invoice("inv3", "INV-3", "st2", "Siti Aisyah", "Wali 2", "Syahriah Nov", "Syahriah", 400_000L, 0L, "15 Nov 2026", "01 Nov 2026", InvoiceStatus.BELUM_LUNAS)
        )
        val proofs = listOf(
            PaymentProofSubmission(
                id = "p1",
                invoiceId = "inv2",
                invoiceTitle = "Syahriah Nov",
                studentId = "st1",
                studentName = "Ahmad Fauzi",
                guardianName = "Wali 1",
                amount = 250_000L,
                paymentMethod = "DANA Indonesia",
                senderAccountName = "Wali 1",
                transferDate = "19 Nov 2026",
                status = PaymentProofStatus.MENUNGGU_VERIFIKASI,
                submittedAt = "19 Nov 2026"
            ),
            PaymentProofSubmission(
                id = "p2",
                invoiceId = "inv1",
                invoiceTitle = "Syahriah Okt",
                studentId = "st1",
                studentName = "Ahmad Fauzi",
                guardianName = "Wali 1",
                amount = 400_000L,
                paymentMethod = "QRIS DANA",
                senderAccountName = "Wali 1",
                transferDate = "05 Okt 2026",
                status = PaymentProofStatus.DITERIMA,
                submittedAt = "05 Okt 2026"
            )
        )
        val pocketTxs = listOf(
            PocketMoneyTransaction("t1", "st1", "Ahmad Fauzi", PocketMoneyType.IN, 100_000L, "Top Up", "18 Nov 2026", "R1", "Admin"),
            PocketMoneyTransaction("t2", "st1", "Ahmad Fauzi", PocketMoneyType.OUT, 20_000L, "Kantin", "19 Nov 2026", "R2", "Kasir"),
            PocketMoneyTransaction("t3", "st2", "Siti Aisyah", PocketMoneyType.IN, 50_000L, "Top Up", "19 Nov 2026", "R3", "Admin")
        )

        val stats = AttendanceAndPaymentStatsAggregator.aggregate(
            scopeLabel = "Seluruh Santri",
            isPersonalScope = false,
            students = listOf(st1, st2),
            attendanceRecords = attendance,
            madinAttendanceRecords = madinAttendance,
            schoolAttendanceRecords = schoolAttendance,
            invoices = invoices,
            paymentProofs = proofs,
            pocketMoneyTransactions = pocketTxs,
            timeRange = AnalyticsTimeRange.ALL,
            genderFilter = AnalyticsGenderFilter.ALL,
            attendanceChannel = AttendanceSourceChannel.ALL,
            referenceTimeMillis = refTime
        )

        assertEquals(2, stats.filteredStudentCount)
        assertEquals(5, stats.totalAttendanceRecords)
        assertEquals(2, stats.hadirCount)
        assertEquals(1, stats.terlambatCount)
        assertEquals(1, stats.sakitCount)
        assertEquals(1, stats.alpaCount)
        assertEquals(40f, stats.attendanceRatePercent, 0.01f)
        assertEquals(2, stats.dailyAttendanceSeries.size)

        assertEquals(3, stats.totalInvoicesCount)
        assertEquals(1, stats.paidInvoicesCount)
        assertEquals(1, stats.partialInvoicesCount)
        assertEquals(2, stats.unpaidInvoicesCount)
        assertEquals(2, stats.overdueInvoicesCount)
        assertEquals(1_200_000L, stats.totalBilledAmount)
        assertEquals(550_000L, stats.totalPaidAmount)
        assertEquals(650_000L, stats.totalUnpaidAmount)
        assertEquals(650_000L, stats.totalOverdueAmount)
        assertEquals(1, stats.pendingProofsCount)
        assertEquals(250_000L, stats.pendingProofsAmount)
        assertEquals(1, stats.verifiedProofsCount)
        assertEquals(2, stats.paymentTimelineSeries.size)

        assertEquals(150_000L, stats.pocketMoneyInTotal)
        assertEquals(20_000L, stats.pocketMoneyOutTotal)
        assertEquals(2, stats.studentsNeedingAttention.size)
    }

    @Test
    fun aggregate_appliesGenderChannelAndTimeRangeFiltersCorrectly() {
        val stPutra = sampleStudent("st1", "Ahmad", Gender.PUTRA, "1 Ula")
        val stPutri = sampleStudent("st2", "Fatimah", Gender.PUTRI, "1 Wustho")
        val refTime = AttendanceAndPaymentStatsAggregator.parseDateMillis("20 Nov 2026")!!

        val attendance = listOf(
            AttendanceRecord("a1", "st1", "Ahmad", "Subuh", AttendanceStatus.HADIR, "18 Nov 2026"),
            AttendanceRecord("a2", "st1", "Ahmad", "Subuh", AttendanceStatus.ALPA, "01 Okt 2026"),
            AttendanceRecord("a3", "st2", "Fatimah", "Subuh", AttendanceStatus.HADIR, "18 Nov 2026")
        )
        val madin = listOf(
            MadinAttendanceRecord(
                id = "m1",
                studentId = "st1",
                studentName = "Ahmad",
                className = "1 Ula",
                sessionId = "s1",
                sessionName = "Sorogan",
                timeRange = "14:00",
                kitabTitle = "Jurumiyah",
                teacherName = "Ust. Ali",
                status = AttendanceStatus.IZIN,
                date = "18 Nov 2026"
            )
        )
        val invoices = listOf(
            Invoice("inv1", "INV-1", "st1", "Ahmad", "Wali 1", "Syahriah Nov", "Syahriah", 300_000L, 300_000L, "25 Nov 2026", "18 Nov 2026", InvoiceStatus.LUNAS),
            Invoice("inv2", "INV-2", "st2", "Fatimah", "Wali 2", "Syahriah Nov", "Syahriah", 300_000L, 0L, "25 Nov 2026", "18 Nov 2026", InvoiceStatus.BELUM_LUNAS)
        )

        // Filter PUTRA + DAYS_7 + MADIN channel only
        val putraMadin7d = AttendanceAndPaymentStatsAggregator.aggregate(
            scopeLabel = "Santri Putra",
            isPersonalScope = false,
            students = listOf(stPutra, stPutri),
            attendanceRecords = attendance,
            madinAttendanceRecords = madin,
            schoolAttendanceRecords = emptyList(),
            invoices = invoices,
            paymentProofs = emptyList(),
            pocketMoneyTransactions = emptyList(),
            timeRange = AnalyticsTimeRange.DAYS_7,
            genderFilter = AnalyticsGenderFilter.PUTRA,
            attendanceChannel = AttendanceSourceChannel.MADIN,
            referenceTimeMillis = refTime
        )

        assertEquals(1, putraMadin7d.filteredStudentCount)
        assertEquals(1, putraMadin7d.totalAttendanceRecords)
        assertEquals(1, putraMadin7d.izinCount)
        assertEquals(1, putraMadin7d.paidInvoicesCount)
        assertEquals(0, putraMadin7d.unpaidInvoicesCount)
        assertEquals(300_000L, putraMadin7d.totalPaidAmount)

        // Filter PUTRA + DAYS_7 + JAMAAH channel ignores 01 Okt 2026 record
        val putraJamaah7d = AttendanceAndPaymentStatsAggregator.aggregate(
            scopeLabel = "Santri Putra",
            isPersonalScope = false,
            students = listOf(stPutra, stPutri),
            attendanceRecords = attendance,
            madinAttendanceRecords = madin,
            schoolAttendanceRecords = emptyList(),
            invoices = invoices,
            paymentProofs = emptyList(),
            pocketMoneyTransactions = emptyList(),
            timeRange = AnalyticsTimeRange.DAYS_7,
            genderFilter = AnalyticsGenderFilter.PUTRA,
            attendanceChannel = AttendanceSourceChannel.JAMAAH_KEGIATAN,
            referenceTimeMillis = refTime
        )
        assertEquals(1, putraJamaah7d.totalAttendanceRecords)
        assertEquals(1, putraJamaah7d.hadirCount)
        assertEquals(0, putraJamaah7d.alpaCount)
    }

    @Test
    fun aggregate_personalScopeIsolatesGuardianOrStudentData() {
        val myChild = sampleStudent("st1", "Ahmad", Gender.PUTRA)
        val attendance = listOf(
            AttendanceRecord("a1", "st1", "Ahmad", "Subuh", AttendanceStatus.HADIR, "19 Nov 2026"),
            AttendanceRecord("a2", "st2", "Orang Lain", "Subuh", AttendanceStatus.ALPA, "19 Nov 2026")
        )
        val invoices = listOf(
            Invoice("inv1", "INV-1", "st1", "Ahmad", "Wali 1", "Syahriah Nov", "Syahriah", 450_000L, 450_000L, "28 Nov 2026", "01 Nov 2026", InvoiceStatus.LUNAS),
            Invoice("inv2", "INV-2", "st2", "Orang Lain", "Wali 2", "Syahriah Nov", "Syahriah", 450_000L, 0L, "05 Nov 2026", "01 Nov 2026", InvoiceStatus.BELUM_LUNAS)
        )

        val stats = AttendanceAndPaymentStatsAggregator.aggregate(
            scopeLabel = "Ananda Ahmad",
            isPersonalScope = true,
            students = listOf(myChild),
            attendanceRecords = attendance,
            madinAttendanceRecords = emptyList(),
            schoolAttendanceRecords = emptyList(),
            invoices = invoices,
            paymentProofs = emptyList(),
            pocketMoneyTransactions = emptyList()
        )

        assertTrue(stats.isPersonalScope)
        assertEquals(1, stats.totalAttendanceRecords)
        assertEquals(100f, stats.attendanceRatePercent, 0.01f)
        assertEquals(1, stats.totalInvoicesCount)
        assertEquals(450_000L, stats.totalPaidAmount)
        assertEquals(0L, stats.totalUnpaidAmount)
        assertTrue(stats.studentsNeedingAttention.isEmpty())
    }

    @Test
    fun aggregate_handlesEmptyDatasetSafelyAndParsesIndonesianDates() {
        val emptyStats = AttendanceAndPaymentStatsAggregator.aggregate(
            scopeLabel = "Kosong",
            isPersonalScope = false,
            students = emptyList(),
            attendanceRecords = emptyList(),
            madinAttendanceRecords = emptyList(),
            schoolAttendanceRecords = emptyList(),
            invoices = emptyList(),
            paymentProofs = emptyList(),
            pocketMoneyTransactions = emptyList()
        )

        assertFalse(emptyStats.hasAttendanceData)
        assertFalse(emptyStats.hasPaymentData)
        assertEquals(0f, emptyStats.attendanceRatePercent, 0.001f)
        assertEquals(0f, emptyStats.collectionRatePercent, 0.001f)
        assertTrue(emptyStats.dailyAttendanceSeries.isEmpty())
        assertTrue(emptyStats.paymentTimelineSeries.isEmpty())

        assertNotNull(AttendanceAndPaymentStatsAggregator.parseDateMillis("20 Agustus 2026, 08:30 WIB"))
        assertNotNull(AttendanceAndPaymentStatsAggregator.parseDateMillis("2026-11-15"))
        assertNotNull(AttendanceAndPaymentStatsAggregator.parseDateMillis("12 Des 2026"))
    }
}
