package com.example.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldDark
import com.example.ui.theme.StatusError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URLEncoder

enum class PhoneValidationStatus {
    VALID,
    EMPTY,
    INVALID_FORMAT
}

data class PhoneValidationResult(
    val status: PhoneValidationStatus,
    val originalInput: String,
    val normalizedPhone: String,
    val warningTitle: String,
    val warningMessage: String
) {
    val isValid: Boolean get() = status == PhoneValidationStatus.VALID
}

/**
 * Robust WhatsApp Intent Dispatcher for sending guardian notifications
 * (pocket money deposits, withdrawals, attendance, maklumat imtihan, and reports).
 * Supports automatic Indonesian phone normalization (08... -> 628...),
 * informative warning dialogs for empty/invalid phone numbers,
 * and standard WhatsApp (com.whatsapp) / WhatsApp Business (com.whatsapp.w4b).
 */
object WhatsAppIntentDispatcher {

    private const val PACKAGE_WHATSAPP_REGULAR = "com.whatsapp"
    private const val PACKAGE_WHATSAPP_BUSINESS = "com.whatsapp.w4b"
    private const val MIN_NORMALIZED_LENGTH = 10
    private const val MAX_NORMALIZED_LENGTH = 15

    private val _pendingPhoneWarning = MutableStateFlow<PhoneValidationResult?>(null)
    val pendingPhoneWarning: StateFlow<PhoneValidationResult?> = _pendingPhoneWarning.asStateFlow()

    fun dismissPhoneWarning() {
        _pendingPhoneWarning.value = null
    }

    /**
     * Normalisasi otomatis nomor HP Indonesia ke format internasional WhatsApp (`628...`):
     * - `0812-3456-7890` -> `6281234567890`
     * - `+62 812 3456 7890` -> `6281234567890`
     * - `006281234567890` -> `6281234567890`
     * - `81234567890` -> `6281234567890`
     */
    fun normalizePhoneNumber(phoneNumber: String): String {
        val digitsOnly = phoneNumber.replace(Regex("[^0-9]"), "")
        return when {
            digitsOnly.isBlank() -> ""
            digitsOnly.startsWith("0062") -> "62" + digitsOnly.substring(4)
            digitsOnly.startsWith("0") -> "62" + digitsOnly.substring(1)
            digitsOnly.startsWith("62") -> digitsOnly
            else -> "62$digitsOnly"
        }
    }

    fun validatePhoneNumber(phoneNumber: String): PhoneValidationResult {
        val raw = phoneNumber.trim()
        val digitsOnly = raw.replace(Regex("[^0-9]"), "")
        if (digitsOnly.isBlank()) {
            return PhoneValidationResult(
                status = PhoneValidationStatus.EMPTY,
                originalInput = raw,
                normalizedPhone = "",
                warningTitle = "Nomor WhatsApp Wali Kosong",
                warningMessage = "Nomor HP/WhatsApp wali santri belum diisi. " +
                    "Silakan lengkapi nomor aktif wali (awalan 08... atau +628...) di Data Santri terlebih dahulu sebelum mengirim pesan."
            )
        }

        val normalized = normalizePhoneNumber(raw)
        val isValidIndonesianMobile = normalized.startsWith("628") &&
            normalized.length in MIN_NORMALIZED_LENGTH..MAX_NORMALIZED_LENGTH

        return if (isValidIndonesianMobile) {
            PhoneValidationResult(
                status = PhoneValidationStatus.VALID,
                originalInput = raw,
                normalizedPhone = normalized,
                warningTitle = "",
                warningMessage = ""
            )
        } else {
            PhoneValidationResult(
                status = PhoneValidationStatus.INVALID_FORMAT,
                originalInput = raw,
                normalizedPhone = normalized,
                warningTitle = "Nomor WhatsApp Tidak Valid",
                warningMessage = "Nomor \"$raw\" belum memenuhi format WhatsApp Indonesia yang valid. " +
                    "Pastikan nomor diawali 08... atau +628... dengan total 10–15 digit angka."
            )
        }
    }

    fun buildWhatsAppUrl(phoneNumber: String, message: String): String {
        val validation = validatePhoneNumber(phoneNumber)
        val encodedMsg = try {
            URLEncoder.encode(message, "UTF-8")
        } catch (_: Exception) {
            Uri.encode(message)
        }
        return if (validation.isValid) {
            "https://api.whatsapp.com/send?phone=${validation.normalizedPhone}&text=$encodedMsg"
        } else {
            "https://api.whatsapp.com/send?text=$encodedMsg"
        }
    }

    fun sendNotification(
        context: Context,
        phoneNumber: String,
        message: String,
        chooserTitle: String = "Kirim Notifikasi via WhatsApp",
        onInvalidPhone: ((PhoneValidationResult) -> Unit)? = null
    ): Boolean {
        if (message.isBlank()) return false

        val validation = validatePhoneNumber(phoneNumber)
        if (!validation.isValid) {
            if (onInvalidPhone != null) {
                onInvalidPhone(validation)
            } else {
                _pendingPhoneWarning.value = validation
            }
            return false
        }

        val cleanPhone = validation.normalizedPhone
        val encodedMsg = try {
            URLEncoder.encode(message, "UTF-8")
        } catch (_: Exception) {
            Uri.encode(message)
        }

        val pm = context.packageManager
        val installedPackage = when {
            isPackageInstalled(PACKAGE_WHATSAPP_REGULAR, pm) -> PACKAGE_WHATSAPP_REGULAR
            isPackageInstalled(PACKAGE_WHATSAPP_BUSINESS, pm) -> PACKAGE_WHATSAPP_BUSINESS
            else -> null
        }

        val uri = Uri.parse("https://api.whatsapp.com/send?phone=$cleanPhone&text=$encodedMsg")

        val directIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            if (installedPackage != null) {
                setPackage(installedPackage)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return try {
            context.startActivity(directIntent)
            true
        } catch (_: ActivityNotFoundException) {
            try {
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, message)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(Intent.createChooser(sendIntent, chooserTitle).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
                true
            } catch (_: Exception) {
                Toast.makeText(
                    context,
                    "Aplikasi WhatsApp tidak ditemukan",
                    Toast.LENGTH_LONG
                ).show()
                false
            }
        } catch (_: Exception) {
            Toast.makeText(
                context,
                "Aplikasi WhatsApp tidak ditemukan",
                Toast.LENGTH_LONG
            ).show()
            false
        }
    }

    private fun isPackageInstalled(packageName: String, packageManager: PackageManager): Boolean {
        return try {
            packageManager.getPackageInfo(packageName, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }
}

@Composable
fun WhatsAppPhoneWarningDialogHost() {
    val warning by WhatsAppIntentDispatcher.pendingPhoneWarning.collectAsState()
    warning?.let { result ->
        WhatsAppInvalidPhoneWarningDialog(
            warning = result,
            onDismiss = { WhatsAppIntentDispatcher.dismissPhoneWarning() }
        )
    }
}

@Composable
fun WhatsAppInvalidPhoneWarningDialog(
    warning: PhoneValidationResult,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.WarningAmber,
                contentDescription = "Peringatan Nomor WhatsApp",
                tint = StatusError,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = warning.warningTitle,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 17.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = warning.warningMessage,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Contoh format valid: 0812-3456-7890 -> otomatis dinormalisasi ke 6281234567890.",
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = GoldDark
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("dismiss_wa_phone_warning_button")
            ) {
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Mengerti",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
        }
    )
}
