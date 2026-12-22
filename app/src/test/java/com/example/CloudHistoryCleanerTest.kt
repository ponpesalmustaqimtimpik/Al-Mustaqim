package com.example

import com.example.data.model.Gender
import com.example.data.model.Student
import com.example.data.model.StudentRfidCard
import com.example.data.repository.CloudHistoryCleaner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudHistoryCleanerTest {

    @Test
    fun historyCollections_preserveStaticMasterAndAuthCollections() {
        val protectedCollections = setOf(
            "users",
            "teachers",
            "kitab_list",
            "madin_classes",
            "dorm_rooms",
            "institution_settings",
            "wa_message_templates",
            "consulate_regions",
            "mudik_fleets"
        )

        val topLevelSet = CloudHistoryCleaner.HISTORY_TOP_LEVEL_COLLECTIONS.toSet()
        val subSet = CloudHistoryCleaner.HISTORY_PESANTREN_SUBCOLLECTIONS.toSet()

        protectedCollections.forEach { masterCol ->
            assertFalse("Master collection '$masterCol' must never be in history wipe list", masterCol in topLevelSet)
            assertFalse("Master collection '$masterCol' must never be in subcollection wipe list", masterCol in subSet)
        }
        assertFalse("sync_devices must not be blindly deleted; replaced with clean V2 snapshot instead", "sync_devices" in topLevelSet)
    }

    @Test
    fun resolveTargetCollections_respectsIncludeStudentsFlag() {
        val historyOnlyTop = CloudHistoryCleaner.resolveTargetTopLevelCollections(includeStudents = false)
        assertFalse("students" in historyOnlyTop)
        assertFalse("santri" in historyOnlyTop)
        assertFalse("rfid_cards" in historyOnlyTop)
        assertTrue("attendance_records" in historyOnlyTop)
        assertTrue("pocket_money_transactions" in historyOnlyTop)

        val fullWipeTop = CloudHistoryCleaner.resolveTargetTopLevelCollections(includeStudents = true)
        assertTrue("students" in fullWipeTop)
        assertTrue("santri" in fullWipeTop)
        assertTrue("rfid_cards" in fullWipeTop)
        assertEquals(
            CloudHistoryCleaner.HISTORY_TOP_LEVEL_COLLECTIONS.size + CloudHistoryCleaner.STUDENT_TOP_LEVEL_COLLECTIONS.size,
            fullWipeTop.size
        )

        val historyOnlySub = CloudHistoryCleaner.resolveTargetPesantrenSubcollections(includeStudents = false)
        assertFalse("students" in historyOnlySub)
        assertFalse("student_pocket_money_limits" in historyOnlySub)
        assertTrue("discipline_notifications" in historyOnlySub)

        val fullWipeSub = CloudHistoryCleaner.resolveTargetPesantrenSubcollections(includeStudents = true)
        assertTrue("students" in fullWipeSub)
        assertTrue("student_pocket_money_limits" in fullWipeSub)
        assertEquals(
            CloudHistoryCleaner.HISTORY_PESANTREN_SUBCOLLECTIONS.size + CloudHistoryCleaner.STUDENT_PESANTREN_SUBCOLLECTIONS.size,
            fullWipeSub.size
        )
    }

    @Test
    fun resetStudentTransactionalFields_clearsBalancesAndHafalanButKeepsProfile() {
        val student = Student(
            id = "st_01",
            nis = "2026001",
            nisn = "0099112233",
            fullName = "Muhammad Fadhil",
            nickName = "Fadhil",
            gender = Gender.PUTRA,
            birthPlaceDate = "Semarang, 10 Mei 2012",
            address = "Timpik, Susukan",
            classId = "cls_01",
            className = "Kelas 1 Ula",
            roomName = "Kamar Abu Bakar",
            halaqahGroup = "Halaqah A",
            guardianId = "grd_01",
            guardianName = "Bapak Ahmad",
            guardianPhone = "08123456789",
            guardianRelation = "Ayah",
            entryYear = "2026",
            currentJuz = 12.5,
            pocketMoney = 250_000L,
            debtAmount = 75_000L
        )

        val cleaned = CloudHistoryCleaner.resetStudentTransactionalFields(listOf(student)).single()

        assertEquals(0L, cleaned.pocketMoney)
        assertEquals(0L, cleaned.debtAmount)
        assertEquals(0.0, cleaned.currentJuz, 0.0001)

        // Profil identitas santri tetap utuh
        assertEquals("st_01", cleaned.id)
        assertEquals("2026001", cleaned.nis)
        assertEquals("Muhammad Fadhil", cleaned.fullName)
        assertEquals("Kelas 1 Ula", cleaned.className)
        assertEquals("Kamar Abu Bakar", cleaned.roomName)
        assertEquals("08123456789", cleaned.guardianPhone)
    }

    @Test
    fun resetRfidCardTransactionalFields_clearsDailySpendAndPreservesCardConfig() {
        val card = StudentRfidCard(
            cardId = "card_01",
            studentId = "st_01",
            studentName = "Muhammad Fadhil",
            studentNis = "2026001",
            dailySpendingLimit = 30_000L,
            singleTransactionLimit = 15_000L,
            todaySpentAmount = 22_000L,
            lastSpentDate = "2026-12-02",
            isBlocked = false,
            rfidUid = "AA:BB:CC:DD",
            pinHash = "4321",
            allowCanteen = true,
            allowCooperative = false,
            allowLaundry = true,
            lastLowBalanceNotifiedAmount = 10_000L,
            lastTransactionAt = "2026-12-02 10:15"
        )

        val reset = CloudHistoryCleaner.resetRfidCardTransactionalFields(mapOf("st_01" to card))["st_01"]!!

        assertEquals(0L, reset.todaySpentAmount)
        assertEquals("", reset.lastSpentDate)
        assertEquals(0L, reset.lastLowBalanceNotifiedAmount)
        assertEquals("-", reset.lastTransactionAt)

        // Konfigurasi kartu tetap utuh
        assertEquals("AA:BB:CC:DD", reset.rfidUid)
        assertEquals("4321", reset.pinHash)
        assertEquals(30_000L, reset.dailySpendingLimit)
        assertEquals(15_000L, reset.singleTransactionLimit)
        assertFalse(reset.allowCooperative)
        assertTrue(reset.allowCanteen)
    }
}
