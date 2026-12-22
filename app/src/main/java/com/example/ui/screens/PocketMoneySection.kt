package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.SimpRepository
import com.example.ui.components.BulkWhatsAppBroadcastDialog
import com.example.ui.components.InAppPdfViewerDialog
import com.example.ui.components.LazyListLoadMoreTrigger
import com.example.ui.components.LazyLoadMoreFooter
import com.example.ui.components.SpendingControlPolicyDialog
import com.example.ui.components.SpendingControlSummaryCard
import com.example.ui.components.WaMessageTemplateStore
import com.example.ui.components.WaNotificationCategory
import com.example.ui.components.rememberLazyPaginationState
import com.example.ui.theme.*
import com.example.util.PdfReportGenerator
import com.example.util.PocketMoneyPdfExportResult
import com.example.util.WhatsAppIntentDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
internal fun PocketMoneySection(
    currentUser: UserProfile,
    students: List<Student>,
    transactions: List<PocketMoneyTransaction>,
    invoices: List<Invoice> = emptyList(),
    rfidCards: Map<String, StudentRfidCard> = emptyMap(),
    onTopUp: (String, Long, String) -> Unit,
    onSubmitTopUpProof: (PaymentProofSubmission) -> Unit = {},
    onWithdraw: (String, Long, String, String) -> Unit,
    onCancelScheduledWithdrawal: (String, String, String) -> Unit = { _, _, _ -> },
    onOpenRfidSettings: (Student) -> Unit = {},
    onOpenCanteenTerminal: () -> Unit = {},
    onAddNewStudentClick: () -> Unit = {},
    externalSearchQuery: String = "",
    initialFocusedStudentId: String? = null,
    onConsumeInitialFocusedStudentId: () -> Unit = {},
    selectedMonitoringCategory: FinanceMonitoringCategory = FinanceMonitoringCategory.ALL,
    onSelectMonitoringCategory: (FinanceMonitoringCategory) -> Unit = {},
    onNavigateToFinanceTab: (Int) -> Unit = {},
    headerContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (!currentUser.role.canViewPocketMoney) return

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val repo = remember { SimpRepository.getInstance() }
    var isExportingPdf by remember { mutableStateOf(false) }
    var exportedPdfResult by remember { mutableStateOf<PocketMoneyPdfExportResult?>(null) }
    var previewPdfResult by remember { mutableStateOf<PocketMoneyPdfExportResult?>(null) }
    var showTopUpDialog by remember { mutableStateOf(false) }
    var showWithdrawDialog by remember { mutableStateOf(false) }
    var targetStudentForTopUp by remember { mutableStateOf<Student?>(null) }
    var targetStudentForWithdraw by remember { mutableStateOf<Student?>(null) }
    var selectedTransactionDetail by remember { mutableStateOf<PocketMoneyTransaction?>(null) }

    val isRestrictedRole = currentUser.role == UserRole.GUARDIAN || currentUser.role == UserRole.STUDENT
    val canDepositPocketMoney = currentUser.role.canDepositPocketMoney
    val canWithdrawPocketMoney = currentUser.role.canWithdrawPocketMoney
    val canDeletePocketMoneyHistory = currentUser.role == UserRole.TREASURER || currentUser.role == UserRole.SUPER_ADMIN
    val showManualInputPanel = canDepositPocketMoney || canWithdrawPocketMoney
    val linkedStudent = remember(currentUser, students) {
        students.find { currentUser.linkedStudentId != null && it.id == currentUser.linkedStudentId }
            ?: students.find { it.id == currentUser.id }
            ?: students.find { currentUser.phone.isNotBlank() && it.guardianPhone == currentUser.phone }
    }
    val defaultLinkedStudentId = linkedStudent?.id ?: ""
    val canConfigurePolicy = currentUser.role.canConfigurePocketMoneyLimits ||
        (currentUser.role.canSetOwnChildPocketMoneyLimit && defaultLinkedStudentId.isNotBlank())

    var selectedStudentIdFilter by remember(currentUser, linkedStudent) {
        mutableStateOf(if (isRestrictedRole) defaultLinkedStudentId else "ALL")
    }
    var studentListSearchQuery by remember { mutableStateOf("") }
    var showOnlyPendingDebtStudents by remember { mutableStateOf(false) }
    var showOnlyLowBalanceStudents by remember { mutableStateOf(false) }
    var mutationTypeFilter by remember { mutableStateOf("Semua") }
    var showArchivedDepletedHistory by remember { mutableStateOf(false) }
    var pendingDeleteSingleTx by remember { mutableStateOf<PocketMoneyTransaction?>(null) }
    var showDeleteAllConfirmDialog by remember { mutableStateOf(false) }

    val visibleStudents = remember(currentUser, students, defaultLinkedStudentId) {
        if (isRestrictedRole) {
            if (defaultLinkedStudentId.isNotBlank()) {
                students.filter { it.id == defaultLinkedStudentId }
            } else {
                emptyList()
            }
        } else {
            students
        }
    }

    val transactionsByStudent = remember(transactions) { transactions.groupBy { it.studentId } }
    val studentWallets = remember(visibleStudents, transactionsByStudent) {
        visibleStudents.associate { student ->
            val allStTrx = transactionsByStudent[student.id].orEmpty()
            val stTrx = allStTrx.filterActivePocketMoneyCycle()
            val archivedStTrx = allStTrx.filterArchivedDepletedCycle()
            val rawIn = stTrx.filter { it.type == PocketMoneyType.IN }.sumOf { it.amount }
            val tIn = if (rawIn == 0L && student.pocketMoney > 0L) student.pocketMoney else rawIn
            val tOut = stTrx.filter { it.type == PocketMoneyType.OUT }.sumOf { it.amount }
            student.id to PocketMoneyWallet(
                studentId = student.id,
                studentName = student.fullName,
                totalIn = tIn,
                totalOut = tOut,
                cycleNumber = allStTrx.getStudentCycleNumber(student.id),
                archivedTransactionsCount = archivedStTrx.size
            )
        }
    }
    val studentPendingDebtMap = remember(visibleStudents, transactionsByStudent) {
        visibleStudents.associate { student ->
            student.id to computeEffectiveStudentPendingDebt(student, transactionsByStudent[student.id].orEmpty())
        }
    }
    val studentPendingTxCountMap = remember(visibleStudents, transactionsByStudent) {
        visibleStudents.associate { student ->
            student.id to computeEffectiveStudentPendingDebtCount(student, transactionsByStudent[student.id].orEmpty())
        }
    }
    val spentTodayFreeByStudent = remember(transactions) { computeTodayFreeSpendingByStudent(transactions) }
    val spentThisWeekOutByStudent = remember(transactions) { computeThisWeekOutgoingSpendingByStudent(transactions) }
    val quickWithdrawPresets = remember {
        listOf(5_000L to "5rb", 10_000L to "10rb", 15_000L to "15rb", 20_000L to "20rb", 25_000L to "25rb", 50_000L to "50rb")
    }
    val pendingDebtStudentCount = remember(studentPendingDebtMap) { studentPendingDebtMap.values.count { it > 0L } }
    val activeSelectedStudent = remember(selectedStudentIdFilter, visibleStudents) {
        if (selectedStudentIdFilter == "ALL") visibleStudents.firstOrNull()
        else visibleStudents.find { it.id == selectedStudentIdFilter } ?: visibleStudents.firstOrNull()
    }

    var studentGenderFilter by remember { mutableStateOf<Gender?>(null) }
    val genderFilteredStudents = remember(visibleStudents, studentGenderFilter) {
        if (studentGenderFilter == null) visibleStudents else visibleStudents.filter { it.gender == studentGenderFilter }
    }
    var manualSelectedStudentId by remember(activeSelectedStudent?.id) {
        mutableStateOf(activeSelectedStudent?.id ?: visibleStudents.firstOrNull()?.id ?: "")
    }
    LaunchedEffect(studentGenderFilter, genderFilteredStudents) {
        if (genderFilteredStudents.isEmpty()) {
            manualSelectedStudentId = ""
            if (!isRestrictedRole && selectedStudentIdFilter != "ALL") selectedStudentIdFilter = "ALL"
        } else if (genderFilteredStudents.none { it.id == manualSelectedStudentId }) {
            val nextStudent = genderFilteredStudents.first()
            manualSelectedStudentId = nextStudent.id
            if (!isRestrictedRole && selectedStudentIdFilter != "ALL") selectedStudentIdFilter = nextStudent.id
        }
    }
    val manualTargetStudent = remember(manualSelectedStudentId, genderFilteredStudents) {
        genderFilteredStudents.find { it.id == manualSelectedStudentId } ?: genderFilteredStudents.firstOrNull()
    }
    LaunchedEffect(initialFocusedStudentId, visibleStudents) {
        if (!initialFocusedStudentId.isNullOrBlank()) {
            val matched = visibleStudents.find { it.id == initialFocusedStudentId }
            if (matched != null) {
                studentGenderFilter = null
                studentListSearchQuery = ""
                selectedStudentIdFilter = matched.id
                manualSelectedStudentId = matched.id
            }
            onConsumeInitialFocusedStudentId()
        }
    }

    var manualTransactionType by remember(canDepositPocketMoney, canWithdrawPocketMoney) {
        mutableStateOf(if (canDepositPocketMoney) PocketMoneyType.IN else PocketMoneyType.OUT)
    }
    var manualDepositChannel by remember(isRestrictedRole) {
        mutableStateOf(if (isRestrictedRole) "Aplikasi DANA Indonesia" else "Tunai (Langsung)")
    }
    var manualAmountText by remember { mutableStateOf("") }
    val manualWeeklyKasStudentIds by repo.manualWeeklyKasStudentIds.collectAsState()
    val controlPolicy by repo.pocketMoneyControlPolicy.collectAsState()
    val studentControlPolicies by repo.studentPocketMoneyControlPolicies.collectAsState()
    var showSpendingControlDialog by remember { mutableStateOf(false) }
    var showPocketMoneyScheduleWaBroadcast by remember { mutableStateOf(false) }
    var targetStudentIdForPolicyDialog by remember { mutableStateOf<String?>(null) }
    var selectedManualSpendingCategory by remember { mutableStateOf(PocketMoneySpendingCategory.KONSUMSI_JAJAN) }
    var manualHasUksApprovalNote by remember { mutableStateOf(false) }
    var manualPayerText by remember(manualTargetStudent?.id) {
        mutableStateOf(
            manualTargetStudent?.guardianName?.takeIf { it.isNotBlank() }?.let { "$it (Wali Santri)" } ?: ""
        )
    }
    var manualNoteText by remember { mutableStateOf("") }
    var manualAutoSendWa by remember { mutableStateOf(false) }
    var isManualStudentDropdownOpen by remember { mutableStateOf(false) }
    var showManualOverdraftConfirmDialog by remember { mutableStateOf(false) }

    val inputMasukNominalPresets = remember { listOf(50_000L, 100_000L, 150_000L, 200_000L, 250_000L, 300_000L) }
    val outputKeluarNominalPresets = remember { listOf(5_000L, 10_000L, 15_000L, 20_000L, 25_000L, 30_000L, 40_000L, 50_000L, 75_000L, 100_000L) }
    val activeNominalPresets = remember(manualTransactionType) {
        if (manualTransactionType == PocketMoneyType.IN) inputMasukNominalPresets else outputKeluarNominalPresets
    }
    val inputMasukPurposePresets = remember {
        listOf("Uang Saku", "Uang Sekolah", "Uang Pondok", "uang KAS", "SPP Sekolah", "Pemasukan Lainnya")
    }

    LaunchedEffect(selectedMonitoringCategory, canDepositPocketMoney, canWithdrawPocketMoney) {
        if (!canDepositPocketMoney) {
            manualTransactionType = PocketMoneyType.OUT
        } else if (!canWithdrawPocketMoney) {
            manualTransactionType = PocketMoneyType.IN
        } else {
            when (selectedMonitoringCategory) {
                FinanceMonitoringCategory.POTONGAN_RUTIN -> manualTransactionType = PocketMoneyType.OUT
                FinanceMonitoringCategory.PEMASUKAN_LAINNYA -> manualTransactionType = PocketMoneyType.IN
                else -> Unit
            }
        }
    }

    var currentCalendarSnapshot by remember { mutableStateOf(Calendar.getInstance()) }
    LaunchedEffect(Unit) {
        var lastDayOfYear = currentCalendarSnapshot.get(Calendar.DAY_OF_YEAR)
        while (true) {
            kotlinx.coroutines.delay(5 * 60_000L)
            val nowCal = Calendar.getInstance()
            val nowDay = nowCal.get(Calendar.DAY_OF_YEAR)
            if (nowDay != lastDayOfYear) {
                lastDayOfYear = nowDay
                currentCalendarSnapshot = nowCal
            }
        }
    }
    val isKamisMalamJumatToday = remember(currentCalendarSnapshot) { isKamisMalamJumatScheduleDay(currentCalendarSnapshot) }
    val isMingguMalamSeninToday = remember(currentCalendarSnapshot) { isMingguMalamSeninScheduleDay(currentCalendarSnapshot) }
    val currentWeekly2rbCycleKey = remember(currentCalendarSnapshot) { repo.getCurrentMingguMalamSeninCycleKey(currentCalendarSnapshot) }
    val mingguan2rbDoneStudentIds = remember(transactions, currentWeekly2rbCycleKey) {
        val refNeedle = "AUTO2RB/$currentWeekly2rbCycleKey"
        val idPrefix = "pmt_w2k_${currentWeekly2rbCycleKey}_"
        transactions.filter { tx ->
            tx.type == PocketMoneyType.OUT && !tx.isArchivedDepleted && (tx.id.startsWith(idPrefix) || tx.referenceNo.contains(refNeedle))
        }.map { it.studentId }.toSet()
    }
    val putraCount = remember(visibleStudents) { visibleStudents.count { it.gender == Gender.PUTRA } }
    val putriCount = remember(visibleStudents) { visibleStudents.count { it.gender == Gender.PUTRI } }
    val outputKeluarPurposePresets = remember(selectedManualSpendingCategory, isKamisMalamJumatToday, isMingguMalamSeninToday) {
        buildList {
            addAll(selectedManualSpendingCategory.presetItems)
            if (selectedManualSpendingCategory == PocketMoneySpendingCategory.POTONGAN_TERJADWAL) {
                if (isMingguMalamSeninToday) add("Jatah Malam Senin")
                if (isKamisMalamJumatToday) add("Jatah Malam Jumat")
            }
        }.distinct()
    }
    val pocketMoneyPurposePresets = remember(manualTransactionType, outputKeluarPurposePresets) {
        if (manualTransactionType == PocketMoneyType.IN) inputMasukPurposePresets else outputKeluarPurposePresets
    }

    val selectedSpecificStudent = remember(isRestrictedRole, selectedStudentIdFilter, activeSelectedStudent, visibleStudents) {
        when {
            isRestrictedRole -> activeSelectedStudent
            selectedStudentIdFilter != "ALL" -> visibleStudents.find { it.id == selectedStudentIdFilter }
            else -> null
        }
    }

    val scopedAllTransactions = remember(isRestrictedRole, defaultLinkedStudentId, selectedStudentIdFilter, transactions) {
        when {
            isRestrictedRole -> transactions.filter { it.studentId == defaultLinkedStudentId }
            selectedStudentIdFilter != "ALL" -> transactions.filter { it.studentId == selectedStudentIdFilter }
            else -> transactions
        }
    }
    val baseTransactions = remember(scopedAllTransactions) { scopedAllTransactions.filterActivePocketMoneyCycle() }
    val selectedStudentAllTransactions = remember(selectedSpecificStudent?.id, transactions) {
        if (selectedSpecificStudent != null) transactions.filter { it.studentId == selectedSpecificStudent.id }
        else emptyList()
    }
    val selectedStudentActiveTransactions = remember(selectedStudentAllTransactions) {
        selectedStudentAllTransactions.filterActivePocketMoneyCycle()
    }
    val archivedDepletedTransactions = remember(selectedStudentAllTransactions) {
        selectedStudentAllTransactions.filterArchivedDepletedCycle()
    }
    val sourceForMutationList = if (showArchivedDepletedHistory) archivedDepletedTransactions else selectedStudentActiveTransactions
    val scopedStudentsForSummary = remember(visibleStudents, selectedStudentIdFilter, isRestrictedRole) {
        if (isRestrictedRole || selectedStudentIdFilter == "ALL") visibleStudents
        else visibleStudents.filter { it.id == selectedStudentIdFilter }
    }
    val scopedInvoicesForSummary = remember(invoices, scopedStudentsForSummary, selectedStudentIdFilter, isRestrictedRole) {
        val allowedIds = scopedStudentsForSummary.map { it.id }.toSet()
        if (isRestrictedRole || selectedStudentIdFilter != "ALL") invoices.filter { it.studentId in allowedIds } else invoices
    }
    val sectionBreakdown = remember(baseTransactions, scopedInvoicesForSummary, scopedStudentsForSummary) {
        calculateFinanceMonitoringBreakdown(baseTransactions, scopedInvoicesForSummary, scopedStudentsForSummary)
    }
    val paidOtherIncomeInvoices = remember(scopedInvoicesForSummary, externalSearchQuery) {
        val extQ = externalSearchQuery.trim()
        scopedInvoicesForSummary.filter { inv ->
            val collected = if (inv.status == InvoiceStatus.LUNAS) inv.paidAmount.takeIf { it > 0L } ?: inv.amount else inv.paidAmount.coerceAtLeast(0L)
            val matchQuery = extQ.isEmpty() || inv.studentName.contains(extQ, ignoreCase = true) || inv.title.contains(extQ, ignoreCase = true) || inv.invoiceNumber.contains(extQ, ignoreCase = true)
            collected > 0L && inv.financeCategory() == FinanceMonitoringCategory.PEMASUKAN_LAINNYA && matchQuery
        }
    }
    val filteredTransactions = remember(sourceForMutationList, externalSearchQuery, mutationTypeFilter, selectedMonitoringCategory) {
        sourceForMutationList.filter { trx ->
            val matchesMonitoring = selectedMonitoringCategory == FinanceMonitoringCategory.ALL || trx.financeCategory() == selectedMonitoringCategory
            val matchesType = when (mutationTypeFilter) {
                "Setoran" -> trx.type == PocketMoneyType.IN
                "Penarikan" -> trx.type == PocketMoneyType.OUT
                else -> true
            }
            val extQ = externalSearchQuery.trim()
            val matchesExternal = extQ.isEmpty() || trx.studentName.contains(extQ, ignoreCase = true) || trx.categoryPurpose.contains(extQ, ignoreCase = true) || trx.referenceNo.contains(extQ, ignoreCase = true) || trx.recordedBy.contains(extQ, ignoreCase = true)
            matchesMonitoring && matchesType && matchesExternal
        }
    }
    val totalIn = remember(baseTransactions, scopedStudentsForSummary) {
        val txIn = baseTransactions.filter { it.type == PocketMoneyType.IN }.sumOf { it.amount }
        val unseeded = scopedStudentsForSummary.sumOf { st ->
            if (baseTransactions.none { it.studentId == st.id && it.type == PocketMoneyType.IN } && st.pocketMoney > 0L) st.pocketMoney else 0L
        }
        txIn + unseeded
    }
    val totalOut = remember(baseTransactions) { baseTransactions.filter { it.type == PocketMoneyType.OUT }.sumOf { it.amount } }
    val currentBalance = remember(totalIn, totalOut) { (totalIn - totalOut).coerceAtLeast(0L) }
    val scopedPendingDebt = remember(scopedStudentsForSummary, studentPendingDebtMap) {
        scopedStudentsForSummary.sumOf { studentPendingDebtMap[it.id] ?: 0L }
    }
    val scopedPendingDebtStudentCount = remember(scopedStudentsForSummary, studentPendingDebtMap) {
        scopedStudentsForSummary.count { (studentPendingDebtMap[it.id] ?: 0L) > 0L }
    }
    val lowBalanceStudentCount = remember(visibleStudents, studentWallets, rfidCards) {
        visibleStudents.count { st -> (studentWallets[st.id]?.currentBalance ?: 0L) <= (rfidCards[st.id]?.minimumBalanceThreshold ?: 15_000L) }
    }

    val allActiveTransactionsForSchedule = remember(transactions) { transactions.filterActivePocketMoneyCycle() }
    val todayDatePrefix = remember(currentCalendarSnapshot) {
        SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(currentCalendarSnapshot.time)
    }
    val markedMalamJumatMap = remember(allActiveTransactionsForSchedule, todayDatePrefix) {
        allActiveTransactionsForSchedule.filter {
            it.type == PocketMoneyType.OUT && it.date.startsWith(todayDatePrefix) &&
                (it.categoryPurpose.contains("Malam Jumat", ignoreCase = true) || it.categoryPurpose.contains("Potongan Jumat", ignoreCase = true))
        }.associate { it.studentId to (if (it.amount > 0L) it.amount else it.debtAmount) }
    }
    val markedMalamSeninMap = remember(allActiveTransactionsForSchedule, todayDatePrefix) {
        allActiveTransactionsForSchedule.filter {
            it.type == PocketMoneyType.OUT && it.date.startsWith(todayDatePrefix) &&
                (it.categoryPurpose.contains("Malam Senin", ignoreCase = true) || it.categoryPurpose.contains("Potongan Senin", ignoreCase = true))
        }.associate { it.studentId to (if (it.amount > 0L) it.amount else it.debtAmount) }
    }
    val unmarkAndRestoreSchedule: (Student, String) -> Boolean = { st, scheduleLabel ->
        val isJumat = scheduleLabel.contains("Jumat", ignoreCase = true)
        val alreadyMarked = if (isJumat) st.id in markedMalamJumatMap.keys else st.id in markedMalamSeninMap.keys
        if (!alreadyMarked) false else { onCancelScheduledWithdrawal(st.id, scheduleLabel, currentUser.name); true }
    }

    val filteredStudentList = remember(
        visibleStudents,
        studentGenderFilter,
        studentListSearchQuery,
        externalSearchQuery,
        showOnlyPendingDebtStudents,
        showOnlyLowBalanceStudents,
        studentPendingDebtMap,
        studentWallets,
        rfidCards
    ) {
        val baseByGender = if (studentGenderFilter == null) visibleStudents else visibleStudents.filter { it.gender == studentGenderFilter }
        val baseByStatus = when {
            showOnlyPendingDebtStudents -> baseByGender.filter { (studentPendingDebtMap[it.id] ?: 0L) > 0L }
            showOnlyLowBalanceStudents -> baseByGender.filter { st ->
                (studentWallets[st.id]?.currentBalance ?: 0L) <= (rfidCards[st.id]?.minimumBalanceThreshold ?: 15_000L)
            }
            else -> baseByGender
        }
        val q = studentListSearchQuery.trim()
        val extQ = externalSearchQuery.trim()
        baseByStatus.filter { st ->
            val matchInternal = q.isEmpty() || st.fullName.contains(q, ignoreCase = true) || st.nickName.contains(q, ignoreCase = true) || st.nis.contains(q, ignoreCase = true) || st.className.contains(q, ignoreCase = true) || st.roomName.contains(q, ignoreCase = true) || st.guardianName.contains(q, ignoreCase = true)
            val matchExternal = extQ.isEmpty() || st.fullName.contains(extQ, ignoreCase = true) || st.nickName.contains(extQ, ignoreCase = true) || st.nis.contains(extQ, ignoreCase = true) || st.className.contains(extQ, ignoreCase = true) || st.roomName.contains(extQ, ignoreCase = true) || st.guardianName.contains(extQ, ignoreCase = true)
            matchInternal && matchExternal
        }
    }

    val isTopSearchActive = externalSearchQuery.trim().isNotEmpty()
    val isInlineSearchActive = studentListSearchQuery.trim().isNotEmpty()
    val listState = rememberLazyListState()
    var wasInlineSearchActive by remember { mutableStateOf(false) }
    var wasTopSearchActive by remember { mutableStateOf(false) }

    val studentWalletPagination = rememberLazyPaginationState(
        totalCount = filteredStudentList.size,
        initialPageSize = 15,
        pageStep = 15,
        resetKey = listOf(studentGenderFilter, studentListSearchQuery.trim(), externalSearchQuery.trim(), showOnlyPendingDebtStudents, showOnlyLowBalanceStudents)
    )
    val pagedStudentWalletList = remember(filteredStudentList, studentWalletPagination.visibleCount) {
        filteredStudentList.take(studentWalletPagination.visibleCount)
    }
    val mutationPagination = rememberLazyPaginationState(
        totalCount = filteredTransactions.size,
        initialPageSize = 25,
        pageStep = 25,
        resetKey = listOf(externalSearchQuery.trim(), mutationTypeFilter, selectedMonitoringCategory, selectedStudentIdFilter, showArchivedDepletedHistory)
    )
    val pagedTransactions = remember(filteredTransactions, mutationPagination.visibleCount) {
        filteredTransactions.take(mutationPagination.visibleCount)
    }

    LazyListLoadMoreTrigger(listState = listState, hasMore = mutationPagination.hasMore, onLoadMore = { mutationPagination.loadMore() })

    LaunchedEffect(externalSearchQuery, studentListSearchQuery, filteredStudentList, headerContent != null) {
        val activeQuery = externalSearchQuery.trim().ifBlank { studentListSearchQuery.trim() }
        if (activeQuery.isNotEmpty() && filteredStudentList.isNotEmpty() && filteredStudentList.none { it.id == manualSelectedStudentId }) {
            manualSelectedStudentId = filteredStudentList.first().id
        }
        if (isTopSearchActive) {
            listState.scrollToItem(if (headerContent != null) 1 else 0)
        } else if (wasTopSearchActive && !isTopSearchActive) {
            listState.scrollToItem(0)
        } else if (isInlineSearchActive && !wasInlineSearchActive) {
            val defaultIdx = (if (headerContent != null) 1 else 0) + 1 + (if (selectedSpecificStudent != null) 1 else 0) + (if (showManualInputPanel) 1 else 0)
            listState.animateScrollToItem(defaultIdx)
        }
        wasTopSearchActive = isTopSearchActive
        wasInlineSearchActive = isInlineSearchActive
    }

    val targetSt = manualTargetStudent
    val targetStBalance = if (targetSt != null) (studentWallets[targetSt.id]?.currentBalance ?: 0L) else 0L
    val targetStDebt = if (targetSt != null) (studentPendingDebtMap[targetSt.id] ?: 0L) else 0L
    val targetStControlPolicy = remember(targetSt?.id, controlPolicy, studentControlPolicies) {
        if (targetSt != null) studentControlPolicies[targetSt.id] ?: controlPolicy else controlPolicy
    }
    val summaryFocusStudent = manualTargetStudent ?: activeSelectedStudent
    val parsedManualAmt = manualAmountText.filter { it.isDigit() }.take(9).toLongOrNull() ?: 0L
    val isManualInputMode = canDepositPocketMoney && (!canWithdrawPocketMoney || manualTransactionType == PocketMoneyType.IN)
    val targetSpentTodayFree = remember(targetSt?.id, transactions) { if (targetSt != null) computeTodayFreeSpending(targetSt.id, transactions) else 0L }
    val manualGuardrailEval = remember(targetSt?.id, targetStBalance, targetStDebt, targetSpentTodayFree, parsedManualAmt, selectedManualSpendingCategory, manualHasUksApprovalNote, targetStControlPolicy, rfidCards[targetSt?.id]?.dailySpendingLimit) {
        evaluatePocketMoneySpendingGuardrail(targetStBalance, targetStDebt, targetSpentTodayFree, parsedManualAmt, selectedManualSpendingCategory, manualHasUksApprovalNote, targetStControlPolicy, rfidCards[targetSt?.id]?.dailySpendingLimit)
    }
    val isManualBlockedByGuardrail = !isManualInputMode && targetSt != null && !manualGuardrailEval.isAllowed
    val isManualOutExceeding = !isManualInputMode && targetSt != null && parsedManualAmt > targetStBalance && selectedManualSpendingCategory != PocketMoneySpendingCategory.POTONGAN_TERJADWAL
    val isManualValid = targetSt != null && parsedManualAmt > 0L && !isManualBlockedByGuardrail

    val executeManualSubmit: (Long) -> Unit = { finalAmount ->
        if (targetSt != null && finalAmount > 0L) {
            val cleanNote = manualNoteText.trim()
            if (isManualInputMode) {
                if (currentUser.role == UserRole.GUARDIAN) {
                    val channelTag = when (manualDepositChannel) {
                        "Tunai (Langsung)" -> "Tunai Langsung di Loket Bendahara"
                        "Aplikasi DANA Indonesia" -> "DANA (085700220282 a/n widodo)"
                        else -> "Bank BRI (6042-01-032699-53-0)"
                    }
                    onSubmitTopUpProof(
                        PaymentProofSubmission(
                            id = "prf_topup_${System.currentTimeMillis().toString().takeLast(6)}",
                            invoiceId = "topup_${targetSt.id}",
                            invoiceTitle = "Setoran Uang Saku (${targetSt.fullName})",
                            studentId = targetSt.id,
                            studentName = targetSt.fullName,
                            guardianName = currentUser.name,
                            amount = finalAmount,
                            paymentMethod = manualDepositChannel,
                            senderAccountName = currentUser.name,
                            transferDate = SimpRepository.currentDateFormatted(),
                            notes = cleanNote.ifEmpty { "Setoran uang saku via $channelTag" },
                            proofFileName = "setoran_${if (manualDepositChannel == "Aplikasi DANA Indonesia") "dana" else "bri"}_${System.currentTimeMillis().toString().takeLast(5)}.jpg",
                            proofImageUri = "",
                            danaReferenceId = "TOPUP-${System.currentTimeMillis().toString().takeLast(6)}",
                            proofPurposeType = "TOPUP_SALDO",
                            autoVerifiedBySystem = false,
                            submittedAt = SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", Locale.getDefault()).format(Date())
                        )
                    )
                    android.widget.Toast.makeText(context, "✅ Setoran ${SimpRepository.formatRupiah(finalAmount)} via $channelTag dikirim ke Bendahara!", android.widget.Toast.LENGTH_SHORT).show()
                } else {
                    val payerClean = manualPayerText.trim().ifBlank { targetSt.guardianName.ifBlank { "Wali Santri" } }
                    val purposeClean = cleanNote.ifBlank { "Uang Saku" }
                    val finalPayer = "$purposeClean • Dari: $payerClean (Verifikasi Bendahara)"
                    val debtRepaid = minOf(targetStDebt, finalAmount)
                    val actualNewBalance = targetStBalance + (finalAmount - debtRepaid).coerceAtLeast(0L)
                    onTopUp(targetSt.id, finalAmount, finalPayer)
                    if (manualAutoSendWa) {
                        PdfReportGenerator.sendPocketMoneyDepositWhatsApp(context, targetSt, finalAmount, actualNewBalance, finalPayer)
                    }
                    android.widget.Toast.makeText(context, "✅ Verifikasi setoran +${SimpRepository.formatRupiah(finalAmount)} dari $payerClean a.n ${targetSt.fullName} tersimpan!", android.widget.Toast.LENGTH_SHORT).show()
                }
            } else if (canWithdrawPocketMoney) {
                val matchedScheme = if (selectedManualSpendingCategory == PocketMoneySpendingCategory.POTONGAN_TERJADWAL) {
                    when {
                        cleanNote.contains("Mingguan", ignoreCase = true) || finalAmount == targetStControlPolicy.weeklyDeductionAmount -> ScheduledDeductionScheme.MINGGUAN_2RB
                        cleanNote.contains("Senin", ignoreCase = true) || finalAmount == targetStControlPolicy.mondayDeductionAmount -> ScheduledDeductionScheme.SENIN_20RB
                        cleanNote.contains("Jumat", ignoreCase = true) || finalAmount == targetStControlPolicy.fridayDeductionAmount -> ScheduledDeductionScheme.JUMAT_15RB
                        else -> null
                    }
                } else null
                if (matchedScheme != null) {
                    val res = repo.executeScheduledDeductionWithPolicy(targetSt.id, matchedScheme, currentUser.name)
                    if (!res.skippedAsDuplicate && manualAutoSendWa && res.deductedNow > 0L) {
                        PdfReportGenerator.sendPocketMoneyWithdrawalWhatsApp(context, targetSt, res.deductedNow, (targetStBalance - res.deductedNow).coerceAtLeast(0L), "[${selectedManualSpendingCategory.shortLabel}] ${matchedScheme.label}")
                    }
                    android.widget.Toast.makeText(context, "${targetSt.fullName}: ${res.summaryMessage}", android.widget.Toast.LENGTH_LONG).show()
                } else {
                    val baseNote = cleanNote.ifEmpty { selectedManualSpendingCategory.presetItems.firstOrNull() ?: "Kebutuhan Harian" }
                    val uksTag = if (selectedManualSpendingCategory == PocketMoneySpendingCategory.KESEHATAN_KEBERSIHAN && manualHasUksApprovalNote) " (Catatan UKS/Musyrif)" else ""
                    val finalPurpose = if (baseNote.startsWith("[")) "$baseNote$uksTag" else "[${selectedManualSpendingCategory.shortLabel}] $baseNote$uksTag"
                    onWithdraw(targetSt.id, finalAmount, finalPurpose, currentUser.name)
                    if (manualAutoSendWa) {
                        PdfReportGenerator.sendPocketMoneyWithdrawalWhatsApp(context, targetSt, finalAmount, (targetStBalance - finalAmount).coerceAtLeast(0L), finalPurpose)
                    }
                    android.widget.Toast.makeText(context, "💵 ${selectedManualSpendingCategory.shortLabel} -${SimpRepository.formatRupiah(finalAmount)} a.n ${targetSt.fullName} tersimpan!", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            manualAmountText = ""
            manualHasUksApprovalNote = false
            manualNoteText = ""
        }
    }

    val triggerPocketMoneyPdfExport: (Student?) -> Unit = { targetStudent ->
        if (!isExportingPdf) {
            isExportingPdf = true
            coroutineScope.launch {
                val exportResult = runCatching {
                    val monthLabel = SimpleDateFormat("MMMM yyyy", Locale.forLanguageTag("id-ID")).format(currentCalendarSnapshot.time)
                    val institutionSnapshot = repo.institution.value
                    if (targetStudent != null) {
                        val isCurrentlySelected = selectedSpecificStudent?.id == targetStudent.id
                        val hasSubFilter = isCurrentlySelected && (
                            mutationTypeFilter != "Semua" ||
                                selectedMonitoringCategory != FinanceMonitoringCategory.ALL ||
                                showArchivedDepletedHistory
                            )
                        val studentTransactions = if (hasSubFilter) {
                            filteredTransactions.filter { it.studentId == targetStudent.id }
                        } else {
                            transactionsByStudent[targetStudent.id].orEmpty().filterActivePocketMoneyCycle()
                        }
                        val stWallet = studentWallets[targetStudent.id]
                        val stBalance = stWallet?.currentBalance ?: targetStudent.pocketMoney.coerceAtLeast(0L)
                        val stTotalIn = stWallet?.totalIn ?: targetStudent.pocketMoney.coerceAtLeast(0L)
                        val stTotalOut = stWallet?.totalOut ?: 0L
                        val stPendingDebt = studentPendingDebtMap[targetStudent.id] ?: 0L
                        val stDailyLimit = repo.getEffectiveDailySpendingLimitForStudent(targetStudent.id, stBalance)
                        val stPolicy = repo.getEffectiveControlPolicyForStudent(targetStudent.id)
                        val stWeeklyLimit = stPolicy.weeklySpendingLimit
                        val stLimitSetterLabel = stPolicy.resolvedSetterDisplayLine()
                        val scopeLabel = buildString {
                            append("Santri: ${targetStudent.fullName} (NIS: ${targetStudent.nis})")
                            if (showArchivedDepletedHistory && isCurrentlySelected) append(" • Arsip Lama")
                            if (selectedMonitoringCategory != FinanceMonitoringCategory.ALL && isCurrentlySelected) {
                                append(" • ${selectedMonitoringCategory.shortLabel}")
                            }
                        }
                        withContext(Dispatchers.IO) {
                            PdfReportGenerator.generateAndSavePocketMoneyReportPdf(
                                context = context,
                                transactions = studentTransactions,
                                month = monthLabel,
                                institution = institutionSnapshot,
                                subtitle = scopeLabel,
                                student = targetStudent,
                                currentBalanceOverride = stBalance,
                                totalInOverride = stTotalIn,
                                totalOutOverride = stTotalOut,
                                pendingDebtOverride = stPendingDebt,
                                dailyLimit = stDailyLimit,
                                weeklyLimit = stWeeklyLimit,
                                limitSetterLabel = stLimitSetterLabel
                            )
                        }
                    } else {
                        val allScopeLabel = "Seluruh Santri (${scopedStudentsForSummary.size} Santri)"
                        withContext(Dispatchers.IO) {
                            PdfReportGenerator.generateAndSavePocketMoneyReportPdf(
                                context = context,
                                transactions = baseTransactions,
                                month = monthLabel,
                                institution = institutionSnapshot,
                                subtitle = allScopeLabel,
                                student = null,
                                currentBalanceOverride = currentBalance,
                                totalInOverride = totalIn,
                                totalOutOverride = totalOut,
                                pendingDebtOverride = scopedPendingDebt
                            )
                        }
                    }
                }.getOrNull()

                isExportingPdf = false
                if (exportResult != null && exportResult.file.exists() && exportResult.file.length() > 0L) {
                    exportedPdfResult = exportResult
                    val savedPathInfo = exportResult.downloadDisplayPath ?: exportResult.fileName
                    android.widget.Toast.makeText(
                        context,
                        "PDF berhasil dibuat: $savedPathInfo",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                } else {
                    android.widget.Toast.makeText(
                        context,
                        "Gagal membuat laporan PDF uang saku. Silakan coba lagi.",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("pocket_money_section_list"),
        contentPadding = PaddingValues(bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (headerContent != null) {
            item(key = "pm_header") { headerContent() }
        }
        if (isRestrictedRole && visibleStudents.isEmpty()) {
            item(key = "pm_unlinked_guardian_notice") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pocket_money_unlinked_account_card"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = StatusWarningContainer.copy(alpha = 0.5f)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, StatusWarning)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PersonOff,
                            contentDescription = null,
                            tint = StatusWarning,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "Akun Belum Terhubung ke Data Santri",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Hubungi Admin atau Bendahara Pesantren untuk menautkan akun ${currentUser.name} ke profil santri agar saldo & riwayat uang saku tampil aman.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            return@LazyColumn
        }
        if (isTopSearchActive) {
            appendStudentWalletLazyItems(
                keyPrefix = "student_wallet_search_top",
                currentUser = currentUser,
                visibleStudents = visibleStudents,
                filteredStudentList = filteredStudentList,
                pagedStudentWalletList = pagedStudentWalletList,
                studentWalletPagination = studentWalletPagination,
                transactionsByStudent = transactionsByStudent,
                studentWallets = studentWallets,
                studentPendingDebtMap = studentPendingDebtMap,
                studentPendingTxCountMap = studentPendingTxCountMap,
                spentTodayFreeByStudent = spentTodayFreeByStudent,
                rfidCards = rfidCards,
                controlPolicy = controlPolicy,
                studentControlPolicies = studentControlPolicies,
                canConfigurePolicy = canConfigurePolicy,
                isRestrictedRole = isRestrictedRole,
                defaultLinkedStudentId = defaultLinkedStudentId,
                selectedStudentIdFilter = selectedStudentIdFilter,
                studentListSearchQuery = studentListSearchQuery,
                hasExternalHostSearch = headerContent != null,
                showOnlyPendingDebtStudents = showOnlyPendingDebtStudents,
                showOnlyLowBalanceStudents = showOnlyLowBalanceStudents,
                pendingDebtStudentCount = pendingDebtStudentCount,
                lowBalanceStudentCount = lowBalanceStudentCount,
                studentGenderFilter = studentGenderFilter,
                putraCount = putraCount,
                putriCount = putriCount,
                canDepositPocketMoney = canDepositPocketMoney,
                canWithdrawPocketMoney = canWithdrawPocketMoney,
                isKamisMalamJumatToday = isKamisMalamJumatToday,
                isMingguMalamSeninToday = isMingguMalamSeninToday,
                markedMalamJumatIds = markedMalamJumatMap.keys,
                markedMalamSeninIds = markedMalamSeninMap.keys,
                manualWeeklyKasStudentIds = manualWeeklyKasStudentIds,
                mingguan2rbDoneStudentIds = mingguan2rbDoneStudentIds,
                currentWeekly2rbCycleKey = currentWeekly2rbCycleKey,
                quickWithdrawPresets = quickWithdrawPresets,
                repo = repo,
                onSelectStudentFilter = {
                    selectedStudentIdFilter = it
                    if (it != "ALL") manualSelectedStudentId = it
                },
                onToggleOnlyPendingDebt = { showOnlyPendingDebtStudents = it },
                onToggleOnlyLowBalance = { showOnlyLowBalanceStudents = it },
                onStudentSearchQueryChange = { studentListSearchQuery = it },
                onGenderFilterChange = { studentGenderFilter = it },
                onOpenTopUpDialogForStudent = { targetStudentForTopUp = it; showTopUpDialog = true },
                onOpenWithdrawDialogForStudent = { targetStudentForWithdraw = it; showWithdrawDialog = true },
                onWithdraw = onWithdraw,
                onUnmarkAndRestoreSchedule = unmarkAndRestoreSchedule,
                onOpenPolicyForStudent = { st ->
                    targetStudentIdForPolicyDialog = st.id
                    showSpendingControlDialog = true
                },
                onExportStudentPdf = { st -> triggerPocketMoneyPdfExport(st) }
            )
        }
        item(key = "pm_summary_card") {
            val summaryLimitStudent = when {
                selectedSpecificStudent != null -> selectedSpecificStudent
                isRestrictedRole -> activeSelectedStudent
                else -> null
            }
            val summaryActiveLimitPolicy = remember(summaryLimitStudent?.id, studentControlPolicies, controlPolicy) {
                summaryLimitStudent?.let { studentControlPolicies[it.id] ?: controlPolicy } ?: controlPolicy
            }
            val summaryEffectiveDailyLimit = remember(
                summaryLimitStudent?.id,
                studentWallets,
                summaryActiveLimitPolicy,
                rfidCards
            ) {
                summaryLimitStudent?.let { st ->
                    val bal = studentWallets[st.id]?.currentBalance ?: st.pocketMoney.coerceAtLeast(0L)
                    computeDynamicDailyLimit(
                        currentBalance = bal,
                        config = summaryActiveLimitPolicy,
                        customCardDailyLimit = rfidCards[st.id]?.dailySpendingLimit
                    )
                } ?: summaryActiveLimitPolicy.normalDailyLimit
            }
            PocketMoneySummaryCard(
                selectedMonitoringCategory = selectedMonitoringCategory,
                selectedStudentIdFilter = selectedStudentIdFilter,
                isRestrictedRole = isRestrictedRole,
                activeSelectedStudent = activeSelectedStudent,
                focusedStudent = summaryFocusStudent,
                totalStudentsCount = visibleStudents.size,
                currentBalance = currentBalance,
                totalIn = totalIn,
                totalOut = totalOut,
                totalPendingDebt = scopedPendingDebt,
                pendingDebtStudentCount = scopedPendingDebtStudentCount,
                baseTransactions = baseTransactions,
                sectionBreakdown = sectionBreakdown,
                onSelectMonitoringCategory = onSelectMonitoringCategory,
                onSelectAllStudentsScope = { selectedStudentIdFilter = "ALL" },
                onSelectFocusedStudentScope = { stId ->
                    selectedStudentIdFilter = stId
                    manualSelectedStudentId = stId
                },
                onOpenStudentPicker = { isManualStudentDropdownOpen = true },
                onExportPdf = {
                    val targetStudent = when {
                        selectedSpecificStudent != null -> selectedSpecificStudent
                        isRestrictedRole -> activeSelectedStudent
                        else -> null
                    }
                    triggerPocketMoneyPdfExport(targetStudent)
                },
                activeLimitPolicy = summaryActiveLimitPolicy,
                activeEffectiveDailyLimit = summaryEffectiveDailyLimit,
                canConfigureLimit = canConfigurePolicy,
                onOpenLimitConfig = {
                    targetStudentIdForPolicyDialog = summaryLimitStudent?.id
                    showSpendingControlDialog = true
                },
                onOpenRfidSettings = if (canWithdrawPocketMoney) onOpenRfidSettings else null,
                onOpenCanteenTerminal = if (canWithdrawPocketMoney && currentUser.role != UserRole.TREASURER) onOpenCanteenTerminal else null,
                onBroadcastInfoWaAllGuardians = if (!isRestrictedRole) {
                    { showPocketMoneyScheduleWaBroadcast = true }
                } else null
            )
        }
        if (selectedSpecificStudent != null) {
            item(key = "spending_control_summary_section") {
                val studentPolicy = studentControlPolicies[selectedSpecificStudent.id] ?: controlPolicy
                SpendingControlSummaryCard(
                    policyConfig = studentPolicy,
                    transactions = selectedStudentActiveTransactions,
                    canConfigurePolicy = canConfigurePolicy,
                    canExecuteScheduled = canWithdrawPocketMoney,
                    selectedStudent = selectedSpecificStudent,
                    isCustomStudentPolicy = selectedSpecificStudent.id in studentControlPolicies,
                    customStudentPoliciesCount = studentControlPolicies.size,
                    spentThisWeekOut = spentThisWeekOutByStudent[selectedSpecificStudent.id] ?: 0L,
                    isSchemeExecuted = { stId, scheme -> repo.isScheduledSchemeAlreadyExecuted(stId, scheme.resolveCycleKey()) },
                    onOpenPolicyDialog = {
                        targetStudentIdForPolicyDialog = selectedSpecificStudent.id
                        showSpendingControlDialog = true
                    },
                    onExecuteScheduledDeduction = { student, scheme ->
                        val res = repo.executeScheduledDeductionWithPolicy(student.id, scheme, currentUser.name)
                        android.widget.Toast.makeText(context, "${student.fullName}: ${res.summaryMessage}", android.widget.Toast.LENGTH_LONG).show()
                    },
                    onQuickSetWeeklyLimit = if (canConfigurePolicy) {
                        { student, weeklyLimit, isCustomGuardian ->
                            repo.updateStudentWeeklySpendingLimit(
                                studentId = student.id,
                                weeklyLimit = weeklyLimit,
                                isCustomGuardianLimit = isCustomGuardian || currentUser.role == UserRole.GUARDIAN
                            )
                            android.widget.Toast.makeText(
                                context,
                                "✓ Batas mingguan ${student.fullName}: ${SimpRepository.formatRupiah(weeklyLimit)}/mgg (${PocketMoneyControlPolicyConfig.normalizeSetterRoleLabel(roleEnum = currentUser.role)}) tersimpan",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    } else null,
                    onSendInfoWaToGuardian = if (!isRestrictedRole) {
                        { student ->
                            val bal = studentWallets[student.id]?.currentBalance ?: 0L
                            val dailyLim = repo.getEffectiveDailySpendingLimitForStudent(student.id, bal)
                            val (weeklyLim, statusLabel) = repo.getEffectiveWeeklySpendingLimitForStudent(student.id)
                            val msg = WaMessageTemplateStore.formatPocketMoneyWeeklyScheduleWhatsAppMessage(
                                student = student,
                                dailyLimit = dailyLim,
                                currentBalance = bal,
                                officerName = currentUser.name,
                                context = context,
                                weeklyLimit = weeklyLim,
                                weeklyLimitStatusLabel = statusLabel
                            )
                            WhatsAppIntentDispatcher.sendNotification(
                                context = context,
                                phoneNumber = student.guardianPhone,
                                message = msg,
                                chooserTitle = "Kirim Info Uang Saku ke WA Wali ${student.fullName}"
                            )
                        }
                    } else null,
                    onBroadcastInfoWaAllGuardians = if (!isRestrictedRole) {
                        { showPocketMoneyScheduleWaBroadcast = true }
                    } else null
                )
            }
        }
        if (showManualInputPanel) {
            item(key = "pm_manual_form_card") {
                PocketMoneyManualFormCard(
                    targetSt = targetSt,
                    targetStBalance = targetStBalance,
                    targetStDebt = targetStDebt,
                    isRestrictedRole = isRestrictedRole,
                    canDepositPocketMoney = canDepositPocketMoney,
                    canWithdrawPocketMoney = canWithdrawPocketMoney,
                    isManualInputMode = isManualInputMode,
                    manualDepositChannel = manualDepositChannel,
                    manualAmountText = manualAmountText,
                    manualPayerText = manualPayerText,
                    manualNoteText = manualNoteText,
                    manualAutoSendWa = manualAutoSendWa,
                    selectedManualSpendingCategory = selectedManualSpendingCategory,
                    manualHasUksApprovalNote = manualHasUksApprovalNote,
                    controlPolicy = targetStControlPolicy,
                    manualGuardrailEval = manualGuardrailEval,
                    targetStSpentThisWeekOut = targetSt?.let { spentThisWeekOutByStudent[it.id] ?: 0L } ?: 0L,
                    parsedManualAmt = parsedManualAmt,
                    isManualOutExceeding = isManualOutExceeding,
                    isManualValid = isManualValid,
                    activeNominalPresets = activeNominalPresets,
                    pocketMoneyPurposePresets = pocketMoneyPurposePresets,
                    isManualStudentDropdownOpen = isManualStudentDropdownOpen,
                    onManualTransactionTypeChange = { manualTransactionType = it },
                    onManualDepositChannelChange = { manualDepositChannel = it },
                    onManualAmountChange = { manualAmountText = it },
                    onManualPayerChange = { manualPayerText = it },
                    onManualNoteChange = { manualNoteText = it },
                    onManualAutoSendWaToggle = { manualAutoSendWa = !manualAutoSendWa },
                    onSelectSpendingCategory = { cat ->
                        selectedManualSpendingCategory = cat
                        manualHasUksApprovalNote = false
                        manualNoteText = cat.presetItems.firstOrNull().orEmpty()
                        if (cat == PocketMoneySpendingCategory.POTONGAN_TERJADWAL) {
                            manualAmountText = targetStControlPolicy.weeklyDeductionAmount.toString()
                        }
                    },
                    onToggleUksApprovalNote = { manualHasUksApprovalNote = it },
                    onOpenStudentPicker = { isManualStudentDropdownOpen = true },
                    onSubmitClick = {
                        if (targetSt != null && isManualValid) {
                            if (isManualOutExceeding) showManualOverdraftConfirmDialog = true
                            else executeManualSubmit(parsedManualAmt)
                        }
                    }
                )
            }
        }
        if (!isTopSearchActive) {
            appendStudentWalletLazyItems(
                keyPrefix = "student_wallet_default",
                currentUser = currentUser,
                visibleStudents = visibleStudents,
                filteredStudentList = filteredStudentList,
                pagedStudentWalletList = pagedStudentWalletList,
                studentWalletPagination = studentWalletPagination,
                transactionsByStudent = transactionsByStudent,
                studentWallets = studentWallets,
                studentPendingDebtMap = studentPendingDebtMap,
                studentPendingTxCountMap = studentPendingTxCountMap,
                spentTodayFreeByStudent = spentTodayFreeByStudent,
                rfidCards = rfidCards,
                controlPolicy = controlPolicy,
                studentControlPolicies = studentControlPolicies,
                canConfigurePolicy = canConfigurePolicy,
                isRestrictedRole = isRestrictedRole,
                defaultLinkedStudentId = defaultLinkedStudentId,
                selectedStudentIdFilter = selectedStudentIdFilter,
                studentListSearchQuery = studentListSearchQuery,
                hasExternalHostSearch = headerContent != null,
                showOnlyPendingDebtStudents = showOnlyPendingDebtStudents,
                showOnlyLowBalanceStudents = showOnlyLowBalanceStudents,
                pendingDebtStudentCount = pendingDebtStudentCount,
                lowBalanceStudentCount = lowBalanceStudentCount,
                studentGenderFilter = studentGenderFilter,
                putraCount = putraCount,
                putriCount = putriCount,
                canDepositPocketMoney = canDepositPocketMoney,
                canWithdrawPocketMoney = canWithdrawPocketMoney,
                isKamisMalamJumatToday = isKamisMalamJumatToday,
                isMingguMalamSeninToday = isMingguMalamSeninToday,
                markedMalamJumatIds = markedMalamJumatMap.keys,
                markedMalamSeninIds = markedMalamSeninMap.keys,
                manualWeeklyKasStudentIds = manualWeeklyKasStudentIds,
                mingguan2rbDoneStudentIds = mingguan2rbDoneStudentIds,
                currentWeekly2rbCycleKey = currentWeekly2rbCycleKey,
                quickWithdrawPresets = quickWithdrawPresets,
                repo = repo,
                onSelectStudentFilter = {
                    selectedStudentIdFilter = it
                    if (it != "ALL") manualSelectedStudentId = it
                },
                onToggleOnlyPendingDebt = { showOnlyPendingDebtStudents = it },
                onToggleOnlyLowBalance = { showOnlyLowBalanceStudents = it },
                onStudentSearchQueryChange = { studentListSearchQuery = it },
                onGenderFilterChange = { studentGenderFilter = it },
                onOpenTopUpDialogForStudent = { targetStudentForTopUp = it; showTopUpDialog = true },
                onOpenWithdrawDialogForStudent = { targetStudentForWithdraw = it; showWithdrawDialog = true },
                onWithdraw = onWithdraw,
                onUnmarkAndRestoreSchedule = unmarkAndRestoreSchedule,
                onOpenPolicyForStudent = { st ->
                    targetStudentIdForPolicyDialog = st.id
                    showSpendingControlDialog = true
                },
                onExportStudentPdf = { st -> triggerPocketMoneyPdfExport(st) }
            )
        }
        if (selectedSpecificStudent != null) {
            item(key = "pm_mutation_filter_header") {
                var isMutationFilterMenuOpen by remember { mutableStateOf(false) }
                var isMutationMoreMenuOpen by remember { mutableStateOf(false) }
                val catSuffix = if (selectedMonitoringCategory != FinanceMonitoringCategory.ALL) " • ${selectedMonitoringCategory.shortLabel}" else ""
                val studentShortName = selectedSpecificStudent.nickName.ifBlank { selectedSpecificStudent.fullName }
                val hasActiveMutationFilter = mutationTypeFilter != "Semua" ||
                    selectedMonitoringCategory != FinanceMonitoringCategory.ALL ||
                    showArchivedDepletedHistory
                val filterButtonLabel = buildString {
                    append(if (showArchivedDepletedHistory) "Arsip" else "Aktif")
                    if (mutationTypeFilter != "Semua") append(" • $mutationTypeFilter")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (showArchivedDepletedHistory) "Arsip $studentShortName$catSuffix (${filteredTransactions.size})" else "Riwayat Mutasi • $studentShortName$catSuffix (${filteredTransactions.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Box {
                            FilledTonalButton(
                                onClick = { isMutationFilterMenuOpen = true },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("pm_mutation_filter_dropdown_btn")
                            ) {
                                Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(filterButtonLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                Icon(Icons.Default.ArrowDropDown, contentDescription = "Filter Mutasi", modifier = Modifier.size(18.dp))
                            }
                            DropdownMenu(
                                expanded = isMutationFilterMenuOpen,
                                onDismissRequest = { isMutationFilterMenuOpen = false }
                            ) {
                                listOf("Semua", "Setoran", "Penarikan").forEach { typeOpt ->
                                    val isSel = mutationTypeFilter == typeOpt
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (typeOpt == "Semua") "Semua Mutasi" else typeOpt,
                                                fontSize = 12.sp,
                                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        leadingIcon = {
                                            if (isSel) Icon(Icons.Default.Check, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                                        },
                                        onClick = {
                                            mutationTypeFilter = typeOpt
                                            isMutationFilterMenuOpen = false
                                        }
                                    )
                                }
                                if (archivedDepletedTransactions.isNotEmpty() || showArchivedDepletedHistory) {
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "Periode Aktif Baru (${selectedStudentActiveTransactions.size})",
                                                fontSize = 12.sp,
                                                fontWeight = if (!showArchivedDepletedHistory) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        leadingIcon = { Icon(Icons.Default.FiberNew, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp)) },
                                        onClick = {
                                            showArchivedDepletedHistory = false
                                            isMutationFilterMenuOpen = false
                                        },
                                        modifier = Modifier.testTag("active_cycle_history_chip")
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "Arsip Lama Terpisah (${archivedDepletedTransactions.size})",
                                                fontSize = 12.sp,
                                                fontWeight = if (showArchivedDepletedHistory) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        leadingIcon = { Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        onClick = {
                                            showArchivedDepletedHistory = true
                                            isMutationFilterMenuOpen = false
                                        },
                                        modifier = Modifier.testTag("archived_cycle_history_chip")
                                    )
                                }
                                if (hasActiveMutationFilter) {
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Reset Filter Mutasi", fontSize = 12.sp, color = StatusError, fontWeight = FontWeight.Bold) },
                                        leadingIcon = { Icon(Icons.Default.FilterAltOff, contentDescription = null, tint = StatusError, modifier = Modifier.size(16.dp)) },
                                        onClick = {
                                            mutationTypeFilter = "Semua"
                                            showArchivedDepletedHistory = false
                                            onSelectMonitoringCategory(FinanceMonitoringCategory.ALL)
                                            isMutationFilterMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }

                        if (filteredTransactions.isNotEmpty() && canDeletePocketMoneyHistory) {
                            Box {
                                IconButton(
                                    onClick = { isMutationMoreMenuOpen = true },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("pm_mutation_more_btn")
                                ) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "Aksi Riwayat Mutasi")
                                }
                                DropdownMenu(
                                    expanded = isMutationMoreMenuOpen,
                                    onDismissRequest = { isMutationMoreMenuOpen = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Hapus Semua Riwayat", fontSize = 12.sp, color = StatusError, fontWeight = FontWeight.Bold) },
                                        leadingIcon = { Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = StatusError, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            isMutationMoreMenuOpen = false
                                            showDeleteAllConfirmDialog = true
                                        },
                                        modifier = Modifier.testTag("delete_all_pocket_money_history_btn")
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (selectedMonitoringCategory == FinanceMonitoringCategory.PEMASUKAN_LAINNYA && paidOtherIncomeInvoices.isNotEmpty()) {
                item(key = "other_income_syahriyah_card") {
                    OtherIncomeInvoicesCard(paidOtherIncomeInvoices, sectionBreakdown.otherIncomeInvoicePaidTotal, onOpenSyahriyah = { onNavigateToFinanceTab(1) })
                }
            }
            if (filteredTransactions.isEmpty()) {
                item(key = "pm_mutations_empty") {
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))) {
                        Column(modifier = Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(32.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (selectedMonitoringCategory == FinanceMonitoringCategory.ALL) "Belum ada mutasi untuk ${selectedSpecificStudent.fullName}" else "Belum ada mutasi ${selectedMonitoringCategory.label} untuk ${selectedSpecificStudent.fullName}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(items = pagedTransactions, key = { it.id }, contentType = { "pocket_money_mutation_card" }) { trx ->
                    PocketMoneyMutationTransactionCard(
                        trx = trx,
                        canDeleteTransaction = canDeletePocketMoneyHistory,
                        onSelectDetail = { selectedTransactionDetail = trx },
                        onDeleteTransaction = { pendingDeleteSingleTx = trx }
                    )
                }
                if (mutationPagination.hasMore) {
                    item(key = "pocket_money_mutations_load_more", contentType = "load_more_footer") {
                        LazyLoadMoreFooter(
                            shownCount = pagedTransactions.size,
                            totalCount = filteredTransactions.size,
                            itemLabel = "mutasi",
                            onLoadMore = { mutationPagination.loadMore() },
                            testTag = "pocket_money_mutations_load_more_btn"
                        )
                    }
                }
            }
        }
    }

    if (isManualStudentDropdownOpen) {
        PocketMoneyStudentPickerDialog(
            students = genderFilteredStudents,
            selectedStudentId = manualTargetStudent?.id,
            studentGenderFilter = studentGenderFilter,
            studentWallets = studentWallets,
            studentPendingDebtMap = studentPendingDebtMap,
            initialQuery = externalSearchQuery,
            canAddNewStudent = currentUser.role.canAddNewStudent && currentUser.role != UserRole.TREASURER,
            onGenderFilterChange = { studentGenderFilter = it },
            onSelectStudent = { st -> manualSelectedStudentId = st.id; selectedStudentIdFilter = st.id; isManualStudentDropdownOpen = false },
            onAddNewStudentClick = onAddNewStudentClick,
            onDismiss = { isManualStudentDropdownOpen = false }
        )
    }
    if (showManualOverdraftConfirmDialog && targetSt != null && isManualOutExceeding) {
        PocketMoneyOverdraftConfirmDialog(
            studentName = targetSt.fullName,
            requestedAmount = parsedManualAmt,
            currentBalance = targetStBalance,
            onUseMaxBalance = { maxBal -> showManualOverdraftConfirmDialog = false; executeManualSubmit(maxBal) },
            onConfirmDebt = { fullAmt -> showManualOverdraftConfirmDialog = false; executeManualSubmit(fullAmt) },
            onDismiss = { showManualOverdraftConfirmDialog = false }
        )
    }
    if (showTopUpDialog && canDepositPocketMoney && visibleStudents.isNotEmpty()) {
        TopUpPocketMoneyDialog(
            currentUser = currentUser,
            students = visibleStudents,
            initialSelectedStudent = targetStudentForTopUp ?: activeSelectedStudent ?: visibleStudents.first(),
            studentWallets = studentWallets,
            studentPendingDebtMap = studentPendingDebtMap,
            onDismiss = { showTopUpDialog = false; targetStudentForTopUp = null },
            onSave = { stId, amt, payer -> onTopUp(stId, amt, payer); showTopUpDialog = false; targetStudentForTopUp = null },
            onSubmitProof = { proof -> onSubmitTopUpProof(proof); showTopUpDialog = false; targetStudentForTopUp = null }
        )
    }
    if (showSpendingControlDialog && canConfigurePolicy) {
        SpendingControlPolicyDialog(
            currentConfig = controlPolicy,
            students = visibleStudents,
            initialTargetStudentId = targetStudentIdForPolicyDialog ?: if (currentUser.role == UserRole.GUARDIAN) defaultLinkedStudentId else null,
            studentPolicies = studentControlPolicies,
            currentUserRole = currentUser.role,
            currentUserName = currentUser.name,
            onDismiss = {
                showSpendingControlDialog = false
                targetStudentIdForPolicyDialog = null
            },
            onSave = { updated ->
                repo.updatePocketMoneyControlPolicy(updated)
                showSpendingControlDialog = false
                targetStudentIdForPolicyDialog = null
                android.widget.Toast.makeText(
                    context,
                    "✓ Batas standar disimpan (${updated.resolvedSetterRoleLabel()}): ${SimpRepository.formatRupiah(updated.normalDailyLimit)}/hr • ${SimpRepository.formatRupiah(updated.weeklySpendingLimit)}/mgg",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            },
            onSaveForStudent = { studentId, updated ->
                repo.updateStudentPocketMoneyControlPolicy(studentId, updated)
                val stName = students.find { it.id == studentId }?.fullName ?: "Santri"
                showSpendingControlDialog = false
                targetStudentIdForPolicyDialog = null
                android.widget.Toast.makeText(
                    context,
                    "✓ Batas keluar $stName (${updated.resolvedSetterRoleLabel()}) disimpan: ${SimpRepository.formatRupiah(updated.normalDailyLimit)}/hr • ${SimpRepository.formatRupiah(updated.weeklySpendingLimit)}/mgg",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            },
            onResetStudentPolicy = { studentId ->
                repo.resetStudentPocketMoneyControlPolicy(studentId)
                val stName = students.find { it.id == studentId }?.fullName ?: "Santri"
                android.widget.Toast.makeText(context, "↩️ Batas $stName dikembalikan ke Standar Pesantren", android.widget.Toast.LENGTH_SHORT).show()
            }
        )
    }
    if (showPocketMoneyScheduleWaBroadcast && !isRestrictedRole) {
        BulkWhatsAppBroadcastDialog(
            invoices = invoices,
            students = visibleStudents,
            pocketMoneyTransactions = transactions,
            initialCategory = WaNotificationCategory.POCKET_MONEY_WEEKLY_SCHEDULE,
            onDismiss = { showPocketMoneyScheduleWaBroadcast = false },
            onBroadcastCompleted = { count ->
                showPocketMoneyScheduleWaBroadcast = false
                if (count > 0) {
                    android.widget.Toast.makeText(
                        context,
                        "✓ Info jatah mingguan & limit jajan dikirim ke $count Wali Santri",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )
    }
    if (showWithdrawDialog && canWithdrawPocketMoney && visibleStudents.isNotEmpty()) {
        WithdrawPocketMoneyDialog(
            currentUser = currentUser,
            students = visibleStudents,
            initialSelectedStudent = targetStudentForWithdraw ?: activeSelectedStudent ?: visibleStudents.first(),
            studentWallets = studentWallets,
            studentPendingDebtMap = studentPendingDebtMap,
            transactions = transactions,
            rfidCards = rfidCards,
            controlPolicy = controlPolicy,
            studentControlPolicies = studentControlPolicies,
            onDismiss = { showWithdrawDialog = false; targetStudentForWithdraw = null },
            onSave = { stId, amt, purpose, recBy -> onWithdraw(stId, amt, purpose, recBy); showWithdrawDialog = false; targetStudentForWithdraw = null },
            onExecuteScheduled = { stId, scheme, recBy, sendWa ->
                val studentObj = students.find { it.id == stId }
                val prevBalance = studentWallets[stId]?.currentBalance ?: 0L
                val res = repo.executeScheduledDeductionWithPolicy(stId, scheme, recBy)
                if (!res.skippedAsDuplicate && sendWa && studentObj != null && res.deductedNow > 0L) {
                    PdfReportGenerator.sendPocketMoneyWithdrawalWhatsApp(
                        context = context,
                        student = studentObj,
                        amount = res.deductedNow,
                        remainingBalance = (prevBalance - res.deductedNow).coerceAtLeast(0L),
                        purpose = "[Potongan Rutin] ${scheme.label}"
                    )
                }
                android.widget.Toast.makeText(context, res.summaryMessage, android.widget.Toast.LENGTH_LONG).show()
                showWithdrawDialog = false
                targetStudentForWithdraw = null
            }
        )
    }
    selectedTransactionDetail?.let { detailTrx ->
        PocketMoneyTransactionDetailDialog(
            transaction = detailTrx,
            student = students.find { it.id == detailTrx.studentId },
            currentStudentBalance = studentWallets[detailTrx.studentId]?.currentBalance ?: 0L,
            onDelete = if (canDeletePocketMoneyHistory) {
                {
                    selectedTransactionDetail = null
                    pendingDeleteSingleTx = detailTrx
                }
            } else null,
            onDismiss = { selectedTransactionDetail = null }
        )
    }
    pendingDeleteSingleTx?.let { txToDelete ->
        val txTypeLabel = if (txToDelete.type == PocketMoneyType.IN) "Setoran masuk" else "Penarikan/potongan keluar"
        AlertDialog(
            onDismissRequest = { pendingDeleteSingleTx = null },
            icon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = StatusError) },
            title = { Text("Hapus Riwayat Mutasi?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Anda akan menghapus $txTypeLabel a.n ${txToDelete.studentName} sebesar ${SimpRepository.formatRupiah(txToDelete.amount)} (${txToDelete.categoryPurpose}). Saldo dan tunggakan santri akan dihitung ulang secara otomatis."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (repo.deletePocketMoneyTransaction(txToDelete.id, currentUser.name)) {
                            android.widget.Toast.makeText(
                                context,
                                "🗑️ Riwayat $txTypeLabel ${txToDelete.studentName} (${SimpRepository.formatRupiah(txToDelete.amount)}) dihapus",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                        pendingDeleteSingleTx = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                    modifier = Modifier.testTag("confirm_delete_single_pocket_money_btn")
                ) {
                    Text("Ya, Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSingleTx = null }) {
                    Text("Batal")
                }
            }
        )
    }
    if (showDeleteAllConfirmDialog && canDeletePocketMoneyHistory) {
        val countToRemove = filteredTransactions.size
        AlertDialog(
            onDismissRequest = { showDeleteAllConfirmDialog = false },
            icon = { Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = StatusError) },
            title = { Text("Hapus $countToRemove Riwayat Mutasi?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Seluruh $countToRemove mutasi yang tampil sesuai filter aktif akan dihapus permanen dan saldo/tunggakan santri terdampak akan dihitung ulang. Tindakan ini tidak dapat dibatalkan."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        var removed = 0
                        filteredTransactions.map { it.id }.forEach {
                            if (repo.deletePocketMoneyTransaction(it, currentUser.name)) removed++
                        }
                        if (removed > 0) {
                            android.widget.Toast.makeText(context, "🗑️ $removed riwayat uang saku berhasil dihapus", android.widget.Toast.LENGTH_SHORT).show()
                        }
                        showDeleteAllConfirmDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                    modifier = Modifier.testTag("confirm_delete_all_pocket_money_btn")
                ) {
                    Text("Hapus Semua")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllConfirmDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    exportedPdfResult?.let { result ->
        val pdfTitle = if (!result.studentName.isNullOrBlank()) {
            "Laporan Uang Saku • ${result.studentName}"
        } else {
            "Laporan Mutasi Uang Saku Santri"
        }
        AlertDialog(
            onDismissRequest = { exportedPdfResult = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.PictureAsPdf,
                    contentDescription = "Berkas PDF Uang Saku Siap",
                    tint = EmeraldPrimary
                )
            },
            title = {
                Text(
                    text = "PDF Uang Saku Berhasil Dibuat",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (!result.studentName.isNullOrBlank()) {
                            "Santri: ${result.studentName} (${result.transactionCount} transaksi)"
                        } else {
                            "Rekap keseluruhan (${result.transactionCount} transaksi)"
                        },
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = EmeraldContainer.copy(alpha = 0.35f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "Nama Berkas:",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = result.fileName,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary
                            )
                            if (!result.downloadDisplayPath.isNullOrBlank()) {
                                Text(
                                    text = "Tersimpan di: ${result.downloadDisplayPath}",
                                    fontSize = 10.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                previewPdfResult = result
                                exportedPdfResult = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("pocket_money_pdf_open_btn")
                        ) {
                            Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Buka PDF", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                val printed = PdfReportGenerator.printPdfFile(context, result.file, pdfTitle)
                                if (!printed) {
                                    previewPdfResult = result
                                    exportedPdfResult = null
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("pocket_money_pdf_print_btn")
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Cetak", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                PdfReportGenerator.sharePdfToWhatsApp(
                                    context = context,
                                    file = result.file,
                                    title = "Bagikan $pdfTitle",
                                    extraText = "Terlampir $pdfTitle (${result.fileName})."
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF15803D)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("pocket_money_pdf_whatsapp_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("WhatsApp", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                PdfReportGenerator.sharePdfFile(
                                    context = context,
                                    file = result.file,
                                    title = "Bagikan $pdfTitle",
                                    extraText = "Terlampir $pdfTitle (${result.fileName})."
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("pocket_money_pdf_share_btn")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Bagikan", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { exportedPdfResult = null },
                    modifier = Modifier.testTag("pocket_money_pdf_close_btn")
                ) {
                    Text("Tutup", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    previewPdfResult?.let { result ->
        val pdfTitle = if (!result.studentName.isNullOrBlank()) {
            "Laporan Uang Saku • ${result.studentName}"
        } else {
            "Laporan Mutasi Uang Saku Santri"
        }
        InAppPdfViewerDialog(
            file = result.file,
            title = pdfTitle,
            subtitle = result.downloadDisplayPath ?: result.fileName,
            shareExtraText = "Terlampir $pdfTitle (${result.fileName}).",
            onDismiss = { previewPdfResult = null }
        )
    }
}

@Composable
private fun OtherIncomeInvoicesCard(
    paidInvoices: List<Invoice>,
    totalCollected: Long,
    onOpenSyahriyah: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().testTag("other_income_invoices_summary_card"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = DanaBlueContainer.copy(alpha = 0.3f)),
        border = androidx.compose.foundation.BorderStroke(1.dp, DanaBlue.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Pemasukan Tagihan / Syahriyah Terbayar (${paidInvoices.size})", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = DanaBlue)
                    Text("Total Terkumpul: ${SimpRepository.formatRupiah(totalCollected)}", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = onOpenSyahriyah, shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp), modifier = Modifier.height(32.dp)) {
                    Text("Buka Syahriyah", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            paidInvoices.take(5).forEach { inv ->
                val collected = if (inv.status == InvoiceStatus.LUNAS) inv.paidAmount.takeIf { it > 0L } ?: inv.amount else inv.paidAmount.coerceAtLeast(0L)
                Row(
                    modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${inv.title} • ${inv.studentName}", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${inv.invoiceNumber} • ${inv.status.label}", fontSize = 9.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("+ ${SimpRepository.formatRupiah(collected)}", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = StatusSuccess)
                }
            }
        }
    }
}
