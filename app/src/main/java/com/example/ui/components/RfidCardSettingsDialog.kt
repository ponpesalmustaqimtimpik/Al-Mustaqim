package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.Student
import com.example.data.model.StudentRfidCard
import com.example.data.repository.SimpRepository
import com.example.ui.theme.*

@Composable
fun RfidCardSettingsDialog(
    student: Student,
    rfidCard: StudentRfidCard,
    currentWalletBalance: Long,
    onDismiss: () -> Unit,
    onSaveSettings: (
        dailyLimit: Long,
        singleLimit: Long,
        allowCanteen: Boolean,
        allowCoop: Boolean,
        allowLaundry: Boolean,
        notifyGuardian: Boolean,
        minimumBalanceThreshold: Long,
        notifyOnLowBalance: Boolean
    ) -> Unit,
    onToggleBlock: (isBlocked: Boolean) -> Unit,
    onResetPin: (newPin: String) -> Unit
) {
    var dailyLimitState by remember { mutableFloatStateOf(rfidCard.dailySpendingLimit.toFloat()) }
    var singleLimitState by remember { mutableLongStateOf(rfidCard.singleTransactionLimit) }
    var allowCanteenState by remember { mutableStateOf(rfidCard.allowCanteen) }
    var allowCoopState by remember { mutableStateOf(rfidCard.allowCooperative) }
    var allowLaundryState by remember { mutableStateOf(rfidCard.allowLaundry) }
    var notifyGuardianState by remember { mutableStateOf(rfidCard.notifyGuardianOnEveryTransaction) }
    var thresholdState by remember { mutableFloatStateOf(rfidCard.minimumBalanceThreshold.toFloat()) }
    var notifyOnLowBalanceState by remember { mutableStateOf(rfidCard.notifyOnLowBalance) }

    var isCardBlockedState by remember { mutableStateOf(rfidCard.isBlocked) }
    var showResetPinDialog by remember { mutableStateOf(false) }

    val presetLimits = listOf(15_000L, 25_000L, 35_000L, 50_000L, 75_000L, 100_000L)
    val singleLimitPresets = listOf(10_000L, 20_000L, 35_000L, 50_000L)
    val thresholdPresets = listOf(10_000L, 15_000L, 25_000L, 50_000L)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f)
                .testTag("rfid_card_settings_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
            ) {
                // Top Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(if (isCardBlockedState) Color(0xFFFFEBEE) else EmeraldContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isCardBlockedState) Icons.Default.Lock else Icons.Default.Nfc,
                                contentDescription = null,
                                tint = if (isCardBlockedState) Color(0xFFC62828) else EmeraldPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Kartu Siswa RFID & Limit",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${student.fullName} (NIS: ${student.nis})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_rfid_dialog_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup")
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Scrollable Content
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Visual Digital Smart Card Graphic
                    VisualSmartCard(
                        student = student,
                        rfidCard = rfidCard,
                        isBlocked = isCardBlockedState,
                        currentDailyLimit = dailyLimitState.toLong(),
                        walletBalance = currentWalletBalance
                    )

                    // Daily Spending Limit Slider Card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.Speed,
                                        contentDescription = null,
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Limit Belanja Harian",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = EmeraldContainer
                                ) {
                                    Text(
                                        text = SimpRepository.formatRupiah(dailyLimitState.toLong()),
                                        color = EmeraldPrimary,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 14.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Maksimal belanja per hari.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            // Interactive Slider
                            Slider(
                                value = dailyLimitState,
                                onValueChange = { dailyLimitState = it },
                                valueRange = 5_000f..100_000f,
                                steps = 18, // Steps of 5.000 from 5k to 100k
                                colors = SliderDefaults.colors(
                                    thumbColor = EmeraldPrimary,
                                    activeTrackColor = EmeraldPrimary,
                                    inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("daily_limit_slider")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Rp 5.000", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("Rp 50.000", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("Rp 100.000", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Pilihan Cepat:",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))

                            // Quick preset chips
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(presetLimits) { preset ->
                                    val isSelected = dailyLimitState.toLong() == preset
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { dailyLimitState = preset.toFloat() },
                                        label = {
                                            Text(
                                                text = SimpRepository.formatRupiah(preset),
                                                fontSize = 11.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = EmeraldContainer,
                                            selectedLabelColor = EmeraldPrimary
                                        ),
                                        modifier = Modifier.testTag("preset_chip_${preset}")
                                    )
                                }
                            }
                        }
                    }

                    // Single Transaction Limit & Merchant Category Controls
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Limit Transaksi Sekali Belanja",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = "Maksimal per transaksi.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(singleLimitPresets) { pLimit ->
                                    val isSelected = singleLimitState == pLimit
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { singleLimitState = pLimit },
                                        label = { Text(SimpRepository.formatRupiah(pLimit), fontSize = 11.sp) }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Spacer(modifier = Modifier.height(12.dp))

                            Text(
                                text = "Izin Kategori Toko / Merchant",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            MerchantToggleRow(
                                title = "Kantin Pesantren",
                                subtitle = "Makanan & minuman harian santri",
                                icon = Icons.Default.Restaurant,
                                checked = allowCanteenState,
                                onCheckedChange = { allowCanteenState = it },
                                testTag = "canteen_switch"
                            )

                            MerchantToggleRow(
                                title = "Koperasi & Toko Sekolah",
                                subtitle = "Kitab, alat tulis, perlengkapan asrama",
                                icon = Icons.Default.Storefront,
                                checked = allowCoopState,
                                onCheckedChange = { allowCoopState = it },
                                testTag = "coop_switch"
                            )

                            MerchantToggleRow(
                                title = "Laundry Pesantren",
                                subtitle = "Layanan cuci pakaian santri",
                                icon = Icons.Default.LocalLaundryService,
                                checked = allowLaundryState,
                                onCheckedChange = { allowLaundryState = it },
                                testTag = "laundry_switch"
                            )

                            Spacer(modifier = Modifier.height(8.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Spacer(modifier = Modifier.height(8.dp))

                            // Notification to guardian
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.NotificationsActive,
                                        contentDescription = null,
                                        tint = DanaBlue,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text("Notifikasi Belanja ke HP", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                        Text("Kirim info transaksi real-time ke wali", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Switch(
                                    checked = notifyGuardianState,
                                    onCheckedChange = { notifyGuardianState = it }
                                )
                            }
                        }
                    }

                    // Low Balance Push Notification Threshold Card (User Request)
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = androidx.compose.foundation.BorderStroke(1.dp, DanaBlue.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AddAlert,
                                        contentDescription = null,
                                        tint = DanaBlue,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = "Peringatan Saldo Menipis",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            text = "Kirim notifikasi sistem Android ke HP wali",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Switch(
                                    checked = notifyOnLowBalanceState,
                                    onCheckedChange = { notifyOnLowBalanceState = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = DanaBlue
                                    ),
                                    modifier = Modifier.testTag("toggle_low_balance_switch")
                                )
                            }

                            if (notifyOnLowBalanceState) {
                                Spacer(modifier = Modifier.height(12.dp))
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Batas Saldo Minimum (Threshold):",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = DanaBlueContainer
                                    ) {
                                        Text(
                                            text = SimpRepository.formatRupiah(thresholdState.toLong()),
                                            color = DanaBlue,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 12.sp,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                Slider(
                                    value = thresholdState,
                                    onValueChange = { thresholdState = it },
                                    valueRange = 10_000f..50_000f,
                                    steps = 7, // 10k, 15k, 20k, 25k, 30k, 35k, 40k, 45k, 50k
                                    colors = SliderDefaults.colors(
                                        thumbColor = DanaBlue,
                                        activeTrackColor = DanaBlue,
                                        inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("low_balance_threshold_slider")
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Rp 10.000", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("Rp 25.000", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("Rp 50.000", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Pilihan Cepat Batas:",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(thresholdPresets) { pThresh ->
                                        val isSelected = thresholdState.toLong() == pThresh
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = { thresholdState = pThresh.toFloat() },
                                            label = {
                                                Text(
                                                    text = SimpRepository.formatRupiah(pThresh),
                                                    fontSize = 10.sp,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                                )
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = DanaBlueContainer,
                                                selectedLabelColor = DanaBlue
                                            )
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Notifikasi otomatis ke wali saat saldo di bawah batas.",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Security & Instant Blocking Card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isCardBlockedState) Color(0xFFFFEBEE) else MaterialTheme.colorScheme.surface
                        ),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (isCardBlockedState) Color(0xFFEF5350) else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Security,
                                        contentDescription = null,
                                        tint = if (isCardBlockedState) Color(0xFFC62828) else Color(0xFFE65100),
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = if (isCardBlockedState) "Kartu Sedang Diblokir" else "Blokir Instan Kartu",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = if (isCardBlockedState) Color(0xFFC62828) else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (isCardBlockedState) "Transaksi dinonaktifkan." else "Blokir jika kartu hilang.",
                                            fontSize = 11.sp,
                                            color = if (isCardBlockedState) Color(0xFFB71C1C) else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = isCardBlockedState,
                                    onCheckedChange = { checked ->
                                        isCardBlockedState = checked
                                        onToggleBlock(checked)
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = Color(0xFFD32F2F)
                                    ),
                                    modifier = Modifier.testTag("toggle_block_switch")
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Reset PIN button
                            OutlinedButton(
                                onClick = { showResetPinDialog = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("open_reset_pin_button"),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                )
                            ) {
                                Icon(Icons.Default.Pin, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Ubah / Reset PIN Kartu (4 Digit)", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Bottom Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cancel_rfid_settings_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Batal")
                    }

                    Button(
                        onClick = {
                            onSaveSettings(
                                dailyLimitState.toLong(),
                                singleLimitState,
                                allowCanteenState,
                                allowCoopState,
                                allowLaundryState,
                                notifyGuardianState,
                                thresholdState.toLong(),
                                notifyOnLowBalanceState
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.5f)
                            .testTag("save_rfid_limit_button")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Simpan Limit Baru", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // Modal Dialog to Reset PIN
    if (showResetPinDialog) {
        var pinInput by remember { mutableStateOf("") }
        var confirmPinInput by remember { mutableStateOf("") }
        var pinError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showResetPinDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.LockReset, contentDescription = null, tint = EmeraldPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Reset PIN Kartu RFID", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Masukkan 4 angka PIN baru untuk kartu santri ${student.fullName}.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { if (it.length <= 4) pinInput = it },
                        label = { Text("PIN Baru (4 Digit)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("new_pin_input")
                    )

                    OutlinedTextField(
                        value = confirmPinInput,
                        onValueChange = { if (it.length <= 4) confirmPinInput = it },
                        label = { Text("Konfirmasi PIN Baru") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("confirm_pin_input")
                    )

                    if (pinError != null) {
                        Text(text = pinError ?: "", color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (pinInput.length != 4) {
                            pinError = "PIN harus terdiri dari 4 digit angka."
                        } else if (pinInput != confirmPinInput) {
                            pinError = "Konfirmasi PIN tidak cocok."
                        } else {
                            onResetPin(pinInput)
                            showResetPinDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    modifier = Modifier.testTag("confirm_reset_pin_button")
                ) {
                    Text("Perbarui PIN")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetPinDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun VisualSmartCard(
    student: Student,
    rfidCard: StudentRfidCard,
    isBlocked: Boolean,
    currentDailyLimit: Long,
    walletBalance: Long
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp),
        shape = RoundedCornerShape(18.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    if (isBlocked) {
                        Brush.linearGradient(
                            listOf(Color(0xFF37474F), Color(0xFF263238), Color(0xFFB71C1C))
                        )
                    } else {
                        Brush.linearGradient(
                            listOf(Color(0xFF1E1B4B), EmeraldPrimary, Color(0xFF312E81))
                        )
                    }
                )
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Card Top: Institution + NFC Icon + Status Badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Mosque,
                            contentDescription = null,
                            tint = GoldAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(
                                text = "PESANTREN AL-MUSTAQIM",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = "SMART IDENTITY & POCKET RFID",
                                color = GoldAccent,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isBlocked) Color(0xFFD32F2F) else Color(0xFF06B6D4)
                    ) {
                        Text(
                            text = if (isBlocked) "TERBLOKIR" else "AKTIF",
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 9.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                // Middle: Golden Chip Graphic & Contactless Icon
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Golden EMV Chip Graphic
                    Box(
                        modifier = Modifier
                            .width(38.dp)
                            .height(28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFFFFD54F), Color(0xFFFFB300), Color(0xFFFFA000))
                                )
                            )
                            .border(1.dp, Color(0xFF8C6B00), RoundedCornerShape(6.dp))
                    ) {
                        // Internal chip line details
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(4.dp)
                                .border(0.5.dp, Color(0xFF6D4C00), RoundedCornerShape(3.dp))
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Contactless,
                            contentDescription = "RFID NFC",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "RFID UID: ${rfidCard.rfidUid}",
                            color = Color.White.copy(alpha = 0.75f),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp
                        )
                    }
                }

                // Bottom: Student Identity & Limit Bar
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                text = student.fullName.uppercase(),
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp,
                                letterSpacing = 0.5.sp
                            )
                            Text(
                                text = "NIS: ${student.nis} · ${student.className}",
                                color = Color.White.copy(alpha = 0.8f),
                                fontSize = 10.sp
                            )
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Saldo Uang Saku",
                                color = Color.White.copy(alpha = 0.75f),
                                fontSize = 9.sp
                            )
                            Text(
                                text = SimpRepository.formatRupiah(walletBalance),
                                color = GoldAccent,
                                fontWeight = FontWeight.Black,
                                fontSize = 14.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Progress bar for today's spending vs daily limit
                    val pct = if (currentDailyLimit > 0) {
                        (rfidCard.todaySpentAmount.toFloat() / currentDailyLimit.toFloat()).coerceIn(0f, 1f)
                    } else 0f

                    LinearProgressIndicator(
                        progress = { pct },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = if (pct >= 0.9f) Color(0xFFFF5252) else GoldAccent,
                        trackColor = Color.White.copy(alpha = 0.25f)
                    )

                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Terpakai: ${SimpRepository.formatRupiah(rfidCard.todaySpentAmount)} (${(pct * 100).toInt()}%)",
                            fontSize = 8.sp,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                        val remaining = (currentDailyLimit - rfidCard.todaySpentAmount).coerceAtLeast(0L)
                        Text(
                            text = "Sisa Kuota: ${SimpRepository.formatRupiah(remaining)}",
                            fontSize = 8.sp,
                            color = GoldAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MerchantToggleRow(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = EmeraldPrimary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(text = title, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                Text(text = subtitle, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
