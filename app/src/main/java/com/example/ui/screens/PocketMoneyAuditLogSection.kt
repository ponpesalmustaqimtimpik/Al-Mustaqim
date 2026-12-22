package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.FinanceMonitoringCategory
import com.example.data.model.PocketMoneyAuditLog
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.PocketMoneyType
import com.example.data.model.Student
import com.example.data.model.UserProfile
import com.example.data.model.financeCategory
import com.example.data.repository.SimpRepository
import com.example.ui.components.InAppPdfViewerDialog
import com.example.ui.components.LazyListLoadMoreTrigger
import com.example.ui.components.LazyLoadMoreFooter
import com.example.ui.components.rememberLazyPaginationState
import com.example.ui.theme.CyberOrangePrimary
import com.example.ui.theme.DanaBlue
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.example.util.PdfReportGenerator
import com.example.util.PocketMoneyPdfExportResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun PocketMoneyAuditLogSection(
    currentUser: UserProfile,
    pocketMoneyAuditLogs: List<PocketMoneyAuditLog>,
    pocketMoneyTransactions: List<PocketMoneyTransaction>,
    students: List<Student>,
    externalSearchQuery: String = "",
    selectedMonitoringCategory: FinanceMonitoringCategory = FinanceMonitoringCategory.ALL,
    onResetMonitoringCategory: () -> Unit = {},
    headerContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val repo = remember { SimpRepository.getInstance() }
    var isExportingAuditPdf by remember { mutableStateOf(false) }
    var previewAuditPdfResult by remember { mutableStateOf<PocketMoneyPdfExportResult?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedTypeFilter by remember { mutableStateOf("Semua") }
    var isSelectionMode by remember { mutableStateOf(false) }
    var markedLogIds by remember { mutableStateOf(setOf<String>()) }
    var pendingDeleteAction by remember { mutableStateOf<String?>(null) }

    val categoryScopedLogs = remember(pocketMoneyAuditLogs, selectedMonitoringCategory) {
        if (selectedMonitoringCategory == FinanceMonitoringCategory.ALL) {
            pocketMoneyAuditLogs
        } else {
            pocketMoneyAuditLogs.filter { it.financeCategory() == selectedMonitoringCategory }
        }
    }

    val totalIn = remember(categoryScopedLogs) {
        categoryScopedLogs.filter { it.transactionType == PocketMoneyType.IN }.sumOf { it.amount }
    }
    val totalOut = remember(categoryScopedLogs) {
        categoryScopedLogs.filter { it.transactionType == PocketMoneyType.OUT }.sumOf { it.amount }
    }
    val netBalance = (totalIn - totalOut).coerceAtLeast(0L)

    val filteredLogs = remember(categoryScopedLogs, searchQuery, externalSearchQuery, selectedTypeFilter) {
        val q = searchQuery.trim()
        val extQ = externalSearchQuery.trim()
        categoryScopedLogs.filter { log ->
            val matchesType = when (selectedTypeFilter) {
                "Uang Masuk" -> log.transactionType == PocketMoneyType.IN
                "Uang Keluar" -> log.transactionType == PocketMoneyType.OUT
                else -> true
            }
            val matchesQuery = q.isBlank() ||
                log.studentName.contains(q, ignoreCase = true) ||
                log.studentNis.contains(q, ignoreCase = true) ||
                log.referenceNo.contains(q, ignoreCase = true) ||
                log.categoryPurpose.contains(q, ignoreCase = true)
            val matchesExternal = extQ.isBlank() ||
                log.studentName.contains(extQ, ignoreCase = true) ||
                log.studentNis.contains(extQ, ignoreCase = true) ||
                log.referenceNo.contains(extQ, ignoreCase = true) ||
                log.categoryPurpose.contains(extQ, ignoreCase = true)

            matchesType && matchesQuery && matchesExternal
        }
    }

    val auditListState = rememberLazyListState()
    val auditLogPagination = rememberLazyPaginationState(
        totalCount = filteredLogs.size,
        initialPageSize = 25,
        pageStep = 25,
        resetKey = listOf(
            searchQuery.trim(),
            externalSearchQuery.trim(),
            selectedTypeFilter,
            selectedMonitoringCategory
        )
    )
    val pagedAuditLogs = remember(filteredLogs, auditLogPagination.visibleCount) {
        filteredLogs.take(auditLogPagination.visibleCount)
    }
    LazyListLoadMoreTrigger(
        listState = auditListState,
        hasMore = auditLogPagination.hasMore,
        onLoadMore = { auditLogPagination.loadMore() }
    )

    LazyColumn(
        state = auditListState,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxSize()
    ) {
        if (headerContent != null) {
            item(key = "audit_header") {
                headerContent()
            }
        }

        item(key = "audit_summary_card") {
            AuditLogSummaryHeaderCard(
                netBalance = netBalance,
                totalIn = totalIn,
                totalOut = totalOut,
                onExportPdf = {
                    if (!isExportingAuditPdf) {
                        isExportingAuditPdf = true
                        coroutineScope.launch {
                            val result = runCatching {
                                withContext(Dispatchers.IO) {
                                    PdfReportGenerator.generateAndSavePocketMoneyReportPdf(
                                        context = context,
                                        transactions = pocketMoneyTransactions,
                                        month = "Audit_Rekonsiliasi",
                                        institution = repo.institution.value,
                                        subtitle = "Audit & Rekonsiliasi Uang Saku (${pocketMoneyTransactions.size} Mutasi)"
                                    )
                                }
                            }.getOrNull()
                            isExportingAuditPdf = false
                            if (result != null && result.file.exists() && result.file.length() > 0L) {
                                val savedPath = result.downloadDisplayPath ?: result.fileName
                                android.widget.Toast.makeText(
                                    context,
                                    "PDF Audit tersimpan: $savedPath",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                                previewAuditPdfResult = result
                            } else {
                                android.widget.Toast.makeText(
                                    context,
                                    "Gagal membuat laporan PDF audit uang saku.",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                }
            )
        }

        item(key = "audit_filters") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (headerContent == null) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Cari Santri", fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp)
                    )
                }

                var isAuditTypeMenuOpen by remember { mutableStateOf(false) }
                var isAuditActionsMenuOpen by remember { mutableStateOf(false) }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        FilledTonalButton(
                            onClick = { isAuditTypeMenuOpen = true },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("audit_type_filter_dropdown_btn")
                        ) {
                            Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Jenis: $selectedTypeFilter (${filteredLogs.size})",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Icon(Icons.Default.ArrowDropDown, contentDescription = "Filter Jenis Log", modifier = Modifier.size(18.dp))
                        }

                        DropdownMenu(
                            expanded = isAuditTypeMenuOpen,
                            onDismissRequest = { isAuditTypeMenuOpen = false }
                        ) {
                            listOf("Semua", "Uang Masuk", "Uang Keluar").forEach { option ->
                                val isSel = selectedTypeFilter == option
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = option,
                                            fontSize = 12.sp,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    leadingIcon = {
                                        if (isSel) Icon(Icons.Default.Check, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                                    },
                                    onClick = {
                                        selectedTypeFilter = option
                                        isAuditTypeMenuOpen = false
                                    }
                                )
                            }
                            if (selectedTypeFilter != "Semua" || selectedMonitoringCategory != FinanceMonitoringCategory.ALL) {
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Reset Filter Audit", fontSize = 12.sp, color = StatusError, fontWeight = FontWeight.Bold) },
                                    leadingIcon = { Icon(Icons.Default.FilterAltOff, contentDescription = null, tint = StatusError, modifier = Modifier.size(16.dp)) },
                                    onClick = {
                                        selectedTypeFilter = "Semua"
                                        onResetMonitoringCategory()
                                        isAuditTypeMenuOpen = false
                                    }
                                )
                            }
                        }
                    }

                    if (filteredLogs.isNotEmpty()) {
                        Box {
                            FilledTonalIconButton(
                                onClick = { isAuditActionsMenuOpen = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("audit_actions_dropdown_btn")
                            ) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Aksi Log Audit")
                            }

                            DropdownMenu(
                                expanded = isAuditActionsMenuOpen,
                                onDismissRequest = { isAuditActionsMenuOpen = false }
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (isSelectionMode) "Selesai Mode Tandai (${markedLogIds.size})" else "Mode Tandai Log",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (isSelectionMode) Icons.Default.CheckBox else Icons.Default.BookmarkBorder,
                                            contentDescription = null,
                                            tint = EmeraldPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        isSelectionMode = !isSelectionMode
                                        if (!isSelectionMode) markedLogIds = emptySet()
                                        isAuditActionsMenuOpen = false
                                    },
                                    modifier = Modifier.testTag("finance_toggle_mark_audit_btn")
                                )
                                if (isSelectionMode) {
                                    val allSelected = filteredLogs.all { it.id in markedLogIds }
                                    DropdownMenuItem(
                                        text = {
                                            Text(if (allSelected) "Batal Pilih Semua" else "Pilih Semua (${filteredLogs.size})", fontSize = 12.sp)
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Default.SelectAll, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        onClick = {
                                            markedLogIds = if (allSelected) {
                                                markedLogIds - filteredLogs.map { it.id }.toSet()
                                            } else {
                                                markedLogIds + filteredLogs.map { it.id }.toSet()
                                            }
                                            isAuditActionsMenuOpen = false
                                        },
                                        modifier = Modifier.testTag("finance_select_all_audit_btn")
                                    )
                                }
                                if (markedLogIds.isNotEmpty()) {
                                    DropdownMenuItem(
                                        text = {
                                            Text("Hapus Terpilih (${markedLogIds.size})", fontSize = 12.sp, color = StatusError, fontWeight = FontWeight.Bold)
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Default.DeleteForever, contentDescription = null, tint = StatusError, modifier = Modifier.size(18.dp))
                                        },
                                        onClick = {
                                            isAuditActionsMenuOpen = false
                                            pendingDeleteAction = "SELECTED"
                                        },
                                        modifier = Modifier.testTag("finance_delete_marked_audit_btn")
                                    )
                                }
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = {
                                        Text("Hapus Semua Permanen", fontSize = 12.sp, color = StatusError, fontWeight = FontWeight.Bold)
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = StatusError, modifier = Modifier.size(18.dp))
                                    },
                                    onClick = {
                                        isAuditActionsMenuOpen = false
                                        pendingDeleteAction = "ALL"
                                    },
                                    modifier = Modifier.testTag("delete_all_audit_logs_btn")
                                )
                            }
                        }
                    }
                }

                if (isSelectionMode && filteredLogs.isNotEmpty()) {
                    val allSelected = filteredLogs.all { it.id in markedLogIds }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                markedLogIds = if (allSelected) {
                                    markedLogIds - filteredLogs.map { it.id }.toSet()
                                } else {
                                    markedLogIds + filteredLogs.map { it.id }.toSet()
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(if (allSelected) "Batal Semua" else "Pilih Semua", fontSize = 11.sp)
                        }
                        if (markedLogIds.isNotEmpty()) {
                            Button(
                                onClick = { pendingDeleteAction = "SELECTED" },
                                colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Hapus (${markedLogIds.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        if (filteredLogs.isEmpty()) {
            item(key = "audit_empty") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Box(modifier = Modifier.padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            "Belum ada catatan audit transaksi uang saku.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(
                items = pagedAuditLogs,
                key = { it.id },
                contentType = { "pocket_money_audit_log_card" }
            ) { log ->
                val isMarked = log.id in markedLogIds
                AuditLogItemCard(
                    log = log,
                    isSelectionMode = isSelectionMode,
                    isMarked = isMarked,
                    onToggleMark = {
                        markedLogIds = if (isMarked) markedLogIds - log.id else markedLogIds + log.id
                    },
                    onRequestDelete = { pendingDeleteAction = "SINGLE:${log.id}" }
                )
            }
            if (auditLogPagination.hasMore) {
                item(key = "audit_logs_load_more", contentType = "load_more_footer") {
                    LazyLoadMoreFooter(
                        shownCount = pagedAuditLogs.size,
                        totalCount = filteredLogs.size,
                        itemLabel = "log audit",
                        onLoadMore = { auditLogPagination.loadMore() },
                        testTag = "finance_audit_logs_load_more_btn"
                    )
                }
            }
        }
    }

    pendingDeleteAction?.let { actionKey ->
        AlertDialog(
            onDismissRequest = { pendingDeleteAction = null },
            icon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = StatusError) },
            title = { Text("Hapus Log Audit Permanen?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    when {
                        actionKey == "SELECTED" -> "${markedLogIds.size} log aktivitas uang saku yang ditandai akan dihapus permanen (saldo santri tidak berubah)."
                        actionKey == "ALL" -> "Seluruh (${filteredLogs.size}) log audit yang ditampilkan akan dihapus permanen."
                        else -> "Catatan log aktivitas uang saku ini akan dihapus permanen."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val removed = when {
                            actionKey == "SELECTED" -> {
                                val count = repo.deletePocketMoneyAuditLogsPermanent(markedLogIds)
                                markedLogIds = emptySet()
                                isSelectionMode = false
                                count
                            }
                            actionKey == "ALL" -> {
                                val ids = filteredLogs.map { it.id }.toSet()
                                val count = repo.deletePocketMoneyAuditLogsPermanent(ids)
                                markedLogIds = emptySet()
                                isSelectionMode = false
                                count
                            }
                            actionKey.startsWith("SINGLE:") -> {
                                val id = actionKey.removePrefix("SINGLE:")
                                markedLogIds = markedLogIds - id
                                repo.deletePocketMoneyAuditLogsPermanent(setOf(id))
                            }
                            else -> 0
                        }
                        if (removed > 0) {
                            android.widget.Toast.makeText(
                                context,
                                "🗑️ $removed log aktivitas uang saku dihapus permanen",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                        pendingDeleteAction = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                    modifier = Modifier.testTag("finance_confirm_delete_audit_btn")
                ) {
                    Text("Hapus Permanen", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteAction = null }) {
                    Text("Batal")
                }
            }
        )
    }

    previewAuditPdfResult?.let { result ->
        InAppPdfViewerDialog(
            file = result.file,
            title = "Laporan Audit Uang Saku",
            subtitle = result.downloadDisplayPath ?: result.fileName,
            shareExtraText = "Terlampir Laporan Audit Uang Saku (${result.fileName}).",
            onDismiss = { previewAuditPdfResult = null }
        )
    }
}

@Composable
private fun AuditLogSummaryHeaderCard(
    netBalance: Long,
    totalIn: Long,
    totalOut: Long,
    onExportPdf: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.3f))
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
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Audit Saldo & Rekonsiliasi Uang Saku",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = EmeraldPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onExportPdf,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Cetak Audit", fontSize = 10.sp, fontWeight = FontWeight.Bold, softWrap = false, maxLines = 1)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Card(
                    modifier = Modifier.weight(1f),
                    colors = CardDefaults.cardColors(containerColor = EmeraldContainer.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("Saldo Mengendap", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(SimpRepository.formatRupiah(netBalance), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary, maxLines = 1)
                    }
                }
                Card(
                    modifier = Modifier.weight(1f),
                    colors = CardDefaults.cardColors(containerColor = StatusSuccessContainer)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("Total Masuk", fontSize = 10.sp, color = StatusSuccess, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(SimpRepository.formatRupiah(totalIn), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StatusSuccess, maxLines = 1)
                    }
                }
                Card(
                    modifier = Modifier.weight(1f),
                    colors = CardDefaults.cardColors(containerColor = StatusErrorContainer)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("Total Keluar", fontSize = 10.sp, color = StatusError, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(SimpRepository.formatRupiah(totalOut), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StatusError, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun AuditLogItemCard(
    log: PocketMoneyAuditLog,
    isSelectionMode: Boolean,
    isMarked: Boolean,
    onToggleMark: () -> Unit,
    onRequestDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                if (isSelectionMode) {
                    onToggleMark()
                }
            },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isMarked) GoldAccent.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surface
        ),
        border = androidx.compose.foundation.BorderStroke(
            width = if (isMarked) 1.5.dp else 1.dp,
            color = if (isMarked) GoldAccent else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (isSelectionMode) {
                        Checkbox(
                            checked = isMarked,
                            onCheckedChange = { onToggleMark() },
                            modifier = Modifier.testTag("finance_mark_audit_${log.id}")
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (log.transactionType == PocketMoneyType.IN) StatusSuccessContainer else StatusErrorContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (log.transactionType == PocketMoneyType.IN) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward,
                            contentDescription = null,
                            tint = if (log.transactionType == PocketMoneyType.IN) StatusSuccess else StatusError,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        val logCategory = log.financeCategory()
                        val logCatColor = when (logCategory) {
                            FinanceMonitoringCategory.UANG_SAKU -> EmeraldPrimary
                            FinanceMonitoringCategory.POTONGAN_RUTIN -> CyberOrangePrimary
                            else -> DanaBlue
                        }
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = logCatColor.copy(alpha = 0.14f),
                            modifier = Modifier.padding(bottom = 2.dp)
                        ) {
                            Text(
                                text = logCategory.shortLabel,
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = logCatColor,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        Text(
                            text = log.studentName,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "NIS: ${log.studentNis} • ${log.className}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (log.transactionType == PocketMoneyType.IN) StatusSuccessContainer else StatusErrorContainer
                    ) {
                        Text(
                            text = if (log.transactionType == PocketMoneyType.IN) {
                                "+ ${SimpRepository.formatRupiah(log.amount)}"
                            } else {
                                "- ${SimpRepository.formatRupiah(log.amount)}"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = if (log.transactionType == PocketMoneyType.IN) StatusSuccess else StatusError,
                            softWrap = false,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    IconButton(
                        onClick = onToggleMark,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("finance_pin_audit_${log.id}")
                    ) {
                        Icon(
                            imageVector = if (isMarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = "Tandai Log",
                            tint = if (isMarked) GoldAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(
                        onClick = onRequestDelete,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("delete_pocket_money_audit_${log.id}")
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

            Spacer(modifier = Modifier.height(8.dp))

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Saldo Awal: ${SimpRepository.formatRupiah(log.previousBalance)}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp),
                        tint = EmeraldPrimary
                    )
                    Text(
                        text = "Saldo Akhir: ${SimpRepository.formatRupiah(log.newBalance)}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Keperluan: ${log.categoryPurpose}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = log.referenceNo,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = "Oleh: ${log.actorName} (${log.actorRole}) • ${log.timestamp}",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
