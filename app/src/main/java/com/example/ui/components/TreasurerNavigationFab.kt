package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.UserRole
import com.example.ui.MainNavigationTab
import com.example.ui.SimpUiState
import com.example.ui.theme.StatusSuccess

/**
 * State tampilan FloatingActionButton berbasis rute navigasi khusus untuk peran Bendahara (TREASURER).
 */
sealed interface TreasurerFabUiState {
    data object Hidden : TreasurerFabUiState

    data class Visible(
        val label: String,
        val contentDescription: String,
        val testTag: String,
        val isExtended: Boolean
    ) : TreasurerFabUiState
}

/**
 * Menentukan apakah ada layar penuh / dialog modal aktif yang harus menyembunyikan FAB melayang.
 */
fun SimpUiState.hasBlockingFabOverlay(): Boolean =
    showAddStudentDialog ||
        showMonthlyFeeTariffAdminScreen ||
        showGlobalSearchDialog ||
        showRoleNotificationDialog ||
        showRoleSwitcher ||
        showCredentialManagerDialog ||
        showFirestoreAccountDialog ||
        showCreateInvoiceDialog ||
        showManualTransferInputDialog ||
        showMonthlyFeeConfigDialog ||
        showCanteenTerminalDialog ||
        showUploadProofDialog ||
        selectedStudentDetail != null ||
        selectedInvoiceForPayment != null ||
        activeReceipt != null ||
        selectedStudentForRfidSettings != null ||
        selectedStudentForQrPayment != null ||
        selectedInvoiceForReminderNotification != null

/**
 * Pure state resolver untuk visibilitas & mode tampilan FAB khusus peran Bendahara (TREASURER)
 * berdasarkan rute navigasi saat ini (`currentTab`) serta kondisi overlay/modal.
 *
 * Aturan rute:
 * - [MainNavigationTab.FINANCE]: Tampil melayang sebagai Extended FAB (+ Santri Baru) agar tidak berulang di setiap sub-tab keuangan.
 * - [MainNavigationTab.STUDENTS]: Tampil melayang sebagai Extended FAB (+ Santri Baru) untuk pendaftaran santri baru.
 * - [MainNavigationTab.DASHBOARD]: Disembunyikan karena Dashboard sudah memiliki [DashboardQuickActionFab] Speed Dial khusus Bendahara.
 * - Rute lain (Laporan, Pengaturan, Pemberitahuan, Mudik, Dapur, dll.) & semua peran non-Bendahara: Disembunyikan.
 */
fun resolveTreasurerFabState(
    role: UserRole,
    currentTab: MainNavigationTab,
    hasBlockingOverlay: Boolean = false
): TreasurerFabUiState {
    if (role != UserRole.TREASURER || !role.canAddNewStudent || hasBlockingOverlay) {
        return TreasurerFabUiState.Hidden
    }

    return when (currentTab) {
        MainNavigationTab.FINANCE -> TreasurerFabUiState.Visible(
            label = "+ Santri Baru",
            contentDescription = "Tambah Santri Baru",
            testTag = "finance_add_new_student_button",
            isExtended = true
        )
        MainNavigationTab.STUDENTS -> TreasurerFabUiState.Visible(
            label = "+ Santri Baru",
            contentDescription = "Tambah Santri Baru",
            testTag = "add_student_button",
            isExtended = true
        )
        MainNavigationTab.DASHBOARD,
        MainNavigationTab.EDUCATION,
        MainNavigationTab.ATTENDANCE,
        MainNavigationTab.HEALTH_DESK,
        MainNavigationTab.DISCIPLINE,
        MainNavigationTab.LAUNDRY,
        MainNavigationTab.PIKET_SAMBANGAN,
        MainNavigationTab.BILLING_PROOF,
        MainNavigationTab.NOTIFICATION_SETTINGS,
        MainNavigationTab.ANNOUNCEMENTS,
        MainNavigationTab.ADMIN_MASTER_DATA,
        MainNavigationTab.ADMIN_AUDIT_LOG,
        MainNavigationTab.ADMIN_BACKUP,
        MainNavigationTab.SUPER_ADMIN_USER_MANAGEMENT,
        MainNavigationTab.REPORTS,
        MainNavigationTab.SETTINGS,
        MainNavigationTab.DORMITORY,
        MainNavigationTab.MADIN_EVALUATION,
        MainNavigationTab.MUDIK_MANAGEMENT,
        MainNavigationTab.DAPUR_SANTRI,
        MainNavigationTab.ANALYTICS_DASHBOARD,
        MainNavigationTab.PPDB -> TreasurerFabUiState.Hidden
    }
}

/**
 * FloatingActionButton terpusat di Scaffold utama yang secara dinamis menyesuaikan visibilitas
 * dan transisi animasinya berdasarkan state rute navigasi saat ini untuk peran Bendahara.
 */
@Composable
fun TreasurerRouteAwareFab(
    role: UserRole,
    uiState: SimpUiState,
    onAddNewStudentClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasBlockingOverlay = uiState.hasBlockingFabOverlay()
    val fabState = remember(role, uiState.currentTab, hasBlockingOverlay) {
        resolveTreasurerFabState(
            role = role,
            currentTab = uiState.currentTab,
            hasBlockingOverlay = hasBlockingOverlay
        )
    }

    val visibleState = fabState as? TreasurerFabUiState.Visible

    AnimatedVisibility(
        visible = visibleState != null,
        enter = fadeIn(animationSpec = tween(durationMillis = 180)) +
            scaleIn(initialScale = 0.85f, animationSpec = tween(durationMillis = 200)),
        exit = fadeOut(animationSpec = tween(durationMillis = 150)) +
            scaleOut(targetScale = 0.85f, animationSpec = tween(durationMillis = 160)),
        modifier = modifier
    ) {
        val currentVisible = visibleState ?: return@AnimatedVisibility
        ExtendedFloatingActionButton(
            onClick = onAddNewStudentClick,
            expanded = currentVisible.isExtended,
            icon = {
                Icon(
                    imageVector = Icons.Default.PersonAdd,
                    contentDescription = currentVisible.contentDescription,
                    modifier = Modifier.size(18.dp)
                )
            },
            text = {
                Text(
                    text = currentVisible.label,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    maxLines = 1
                )
            },
            containerColor = StatusSuccess,
            contentColor = Color.White,
            shape = RoundedCornerShape(16.dp),
            elevation = FloatingActionButtonDefaults.elevation(
                defaultElevation = 6.dp,
                pressedElevation = 8.dp
            ),
            modifier = Modifier.testTag(currentVisible.testTag)
        )
    }
}
