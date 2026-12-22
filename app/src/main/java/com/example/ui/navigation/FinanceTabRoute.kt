package com.example.ui.navigation

import androidx.compose.runtime.Composable
import com.example.data.model.Invoice
import com.example.data.model.MonthlyFeeConfig
import com.example.data.model.OperationalExpense
import com.example.data.model.PaymentGatewayTransaction
import com.example.data.model.PaymentProofSubmission
import com.example.data.model.PocketMoneyAuditLog
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.Receipt
import com.example.data.model.Student
import com.example.data.model.StudentRfidCard
import com.example.data.model.UserProfile
import com.example.ui.MainNavigationTab
import com.example.ui.SimpUiState
import com.example.ui.SimpViewModel
import com.example.ui.screens.FinanceScreen

@Composable
fun FinanceTabRoute(
    currentUser: UserProfile,
    students: List<Student>,
    invoices: List<Invoice>,
    receipts: List<Receipt>,
    pocketMoneyTransactions: List<PocketMoneyTransaction>,
    pocketMoneyAuditLogs: List<PocketMoneyAuditLog>,
    rfidCards: Map<String, StudentRfidCard>,
    paymentProofs: List<PaymentProofSubmission>,
    monthlyFeeConfig: MonthlyFeeConfig,
    operationalExpenses: List<OperationalExpense> = emptyList(),
    paymentGatewayTransactions: List<PaymentGatewayTransaction> = emptyList(),
    uiState: SimpUiState,
    viewModel: SimpViewModel
) {
    FinanceScreen(
        currentUser = currentUser,
        students = students,
        invoices = invoices,
        receipts = receipts,
        pocketMoneyTransactions = pocketMoneyTransactions,
        pocketMoneyAuditLogs = pocketMoneyAuditLogs,
        rfidCards = rfidCards,
        paymentProofs = paymentProofs,
        monthlyFeeConfig = monthlyFeeConfig,
        showManualTransferDialog = uiState.showManualTransferInputDialog,
        showMonthlyFeeConfigDialog = uiState.showMonthlyFeeConfigDialog,
        filterStatus = uiState.invoiceFilterStatus,
        showCreateInvoiceDialog = uiState.showCreateInvoiceDialog,
        onFilterChange = { viewModel.setInvoiceFilterStatus(it) },
        onOpenCreateInvoice = { viewModel.setCreateInvoiceDialog(it) },
        onCreateInvoice = { viewModel.createInvoice(it) },
        onStartPayment = { viewModel.startPaymentForInvoice(it) },
        onViewReceipt = { viewModel.showReceipt(it) },
        onOpenManualTransferDialog = { viewModel.setManualTransferInputDialog(it) },
        onOpenMonthlyFeeConfigDialog = { viewModel.setMonthlyFeeConfigDialog(it) },
        onOpenTariffAdminScreen = { viewModel.setMonthlyFeeTariffAdminScreen(true) },
        onSubmitManualTransfer = { viewModel.recordManualTransferReceiptByTreasurer(it) },
        onSaveMonthlyFeeConfig = { viewModel.updateMonthlyFeeConfig(it) },
        onGenerateBatchInvoices = { cfg, targetClass -> viewModel.generateMonthlyInvoicesBatch(cfg, targetClass) },
        onTopUpPocketMoney = { stId, amt, payer -> viewModel.topUpPocketMoneyViaDana(stId, amt, payer) },
        onWithdrawPocketMoney = { stId, amt, pur, rec -> viewModel.withdrawPocketMoney(stId, amt, pur, rec) },
        onCancelScheduledPocketMoney = { stId, sched, rec -> viewModel.cancelScheduledPocketMoneyWithdrawal(stId, sched, rec) },
        onShowPaymentQr = { viewModel.showPaymentQrForStudent(it) },
        onSendReminderNotification = { viewModel.showReminderNotificationForInvoice(it) },
        onOpenRfidSettings = { viewModel.openRfidSettings(it) },
        onOpenCanteenTerminal = { viewModel.openCanteenTerminal(true) },
        onSubmitPaymentProof = { viewModel.submitPaymentProof(it) },
        onVerifyPaymentProof = { id, apprv -> viewModel.verifyPaymentProof(id, apprv) },
        onAutoDebitInvoiceFromSavings = { viewModel.payInvoiceWithPocketMoneyBalance(it) },
        onAutoDebitAllEligible = { viewModel.autoDebitAllEligibleInvoices() },
        onApproveAllPendingProofs = { viewModel.approveAllPendingPaymentProofs() },
        onAddNewStudentClick = {
            if (currentUser.role.canAddNewStudent) {
                viewModel.setTab(MainNavigationTab.STUDENTS)
                viewModel.setAddStudentDialog(true)
            }
        },
        initialFinanceTab = uiState.financeInitialSubTab,
        onConsumeInitialFinanceTab = { viewModel.clearFinanceInitialSubTab() },
        initialFocusedStudentId = uiState.focusedPocketMoneyStudentId,
        onConsumeInitialFocusedStudentId = { viewModel.clearFocusedPocketMoneyStudentId() },
        operationalExpenses = operationalExpenses,
        paymentGatewayTransactions = paymentGatewayTransactions,
        onCheckGatewayStatus = { orderId -> viewModel.refreshGatewayTransactionStatus(orderId) },
        onAddOperationalExpense = { viewModel.addOperationalExpense(it) },
        onDeleteOperationalExpense = { viewModel.deleteOperationalExpense(it) },
        onLogoutOfficerFinance = { viewModel.logoutOfficerFinance() }
    )
}
