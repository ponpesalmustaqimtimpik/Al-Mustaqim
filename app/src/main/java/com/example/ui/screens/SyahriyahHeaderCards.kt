package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.SimpRepository
import com.example.ui.theme.*

@Composable
internal fun SyahriyahSummaryCard(
    percentPaid: Int,
    totalTagihanCount: Int,
    totalTagihanNominal: Long,
    totalPaidCount: Int,
    totalPaidNominal: Long,
    totalUnpaidCount: Int,
    totalUnpaidNominal: Long,
    approachingCount: Int,
    onFilterApproaching: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("syahriyah_summary_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, CyberOrangePrimary.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF002F6C).copy(alpha = 0.55f),
                            MaterialTheme.colorScheme.surface
                        )
                    )
                )
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                        contentDescription = null,
                        tint = CyberOrangePrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Tagihan Syahriyah",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextBoneWhite
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (percentPaid >= 80) StatusSuccess.copy(alpha = 0.2f) else CyberOrangePrimary.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, if (percentPaid >= 80) StatusSuccess else CyberOrangePrimary)
                ) {
                    Text(
                        text = "$percentPaid% Terkumpul",
                        color = if (percentPaid >= 80) StatusSuccess else CyberOrangePrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text(
                            text = "TOTAL TAGIHAN",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextBlueGrey
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = SimpRepository.formatRupiah(totalTagihanNominal),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextBoneWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$totalTagihanCount Tagihan",
                            fontSize = 9.sp,
                            color = TextBlueGrey
                        )
                    }
                }

                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    color = StatusSuccessContainer.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, StatusSuccess.copy(alpha = 0.3f))
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text(
                            text = "SUDAH LUNAS",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = StatusSuccess
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = SimpRepository.formatRupiah(totalPaidNominal),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = StatusSuccess,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$totalPaidCount Lunas",
                            fontSize = 9.sp,
                            color = StatusSuccess.copy(alpha = 0.8f)
                        )
                    }
                }

                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    color = StatusErrorContainer.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, StatusError.copy(alpha = 0.35f))
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text(
                            text = "BELUM LUNAS",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = StatusError
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = SimpRepository.formatRupiah(totalUnpaidNominal),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = StatusError,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$totalUnpaidCount Menunggak",
                            fontSize = 9.sp,
                            color = StatusError.copy(alpha = 0.8f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { (percentPaid / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                color = StatusSuccess,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            if (approachingCount > 0) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StatusErrorContainer.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            Icons.Default.Alarm,
                            contentDescription = null,
                            tint = StatusError,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "$approachingCount Mendekati Tempo!",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = StatusError,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = onFilterApproaching,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        modifier = Modifier.height(26.dp)
                    ) {
                        Text("Filter", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SyahriyahTreasurerActionsCard(
    currentUser: UserProfile,
    onOpenMonthlyFeeConfigDialog: (Boolean) -> Unit,
    onOpenManualTransferDialog: (Boolean) -> Unit,
    onAutoDebitAllEligible: () -> Unit,
    onShowBulkWhatsAppDialog: () -> Unit,
    onOpenTariffAdminScreen: () -> Unit,
    onOpenCreateInvoice: (Boolean) -> Unit,
    onAddNewStudentClick: () -> Unit
) {
    val context = LocalContext.current

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "AKSI BENDAHARA",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = GoldAccent,
                    letterSpacing = 0.6.sp
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onOpenMonthlyFeeConfigDialog(true) },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberOrangePrimary),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .testTag("batch_create_invoices_button")
                ) {
                    Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "⚡ Terbitkan Massal",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = { onOpenManualTransferDialog(true) },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .testTag("open_manual_payment_button")
                ) {
                    Icon(Icons.Default.PriceCheck, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "📝 Catat Penerimaan",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (currentUser.role.canViewPocketMoney) {
                    Button(
                        onClick = {
                            onAutoDebitAllEligible()
                            Toast.makeText(context, "Memotong saldo tabungan...", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DanaBlue),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .testTag("auto_debit_all_eligible_button")
                    ) {
                        Icon(Icons.Default.Savings, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "🔄 Potong Tabungan",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Button(
                    onClick = onShowBulkWhatsAppDialog,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .testTag("broadcast_wa_syahriyah_button")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color.White)
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "📢 Broadcast WA",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenTariffAdminScreen,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .testTag("open_tariff_admin_button")
                ) {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "⚙️ Atur Tarif",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = { onOpenCreateInvoice(true) },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    border = BorderStroke(1.dp, CyberOrangePrimary),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CyberOrangePrimary),
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .testTag("create_single_invoice_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "+ Tagihan Satuan",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (currentUser.role.canAddNewStudent && currentUser.role != UserRole.TREASURER) {
                    OutlinedButton(
                        onClick = onAddNewStudentClick,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        border = BorderStroke(1.dp, StatusSuccess),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusSuccess),
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .testTag("syahriyah_add_new_student_button")
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "+ Santri Baru",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
