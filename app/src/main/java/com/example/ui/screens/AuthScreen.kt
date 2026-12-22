package com.example.ui.screens

import android.content.Context
import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.R
import com.example.data.repository.TahfidzRepository
import com.example.ui.theme.*
import kotlinx.coroutines.launch

private const val TAG = "AuthScreen"
private const val SECURE_SESSION_PREFS = "secure_tahfidz_session"

enum class AuthRole(val label: String, val subtitle: String) {
    USTADZ("Ustadz", "Musyrif & Pengampu Tahfidz"),
    WALI("Wali Santri", "Orang Tua / Wali Santri"),
    SANTRI("Santri", "Santriwan & Santriwati")
}

/**
 * Layar Autentikasi Tahfidz Tracker MTsT Al-Mustaqim.
 * Fitur Keamanan:
 * 1. Tidak ada Master PIN atau Backdoor hardcoded (bebas dari bypass seperti "135790").
 * 2. Validasi Kredensial dinamis:
 *    - USTADZ: Validasi username/NIP & dynamic salted hash PIN dari tbl_ustadz.
 *    - WALI: Validasi no. HP/NIS santri & dynamic salted hash PIN dari tbl_wali.
 *    - SANTRI: Validasi NIS & dynamic salted hash PIN dari tbl_santri.
 * 3. Sesi aktif disimpan secara aman menggunakan EncryptedSharedPreferences (AES256_GCM).
 * 4. Desain antarmuka kontras tinggi (High-Contrast Black & Gold) yang elegan.
 */
@Composable
fun AuthScreen(
    tahfidzRepository: TahfidzRepository,
    onAuthSuccess: (role: AuthRole, userId: String, userName: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var selectedRole by remember { mutableStateOf(AuthRole.USTADZ) }
    var identifierInput by remember { mutableStateOf("") }
    var pinInput by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }

    // Seed data default jika Room DB masih kosong
    LaunchedEffect(Unit) {
        tahfidzRepository.seedInitialTahfidzData()
    }

    // Helper untuk menyimpan sesi ke EncryptedSharedPreferences
    fun saveSessionSecurely(role: AuthRole, userId: String, userName: String) {
        try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            val securePrefs = EncryptedSharedPreferences.create(
                context,
                SECURE_SESSION_PREFS,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )

            securePrefs.edit()
                .putString("active_role", role.name)
                .putString("active_user_id", userId)
                .putString("active_user_name", userName)
                .putLong("login_timestamp", System.currentTimeMillis())
                .apply()

            Log.i(TAG, "Active session encrypted and saved securely for ${role.name}: $userId")
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to persist encrypted session securely", t)
        }
    }

    // Fungsi submit autentikasi
    fun performLogin() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        errorMessage = null
        successMessage = null

        val cleanId = identifierInput.trim()
        val cleanPin = pinInput.trim()

        if (cleanId.isBlank()) {
            errorMessage = when (selectedRole) {
                AuthRole.USTADZ -> "Harap masukkan Username atau NIP Ustadz."
                AuthRole.WALI -> "Harap masukkan Nomor WhatsApp atau NIS Santri."
                AuthRole.SANTRI -> "Harap masukkan Nomor Induk Santri (NIS)."
            }
            return
        }

        if (cleanPin.length < 4) {
            errorMessage = "PIN harus terdiri dari minimal 4-6 digit angka."
            return
        }

        isLoading = true
        coroutineScope.launch {
            try {
                when (selectedRole) {
                    AuthRole.USTADZ -> {
                        val result = tahfidzRepository.verifyUstadzCredential(cleanId, cleanPin)
                        result.fold(
                            onSuccess = { ustadz ->
                                saveSessionSecurely(AuthRole.USTADZ, ustadz.id, ustadz.nama)
                                successMessage = "Selamat datang, ${ustadz.nama}!"
                                onAuthSuccess(AuthRole.USTADZ, ustadz.id, ustadz.nama)
                            },
                            onFailure = { ex ->
                                errorMessage = ex.message ?: "Kredensial Ustadz tidak valid."
                            }
                        )
                    }
                    AuthRole.WALI -> {
                        val result = tahfidzRepository.verifyWaliCredential(cleanId, cleanPin)
                        result.fold(
                            onSuccess = { (wali, santri) ->
                                val displayName = "${wali.namaWali} (Wali ${santri.nama})"
                                saveSessionSecurely(AuthRole.WALI, wali.id, displayName)
                                successMessage = "Selamat datang, $displayName!"
                                onAuthSuccess(AuthRole.WALI, wali.id, displayName)
                            },
                            onFailure = { ex ->
                                errorMessage = ex.message ?: "Kredensial Wali Santri tidak sesuai."
                            }
                        )
                    }
                    AuthRole.SANTRI -> {
                        val result = tahfidzRepository.verifySantriCredential(cleanId, cleanPin)
                        result.fold(
                            onSuccess = { santri ->
                                saveSessionSecurely(AuthRole.SANTRI, santri.id, santri.nama)
                                successMessage = "Selamat datang, ${santri.nama}!"
                                onAuthSuccess(AuthRole.SANTRI, santri.id, santri.nama)
                            },
                            onFailure = { ex ->
                                errorMessage = ex.message ?: "NIS atau PIN Santri salah."
                            }
                        )
                    }
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Authentication execution error", t)
                errorMessage = "Terjadi kesalahan sistem saat memproses verifikasi."
            } finally {
                isLoading = false
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(PitchBlackBackground)
            .testTag("auth_screen")
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 20.dp)
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            item {
                Spacer(modifier = Modifier.height(24.dp))

                // Logo & Header Pondok Pesantren Al-Mustaqim (Black & Gold)
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(PitchBlackSurface, PitchBlackVariant)
                            )
                        )
                        .border(2.dp, GoldAccent, CircleShape)
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.simp_app_icon),
                        contentDescription = "Logo Ponpes Al-Mustaqim",
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "TAHFIDZ TRACKER",
                    color = GoldAccent,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.5.sp
                )

                Text(
                    text = "MTsT Al-Mustaqim Susukan",
                    color = TextBoneWhite,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )

                Spacer(modifier = Modifier.height(28.dp))

                // Role Selector Tabs (High-Contrast Black & Gold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(PitchBlackSurface)
                        .border(1.dp, PitchBlackBorder, RoundedCornerShape(14.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    AuthRole.entries.forEach { role ->
                        val isSelected = selectedRole == role
                        val tabModifier = if (isSelected) {
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Brush.horizontalGradient(listOf(GoldDark, GoldAccent)))
                        } else {
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                        }
                        Box(
                            modifier = tabModifier
                                .clickable {
                                    if (selectedRole != role) {
                                        selectedRole = role
                                        errorMessage = null
                                        successMessage = null
                                        identifierInput = ""
                                        pinInput = ""
                                    }
                                }
                                .padding(vertical = 10.dp)
                                .testTag("auth_tab_${role.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = role.label,
                                color = if (isSelected) PitchBlackBackground else TextBlueGrey,
                                fontSize = 12.5.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Card Container Form Input
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_form_card"),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = PitchBlackSurface),
                    border = BorderStroke(1.2.dp, GoldAccent.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp)
                    ) {
                        Text(
                            text = "Masuk Sebagai ${selectedRole.label}",
                            color = GoldAccent,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = selectedRole.subtitle,
                            color = TextBlueGrey,
                            fontSize = 11.5.sp,
                            modifier = Modifier.padding(bottom = 16.dp)
                        )

                        // Error Banner
                        AnimatedVisibility(
                            visible = errorMessage != null,
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            errorMessage?.let { msg ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = StatusErrorContainer,
                                    border = BorderStroke(1.dp, StatusError.copy(alpha = 0.7f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 14.dp)
                                ) {
                                    Text(
                                        text = msg,
                                        color = TextBoneWhite,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }

                        // Success Banner
                        AnimatedVisibility(
                            visible = successMessage != null,
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            successMessage?.let { msg ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFF1E3A1E),
                                    border = BorderStroke(1.dp, Color(0xFF10B981)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 14.dp)
                                ) {
                                    Text(
                                        text = msg,
                                        color = TextBoneWhite,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }

                        val fieldColors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = PitchBlackVariant,
                            unfocusedContainerColor = PitchBlackVariant,
                            focusedTextColor = TextBoneWhite,
                            unfocusedTextColor = TextBoneWhite,
                            focusedBorderColor = GoldAccent,
                            unfocusedBorderColor = PitchBlackBorder,
                            focusedLabelColor = GoldAccent,
                            unfocusedLabelColor = TextBlueGrey,
                            cursorColor = GoldAccent
                        )

                        // Input 1: Username / NIS / No. HP
                        val (idLabel, idPlaceholder, idIcon) = when (selectedRole) {
                            AuthRole.USTADZ -> Triple("Username / NIP", "Contoh: widodo atau 19850412...", Icons.Default.Badge)
                            AuthRole.WALI -> Triple("Nomor HP / NIS Santri", "Contoh: 081234567890 atau 2024001", Icons.Default.FamilyRestroom)
                            AuthRole.SANTRI -> Triple("Nomor Induk Santri (NIS)", "Contoh: 2024001", Icons.Default.School)
                        }

                        OutlinedTextField(
                            value = identifierInput,
                            onValueChange = {
                                identifierInput = it
                                errorMessage = null
                            },
                            label = { Text(idLabel) },
                            placeholder = { Text(idPlaceholder, fontSize = 12.sp) },
                            leadingIcon = {
                                Icon(idIcon, contentDescription = null, tint = GoldAccent)
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = if (selectedRole == AuthRole.USTADZ) KeyboardType.Text else KeyboardType.Number,
                                imeAction = ImeAction.Next
                            ),
                            colors = fieldColors,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_identifier_input")
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        // Input 2: Dynamic PIN (Hashed SHA-256 + Salt, No Backdoor)
                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = {
                                if (it.length <= 8 && it.all { ch -> ch.isDigit() }) {
                                    pinInput = it
                                    errorMessage = null
                                }
                            },
                            label = { Text("PIN Keamanan (${selectedRole.label})") },
                            placeholder = { Text("Masukkan 6 Digit PIN", fontSize = 12.sp) },
                            leadingIcon = {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = GoldAccent)
                            },
                            trailingIcon = {
                                IconButton(onClick = { showPin = !showPin }) {
                                    Icon(
                                        imageVector = if (showPin) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                        contentDescription = "Lihat PIN",
                                        tint = TextBlueGrey
                                    )
                                }
                            },
                            visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.NumberPassword,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { performLogin() }),
                            colors = fieldColors,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_pin_input")
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        // Tombol Masuk Utama
                        Button(
                            onClick = { performLogin() },
                            enabled = !isLoading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("auth_submit_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GoldAccent,
                                contentColor = PitchBlackBackground,
                                disabledContainerColor = GoldAccent.copy(alpha = 0.5f),
                                disabledContentColor = PitchBlackBackground.copy(alpha = 0.5f)
                            )
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = PitchBlackBackground
                                )
                            } else {
                                Text(
                                    text = "Masuk Sebagai ${selectedRole.label}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Footer Kurikulum & Keamanan
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Standar Kurikulum Tahfidz: Santriwan 0.5 hal/hari • Santriwati 0.75 hal/hari",
                        color = TextBlueGrey,
                        fontSize = 10.sp
                    )
                    Text(
                        text = "Tahun 1 (Juz 30 & 29) • Tahun 2 (Juz 1 & 2) • Tahun 3 (Juz 3, 4, 5)",
                        color = GoldAccent.copy(alpha = 0.8f),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}
