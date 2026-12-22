package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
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
import com.example.data.model.Gender
import com.example.data.model.Invoice
import com.example.data.model.InvoiceStatus
import com.example.data.model.Student
import com.example.data.repository.SimpRepository
import com.example.ui.theme.*
import com.example.util.PdfReportGenerator

data class StudentSyahriyahStatus(
    val student: Student,
    val allInvoices: List<Invoice>,
    val unpaidInvoices: List<Invoice>,
    val savingsBalance: Long,
    val isAllPaid: Boolean
) {
    val totalUnpaid: Long get() = unpaidInvoices.sumOf { it.remainingBalance }
}

@Composable
internal fun StudentSyahriyahStatusCard(
    summary: StudentSyahriyahStatus,
    canManage: Boolean,
    canViewPocketMoney: Boolean = false,
    onPayCash: (Invoice) -> Unit,
    onAutoDebit: (Invoice) -> Unit,
    onSendWhatsApp: (Invoice) -> Unit,
    onViewReceipt: () -> Unit
) {
    val st = summary.student
    val hasUnpaid = summary.unpaidInvoices.isNotEmpty()
    val oldestUnpaid = summary.unpaidInvoices.firstOrNull()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 148.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (hasUnpaid) StatusError.copy(alpha = 0.5f) else StatusSuccess.copy(alpha = 0.4f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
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
                        shape = CircleShape,
                        color = if (st.gender == Gender.PUTRI) Color(0xFFEC4899).copy(alpha = 0.2f) else CyberOrangePrimary.copy(alpha = 0.2f),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = if (st.gender == Gender.PUTRI) "🧕" else "👦",
                                fontSize = 16.sp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = st.fullName,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextBoneWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "NIS: ${st.nis} · ${st.className} · ${st.roomName}",
                            fontSize = 10.sp,
                            color = TextBlueGrey
                        )
                    }
                }

                if (hasUnpaid) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = StatusErrorContainer
                    ) {
                        Text(
                            text = "⏳ Menunggak",
                            color = StatusError,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = StatusSuccessContainer
                    ) {
                        Text(
                            text = "✅ LUNAS",
                            color = StatusSuccess,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canViewPocketMoney) {
                    Column {
                        Text("Saldo Tabungan:", fontSize = 9.sp, color = TextBlueGrey)
                        Text(
                            text = SimpRepository.formatRupiah(summary.savingsBalance),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = CyberOrangePrimary
                        )
                        if (st.debtAmount > 0L) {
                            Text(
                                text = "Hutang: -${SimpRepository.formatRupiah(st.debtAmount)}",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = StatusError,
                                modifier = Modifier.testTag("syahriyah_student_debt_indicator_${st.id}")
                            )
                        }
                    }
                } else {
                    Column {
                        Text("Status Tagihan:", fontSize = 9.sp, color = TextBlueGrey)
                        Text(
                            text = if (hasUnpaid) "${summary.unpaidInvoices.size} Belum Lunas" else "Semua Lunas",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (hasUnpaid) StatusError else StatusSuccess
                        )
                    }
                }

                if (hasUnpaid) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Sisa Tunggakan (${summary.unpaidInvoices.size} Bln):", fontSize = 9.sp, color = TextBlueGrey)
                        Text(
                            text = SimpRepository.formatRupiah(summary.totalUnpaid),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = StatusError
                        )
                    }
                }
            }

            if (hasUnpaid && oldestUnpaid != null && canManage) {
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item {
                        Button(
                            onClick = { onPayCash(oldestUnpaid) },
                            colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Default.PriceCheck, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Terima Tunai", fontSize = 11.sp, fontWeight = FontWeight.Bold, softWrap = false, maxLines = 1)
                        }
                    }

                    if (canViewPocketMoney && summary.savingsBalance >= oldestUnpaid.remainingBalance) {
                        item {
                            Button(
                                onClick = { onAutoDebit(oldestUnpaid) },
                                colors = ButtonDefaults.buttonColors(containerColor = DanaBlue),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(Icons.Default.Savings, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Potong Saldo", fontSize = 11.sp, fontWeight = FontWeight.Bold, softWrap = false, maxLines = 1)
                            }
                        }
                    }

                    item {
                        OutlinedButton(
                            onClick = { onSendWhatsApp(oldestUnpaid) },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF25D366)),
                            border = BorderStroke(1.dp, Color(0xFF25D366)),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("WA Wali", fontSize = 11.sp, fontWeight = FontWeight.Bold, softWrap = false, maxLines = 1)
                        }
                    }
                }
            } else if (!hasUnpaid) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onViewReceipt,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(32.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Lihat Kuitansi Pembayaran", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun SyahriyahInvoiceCard(
    invoice: Invoice,
    student: Student?,
    studentSavingsBalance: Long = 0L,
    canManageFinance: Boolean = false,
    canViewPocketMoney: Boolean = false,
    canAccessQrisDana: Boolean = true,
    onPayClick: () -> Unit,
    onShowQrClick: () -> Unit = {},
    onUploadProofClick: () -> Unit = {},
    onAutoDebitClick: () -> Unit = {},
    onSendReminder: () -> Unit = {},
    onDirectCashPayment: (() -> Unit)? = null,
    onViewReceipt: () -> Unit
) {
    val isPaid = invoice.status == InvoiceStatus.LUNAS
    val context = LocalContext.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 170.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (!isPaid) 1.5.dp else 1.dp,
            color = if (!isPaid) StatusError.copy(alpha = 0.5f) else StatusSuccess.copy(alpha = 0.4f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = invoice.invoiceNumber,
                        fontSize = 11.sp,
                        color = TextBlueGrey,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val statusBg = if (isPaid) StatusSuccessContainer else StatusErrorContainer
                    val statusColor = if (isPaid) StatusSuccess else StatusError
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = statusBg
                    ) {
                        Text(
                            text = if (isPaid) "✅ ${invoice.status.label}" else "⏳ ${invoice.status.label}",
                            color = statusColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = invoice.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = TextBoneWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Santri: ${invoice.studentName} · Tempo: ${invoice.dueDate}",
                    fontSize = 11.sp,
                    color = TextBlueGrey,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (canViewPocketMoney) {
                    Text(
                        text = "Saldo Tabungan Santri: ${SimpRepository.formatRupiah(studentSavingsBalance)}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CyberOrangePrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (isPaid) "Total Dibayar:" else "Sisa Tagihan:",
                            fontSize = 10.sp,
                            color = TextBlueGrey
                        )
                        Text(
                            text = SimpRepository.formatRupiah(if (isPaid) invoice.amount else invoice.remainingBalance),
                            fontWeight = FontWeight.Black,
                            fontSize = 16.sp,
                            color = if (isPaid) StatusSuccess else StatusError
                        )
                    }

                    if (!isPaid) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (canManageFinance && onDirectCashPayment != null) {
                                Button(
                                    onClick = onDirectCashPayment,
                                    colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .height(30.dp)
                                        .testTag("direct_cash_pay_button_${invoice.id}")
                                ) {
                                    Icon(Icons.Default.PriceCheck, contentDescription = null, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("Terima Kas", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            if (canViewPocketMoney && studentSavingsBalance > 0L) {
                                OutlinedButton(
                                    onClick = onAutoDebitClick,
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = DanaBlue),
                                    border = BorderStroke(1.dp, DanaBlue),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .height(30.dp)
                                        .testTag("auto_debit_invoice_button_${invoice.id}")
                                ) {
                                    Icon(Icons.Default.Savings, contentDescription = null, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("Potong Saldo", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                if (!isPaid) {
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            OutlinedButton(
                                onClick = {
                                    sendSyahriyahWhatsAppReminder(context, invoice, student)
                                },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF25D366)),
                                border = BorderStroke(1.dp, Color(0xFF25D366)),
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("send_wa_reminder_button_${invoice.id}")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, tint = Color(0xFF25D366), modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("WA Wali", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF25D366), softWrap = false, maxLines = 1)
                            }
                        }

                        if (!canManageFinance) {
                            item {
                                OutlinedButton(
                                    onClick = onUploadProofClick,
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .height(34.dp)
                                        .testTag("upload_proof_button_${invoice.id}")
                                ) {
                                    Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Upload Bukti", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, softWrap = false, maxLines = 1)
                                }
                            }
                        }

                        if (canAccessQrisDana) {
                            item {
                                OutlinedButton(
                                    onClick = onShowQrClick,
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = DanaBlue),
                                    border = BorderStroke(1.dp, DanaBlue),
                                    modifier = Modifier
                                        .height(34.dp)
                                        .testTag("qris_button_${invoice.id}")
                                ) {
                                    Icon(Icons.Default.QrCode, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("QRIS", fontSize = 11.sp, fontWeight = FontWeight.Bold, softWrap = false, maxLines = 1)
                                }
                            }

                            item {
                                Button(
                                    onClick = onPayClick,
                                    colors = ButtonDefaults.buttonColors(containerColor = DanaBlue),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .height(34.dp)
                                        .testTag("pay_dana_button_${invoice.id}")
                                ) {
                                    Icon(Icons.Default.Payment, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Bayar DANA", fontSize = 11.sp, fontWeight = FontWeight.Bold, softWrap = false, maxLines = 1)
                                }
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onViewReceipt,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("view_receipt_button_${invoice.id}")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Kuitansi Resmi", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }

                        Button(
                            onClick = {
                                val pdf = PdfReportGenerator.generatePaymentReceiptPdf(context, invoice)
                                PdfReportGenerator.shareReceiptViaWhatsApp(context, invoice, pdf)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("share_wa_invoice_${invoice.id}")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Kirim WhatsApp", modifier = Modifier.size(15.dp), tint = Color.White)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Kirim Kuitansi WA", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Mengirim pesan pengingat tagihan syahriyah langsung via WhatsApp ke wali santri.
 */
fun sendSyahriyahWhatsAppReminder(context: Context, invoice: Invoice, student: Student?) {
    val rawPhone = student?.guardianPhone ?: ""
    val cleanPhone = rawPhone.filter { it.isDigit() }
    val formattedPhone = when {
        cleanPhone.startsWith("0") -> "62" + cleanPhone.substring(1)
        cleanPhone.startsWith("62") -> cleanPhone
        cleanPhone.isNotEmpty() -> "62$cleanPhone"
        else -> ""
    }

    val message = """
    *PEMBERITAHUAN SYAHRIYAH PESANTREN AL-MUSTAQIM*
    Assalamu'alaikum Wr. Wb.
    Yth. Bapak/Ibu Wali dari ananda *${invoice.studentName}* (${student?.className ?: "Santri"})
    
    Kami informasikan rincian tagihan syahriyah bulanan ananda:
    • *Rincian:* ${invoice.title}
    • *Nominal:* ${SimpRepository.formatRupiah(invoice.remainingBalance)}
    • *Batas Jatuh Tempo:* ${invoice.dueDate}
    • *No. Tagihan:* ${invoice.invoiceNumber}
    
    Pembayaran dapat disalurkan melalui:
    *Bank BRI: 6042-01-032699-53-0*
    a.n. *Diyah Mitakur Raifah*
    (Atau via QRIS / Kasir Kantor Bendahara Pesantren)
    
    Mohon konfirmasi setelah transfer atau melakukan pembayaran. Jazakumullah khairan katsiran.
    Wassalamu'alaikum Wr. Wb.
    Bendahara Pondok Pesantren Al-Mustaqim
    """.trimIndent()

    try {
        if (formattedPhone.isNotEmpty()) {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                data = Uri.parse("https://api.whatsapp.com/send?phone=$formattedPhone&text=${Uri.encode(message)}")
            }
            context.startActivity(intent)
        } else {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Kirim Pengingat Syahriyah via WhatsApp"))
        }
    } catch (e: Exception) {
        try {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Kirim Pengingat Syahriyah via WhatsApp"))
        } catch (ex: Exception) {
            Toast.makeText(context, "Tidak dapat membuka WhatsApp", Toast.LENGTH_SHORT).show()
        }
    }
}
