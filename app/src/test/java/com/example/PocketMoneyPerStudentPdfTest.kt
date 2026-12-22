package com.example

import com.example.data.model.Gender
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.PocketMoneyType
import com.example.data.model.Student
import com.example.util.FinancePdfGenerator
import com.example.util.PdfReportGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PocketMoneyPerStudentPdfTest {

    private fun sampleStudent(
        id: String = "st_01",
        nis: String = "2026/01/001",
        name: String = "Ahmad Fauzi / Putra",
        pocketMoney: Long = 50_000L
    ) = Student(
        id = id,
        nis = nis,
        nisn = "0099112233",
        fullName = name,
        nickName = "Fauzi",
        gender = Gender.PUTRA,
        birthPlaceDate = "Semarang, 01 Januari 2012",
        address = "Dsn. Timpik, Kec. Susukan, Kab. Semarang",
        classId = "cls_01",
        className = "Kelas 1 Ula",
        roomId = "room_01",
        roomName = "Kamar Abu Bakar",
        halaqahGroup = "Halaqah A",
        guardianId = "grd_01",
        guardianName = "Bpk. H. Sulaiman",
        guardianRelation = "Ayah",
        guardianPhone = "081234567890",
        entryYear = "2025",
        pocketMoney = pocketMoney
    )

    @Test
    fun buildPocketMoneyReportModel_strictlyScopesTransactionsToSelectedStudent() {
        val targetStudent = sampleStudent(id = "st_01", nis = "2026.01.001", name = "Ahmad Fauzi")
        val allTransactions = listOf(
            PocketMoneyTransaction(
                id = "tx_1",
                studentId = "st_01",
                studentName = "Ahmad Fauzi",
                type = PocketMoneyType.IN,
                amount = 100_000L,
                categoryPurpose = "Setoran Wali",
                date = "01 Nov 2026, 08:00",
                referenceNo = "REF-001",
                recordedBy = "Bendahara"
            ),
            PocketMoneyTransaction(
                id = "tx_2",
                studentId = "st_01",
                studentName = "Ahmad Fauzi",
                type = PocketMoneyType.OUT,
                amount = 20_000L,
                categoryPurpose = "Jatah Malam Senin",
                date = "02 Nov 2026, 19:00",
                referenceNo = "REF-002",
                recordedBy = "Bendahara"
            ),
            PocketMoneyTransaction(
                id = "tx_other",
                studentId = "st_99",
                studentName = "Santri Lain",
                type = PocketMoneyType.IN,
                amount = 500_000L,
                categoryPurpose = "Setoran Wali Lain",
                date = "02 Nov 2026, 10:00",
                referenceNo = "REF-999",
                recordedBy = "Bendahara"
            )
        )

        val model = FinancePdfGenerator.buildPocketMoneyReportModel(
            transactions = allTransactions,
            month = "November 2026",
            student = targetStudent,
            dailyLimit = 10_000L,
            weeklyLimit = 35_000L
        )

        assertEquals(2, model.transactions.size)
        assertTrue(model.transactions.all { it.studentId == "st_01" })
        assertEquals(100_000L, model.totalIn)
        assertEquals(20_000L, model.totalOut)
        assertEquals(80_000L, model.currentBalance)
        assertEquals(10_000L, model.dailyLimit)
        assertEquals(35_000L, model.weeklyLimit)
        assertTrue(model.fileName.startsWith("Laporan_Uang_Saku_2026.01.001_Ahmad_Fauzi"))
        assertTrue(model.fileName.endsWith(".pdf"))
    }

    @Test
    fun buildPocketMoneyReportModel_handlesEmptyTransactionsWithInitialBalanceSafely() {
        val targetStudent = sampleStudent(id = "st_02", nis = "2026/02/002", name = "Siti Aisyah", pocketMoney = 75_000L)

        val model = FinancePdfGenerator.buildPocketMoneyReportModel(
            transactions = emptyList(),
            month = "November 2026",
            student = targetStudent
        )

        assertTrue(model.transactions.isEmpty())
        assertEquals(75_000L, model.totalIn)
        assertEquals(0L, model.totalOut)
        assertEquals(75_000L, model.currentBalance)
        assertEquals(0L, model.totalPendingDebt)
        assertFalse(model.fileName.contains("/"))
        assertFalse(model.fileName.contains(" "))
        assertTrue(model.fileName.endsWith(".pdf"))
    }

    @Test
    fun sanitizeFileName_handlesBlankAndUnsafeSymbols() {
        assertEquals("dokumen", PdfReportGenerator.sanitizeFileName("   ///   "))
        assertEquals("Ahmad_Fauzi_2026", PdfReportGenerator.sanitizeFileName("Ahmad / Fauzi : 2026"))
    }
}
