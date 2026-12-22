package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.ui.components.LazyGridLoadMoreTrigger
import com.example.ui.components.LazyLoadMoreFooter
import com.example.ui.components.rememberLazyPaginationState
import com.example.ui.theme.EmeraldPrimary
import com.example.util.DanaIndonesiaIntegrationHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinanceBillingScreen(
    invoices: List<Invoice>,
    paymentProofs: List<PaymentProofSubmission>,
    currentUser: UserProfile,
    accessibleStudents: List<Student>,
    onStartPaymentForInvoice: (Invoice) -> Unit,
    onShowPaymentQr: (Student) -> Unit = {},
    onSubmitPaymentProof: (PaymentProofSubmission) -> Unit,
    onVerifyPaymentProof: (proofId: String, isApproved: Boolean) -> Unit,
    getStudentBalance: (String) -> Long = { 0L },
    onAutoDebitInvoiceFromSavings: (String) -> Unit = {},
    onAutoDebitAllEligible: () -> Unit = {},
    onApproveAllPendingProofs: () -> Unit = {},
    receipts: List<Receipt> = emptyList(),
    pocketMoneyTransactions: List<PocketMoneyTransaction> = emptyList(),
    paymentGatewayTransactions: List<PaymentGatewayTransaction> = emptyList(),
    onCheckGatewayStatus: (String) -> Unit = {},
    onViewReceipt: (Receipt) -> Unit = {},
    externalSearchQuery: String = "",
    selectedMonitoringCategory: FinanceMonitoringCategory = FinanceMonitoringCategory.ALL,
    headerContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedInvoiceForUpload by remember { mutableStateOf<Invoice?>(null) }
    var showTopUpProofDialog by remember { mutableStateOf(false) }
    var selectedProofForDetail by remember { mutableStateOf<PaymentProofSubmission?>(null) }

    val isTreasurerOrStaff = currentUser.role == UserRole.TREASURER ||
        currentUser.role.canManageFinance ||
        (currentUser.role != UserRole.GUARDIAN && currentUser.role != UserRole.STUDENT)

    val showTagihanSubTab = !(isTreasurerOrStaff && headerContent != null)
    var selectedSubTab by remember(currentUser.role, showTagihanSubTab) {
        mutableIntStateOf(if (isTreasurerOrStaff) 0 else 2)
    }

    var proofStatusFilter by remember { mutableStateOf("Semua") }
    var proofSearchQuery by remember { mutableStateOf("") }

    var historyCategoryFilter by remember { mutableStateOf("Semua") }
    var historySearchQuery by remember { mutableStateOf("") }

    var invoiceStatusFilter by remember { mutableStateOf("Semua") }

    val personalStudentId = remember(currentUser, accessibleStudents) {
        currentUser.linkedStudentId?.takeIf { it.isNotBlank() }
            ?: accessibleStudents.firstOrNull()?.id
            ?: "san_001"
    }

    val activeStudent = remember(accessibleStudents, personalStudentId) {
        accessibleStudents.find { it.id == personalStudentId } ?: accessibleStudents.firstOrNull()
    }

    val filteredInvoices = remember(invoices, personalStudentId, currentUser) {
        if (currentUser.role.isPersonalScopeOnly) {
            invoices.filter { it.studentId == personalStudentId }
        } else {
            invoices
        }
    }

    val displayedInvoices = remember(filteredInvoices, invoiceStatusFilter, externalSearchQuery, selectedMonitoringCategory) {
        val byMonitoring = if (selectedMonitoringCategory == FinanceMonitoringCategory.ALL) {
            filteredInvoices
        } else {
            filteredInvoices.filter { it.financeCategory() == selectedMonitoringCategory }
        }
        val byStatus = when (invoiceStatusFilter) {
            "Belum Lunas" -> byMonitoring.filter { it.status != InvoiceStatus.LUNAS }
            "Lunas" -> byMonitoring.filter { it.status == InvoiceStatus.LUNAS }
            else -> byMonitoring
        }
        val extQ = externalSearchQuery.trim().lowercase()
        if (extQ.isBlank()) {
            byStatus
        } else {
            byStatus.filter {
                it.studentName.lowercase().contains(extQ) ||
                    it.guardianName.lowercase().contains(extQ) ||
                    it.title.lowercase().contains(extQ) ||
                    it.invoiceNumber.lowercase().contains(extQ)
            }
        }
    }

    val filteredProofs = remember(paymentProofs, personalStudentId, currentUser) {
        if (currentUser.role.isPersonalScopeOnly) {
            paymentProofs.filter { it.studentId == personalStudentId }
        } else {
            paymentProofs
        }
    }

    val pendingProofCount = remember(filteredProofs) {
        filteredProofs.count { it.status == PaymentProofStatus.MENUNGGU_VERIFIKASI }
    }
    val approvedProofCount = remember(filteredProofs) {
        filteredProofs.count { it.status == PaymentProofStatus.DITERIMA }
    }
    val rejectedProofCount = remember(filteredProofs) {
        filteredProofs.count { it.status == PaymentProofStatus.DITOLAK }
    }
    val pendingProofNominal = remember(filteredProofs) {
        filteredProofs
            .filter { it.status == PaymentProofStatus.MENUNGGU_VERIFIKASI }
            .sumOf { it.amount }
    }

    val displayedProofs = remember(filteredProofs, proofStatusFilter, proofSearchQuery, externalSearchQuery, selectedMonitoringCategory) {
        val byMonitoring = if (selectedMonitoringCategory == FinanceMonitoringCategory.ALL) {
            filteredProofs
        } else {
            filteredProofs.filter { it.financeCategory() == selectedMonitoringCategory }
        }
        val statusFiltered = when (proofStatusFilter) {
            "Menunggu" -> byMonitoring.filter { it.status == PaymentProofStatus.MENUNGGU_VERIFIKASI }
            "Disetujui" -> byMonitoring.filter { it.status == PaymentProofStatus.DITERIMA }
            "Ditolak" -> byMonitoring.filter { it.status == PaymentProofStatus.DITOLAK }
            "Tagihan" -> byMonitoring.filter { it.proofPurposeType != "TOPUP_SALDO" }
            "Top Up" -> byMonitoring.filter { it.proofPurposeType == "TOPUP_SALDO" }
            else -> byMonitoring
        }
        val q = proofSearchQuery.trim().lowercase()
        val extQ = externalSearchQuery.trim().lowercase()
        statusFiltered.filter { proof ->
            val matchInternal = q.isBlank() ||
                proof.studentName.lowercase().contains(q) ||
                proof.senderAccountName.lowercase().contains(q) ||
                proof.invoiceTitle.lowercase().contains(q) ||
                proof.danaReferenceId.lowercase().contains(q) ||
                proof.paymentMethod.lowercase().contains(q)
            val matchExternal = extQ.isBlank() ||
                proof.studentName.lowercase().contains(extQ) ||
                proof.guardianName.lowercase().contains(extQ) ||
                proof.senderAccountName.lowercase().contains(extQ) ||
                proof.invoiceTitle.lowercase().contains(extQ) ||
                proof.danaReferenceId.lowercase().contains(extQ)
            matchInternal && matchExternal
        }
    }

    val unifiedTransactions = remember(
        receipts,
        filteredProofs,
        pocketMoneyTransactions,
        filteredInvoices,
        currentUser,
        personalStudentId,
        accessibleStudents
    ) {
        val list = mutableListOf<UnifiedPaymentTransactionItem>()
        val activeStudentName = activeStudent?.fullName ?: ""

        val scopedReceipts = if (currentUser.role.isPersonalScopeOnly) {
            receipts.filter {
                it.studentName.equals(activeStudentName, ignoreCase = true) ||
                    filteredInvoices.any { inv -> inv.invoiceNumber == it.invoiceNumber }
            }
        } else {
            receipts
        }

        scopedReceipts.forEach { rec ->
            list.add(
                UnifiedPaymentTransactionItem(
                    id = "rec_${rec.receiptNumber}",
                    referenceNumber = rec.receiptNumber,
                    title = rec.paymentTitle,
                    categoryBadge = "PELUNASAN TAGIHAN",
                    studentId = "",
                    studentName = rec.studentName,
                    payerOrActorName = rec.guardianName,
                    paymentMethod = rec.paymentMethod,
                    dateLabel = rec.issuedDate,
                    amount = rec.amount,
                    isIncoming = true,
                    statusLabel = "LUNAS TERVERIFIKASI",
                    linkedReceipt = rec,
                    monitoringCategory = rec.financeCategory()
                )
            )
        }

        filteredProofs
            .filter { it.status == PaymentProofStatus.DITERIMA }
            .forEach { proof ->
                val isTopUp = proof.proofPurposeType == "TOPUP_SALDO"
                val matchingReceipt = scopedReceipts.find {
                    it.transactionRef == proof.danaReferenceId ||
                        (it.studentName.equals(proof.studentName, ignoreCase = true) && it.amount == proof.amount)
                }
                if (matchingReceipt == null) {
                    val syntheticReceipt = Receipt(
                        receiptNumber = "KWT-VERIF-${proof.id.takeLast(5).uppercase()}",
                        transactionRef = proof.danaReferenceId.ifBlank { "DANA-REF-${proof.id.takeLast(6)}" },
                        invoiceNumber = proof.invoiceId.uppercase(),
                        studentName = proof.studentName,
                        studentNis = accessibleStudents.find { it.id == proof.studentId }?.nis ?: "2026.01.001",
                        guardianName = proof.guardianName,
                        paymentTitle = proof.invoiceTitle,
                        amount = proof.amount,
                        paymentMethod = proof.paymentMethod,
                        issuedDate = proof.submittedAt
                    )
                    list.add(
                        UnifiedPaymentTransactionItem(
                            id = "prf_hist_${proof.id}",
                            referenceNumber = proof.danaReferenceId.ifBlank { syntheticReceipt.receiptNumber },
                            title = proof.invoiceTitle,
                            categoryBadge = if (isTopUp) "SETORAN UANG SAKU" else "PELUNASAN TAGIHAN",
                            studentId = proof.studentId,
                            studentName = proof.studentName,
                            payerOrActorName = proof.senderAccountName,
                            paymentMethod = proof.paymentMethod,
                            dateLabel = proof.submittedAt,
                            amount = proof.amount,
                            isIncoming = true,
                            statusLabel = "DISETUJUI (${proof.verifiedBy ?: "Bendahara"})",
                            linkedReceipt = syntheticReceipt,
                            monitoringCategory = proof.financeCategory()
                        )
                    )
                }
            }

        val scopedPocketTxs = if (currentUser.role.canViewPocketMoney) {
            (if (currentUser.role.isPersonalScopeOnly) {
                pocketMoneyTransactions.filter { it.studentId == personalStudentId }
            } else {
                pocketMoneyTransactions
            }).filterActivePocketMoneyCycle()
        } else {
            emptyList()
        }

        scopedPocketTxs.forEach { tx ->
            val st = accessibleStudents.find { it.id == tx.studentId }
            val isAutoDebit = tx.categoryPurpose.contains("Auto-Debit", ignoreCase = true) ||
                tx.categoryPurpose.contains("Pelunasan", ignoreCase = true) ||
                tx.categoryPurpose.contains("Potong Saldo", ignoreCase = true)
            val isCashWithdrawal = tx.type == PocketMoneyType.OUT && (
                tx.categoryPurpose.contains("Tunai", ignoreCase = true) ||
                    tx.categoryPurpose.contains("Cash", ignoreCase = true) ||
                    tx.categoryPurpose.contains("Jatah Rutin", ignoreCase = true)
                )
            val categoryLabel = when {
                tx.type == PocketMoneyType.IN -> "SETORAN UANG SAKU"
                isAutoDebit -> "AUTO-DEBIT TAGIHAN"
                isCashWithdrawal -> "TARIK TUNAI (CASH)"
                else -> "PENARIKAN / KANTIN"
            }
            val resolvedMethod = when {
                tx.type == PocketMoneyType.IN -> "Setor Tabungan"
                isCashWithdrawal -> "Kas Tunai (Cash) Loket Bendahara"
                isAutoDebit -> "Auto-Debit Tabungan Santri"
                else -> "Dompet Tabungan & Kartu RFID"
            }
            val syntheticReceipt = Receipt(
                receiptNumber = "KWT-MUT-${tx.id.takeLast(5).uppercase()}",
                transactionRef = tx.referenceNo.ifBlank { "DANA-MUT-${tx.id.takeLast(6).uppercase()}" },
                invoiceNumber = if (tx.type == PocketMoneyType.IN) "TOPUP-${st?.nis ?: "2026"}" else "MUTASI-${st?.nis ?: "2026"}",
                studentName = st?.fullName ?: tx.studentName,
                studentNis = st?.nis ?: "2026.01.001",
                guardianName = tx.recordedBy,
                paymentTitle = tx.categoryPurpose,
                amount = tx.amount,
                paymentMethod = resolvedMethod,
                issuedDate = tx.date
            )
            list.add(
                UnifiedPaymentTransactionItem(
                    id = "pm_hist_${tx.id}",
                    referenceNumber = syntheticReceipt.transactionRef,
                    title = tx.categoryPurpose,
                    categoryBadge = categoryLabel,
                    studentId = tx.studentId,
                    studentName = st?.fullName ?: tx.studentName,
                    payerOrActorName = tx.recordedBy,
                    paymentMethod = resolvedMethod,
                    dateLabel = tx.date,
                    amount = tx.amount,
                    isIncoming = tx.type == PocketMoneyType.IN,
                    statusLabel = if (tx.type == PocketMoneyType.IN) "SALDO MASUK" else if (isCashWithdrawal) "CAIR TUNAI" else "SALDO KELUAR",
                    linkedReceipt = syntheticReceipt,
                    monitoringCategory = tx.financeCategory()
                )
            )
        }

        if (list.isEmpty()) {
            filteredInvoices
                .filter { it.status == InvoiceStatus.LUNAS || it.paidAmount > 0L }
                .forEach { inv ->
                    val syntheticReceipt = Receipt(
                        receiptNumber = "KWT-${inv.invoiceNumber}",
                        transactionRef = "DANA-${inv.id.uppercase()}",
                        invoiceNumber = inv.invoiceNumber,
                        studentName = inv.studentName,
                        studentNis = accessibleStudents.find { it.id == inv.studentId }?.nis ?: "2026.01.001",
                        guardianName = inv.guardianName,
                        paymentTitle = inv.title,
                        amount = inv.paidAmount.takeIf { it > 0L } ?: inv.amount,
                        paymentMethod = "DANA E-Wallet / QRIS Pesantren",
                        issuedDate = inv.createdAt
                    )
                    list.add(
                        UnifiedPaymentTransactionItem(
                            id = "inv_hist_${inv.id}",
                            referenceNumber = syntheticReceipt.receiptNumber,
                            title = inv.title,
                            categoryBadge = "PELUNASAN TAGIHAN",
                            studentId = inv.studentId,
                            studentName = inv.studentName,
                            payerOrActorName = inv.guardianName,
                            paymentMethod = "QRIS / DANA Indonesia",
                            dateLabel = inv.createdAt,
                            amount = syntheticReceipt.amount,
                            isIncoming = true,
                            statusLabel = "LUNAS TERVERIFIKASI",
                            linkedReceipt = syntheticReceipt
                        )
                    )
                }
        }

        list
    }

    val displayedTransactions = remember(
        unifiedTransactions,
        historyCategoryFilter,
        historySearchQuery,
        externalSearchQuery,
        selectedMonitoringCategory
    ) {
        val byMonitoring = if (selectedMonitoringCategory == FinanceMonitoringCategory.ALL) {
            unifiedTransactions
        } else {
            unifiedTransactions.filter { it.monitoringCategory == selectedMonitoringCategory }
        }
        val categoryFiltered = when (historyCategoryFilter) {
            "Tagihan" -> byMonitoring.filter { it.categoryBadge == "PELUNASAN TAGIHAN" }
            "Top Up" -> byMonitoring.filter { it.categoryBadge == "SETORAN UANG SAKU" }
            "Auto-Debit & Kantin" -> byMonitoring.filter {
                it.categoryBadge == "AUTO-DEBIT TAGIHAN" ||
                    it.categoryBadge == "PENARIKAN / KANTIN" ||
                    it.categoryBadge == "TARIK TUNAI"
            }
            else -> byMonitoring
        }
        val q = historySearchQuery.trim().lowercase()
        val extQ = externalSearchQuery.trim().lowercase()
        categoryFiltered.filter { item ->
            val matchInternal = q.isBlank() ||
                item.studentName.lowercase().contains(q) ||
                item.title.lowercase().contains(q) ||
                item.referenceNumber.lowercase().contains(q) ||
                item.payerOrActorName.lowercase().contains(q) ||
                item.paymentMethod.lowercase().contains(q)
            val matchExternal = extQ.isBlank() ||
                item.studentName.lowercase().contains(extQ) ||
                item.title.lowercase().contains(extQ) ||
                item.referenceNumber.lowercase().contains(extQ) ||
                item.payerOrActorName.lowercase().contains(extQ)
            matchInternal && matchExternal
        }
    }

    val scopedGatewayTxs = remember(paymentGatewayTransactions, currentUser.role, personalStudentId) {
        if (currentUser.role.isPersonalScopeOnly) {
            paymentGatewayTransactions.filter { it.studentId == personalStudentId }
        } else {
            paymentGatewayTransactions
        }
    }

    val totalUnpaidAmount = remember(filteredInvoices) {
        filteredInvoices.filter { it.status != InvoiceStatus.LUNAS }.sumOf { it.remainingBalance }
    }

    val totalPaidIncomingAmount = remember(unifiedTransactions) {
        unifiedTransactions.filter { it.isIncoming }.sumOf { it.amount }
    }

    val accessibleStudentById = remember(accessibleStudents) {
        accessibleStudents.associateBy { it.id }
    }

    val billingGridState = rememberLazyGridState()
    val proofsPagination = rememberLazyPaginationState(
        totalCount = displayedProofs.size,
        initialPageSize = 20,
        pageStep = 20,
        resetKey = listOf(selectedSubTab, proofStatusFilter, externalSearchQuery.trim(), selectedMonitoringCategory)
    )
    val transactionsPagination = rememberLazyPaginationState(
        totalCount = displayedTransactions.size,
        initialPageSize = 25,
        pageStep = 25,
        resetKey = listOf(selectedSubTab, historyCategoryFilter, historySearchQuery.trim(), externalSearchQuery.trim(), selectedMonitoringCategory)
    )
    val invoicesPagination = rememberLazyPaginationState(
        totalCount = displayedInvoices.size,
        initialPageSize = 20,
        pageStep = 20,
        resetKey = listOf(selectedSubTab, invoiceStatusFilter, externalSearchQuery.trim(), selectedMonitoringCategory)
    )
    val pagedProofs = remember(displayedProofs, proofsPagination.visibleCount) {
        if (displayedProofs.size <= proofsPagination.visibleCount) displayedProofs
        else displayedProofs.subList(0, proofsPagination.visibleCount)
    }
    val pagedTransactions = remember(displayedTransactions, transactionsPagination.visibleCount) {
        if (displayedTransactions.size <= transactionsPagination.visibleCount) displayedTransactions
        else displayedTransactions.subList(0, transactionsPagination.visibleCount)
    }
    val pagedInvoices = remember(displayedInvoices, invoicesPagination.visibleCount) {
        if (displayedInvoices.size <= invoicesPagination.visibleCount) displayedInvoices
        else displayedInvoices.subList(0, invoicesPagination.visibleCount)
    }

    val activeTabHasMore = when (selectedSubTab) {
        0 -> proofsPagination.hasMore
        1 -> transactionsPagination.hasMore
        else -> invoicesPagination.hasMore
    }
    LazyGridLoadMoreTrigger(
        gridState = billingGridState,
        hasMore = activeTabHasMore,
        onLoadMore = {
            when (selectedSubTab) {
                0 -> proofsPagination.loadMore()
                1 -> transactionsPagination.loadMore()
                else -> invoicesPagination.loadMore()
            }
        }
    )

    LazyVerticalGrid(
        state = billingGridState,
        columns = GridCells.Adaptive(minSize = 320.dp),
        modifier = modifier
            .fillMaxSize()
            .testTag("finance_billing_screen"),
        contentPadding = PaddingValues(bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (headerContent != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                headerContent()
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            FinanceBillingBannerCard(
                currentUser = currentUser,
                isTreasurerOrStaff = isTreasurerOrStaff,
                showTagihanSubTab = showTagihanSubTab,
                pendingProofCount = pendingProofCount,
                totalPaidIncomingAmount = totalPaidIncomingAmount,
                totalUnpaidAmount = totalUnpaidAmount,
                onOpenTopUpProofDialog = { showTopUpProofDialog = true },
                onSelectSubTab = { selectedSubTab = it }
            )
        }

        if (currentUser.role.canManageFinance) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                TreasurerAutomationPanelCard(
                    pendingProofCount = pendingProofCount,
                    canViewPocketMoney = currentUser.role.canViewPocketMoney,
                    onApproveAllPendingProofs = onApproveAllPendingProofs,
                    onAutoDebitAllEligible = onAutoDebitAllEligible
                )
            }
        }

        if (currentUser.role.canAccessQrisDana && !isTreasurerOrStaff) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                DanaDirectIntegrationBannerCard(
                    onCopyDanaNumber = {
                        DanaIndonesiaIntegrationHelper.copyDanaMerchantNumber(context)
                    },
                    onOpenDanaApp = {
                        val targetStudent = activeStudent
                        val totalUnpaid = filteredInvoices
                            .filter { it.status != InvoiceStatus.LUNAS }
                            .sumOf { it.remainingBalance }
                            .takeIf { it > 0L } ?: 100_000L
                        DanaIndonesiaIntegrationHelper.openDanaIndonesiaAppForPayment(
                            context = context,
                            amount = totalUnpaid,
                            purpose = "Pembayaran Syahriah / Setoran Uang Saku",
                            studentName = targetStudent?.fullName ?: currentUser.name,
                            studentNis = targetStudent?.nis ?: ""
                        )
                    },
                    onShowQrisDana = {
                        if (activeStudent != null) {
                            onShowPaymentQr(activeStudent)
                        }
                    }
                )
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            FinanceBillingSubTabRow(
                selectedSubTab = selectedSubTab,
                onSelectSubTab = { selectedSubTab = it },
                proofCount = filteredProofs.size,
                pendingProofCount = pendingProofCount,
                transactionCount = unifiedTransactions.size,
                invoiceCount = filteredInvoices.size,
                showTagihanSubTab = showTagihanSubTab
            )
        }

        if (selectedSubTab == 0) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                BillingProofFilterCard(
                    totalCount = filteredProofs.size,
                    pendingCount = pendingProofCount,
                    pendingNominal = pendingProofNominal,
                    approvedCount = approvedProofCount,
                    rejectedCount = rejectedProofCount,
                    canViewPocketMoney = currentUser.role.canViewPocketMoney,
                    showInternalSearch = headerContent == null,
                    searchQuery = proofSearchQuery,
                    onSearchQueryChange = { proofSearchQuery = it },
                    statusFilter = proofStatusFilter,
                    onStatusFilterChange = { proofStatusFilter = it }
                )
            }

            if (displayedProofs.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudDone,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = "Tidak ada bukti",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = if (isTreasurerOrStaff) "Belum ada kiriman bukti untuk diverifikasi" else "Unggah bukti transfer DANA/Bank",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(
                    items = pagedProofs,
                    key = { "proof_${it.id}" },
                    contentType = { "payment_proof_card" }
                ) { proof ->
                    val studentSavings = getStudentBalance(proof.studentId)
                    PaymentProofCard(
                        proof = proof,
                        isStaff = isTreasurerOrStaff,
                        studentSavingsBalance = studentSavings,
                        onVerify = { isApproved -> onVerifyPaymentProof(proof.id, isApproved) },
                        onInspectDetail = { selectedProofForDetail = proof },
                        onOpenReceipt = {
                            val matchingReceipt = receipts.find {
                                it.transactionRef == proof.danaReferenceId ||
                                    (it.studentName.equals(proof.studentName, ignoreCase = true) && it.amount == proof.amount)
                            } ?: Receipt(
                                receiptNumber = "KWT-VERIF-${proof.id.takeLast(5).uppercase()}",
                                transactionRef = proof.danaReferenceId.ifBlank { "DANA-REF-${proof.id.takeLast(6)}" },
                                invoiceNumber = proof.invoiceId.uppercase(),
                                studentName = proof.studentName,
                                studentNis = accessibleStudentById[proof.studentId]?.nis ?: "2026.01.001",
                                guardianName = proof.guardianName,
                                paymentTitle = proof.invoiceTitle,
                                amount = proof.amount,
                                paymentMethod = proof.paymentMethod,
                                issuedDate = proof.submittedAt
                            )
                            onViewReceipt(matchingReceipt)
                        }
                    )
                }
                if (proofsPagination.hasMore) {
                    item(
                        key = "billing_proofs_load_more",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = { "load_more_footer" }
                    ) {
                        LazyLoadMoreFooter(
                            shownCount = pagedProofs.size,
                            totalCount = displayedProofs.size,
                            itemLabel = "bukti bayar",
                            onLoadMore = { proofsPagination.loadMore() },
                            testTag = "billing_proofs_load_more_footer"
                        )
                    }
                }
            }
        }

        if (selectedSubTab == 1) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                BillingTransactionFilterCard(
                    totalCount = unifiedTransactions.size,
                    canViewPocketMoney = currentUser.role.canViewPocketMoney,
                    showInternalSearch = headerContent == null,
                    searchQuery = historySearchQuery,
                    onSearchQueryChange = { historySearchQuery = it },
                    categoryFilter = historyCategoryFilter,
                    onCategoryFilterChange = { historyCategoryFilter = it }
                )
            }

            if (scopedGatewayTxs.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    BillingGatewayOrderHistoryCard(
                        scopedGatewayTxs = scopedGatewayTxs,
                        onCheckGatewayStatus = onCheckGatewayStatus
                    )
                }
            }

            if (displayedTransactions.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = "Belum ada riwayat transaksi yang sesuai filter",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            } else {
                items(
                    items = pagedTransactions,
                    key = { it.id },
                    contentType = { "billing_mutation_card" }
                ) { tx ->
                    TreasurerTransactionHistoryCard(
                        transaction = tx,
                        onOpenReceipt = {
                            tx.linkedReceipt?.let(onViewReceipt)
                        }
                    )
                }
                if (transactionsPagination.hasMore) {
                    item(
                        key = "billing_transactions_load_more",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = { "load_more_footer" }
                    ) {
                        LazyLoadMoreFooter(
                            shownCount = pagedTransactions.size,
                            totalCount = displayedTransactions.size,
                            itemLabel = "mutasi",
                            onLoadMore = { transactionsPagination.loadMore() },
                            testTag = "billing_transactions_load_more_footer"
                        )
                    }
                }
            }
        }

        if (selectedSubTab == 2) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                BillingInvoiceSummaryFilterCard(
                    totalUnpaidAmount = totalUnpaidAmount,
                    invoiceStatusFilter = invoiceStatusFilter,
                    onInvoiceStatusFilterChange = { invoiceStatusFilter = it }
                )
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = "Daftar Tagihan Bulan Ini (${displayedInvoices.size}):",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = EmeraldPrimary
                )
            }

            items(
                items = pagedInvoices,
                key = { it.id },
                contentType = { "invoice_billing_card" }
            ) { invoice ->
                val studentBalance = getStudentBalance(invoice.studentId)
                InvoiceBillingCard(
                    invoice = invoice,
                    studentSavingsBalance = studentBalance,
                    isStaff = isTreasurerOrStaff,
                    canViewPocketMoney = currentUser.role.canViewPocketMoney,
                    canAccessQrisDana = currentUser.role.canAccessQrisDana && !isTreasurerOrStaff,
                    onPayViaDana = { onStartPaymentForInvoice(invoice) },
                    onAutoDebitSavings = { onAutoDebitInvoiceFromSavings(invoice.id) },
                    onShowQr = {
                        val targetStudent = accessibleStudentById[invoice.studentId]
                            ?: accessibleStudents.firstOrNull()
                        if (targetStudent != null) {
                            onShowPaymentQr(targetStudent)
                        }
                    },
                    onUploadProof = { selectedInvoiceForUpload = invoice }
                )
            }

            if (invoicesPagination.hasMore) {
                item(
                    key = "billing_invoices_load_more",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = { "load_more_footer" }
                ) {
                    LazyLoadMoreFooter(
                        shownCount = pagedInvoices.size,
                        totalCount = displayedInvoices.size,
                        itemLabel = "tagihan",
                        onLoadMore = { invoicesPagination.loadMore() },
                        testTag = "billing_invoices_load_more_footer"
                    )
                }
            }

            if (filteredProofs.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Unggahan Bukti Transfer Terbaru (${filteredProofs.size}):",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = EmeraldPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { selectedSubTab = 0 }) {
                            Text("Buka Verifikasi", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                items(filteredProofs.take(3), key = { "preview_proof_${it.id}" }) { proof ->
                    PaymentProofCard(
                        proof = proof,
                        isStaff = isTreasurerOrStaff,
                        studentSavingsBalance = getStudentBalance(proof.studentId),
                        onVerify = { isApproved -> onVerifyPaymentProof(proof.id, isApproved) },
                        onInspectDetail = { selectedProofForDetail = proof }
                    )
                }
            }
        }
    }

    selectedProofForDetail?.let { proof ->
        PaymentProofDetailDialog(
            proof = proof,
            isStaff = isTreasurerOrStaff,
            studentSavingsBalance = getStudentBalance(proof.studentId),
            canViewPocketMoney = currentUser.role.canViewPocketMoney,
            onDismiss = { selectedProofForDetail = null },
            onVerify = { isApproved ->
                onVerifyPaymentProof(proof.id, isApproved)
                selectedProofForDetail = null
            }
        )
    }

    selectedInvoiceForUpload?.let { inv ->
        UploadPaymentProofDialog(
            invoice = inv,
            currentUser = currentUser,
            accessibleStudents = accessibleStudents,
            initialPurposeType = "TAGIHAN",
            onDismiss = { selectedInvoiceForUpload = null },
            onSubmitProof = { proof ->
                onSubmitPaymentProof(proof)
                selectedInvoiceForUpload = null
            }
        )
    }

    if (showTopUpProofDialog && currentUser.role.canDepositPocketMoney) {
        val defaultStudent = activeStudent ?: accessibleStudents.firstOrNull()
        val syntheticTopUpInvoice = Invoice(
            id = "topup_${defaultStudent?.id ?: "umum"}_${System.currentTimeMillis().toString().takeLast(4)}",
            invoiceNumber = "TOPUP-${defaultStudent?.nis ?: "2026"}",
            studentId = defaultStudent?.id ?: "umum",
            studentName = defaultStudent?.fullName ?: "Santri",
            guardianName = defaultStudent?.guardianName ?: currentUser.name,
            title = if (isTreasurerOrStaff) "Setoran Uang Saku Santri" else "Setoran Uang Saku & Tabungan DANA",
            category = "Setoran Uang Saku",
            amount = 100_000L,
            dueDate = "Hari Ini",
            createdAt = "Hari Ini"
        )
        UploadPaymentProofDialog(
            invoice = syntheticTopUpInvoice,
            currentUser = currentUser,
            accessibleStudents = accessibleStudents,
            initialPurposeType = "TOPUP_SALDO",
            onDismiss = { showTopUpProofDialog = false },
            onSubmitProof = { proof ->
                onSubmitPaymentProof(proof)
                showTopUpProofDialog = false
            }
        )
    }
}
