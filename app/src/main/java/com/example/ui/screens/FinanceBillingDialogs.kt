package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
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
import androidx.compose.ui.window.Dialog
import com.example.data.model.*
import com.example.data.repository.SimpRepository
import com.example.ui.components.UnifiedPhotoPickerDialog
import com.example.ui.components.rememberUnifiedMediaPicker
import com.example.ui.theme.*
import com.example.util.DanaIndonesiaIntegrationHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun PaymentProofDetailDialog(
    proof: PaymentProofSubmission,
    isStaff: Boolean,
    studentSavingsBalance: Long,
    canViewPocketMoney: Boolean = false,
    onDismiss: () -> Unit,
    onVerify: (Boolean) -> Unit
) {
    val isTopUp = proof.proofPurposeType == "TOPUP_SALDO" ||
        proof.invoiceTitle.contains("Top Up", ignoreCase = true) ||
        proof.invoiceTitle.contains("Setoran", ignoreCase = true) ||
        proof.invoiceTitle.contains("Setor", ignoreCase = true)

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
                .testTag("payment_proof_detail_dialog")
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Detail Bukti",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            color = EmeraldPrimary
                        )
                        Text(
                            text = "Cek mutasi rekening / DANA",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = when (proof.status) {
                            PaymentProofStatus.MENUNGGU_VERIFIKASI -> Color(0xFFFFF3E0)
                            PaymentProofStatus.DITERIMA -> Color(0xFFCFFAFE)
                            PaymentProofStatus.DITOLAK -> Color(0xFFFFEBEE)
                        }
                    ) {
                        Text(
                            text = proof.status.label,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            softWrap = false,
                            maxLines = 1,
                            color = when (proof.status) {
                                PaymentProofStatus.MENUNGGU_VERIFIKASI -> Color(0xFFE65100)
                                PaymentProofStatus.DITERIMA -> Color(0xFF06B6D4)
                                PaymentProofStatus.DITOLAK -> Color(0xFFC62828)
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = DanaBlueContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, DanaBlue.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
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
                                Icon(
                                    imageVector = Icons.Default.Verified,
                                    contentDescription = null,
                                    tint = DanaBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Pratinjau Struk Bukti Transfer",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = DanaBlue
                                )
                            }
                            Text(
                                text = if (isTopUp) "SETORAN UANG SAKU" else "PELUNASAN SYAHRIAH",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = EmeraldPrimary
                            )
                        }

                        HorizontalDivider(color = DanaBlue.copy(alpha = 0.2f))

                        Text(
                            text = SimpRepository.formatRupiah(proof.amount),
                            fontWeight = FontWeight.Black,
                            fontSize = 20.sp,
                            color = EmeraldPrimary
                        )

                        ProofSlipDetailRow("Peruntukan", proof.invoiceTitle)
                        ProofSlipDetailRow("Nama Santri", proof.studentName)
                        ProofSlipDetailRow("Wali / Pengirim", "${proof.senderAccountName} (${proof.guardianName})")
                        ProofSlipDetailRow("Metode Kanal", proof.paymentMethod)
                        ProofSlipDetailRow("No. Referensi", proof.danaReferenceId.ifBlank { "DANA-2026-${proof.id.takeLast(6)}" })
                        ProofSlipDetailRow("Berkas Bukti", proof.proofFileName.ifBlank { "struk_pembayaran_dana.jpg" })
                        ProofSlipDetailRow("Waktu Unggah", proof.submittedAt)
                        if (canViewPocketMoney) {
                            ProofSlipDetailRow("Saldo Tabungan Santri", SimpRepository.formatRupiah(studentSavingsBalance))
                        }
                        if (proof.notes.isNotBlank()) {
                            ProofSlipDetailRow("Catatan Wali", proof.notes)
                        }
                    }
                }

                if (isStaff && proof.status == PaymentProofStatus.MENUNGGU_VERIFIKASI) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = EmeraldContainer.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isTopUp) {
                                "Otomatis tambah saldo ${SimpRepository.formatRupiah(proof.amount)}"
                            } else {
                                "Otomatis lunasi tagihan & terbit kuitansi"
                            },
                            fontSize = 11.sp,
                            color = EmeraldPrimary,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onVerify(false) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC62828)),
                            border = BorderStroke(1.dp, Color(0xFFC62828)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dialog_reject_proof_button")
                        ) {
                            Text("Tolak Bukti", fontWeight = FontWeight.Bold, fontSize = 11.sp, softWrap = false, maxLines = 1)
                        }
                        Button(
                            onClick = { onVerify(true) },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("dialog_approve_proof_button")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Setujui & Verifikasi", fontWeight = FontWeight.Bold, fontSize = 11.sp, softWrap = false, maxLines = 1)
                        }
                    }
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Tutup", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun ProofSlipDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.42f)
        )
        Text(
            text = value,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.58f)
        )
    }
}

@Composable
fun UploadPaymentProofDialog(
    invoice: Invoice,
    currentUser: UserProfile,
    accessibleStudents: List<Student> = emptyList(),
    initialPurposeType: String = "TAGIHAN",
    onDismiss: () -> Unit,
    onSubmitProof: (PaymentProofSubmission) -> Unit
) {
    val context = LocalContext.current
    val canDepositPocketMoney = currentUser.role.canDepositPocketMoney
    var purposeType by remember(canDepositPocketMoney, initialPurposeType) {
        mutableStateOf(if (canDepositPocketMoney) initialPurposeType else "TAGIHAN")
    }
    var selectedStudent by remember {
        mutableStateOf(
            accessibleStudents.find { it.id == invoice.studentId }
                ?: accessibleStudents.firstOrNull()
        )
    }
    var amountText by remember(purposeType, invoice) {
        mutableStateOf(
            if (purposeType == "TOPUP_SALDO" && !invoice.id.startsWith("topup_")) "100000"
            else invoice.remainingBalance.coerceAtLeast(invoice.amount).toString()
        )
    }
    val isStaffUser = currentUser.role == UserRole.TREASURER ||
        currentUser.role == UserRole.ADMIN ||
        currentUser.role == UserRole.SUPER_ADMIN
    var methodState by remember(isStaffUser) {
        mutableStateOf(if (isStaffUser) "Verifikasi Penerimaan Bendahara" else "Aplikasi DANA Indonesia")
    }
    var senderNameState by remember(isStaffUser, selectedStudent) {
        mutableStateOf(if (isStaffUser) (selectedStudent?.guardianName ?: "Wali Santri") else currentUser.name)
    }
    var danaRefState by remember(isStaffUser) {
        val prefix = if (isStaffUser) "VER" else "DANA"
        mutableStateOf("$prefix-${SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())}-${(100000..999999).random()}")
    }
    var notesState by remember(isStaffUser) {
        mutableStateOf(if (isStaffUser) "Penerimaan diverifikasi oleh Bendahara" else "Transfer via Aplikasi DANA Indonesia")
    }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var selectedFileName by remember { mutableStateOf("bukti_${SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())}.jpg") }
    var autoVerifyState by remember(isStaffUser) { mutableStateOf(isStaffUser) }

    val billingMediaPicker = rememberUnifiedMediaPicker(
        filePrefix = "bukti_${invoice.id}",
        onPhotoSelected = { uri ->
            selectedImageUri = uri
            selectedFileName = "bukti_dana_${System.currentTimeMillis().toString().takeLast(6)}.jpg"
        }
    )

    if (billingMediaPicker.isChooserVisible) {
        UnifiedPhotoPickerDialog(
            title = "Pilih Bukti Pembayaran",
            subtitle = "Pilih dari Kamera atau Galeri.",
            onDismiss = { billingMediaPicker.dismissChooser() },
            onPickCamera = { billingMediaPicker.launchCamera() },
            onPickGallery = { billingMediaPicker.launchGallery() }
        )
    }

    val parsedAmount = amountText.filter { it.isDigit() }.toLongOrNull() ?: invoice.amount

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
                .testTag("upload_payment_proof_dialog")
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = when {
                        isStaffUser -> "Catat & Verifikasi Penerimaan"
                        canDepositPocketMoney -> "Upload Bukti Bayar & Setoran Uang Saku DANA"
                        else -> "Upload Bukti Pembayaran Tagihan"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = EmeraldPrimary
                )

                if (canDepositPocketMoney) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = purposeType == "TAGIHAN",
                            onClick = { purposeType = "TAGIHAN" },
                            label = { Text("Pelunasan Tagihan", fontSize = 10.sp, maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = purposeType == "TOPUP_SALDO",
                            onClick = { purposeType = "TOPUP_SALDO" },
                            label = { Text("Setoran Uang Saku (+)", fontSize = 10.sp, maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (!isStaffUser) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = DanaBlueContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, DanaBlue.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Wallet DANA: 085700220282 a/n widodo",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DanaBlue
                                )
                                Text(
                                    text = "Buka aplikasi DANA untuk transfer & screenshot bukti",
                                    fontSize = 9.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Button(
                                onClick = {
                                    DanaIndonesiaIntegrationHelper.openDanaIndonesiaAppForPayment(
                                        context = context,
                                        amount = parsedAmount,
                                        purpose = if (purposeType == "TOPUP_SALDO") "Setoran Uang Saku Santri" else invoice.title,
                                        studentName = selectedStudent?.fullName ?: invoice.studentName,
                                        studentNis = selectedStudent?.nis ?: ""
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = DanaBlue),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Buka DANA", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { c -> c.isDigit() } },
                    label = { Text(if (isStaffUser) "Nominal Diterima (Rp)" else "Nominal Transfer / Setoran (Rp)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (!isStaffUser) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(listOf("Wallet DANA (085700220282 a/n widodo)", "Bank BRI")) { method ->
                            FilterChip(
                                selected = methodState.contains(method, ignoreCase = true) ||
                                    (method.startsWith("Wallet DANA") && methodState.contains("DANA", ignoreCase = true)),
                                onClick = {
                                    methodState = if (method == "Bank BRI") {
                                        "Bank BRI (6042-01-032699-53-0 a.n. Diyah Mitakur Raifah)"
                                    } else {
                                        "Wallet DANA (085700220282 a/n widodo)"
                                    }
                                },
                                label = { Text(method, fontSize = 10.sp, maxLines = 1) }
                            )
                        }
                    }
                    if (methodState.contains("BRI", ignoreCase = true)) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = EmeraldContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Rekening BRI Resmi: 6042-01-032699-53-0 a.n. Diyah Mitakur Raifah (Bendahara)",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = EmeraldPrimary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = senderNameState,
                    onValueChange = { senderNameState = it },
                    label = { Text(if (isStaffUser) "Dari Siapa (Nama Wali / Penyetor)" else "Nama Pengirim / Akun DANA") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = danaRefState,
                    onValueChange = { danaRefState = it },
                    label = { Text(if (isStaffUser) "Nomor Referensi Penerimaan" else "Nomor Referensi / ID Transaksi DANA") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = notesState,
                    onValueChange = { notesState = it },
                    label = { Text("Catatan Pembayaran") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selectedImageUri != null) EmeraldContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, EmeraldPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { billingMediaPicker.showSourceChooser() }
                        .testTag("pick_proof_photo_box")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (selectedImageUri != null) Icons.Default.CheckCircle else Icons.Default.AddPhotoAlternate,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (selectedImageUri != null) "Bukti Struk Terlampir" else "Lampirkan Bukti (Kamera / Galeri)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = if (selectedImageUri != null) selectedFileName else "Foto langsung via kamera atau ambil dari galeri",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            OutlinedButton(
                                onClick = { billingMediaPicker.launchCamera() },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(2.dp))
                                Text("Kamera", fontSize = 10.sp)
                            }
                            OutlinedButton(
                                onClick = { billingMediaPicker.launchGallery() },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(2.dp))
                                Text("Galeri", fontSize = 10.sp)
                            }
                        }
                    }
                }

                if (isStaffUser) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Otomatisasi Verifikasi & Update Saldo",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = if (purposeType == "TOPUP_SALDO") {
                                        "Otomatis menambah saldo tabungan & kartu RFID santri"
                                    } else {
                                        "Otomatis melunasi tagihan & menerbitkan kuitansi"
                                    },
                                    fontSize = 9.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = autoVerifyState,
                                onCheckedChange = { autoVerifyState = it },
                                modifier = Modifier.testTag("auto_verify_proof_switch")
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(0.8f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Batal", maxLines = 1)
                    }
                    Button(
                        onClick = {
                            val targetStId = selectedStudent?.id ?: invoice.studentId
                            val targetStName = selectedStudent?.fullName ?: invoice.studentName
                            val targetTitle = if (purposeType == "TOPUP_SALDO") {
                                if (isStaffUser) "Setoran Uang Saku ($targetStName)" else "Setoran Uang Saku DANA ($targetStName)"
                            } else {
                                invoice.title
                            }
                            val proof = PaymentProofSubmission(
                                id = "prf_${System.currentTimeMillis().toString().takeLast(6)}",
                                invoiceId = if (purposeType == "TOPUP_SALDO") "topup_$targetStId" else invoice.id,
                                invoiceTitle = targetTitle,
                                studentId = targetStId,
                                studentName = targetStName,
                                guardianName = currentUser.name,
                                amount = parsedAmount,
                                paymentMethod = methodState,
                                senderAccountName = senderNameState,
                                transferDate = SimpRepository.currentDateFormatted(),
                                notes = notesState,
                                proofFileName = selectedFileName,
                                proofImageUri = selectedImageUri?.toString() ?: "",
                                danaReferenceId = danaRefState,
                                proofPurposeType = purposeType,
                                autoVerifiedBySystem = autoVerifyState,
                                submittedAt = SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", Locale.getDefault()).format(Date())
                            )
                            onSubmitProof(proof)
                        },
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("submit_proof_confirm_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                    ) {
                        Text(
                            text = if (autoVerifyState) "Kirim & Verifikasi Instan" else "Kirim Bukti ke Bendahara",
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
