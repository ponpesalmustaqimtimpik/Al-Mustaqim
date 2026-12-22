package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Share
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
import com.example.data.model.FinanceMonitoringCategory
import com.example.data.model.PocketMoneyAuditLog
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.Receipt
import com.example.data.model.Student
import com.example.data.model.UserProfile
import com.example.data.model.financeCategory
import com.example.data.repository.SimpRepository
import com.example.ui.components.LazyListLoadMoreTrigger
import com.example.ui.components.LazyLoadMoreFooter
import com.example.ui.components.rememberLazyPaginationState
import com.example.ui.theme.CyberOrangePrimary
import com.example.ui.theme.DanaBlue
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.example.util.PdfReportGenerator

@Composable
internal fun FinanceKuitansiSection(
    currentUser: UserProfile,
    receipts: List<Receipt>,
    pocketMoneyAuditLogs: List<PocketMoneyAuditLog>,
    pocketMoneyTransactions: List<PocketMoneyTransaction>,
    students: List<Student>,
    canViewPocketMoney: Boolean,
    externalSearchQuery: String,
    onViewReceipt: (Receipt) -> Unit,
    headerContent: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var subTabIdx by remember(canViewPocketMoney) { mutableIntStateOf(0) }
    val effectiveSubTabIdx = if (canViewPocketMoney) subTabIdx else 0
    val filteredReceipts = remember(receipts, externalSearchQuery) {
        val q = externalSearchQuery.trim()
        receipts.filter { rec ->
            q.isEmpty() ||
                rec.studentName.contains(q, ignoreCase = true) ||
                rec.guardianName.contains(q, ignoreCase = true) ||
                rec.studentNis.contains(q, ignoreCase = true) ||
                rec.receiptNumber.contains(q, ignoreCase = true) ||
                rec.paymentTitle.contains(q, ignoreCase = true)
        }
    }

    val subTabSegmentedContent: @Composable () -> Unit = {
        if (canViewPocketMoney) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                SegmentedButton(
                    selected = effectiveSubTabIdx == 0,
                    onClick = { subTabIdx = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                ) {
                    Text("Kuitansi (${filteredReceipts.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                SegmentedButton(
                    selected = effectiveSubTabIdx == 1,
                    onClick = { subTabIdx = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                ) {
                    Text("Mutasi Uang Saku", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    Column(modifier = modifier) {
        if (effectiveSubTabIdx == 0) {
            val receiptListState = rememberLazyListState()
            val receiptPagination = rememberLazyPaginationState(
                totalCount = filteredReceipts.size,
                initialPageSize = 20,
                pageStep = 20,
                resetKey = externalSearchQuery.trim()
            )
            val pagedReceipts = remember(filteredReceipts, receiptPagination.visibleCount) {
                filteredReceipts.take(receiptPagination.visibleCount)
            }
            LazyListLoadMoreTrigger(
                listState = receiptListState,
                hasMore = receiptPagination.hasMore,
                onLoadMore = { receiptPagination.loadMore() }
            )
            LazyColumn(
                state = receiptListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "receipts_header", contentType = "header") {
                    headerContent()
                }
                if (canViewPocketMoney) {
                    item(key = "receipts_subtab", contentType = "subtab") {
                        subTabSegmentedContent()
                    }
                }
                if (filteredReceipts.isEmpty()) {
                    item(key = "receipts_empty", contentType = "empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (externalSearchQuery.isNotBlank()) {
                                    "Tidak ada kuitansi dengan nama \"$externalSearchQuery\""
                                } else {
                                    "Belum ada kuitansi"
                                },
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(
                        items = pagedReceipts,
                        key = { rec -> "${rec.receiptNumber}_${rec.transactionRef}" },
                        contentType = { "receipt_card" }
                    ) { rec ->
                        val recCategory = rec.financeCategory()
                        val recCatColor = when (recCategory) {
                            FinanceMonitoringCategory.UANG_SAKU -> EmeraldPrimary
                            FinanceMonitoringCategory.POTONGAN_RUTIN -> CyberOrangePrimary
                            else -> DanaBlue
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = rec.receiptNumber,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = EmeraldPrimary,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = recCatColor.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = recCategory.shortLabel,
                                                color = recCatColor,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 9.5.sp,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = StatusSuccessContainer
                                        ) {
                                            Text(
                                                text = "LUNAS",
                                                color = StatusSuccess,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(text = rec.paymentTitle, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(
                                    text = "Santri: ${rec.studentName} · Wali: ${rec.guardianName}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = SimpRepository.formatRupiah(rec.amount),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 15.sp,
                                        color = StatusSuccess
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(
                                            onClick = { onViewReceipt(rec) },
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier
                                                .height(34.dp)
                                                .testTag("open_receipt_${rec.receiptNumber}")
                                        ) {
                                            Icon(Icons.Default.Receipt, contentDescription = null, modifier = Modifier.size(13.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text("Detail", fontSize = 11.sp)
                                        }

                                        Button(
                                            onClick = {
                                                val pdf = PdfReportGenerator.generatePaymentReceiptPdf(context, rec)
                                                PdfReportGenerator.shareReceiptViaWhatsApp(context, rec, pdf)
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier
                                                .height(34.dp)
                                                .testTag("share_wa_receipt_${rec.receiptNumber}")
                                        ) {
                                            Icon(
                                                Icons.Default.Share,
                                                contentDescription = "Kirim WhatsApp",
                                                modifier = Modifier.size(13.dp),
                                                tint = Color.White
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text("Kirim WA", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (receiptPagination.hasMore) {
                        item(key = "receipts_load_more", contentType = "load_more_footer") {
                            LazyLoadMoreFooter(
                                shownCount = pagedReceipts.size,
                                totalCount = filteredReceipts.size,
                                itemLabel = "kuitansi",
                                onLoadMore = { receiptPagination.loadMore() },
                                testTag = "finance_receipts_load_more_btn"
                            )
                        }
                    }
                }
            }
        } else {
            PocketMoneyAuditLogSection(
                currentUser = currentUser,
                pocketMoneyAuditLogs = pocketMoneyAuditLogs,
                pocketMoneyTransactions = pocketMoneyTransactions,
                students = students,
                externalSearchQuery = externalSearchQuery,
                headerContent = {
                    headerContent()
                    subTabSegmentedContent()
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
