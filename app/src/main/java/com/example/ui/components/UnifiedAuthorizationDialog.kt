package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.*
import com.example.util.BiometricStatus
import com.example.util.PasswordHasher
import java.security.MessageDigest
import com.example.util.findFragmentActivity
import com.example.util.rememberBiometricAuthManager
import com.example.util.rememberHapticFeedback
import kotlinx.coroutines.delay

enum class AuthorizationMode {
    PIN_OR_BIOMETRIC,
    BIOMETRIC_ONLY,
    PASSWORD
}

/**
 * Sistem Otorisasi Terpusat (Biometrik, PIN 6-Digit, dan Sandi Akses)
 * menggantikan BiometricVerificationDialog, SecurityPinLockDialog, dan OfficerFinancePasswordDialog.
 */
@Composable
fun UnifiedAuthorizationDialog(
    mode: AuthorizationMode,
    title: String = "Otorisasi Keamanan NISWA",
    subtitle: String = "Verifikasi identitas untuk melanjutkan aksi ini.",
    expectedPin: String = "",
    // Panjang PIN asli bila nilai tersimpan sudah ter-hash (panjang tidak dapat diturunkan dari
    // hash); 0 berarti turunkan dari expectedPin legacy bila berbentuk 4-6 digit.
    expectedPinLength: Int = 0,
    onVerifyPassword: ((String) -> Boolean)? = null,
    onVerified: () -> Unit = {},
    onDismiss: () -> Unit
) {
    when (mode) {
        AuthorizationMode.BIOMETRIC_ONLY -> BiometricOnlyAuthContent(
            title = title,
            description = subtitle,
            onDismiss = onDismiss,
            onSuccess = onVerified
        )
        AuthorizationMode.PIN_OR_BIOMETRIC -> PinOrBiometricAuthContent(
            actionTitle = subtitle.ifBlank { title },
            expectedPin = expectedPin,
            expectedPinLength = expectedPinLength,
            onVerifyPassword = onVerifyPassword,
            onVerified = onVerified,
            onDismiss = onDismiss
        )
        AuthorizationMode.PASSWORD -> PasswordAuthContent(
            title = title,
            subtitle = subtitle,
            onVerifyPassword = onVerifyPassword ?: { false },
            onDismiss = onDismiss
        )
    }
}

@Composable
private fun BiometricOnlyAuthContent(
    title: String,
    description: String,
    onDismiss: () -> Unit,
    onSuccess: () -> Unit
) {
    val context = LocalContext.current
    val haptic = rememberHapticFeedback()
    val biometricAuthManager = rememberBiometricAuthManager()
    val biometricStatus = remember(context) { biometricAuthManager.checkBiometricAvailability() }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun triggerPrompt() {
        haptic()
        val activity = context.findFragmentActivity()
        if (activity == null) {
            errorMessage = "Autentikasi biometrik memerlukan konteks aktivitas yang valid."
            return
        }
        biometricAuthManager.promptBiometricAuth(
            activity = activity,
            title = title,
            subtitle = description,
            negativeButtonText = "Batal",
            onSuccess = onSuccess,
            onError = { err -> errorMessage = err }
        )
    }

    LaunchedEffect(Unit) {
        if (biometricStatus is BiometricStatus.Available) {
            triggerPrompt()
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .testTag("biometric_verification_dialog")
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = StatusInfo.copy(alpha = 0.15f),
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Fingerprint, contentDescription = null, tint = StatusInfo, modifier = Modifier.size(36.dp))
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = title, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = description, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
                errorMessage?.let { msg ->
                    Text(text = msg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                }
                if (biometricStatus is BiometricStatus.Unavailable) {
                    Text(text = biometricStatus.reason, fontSize = 11.sp, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            haptic()
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Batal") }
                    Button(
                        onClick = {
                            if (biometricStatus is BiometricStatus.Available) {
                                triggerPrompt()
                            } else {
                                errorMessage = "Sensor biometrik tidak tersedia pada perangkat ini."
                            }
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = CyberOrangePrimary)
                    ) { Text("Pindai Biometrik") }
                }
            }
        }
    }
}

@Composable
private fun PinOrBiometricAuthContent(
    actionTitle: String,
    expectedPin: String,
    expectedPinLength: Int = 0,
    onVerifyPassword: ((String) -> Boolean)? = null,
    onVerified: () -> Unit,
    onDismiss: () -> Unit
) {
    var enteredPin by remember { mutableStateOf("") }
    var usePasswordFallback by remember { mutableStateOf(false) }
    var passwordFallbackInput by remember { mutableStateOf("") }
    var passwordFallbackVisible by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var failedAttempts by remember { mutableIntStateOf(0) }
    var lockoutSeconds by remember { mutableIntStateOf(0) }

    val pinLength = remember(expectedPin, expectedPinLength) {
        when {
            expectedPinLength in 4..6 -> expectedPinLength
            expectedPin.length in 4..6 && expectedPin.all(Char::isDigit) -> expectedPin.length
            else -> 6
        }
    }

    LaunchedEffect(lockoutSeconds) {
        if (lockoutSeconds > 0) {
            delay(1000L)
            lockoutSeconds -= 1
            if (lockoutSeconds == 0) {
                failedAttempts = 0
                errorMessage = null
            }
        }
    }

    val isLockedOut = lockoutSeconds > 0

    fun isSecretMatching(secret: String): Boolean {
        if (onVerifyPassword != null && onVerifyPassword(secret)) {
            return true
        }
        if (expectedPin.isBlank()) return false
        val expected = expectedPin.trim()
        if (PasswordHasher.isStoredPasswordHash(expected)) {
            return PasswordHasher.verifyPassword(secret, expected)
        }
        // Legacy RFID card PINs are still stored as short plaintext PINs in the
        // `pinHash` field. Compare in constant time until those records are migrated.
        return MessageDigest.isEqual(
            secret.toByteArray(Charsets.UTF_8),
            expected.toByteArray(Charsets.UTF_8)
        )
    }

    fun recordFailure(label: String) {
        failedAttempts += 1
        enteredPin = ""
        passwordFallbackInput = ""
        if (failedAttempts >= 3) {
            lockoutSeconds = 30
            errorMessage = "Batas percobaan terlampaui. Terkunci sementara selama 30 detik."
        } else {
            errorMessage = "$label tidak sesuai! (Percobaan $failedAttempts/3)"
        }
    }

    fun validateEnteredPin(pin: String) {
        if (expectedPin.isBlank() && onVerifyPassword == null) {
            enteredPin = ""
            errorMessage = "PIN belum dikonfigurasi. Gunakan otorisasi Biometrik atau atur PIN akun."
            return
        }
        if (isSecretMatching(pin)) {
            onVerified()
        } else {
            recordFailure("PIN")
        }
    }

    fun validatePasswordFallback() {
        if (passwordFallbackInput.isEmpty()) {
            errorMessage = "Masukkan sandi akun terlebih dahulu."
            return
        }
        if (isSecretMatching(passwordFallbackInput)) {
            onVerified()
        } else {
            recordFailure("Sandi akun")
        }
    }

    val context = LocalContext.current
    val biometricAuthManager = rememberBiometricAuthManager()
    val fragmentActivity = remember(context) { context.findFragmentActivity() }

    fun triggerBiometricVerification() {
        if (isLockedOut) return
        val act = context.findFragmentActivity() ?: fragmentActivity
        if (act != null && biometricAuthManager.checkBiometricAvailability() is BiometricStatus.Available) {
            biometricAuthManager.promptBiometricAuth(
                activity = act,
                title = "Verifikasi Biometrik NISWA",
                subtitle = actionTitle,
                onSuccess = {
                    errorMessage = null
                    onVerified()
                },
                onError = { errMsg -> errorMessage = errMsg }
            )
        } else {
            errorMessage = "Sensor biometrik tidak tersedia atau belum diaktifkan. Gunakan PIN atau Sandi Akun."
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().testTag("security_pin_lock_dialog"),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(if (isLockedOut) StatusError.copy(alpha = 0.15f) else EmeraldContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isLockedOut) Icons.Default.Lock else Icons.Default.Fingerprint,
                        contentDescription = "Keamanan Biometrik & PIN",
                        tint = if (isLockedOut) StatusError else EmeraldPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = if (isLockedOut) "Akses Terkunci Sementara" else "Kunci PIN & Biometrik SIMP",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isLockedOut) StatusError else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = actionTitle,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(12.dp))

                if (usePasswordFallback) {
                    OutlinedTextField(
                        value = passwordFallbackInput,
                        onValueChange = {
                            passwordFallbackInput = it
                            if (errorMessage != null) errorMessage = null
                        },
                        label = { Text("Sandi Akun Aktif") },
                        placeholder = { Text("Masukkan sandi akun") },
                        singleLine = true,
                        enabled = !isLockedOut,
                        isError = errorMessage != null,
                        visualTransformation = if (passwordFallbackVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { validatePasswordFallback() }),
                        trailingIcon = {
                            IconButton(
                                onClick = { passwordFallbackVisible = !passwordFallbackVisible },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = if (passwordFallbackVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (passwordFallbackVisible) "Sembunyikan sandi" else "Tampilkan sandi"
                                )
                            }
                        },
                        supportingText = errorMessage?.let { msg ->
                            { Text(text = msg, color = StatusError, fontSize = 10.sp, fontWeight = FontWeight.Medium) }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("security_password_fallback_input")
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Button(
                        onClick = { validatePasswordFallback() },
                        enabled = !isLockedOut,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("security_password_fallback_submit"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Verifikasi Sandi Akun", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        repeat(pinLength) { idx ->
                            val filled = idx < enteredPin.length
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(if (filled) (if (isLockedOut) StatusError else EmeraldPrimary) else Color.Transparent)
                                    .border(1.5.dp, if (errorMessage != null || isLockedOut) StatusError else EmeraldPrimary, CircleShape)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = if (isLockedOut) "Silakan tunggu $lockoutSeconds detik lagi..." else (errorMessage ?: "Masukkan PIN $pinLength-Digit Otorisasi Keamanan"),
                        fontSize = 10.sp,
                        fontWeight = if (errorMessage != null || isLockedOut) FontWeight.Bold else FontWeight.Normal,
                        color = if (errorMessage != null || isLockedOut) StatusError else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"))
                    rows.forEach { row ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            row.forEach { digit ->
                                UnifiedPinKeyButton(
                                    label = digit,
                                    enabled = !isLockedOut,
                                    onClick = {
                                        if (!isLockedOut) {
                                            errorMessage = null
                                            if (enteredPin.length < pinLength) {
                                                val next = enteredPin + digit
                                                enteredPin = next
                                                if (next.length == pinLength) validateEnteredPin(next)
                                            }
                                        }
                                    }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .clickable(enabled = !isLockedOut) { triggerBiometricVerification() }
                                .testTag("biometric_quick_verify_button"),
                            color = if (isLockedOut) MaterialTheme.colorScheme.surfaceVariant else GoldAccent.copy(alpha = 0.2f),
                            shape = CircleShape
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Fingerprint,
                                    contentDescription = "Verifikasi Sidik Jari",
                                    tint = if (isLockedOut) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f) else EmeraldPrimary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }

                        UnifiedPinKeyButton(
                            label = "0",
                            enabled = !isLockedOut,
                            onClick = {
                                if (!isLockedOut) {
                                    errorMessage = null
                                    if (enteredPin.length < pinLength) {
                                        val next = enteredPin + "0"
                                        enteredPin = next
                                        if (next.length == pinLength) validateEnteredPin(next)
                                    }
                                }
                            }
                        )

                        Surface(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .clickable(enabled = !isLockedOut && enteredPin.isNotEmpty()) {
                                    if (enteredPin.isNotEmpty()) enteredPin = enteredPin.dropLast(1)
                                },
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = CircleShape
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                                    contentDescription = "Hapus",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                TextButton(
                    onClick = {
                        usePasswordFallback = !usePasswordFallback
                        errorMessage = null
                    },
                    enabled = !isLockedOut,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("toggle_pin_password_fallback_button")
                ) {
                    Text(
                        text = if (usePasswordFallback) "Kembali ke Keypad PIN" else "Gunakan Sandi Akun",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EmeraldPrimary
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Batal", fontSize = 12.sp) }
                    Button(
                        onClick = { triggerBiometricVerification() },
                        enabled = !isLockedOut,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        modifier = Modifier.weight(1.4f).heightIn(min = 48.dp).testTag("pin_biometric_instant_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Otorisasi Biometrik", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun UnifiedPinKeyButton(
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag("pin_key_$label"),
        color = if (enabled) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
        shape = CircleShape
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 18.sp,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
            )
        }
    }
}

@Composable
private fun PasswordAuthContent(
    title: String,
    subtitle: String,
    onVerifyPassword: (String) -> Boolean,
    onDismiss: () -> Unit
) {
    var passwordInput by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    fun dismissCleanly() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        onDismiss()
    }

    fun attemptUnlock() {
        if (passwordInput.isEmpty()) {
            errorMessage = "Harap masukkan sandi terlebih dahulu."
            return
        }
        if (onVerifyPassword(passwordInput)) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        } else {
            errorMessage = "Sandi salah! Akses Menu Keuangan ditolak."
            passwordInput = ""
        }
    }

    Dialog(
        onDismissRequest = ::dismissCleanly,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 420.dp)
                .imePadding()
                .testTag("officer_finance_password_dialog"),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier.size(46.dp).clip(CircleShape).background(EmeraldContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Kunci Menu Keuangan Pengurus Santri",
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                        Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = {
                        passwordInput = it
                        if (errorMessage != null) errorMessage = null
                    },
                    label = { Text("Sandi Menu Keuangan") },
                    placeholder = { Text("Masukkan sandi") },
                    singleLine = true,
                    isError = errorMessage != null,
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { attemptUnlock() }),
                    trailingIcon = {
                        IconButton(
                            onClick = { passwordVisible = !passwordVisible },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("officer_finance_toggle_password_visibility")
                        ) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (passwordVisible) "Sembunyikan sandi" else "Tampilkan sandi"
                            )
                        }
                    },
                    supportingText = errorMessage?.let { msg ->
                        { Text(text = msg, color = StatusError, fontSize = 11.sp, fontWeight = FontWeight.Medium) }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("officer_finance_password_input")
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = ::dismissCleanly,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("officer_finance_cancel_button")
                    ) { Text(text = "Batal", fontWeight = FontWeight.SemiBold, maxLines = 1) }

                    Button(
                        onClick = ::attemptUnlock,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = Color.White),
                        modifier = Modifier.weight(1.2f).heightIn(min = 48.dp).testTag("officer_finance_unlock_button")
                    ) { Text(text = "Buka Menu", fontWeight = FontWeight.Bold, maxLines = 1) }
                }
            }
        }
    }
}
