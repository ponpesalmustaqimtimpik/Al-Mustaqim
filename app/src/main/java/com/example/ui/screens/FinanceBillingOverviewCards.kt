package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.SimpRepository
import com.example.ui.theme.*

internal data class UnifiedPaymentTransactionItem(
    val id: String,
    val referenceNumber: String,
    val title: String,
    val categoryBadge: String,
    val studentId: String,
    val studentName: String,
    val payerOrActorName: String,
    val paymentMethod: String,
    val dateLabel: String,
    val amount: Long,
    val isIncoming: Boolean,
    val statusLabel: String,
    val linkedReceipt: Receipt? = null,
    val monitoringCategory: FinanceMonitoringCategory = FinanceMonitoringCategory.PEMASUKAN_LAINNYA
)

@Composable
internal fun FinanceBillingBannerCard(
    currentUser: UserProfile,
    isTreasurerOrStaff: Boolean,
    showTagihanSubTab: Boolean,
    pendingProofCount: Int,
    totalPaidIncomingAmount: Long,
    totalUnpaidAmount: Long,
    onOpenTopUpProofDialog: () -> Unit,
    onSelectSubTab: (Int) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = EmeraldContainer),
        elevation = CardDefaults.cardElevation(1.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                            .background(EmeraldPrimary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isTreasurerOrStaff) Icons.AutoMirrored.Filled.FactCheck else Icons.Default.AccountBalanceWallet,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isTreasurerOrStaff) "Meja Verifikasi" else "Tagihan & Bukti",
                            fontWeight = FontWeight.Black,
                            fontSize = 13.sp,
                            color = EmeraldPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${currentUser.role.title}: ${currentUser.name}",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (currentUser.role.canDepositPocketMoney && !isTreasurerOrStaff) {
                    Spacer(modifier = Modifier.width(8.dp))
                    FilledTonalButton(
                        onClick = onOpenTopUpProofDialog,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = EmeraldPrimary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(34.dp)
                            .testTag("billing_topup_proof_button")
                    ) {
                        Icon(Icons.Default.AddCard, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Setoran + Bukti", fontSize = 10.sp, fontWeight = FontWeight.Bold, softWrap = false, maxLines = 1)
                    }
                }
            }

            if (isTreasurerOrStaff) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (pendingProofCount > 0) StatusWarningContainer else MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSelectSubTab(0) }
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                            Text(
                                text = "Bukti Menunggu",
                                fontSize = 9.sp,
                                color = if (pendingProofCount > 0) StatusWarning else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            Text(
                                text = "$pendingProofCount Bukti",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp,
                                color = if (pendingProofCount > 0) StatusWarning else EmeraldPrimary,
                                maxLines = 1
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSelectSubTab(1) }
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                            Text(
                                text = "Riwayat Masuk",
                                fontSize = 9.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            Text(
                                text = SimpRepository.formatRupiah(totalPaidIncomingAmount),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.sp,
                                color = StatusSuccess,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (showTagihanSubTab) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSelectSubTab(2) }
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                Text(
                                    text = "Sisa Tunggakan",
                                    fontSize = 9.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                                Text(
                                    text = SimpRepository.formatRupiah(totalUnpaidAmount),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 11.sp,
                                    color = if (totalUnpaidAmount > 0) Color(0xFFC62828) else StatusSuccess,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TreasurerAutomationPanelCard(
    pendingProofCount: Int,
    canViewPocketMoney: Boolean,
    onApproveAllPendingProofs: () -> Unit,
    onAutoDebitAllEligible: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("treasurer_automation_panel_card"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                        imageVector = Icons.Default.AutoMode,
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Verifikasi & Auto-Debit",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp,
                        color = EmeraldPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (pendingProofCount > 0) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = StatusWarningContainer
                    ) {
                        Text(
                            text = "$pendingProofCount Menunggu",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            softWrap = false,
                            maxLines = 1,
                            color = StatusWarning,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onApproveAllPendingProofs,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .testTag("approve_all_proofs_button")
                ) {
                    Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Setujui Semua ($pendingProofCount)",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        softWrap = false,
                        maxLines = 1
                    )
                }

                if (canViewPocketMoney) {
                    OutlinedButton(
                        onClick = onAutoDebitAllEligible,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = DanaBlue),
                        border = BorderStroke(1.dp, DanaBlue),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .testTag("auto_debit_all_invoices_button")
                    ) {
                        Icon(Icons.Default.Savings, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Auto-Debit Saldo",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            softWrap = false,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun DanaDirectIntegrationBannerCard(
    onCopyDanaNumber: () -> Unit,
    onOpenDanaApp: () -> Unit,
    onShowQrisDana: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = DanaBlueContainer.copy(alpha = 0.5f)),
        border = BorderStroke(1.dp, DanaBlue.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(DanaBlue),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "D", color = Color.White, fontWeight = FontWeight.Black, fontSize = 17.sp)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Wallet DANA: 085700220282 a/n widodo",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = DanaBlue,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Bank BRI: 6042-01-032699-53-0 a.n. Diyah Mitakur Raifah",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                TextButton(
                    onClick = onCopyDanaNumber,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Salin No", fontSize = 10.sp, fontWeight = FontWeight.Bold, softWrap = false, maxLines = 1)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onOpenDanaApp,
                    colors = ButtonDefaults.buttonColors(containerColor = DanaBlue),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1.2f)
                        .height(34.dp)
                        .testTag("billing_open_dana_app_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Buka App DANA", fontSize = 10.sp, fontWeight = FontWeight.Bold, softWrap = false, maxLines = 1)
                }

                OutlinedButton(
                    onClick = onShowQrisDana,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = DanaBlue),
                    border = BorderStroke(1.dp, DanaBlue),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .testTag("billing_show_qris_dana_button")
                ) {
                    Icon(Icons.Default.QrCode, contentDescription = "QRIS DANA", modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("QRIS DANA", fontSize = 10.sp, fontWeight = FontWeight.Bold, softWrap = false, maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun FinanceBillingSubTabRow(
    selectedSubTab: Int,
    onSelectSubTab: (Int) -> Unit,
    proofCount: Int,
    pendingProofCount: Int,
    transactionCount: Int,
    invoiceCount: Int,
    showTagihanSubTab: Boolean
) {
    val subTabs = buildList {
        add("Verifikasi Bukti ($proofCount)" to Icons.AutoMirrored.Filled.FactCheck)
        add("Riwayat Transaksi ($transactionCount)" to Icons.Default.History)
        if (showTagihanSubTab) {
            add("Tagihan ($invoiceCount)" to Icons.AutoMirrored.Filled.ReceiptLong)
        }
    }
    ScrollableTabRow(
        selectedTabIndex = selectedSubTab.coerceAtMost((subTabs.size - 1).coerceAtLeast(0)),
        edgePadding = 0.dp,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = EmeraldPrimary,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
    ) {
        subTabs.forEachIndexed { idx, (label, icon) ->
            val isSelected = selectedSubTab == idx
            Tab(
                selected = isSelected,
                onClick = { onSelectSubTab(idx) },
                modifier = Modifier.testTag("billing_subtab_$idx"),
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(15.dp))
                        Text(
                            text = label,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                            fontSize = 11.sp,
                            softWrap = false,
                            maxLines = 1
                        )
                        if (idx == 0 && pendingProofCount > 0) {
                            Surface(shape = CircleShape, color = Color(0xFFE65100)) {
                                Text(
                                    text = "$pendingProofCount",
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            )
        }
    }
}

@Composable
internal fun BillingProofFilterCard(
    totalCount: Int,
    pendingCount: Int,
    pendingNominal: Long,
    approvedCount: Int,
    rejectedCount: Int,
    canViewPocketMoney: Boolean,
    showInternalSearch: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    statusFilter: String,
    onStatusFilterChange: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Verifikasi Bukti",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp,
                    color = EmeraldPrimary
                )
                Text(
                    text = "Menunggu: $pendingCount (${SimpRepository.formatRupiah(pendingNominal)}) • Sah: $approvedCount • Tolak: $rejectedCount",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (showInternalSearch) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("Cari bukti...", fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Default.Clear, contentDescription = "Hapus pencarian", modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("proof_search_input")
                )
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val chips = buildList {
                    add("Semua" to "Semua ($totalCount)")
                    add("Menunggu" to "Menunggu ($pendingCount)")
                    add("Disetujui" to "Disetujui ($approvedCount)")
                    add("Ditolak" to "Ditolak ($rejectedCount)")
                    add("Tagihan" to "Pelunasan Tagihan")
                    if (canViewPocketMoney) {
                        add("Top Up" to "Setoran Uang Saku")
                    }
                }
                items(chips) { (key, label) ->
                    FilterChip(
                        selected = statusFilter == key,
                        onClick = { onStatusFilterChange(key) },
                        label = { Text(label, fontSize = 10.sp, softWrap = false, maxLines = 1) },
                        modifier = Modifier.testTag("proof_filter_chip_$key")
                    )
                }
            }
        }
    }
}

@Composable
internal fun BillingTransactionFilterCard(
    totalCount: Int,
    canViewPocketMoney: Boolean,
    showInternalSearch: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    categoryFilter: String,
    onCategoryFilterChange: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Riwayat Transaksi",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp,
                    color = EmeraldPrimary
                )
                Text(
                    text = "Pelunasan, bukti & mutasi",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (showInternalSearch) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("Cari riwayat...", fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Default.Clear, contentDescription = "Hapus pencarian", modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("transaction_history_search_input")
                )
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val chips = buildList {
                    add("Semua" to "Semua Transaksi ($totalCount)")
                    add("Tagihan" to "Pelunasan Tagihan")
                    if (canViewPocketMoney) {
                        add("Top Up" to "Setoran Uang Saku")
                        add("Auto-Debit & Kantin" to "Auto-Debit & Kantin")
                    }
                }
                items(chips) { (key, label) ->
                    FilterChip(
                        selected = categoryFilter == key,
                        onClick = { onCategoryFilterChange(key) },
                        label = { Text(label, fontSize = 10.sp, softWrap = false, maxLines = 1) },
                        modifier = Modifier.testTag("history_filter_chip_$key")
                    )
                }
            }
        }
    }
}

@Composable
internal fun BillingGatewayOrderHistoryCard(
    scopedGatewayTxs: List<PaymentGatewayTransaction>,
    onCheckGatewayStatus: (String) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("gateway_order_history_card"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = DanaBlueContainer.copy(alpha = 0.25f)),
        border = BorderStroke(1.dp, DanaBlue.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Status Order Payment Gateway (${scopedGatewayTxs.size})",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 12.sp,
                color = DanaBlue
            )
            scopedGatewayTxs.take(5).forEach { gw ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${gw.studentName} • ${gw.orderId}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${SimpRepository.formatRupiah(gw.grossAmount)} • ${gw.channel.label} • ${gw.status.label}",
                            fontSize = 10.sp,
                            color = if (gw.status == GatewayTransactionStatus.SETTLEMENT) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (gw.status == GatewayTransactionStatus.PENDING) {
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = { onCheckGatewayStatus(gw.orderId) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(32.dp)
                                .testTag("btn_recheck_gateway_${gw.orderId}")
                        ) {
                            Text("Cek Status", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun BillingInvoiceSummaryFilterCard(
    totalUnpaidAmount: Long,
    invoiceStatusFilter: String,
    onInvoiceStatusFilterChange: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, GoldDark.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Total Tunggakan Tagihan Aktif:",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = SimpRepository.formatRupiah(totalUnpaidAmount),
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp,
                        color = if (totalUnpaidAmount > 0) StatusError else StatusSuccess
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (totalUnpaidAmount > 0) StatusErrorContainer else StatusSuccessContainer
                ) {
                    Text(
                        text = if (totalUnpaidAmount > 0) "Belum Lunas" else "Semua Lunas",
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        softWrap = false,
                        maxLines = 1,
                        color = if (totalUnpaidAmount > 0) StatusError else StatusSuccess,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf("Semua", "Belum Lunas", "Lunas")) { filter ->
                    FilterChip(
                        selected = invoiceStatusFilter == filter,
                        onClick = { onInvoiceStatusFilterChange(filter) },
                        label = { Text(filter, fontSize = 10.sp, softWrap = false, maxLines = 1) }
                    )
                }
            }
        }
    }
}
