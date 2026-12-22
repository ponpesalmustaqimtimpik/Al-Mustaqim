package com.example.ui.screens

import android.app.Activity
import android.util.Log
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.Student
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.ui.theme.*
import com.example.util.findFragmentActivity

private const val TAG = "SignInScreen"

@Composable
fun SignInScreen(
    sampleUsers: List<UserProfile> = emptyList(),
    students: List<Student> = emptyList(),
    visualMode: AppVisualMode = LocalAppVisualMode.current,
    statusMessage: String? = null,
    onDismissStatusMessage: () -> Unit = {},
    onSelectVisualMode: (AppVisualMode) -> Unit = {},
    onDemoLogin: (UserProfile) -> Unit = {},
    onCredentialsLogin: (username: String, password: String) -> Boolean = { _, _ -> false },
    onGoogleSignInSuccess: (UserProfile) -> Unit,
    onBiometricSignInSuccess: ((UserProfile) -> Unit)? = null
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val coroutineScope = rememberCoroutineScope()
    val loginPrefs = remember(context) {
        context.getSharedPreferences("niswa_login_prefs", android.content.Context.MODE_PRIVATE)
    }
    var rememberMe by remember {
        mutableStateOf(
            runCatching { loginPrefs.getBoolean("remember_me", false) }.getOrDefault(false)
        )
    }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var usernameState by remember {
        mutableStateOf(
            if (rememberMe) {
                runCatching { loginPrefs.getString("saved_username", "") ?: "" }.getOrDefault("")
            } else ""
        )
    }
    var passwordState by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showPpdbPortal by remember { mutableStateOf(false) }

    var elementsVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        elementsVisible = true
        runCatching {
            loginPrefs.edit()
                .remove("saved_password")
                .remove("is_authenticated_session")
                .remove("active_session_user_id")
                .apply()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            passwordState = ""
        }
    }

    val contentAlpha by animateFloatAsState(
        targetValue = if (elementsVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing),
        label = "loginElementsAlpha"
    )
    val contentTranslationY by animateFloatAsState(
        targetValue = if (elementsVisible) 0f else 36f,
        animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing),
        label = "loginElementsTranslationY"
    )

    val haptic = com.example.util.rememberHapticFeedback()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .testTag("signin_screen")
    ) {
        val localDensity = LocalDensity.current
        val targetBgWidthPx = remember(maxWidth, localDensity) {
            with(localDensity) { maxWidth.toPx().toInt().coerceIn(360, 720) }
        }
        val targetBgHeightPx = remember(maxHeight, localDensity) {
            with(localDensity) { maxHeight.toPx().toInt().coerceIn(640, 1280) }
        }

        // Fullscreen Background Wallpaper loaded via Coil with screen-bounded downsampling
        AsyncImage(
            model = remember(context, targetBgWidthPx, targetBgHeightPx) {
                ImageRequest.Builder(context)
                    .data(R.drawable.login_bg)
                    .size(targetBgWidthPx, targetBgHeightPx)
                    .bitmapConfig(android.graphics.Bitmap.Config.RGB_565)
                    .precision(coil.size.Precision.INEXACT)
                    .memoryCachePolicy(coil.request.CachePolicy.DISABLED)
                    .diskCachePolicy(coil.request.CachePolicy.DISABLED)
                    .allowHardware(false)
                    .crossfade(true)
                    .build()
            },
            contentDescription = "Background Portrait Al-Mustaqim",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .imePadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
                contentPadding = PaddingValues(top = 16.dp, bottom = 16.dp)
            ) {
                item {
                    val textShadow = Shadow(
                        color = Color.Black.copy(alpha = 0.85f),
                        offset = Offset(0f, 2f),
                        blurRadius = 6f
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 520.dp)
                            .graphicsLayer {
                                alpha = contentAlpha
                                translationY = contentTranslationY * density
                            }
                            .padding(horizontal = 24.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .border(1.5.dp, GoldAccent, CircleShape)
                                    .padding(2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.simp_app_icon),
                                    contentDescription = "Logo Pondok Pesantren Al-Mustaqim",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "NISWA",
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.sp,
                                    style = TextStyle(shadow = textShadow)
                                )
                                Text(
                                    text = "Sistem Informasi Manajemen Pesantren Al-Mustaqim",
                                    color = Color.White,
                                    fontSize = 10.5.sp,
                                    style = TextStyle(shadow = textShadow)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))

                        statusMessage?.let { msg ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.94f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp)
                                    .testTag("signin_status_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = msg,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = onDismissStatusMessage) {
                                        Text("Tutup", fontSize = 11.sp)
                                    }
                                }
                            }
                        }

                        errorMessage?.let { msg ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 16.dp)
                            ) {
                                Text(
                                    text = msg,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        val inputFieldColors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = CyberOrangePrimary,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.85f),
                            focusedLabelColor = CyberOrangeLight,
                            unfocusedLabelColor = Color.White,
                            focusedPlaceholderColor = Color.White.copy(alpha = 0.80f),
                            unfocusedPlaceholderColor = Color.White.copy(alpha = 0.80f),
                            cursorColor = CyberOrangePrimary
                        )

                        val inputTextStyle = LocalTextStyle.current.copy(
                            color = Color.White,
                            shadow = textShadow
                        )

                        OutlinedTextField(
                            value = usernameState,
                            onValueChange = {
                                usernameState = it
                                errorMessage = null
                            },
                            label = { Text("Username", style = TextStyle(shadow = textShadow)) },
                            placeholder = { Text("Masukkan username", style = TextStyle(shadow = textShadow)) },
                            leadingIcon = { Icon(Icons.Default.AccountCircle, null, tint = Color.White) },
                            colors = inputFieldColors,
                            textStyle = inputTextStyle,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("signin_username_input"),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedTextField(
                            value = passwordState,
                            onValueChange = {
                                passwordState = it
                                errorMessage = null
                            },
                            label = { Text("Kata Sandi", style = TextStyle(shadow = textShadow)) },
                            placeholder = { Text("Masukkan kata sandi", style = TextStyle(shadow = textShadow)) },
                            leadingIcon = { Icon(Icons.Default.Lock, null, tint = Color.White) },
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        if (showPassword) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                        contentDescription = "Tampilkan Kata Sandi",
                                        tint = Color.White
                                    )
                                }
                            },
                            colors = inputFieldColors,
                            textStyle = inputTextStyle,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    focusManager.clearFocus(force = true)
                                    keyboardController?.hide()
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("signin_password_input"),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    haptic()
                                    val nextValue = !rememberMe
                                    rememberMe = nextValue
                                    if (!nextValue) {
                                        loginPrefs.edit()
                                            .putBoolean("remember_me", false)
                                            .remove("saved_username")
                                            .remove("saved_password")
                                            .apply()
                                    }
                                }
                                .testTag("signin_remember_me_row"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = rememberMe,
                                onCheckedChange = { checked ->
                                    haptic()
                                    rememberMe = checked
                                    if (!checked) {
                                        loginPrefs.edit()
                                            .putBoolean("remember_me", false)
                                            .remove("saved_username")
                                            .remove("saved_password")
                                            .apply()
                                    }
                                },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = CyberOrangePrimary,
                                    uncheckedColor = Color.White,
                                    checkmarkColor = Color.White
                                ),
                                modifier = Modifier.testTag("remember_me_checkbox")
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Ingat Saya",
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium.copy(shadow = textShadow),
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Button(
                            onClick = {
                                haptic()
                                focusManager.clearFocus(force = true)
                                keyboardController?.hide()
                                val submittedUsername = usernameState.trim()
                                val submittedPassword = passwordState
                                passwordState = ""
                                if (submittedUsername.isBlank() || submittedPassword.isBlank()) {
                                    errorMessage = "Harap masukkan Username dan Kata Sandi."
                                } else if (onCredentialsLogin(submittedUsername, submittedPassword)) {
                                    if (rememberMe) {
                                        loginPrefs.edit()
                                            .putBoolean("remember_me", true)
                                            .putString("saved_username", submittedUsername)
                                            .remove("saved_password")
                                            .apply()
                                    } else {
                                        loginPrefs.edit()
                                            .putBoolean("remember_me", false)
                                            .remove("saved_username")
                                            .remove("saved_password")
                                            .apply()
                                    }
                                } else {
                                    errorMessage = "Username atau kata sandi tidak sesuai. Silakan periksa kembali."
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("signin_submit_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyberOrangePrimary,
                                contentColor = Color.White
                            )
                        ) {
                            Text("Masuk ke Sistem NISWA", fontWeight = FontWeight.Bold, color = Color.White)
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Mode lokal: login memverifikasi sesi di perangkat ini. Perubahan modul lokal belum disinkronkan ke server atau transaksi nyata.",
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.labelSmall.copy(shadow = textShadow),
                            modifier = Modifier.testTag("signin_local_mode_notice")
                        )

                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(color = Color.White.copy(alpha = 0.25f))
                        Spacer(modifier = Modifier.height(16.dp))

                        // PPDB 2026/2027 Portal Button for Prospective Parents
                        Surface(
                            onClick = {
                                haptic()
                                focusManager.clearFocus(force = true)
                                keyboardController?.hide()
                                showPpdbPortal = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = CyberOrangePrimary.copy(alpha = 0.18f),
                            border = androidx.compose.foundation.BorderStroke(1.5.dp, CyberOrangePrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("signin_ppdb_portal_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .background(CyberOrangePrimary, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.School,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Penerimaan Santri Baru (PPDB)",
                                        color = CyberOrangeLight,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        style = TextStyle(shadow = textShadow)
                                    )
                                    Text(
                                        text = "Daftar santri baru & cek status kelulusan",
                                        color = Color.White.copy(alpha = 0.9f),
                                        fontSize = 10.5.sp,
                                        style = TextStyle(shadow = textShadow)
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "Buka Portal PPDB",
                                    tint = CyberOrangePrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPpdbPortal) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showPpdbPortal = false },
            properties = androidx.compose.ui.window.DialogProperties(
                usePlatformDefaultWidth = false
            )
        ) {
            val ppdbRepo = remember(context) { com.example.data.repository.PpdbRepository.getInstance(context) }
            val simpRepo = remember { com.example.data.repository.SimpRepository.getInstance() }
            val guestUser = remember {
                UserProfile(
                    id = "guest_ppdb_applicant",
                    email = "ppdb@almustaqim.id",
                    name = "Calon Santri / Wali Santri",
                    phone = "",
                    role = UserRole.GUARDIAN
                )
            }
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                com.example.ui.screens.PpdbScreen(
                    currentUser = guestUser,
                    ppdbRepository = ppdbRepo,
                    simpRepository = simpRepo,
                    onNavigateBack = { showPpdbPortal = false },
                    initialTabIndex = 1
                )
            }
        }
    }
}
