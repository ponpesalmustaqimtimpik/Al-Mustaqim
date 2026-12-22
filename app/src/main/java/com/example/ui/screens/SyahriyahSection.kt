package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.SimpRepository
import com.example.ui.components.BriOfficialPaymentBanner
import com.example.ui.components.LazyGridLoadMoreTrigger
import com.example.ui.components.LazyLoadMoreFooter
import com.example.ui.components.UnifiedTariffAndBatchBillingContent
import com.example.ui.components.rememberLazyPaginationState
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyahriyahSection(
    currentUser: UserProfile,
    students: List<Student>,
    invoices: List<Invoice>,
    receipts: List<Receipt>,
    pocketMoneyTransactions: List<PocketMoneyTransaction>,
    monthlyFeeConfig: MonthlyFeeConfig,
    studentBalanceMap: Map<String, Long>,
    onOpenCreateInvoice: (Boolean) -> Unit,
    onOpenManualTransferDialog: (Boolean) -> Unit,
    onOpenMonthlyFeeConfigDialog: (Boolean) -> Unit,
    onOpenTariffAdminScreen: () -> Unit,
    onSaveMonthlyFeeConfig: (MonthlyFeeConfig) -> Unit = {},
    onSubmitManualTransfer: (ManualTransferReceiptRequest) -> Unit,
    onAutoDebitInvoiceFromSavings: (String) -> Unit,
    onAutoDebitAllEligible: () -> Unit,
    onShowBulkWhatsAppDialog: () -> Unit,
    onStartPayment: (Invoice) -> Unit,
    onShowPaymentQr: (Student) -> Unit,
    onSendReminderNotification: (Invoice) -> Unit,
    onUploadProofClick: (Invoice) -> Unit,
    onViewReceipt: (Receipt) -> Unit,
    onAddNewStudentClick: () -> Unit = {},
    externalStatusFilter: String? = null,
    externalSearchQuery: String = "",
    headerContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    // State Filter & Navigasi
    var genderFilter by remember { mutableStateOf<Gender?>(null) } // null: semua santri putra & putri
    var statusFilter by remember { mutableStateOf("Belum Lunas") } // "Belum Lunas", "Lunas", "Mendekati Tempo", or ""
    LaunchedEffect(externalStatusFilter) {
        if (!externalStatusFilter.isNullOrBlank()) {
            statusFilter = if (externalStatusFilter == "Semua") "" else externalStatusFilter
        }
    }
    var selectedStudentId by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var viewMode by remember { mutableStateOf("TAGIHAN") } // "TAGIHAN", "STATUS_SANTRI", or "TARIF_BRI"
    var studentDropdownExpanded by remember { mutableStateOf(false) }

    // Role-based visibility
    val canManage = currentUser.role.canManageFinance

    // Filter santri berdasarkan gender & search
    val baseAccessibleStudents = remember(currentUser, students) {
        if (currentUser.role == UserRole.GUARDIAN || currentUser.role == UserRole.STUDENT) {
            val linkedStudent = students.find { currentUser.linkedStudentId != null && it.id == currentUser.linkedStudentId }
                ?: students.find { it.id == currentUser.id }
                ?: students.find { currentUser.phone.isNotBlank() && it.guardianPhone == currentUser.phone }
            if (linkedStudent != null) {
                students.filter { it.id == linkedStudent.id }
            } else {
                emptyList()
            }
        } else {
            students
        }
    }

    val genderFilteredStudents = remember(baseAccessibleStudents, genderFilter) {
        if (genderFilter == null) baseAccessibleStudents
        else baseAccessibleStudents.filter { it.gender == genderFilter }
    }

    val selectedStudent = remember(students, selectedStudentId) {
        students.find { it.id == selectedStudentId }
    }

    // Role-based invoices base
    val baseInvoices = remember(currentUser, invoices, genderFilteredStudents) {
        val accessibleStudentIds = genderFilteredStudents.map { it.id }.toSet()
        if (currentUser.role == UserRole.GUARDIAN || currentUser.role == UserRole.STUDENT) {
            val linkedStudent = students.find { currentUser.linkedStudentId != null && it.id == currentUser.linkedStudentId }
                ?: students.find { it.id == currentUser.id }
                ?: students.find { currentUser.phone.isNotBlank() && it.guardianPhone == currentUser.phone }
            if (linkedStudent != null) {
                invoices.filter { it.studentId == linkedStudent.id }
            } else {
                emptyList()
            }
        } else {
            invoices.filter { it.studentId in accessibleStudentIds }
        }
    }

    // KPI Metrics Syahriyah
    val totalTagihanCount = baseInvoices.size
    val totalTagihanNominal = remember(baseInvoices) { baseInvoices.sumOf { it.amount } }
    val paidInvoices = remember(baseInvoices) { baseInvoices.filter { it.status == InvoiceStatus.LUNAS } }
    val totalPaidCount = paidInvoices.size
    val totalPaidNominal = remember(paidInvoices) { paidInvoices.sumOf { it.amount } }
    val unpaidInvoices = remember(baseInvoices) { baseInvoices.filter { it.status != InvoiceStatus.LUNAS } }
    val totalUnpaidCount = unpaidInvoices.size
    val totalUnpaidNominal = remember(unpaidInvoices) { unpaidInvoices.sumOf { it.remainingBalance } }
    val approachingInvoices = remember(baseInvoices) { baseInvoices.filter { it.isApproachingDueDate } }
    val percentPaid = if (totalTagihanNominal > 0L) {
        ((totalPaidNominal.toDouble() / totalTagihanNominal) * 100).toInt()
    } else 0

    // Filtered invoices according to status, selected student, and search query
    val filteredInvoices = remember(
        baseInvoices,
        statusFilter,
        selectedStudentId,
        searchQuery,
        externalSearchQuery
    ) {
        var list = baseInvoices
        if (!selectedStudentId.isNullOrBlank()) {
            list = list.filter { it.studentId == selectedStudentId }
        }
        if (searchQuery.isNotBlank()) {
            val q = searchQuery.trim().lowercase()
            list = list.filter {
                it.studentName.lowercase().contains(q) ||
                    it.title.lowercase().contains(q) ||
                    it.invoiceNumber.lowercase().contains(q)
            }
        }
        if (externalSearchQuery.isNotBlank()) {
            val extQ = externalSearchQuery.trim().lowercase()
            list = list.filter {
                it.studentName.lowercase().contains(extQ) ||
                    it.guardianName.lowercase().contains(extQ) ||
                    it.title.lowercase().contains(extQ) ||
                    it.invoiceNumber.lowercase().contains(extQ)
            }
        }
        when (statusFilter) {
            "Belum Lunas" -> list.filter { it.status != InvoiceStatus.LUNAS }
            "Lunas" -> list.filter { it.status == InvoiceStatus.LUNAS }
            "Mendekati Tempo" -> list.filter { it.isApproachingDueDate }
            else -> list
        }
    }

    val studentsById = remember(students) { students.associateBy { it.id } }
    val receiptsByInvoice = remember(receipts) { receipts.associateBy { it.invoiceNumber } }
    val receiptsByStudentName = remember(receipts) { receipts.associateBy { it.studentName } }

    // Students with their Syahriyah summary for "Status Santri" view (O(N + M) grouping)
    val studentStatusSummaries = remember(genderFilteredStudents, invoices, studentBalanceMap, searchQuery, externalSearchQuery) {
        val q = searchQuery.trim().lowercase()
        val extQ = externalSearchQuery.trim().lowercase()
        val invoicesByStudent = invoices.groupBy { it.studentId }
        val base = genderFilteredStudents.filter { st ->
            val matchInternal = q.isBlank() ||
                st.fullName.lowercase().contains(q) ||
                st.nickName.lowercase().contains(q) ||
                st.nis.lowercase().contains(q) ||
                st.className.lowercase().contains(q)
            val matchExternal = extQ.isBlank() ||
                st.fullName.lowercase().contains(extQ) ||
                st.nickName.lowercase().contains(extQ) ||
                st.nis.lowercase().contains(extQ) ||
                st.className.lowercase().contains(extQ)
            matchInternal && matchExternal
        }
        base.map { st ->
            val stInvs = invoicesByStudent[st.id].orEmpty()
            val stUnpaid = stInvs.filter { it.status != InvoiceStatus.LUNAS }
            val stBal = studentBalanceMap[st.id] ?: 0L
            val isLunas = stInvs.isNotEmpty() && stUnpaid.isEmpty()
            StudentSyahriyahStatus(
                student = st,
                allInvoices = stInvs,
                unpaidInvoices = stUnpaid,
                savingsBalance = stBal,
                isAllPaid = isLunas
            )
        }
    }

    val syahriyahGridState = rememberLazyGridState()
    val invoicePagination = rememberLazyPaginationState(
        totalCount = filteredInvoices.size,
        initialPageSize = 20,
        pageStep = 20,
        resetKey = listOf(viewMode, genderFilter, statusFilter, selectedStudentId, searchQuery.trim(), externalSearchQuery.trim())
    )
    val studentStatusPagination = rememberLazyPaginationState(
        totalCount = studentStatusSummaries.size,
        initialPageSize = 20,
        pageStep = 20,
        resetKey = listOf(viewMode, genderFilter, searchQuery.trim(), externalSearchQuery.trim())
    )
    val pagedInvoices = remember(filteredInvoices, invoicePagination.visibleCount) {
        filteredInvoices.take(invoicePagination.visibleCount)
    }
    val pagedStudentSummaries = remember(studentStatusSummaries, studentStatusPagination.visibleCount) {
        studentStatusSummaries.take(studentStatusPagination.visibleCount)
    }
    val activeHasMore = if (viewMode == "TAGIHAN") invoicePagination.hasMore else studentStatusPagination.hasMore
    LazyGridLoadMoreTrigger(
        gridState = syahriyahGridState,
        hasMore = activeHasMore,
        onLoadMore = {
            if (viewMode == "TAGIHAN") invoicePagination.loadMore() else studentStatusPagination.loadMore()
        }
    )

    LazyVerticalGrid(
        state = syahriyahGridState,
        columns = GridCells.Adaptive(minSize = 320.dp),
        modifier = modifier
            .fillMaxSize()
            .testTag("syahriyah_section"),
        contentPadding = PaddingValues(bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (headerContent != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                headerContent()
            }
        }

        // 1. Dashboard Ringkasan Keuangan Syahriyah
        item(span = { GridItemSpan(maxLineSpan) }) {
            SyahriyahSummaryCard(
                percentPaid = percentPaid,
                totalTagihanCount = totalTagihanCount,
                totalTagihanNominal = totalTagihanNominal,
                totalPaidCount = totalPaidCount,
                totalPaidNominal = totalPaidNominal,
                totalUnpaidCount = totalUnpaidCount,
                totalUnpaidNominal = totalUnpaidNominal,
                approachingCount = approachingInvoices.size,
                onFilterApproaching = { statusFilter = "Mendekati Tempo" }
            )
        }

        // 2. Panel Aksi Cepat Bendahara (Grid Terstruktur 2 Kolom & Rapi)
        if (canManage) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                SyahriyahTreasurerActionsCard(
                    currentUser = currentUser,
                    onOpenMonthlyFeeConfigDialog = onOpenMonthlyFeeConfigDialog,
                    onOpenManualTransferDialog = onOpenManualTransferDialog,
                    onAutoDebitAllEligible = onAutoDebitAllEligible,
                    onShowBulkWhatsAppDialog = onShowBulkWhatsAppDialog,
                    onOpenTariffAdminScreen = onOpenTariffAdminScreen,
                    onOpenCreateInvoice = onOpenCreateInvoice,
                    onAddNewStudentClick = onAddNewStudentClick
                )
            }
        }

        // 3. Rekening Bank BRI Ringkas (hanya untuk non-pengelola agar tab Tarif & BRI tidak terduplikasi)
        if (!canManage) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                BriOfficialPaymentBanner(
                    monthlyFeeConfig = monthlyFeeConfig,
                    showBreakdown = true
                )
            }
        }

        // 4. Filter & Pencarian Horisontal (Tanpa Label "Semua")
        item(span = { GridItemSpan(maxLineSpan) }) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    // Baris 1: Filter Gender (Putra / Putri) & View Mode Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Gender Toggle Chips (Tanpa Label "Semua")
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = genderFilter == Gender.PUTRA,
                                onClick = {
                                    genderFilter = if (genderFilter == Gender.PUTRA) null else Gender.PUTRA
                                },
                                label = { Text("👦 Putra", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyberOrangePrimary,
                                    selectedLabelColor = Color.White
                                )
                            )

                            FilterChip(
                                selected = genderFilter == Gender.PUTRI,
                                onClick = {
                                    genderFilter = if (genderFilter == Gender.PUTRI) null else Gender.PUTRI
                                },
                                label = { Text("🧕 Putri", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyberOrangePrimary,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }

                        // View Mode Toggle (Daftar Tagihan | Status Santri | Tarif & BRI)
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (viewMode == "TAGIHAN") CyberOrangePrimary else Color.Transparent,
                                    modifier = Modifier.clickable { viewMode = "TAGIHAN" }
                                ) {
                                    Text(
                                        text = "Tagihan",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (viewMode == "TAGIHAN") Color.White else TextBlueGrey,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (viewMode == "STATUS_SANTRI") CyberOrangePrimary else Color.Transparent,
                                    modifier = Modifier.clickable { viewMode = "STATUS_SANTRI" }
                                ) {
                                    Text(
                                        text = "Santri",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (viewMode == "STATUS_SANTRI") Color.White else TextBlueGrey,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                if (canManage) {
                                    Surface(
                                        shape = RoundedCornerShape(20.dp),
                                        color = if (viewMode == "TARIF_BRI") CyberOrangePrimary else Color.Transparent,
                                        modifier = Modifier
                                            .clickable { viewMode = "TARIF_BRI" }
                                            .testTag("syahriyah_mode_tarif_bri")
                                    ) {
                                        Text(
                                            text = "Tarif",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (viewMode == "TARIF_BRI") Color.White else TextBlueGrey,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Baris 2: Status Tagihan Filter Chips (Tanpa Label "Semua")
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            FilterChip(
                                selected = statusFilter == "Belum Lunas",
                                onClick = {
                                    statusFilter = if (statusFilter == "Belum Lunas") "" else "Belum Lunas"
                                },
                                label = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("⏳ Belum Lunas", fontSize = 11.sp)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Surface(
                                            shape = CircleShape,
                                            color = if (statusFilter == "Belum Lunas") Color.White else StatusError
                                        ) {
                                            Text(
                                                text = "$totalUnpaidCount",
                                                color = if (statusFilter == "Belum Lunas") StatusError else Color.White,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = StatusError,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }

                        item {
                            FilterChip(
                                selected = statusFilter == "Lunas",
                                onClick = {
                                    statusFilter = if (statusFilter == "Lunas") "" else "Lunas"
                                },
                                label = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("✅ Lunas", fontSize = 11.sp)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Surface(
                                            shape = CircleShape,
                                            color = if (statusFilter == "Lunas") Color.White else StatusSuccess
                                        ) {
                                            Text(
                                                text = "$totalPaidCount",
                                                color = if (statusFilter == "Lunas") StatusSuccess else Color.White,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = StatusSuccess,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }

                        if (approachingInvoices.isNotEmpty()) {
                            item {
                                FilterChip(
                                    selected = statusFilter == "Mendekati Tempo",
                                    onClick = {
                                        statusFilter = if (statusFilter == "Mendekati Tempo") "" else "Mendekati Tempo"
                                    },
                                    label = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Alarm, contentDescription = null, tint = StatusError, modifier = Modifier.size(12.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text("Mendekati Tempo (${approachingInvoices.size})", fontSize = 11.sp)
                                        }
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = StatusErrorContainer,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Baris 3: Dropdown Pilih Santri & Search Field
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Dropdown Pilih Santri (Kompak & Rapi)
                        Box(modifier = Modifier.weight(1f)) {
                            OutlinedCard(
                                onClick = { studentDropdownExpanded = true },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (selectedStudent != null) CyberOrangePrimary else MaterialTheme.colorScheme.outline
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            Icons.Default.Person,
                                            contentDescription = null,
                                            tint = if (selectedStudent != null) CyberOrangePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = selectedStudent?.fullName ?: "Pilih Santri...",
                                            fontSize = 11.5.sp,
                                            fontWeight = if (selectedStudent != null) FontWeight.Bold else FontWeight.Normal,
                                            color = if (selectedStudent != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    if (selectedStudent != null) {
                                        IconButton(
                                            onClick = { selectedStudentId = null },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = "Hapus Santri", tint = StatusError, modifier = Modifier.size(14.dp))
                                        }
                                    } else {
                                        Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }

                            DropdownMenu(
                                expanded = studentDropdownExpanded,
                                onDismissRequest = { studentDropdownExpanded = false },
                                modifier = Modifier.heightIn(max = 280.dp)
                            ) {
                                if (currentUser.role.canAddNewStudent && currentUser.role != UserRole.TREASURER) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "➕ Santri Baru",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = StatusSuccess
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Default.PersonAdd, contentDescription = null, tint = StatusSuccess, modifier = Modifier.size(16.dp))
                                        },
                                        onClick = {
                                            studentDropdownExpanded = false
                                            onAddNewStudentClick()
                                        }
                                    )
                                    HorizontalDivider()
                                }
                                DropdownMenuItem(
                                    text = { Text("Semua Santri", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                    onClick = {
                                        selectedStudentId = null
                                        studentDropdownExpanded = false
                                    }
                                )
                                HorizontalDivider()
                                genderFilteredStudents.forEach { st ->
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "${st.fullName} (${st.className})",
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                val stBal = studentBalanceMap[st.id] ?: 0L
                                                Column(horizontalAlignment = Alignment.End) {
                                                    Text(
                                                        text = SimpRepository.formatRupiah(stBal),
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = CyberOrangePrimary
                                                    )
                                                    if (st.debtAmount > 0L) {
                                                        Text(
                                                            text = "⚠️ Hutang ${SimpRepository.formatRupiah(st.debtAmount)}",
                                                            fontSize = 8.5.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = StatusError
                                                        )
                                                    }
                                                }
                                            }
                                        },
                                        onClick = {
                                            selectedStudentId = st.id
                                            studentDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        // Tampilkan Search Field internal hanya saat tidak di-host di dalam FinanceScreen yang sudah memiliki financeSearchBar
                        if (headerContent == null) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Cari ...", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                                textStyle = LocalTextStyle.current.copy(fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface),
                                singleLine = true,
                                leadingIcon = {
                                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(48.dp)) {
                                            Icon(Icons.Default.Close, contentDescription = "Hapus Cari", modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = CyberOrangePrimary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                                )
                            )
                        }
                    }
                }
            }
        }

        // 5. Konten Utama: "Tarif & BRI" | "Daftar Tagihan" | "Status Per Santri"
        if (viewMode == "TARIF_BRI" && canManage) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                UnifiedTariffAndBatchBillingContent(
                    initialConfig = monthlyFeeConfig,
                    activeStudents = baseAccessibleStudents,
                    treasurerName = currentUser.name,
                    primarySaveLabel = "Simpan Tarif",
                    onSaveConfig = { cfg ->
                        onSaveMonthlyFeeConfig(cfg)
                        Toast.makeText(context, "Tarif syahriyah tersimpan!", Toast.LENGTH_SHORT).show()
                    },
                    onGenerateBatchInvoices = { _, _ ->
                        onOpenMonthlyFeeConfigDialog(true)
                    }
                )
            }
        } else if (viewMode == "TAGIHAN") {
            if (filteredInvoices.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = StatusSuccess, modifier = Modifier.size(40.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Tidak Ada Tagihan",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "lunas atau belum diterbitkan.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            if (canManage) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = { onOpenMonthlyFeeConfigDialog(true) },
                                    colors = ButtonDefaults.buttonColors(containerColor = CyberOrangePrimary),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("⚡ Terbitkan Tagihan Baru", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            } else {
                items(
                    items = pagedInvoices,
                    key = { it.id },
                    contentType = { "syahriyah_invoice_card" }
                ) { inv ->
                    val stBalance = studentBalanceMap[inv.studentId] ?: 0L
                    val targetStudent = studentsById[inv.studentId]
                    SyahriyahInvoiceCard(
                        invoice = inv,
                        student = targetStudent,
                        studentSavingsBalance = stBalance,
                        canManageFinance = canManage,
                        canViewPocketMoney = currentUser.role.canViewPocketMoney,
                        canAccessQrisDana = currentUser.role.canAccessQrisDana && !canManage,
                        onPayClick = { onStartPayment(inv) },
                        onShowQrClick = {
                            if (targetStudent != null) {
                                onShowPaymentQr(targetStudent)
                            }
                        },
                        onUploadProofClick = { onUploadProofClick(inv) },
                        onAutoDebitClick = {
                            onAutoDebitInvoiceFromSavings(inv.id)
                            Toast.makeText(context, "Memotong saldo tabungan untuk ${inv.studentName}...", Toast.LENGTH_SHORT).show()
                        },
                        onSendReminder = { onSendReminderNotification(inv) },
                        onDirectCashPayment = {
                            val req = ManualTransferReceiptRequest(
                                studentId = inv.studentId,
                                invoiceId = inv.id,
                                purposeType = "TAGIHAN",
                                paymentMethod = PaymentMethod.TUNAI_KASIR,
                                senderBankName = "Kasir Pesantren",
                                senderAccountName = inv.guardianName.ifBlank { "Wali Santri" },
                                senderAccountNumber = "-",
                                targetPesantrenBank = "Kantor Bendahara Pondok Pesantren",
                                bankReferenceNumber = "CASH-${System.currentTimeMillis() % 1000000}",
                                amount = inv.remainingBalance,
                                transferDate = java.text.SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", java.util.Locale.getDefault()).format(java.util.Date()),
                                notes = "Diterima tunai oleh Bendahara (${currentUser.name})"
                            )
                            onSubmitManualTransfer(req)
                            Toast.makeText(
                                context,
                                "✅ Alhamdulillah! Tagihan ${inv.studentName} ${SimpRepository.formatRupiah(inv.remainingBalance)} LUNAS diterima tunai.",
                                Toast.LENGTH_LONG
                            ).show()
                        },
                        onViewReceipt = {
                            val match = receiptsByInvoice[inv.invoiceNumber]
                                ?: Receipt(
                                    receiptNumber = "KWT-AUTO-${inv.invoiceNumber}",
                                    transactionRef = "TRX-DANA-HISTORIC",
                                    invoiceNumber = inv.invoiceNumber,
                                    studentName = inv.studentName,
                                    studentNis = targetStudent?.nis ?: "2024.01.001",
                                    guardianName = inv.guardianName,
                                    paymentTitle = inv.title,
                                    amount = inv.amount,
                                    paymentMethod = "Transfer Bank BRI / DANA",
                                    issuedDate = inv.createdAt
                                )
                            onViewReceipt(match)
                        }
                    )
                }
                if (invoicePagination.hasMore) {
                    item(key = "syahriyah_invoices_load_more", span = { GridItemSpan(maxLineSpan) }, contentType = "load_more_footer") {
                        LazyLoadMoreFooter(
                            shownCount = pagedInvoices.size,
                            totalCount = filteredInvoices.size,
                            itemLabel = "tagihan",
                            onLoadMore = { invoicePagination.loadMore() },
                            testTag = "syahriyah_invoices_load_more_btn"
                        )
                    }
                }
            }
        } else {
            // Mode "Status Santri": Menampilkan setiap santri & status kelunasan syahriyahnya
            if (studentStatusSummaries.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text("Tidak ada data santri yang sesuai filter.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            } else {
                items(
                    items = pagedStudentSummaries,
                    key = { it.student.id },
                    contentType = { "student_syahriyah_card" }
                ) { summary ->
                    StudentSyahriyahStatusCard(
                        summary = summary,
                        canManage = canManage,
                        canViewPocketMoney = currentUser.role.canViewPocketMoney,
                        onPayCash = { inv ->
                            val req = ManualTransferReceiptRequest(
                                studentId = summary.student.id,
                                invoiceId = inv.id,
                                purposeType = "TAGIHAN",
                                paymentMethod = PaymentMethod.TUNAI_KASIR,
                                senderBankName = "Kasir Pesantren",
                                senderAccountName = summary.student.guardianName,
                                senderAccountNumber = "-",
                                targetPesantrenBank = "Kantor Bendahara Pondok Pesantren",
                                bankReferenceNumber = "CASH-${System.currentTimeMillis() % 1000000}",
                                amount = inv.remainingBalance,
                                transferDate = java.text.SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", java.util.Locale.getDefault()).format(java.util.Date()),
                                notes = "Diterima tunai oleh Bendahara (${currentUser.name})"
                            )
                            onSubmitManualTransfer(req)
                            Toast.makeText(
                                context,
                                "✅ ${summary.student.fullName}: Tagihan ${SimpRepository.formatRupiah(inv.remainingBalance)} Lunas Diterima Tunai!",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onAutoDebit = { inv ->
                            onAutoDebitInvoiceFromSavings(inv.id)
                        },
                        onSendWhatsApp = { inv ->
                            sendSyahriyahWhatsAppReminder(context, inv, summary.student)
                        },
                        onViewReceipt = {
                            val r = receiptsByStudentName[summary.student.fullName]
                                ?: Receipt(
                                    receiptNumber = "KWT-${summary.student.nis}",
                                    transactionRef = "REF-HISTORIC",
                                    invoiceNumber = "INV-HISTORIC",
                                    studentName = summary.student.fullName,
                                    studentNis = summary.student.nis,
                                    guardianName = summary.student.guardianName,
                                    paymentTitle = "Syahriyah Bulanan",
                                    amount = 452_000L,
                                    paymentMethod = "Transfer Bank BRI",
                                    issuedDate = "Bulan Ini"
                                )
                            onViewReceipt(r)
                        }
                    )
                }
                if (studentStatusPagination.hasMore) {
                    item(key = "syahriyah_students_load_more", span = { GridItemSpan(maxLineSpan) }, contentType = "load_more_footer") {
                        LazyLoadMoreFooter(
                            shownCount = pagedStudentSummaries.size,
                            totalCount = studentStatusSummaries.size,
                            itemLabel = "santri",
                            onLoadMore = { studentStatusPagination.loadMore() },
                            testTag = "syahriyah_students_load_more_btn"
                        )
                    }
                }
            }
        }
    }
}



