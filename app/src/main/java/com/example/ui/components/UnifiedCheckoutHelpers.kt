package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.GatewayChannel
import com.example.data.model.GatewayTransactionStatus
import com.example.data.model.PaymentGatewayTransaction
import com.example.data.repository.SimpRepository
import com.example.service.PaymentGatewayService
import com.example.service.PaymentGatewayUiState
import com.example.ui.theme.DanaBlue
import com.example.ui.theme.DanaBlueContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.util.DanaIndonesiaIntegrationHelper
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

@Composable
internal fun QrCodeMatrixCanvas(
    payload: String,
    modifier: Modifier = Modifier
) {
    val bitMatrix = remember(payload) {
        runCatching {
            val hints = mapOf(
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 1
            )
            QRCodeWriter().encode(
                payload.ifBlank { "SIMP-ALMUSTAQIM-QRIS" },
                BarcodeFormat.QR_CODE,
                0,
                0,
                hints
            )
        }.getOrNull()
    }

    Canvas(modifier = modifier) {
        if (bitMatrix != null && bitMatrix.width > 0 && bitMatrix.height > 0) {
            val matrixWidth = bitMatrix.width
            val matrixHeight = bitMatrix.height
            val cellWidth = size.width / matrixWidth.toFloat()
            val cellHeight = size.height / matrixHeight.toFloat()

            for (row in 0 until matrixHeight) {
                for (col in 0 until matrixWidth) {
                    if (bitMatrix.get(col, row)) {
                        drawRect(
                            color = Color(0xFF0F172A),
                            topLeft = Offset(col * cellWidth, row * cellHeight),
                            size = Size(cellWidth + 0.35f, cellHeight + 0.35f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CheckoutMethodSelectionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isSelected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String? = null
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) DanaBlue else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(12.dp)
            ),
        color = if (isSelected) DanaBlueContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) DanaBlue else MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            RadioButton(
                selected = isSelected,
                onClick = onClick,
                enabled = enabled,
                colors = RadioButtonDefaults.colors(selectedColor = DanaBlue)
            )
        }
    }
}

@Composable
internal fun CheckoutSavingsAutoDebitSummary(
    availableSavingsBalance: Long,
    requiredAmount: Long
) {
    val isEnough = availableSavingsBalance >= requiredAmount
    val remainingAfterDebit = (availableSavingsBalance - requiredAmount).coerceAtLeast(0L)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isEnough) EmeraldContainer.copy(alpha = 0.5f) else StatusErrorContainer,
        border = BorderStroke(
            1.dp,
            if (isEnough) EmeraldPrimary.copy(alpha = 0.4f) else StatusError.copy(alpha = 0.4f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "Otomatisasi Pemotongan Saldo Tabungan Santri",
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = if (isEnough) EmeraldPrimary else StatusError
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Saldo Saat Ini:", fontSize = 11.sp)
                Text(
                    text = SimpRepository.formatRupiah(availableSavingsBalance),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Nominal Dipotong Otomatis:", fontSize = 11.sp)
                Text(
                    text = "- ${SimpRepository.formatRupiah(requiredAmount)}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = StatusError
                )
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Sisa Saldo Setelah Potong:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = if (isEnough) {
                        SimpRepository.formatRupiah(remainingAfterDebit)
                    } else {
                        "Saldo Kurang (${SimpRepository.formatRupiah(requiredAmount - availableSavingsBalance)})"
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isEnough) EmeraldPrimary else StatusError
                )
            }
        }
    }
}

@Composable
internal fun CheckoutGatewaySection(
    isGatewayConfigured: Boolean,
    selectedGatewayChannel: GatewayChannel,
    onSelectChannel: (GatewayChannel) -> Unit,
    paymentGatewayUiState: PaymentGatewayUiState,
    activeGatewayTx: PaymentGatewayTransaction?,
    onCheckGatewayStatus: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = DanaBlueContainer.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, DanaBlue.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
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
                    text = "Checkout Otomatis Midtrans",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp,
                    color = DanaBlue
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isGatewayConfigured) EmeraldContainer else StatusErrorContainer
                ) {
                    Text(
                        text = if (isGatewayConfigured) {
                            PaymentGatewayService.instance.getEnvironmentLabel()
                        } else {
                            "Key Belum Diatur"
                        },
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isGatewayConfigured) EmeraldPrimary else StatusError,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            if (!isGatewayConfigured) {
                Text(
                    text = "Konfigurasi MIDTRANS_BACKEND_URL & MIDTRANS_CLIENT_KEY belum aktif.",
                    fontSize = 10.sp,
                    color = StatusError
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GatewayChannel.entries.forEach { ch ->
                    FilterChip(
                        selected = selectedGatewayChannel == ch,
                        onClick = { onSelectChannel(ch) },
                        label = {
                            Text(
                                text = when (ch) {
                                    GatewayChannel.SNAP_ALL -> "Snap Web"
                                    GatewayChannel.QRIS_CORE -> "QRIS API"
                                    GatewayChannel.BRI_VA -> "BRI VA"
                                },
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        modifier = Modifier.testTag("gateway_channel_${ch.name.lowercase()}")
                    )
                }
            }

            if (paymentGatewayUiState is PaymentGatewayUiState.Error) {
                Text(
                    text = paymentGatewayUiState.message,
                    fontSize = 10.sp,
                    color = StatusError,
                    fontWeight = FontWeight.Medium
                )
            }

            activeGatewayTx?.let { gwTx ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Order: ${gwTx.orderId}", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = gwTx.status.label,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (gwTx.status == GatewayTransactionStatus.SETTLEMENT) EmeraldPrimary else DanaBlue
                            )
                        }
                        if (gwTx.vaNumber.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "BRI VA: ${gwTx.vaNumber}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = EmeraldPrimary
                                )
                                TextButton(
                                    onClick = {
                                        clipboardManager.setText(AnnotatedString(gwTx.vaNumber))
                                        android.widget.Toast.makeText(context, "Nomor BRI VA disalin!", android.widget.Toast.LENGTH_SHORT).show()
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp)
                                ) {
                                    Text("Salin VA", fontSize = 10.sp)
                                }
                            }
                        }
                        if (gwTx.redirectUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = { PaymentGatewayService.instance.openGatewayUrl(context, gwTx.redirectUrl) },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("open_midtrans_checkout_url_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Buka Halaman Bayar ${gwTx.provider}", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Button(
                            onClick = { onCheckGatewayStatus(gwTx.orderId) },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("check_midtrans_status_button")
                        ) {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Cek Status Settlement & Terbitkan Kuitansi", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
