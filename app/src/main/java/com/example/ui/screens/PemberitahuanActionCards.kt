package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Invoice
import com.example.data.model.InvoiceStatus
import com.example.data.model.LeaveRequest
import com.example.data.model.LeaveStatus
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.Student
import com.example.data.model.StudentRfidCard
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.computeAllStudentPocketMoneyBalances
import com.example.data.repository.SimpRepository
import com.example.ui.RoleNotificationGenerator
import com.example.ui.components.PesantrenKopSuratHeader
import com.example.ui.theme.DanaBlue
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldDark
import com.example.ui.theme.StatusError

enum class PemberitahuanFilterCategory(
    val label: String,
    val testTagKey: String
) {
    SEMUA("Semua", "semua"),
    BELUM_DIBACA("Belum Dibaca", "belum_dibaca"),
    PRESENSI("Presensi", "presensi"),
    UANG_SAKU_TAGIHAN("Uang Saku & Tagihan", "uang_saku_tagihan"),
    TAKZIRAN_IZIN("Takziran & Izin", "takziran_izin")
}

enum class PemberitahuanSectionType {
    INVOICES,
    LOW_BALANCE,
    LEAVE_APPROVALS,
    DISCIPLINE,
    ATTENDANCE,
    POCKET_MONEY,
    ANNOUNCEMENTS
}

data class LowBalanceAlertEntry(
    val student: Student,
    val balance: Long,
    val threshold: Long
)

fun canModerateLeaveNotifications(role: UserRole): Boolean = role.canApproveLeaves

fun shouldShowPemberitahuanSection(
    category: PemberitahuanFilterCategory,
    section: PemberitahuanSectionType
): Boolean = when (category) {
    PemberitahuanFilterCategory.SEMUA -> true
    PemberitahuanFilterCategory.BELUM_DIBACA -> section != PemberitahuanSectionType.ANNOUNCEMENTS
    PemberitahuanFilterCategory.PRESENSI -> section == PemberitahuanSectionType.ATTENDANCE
    PemberitahuanFilterCategory.UANG_SAKU_TAGIHAN -> section in setOf(
        PemberitahuanSectionType.INVOICES,
        PemberitahuanSectionType.LOW_BALANCE,
        PemberitahuanSectionType.POCKET_MONEY
    )
    PemberitahuanFilterCategory.TAKZIRAN_IZIN -> section in setOf(
        PemberitahuanSectionType.LEAVE_APPROVALS,
        PemberitahuanSectionType.DISCIPLINE
    )
}

fun resolveUnpaidInvoiceAlerts(
    invoices: List<Invoice>,
    user: UserProfile
): List<Invoice> {
    val linkedId = user.linkedStudentId?.trim().orEmpty()
    val scoped = invoices.filter { inv ->
        inv.status != InvoiceStatus.LUNAS && (
            !user.role.isPersonalScopeOnly || (linkedId.isNotBlank() && inv.studentId == linkedId)
            )
    }
    return scoped.sortedWith(
        compareByDescending<Invoice> { it.isApproachingDueDate }
            .thenByDescending { it.remainingBalance }
    )
}

fun resolveLowBalanceNotificationStudents(
    students: List<Student>,
    transactions: List<PocketMoneyTransaction>,
    rfidCards: Map<String, StudentRfidCard>,
    user: UserProfile
): List<LowBalanceAlertEntry> {
    if (!RoleNotificationGenerator.shouldShowLowBalanceCardForRole(user.role)) {
        return emptyList()
    }
    val linkedId = user.linkedStudentId?.trim().orEmpty()
    val scopedStudents = if (user.role.isPersonalScopeOnly) {
        if (linkedId.isBlank()) emptyList() else students.filter { it.id == linkedId }
    } else {
        students
    }
    if (scopedStudents.isEmpty()) return emptyList()

    val balances = computeAllStudentPocketMoneyBalances(scopedStudents, transactions)
    return scopedStudents.mapNotNull { student ->
        val balance = balances[student.id] ?: student.pocketMoney.coerceAtLeast(0L)
        val threshold = rfidCards[student.id]?.minimumBalanceThreshold ?: user.minimumBalanceThreshold
        if (balance < threshold) {
            LowBalanceAlertEntry(
                student = student,
                balance = balance,
                threshold = threshold
            )
        } else {
            null
        }
    }.sortedBy { it.balance }
}

fun resolvePendingLeaveRequestsForUser(
    leaveRequests: List<LeaveRequest>,
    user: UserProfile
): List<LeaveRequest> {
    if (!canModerateLeaveNotifications(user.role)) return emptyList()
    return leaveRequests.filter { it.status == LeaveStatus.PENDING }
}

@Composable
fun ActionableInvoiceNotificationCard(
    invoice: Invoice,
    isRead: Boolean,
    canPayInvoice: Boolean,
    onMarkAsRead: () -> Unit,
    onPayClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColor = if (invoice.isApproachingDueDate) StatusError else DanaBlue
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isRead) {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (!isRead) 1.3.dp else 1.dp,
            color = if (!isRead) accentColor.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .fillMaxWidth()
            .clickable { onMarkAsRead() }
            .testTag("action_invoice_card_${invoice.id}")
    ) {
        PesantrenKopSuratHeader()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = accentColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = if (invoice.isApproachingDueDate) invoice.dueUrgencyLabel else "Tagihan Syahriyah",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = accentColor,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = invoice.studentName,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                if (!isRead) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(EmeraldPrimary)
                    )
                } else {
                    Text(
                        text = "Dibaca",
                        fontSize = 9.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = invoice.title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Sisa Tagihan: ${SimpRepository.formatRupiah(invoice.remainingBalance)}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = accentColor
                    )
                    Text(
                        text = "Jatuh Tempo: ${invoice.dueDate} • No. ${invoice.invoiceNumber}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (canPayInvoice) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onMarkAsRead()
                            onPayClick()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DanaBlue),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("notif_pay_invoice_btn_${invoice.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Payment,
                            contentDescription = "Bayar Tagihan ${invoice.title}",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Bayar Tagihan",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ActionableLowBalanceNotificationCard(
    entry: LowBalanceAlertEntry,
    isRead: Boolean,
    canTopUpConfirm: Boolean,
    onMarkAsRead: () -> Unit,
    onTopUpConfirmClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isRead) {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (!isRead) 1.3.dp else 1.dp,
            color = if (!isRead) GoldAccent.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .fillMaxWidth()
            .clickable { onMarkAsRead() }
            .testTag("action_lowbal_card_${entry.student.id}")
    ) {
        PesantrenKopSuratHeader()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFFEF3C7)
                    ) {
                        Text(
                            text = "Saldo Uang Saku Rendah",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = GoldDark,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = entry.student.fullName,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                if (!isRead) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(GoldAccent)
                    )
                } else {
                    Text(
                        text = "Dibaca",
                        fontSize = 9.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Sisa Saldo: ${SimpRepository.formatRupiah(entry.balance)}",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = StatusError
                    )
                    Text(
                        text = "Batas Minimum: ${SimpRepository.formatRupiah(entry.threshold)} • ${entry.student.className}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (canTopUpConfirm) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onMarkAsRead()
                            onTopUpConfirmClick()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("notif_topup_confirm_btn_${entry.student.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountBalanceWallet,
                            contentDescription = "Top-Up atau Konfirmasi Transfer ${entry.student.fullName}",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Top-Up / Konfirmasi",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ActionableLeaveRequestNotificationCard(
    request: LeaveRequest,
    isRead: Boolean,
    onMarkAsRead: () -> Unit,
    onApproveClick: () -> Unit,
    onRejectClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isRead) {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (!isRead) 1.3.dp else 1.dp,
            color = if (!isRead) EmeraldPrimary.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .fillMaxWidth()
            .clickable { onMarkAsRead() }
            .testTag("action_leave_card_${request.id}")
    ) {
        PesantrenKopSuratHeader()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFEEF2FF)
                    ) {
                        Text(
                            text = "Permohonan Izin",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF4F46E5),
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = request.studentName,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                if (!isRead) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(EmeraldPrimary)
                    )
                } else {
                    Text(
                        text = "Dibaca",
                        fontSize = 9.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = "${request.leaveType} • Tujuan: ${request.destination}",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = "${request.startDate} s.d ${request.endDate} • Alasan: ${request.reason}",
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onMarkAsRead()
                        onRejectClick()
                    },
                    border = BorderStroke(1.2.dp, StatusError),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("notif_reject_leave_btn_${request.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Tolak Permohonan Izin ${request.studentName}",
                        tint = StatusError,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Tolak",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = StatusError
                    )
                }

                Button(
                    onClick = {
                        onMarkAsRead()
                        onApproveClick()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("notif_approve_leave_btn_${request.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Setujui Permohonan Izin ${request.studentName}",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Setujui",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
