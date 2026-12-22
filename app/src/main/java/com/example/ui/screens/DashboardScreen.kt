package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.MyLocation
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
import com.example.data.model.*
import com.example.service.*
import com.example.ui.MainNavigationTab
import com.example.ui.components.*
import com.example.ui.theme.AppVisualMode
import com.example.ui.theme.DanaBlue
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent

@Composable
fun DashboardScreen(
    currentUser: UserProfile,
    institution: InstitutionSettings,
    students: List<Student>,
    hafalanRecords: List<HafalanRecord>,
    attendanceRecords: List<AttendanceRecord>,
    madinAttendanceRecords: List<MadinAttendanceRecord> = emptyList(),
    schoolAttendanceRecords: List<SchoolAttendanceRecord> = emptyList(),
    invoices: List<Invoice>,
    leaveRequests: List<LeaveRequest>,
    announcements: List<Announcement>,
    pocketMoneyTransactions: List<PocketMoneyTransaction> = emptyList(),
    paymentProofs: List<PaymentProofSubmission> = emptyList(),
    receipts: List<Receipt> = emptyList(),
    healthRecords: List<HealthRecord> = emptyList(),
    disciplineViolations: List<DisciplineViolationItem> = emptyList(),
    madinSessions: List<MadinSession> = emptyList(),
    disciplineAchievements: List<DisciplineAchievementItem> = emptyList(),
    onRefreshAnnouncements: () -> Unit = {},
    onRefreshDiscipline: () -> Unit = {},
    autoSyncState: AutoSyncState = AutoSyncState(),
    onToggleAutoSync: (Boolean) -> Unit = {},
    onTriggerManualSync: () -> Unit = {},
    onOpenGlobalSearch: () -> Unit = {},
    onNavigateToTab: (MainNavigationTab) -> Unit,
    onOpenRoleSwitcher: () -> Unit,
    onPayInvoiceClick: (Invoice) -> Unit,
    onShowPaymentQr: (Student) -> Unit = {},
    onVerifyPaymentProof: (String, Boolean) -> Unit = { _, _ -> },
    onApproveAllPendingProofs: () -> Unit = {},
    onViewReceipt: (Receipt) -> Unit = {},
    onAddHafalanClick: () -> Unit,
    onRequestLeaveClick: () -> Unit,
    onAddNewStudentClick: () -> Unit = { onNavigateToTab(MainNavigationTab.STUDENTS) },
    onRecordPaymentClick: () -> Unit = { onNavigateToTab(MainNavigationTab.FINANCE) },
    onOpenSyahriyahClick: () -> Unit = onRecordPaymentClick,
    onOpenArrearsClick: () -> Unit = onRecordPaymentClick,
    onOpenPocketMoneyClick: () -> Unit = { onNavigateToTab(MainNavigationTab.FINANCE) },
    onOpenVerifyProofClick: () -> Unit = { onNavigateToTab(MainNavigationTab.FINANCE) },
    onOpenReceiptsClick: () -> Unit = onOpenVerifyProofClick,
    onOpenLeaveRequests: () -> Unit = { onNavigateToTab(MainNavigationTab.ATTENDANCE) },
    onOpenCredentialManager: () -> Unit = {},
    onOpenFirestoreAccountDialog: () -> Unit = {},
    geminiUiState: GeminiAiUiState = GeminiAiUiState.Idle,
    onGenerateInsights: () -> Unit = {},
    aiSnapshot: PesantrenAiSnapshot? = null,
    activeAiAnalysisType: AiDashboardAnalysisType = AiDashboardAnalysisType.EXECUTIVE_BRIEFING,
    onRunAiAnalysis: (AiDashboardAnalysisType, String) -> Unit = { _, _ -> },
    onClearAiState: () -> Unit = {},
    predictiveInsightState: PredictiveInsightUiState = PredictiveInsightUiState.Idle,
    predictiveInsightFocus: PredictiveInsightFocus = PredictiveInsightFocus.COMBINED,
    historicalInsightSummary: HistoricalAttendanceAndFinanceSummary? = null,
    onSelectPredictiveFocus: (PredictiveInsightFocus) -> Unit = {},
    onGeneratePredictiveInsight: (PredictiveInsightFocus) -> Unit = {},
    onClearPredictiveInsight: () -> Unit = {},
    aiSectionContent: (@Composable (PesantrenAiSnapshot) -> Unit)? = null,
    mudikFleets: List<MudikFleet> = emptyList(),
    persistedWidgetConfigs: List<SuperAdminWidgetConfig> = emptyList(),
    onUpdateWidgetConfigs: (List<SuperAdminWidgetConfig>) -> Unit = {},
    onSelectVisualMode: (AppVisualMode) -> Unit = {}
) {
    val context = LocalContext.current
    var showBroadcastDialog by remember { mutableStateOf(false) }
    var broadcastCategory by remember { mutableStateOf(WaNotificationCategory.PENGUMUMAN_UMUM) }
    var selectedAchievementForDetail by remember { mutableStateOf<DisciplineAchievementItem?>(null) }

    val pendingPaymentsAmount = remember(invoices) {
        invoices.filter { it.status == InvoiceStatus.BELUM_LUNAS }.sumOf { it.remainingBalance }
    }
    val pocketMoneyBalance = remember(students, pocketMoneyTransactions) {
        val activeTxs = pocketMoneyTransactions.filterActivePocketMoneyCycle()
        val studentsWithActiveIn = HashSet<String>(activeTxs.size)
        var inAmt = 0L
        var outAmt = 0L
        for (tx in activeTxs) {
            if (tx.type == PocketMoneyType.IN) {
                studentsWithActiveIn.add(tx.studentId)
                inAmt += tx.amount
            } else {
                outAmt += tx.amount
            }
        }
        var unseededStudentBal = 0L
        for (st in students) {
            if (st.id !in studentsWithActiveIn && st.pocketMoney > 0L) {
                unseededStudentBal += st.pocketMoney
            }
        }
        (inAmt + unseededStudentBal - outAmt).coerceAtLeast(0L)
    }
    val putraCount = remember(students) { students.count { it.gender == Gender.PUTRA } }
    val putriCount = remember(students) { students.count { it.gender == Gender.PUTRI } }
    val approachingDueCount = remember(invoices) { invoices.count { it.isApproachingDueDate } }
    val pendingLeavesCount = remember(leaveRequests) { leaveRequests.count { it.status == LeaveStatus.PENDING } }
    val liveMudikFleets = remember(mudikFleets) { mudikFleets.filter { it.isGpsLive } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("dashboard_screen")
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "hero") {
                RoleWelcomeHero(
                    currentUser = currentUser,
                    institution = institution,
                    onOpenRoleSwitcher = onOpenRoleSwitcher,
                    onSelectVisualMode = onSelectVisualMode
                )
            }

            item(key = "modules_hub") {
                RoleResponsiveModulesHubCard(
                    currentUser = currentUser,
                    onNavigateToTab = onNavigateToTab,
                    onOpenRoleSwitcher = onOpenRoleSwitcher
                )
            }

            item(key = "analytics_dashboard_banner") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onNavigateToTab(MainNavigationTab.ANALYTICS_DASHBOARD) }
                        .testTag("dashboard_open_analytics_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, DanaBlue.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(DanaBlue.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.BarChart,
                                    contentDescription = "Grafik Statistik Presensi & Pembayaran",
                                    tint = DanaBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Statistik Presensi & Pembayaran",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = GoldAccent.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = "Recharts",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = GoldAccent,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "Visualisasi grafik kehadiran, tagihan & uang saku live Firestore",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Buka Dashboard Statistik",
                            tint = DanaBlue,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (liveMudikFleets.isNotEmpty()) {
                item(key = "live_mudik_banner") {
                    val primaryFleet = liveMudikFleets.first()
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onNavigateToTab(MainNavigationTab.MUDIK_MANAGEMENT) }
                            .testTag("dashboard_live_mudik_gps_banner"),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = EmeraldContainer.copy(alpha = 0.7f)),
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier.size(34.dp).clip(CircleShape).background(EmeraldPrimary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.MyLocation, contentDescription = "GPS Armada Live", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("● ${liveMudikFleets.size} Armada Mudik GPS Live", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, color = EmeraldPrimary, maxLines = 1)
                                    Text("${primaryFleet.namaArmada} • ${primaryFleet.currentCheckpoint.ifBlank { primaryFleet.statusKeberangkatan.label }}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Text("Lacak", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                        }
                    }
                }
            }

            item(key = "unified_ai_summary") {
                val resolvedSnapshot = aiSnapshot ?: remember(
                    currentUser,
                    students,
                    invoices,
                    hafalanRecords,
                    attendanceRecords,
                    pocketMoneyTransactions,
                    healthRecords,
                    disciplineViolations,
                    mudikFleets
                ) {
                    PesantrenAiSnapshot(
                        userRoleTitle = currentUser.role.title,
                        userName = currentUser.name.ifBlank { "Pengguna" },
                        totalStudents = students.size,
                        putraCount = putraCount,
                        putriCount = putriCount,
                        totalInvoices = invoices.size,
                        unpaidInvoicesCount = invoices.count { it.status == InvoiceStatus.BELUM_LUNAS },
                        totalPaidAmount = invoices.sumOf { it.paidAmount },
                        totalUnpaidAmount = pendingPaymentsAmount,
                        overdueInvoicesCount = approachingDueCount,
                        pocketMoneyNetBalance = pocketMoneyBalance,
                        recentTransactionsCount = pocketMoneyTransactions.size,
                        totalHafalanRecords = hafalanRecords.size,
                        approvedHafalanCount = hafalanRecords.count { it.status == HafalanStatus.APPROVED },
                        averageCurrentJuz = if (students.isNotEmpty()) students.map { it.currentJuz }.average() else 0.0,
                        attendanceRecordsCount = attendanceRecords.size,
                        absentOrAlphaCount = attendanceRecords.count { it.status != AttendanceStatus.HADIR },
                        activeHealthCasesCount = healthRecords.count { it.status != HealthStatus.PULANG_KE_ASRAMA },
                        disciplineViolationPointsTotal = disciplineViolations.sumOf { it.points },
                        liveMudikFleetsCount = liveMudikFleets.size
                    )
                }

                if (aiSectionContent != null) {
                    aiSectionContent(resolvedSnapshot)
                } else {
                    UnifiedAiSummaryCard(
                        currentUser = currentUser,
                        snapshot = resolvedSnapshot,
                        geminiUiState = geminiUiState,
                        activeAnalysisType = activeAiAnalysisType,
                        onRunAnalysis = onRunAiAnalysis,
                        onClearAiState = onClearAiState,
                        historicalSummary = historicalInsightSummary,
                        predictiveState = predictiveInsightState,
                        activePredictiveFocus = predictiveInsightFocus,
                        onSelectPredictiveFocus = onSelectPredictiveFocus,
                        onGeneratePredictiveInsight = onGeneratePredictiveInsight,
                        onClearPredictiveInsight = onClearPredictiveInsight
                    )
                }
            }

            if (currentUser.role != UserRole.STUDENT_OFFICER) {
                item(key = "role_section_${currentUser.role.name}") {
                    when (currentUser.role) {
                        UserRole.SUPER_ADMIN -> SuperAdminDashboardSection(
                            totalStudents = students.size,
                            pendingLeaves = pendingLeavesCount,
                            totalInvoices = invoices.size,
                            onOpenCredentialManager = onOpenCredentialManager,
                            onOpenLeaveRequests = onOpenLeaveRequests,
                            onRequestLeaveClick = onRequestLeaveClick,
                            onNavigateToTab = onNavigateToTab
                        )
                        UserRole.ADMIN -> AdminDashboardSection(
                            students = students,
                            pendingLeaves = pendingLeavesCount,
                            onOpenLeaveRequests = onOpenLeaveRequests,
                            onRequestLeaveClick = onRequestLeaveClick,
                            onAddNewStudentClick = onAddNewStudentClick,
                            onNavigateToTab = onNavigateToTab
                        )
                        UserRole.TEACHER -> TeacherDashboardSection(
                            hafalanRecords = hafalanRecords,
                            onNavigateToTab = onNavigateToTab,
                            onAddHafalanClick = onAddHafalanClick
                        )
                        UserRole.TREASURER -> TreasurerDashboardSection(
                            students = students,
                            invoices = invoices,
                            paymentProofs = paymentProofs,
                            receipts = receipts,
                            pocketMoneyTransactions = pocketMoneyTransactions,
                            onShowPaymentQr = onShowPaymentQr,
                            onVerifyPaymentProof = onVerifyPaymentProof,
                            onApproveAllPendingProofs = onApproveAllPendingProofs,
                            onViewReceipt = onViewReceipt,
                            onAddNewStudentClick = onAddNewStudentClick,
                            onOpenGeneralNotification = {
                                broadcastCategory = WaNotificationCategory.PENGUMUMAN_UMUM
                                showBroadcastDialog = true
                            },
                            onOpenSyahriyah = onOpenSyahriyahClick,
                            onOpenArrears = onOpenArrearsClick,
                            onOpenPocketMoney = onOpenPocketMoneyClick,
                            onOpenVerifyProof = onOpenVerifyProofClick,
                            onOpenReceipts = onOpenReceiptsClick,
                            onNavigateToTab = onNavigateToTab
                        )
                        UserRole.GUARDIAN -> GuardianDashboardSection(
                            currentUser = currentUser,
                            students = students,
                            hafalanRecords = hafalanRecords,
                            invoices = invoices,
                            onPayInvoiceClick = onPayInvoiceClick,
                            onShowPaymentQr = onShowPaymentQr,
                            onRequestLeaveClick = onRequestLeaveClick,
                            onNavigateToTab = onNavigateToTab
                        )
                        UserRole.STUDENT -> StudentDashboardSection(
                            currentUser = currentUser,
                            students = students,
                            hafalanRecords = hafalanRecords,
                            attendanceRecords = attendanceRecords,
                            madinAttendanceRecords = madinAttendanceRecords,
                            schoolAttendanceRecords = schoolAttendanceRecords,
                            madinSessions = madinSessions,
                            announcements = announcements,
                            disciplineViolations = disciplineViolations,
                            disciplineAchievements = disciplineAchievements,
                            onRefreshAnnouncements = onRefreshAnnouncements,
                            onRefreshDiscipline = onRefreshDiscipline,
                            onRequestLeaveClick = onRequestLeaveClick,
                            onNavigateToTab = onNavigateToTab
                        )
                        UserRole.DIRECTOR -> DirectorDashboardSection(
                            students = students,
                            hafalanRecords = hafalanRecords,
                            invoices = invoices,
                            onNavigateToTab = onNavigateToTab
                        )
                        UserRole.STUDENT_OFFICER -> Unit
                    }
                }
            }
        }

        DashboardQuickActionFab(
            currentUser = currentUser,
            onAddNewSantri = onAddNewStudentClick,
            onRecordPayment = onRecordPaymentClick,
            onCreatePermissionSlip = onRequestLeaveClick,
            onAddHafalan = onAddHafalanClick,
            onGeneralNotification = {
                broadcastCategory = WaNotificationCategory.PENGUMUMAN_UMUM
                showBroadcastDialog = true
            },
            onSyahriyahClick = onOpenSyahriyahClick,
            onArrearsClick = onOpenArrearsClick,
            onPocketMoneyClick = onOpenPocketMoneyClick,
            onVerifyProofClick = onOpenVerifyProofClick,
            modifier = Modifier.align(Alignment.BottomEnd)
        )

        if (showBroadcastDialog) {
            BulkWhatsAppBroadcastDialog(
                invoices = invoices,
                students = students,
                pocketMoneyTransactions = pocketMoneyTransactions,
                initialCategory = broadcastCategory,
                onDismiss = { showBroadcastDialog = false },
                onBroadcastCompleted = { count ->
                    showBroadcastDialog = false
                    Toast.makeText(context, "Pemberitahuan berhasil dikirim ke $count Wali Santri!", Toast.LENGTH_SHORT).show()
                }
            )
        }

        selectedAchievementForDetail?.let { achievement ->
            AchievementDetailDialog(
                achievement = achievement,
                onDismiss = { selectedAchievementForDetail = null }
            )
        }
    }
}
