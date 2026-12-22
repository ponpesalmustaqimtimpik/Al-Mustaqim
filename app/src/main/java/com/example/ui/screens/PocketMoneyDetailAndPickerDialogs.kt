package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.FinanceMonitoringCategory
import com.example.data.model.Gender
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.PocketMoneyType
import com.example.data.model.PocketMoneyWallet
import com.example.data.model.Student
import com.example.data.model.financeCategory
import com.example.data.repository.SimpRepository
import com.example.ui.theme.CyberOrangePrimary
import com.example.ui.theme.DanaBlue
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GenZPink
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.example.util.PdfReportGenerator

@Composable
internal fun PocketMoneyTransactionDetailDialog(
    transaction: PocketMoneyTransaction,
    student: Student? = null,
    currentStudentBalance: Long,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isDeposit = transaction.type == PocketMoneyType.IN
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (isDeposit) StatusSuccessContainer else StatusErrorContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isDeposit) Icons.Default.Savings else Icons.Default.ShoppingCartCheckout,
                                contentDescription = null,
                                tint = if (isDeposit) StatusSuccess else StatusError,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Bukti Mutasi Buku Tabungan",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = transaction.referenceNo,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isDeposit) StatusSuccessContainer else StatusErrorContainer
                    ) {
                        Text(
                            text = if (isDeposit) "UANG MASUK" else "UANG KELUAR",
                            color = if (isDeposit) StatusSuccess else StatusError,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            softWrap = false,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(12.dp))

                val detailCategory = transaction.financeCategory()
                val detailCatColor = when (detailCategory) {
                    FinanceMonitoringCategory.UANG_SAKU -> EmeraldPrimary
                    FinanceMonitoringCategory.POTONGAN_RUTIN -> CyberOrangePrimary
                    else -> DanaBlue
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = detailCatColor.copy(alpha = 0.14f),
                    modifier = Modifier.padding(bottom = 4.dp)
                ) {
                    Text(
                        text = detailCategory.label,
                        color = detailCatColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = (if (isDeposit) "+ " else "- ") + SimpRepository.formatRupiah(transaction.amount),
                    fontWeight = FontWeight.Black,
                    fontSize = 24.sp,
                    color = if (isDeposit) StatusSuccess else StatusError
                )
                Text(
                    text = transaction.categoryPurpose,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )

                Spacer(modifier = Modifier.height(12.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Nama Santri", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(transaction.studentName, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Waktu Transaksi", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(transaction.date, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Diotorisasi Oleh", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(transaction.recordedBy, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Saldo Aktif Santri Saat Ini", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = SimpRepository.formatRupiah(currentStudentBalance),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary
                            )
                        }
                        if (transaction.notes.isNotBlank()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Catatan", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(transaction.notes, fontSize = 11.sp)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (student != null) {
                    OutlinedButton(
                        onClick = {
                            if (isDeposit) {
                                PdfReportGenerator.sendPocketMoneyDepositWhatsApp(
                                    context = context,
                                    student = student,
                                    amount = transaction.amount,
                                    newBalance = currentStudentBalance,
                                    payerOrNote = transaction.categoryPurpose,
                                    dateString = transaction.date
                                )
                            } else {
                                PdfReportGenerator.sendPocketMoneyWithdrawalWhatsApp(
                                    context = context,
                                    student = student,
                                    amount = transaction.amount,
                                    remainingBalance = currentStudentBalance,
                                    purpose = transaction.categoryPurpose,
                                    dateString = transaction.date
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("detail_trx_wa_wali_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Kirim WA ke Wali Santri (${student.guardianName.ifBlank { "Wali" }})",
                            fontWeight = FontWeight.Bold,
                            color = EmeraldPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                if (onDelete != null) {
                    OutlinedButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("detail_trx_delete_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusError),
                        border = androidx.compose.foundation.BorderStroke(1.dp, StatusError)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                            tint = StatusError,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Hapus Riwayat Transaksi Ini",
                            fontWeight = FontWeight.Bold,
                            color = StatusError
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Text("Tutup Bukti Mutasi", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun PocketMoneyStudentPickerDialog(
    students: List<Student>,
    selectedStudentId: String?,
    studentGenderFilter: Gender?,
    studentWallets: Map<String, PocketMoneyWallet>,
    studentPendingDebtMap: Map<String, Long>,
    initialQuery: String,
    canAddNewStudent: Boolean,
    onGenderFilterChange: (Gender?) -> Unit,
    onSelectStudent: (Student) -> Unit,
    onAddNewStudentClick: () -> Unit,
    onDismiss: () -> Unit
) {
    var pickerQuery by remember { mutableStateOf(initialQuery) }
    val pickerStudents = remember(students, pickerQuery) {
        val q = pickerQuery.trim()
        if (q.isEmpty()) {
            students
        } else {
            students.filter { st ->
                st.fullName.contains(q, ignoreCase = true) ||
                    st.nickName.contains(q, ignoreCase = true) ||
                    st.nis.contains(q, ignoreCase = true) ||
                    st.roomName.contains(q, ignoreCase = true) ||
                    st.className.contains(q, ignoreCase = true)
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .testTag("manual_student_picker_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Pilih Santri (${pickerStudents.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup pemilih santri", modifier = Modifier.size(18.dp))
                    }
                }

                OutlinedTextField(
                    value = pickerQuery,
                    onValueChange = { pickerQuery = it },
                    placeholder = { Text("Cari nama, NIS, kelas, atau kamar...", fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (pickerQuery.isNotEmpty()) {
                            IconButton(onClick = { pickerQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Hapus pencarian", modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_student_picker_search_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = studentGenderFilter == null,
                        onClick = { onGenderFilterChange(null) },
                        label = { Text("Semua", fontSize = 10.sp) }
                    )
                    FilterChip(
                        selected = studentGenderFilter == Gender.PUTRA,
                        onClick = { onGenderFilterChange(Gender.PUTRA) },
                        label = { Text("👦 Putra", fontSize = 10.sp) }
                    )
                    FilterChip(
                        selected = studentGenderFilter == Gender.PUTRI,
                        onClick = { onGenderFilterChange(Gender.PUTRI) },
                        label = { Text("🧕 Putri", fontSize = 10.sp) }
                    )
                }

                if (canAddNewStudent) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onAddNewStudentClick()
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, StatusSuccess),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusSuccess),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Tambah Santri Baru", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (pickerStudents.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Santri tidak ditemukan.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (studentGenderFilter != null || pickerQuery.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    onGenderFilterChange(null)
                                    pickerQuery = ""
                                }
                            ) {
                                Text("Reset Filter & Pencarian", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                    ) {
                        items(pickerStudents, key = { it.id }) { st ->
                            val stBal = studentWallets[st.id]?.currentBalance ?: 0L
                            val stDebt = studentPendingDebtMap[st.id] ?: 0L
                            val isSelected = selectedStudentId == st.id
                            val isPutri = st.gender == Gender.PUTRI
                            Surface(
                                onClick = { onSelectStudent(st) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) EmeraldContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("manual_student_picker_item_${st.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.PersonOutline,
                                            contentDescription = null,
                                            tint = if (isSelected) EmeraldPrimary else if (isPutri) GenZPink else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${st.fullName} (${if (isPutri) "🧕 Putri" else "👦 Putra"})",
                                                fontSize = 12.sp,
                                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "NIS: ${st.nis} • ${st.roomName.ifBlank { st.className }}",
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = SimpRepository.formatRupiah(stBal),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (stBal > 0L) EmeraldPrimary else StatusError
                                        )
                                        if (stDebt > 0L) {
                                            Text(
                                                text = "⚠️ Hutang ${SimpRepository.formatRupiah(stDebt)}",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = StatusError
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
}

@Composable
internal fun PocketMoneyOverdraftConfirmDialog(
    studentName: String,
    requestedAmount: Long,
    currentBalance: Long,
    onUseMaxBalance: (Long) -> Unit,
    onConfirmDebt: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val shortfall = (requestedAmount - currentBalance.coerceAtLeast(0L)).coerceAtLeast(0L)
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.WarningAmber,
                contentDescription = "Peringatan saldo kurang",
                tint = StatusError
            )
        },
        title = {
            Text(
                text = "Saldo Tidak Mencukupi",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Pengeluaran ${SimpRepository.formatRupiah(requestedAmount)} untuk $studentName melebihi saldo saat ini (${SimpRepository.formatRupiah(currentBalance)}).",
                    fontSize = 13.sp
                )
                Text(
                    text = "Jika dilanjutkan, kekurangan ${SimpRepository.formatRupiah(shortfall)} akan tercatat sebagai Hutang Santri.",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = StatusError
                )
            }
        },
        confirmButton = {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.End
            ) {
                if (currentBalance > 0L) {
                    Button(
                        onClick = { onUseMaxBalance(currentBalance) },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        modifier = Modifier.testTag("overdraft_use_max_balance_btn")
                    ) {
                        Text("Ambil Maks Saldo (${SimpRepository.formatRupiah(currentBalance)})", fontSize = 12.sp)
                    }
                }
                TextButton(
                    onClick = { onConfirmDebt(requestedAmount) },
                    colors = ButtonDefaults.textButtonColors(contentColor = StatusError),
                    modifier = Modifier.testTag("overdraft_confirm_debt_btn")
                ) {
                    Text("Tetap Catat Hutang", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
