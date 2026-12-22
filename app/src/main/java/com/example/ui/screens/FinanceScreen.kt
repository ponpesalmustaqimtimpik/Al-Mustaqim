package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.SimpRepository
import com.example.ui.components.BulkWhatsAppBroadcastDialog
import com.example.ui.components.CreateInvoiceDialog
import com.example.ui.components.OperationalCashbookSection
import com.example.ui.components.UnifiedManualTransferDialog
import com.example.ui.components.UnifiedTariffDialog
import com.example.ui.components.WaNotificationCategory
import com.example.ui.components.WeeklyAutoDeductionSubmenuSection
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess

private enum class FinanceSubTab(val legacyIndex: Int) {
    UANG_SAKU(0),
    SYAHRIYAH(1),
    BUKTI(2),
    KUITANSI(3),
    KAS_OPERASIONAL(4),
    POTONG_2RB(5)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinanceScreen(
    currentUser: UserProfile,
    students: List<Student>,
    invoices: List<Invoice>,
    receipts: List<Receipt>,
    pocketMoneyTransactions: List<PocketMoneyTransaction> = emptyList(),
    pocketMoneyAuditLogs: List<PocketMoneyAuditLog> = emptyList(),
    rfidCards: Map<String, StudentRfidCard> = emptyMap(),
    paymentProofs: List<PaymentProofSubmission> = emptyList(),
    monthlyFeeConfig: MonthlyFeeConfig = MonthlyFeeConfig(),
    showManualTransferDialog: Boolean = false,
    showMonthlyFeeConfigDialog: Boolean = false,
    filterStatus: String,
    showCreateInvoiceDialog: Boolean,
    onFilterChange: (String) -> Unit,
    onOpenCreateInvoice: (Boolean) -> Unit,
    onCreateInvoice: (Invoice) -> Unit,
    onStartPayment: (Invoice) -> Unit,
    onViewReceipt: (Receipt) -> Unit,
    onOpenManualTransferDialog: (Boolean) -> Unit = {},
    onOpenMonthlyFeeConfigDialog: (Boolean) -> Unit = {},
    onOpenTariffAdminScreen: () -> Unit = {},
    onSubmitManualTransfer: (ManualTransferReceiptRequest) -> Unit = {},
    onSaveMonthlyFeeConfig: (MonthlyFeeConfig) -> Unit = {},
    onGenerateBatchInvoices: (MonthlyFeeConfig, String) -> Unit = { _, _ -> },
    onTopUpPocketMoney: (String, Long, String) -> Unit = { _, _, _ -> },
    onWithdrawPocketMoney: (String, Long, String, String) -> Unit = { _, _, _, _ -> },
    onCancelScheduledPocketMoney: (String, String, String) -> Unit = { _, _, _ -> },
    onShowPaymentQr: (Student) -> Unit = {},
    onSendReminderNotification: (Invoice) -> Unit = {},
    onOpenRfidSettings: (Student) -> Unit = {},
    onOpenCanteenTerminal: () -> Unit = {},
    onSubmitPaymentProof: (PaymentProofSubmission) -> Unit = {},
    onVerifyPaymentProof: (String, Boolean) -> Unit = { _, _ -> },
    onAutoDebitInvoiceFromSavings: (String) -> Unit = {},
    onAutoDebitAllEligible: () -> Unit = {},
    onApproveAllPendingProofs: () -> Unit = {},
    onAddNewStudentClick: () -> Unit = {},
    initialFinanceTab: Int? = null,
    onConsumeInitialFinanceTab: () -> Unit = {},
    initialFocusedStudentId: String? = null,
    onConsumeInitialFocusedStudentId: () -> Unit = {},
    operationalExpenses: List<OperationalExpense> = emptyList(),
    paymentGatewayTransactions: List<PaymentGatewayTransaction> = emptyList(),
    onCheckGatewayStatus: (String) -> Unit = {},
    onAddOperationalExpense: (OperationalExpense) -> Unit = {},
    onDeleteOperationalExpense: (String) -> Unit = {},
    onLogoutOfficerFinance: () -> Unit = {}
) {
    val context = LocalContext.current
    var requestedCashSubMenu by remember { mutableIntStateOf(0) }
    val canViewPocketMoney = currentUser.role.canViewPocketMoney
    val canViewSyahriyahAndReceipts = currentUser.role.canViewSyahriyahAndReceiptsInFinance
    val canViewCashbook = currentUser.role.canViewCashbookInFinance
    val pendingProofCount = remember(paymentProofs) {
        paymentProofs.count { it.status == PaymentProofStatus.MENUNGGU_VERIFIKASI }
    }
    val financeTabs = remember(
        canViewPocketMoney,
        canViewSyahriyahAndReceipts,
        canViewCashbook,
        currentUser.role,
        pendingProofCount
    ) {
        buildList {
            if (canViewPocketMoney) {
                add(Triple(FinanceSubTab.UANG_SAKU, "Uang Saku", Icons.Default.Savings))
            }
            if (canViewSyahriyahAndReceipts) {
                add(Triple(FinanceSubTab.SYAHRIYAH, "Syahriyah", Icons.AutoMirrored.Filled.ReceiptLong))
                add(
                    Triple(
                        FinanceSubTab.BUKTI,
                        "Bukti" + (if (pendingProofCount > 0) " ($pendingProofCount)" else ""),
                        Icons.AutoMirrored.Filled.FactCheck
                    )
                )
                add(Triple(FinanceSubTab.KUITANSI, "Kuitansi", Icons.Default.TaskAlt))
            }
            if (canViewCashbook) {
                val kasLabel = if (currentUser.role == UserRole.STUDENT_OFFICER) "Kas" else "Kas Operasional"
                add(Triple(FinanceSubTab.KAS_OPERASIONAL, kasLabel, Icons.Default.AccountBalance))
            }
            if (currentUser.role == UserRole.TREASURER) {
                add(Triple(FinanceSubTab.POTONG_2RB, "Potong 2rb/Mgg", Icons.Default.EventRepeat))
            }
        }
    }
    var selectedSubTab by remember(currentUser.role) {
        mutableStateOf(financeTabs.firstOrNull()?.first)
    }
    LaunchedEffect(financeTabs) {
        if (financeTabs.none { it.first == selectedSubTab }) {
            selectedSubTab = financeTabs.firstOrNull()?.first
        }
    }
    LaunchedEffect(initialFinanceTab, financeTabs) {
        if (initialFinanceTab != null) {
            val requested = FinanceSubTab.entries.find { it.legacyIndex == initialFinanceTab }
            selectedSubTab = if (requested != null && financeTabs.any { it.first == requested }) {
                requested
            } else {
                financeTabs.firstOrNull()?.first
            }
            onConsumeInitialFinanceTab()
        }
    }
    LaunchedEffect(Unit) {
        val autoCount = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            SimpRepository.getInstance().checkAndRunAutoWeekly2rbIfMingguMalamSenin()
        }
        if (autoCount > 0) {
            android.widget.Toast.makeText(
                context,
                "⚡ Kas Mingguan Otomatis Rp 2.000: $autoCount santri",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }

    var selectedInvoiceForProofUpload by remember { mutableStateOf<Invoice?>(null) }
    var showBulkWhatsAppDialog by remember { mutableStateOf(false) }
    var bulkWhatsAppInitialCategory by remember { mutableStateOf(WaNotificationCategory.SYAHRIYAH) }
    var financeNameSearchQuery by remember { mutableStateOf("") }

    val studentBalanceMap = remember(students, pocketMoneyTransactions) {
        computeAllStudentPocketMoneyBalances(students, pocketMoneyTransactions)
    }

    val headerAndTabsContent = remember(
        currentUser.role,
        financeTabs,
        selectedSubTab,
        onLogoutOfficerFinance,
        onAddNewStudentClick
    ) {
        @Composable {
            FinanceHeaderAndTabs(
                currentUserRole = currentUser.role,
                financeTabs = financeTabs,
                selectedSubTab = selectedSubTab,
                onSelectTab = { selectedSubTab = it },
                onLogoutOfficerFinance = onLogoutOfficerFinance,
                onAddNewStudentClick = onAddNewStudentClick
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("finance_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            OutlinedTextField(
                value = financeNameSearchQuery,
                onValueChange = { financeNameSearchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .testTag("finance_name_search_input"),
                placeholder = { Text("Cari santri / transaksi...", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Cari nama santri di menu keuangan", tint = EmeraldPrimary, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (financeNameSearchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { financeNameSearchQuery = "" },
                            modifier = Modifier.testTag("finance_name_search_clear")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Hapus kata kunci pencarian", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                textStyle = LocalTextStyle.current.copy(fontSize = 13.sp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = EmeraldPrimary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                )
            )

            when {
                selectedSubTab == FinanceSubTab.UANG_SAKU && canViewPocketMoney -> {
                    PocketMoneySection(
                        currentUser = currentUser,
                        students = students,
                        transactions = pocketMoneyTransactions,
                        invoices = invoices,
                        rfidCards = rfidCards,
                        onTopUp = onTopUpPocketMoney,
                        onSubmitTopUpProof = onSubmitPaymentProof,
                        onWithdraw = onWithdrawPocketMoney,
                        onCancelScheduledWithdrawal = onCancelScheduledPocketMoney,
                        onOpenRfidSettings = onOpenRfidSettings,
                        onOpenCanteenTerminal = onOpenCanteenTerminal,
                        onAddNewStudentClick = onAddNewStudentClick,
                        externalSearchQuery = financeNameSearchQuery,
                        initialFocusedStudentId = initialFocusedStudentId,
                        onConsumeInitialFocusedStudentId = onConsumeInitialFocusedStudentId,
                        onNavigateToFinanceTab = { legacyIdx ->
                            val target = FinanceSubTab.entries.find { it.legacyIndex == legacyIdx }
                            if (target != null && financeTabs.any { it.first == target }) selectedSubTab = target
                        },
                        headerContent = headerAndTabsContent,
                        modifier = Modifier.weight(1f)
                    )
                }
                selectedSubTab == FinanceSubTab.SYAHRIYAH && canViewSyahriyahAndReceipts -> {
                    SyahriyahSection(
                        currentUser = currentUser,
                        students = students,
                        invoices = invoices,
                        receipts = receipts,
                        pocketMoneyTransactions = pocketMoneyTransactions,
                        monthlyFeeConfig = monthlyFeeConfig,
                        studentBalanceMap = studentBalanceMap,
                        onOpenCreateInvoice = onOpenCreateInvoice,
                        onOpenManualTransferDialog = onOpenManualTransferDialog,
                        onOpenMonthlyFeeConfigDialog = onOpenMonthlyFeeConfigDialog,
                        onOpenTariffAdminScreen = onOpenTariffAdminScreen,
                        onSaveMonthlyFeeConfig = onSaveMonthlyFeeConfig,
                        onSubmitManualTransfer = onSubmitManualTransfer,
                        onAutoDebitInvoiceFromSavings = onAutoDebitInvoiceFromSavings,
                        onAutoDebitAllEligible = onAutoDebitAllEligible,
                        onShowBulkWhatsAppDialog = {
                            bulkWhatsAppInitialCategory = WaNotificationCategory.SYAHRIYAH
                            showBulkWhatsAppDialog = true
                        },
                        onStartPayment = onStartPayment,
                        onShowPaymentQr = onShowPaymentQr,
                        onSendReminderNotification = onSendReminderNotification,
                        onUploadProofClick = { inv -> selectedInvoiceForProofUpload = inv },
                        onViewReceipt = onViewReceipt,
                        onAddNewStudentClick = onAddNewStudentClick,
                        externalStatusFilter = filterStatus,
                        externalSearchQuery = financeNameSearchQuery,
                        headerContent = headerAndTabsContent,
                        modifier = Modifier.weight(1f)
                    )
                }
                selectedSubTab == FinanceSubTab.BUKTI && canViewSyahriyahAndReceipts -> {
                    FinanceBillingScreen(
                        invoices = invoices,
                        paymentProofs = paymentProofs,
                        currentUser = currentUser,
                        accessibleStudents = students,
                        onStartPaymentForInvoice = onStartPayment,
                        onShowPaymentQr = onShowPaymentQr,
                        onSubmitPaymentProof = onSubmitPaymentProof,
                        onVerifyPaymentProof = onVerifyPaymentProof,
                        getStudentBalance = { stId -> studentBalanceMap[stId] ?: 0L },
                        onAutoDebitInvoiceFromSavings = onAutoDebitInvoiceFromSavings,
                        onAutoDebitAllEligible = onAutoDebitAllEligible,
                        onApproveAllPendingProofs = onApproveAllPendingProofs,
                        receipts = receipts,
                        pocketMoneyTransactions = pocketMoneyTransactions,
                        paymentGatewayTransactions = paymentGatewayTransactions,
                        onCheckGatewayStatus = onCheckGatewayStatus,
                        onViewReceipt = onViewReceipt,
                        externalSearchQuery = financeNameSearchQuery,
                        headerContent = headerAndTabsContent,
                        modifier = Modifier.weight(1f)
                    )
                }
                selectedSubTab == FinanceSubTab.KUITANSI && canViewSyahriyahAndReceipts -> {
                    FinanceKuitansiSection(
                        currentUser = currentUser,
                        receipts = receipts,
                        pocketMoneyAuditLogs = pocketMoneyAuditLogs,
                        pocketMoneyTransactions = pocketMoneyTransactions,
                        students = students,
                        canViewPocketMoney = canViewPocketMoney,
                        externalSearchQuery = financeNameSearchQuery,
                        onViewReceipt = onViewReceipt,
                        headerContent = headerAndTabsContent,
                        modifier = Modifier.weight(1f)
                    )
                }
                selectedSubTab == FinanceSubTab.KAS_OPERASIONAL && canViewCashbook -> {
                    OperationalCashbookSection(
                        currentUser = currentUser,
                        invoices = invoices,
                        operationalExpenses = operationalExpenses,
                        onAddExpense = onAddOperationalExpense,
                        onDeleteExpense = onDeleteOperationalExpense,
                        pocketMoneyTransactions = pocketMoneyTransactions,
                        students = students,
                        initialCashSubMenu = requestedCashSubMenu,
                        onConsumeInitialCashSubMenu = { requestedCashSubMenu = 0 },
                        onOpenWeekly2rbMenu = {
                            if (financeTabs.any { it.first == FinanceSubTab.POTONG_2RB }) {
                                selectedSubTab = FinanceSubTab.POTONG_2RB
                            }
                        },
                        externalSearchQuery = financeNameSearchQuery,
                        headerContent = headerAndTabsContent,
                        modifier = Modifier.weight(1f)
                    )
                }
                selectedSubTab == FinanceSubTab.POTONG_2RB && currentUser.role == UserRole.TREASURER -> {
                    WeeklyAutoDeductionSubmenuSection(
                        currentUser = currentUser,
                        students = students,
                        transactions = pocketMoneyTransactions,
                        externalSearchQuery = financeNameSearchQuery,
                        onOpenKas2rbPoolMenu = {
                            requestedCashSubMenu = 1
                            selectedSubTab = FinanceSubTab.KAS_OPERASIONAL
                        },
                        headerContent = headerAndTabsContent,
                        modifier = Modifier.weight(1f)
                    )
                }
                else -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        headerAndTabsContent()
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = "Akses terbatas", tint = EmeraldPrimary, modifier = Modifier.size(28.dp))
                                Text("Menu Syahriyah & Kuitansi khusus untuk Bendahara.", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateInvoiceDialog) {
        CreateInvoiceDialog(
            students = students,
            monthlyFeeConfig = monthlyFeeConfig,
            onDismiss = { onOpenCreateInvoice(false) },
            onSave = onCreateInvoice
        )
    }

    if (showBulkWhatsAppDialog) {
        BulkWhatsAppBroadcastDialog(
            invoices = invoices,
            students = students,
            pocketMoneyTransactions = pocketMoneyTransactions,
            initialCategory = bulkWhatsAppInitialCategory,
            onDismiss = { showBulkWhatsAppDialog = false },
            onBroadcastCompleted = { count ->
                showBulkWhatsAppDialog = false
                android.widget.Toast.makeText(context, "Pemberitahuan berhasil dikirim ke $count Wali Santri!", android.widget.Toast.LENGTH_SHORT).show()
            }
        )
    }

    selectedInvoiceForProofUpload?.let { inv ->
        UploadPaymentProofDialog(
            invoice = inv,
            currentUser = currentUser,
            accessibleStudents = students,
            initialPurposeType = "TAGIHAN",
            onDismiss = { selectedInvoiceForProofUpload = null },
            onSubmitProof = { proof ->
                onSubmitPaymentProof(proof)
                selectedInvoiceForProofUpload = null
            }
        )
    }

    if (showManualTransferDialog) {
        UnifiedManualTransferDialog(
            students = students,
            invoices = invoices,
            treasurerName = currentUser.name,
            canDepositPocketMoney = currentUser.role.canDepositPocketMoney,
            onDismiss = { onOpenManualTransferDialog(false) },
            onSubmitTransfer = { req ->
                onSubmitManualTransfer(req)
                onOpenManualTransferDialog(false)
            }
        )
    }

    if (showMonthlyFeeConfigDialog) {
        UnifiedTariffDialog(
            initialConfig = monthlyFeeConfig,
            activeStudents = students,
            treasurerName = currentUser.name,
            onDismiss = { onOpenMonthlyFeeConfigDialog(false) },
            onSaveConfigOnly = { cfg ->
                onSaveMonthlyFeeConfig(cfg)
                onOpenMonthlyFeeConfigDialog(false)
            },
            onGenerateBatchInvoices = { cfg, targetClass ->
                onGenerateBatchInvoices(cfg, targetClass)
                onOpenMonthlyFeeConfigDialog(false)
            }
        )
    }
}

@Composable
private fun FinanceHeaderAndTabs(
    currentUserRole: UserRole,
    financeTabs: List<Triple<FinanceSubTab, String, androidx.compose.ui.graphics.vector.ImageVector>>,
    selectedSubTab: FinanceSubTab?,
    onSelectTab: (FinanceSubTab) -> Unit,
    onLogoutOfficerFinance: () -> Unit,
    onAddNewStudentClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Keuangan",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = EmeraldPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (currentUserRole.isPersonalScopeOnly) {
                        "Uang Saku & Saldo Kartu Santri"
                    } else {
                        "Syahriyah, Uang Saku & Kas Pondok"
                    },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (currentUserRole == UserRole.STUDENT_OFFICER) {
                Spacer(modifier = Modifier.width(6.dp))
                OutlinedButton(
                    onClick = onLogoutOfficerFinance,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusError),
                    border = androidx.compose.foundation.BorderStroke(1.dp, StatusError.copy(alpha = 0.75f)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("officer_finance_logout_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Log out dan kunci kembali Menu Keuangan", modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Log Out", fontSize = 11.sp, fontWeight = FontWeight.Bold, softWrap = false, maxLines = 1)
                }
            }

            // Untuk Bendahara, tombol + Santri Baru tampil melayang (FAB) agar tidak berulang di tiap sub-menu
            if (currentUserRole.canAddNewStudent && currentUserRole != UserRole.TREASURER && selectedSubTab != FinanceSubTab.SYAHRIYAH) {
                Spacer(modifier = Modifier.width(6.dp))
                OutlinedButton(
                    onClick = onAddNewStudentClick,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusSuccess),
                    border = androidx.compose.foundation.BorderStroke(1.dp, StatusSuccess),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("finance_add_new_student_button")
                ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("+ Santri", fontSize = 11.sp, fontWeight = FontWeight.Bold, softWrap = false, maxLines = 1)
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        if (financeTabs.isNotEmpty()) {
            val activeTabIndex = financeTabs.indexOfFirst { it.first == selectedSubTab }.coerceAtLeast(0)
            ScrollableTabRow(
                selectedTabIndex = activeTabIndex,
                edgePadding = 0.dp,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = EmeraldPrimary
            ) {
                financeTabs.forEach { (tabKey, title, icon) ->
                    val isSelected = selectedSubTab == tabKey
                    Tab(
                        selected = isSelected,
                        onClick = { onSelectTab(tabKey) },
                        modifier = Modifier.testTag("finance_tab_${tabKey.legacyIndex}"),
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(14.dp))
                                Text(
                                    text = title,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
    }
}
