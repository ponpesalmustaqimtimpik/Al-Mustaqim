package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.RestaurantMenu
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.DapurSantriUiState
import com.example.data.repository.DapurSantriStore
import com.example.ui.theme.StatusError
import com.example.util.DapurSantriPdfGenerator
import com.example.util.PdfReportGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class DapurSantriSubTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    BERANDA_KALKULATOR(
        label = "Kalkulator",
        selectedIcon = Icons.Filled.Calculate,
        unselectedIcon = Icons.Outlined.Calculate,
        testTag = "dapur_nav_home"
    ),
    JADWAL_MENU(
        label = "Menu",
        selectedIcon = Icons.Filled.RestaurantMenu,
        unselectedIcon = Icons.Outlined.RestaurantMenu,
        testTag = "dapur_nav_menu"
    ),
    DAFTAR_BELANJA(
        label = "Belanja",
        selectedIcon = Icons.Filled.ShoppingCart,
        unselectedIcon = Icons.Outlined.ShoppingCart,
        testTag = "dapur_nav_shopping"
    )
}

@Composable
fun DapurSantriScreen(
    onSyncToFinanceAndCloud: (DapurSantriUiState, Boolean) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val store = remember(context.applicationContext) {
        DapurSantriStore(context.applicationContext)
    }
    var isUnlocked by remember { mutableStateOf(false) }

    if (!isUnlocked) {
        DapurSantriLockScreen(
            store = store,
            onUnlocked = { isUnlocked = true }
        )
        return
    }

    val state by store.uiState.collectAsStateWithLifecycle()
    var activeSubTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var showWeeklySpiceSheet by remember { mutableStateOf(false) }
    var isExportingPdf by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    androidx.compose.runtime.LaunchedEffect(state.totalRealisasiAktual, state.totalItemTercentang, state.budgetCycle) {
        if (state.totalRealisasiAktual > 0L) {
            onSyncToFinanceAndCloud(state, false)
        }
    }

    val showMessage: (String) -> Unit = { msg ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    val exportShoppingListPdf: ((java.io.File) -> Unit) -> Unit = { onReady ->
        if (!isExportingPdf) {
            isExportingPdf = true
            scope.launch {
                val generatedFile = withContext(Dispatchers.IO) {
                    DapurSantriPdfGenerator.generateShoppingListPdf(context, state)
                }
                isExportingPdf = false
                if (generatedFile != null && generatedFile.exists()) {
                    onReady(generatedFile)
                } else {
                    showMessage("Gagal membuat file PDF Daftar Belanja. Silakan coba lagi.")
                }
            }
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("dapur_santri_screen"),
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { isUnlocked = false },
                modifier = Modifier.testTag("dapur_relock_button"),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Kunci DapurSantri"
                )
            }
        },
        bottomBar = {
            NavigationBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 6.dp
            ) {
                DapurSantriSubTab.entries.forEachIndexed { index, tab ->
                    val selected = activeSubTabIndex == index
                    NavigationBarItem(
                        selected = selected,
                        onClick = { activeSubTabIndex = index },
                        icon = {
                            Icon(
                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = tab.label
                            )
                        },
                        label = {
                            Text(
                                text = tab.label,
                                fontSize = 11.sp,
                                lineHeight = 13.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        ),
                        modifier = Modifier.testTag(tab.testTag)
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (DapurSantriSubTab.entries.getOrElse(activeSubTabIndex) { DapurSantriSubTab.BERANDA_KALKULATOR }) {
                DapurSantriSubTab.BERANDA_KALKULATOR -> {
                    DapurSantriHomeCalculatorTab(
                        state = state,
                        onAnggaranChange = { store.updateAnggaran(it) },
                        onSantriChange = { store.updateJumlahSantri(it) },
                        onScaledGasChange = { store.updateScaledBiayaGas(it) },
                        onWeeklyActualChange = { week, amt -> store.updateWeeklyActual(week, amt) },
                        onOpenWeeklySpices = { showWeeklySpiceSheet = true },
                        onResetDefault = {
                            store.resetDefaultCalculator()
                            showMessage("Pengaturan dikembalikan ke default (Mingguan 16x Makan, Rp 1.900.000, 50 santri, Gas Rp 176.000).")
                        }
                    )
                }
                DapurSantriSubTab.JADWAL_MENU -> {
                    DapurSantriMenuTab(
                        state = state,
                        onShuffleMenus = {
                            val result = store.shuffleAllMenus()
                            if (result.isSuccess) {
                                showMessage("16 menu berhasil diacak dengan variasi 100% unik.")
                            } else {
                                showMessage(result.exceptionOrNull()?.message ?: "Gagal mengacak menu.")
                            }
                        },
                        onResetDefaultMenus = {
                            store.resetDefaultMenus()
                            showMessage("Jadwal 16 menu & stok bumbu 1 minggu dikembalikan ke default.")
                        },
                        onOpenWeeklySpices = { showWeeklySpiceSheet = true },
                        onUpdateMenuSlot = { slotId, newName, ingredients, notes ->
                            val result = store.updateMenuSlot(slotId, newName, ingredients, notes)
                            if (result.isSuccess) {
                                showMessage("Menu \"$newName\" berhasil disimpan.")
                            }
                            result
                        }
                    )
                }
                DapurSantriSubTab.DAFTAR_BELANJA -> {
                    DapurSantriShoppingTab(
                        state = state,
                        isExportingPdf = isExportingPdf,
                        onToggleItem = { store.toggleShoppingItem(it) },
                        onUpdateActualPrice = { key, price -> store.updateActualPrice(key, price) },
                        onOpenWeeklySpices = { showWeeklySpiceSheet = true },
                        onResetChecks = {
                            store.resetShoppingChecks()
                            showMessage("Seluruh centang dan input harga aktual belanja telah direset.")
                        },
                        onCopySummary = {
                            showMessage("Ringkasan belanja berhasil disalin ke clipboard.")
                        },
                        onPrintPdf = {
                            exportShoppingListPdf { file ->
                                DapurSantriPdfGenerator.printShoppingListPdf(
                                    context = context,
                                    pdfFile = file,
                                    jobName = "Daftar_Belanja_DapurSantri_${state.jumlahSantri}_Santri"
                                )
                            }
                        },
                        onShareWhatsAppPdf = {
                            exportShoppingListPdf { file ->
                                DapurSantriPdfGenerator.shareShoppingListViaWhatsApp(
                                    context = context,
                                    pdfFile = file,
                                    state = state
                                )
                            }
                        },
                        onOpenPdf = {
                            exportShoppingListPdf { file ->
                                PdfReportGenerator.openPdfFile(
                                    context = context,
                                    file = file,
                                    title = "Buka PDF Daftar Belanja"
                                )
                            }
                        },
                        onSyncToCashbookAndCloud = {
                            onSyncToFinanceAndCloud(state, true)
                            showMessage(
                                if (state.totalRealisasiAktual > 0L) {
                                    "Realisasi belanja dapur dicatat ke Kas Operasional & Cloud Firestore."
                                } else {
                                    "Rencana DapurSantri disinkronkan ke Cloud Firestore."
                                }
                            )
                        }
                    )
                }
            }
        }
    }

    if (showWeeklySpiceSheet) {
        DapurWeeklySpiceModalSheet(
            weeklySpices = state.weeklySpices,
            jumlahSantri = state.jumlahSantri,
            scaleFactor = state.scaleFactor,
            budgetCycle = state.budgetCycle,
            onSaveSpices = { updated ->
                val res = store.updateWeeklySpices(updated)
                if (res.isSuccess) {
                    showMessage("Paket belanja bumbu berhasil diperbarui.")
                }
                res
            },
            onResetSpices = {
                store.resetWeeklySpices()
                showMessage("Paket bumbu 1 minggu dikembalikan ke default.")
            },
            onDismiss = { showWeeklySpiceSheet = false }
        )
    }
}

private enum class DapurLockMode { UNLOCK, SETUP_NEW_PASSWORD, CHANGE_PASSWORD }

@Composable
private fun DapurPasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    testTag: String,
    isError: Boolean = false,
    supportingErrorText: String? = null,
    imeAction: ImeAction = ImeAction.Done,
    onDone: () -> Unit = {}
) {
    var showPassword by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        isError = isError,
        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(
                onClick = { showPassword = !showPassword },
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = if (showPassword) "Sembunyikan Sandi" else "Tampilkan Sandi"
                )
            }
        },
        supportingText = supportingErrorText?.let { err ->
            { Text(text = err, color = StatusError) }
        },
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Text,
            imeAction = imeAction
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    )
}

/**
 * Layar kunci DapurSantri. Pada perangkat yang masih memakai sandi bawaan lama (satu spasi),
 * pengguna dipaksa menetapkan sandi baru (>= [DapurSantriStore.MIN_ACCESS_PASSWORD_LENGTH]
 * karakter) sebelum konten terbuka; setelah itu tersedia mode ganti sandi manual. Lockout
 * sementara akibat percobaan gagal ditampilkan sebagai hitung mundur dan menonaktifkan tombol.
 */
@Composable
private fun DapurSantriLockScreen(
    store: DapurSantriStore,
    onUnlocked: () -> Unit
) {
    var mode by remember {
        mutableStateOf(
            if (store.isUsingDefaultPassword()) DapurLockMode.SETUP_NEW_PASSWORD
            else DapurLockMode.UNLOCK
        )
    }
    var passwordInput by remember { mutableStateOf("") }
    var currentPasswordInput by remember { mutableStateOf("") }
    var newPasswordInput by remember { mutableStateOf("") }
    var confirmPasswordInput by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var lockRemainingSeconds by remember { mutableStateOf(store.accessLockRemainingSeconds()) }

    LaunchedEffect(lockRemainingSeconds) {
        if (lockRemainingSeconds > 0L) {
            delay(1_000L)
            lockRemainingSeconds = store.accessLockRemainingSeconds()
        }
    }

    val clearError: () -> Unit = { if (errorMessage != null) errorMessage = null }
    val isLockedOut = lockRemainingSeconds > 0L

    val attemptUnlock = {
        if (store.verifyAccessPassword(passwordInput)) {
            errorMessage = null
            onUnlocked()
        } else {
            lockRemainingSeconds = store.accessLockRemainingSeconds()
            errorMessage = if (lockRemainingSeconds > 0L) {
                "Terlalu banyak percobaan gagal. Silakan tunggu ${lockRemainingSeconds} detik."
            } else {
                "Sandi salah. Silakan masukkan sandi DapurSantri yang benar."
            }
        }
    }

    val submitSetupPassword = {
        when {
            newPasswordInput.length < DapurSantriStore.MIN_ACCESS_PASSWORD_LENGTH ->
                errorMessage = "Sandi baru minimal ${DapurSantriStore.MIN_ACCESS_PASSWORD_LENGTH} karakter."
            newPasswordInput != confirmPasswordInput ->
                errorMessage = "Konfirmasi sandi tidak sama dengan sandi baru."
            else -> {
                // Mode ini hanya aktif saat sandi masih bawaan, sehingga sandi lama terverifikasi
                // di dalam changeAccessPassword adalah bawaan (" ").
                val result = store.changeAccessPassword(" ", newPasswordInput)
                if (result.isSuccess) {
                    errorMessage = null
                    onUnlocked()
                } else {
                    errorMessage = result.exceptionOrNull()?.message ?: "Gagal menetapkan sandi baru."
                }
            }
        }
    }

    val submitChangePassword = {
        when {
            newPasswordInput.length < DapurSantriStore.MIN_ACCESS_PASSWORD_LENGTH ->
                errorMessage = "Sandi baru minimal ${DapurSantriStore.MIN_ACCESS_PASSWORD_LENGTH} karakter."
            newPasswordInput != confirmPasswordInput ->
                errorMessage = "Konfirmasi sandi tidak sama dengan sandi baru."
            else -> {
                val result = store.changeAccessPassword(currentPasswordInput, newPasswordInput)
                if (result.isSuccess) {
                    errorMessage = null
                    currentPasswordInput = ""
                    newPasswordInput = ""
                    confirmPasswordInput = ""
                    infoMessage = "Sandi berhasil diubah. Silakan buka DapurSantri dengan sandi baru."
                    mode = DapurLockMode.UNLOCK
                } else {
                    errorMessage = result.exceptionOrNull()?.message ?: "Gagal mengganti sandi."
                }
            }
        }
    }

    val (title, subtitle) = when (mode) {
        DapurLockMode.UNLOCK ->
            "Akses DapurSantri" to "Masukkan sandi akses."
        DapurLockMode.SETUP_NEW_PASSWORD ->
            "Tetapkan Sandi DapurSantri" to
                "Demi keamanan, sandi bawaan lama sudah tidak dipakai. Tetapkan sandi baru " +
                "(minimal ${DapurSantriStore.MIN_ACCESS_PASSWORD_LENGTH} karakter) untuk membuka DapurSantri."
        DapurLockMode.CHANGE_PASSWORD ->
            "Ganti Sandi DapurSantri" to "Masukkan sandi saat ini dan sandi baru."
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp)
            .testTag("dapur_lock_screen"),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Kunci DapurSantri",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                if (isLockedOut) {
                    Text(
                        text = "Terlalu banyak percobaan gagal. Coba lagi dalam $lockRemainingSeconds detik.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusError,
                        textAlign = TextAlign.Center
                    )
                }

                if (mode == DapurLockMode.UNLOCK && infoMessage != null) {
                    Text(
                        text = infoMessage!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center
                    )
                }

                when (mode) {
                    DapurLockMode.UNLOCK -> {
                        DapurPasswordField(
                            value = passwordInput,
                            onValueChange = { passwordInput = it; clearError() },
                            label = "Sandi DapurSantri",
                            testTag = "dapur_password_input",
                            isError = errorMessage != null,
                            supportingErrorText = errorMessage,
                            onDone = { if (!isLockedOut) attemptUnlock() }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Button(
                            onClick = { attemptUnlock() },
                            enabled = !isLockedOut,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("dapur_unlock_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.LockOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                text = "Buka DapurSantri",
                                fontWeight = FontWeight.Bold
                            )
                        }
                        TextButton(
                            onClick = {
                                mode = DapurLockMode.CHANGE_PASSWORD
                                errorMessage = null
                                infoMessage = null
                            },
                            modifier = Modifier.testTag("dapur_change_password_entry")
                        ) {
                            Text(text = "Ganti Sandi")
                        }
                    }
                    DapurLockMode.SETUP_NEW_PASSWORD -> {
                        DapurPasswordField(
                            value = newPasswordInput,
                            onValueChange = { newPasswordInput = it; clearError() },
                            label = "Sandi Baru",
                            testTag = "dapur_new_password_input",
                            isError = errorMessage != null,
                            supportingErrorText = errorMessage,
                            imeAction = ImeAction.Next
                        )
                        DapurPasswordField(
                            value = confirmPasswordInput,
                            onValueChange = { confirmPasswordInput = it; clearError() },
                            label = "Konfirmasi Sandi Baru",
                            testTag = "dapur_confirm_password_input",
                            onDone = { if (!isLockedOut) submitSetupPassword() }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Button(
                            onClick = { submitSetupPassword() },
                            enabled = !isLockedOut,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("dapur_set_password_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.LockOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                text = "Atur Sandi & Buka DapurSantri",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    DapurLockMode.CHANGE_PASSWORD -> {
                        DapurPasswordField(
                            value = currentPasswordInput,
                            onValueChange = { currentPasswordInput = it; clearError() },
                            label = "Sandi Saat Ini",
                            testTag = "dapur_current_password_input",
                            isError = errorMessage != null,
                            supportingErrorText = errorMessage,
                            imeAction = ImeAction.Next
                        )
                        DapurPasswordField(
                            value = newPasswordInput,
                            onValueChange = { newPasswordInput = it; clearError() },
                            label = "Sandi Baru",
                            testTag = "dapur_new_password_input",
                            imeAction = ImeAction.Next
                        )
                        DapurPasswordField(
                            value = confirmPasswordInput,
                            onValueChange = { confirmPasswordInput = it; clearError() },
                            label = "Konfirmasi Sandi Baru",
                            testTag = "dapur_confirm_password_input",
                            onDone = { if (!isLockedOut) submitChangePassword() }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Button(
                            onClick = { submitChangePassword() },
                            enabled = !isLockedOut,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("dapur_submit_change_password_button")
                        ) {
                            Text(
                                text = "Simpan Sandi Baru",
                                fontWeight = FontWeight.Bold
                            )
                        }
                        TextButton(
                            onClick = {
                                mode = DapurLockMode.UNLOCK
                                errorMessage = null
                            },
                            modifier = Modifier.testTag("dapur_change_password_back")
                        ) {
                            Text(text = "Kembali")
                        }
                    }
                }
            }
        }
    }
}
