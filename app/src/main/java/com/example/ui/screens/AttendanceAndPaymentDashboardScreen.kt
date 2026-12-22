package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.SimpRepository
import com.example.ui.MainNavigationTab
import com.example.ui.analytics.AnalyticsGenderFilter
import com.example.ui.analytics.AnalyticsTimeRange
import com.example.ui.analytics.AttendanceAndPaymentDashboardStats
import com.example.ui.analytics.AttendanceAndPaymentStatsAggregator
import com.example.ui.analytics.AttendanceSourceChannel
import com.example.ui.analytics.StudentAttentionItem
import com.example.ui.components.AttendanceRechartsBarAndTrendCard
import com.example.ui.components.PaymentRechartsComboAndDonutCard
import com.example.ui.theme.*
import java.util.Locale

@Composable
fun AttendanceAndPaymentDashboardScreen(
    currentUser: UserProfile,
    students: List<Student>,
    attendanceRecords: List<AttendanceRecord>,
    madinAttendanceRecords: List<MadinAttendanceRecord>,
    schoolAttendanceRecords: List<SchoolAttendanceRecord>,
    invoices: List<Invoice>,
    paymentProofs: List<PaymentProofSubmission>,
    pocketMoneyTransactions: List<PocketMoneyTransaction>,
    autoSyncState: AutoSyncState,
    isDeviceOnline: Boolean,
    pendingSyncCount: Int,
    onTriggerManualSync: () -> Unit,
    onNavigateToTab: (MainNavigationTab) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isPersonalScope = currentUser.role == UserRole.GUARDIAN || currentUser.role == UserRole.STUDENT
    var selectedTimeRange by remember { mutableStateOf(AnalyticsTimeRange.ALL) }
    var selectedGender by remember { mutableStateOf(AnalyticsGenderFilter.ALL) }
    var selectedChannel by remember { mutableStateOf(AttendanceSourceChannel.ALL) }

    val scopeLabel = remember(isPersonalScope, students) {
        if (isPersonalScope) {
            students.firstOrNull()?.fullName?.let { "Ananda $it" } ?: "Data Santri Pribadi"
        } else {
            "Seluruh Santri Pondok (${students.size})"
        }
    }

    val stats = remember(
        scopeLabel,
        isPersonalScope,
        students,
        attendanceRecords,
        madinAttendanceRecords,
        schoolAttendanceRecords,
        invoices,
        paymentProofs,
        pocketMoneyTransactions,
        selectedTimeRange,
        selectedGender,
        selectedChannel
    ) {
        AttendanceAndPaymentStatsAggregator.aggregate(
            scopeLabel = scopeLabel,
            isPersonalScope = isPersonalScope,
            students = students,
            attendanceRecords = attendanceRecords,
            madinAttendanceRecords = madinAttendanceRecords,
            schoolAttendanceRecords = schoolAttendanceRecords,
            invoices = invoices,
            paymentProofs = paymentProofs,
            pocketMoneyTransactions = pocketMoneyTransactions,
            timeRange = selectedTimeRange,
            genderFilter = if (isPersonalScope) AnalyticsGenderFilter.ALL else selectedGender,
            attendanceChannel = selectedChannel
        )
    }

    val isSyncing = autoSyncState.status == AutoSyncStatus.SYNCING

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("analytics_dashboard_screen"),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Hero & Firestore Sync Status Header
        item(key = "analytics_hero_header") {
            AnalyticsDashboardHeroCard(
                scopeLabel = scopeLabel,
                autoSyncState = autoSyncState,
                isDeviceOnline = isDeviceOnline,
                pendingSyncCount = pendingSyncCount,
                isSyncing = isSyncing,
                onTriggerManualSync = onTriggerManualSync,
                onNavigateBack = onNavigateBack
            )
        }

        // 2. Interactive Filter Controls
        item(key = "analytics_filters") {
            AnalyticsFilterControlsCard(
                isPersonalScope = isPersonalScope,
                selectedTimeRange = selectedTimeRange,
                onSelectTimeRange = { selectedTimeRange = it },
                selectedGender = selectedGender,
                onSelectGender = { selectedGender = it },
                selectedChannel = selectedChannel,
                onSelectChannel = { selectedChannel = it }
            )
        }

        // 3. Adaptive KPI Summary Grid
        item(key = "analytics_kpi_grid") {
            AnalyticsKpiGridSection(
                stats = stats,
                isPersonalScope = isPersonalScope,
                onOpenAttendance = { onNavigateToTab(MainNavigationTab.ATTENDANCE) },
                onOpenFinance = {
                    if (isPersonalScope) {
                        onNavigateToTab(MainNavigationTab.BILLING_PROOF)
                    } else if (currentUser.role == UserRole.TREASURER ||
                        currentUser.role == UserRole.SUPER_ADMIN ||
                        currentUser.role == UserRole.DIRECTOR ||
                        currentUser.role == UserRole.STUDENT_OFFICER
                    ) {
                        onNavigateToTab(MainNavigationTab.FINANCE)
                    } else {
                        onNavigateToTab(MainNavigationTab.REPORTS)
                    }
                }
            )
        }

        // 4. Attendance Recharts Visualization
        item(key = "attendance_recharts_section") {
            AttendanceRechartsBarAndTrendCard(stats = stats)
        }

        // 5. Payment & Pocket Money Recharts Visualization
        item(key = "payment_recharts_section") {
            PaymentRechartsComboAndDonutCard(stats = stats)
        }

        // 6. Students Needing Attention (Absences / Overdue Payments)
        item(key = "students_attention_section") {
            StudentsAttentionSummaryCard(
                items = stats.studentsNeedingAttention,
                isPersonalScope = isPersonalScope,
                onOpenAttendance = { onNavigateToTab(MainNavigationTab.ATTENDANCE) },
                onOpenPayments = {
                    if (isPersonalScope) {
                        onNavigateToTab(MainNavigationTab.BILLING_PROOF)
                    } else if (currentUser.role == UserRole.TREASURER ||
                        currentUser.role == UserRole.SUPER_ADMIN ||
                        currentUser.role == UserRole.DIRECTOR ||
                        currentUser.role == UserRole.STUDENT_OFFICER
                    ) {
                        onNavigateToTab(MainNavigationTab.FINANCE)
                    } else {
                        onNavigateToTab(MainNavigationTab.REPORTS)
                    }
                }
            )
        }
    }
}

@Composable
private fun AnalyticsDashboardHeroCard(
    scopeLabel: String,
    autoSyncState: AutoSyncState,
    isDeviceOnline: Boolean,
    pendingSyncCount: Int,
    isSyncing: Boolean,
    onTriggerManualSync: () -> Unit,
    onNavigateBack: () -> Unit
) {
    val visualMode = LocalAppVisualMode.current
    val heroBrush = rememberHeroCardBrush(visualMode)
    val statusBadgeColor = when {
        !isDeviceOnline -> StatusError
        autoSyncState.status == AutoSyncStatus.SYNCED -> StatusDeductedGreen
        isSyncing -> GoldAccent
        else -> DanaBlue
    }
    val statusText = when {
        !isDeviceOnline -> "Offline Cache (${pendingSyncCount} Antrean)"
        isSyncing -> "Menyinkronkan Firestore..."
        autoSyncState.status == AutoSyncStatus.SYNCED -> "Firestore Live • ${autoSyncState.lastSyncedAt}"
        else -> "Cache Lokal • Siap Sync"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("analytics_dashboard_hero_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(heroBrush)
                .background(Color.Black.copy(alpha = 0.28f))
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Dashboard Analitik Recharts",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Text(
                            text = "Presensi & Statistik Pembayaran • $scopeLabel",
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                            .testTag("analytics_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Tutup Dashboard Statistik",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = statusBadgeColor.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, statusBadgeColor.copy(alpha = 0.6f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (isDeviceOnline) Icons.Default.CloudDone else Icons.Default.CloudOff,
                                contentDescription = "Status Sinkronisasi Firestore",
                                tint = statusBadgeColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = statusText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = onTriggerManualSync,
                        enabled = !isSyncing,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = GoldAccent,
                            contentColor = Color(0xFF1F1600)
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("analytics_sync_firestore_button")
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = Color(0xFF1F1600)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Sync,
                                contentDescription = "Sinkronkan Data Firestore",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isSyncing) "Sync..." else "Refresh Cloud",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalyticsFilterControlsCard(
    isPersonalScope: Boolean,
    selectedTimeRange: AnalyticsTimeRange,
    onSelectTimeRange: (AnalyticsTimeRange) -> Unit,
    selectedGender: AnalyticsGenderFilter,
    onSelectGender: (AnalyticsGenderFilter) -> Unit,
    selectedChannel: AttendanceSourceChannel,
    onSelectChannel: (AttendanceSourceChannel) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("analytics_filter_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                Text(
                    text = "Filter Periode & Segmen",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!isPersonalScope) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        AnalyticsGenderFilter.entries.forEach { gender ->
                            val selected = gender == selectedGender
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectGender(gender) },
                                label = { Text(gender.label, fontSize = 11.sp) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("analytics_gender_${gender.name.lowercase()}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyberOrangePrimary,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(AnalyticsTimeRange.entries) { range ->
                    val selected = range == selectedTimeRange
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectTimeRange(range) },
                        leadingIcon = if (selected) {
                            {
                                Icon(
                                    imageVector = Icons.Default.Schedule,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        } else null,
                        label = { Text(range.label, fontSize = 11.sp) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("analytics_range_${range.name.lowercase()}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DanaBlue,
                            selectedLabelColor = Color.White,
                            selectedLeadingIconColor = Color.White
                        )
                    )
                }

                items(AttendanceSourceChannel.entries) { channel ->
                    val selected = channel == selectedChannel
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectChannel(channel) },
                        label = { Text(channel.label, fontSize = 11.sp) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("analytics_channel_${channel.name.lowercase()}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StatusDeductedGreen,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun AnalyticsKpiGridSection(
    stats: AttendanceAndPaymentDashboardStats,
    isPersonalScope: Boolean,
    onOpenAttendance: () -> Unit,
    onOpenFinance: () -> Unit
) {
    val absentOrLateTotal = stats.terlambatCount + stats.izinCount + stats.sakitCount + stats.alpaCount
    val kpiItems = remember(stats, absentOrLateTotal) {
        listOf(
            AnalyticsKpiData(
                title = "Kehadiran Santri",
                value = String.format(Locale.US, "%.1f%%", stats.attendanceRatePercent),
                subtitle = "${stats.hadirCount} dari ${stats.totalAttendanceRecords} sesi",
                icon = Icons.AutoMirrored.Filled.FactCheck,
                color = StatusDeductedGreen,
                tag = "kpi_attendance_rate",
                onClick = onOpenAttendance
            ),
            AnalyticsKpiData(
                title = "Absen & Telat",
                value = "$absentOrLateTotal Log",
                subtitle = "${stats.alpaCount} Alpa • ${stats.izinCount + stats.sakitCount} Izin/Sakit",
                icon = Icons.Default.WarningAmber,
                color = if (stats.alpaCount > 0) StatusError else GoldAccent,
                tag = "kpi_attendance_absences",
                onClick = onOpenAttendance
            ),
            AnalyticsKpiData(
                title = "Syahriyah Terbayar",
                value = SimpRepository.formatRupiah(stats.totalPaidAmount),
                subtitle = "${String.format(Locale.US, "%.0f%%", stats.collectionRatePercent)} (${stats.paidInvoicesCount}/${stats.totalInvoicesCount} lunas)",
                icon = Icons.Default.Verified,
                color = DanaBlue,
                tag = "kpi_payment_collected",
                onClick = onOpenFinance
            ),
            AnalyticsKpiData(
                title = if (isPersonalScope) "Tagihan Belum Lunas" else "Piutang & Verifikasi",
                value = SimpRepository.formatRupiah(stats.totalUnpaidAmount),
                subtitle = "${stats.overdueInvoicesCount} jatuh tempo • ${stats.pendingProofsCount} bukti pending",
                icon = Icons.Default.HourglassBottom,
                color = if (stats.overdueInvoicesCount > 0) StatusError else GoldAccent,
                tag = "kpi_payment_outstanding",
                onClick = onOpenFinance
            )
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 680.dp) 4 else 2
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            kpiItems.chunked(columns).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowItems.forEach { kpi ->
                        AnalyticsKpiCard(
                            data = kpi,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    repeat(columns - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

private data class AnalyticsKpiData(
    val title: String,
    val value: String,
    val subtitle: String,
    val icon: ImageVector,
    val color: Color,
    val tag: String,
    val onClick: () -> Unit
)

@Composable
private fun AnalyticsKpiCard(
    data: AnalyticsKpiData,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .defaultMinSize(minHeight = 104.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = data.onClick)
            .testTag(data.tag),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, data.color.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(data.color.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = data.icon,
                        contentDescription = data.title,
                        tint = data.color,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = data.value,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = data.title,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = data.color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = data.subtitle,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StudentsAttentionSummaryCard(
    items: List<StudentAttentionItem>,
    isPersonalScope: Boolean,
    onOpenAttendance: () -> Unit,
    onOpenPayments: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("analytics_attention_list_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isPersonalScope) "Ringkasan Tindak Lanjut Ananda" else "Santri Perlu Tindak Lanjut",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Prioritas berdasarkan tunggakan jatuh tempo & ketidakhadiran",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = onOpenAttendance,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("attention_open_attendance_button")
                    ) {
                        Text("Presensi", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onOpenPayments,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = DanaBlue),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("attention_open_payments_button")
                    ) {
                        Text("Keuangan", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (items.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StatusDeductedGreenContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, StatusDeductedGreen.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Semua Terkendali",
                            tint = StatusDeductedGreen
                        )
                        Column {
                            Text(
                                text = "Semua Presensi & Pembayaran Terkendali",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = StatusDeductedGreen
                            )
                            Text(
                                text = "Tidak ada tunggakan atau ketidakhadiran yang perlu tindak lanjut segera.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items.forEach { item ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = BorderStroke(
                            1.dp,
                            if (item.overdueCount > 0) StatusError.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        ),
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
                                Text(
                                    text = item.studentName,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${item.className} • Hadir ${String.format(Locale.US, "%.0f%%", item.attendanceRatePercent)} (${item.absencesCount} absen/telat)",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                if (item.unpaidAmount > 0L) {
                                    Text(
                                        text = SimpRepository.formatRupiah(item.unpaidAmount),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (item.overdueCount > 0) StatusError else GoldAccent
                                    )
                                    Text(
                                        text = if (item.overdueCount > 0) "${item.overdueCount} Jatuh Tempo" else "Belum Lunas",
                                        fontSize = 9.sp,
                                        color = if (item.overdueCount > 0) StatusError else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    Surface(shape = RoundedCornerShape(6.dp), color = StatusDeductedGreenContainer) {
                                        Text(
                                            text = "Tagihan Lunas",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = StatusDeductedGreen,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
