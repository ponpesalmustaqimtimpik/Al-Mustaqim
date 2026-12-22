package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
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
import androidx.compose.ui.window.Dialog
import com.example.data.model.Announcement
import com.example.data.model.Invoice
import com.example.data.model.LeaveRequest
import com.example.data.model.PaymentProofSubmission
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.Student
import com.example.data.model.StudentRfidCard
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.service.DisciplineNotification
import com.example.service.DisciplineNotificationService
import com.example.service.PocketMoneyNotification
import com.example.service.PocketMoneyNotificationService
import com.example.service.StudentAttendanceNotification
import com.example.service.StudentAttendanceNotificationService
import com.example.ui.DisciplineNotificationHistoryCard
import com.example.ui.PocketMoneyNotificationHistoryCard
import com.example.ui.RoleNotificationGenerator
import com.example.ui.StudentAttendanceNotificationHistoryCard
import com.example.ui.components.BulkWhatsAppBroadcastDialog
import com.example.ui.components.PesantrenKopSuratHeader
import com.example.ui.components.WaMessageTemplateStore
import com.example.ui.components.WaNotificationCategory
import com.example.ui.theme.*
import com.example.util.WhatsAppIntentDispatcher

private data class AnnouncementCategoryOption(
    val value: String,
    val label: String
)

private val ANNOUNCEMENT_CATEGORY_OPTIONS = listOf(
    AnnouncementCategoryOption("Pengumuman Umum", "Umum"),
    AnnouncementCategoryOption("Jadwal Kegiatan", "Kegiatan"),
    AnnouncementCategoryOption("Jadwal Sambangan", "Sambangan"),
    AnnouncementCategoryOption("Kajian Akbar", "Kajian"),
    AnnouncementCategoryOption("Jadwal Libur", "Libur"),
    AnnouncementCategoryOption("Info Asrama", "Asrama")
)

@Composable
fun PemberitahuanScreen(
    currentUser: UserProfile,
    students: List<Student>,
    invoices: List<Invoice>,
    pocketMoneyTransactions: List<PocketMoneyTransaction>,
    announcements: List<Announcement>,
    onAddAnnouncement: (title: String, content: String, category: String, isImportant: Boolean) -> Unit,
    onDeleteAnnouncement: (String) -> Unit,
    onRefreshAnnouncements: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onNavigateBack: () -> Unit,
    attendanceNotifications: List<StudentAttendanceNotification> = emptyList(),
    onMarkAttendanceNotifRead: (String) -> Unit = {},
    onMarkAllAttendanceNotifRead: (String?) -> Unit = {},
    pocketMoneyNotifications: List<PocketMoneyNotification> = emptyList(),
    onMarkPocketMoneyNotifRead: (String) -> Unit = {},
    onMarkAllPocketMoneyNotifRead: (String?) -> Unit = {},
    leaveRequests: List<LeaveRequest> = emptyList(),
    disciplineNotifications: List<DisciplineNotification> = emptyList(),
    rfidCards: Map<String, StudentRfidCard> = emptyMap(),
    onMarkDisciplineNotifRead: (String) -> Unit = {},
    onMarkAllDisciplineNotifRead: (String?) -> Unit = {},
    onMarkAllNotificationsRead: () -> Unit = {},
    onCleanupExpiredNotifications: () -> Unit = {},
    onPayInvoice: (Invoice) -> Unit = {},
    onSubmitPaymentProof: (PaymentProofSubmission) -> Unit = {},
    onApproveLeaveRequest: (LeaveRequest) -> Unit = {},
    onRejectLeaveRequest: (LeaveRequest) -> Unit = {},
    onOpenDisciplineTab: () -> Unit = {}
) {
    val context = LocalContext.current
    BackHandler(onBack = onNavigateBack)

    LaunchedEffect(currentUser.id) {
        RoleNotificationGenerator.loadReadNotificationIds(context, currentUser.id)
        onCleanupExpiredNotifications()
    }

    val readIds by RoleNotificationGenerator.readNotificationIds.collectAsState()

    var showCreateDialog by remember { mutableStateOf(false) }
    var showBroadcastDialog by remember { mutableStateOf(false) }
    var broadcastCategory by remember { mutableStateOf(WaNotificationCategory.PENGUMUMAN_UMUM) }
    var selectedAnnouncement by remember { mutableStateOf<Announcement?>(null) }
    var announcementPendingDelete by remember { mutableStateOf<Announcement?>(null) }
    var topUpTargetStudent by remember { mutableStateOf<Student?>(null) }
    var selectedUnifiedFilter by remember { mutableStateOf(PemberitahuanFilterCategory.SEMUA) }
    var selectedCategoryFilter by remember { mutableStateOf("Semua") }
    var selectedAttendanceStatusFilter by remember { mutableStateOf("Semua") }

    val studentById = remember(students) { students.associateBy { it.id } }

    val scopedAttendanceNotifs = remember(attendanceNotifications, currentUser) {
        StudentAttendanceNotificationService.instance.filterForRole(
            items = attendanceNotifications,
            user = currentUser,
            applyModeFilter = false
        )
    }

    val filteredAttendanceNotifs = remember(
        scopedAttendanceNotifs,
        selectedAttendanceStatusFilter,
        selectedUnifiedFilter
    ) {
        val byStatus = if (selectedAttendanceStatusFilter == "Semua") {
            scopedAttendanceNotifs
        } else {
            scopedAttendanceNotifs.filter { item ->
                val code = (item.statusCode.ifBlank { item.status }).uppercase()
                when (selectedAttendanceStatusFilter) {
                    "Hadir" -> code == "H" || code.contains("HADIR")
                    "Izin" -> code == "I" || code.contains("IZIN")
                    "Sakit" -> code == "S" || code.contains("SAKIT")
                    "Alfa" -> code == "A" || code.contains("ALPA") || code.contains("ALFA") || code.contains("GHOIB")
                    else -> true
                }
            }
        }
        if (selectedUnifiedFilter == PemberitahuanFilterCategory.BELUM_DIBACA) {
            byStatus.filter { !it.isRead }
        } else {
            byStatus
        }
    }

    val unreadAttendanceCount = remember(scopedAttendanceNotifs) {
        scopedAttendanceNotifs.count { !it.isRead }
    }

    val scopedPocketMoneyNotifs = remember(pocketMoneyNotifications, currentUser) {
        PocketMoneyNotificationService.instance.filterForRole(
            items = pocketMoneyNotifications,
            user = currentUser
        )
    }

    val displayedPocketMoneyNotifs = remember(scopedPocketMoneyNotifs, selectedUnifiedFilter) {
        if (selectedUnifiedFilter == PemberitahuanFilterCategory.BELUM_DIBACA) {
            scopedPocketMoneyNotifs.filter { !it.isRead }
        } else {
            scopedPocketMoneyNotifs
        }
    }

    val unreadPocketMoneyCount = remember(scopedPocketMoneyNotifs) {
        scopedPocketMoneyNotifs.count { !it.isRead }
    }

    val scopedDisciplineNotifs = remember(disciplineNotifications, currentUser) {
        DisciplineNotificationService.instance.filterForRole(
            items = disciplineNotifications,
            user = currentUser
        )
    }

    val displayedDisciplineNotifs = remember(scopedDisciplineNotifs, selectedUnifiedFilter) {
        if (selectedUnifiedFilter == PemberitahuanFilterCategory.BELUM_DIBACA) {
            scopedDisciplineNotifs.filter { !it.isRead }
        } else {
            scopedDisciplineNotifs
        }
    }

    val unreadDisciplineCount = remember(scopedDisciplineNotifs) {
        scopedDisciplineNotifs.count { !it.isRead }
    }

    val unpaidInvoiceAlerts = remember(invoices, currentUser) {
        resolveUnpaidInvoiceAlerts(invoices, currentUser)
    }

    val displayedInvoices = remember(unpaidInvoiceAlerts, selectedUnifiedFilter, readIds) {
        if (selectedUnifiedFilter == PemberitahuanFilterCategory.BELUM_DIBACA) {
            unpaidInvoiceAlerts.filter { "action_inv_${it.id}" !in readIds }
        } else {
            unpaidInvoiceAlerts
        }
    }

    val lowBalanceEntries = remember(students, pocketMoneyTransactions, rfidCards, currentUser) {
        resolveLowBalanceNotificationStudents(
            students = students,
            transactions = pocketMoneyTransactions,
            rfidCards = rfidCards,
            user = currentUser
        )
    }

    val displayedLowBalance = remember(lowBalanceEntries, selectedUnifiedFilter, readIds) {
        if (selectedUnifiedFilter == PemberitahuanFilterCategory.BELUM_DIBACA) {
            lowBalanceEntries.filter { "action_lowbal_${it.student.id}" !in readIds }
        } else {
            lowBalanceEntries
        }
    }

    val pendingLeaveRequests = remember(leaveRequests, currentUser) {
        resolvePendingLeaveRequestsForUser(leaveRequests, currentUser)
    }

    val displayedPendingLeaves = remember(pendingLeaveRequests, selectedUnifiedFilter, readIds) {
        if (selectedUnifiedFilter == PemberitahuanFilterCategory.BELUM_DIBACA) {
            pendingLeaveRequests.filter { "action_leave_${it.id}" !in readIds }
        } else {
            pendingLeaveRequests
        }
    }

    val unreadInvoiceCount = remember(unpaidInvoiceAlerts, readIds) {
        unpaidInvoiceAlerts.count { "action_inv_${it.id}" !in readIds }
    }
    val unreadLowBalanceCount = remember(lowBalanceEntries, readIds) {
        lowBalanceEntries.count { "action_lowbal_${it.student.id}" !in readIds }
    }
    val unreadPendingLeaveCount = remember(pendingLeaveRequests, readIds) {
        pendingLeaveRequests.count { "action_leave_${it.id}" !in readIds }
    }

    val totalUnreadCount = unreadAttendanceCount +
        unreadPocketMoneyCount +
        unreadDisciplineCount +
        unreadInvoiceCount +
        unreadLowBalanceCount +
        unreadPendingLeaveCount

    val filteredAnnouncements = remember(announcements, selectedCategoryFilter) {
        if (selectedCategoryFilter == "Semua") announcements
        else announcements.filter { it.category.equals(selectedCategoryFilter, ignoreCase = true) }
    }

    val showInvoicesSection = shouldShowPemberitahuanSection(selectedUnifiedFilter, PemberitahuanSectionType.INVOICES)
    val showLowBalanceSection = shouldShowPemberitahuanSection(selectedUnifiedFilter, PemberitahuanSectionType.LOW_BALANCE)
    val showLeaveApprovalsSection = shouldShowPemberitahuanSection(selectedUnifiedFilter, PemberitahuanSectionType.LEAVE_APPROVALS)
    val showDisciplineSection = shouldShowPemberitahuanSection(selectedUnifiedFilter, PemberitahuanSectionType.DISCIPLINE)
    val showAttendanceSection = shouldShowPemberitahuanSection(selectedUnifiedFilter, PemberitahuanSectionType.ATTENDANCE)
    val showPocketMoneySection = shouldShowPemberitahuanSection(selectedUnifiedFilter, PemberitahuanSectionType.POCKET_MONEY)
    val showAnnouncementsSection = shouldShowPemberitahuanSection(selectedUnifiedFilter, PemberitahuanSectionType.ANNOUNCEMENTS)
    val isUnreadFilter = selectedUnifiedFilter == PemberitahuanFilterCategory.BELUM_DIBACA

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("pemberitahuan_screen")
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Header ringkas + ikon aksi cepat
            item(key = "pemberitahuan_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pemberitahuan",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (totalUnreadCount > 0) {
                                "$totalUnreadCount pemberitahuan belum dibaca"
                            } else {
                                "Semua pemberitahuan sudah dibaca"
                            },
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onRefreshAnnouncements,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("pemberitahuan_refresh_announcements_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Muat Ulang Pengumuman",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onOpenNotificationSettings,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("pemberitahuan_open_notif_settings_card")
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = "Pengaturan Notifikasi",
                                tint = GoldDark
                            )
                        }
                    }
                }
            }

            // 1b. Tombol Batch "Tandai Semua Dibaca" + Info Auto-Cleanup 45 Hari
            item(key = "pemberitahuan_mark_all_read_bar") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sinkronisasi Status Baca Multi-Perangkat",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Riwayat dibaca > 45 hari dibersihkan otomatis",
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = {
                                val scopedStudentId = if (currentUser.role.isPersonalScopeOnly) {
                                    currentUser.linkedStudentId
                                } else {
                                    null
                                }
                                onMarkAllNotificationsRead()
                                onMarkAllAttendanceNotifRead(scopedStudentId)
                                onMarkAllPocketMoneyNotifRead(scopedStudentId)
                                onMarkAllDisciplineNotifRead(scopedStudentId)
                            },
                            enabled = totalUnreadCount > 0,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = EmeraldPrimary,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("pemberitahuan_mark_all_read_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DoneAll,
                                contentDescription = "Tandai Semua Dibaca",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (totalUnreadCount > 0) {
                                    "Tandai Semua Dibaca ($totalUnreadCount)"
                                } else {
                                    "Tandai Semua Dibaca"
                                },
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 1c. Baris Chip Filter Kategori Terpadu
            item(key = "pemberitahuan_unified_category_filters") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PemberitahuanFilterCategory.entries.forEach { category ->
                        val isSelected = selectedUnifiedFilter == category
                        val countBadge = when (category) {
                            PemberitahuanFilterCategory.SEMUA -> null
                            PemberitahuanFilterCategory.BELUM_DIBACA -> totalUnreadCount
                            PemberitahuanFilterCategory.PRESENSI -> scopedAttendanceNotifs.size
                            PemberitahuanFilterCategory.UANG_SAKU_TAGIHAN ->
                                unpaidInvoiceAlerts.size + lowBalanceEntries.size + scopedPocketMoneyNotifs.size
                            PemberitahuanFilterCategory.TAKZIRAN_IZIN ->
                                pendingLeaveRequests.size + scopedDisciplineNotifs.size
                        }
                        val labelText = if (countBadge != null && countBadge > 0) {
                            "${category.label} ($countBadge)"
                        } else {
                            category.label
                        }
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedUnifiedFilter = category },
                            label = {
                                Text(
                                    text = labelText,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldPrimary,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("pemberitahuan_unified_filter_${category.testTagKey}")
                        )
                    }
                }
            }

            // 2. Dua tombol aksi utama (Kirim WA & Buat Pengumuman — khusus non-personal staff)
            if (currentUser.role != UserRole.GUARDIAN && currentUser.role != UserRole.STUDENT) {
                item(key = "pemberitahuan_actions") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                broadcastCategory = WaNotificationCategory.PENGUMUMAN_UMUM
                                showBroadcastDialog = true
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("pemberitahuan_open_wa_broadcast_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Kirim WA Wali",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (currentUser.role.canAccessBroadcastNotifications) {
                            OutlinedButton(
                                onClick = { showCreateDialog = true },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.2.dp, EmeraldPrimary),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("pemberitahuan_create_announcement_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Pengumuman",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            if (isUnreadFilter && totalUnreadCount == 0) {
                item(key = "unread_all_clear_empty") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pemberitahuan_unread_empty")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DoneAll,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = "Semua pemberitahuan sudah dibaca!",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // 2a. Kartu Aksi Cepat: Permohonan Izin (khusus Pengurus & Admin)
            if (showLeaveApprovalsSection && displayedPendingLeaves.isNotEmpty()) {
                item(key = "actionable_leave_section_header") {
                    Text(
                        text = "Permohonan Izin Menunggu Persetujuan (${displayedPendingLeaves.size})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                items(
                    items = displayedPendingLeaves.take(15),
                    key = { "action_leave_${it.id}" }
                ) { req ->
                    val notifKey = "action_leave_${req.id}"
                    ActionableLeaveRequestNotificationCard(
                        request = req,
                        isRead = notifKey in readIds,
                        onMarkAsRead = {
                            RoleNotificationGenerator.markAsRead(context, currentUser.id, notifKey)
                        },
                        onApproveClick = { onApproveLeaveRequest(req) },
                        onRejectClick = { onRejectLeaveRequest(req) }
                    )
                }
            }

            // 2b. Kartu Aksi Cepat: Tagihan Syahriyah Belum Lunas -> Bayar Tagihan
            if (showInvoicesSection && displayedInvoices.isNotEmpty()) {
                item(key = "actionable_invoice_section_header") {
                    Text(
                        text = if (currentUser.role.isPersonalScopeOnly) {
                            "Tagihan Syahriyah Aktif (${displayedInvoices.size})"
                        } else {
                            "Tagihan Syahriyah Belum Lunas (${displayedInvoices.size})"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                items(
                    items = displayedInvoices.take(15),
                    key = { "action_inv_${it.id}" }
                ) { inv ->
                    val notifKey = "action_inv_${inv.id}"
                    ActionableInvoiceNotificationCard(
                        invoice = inv,
                        isRead = notifKey in readIds,
                        canPayInvoice = currentUser.role.canAccessQrisDana,
                        onMarkAsRead = {
                            RoleNotificationGenerator.markAsRead(context, currentUser.id, notifKey)
                        },
                        onPayClick = { onPayInvoice(inv) }
                    )
                }
            }

            // 2c. Kartu Aksi Cepat: Saldo Uang Saku Rendah -> Top-Up / Konfirmasi
            if (showLowBalanceSection && displayedLowBalance.isNotEmpty()) {
                item(key = "actionable_lowbal_section_header") {
                    Text(
                        text = "Peringatan Saldo Uang Saku Rendah (${displayedLowBalance.size})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                items(
                    items = displayedLowBalance.take(15),
                    key = { "action_lowbal_${it.student.id}" }
                ) { entry ->
                    val notifKey = "action_lowbal_${entry.student.id}"
                    ActionableLowBalanceNotificationCard(
                        entry = entry,
                        isRead = notifKey in readIds,
                        canTopUpConfirm = currentUser.role.canDepositPocketMoney,
                        onMarkAsRead = {
                            RoleNotificationGenerator.markAsRead(context, currentUser.id, notifKey)
                        },
                        onTopUpConfirmClick = {
                            topUpTargetStudent = entry.student
                        }
                    )
                }
            }

            // 2d. Riwayat Pemberitahuan Rekap Takziran & Penyelesaian Pembinaan (Real-Time Cloud Sync)
            if (showDisciplineSection && (!isUnreadFilter || displayedDisciplineNotifs.isNotEmpty())) {
                item(key = "discipline_notif_section_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (currentUser.role == UserRole.GUARDIAN) {
                                    "Rekap Takziran & Pembinaan Anak (Live)"
                                } else {
                                    "Rekap Takziran & Pembinaan Santri (Live)"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${displayedDisciplineNotifs.size} catatan • $unreadDisciplineCount belum dibaca",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (unreadDisciplineCount > 0) {
                            TextButton(
                                onClick = {
                                    val scopedStudentId = if (currentUser.role.isPersonalScopeOnly) {
                                        currentUser.linkedStudentId
                                    } else {
                                        null
                                    }
                                    onMarkAllDisciplineNotifRead(scopedStudentId)
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("pemberitahuan_mark_all_discipline_read")
                            ) {
                                Text("Tandai Dibaca", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (displayedDisciplineNotifs.isEmpty()) {
                    item(key = "discipline_notif_empty") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Belum ada pembaruan takziran atau penyelesaian pembinaan.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                } else {
                    items(
                        items = displayedDisciplineNotifs.take(25),
                        key = { "disc_${it.id}" }
                    ) { discNotif ->
                        val targetStudent = studentById[discNotif.studentId]
                        val canSendWa = !currentUser.role.isPersonalScopeOnly
                        DisciplineNotificationHistoryCard(
                            notification = discNotif,
                            onMarkAsRead = { onMarkDisciplineNotifRead(discNotif.id) },
                            onOpenDisciplineAction = onOpenDisciplineTab,
                            onSendWhatsAppClick = if (canSendWa && targetStudent != null) {
                                {
                                    val msg = buildString {
                                        append("Assalamu'alaikum Wr. Wb. Menginformasikan perkembangan pembinaan kedisiplinan ananda ")
                                        append("${discNotif.studentName} (NIS: ${discNotif.nis}): ")
                                        append(discNotif.message)
                                        append(" Pencatat: ${discNotif.recordedBy}.")
                                    }
                                    val sent = WhatsAppIntentDispatcher.sendNotification(
                                        context = context,
                                        phoneNumber = targetStudent.guardianPhone,
                                        message = msg,
                                        chooserTitle = "Kirim Rekap Takzir WA (${targetStudent.fullName})"
                                    )
                                    if (!sent) {
                                        Toast.makeText(
                                            context,
                                            "Nomor WhatsApp Wali belum tersedia atau WhatsApp tidak terpasang.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            } else {
                                null
                            }
                        )
                    }
                }
            }

            // 2e. Riwayat Pemberitahuan Kehadiran Absensi Per Santri (Real-Time Cloud Sync)
            if (showAttendanceSection && (!isUnreadFilter || filteredAttendanceNotifs.isNotEmpty())) {
                item(key = "attendance_notif_section_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (currentUser.role == UserRole.GUARDIAN) {
                                        "Pemberitahuan Kehadiran Anak (Live)"
                                    } else {
                                        "Pemberitahuan Kehadiran Santri (Live)"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${filteredAttendanceNotifs.size} catatan • $unreadAttendanceCount belum dibaca",
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (unreadAttendanceCount > 0) {
                                TextButton(
                                    onClick = {
                                        val scopedStudentId = if (currentUser.role.isPersonalScopeOnly) {
                                            currentUser.linkedStudentId
                                        } else {
                                            null
                                        }
                                        onMarkAllAttendanceNotifRead(scopedStudentId)
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("pemberitahuan_mark_all_attendance_read")
                                ) {
                                    Text("Tandai Dibaca", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("Semua", "Hadir", "Izin", "Sakit", "Alfa").forEach { statusLabel ->
                                val isSelected = selectedAttendanceStatusFilter == statusLabel
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectedAttendanceStatusFilter = statusLabel },
                                    label = {
                                        Text(
                                            text = statusLabel,
                                            fontSize = 11.5.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    modifier = Modifier.testTag("pemberitahuan_att_filter_${statusLabel.lowercase()}")
                                )
                            }
                        }
                    }
                }

                if (filteredAttendanceNotifs.isEmpty()) {
                    item(key = "attendance_notif_empty") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Belum ada pembaruan kehadiran santri pada filter ini.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                } else {
                    items(
                        items = filteredAttendanceNotifs.take(30),
                        key = { "att_${it.id}" }
                    ) { attNotif ->
                        val targetStudent = studentById[attNotif.studentId]
                        val canSendWa = currentUser.role != UserRole.GUARDIAN &&
                            currentUser.role != UserRole.STUDENT
                        StudentAttendanceNotificationHistoryCard(
                            notification = attNotif,
                            onMarkAsRead = { onMarkAttendanceNotifRead(attNotif.id) },
                            onSendWhatsAppClick = if (canSendWa && targetStudent != null) {
                                {
                                    val msg = WaMessageTemplateStore.formatStudentAttendanceWhatsAppMessage(
                                        studentName = attNotif.studentName,
                                        nis = attNotif.nis,
                                        sessionName = attNotif.sessionName,
                                        statusLabel = attNotif.status,
                                        date = attNotif.date,
                                        time = attNotif.timestamp,
                                        recordedBy = attNotif.recordedBy,
                                        context = context
                                    )
                                    val sent = WhatsAppIntentDispatcher.sendNotification(
                                        context = context,
                                        phoneNumber = targetStudent.guardianPhone,
                                        message = msg,
                                        chooserTitle = "Kirim Notifikasi WA (${targetStudent.fullName})"
                                    )
                                    if (!sent) {
                                        Toast.makeText(
                                            context,
                                            "Nomor WhatsApp Wali belum tersedia atau WhatsApp tidak terpasang.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            } else {
                                null
                            }
                        )
                    }
                }
            }

            // 2f. Riwayat Pemberitahuan Jatah Rutin Mingguan & Pembatasan Jajan Harian (Real-Time Cloud Sync)
            if (showPocketMoneySection && (!isUnreadFilter || displayedPocketMoneyNotifs.isNotEmpty())) {
                item(key = "pocket_money_notif_section_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (currentUser.role == UserRole.GUARDIAN) {
                                    "Info Jatah Mingguan & Limit Jajan Anak (Live)"
                                } else {
                                    "Info Jatah Mingguan & Limit Jajan Santri (Live)"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${displayedPocketMoneyNotifs.size} catatan • $unreadPocketMoneyCount belum dibaca",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (currentUser.role != UserRole.GUARDIAN && currentUser.role != UserRole.STUDENT) {
                                IconButton(
                                    onClick = {
                                        broadcastCategory = WaNotificationCategory.POCKET_MONEY_WEEKLY_SCHEDULE
                                        showBroadcastDialog = true
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("pemberitahuan_broadcast_pm_schedule_wa_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Broadcast Info Jatah Mingguan & Limit Jajan ke WA Wali",
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (unreadPocketMoneyCount > 0) {
                                TextButton(
                                    onClick = {
                                        val scopedStudentId = if (currentUser.role.isPersonalScopeOnly) {
                                            currentUser.linkedStudentId
                                        } else {
                                            null
                                        }
                                        onMarkAllPocketMoneyNotifRead(scopedStudentId)
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("pemberitahuan_mark_all_pm_read")
                                ) {
                                    Text("Tandai Dibaca", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                if (displayedPocketMoneyNotifs.isEmpty()) {
                    item(key = "pocket_money_notif_empty") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Belum ada pembaruan jatah mingguan (Malam Senin Rp 20.000 & Jumat Rp 15.000) atau perubahan batas jajan.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                } else {
                    items(
                        items = displayedPocketMoneyNotifs.take(25),
                        key = { "pm_${it.id}" }
                    ) { pmNotif ->
                        val targetStudent = studentById[pmNotif.studentId]
                        val canSendWa = currentUser.role != UserRole.GUARDIAN &&
                            currentUser.role != UserRole.STUDENT
                        PocketMoneyNotificationHistoryCard(
                            notification = pmNotif,
                            onMarkAsRead = { onMarkPocketMoneyNotifRead(pmNotif.id) },
                            onSendWhatsAppClick = if (canSendWa && targetStudent != null) {
                                {
                                    val msg = WaMessageTemplateStore.formatPocketMoneyWeeklyScheduleWhatsAppMessage(
                                        student = targetStudent,
                                        dailyLimit = pmNotif.dailyLimit,
                                        currentBalance = pmNotif.currentBalance,
                                        officerName = pmNotif.recordedBy.ifBlank { currentUser.name },
                                        context = context,
                                        weeklyLimit = pmNotif.weeklyLimit,
                                        weeklyLimitStatusLabel = pmNotif.weeklyLimitStatusLabel,
                                        updatedAtLabel = "${pmNotif.date}, ${pmNotif.timestamp}".trim(' ', ',')
                                    )
                                    val sent = WhatsAppIntentDispatcher.sendNotification(
                                        context = context,
                                        phoneNumber = targetStudent.guardianPhone,
                                        message = msg,
                                        chooserTitle = "Kirim Info Uang Saku WA (${targetStudent.fullName})"
                                    )
                                    if (!sent) {
                                        Toast.makeText(
                                            context,
                                            "Nomor WhatsApp Wali belum tersedia atau WhatsApp tidak terpasang.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            } else {
                                null
                            }
                        )
                    }
                }
            }

            // 3. Filter kategori pengumuman (ringkas)
            if (showAnnouncementsSection) {
                item(key = "pemberitahuan_board_filter") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Pengumuman",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${filteredAnnouncements.size} info",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedCategoryFilter == "Semua",
                                onClick = { selectedCategoryFilter = "Semua" },
                                label = {
                                    Text(
                                        text = "Semua",
                                        fontSize = 12.sp,
                                        fontWeight = if (selectedCategoryFilter == "Semua") FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                modifier = Modifier.testTag("pemberitahuan_filter_semua")
                            )
                            ANNOUNCEMENT_CATEGORY_OPTIONS.forEach { option ->
                                val isSelected = selectedCategoryFilter == option.value
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectedCategoryFilter = option.value },
                                    label = {
                                        Text(
                                            text = option.label,
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    modifier = Modifier.testTag(
                                        "pemberitahuan_filter_${option.value.lowercase().replace(" ", "_")}"
                                    )
                                )
                            }
                        }
                    }
                }

                // 4. Daftar pengumuman
                if (filteredAnnouncements.isEmpty()) {
                    item(key = "pemberitahuan_empty_board") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsNone,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(32.dp)
                                )
                                Text(
                                    text = "Belum ada pengumuman",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(filteredAnnouncements, key = { it.id }) { announcement ->
                        SimpleAnnouncementItemCard(
                            announcement = announcement,
                            canDelete = currentUser.role.canAccessBroadcastNotifications,
                            onClick = { selectedAnnouncement = announcement },
                            onDeleteClick = { announcementPendingDelete = announcement }
                        )
                    }
                }
            }
        }
    }

    topUpTargetStudent?.let { targetStudent ->
        val syntheticTopUpInvoice = Invoice(
            id = "topup_${targetStudent.id}_${System.currentTimeMillis().toString().takeLast(4)}",
            invoiceNumber = "TOPUP-${targetStudent.nis.ifBlank { "2026" }}",
            studentId = targetStudent.id,
            studentName = targetStudent.fullName,
            guardianName = targetStudent.guardianName.ifBlank { currentUser.name },
            title = "Setoran Uang Saku Santri (Top-Up Saldo)",
            category = "Setoran Uang Saku",
            amount = 100_000L,
            dueDate = "Hari Ini",
            createdAt = "Hari Ini"
        )
        UploadPaymentProofDialog(
            invoice = syntheticTopUpInvoice,
            currentUser = currentUser,
            accessibleStudents = students,
            initialPurposeType = "TOPUP_SALDO",
            onDismiss = { topUpTargetStudent = null },
            onSubmitProof = { proof ->
                onSubmitPaymentProof(proof)
                topUpTargetStudent = null
            }
        )
    }

    if (showBroadcastDialog) {
        BulkWhatsAppBroadcastDialog(
            invoices = invoices,
            students = students,
            pocketMoneyTransactions = pocketMoneyTransactions,
            initialCategory = broadcastCategory,
            onDismiss = { showBroadcastDialog = false },
            onBroadcastCompleted = { count ->
                showBroadcastDialog = false
                Toast.makeText(
                    context,
                    "Pesan siap dikirim ke $count wali santri",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    if (showCreateDialog) {
        CreateAnnouncementDialog(
            onDismiss = { showCreateDialog = false },
            onSubmit = { title, content, category, isImportant ->
                onAddAnnouncement(title, content, category, isImportant)
                showCreateDialog = false
            }
        )
    }

    selectedAnnouncement?.let { announcement ->
        AnnouncementDetailDialog(
            announcement = announcement,
            onDismiss = { selectedAnnouncement = null }
        )
    }

    announcementPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { announcementPendingDelete = null },
            title = { Text("Hapus Pengumuman?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "\"${target.title}\" akan dihapus.",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteAnnouncement(target.id)
                        announcementPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { announcementPendingDelete = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun SimpleAnnouncementItemCard(
    announcement: Announcement,
    canDelete: Boolean,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val shortCategory = ANNOUNCEMENT_CATEGORY_OPTIONS
        .firstOrNull { it.value.equals(announcement.category, ignoreCase = true) }
        ?.label
        ?: announcement.category

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (announcement.isImportant) GoldAccent.copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("announcement_item_${announcement.id}")
    ) {
        PesantrenKopSuratHeader()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (announcement.isImportant) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(GoldAccent)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = EmeraldPrimary.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = shortCategory,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = EmeraldPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = announcement.date,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (canDelete) {
                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("delete_announcement_${announcement.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Hapus Pengumuman",
                            tint = StatusError,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Text(
                text = announcement.title,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 8.dp)
            )

            Text(
                text = announcement.content,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 8.dp)
            )
        }
    }
}

@Composable
private fun CreateAnnouncementDialog(
    onDismiss: () -> Unit,
    onSubmit: (title: String, content: String, category: String, isImportant: Boolean) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(ANNOUNCEMENT_CATEGORY_OPTIONS.first().value) }
    var isImportant by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("create_announcement_dialog")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Buat Pengumuman",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup")
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Judul") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("announcement_title_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ANNOUNCEMENT_CATEGORY_OPTIONS.forEach { option ->
                        FilterChip(
                            selected = selectedCategory == option.value,
                            onClick = { selectedCategory = option.value },
                            label = { Text(option.label, fontSize = 12.sp) }
                        )
                    }
                }

                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Isi Pengumuman") },
                    minLines = 3,
                    maxLines = 5,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("announcement_content_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Tandai Penting",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Switch(
                        checked = isImportant,
                        onCheckedChange = { isImportant = it },
                        modifier = Modifier.testTag("announcement_important_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Batal")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (title.isNotBlank() && content.isNotBlank()) {
                                onSubmit(title, content, selectedCategory, isImportant)
                            }
                        },
                        enabled = title.isNotBlank() && content.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("announcement_submit_button")
                    ) {
                        Text("Terbitkan", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
