package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.SimpRepository
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminAuditLogScreen(
    currentUser: UserProfile,
    pocketMoneyAuditLogs: List<PocketMoneyAuditLog>,
    systemAuditLogs: List<AuditLog>,
    onExportReport: (String) -> Unit = {},
    onDeletePocketMoneyLogsPermanent: (Set<String>) -> Unit = {},
    onDeleteAllPocketMoneyLogsPermanent: () -> Unit = {},
    onDeleteSystemLogsPermanent: (Set<String>) -> Unit = {},
    onDeleteAllSystemLogsPermanent: () -> Unit = {},
    onNavigateBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val isTreasurerOrAdmin = currentUser.role.canManageFinance || 
                            currentUser.role == UserRole.TREASURER || 
                            currentUser.role == UserRole.ADMIN || 
                            currentUser.role == UserRole.SUPER_ADMIN

    var activeTab by remember { mutableStateOf(0) } // 0: Uang Saku Audit, 1: System Audit
    var isTableViewMode by remember { mutableStateOf(false) }

    // Search and Filters for Pocket Money
    var searchQuery by remember { mutableStateOf("") }
    var selectedTypeFilter by remember { mutableStateOf("Semua") } // "Semua", "IN", "OUT"
    var selectedCategoryFilter by remember { mutableStateOf("Semua") }
    var selectedDateFilter by remember { mutableStateOf("Semua Waktu") }

    // Search and Filters for System Audit
    var systemSearchQuery by remember { mutableStateOf("") }

    // Mode Tandai (Multi-Select) & Hapus Permanen State
    var isSelectionModePocket by remember { mutableStateOf(false) }
    var markedPocketIds by remember { mutableStateOf(setOf<String>()) }
    var isSelectionModeSystem by remember { mutableStateOf(false) }
    var markedSystemIds by remember { mutableStateOf(setOf<String>()) }

    // Konfirmasi Hapus Permanen State: ("POCKET_SELECTED" | "POCKET_ALL" | "SYSTEM_SELECTED" | "SYSTEM_ALL" | "POCKET_SINGLE:<id>" | "SYSTEM_SINGLE:<id>")
    var pendingPermanentDeleteAction by remember { mutableStateOf<String?>(null) }

    // Selected Log Detail Dialog
    var selectedPocketLogForDetail by remember { mutableStateOf<PocketMoneyAuditLog?>(null) }
    var selectedSystemLogForDetail by remember { mutableStateOf<AuditLog?>(null) }

    val categories = listOf("Semua", "Setoran Saldo DANA", "Jajan Kantin", "Koperasi", "Laundry", "Penarikan Tunai")
    val dateFilters = listOf("Semua Waktu", "Hari Ini", "7 Hari Terakhir", "Bulan Ini")

    val dynamicDateMatchers = remember {
        val idLocale = java.util.Locale.forLanguageTag("id-ID")
        val defLocale = java.util.Locale.getDefault()
        val now = java.util.Date()
        val tz = SimpRepository.JAKARTA_TIME_ZONE
        val todayTokens = listOf(
            SimpRepository.currentDateFormatted(),
            java.text.SimpleDateFormat("dd MMM yyyy", idLocale).apply { timeZone = tz }.format(now),
            java.text.SimpleDateFormat("dd MMM yyyy", defLocale).apply { timeZone = tz }.format(now),
            java.text.SimpleDateFormat("dd/MM/yyyy", defLocale).apply { timeZone = tz }.format(now)
        ).distinct()
        val last7Tokens = (0..6).flatMap { offset ->
            val cal = java.util.Calendar.getInstance(tz)
            cal.add(java.util.Calendar.DAY_OF_YEAR, -offset)
            val d = cal.time
            listOf(
                java.text.SimpleDateFormat("dd MMM", idLocale).apply { timeZone = tz }.format(d),
                java.text.SimpleDateFormat("dd MMM", defLocale).apply { timeZone = tz }.format(d),
                java.text.SimpleDateFormat("dd/MM/yyyy", defLocale).apply { timeZone = tz }.format(d)
            )
        }.distinct()
        val monthTokens = listOf(
            java.text.SimpleDateFormat("MMM yyyy", idLocale).apply { timeZone = tz }.format(now),
            java.text.SimpleDateFormat("MMM yyyy", defLocale).apply { timeZone = tz }.format(now),
            java.text.SimpleDateFormat("MM/yyyy", defLocale).apply { timeZone = tz }.format(now)
        ).distinct()
        Triple(todayTokens, last7Tokens, monthTokens)
    }

    fun matchesSelectedDate(timestamp: String, filter: String): Boolean {
        val (todayTokens, last7Tokens, monthTokens) = dynamicDateMatchers
        return when (filter) {
            "Hari Ini" -> todayTokens.any { timestamp.contains(it, ignoreCase = true) }
            "7 Hari Terakhir" -> last7Tokens.any { timestamp.contains(it, ignoreCase = true) }
            "Bulan Ini" -> monthTokens.any { timestamp.contains(it, ignoreCase = true) }
            else -> true
        }
    }

    // Calculations
    val totalIn = remember(pocketMoneyAuditLogs) {
        pocketMoneyAuditLogs.filter { it.transactionType == PocketMoneyType.IN }.sumOf { it.amount }
    }
    val totalOut = remember(pocketMoneyAuditLogs) {
        pocketMoneyAuditLogs.filter { it.transactionType == PocketMoneyType.OUT }.sumOf { it.amount }
    }
    val totalRecordsCount = pocketMoneyAuditLogs.size + systemAuditLogs.size

    Box(
        modifier = Modifier.fillMaxSize().testTag("admin_audit_log_screen")
    ) {
        val headerAndTabsContent: @Composable () -> Unit = {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header Banner
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = SlateCardSurface),
                    border = androidx.compose.foundation.BorderStroke(1.dp, SlateBorder)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                IconButton(
                                    onClick = onNavigateBack,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("admin_audit_log_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Kembali",
                                        tint = TextBoneWhite
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(CyberOrangePrimary.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                                        contentDescription = null,
                                        tint = CyberOrangePrimary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Audit Log",
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = TextBoneWhite,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Mutasi Uang Saku",
                                        fontSize = 11.sp,
                                        color = TextBlueGrey,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(6.dp))

                            AssistChip(
                                onClick = {},
                                label = {
                                    Text(
                                        if (isTreasurerOrAdmin) "Bendahara" else "Auditor",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.VerifiedUser,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = CyberOrangePrimary.copy(alpha = 0.2f),
                                    labelColor = TextBoneWhite,
                                    leadingIconContentColor = CyberOrangePrimary
                                ),
                                border = null
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Summary Stats Grid
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                color = SlateSurfaceVariant
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("Uang Masuk", fontSize = 10.sp, color = TextBlueGrey)
                                    Text(
                                        SimpRepository.formatRupiah(totalIn),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = GenZSky,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                color = SlateSurfaceVariant
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("Uang Keluar", fontSize = 10.sp, color = TextBlueGrey)
                                    Text(
                                        SimpRepository.formatRupiah(totalOut),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = CyberOrangePrimary,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                color = SlateSurfaceVariant
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("Total Log", fontSize = 10.sp, color = TextBlueGrey)
                                    Text(
                                        "$totalRecordsCount Data",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextBoneWhite,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Tab Rows & View Controls Bar (Mengikuti Scroll)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TabRow(
                        selectedTabIndex = activeTab,
                        modifier = Modifier.weight(1f),
                        containerColor = Color.Transparent,
                        contentColor = CyberOrangePrimary,
                        indicator = { tabPositions ->
                            TabRowDefaults.SecondaryIndicator(
                                Modifier.tabIndicatorOffset(tabPositions[activeTab]),
                                color = CyberOrangePrimary,
                                height = 3.dp
                            )
                        }
                    ) {
                        Tab(
                            selected = activeTab == 0,
                            onClick = { activeTab = 0 },
                            text = {
                                Text(
                                    "Uang Saku (${pocketMoneyAuditLogs.size})",
                                    fontSize = 12.sp,
                                    fontWeight = if (activeTab == 0) FontWeight.Bold else FontWeight.Normal,
                                    color = if (activeTab == 0) CyberOrangePrimary else TextBlueGrey
                                )
                            }
                        )
                        Tab(
                            selected = activeTab == 1,
                            onClick = { activeTab = 1 },
                            text = {
                                Text(
                                    "Sistem (${systemAuditLogs.size})",
                                    fontSize = 12.sp,
                                    fontWeight = if (activeTab == 1) FontWeight.Bold else FontWeight.Normal,
                                    color = if (activeTab == 1) CyberOrangePrimary else TextBlueGrey
                                )
                            }
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        // Toggle View Mode (List vs Table)
                        IconButton(
                            onClick = { isTableViewMode = !isTableViewMode },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SlateSurfaceVariant)
                        ) {
                            Icon(
                                imageVector = if (isTableViewMode) Icons.AutoMirrored.Filled.ViewList else Icons.Default.TableChart,
                                contentDescription = "Ganti Tampilan",
                                tint = CyberOrangePrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // Export Button
                        IconButton(
                            onClick = {
                                val reportTitle = if (activeTab == 0) "Laporan Audit Saldo Uang Saku" else "Laporan Audit System"
                                val pdfFile = com.example.util.PdfReportGenerator.generateAuditLogReportPdf(
                                    context = context,
                                    reportTitle = reportTitle,
                                    pocketMoneyAuditLogs = pocketMoneyAuditLogs,
                                    systemAuditLogs = systemAuditLogs,
                                    adminUser = currentUser
                                )
                                if (pdfFile != null && pdfFile.exists()) {
                                    com.example.util.PdfReportGenerator.openPdfFile(context, pdfFile)
                                }
                                onExportReport(reportTitle)
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(CyberOrangePrimary)
                                .testTag("export_audit_pdf_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.PictureAsPdf,
                                contentDescription = "Export PDF",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // TAB 0: LOG SALDO UANG SAKU SANTRI
        if (activeTab == 0) {
            val filteredLogs = remember(
                pocketMoneyAuditLogs,
                searchQuery,
                selectedTypeFilter,
                selectedCategoryFilter,
                selectedDateFilter
            ) {
                pocketMoneyAuditLogs.filter { log ->
                    val matchesSearch = searchQuery.isBlank() ||
                            log.studentName.contains(searchQuery, ignoreCase = true) ||
                            log.studentNis.contains(searchQuery, ignoreCase = true) ||
                            log.actorName.contains(searchQuery, ignoreCase = true) ||
                            log.referenceNo.contains(searchQuery, ignoreCase = true) ||
                            log.categoryPurpose.contains(searchQuery, ignoreCase = true)

                    val matchesType = when (selectedTypeFilter) {
                        "IN" -> log.transactionType == PocketMoneyType.IN
                        "OUT" -> log.transactionType == PocketMoneyType.OUT
                        else -> true
                    }

                    val matchesCategory = selectedCategoryFilter == "Semua" ||
                            log.categoryPurpose.contains(selectedCategoryFilter, ignoreCase = true)

                    val matchesDate = matchesSelectedDate(log.timestamp, selectedDateFilter)

                    matchesSearch && matchesType && matchesCategory && matchesDate
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    headerAndTabsContent()
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Search Bar
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("search_audit_log_input"),
                            placeholder = { Text("Cari santri, NIS, petugas, no. ref...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Default.Clear, contentDescription = null)
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )

                        // Filters Row
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            item {
                                FilterChip(
                                    selected = selectedTypeFilter == "Semua",
                                    onClick = { selectedTypeFilter = "Semua" },
                                    label = { Text("Semua Transaksi", fontSize = 11.sp) }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = selectedTypeFilter == "IN",
                                    onClick = { selectedTypeFilter = "IN" },
                                    label = { Text("🟢 Uang Masuk", fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = GenZSuccess,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                            item {
                                FilterChip(
                                    selected = selectedTypeFilter == "OUT",
                                    onClick = { selectedTypeFilter = "OUT" },
                                    label = { Text("🔴 Uang Keluar", fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = StatusError,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }

                            items(categories) { cat ->
                                if (cat != "Semua") {
                                    FilterChip(
                                        selected = selectedCategoryFilter == cat,
                                        onClick = {
                                            selectedCategoryFilter = if (selectedCategoryFilter == cat) "Semua" else cat
                                        },
                                        label = { Text(cat, fontSize = 11.sp) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = DanaBlue,
                                            selectedLabelColor = Color.White
                                        )
                                    )
                                }
                            }
                        }

                        // Date Range Filter Chips Row
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            items(dateFilters) { range ->
                                FilterChip(
                                    selected = selectedDateFilter == range,
                                    onClick = { selectedDateFilter = range },
                                    label = { Text(range, fontSize = 11.sp) },
                                    leadingIcon = {
                                        if (selectedDateFilter == range) {
                                            Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(14.dp))
                                        }
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CyberOrangePrimary,
                                        selectedLabelColor = Color.White
                                    ),
                                    modifier = Modifier.testTag("audit_date_filter_${range.replace(" ", "_")}")
                                )
                            }
                        }
                        // Bilah Kontrol Tandai & Hapus Permanen (Uang Saku)
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = SlateCardSurface,
                            border = androidx.compose.foundation.BorderStroke(1.dp, SlateBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterChip(
                                        selected = isSelectionModePocket,
                                        onClick = {
                                            isSelectionModePocket = !isSelectionModePocket
                                            if (!isSelectionModePocket) markedPocketIds = emptySet()
                                        },
                                        label = {
                                            Text(
                                                text = if (isSelectionModePocket) "Selesai Tandai (${markedPocketIds.size})" else "Tandai Log",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (isSelectionModePocket) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                                contentDescription = "Tandai Log",
                                                modifier = Modifier.size(15.dp)
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = GoldAccent,
                                            selectedLabelColor = Color.Black,
                                            selectedLeadingIconColor = Color.Black
                                        ),
                                        modifier = Modifier.testTag("toggle_mark_pocket_audit_btn")
                                    )

                                    if (isSelectionModePocket && filteredLogs.isNotEmpty()) {
                                        val allSelected = filteredLogs.all { it.id in markedPocketIds }
                                        TextButton(
                                            onClick = {
                                                markedPocketIds = if (allSelected) {
                                                    markedPocketIds - filteredLogs.map { it.id }.toSet()
                                                } else {
                                                    markedPocketIds + filteredLogs.map { it.id }.toSet()
                                                }
                                            },
                                            modifier = Modifier.testTag("select_all_pocket_audit_btn")
                                        ) {
                                            Text(
                                                text = if (allSelected) "Batal Semua" else "Pilih Semua",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = GoldAccent
                                            )
                                        }
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (markedPocketIds.isNotEmpty()) {
                                        Button(
                                            onClick = { pendingPermanentDeleteAction = "POCKET_SELECTED" },
                                            colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 40.dp)
                                                .testTag("delete_marked_pocket_audit_btn")
                                        ) {
                                            Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Hapus (${markedPocketIds.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    if (pocketMoneyAuditLogs.isNotEmpty()) {
                                        TextButton(
                                            onClick = { pendingPermanentDeleteAction = "POCKET_ALL" },
                                            colors = ButtonDefaults.textButtonColors(contentColor = StatusError),
                                            modifier = Modifier.testTag("delete_all_pocket_audit_btn")
                                        ) {
                                            Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text("Hapus Semua", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (filteredLogs.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Tidak ada log audit uang saku yang sesuai filter.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else if (isTableViewMode) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp, max = 560.dp)) {
                            AuditLogTableView(
                                logs = filteredLogs,
                                onSelectLog = { selectedPocketLogForDetail = it }
                            )
                        }
                    }
                } else {
                    items(filteredLogs, key = { it.id }) { log ->
                        val isMarked = log.id in markedPocketIds
                        PocketMoneyAuditCardItem(
                            log = log,
                            showCheckbox = isSelectionModePocket,
                            isMarked = isMarked,
                            onToggleMark = {
                                markedPocketIds = if (isMarked) {
                                    markedPocketIds - log.id
                                } else {
                                    markedPocketIds + log.id
                                }
                            },
                            onDeletePermanentClick = {
                                pendingPermanentDeleteAction = "POCKET_SINGLE:${log.id}"
                            },
                            onClick = {
                                if (isSelectionModePocket) {
                                    markedPocketIds = if (isMarked) markedPocketIds - log.id else markedPocketIds + log.id
                                } else {
                                    selectedPocketLogForDetail = log
                                }
                            }
                        )
                    }
                }
            }
        } else {
            // TAB 1: LOG SYSTEM & KEUANGAN
            val filteredSystemLogs = remember(systemAuditLogs, systemSearchQuery, selectedDateFilter) {
                systemAuditLogs.filter { log ->
                    val matchesSearch = systemSearchQuery.isBlank() ||
                            log.actorName.contains(systemSearchQuery, ignoreCase = true) ||
                            log.actionType.contains(systemSearchQuery, ignoreCase = true) ||
                            log.description.contains(systemSearchQuery, ignoreCase = true)
                    val matchesDate = matchesSelectedDate(log.timestamp, selectedDateFilter)
                    matchesSearch && matchesDate
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    headerAndTabsContent()
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = systemSearchQuery,
                            onValueChange = { systemSearchQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Cari log sistem, aktor, atau deskripsi...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            items(dateFilters) { range ->
                                FilterChip(
                                    selected = selectedDateFilter == range,
                                    onClick = { selectedDateFilter = range },
                                    label = { Text(range, fontSize = 11.sp) },
                                    leadingIcon = {
                                        if (selectedDateFilter == range) {
                                            Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(14.dp))
                                        }
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CyberOrangePrimary,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                        // Bilah Kontrol Tandai & Hapus Permanen (Log Aktivitas Sistem)
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = SlateCardSurface,
                            border = androidx.compose.foundation.BorderStroke(1.dp, SlateBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterChip(
                                        selected = isSelectionModeSystem,
                                        onClick = {
                                            isSelectionModeSystem = !isSelectionModeSystem
                                            if (!isSelectionModeSystem) markedSystemIds = emptySet()
                                        },
                                        label = {
                                            Text(
                                                text = if (isSelectionModeSystem) "Selesai Tandai (${markedSystemIds.size})" else "Tandai Log",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (isSelectionModeSystem) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                                contentDescription = "Tandai Log Sistem",
                                                modifier = Modifier.size(15.dp)
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = GoldAccent,
                                            selectedLabelColor = Color.Black,
                                            selectedLeadingIconColor = Color.Black
                                        ),
                                        modifier = Modifier.testTag("toggle_mark_system_audit_btn")
                                    )

                                    if (isSelectionModeSystem && filteredSystemLogs.isNotEmpty()) {
                                        val allSelected = filteredSystemLogs.all { it.id in markedSystemIds }
                                        TextButton(
                                            onClick = {
                                                markedSystemIds = if (allSelected) {
                                                    markedSystemIds - filteredSystemLogs.map { it.id }.toSet()
                                                } else {
                                                    markedSystemIds + filteredSystemLogs.map { it.id }.toSet()
                                                }
                                            },
                                            modifier = Modifier.testTag("select_all_system_audit_btn")
                                        ) {
                                            Text(
                                                text = if (allSelected) "Batal Semua" else "Pilih Semua",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = GoldAccent
                                            )
                                        }
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (markedSystemIds.isNotEmpty()) {
                                        Button(
                                            onClick = { pendingPermanentDeleteAction = "SYSTEM_SELECTED" },
                                            colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 40.dp)
                                                .testTag("delete_marked_system_audit_btn")
                                        ) {
                                            Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Hapus (${markedSystemIds.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    if (systemAuditLogs.isNotEmpty()) {
                                        TextButton(
                                            onClick = { pendingPermanentDeleteAction = "SYSTEM_ALL" },
                                            colors = ButtonDefaults.textButtonColors(contentColor = StatusError),
                                            modifier = Modifier.testTag("delete_all_system_audit_btn")
                                        ) {
                                            Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text("Hapus Semua", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (filteredSystemLogs.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Tidak ada log audit sistem yang sesuai filter.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(filteredSystemLogs, key = { it.id }) { log ->
                        val isMarked = log.id in markedSystemIds
                        SystemAuditCardItem(
                            log = log,
                            showCheckbox = isSelectionModeSystem,
                            isMarked = isMarked,
                            onToggleMark = {
                                markedSystemIds = if (isMarked) markedSystemIds - log.id else markedSystemIds + log.id
                            },
                            onDeletePermanentClick = {
                                pendingPermanentDeleteAction = "SYSTEM_SINGLE:${log.id}"
                            },
                            onClick = {
                                if (isSelectionModeSystem) {
                                    markedSystemIds = if (isMarked) markedSystemIds - log.id else markedSystemIds + log.id
                                } else {
                                    selectedSystemLogForDetail = log
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    // KONFIRMASI HAPUS LOG AKTIVITAS PERMANEN
    pendingPermanentDeleteAction?.let { actionKey ->
        val (dialogTitle, dialogBody) = when {
            actionKey == "POCKET_SELECTED" -> "Hapus ${markedPocketIds.size} Log Uang Saku Permanen?" to
                "Log aktivitas uang saku yang ditandai akan dihapus permanen dari perangkat & cloud (saldo santri tidak berubah)."
            actionKey == "POCKET_ALL" -> "Hapus Semua Log Uang Saku Permanen?" to
                "Seluruh (${pocketMoneyAuditLogs.size}) catatan log aktivitas uang saku akan dihapus permanen dan tidak dapat dikembalikan."
            actionKey == "SYSTEM_SELECTED" -> "Hapus ${markedSystemIds.size} Log Sistem Permanen?" to
                "Log aktivitas sistem yang Anda tandai akan dihapus permanen dari perangkat & cloud."
            actionKey == "SYSTEM_ALL" -> "Hapus Semua Log Sistem Permanen?" to
                "Seluruh (${systemAuditLogs.size}) catatan log aktivitas sistem akan dihapus permanen dan tidak dapat dikembalikan."
            actionKey.startsWith("POCKET_SINGLE:") -> "Hapus Log Uang Saku Permanen?" to
                "Catatan log aktivitas uang saku ini akan dihapus permanen dan tidak dapat dikembalikan."
            else -> "Hapus Log Sistem Permanen?" to
                "Catatan log aktivitas sistem ini akan dihapus permanen dan tidak dapat dikembalikan."
        }

        AlertDialog(
            onDismissRequest = { pendingPermanentDeleteAction = null },
            icon = {
                Icon(Icons.Default.DeleteForever, contentDescription = null, tint = StatusError)
            },
            title = {
                Text(dialogTitle, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            },
            text = {
                Text(dialogBody, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            },
            confirmButton = {
                Button(
                    onClick = {
                        when {
                            actionKey == "POCKET_SELECTED" -> {
                                onDeletePocketMoneyLogsPermanent(markedPocketIds)
                                markedPocketIds = emptySet()
                                isSelectionModePocket = false
                            }
                            actionKey == "POCKET_ALL" -> {
                                onDeleteAllPocketMoneyLogsPermanent()
                                markedPocketIds = emptySet()
                                isSelectionModePocket = false
                            }
                            actionKey == "SYSTEM_SELECTED" -> {
                                onDeleteSystemLogsPermanent(markedSystemIds)
                                markedSystemIds = emptySet()
                                isSelectionModeSystem = false
                            }
                            actionKey == "SYSTEM_ALL" -> {
                                onDeleteAllSystemLogsPermanent()
                                markedSystemIds = emptySet()
                                isSelectionModeSystem = false
                            }
                            actionKey.startsWith("POCKET_SINGLE:") -> {
                                val id = actionKey.removePrefix("POCKET_SINGLE:")
                                onDeletePocketMoneyLogsPermanent(setOf(id))
                                markedPocketIds = markedPocketIds - id
                            }
                            actionKey.startsWith("SYSTEM_SINGLE:") -> {
                                val id = actionKey.removePrefix("SYSTEM_SINGLE:")
                                onDeleteSystemLogsPermanent(setOf(id))
                                markedSystemIds = markedSystemIds - id
                            }
                        }
                        pendingPermanentDeleteAction = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                    modifier = Modifier.testTag("confirm_permanent_delete_log_btn")
                ) {
                    Text("Hapus Permanen", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPermanentDeleteAction = null }) {
                    Text("Batal")
                }
            }
        )
    }

    // DETAIL MODAL FOR POCKET MONEY AUDIT LOG
    if (selectedPocketLogForDetail != null) {
        PocketMoneyAuditDetailDialog(
            log = selectedPocketLogForDetail!!,
            onDismiss = { selectedPocketLogForDetail = null }
        )
    }

    // DETAIL MODAL FOR SYSTEM AUDIT LOG
    if (selectedSystemLogForDetail != null) {
        AlertDialog(
            onDismissRequest = { selectedSystemLogForDetail = null },
            title = { Text("Detail Audit Log Sistem") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Waktu: ${selectedSystemLogForDetail!!.timestamp}", fontWeight = FontWeight.Bold)
                    Text("Aktor: ${selectedSystemLogForDetail!!.actorName} (${selectedSystemLogForDetail!!.actorRole})")
                    Text("Aksi: ${selectedSystemLogForDetail!!.actionType}", color = EmeraldPrimary, fontWeight = FontWeight.Bold)
                    HorizontalDivider()
                    Text("Deskripsi: ${selectedSystemLogForDetail!!.description}")
                }
            },
            confirmButton = {
                Button(onClick = { selectedSystemLogForDetail = null }) {
                    Text("Tutup")
                }
            }
        )
    }
}

@Composable
fun PocketMoneyAuditCardItem(
    log: PocketMoneyAuditLog,
    showCheckbox: Boolean = false,
    isMarked: Boolean = false,
    onToggleMark: () -> Unit = {},
    onDeletePermanentClick: () -> Unit = {},
    onClick: () -> Unit
) {
    val isTopUp = log.transactionType == PocketMoneyType.IN

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isMarked) GoldAccent.copy(alpha = 0.09f) else MaterialTheme.colorScheme.surface
        ),
        border = if (isMarked) androidx.compose.foundation.BorderStroke(1.5.dp, GoldAccent) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (showCheckbox) {
                        Checkbox(
                            checked = isMarked,
                            onCheckedChange = { onToggleMark() },
                            colors = CheckboxDefaults.colors(checkedColor = GoldAccent, checkmarkColor = Color.Black),
                            modifier = Modifier.testTag("mark_pocket_audit_${log.id}")
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(if (isTopUp) GenZSuccess.copy(alpha = 0.2f) else StatusError.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isTopUp) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward,
                            contentDescription = null,
                            tint = if (isTopUp) GenZSuccess else StatusError,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = if (isTopUp) "UANG MASUK" else "UANG KELUAR",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isTopUp) GenZSuccess else StatusError
                        )
                        Text(
                            text = log.timestamp,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = "Ref: ${log.referenceNo.takeLast(8)}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                    IconButton(
                        onClick = onToggleMark,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("pin_pocket_audit_${log.id}")
                    ) {
                        Icon(
                            imageVector = if (isMarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = "Tandai Log",
                            tint = if (isMarked) GoldAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDeletePermanentClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("delete_permanent_pocket_audit_${log.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteForever,
                            contentDescription = "Hapus Log Permanen",
                            tint = StatusError,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Student Info & Nominal
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = log.studentName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "NIS: ${log.studentNis} • ${log.className}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = "${if (isTopUp) "+" else "-"}${SimpRepository.formatRupiah(log.amount)}",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                    color = if (isTopUp) GenZSuccess else StatusError
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Balance Flow Strip (Saldo Awal ➔ Nominal ➔ Saldo Akhir)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Saldo Awal", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(SimpRepository.formatRupiah(log.previousBalance), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    Icon(Icons.Default.East, contentDescription = null, tint = GenZSecondary, modifier = Modifier.size(16.dp))

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Nominal", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "${if (isTopUp) "+" else "-"}${SimpRepository.formatRupiah(log.amount)}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isTopUp) GenZSuccess else StatusError
                        )
                    }

                    Icon(Icons.Default.East, contentDescription = null, tint = GenZSecondary, modifier = Modifier.size(16.dp))

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Saldo Akhir", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(SimpRepository.formatRupiah(log.newBalance), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = EmeraldPrimary)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Actor & Purpose Info
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Petugas: ${log.actorName} (${log.actorRole})",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                AssistChip(
                    onClick = {},
                    label = { Text(log.categoryPurpose, fontSize = 10.sp) },
                    colors = AssistChipDefaults.assistChipColors(containerColor = DanaBlueContainer)
                )
            }
        }
    }
}

@Composable
fun SystemAuditCardItem(
    log: AuditLog,
    showCheckbox: Boolean = false,
    isMarked: Boolean = false,
    onToggleMark: () -> Unit = {},
    onDeletePermanentClick: () -> Unit = {},
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isMarked) GoldAccent.copy(alpha = 0.09f) else MaterialTheme.colorScheme.surface
        ),
        border = if (isMarked) androidx.compose.foundation.BorderStroke(1.5.dp, GoldAccent) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showCheckbox) {
                Checkbox(
                    checked = isMarked,
                    onCheckedChange = { onToggleMark() },
                    colors = CheckboxDefaults.colors(checkedColor = GoldAccent, checkmarkColor = Color.Black),
                    modifier = Modifier.testTag("mark_system_audit_${log.id}")
                )
                Spacer(modifier = Modifier.width(6.dp))
            }

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(EmeraldContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Security, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(20.dp))
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = log.actionType, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = EmeraldPrimary)
                    Text(text = log.timestamp, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Spacer(modifier = Modifier.height(2.dp))
                Text(text = log.description, fontSize = 12.sp, maxLines = 2)

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Aktor: ${log.actorName} (${log.actorRole})",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(
                onClick = onToggleMark,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("pin_system_audit_${log.id}")
            ) {
                Icon(
                    imageVector = if (isMarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    contentDescription = "Tandai Log Sistem",
                    tint = if (isMarked) GoldAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = onDeletePermanentClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("delete_permanent_system_audit_${log.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteForever,
                    contentDescription = "Hapus Log Permanen",
                    tint = StatusError,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun AuditLogTableView(
    logs: List<PocketMoneyAuditLog>,
    onSelectLog: (PocketMoneyAuditLog) -> Unit
) {
    val scrollState = rememberScrollState()

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .horizontalScroll(scrollState)
                .padding(12.dp)
        ) {
            // Table Header
            Row(
                modifier = Modifier
                    .background(EmeraldContainer, RoundedCornerShape(8.dp))
                    .padding(vertical = 8.dp, horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Waktu", fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.width(120.dp), color = EmeraldPrimary)
                Text("Santri & NIS", fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.width(150.dp), color = EmeraldPrimary)
                Text("Tipe", fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.width(90.dp), color = EmeraldPrimary)
                Text("Nominal", fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.width(100.dp), color = EmeraldPrimary)
                Text("Saldo (Awal ➔ Akhir)", fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.width(170.dp), color = EmeraldPrimary)
                Text("Petugas", fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.width(130.dp), color = EmeraldPrimary)
                Text("Kategori", fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.width(140.dp), color = EmeraldPrimary)
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Table Rows
            LazyColumn(
                modifier = Modifier.heightIn(max = 500.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(logs, key = { it.id }) { log ->
                    val isTopUp = log.transactionType == PocketMoneyType.IN

                    Row(
                        modifier = Modifier
                            .clickable { onSelectLog(log) }
                            .padding(vertical = 8.dp, horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(log.timestamp, fontSize = 11.sp, modifier = Modifier.width(120.dp))
                        Column(modifier = Modifier.width(150.dp)) {
                            Text(log.studentName, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(log.studentNis, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isTopUp) GenZSuccess.copy(alpha = 0.2f) else StatusError.copy(alpha = 0.2f),
                            modifier = Modifier.width(90.dp)
                        ) {
                            Text(
                                if (isTopUp) "MASUK" else "KELUAR",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isTopUp) GenZSuccess else StatusError,
                                modifier = Modifier.padding(4.dp)
                            )
                        }
                        Text(
                            "${if (isTopUp) "+" else "-"}${SimpRepository.formatRupiah(log.amount)}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isTopUp) GenZSuccess else StatusError,
                            modifier = Modifier.width(100.dp)
                        )
                        Text(
                            "${SimpRepository.formatRupiah(log.previousBalance)} ➔ ${SimpRepository.formatRupiah(log.newBalance)}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.width(170.dp)
                        )
                        Text(log.actorName, fontSize = 11.sp, modifier = Modifier.width(130.dp))
                        Column(modifier = Modifier.width(140.dp)) {
                            Text(log.categoryPurpose, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            Text(log.referenceNo.takeLast(10), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
            }
        }
    }
}

// DIALOG: POCKET MONEY AUDIT RECONCILIATION VOUCHER
@Composable
fun PocketMoneyAuditDetailDialog(
    log: PocketMoneyAuditLog,
    onDismiss: () -> Unit
) {
    val isTopUp = log.transactionType == PocketMoneyType.IN

    AlertDialog(
        onDismissRequest = onDismiss,
        title = null,
        text = {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    // Voucher Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("BUKTI AUDIT REKONSILIASI", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = EmeraldPrimary)
                            Text("Pondok Pesantren Al-Mustaqim", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Default.Verified, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(28.dp))
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(12.dp))

                    DetailRowItem("Nomor Referensi", log.referenceNo)
                    DetailRowItem("Waktu Transaksi", log.timestamp)
                    DetailRowItem("Nama Santri", "${log.studentName} (${log.className})")
                    DetailRowItem("NIS Santri", log.studentNis)
                    DetailRowItem("Petugas", "${log.actorName} (${log.actorRole})")
                    DetailRowItem("Kategori", log.categoryPurpose)

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(10.dp))

                    // Saldo Flow Breakdown
                    Text("Detail Perubahan Saldo:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    DetailRowItem("Saldo Awal", SimpRepository.formatRupiah(log.previousBalance))
                    DetailRowItem("Nominal Transaksi", "${if (isTopUp) "+" else "-"}${SimpRepository.formatRupiah(log.amount)}")
                    DetailRowItem("Saldo Akhir (Sistem)", SimpRepository.formatRupiah(log.newBalance))

                    if (log.notes.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Catatan: ${log.notes}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Verification Stamp
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = EmeraldContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "Terverifikasi Otomatis oleh Database Firestore SIMP",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Tutup Bukti Audit")
            }
        }
    )
}

@Composable
fun DetailRowItem(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}
