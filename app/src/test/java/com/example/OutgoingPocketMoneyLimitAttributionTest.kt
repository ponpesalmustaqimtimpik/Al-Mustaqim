package com.example

import com.example.data.model.PocketMoneyControlPolicyConfig
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.PocketMoneyType
import com.example.data.model.UserRole
import com.example.data.model.computeThisWeekOutgoingSpending
import com.example.data.model.computeThisWeekOutgoingSpendingByStudent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class OutgoingPocketMoneyLimitAttributionTest {

    @Test
    fun `setter role labels normalize cleanly for Wali Santri, Pengurus, Bendahara, and Super Admin`() {
        assertEquals(
            "Wali Santri",
            PocketMoneyControlPolicyConfig.normalizeSetterRoleLabel(roleEnum = UserRole.GUARDIAN)
        )
        assertEquals(
            "Pengurus",
            PocketMoneyControlPolicyConfig.normalizeSetterRoleLabel(roleEnum = UserRole.STUDENT_OFFICER)
        )
        assertEquals(
            "Bendahara",
            PocketMoneyControlPolicyConfig.normalizeSetterRoleLabel(roleEnum = UserRole.TREASURER)
        )
        assertEquals(
            "Super Admin",
            PocketMoneyControlPolicyConfig.normalizeSetterRoleLabel(roleEnum = UserRole.SUPER_ADMIN)
        )
    }

    @Test
    fun `resolvedSetterDisplayLine shows role, actor name, and timestamp cleanly`() {
        val waliPolicy = PocketMoneyControlPolicyConfig(
            normalDailyLimit = 10_000L,
            weeklySpendingLimit = 25_000L,
            isCustomGuardianWeeklyLimit = true,
            limitSetByRole = "Wali Santri",
            limitSetByName = "Bpk. H. Sulaiman",
            limitUpdatedAt = "30 Nov 2026, 09:15"
        )
        assertEquals("Wali Santri", waliPolicy.resolvedSetterRoleLabel())
        assertEquals(
            "Ditetapkan Wali Santri (Bpk. H. Sulaiman) • 30 Nov 2026, 09:15",
            waliPolicy.resolvedSetterDisplayLine()
        )

        val pengurusPolicy = PocketMoneyControlPolicyConfig(
            normalDailyLimit = 12_000L,
            weeklySpendingLimit = 30_000L,
            limitSetByRole = "Pengurus Santri",
            limitSetByName = "Ust. Hasan"
        )
        assertEquals("Pengurus", pengurusPolicy.resolvedSetterRoleLabel())
        assertEquals("Ditetapkan Pengurus (Ust. Hasan)", pengurusPolicy.resolvedSetterDisplayLine())

        val bendaharaPolicy = PocketMoneyControlPolicyConfig(
            normalDailyLimit = 15_000L,
            weeklySpendingLimit = 35_000L,
            limitSetByRole = "Bendahara",
            limitSetByName = "Ustadzah Diyah"
        )
        assertEquals("Bendahara", bendaharaPolicy.resolvedSetterRoleLabel())
        assertEquals("Ditetapkan Bendahara (Ustadzah Diyah)", bendaharaPolicy.resolvedSetterDisplayLine())

        val superAdminPolicy = PocketMoneyControlPolicyConfig(
            normalDailyLimit = 20_000L,
            weeklySpendingLimit = 40_000L,
            limitSetByRole = "Super Admin",
            limitSetByName = "Den Bagus Widodo"
        )
        assertEquals("Super Admin", superAdminPolicy.resolvedSetterRoleLabel())
        assertEquals("Ditetapkan Super Admin (Den Bagus Widodo)", superAdminPolicy.resolvedSetterDisplayLine())

        val defaultPolicy = PocketMoneyControlPolicyConfig()
        assertEquals("Standar Pesantren", defaultPolicy.resolvedSetterRoleLabel())
    }

    @Test
    fun `resolvedWeeklyLimitStatusLabel distinguishes Wali Santri, staff roles, and default standard`() {
        val waliPolicy = PocketMoneyControlPolicyConfig(
            weeklySpendingLimit = 25_000L,
            isCustomGuardianWeeklyLimit = true,
            limitSetByRole = "Wali Santri"
        )
        assertEquals(
            PocketMoneyControlPolicyConfig.CUSTOM_GUARDIAN_WEEKLY_LIMIT_STATUS_LABEL,
            waliPolicy.resolvedWeeklyLimitStatusLabel()
        )

        val pengurusPolicy = PocketMoneyControlPolicyConfig(
            weeklySpendingLimit = 35_000L,
            isCustomGuardianWeeklyLimit = false,
            limitSetByRole = "Pengurus"
        )
        assertEquals("Ditetapkan oleh Pengurus", pengurusPolicy.resolvedWeeklyLimitStatusLabel())

        val bendaharaPolicy = PocketMoneyControlPolicyConfig(
            weeklySpendingLimit = 35_000L,
            isCustomGuardianWeeklyLimit = false,
            limitSetByRole = "Bendahara"
        )
        assertEquals("Ditetapkan oleh Bendahara", bendaharaPolicy.resolvedWeeklyLimitStatusLabel())

        val superAdminPolicy = PocketMoneyControlPolicyConfig(
            weeklySpendingLimit = 35_000L,
            isCustomGuardianWeeklyLimit = false,
            limitSetByRole = "Super Admin"
        )
        assertEquals("Ditetapkan oleh Super Admin", superAdminPolicy.resolvedWeeklyLimitStatusLabel())

        val defaultPolicy = PocketMoneyControlPolicyConfig()
        assertEquals(
            PocketMoneyControlPolicyConfig.STANDARD_WEEKLY_LIMIT_STATUS_LABEL,
            defaultPolicy.resolvedWeeklyLimitStatusLabel()
        )
    }

    @Test
    fun `role permissions match Wali Santri own child and Pengurus, Bendahara, Super Admin`() {
        assertTrue(UserRole.SUPER_ADMIN.canConfigurePocketMoneyLimits)
        assertTrue(UserRole.TREASURER.canConfigurePocketMoneyLimits)
        assertTrue(UserRole.STUDENT_OFFICER.canConfigurePocketMoneyLimits)
        assertFalse(UserRole.GUARDIAN.canConfigurePocketMoneyLimits)
        assertTrue(UserRole.GUARDIAN.canSetOwnChildPocketMoneyLimit)
        assertFalse(UserRole.STUDENT.canConfigurePocketMoneyLimits)
        assertFalse(UserRole.STUDENT.canSetOwnChildPocketMoneyLimit)
    }

    @Test
    fun `computeThisWeekOutgoingSpending sums only current week active OUT transactions`() {
        val wednesdayCal = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 25, 10, 0, 0) // Wednesday
        }
        val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val mondayDate = (wednesdayCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -2) }.time
        val prevWeekSundayDate = (wednesdayCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -3) }.time

        val txs = listOf(
            PocketMoneyTransaction(
                id = "tx_1",
                studentId = "st_1",
                studentName = "Ahmad",
                amount = 10_000L,
                type = PocketMoneyType.OUT,
                date = "${isoFmt.format(wednesdayCal.time)} 08:00",
                categoryPurpose = "Jajan Kantin",
                recordedBy = "Bendahara",
                referenceNo = "REF-1"
            ),
            PocketMoneyTransaction(
                id = "tx_2",
                studentId = "st_1",
                studentName = "Ahmad",
                amount = 15_000L,
                type = PocketMoneyType.OUT,
                date = "${isoFmt.format(mondayDate)} 19:00",
                categoryPurpose = "Potongan Senin",
                recordedBy = "Bendahara",
                referenceNo = "REF-2"
            ),
            PocketMoneyTransaction(
                id = "tx_3_deposit_ignored",
                studentId = "st_1",
                studentName = "Ahmad",
                amount = 50_000L,
                type = PocketMoneyType.IN,
                date = "${isoFmt.format(wednesdayCal.time)} 09:00",
                categoryPurpose = "Setoran Wali",
                recordedBy = "Wali",
                referenceNo = "REF-3"
            ),
            PocketMoneyTransaction(
                id = "tx_4_prev_week_ignored",
                studentId = "st_1",
                studentName = "Ahmad",
                amount = 20_000L,
                type = PocketMoneyType.OUT,
                date = "${isoFmt.format(prevWeekSundayDate)} 12:00",
                categoryPurpose = "Minggu Lalu",
                recordedBy = "Bendahara",
                referenceNo = "REF-4"
            ),
            PocketMoneyTransaction(
                id = "tx_5_archived_ignored",
                studentId = "st_1",
                studentName = "Ahmad",
                amount = 8_000L,
                type = PocketMoneyType.OUT,
                date = "${isoFmt.format(wednesdayCal.time)} 07:00",
                categoryPurpose = "Arsip",
                recordedBy = "Bendahara",
                referenceNo = "REF-5",
                isArchivedDepleted = true
            )
        )

        val single = computeThisWeekOutgoingSpending("st_1", txs, wednesdayCal.time)
        assertEquals(25_000L, single)

        val map = computeThisWeekOutgoingSpendingByStudent(txs, wednesdayCal.time)
        assertEquals(25_000L, map["st_1"])
    }
}
