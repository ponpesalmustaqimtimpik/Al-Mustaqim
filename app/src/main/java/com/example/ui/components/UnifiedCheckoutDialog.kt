package com.example.ui.components

import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.*
import com.example.data.repository.SimpRepository
import com.example.service.PaymentGatewayService
import com.example.service.PaymentGatewayUiState
import com.example.ui.theme.DanaBlue
import com.example.ui.theme.DanaBlueContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.util.DanaIndonesiaIntegrationHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class CheckoutTabMode {
    PAYMENT_AND_PROOF,
    QRIS
}

/**
 * Alur checkout terpadu yang menggabungkan `DanaPaymentDialog` dan `StudentPaymentQrDialog`
 * dalam satu modal 2-tab: (1) Bayar & Upload Bukti (DANA / BRI / Tunai / Auto-Debit Saldo),
 * dan (2) Kode QRIS Resmi DANA Indonesia.
 */
@Composable
fun UnifiedCheckoutDialog(
    invoice: Invoice,
    student: Student? = null,
    initialTab: CheckoutTabMode = CheckoutTabMode.PAYMENT_AND_PROOF,
    isProcessing: Boolean = false,
    availableSavingsBalance: Long = 0L,
    isStaff: Boolean = false,
    paymentGatewayUiState: PaymentGatewayUiState = PaymentGatewayUiState.Idle,
    paymentGatewayTransactions: List<PaymentGatewayTransaction> = emptyList(),
    onCreateGatewayCheckout: (Invoice, String, GatewayChannel) -> Unit = { _, _, _ -> },
    onCheckGatewayStatus: (String) -> Unit = {},
    onConfirmPayment: (PaymentMethod, String) -> Unit = { _, _ -> },
    onSubmitProof: ((PaymentProofSubmission) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    val isTopUpInvoice = invoice.id.startsWith("inv_topup_") ||
        invoice.category.contains("Uang Saku", ignoreCase = true) ||
        invoice.title.contains("Top Up", ignoreCase = true) ||
        invoice.title.contains("Setoran", ignoreCase = true) ||
        invoice.title.contains("Setor", ignoreCase = true)

    var activeTab by remember(invoice.id, initialTab) { mutableStateOf(initialTab) }
    var selectedMethod by remember { mutableStateOf(PaymentMethod.DANA_EWALLET) }
    var selectedGatewayChannel by remember { mutableStateOf(GatewayChannel.SNAP_ALL) }
    var phoneNumber by remember { mutableStateOf("081298765432") }
    val isGatewayConfigured = remember { PaymentGatewayService.instance.isGatewayConfigured() }

    val activeGatewayTxForInvoice = remember(paymentGatewayTransactions, paymentGatewayUiState, invoice.id) {
        when (paymentGatewayUiState) {
            is PaymentGatewayUiState.CheckoutReady ->
                if (paymentGatewayUiState.transaction.invoiceId == invoice.id) paymentGatewayUiState.transaction else null
            is PaymentGatewayUiState.Settled ->
                if (paymentGatewayUiState.transaction.invoiceId == invoice.id) paymentGatewayUiState.transaction else null
            else -> null
        } ?: paymentGatewayTransactions.firstOrNull {
            it.invoiceId == invoice.id && it.status == GatewayTransactionStatus.PENDING
        }
    }

    var danaRefId by remember {
        mutableStateOf("DANA-${SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())}-${(100000..999999).random()}")
    }
    var selectedProofUri by remember { mutableStateOf<Uri?>(null) }
    var selectedProofName by remember { mutableStateOf("") }
    var autoVerifyProof by remember(isStaff) { mutableStateOf(isStaff) }

    val mediaPicker = rememberUnifiedMediaPicker(
        filePrefix = "struk_checkout_${invoice.id}",
        onPhotoSelected = { uri ->
            selectedProofUri = uri
            selectedProofName = "struk_${System.currentTimeMillis().toString().takeLast(5)}.jpg"
        }
    )

    if (mediaPicker.isChooserVisible) {
        UnifiedPhotoPickerDialog(
            title = "Pilih Bukti Pembayaran",
            subtitle = "Ambil foto struk langsung dari kamera atau pilih dari galeri.",
            onDismiss = { mediaPicker.dismissChooser() },
            onPickCamera = { mediaPicker.launchCamera() },
            onPickGallery = { mediaPicker.launchGallery() }
        )
    }

    val canUseSavingsAutoDebit = !isTopUpInvoice && availableSavingsBalance >= invoice.remainingBalance
    val studentNis = student?.nis ?: invoice.invoiceNumber
    val qrPayload = remember(studentNis, invoice.remainingBalance, invoice.invoiceNumber) {
        DanaIndonesiaIntegrationHelper.buildStandardIndonesianQrisPayload(
            studentNis = studentNis,
            amount = invoice.remainingBalance,
            referenceId = invoice.invoiceNumber
        )
    }

    Dialog(
        onDismissRequest = { if (!isProcessing) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .heightIn(max = maxHeight * 0.90f)
                    .testTag(if (activeTab == CheckoutTabMode.QRIS) "student_payment_qr_dialog" else "dana_payment_dialog"),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(10.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                // Header Tunggal Checkout & QRIS
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(DanaBlue)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(shape = CircleShape, color = Color.White, modifier = Modifier.size(34.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(text = "D", color = DanaBlue, fontWeight = FontWeight.Black, fontSize = 18.sp)
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (activeTab == CheckoutTabMode.QRIS) "QRIS DANA Indonesia" else "Checkout Pembayaran",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${DanaIndonesiaIntegrationHelper.MERCHANT_NAME} • ${DanaIndonesiaIntegrationHelper.MERCHANT_DANA_DISPLAY}",
                                color = Color.White.copy(alpha = 0.9f),
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (!isProcessing) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("close_dana_payment_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Tutup Checkout", tint = Color.White)
                        }
                    }
                }

                // Switcher 2 Mode Terpadu: Bayar & Bukti | Kode QRIS
                TabRow(
                    selectedTabIndex = activeTab.ordinal,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    contentColor = DanaBlue,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                ) {
                    Tab(
                        selected = activeTab == CheckoutTabMode.PAYMENT_AND_PROOF,
                        onClick = { activeTab = CheckoutTabMode.PAYMENT_AND_PROOF },
                        modifier = Modifier.testTag("checkout_tab_payment"),
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.Payment, contentDescription = null, modifier = Modifier.size(14.dp))
                                Text("Bayar & Bukti", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    )
                    Tab(
                        selected = activeTab == CheckoutTabMode.QRIS,
                        onClick = { activeTab = CheckoutTabMode.QRIS },
                        modifier = Modifier.testTag("checkout_tab_qris"),
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(14.dp))
                                Text("QRIS DANA", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                // Ringkasan Tagihan / Setoran
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (student != null) "${student.fullName} (${student.className})" else "Santri: ${invoice.studentName}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = invoice.invoiceNumber,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(text = invoice.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isTopUpInvoice) "Nominal Setoran:" else "Total Tagihan:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = SimpRepository.formatRupiah(invoice.remainingBalance),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = DanaBlue
                            )
                        }
                    }
                }

                if (activeTab == CheckoutTabMode.QRIS) {
                    // --- TAB QRIS ---
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(195.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White)
                                .border(2.dp, DanaBlue, RoundedCornerShape(16.dp))
                                .padding(14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            QrCodeMatrixCanvas(payload = qrPayload, modifier = Modifier.fillMaxSize())
                            Surface(
                                shape = CircleShape,
                                color = DanaBlue,
                                shadowElevation = 4.dp,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(text = "D", color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            Text(
                                text = "No. DANA: ${DanaIndonesiaIntegrationHelper.MERCHANT_DANA_DISPLAY}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = DanaBlue
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            TextButton(
                                onClick = { DanaIndonesiaIntegrationHelper.copyDanaMerchantNumber(context, invoice.remainingBalance) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Salin Nomor DANA", modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("Salin No. DANA", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Button(
                            onClick = {
                                DanaIndonesiaIntegrationHelper.openDanaIndonesiaAppForPayment(
                                    context = context,
                                    amount = invoice.remainingBalance,
                                    purpose = invoice.title,
                                    studentName = student?.fullName ?: invoice.studentName,
                                    studentNis = studentNis
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = DanaBlue),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("open_real_dana_app_qr_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Buka Aplikasi DANA Indonesia", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { activeTab = CheckoutTabMode.PAYMENT_AND_PROOF },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = DanaBlue),
                                border = BorderStroke(1.dp, DanaBlue),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("pay_qr_dana_direct_button")
                            ) {
                                Icon(Icons.Default.Payment, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Bayar / Bukti", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    DanaIndonesiaIntegrationHelper.shareQrisPaymentDetails(
                                        context = context,
                                        studentName = student?.fullName ?: invoice.studentName,
                                        studentNis = studentNis,
                                        purpose = invoice.title,
                                        amount = invoice.remainingBalance,
                                        qrPayload = qrPayload
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("share_qris_dana_button")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Bagikan QRIS", fontSize = 11.sp, maxLines = 1)
                            }
                        }
                    }
                } else {
                    // --- TAB PEMBAYARAN & UPLOAD BUKTI ---
                    Text(
                        text = "Pilih Metode Pembayaran",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )

                    CheckoutMethodSelectionRow(
                        title = "Wallet DANA (085700220282 a/n widodo)",
                        subtitle = "Transfer langsung / upload bukti via DANA Indonesia",
                        icon = Icons.Default.AccountBalanceWallet,
                        isSelected = selectedMethod == PaymentMethod.DANA_EWALLET,
                        enabled = !isProcessing,
                        onClick = { selectedMethod = PaymentMethod.DANA_EWALLET }
                    )

                    CheckoutMethodSelectionRow(
                        title = "Transfer Bank BRI (Resmi Bendahara)",
                        subtitle = "Rek. 6042-01-032699-53-0 a.n. Diyah Mitakur Raifah",
                        icon = Icons.Default.AccountBalance,
                        isSelected = selectedMethod == PaymentMethod.TRANSFER_BRI,
                        enabled = !isProcessing,
                        onClick = { selectedMethod = PaymentMethod.TRANSFER_BRI }
                    )

                    CheckoutMethodSelectionRow(
                        title = "Tunai di Kantor Bendahara",
                        subtitle = "Loket Keuangan Al-Mustaqim (07.30 - 16.30 WIB)",
                        icon = Icons.Default.PointOfSale,
                        isSelected = selectedMethod == PaymentMethod.TUNAI_KASIR,
                        enabled = !isProcessing,
                        onClick = { selectedMethod = PaymentMethod.TUNAI_KASIR }
                    )

                    if (!isTopUpInvoice) {
                        CheckoutMethodSelectionRow(
                            title = "Potong Otomatis Saldo Tabungan Santri",
                            subtitle = "Saldo Tersedia: ${SimpRepository.formatRupiah(availableSavingsBalance)}",
                            icon = Icons.Default.Savings,
                            isSelected = selectedMethod == PaymentMethod.SALDO_TABUNGAN,
                            enabled = !isProcessing,
                            onClick = { selectedMethod = PaymentMethod.SALDO_TABUNGAN }
                        )
                    }

                    AnimatedVisibility(visible = selectedMethod == PaymentMethod.MIDTRANS_GATEWAY) {
                        CheckoutGatewaySection(
                            isGatewayConfigured = isGatewayConfigured,
                            selectedGatewayChannel = selectedGatewayChannel,
                            onSelectChannel = { selectedGatewayChannel = it },
                            paymentGatewayUiState = paymentGatewayUiState,
                            activeGatewayTx = activeGatewayTxForInvoice,
                            onCheckGatewayStatus = onCheckGatewayStatus
                        )
                    }

                    AnimatedVisibility(visible = selectedMethod == PaymentMethod.DANA_EWALLET) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = DanaBlueContainer.copy(alpha = 0.4f),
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
                                            text = "Tujuan DANA: 085700220282 a/n widodo",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = DanaBlue
                                        )
                                        Text(
                                            text = "Salin nomor atau buka aplikasi DANA langsung",
                                            fontSize = 9.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(
                                            onClick = {
                                                DanaIndonesiaIntegrationHelper.copyDanaMerchantNumber(context, invoice.remainingBalance)
                                            },
                                            contentPadding = PaddingValues(horizontal = 6.dp),
                                            modifier = Modifier.testTag("copy_dana_merchant_button")
                                        ) {
                                            Text("Salin", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Button(
                                            onClick = {
                                                DanaIndonesiaIntegrationHelper.openDanaIndonesiaAppForPayment(
                                                    context = context,
                                                    amount = invoice.remainingBalance,
                                                    purpose = invoice.title,
                                                    studentName = invoice.studentName,
                                                    studentNis = invoice.invoiceNumber
                                                )
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = DanaBlue),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.testTag("open_dana_indonesia_app_button")
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(13.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Buka DANA", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = phoneNumber,
                                onValueChange = { phoneNumber = it },
                                label = { Text("Nomor Akun DANA Pengirim") },
                                leadingIcon = { Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = DanaBlue) },
                                singleLine = true,
                                enabled = !isProcessing,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dana_phone_input")
                            )

                            if (onSubmitProof != null) {
                                ProofAttachmentSubCard(
                                    label = if (selectedProofUri != null) "Bukti DANA: $selectedProofName" else "Lampirkan Bukti Transfer DANA",
                                    selectedProofUri = selectedProofUri,
                                    danaRefId = danaRefId,
                                    onDanaRefChange = { danaRefId = it },
                                    refLabel = "No. Referensi Struk DANA",
                                    isStaff = isStaff,
                                    autoVerifyProof = autoVerifyProof,
                                    onAutoVerifyChange = { autoVerifyProof = it },
                                    onPickCamera = { mediaPicker.launchCamera() },
                                    onPickGallery = { mediaPicker.launchGallery() },
                                    submitTag = "submit_dana_proof_auto_button",
                                    submitText = if (autoVerifyProof) "Unggah & Verifikasi Instan" else "Unggah Bukti ke Bendahara",
                                    onSubmit = {
                                        onSubmitProof(
                                            PaymentProofSubmission(
                                                id = "prf_${System.currentTimeMillis().toString().takeLast(6)}",
                                                invoiceId = invoice.id,
                                                invoiceTitle = invoice.title,
                                                studentId = invoice.studentId,
                                                studentName = invoice.studentName,
                                                guardianName = invoice.guardianName,
                                                amount = invoice.remainingBalance,
                                                paymentMethod = "DANA Indonesia ($phoneNumber)",
                                                senderAccountName = invoice.guardianName.ifBlank { "Wali Santri" },
                                                transferDate = SimpRepository.currentDateFormatted(),
                                                notes = "Ref DANA: $danaRefId",
                                                proofFileName = selectedProofName.ifBlank { "struk_dana.jpg" },
                                                proofImageUri = selectedProofUri?.toString() ?: "",
                                                danaReferenceId = danaRefId,
                                                proofPurposeType = if (isTopUpInvoice) "TOPUP_SALDO" else "TAGIHAN",
                                                autoVerifiedBySystem = autoVerifyProof,
                                                submittedAt = SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", Locale.getDefault()).format(Date())
                                            )
                                        )
                                        onDismiss()
                                    }
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = selectedMethod == PaymentMethod.TRANSFER_BRI) {
                        val bankRek = "6042-01-032699-53-0"
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Rekening Bank BRI Tujuan:", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(bankRek, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                                        Text("a.n. Diyah Mitakur Raifah (Bendahara)", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            clipboardManager.setText(AnnotatedString("604201032699530"))
                                            Toast.makeText(context, "Nomor Rekening BRI disalin!", Toast.LENGTH_SHORT).show()
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "Salin Rekening", modifier = Modifier.size(13.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Salin", fontSize = 10.sp)
                                    }
                                }

                                if (onSubmitProof != null) {
                                    ProofAttachmentSubCard(
                                        label = if (selectedProofUri != null) "Bukti BRI: $selectedProofName" else "Lampirkan Struk Transfer BRI",
                                        selectedProofUri = selectedProofUri,
                                        danaRefId = danaRefId,
                                        onDanaRefChange = { danaRefId = it },
                                        refLabel = "No. Referensi Transfer BRI",
                                        isStaff = isStaff,
                                        autoVerifyProof = autoVerifyProof,
                                        onAutoVerifyChange = { autoVerifyProof = it },
                                        onPickCamera = { mediaPicker.launchCamera() },
                                        onPickGallery = { mediaPicker.launchGallery() },
                                        submitTag = "submit_bri_proof_button",
                                        submitText = if (autoVerifyProof) "Unggah & Verifikasi Instan" else "Kirim Bukti BRI ke Bendahara",
                                        onSubmit = {
                                            onSubmitProof(
                                                PaymentProofSubmission(
                                                    id = "prf_${System.currentTimeMillis().toString().takeLast(6)}",
                                                    invoiceId = invoice.id,
                                                    invoiceTitle = invoice.title,
                                                    studentId = invoice.studentId,
                                                    studentName = invoice.studentName,
                                                    guardianName = invoice.guardianName,
                                                    amount = invoice.remainingBalance,
                                                    paymentMethod = "Transfer Bank BRI (6042-01-032699-53-0)",
                                                    senderAccountName = invoice.guardianName.ifBlank { "Wali Santri" },
                                                    transferDate = SimpRepository.currentDateFormatted(),
                                                    notes = "Ref BRI: $danaRefId",
                                                    proofFileName = selectedProofName.ifBlank { "struk_bri.jpg" },
                                                    proofImageUri = selectedProofUri?.toString() ?: "",
                                                    danaReferenceId = danaRefId,
                                                    proofPurposeType = if (isTopUpInvoice) "TOPUP_SALDO" else "TAGIHAN",
                                                    autoVerifiedBySystem = autoVerifyProof,
                                                    submittedAt = SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", Locale.getDefault()).format(Date())
                                                )
                                            )
                                            onDismiss()
                                        }
                                    )
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = selectedMethod == PaymentMethod.SALDO_TABUNGAN) {
                        CheckoutSavingsAutoDebitSummary(
                            availableSavingsBalance = availableSavingsBalance,
                            requiredAmount = invoice.remainingBalance
                        )
                    }

                    AnimatedVisibility(visible = selectedMethod == PaymentMethod.TUNAI_KASIR) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = EmeraldContainer.copy(alpha = 0.4f),
                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.3f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Storefront, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(22.dp))
                                Column {
                                    Text("Loket Kantor Bendahara", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Text("Gedung Utama Lt. 1 • 07.30 - 16.30 WIB", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    val isGatewayBusy = paymentGatewayUiState is PaymentGatewayUiState.Loading
                    if (isProcessing || isGatewayBusy) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = DanaBlueContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), color = DanaBlue, strokeWidth = 2.5.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = if (isGatewayBusy) (paymentGatewayUiState as PaymentGatewayUiState.Loading).message else "Memproses Pembayaran...",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = DanaBlue
                                    )
                                    Text(
                                        text = "Sinkronisasi mutasi & kuitansi resmi",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        val isButtonEnabled = when (selectedMethod) {
                            PaymentMethod.SALDO_TABUNGAN -> canUseSavingsAutoDebit
                            else -> true
                        }
                        Button(
                            onClick = {
                                if (selectedMethod == PaymentMethod.MIDTRANS_GATEWAY) {
                                    onCreateGatewayCheckout(invoice, phoneNumber, selectedGatewayChannel)
                                } else {
                                    onConfirmPayment(selectedMethod, phoneNumber)
                                }
                            },
                            enabled = isButtonEnabled,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("submit_dana_payment_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = when (selectedMethod) {
                                    PaymentMethod.SALDO_TABUNGAN -> EmeraldPrimary
                                    PaymentMethod.MIDTRANS_GATEWAY -> Color(0xFFEA580C)
                                    else -> DanaBlue
                                }
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                imageVector = when (selectedMethod) {
                                    PaymentMethod.SALDO_TABUNGAN -> Icons.Default.Savings
                                    PaymentMethod.MIDTRANS_GATEWAY -> Icons.Default.CreditScore
                                    else -> Icons.Default.Lock
                                },
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    selectedMethod == PaymentMethod.MIDTRANS_GATEWAY ->
                                        "Buat Checkout Gateway (${SimpRepository.formatRupiah(invoice.remainingBalance)})"
                                    selectedMethod == PaymentMethod.SALDO_TABUNGAN ->
                                        "Potong Saldo ${SimpRepository.formatRupiah(invoice.remainingBalance)} Otomatis"
                                    isTopUpInvoice ->
                                        "Terima Setoran ${SimpRepository.formatRupiah(invoice.remainingBalance)} & Tambah Saldo"
                                    else ->
                                        "Bayar ${SimpRepository.formatRupiah(invoice.remainingBalance)} Sekarang"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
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

@Composable
private fun ProofAttachmentSubCard(
    label: String,
    selectedProofUri: Uri?,
    danaRefId: String,
    onDanaRefChange: (String) -> Unit,
    refLabel: String,
    isStaff: Boolean,
    autoVerifyProof: Boolean,
    onAutoVerifyChange: (Boolean) -> Unit,
    onPickCamera: () -> Unit,
    onPickGallery: () -> Unit,
    submitTag: String,
    submitText: String,
    onSubmit: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = EmeraldContainer.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, if (selectedProofUri != null) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = if (selectedProofUri != null) Icons.Default.CheckCircle else Icons.Default.CloudUpload,
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onPickCamera,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("pick_dana_camera_button")
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Kamera", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onPickGallery,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("pick_dana_gallery_button")
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Galeri", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }

            if (selectedProofUri != null) {
                OutlinedTextField(
                    value = danaRefId,
                    onValueChange = onDanaRefChange,
                    label = { Text(refLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (isStaff) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Verifikasi & Update Saldo Instan",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(checked = autoVerifyProof, onCheckedChange = onAutoVerifyChange)
                    }
                }
                Button(
                    onClick = onSubmit,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(submitTag)
                ) {
                    Icon(Icons.Default.CloudDone, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(submitText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
