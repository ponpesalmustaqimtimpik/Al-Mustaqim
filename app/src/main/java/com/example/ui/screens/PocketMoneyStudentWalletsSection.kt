package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Gender
import com.example.data.model.PocketMoneyControlPolicyConfig
import com.example.data.model.PocketMoneySpendingCategory
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.PocketMoneyType
import com.example.data.model.PocketMoneyWallet
import com.example.data.model.ScheduledDeductionScheme
import com.example.data.model.Student
import com.example.data.model.StudentRfidCard
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.evaluatePocketMoneySpendingGuardrail
import com.example.data.repository.SimpRepository
import com.example.ui.components.LazyLoadMoreFooter
import com.example.ui.components.LazyPaginationState
import com.example.ui.theme.CyberOrangePrimary
import com.example.ui.theme.DanaBlue
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GenZPink
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.StatusDeductedGreen
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningContainer
import com.example.util.PdfReportGenerator

internal fun LazyListScope.appendStudentWalletLazyItems(
    keyPrefix: String,
    currentUser: UserProfile,
    visibleStudents: List<Student>,
    filteredStudentList: List<Student>,
    pagedStudentWalletList: List<Student>,
    studentWalletPagination: LazyPaginationState,
    transactionsByStudent: Map<String, List<PocketMoneyTransaction>>,
    studentWallets: Map<String, PocketMoneyWallet>,
    studentPendingDebtMap: Map<String, Long>,
    studentPendingTxCountMap: Map<String, Int>,
    spentTodayFreeByStudent: Map<String, Long>,
    rfidCards: Map<String, StudentRfidCard>,
    controlPolicy: PocketMoneyControlPolicyConfig,
    studentControlPolicies: Map<String, PocketMoneyControlPolicyConfig> = emptyMap(),
    canConfigurePolicy: Boolean = false,
    isRestrictedRole: Boolean,
    defaultLinkedStudentId: String,
    selectedStudentIdFilter: String,
    studentListSearchQuery: String,
    hasExternalHostSearch: Boolean,
    showOnlyPendingDebtStudents: Boolean,
    showOnlyLowBalanceStudents: Boolean = false,
    pendingDebtStudentCount: Int,
    lowBalanceStudentCount: Int,
    studentGenderFilter: Gender?,
    putraCount: Int,
    putriCount: Int,
    canDepositPocketMoney: Boolean,
    canWithdrawPocketMoney: Boolean,
    isKamisMalamJumatToday: Boolean,
    isMingguMalamSeninToday: Boolean,
    markedMalamJumatIds: Set<String>,
    markedMalamSeninIds: Set<String>,
    manualWeeklyKasStudentIds: Set<String>,
    mingguan2rbDoneStudentIds: Set<String>,
    currentWeekly2rbCycleKey: String,
    quickWithdrawPresets: List<Pair<Long, String>>,
    repo: SimpRepository,
    onSelectStudentFilter: (String) -> Unit,
    onToggleOnlyPendingDebt: (Boolean) -> Unit,
    onToggleOnlyLowBalance: (Boolean) -> Unit = {},
    onStudentSearchQueryChange: (String) -> Unit,
    onGenderFilterChange: (Gender?) -> Unit,
    onOpenTopUpDialogForStudent: (Student) -> Unit,
    onOpenWithdrawDialogForStudent: (Student) -> Unit,
    onWithdraw: (String, Long, String, String) -> Unit,
    onUnmarkAndRestoreSchedule: (Student, String) -> Boolean,
    onOpenPolicyForStudent: ((Student) -> Unit)? = null,
    onExportStudentPdf: ((Student) -> Unit)? = null
) {
    item(key = "${keyPrefix}_header_card") {
        StudentWalletHeaderCard(
            visibleStudentsCount = visibleStudents.size,
            filteredStudentCount = filteredStudentList.size,
            isRestrictedRole = isRestrictedRole,
            selectedStudentIdFilter = selectedStudentIdFilter,
            studentListSearchQuery = studentListSearchQuery,
            hasExternalHostSearch = hasExternalHostSearch,
            showOnlyPendingDebtStudents = showOnlyPendingDebtStudents,
            showOnlyLowBalanceStudents = showOnlyLowBalanceStudents,
            pendingDebtStudentCount = pendingDebtStudentCount,
            lowBalanceStudentCount = lowBalanceStudentCount,
            studentGenderFilter = studentGenderFilter,
            putraCount = putraCount,
            putriCount = putriCount,
            onResetAllFilters = {
                onSelectStudentFilter("ALL")
                onToggleOnlyPendingDebt(false)
                onToggleOnlyLowBalance(false)
                onGenderFilterChange(null)
            },
            onSelectOnlyPendingDebt = {
                onToggleOnlyPendingDebt(true)
                onToggleOnlyLowBalance(false)
            },
            onSelectOnlyLowBalance = {
                onToggleOnlyLowBalance(true)
                onToggleOnlyPendingDebt(false)
            },
            onStudentSearchQueryChange = onStudentSearchQueryChange,
            onGenderFilterChange = { gender ->
                onGenderFilterChange(gender)
                onToggleOnlyPendingDebt(false)
                onToggleOnlyLowBalance(false)
            }
        )
    }

    items(
        items = pagedStudentWalletList,
        key = { st -> "${keyPrefix}_card_${st.id}" },
        contentType = { "student_wallet_card" }
    ) { st ->
        StudentWalletItemCard(
            st = st,
            currentUser = currentUser,
            wallet = studentWallets[st.id],
            studentTransactions = transactionsByStudent[st.id].orEmpty(),
            pendingDebt = studentPendingDebtMap[st.id] ?: 0L,
            pendingTxCount = studentPendingTxCountMap[st.id] ?: 0,
            spentTodayFree = spentTodayFreeByStudent[st.id] ?: 0L,
            rfidCard = rfidCards[st.id],
            controlPolicy = controlPolicy,
            studentControlPolicy = studentControlPolicies[st.id],
            canConfigurePolicy = canConfigurePolicy,
            isRestrictedRole = isRestrictedRole,
            isSelected = selectedStudentIdFilter == st.id || (isRestrictedRole && st.id == defaultLinkedStudentId),
            isJumatDone = st.id in markedMalamJumatIds,
            isSeninDone = st.id in markedMalamSeninIds,
            isAutoWeeklyKas = st.id !in manualWeeklyKasStudentIds,
            isMingguan2rbDone = st.id in mingguan2rbDoneStudentIds,
            currentWeekly2rbCycleKey = currentWeekly2rbCycleKey,
            canDepositPocketMoney = canDepositPocketMoney,
            canWithdrawPocketMoney = canWithdrawPocketMoney,
            isKamisMalamJumatToday = isKamisMalamJumatToday,
            isMingguMalamSeninToday = isMingguMalamSeninToday,
            quickWithdrawPresets = quickWithdrawPresets,
            repo = repo,
            onToggleSelect = {
                if (!isRestrictedRole) {
                    onSelectStudentFilter(if (selectedStudentIdFilter == st.id) "ALL" else st.id)
                }
            },
            onSettleDebtOrTopUp = {
                onSelectStudentFilter(st.id)
                onOpenTopUpDialogForStudent(st)
            },
            onOpenWithdraw = { onOpenWithdrawDialogForStudent(st) },
            onOpenTopUp = { onOpenTopUpDialogForStudent(st) },
            onWithdraw = onWithdraw,
            onUnmarkAndRestoreSchedule = onUnmarkAndRestoreSchedule,
            onOpenPolicyForStudent = if (onOpenPolicyForStudent != null) { { onOpenPolicyForStudent(st) } } else null,
            onExportPdf = if (onExportStudentPdf != null) { { onExportStudentPdf(st) } } else null
        )
    }

    if (studentWalletPagination.hasMore) {
        item(key = "${keyPrefix}_load_more_students", contentType = "load_more_footer") {
            LazyLoadMoreFooter(
                shownCount = pagedStudentWalletList.size,
                totalCount = filteredStudentList.size,
                itemLabel = "santri",
                onLoadMore = { studentWalletPagination.loadMore() },
                testTag = "${keyPrefix}_load_more_btn"
            )
        }
    }
}

@Composable
private fun StudentWalletHeaderCard(
    visibleStudentsCount: Int,
    filteredStudentCount: Int,
    isRestrictedRole: Boolean,
    selectedStudentIdFilter: String,
    studentListSearchQuery: String,
    hasExternalHostSearch: Boolean,
    showOnlyPendingDebtStudents: Boolean,
    showOnlyLowBalanceStudents: Boolean,
    pendingDebtStudentCount: Int,
    lowBalanceStudentCount: Int,
    studentGenderFilter: Gender?,
    putraCount: Int,
    putriCount: Int,
    onResetAllFilters: () -> Unit,
    onSelectOnlyPendingDebt: () -> Unit,
    onSelectOnlyLowBalance: () -> Unit,
    onStudentSearchQueryChange: (String) -> Unit,
    onGenderFilterChange: (Gender?) -> Unit
) {
    var isFilterDropdownOpen by remember { mutableStateOf(false) }

    val activeFilterLabel = when {
        showOnlyPendingDebtStudents -> "Hutang ($pendingDebtStudentCount)"
        showOnlyLowBalanceStudents -> "Saldo Tipis ($lowBalanceStudentCount)"
        studentGenderFilter == Gender.PUTRA -> "Putra ($putraCount)"
        studentGenderFilter == Gender.PUTRI -> "Putri ($putriCount)"
        selectedStudentIdFilter != "ALL" && !isRestrictedRole -> "Terpilih"
        else -> "Semua ($visibleStudentsCount)"
    }
    val hasActiveFilter = showOnlyPendingDebtStudents ||
        showOnlyLowBalanceStudents ||
        studentGenderFilter != null ||
        (!isRestrictedRole && selectedStudentIdFilter != "ALL")

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(EmeraldContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("Dompet Santri ($filteredStudentCount)", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = EmeraldPrimary)
                        Text(
                            text = if (pendingDebtStudentCount > 0 && !showOnlyPendingDebtStudents) {
                                "$pendingDebtStudentCount hutang • Tap santri untuk mutasi"
                            } else {
                                "Tap santri untuk lihat mutasi"
                            },
                            fontSize = 10.sp,
                            color = if (pendingDebtStudentCount > 0 && !showOnlyPendingDebtStudents) StatusError else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!isRestrictedRole && visibleStudentsCount > 1) {
                    Box {
                        Surface(
                            onClick = { isFilterDropdownOpen = true },
                            shape = RoundedCornerShape(10.dp),
                            color = if (hasActiveFilter) EmeraldPrimary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                when {
                                    showOnlyPendingDebtStudents -> StatusError
                                    showOnlyLowBalanceStudents -> StatusWarning
                                    hasActiveFilter -> EmeraldPrimary
                                    else -> MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("wallet_filter_dropdown_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FilterList,
                                    contentDescription = "Filter Daftar Santri",
                                    tint = if (showOnlyPendingDebtStudents) StatusError else EmeraldPrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = activeFilterLabel,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (showOnlyPendingDebtStudents) StatusError else EmeraldPrimary,
                                    maxLines = 1
                                )
                                Icon(
                                    imageVector = if (isFilterDropdownOpen) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                                    contentDescription = null,
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = isFilterDropdownOpen,
                            onDismissRequest = { isFilterDropdownOpen = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Semua Santri ($visibleStudentsCount)", fontSize = 12.sp, fontWeight = if (!hasActiveFilter) FontWeight.Bold else FontWeight.Normal) },
                                leadingIcon = { Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                trailingIcon = if (!hasActiveFilter) {
                                    { Icon(Icons.Default.Check, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp)) }
                                } else null,
                                onClick = {
                                    isFilterDropdownOpen = false
                                    onResetAllFilters()
                                },
                                modifier = Modifier.testTag("wallet_filter_all_chip")
                            )
                            DropdownMenuItem(
                                text = { Text("Santri Putra ($putraCount)", fontSize = 12.sp, fontWeight = if (studentGenderFilter == Gender.PUTRA) FontWeight.Bold else FontWeight.Normal) },
                                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp)) },
                                trailingIcon = if (studentGenderFilter == Gender.PUTRA) {
                                    { Icon(Icons.Default.Check, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp)) }
                                } else null,
                                onClick = {
                                    isFilterDropdownOpen = false
                                    onGenderFilterChange(Gender.PUTRA)
                                },
                                modifier = Modifier.testTag("filter_gender_putra_chip")
                            )
                            DropdownMenuItem(
                                text = { Text("Santri Putri ($putriCount)", fontSize = 12.sp, fontWeight = if (studentGenderFilter == Gender.PUTRI) FontWeight.Bold else FontWeight.Normal) },
                                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = GenZPink, modifier = Modifier.size(16.dp)) },
                                trailingIcon = if (studentGenderFilter == Gender.PUTRI) {
                                    { Icon(Icons.Default.Check, contentDescription = null, tint = GenZPink, modifier = Modifier.size(16.dp)) }
                                } else null,
                                onClick = {
                                    isFilterDropdownOpen = false
                                    onGenderFilterChange(Gender.PUTRI)
                                },
                                modifier = Modifier.testTag("filter_gender_putri_chip")
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Hutang / Pending ($pendingDebtStudentCount)", fontSize = 12.sp, color = StatusError, fontWeight = if (showOnlyPendingDebtStudents) FontWeight.Bold else FontWeight.Medium) },
                                leadingIcon = { Icon(Icons.Default.WarningAmber, contentDescription = null, tint = StatusError, modifier = Modifier.size(16.dp)) },
                                trailingIcon = if (showOnlyPendingDebtStudents) {
                                    { Icon(Icons.Default.Check, contentDescription = null, tint = StatusError, modifier = Modifier.size(16.dp)) }
                                } else null,
                                onClick = {
                                    isFilterDropdownOpen = false
                                    onSelectOnlyPendingDebt()
                                },
                                modifier = Modifier.testTag("filter_pending_repayment_students_chip")
                            )
                            DropdownMenuItem(
                                text = { Text("Saldo Tipis ($lowBalanceStudentCount)", fontSize = 12.sp, color = StatusWarning, fontWeight = if (showOnlyLowBalanceStudents) FontWeight.Bold else FontWeight.Medium) },
                                leadingIcon = { Icon(Icons.Default.Savings, contentDescription = null, tint = StatusWarning, modifier = Modifier.size(16.dp)) },
                                trailingIcon = if (showOnlyLowBalanceStudents) {
                                    { Icon(Icons.Default.Check, contentDescription = null, tint = StatusWarning, modifier = Modifier.size(16.dp)) }
                                } else null,
                                onClick = {
                                    isFilterDropdownOpen = false
                                    onSelectOnlyLowBalance()
                                },
                                modifier = Modifier.testTag("filter_low_balance_students_chip")
                            )
                            if (hasActiveFilter) {
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Reset Filter", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary) },
                                    leadingIcon = { Icon(Icons.Default.FilterAltOff, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp)) },
                                    onClick = {
                                        isFilterDropdownOpen = false
                                        onResetAllFilters()
                                    },
                                    modifier = Modifier.testTag("reset_student_wallet_filter_button")
                                )
                            }
                        }
                    }
                }
            }

            if (!isRestrictedRole && visibleStudentsCount > 1 && (!hasExternalHostSearch || studentListSearchQuery.isNotEmpty())) {
                OutlinedTextField(
                    value = studentListSearchQuery,
                    onValueChange = onStudentSearchQueryChange,
                    placeholder = { Text("Cari nama santri", fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    trailingIcon = {
                        if (studentListSearchQuery.isNotEmpty()) {
                            IconButton(onClick = { onStudentSearchQueryChange("") }) {
                                Icon(Icons.Default.Clear, contentDescription = "Hapus", modifier = Modifier.size(15.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("per_student_wallet_search_input")
                )
            }

            if (filteredStudentCount == 0) {
                Text("Santri tidak ditemukan.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 6.dp))
            }
        }
    }
}

@Composable
private fun StudentWalletItemCard(
    st: Student,
    currentUser: UserProfile,
    wallet: PocketMoneyWallet?,
    studentTransactions: List<PocketMoneyTransaction>,
    pendingDebt: Long,
    pendingTxCount: Int,
    spentTodayFree: Long,
    rfidCard: StudentRfidCard?,
    controlPolicy: PocketMoneyControlPolicyConfig,
    studentControlPolicy: PocketMoneyControlPolicyConfig? = null,
    canConfigurePolicy: Boolean = false,
    isRestrictedRole: Boolean,
    isSelected: Boolean,
    isJumatDone: Boolean,
    isSeninDone: Boolean,
    isAutoWeeklyKas: Boolean,
    isMingguan2rbDone: Boolean,
    currentWeekly2rbCycleKey: String,
    canDepositPocketMoney: Boolean,
    canWithdrawPocketMoney: Boolean,
    isKamisMalamJumatToday: Boolean,
    isMingguMalamSeninToday: Boolean,
    quickWithdrawPresets: List<Pair<Long, String>>,
    repo: SimpRepository,
    onToggleSelect: () -> Unit,
    onSettleDebtOrTopUp: () -> Unit,
    onOpenWithdraw: () -> Unit,
    onOpenTopUp: () -> Unit,
    onWithdraw: (String, Long, String, String) -> Unit,
    onUnmarkAndRestoreSchedule: (Student, String) -> Boolean,
    onOpenPolicyForStudent: (() -> Unit)? = null,
    onExportPdf: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var isMoreActionsOpen by remember { mutableStateOf(false) }

    val effectivePolicy = studentControlPolicy ?: controlPolicy
    val stBal = wallet?.currentBalance ?: 0L
    val stTotalIn = wallet?.totalIn ?: 0L
    val stTotalOut = wallet?.totalOut ?: 0L
    val hasPendingDebt = pendingDebt > 0L
    val threshold = rfidCard?.minimumBalanceThreshold ?: 15_000L
    val isLowBalance = stBal in 1..threshold
    val isZeroBalance = stBal <= 0L

    val stGuardrailEval = remember(stBal, pendingDebt, spentTodayFree, effectivePolicy, rfidCard?.dailySpendingLimit) {
        evaluatePocketMoneySpendingGuardrail(
            currentBalance = stBal,
            pendingDebt = pendingDebt,
            spentTodayFree = spentTodayFree,
            requestedAmount = 0L,
            category = PocketMoneySpendingCategory.KONSUMSI_JAJAN,
            config = effectivePolicy,
            customCardDailyLimit = rfidCard?.dailySpendingLimit
        )
    }

    val sendWhatsAppSummaryOrLatest: () -> Unit = {
        val latestTrx = studentTransactions.firstOrNull()
        when {
            latestTrx == null -> {
                PdfReportGenerator.sendPocketMoneySummaryWhatsApp(
                    context = context,
                    student = st,
                    currentBalance = stBal,
                    pendingDebt = pendingDebt,
                    totalIn = stTotalIn,
                    totalOut = stTotalOut
                )
            }
            latestTrx.type == PocketMoneyType.IN -> {
                PdfReportGenerator.sendPocketMoneyDepositWhatsApp(
                    context = context,
                    student = st,
                    amount = latestTrx.amount,
                    newBalance = stBal,
                    payerOrNote = latestTrx.categoryPurpose,
                    dateString = latestTrx.date
                )
            }
            else -> {
                PdfReportGenerator.sendPocketMoneyWithdrawalWhatsApp(
                    context = context,
                    student = st,
                    amount = latestTrx.amount.takeIf { it > 0L } ?: latestTrx.debtAmount,
                    remainingBalance = stBal,
                    purpose = latestTrx.categoryPurpose,
                    dateString = latestTrx.date
                )
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = when {
            hasPendingDebt -> StatusErrorContainer.copy(alpha = 0.2f)
            isSelected -> EmeraldContainer.copy(alpha = 0.22f)
            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f)
        },
        border = androidx.compose.foundation.BorderStroke(
            width = if (hasPendingDebt || isSelected) 1.5.dp else 1.dp,
            color = when {
                hasPendingDebt -> StatusError
                isSelected -> EmeraldPrimary
                isZeroBalance -> StatusError.copy(alpha = 0.45f)
                isLowBalance -> StatusWarning.copy(alpha = 0.55f)
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleSelect)
            .testTag("student_savings_card_${st.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = st.fullName,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = when {
                                hasPendingDebt -> StatusError
                                isZeroBalance -> StatusErrorContainer
                                isLowBalance -> StatusWarningContainer
                                else -> StatusSuccessContainer
                            },
                            modifier = Modifier.testTag(
                                if (hasPendingDebt) "student_debt_badge_${st.id}" else "student_balance_badge_${st.id}"
                            )
                        ) {
                            Text(
                                text = when {
                                    hasPendingDebt -> "Hutang"
                                    isZeroBalance -> "Habis"
                                    isLowBalance -> "Tipis"
                                    else -> "Aman"
                                },
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = when {
                                    hasPendingDebt -> Color.White
                                    isZeroBalance -> StatusError
                                    isLowBalance -> StatusWarning
                                    else -> StatusSuccess
                                },
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "${st.className} • NIS: ${st.nis} • ${if (st.gender == Gender.PUTRA) "Putra" else "Putri"}",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box {
                    IconButton(
                        onClick = { isMoreActionsOpen = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("student_more_actions_${st.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Menu Aksi ${st.fullName}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    DropdownMenu(
                        expanded = isMoreActionsOpen,
                        onDismissRequest = { isMoreActionsOpen = false }
                    ) {
                        if (!isRestrictedRole) {
                            DropdownMenuItem(
                                text = { Text(if (isSelected) "Tutup Filter Mutasi" else "Lihat Detail Mutasi", fontSize = 12.sp) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp)) },
                                onClick = {
                                    isMoreActionsOpen = false
                                    onToggleSelect()
                                }
                            )
                        }
                        if (onExportPdf != null) {
                            DropdownMenuItem(
                                text = { Text("Cetak PDF Uang Saku", fontSize = 12.sp) },
                                leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = CyberOrangePrimary, modifier = Modifier.size(16.dp)) },
                                onClick = {
                                    isMoreActionsOpen = false
                                    onExportPdf()
                                },
                                modifier = Modifier.testTag("export_student_wallet_pdf_${st.id}")
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Kirim Info WA Wali", fontSize = 12.sp) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp)) },
                            onClick = {
                                isMoreActionsOpen = false
                                sendWhatsAppSummaryOrLatest()
                            },
                            modifier = Modifier.testTag("wa_notify_withdraw_${st.id}")
                        )
                        if (canConfigurePolicy && onOpenPolicyForStudent != null) {
                            DropdownMenuItem(
                                text = { Text("Atur Batas Jajan", fontSize = 12.sp) },
                                leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(16.dp)) },
                                onClick = {
                                    isMoreActionsOpen = false
                                    onOpenPolicyForStudent()
                                },
                                modifier = Modifier.testTag("student_policy_btn_${st.id}")
                            )
                        }
                        if (canWithdrawPocketMoney) {
                            HorizontalDivider()
                            if (isKamisMalamJumatToday) {
                                val jumatAmt = effectivePolicy.fridayDeductionAmount
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (isJumatDone) "✓ Batalkan Potongan Jumat (${jumatAmt / 1000}rb)" else "Potongan Jumat (${jumatAmt / 1000}rb)",
                                            fontSize = 12.sp,
                                            color = if (isJumatDone) StatusDeductedGreen else StatusWarning,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (isJumatDone) Icons.Default.CheckBox else Icons.Default.EventRepeat,
                                            contentDescription = null,
                                            tint = if (isJumatDone) StatusDeductedGreen else StatusWarning,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    onClick = {
                                        isMoreActionsOpen = false
                                        if (isJumatDone) {
                                            if (onUnmarkAndRestoreSchedule(st, "Malam Jumat")) {
                                                android.widget.Toast.makeText(context, "↩️ ${st.fullName}: Saldo Jumat dikembalikan", android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        } else {
                                            val res = repo.executeScheduledDeductionWithPolicy(st.id, ScheduledDeductionScheme.JUMAT_15RB, currentUser.name)
                                            if (!res.skippedAsDuplicate) {
                                                if (res.deductedNow > 0L) {
                                                    PdfReportGenerator.sendPocketMoneyWithdrawalWhatsApp(context, st, res.deductedNow, (stBal - res.deductedNow).coerceAtLeast(0L), "Potongan Jumat")
                                                }
                                                android.widget.Toast.makeText(context, "✓ ${st.fullName}: ${res.summaryMessage}", android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("mark_malam_jumat_${st.id}")
                                )
                            }
                            if (isMingguMalamSeninToday) {
                                val seninAmt = effectivePolicy.mondayDeductionAmount
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (isSeninDone) "✓ Batalkan Potongan Senin (${seninAmt / 1000}rb)" else "Potongan Senin (${seninAmt / 1000}rb)",
                                            fontSize = 12.sp,
                                            color = if (isSeninDone) StatusDeductedGreen else StatusWarning,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (isSeninDone) Icons.Default.CheckBox else Icons.Default.EventRepeat,
                                            contentDescription = null,
                                            tint = if (isSeninDone) StatusDeductedGreen else StatusWarning,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    onClick = {
                                        isMoreActionsOpen = false
                                        if (isSeninDone) {
                                            if (onUnmarkAndRestoreSchedule(st, "Malam Senin")) {
                                                android.widget.Toast.makeText(context, "↩️ ${st.fullName}: Saldo Senin dikembalikan", android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        } else {
                                            val res = repo.executeScheduledDeductionWithPolicy(st.id, ScheduledDeductionScheme.SENIN_20RB, currentUser.name)
                                            if (!res.skippedAsDuplicate) {
                                                if (res.deductedNow > 0L) {
                                                    PdfReportGenerator.sendPocketMoneyWithdrawalWhatsApp(context, st, res.deductedNow, (stBal - res.deductedNow).coerceAtLeast(0L), "Potongan Senin")
                                                }
                                                android.widget.Toast.makeText(context, "✓ ${st.fullName}: ${res.summaryMessage}", android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("mark_malam_senin_${st.id}")
                                )
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (isMingguan2rbDone) "✓ Batalkan Kas Mingguan 2rb" else "Kirim Kas Mingguan Rp 2.000",
                                        fontSize = 12.sp,
                                        color = if (isMingguan2rbDone) StatusDeductedGreen else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isMingguan2rbDone) Icons.Default.CheckBox else Icons.Default.EventRepeat,
                                        contentDescription = null,
                                        tint = if (isMingguan2rbDone) StatusDeductedGreen else EmeraldPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                onClick = {
                                    isMoreActionsOpen = false
                                    val nowMarked = repo.toggleWeekly2rbForStudent(st.id, currentUser.name, currentWeekly2rbCycleKey, isManual = true)
                                    val msg = if (nowMarked) "✓ ${st.fullName}: Rp 2.000 dikirim ke Kas Mingguan" else "↩️ ${st.fullName}: Kas Mingguan Rp 2.000 dibatalkan"
                                    android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.testTag("mark_mingguan_2rb_${st.id}")
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (isAutoWeeklyKas) "Mode Kas 2rb: Otomatis (Ubah Manual)" else "Mode Kas 2rb: Manual (Ubah Otomatis)",
                                        fontSize = 11.5.sp,
                                        color = if (isAutoWeeklyKas) DanaBlue else CyberOrangePrimary
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isAutoWeeklyKas) Icons.Default.Bolt else Icons.Default.TouchApp,
                                        contentDescription = null,
                                        tint = if (isAutoWeeklyKas) DanaBlue else CyberOrangePrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                onClick = {
                                    isMoreActionsOpen = false
                                    val nextAuto = !isAutoWeeklyKas
                                    repo.setStudentWeeklyKasAutoEnabled(st.id, nextAuto)
                                    val msg = if (nextAuto) "⚡ ${st.fullName}: Mode Kas Mingguan OTOMATIS" else "✋ ${st.fullName}: Mode Kas Mingguan MANUAL"
                                    android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.testTag("weekly_kas_mode_toggle_${st.id}")
                            )
                            HorizontalDivider()
                            quickWithdrawPresets.take(4).forEach { (amt, label) ->
                                val quickGuardrail = evaluatePocketMoneySpendingGuardrail(
                                    currentBalance = stBal,
                                    pendingDebt = pendingDebt,
                                    spentTodayFree = spentTodayFree,
                                    requestedAmount = amt,
                                    category = PocketMoneySpendingCategory.KONSUMSI_JAJAN,
                                    config = effectivePolicy,
                                    customCardDailyLimit = rfidCard?.dailySpendingLimit
                                )
                                val canQuickWithdraw = stBal >= amt && quickGuardrail.isAllowed
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Ambil Cepat -Rp $label",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (canQuickWithdraw) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Payments,
                                            contentDescription = null,
                                            tint = if (canQuickWithdraw) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    onClick = {
                                        isMoreActionsOpen = false
                                        if (canQuickWithdraw) {
                                            val quickPurpose = "[Konsumsi] Kebutuhan Harian"
                                            onWithdraw(st.id, amt, quickPurpose, currentUser.name)
                                            PdfReportGenerator.sendPocketMoneyWithdrawalWhatsApp(context, st, amt, (stBal - amt).coerceAtLeast(0L), quickPurpose)
                                            android.widget.Toast.makeText(
                                                context,
                                                "💵 ${st.fullName}: Pengambilan ${SimpRepository.formatRupiah(amt)} berhasil & WA dibuka!",
                                                android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                        } else {
                                            val blockMsg = quickGuardrail.blockReason
                                                ?: "Saldo ${st.fullName} (${SimpRepository.formatRupiah(stBal)}) tidak cukup untuk ambil Rp $label"
                                            android.widget.Toast.makeText(context, blockMsg, android.widget.Toast.LENGTH_LONG).show()
                                        }
                                    },
                                    modifier = Modifier.testTag("quick_withdraw_${st.id}_$amt")
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = SimpRepository.formatRupiah(stBal),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                        color = if (stBal > 0L) EmeraldPrimary else StatusError
                    )
                    Text(
                        text = "${SimpRepository.formatRupiah(stGuardrailEval.effectiveDailyLimit)}/hr • ${SimpRepository.formatRupiah(effectivePolicy.weeklySpendingLimit)}/mgg",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (hasPendingDebt) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Hutang: -${SimpRepository.formatRupiah(pendingDebt)} ($pendingTxCount)",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = StatusError
                            )
                            if (canDepositPocketMoney) {
                                Surface(
                                    onClick = onSettleDebtOrTopUp,
                                    shape = RoundedCornerShape(5.dp),
                                    color = EmeraldContainer,
                                    border = androidx.compose.foundation.BorderStroke(0.8.dp, EmeraldPrimary),
                                    modifier = Modifier.testTag("settle_student_debt_button_${st.id}")
                                ) {
                                    Text("Lunasi", fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, color = EmeraldPrimary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("+${SimpRepository.formatRupiah(stTotalIn)}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = StatusSuccess)
                    Text("-${SimpRepository.formatRupiah(stTotalOut)}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = StatusError)
                }
            }

            if (canWithdrawPocketMoney || canDepositPocketMoney) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canWithdrawPocketMoney) {
                        Button(
                            onClick = onOpenWithdraw,
                            colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("withdraw_student_wallet_${st.id}")
                        ) {
                            Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Tarik", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }

                    if (canDepositPocketMoney) {
                        OutlinedButton(
                            onClick = onOpenTopUp,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldPrimary),
                            border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("topup_student_wallet_${st.id}")
                        ) {
                            Icon(Icons.Default.AddCard, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (currentUser.role == UserRole.GUARDIAN) "Setor (DANA/BRI)" else "Top Up",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
