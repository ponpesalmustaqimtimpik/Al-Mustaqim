package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleanHands
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fastfood
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.GuardrailStatusLevel
import com.example.data.model.PocketMoneyControlPolicyConfig
import com.example.data.model.PocketMoneySpendingCategory
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.ScheduledDeductionScheme
import com.example.data.model.ShortageHandlingPolicy
import com.example.data.model.SpendingGuardrailEvaluation
import com.example.data.model.Student
import com.example.data.model.UserRole
import com.example.data.model.calculateSpendingCategoryBreakdown
import com.example.data.repository.SimpRepository
import com.example.ui.theme.DanaBlue
import com.example.ui.theme.DanaBlueContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GenZCyan
import com.example.ui.theme.GenZCyanContainer
import com.example.ui.theme.GenZPink
import com.example.ui.theme.GenZPinkContainer
import com.example.ui.theme.GenZPurple
import com.example.ui.theme.GenZPurpleContainer
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.SlateSurfaceVariant
import com.example.ui.theme.StatusDeductedGreen
import com.example.ui.theme.StatusDeductedGreenContainer
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.StatusPendingOrangeContainer
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningContainer
import com.example.ui.theme.TextTertiary

fun spendingCategoryIcon(category: PocketMoneySpendingCategory): ImageVector = when (category) {
    PocketMoneySpendingCategory.KONSUMSI_JAJAN -> Icons.Default.Fastfood
    PocketMoneySpendingCategory.POTONGAN_TERJADWAL -> Icons.Default.EventRepeat
    PocketMoneySpendingCategory.PERLENGKAPAN_PRIBADI -> Icons.Default.CleanHands
    PocketMoneySpendingCategory.PENDIDIKAN_ATK -> Icons.AutoMirrored.Filled.MenuBook
    PocketMoneySpendingCategory.KESEHATAN_KEBERSIHAN -> Icons.Default.MedicalServices
    PocketMoneySpendingCategory.KEGIATAN_SOSIAL -> Icons.Default.Groups
}

fun spendingCategoryAccent(category: PocketMoneySpendingCategory): Color = when (category) {
    PocketMoneySpendingCategory.POTONGAN_TERJADWAL -> GoldAccent
    PocketMoneySpendingCategory.KESEHATAN_KEBERSIHAN -> StatusDeductedGreen
    PocketMoneySpendingCategory.PERLENGKAPAN_PRIBADI -> DanaBlue
    PocketMoneySpendingCategory.PENDIDIKAN_ATK -> EmeraldPrimary
    PocketMoneySpendingCategory.KEGIATAN_SOSIAL -> GoldAccent
    PocketMoneySpendingCategory.KONSUMSI_JAJAN -> StatusWarning
}

private fun formatShortRupiah(amount: Long): String {
    return if (amount >= 1_000L && amount % 1_000L == 0L) {
        "Rp ${amount / 1_000L}rb"
    } else {
        SimpRepository.formatRupiah(amount)
    }
}

private data class LimitSetterVisualStyle(
    val roleLabel: String,
    val badgeText: String,
    val authorityDescription: String,
    val accentColor: Color,
    val containerColor: Color,
    val icon: ImageVector
)

private fun resolveLimitSetterVisualStyle(roleLabel: String): LimitSetterVisualStyle = when (roleLabel) {
    PocketMoneyControlPolicyConfig.ROLE_LABEL_GUARDIAN -> LimitSetterVisualStyle(
        roleLabel = roleLabel,
        badgeText = "Wali Santri",
        authorityDescription = "Ditetapkan Khusus oleh Wali Santri",
        accentColor = StatusDeductedGreen,
        containerColor = StatusDeductedGreenContainer,
        icon = Icons.Default.VerifiedUser
    )
    PocketMoneyControlPolicyConfig.ROLE_LABEL_PENGURUS -> LimitSetterVisualStyle(
        roleLabel = roleLabel,
        badgeText = "Role Pengurus",
        authorityDescription = "Ditetapkan oleh Role Pengurus",
        accentColor = DanaBlue,
        containerColor = DanaBlueContainer,
        icon = Icons.Default.Badge
    )
    PocketMoneyControlPolicyConfig.ROLE_LABEL_TREASURER -> LimitSetterVisualStyle(
        roleLabel = roleLabel,
        badgeText = "Role Bendahara",
        authorityDescription = "Ditetapkan oleh Role Bendahara",
        accentColor = GoldAccent,
        containerColor = GoldContainer,
        icon = Icons.Default.AccountBalanceWallet
    )
    PocketMoneyControlPolicyConfig.ROLE_LABEL_SUPER_ADMIN -> LimitSetterVisualStyle(
        roleLabel = roleLabel,
        badgeText = "Role Super Admin",
        authorityDescription = "Ditetapkan oleh Role Super Admin",
        accentColor = GenZPurple,
        containerColor = GenZPurpleContainer,
        icon = Icons.Default.AdminPanelSettings
    )
    PocketMoneyControlPolicyConfig.ROLE_LABEL_ADMIN -> LimitSetterVisualStyle(
        roleLabel = roleLabel,
        badgeText = "Role Admin",
        authorityDescription = "Ditetapkan oleh Role Admin Pesantren",
        accentColor = GenZPink,
        containerColor = GenZPinkContainer,
        icon = Icons.Default.Shield
    )
    "Pengasuh" -> LimitSetterVisualStyle(
        roleLabel = roleLabel,
        badgeText = "Pengasuh",
        authorityDescription = "Ditetapkan oleh Pengasuh Pondok",
        accentColor = GenZCyan,
        containerColor = GenZCyanContainer,
        icon = Icons.Default.VerifiedUser
    )
    else -> LimitSetterVisualStyle(
        roleLabel = PocketMoneyControlPolicyConfig.ROLE_LABEL_DEFAULT,
        badgeText = "Standar Pondok",
        authorityDescription = "Mengikuti Standar Kebijakan Pesantren",
        accentColor = TextTertiary,
        containerColor = SlateSurfaceVariant,
        icon = Icons.Default.Shield
    )
}

fun limitSetterRoleAccent(roleLabel: String): Color =
    resolveLimitSetterVisualStyle(roleLabel).accentColor

fun limitSetterRoleIcon(roleLabel: String): ImageVector =
    resolveLimitSetterVisualStyle(roleLabel).icon

/**
 * Badge sumber penetap batas keluar uang saku dengan pembeda visual (warna, kontainer, & ikon)
 * untuk Wali Santri, Role Pengurus, Role Bendahara, Role Super Admin, maupun Standar Pondok.
 */
@Composable
fun OutgoingLimitSetterBadge(
    policyConfig: PocketMoneyControlPolicyConfig,
    modifier: Modifier = Modifier
) {
    val style = resolveLimitSetterVisualStyle(policyConfig.resolvedSetterRoleLabel())
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = style.containerColor.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, style.accentColor.copy(alpha = 0.85f)),
        modifier = modifier.testTag("outgoing_limit_setter_badge")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = style.icon,
                contentDescription = style.authorityDescription,
                tint = style.accentColor,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = style.badgeText,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = style.accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Panel Batas Uang Saku Keluar (Batas Harian & Batas Maksimal Jajan Mingguan)
 * lengkap dengan sisa kuota dan indikator visual pembeda penetap batas
 * (Wali Santri, Role Pengurus, Role Bendahara, atau Role Super Admin).
 */
@Composable
fun StudentOutgoingLimitCard(
    policyConfig: PocketMoneyControlPolicyConfig,
    effectiveDailyLimit: Long,
    spentTodayFree: Long,
    spentThisWeekOut: Long,
    hasCustomStudentPolicy: Boolean,
    canEditLimit: Boolean = false,
    onEditLimitClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val roleLabel = policyConfig.resolvedSetterRoleLabel()
    val style = resolveLimitSetterVisualStyle(roleLabel)
    val roleAccent = style.accentColor
    val isGuardianSet = roleLabel == PocketMoneyControlPolicyConfig.ROLE_LABEL_GUARDIAN
    val weeklyLimit = policyConfig.weeklySpendingLimit.coerceAtLeast(1L)
    val safeDailyLimit = effectiveDailyLimit.coerceAtLeast(1L)
    val remainingDaily = (effectiveDailyLimit - spentTodayFree).coerceAtLeast(0L)
    val remainingWeekly = (policyConfig.weeklySpendingLimit - spentThisWeekOut).coerceAtLeast(0L)
    val dailyProgress = (spentTodayFree.toFloat() / safeDailyLimit.toFloat()).coerceIn(0f, 1f)
    val weeklyProgress = (spentThisWeekOut.toFloat() / weeklyLimit.toFloat()).coerceIn(0f, 1f)
    val isDailyReached = effectiveDailyLimit > 0L && spentTodayFree >= effectiveDailyLimit
    val isWeeklyReached = policyConfig.weeklySpendingLimit > 0L && spentThisWeekOut >= policyConfig.weeklySpendingLimit

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = style.containerColor.copy(alpha = if (hasCustomStudentPolicy || isGuardianSet) 0.42f else 0.24f),
        border = BorderStroke(
            width = if (hasCustomStudentPolicy || isGuardianSet) 1.3.dp else 0.9.dp,
            color = roleAccent.copy(alpha = if (hasCustomStudentPolicy || isGuardianSet) 0.85f else 0.45f)
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = style.icon,
                        contentDescription = style.authorityDescription,
                        tint = roleAccent,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Batas Jajan & Pengeluaran",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    OutgoingLimitSetterBadge(policyConfig = policyConfig)
                    if (canEditLimit && onEditLimitClick != null) {
                        Surface(
                            onClick = onEditLimitClick,
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, roleAccent.copy(alpha = 0.75f)),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = "Atur Batas Keluar",
                                    tint = roleAccent,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (hasCustomStudentPolicy) "Ubah" else "Atur",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = roleAccent
                                )
                            }
                        }
                    }
                }
            }

            // Strip Indikator Penetap Batas (Wali Santri / Role Pengurus / Role Bendahara / Role Super Admin)
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                border = BorderStroke(0.8.dp, roleAccent.copy(alpha = 0.48f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = style.icon,
                        contentDescription = null,
                        tint = roleAccent,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = policyConfig.resolvedSetterDisplayLine(),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = roleAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                // Kolom 1: Batas Harian
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    border = BorderStroke(
                        0.9.dp,
                        if (isDailyReached) StatusError.copy(alpha = 0.75f) else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Batas Harian",
                            fontSize = 9.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${SimpRepository.formatRupiah(effectiveDailyLimit)}/hr",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isDailyReached) StatusError else EmeraldPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        LinearProgressIndicator(
                            progress = { dailyProgress },
                            color = if (isDailyReached) StatusError else if (dailyProgress >= 0.75f) StatusWarning else EmeraldPrimary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                        Text(
                            text = "Keluar ${formatShortRupiah(spentTodayFree)} • Sisa ${formatShortRupiah(remainingDaily)}",
                            fontSize = 8.5.sp,
                            color = if (isDailyReached) StatusError else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (isDailyReached) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Kolom 2: Batas Maksimal Jajan Mingguan (disorot sesuai penetap Wali Santri / Role terkait)
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    border = BorderStroke(
                        width = if (isGuardianSet || isWeeklyReached) 1.1.dp else 0.9.dp,
                        color = when {
                            isWeeklyReached -> StatusError.copy(alpha = 0.8f)
                            isGuardianSet -> StatusDeductedGreen.copy(alpha = 0.85f)
                            policyConfig.hasExplicitLimitSetter() -> roleAccent.copy(alpha = 0.6f)
                            else -> MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier.weight(1.12f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Batas Maksimal Jajan Mingguan",
                            fontSize = 9.sp,
                            color = if (isGuardianSet) StatusDeductedGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2,
                            lineHeight = 11.sp,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${SimpRepository.formatRupiah(policyConfig.weeklySpendingLimit)}/mgg",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = when {
                                isWeeklyReached -> StatusError
                                isGuardianSet -> StatusDeductedGreen
                                else -> roleAccent
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        LinearProgressIndicator(
                            progress = { weeklyProgress },
                            color = when {
                                isWeeklyReached -> StatusError
                                weeklyProgress >= 0.75f -> StatusWarning
                                isGuardianSet -> StatusDeductedGreen
                                else -> roleAccent
                            },
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                        Text(
                            text = "Keluar ${formatShortRupiah(spentThisWeekOut)} • Sisa ${formatShortRupiah(remainingWeekly)}",
                            fontSize = 8.5.sp,
                            color = if (isWeeklyReached) StatusError else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (isWeeklyReached) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (isGuardianSet) {
                Text(
                    text = "✓ ${PocketMoneyControlPolicyConfig.CUSTOM_GUARDIAN_WEEKLY_LIMIT_STATUS_LABEL}",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = StatusDeductedGreen,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Kartu Kontrol Pengeluaran Uang Saku Santri:
 * - Menampilkan Kebijakan Penanganan Saldo Kurang aktif (Mode A / B / C) + tombol Atur Kebijakan.
 * - Menampilkan parameter Spending Guardrails (Limit Dinamis, Safety Buffer, Potongan Wajib 2rb/20rb/15rb).
 * - Eksekusi cepat Potongan Terjadwal Wajib (Anti-Ganda) untuk santri terpilih.
 * - Rekap transparan 6 Kategori Pengeluaran Uang Saku untuk Bendahara, Pengurus, Super Admin, & Wali Santri.
 */
@Composable
fun SpendingControlSummaryCard(
    policyConfig: PocketMoneyControlPolicyConfig,
    transactions: List<PocketMoneyTransaction>,
    canConfigurePolicy: Boolean,
    canExecuteScheduled: Boolean,
    selectedStudent: Student?,
    isCustomStudentPolicy: Boolean = false,
    customStudentPoliciesCount: Int = 0,
    spentThisWeekOut: Long = 0L,
    isSchemeExecuted: (String, ScheduledDeductionScheme) -> Boolean,
    onOpenPolicyDialog: () -> Unit,
    onExecuteScheduledDeduction: (Student, ScheduledDeductionScheme) -> Unit,
    onQuickSetWeeklyLimit: ((Student, Long, Boolean) -> Unit)? = null,
    onSendInfoWaToGuardian: ((Student) -> Unit)? = null,
    onBroadcastInfoWaAllGuardians: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var isExpanded by remember { mutableStateOf(false) }
    var isCategoryRecapExpanded by remember { mutableStateOf(false) }
    var isActionsMenuOpen by remember { mutableStateOf(false) }
    val categoryBreakdown = remember(transactions) {
        calculateSpendingCategoryBreakdown(transactions)
    }
    val totalCategorizedOut = remember(categoryBreakdown) {
        categoryBreakdown.values.sum()
    }
    val remainingWeeklyQuota = (policyConfig.weeklySpendingLimit - spentThisWeekOut).coerceAtLeast(0L)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("spending_control_summary_card"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { isExpanded = !isExpanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = "Kontrol Pengeluaran Uang Saku",
                        tint = GoldAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isCustomStudentPolicy && selectedStudent != null) {
                                "Kontrol Khusus • ${selectedStudent.nickName.ifBlank { selectedStudent.fullName.substringBefore(" ") }}"
                            } else {
                                "Kontrol & Rekap Kategori"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Sisa Mingguan: ${formatShortRupiah(remainingWeeklyQuota)} • Terpakai Kategori: ${formatShortRupiah(totalCategorizedOut)}",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (canConfigurePolicy || (selectedStudent != null && (onSendInfoWaToGuardian != null || onBroadcastInfoWaAllGuardians != null))) {
                        Box {
                            IconButton(
                                onClick = { isActionsMenuOpen = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("spending_control_actions_menu_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = "Menu Kontrol & Kirim Info",
                                    tint = GoldAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = isActionsMenuOpen,
                                onDismissRequest = { isActionsMenuOpen = false }
                            ) {
                                if (canConfigurePolicy) {
                                    DropdownMenuItem(
                                        text = { Text("Atur Kebijakan & Batas", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                                        leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(16.dp)) },
                                        onClick = {
                                            isActionsMenuOpen = false
                                            onOpenPolicyDialog()
                                        },
                                        modifier = Modifier.testTag("open_spending_policy_dialog_btn")
                                    )
                                }
                                if (selectedStudent != null && onSendInfoWaToGuardian != null) {
                                    DropdownMenuItem(
                                        text = { Text("Kirim Info WA Wali", fontSize = 12.sp) },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp)) },
                                        onClick = {
                                            isActionsMenuOpen = false
                                            onSendInfoWaToGuardian(selectedStudent)
                                        },
                                        modifier = Modifier.testTag("spending_control_send_wa_guardian_btn")
                                    )
                                }
                                if (onBroadcastInfoWaAllGuardians != null) {
                                    DropdownMenuItem(
                                        text = { Text("Broadcast WA Semua Wali", fontSize = 12.sp) },
                                        leadingIcon = { Icon(Icons.Default.Groups, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(16.dp)) },
                                        onClick = {
                                            isActionsMenuOpen = false
                                            onBroadcastInfoWaAllGuardians()
                                        },
                                        modifier = Modifier.testTag("spending_control_broadcast_wa_btn")
                                    )
                                }
                            }
                        }
                    }

                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (isExpanded) "Tutup detail kontrol" else "Buka detail kontrol",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GuardrailMetricPill(
                            title = "Harian Normal",
                            value = "${formatShortRupiah(policyConfig.normalDailyLimit)}/hr",
                            accent = StatusDeductedGreen,
                            modifier = Modifier.weight(1f)
                        )
                        GuardrailMetricPill(
                            title = "Saldo Tipis",
                            value = "${formatShortRupiah(policyConfig.lowBalanceDailyLimit)}/hr",
                            accent = StatusWarning,
                            modifier = Modifier.weight(1f)
                        )
                        GuardrailMetricPill(
                            title = "Safety Buffer",
                            value = formatShortRupiah(policyConfig.safetyBufferAmount),
                            accent = DanaBlue,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (canConfigurePolicy && selectedStudent != null && onQuickSetWeeklyLimit != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PocketMoneyControlPolicyConfig.WEEKLY_LIMIT_PRESETS.forEach { preset ->
                                val selected = policyConfig.weeklySpendingLimit == preset
                                val labelText = when (preset) {
                                    25_000L -> "25rb Hemat"
                                    35_000L -> "35rb Standar"
                                    else -> formatShortRupiah(preset)
                                }
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        onQuickSetWeeklyLimit(
                                            selectedStudent,
                                            preset,
                                            preset != PocketMoneyControlPolicyConfig.DEFAULT_WEEKLY_SPENDING_LIMIT
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = labelText,
                                            fontSize = 10.sp,
                                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = StatusDeductedGreen,
                                        selectedLabelColor = Color.Black
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("quick_weekly_limit_$preset")
                                )
                            }
                        }
                    }

                    if (canExecuteScheduled && selectedStudent != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                ScheduledDeductionScheme.SENIN_20RB,
                                ScheduledDeductionScheme.JUMAT_15RB,
                                ScheduledDeductionScheme.MINGGUAN_2RB
                            ).forEach { scheme ->
                                val done = isSchemeExecuted(selectedStudent.id, scheme)
                                val amt = policyConfig.amountForScheme(scheme)
                                val shortName = when (scheme) {
                                    ScheduledDeductionScheme.SENIN_20RB -> "Senin"
                                    ScheduledDeductionScheme.JUMAT_15RB -> "Jumat"
                                    ScheduledDeductionScheme.MINGGUAN_2RB -> "Mingguan"
                                }
                                Surface(
                                    onClick = {
                                        if (!done) onExecuteScheduledDeduction(selectedStudent, scheme)
                                    },
                                    enabled = !done,
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (done) StatusDeductedGreenContainer else GoldContainer.copy(alpha = 0.55f),
                                    border = BorderStroke(1.dp, if (done) StatusDeductedGreen else GoldAccent),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("quick_scheduled_deduct_${scheme.code.lowercase()}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = if (done) "$shortName ✓" else shortName,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (done) StatusDeductedGreen else GoldAccent,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = formatShortRupiah(amt),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Surface(
                        onClick = { isCategoryRecapExpanded = !isCategoryRecapExpanded },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("toggle_spending_category_recap_btn")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Rincian 6 Kategori (${SimpRepository.formatRupiah(totalCategorizedOut)})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Icon(
                                imageVector = if (isCategoryRecapExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (isCategoryRecapExpanded) "Tutup rincian kategori" else "Buka rincian kategori",
                                tint = EmeraldPrimary
                            )
                        }
                    }

                    AnimatedVisibility(visible = isCategoryRecapExpanded) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            PocketMoneySpendingCategory.entries
                                .sortedBy { it.priority }
                                .forEach { cat ->
                                    val totalAmt = categoryBreakdown[cat] ?: 0L
                                    val accent = spendingCategoryAccent(cat)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 6.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = spendingCategoryIcon(cat),
                                                contentDescription = cat.label,
                                                tint = accent,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = cat.label,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = SimpRepository.formatRupiah(totalAmt),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (totalAmt > 0L) accent else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuardrailMetricPill(
    title: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(0.8.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                fontSize = 9.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                maxLines = 1
            )
        }
    }
}

@Composable
fun SpendingCategorySelectorRow(
    selectedCategory: PocketMoneySpendingCategory,
    onSelectCategory: (PocketMoneySpendingCategory) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedAccent = spendingCategoryAccent(selectedCategory)

    Box(modifier = modifier.fillMaxWidth()) {
        Surface(
            onClick = { expanded = true },
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, selectedAccent.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("spending_category_dropdown_trigger")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = spendingCategoryIcon(selectedCategory),
                        contentDescription = selectedCategory.label,
                        tint = selectedAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Kategori (P${selectedCategory.priority})",
                            fontSize = 9.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = selectedCategory.label,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                    contentDescription = "Pilih Kategori Pengeluaran",
                    tint = selectedAccent
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            PocketMoneySpendingCategory.entries
                .sortedBy { it.priority }
                .forEach { category ->
                    val isSel = category == selectedCategory
                    val accent = spendingCategoryAccent(category)
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    text = "P${category.priority} • ${category.label}",
                                    fontSize = 12.sp,
                                    fontWeight = if (isSel) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    color = if (isSel) accent else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = category.nature,
                                    fontSize = 9.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = spendingCategoryIcon(category),
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(17.dp)
                            )
                        },
                        trailingIcon = if (isSel) {
                            {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else null,
                        onClick = {
                            onSelectCategory(category)
                            expanded = false
                        },
                        modifier = Modifier.testTag("spending_category_chip_${category.code.lowercase()}")
                    )
                }
        }
    }
}

/**
 * Banner Evaluasi Spending Guardrail ringkas untuk santri terpilih.
 */
@Composable
fun StudentGuardrailBanner(
    evaluation: SpendingGuardrailEvaluation,
    selectedCategory: PocketMoneySpendingCategory,
    hasUksApprovalNote: Boolean,
    onToggleUksApprovalNote: (Boolean) -> Unit,
    policyConfig: PocketMoneyControlPolicyConfig? = null,
    spentThisWeekOut: Long = 0L,
    modifier: Modifier = Modifier
) {
    val containerColor = when {
        !evaluation.isAllowed -> StatusErrorContainer
        evaluation.warningMessage != null -> StatusWarningContainer
        evaluation.statusLevel == GuardrailStatusLevel.SAFETY_BUFFER -> StatusPendingOrangeContainer
        else -> StatusDeductedGreenContainer.copy(alpha = 0.45f)
    }
    val borderColor = when {
        !evaluation.isAllowed -> StatusError
        evaluation.warningMessage != null -> StatusWarning
        evaluation.statusLevel == GuardrailStatusLevel.SAFETY_BUFFER -> StatusWarning
        else -> StatusDeductedGreen
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.65f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("student_guardrail_banner")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = when {
                            !evaluation.isAllowed -> Icons.Default.Lock
                            evaluation.warningMessage != null -> Icons.Default.WarningAmber
                            else -> Icons.Default.GppGood
                        },
                        contentDescription = evaluation.statusLevel.label,
                        tint = borderColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Bebas Jajan: ${SimpRepository.formatRupiah(evaluation.freeSpendableBalance)}",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "Sisa Limit/hr: ${formatShortRupiah(evaluation.remainingDailyLimit)}",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = borderColor
                )
            }

            if (evaluation.pendingDebt > 0L) {
                Text(
                    text = "Tunggakan Terjadwal Aktif: ${SimpRepository.formatRupiah(evaluation.pendingDebt)} (lunas otomatis saat top-up)",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = StatusError
                )
            }

            evaluation.blockReason?.let { reason ->
                Text(
                    text = reason,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = StatusError,
                    modifier = Modifier.testTag("guardrail_block_reason_text")
                )
            }

            evaluation.warningMessage?.let { warn ->
                Text(
                    text = warn,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (evaluation.isUksOverrideApplied) StatusDeductedGreen else StatusWarning
                )
            }

            if (selectedCategory == PocketMoneySpendingCategory.KESEHATAN_KEBERSIHAN) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { onToggleUksApprovalNote(!hasUksApprovalNote) }
                        .testTag("uks_override_checkbox"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (hasUksApprovalNote) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                        contentDescription = "Catatan Persetujuan UKS / Musyrif",
                        tint = StatusDeductedGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Ada catatan UKS / Musyrif (boleh melampaui batas harian)",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

/**
 * Strip 1-baris status Guardrail pada setiap kartu dompet santri.
 */
@Composable
fun StudentCardGuardrailStrip(
    evaluation: SpendingGuardrailEvaluation,
    modifier: Modifier = Modifier
) {
    val badgeColor = when (evaluation.statusLevel) {
        GuardrailStatusLevel.SAFE -> StatusDeductedGreen
        GuardrailStatusLevel.SAFETY_BUFFER -> StatusWarning
        GuardrailStatusLevel.LOCKED_CRITICAL -> StatusError
    }
    val badgeBg = when (evaluation.statusLevel) {
        GuardrailStatusLevel.SAFE -> StatusDeductedGreenContainer.copy(alpha = 0.55f)
        GuardrailStatusLevel.SAFETY_BUFFER -> StatusWarningContainer.copy(alpha = 0.65f)
        GuardrailStatusLevel.LOCKED_CRITICAL -> StatusErrorContainer
    }
    val statusText = when {
        evaluation.pendingDebt > 0L -> "Terkunci (Tunggakan)"
        evaluation.currentBalance <= 0L -> "Terkunci (Saldo Rp 0)"
        evaluation.statusLevel == GuardrailStatusLevel.SAFETY_BUFFER -> "Ambang Aman"
        else -> "Aman"
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = badgeBg,
        border = BorderStroke(0.8.dp, badgeColor.copy(alpha = 0.55f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Bebas Jajan: ${formatShortRupiah(evaluation.freeSpendableBalance)} • Batas Harian: ${formatShortRupiah(evaluation.effectiveDailyLimit)}/hr",
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = statusText,
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                color = badgeColor,
                maxLines = 1
            )
        }
    }
}

/**
 * Dialog Pengaturan Batas Uang Saku Keluar & Spending Guardrails.
 * - Wali Santri: dapat mengatur batas keluar harian & mingguan khusus anak tertaut.
 * - Pengurus, Bendahara, & Super Admin: dapat mengatur batas global maupun per santri beserta mode saldo kurang.
 */
@Composable
fun SpendingControlPolicyDialog(
    currentConfig: PocketMoneyControlPolicyConfig,
    students: List<Student> = emptyList(),
    initialTargetStudentId: String? = null,
    studentPolicies: Map<String, PocketMoneyControlPolicyConfig> = emptyMap(),
    currentUserRole: UserRole = UserRole.SUPER_ADMIN,
    currentUserName: String = "",
    onDismiss: () -> Unit,
    onSave: (PocketMoneyControlPolicyConfig) -> Unit,
    onSaveForStudent: ((studentId: String, config: PocketMoneyControlPolicyConfig) -> Unit)? = null,
    onResetStudentPolicy: ((studentId: String) -> Unit)? = null
) {
    val isGuardianMode = currentUserRole == UserRole.GUARDIAN
    val canPerStudent = students.isNotEmpty() && onSaveForStudent != null
    var isPerStudentMode by remember(initialTargetStudentId, canPerStudent, isGuardianMode) {
        mutableStateOf(isGuardianMode || (canPerStudent && initialTargetStudentId != null))
    }
    var selectedTargetStudentId by remember(initialTargetStudentId, students) {
        mutableStateOf(
            initialTargetStudentId?.takeIf { id -> students.any { it.id == id } }
                ?: students.firstOrNull()?.id
                ?: ""
        )
    }
    var isStudentDropdownOpen by remember { mutableStateOf(false) }
    var studentSearchQuery by remember { mutableStateOf("") }

    val selectedTargetStudent = remember(selectedTargetStudentId, students) {
        students.find { it.id == selectedTargetStudentId } ?: students.firstOrNull()
    }
    val hasCustomOverride = isPerStudentMode && selectedTargetStudent != null && selectedTargetStudent.id in studentPolicies
    val activeBaseConfig = remember(isPerStudentMode, selectedTargetStudent?.id, currentConfig, studentPolicies) {
        if (isPerStudentMode && selectedTargetStudent != null) {
            studentPolicies[selectedTargetStudent.id] ?: currentConfig
        } else {
            currentConfig
        }
    }

    var selectedPolicy by remember { mutableStateOf(activeBaseConfig.shortagePolicy) }
    var weeklyLimit by remember { mutableStateOf(activeBaseConfig.weeklySpendingLimit) }
    var weeklyLimitInputText by remember { mutableStateOf(activeBaseConfig.weeklySpendingLimit.toString()) }
    var isCustomGuardianWeeklyLimit by remember { mutableStateOf(isGuardianMode || activeBaseConfig.isCustomGuardianWeeklyLimit) }
    var normalLimit by remember { mutableStateOf(activeBaseConfig.normalDailyLimit) }
    var lowLimit by remember { mutableStateOf(activeBaseConfig.lowBalanceDailyLimit) }
    var safetyBuffer by remember { mutableStateOf(activeBaseConfig.safetyBufferAmount) }
    var maxOverdraft by remember { mutableStateOf(activeBaseConfig.maxControlledOverdraft) }
    var blockOnZeroOrDebt by remember { mutableStateOf(activeBaseConfig.blockFreeSpendingOnZeroOrDebt) }

    LaunchedEffect(activeBaseConfig, isGuardianMode) {
        selectedPolicy = activeBaseConfig.shortagePolicy
        weeklyLimit = activeBaseConfig.weeklySpendingLimit
        weeklyLimitInputText = activeBaseConfig.weeklySpendingLimit.toString()
        isCustomGuardianWeeklyLimit = isGuardianMode || activeBaseConfig.isCustomGuardianWeeklyLimit
        normalLimit = activeBaseConfig.normalDailyLimit
        lowLimit = activeBaseConfig.lowBalanceDailyLimit
        safetyBuffer = activeBaseConfig.safetyBufferAmount
        maxOverdraft = activeBaseConfig.maxControlledOverdraft
        blockOnZeroOrDebt = activeBaseConfig.blockFreeSpendingOnZeroOrDebt
    }

    val actorRoleLabel = remember(currentUserRole) {
        PocketMoneyControlPolicyConfig.normalizeSetterRoleLabel(roleEnum = currentUserRole)
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("spending_control_policy_dialog"),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.55f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Pengaturan Batas Uang Saku Keluar",
                            tint = GoldAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = if (isGuardianMode) {
                                    "Atur Batas Keluar Uang Saku"
                                } else {
                                    "Kebijakan & Batas Keluar Uang Saku"
                                },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = if (isGuardianMode && selectedTargetStudent != null) {
                                    "Ananda ${selectedTargetStudent.fullName} • Ditetapkan Wali Santri"
                                } else {
                                    "Atur batas keluar per santri atau default semua santri ($actorRoleLabel)"
                                },
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup")
                    }
                }

                // Info Penetap Batas & Ringkasan Batas Harian / Mingguan Aktif Saat Ini
                val activeSetterStyle = resolveLimitSetterVisualStyle(activeBaseConfig.resolvedSetterRoleLabel())
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = activeSetterStyle.containerColor.copy(alpha = 0.45f),
                    border = BorderStroke(1.1.dp, activeSetterStyle.accentColor.copy(alpha = 0.75f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeSetterStyle.authorityDescription,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = activeSetterStyle.accentColor
                                )
                                Text(
                                    text = activeBaseConfig.resolvedSetterDisplayLine(),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            OutgoingLimitSetterBadge(policyConfig = activeBaseConfig)
                        }
                        HorizontalDivider(color = activeSetterStyle.accentColor.copy(alpha = 0.25f))
                        Text(
                            text = "Batas Maksimal Jajan Mingguan: ${SimpRepository.formatRupiah(activeBaseConfig.weeklySpendingLimit)}/mgg • Batas Harian: ${SimpRepository.formatRupiah(activeBaseConfig.normalDailyLimit)}/hr",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                HorizontalDivider()

                if (canPerStudent && !isGuardianMode) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("policy_target_scope_selector")
                    ) {
                        Text(
                            text = "Target Penerapan Kebijakan",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = GoldAccent
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = isPerStudentMode,
                                onClick = { isPerStudentMode = true },
                                label = {
                                    Text(
                                        text = "Per Santri",
                                        fontSize = 11.sp,
                                        fontWeight = if (isPerStudentMode) FontWeight.ExtraBold else FontWeight.SemiBold
                                    )
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(15.dp))
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = EmeraldPrimary,
                                    selectedLabelColor = Color.White,
                                    selectedLeadingIconColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("policy_scope_per_student_chip")
                            )
                            FilterChip(
                                selected = !isPerStudentMode,
                                onClick = { isPerStudentMode = false },
                                label = {
                                    Text(
                                        text = "Default Semua",
                                        fontSize = 11.sp,
                                        fontWeight = if (!isPerStudentMode) FontWeight.ExtraBold else FontWeight.SemiBold
                                    )
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(15.dp))
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GoldAccent,
                                    selectedLabelColor = Color.Black,
                                    selectedLeadingIconColor = Color.Black
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("policy_scope_global_chip")
                            )
                        }

                        if (isPerStudentMode && selectedTargetStudent != null) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                Surface(
                                    onClick = { isStudentDropdownOpen = true },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (hasCustomOverride) EmeraldContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    border = BorderStroke(
                                        1.2.dp,
                                        if (hasCustomOverride) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .testTag("policy_student_dropdown_trigger")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Person,
                                                contentDescription = null,
                                                tint = EmeraldPrimary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = selectedTargetStudent.fullName,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${selectedTargetStudent.className} • ${if (hasCustomOverride) "Aturan Khusus Aktif" else "Mengikuti Default Pesantren"}",
                                                    fontSize = 10.sp,
                                                    color = if (hasCustomOverride) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontWeight = if (hasCustomOverride) FontWeight.Bold else FontWeight.Normal,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = if (isStudentDropdownOpen) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                                            contentDescription = "Pilih Santri",
                                            tint = EmeraldPrimary
                                        )
                                    }
                                }

                                DropdownMenu(
                                    expanded = isStudentDropdownOpen,
                                    onDismissRequest = {
                                        isStudentDropdownOpen = false
                                        studentSearchQuery = ""
                                    },
                                    modifier = Modifier.fillMaxWidth(0.85f)
                                ) {
                                    if (students.size > 5) {
                                        OutlinedTextField(
                                            value = studentSearchQuery,
                                            onValueChange = { studentSearchQuery = it },
                                            placeholder = { Text("Cari nama / kelas santri...", fontSize = 11.sp) },
                                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                    val filteredPickerStudents = students.filter { st ->
                                        val q = studentSearchQuery.trim()
                                        q.isEmpty() ||
                                            st.fullName.contains(q, ignoreCase = true) ||
                                            st.nickName.contains(q, ignoreCase = true) ||
                                            st.className.contains(q, ignoreCase = true)
                                    }
                                    filteredPickerStudents.forEach { st ->
                                        val isCustom = st.id in studentPolicies
                                        DropdownMenuItem(
                                            text = {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = st.fullName,
                                                            fontSize = 12.sp,
                                                            fontWeight = if (st.id == selectedTargetStudent.id) FontWeight.ExtraBold else FontWeight.Medium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = st.className,
                                                            fontSize = 9.5.sp,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    if (isCustom) {
                                                        Surface(
                                                            shape = RoundedCornerShape(6.dp),
                                                            color = EmeraldContainer
                                                        ) {
                                                            Text(
                                                                text = "Khusus",
                                                                fontSize = 9.sp,
                                                                fontWeight = FontWeight.ExtraBold,
                                                                color = EmeraldPrimary,
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            },
                                            onClick = {
                                                selectedTargetStudentId = st.id
                                                isStudentDropdownOpen = false
                                                studentSearchQuery = ""
                                            }
                                        )
                                    }
                                }
                            }

                            if (hasCustomOverride && onResetStudentPolicy != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        onClick = { onResetStudentPolicy(selectedTargetStudent.id) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.testTag("reset_student_policy_btn")
                                    ) {
                                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(15.dp), tint = StatusWarning)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Reset Santri ke Default",
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = StatusWarning
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider()
                }

                if (!isGuardianMode) {
                    Text(
                        text = "1. Kebijakan Saat Saldo Kurang (Jadwal Potong Wajib)",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = GoldAccent
                    )

                    ShortageHandlingPolicy.entries.forEach { policy ->
                        val isSelected = selectedPolicy == policy
                        Surface(
                            onClick = { selectedPolicy = policy },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) EmeraldContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(
                                if (isSelected) 1.5.dp else 1.dp,
                                if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("policy_option_${policy.modeCode.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = if (isSelected) Icons.Default.RadioButtonChecked else Icons.Default.RadioButtonUnchecked,
                                    contentDescription = policy.label,
                                    tint = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = policy.label,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    if (policy.isRecommended) {
                                        Text(
                                            text = "Disarankan • Saldo tidak minus liar",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = StatusDeductedGreen
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = policy.description,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (selectedPolicy == ShortageHandlingPolicy.CONTROLLED_OVERDRAFT) {
                        PolicyAmountChipSelector(
                            title = "Batas Maksimal Minus (Overdraft Cap):",
                            options = listOf(15_000L, 20_000L, 25_000L, 30_000L),
                            selectedValue = maxOverdraft,
                            onSelect = { maxOverdraft = it },
                            tagPrefix = "overdraft_cap"
                        )
                    }

                    HorizontalDivider()
                }

                Text(
                    text = if (isGuardianMode) {
                        "Batas Uang Saku Keluar Ananda (Harian & Mingguan)"
                    } else {
                        "2. Aturan Batas Keluar Uang Saku (Spending Guardrails)"
                    },
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = GoldAccent
                )

                // Batas Maksimal Jajan Mingguan per Santri (Standar Pondok Rp 35rb / Khusus Permintaan Wali)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Batas Maksimal Jajan Mingguan per Santri:",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Standar pondok Rp 35.000/minggu (Malam Senin Rp 20rb + Jumat Rp 15rb). Dapat disesuaikan atas permintaan Wali Santri.",
                            fontSize = 9.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PocketMoneyControlPolicyConfig.WEEKLY_LIMIT_PRESETS.forEach { preset ->
                                val selected = weeklyLimit == preset
                                val presetLabel = when (preset) {
                                    25_000L -> "25rb Hemat"
                                    35_000L -> "35rb Standar"
                                    else -> formatShortRupiah(preset)
                                }
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        weeklyLimit = preset
                                        weeklyLimitInputText = preset.toString()
                                        isCustomGuardianWeeklyLimit =
                                            preset != PocketMoneyControlPolicyConfig.DEFAULT_WEEKLY_SPENDING_LIMIT
                                    },
                                    label = {
                                        Text(
                                            text = presetLabel,
                                            fontSize = 10.sp,
                                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("weekly_limit_preset_$preset")
                                )
                            }
                        }

                        OutlinedTextField(
                            value = weeklyLimitInputText,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }.take(7)
                                weeklyLimitInputText = digits
                                val parsed = digits.toLongOrNull()
                                if (parsed != null && parsed > 0L) {
                                    weeklyLimit = parsed
                                    if (parsed != PocketMoneyControlPolicyConfig.DEFAULT_WEEKLY_SPENDING_LIMIT) {
                                        isCustomGuardianWeeklyLimit = true
                                    }
                                }
                            },
                            label = { Text("Nominal Kustom Mingguan (Rp)", fontSize = 10.5.sp) },
                            placeholder = { Text("Contoh: 25000", fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("weekly_limit_custom_input")
                        )

                        if (!isGuardianMode) {
                            val previewSetterLabel = if (isCustomGuardianWeeklyLimit) {
                                PocketMoneyControlPolicyConfig.ROLE_LABEL_GUARDIAN
                            } else {
                                actorRoleLabel
                            }
                            val previewStyle = resolveLimitSetterVisualStyle(previewSetterLabel)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Catat Atas Permintaan Wali Santri",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Indikator penetap: ${previewStyle.badgeText}",
                                        fontSize = 9.5.sp,
                                        color = previewStyle.accentColor,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Switch(
                                    checked = isCustomGuardianWeeklyLimit,
                                    onCheckedChange = { isCustomGuardianWeeklyLimit = it },
                                    modifier = Modifier.testTag("toggle_custom_guardian_weekly_limit")
                                )
                            }
                        }
                    }
                }

                PolicyAmountChipSelector(
                    title = "Batas Harian Normal (Saldo > Rp 50rb):",
                    options = listOf(10_000L, 15_000L, 20_000L, 25_000L),
                    selectedValue = normalLimit,
                    onSelect = { normalLimit = it },
                    tagPrefix = "normal_daily_limit"
                )

                if (!isGuardianMode) {
                    PolicyAmountChipSelector(
                        title = "Batas Jajan Saat Saldo Menipis (≤ Safety Buffer):",
                        options = listOf(5_000L, 7_500L, 10_000L),
                        selectedValue = lowLimit,
                        onSelect = { lowLimit = it },
                        tagPrefix = "low_daily_limit"
                    )

                    PolicyAmountChipSelector(
                        title = "Ambang Batas Aman / Safety Buffer Potongan Wajib:",
                        options = listOf(20_000L, 25_000L, 30_000L),
                        selectedValue = safetyBuffer,
                        onSelect = { safetyBuffer = it },
                        tagPrefix = "safety_buffer"
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Kunci Jajan Saat Saldo Rp 0 / Ada Tunggakan",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Tolak otomatis jajan reguler hingga top-up terverifikasi",
                                fontSize = 9.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = blockOnZeroOrDebt,
                            onCheckedChange = { blockOnZeroOrDebt = it },
                            modifier = Modifier.testTag("toggle_block_zero_or_debt")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Batal", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            val resolvedWeeklyLimit = (weeklyLimitInputText.toLongOrNull() ?: weeklyLimit)
                                .coerceAtLeast(5_000L)
                            val stampedSetterRole = when {
                                isGuardianMode -> PocketMoneyControlPolicyConfig.ROLE_LABEL_GUARDIAN
                                isCustomGuardianWeeklyLimit -> PocketMoneyControlPolicyConfig.ROLE_LABEL_GUARDIAN
                                else -> actorRoleLabel
                            }
                            val updatedConfig = activeBaseConfig.copy(
                                shortagePolicy = selectedPolicy,
                                normalDailyLimit = normalLimit,
                                lowBalanceDailyLimit = lowLimit,
                                safetyBufferAmount = safetyBuffer,
                                weeklySpendingLimit = resolvedWeeklyLimit,
                                isCustomGuardianWeeklyLimit = isGuardianMode || isCustomGuardianWeeklyLimit,
                                maxControlledOverdraft = maxOverdraft,
                                blockFreeSpendingOnZeroOrDebt = blockOnZeroOrDebt,
                                limitSetByRole = stampedSetterRole,
                                limitSetByName = currentUserName,
                                limitUpdatedAt = ""
                            )
                            if ((isGuardianMode || isPerStudentMode) && selectedTargetStudent != null && onSaveForStudent != null) {
                                onSaveForStudent(selectedTargetStudent.id, updatedConfig)
                            } else {
                                onSave(updatedConfig)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        modifier = Modifier
                            .weight(1.3f)
                            .heightIn(min = 48.dp)
                            .testTag("save_spending_policy_btn")
                    ) {
                        Text(
                            text = if (isPerStudentMode && selectedTargetStudent != null) {
                                "Simpan (${selectedTargetStudent.nickName.ifBlank { selectedTargetStudent.fullName.substringBefore(" ") }})"
                            } else {
                                "Simpan Default"
                            },
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PolicyAmountChipSelector(
    title: String,
    options: List<Long>,
    selectedValue: Long,
    onSelect: (Long) -> Unit,
    tagPrefix: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(options) { opt ->
                val selected = selectedValue == opt
                FilterChip(
                    selected = selected,
                    onClick = { onSelect(opt) },
                    label = {
                        Text(
                            text = formatShortRupiah(opt),
                            fontSize = 10.5.sp,
                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("${tagPrefix}_$opt")
                )
            }
        }
    }
}
