package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.SimpRepository
import com.example.ui.theme.*

@Composable
internal fun TreasurerTransactionHistoryCard(
    transaction: UnifiedPaymentTransactionItem,
    onOpenReceipt: () -> Unit
) {
    val badgeColor = when (transaction.categoryBadge) {
        "PELUNASAN TAGIHAN" -> EmeraldPrimary
        "SETORAN UANG SAKU" -> DanaBlue
        "AUTO-DEBIT TAGIHAN" -> Color(0xFF8B5CF6)
        else -> StatusWarning
    }
    val badgeBg = when (transaction.categoryBadge) {
        "PELUNASAN TAGIHAN" -> EmeraldContainer
        "SETORAN UANG SAKU" -> DanaBlueContainer
        "AUTO-DEBIT TAGIHAN" -> Color(0xFF8B5CF6).copy(alpha = 0.16f)
        else -> StatusWarningContainer
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("transaction_history_card_${transaction.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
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
                    Surface(shape = RoundedCornerShape(6.dp), color = badgeBg) {
                        Text(
                            text = transaction.categoryBadge,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = badgeColor,
                            softWrap = false,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = transaction.referenceNumber,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (transaction.isIncoming) StatusSuccessContainer else StatusWarningContainer
                ) {
                    Text(
                        text = transaction.statusLabel,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (transaction.isIncoming) StatusSuccess else StatusWarning,
                        softWrap = false,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Text(
                text = transaction.title,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = "Santri: ${transaction.studentName} • Oleh: ${transaction.payerOrActorName}",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = "Metode: ${transaction.paymentMethod} • Waktu: ${transaction.dateLabel}",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = (if (transaction.isIncoming) "+ " else "- ") + SimpRepository.formatRupiah(transaction.amount),
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp,
                    color = if (transaction.isIncoming) StatusSuccess else Color(0xFFC62828)
                )

                if (transaction.linkedReceipt != null) {
                    OutlinedButton(
                        onClick = onOpenReceipt,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .height(30.dp)
                            .testTag("open_receipt_history_button_${transaction.id}")
                    ) {
                        Icon(Icons.Default.Receipt, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Buka Kuitansi", fontSize = 10.sp, fontWeight = FontWeight.Bold, softWrap = false, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
internal fun InvoiceBillingCard(
    invoice: Invoice,
    studentSavingsBalance: Long = 0L,
    isStaff: Boolean = false,
    canViewPocketMoney: Boolean = false,
    canAccessQrisDana: Boolean = true,
    onPayViaDana: () -> Unit,
    onAutoDebitSavings: () -> Unit = {},
    onShowQr: () -> Unit = {},
    onUploadProof: () -> Unit
) {
    val isPaid = invoice.status == InvoiceStatus.LUNAS

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("invoice_card_${invoice.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, if (isPaid) Color(0xFF81C784) else GoldDark),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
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
                Text(
                    text = invoice.category,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = EmeraldPrimary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isPaid) StatusSuccessContainer else StatusWarningContainer
                ) {
                    Text(
                        text = if (isPaid) "LUNAS" else "Jatuh Tempo: ${invoice.dueDate}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        softWrap = false,
                        maxLines = 1,
                        color = if (isPaid) StatusSuccess else StatusWarning,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Column {
                Text(text = invoice.title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(
                    text = if (canViewPocketMoney) {
                        "Santri: ${invoice.studentName} • Saldo Tabungan: ${SimpRepository.formatRupiah(studentSavingsBalance)}"
                    } else {
                        "Santri: ${invoice.studentName}"
                    },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isPaid) "Nominal Lunas" else "Sisa Tagihan",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = SimpRepository.formatRupiah(if (isPaid) invoice.amount else invoice.remainingBalance),
                    fontWeight = FontWeight.Black,
                    fontSize = 16.sp,
                    color = EmeraldPrimary
                )
            }

            if (!isPaid) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = onUploadProof,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("upload_proof_button_${invoice.id}"),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            if (isStaff) Icons.Default.Verified else Icons.Default.CloudUpload,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            if (isStaff) "Verifikasi Masuk" else "Upload Bukti",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    if (canViewPocketMoney && studentSavingsBalance > 0L) {
                        OutlinedButton(
                            onClick = onAutoDebitSavings,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("auto_debit_invoice_button_${invoice.id}"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldPrimary),
                            border = BorderStroke(1.dp, EmeraldPrimary),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Savings, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Potong Saldo", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }

                    if (canAccessQrisDana) {
                        Button(
                            onClick = onPayViaDana,
                            modifier = Modifier
                                .weight(1.05f)
                                .testTag("pay_dana_billing_button_${invoice.id}"),
                            colors = ButtonDefaults.buttonColors(containerColor = DanaBlue),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Bayar DANA", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PaymentProofCard(
    proof: PaymentProofSubmission,
    isStaff: Boolean,
    studentSavingsBalance: Long = 0L,
    onVerify: (Boolean) -> Unit,
    onInspectDetail: (() -> Unit)? = null,
    onOpenReceipt: (() -> Unit)? = null
) {
    val isTopUp = proof.proofPurposeType == "TOPUP_SALDO" ||
        proof.invoiceTitle.contains("Top Up", ignoreCase = true) ||
        proof.invoiceTitle.contains("Setoran", ignoreCase = true) ||
        proof.invoiceTitle.contains("Setor", ignoreCase = true)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("payment_proof_card_${proof.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
        border = BorderStroke(
            1.dp,
            when (proof.status) {
                PaymentProofStatus.MENUNGGU_VERIFIKASI -> Color(0xFFFFB74D)
                PaymentProofStatus.DITERIMA -> Color(0xFF81C784)
                PaymentProofStatus.DITOLAK -> Color(0xFFE57373)
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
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
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isTopUp) DanaBlueContainer else EmeraldContainer
                    ) {
                        Text(
                            text = if (isTopUp) "SETORAN UANG SAKU" else "TAGIHAN",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            softWrap = false,
                            maxLines = 1,
                            color = if (isTopUp) DanaBlue else EmeraldPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = proof.invoiceTitle,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = when (proof.status) {
                        PaymentProofStatus.MENUNGGU_VERIFIKASI -> StatusWarningContainer
                        PaymentProofStatus.DITERIMA -> StatusSuccessContainer
                        PaymentProofStatus.DITOLAK -> StatusErrorContainer
                    }
                ) {
                    Text(
                        text = proof.status.label,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        softWrap = false,
                        maxLines = 1,
                        color = when (proof.status) {
                            PaymentProofStatus.MENUNGGU_VERIFIKASI -> StatusWarning
                            PaymentProofStatus.DITERIMA -> StatusSuccess
                            PaymentProofStatus.DITOLAK -> StatusError
                        },
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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
                        text = "Santri: ${proof.studentName}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Pengirim: ${proof.senderAccountName} (${proof.paymentMethod})",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = SimpRepository.formatRupiah(proof.amount),
                    fontWeight = FontWeight.Black,
                    fontSize = 14.sp,
                    color = EmeraldPrimary
                )
            }

            if (proof.danaReferenceId.isNotBlank() || proof.proofFileName.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Image,
                                contentDescription = null,
                                tint = DanaBlue,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Lampiran: ${proof.proofFileName.ifBlank { "struk_transfer.jpg" }}" +
                                    (if (proof.danaReferenceId.isNotBlank()) " • Ref: ${proof.danaReferenceId}" else ""),
                                fontSize = 10.sp,
                                color = DanaBlue,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (onInspectDetail != null) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Cek Bukti",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary,
                                softWrap = false,
                                maxLines = 1,
                                modifier = Modifier
                                    .clickable { onInspectDetail() }
                                    .testTag("inspect_proof_button_${proof.id}")
                            )
                        }
                    }
                }
            }

            Text(
                text = "Diunggah: ${proof.submittedAt}" +
                    (proof.verifiedBy?.let { " • Diverifikasi: $it" } ?: ""),
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onInspectDetail != null) {
                    OutlinedButton(
                        onClick = onInspectDetail,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .height(30.dp)
                            .testTag("detail_proof_button_${proof.id}")
                    ) {
                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Detail Struk", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, softWrap = false, maxLines = 1)
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }

                if (isStaff && proof.status == PaymentProofStatus.MENUNGGU_VERIFIKASI) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { onVerify(false) },
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC62828)),
                            border = BorderStroke(1.dp, Color(0xFFC62828)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(30.dp)
                                .testTag("reject_proof_button_${proof.id}")
                        ) {
                            Text("Tolak", fontSize = 10.sp, fontWeight = FontWeight.Bold, softWrap = false, maxLines = 1)
                        }
                        Button(
                            onClick = { onVerify(true) },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(30.dp)
                                .testTag("approve_proof_button_${proof.id}")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isTopUp) "Setujui & +Saldo" else "Setujui & Lunasi",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                softWrap = false,
                                maxLines = 1
                            )
                        }
                    }
                } else if (proof.status == PaymentProofStatus.DITERIMA && onOpenReceipt != null) {
                    val context = LocalContext.current
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalButton(
                            onClick = onOpenReceipt,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = EmeraldContainer,
                                contentColor = EmeraldPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(30.dp)
                                .testTag("proof_open_receipt_button_${proof.id}")
                        ) {
                            Icon(Icons.Default.Receipt, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Kuitansi", fontSize = 10.sp, fontWeight = FontWeight.Bold, softWrap = false, maxLines = 1)
                        }

                        Button(
                            onClick = {
                                val rec = Receipt(
                                    receiptNumber = "KWT-VERIF-${proof.id.takeLast(5).uppercase()}",
                                    transactionRef = proof.danaReferenceId.ifBlank { "DANA-REF-${proof.id.takeLast(6)}" },
                                    invoiceNumber = proof.invoiceId.uppercase(),
                                    studentName = proof.studentName,
                                    studentNis = "2026.01.001",
                                    guardianName = proof.guardianName,
                                    paymentTitle = proof.invoiceTitle,
                                    amount = proof.amount,
                                    paymentMethod = proof.paymentMethod,
                                    issuedDate = proof.submittedAt
                                )
                                val pdf = com.example.util.PdfReportGenerator.generatePaymentReceiptPdf(context, rec)
                                com.example.util.PdfReportGenerator.shareReceiptViaWhatsApp(context, rec, pdf)
                            },
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(30.dp)
                                .testTag("proof_share_wa_button_${proof.id}")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Kirim WhatsApp", modifier = Modifier.size(13.dp), tint = Color.White)
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Kirim WA", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}
