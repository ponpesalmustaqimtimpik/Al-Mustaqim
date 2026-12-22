package com.example.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.NotificationImportant
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.ui.theme.*

/**
 * Data model for quick action item in the expandable FAB speed dial.
 */
data class DashboardQuickAction(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val containerColor: Color,
    val iconColor: Color,
    val testTag: String,
    val isAvailable: Boolean = true,
    val onClick: () -> Unit
)

/**
 * Floating Action Button (FAB) Speed Dial for Dashboard.
 * Provides role-aligned quick access:
 * - For Bendahara (TREASURER): Pemberitahuan Umum, Syahriyah, Tunggakan, Uang Saku & Tabungan, Verifikasi Bukti Transfer, Tambah Santri Baru (excludes Buat Surat Izin & Setor Hafalan)
 * - For other roles: Tambah Santri Baru, Catat Pembayaran / Bayar Tagihan, Buat Surat Izin, Setor Hafalan
 */
@Composable
fun DashboardQuickActionFab(
    currentUser: UserProfile,
    onAddNewSantri: () -> Unit,
    onRecordPayment: () -> Unit,
    onCreatePermissionSlip: () -> Unit,
    onAddHafalan: () -> Unit,
    onGeneralNotification: () -> Unit = {},
    onSyahriyahClick: () -> Unit = onRecordPayment,
    onArrearsClick: () -> Unit = onRecordPayment,
    onPocketMoneyClick: () -> Unit = onRecordPayment,
    onVerifyProofClick: () -> Unit = onRecordPayment,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val haptic = com.example.util.rememberHapticFeedback()

    val rotation by animateFloatAsState(
        targetValue = if (expanded) 135f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "fab_rotation"
    )

    val isStaff = currentUser.role == UserRole.SUPER_ADMIN ||
            currentUser.role == UserRole.ADMIN ||
            currentUser.role == UserRole.TREASURER

    val quickActions = remember(
        currentUser.role,
        onAddNewSantri,
        onRecordPayment,
        onCreatePermissionSlip,
        onAddHafalan,
        onGeneralNotification,
        onSyahriyahClick,
        onArrearsClick,
        onPocketMoneyClick,
        onVerifyProofClick
    ) {
        if (currentUser.role == UserRole.TREASURER) {
            listOf(
                DashboardQuickAction(
                    id = "general_notification",
                    title = "Pemberitahuan Umum",
                    subtitle = "Kirim pengumuman umum ke Wali Santri",
                    icon = Icons.Default.Campaign,
                    containerColor = EmeraldPrimary.copy(alpha = 0.2f),
                    iconColor = EmeraldPrimary,
                    testTag = "fab_action_general_notification",
                    isAvailable = true,
                    onClick = onGeneralNotification
                ),
                DashboardQuickAction(
                    id = "syahriyah",
                    title = "Catat Pembayaran",
                    subtitle = "Buka modul tagihan & transaksi keuangan",
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    containerColor = GoldAccent.copy(alpha = 0.2f),
                    iconColor = GoldAccent,
                    testTag = "fab_action_record_payment",
                    isAvailable = true,
                    onClick = onSyahriyahClick
                ),
                DashboardQuickAction(
                    id = "add_santri",
                    title = "Tambah Santri Baru",
                    subtitle = "Registrasi data santri & buat akun wali",
                    icon = Icons.Default.PersonAdd,
                    containerColor = GenZIndigoPrimary.copy(alpha = 0.2f),
                    iconColor = GenZIndigoPrimary,
                    testTag = "fab_action_add_santri",
                    isAvailable = currentUser.role.canAddNewStudent,
                    onClick = onAddNewSantri
                )
            ).filter { it.isAvailable }
        } else {
            listOf(
                DashboardQuickAction(
                    id = "general_notification",
                    title = "Pemberitahuan Umum",
                    subtitle = "Kirim pengumuman & siaran WA ke Wali Santri",
                    icon = Icons.Default.Campaign,
                    containerColor = EmeraldPrimary.copy(alpha = 0.2f),
                    iconColor = EmeraldPrimary,
                    testTag = "fab_action_general_notification",
                    isAvailable = currentUser.role.canAccessBroadcastNotifications,
                    onClick = onGeneralNotification
                ),
                DashboardQuickAction(
                    id = "add_santri",
                    title = "Tambah Santri Baru",
                    subtitle = "Registrasi data santri & buat akun wali",
                    icon = Icons.Default.PersonAdd,
                    containerColor = GenZIndigoPrimary.copy(alpha = 0.2f),
                    iconColor = GenZIndigoPrimary,
                    testTag = "fab_action_add_santri",
                    isAvailable = currentUser.role.canAddNewStudent,
                    onClick = onAddNewSantri
                ),
                DashboardQuickAction(
                    id = "record_payment",
                    title = if (isStaff) "Catat Pembayaran" else "Bayar Tagihan",
                    subtitle = if (isStaff) "Input tagihan / catat kas syahriyah" else "Konfirmasi tagihan & bayar online",
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    containerColor = GoldAccent.copy(alpha = 0.2f),
                    iconColor = GoldAccent,
                    testTag = "fab_action_record_payment",
                    isAvailable = true,
                    onClick = onRecordPayment
                ),
                DashboardQuickAction(
                    id = "create_permission",
                    title = "Buat Surat Izin",
                    subtitle = "Pengajuan izin santri pulang / sambangan",
                    icon = Icons.AutoMirrored.Filled.FactCheck,
                    containerColor = DanaBlue.copy(alpha = 0.2f),
                    iconColor = DanaBlue,
                    testTag = "fab_action_create_permission",
                    isAvailable = currentUser.role.canSubmitLeaveRequests,
                    onClick = onCreatePermissionSlip
                ),
                DashboardQuickAction(
                    id = "add_hafalan",
                    title = "Setor Hafalan",
                    subtitle = "Catat ziyadah hafalan Al-Qur'an",
                    icon = Icons.AutoMirrored.Filled.MenuBook,
                    containerColor = GenZPurple.copy(alpha = 0.2f),
                    iconColor = GenZPurple,
                    testTag = "fab_action_setor_hafalan",
                    isAvailable = currentUser.role != UserRole.TREASURER,
                    onClick = onAddHafalan
                )
            ).filter { it.isAvailable }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomEnd
    ) {
        // Scrim overlay to dismiss when expanded
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        expanded = false
                    }
                    .testTag("dashboard_fab_scrim")
            )
        }

        // Action items column + Main FAB
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(end = 16.dp, bottom = 16.dp, top = 8.dp)
                .testTag("dashboard_speed_dial_container"),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.Bottom
        ) {
            // Speed dial actions list (scrollable in horizontal/landscape mode so it never clips)
            AnimatedVisibility(
                visible = expanded,
                modifier = Modifier.weight(1f, fill = false),
                enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }) + expandVertically(),
                exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 }) + shrinkVertically()
            ) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 10.dp)
                ) {
                    quickActions.forEach { action ->
                        QuickActionItemPill(
                            action = action,
                            onExecute = {
                                haptic()
                                expanded = false
                                action.onClick()
                            }
                        )
                    }
                }
            }

            // Main FAB
            FloatingActionButton(
                onClick = {
                    haptic()
                    expanded = !expanded
                },
                containerColor = GenZIndigoPrimary,
                contentColor = Color.White,
                shape = CircleShape,
                elevation = FloatingActionButtonDefaults.elevation(
                    defaultElevation = 6.dp,
                    pressedElevation = 10.dp
                ),
                modifier = Modifier
                    .size(56.dp)
                    .shadow(8.dp, CircleShape)
                    .testTag("dashboard_quick_action_fab")
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = if (expanded) "Tutup Menu Aksi Cepat" else "Buka Menu Aksi Cepat (FAB)",
                    modifier = Modifier
                        .size(28.dp)
                        .rotate(rotation)
                )
            }
        }
    }
}

@Composable
private fun QuickActionItemPill(
    action: DashboardQuickAction,
    onExecute: () -> Unit
) {
    Surface(
        onClick = onExecute,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = action.iconColor.copy(alpha = 0.25f)
        ),
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .testTag(action.testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp)
        ) {
            Text(
                text = action.title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(action.containerColor)
                    .border(1.dp, action.iconColor.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = action.icon,
                    contentDescription = action.title,
                    tint = action.iconColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
