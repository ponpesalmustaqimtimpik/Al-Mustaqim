package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.SimpRepository
import com.example.ui.MainNavigationTab
import com.example.ui.components.DigitalKtsFlipCard
import com.example.ui.components.ProgressRingCard
import com.example.ui.theme.*

data class PendingAttendanceClassItem(
    val id: String,
    val className: String,
    val sessionTitle: String,
    val scheduledTime: String,
    val unrecordedCount: Int,
    val isUrgent: Boolean = true,
    val urgencyNote: String = "Batas input segera"
)

@Composable
internal fun GuardianDashboardSection(
    currentUser: UserProfile,
    students: List<Student>,
    hafalanRecords: List<HafalanRecord>,
    invoices: List<Invoice>,
    onPayInvoiceClick: (Invoice) -> Unit,
    onShowPaymentQr: (Student) -> Unit = {},
    onRequestLeaveClick: () -> Unit,
    onNavigateToTab: (MainNavigationTab) -> Unit
) {
    val myStudent = remember(students, currentUser.linkedStudentId) {
        students.find { it.id == currentUser.linkedStudentId } ?: students.firstOrNull()
    }
    if (myStudent == null) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Person, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(36.dp))
                Text("Belum Ada Data Santri Terhubung", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                Text("Belum ada santri terhubung ke akun ini.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        return
    }
    val unpaidInvoice = remember(invoices, myStudent.id) {
        invoices.firstOrNull { it.studentId == myStudent.id && it.status == InvoiceStatus.BELUM_LUNAS }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier.size(40.dp).clip(CircleShape).background(EmeraldContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Person, contentDescription = null, tint = EmeraldPrimary)
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(myStudent.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("NIS: ${myStudent.nis} · ${myStudent.className}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                    Surface(shape = RoundedCornerShape(8.dp), color = StatusSuccessContainer) {
                        Text(myStudent.status, color = StatusSuccess, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Pencapaian Tahfidz Al-Qur'an:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${myStudent.currentJuz} dari ${myStudent.totalHafalanTarget} Juz", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                }
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { (myStudent.currentJuz / myStudent.totalHafalanTarget).toFloat() },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                    color = EmeraldPrimary,
                    trackColor = EmeraldContainer
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Kamar: ${myStudent.roomName}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.weight(1f))
                    Text("Kelompok: ${myStudent.halaqahGroup}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.weight(1f))
                }
            }
        }

        if (unpaidInvoice != null) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DanaBlueContainer.copy(alpha = 0.45f)),
                border = BorderStroke(1.5.dp, DanaBlue.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = DanaBlue, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Tagihan Syahriah", fontWeight = FontWeight.Bold, color = DanaBlue, fontSize = 12.sp)
                        }
                        Surface(shape = RoundedCornerShape(6.dp), color = StatusErrorContainer) {
                            Text("Belum Lunas", color = StatusError, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(unpaidInvoice.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)
                    Text("Jatuh tempo: ${unpaidInvoice.dueDate}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Nominal Tagihan:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(SimpRepository.formatRupiah(unpaidInvoice.remainingBalance), fontSize = 18.sp, fontWeight = FontWeight.Black, color = DanaBlue)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { onPayInvoiceClick(unpaidInvoice) },
                        colors = ButtonDefaults.buttonColors(containerColor = DanaBlue),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("pay_with_dana_shortcut_button")
                    ) {
                        Icon(Icons.Default.Payment, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Bayar Tagihan / Upload Bukti", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onRequestLeaveClick,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("guardian_request_leave_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.DepartureBoard, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Ajukan Izin", fontSize = 12.sp)
            }
            OutlinedButton(
                onClick = { onNavigateToTab(MainNavigationTab.PIKET_SAMBANGAN) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("guardian_sambangan_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.FamilyRestroom, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Tiket Sambangan", fontSize = 12.sp)
            }
        }

        DigitalKtsFlipCard(student = myStudent)
        com.example.ui.components.StudentGuardianCredentialSectionCard(student = myStudent, currentUser = currentUser)
    }
}

@Composable
internal fun SuperAdminDashboardSection(
    totalStudents: Int,
    pendingLeaves: Int,
    totalInvoices: Int,
    onOpenCredentialManager: () -> Unit = {},
    onOpenLeaveRequests: () -> Unit = {},
    onRequestLeaveClick: () -> Unit = {},
    onNavigateToTab: (MainNavigationTab) -> Unit
) {
    val superAdminPurple = Color(0xFF6B21A8)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Panel Otoritas Super Admin (Single CTA per fungsi)
        Card(
            modifier = Modifier.fillMaxWidth().testTag("superadmin_manage_credentials_card"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = superAdminPurple.copy(alpha = 0.12f)),
            border = BorderStroke(1.5.dp, superAdminPurple.copy(alpha = 0.65f))
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(38.dp).clip(CircleShape).background(superAdminPurple),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = "Otoritas Super Admin", tint = GoldAccent, modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Panel Super Admin", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                        Text("Kelola 8 Role & ${totalStudents * 2} akun Santri/Wali.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    Surface(shape = RoundedCornerShape(6.dp), color = GoldAccent) {
                        Text("17 MODUL", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF3B0764), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onNavigateToTab(MainNavigationTab.SUPER_ADMIN_USER_MANAGEMENT) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("superadmin_open_role_hub_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = superAdminPurple),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.ManageAccounts, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Role & Akun", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onOpenCredentialManager,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("superadmin_open_credential_manager_button"),
                        border = BorderStroke(1.2.dp, superAdminPurple),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null, tint = superAdminPurple, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Kredensial", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }

        // Quick Command Grid (No duplicate "Role & Akun" tile here)
        Card(
            modifier = Modifier.fillMaxWidth().testTag("superadmin_authority_command_grid"),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = superAdminPurple, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Akses Cepat Admin", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                }

                val authorityModules = remember {
                    listOf(
                        Triple("Master Data", Icons.Default.Storage, MainNavigationTab.ADMIN_MASTER_DATA),
                        Triple("Audit Log", Icons.Default.Security, MainNavigationTab.ADMIN_AUDIT_LOG),
                        Triple("Backup & Sync", Icons.Default.CloudSync, MainNavigationTab.ADMIN_BACKUP),
                        Triple("Disiplin", Icons.Default.Gavel, MainNavigationTab.DISCIPLINE),
                        Triple("Armada Mudik", Icons.Default.DirectionsBus, MainNavigationTab.MUDIK_MANAGEMENT),
                        Triple("Laporan", Icons.Default.Assessment, MainNavigationTab.REPORTS)
                    )
                }

                authorityModules.chunked(2).forEach { rowItems ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowItems.forEach { (label, icon, tab) ->
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onNavigateToTab(tab) }
                                    .testTag("superadmin_cmd_${tab.name.lowercase()}"),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier.size(32.dp).clip(CircleShape).background(superAdminPurple.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(imageVector = icon, contentDescription = label, tint = superAdminPurple, modifier = Modifier.size(17.dp))
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Distinct KPI Row (non-duplicative targets)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DashboardKpiCard(
                title = "Total Santri",
                value = "$totalStudents",
                icon = Icons.Default.Groups,
                color = EmeraldPrimary,
                modifier = Modifier.weight(1f),
                onClick = { onNavigateToTab(MainNavigationTab.STUDENTS) }
            )
            DashboardKpiCard(
                title = "Tagihan Santri",
                value = "$totalInvoices Tagihan",
                icon = Icons.Default.AccountBalanceWallet,
                color = DanaBlue,
                modifier = Modifier.weight(1f),
                onClick = { onNavigateToTab(MainNavigationTab.FINANCE) }
            )
            DashboardKpiCard(
                title = "Izin Pending",
                value = "$pendingLeaves",
                icon = Icons.Default.PendingActions,
                color = GoldDark,
                modifier = Modifier.weight(1f),
                onClick = onOpenLeaveRequests
            )
        }
    }
}

@Composable
internal fun AdminDashboardSection(
    students: List<Student>,
    pendingLeaves: Int,
    onOpenLeaveRequests: () -> Unit = {},
    onRequestLeaveClick: () -> Unit = {},
    onAddNewStudentClick: () -> Unit = {},
    onNavigateToTab: (MainNavigationTab) -> Unit
) {
    val boardingCount = remember(students) { students.count { it.isBoarding } }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DashboardKpiCard(
                title = "Santri Mukim",
                value = "$boardingCount Santri",
                icon = Icons.Default.HomeWork,
                color = EmeraldPrimary,
                modifier = Modifier.weight(1f),
                onClick = { onNavigateToTab(MainNavigationTab.STUDENTS) }
            )
            DashboardKpiCard(
                title = "Izin Diajukan",
                value = "$pendingLeaves Menunggu",
                icon = Icons.Default.PendingActions,
                color = GoldDark,
                modifier = Modifier.weight(1f),
                onClick = onOpenLeaveRequests
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth().testTag("admin_operational_command_grid"),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Menu Admin Pesantren", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                }

                val adminModules = remember {
                    listOf(
                        Triple("Master Data", Icons.Default.Storage, MainNavigationTab.ADMIN_MASTER_DATA),
                        Triple("Disiplin", Icons.Default.Gavel, MainNavigationTab.DISCIPLINE),
                        Triple("UKS", Icons.Default.MedicalServices, MainNavigationTab.HEALTH_DESK),
                        Triple("Piket", Icons.Default.CleaningServices, MainNavigationTab.PIKET_SAMBANGAN),
                        Triple("Backup", Icons.Default.CloudSync, MainNavigationTab.ADMIN_BACKUP),
                        Triple("Laporan", Icons.Default.Assessment, MainNavigationTab.REPORTS)
                    )
                }

                adminModules.chunked(2).forEach { rowItems ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowItems.forEach { (label, icon, tab) ->
                            QuickActionChip(title = label, icon = icon, color = EmeraldPrimary, modifier = Modifier.weight(1f), onClick = { onNavigateToTab(tab) })
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TeacherDashboardSection(
    hafalanRecords: List<HafalanRecord>,
    onNavigateToTab: (MainNavigationTab) -> Unit,
    onAddHafalanClick: () -> Unit
) {
    val pendingHafalan = remember(hafalanRecords) { hafalanRecords.count { it.status == HafalanStatus.PENDING } }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DashboardKpiCard(
                title = "Setoran Menunggu",
                value = "$pendingHafalan Setoran",
                icon = Icons.Default.RateReview,
                color = StatusWarning,
                modifier = Modifier.weight(1f),
                onClick = { onNavigateToTab(MainNavigationTab.EDUCATION) }
            )
            DashboardKpiCard(
                title = "Total Riwayat",
                value = "${hafalanRecords.size} Setoran",
                icon = Icons.AutoMirrored.Filled.MenuBook,
                color = EmeraldPrimary,
                modifier = Modifier.weight(1f),
                onClick = { onNavigateToTab(MainNavigationTab.EDUCATION) }
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onAddHafalanClick,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("teacher_input_hafalan_button"),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("+ Setoran", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
            }
            OutlinedButton(
                onClick = { onNavigateToTab(MainNavigationTab.ATTENDANCE) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.FactCheck, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Presensi", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
            }
        }
        val teacherQuickActions = remember {
            listOf(
                Triple("Disiplin", Icons.Default.Gavel, MainNavigationTab.DISCIPLINE),
                Triple("UKS", Icons.Default.MedicalServices, MainNavigationTab.HEALTH_DESK),
                Triple("Laporan", Icons.Default.Assessment, MainNavigationTab.REPORTS)
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            teacherQuickActions.chunked(2).forEach { rowItems ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowItems.forEach { (label, icon, tab) ->
                        QuickActionChip(title = label, icon = icon, color = EmeraldPrimary, modifier = Modifier.weight(1f), onClick = { onNavigateToTab(tab) })
                    }
                    if (rowItems.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
internal fun TreasurerDashboardSection(
    students: List<Student>,
    invoices: List<Invoice>,
    paymentProofs: List<PaymentProofSubmission> = emptyList(),
    receipts: List<Receipt> = emptyList(),
    pocketMoneyTransactions: List<PocketMoneyTransaction> = emptyList(),
    onShowPaymentQr: (Student) -> Unit = {},
    onVerifyPaymentProof: (String, Boolean) -> Unit = { _, _ -> },
    onApproveAllPendingProofs: () -> Unit = {},
    onViewReceipt: (Receipt) -> Unit = {},
    onAddNewStudentClick: () -> Unit = {},
    onOpenGeneralNotification: () -> Unit = {},
    onOpenSyahriyah: () -> Unit = {},
    onOpenArrears: () -> Unit = {},
    onOpenPocketMoney: () -> Unit = {},
    onOpenVerifyProof: (() -> Unit)? = null,
    onOpenReceipts: (() -> Unit)? = null,
    onNavigateToTab: (MainNavigationTab) -> Unit
) {
    val (totalPaid, totalUnpaid) = remember(invoices) {
        var paid = 0L
        var unpaid = 0L
        for (inv in invoices) {
            paid += inv.paidAmount
            if (inv.status == InvoiceStatus.BELUM_LUNAS) {
                unpaid += inv.remainingBalance
            }
        }
        paid to unpaid
    }
    val pendingProofs = remember(paymentProofs) { paymentProofs.filter { it.status == PaymentProofStatus.MENUNGGU_VERIFIKASI } }
    val verifiedProofsCount = remember(paymentProofs) { paymentProofs.count { it.status == PaymentProofStatus.DITERIMA } }
    val proofsToShow = remember(paymentProofs, pendingProofs) {
        (pendingProofs + paymentProofs.filter { it.status != PaymentProofStatus.MENUNGGU_VERIFIKASI })
            .distinctBy { it.id }
            .take(3)
    }
    val recentReceipts = remember(receipts) { receipts.take(3) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TreasurerKpiSummaryRow(
            totalPaid = totalPaid,
            totalUnpaid = totalUnpaid,
            onOpenSyahriyah = onOpenSyahriyah,
            onOpenArrears = onOpenArrears
        )

        TreasurerVisualKpiChartCard(
            totalPaid = totalPaid,
            totalUnpaid = totalUnpaid,
            pendingProofCount = pendingProofs.size,
            verifiedProofCount = verifiedProofsCount,
            onNavigateToFinance = onOpenSyahriyah
        )

        // Hanya 2 aksi komunikasi & laporan yang tidak duplikat dengan KPI/Tab Keuangan
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = EmeraldContainer),
                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)),
                modifier = Modifier.weight(1f).clickable { onOpenGeneralNotification() }.testTag("treasurer_quick_general_notification_card")
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(modifier = Modifier.size(34.dp).clip(CircleShape).background(EmeraldPrimary), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Campaign, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Pemberitahuan", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = EmeraldPrimary, maxLines = 1)
                        Text("Siaran ke wali", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.weight(1f).clickable { onNavigateToTab(MainNavigationTab.REPORTS) }.testTag("treasurer_quick_reports_card")
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(modifier = Modifier.size(34.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Laporan PDF", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                        Text("Rekap & cetak", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }

        TreasurerProofVerificationCard(
            pendingCount = pendingProofs.size,
            totalProofsCount = paymentProofs.size,
            proofsToShow = proofsToShow,
            onVerifyPaymentProof = onVerifyPaymentProof,
            onApproveAllPendingProofs = onApproveAllPendingProofs,
            onOpenAll = { onOpenVerifyProof?.invoke() ?: onNavigateToTab(MainNavigationTab.FINANCE) }
        )

        if (recentReceipts.isNotEmpty()) {
            TreasurerRecentReceiptsCard(
                recentReceipts = recentReceipts,
                onViewReceipt = onViewReceipt,
                onOpenAllReceipts = { onOpenReceipts?.invoke() ?: onNavigateToTab(MainNavigationTab.FINANCE) }
            )
        }
    }
}

@Composable
private fun TreasurerKpiSummaryRow(
    totalPaid: Long,
    totalUnpaid: Long,
    onOpenSyahriyah: () -> Unit,
    onOpenArrears: () -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        DashboardKpiCard(
            title = "Pemasukan Terkumpul",
            value = SimpRepository.formatRupiah(totalPaid),
            icon = Icons.Default.CheckCircle,
            color = StatusSuccess,
            modifier = Modifier.weight(1f),
            onClick = onOpenSyahriyah
        )
        DashboardKpiCard(
            title = "Tunggakan Tagihan",
            value = SimpRepository.formatRupiah(totalUnpaid),
            icon = Icons.Default.HourglassBottom,
            color = StatusError,
            modifier = Modifier.weight(1f),
            onClick = onOpenArrears
        )
    }
}

@Composable
private fun TreasurerProofVerificationCard(
    pendingCount: Int,
    totalProofsCount: Int,
    proofsToShow: List<PaymentProofSubmission>,
    onVerifyPaymentProof: (String, Boolean) -> Unit,
    onApproveAllPendingProofs: () -> Unit,
    onOpenAll: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().testTag("treasurer_dashboard_proof_verification_card"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Verifikasi Bukti Bayar", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = EmeraldPrimary)
                    Text("$pendingCount menunggu dari $totalProofsCount bukti", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (pendingCount > 0) {
                        FilledTonalButton(
                            onClick = onApproveAllPendingProofs,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(containerColor = EmeraldPrimary, contentColor = Color.White),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 36.dp)
                        ) {
                            Text("Setujui Semua", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    TextButton(onClick = onOpenAll) {
                        Text("Buka Semua", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            proofsToShow.forEach { proof ->
                val isPending = proof.status == PaymentProofStatus.MENUNGGU_VERIFIKASI
                val isTopUp = proof.proofPurposeType == "TOPUP_SALDO"
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(1.dp, if (isPending) Color(0xFFFFB74D) else MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${proof.studentName} • ${proof.invoiceTitle}", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${proof.paymentMethod} • Pengirim: ${proof.senderAccountName}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                            Text(SimpRepository.formatRupiah(proof.amount), fontWeight = FontWeight.Black, fontSize = 13.sp, color = EmeraldPrimary)
                        }
                        if (isPending) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                OutlinedButton(onClick = { onVerifyPaymentProof(proof.id, false) }, shape = RoundedCornerShape(8.dp)) {
                                    Text("Tolak", fontSize = 10.sp, color = StatusError)
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Button(
                                    onClick = { onVerifyPaymentProof(proof.id, true) },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(if (isTopUp) "Setujui +Saldo" else "Setujui Lunas", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TreasurerRecentReceiptsCard(
    recentReceipts: List<Receipt>,
    onViewReceipt: (Receipt) -> Unit,
    onOpenAllReceipts: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().testTag("treasurer_dashboard_transaction_history_card"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Kuitansi Terbaru", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = EmeraldPrimary)
                TextButton(onClick = onOpenAllReceipts) {
                    Text("Semua Kuitansi", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            recentReceipts.forEach { rec ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth().clickable { onViewReceipt(rec) }
                ) {
                    Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rec.paymentTitle, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${rec.studentName} • ${rec.paymentMethod}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("+ ${SimpRepository.formatRupiah(rec.amount)}", fontWeight = FontWeight.Black, fontSize = 12.sp, color = StatusSuccess)
                    }
                }
            }
        }
    }
}

@Composable
private fun TreasurerVisualKpiChartCard(
    totalPaid: Long,
    totalUnpaid: Long,
    pendingProofCount: Int,
    verifiedProofCount: Int,
    onNavigateToFinance: () -> Unit
) {
    val totalBilled = (totalPaid + totalUnpaid).coerceAtLeast(1L)
    val collectionRate = ((totalPaid.toDouble() / totalBilled.toDouble()) * 100).toInt().coerceIn(0, 100)
    val monthlyData = remember(totalPaid) {
        listOf(
            "Nov" to 0.65f,
            "Des" to 0.72f,
            "Jan" to 0.80f,
            "Feb" to 0.78f,
            "Mar" to 0.88f,
            "Kini" to (collectionRate / 100f).coerceIn(0.15f, 1f)
        )
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag("treasurer_recharts_visual_kpi_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Metrik Koleksi & Verifikasi", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Surface(shape = RoundedCornerShape(6.dp), color = if (pendingProofCount > 0) StatusErrorContainer else StatusSuccessContainer) {
                    Text(
                        text = if (pendingProofCount > 0) "$pendingProofCount Pending" else "$verifiedProofCount Terverifikasi",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (pendingProofCount > 0) StatusError else StatusSuccess,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Rasio Koleksi Bulan Berjalan", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("$collectionRate% Terkumpul", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
            }
            LinearProgressIndicator(
                progress = { (collectionRate / 100f).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = EmeraldPrimary,
                trackColor = EmeraldContainer.copy(alpha = 0.5f)
            )

            Row(modifier = Modifier.fillMaxWidth().height(64.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                monthlyData.forEach { (label, ratio) ->
                    val isCurrent = label == "Kini"
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.55f)
                                .fillMaxHeight(ratio)
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(if (isCurrent) EmeraldPrimary else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(label, fontSize = 9.sp, fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal, color = if (isCurrent) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
internal fun StudentDashboardSection(
    currentUser: UserProfile,
    students: List<Student>,
    hafalanRecords: List<HafalanRecord>,
    attendanceRecords: List<AttendanceRecord>,
    madinAttendanceRecords: List<MadinAttendanceRecord> = emptyList(),
    schoolAttendanceRecords: List<SchoolAttendanceRecord> = emptyList(),
    madinSessions: List<MadinSession> = emptyList(),
    announcements: List<Announcement>,
    disciplineViolations: List<DisciplineViolationItem> = emptyList(),
    disciplineAchievements: List<DisciplineAchievementItem> = emptyList(),
    onRefreshAnnouncements: () -> Unit = {},
    onRefreshDiscipline: () -> Unit = {},
    onRequestLeaveClick: () -> Unit,
    onNavigateToTab: (MainNavigationTab) -> Unit
) {
    SantriDashboardScreen(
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
        onNavigateToTab = onNavigateToTab,
        embedInParentScroll = true
    )
}

@Composable
internal fun DirectorDashboardSection(
    students: List<Student>,
    hafalanRecords: List<HafalanRecord>,
    invoices: List<Invoice>,
    onNavigateToTab: (MainNavigationTab) -> Unit
) {
    val (totalPaid, totalUnpaid) = remember(invoices) {
        var paid = 0L
        var unpaid = 0L
        for (inv in invoices) {
            paid += inv.paidAmount
            if (inv.status == InvoiceStatus.BELUM_LUNAS) {
                unpaid += inv.remainingBalance
            }
        }
        paid to unpaid
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = GoldContainer.copy(alpha = 0.6f)),
        border = BorderStroke(1.dp, GoldDark.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Mosque, contentDescription = null, tint = GoldDark)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Ringkasan Eksekutif Pengasuh", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = GoldDark)
                }
                Surface(shape = RoundedCornerShape(6.dp), color = GoldAccent) {
                    Text("MONITORING", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF422006), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
            Text("Total Santri Binaan: ${students.size} Orang • Setoran Tahfidz: ${hafalanRecords.size} Catatan", fontSize = 12.sp)
            Text("Realisasi Kas Syahriah: ${SimpRepository.formatRupiah(totalPaid)} • Piutang: ${SimpRepository.formatRupiah(totalUnpaid)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            val directorQuickActions = remember {
                listOf(
                    Triple("Laporan", Icons.Default.Assessment, MainNavigationTab.REPORTS),
                    Triple("Audit Keamanan", Icons.Default.Security, MainNavigationTab.ADMIN_AUDIT_LOG),
                    Triple("Pembinaan", Icons.Default.Gavel, MainNavigationTab.DISCIPLINE)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                directorQuickActions.chunked(2).forEach { rowItems ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowItems.forEach { (label, icon, tab) ->
                            val chipColor = if (tab == MainNavigationTab.REPORTS) GoldDark else EmeraldPrimary
                            QuickActionChip(title = label, icon = icon, color = chipColor, modifier = Modifier.weight(1f), onClick = { onNavigateToTab(tab) })
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StudentOfficerDashboardSection(
    totalStudents: Int,
    putraCount: Int = 0,
    putriCount: Int = 0,
    attendanceRecords: List<AttendanceRecord> = emptyList(),
    madinAttendanceRecords: List<MadinAttendanceRecord> = emptyList(),
    onOpenGeneralNotification: () -> Unit = {},
    onNavigateToTab: (MainNavigationTab) -> Unit
) {
    val todayStr = remember { SimpRepository.currentDateFormatted() }
    val jamaahCount = remember(attendanceRecords, todayStr) {
        attendanceRecords.filter { it.date == todayStr && it.sessionName.startsWith("Shalat", ignoreCase = true) }
            .map { it.studentId }.distinct().size
    }
    val madinCount = remember(madinAttendanceRecords, todayStr) {
        madinAttendanceRecords.filter { it.date == todayStr }.map { it.studentId }.distinct().size
    }
    val kegiatanCount = remember(attendanceRecords, todayStr) {
        attendanceRecords.filter { it.date == todayStr && !it.sessionName.startsWith("Shalat", ignoreCase = true) }
            .map { it.studentId }.distinct().size
    }

    val pendingClassesList = remember(totalStudents, jamaahCount, madinCount, kegiatanCount) {
        if (totalStudents == 0) emptyList()
        else listOf(
            PendingAttendanceClassItem("pend_01", "Jamaah • Shalat 5 Waktu", "Absensi Jamaah 5 Waktu Masjid Utama", "03:45 WIB", (totalStudents - jamaahCount).coerceAtLeast(0)),
            PendingAttendanceClassItem("pend_02", "Madin • Kelas Diniyah", "Pengajian Kitab Kuning", "05:30 WIB", (totalStudents - madinCount).coerceAtLeast(0)),
            PendingAttendanceClassItem("pend_03", "Kegiatan Harian & Asrama", "Halaqah Pagi, Ro'an & Absensi Malam", "06:30 WIB", (totalStudents - kegiatanCount).coerceAtLeast(0))
        ).filter { it.unrecordedCount > 0 }
    }

    val putraProgress = if (totalStudents > 0) putraCount.toFloat() / totalStudents else 0f
    val putriProgress = if (totalStudents > 0) putriCount.toFloat() / totalStudents else 0f

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth().testTag("pengurus_dashboard_three_channel_card"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f))
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Presensi Jamaah, Madin & Kegiatan", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Button(
                        onClick = { onNavigateToTab(MainNavigationTab.ATTENDANCE) },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("pengurus_open_attendance_hub_button")
                    ) {
                        Text("Buka Absen", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // 3 Read-Only Live Status Counters (No redundant navigation button on every tile)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusChannelSummaryTile("JAMAAH", "$jamaahCount Log", "5 Waktu", EmeraldPrimary, EmeraldContainer, Modifier.weight(1f))
                    StatusChannelSummaryTile("MADIN", "$madinCount Log", "4 Kitab", GoldDark, StatusWarningContainer, Modifier.weight(1f))
                    StatusChannelSummaryTile("KEGIATAN", "$kegiatanCount Log", "Harian", StatusInfo, StatusInfoContainer, Modifier.weight(1f))
                }
            }
        }

        // Akses Menu Pemberitahuan & Siaran WA Wali Santri untuk Pengurus
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = EmeraldContainer.copy(alpha = 0.7f)),
            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable { onNavigateToTab(MainNavigationTab.ANNOUNCEMENTS) }
                .testTag("pengurus_quick_pemberitahuan_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(EmeraldPrimary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Campaign,
                        contentDescription = "Menu Pemberitahuan Pengurus",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pemberitahuan",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        color = EmeraldPrimary,
                        maxLines = 1
                    )
                    Text(
                        text = "Siaran WA wali & pengumuman pondok",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Button(
                    onClick = onOpenGeneralNotification,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("pengurus_quick_wa_broadcast_button")
                ) {
                    Text("Siaran WA", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProgressRingCard(title = "Putra", value = "$putraCount", progress = putraProgress, color = EmeraldPrimary, modifier = Modifier.weight(1f))
                ProgressRingCard(title = "Putri", value = "$putriCount", progress = putriProgress, color = Color(0xFFDB2777), modifier = Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProgressRingCard(title = "Total", value = "$totalStudents", progress = 1f, color = StatusInfo, modifier = Modifier.weight(1f))
                ProgressRingCard(title = "Pending", value = "${pendingClassesList.size} Sesi", progress = if (pendingClassesList.isEmpty()) 0f else 0.4f, color = StatusError, modifier = Modifier.weight(1f))
            }
        }

        if (pendingClassesList.isNotEmpty()) {
            PendingAttendanceWidget(
                pendingClasses = pendingClassesList,
                onNavigateToAttendance = { onNavigateToTab(MainNavigationTab.ATTENDANCE) }
            )
        }
    }
}

@Composable
private fun StatusChannelSummaryTile(
    title: String,
    value: String,
    subtitle: String,
    accent: Color,
    container: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = container.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = accent, maxLines = 1)
            Text(value, fontSize = 14.sp, fontWeight = FontWeight.Black, maxLines = 1)
            Text(subtitle, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
fun PendingAttendanceWidget(
    pendingClasses: List<PendingAttendanceClassItem>,
    onNavigateToAttendance: (className: String) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth().testTag("pending_attendance_widget"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, StatusError.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(modifier = Modifier.size(34.dp).clip(CircleShape).background(StatusErrorContainer), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.PriorityHigh, contentDescription = "Peringatan Absen Pending", tint = StatusError, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("SESI BELUM DIABSEN (${pendingClasses.size})", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StatusError)
                }
                Button(
                    onClick = { onNavigateToAttendance("ALL") },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Input Absen", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            pendingClasses.forEach { item ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.className, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text("${item.sessionTitle} (${item.unrecordedCount} Santri)", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(item.scheduledTime, fontSize = 10.sp, color = StatusError, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
