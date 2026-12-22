package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.*
import com.example.ui.components.LazyListLoadMoreTrigger
import com.example.ui.components.LazyLoadMoreFooter
import com.example.ui.components.rememberLazyPaginationState
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

@Composable
internal fun LeaveRequestsSection(
    currentUser: UserProfile,
    students: List<Student>,
    leaveRequests: List<LeaveRequest>,
    onOpenLeaveDialog: () -> Unit,
    onUpdateLeaveStatus: (String, LeaveStatus, String?) -> Unit,
    onMarkLeaveReturned: (String) -> Unit = {},
    onRecordOverstayToTakziran: (LeaveRequest, Long) -> Unit = { _, _ -> },
    onEvaluateDeadlines: (Boolean) -> Unit = {},
    headerContent: (@Composable () -> Unit)? = null
) {
    var selectedStatusFilter by remember { mutableStateOf<LeaveStatus?>(null) }
    var showOnlyOverstay by remember { mutableStateOf(false) }
    var autoRecordOverstay by remember { mutableStateOf(false) }
    var selectedRequestDetail by remember { mutableStateOf<LeaveRequest?>(null) }

    val scopedLeaveRequests = remember(leaveRequests, currentUser) {
        if (currentUser.role.canReceiveLeaveRequests) {
            leaveRequests
        } else {
            emptyList()
        }
    }

    val evaluationsById = remember(scopedLeaveRequests) {
        scopedLeaveRequests.associate { req ->
            req.id to com.example.service.LeaveRequestNotificationService.evaluateLeaveReturnStatus(req)
        }
    }

    val overstayEvaluations = remember(evaluationsById) {
        evaluationsById.values.filter { it.returnStatus == LeaveReturnStatus.OVERSTAY }
    }
    val reminder2hEvaluations = remember(evaluationsById) {
        evaluationsById.values.filter { it.returnStatus == LeaveReturnStatus.REMINDER_2_HOURS }
    }

    LaunchedEffect(scopedLeaveRequests, autoRecordOverstay) {
        if (currentUser.role.canReceiveLeaveRequests && scopedLeaveRequests.isNotEmpty()) {
            onEvaluateDeadlines(autoRecordOverstay)
        }
    }

    val pendingCount = remember(scopedLeaveRequests) {
        scopedLeaveRequests.count { it.status == LeaveStatus.PENDING }
    }

    val filteredRequests = remember(scopedLeaveRequests, selectedStatusFilter, showOnlyOverstay, evaluationsById) {
        scopedLeaveRequests.filter { req ->
            val matchesOverstay = !showOnlyOverstay ||
                evaluationsById[req.id]?.returnStatus == LeaveReturnStatus.OVERSTAY
            val matchesStatus = selectedStatusFilter == null || req.status == selectedStatusFilter
            matchesOverstay && matchesStatus
        }
    }

    val listState = rememberLazyListState()
    val pagination = rememberLazyPaginationState(
        totalCount = filteredRequests.size,
        initialPageSize = 20,
        pageStep = 20,
        resetKey = selectedStatusFilter
    )
    val pagedRequests = remember(filteredRequests, pagination.visibleCount) {
        if (filteredRequests.size <= pagination.visibleCount) {
            filteredRequests
        } else {
            filteredRequests.subList(0, pagination.visibleCount)
        }
    }
    LazyListLoadMoreTrigger(
        listState = listState,
        hasMore = pagination.hasMore,
        onLoadMore = { pagination.loadMore() }
    )

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 32.dp)
    ) {
        if (headerContent != null) {
            item(key = "leave_header", contentType = "header") {
                headerContent()
            }
        }

        // Banner Notifikasi Khusus Penerima Surat Izin (Pengurus & Admin) — tanpa tombol ajukan duplikat
        if (currentUser.role.canReceiveLeaveRequests) {
            item(key = "leave_notif_banner", contentType = "banner") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            selectedStatusFilter = if (selectedStatusFilter == LeaveStatus.PENDING) null else LeaveStatus.PENDING
                        }
                        .testTag("pengurus_leave_notification_banner"),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (pendingCount > 0) StatusWarningContainer.copy(alpha = 0.7f) else EmeraldContainer.copy(alpha = 0.55f)
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (pendingCount > 0) StatusWarning.copy(alpha = 0.5f) else EmeraldPrimary.copy(alpha = 0.35f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(if (pendingCount > 0) StatusWarning else EmeraldPrimary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (pendingCount > 0) {
                                    "$pendingCount Izin Menunggu Verifikasi"
                                } else {
                                    "Semua Pengajuan Izin Terverifikasi"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (pendingCount > 0) StatusWarning else EmeraldPrimary
                            )
                            Text(
                                text = "Ketuk banner ini untuk memfilter antrean menunggu",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (overstayEvaluations.isNotEmpty() || reminder2hEvaluations.isNotEmpty()) {
                item(key = "leave_overstay_alert_banner", contentType = "alert_banner") {
                    val hasOverstay = overstayEvaluations.isNotEmpty()
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("leave_overstay_alert_banner"),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (hasOverstay) StatusErrorContainer.copy(alpha = 0.85f)
                            else StatusWarningContainer.copy(alpha = 0.78f)
                        ),
                        border = BorderStroke(
                            1.2.dp,
                            if (hasOverstay) StatusError.copy(alpha = 0.75f) else StatusWarning.copy(alpha = 0.65f)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(if (hasOverstay) StatusError else StatusWarning),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (hasOverstay) Icons.Default.WarningAmber else Icons.Default.Schedule,
                                        contentDescription = "Peringatan Batas Izin",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (hasOverstay) {
                                            "PERINGATAN OVERSTAY: ${overstayEvaluations.size} Santri Telat Kembali"
                                        } else {
                                            "Pengingat Batas Izin (< 2 Jam): ${reminder2hEvaluations.size} Santri"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (hasOverstay) StatusError else StatusWarning
                                    )
                                    Text(
                                        text = if (hasOverstay) {
                                            "Segera konfirmasi kepulangan atau catat ke buku Takziran jika melewati batas toleransi."
                                        } else {
                                            "Pengingat otomatis 2 jam sebelum batas waktu izin berakhir aktif."
                                        },
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (currentUser.role.canApproveLeaves && hasOverstay) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Auto-catat Overstay (>30 mnt) ke Takziran",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Switch(
                                        checked = autoRecordOverstay,
                                        onCheckedChange = { enabled ->
                                            autoRecordOverstay = enabled
                                            if (enabled) onEvaluateDeadlines(true)
                                        },
                                        modifier = Modifier.testTag("leave_auto_takziran_overstay_switch")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Header tunggal dengan SATU CTA utama "Ajukan Izin"
        item(key = "leave_section_title", contentType = "section_title") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (currentUser.role.canReceiveLeaveRequests) "Izin Santri" else "Pengajuan Surat Izin",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = when {
                            currentUser.role.canReceiveLeaveRequests -> "Ketuk kartu untuk detail atau verifikasi"
                            currentUser.role.canSubmitLeaveRequests -> "Kirim pengajuan surat izin ke Pengurus & Admin"
                            else -> "Data & notifikasi perizinan hanya untuk Pengurus dan Admin"
                        },
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (currentUser.role.canSubmitLeaveRequests) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onOpenLeaveDialog,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("add_leave_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Ajukan Izin", fontSize = 12.sp, fontWeight = FontWeight.Bold, softWrap = false, maxLines = 1)
                    }
                }
            }
        }

        if (!currentUser.role.canReceiveLeaveRequests) {
            item(key = "leave_non_receiver_info", contentType = "info_card") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (currentUser.role.canSubmitLeaveRequests) {
                                Modifier.clickable { onOpenLeaveDialog() }
                            } else {
                                Modifier
                            }
                        )
                        .testTag(
                            if (currentUser.role.canSubmitLeaveRequests) "leave_sender_only_card"
                            else "leave_restricted_card"
                        ),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DepartureBoard,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = if (currentUser.role.canSubmitLeaveRequests) {
                                "Kirim Pengajuan Surat Izin"
                            } else {
                                "Akses Perizinan Dibatasi"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Text(
                            text = if (currentUser.role.canSubmitLeaveRequests) {
                                "Gunakan tombol Ajukan Izin di atas untuk mengirim surat ke Pengurus & Admin."
                            } else {
                                "Daftar perizinan hanya dapat diakses Pengurus & Admin."
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            item(key = "leave_filter_chips", contentType = "filter_row") {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item(key = "filter_all") {
                        FilterChip(
                            selected = selectedStatusFilter == null && !showOnlyOverstay,
                            onClick = {
                                selectedStatusFilter = null
                                showOnlyOverstay = false
                            },
                            label = {
                                Text(
                                    text = "Semua (${scopedLeaveRequests.size})",
                                    fontSize = 11.sp,
                                    softWrap = false,
                                    maxLines = 1
                                )
                            }
                        )
                    }
                    if (overstayEvaluations.isNotEmpty()) {
                        item(key = "filter_overstay") {
                            FilterChip(
                                selected = showOnlyOverstay,
                                onClick = {
                                    showOnlyOverstay = !showOnlyOverstay
                                    if (showOnlyOverstay) selectedStatusFilter = null
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.WarningAmber,
                                        contentDescription = null,
                                        tint = StatusError,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = "Overstay (${overstayEvaluations.size})",
                                        fontSize = 11.sp,
                                        color = StatusError,
                                        fontWeight = FontWeight.Bold,
                                        softWrap = false,
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier.testTag("filter_leave_overstay_chip")
                            )
                        }
                    }
                    items(LeaveStatus.entries.toList(), key = { it.name }) { st ->
                        val count = scopedLeaveRequests.count { it.status == st }
                        FilterChip(
                            selected = selectedStatusFilter == st && !showOnlyOverstay,
                            onClick = {
                                showOnlyOverstay = false
                                selectedStatusFilter = if (selectedStatusFilter == st) null else st
                            },
                            label = {
                                Text(
                                    text = "${st.label} ($count)",
                                    fontSize = 11.sp,
                                    softWrap = false,
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }
            }

            if (filteredRequests.isEmpty()) {
                item(key = "leave_empty", contentType = "empty_state") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DepartureBoard,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(32.dp)
                            )
                            Text("Belum ada pengajuan izin pada filter ini.", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            } else {
                items(
                    items = pagedRequests,
                    key = { it.id },
                    contentType = { "leave_request_card" }
                ) { req ->
                    val eval = evaluationsById[req.id]
                    LeaveRequestCard(
                        request = req,
                        deadlineEval = eval,
                        canApprove = currentUser.role.canApproveLeaves,
                        onClick = { selectedRequestDetail = req },
                        onUpdateStatus = { status, notes -> onUpdateLeaveStatus(req.id, status, notes) },
                        onMarkReturned = { onMarkLeaveReturned(req.id) },
                        onRecordOverstayToTakziran = { overdueMins ->
                            onRecordOverstayToTakziran(req, overdueMins)
                        }
                    )
                }

                if (pagination.hasMore) {
                    item(key = "leave_load_more", contentType = "load_more") {
                        LazyLoadMoreFooter(
                            shownCount = pagedRequests.size,
                            totalCount = filteredRequests.size,
                            itemLabel = "izin",
                            onLoadMore = { pagination.loadMore() },
                            testTag = "leave_requests_load_more_footer"
                        )
                    }
                }
            }
        }
    }

    selectedRequestDetail?.let { req ->
        LeaveRequestDetailDialog(
            request = req,
            deadlineEval = evaluationsById[req.id],
            canApprove = currentUser.role.canApproveLeaves,
            onDismiss = { selectedRequestDetail = null },
            onUpdateStatus = { status, notes ->
                onUpdateLeaveStatus(req.id, status, notes)
                selectedRequestDetail = null
            },
            onMarkReturned = {
                onMarkLeaveReturned(req.id)
                selectedRequestDetail = null
            },
            onRecordOverstayToTakziran = { overdueMins ->
                onRecordOverstayToTakziran(req, overdueMins)
                selectedRequestDetail = null
            }
        )
    }
}

@Composable
fun LeaveRequestCard(
    request: LeaveRequest,
    deadlineEval: LeaveDeadlineEvaluation? = null,
    canApprove: Boolean,
    onClick: () -> Unit = {},
    onUpdateStatus: (LeaveStatus, String?) -> Unit,
    onMarkReturned: () -> Unit = {},
    onRecordOverstayToTakziran: (Long) -> Unit = {}
) {
    val isOverstay = deadlineEval?.returnStatus == LeaveReturnStatus.OVERSTAY
    val isReminder2h = deadlineEval?.returnStatus == LeaveReturnStatus.REMINDER_2_HOURS
    val isReturned = deadlineEval?.returnStatus == LeaveReturnStatus.RETURNED

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("leave_request_card_${request.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isOverstay) StatusErrorContainer.copy(alpha = 0.22f)
            else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = if (isOverstay) 1.5.dp else 1.dp,
            color = if (isOverstay) StatusError.copy(alpha = 0.8f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = request.studentName,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                val statusColor = when (request.status) {
                    LeaveStatus.APPROVED -> StatusSuccess
                    LeaveStatus.PENDING -> StatusWarning
                    LeaveStatus.REJECTED -> StatusError
                }
                val statusBg = when (request.status) {
                    LeaveStatus.APPROVED -> StatusSuccessContainer
                    LeaveStatus.PENDING -> StatusWarningContainer
                    LeaveStatus.REJECTED -> StatusErrorContainer
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = statusBg
                ) {
                    Text(
                        text = request.status.label,
                        color = statusColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        softWrap = false,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            if (isOverstay || isReminder2h || isReturned) {
                Spacer(modifier = Modifier.height(6.dp))
                val (badgeBg, badgeColor, badgeText, badgeIcon) = when {
                    isOverstay -> {
                        val overdueTxt = com.example.service.LeaveRequestNotificationService.formatDurationBadge(
                            deadlineEval?.overdueMinutes ?: 1L
                        )
                        listOf(
                            StatusError,
                            Color.White,
                            "OVERSTAY • Telat $overdueTxt",
                            Icons.Default.WarningAmber
                        )
                    }
                    isReminder2h -> {
                        val remTxt = com.example.service.LeaveRequestNotificationService.formatDurationBadge(
                            deadlineEval?.remainingMinutes ?: 1L
                        )
                        listOf(
                            StatusWarningContainer,
                            StatusWarning,
                            "Pengingat Batas Izin • Sisa $remTxt",
                            Icons.Default.Schedule
                        )
                    }
                    else -> listOf(
                        EmeraldContainer,
                        EmeraldPrimary,
                        "Santri Sudah Kembali ke Pondok",
                        Icons.Default.CheckCircle
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeBg as Color,
                    modifier = Modifier.testTag("leave_return_status_badge_${request.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = badgeIcon as androidx.compose.ui.graphics.vector.ImageVector,
                            contentDescription = badgeText as String,
                            tint = badgeColor as Color,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = badgeText,
                            color = badgeColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${request.leaveType} · Tujuan: ${request.destination}",
                fontWeight = FontWeight.SemiBold,
                color = EmeraldPrimary,
                fontSize = 12.sp
            )
            Text(
                text = "Periode: ${request.startDate} s.d ${request.endDate} (Diajukan: ${request.submissionDate})",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Alasan: \"${request.reason}\"",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (request.approvedBy != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Diproses: ${request.approvedBy} (${request.responseNotes ?: "Disetujui"})",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (request.status == LeaveStatus.REJECTED) StatusError else StatusSuccess
                )
            }

            if (canApprove && request.status == LeaveStatus.PENDING) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onUpdateStatus(LeaveStatus.REJECTED, "Izin belum memenuhi syarat.") },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("reject_leave_${request.id}"),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text("Tolak", fontSize = 11.sp, color = StatusError, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { onUpdateStatus(LeaveStatus.APPROVED, "Disetujui. Kembali tepat waktu.") },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("approve_leave_${request.id}"),
                        colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text("Setujui Izin", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else if (canApprove && request.status == LeaveStatus.APPROVED && !isReturned) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onMarkReturned,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("mark_leave_returned_${request.id}"),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp), tint = EmeraldPrimary)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Sudah Kembali", fontSize = 11.sp, color = EmeraldPrimary, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    if (isOverstay) {
                        Button(
                            onClick = { onRecordOverstayToTakziran(deadlineEval?.overdueMinutes ?: 60L) },
                            enabled = !request.isOverstayRecordedToTakziran,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("record_overstay_takziran_${request.id}"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StatusError,
                                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant
                            ),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.Gavel, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (request.isOverstayRecordedToTakziran) "Tercatat Takzir" else "Catat Takziran",
                                fontSize = 11.sp,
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

@Composable
fun LeaveRequestDetailDialog(
    request: LeaveRequest,
    deadlineEval: LeaveDeadlineEvaluation? = null,
    canApprove: Boolean,
    onDismiss: () -> Unit,
    onUpdateStatus: (LeaveStatus, String?) -> Unit,
    onMarkReturned: () -> Unit = {},
    onRecordOverstayToTakziran: (Long) -> Unit = {}
) {
    var notes by remember(request.id) {
        mutableStateOf(request.responseNotes ?: "Disetujui pengurus. Harap kembali ke pondok tepat waktu.")
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
                .testTag("leave_request_detail_dialog"),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Default.DepartureBoard,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Detail Pengajuan Izin",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup", modifier = Modifier.size(18.dp))
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(text = request.studentName, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                Text(
                    text = "${request.leaveType} • Tujuan: ${request.destination}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = EmeraldPrimary
                )
                Text(
                    text = "Tanggal Izin: ${request.startDate} s.d ${request.endDate}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Alasan: ${request.reason}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Status Saat Ini: ${request.status.label}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = when (request.status) {
                        LeaveStatus.APPROVED -> StatusSuccess
                        LeaveStatus.PENDING -> StatusWarning
                        LeaveStatus.REJECTED -> StatusError
                    }
                )

                if (deadlineEval != null && request.status == LeaveStatus.APPROVED) {
                    val statusLine = when (deadlineEval.returnStatus) {
                        LeaveReturnStatus.OVERSTAY -> "⚠️ OVERSTAY: Terlambat kembali ${com.example.service.LeaveRequestNotificationService.formatDurationBadge(deadlineEval.overdueMinutes)}"
                        LeaveReturnStatus.REMINDER_2_HOURS -> "⏰ Pengingat < 2 Jam: Sisa ${com.example.service.LeaveRequestNotificationService.formatDurationBadge(deadlineEval.remainingMinutes)}"
                        LeaveReturnStatus.RETURNED -> "✅ Santri telah dikonfirmasi kembali ke pondok"
                        LeaveReturnStatus.ON_TIME_SCHEDULED -> "Masa izin aktif sesuai jadwal"
                    }
                    Text(
                        text = statusLine,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = when (deadlineEval.returnStatus) {
                            LeaveReturnStatus.OVERSTAY -> StatusError
                            LeaveReturnStatus.REMINDER_2_HOURS -> StatusWarning
                            LeaveReturnStatus.RETURNED -> StatusSuccess
                            LeaveReturnStatus.ON_TIME_SCHEDULED -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }

                if (canApprove) {
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Catatan Keputusan Pengurus / Admin", fontSize = 11.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        maxLines = 2
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onUpdateStatus(LeaveStatus.REJECTED, notes.ifBlank { "Ditolak pengurus/admin." }) },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Tolak Izin", color = StatusError, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Button(
                            onClick = { onUpdateStatus(LeaveStatus.APPROVED, notes.ifBlank { "Disetujui pengurus/admin." }) },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Setujui Izin", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }

                    if (request.status == LeaveStatus.APPROVED && request.returnedAtMillis == null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onMarkReturned,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Konfirmasi Kembali", color = EmeraldPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                            if (deadlineEval?.returnStatus == LeaveReturnStatus.OVERSTAY) {
                                Button(
                                    onClick = { onRecordOverstayToTakziran(deadlineEval.overdueMinutes) },
                                    enabled = !request.isOverstayRecordedToTakziran,
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = if (request.isOverstayRecordedToTakziran) "Sudah Takzir" else "Catat Takziran",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Tutup", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun AddLeaveRequestDialog(
    currentUser: UserProfile,
    students: List<Student>,
    onDismiss: () -> Unit,
    onSave: (LeaveRequest) -> Unit
) {
    val defaultStudent = students.find { currentUser.linkedStudentId != null && it.id == currentUser.linkedStudentId }
        ?: students.find { it.id == currentUser.id }
        ?: students.find { currentUser.phone.isNotBlank() && it.guardianPhone == currentUser.phone }
        ?: if (currentUser.role != UserRole.GUARDIAN && currentUser.role != UserRole.STUDENT) students.firstOrNull() else null
    var selectedStudent by remember { mutableStateOf(defaultStudent) }
    var leaveType by remember { mutableStateOf("Izin Pulang Kampung") }
    var destination by remember { mutableStateOf("Timpik, Semarang") }
    var reason by remember { mutableStateOf("Acara keluarga dan silaturahmi kerabat.") }
    var startDate by remember { mutableStateOf("01 Nov 2026") }
    var endDate by remember { mutableStateOf("03 Nov 2026") }

    val leaveTypes = listOf("Izin Pulang Kampung", "Izin Berobat", "Izin Keperluan Keluarga", "Izin Lomba / Delegasi")

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
                .testTag("add_leave_request_dialog"),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Form Pengajuan Izin Santri",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Batal", modifier = Modifier.size(18.dp))
                    }
                }

                if (!currentUser.role.isPersonalScopeOnly && students.size > 1) {
                    Text("Pilih Santri:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(students, key = { it.id }) { st ->
                            val isSelected = selectedStudent?.id == st.id
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedStudent = st },
                                label = { Text(st.fullName, fontSize = 11.sp) }
                            )
                        }
                    }
                } else if (selectedStudent != null) {
                    Text(
                        text = "Santri: ${selectedStudent?.fullName} (${selectedStudent?.className})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EmeraldPrimary
                    )
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(leaveTypes, key = { it }) { type ->
                        FilterChip(
                            selected = leaveType == type,
                            onClick = { leaveType = type },
                            label = { Text(type, fontSize = 10.sp) }
                        )
                    }
                }

                OutlinedTextField(
                    value = leaveType,
                    onValueChange = { leaveType = it },
                    label = { Text("Jenis Izin", fontSize = 11.sp) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("leave_type_input"),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp)
                )

                OutlinedTextField(
                    value = destination,
                    onValueChange = { destination = it },
                    label = { Text("Tujuan / Kota", fontSize = 11.sp) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("leave_destination_input"),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startDate,
                        onValueChange = { startDate = it },
                        label = { Text("Tgl Keberangkatan", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp)
                    )
                    OutlinedTextField(
                        value = endDate,
                        onValueChange = { endDate = it },
                        label = { Text("Tgl Kembali", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp)
                    )
                }

                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Alasan Pengajuan", fontSize = 11.sp) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("leave_reason_input"),
                    maxLines = 2,
                    shape = RoundedCornerShape(10.dp)
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Batal")
                    }
                    Button(
                        onClick = {
                            val target = selectedStudent ?: return@Button
                            val nowStr = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
                            onSave(
                                LeaveRequest(
                                    id = "lev_" + UUID.randomUUID().toString().take(6),
                                    studentId = target.id,
                                    studentName = target.fullName,
                                    leaveType = leaveType.ifBlank { "Izin Santri" },
                                    reason = reason.ifBlank { "Keperluan keluarga" },
                                    startDate = startDate.ifBlank { nowStr },
                                    endDate = endDate.ifBlank { nowStr },
                                    destination = destination.ifBlank { "-" },
                                    status = LeaveStatus.PENDING,
                                    submissionDate = nowStr
                                )
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("submit_leave_request_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Kirim Izin", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
