package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.model.*
import com.example.data.repository.SimpRepository
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Dialog terpadu bagi Bendahara untuk mencatat penerimaan transfer manual (Bank BRI / DANA / Tunai)
 * sekaligus melakukan verifikasi atau top-up uang saku santri.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnifiedManualTransferDialog(
    students: List<Student>,
    invoices: List<Invoice>,
    treasurerName: String,
    canDepositPocketMoney: Boolean = false,
    onDismiss: () -> Unit,
    onSubmitTransfer: (ManualTransferReceiptRequest) -> Unit
) {
    var selectedStudentId by remember { mutableStateOf(students.firstOrNull()?.id ?: "") }
    val selectedStudent = remember(students, selectedStudentId) {
        students.find { it.id == selectedStudentId } ?: students.firstOrNull()
    }

    var purposeType by remember { mutableStateOf("TAGIHAN") }
    val studentUnpaidInvoices = remember(invoices, selectedStudentId) {
        invoices.filter { it.studentId == selectedStudentId && it.status != InvoiceStatus.LUNAS }
    }
    var selectedInvoiceId by remember(studentUnpaidInvoices, purposeType) {
        mutableStateOf(studentUnpaidInvoices.firstOrNull()?.id ?: "")
    }
    val selectedInvoice = remember(studentUnpaidInvoices, selectedInvoiceId) {
        studentUnpaidInvoices.find { it.id == selectedInvoiceId } ?: studentUnpaidInvoices.firstOrNull()
    }

    val selectedMethod = PaymentMethod.TUNAI_KASIR
    val senderBankName = "Loket Bendahara"
    var senderAccountName by remember(selectedStudent) {
        mutableStateOf(selectedStudent?.guardianName ?: "Wali Santri")
    }
    val targetPesantrenBank = "Kas Bendahara Pesantren"

    val defaultAmount = remember(purposeType, selectedInvoice) {
        if (purposeType == "TAGIHAN" && selectedInvoice != null) {
            selectedInvoice.remainingBalance.toString()
        } else {
            "452000"
        }
    }
    var amountText by remember(defaultAmount) { mutableStateOf(defaultAmount) }

    var bankRefNumber by remember {
        val todayStr = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())
        mutableStateOf("VER-$todayStr-${(1000..9999).random()}")
    }
    val todayFormatted = remember {
        SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", Locale.getDefault()).format(Date())
    }
    var transferDateText by remember { mutableStateOf(todayFormatted) }
    var notesText by remember { mutableStateOf("Penerimaan diverifikasi dan dicatat oleh Bendahara.") }

    var selectedProofUri by remember { mutableStateOf<Uri?>(null) }
    var selectedProofName by remember { mutableStateOf("") }

    val mediaPicker = rememberUnifiedMediaPicker(
        filePrefix = "bukti_manual_bendahara",
        onPhotoSelected = { uri ->
            selectedProofUri = uri
            selectedProofName = "bukti_penerimaan_${System.currentTimeMillis().toString().takeLast(6)}.jpg"
        }
    )

    if (mediaPicker.isChooserVisible) {
        UnifiedPhotoPickerDialog(
            title = "Lampirkan Bukti Penerimaan",
            subtitle = "Pilih dari Kamera atau Galeri.",
            onDismiss = { mediaPicker.dismissChooser() },
            onPickCamera = { mediaPicker.launchCamera() },
            onPickGallery = { mediaPicker.launchGallery() }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f)
                .testTag("manual_transfer_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = EmeraldPrimary.copy(alpha = 0.15f),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.CurrencyExchange, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(22.dp))
                            }
                        }
                        Column {
                            Text("Catat & Verifikasi Penerimaan", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text("Pencatatan & verifikasi kas masuk oleh $treasurerName", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_manual_transfer_dialog")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup")
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 1. Pilih Santri
                    Text("1. Pilih Santri Penerima", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    var studentDropdownExpanded by remember { mutableStateOf(false) }
                    ExposedDropdownMenuBox(
                        expanded = studentDropdownExpanded,
                        onExpandedChange = { studentDropdownExpanded = !studentDropdownExpanded }
                    ) {
                        OutlinedTextField(
                            value = selectedStudent?.let { "${it.fullName} (${it.nis}) - Kamar ${it.roomName}" } ?: "Pilih Santri",
                            onValueChange = {},
                            readOnly = true,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = studentDropdownExpanded) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                                .testTag("select_student_input"),
                            shape = RoundedCornerShape(10.dp)
                        )
                        ExposedDropdownMenu(
                            expanded = studentDropdownExpanded,
                            onDismissRequest = { studentDropdownExpanded = false }
                        ) {
                            students.forEach { st ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(st.fullName, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            Text("NIS: ${st.nis} • Wali: ${st.guardianName}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    },
                                    onClick = {
                                        selectedStudentId = st.id
                                        senderAccountName = st.guardianName
                                        studentDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    // 2. Alokasi Penerimaan
                    Text("2. Alokasi Penerimaan", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = purposeType == "TAGIHAN",
                            onClick = { purposeType = "TAGIHAN" },
                            label = { Text("Pelunasan Tagihan / SPP", fontSize = 11.sp) },
                            modifier = Modifier.weight(1f).testTag("chip_purpose_invoice")
                        )
                        if (canDepositPocketMoney) {
                            FilterChip(
                                selected = purposeType == "TOPUP_SALDO",
                                onClick = { purposeType = "TOPUP_SALDO" },
                                label = { Text("Setoran Uang Saku", fontSize = 11.sp) },
                                modifier = Modifier.weight(1f).testTag("chip_purpose_topup")
                            )
                        }
                    }

                    if (purposeType == "TAGIHAN" && studentUnpaidInvoices.isNotEmpty()) {
                        var invoiceDropdownExpanded by remember { mutableStateOf(false) }
                        ExposedDropdownMenuBox(
                            expanded = invoiceDropdownExpanded,
                            onExpandedChange = { invoiceDropdownExpanded = !invoiceDropdownExpanded }
                        ) {
                            OutlinedTextField(
                                value = selectedInvoice?.let { "${it.title} - Sisa ${SimpRepository.formatRupiah(it.remainingBalance)}" } ?: "Pilih Tagihan",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Tagihan Dibayar") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = invoiceDropdownExpanded) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                                    .testTag("select_invoice_input"),
                                shape = RoundedCornerShape(10.dp)
                            )
                            ExposedDropdownMenu(
                                expanded = invoiceDropdownExpanded,
                                onDismissRequest = { invoiceDropdownExpanded = false }
                            ) {
                                studentUnpaidInvoices.forEach { inv ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(inv.title, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                Text("${inv.invoiceNumber} • Sisa: ${SimpRepository.formatRupiah(inv.remainingBalance)}", fontSize = 10.sp)
                                            }
                                        },
                                        onClick = {
                                            selectedInvoiceId = inv.id
                                            amountText = inv.remainingBalance.toString()
                                            invoiceDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // 3. Penyetor & Nominal
                    Text("3. Detail Penerimaan & Verifikasi", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = senderAccountName,
                        onValueChange = { senderAccountName = it },
                        label = { Text("Dari Siapa (Nama Wali / Penyetor)") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        singleLine = true
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it.filter { c -> c.isDigit() } },
                            label = { Text("Nominal Masuk (Rp)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1.1f).testTag("amount_transfer_input"),
                            shape = RoundedCornerShape(10.dp),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = bankRefNumber,
                            onValueChange = { bankRefNumber = it },
                            label = { Text("No. Referensi") },
                            modifier = Modifier.weight(1.3f).testTag("ref_number_input"),
                            shape = RoundedCornerShape(10.dp),
                            singleLine = true
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = transferDateText,
                            onValueChange = { transferDateText = it },
                            label = { Text("Tanggal Penerimaan") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = notesText,
                            onValueChange = { notesText = it },
                            label = { Text("Catatan") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            singleLine = true
                        )
                    }

                    // 6. Lampiran Bukti Foto
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selectedProofUri != null) EmeraldContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, if (selectedProofUri != null) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { mediaPicker.showSourceChooser() }
                            .testTag("upload_proof_box")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (selectedProofUri != null) {
                                AsyncImage(
                                    model = selectedProofUri,
                                    contentDescription = "Bukti Transfer",
                                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(selectedProofName.ifBlank { "Bukti Terlampir" }, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("Klik untuk ganti foto", fontSize = 9.sp, color = EmeraldPrimary)
                                }
                                IconButton(onClick = {
                                    selectedProofUri = null
                                    selectedProofName = ""
                                }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Hapus", tint = MaterialTheme.colorScheme.error)
                                }
                            } else {
                                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(26.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Lampirkan Bukti Penerimaan (Opsional)", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    Text("Foto bukti atau catatan dari kamera/galeri", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("cancel_manual_transfer_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Batal")
                    }

                    val parsedAmount = amountText.filter { it.isDigit() }.toLongOrNull() ?: 0L
                    val isFormValid = selectedStudent != null && parsedAmount > 0L

                    Button(
                        onClick = {
                            if (isFormValid) {
                                onSubmitTransfer(
                                    ManualTransferReceiptRequest(
                                        studentId = selectedStudent.id,
                                        invoiceId = if (purposeType == "TAGIHAN") selectedInvoice?.id else null,
                                        purposeType = purposeType,
                                        paymentMethod = selectedMethod,
                                        senderBankName = senderBankName.ifBlank { selectedMethod.providerName },
                                        senderAccountName = senderAccountName.ifBlank { selectedStudent.guardianName },
                                        senderAccountNumber = "",
                                        targetPesantrenBank = targetPesantrenBank,
                                        bankReferenceNumber = bankRefNumber,
                                        amount = parsedAmount,
                                        transferDate = transferDateText,
                                        notes = notesText,
                                        proofUri = selectedProofUri?.toString()
                                    )
                                )
                            }
                        },
                        enabled = isFormValid,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        modifier = Modifier.weight(1.5f).heightIn(min = 48.dp).testTag("submit_manual_transfer_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Simpan & Sahkan Kuitansi", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
