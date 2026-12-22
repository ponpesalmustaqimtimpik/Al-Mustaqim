package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.FinanceMonitoringBreakdown
import com.example.data.model.FinanceMonitoringCategory
import com.example.data.model.PocketMoneyControlPolicyConfig
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.PocketMoneyType
import com.example.data.model.Student
import com.example.data.model.financeCategory
import com.example.data.repository.SimpRepository
import com.example.ui.components.limitSetterRoleAccent
import com.example.ui.theme.CyberOrangePrimary
import com.example.ui.theme.DanaBlue
import com.example.ui.theme.DanaBlueDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.StatusDeductedGreen
import com.example.ui.theme.StatusDeductedGreenContainer
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer

@Composable
internal fun PocketMoneySummaryCard(
    selectedMonitoringCategory: FinanceMonitoringCategory,
    selectedStudentIdFilter: String,
    isRestrictedRole: Boolean,
    activeSelectedStudent: Student?,
    focusedStudent: Student? = activeSelectedStudent,
    totalStudentsCount: Int = 0,
    currentBalance: Long,
    totalIn: Long,
    totalOut: Long,
    totalPendingDebt: Long = 0L,
    pendingDebtStudentCount: Int = 0,
    baseTransactions: List<PocketMoneyTransaction>,
    sectionBreakdown: FinanceMonitoringBreakdown,
    onSelectMonitoringCategory: (FinanceMonitoringCategory) -> Unit,
    onSelectAllStudentsScope: () -> Unit = {},
    onSelectFocusedStudentScope: (String) -> Unit = {},
    onOpenStudentPicker: () -> Unit = {},
    onExportPdf: (() -> Unit)? = null,
    activeLimitPolicy: PocketMoneyControlPolicyConfig? = null,
    activeEffectiveDailyLimit: Long? = null,
    canConfigureLimit: Boolean = false,
    onOpenLimitConfig: (() -> Unit)? = null,
    onOpenRfidSettings: ((Student) -> Unit)? = null,
    onOpenCanteenTerminal: (() -> Unit)? = null,
    onBroadcastInfoWaAllGuardians: (() -> Unit)? = null
) {
    var isScopeMenuOpen by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var isMoreMenuOpen by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }

    val summaryGradient = when (selectedMonitoringCategory) {
        FinanceMonitoringCategory.POTONGAN_RUTIN -> Brush.linearGradient(listOf(Color(0xFF7C2D12), Color(0xFF9A3412)))
        FinanceMonitoringCategory.PEMASUKAN_LAINNYA -> Brush.linearGradient(listOf(DanaBlueDark, DanaBlue))
        else -> Brush.linearGradient(listOf(Color(0xFF064E3B), EmeraldPrimary))
    }
    val isAllScope = selectedStudentIdFilter == "ALL" && !isRestrictedRole

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pocket_money_summary_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = androidx.compose.foundation.BorderStroke(1.dp, GoldAccent.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(summaryGradient)
                .padding(16.dp)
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
                        imageVector = when (selectedMonitoringCategory) {
                            FinanceMonitoringCategory.POTONGAN_RUTIN -> Icons.Default.EventRepeat
                            FinanceMonitoringCategory.PEMASUKAN_LAINNYA -> Icons.Default.AccountBalanceWallet
                            else -> Icons.Default.Savings
                        },
                        contentDescription = null,
                        tint = GoldAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when (selectedMonitoringCategory) {
                            FinanceMonitoringCategory.ALL ->
                                if (isAllScope) "Uang Saku Santri"
                                else activeSelectedStudent?.fullName ?: "Uang Saku Santri"
                            FinanceMonitoringCategory.UANG_SAKU -> "Uang Saku"
                            FinanceMonitoringCategory.POTONGAN_RUTIN -> "Potongan Rutin"
                            FinanceMonitoringCategory.PEMASUKAN_LAINNYA -> "Pemasukan Lain"
                        },
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (!isRestrictedRole && totalStudentsCount > 0) {
                        Box {
                            Surface(
                                onClick = { isScopeMenuOpen = true },
                                shape = RoundedCornerShape(20.dp),
                                color = Color.Black.copy(alpha = 0.25f),
                                border = androidx.compose.foundation.BorderStroke(0.9.dp, GoldAccent.copy(alpha = 0.7f)),
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .testTag("pocket_money_summary_scope_dropdown_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isAllScope) {
                                            "Semua ($totalStudentsCount)"
                                        } else {
                                            activeSelectedStudent?.nickName?.ifBlank { activeSelectedStudent.fullName.substringBefore(" ") }
                                                ?: "Per Santri"
                                        },
                                        color = GoldAccent,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Icon(
                                        imageVector = Icons.Default.ArrowDropDown,
                                        contentDescription = "Pilih Cakupan Santri",
                                        tint = GoldAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = isScopeMenuOpen,
                                onDismissRequest = { isScopeMenuOpen = false }
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Semua Santri ($totalStudentsCount)",
                                            fontWeight = if (isAllScope) FontWeight.ExtraBold else FontWeight.Medium,
                                            fontSize = 12.sp
                                        )
                                    },
                                    leadingIcon = { Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    trailingIcon = if (isAllScope) {
                                        { Icon(Icons.Default.Check, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    onClick = {
                                        isScopeMenuOpen = false
                                        onSelectAllStudentsScope()
                                    },
                                    modifier = Modifier.testTag("summary_scope_all_students_btn")
                                )
                                if (focusedStudent != null) {
                                    val isFocusedSelected = !isAllScope && activeSelectedStudent?.id == focusedStudent.id
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = focusedStudent.fullName,
                                                fontWeight = if (isFocusedSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        trailingIcon = if (isFocusedSelected) {
                                            { Icon(Icons.Default.Check, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp)) }
                                        } else null,
                                        onClick = {
                                            isScopeMenuOpen = false
                                            onSelectFocusedStudentScope(focusedStudent.id)
                                        },
                                        modifier = Modifier.testTag("summary_scope_selected_student_btn")
                                    )
                                }
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Cari / Pilih Santri Lain...", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = EmeraldPrimary) },
                                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp)) },
                                    onClick = {
                                        isScopeMenuOpen = false
                                        onOpenStudentPicker()
                                    },
                                    modifier = Modifier.testTag("summary_open_student_picker_btn")
                                )
                            }
                        }
                    }

                    val hasMenuActions = onExportPdf != null ||
                        (canConfigureLimit && onOpenLimitConfig != null) ||
                        (onOpenRfidSettings != null && activeSelectedStudent != null) ||
                        onOpenCanteenTerminal != null ||
                        onBroadcastInfoWaAllGuardians != null ||
                        selectedMonitoringCategory != FinanceMonitoringCategory.ALL
                    if (hasMenuActions) {
                        Box {
                            IconButton(
                                onClick = { isMoreMenuOpen = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("pocket_money_summary_more_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "Menu Lainnya Uang Saku",
                                    tint = Color.White
                                )
                            }
                            DropdownMenu(
                                expanded = isMoreMenuOpen,
                                onDismissRequest = { isMoreMenuOpen = false }
                            ) {
                                if (onExportPdf != null) {
                                    DropdownMenuItem(
                                        text = { Text("Ekspor Laporan PDF", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                                        leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = CyberOrangePrimary, modifier = Modifier.size(16.dp)) },
                                        onClick = {
                                            isMoreMenuOpen = false
                                            onExportPdf()
                                        },
                                        modifier = Modifier.testTag("pocket_money_export_pdf_btn")
                                    )
                                }
                                if (canConfigureLimit && onOpenLimitConfig != null) {
                                    DropdownMenuItem(
                                        text = { Text("Atur Batas Jajan", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                                        leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(16.dp)) },
                                        onClick = {
                                            isMoreMenuOpen = false
                                            onOpenLimitConfig()
                                        },
                                        modifier = Modifier.testTag("summary_configure_limit_btn")
                                    )
                                }
                                if (onOpenRfidSettings != null && activeSelectedStudent != null) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "Limit RFID (${activeSelectedStudent.nickName.ifBlank { activeSelectedStudent.fullName.substringBefore(" ") }})",
                                                fontSize = 12.sp
                                            )
                                        },
                                        leadingIcon = { Icon(Icons.Default.CreditCard, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp)) },
                                        onClick = {
                                            isMoreMenuOpen = false
                                            onOpenRfidSettings(activeSelectedStudent)
                                        },
                                        modifier = Modifier.testTag("open_rfid_settings_from_pocket_money_button")
                                    )
                                }
                                if (onOpenCanteenTerminal != null) {
                                    DropdownMenuItem(
                                        text = { Text("Kasir Kantin RFID", fontSize = 12.sp) },
                                        leadingIcon = { Icon(Icons.Default.PointOfSale, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(16.dp)) },
                                        onClick = {
                                            isMoreMenuOpen = false
                                            onOpenCanteenTerminal()
                                        },
                                        modifier = Modifier.testTag("open_canteen_terminal_button")
                                    )
                                }
                                if (onBroadcastInfoWaAllGuardians != null) {
                                    DropdownMenuItem(
                                        text = { Text("Broadcast Info WA Wali", fontSize = 12.sp) },
                                        leadingIcon = { Icon(Icons.Default.Groups, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp)) },
                                        onClick = {
                                            isMoreMenuOpen = false
                                            onBroadcastInfoWaAllGuardians()
                                        },
                                        modifier = Modifier.testTag("summary_broadcast_wa_btn")
                                    )
                                }
                                if (selectedMonitoringCategory != FinanceMonitoringCategory.ALL) {
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Reset Filter Kategori", fontSize = 12.sp, color = StatusError) },
                                        leadingIcon = { Icon(Icons.Default.FilterAltOff, contentDescription = null, tint = StatusError, modifier = Modifier.size(16.dp)) },
                                        onClick = {
                                            isMoreMenuOpen = false
                                            onSelectMonitoringCategory(FinanceMonitoringCategory.ALL)
                                        },
                                        modifier = Modifier.testTag("pocket_money_summary_reset_filter_btn")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val primaryCaption = when (selectedMonitoringCategory) {
                FinanceMonitoringCategory.ALL ->
                    if (isAllScope) "Tabungan Tersedia"
                    else "Saldo ${activeSelectedStudent?.nickName ?: "Santri"}"
                FinanceMonitoringCategory.UANG_SAKU -> "Saldo Bersih Uang Saku"
                FinanceMonitoringCategory.POTONGAN_RUTIN -> "Total Potongan Rutin"
                FinanceMonitoringCategory.PEMASUKAN_LAINNYA -> "Total Pemasukan Lainnya"
            }
            val primaryNominal = when (selectedMonitoringCategory) {
                FinanceMonitoringCategory.ALL -> currentBalance
                FinanceMonitoringCategory.UANG_SAKU -> sectionBreakdown.uangSakuNet
                FinanceMonitoringCategory.POTONGAN_RUTIN -> sectionBreakdown.potonganRutinTotal
                FinanceMonitoringCategory.PEMASUKAN_LAINNYA -> sectionBreakdown.pemasukanLainnyaTotal
            }

            Column {
                Text(text = primaryCaption, color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp)
                Text(
                    text = SimpRepository.formatRupiah(primaryNominal),
                    color = GoldAccent,
                    fontWeight = FontWeight.Black,
                    fontSize = 26.sp
                )
                if (totalPendingDebt > 0L && selectedMonitoringCategory == FinanceMonitoringCategory.ALL) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = StatusError.copy(alpha = 0.25f),
                        border = androidx.compose.foundation.BorderStroke(0.8.dp, Color(0xFFFCA5A5).copy(alpha = 0.7f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.WarningAmber, contentDescription = null, tint = Color(0xFFFEE2E2), modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            val debtScope = if (isAllScope && pendingDebtStudentCount > 0) " ($pendingDebtStudentCount santri)" else ""
                            Text(
                                text = "Tunggakan Aktif: ${SimpRepository.formatRupiah(totalPendingDebt)}$debtScope",
                                color = Color(0xFFFEE2E2),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                if (activeLimitPolicy != null && selectedMonitoringCategory == FinanceMonitoringCategory.ALL) {
                    val dailyDisplay = activeEffectiveDailyLimit ?: activeLimitPolicy.normalDailyLimit
                    val weeklyDisplay = activeLimitPolicy.weeklySpendingLimit
                    val setterAccent = limitSetterRoleAccent(activeLimitPolicy.resolvedSetterRoleLabel())
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        onClick = { if (canConfigureLimit) onOpenLimitConfig?.invoke() },
                        enabled = canConfigureLimit && onOpenLimitConfig != null,
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Black.copy(alpha = 0.24f),
                        border = androidx.compose.foundation.BorderStroke(0.9.dp, setterAccent.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pocket_money_summary_outgoing_limit_box")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${SimpRepository.formatRupiah(dailyDisplay)}/hr • ${SimpRepository.formatRupiah(weeklyDisplay)}/mgg",
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (canConfigureLimit && onOpenLimitConfig != null) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = "Atur Batas",
                                    tint = GoldAccent,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.2f))
            Spacer(modifier = Modifier.height(10.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                when (selectedMonitoringCategory) {
                    FinanceMonitoringCategory.ALL -> {
                        SummaryStatCol("Total Masuk", SimpRepository.formatRupiah(totalIn), Color(0xFF80CBC4), Alignment.Start, Modifier.weight(1f))
                        SummaryStatCol("Total Transaksi", "${baseTransactions.size} Mutasi", Color.White, Alignment.CenterHorizontally, Modifier.weight(0.9f))
                        SummaryStatCol("Total Pengeluaran", SimpRepository.formatRupiah(totalOut), Color(0xFFFFAB91), Alignment.End, Modifier.weight(1f))
                    }
                    FinanceMonitoringCategory.UANG_SAKU -> {
                        SummaryStatCol("Setoran Uang Saku", SimpRepository.formatRupiah(sectionBreakdown.uangSakuIn), Color(0xFF80CBC4), Alignment.Start, Modifier.weight(1f))
                        SummaryStatCol("Mutasi Uang Saku", "${sectionBreakdown.uangSakuCount} Transaksi", Color.White, Alignment.CenterHorizontally, Modifier.weight(0.9f))
                        SummaryStatCol("Ambil Harian", SimpRepository.formatRupiah(sectionBreakdown.uangSakuOut), Color(0xFFFFAB91), Alignment.End, Modifier.weight(1f))
                    }
                    FinanceMonitoringCategory.POTONGAN_RUTIN -> {
                        val potonganOutSum = baseTransactions.filter { it.financeCategory() == FinanceMonitoringCategory.POTONGAN_RUTIN && it.type == PocketMoneyType.OUT }.sumOf { it.amount }
                        val potonganRevSum = baseTransactions.filter { it.financeCategory() == FinanceMonitoringCategory.POTONGAN_RUTIN && it.type == PocketMoneyType.IN }.sumOf { it.amount }
                        SummaryStatCol("Terpotong", SimpRepository.formatRupiah(potonganOutSum), Color(0xFFFFCC80), Alignment.Start, Modifier.weight(1f))
                        SummaryStatCol("Jumlah Potongan", "${sectionBreakdown.potonganRutinCount} Mutasi", Color.White, Alignment.CenterHorizontally, Modifier.weight(0.9f))
                        SummaryStatCol("Dibatalkan", SimpRepository.formatRupiah(potonganRevSum), Color(0xFF80CBC4), Alignment.End, Modifier.weight(1f))
                    }
                    FinanceMonitoringCategory.PEMASUKAN_LAINNYA -> {
                        SummaryStatCol("Kas / Sekolah / Pondok", SimpRepository.formatRupiah(sectionBreakdown.otherIncomePocketTxTotal), Color(0xFF80CBC4), Alignment.Start, Modifier.weight(1f))
                        SummaryStatCol("Total Item", "${sectionBreakdown.pemasukanLainnyaCount}", Color.White, Alignment.CenterHorizontally, Modifier.weight(0.8f))
                        SummaryStatCol("Syahriyah / SPP Lunas", SimpRepository.formatRupiah(sectionBreakdown.otherIncomeInvoicePaidTotal), Color(0xFFFFE082), Alignment.End, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryStatCol(
    label: String,
    value: String,
    valueColor: Color,
    alignment: Alignment.Horizontal,
    modifier: Modifier
) {
    Column(horizontalAlignment = alignment, modifier = modifier) {
        Text(text = label, fontSize = 10.sp, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(text = value, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = valueColor, maxLines = 1)
    }
}

@Composable
internal fun PocketMoneyMutationTransactionCard(
    trx: PocketMoneyTransaction,
    canDeleteTransaction: Boolean = false,
    onSelectDetail: () -> Unit,
    onDeleteTransaction: () -> Unit
) {
    val isDeposit = trx.type == PocketMoneyType.IN
    val isPendingRepayment = trx.status == PocketMoneyTransaction.STATUS_PENDING_REPAYMENT
    val isRepaid = trx.status == PocketMoneyTransaction.STATUS_REPAID
    val txCategory = trx.financeCategory()
    val txCategoryColor = when (txCategory) {
        FinanceMonitoringCategory.UANG_SAKU -> EmeraldPrimary
        FinanceMonitoringCategory.POTONGAN_RUTIN -> CyberOrangePrimary
        else -> DanaBlue
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelectDetail)
            .testTag("pocket_money_trx_card_${trx.id}"),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(
            width = if (isPendingRepayment) 1.4.dp else 1.dp,
            color = if (isPendingRepayment) StatusError else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (isDeposit) StatusSuccessContainer else StatusErrorContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isDeposit) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward,
                        contentDescription = null,
                        tint = if (isDeposit) StatusSuccess else StatusError,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = txCategoryColor.copy(alpha = 0.14f),
                        modifier = Modifier.padding(bottom = 2.dp)
                    ) {
                        Text(
                            text = txCategory.shortLabel,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = txCategoryColor,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    Text(text = trx.categoryPurpose, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text(
                        text = "Santri: ${trx.studentName} • Ref: ${trx.referenceNo}",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Pencatat: ${trx.recordedBy} • ${trx.date}",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isPendingRepayment) {
                        Text(
                            text = "Hutang: ${SimpRepository.formatRupiah(trx.remainingDebt)}",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = StatusError
                        )
                    } else if (isRepaid) {
                        Text(
                            text = "✓ Lunas (${trx.repaidAt})",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = StatusDeductedGreen
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = (if (isDeposit) "+ " else "- ") + SimpRepository.formatRupiah(trx.amount),
                        fontWeight = FontWeight.Black,
                        fontSize = 13.sp,
                        color = if (isDeposit) StatusSuccess else StatusError
                    )
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = when {
                            isPendingRepayment -> StatusError
                            isRepaid -> StatusDeductedGreenContainer
                            isDeposit -> StatusSuccessContainer
                            else -> StatusErrorContainer
                        },
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Text(
                            text = when {
                                isPendingRepayment -> "Hutang"
                                isRepaid -> "Lunas"
                                isDeposit -> "SETORAN"
                                else -> "PENARIKAN"
                            },
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                isPendingRepayment -> Color.White
                                isRepaid -> StatusDeductedGreen
                                isDeposit -> StatusSuccess
                                else -> StatusError
                            },
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }

                if (canDeleteTransaction) {
                    IconButton(
                        onClick = onDeleteTransaction,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("delete_pocket_money_trx_${trx.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Hapus Riwayat Transaksi",
                            tint = StatusError,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
