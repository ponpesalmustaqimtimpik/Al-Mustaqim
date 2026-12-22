package com.example.ui.navigation

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.InstitutionSettings
import com.example.data.model.LeaveStatus
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.AttendanceDisciplineRepository
import com.example.service.PesantrenAiSnapshot
import com.example.ui.MainNavigationTab
import com.example.ui.RoleNotificationGenerator
import com.example.ui.RoleNotificationItem
import com.example.ui.SimpUiState
import com.example.ui.SimpViewModel
import com.example.ui.allowedTabsForRole
import com.example.ui.components.UnifiedAiSummaryCard
import com.example.ui.screens.AdminAuditLogScreen
import com.example.ui.screens.AdminBackupScreen
import com.example.ui.screens.AdminMasterDataScreen
import com.example.ui.screens.AttendanceAndPaymentDashboardScreen
import com.example.ui.screens.DapurSantriScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DisciplinePointScreen
import com.example.ui.screens.DormManagementScreen
import com.example.ui.screens.EducationScreen
import com.example.ui.screens.FinanceBillingScreen
import com.example.ui.screens.HealthDeskScreen
import com.example.ui.screens.LaundryTrackerScreen
import com.example.ui.screens.MadinGradeInputScreen
import com.example.ui.screens.MudikManagementScreen
import com.example.ui.screens.NotificationSettingsScreen
import com.example.ui.screens.PemberitahuanScreen
import com.example.ui.screens.PiketAndSambanganScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SantriDashboardScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SuperAdminUserManagementScreen
import com.example.ui.screens.UnlinkedStudentProfileScreen
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Helper terisolasi untuk menghitung notifikasi peran secara asinkron di Dispatchers.Default.
 * Hanya dipanggil di Dialog Notifikasi dan Pengaturan Notifikasi — TIDAK di root SimpApp.
 */
@Composable
internal fun rememberScopedRoleNotifications(
    viewModel: SimpViewModel,
    currentUser: UserProfile
): List<RoleNotificationItem> {
    val students by viewModel.students.collectAsStateWithLifecycle()
    val leaveRequests by viewModel.leaveRequests.collectAsStateWithLifecycle()
    val paymentProofs by viewModel.paymentProofs.collectAsStateWithLifecycle()
    val invoices by viewModel.invoices.collectAsStateWithLifecycle()
    val healthRecords by viewModel.healthRecords.collectAsStateWithLifecycle()
    val hafalanRecords by viewModel.hafalanRecords.collectAsStateWithLifecycle()
    val disciplineViolations by viewModel.disciplineViolations.collectAsStateWithLifecycle()
    val laundryItems by viewModel.laundryItems.collectAsStateWithLifecycle()
    val pocketMoneyTransactions by viewModel.pocketMoneyTransactions.collectAsStateWithLifecycle()
    val rfidCards by viewModel.rfidCards.collectAsStateWithLifecycle()
    val managedUsers by viewModel.managedUsers.collectAsStateWithLifecycle()
    val autoFillSummaryHistory by viewModel.autoFillSummaryHistory.collectAsStateWithLifecycle()
    val readNotificationIds by RoleNotificationGenerator.readNotificationIds.collectAsStateWithLifecycle()
    val disabledRoleCategoryKeys by RoleNotificationGenerator.disabledRoleCategoryKeys.collectAsStateWithLifecycle()
    val attendanceNotifications by viewModel.attendanceNotifications.collectAsStateWithLifecycle()
    val attendanceNotifEnabled by viewModel.attendanceNotifEnabled.collectAsStateWithLifecycle()
    val attendanceNotifFilterMode by viewModel.attendanceNotifFilterMode.collectAsStateWithLifecycle()
    val pocketMoneyNotifications by viewModel.pocketMoneyNotifications.collectAsStateWithLifecycle()
    val disciplineNotifications by viewModel.disciplineNotifications.collectAsStateWithLifecycle()

    val roleNotifications by produceState<List<RoleNotificationItem>>(
        initialValue = emptyList(),
        currentUser,
        students,
        leaveRequests,
        paymentProofs,
        invoices,
        healthRecords,
        hafalanRecords,
        disciplineViolations,
        laundryItems,
        pocketMoneyTransactions,
        rfidCards,
        managedUsers,
        autoFillSummaryHistory,
        readNotificationIds,
        disabledRoleCategoryKeys,
        attendanceNotifications,
        attendanceNotifEnabled,
        attendanceNotifFilterMode,
        pocketMoneyNotifications,
        disciplineNotifications
    ) {
        kotlinx.coroutines.delay(150L)
        value = withContext(Dispatchers.Default) {
            try {
                RoleNotificationGenerator.buildNotificationsForUser(
                    user = currentUser,
                    students = students,
                    leaveRequests = leaveRequests,
                    paymentProofs = paymentProofs,
                    invoices = invoices,
                    healthRecords = healthRecords,
                    hafalanRecords = hafalanRecords,
                    disciplineViolations = disciplineViolations,
                    laundryItems = laundryItems,
                    pocketMoneyTransactions = pocketMoneyTransactions,
                    rfidCards = rfidCards,
                    managedUsers = managedUsers,
                    autoFillSummaries = autoFillSummaryHistory,
                    readIdsOverride = readNotificationIds,
                    attendanceNotifications = attendanceNotifications,
                    pocketMoneyNotifications = pocketMoneyNotifications,
                    disciplineNotifications = disciplineNotifications,
                    disabledCategoryKeysOverride = disabledRoleCategoryKeys
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                emptyList()
            }
        }
    }
    return roleNotifications
}

/**
 * Grafik navigasi utama per tab aktif.
 * Setiap cabang tab hanya memantau StateFlow yang benar-benar diperlukan oleh layar tersebut
 * agar rekomposisi tetap terisolasi dan ringan.
 */
@Composable
fun SimpNavGraph(
    uiState: SimpUiState,
    currentUser: UserProfile,
    institution: InstitutionSettings,
    viewModel: SimpViewModel,
    context: Context
) {
    val allowedTabs = remember(currentUser.role) { allowedTabsForRole(currentUser.role) }
    val effectiveTab = if (uiState.currentTab in allowedTabs) {
        uiState.currentTab
    } else {
        MainNavigationTab.DASHBOARD
    }
    LaunchedEffect(currentUser.role, uiState.currentTab) {
        if (uiState.currentTab !in allowedTabs) {
            viewModel.enforceActiveRoleRouteAccess(currentUser)
        }
    }

    when (effectiveTab) {
        MainNavigationTab.DASHBOARD -> DashboardTabHost(
            currentUser = currentUser,
            institution = institution,
            viewModel = viewModel,
            context = context
        )
        MainNavigationTab.STUDENTS -> StudentsTabHost(
            currentUser = currentUser,
            institution = institution,
            uiState = uiState,
            viewModel = viewModel,
            context = context
        )
        MainNavigationTab.EDUCATION -> EducationTabHost(
            currentUser = currentUser,
            uiState = uiState,
            viewModel = viewModel
        )
        MainNavigationTab.ATTENDANCE -> AttendanceTabHost(
            currentUser = currentUser,
            institution = institution,
            uiState = uiState,
            viewModel = viewModel
        )
        MainNavigationTab.FINANCE -> FinanceScreenTabHost(
            currentUser = currentUser,
            uiState = uiState,
            viewModel = viewModel
        )
        MainNavigationTab.HEALTH_DESK -> HealthDeskTabHost(
            currentUser = currentUser,
            viewModel = viewModel
        )
        MainNavigationTab.DISCIPLINE -> DisciplineTabHost(
            currentUser = currentUser,
            uiState = uiState,
            viewModel = viewModel
        )
        MainNavigationTab.LAUNDRY -> LaundryTabHost(
            currentUser = currentUser,
            viewModel = viewModel
        )
        MainNavigationTab.PIKET_SAMBANGAN -> PiketSambanganTabHost(
            currentUser = currentUser,
            institution = institution,
            viewModel = viewModel
        )
        MainNavigationTab.BILLING_PROOF -> BillingProofTabHost(
            currentUser = currentUser,
            viewModel = viewModel
        )
        MainNavigationTab.NOTIFICATION_SETTINGS -> NotificationSettingsTabHost(
            currentUser = currentUser,
            viewModel = viewModel,
            context = context
        )
        MainNavigationTab.ANNOUNCEMENTS -> PemberitahuanTabHost(
            currentUser = currentUser,
            viewModel = viewModel
        )
        MainNavigationTab.ADMIN_MASTER_DATA -> AdminMasterDataTabHost(
            currentUser = currentUser,
            viewModel = viewModel,
            context = context
        )
        MainNavigationTab.ADMIN_AUDIT_LOG -> AdminAuditLogTabHost(
            currentUser = currentUser,
            viewModel = viewModel
        )
        MainNavigationTab.ADMIN_BACKUP -> AdminBackupTabHost(
            currentUser = currentUser,
            viewModel = viewModel,
            context = context
        )
        MainNavigationTab.SUPER_ADMIN_USER_MANAGEMENT -> SuperAdminUsersTabHost(
            currentUser = currentUser,
            viewModel = viewModel
        )
        MainNavigationTab.REPORTS -> ReportsTabHost(
            currentUser = currentUser,
            institution = institution,
            viewModel = viewModel
        )
        MainNavigationTab.SETTINGS -> SettingsTabHost(
            currentUser = currentUser,
            institution = institution,
            uiState = uiState,
            viewModel = viewModel,
            context = context
        )
        MainNavigationTab.DORMITORY -> DormitoryTabHost(
            currentUser = currentUser,
            viewModel = viewModel
        )
        MainNavigationTab.MADIN_EVALUATION -> MadinEvaluationTabHost(
            currentUser = currentUser,
            viewModel = viewModel
        )
        MainNavigationTab.MUDIK_MANAGEMENT -> MudikManagementTabHost(
            currentUser = currentUser,
            institution = institution,
            viewModel = viewModel,
            context = context
        )
        MainNavigationTab.DAPUR_SANTRI -> DapurSantriScreen(
            onSyncToFinanceAndCloud = { dapurState, explicitFeedback ->
                viewModel.syncDapurSantriToCashbookAndCloud(
                    context = context,
                    dapurState = dapurState,
                    showFeedback = explicitFeedback
                )
            }
        )
        MainNavigationTab.ANALYTICS_DASHBOARD -> AnalyticsDashboardTabHost(
            currentUser = currentUser,
            viewModel = viewModel,
            context = context
        )
        MainNavigationTab.PPDB -> PpdbTabHost(
            currentUser = currentUser,
            viewModel = viewModel,
            context = context
        )
    }
}

@Composable
private fun DashboardTabHost(
    currentUser: UserProfile,
    institution: InstitutionSettings,
    viewModel: SimpViewModel,
    context: Context
) {
    val students by viewModel.students.collectAsStateWithLifecycle()
    val hafalanRecords by viewModel.hafalanRecords.collectAsStateWithLifecycle()
    val attendanceRecords by viewModel.attendanceRecords.collectAsStateWithLifecycle()
    val madinAttendanceRecords by viewModel.madinAttendanceRecords.collectAsStateWithLifecycle()
    val schoolAttendanceRecords by viewModel.schoolAttendanceRecords.collectAsStateWithLifecycle()
    val announcements by viewModel.announcements.collectAsStateWithLifecycle()
    val disciplineAchievements by viewModel.disciplineAchievements.collectAsStateWithLifecycle()

    if (currentUser.role == UserRole.STUDENT) {
        val madinSessions by viewModel.madinSessions.collectAsStateWithLifecycle()
        val disciplineViolations by viewModel.disciplineViolations.collectAsStateWithLifecycle()
        val studentProfile = remember(students, currentUser) {
            students.find { currentUser.linkedStudentId != null && it.id == currentUser.linkedStudentId }
                ?: students.find { it.id == currentUser.id }
                ?: students.find { currentUser.phone.isNotBlank() && it.guardianPhone == currentUser.phone }
        }
        if (studentProfile != null) {
            val discSummary = remember(studentProfile.id, disciplineViolations, disciplineAchievements) {
                viewModel.getStudentDisciplineSummary(studentProfile.id)
            }
            SantriDashboardScreen(
                currentUser = currentUser,
                students = students,
                student = studentProfile,
                hafalanRecords = hafalanRecords,
                attendanceRecords = attendanceRecords,
                madinAttendanceRecords = madinAttendanceRecords,
                schoolAttendanceRecords = schoolAttendanceRecords,
                madinSessions = madinSessions,
                announcements = announcements,
                disciplineViolations = disciplineViolations,
                disciplineAchievements = disciplineAchievements,
                disciplineSummary = discSummary,
                onRefreshAnnouncements = { viewModel.refreshAnnouncementsFromFirestore() },
                onRefreshDiscipline = { viewModel.refreshDisciplineFromFirestore() },
                onRequestLeaveClick = { viewModel.setLeaveRequestDialog(true) },
                onNavigateToTab = { viewModel.setTab(it) }
            )
        } else {
            UnlinkedStudentProfileScreen(
                currentUser = currentUser,
                onNavigateToTab = { viewModel.setTab(it) }
            )
        }
    } else {
        val invoices by viewModel.invoices.collectAsStateWithLifecycle()
        val leaveRequests by viewModel.leaveRequests.collectAsStateWithLifecycle()
        val pocketMoneyTransactions by viewModel.pocketMoneyTransactions.collectAsStateWithLifecycle()
        val paymentProofs by viewModel.paymentProofs.collectAsStateWithLifecycle()
        val receipts by viewModel.receipts.collectAsStateWithLifecycle()
        val mudikFleets by viewModel.mudikFleets.collectAsStateWithLifecycle()
        val healthRecords by viewModel.healthRecords.collectAsStateWithLifecycle()
        val disciplineViolations by viewModel.disciplineViolations.collectAsStateWithLifecycle()
        val madinSessions by viewModel.madinSessions.collectAsStateWithLifecycle()
        val superAdminWidgetConfigs by viewModel.superAdminWidgetConfigs.collectAsStateWithLifecycle()
        val aiSnapshot by viewModel.dashboardAiSnapshot.collectAsStateWithLifecycle()

        DashboardScreen(
            currentUser = currentUser,
            institution = institution,
            students = students,
            hafalanRecords = hafalanRecords,
            attendanceRecords = attendanceRecords,
            madinAttendanceRecords = madinAttendanceRecords,
            schoolAttendanceRecords = schoolAttendanceRecords,
            invoices = invoices,
            leaveRequests = leaveRequests,
            announcements = announcements,
            pocketMoneyTransactions = pocketMoneyTransactions,
            paymentProofs = paymentProofs,
            receipts = receipts,
            healthRecords = healthRecords,
            disciplineViolations = disciplineViolations,
            madinSessions = madinSessions,
            disciplineAchievements = disciplineAchievements,
            onRefreshAnnouncements = { viewModel.refreshAnnouncementsFromFirestore() },
            onRefreshDiscipline = { viewModel.refreshDisciplineFromFirestore() },
            onToggleAutoSync = { viewModel.toggleAutoSync(it, context) },
            onTriggerManualSync = { viewModel.triggerManualSync(context) },
            onOpenGlobalSearch = { viewModel.setGlobalSearchDialog(true) },
            onNavigateToTab = { viewModel.setTab(it) },
            onOpenRoleSwitcher = {
                if (currentUser.role == UserRole.SUPER_ADMIN || currentUser.role == UserRole.ADMIN) {
                    viewModel.openRoleSwitcher(true)
                }
            },
            onPayInvoiceClick = { viewModel.startPaymentForInvoice(it) },
            onShowPaymentQr = { viewModel.showPaymentQrForStudent(it) },
            onVerifyPaymentProof = { id, apprv -> viewModel.verifyPaymentProof(id, apprv) },
            onApproveAllPendingProofs = { viewModel.approveAllPendingPaymentProofs() },
            onViewReceipt = { viewModel.showReceipt(it) },
            onAddHafalanClick = { viewModel.setAddHafalanDialog(true) },
            onRequestLeaveClick = { viewModel.setLeaveRequestDialog(true) },
            onAddNewStudentClick = {
                if (currentUser.role.canAddNewStudent) {
                    viewModel.setTab(MainNavigationTab.STUDENTS)
                    viewModel.setAddStudentDialog(true)
                }
            },
            onRecordPaymentClick = { viewModel.openFinanceSection(subTab = 1) },
            onOpenSyahriyahClick = { viewModel.openFinanceSection(subTab = 1, filterStatus = "Semua") },
            onOpenArrearsClick = { viewModel.openFinanceSection(subTab = 1, filterStatus = "Belum Lunas") },
            onOpenPocketMoneyClick = { viewModel.openFinanceSection(subTab = 0) },
            onOpenVerifyProofClick = { viewModel.openFinanceSection(subTab = 2) },
            onOpenReceiptsClick = { viewModel.openFinanceSection(subTab = 3) },
            onOpenLeaveRequests = { viewModel.openLeaveRequestsSection() },
            onOpenCredentialManager = { viewModel.setCredentialManagerDialog(true) },
            onOpenFirestoreAccountDialog = { viewModel.setShowFirestoreAccountDialog(true) },
            aiSnapshot = aiSnapshot,
            aiSectionContent = { resolvedSnapshot ->
                DashboardAiSummarySlot(
                    currentUser = currentUser,
                    snapshot = resolvedSnapshot,
                    viewModel = viewModel
                )
            },
            mudikFleets = mudikFleets,
            persistedWidgetConfigs = superAdminWidgetConfigs,
            onUpdateWidgetConfigs = { viewModel.updateSuperAdminWidgetConfigs(it) },
            onSelectVisualMode = { mode -> viewModel.selectVisualMode(mode, context) }
        )
    }
}

@Composable
private fun DashboardAiSummarySlot(
    currentUser: UserProfile,
    snapshot: PesantrenAiSnapshot,
    viewModel: SimpViewModel
) {
    val geminiUiState by viewModel.geminiUiState.collectAsStateWithLifecycle()
    val activeAiAnalysisType by viewModel.activeAiAnalysisType.collectAsStateWithLifecycle()
    val predictiveInsightState by viewModel.predictiveInsightState.collectAsStateWithLifecycle()
    val predictiveInsightFocus by viewModel.predictiveInsightFocus.collectAsStateWithLifecycle()
    val historicalInsightSummary by viewModel.dashboardHistoricalSummary.collectAsStateWithLifecycle()

    UnifiedAiSummaryCard(
        currentUser = currentUser,
        snapshot = snapshot,
        geminiUiState = geminiUiState,
        activeAnalysisType = activeAiAnalysisType,
        onRunAnalysis = { analysisType, customPrompt ->
            viewModel.runAiDashboardAnalysis(analysisType, customPrompt)
        },
        onClearAiState = { viewModel.clearGeminiState() },
        historicalSummary = historicalInsightSummary,
        predictiveState = predictiveInsightState,
        activePredictiveFocus = predictiveInsightFocus,
        onSelectPredictiveFocus = { viewModel.selectPredictiveInsightFocus(it) },
        onGeneratePredictiveInsight = { viewModel.generatePredictiveAiInsights(it) },
        onClearPredictiveInsight = { viewModel.clearPredictiveInsight() }
    )
}

@Composable
private fun StudentsTabHost(
    currentUser: UserProfile,
    institution: InstitutionSettings,
    uiState: SimpUiState,
    viewModel: SimpViewModel,
    context: Context
) {
    val students by viewModel.students.collectAsStateWithLifecycle()
    val hafalanRecords by viewModel.hafalanRecords.collectAsStateWithLifecycle()
    val attendanceRecords by viewModel.attendanceRecords.collectAsStateWithLifecycle()
    val madinAttendanceRecords by viewModel.madinAttendanceRecords.collectAsStateWithLifecycle()
    val healthRecords by viewModel.healthRecords.collectAsStateWithLifecycle()
    val laundryItems by viewModel.laundryItems.collectAsStateWithLifecycle()
    val pocketMoneyTransactions by viewModel.pocketMoneyTransactions.collectAsStateWithLifecycle()
    SantriTabRoute(
        currentUser = currentUser,
        institution = institution,
        students = students,
        hafalanRecords = hafalanRecords,
        attendanceRecords = attendanceRecords,
        madinAttendanceRecords = madinAttendanceRecords,
        healthRecords = healthRecords,
        laundryItems = laundryItems,
        pocketMoneyTransactions = pocketMoneyTransactions,
        uiState = uiState,
        viewModel = viewModel,
        context = context
    )
}

@Composable
private fun EducationTabHost(
    currentUser: UserProfile,
    uiState: SimpUiState,
    viewModel: SimpViewModel
) {
    val students by viewModel.students.collectAsStateWithLifecycle()
    val hafalanRecords by viewModel.hafalanRecords.collectAsStateWithLifecycle()
    val completedMutabaahIds by viewModel.completedMutabaahIds.collectAsStateWithLifecycle()
    val studentDailyDays by viewModel.studentDailyDays.collectAsStateWithLifecycle()
    EducationScreen(
        currentUser = currentUser,
        students = students,
        hafalanRecords = hafalanRecords,
        showAddHafalanDialog = uiState.showAddHafalanDialog,
        onOpenAddHafalan = { viewModel.setAddHafalanDialog(it) },
        onAddHafalan = { viewModel.recordHafalan(it) },
        onApproveHafalan = { id, status -> viewModel.approveHafalan(id, status) },
        persistedCompletedMutabaahIds = completedMutabaahIds,
        persistedStudentDailyDays = studentDailyDays,
        onUpdateCompletedMutabaahIds = { viewModel.updateCompletedMutabaahIds(it) },
        onUpdateStudentDailyDays = { viewModel.updateStudentDailyDays(it) }
    )
}

@Composable
private fun AttendanceTabHost(
    currentUser: UserProfile,
    institution: InstitutionSettings,
    uiState: SimpUiState,
    viewModel: SimpViewModel
) {
    val accessibleStudents by viewModel.accessibleStudents.collectAsStateWithLifecycle()
    val students by viewModel.students.collectAsStateWithLifecycle()
    val attendanceRecords by viewModel.attendanceRecords.collectAsStateWithLifecycle()
    val disciplineRecords by viewModel.disciplineRecords.collectAsStateWithLifecycle()
    val leaveRequests by viewModel.leaveRequests.collectAsStateWithLifecycle()
    val madinSessions by viewModel.madinSessions.collectAsStateWithLifecycle()
    val dailyLessons by viewModel.dailyLessons.collectAsStateWithLifecycle()
    val madinAttendanceRecords by viewModel.madinAttendanceRecords.collectAsStateWithLifecycle()
    val schoolAttendanceRecords by viewModel.schoolAttendanceRecords.collectAsStateWithLifecycle()
    val weeklyAttendanceArchives by viewModel.weeklyAttendanceArchives.collectAsStateWithLifecycle()
    val isAutoFillAttendanceEnabled by viewModel.isAutoFillAttendanceEnabled.collectAsStateWithLifecycle()
    val autoFillActivityStatuses by viewModel.autoFillActivityStatuses.collectAsStateWithLifecycle()
    val geminiUiState by viewModel.geminiUiState.collectAsStateWithLifecycle()
    val hafalanRecords by viewModel.hafalanRecords.collectAsStateWithLifecycle()
    val pocketMoneyTransactions by viewModel.pocketMoneyTransactions.collectAsStateWithLifecycle()
    AttendanceTabRoute(
        currentUser = currentUser,
        institution = institution,
        accessibleStudents = accessibleStudents,
        students = students,
        attendanceRecords = attendanceRecords,
        disciplineRecords = disciplineRecords,
        leaveRequests = leaveRequests,
        madinSessions = madinSessions,
        dailyLessons = dailyLessons,
        madinAttendanceRecords = madinAttendanceRecords,
        schoolAttendanceRecords = schoolAttendanceRecords,
        weeklyAttendanceArchives = weeklyAttendanceArchives,
        hafalanRecords = hafalanRecords,
        pocketMoneyTransactions = pocketMoneyTransactions,
        isAutoFillAttendanceEnabled = isAutoFillAttendanceEnabled,
        autoFillActivityStatuses = autoFillActivityStatuses,
        geminiUiState = geminiUiState,
        uiState = uiState,
        viewModel = viewModel
    )
}

@Composable
private fun FinanceScreenTabHost(
    currentUser: UserProfile,
    uiState: SimpUiState,
    viewModel: SimpViewModel
) {
    if (currentUser.role == UserRole.STUDENT_OFFICER && !uiState.isFinanceUnlockedForOfficer) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
                modifier = Modifier.widthIn(max = 420.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(EmeraldContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Menu Keuangan Terkunci",
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Text(
                        text = "Menu Keuangan Terkunci",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Khusus Pengurus Santri, akses Menu Keuangan memerlukan verifikasi sandi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { viewModel.requestOfficerFinanceAccess() },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("officer_finance_locked_unlock_button")
                    ) {
                        Text("Masukkan Sandi Akses", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { viewModel.setTab(MainNavigationTab.DASHBOARD) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("officer_finance_locked_back_button")
                    ) {
                        Text("Kembali ke Beranda", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    } else {
        val students by viewModel.students.collectAsStateWithLifecycle()
        val invoices by viewModel.invoices.collectAsStateWithLifecycle()
        val receipts by viewModel.receipts.collectAsStateWithLifecycle()
        val pocketMoneyTransactions by viewModel.pocketMoneyTransactions.collectAsStateWithLifecycle()
        val pocketMoneyAuditLogs by viewModel.pocketMoneyAuditLogs.collectAsStateWithLifecycle()
        val rfidCards by viewModel.rfidCards.collectAsStateWithLifecycle()
        val paymentProofs by viewModel.paymentProofs.collectAsStateWithLifecycle()
        val monthlyFeeConfig by viewModel.monthlyFeeConfig.collectAsStateWithLifecycle()
        val operationalExpenses by viewModel.operationalExpenses.collectAsStateWithLifecycle()
        val paymentGatewayTransactions by viewModel.paymentGatewayTransactions.collectAsStateWithLifecycle()
        FinanceTabRoute(
            currentUser = currentUser,
            students = students,
            invoices = invoices,
            receipts = receipts,
            pocketMoneyTransactions = pocketMoneyTransactions,
            pocketMoneyAuditLogs = pocketMoneyAuditLogs,
            rfidCards = rfidCards,
            paymentProofs = paymentProofs,
            monthlyFeeConfig = monthlyFeeConfig,
            operationalExpenses = operationalExpenses,
            paymentGatewayTransactions = paymentGatewayTransactions,
            uiState = uiState,
            viewModel = viewModel
        )
    }
}

@Composable
private fun HealthDeskTabHost(
    currentUser: UserProfile,
    viewModel: SimpViewModel
) {
    val healthRecords by viewModel.healthRecords.collectAsStateWithLifecycle()
    val accessibleStudents by viewModel.accessibleStudents.collectAsStateWithLifecycle()
    val geminiUiState by viewModel.geminiUiState.collectAsStateWithLifecycle()
    HealthDeskScreen(
        healthRecords = healthRecords,
        students = accessibleStudents,
        currentUser = currentUser,
        geminiUiState = geminiUiState,
        onAddHealthRecord = { viewModel.addHealthRecord(it) },
        onUpdateHealthStatus = { id, status, notes -> viewModel.updateHealthStatus(id, status, notes) },
        onConsultGemini = { stName, cls, comp, temp, diag -> viewModel.consultHealthWithGemini(stName, cls, comp, temp, diag) },
        onClearGeminiState = { viewModel.clearGeminiState() }
    )
}

@Composable
private fun DisciplineTabHost(
    currentUser: UserProfile,
    uiState: SimpUiState,
    viewModel: SimpViewModel
) {
    val students by viewModel.students.collectAsStateWithLifecycle()
    val accessibleStudents by viewModel.accessibleStudents.collectAsStateWithLifecycle()
    val attendanceRecords by viewModel.attendanceRecords.collectAsStateWithLifecycle()
    val madinAttendanceRecords by viewModel.madinAttendanceRecords.collectAsStateWithLifecycle()
    val schoolAttendanceRecords by viewModel.schoolAttendanceRecords.collectAsStateWithLifecycle()
    val hafalanRecords by viewModel.hafalanRecords.collectAsStateWithLifecycle()
    val disciplineViolations by viewModel.disciplineViolations.collectAsStateWithLifecycle()
    val disciplineAchievements by viewModel.disciplineAchievements.collectAsStateWithLifecycle()
    val studentDisciplineActivityRecaps by viewModel.studentDisciplineActivityRecaps.collectAsStateWithLifecycle()
    val takziranList by viewModel.takziranList.collectAsStateWithLifecycle()
    val geminiUiState by viewModel.geminiUiState.collectAsStateWithLifecycle()
    val discStudent = uiState.selectedStudentForDiscipline
        ?.takeIf { sel -> accessibleStudents.any { it.id == sel.id } }
        ?: accessibleStudents.firstOrNull()
        ?: students.firstOrNull()
    if (discStudent != null) {
        val summary = remember(discStudent.id, disciplineViolations, disciplineAchievements) {
            viewModel.getStudentDisciplineSummary(discStudent.id)
        }
        val score = remember(
            discStudent.id,
            attendanceRecords,
            madinAttendanceRecords,
            schoolAttendanceRecords,
            hafalanRecords,
            disciplineViolations,
            disciplineAchievements,
            takziranList
        ) {
            viewModel.getStudentActivityScore(discStudent.id)
        }
        val allScores = remember(
            accessibleStudents,
            students,
            attendanceRecords,
            madinAttendanceRecords,
            schoolAttendanceRecords,
            hafalanRecords,
            disciplineViolations,
            disciplineAchievements,
            takziranList
        ) {
            val allowedIds = accessibleStudents.map { it.id }.toSet()
            val computed = viewModel.getAllStudentActivityScores()
            if (allowedIds.isNotEmpty() && currentUser.role.isPersonalScopeOnly) {
                computed.filter { it.studentId in allowedIds }
            } else {
                computed
            }
        }
        val attendanceViolationsByStudent = remember(
            accessibleStudents,
            attendanceRecords,
            madinAttendanceRecords,
            schoolAttendanceRecords
        ) {
            accessibleStudents.associate { st ->
                st.id to AttendanceDisciplineRepository.collectStudentAttendanceViolationDetails(
                    studentId = st.id,
                    dailyRecords = attendanceRecords,
                    madinRecords = madinAttendanceRecords,
                    schoolRecords = schoolAttendanceRecords
                )
            }.filterValues { it.isNotEmpty() }
        }
        DisciplinePointScreen(
            student = discStudent,
            disciplineSummary = summary,
            violations = disciplineViolations,
            achievements = disciplineAchievements,
            currentUser = currentUser,
            geminiUiState = geminiUiState,
            students = accessibleStudents,
            activityScore = score,
            allActivityScores = allScores,
            takziranList = takziranList,
            attendanceViolationsByStudent = attendanceViolationsByStudent,
            activityRecapsByStudent = studentDisciplineActivityRecaps,
            onSelectStudent = { viewModel.setSelectedStudentForDiscipline(it) },
            onAddViolation = { viewModel.addDisciplineViolation(it) },
            onAddAchievement = { viewModel.addDisciplineAchievement(it) },
            onAssignTakziran = { studentId, desc, notes -> viewModel.assignTakziran(studentId, desc, notes) },
            onUpdateTakziranStatus = { takzirId, newStatus, notes -> viewModel.updateTakziranStatus(takzirId, newStatus, notes) },
            onMarkSanctionCompleted = { recordId, note -> viewModel.markDisciplineSanctionCompleted(recordId, note) },
            onUpdateSanctionStatus = { recordId, newStatus, note -> viewModel.updateDisciplineSanctionStatus(recordId, newStatus, note) },
            onMarkActivityGroupCompleted = { studentId, activityLabel ->
                viewModel.markActivityGroupSanctionsCompleted(studentId, activityLabel)
            },
            onMarkAllStudentSanctionsCompleted = { studentId ->
                viewModel.markAllStudentSanctionsCompleted(studentId)
            },
            onUpdateCustomModifier = { studentId, mod -> viewModel.updateCustomScoreModifier(studentId, mod) },
            onConsultDisciplineAi = { name, pts, viol -> viewModel.consultDisciplineWithGemini(name, pts, viol) },
            onClearGeminiState = { viewModel.clearGeminiState() }
        )
    }
}

@Composable
private fun LaundryTabHost(
    currentUser: UserProfile,
    viewModel: SimpViewModel
) {
    val laundryItems by viewModel.laundryItems.collectAsStateWithLifecycle()
    val accessibleStudents by viewModel.accessibleStudents.collectAsStateWithLifecycle()
    LaundryTrackerScreen(
        laundryItems = laundryItems,
        students = accessibleStudents,
        currentUser = currentUser,
        onUpdateLaundryStatus = { id, status -> viewModel.updateLaundryStatus(id, status) },
        onAddLaundryItem = { viewModel.addLaundryItem(it) }
    )
}

@Composable
private fun PiketSambanganTabHost(
    currentUser: UserProfile,
    institution: InstitutionSettings,
    viewModel: SimpViewModel
) {
    val students by viewModel.students.collectAsStateWithLifecycle()
    val accessibleStudents by viewModel.accessibleStudents.collectAsStateWithLifecycle()
    val piketAssignments by viewModel.piketAssignments.collectAsStateWithLifecycle()
    val sambanganTickets by viewModel.sambanganTickets.collectAsStateWithLifecycle()
    PiketAndSambanganScreen(
        currentUser = currentUser,
        students = if (currentUser.role.canManagePiketSchedule) students else accessibleStudents,
        institution = institution,
        syncedPiketAssignments = piketAssignments,
        onSyncPiketAssignments = { viewModel.updatePiketAssignmentsAndSync(it) },
        persistedSambanganTickets = sambanganTickets,
        onUpdateSambanganTickets = { viewModel.updateSambanganTickets(it) },
        onReportPiketViolation = { assignment, absentNames, notes ->
            viewModel.reportPiketViolation(assignment, absentNames, notes)
        },
        onShowMessage = { msg -> viewModel.showInstantRoleMessage(msg) }
    )
}

@Composable
private fun BillingProofTabHost(
    currentUser: UserProfile,
    viewModel: SimpViewModel
) {
    val invoices by viewModel.invoices.collectAsStateWithLifecycle()
    val paymentProofs by viewModel.paymentProofs.collectAsStateWithLifecycle()
    val accessibleStudents by viewModel.accessibleStudents.collectAsStateWithLifecycle()
    val receipts by viewModel.receipts.collectAsStateWithLifecycle()
    val pocketMoneyTransactions by viewModel.pocketMoneyTransactions.collectAsStateWithLifecycle()
    val paymentGatewayTransactions by viewModel.paymentGatewayTransactions.collectAsStateWithLifecycle()
    FinanceBillingScreen(
        invoices = invoices,
        paymentProofs = paymentProofs,
        currentUser = currentUser,
        accessibleStudents = accessibleStudents,
        getStudentBalance = { viewModel.getStudentBalance(it) },
        onStartPaymentForInvoice = { viewModel.startPaymentForInvoice(it) },
        onShowPaymentQr = { viewModel.showPaymentQrForStudent(it) },
        onSubmitPaymentProof = { viewModel.submitPaymentProof(it) },
        onVerifyPaymentProof = { id, apprv -> viewModel.verifyPaymentProof(id, apprv) },
        onAutoDebitInvoiceFromSavings = { viewModel.payInvoiceWithPocketMoneyBalance(it) },
        onAutoDebitAllEligible = { viewModel.autoDebitAllEligibleInvoices() },
        onApproveAllPendingProofs = { viewModel.approveAllPendingPaymentProofs() },
        receipts = receipts,
        pocketMoneyTransactions = pocketMoneyTransactions,
        paymentGatewayTransactions = paymentGatewayTransactions,
        onCheckGatewayStatus = { orderId -> viewModel.refreshGatewayTransactionStatus(orderId) },
        onViewReceipt = { viewModel.showReceipt(it) }
    )
}

@Composable
private fun NotificationSettingsTabHost(
    currentUser: UserProfile,
    viewModel: SimpViewModel,
    context: Context
) {
    val accessibleStudents by viewModel.accessibleStudents.collectAsStateWithLifecycle()
    val roleNotifications = rememberScopedRoleNotifications(viewModel, currentUser)
    val linkedStudent = remember(currentUser, accessibleStudents) {
        accessibleStudents.find { currentUser.linkedStudentId != null && it.id == currentUser.linkedStudentId }
            ?: accessibleStudents.find { it.guardianId == currentUser.id || (currentUser.phone.isNotBlank() && it.guardianPhone == currentUser.phone) }
    }
    NotificationSettingsScreen(
        currentUser = currentUser,
        linkedStudent = linkedStudent,
        roleNotifications = roleNotifications,
        onSelectNotification = { viewModel.handleRoleNotificationAction(it) },
        onSimulateRoleSnackbar = { viewModel.simulateRoleNotification() },
        onSavePreferences = { lowBal, minTh, cant, bill, att, onComp ->
            viewModel.updateNotificationSettings(
                lowBalanceEnabled = lowBal,
                minThreshold = minTh,
                canteenEnabled = cant,
                billingEnabled = bill,
                attendanceEnabled = att,
                context = context,
                onComplete = onComp
            )
        },
        onNavigateBack = { viewModel.setTab(MainNavigationTab.SETTINGS) }
    )
}

@Composable
private fun PemberitahuanTabHost(
    currentUser: UserProfile,
    viewModel: SimpViewModel
) {
    val students by viewModel.accessibleStudents.collectAsStateWithLifecycle()
    val invoices by viewModel.invoices.collectAsStateWithLifecycle()
    val pocketMoneyTransactions by viewModel.pocketMoneyTransactions.collectAsStateWithLifecycle()
    val announcements by viewModel.announcements.collectAsStateWithLifecycle()
    val attendanceNotifications by viewModel.attendanceNotifications.collectAsStateWithLifecycle()
    val pocketMoneyNotifications by viewModel.pocketMoneyNotifications.collectAsStateWithLifecycle()
    val leaveRequests by viewModel.leaveRequests.collectAsStateWithLifecycle()
    val disciplineNotifications by viewModel.disciplineNotifications.collectAsStateWithLifecycle()
    val rfidCards by viewModel.rfidCards.collectAsStateWithLifecycle()
    PemberitahuanScreen(
        currentUser = currentUser,
        students = students,
        invoices = invoices,
        pocketMoneyTransactions = pocketMoneyTransactions,
        announcements = announcements,
        attendanceNotifications = attendanceNotifications,
        onMarkAttendanceNotifRead = { viewModel.markAttendanceNotificationAsRead(it) },
        onMarkAllAttendanceNotifRead = { viewModel.markAllAttendanceNotificationsAsRead(it) },
        pocketMoneyNotifications = pocketMoneyNotifications,
        onMarkPocketMoneyNotifRead = { viewModel.markPocketMoneyNotificationAsRead(it) },
        onMarkAllPocketMoneyNotifRead = { viewModel.markAllPocketMoneyNotificationsAsRead(it) },
        leaveRequests = leaveRequests,
        disciplineNotifications = disciplineNotifications,
        rfidCards = rfidCards,
        onMarkDisciplineNotifRead = { viewModel.markDisciplineNotificationAsRead(it) },
        onMarkAllDisciplineNotifRead = { viewModel.markAllDisciplineNotificationsAsRead(it) },
        onMarkAllNotificationsRead = { viewModel.markAllNotificationsAsReadAcrossModules() },
        onCleanupExpiredNotifications = { viewModel.cleanupExpiredReadNotifications() },
        onPayInvoice = { viewModel.startPaymentForInvoice(it) },
        onSubmitPaymentProof = { viewModel.submitPaymentProof(it) },
        onApproveLeaveRequest = {
            viewModel.updateLeaveStatus(
                it.id,
                LeaveStatus.APPROVED,
                "Disetujui langsung dari Pusat Pemberitahuan"
            )
        },
        onRejectLeaveRequest = {
            viewModel.updateLeaveStatus(
                it.id,
                LeaveStatus.REJECTED,
                "Ditolak dari Pusat Pemberitahuan"
            )
        },
        onOpenDisciplineTab = { viewModel.setTab(MainNavigationTab.DISCIPLINE) },
        onAddAnnouncement = { title, content, category, isImportant ->
            viewModel.addAnnouncement(
                title = title,
                content = content,
                category = category,
                isImportant = isImportant
            )
        },
        onDeleteAnnouncement = { viewModel.deleteAnnouncement(it) },
        onRefreshAnnouncements = { viewModel.refreshAnnouncementsFromFirestore() },
        onOpenNotificationSettings = { viewModel.setTab(MainNavigationTab.NOTIFICATION_SETTINGS) },
        onNavigateBack = { viewModel.setTab(MainNavigationTab.DASHBOARD) }
    )
}

@Composable
private fun AdminMasterDataTabHost(
    currentUser: UserProfile,
    viewModel: SimpViewModel,
    context: Context
) {
    val masterTeachers by viewModel.masterTeachers.collectAsStateWithLifecycle()
    val masterKitabs by viewModel.masterKitabs.collectAsStateWithLifecycle()
    val madinClassConfigs by viewModel.madinClassConfigs.collectAsStateWithLifecycle()
    AdminMasterDataScreen(
        currentUser = currentUser,
        masterTeachers = masterTeachers,
        masterKitabs = masterKitabs,
        madinClassConfigs = madinClassConfigs,
        onSaveTeacher = { viewModel.saveMasterTeacher(it, context) },
        onDeleteTeacher = { viewModel.deleteMasterTeacher(it, context) },
        onSaveKitab = { viewModel.saveMasterKitab(it, context) },
        onDeleteKitab = { viewModel.deleteMasterKitab(it, context) },
        onSaveClassConfig = { viewModel.saveMadinClassConfig(it, context) },
        onNavigateBack = { viewModel.setTab(MainNavigationTab.SETTINGS) }
    )
}

@Composable
private fun AdminAuditLogTabHost(
    currentUser: UserProfile,
    viewModel: SimpViewModel
) {
    val pocketMoneyAuditLogs by viewModel.pocketMoneyAuditLogs.collectAsStateWithLifecycle()
    val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()
    AdminAuditLogScreen(
        currentUser = currentUser,
        pocketMoneyAuditLogs = pocketMoneyAuditLogs,
        systemAuditLogs = auditLogs,
        onExportReport = { reportTitle -> viewModel.exportAuditReport(reportTitle) },
        onDeletePocketMoneyLogsPermanent = { ids -> viewModel.deletePocketMoneyAuditLogsPermanent(ids) },
        onDeleteAllPocketMoneyLogsPermanent = { viewModel.deleteAllPocketMoneyAuditLogsPermanent() },
        onDeleteSystemLogsPermanent = { ids -> viewModel.deleteSystemAuditLogsPermanent(ids) },
        onDeleteAllSystemLogsPermanent = { viewModel.deleteAllSystemAuditLogsPermanent() },
        onNavigateBack = { viewModel.setTab(MainNavigationTab.SETTINGS) }
    )
}

@Composable
private fun AdminBackupTabHost(
    currentUser: UserProfile,
    viewModel: SimpViewModel,
    context: Context
) {
    val autoSyncState by viewModel.autoSyncState.collectAsStateWithLifecycle()
    val autoBackupConfig by viewModel.autoBackupConfig.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    AdminBackupScreen(
        currentUser = currentUser,
        autoSyncState = autoSyncState,
        autoBackupConfig = autoBackupConfig,
        isClearingCloudHistory = uiState.isClearingCloudHistory,
        isExportingFirestoreJson = uiState.isExportingFirestoreJson,
        lastFirestoreExportSummary = uiState.lastFirestoreExportSummary,
        onToggleAutoSync = { viewModel.toggleAutoSync(it, context) },
        onToggleAutoBackup = { viewModel.toggleAutoBackup(it) },
        onSetAutoBackupInterval = { viewModel.setAutoBackupInterval(it) },
        onTriggerImmediateAutoBackup = { viewModel.triggerImmediateAutoBackup() },
        onTriggerManualSync = { viewModel.triggerManualSync(context) },
        onOpenFirestoreAccountDialog = { viewModel.setShowFirestoreAccountDialog(true) },
        onExportDatabase = { ctx -> viewModel.exportDatabase(ctx) },
        onExportFullFirestoreJson = { ctx, redact ->
            viewModel.exportFullFirestoreJson(
                context = ctx,
                redactSensitiveCredentials = redact
            )
        },
        onSaveFirestoreExportToUri = { ctx, file, uri ->
            viewModel.saveFirestoreExportToUri(ctx, file, uri)
        },
        onShareFirestoreExportFile = { ctx, file ->
            viewModel.shareFirestoreExportFile(ctx, file)
        },
        onDeleteFirestoreExportFile = { ctx, file ->
            viewModel.deleteFirestoreExportFile(ctx, file)
        },
        onImportDatabase = { ctx, file -> viewModel.importDatabase(ctx, file) },
        onClearCloudHistory = { includeStudents, includeLocalBackups, exportBeforeReset ->
            viewModel.clearAllCloudAndLocalHistory(
                includeStudents = includeStudents,
                includeLocalBackupFiles = includeLocalBackups,
                exportFirestoreBeforeReset = exportBeforeReset,
                context = context
            )
        }
    )
}

@Composable
private fun SuperAdminUsersTabHost(
    currentUser: UserProfile,
    viewModel: SimpViewModel
) {
    val students by viewModel.students.collectAsStateWithLifecycle()
    val managedUsers by viewModel.managedUsers.collectAsStateWithLifecycle()
    SuperAdminUserManagementScreen(
        currentUser = currentUser,
        students = students,
        managedUsers = managedUsers,
        onSaveStudentCredentials = { studentId, stUser, stPass, grdUser, grdPass ->
            viewModel.updateStudentAndGuardianCredentials(studentId, stUser, stPass, grdUser, grdPass)
        },
        onGenerateStudentCredentials = { studentId, useRandomPin ->
            viewModel.generateStudentAndGuardianCredentials(studentId, useRandomPin)
        },
        onResetStudentCredentialsToDefault = { studentId ->
            viewModel.resetStudentAndGuardianCredentialsToDefault(studentId)
        },
        onBatchGenerateOrResetAllStudents = { useRandomPin ->
            viewModel.batchGenerateOrResetAllStudentCredentials(useRandomPin)
        },
        onUpdateManagedUser = { userId, newRole, newTitle, newUsername, newPassword, isActive ->
            viewModel.updateManagedUserRoleAndCredentials(
                userId = userId,
                newRole = newRole,
                newTitle = newTitle,
                newUsername = newUsername,
                newPassword = newPassword,
                isActive = isActive
            )
        },
        onAddManagedUser = { name, email, phone, role, title, username, password ->
            viewModel.addManagedUser(name, email, phone, role, title, username, password)
        },
        onSimulateRole = { role ->
            val targetUser = managedUsers.find { u -> u.role == role } ?: viewModel.sampleUsers.find { u -> u.role == role }
            if (targetUser != null) {
                viewModel.switchUser(targetUser)
                viewModel.setTab(MainNavigationTab.DASHBOARD)
            }
        }
    )
}

@Composable
private fun ReportsTabHost(
    currentUser: UserProfile,
    institution: InstitutionSettings,
    viewModel: SimpViewModel
) {
    val students by viewModel.students.collectAsStateWithLifecycle()
    val hafalanRecords by viewModel.hafalanRecords.collectAsStateWithLifecycle()
    val invoices by viewModel.invoices.collectAsStateWithLifecycle()
    val madinScores by viewModel.madinScores.collectAsStateWithLifecycle()
    val attendanceRecords by viewModel.attendanceRecords.collectAsStateWithLifecycle()
    val madinAttendanceRecords by viewModel.madinAttendanceRecords.collectAsStateWithLifecycle()
    val schoolAttendanceRecords by viewModel.schoolAttendanceRecords.collectAsStateWithLifecycle()
    val pocketMoneyTransactions by viewModel.pocketMoneyTransactions.collectAsStateWithLifecycle()
    val disciplineViolations by viewModel.disciplineViolations.collectAsStateWithLifecycle()
    val masterKitabs by viewModel.masterKitabs.collectAsStateWithLifecycle()
    val madinClassConfigs by viewModel.madinClassConfigs.collectAsStateWithLifecycle()
    val madinClasses = viewModel.madinClasses
    ReportsScreen(
        currentUser = currentUser,
        institution = institution,
        students = students,
        hafalanRecords = hafalanRecords,
        invoices = invoices,
        madinScores = madinScores,
        attendanceRecords = attendanceRecords,
        madinAttendanceRecords = madinAttendanceRecords,
        schoolAttendanceRecords = schoolAttendanceRecords,
        madinClasses = madinClasses,
        pocketMoneyTransactions = pocketMoneyTransactions,
        disciplineViolations = disciplineViolations,
        masterKitabs = masterKitabs,
        madinClassConfigs = madinClassConfigs,
        onSaveBatchMadinScores = { viewModel.batchSaveMadinScores(it) }
    )
}

@Composable
private fun SettingsTabHost(
    currentUser: UserProfile,
    institution: InstitutionSettings,
    uiState: SimpUiState,
    viewModel: SimpViewModel,
    context: Context
) {
    val managedUsers by viewModel.managedUsers.collectAsStateWithLifecycle()
    val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()
    val students by viewModel.students.collectAsStateWithLifecycle()
    val rfidCards by viewModel.rfidCards.collectAsStateWithLifecycle()
    val autoSyncState by viewModel.autoSyncState.collectAsStateWithLifecycle()
    val attendanceWindowSettings by viewModel.attendanceWindowSettings.collectAsStateWithLifecycle()
    SettingsScreen(
        currentUser = currentUser,
        institution = institution,
        allUsers = managedUsers,
        auditLogs = auditLogs,
        students = students,
        rfidCards = rfidCards,
        autoSyncState = autoSyncState,
        attendanceWindowSettings = attendanceWindowSettings,
        onUpdateAttendanceWindowSettings = { enabled, durationMinutes, allowAdminOverride ->
            viewModel.updateAttendanceWindowSettings(enabled, durationMinutes, allowAdminOverride)
        },
        onToggleAutoSync = { viewModel.toggleAutoSync(it, context) },
        onTriggerManualSync = { viewModel.triggerManualSync(context) },
        onOpenBackupSync = { viewModel.setTab(MainNavigationTab.ADMIN_BACKUP) },
        onOpenRfidSettings = { viewModel.openRfidSettings(it) },
        onOpenNotificationSettings = { viewModel.setTab(MainNavigationTab.NOTIFICATION_SETTINGS) },
        onOpenMasterData = { viewModel.setTab(MainNavigationTab.ADMIN_MASTER_DATA) },
        onOpenAuditLog = { viewModel.setTab(MainNavigationTab.ADMIN_AUDIT_LOG) },
        onOpenCredentialManager = { viewModel.setCredentialManagerDialog(true) },
        onOpenFirestoreAccountDialog = { viewModel.setShowFirestoreAccountDialog(true) },
        onOpenSuperAdminRoleHub = { viewModel.setTab(MainNavigationTab.SUPER_ADMIN_USER_MANAGEMENT) },
        isClassicTheme = uiState.isClassicTheme,
        visualMode = uiState.visualMode,
        onToggleThemePalette = { viewModel.toggleThemePalette(context) },
        onSelectVisualMode = { viewModel.selectVisualMode(it, context) },
        onDeleteSystemLogsPermanent = { ids -> viewModel.deleteSystemAuditLogsPermanent(ids) },
        onDeleteAllSystemLogsPermanent = { viewModel.deleteAllSystemAuditLogsPermanent() },
        onOpenRoleSwitcher = {
            if (currentUser.role == UserRole.SUPER_ADMIN || currentUser.role == UserRole.ADMIN) {
                viewModel.openRoleSwitcher(true)
            }
        }
    )
}

@Composable
private fun DormitoryTabHost(
    currentUser: UserProfile,
    viewModel: SimpViewModel
) {
    val dormRooms by viewModel.dormRooms.collectAsStateWithLifecycle()
    val students by viewModel.students.collectAsStateWithLifecycle()
    DormManagementScreen(
        currentUser = currentUser,
        dormRooms = dormRooms,
        students = students,
        onMoveStudentRoom = { stId, rId, reason -> viewModel.moveStudentRoom(stId, rId, reason) },
        onAddRoom = { viewModel.addDormRoom(it) },
        onNavigateBack = { viewModel.setTab(MainNavigationTab.DASHBOARD) }
    )
}

@Composable
private fun MadinEvaluationTabHost(
    currentUser: UserProfile,
    viewModel: SimpViewModel
) {
    val students by viewModel.students.collectAsStateWithLifecycle()
    val masterKitabs by viewModel.masterKitabs.collectAsStateWithLifecycle()
    val madinClassConfigs by viewModel.madinClassConfigs.collectAsStateWithLifecycle()
    val madinScores by viewModel.madinScores.collectAsStateWithLifecycle()
    val hafalanRecords by viewModel.hafalanRecords.collectAsStateWithLifecycle()
    val attendanceRecords by viewModel.attendanceRecords.collectAsStateWithLifecycle()
    val madinAttendanceRecords by viewModel.madinAttendanceRecords.collectAsStateWithLifecycle()
    val disciplineViolations by viewModel.disciplineViolations.collectAsStateWithLifecycle()
    val institution by viewModel.institution.collectAsStateWithLifecycle()
    MadinGradeInputScreen(
        currentUser = currentUser,
        students = students,
        masterKitabs = masterKitabs,
        madinClassConfigs = madinClassConfigs,
        madinScores = madinScores,
        hafalanRecords = hafalanRecords,
        attendanceRecords = attendanceRecords,
        madinAttendanceRecords = madinAttendanceRecords,
        disciplineViolations = disciplineViolations,
        institution = institution,
        onSaveScore = { viewModel.saveMadinScore(it) },
        onBatchSaveScores = { viewModel.batchSaveMadinScores(it) },
        onNavigateBack = { viewModel.setTab(MainNavigationTab.EDUCATION) }
    )
}

@Composable
private fun MudikManagementTabHost(
    currentUser: UserProfile,
    institution: InstitutionSettings,
    viewModel: SimpViewModel,
    context: Context
) {
    val consulateRegions by viewModel.consulateRegions.collectAsStateWithLifecycle()
    val mudikFleets by viewModel.mudikFleets.collectAsStateWithLifecycle()
    val mudikPassengers by viewModel.mudikPassengers.collectAsStateWithLifecycle()
    val students by viewModel.students.collectAsStateWithLifecycle()
    val activeGpsTrackingFleetId by viewModel.activeGpsTrackingFleetId.collectAsStateWithLifecycle()
    val liveGpsPoint by viewModel.liveGpsPoint.collectAsStateWithLifecycle()
    MudikManagementScreen(
        currentUser = currentUser,
        consulateRegions = consulateRegions,
        mudikFleets = mudikFleets,
        mudikPassengers = mudikPassengers,
        students = students,
        institution = institution,
        activeTrackingFleetId = activeGpsTrackingFleetId,
        liveGpsPoint = liveGpsPoint,
        onStartFleetGps = { fleetId, checkpoint ->
            viewModel.startFleetGpsBroadcast(context, fleetId, checkpoint)
        },
        onStopFleetGps = { fleetId ->
            viewModel.stopFleetGpsBroadcast(fleetId)
        },
        onUpdateFleetCheckpoint = { fleetId, checkpoint ->
            viewModel.updateMudikFleetCheckpoint(fleetId, checkpoint)
        },
        onAddConsulate = { viewModel.addConsulateRegion(it) },
        onAddFleet = { viewModel.addMudikFleet(it) },
        onUpdateFleetStatus = { fId, st -> viewModel.updateMudikFleetStatus(fId, st) },
        onAddPassenger = { viewModel.addMudikPassenger(it) },
        onDeletePassenger = { viewModel.deleteMudikPassenger(it) },
        onToggleBoarding = { viewModel.togglePassengerBoarding(it) },
        onTogglePayment = { viewModel.togglePassengerPayment(it) },
        onNavigateBack = { viewModel.setTab(MainNavigationTab.DASHBOARD) }
    )
}

@Composable
private fun AnalyticsDashboardTabHost(
    currentUser: UserProfile,
    viewModel: SimpViewModel,
    context: Context
) {
    val accessibleStudents by viewModel.accessibleStudents.collectAsStateWithLifecycle()
    val allStudents by viewModel.students.collectAsStateWithLifecycle()
    val scopedStudents = remember(currentUser.role, accessibleStudents, allStudents) {
        if (currentUser.role.isPersonalScopeOnly) accessibleStudents else allStudents
    }
    val attendanceRecords by viewModel.attendanceRecords.collectAsStateWithLifecycle()
    val madinAttendanceRecords by viewModel.madinAttendanceRecords.collectAsStateWithLifecycle()
    val schoolAttendanceRecords by viewModel.schoolAttendanceRecords.collectAsStateWithLifecycle()
    val invoices by viewModel.invoices.collectAsStateWithLifecycle()
    val paymentProofs by viewModel.paymentProofs.collectAsStateWithLifecycle()
    val pocketMoneyTransactions by viewModel.pocketMoneyTransactions.collectAsStateWithLifecycle()
    val autoSyncState by viewModel.autoSyncState.collectAsStateWithLifecycle()
    val isDeviceOnline by viewModel.isDeviceOnline.collectAsStateWithLifecycle()
    val pendingOfflineSyncSummary by viewModel.pendingOfflineSyncSummary.collectAsStateWithLifecycle()

    AttendanceAndPaymentDashboardScreen(
        currentUser = currentUser,
        students = scopedStudents,
        attendanceRecords = attendanceRecords,
        madinAttendanceRecords = madinAttendanceRecords,
        schoolAttendanceRecords = schoolAttendanceRecords,
        invoices = invoices,
        paymentProofs = paymentProofs,
        pocketMoneyTransactions = pocketMoneyTransactions,
        autoSyncState = autoSyncState,
        isDeviceOnline = isDeviceOnline,
        pendingSyncCount = pendingOfflineSyncSummary.totalCount,
        onTriggerManualSync = { viewModel.triggerManualSync(context) },
        onNavigateToTab = { viewModel.setTab(it) },
        onNavigateBack = { viewModel.setTab(MainNavigationTab.DASHBOARD) }
    )
}

@Composable
private fun PpdbTabHost(
    currentUser: UserProfile,
    viewModel: SimpViewModel,
    context: Context
) {
    val ppdbRepo = remember(context) { com.example.data.repository.PpdbRepository.getInstance(context) }
    com.example.ui.screens.PpdbScreen(
        currentUser = currentUser,
        ppdbRepository = ppdbRepo,
        simpRepository = viewModel.repository,
        onNavigateBack = { viewModel.setTab(MainNavigationTab.DASHBOARD) }
    )
}
