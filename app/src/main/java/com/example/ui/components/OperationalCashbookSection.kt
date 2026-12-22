package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.SimpRepository
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OperationalCashbookSection(
    currentUser: UserProfile,
    invoices: List<Invoice>,
    operationalExpenses: List<OperationalExpense>,
    onAddExpense: (OperationalExpense) -> Unit,
    onDeleteExpense: (String) -> Unit,
    pocketMoneyTransactions: List<PocketMoneyTransaction> = emptyList(),
    students: List<Student> = emptyList(),
    initialCashSubMenu: Int = 0,
    onConsumeInitialCashSubMenu: () -> Unit = {},
    onOpenWeekly2rbMenu: () -> Unit = {},
    externalSearchQuery: String = "",
    selectedMonitoringCategory: FinanceMonitoringCategory = FinanceMonitoringCategory.ALL,
    headerContent: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var cashSubMenu by remember { mutableIntStateOf(initialCashSubMenu.coerceIn(0, 1)) }
    LaunchedEffect(initialCashSubMenu) {
        if (initialCashSubMenu == 1) {
            cashSubMenu = 1
            onConsumeInitialCashSubMenu()
        }
    }
    LaunchedEffect(selectedMonitoringCategory) {
        when (selectedMonitoringCategory) {
            FinanceMonitoringCategory.POTONGAN_RUTIN -> cashSubMenu = 1
            FinanceMonitoringCategory.PEMASUKAN_LAINNYA -> cashSubMenu = 0
            else -> Unit
        }
    }

    var selectedCategoryFilter by remember { mutableStateOf("Semua") }
    var showAddDialog by remember { mutableStateOf(false) }

    // Ringkasan Penampungan Dana Potongan Rp 2.000 Setiap Minggu Malam Senin ke Menu Kas
    val weekly2rbPoolSummary = remember(pocketMoneyTransactions, operationalExpenses) {
        calculateWeekly2rbPoolSummary(
            transactions = pocketMoneyTransactions,
            expenses = operationalExpenses
        )
    }

    // Summary calculations (termasuk pembayaran penuh LUNAS maupun cicilan SEBAGIAN)
    val totalSyahriyahIncome = remember(invoices) {
        invoices.sumOf {
            if (it.status == InvoiceStatus.LUNAS) {
                it.paidAmount.takeIf { p -> p > 0L } ?: it.amount
            } else {
                it.paidAmount.coerceAtLeast(0L)
            }
        }
    }
    val totalOperationalExpense = remember(operationalExpenses) {
        operationalExpenses.sumOf { it.amount }
    }
    val generalOperationalExpense = remember(operationalExpenses) {
        operationalExpenses
            .filter { it.fundSource != OperationalExpense.FUND_SOURCE_WEEKLY_2RB_MALAM_SENIN }
            .sumOf { it.amount }
    }
    val netSurplus = totalSyahriyahIncome - generalOperationalExpense

    val categories = remember { listOf("Semua") + ExpenseCategory.santriCategories.map { it.label } }

    val filteredExpenses = remember(operationalExpenses, selectedCategoryFilter, externalSearchQuery) {
        val byCategory = if (selectedCategoryFilter == "Semua") {
            operationalExpenses
        } else {
            operationalExpenses.filter { it.category.label.equals(selectedCategoryFilter, ignoreCase = true) }
        }
        val extQ = externalSearchQuery.trim()
        if (extQ.isEmpty()) {
            byCategory
        } else {
            byCategory.filter { exp ->
                exp.title.contains(extQ, ignoreCase = true) ||
                    exp.recordedBy.contains(extQ, ignoreCase = true) ||
                    exp.notes.contains(extQ, ignoreCase = true) ||
                    exp.category.label.contains(extQ, ignoreCase = true) ||
                    exp.receiptReference.contains(extQ, ignoreCase = true)
            }
        }
    }

    val filteredPoolExpenses = remember(weekly2rbPoolSummary.poolExpenses, externalSearchQuery) {
        val extQ = externalSearchQuery.trim()
        if (extQ.isEmpty()) {
            weekly2rbPoolSummary.poolExpenses
        } else {
            weekly2rbPoolSummary.poolExpenses.filter { exp ->
                exp.title.contains(extQ, ignoreCase = true) ||
                    exp.recordedBy.contains(extQ, ignoreCase = true) ||
                    exp.notes.contains(extQ, ignoreCase = true) ||
                    exp.category.label.contains(extQ, ignoreCase = true)
            }
        }
    }

    val studentById = remember(students) { students.associateBy { it.id } }

    val filteredPoolTransactions = remember(weekly2rbPoolSummary.poolTransactions, externalSearchQuery, studentById) {
        val extQ = externalSearchQuery.trim()
        if (extQ.isEmpty()) {
            weekly2rbPoolSummary.poolTransactions
        } else {
            weekly2rbPoolSummary.poolTransactions.filter { tx ->
                val st = studentById[tx.studentId]
                tx.studentName.contains(extQ, ignoreCase = true) ||
                    tx.referenceNo.contains(extQ, ignoreCase = true) ||
                    tx.notes.contains(extQ, ignoreCase = true) ||
                    (st?.nis?.contains(extQ, ignoreCase = true) == true) ||
                    (st?.className?.contains(extQ, ignoreCase = true) == true)
            }
        }
    }

    // Dialog state
    var inputTitle by remember { mutableStateOf("") }
    var inputAmount by remember { mutableStateOf("") }
    var inputCategory by remember { mutableStateOf(ExpenseCategory.DAPUR_SANTRI) }
    var inputNotes by remember { mutableStateOf("") }
    var inputFundSource by remember { mutableStateOf(OperationalExpense.FUND_SOURCE_GENERAL) }

    val cashbookGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val expensesPagination = rememberLazyPaginationState(
        totalCount = filteredExpenses.size,
        initialPageSize = 20,
        pageStep = 20,
        resetKey = Triple(cashSubMenu, selectedCategoryFilter, externalSearchQuery.trim())
    )
    val poolTxPagination = rememberLazyPaginationState(
        totalCount = filteredPoolTransactions.size,
        initialPageSize = 25,
        pageStep = 25,
        resetKey = Pair(cashSubMenu, externalSearchQuery.trim())
    )
    val pagedExpenses = remember(filteredExpenses, expensesPagination.visibleCount) {
        if (filteredExpenses.size <= expensesPagination.visibleCount) filteredExpenses
        else filteredExpenses.subList(0, expensesPagination.visibleCount)
    }
    val pagedPoolTransactions = remember(filteredPoolTransactions, poolTxPagination.visibleCount) {
        if (filteredPoolTransactions.size <= poolTxPagination.visibleCount) filteredPoolTransactions
        else filteredPoolTransactions.subList(0, poolTxPagination.visibleCount)
    }
    LazyGridLoadMoreTrigger(
        gridState = cashbookGridState,
        hasMore = if (cashSubMenu == 0) expensesPagination.hasMore else poolTxPagination.hasMore,
        onLoadMore = {
            if (cashSubMenu == 0) expensesPagination.loadMore() else poolTxPagination.loadMore()
        }
    )

    Box(modifier = modifier.fillMaxSize()) {
        LazyVerticalGrid(
            state = cashbookGridState,
            columns = GridCells.Adaptive(minSize = 310.dp),
            modifier = Modifier
                .fillMaxSize()
                .testTag("operational_cashbook_grid"),
            contentPadding = PaddingValues(bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                headerContent()
            }

            // SUB-MENU SWITCHER DI DALAM MENU KAS:
            // 0 = Kas Operasional | 1 = Kas Dana 2rb Malam Senin
            item(span = { GridItemSpan(maxLineSpan) }) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = cashSubMenu == 0,
                        onClick = { cashSubMenu = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("cash_submenu_operational_btn")
                    ) {
                        Text(
                            text = "Kas Operasional",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    SegmentedButton(
                        selected = cashSubMenu == 1,
                        onClick = { cashSubMenu = 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("cash_submenu_2rb_malam_senin_btn")
                    ) {
                        Text(
                            text = "Kas 2rb (${SimpRepository.formatRupiah(weekly2rbPoolSummary.remainingBalance)})",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (cashSubMenu == 0) {
                // ==========================================================
                // TAB 0: KAS OPERASIONAL DAPUR & PESANTREN
                // ==========================================================
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = SlateCardSurface,
                        border = BorderStroke(1.dp, BorderDark),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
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
                                        imageVector = Icons.Default.AccountBalance,
                                        contentDescription = null,
                                        tint = GoldAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = "Kas Operasional",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextWhitePrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Pemasukan & Pengeluaran",
                                            fontSize = 10.sp,
                                            color = TextBlueGrey,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = GoldAccent.copy(alpha = 0.15f),
                                    border = BorderStroke(1.dp, GoldAccent)
                                ) {
                                    Text(
                                        text = "Bulan Berjalan",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = GoldAccent,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = DeepNavyBackground,
                                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.ArrowDownward, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Penerimaan SPP", fontSize = 10.sp, color = TextBlueGrey, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = SimpRepository.formatRupiah(totalSyahriyahIncome),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = EmeraldPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text("Lunas Terbayar", fontSize = 9.sp, color = TextBlueGrey)
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = DeepNavyBackground,
                                    border = BorderStroke(1.dp, StatusError.copy(alpha = 0.5f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.ArrowUpward, contentDescription = null, tint = StatusError, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Pengeluaran Kas", fontSize = 10.sp, color = TextBlueGrey, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = SimpRepository.formatRupiah(totalOperationalExpense),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = StatusError,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text("${operationalExpenses.size} Transaksi", fontSize = 9.sp, color = TextBlueGrey)
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (netSurplus >= 0) EmeraldPrimary.copy(alpha = 0.12f) else StatusError.copy(alpha = 0.12f),
                                border = BorderStroke(
                                    1.dp,
                                    if (netSurplus >= 0) EmeraldPrimary.copy(alpha = 0.4f) else StatusError.copy(alpha = 0.4f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (netSurplus >= 0) "Surplus Bersih:" else "Defisit:",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextWhitePrimary
                                    )
                                    Text(
                                        text = SimpRepository.formatRupiah(netSurplus),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (netSurplus >= 0) EmeraldPrimary else StatusError
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Banner cepat Penampungan Dana 2rb Malam Senin
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = GoldAccent.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { cashSubMenu = 1 }
                                    .testTag("jump_to_kas_2rb_pool_btn")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Kas 2rb Malam Senin",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = GoldAccent
                                        )
                                        Text(
                                            text = "Saldo: ${SimpRepository.formatRupiah(weekly2rbPoolSummary.remainingBalance)} (${weekly2rbPoolSummary.totalTransactionsCount})",
                                            fontSize = 10.sp,
                                            color = TextWhitePrimary
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "Buka",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = GoldAccent
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                            contentDescription = "Buka Menu Kas 2rb Malam Senin",
                                            tint = GoldAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. Bar Filter Kategori Pengeluaran & Tombol Tambah
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SlateCardSurface,
                        border = BorderStroke(1.dp, BorderDark),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "PENGELUARAN",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = GoldAccent,
                                        letterSpacing = 0.6.sp
                                    )
                                    Text(
                                        text = "${filteredExpenses.size} transaksi",
                                        fontSize = 10.sp,
                                        color = TextBlueGrey
                                    )
                                }

                                if (currentUser.role.canManageFinance) {
                                    Button(
                                        onClick = {
                                            inputTitle = ""
                                            inputAmount = ""
                                            inputCategory = ExpenseCategory.DAPUR_SANTRI
                                            inputNotes = ""
                                            inputFundSource = OperationalExpense.FUND_SOURCE_GENERAL
                                            showAddDialog = true
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = CyberOrangePrimary),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("add_operational_expense_btn")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Catat Pengeluaran", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(categories) { catLabel ->
                                    val isSelected = selectedCategoryFilter == catLabel
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isSelected) CyberOrangePrimary.copy(alpha = 0.2f) else DeepNavyBackground,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSelected) CyberOrangePrimary else BorderDark
                                        ),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { selectedCategoryFilter = catLabel }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = catLabel,
                                            fontSize = 11.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) CyberOrangePrimary else TextWhitePrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Daftar Transaksi Pengeluaran Operasional
                if (filteredExpenses.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = SlateCardSurface,
                            border = BorderStroke(1.dp, BorderDark),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Belum ada transaksi.",
                                    fontSize = 12.sp,
                                    color = TextBlueGrey
                                )
                            }
                        }
                    }
                } else {
                    items(
                        items = pagedExpenses,
                        key = { it.id },
                        contentType = { "operational_expense_card" }
                    ) { expense ->
                        OperationalExpenseCard(
                            expense = expense,
                            canManageFinance = currentUser.role.canManageFinance,
                            onDelete = {
                                onDeleteExpense(expense.id)
                                Toast.makeText(context, "Catatan pengeluaran dihapus", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                    if (expensesPagination.hasMore) {
                        item(
                            key = "cashbook_expenses_load_more",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = { "load_more_footer" }
                        ) {
                            LazyLoadMoreFooter(
                                shownCount = pagedExpenses.size,
                                totalCount = filteredExpenses.size,
                                itemLabel = "pengeluaran",
                                onLoadMore = { expensesPagination.loadMore() },
                                testTag = "cashbook_expenses_load_more_footer"
                            )
                        }
                    }
                }
            } else {
                // ==========================================================
                // TAB 1: MENU KHUSUS PENAMPUNGAN DANA RP 2.000 MALAM SENIN
                // ==========================================================
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = SlateCardSurface,
                        border = BorderStroke(1.2.dp, GoldAccent.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("kas_2rb_malam_senin_panel")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(GoldAccent.copy(alpha = 0.18f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Savings,
                                            contentDescription = null,
                                            tint = GoldAccent,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "Kas 2rb Malam Senin",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = GoldAccent
                                        )
                                        Text(
                                            text = "Dana masuk & penyaluran",
                                            fontSize = 10.5.sp,
                                            color = TextBlueGrey
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = DeepNavyBackground,
                                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text("Dana Masuk (2rb/Mgg)", fontSize = 9.5.sp, color = TextBlueGrey)
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = SimpRepository.formatRupiah(weekly2rbPoolSummary.totalCollected),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = EmeraldPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text("${weekly2rbPoolSummary.totalTransactionsCount} potongan santri", fontSize = 9.sp, color = TextBlueGrey)
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = DeepNavyBackground,
                                    border = BorderStroke(1.dp, StatusError.copy(alpha = 0.5f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text("Dana Disalurkan", fontSize = 9.5.sp, color = TextBlueGrey)
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = SimpRepository.formatRupiah(weekly2rbPoolSummary.totalDisbursed),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = StatusError,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text("${weekly2rbPoolSummary.poolExpenses.size} penyaluran", fontSize = 9.sp, color = TextBlueGrey)
                                    }
                                }
                            }

                            // Saldo Tertampung Saat Ini
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = EmeraldPrimary.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, GoldAccent),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Saldo Tersedia:",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextWhitePrimary
                                    )
                                    Text(
                                        text = SimpRepository.formatRupiah(weekly2rbPoolSummary.remainingBalance),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Black,
                                        color = GoldAccent,
                                        modifier = Modifier.testTag("kas_2rb_remaining_balance_text")
                                    )
                                }
                            }

                            // Tombol Aksi Kas 2rb Malam Senin
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (currentUser.role.canManageFinance) {
                                    Button(
                                        onClick = {
                                            inputTitle = ""
                                            inputAmount = ""
                                            inputCategory = ExpenseCategory.DAPUR_SANTRI
                                            inputNotes = ""
                                            inputFundSource = OperationalExpense.FUND_SOURCE_WEEKLY_2RB_MALAM_SENIN
                                            showAddDialog = true
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = Color.Black),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("add_kas_2rb_expense_btn")
                                    ) {
                                        Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Salurkan", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                                    }
                                }
                                OutlinedButton(
                                    onClick = onOpenWeekly2rbMenu,
                                    border = BorderStroke(1.dp, EmeraldPrimary),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("open_weekly_2rb_from_kas_btn")
                                ) {
                                    Icon(Icons.Default.EventRepeat, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Potong 2rb", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary, maxLines = 1)
                                }
                            }
                        }
                    }
                }

                // Rekap Per Siklus Minggu Malam Senin
                if (weekly2rbPoolSummary.cycleBreakdowns.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = SlateCardSurface,
                            border = BorderStroke(1.dp, BorderDark),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "REKAP SIKLUS",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = GoldAccent
                                )
                                weekly2rbPoolSummary.cycleBreakdowns.forEach { cycle ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = DeepNavyBackground,
                                        border = BorderStroke(1.dp, BorderDark),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(cycle.label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextWhitePrimary)
                                                Text("${cycle.santriCount} santri", fontSize = 10.sp, color = TextBlueGrey)
                                            }
                                            Text(
                                                text = "+${SimpRepository.formatRupiah(cycle.totalAmount)}",
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = EmeraldPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Riwayat Penyaluran / Pengeluaran dari Kas 2rb Malam Senin
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        text = "PENYALURAN (${filteredPoolExpenses.size})",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = CyberOrangePrimary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                if (filteredPoolExpenses.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SlateCardSurface,
                            border = BorderStroke(1.dp, BorderDark),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 18.dp, horizontal = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Belum ada penyaluran.",
                                    fontSize = 11.5.sp,
                                    color = TextBlueGrey
                                )
                            }
                        }
                    }
                } else {
                    items(filteredPoolExpenses, key = { "pool_exp_${it.id}" }) { expense ->
                        OperationalExpenseCard(
                            expense = expense,
                            canManageFinance = currentUser.role.canManageFinance,
                            onDelete = {
                                onDeleteExpense(expense.id)
                                Toast.makeText(context, "Catatan penyaluran Kas 2rb dihapus", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                }

                // Rincian Pemasukan Potongan Rp 2.000 Santri ke Kas
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        text = "DANA MASUK (${filteredPoolTransactions.size})",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = EmeraldPrimary,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }

                if (filteredPoolTransactions.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SlateCardSurface,
                            border = BorderStroke(1.dp, BorderDark),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 22.dp, horizontal = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Belum ada dana masuk.",
                                    fontSize = 11.5.sp,
                                    color = TextBlueGrey
                                )
                            }
                        }
                    }
                } else {
                    items(
                        items = pagedPoolTransactions,
                        key = { "pool_in_${it.id}" },
                        contentType = { "pool_in_tx_card" }
                    ) { tx ->
                        val st = studentById[tx.studentId]
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SlateCardSurface,
                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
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
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(EmeraldPrimary.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ArrowDownward,
                                            contentDescription = null,
                                            tint = EmeraldPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = tx.studentName,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextWhitePrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${st?.className ?: "Santri"} • ${tx.date}",
                                            fontSize = 10.sp,
                                            color = TextBlueGrey,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Ref: ${tx.referenceNo}",
                                            fontSize = 9.5.sp,
                                            color = TextBlueGrey.copy(alpha = 0.85f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "+${SimpRepository.formatRupiah(tx.amount)}",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = EmeraldPrimary
                                )
                            }
                        }
                    }
                    if (poolTxPagination.hasMore) {
                        item(
                            key = "cashbook_pool_tx_load_more",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = { "load_more_footer" }
                        ) {
                            LazyLoadMoreFooter(
                                shownCount = pagedPoolTransactions.size,
                                totalCount = filteredPoolTransactions.size,
                                itemLabel = "mutasi masuk",
                                onLoadMore = { poolTxPagination.loadMore() },
                                testTag = "cashbook_pool_tx_load_more_footer"
                            )
                        }
                    }
                }
            }
        }
    }

    // Modal Catat Pengeluaran Operasional / Penyaluran Kas 2rb Malam Senin
    if (showAddDialog) {
        var categoryDropdownExpanded by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = {
                Text(
                    text = if (inputFundSource == OperationalExpense.FUND_SOURCE_WEEKLY_2RB_MALAM_SENIN) {
                        "Salurkan Kas 2rb (Keperluan Santri)"
                    } else {
                        "Pengeluaran Kas (Keperluan Santri)"
                    },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("SUMBER DANA KAS:", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = GoldAccent)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val isGeneral = inputFundSource == OperationalExpense.FUND_SOURCE_GENERAL
                        FilterChip(
                            selected = isGeneral,
                            onClick = { inputFundSource = OperationalExpense.FUND_SOURCE_GENERAL },
                            label = { Text("Kas Umum", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = !isGeneral,
                            onClick = { inputFundSource = OperationalExpense.FUND_SOURCE_WEEKLY_2RB_MALAM_SENIN },
                            label = { Text("Kas 2rb Malam Senin", fontSize = 10.5.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.weight(1.25f)
                        )
                    }

                    // Kategori (Khusus Keperluan Santri)
                    Text("POS KEPERLUAN SANTRI:", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = GoldAccent)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = DeepNavyBackground,
                        border = BorderStroke(1.dp, BorderDark),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { categoryDropdownExpanded = true }
                            .padding(10.dp)
                            .testTag("expense_category_selector")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(inputCategory.label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = CyberOrangePrimary)
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = TextBlueGrey)
                        }
                    }

                    DropdownMenu(
                        expanded = categoryDropdownExpanded,
                        onDismissRequest = { categoryDropdownExpanded = false }
                    ) {
                        ExpenseCategory.santriCategories.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat.label, fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                                onClick = {
                                    inputCategory = cat
                                    categoryDropdownExpanded = false
                                }
                            )
                        }
                    }

                    // Judul Pengeluaran
                    OutlinedTextField(
                        value = inputTitle,
                        onValueChange = { inputTitle = it },
                        label = { Text("Keperluan Santri / Penyaluran", fontSize = 11.sp) },
                        placeholder = { Text("misal: Belanja Lauk Dapur / Obat UKS Santri") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmeraldPrimary,
                            unfocusedBorderColor = BorderDark,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_expense_title")
                    )

                    // Nominal
                    OutlinedTextField(
                        value = inputAmount,
                        onValueChange = { inputAmount = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Nominal Pengeluaran (Rp)", fontSize = 11.sp) },
                        placeholder = { Text("contoh: 50000") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmeraldPrimary,
                            unfocusedBorderColor = BorderDark,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_expense_amount")
                    )

                    // Keterangan / Nomor Nota
                    OutlinedTextField(
                        value = inputNotes,
                        onValueChange = { inputNotes = it },
                        label = { Text("Keterangan / Nomor Nota", fontSize = 11.sp) },
                        placeholder = { Text("Nomor kuitansi supplier / catatan...") },
                        maxLines = 2,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmeraldPrimary,
                            unfocusedBorderColor = BorderDark,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_expense_notes")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = inputAmount.toLongOrNull() ?: 0L
                        if (inputTitle.isNotBlank() && amt > 0L) {
                            val todayStr = SimpRepository.currentDateFormatted()
                            val safeCategory = if (inputCategory.isSantriNeed) inputCategory else ExpenseCategory.DAPUR_SANTRI
                            val expense = OperationalExpense(
                                id = "ope_${System.currentTimeMillis()}",
                                title = inputTitle.trim(),
                                category = safeCategory,
                                amount = amt,
                                date = todayStr,
                                recordedBy = currentUser.name.ifBlank { "Bendahara" },
                                notes = inputNotes.trim(),
                                receiptReference = if (inputFundSource == OperationalExpense.FUND_SOURCE_WEEKLY_2RB_MALAM_SENIN) {
                                    "KWT-2RB-${System.currentTimeMillis() % 100000}"
                                } else {
                                    "KWT-OPS-${System.currentTimeMillis() % 100000}"
                                },
                                fundSource = inputFundSource
                            )
                            onAddExpense(expense)
                            showAddDialog = false
                            Toast.makeText(context, "Pengeluaran ${SimpRepository.formatRupiah(amt)} berhasil dicatat", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Masukkan judul dan nominal pengeluaran yang sah", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberOrangePrimary),
                    modifier = Modifier.testTag("submit_operational_expense_btn")
                ) {
                    Text("Simpan", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Batal", color = TextBlueGrey)
                }
            },
            containerColor = SlateCardSurface
        )
    }
}

@Composable
private fun OperationalExpenseCard(
    expense: OperationalExpense,
    canManageFinance: Boolean,
    onDelete: () -> Unit
) {
    val (catIcon, catColor) = when (expense.category) {
        ExpenseCategory.DAPUR_SANTRI -> Icons.Default.Restaurant to Color(0xFFF97316)
        ExpenseCategory.KESEHATAN_SANTRI -> Icons.Default.MedicalServices to Color(0xFFEF4444)
        ExpenseCategory.PENDIDIKAN_SANTRI -> Icons.AutoMirrored.Filled.MenuBook to Color(0xFF3B82F6)
        ExpenseCategory.KEBERSIHAN_ASRAMA_SANTRI -> Icons.Default.CleanHands to Color(0xFF10B981)
        ExpenseCategory.KEGIATAN_SANTRI -> Icons.Default.Groups to Color(0xFF8B5CF6)
        ExpenseCategory.KEPERLUAN_SANTRI_LAIN -> Icons.Default.VolunteerActivism to Color(0xFFF59E0B)
        ExpenseCategory.LISTRIK_AIR -> Icons.Default.Bolt to Color(0xFFEAB308)
        ExpenseCategory.PEMELIHARAAN -> Icons.Default.Build to Color(0xFF3B82F6)
        ExpenseCategory.BISYARAH_ASATIDZ -> Icons.Default.Payments to Color(0xFFFB923C)
        ExpenseCategory.OPERASIONAL_LAIN -> Icons.Default.MoreHoriz to Color(0xFFA855F7)
    }
    val isFromKas2rb = expense.fundSource == OperationalExpense.FUND_SOURCE_WEEKLY_2RB_MALAM_SENIN

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SlateCardSurface,
        border = BorderStroke(1.dp, if (isFromKas2rb) GoldAccent.copy(alpha = 0.65f) else BorderDark),
        modifier = Modifier.fillMaxWidth()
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
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(catColor.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(catIcon, contentDescription = null, tint = catColor, modifier = Modifier.size(20.dp))
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = expense.title,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextWhitePrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${expense.category.label} • ${expense.date}",
                        fontSize = 10.sp,
                        color = TextBlueGrey,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isFromKas2rb) {
                        Text(
                            text = "Kas 2rb Malam Senin",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = GoldAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (expense.notes.isNotBlank()) {
                        Text(
                            text = expense.notes,
                            fontSize = 9.5.sp,
                            color = TextBlueGrey.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "-${SimpRepository.formatRupiah(expense.amount)}",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = StatusError,
                        maxLines = 1
                    )
                    Text(
                        text = expense.recordedBy.substringBefore("(").trim(),
                        fontSize = 9.sp,
                        color = TextBlueGrey,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (canManageFinance) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = "Hapus",
                            tint = StatusError.copy(alpha = 0.85f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
