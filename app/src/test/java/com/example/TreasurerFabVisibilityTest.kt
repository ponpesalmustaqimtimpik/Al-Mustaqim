package com.example

import com.example.data.model.UserRole
import com.example.ui.MainNavigationTab
import com.example.ui.SimpUiState
import com.example.ui.components.TreasurerFabUiState
import com.example.ui.components.hasBlockingFabOverlay
import com.example.ui.components.resolveTreasurerFabState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TreasurerFabVisibilityTest {

    @Test
    fun treasurerFab_visibleOnlyOnFinanceAndStudentsRoutes() {
        val financeState = resolveTreasurerFabState(
            role = UserRole.TREASURER,
            currentTab = MainNavigationTab.FINANCE
        )
        assertTrue(financeState is TreasurerFabUiState.Visible)
        financeState as TreasurerFabUiState.Visible
        assertEquals("+ Santri Baru", financeState.label)
        assertEquals("finance_add_new_student_button", financeState.testTag)
        assertTrue(financeState.isExtended)

        val studentsState = resolveTreasurerFabState(
            role = UserRole.TREASURER,
            currentTab = MainNavigationTab.STUDENTS
        )
        assertTrue(studentsState is TreasurerFabUiState.Visible)
        studentsState as TreasurerFabUiState.Visible
        assertEquals("+ Santri Baru", studentsState.label)
        assertEquals("add_student_button", studentsState.testTag)
        assertTrue(studentsState.isExtended)
    }

    @Test
    fun treasurerFab_hiddenOnDashboardAndOtherNonStudentFinanceRoutes() {
        val hiddenTabs = listOf(
            MainNavigationTab.DASHBOARD,
            MainNavigationTab.REPORTS,
            MainNavigationTab.ANNOUNCEMENTS,
            MainNavigationTab.SETTINGS,
            MainNavigationTab.NOTIFICATION_SETTINGS,
            MainNavigationTab.MUDIK_MANAGEMENT,
            MainNavigationTab.DAPUR_SANTRI
        )

        hiddenTabs.forEach { tab ->
            val state = resolveTreasurerFabState(
                role = UserRole.TREASURER,
                currentTab = tab
            )
            assertEquals("Expected FAB hidden on $tab", TreasurerFabUiState.Hidden, state)
        }
    }

    @Test
    fun treasurerFab_hiddenWhenBlockingOverlayIsOpen() {
        val baseState = SimpUiState(currentTab = MainNavigationTab.FINANCE)
        assertFalse(baseState.hasBlockingFabOverlay())

        val addStudentOverlay = baseState.copy(showAddStudentDialog = true)
        assertTrue(addStudentOverlay.hasBlockingFabOverlay())
        assertEquals(
            TreasurerFabUiState.Hidden,
            resolveTreasurerFabState(
                role = UserRole.TREASURER,
                currentTab = addStudentOverlay.currentTab,
                hasBlockingOverlay = addStudentOverlay.hasBlockingFabOverlay()
            )
        )

        val tariffOverlay = baseState.copy(showMonthlyFeeTariffAdminScreen = true)
        assertTrue(tariffOverlay.hasBlockingFabOverlay())
        assertEquals(
            TreasurerFabUiState.Hidden,
            resolveTreasurerFabState(
                role = UserRole.TREASURER,
                currentTab = tariffOverlay.currentTab,
                hasBlockingOverlay = tariffOverlay.hasBlockingFabOverlay()
            )
        )
    }

    @Test
    fun treasurerFab_alwaysHiddenForNonTreasurerRoles() {
        val nonTreasurerRoles = UserRole.entries.filter { it != UserRole.TREASURER }
        val activeRoutes = listOf(MainNavigationTab.FINANCE, MainNavigationTab.STUDENTS, MainNavigationTab.DASHBOARD)

        nonTreasurerRoles.forEach { role ->
            activeRoutes.forEach { tab ->
                assertEquals(
                    "Expected FAB hidden for $role on $tab",
                    TreasurerFabUiState.Hidden,
                    resolveTreasurerFabState(role = role, currentTab = tab)
                )
            }
        }
    }
}
