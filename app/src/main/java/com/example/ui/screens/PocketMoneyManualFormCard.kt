package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Gender
import com.example.data.model.PocketMoneyControlPolicyConfig
import com.example.data.model.PocketMoneySpendingCategory
import com.example.data.model.PocketMoneyType
import com.example.data.model.SpendingGuardrailEvaluation
import com.example.data.model.Student
import com.example.data.repository.SimpRepository
import com.example.ui.components.CurrencyVisualTransformation
import com.example.ui.components.SpendingCategorySelectorRow
import com.example.ui.components.StudentGuardrailBanner
import com.example.ui.theme.DanaBlue
import com.example.ui.theme.DanaBlueContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GenZPink
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.StatusDeductedGreen
import com.example.ui.theme.StatusDeductedGreenContainer
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.StatusWarning
import com.example.util.DanaIndonesiaIntegrationHelper

@Composable
internal fun PocketMoneyManualFormCard(
    targetSt: Student?,
    targetStBalance: Long,
    targetStDebt: Long,
    isRestrictedRole: Boolean,
    canDepositPocketMoney: Boolean,
    canWithdrawPocketMoney: Boolean,
    isManualInputMode: Boolean,
    manualDepositChannel: String,
    manualPayerText: String = "",
    manualAmountText: String,
    manualNoteText: String,
    manualAutoSendWa: Boolean,
    selectedManualSpendingCategory: PocketMoneySpendingCategory,
    manualHasUksApprovalNote: Boolean,
    controlPolicy: PocketMoneyControlPolicyConfig,
    manualGuardrailEval: SpendingGuardrailEvaluation,
    targetStSpentThisWeekOut: Long = 0L,
    parsedManualAmt: Long,
    isManualOutExceeding: Boolean,
    isManualValid: Boolean,
    activeNominalPresets: List<Long>,
    pocketMoneyPurposePresets: List<String>,
    isManualStudentDropdownOpen: Boolean,
    onManualTransactionTypeChange: (PocketMoneyType) -> Unit,
    onManualDepositChannelChange: (String) -> Unit,
    onManualPayerChange: (String) -> Unit = {},
    onManualAmountChange: (String) -> Unit,
    onManualNoteChange: (String) -> Unit,
    onManualAutoSendWaToggle: () -> Unit,
    onSelectSpendingCategory: (PocketMoneySpendingCategory) -> Unit,
    onToggleUksApprovalNote: (Boolean) -> Unit,
    onOpenStudentPicker: () -> Unit,
    onSubmitClick: () -> Unit
) {
    val context = LocalContext.current
    var isManualAmountDropdownOpen by remember { mutableStateOf(false) }
    var isManualPurposeDropdownOpen by remember { mutableStateOf(false) }
    var isChannelDropdownOpen by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pocket_money_input_panel")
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
                Row(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canDepositPocketMoney) {
                        Surface(
                            onClick = {
                                if (!isManualInputMode) {
                                    onManualTransactionTypeChange(PocketMoneyType.IN)
                                    val currentAmt = manualAmountText.filter { it.isDigit() }.toLongOrNull() ?: 0L
                                    if (currentAmt in 1L..49_999L) onManualAmountChange("50000")
                                }
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = if (isManualInputMode) EmeraldPrimary else Color.Transparent,
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("manual_mode_in_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ArrowDownward,
                                    contentDescription = null,
                                    tint = if (isManualInputMode) Color.White else EmeraldPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (canWithdrawPocketMoney) "Masuk" else "Setor Uang Saku (+)",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isManualInputMode) Color.White else EmeraldPrimary
                                )
                            }
                        }
                    }

                    if (canWithdrawPocketMoney) {
                        Surface(
                            onClick = {
                                if (isManualInputMode) {
                                    onManualTransactionTypeChange(PocketMoneyType.OUT)
                                    val currentAmt = manualAmountText.filter { it.isDigit() }.toLongOrNull() ?: 0L
                                    if (currentAmt > 100_000L) onManualAmountChange("20000")
                                }
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = if (!isManualInputMode) StatusError else Color.Transparent,
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("manual_mode_out_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ArrowUpward,
                                    contentDescription = null,
                                    tint = if (!isManualInputMode) Color.White else StatusError,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (canDepositPocketMoney) "Keluar (-)" else "Bagikan / Keluar (-)",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (!isManualInputMode) Color.White else StatusError
                                )
                            }
                        }
                    }
                }

                Surface(
                    onClick = onManualAutoSendWaToggle,
                    shape = RoundedCornerShape(8.dp),
                    color = if (manualAutoSendWa) StatusDeductedGreenContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (manualAutoSendWa) StatusDeductedGreen else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .testTag("manual_wa_wali_toggle")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                        Icon(
                            imageVector = if (manualAutoSendWa) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                            contentDescription = "Kirim notifikasi WA ke Wali",
                            tint = if (manualAutoSendWa) StatusDeductedGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "WA Wali",
                            fontSize = 10.5.sp,
                            fontWeight = if (manualAutoSendWa) FontWeight.Bold else FontWeight.Medium,
                            color = if (manualAutoSendWa) StatusDeductedGreen else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (isManualInputMode && isRestrictedRole) {
                val isCashChannel = manualDepositChannel == "Tunai (Langsung)"
                val isDanaChannel = manualDepositChannel == "Aplikasi DANA Indonesia"
                val channelOptions = listOf(
                    "Tunai (Langsung)" to "Tunai (Loket Bendahara)",
                    "Aplikasi DANA Indonesia" to "Aplikasi DANA (085700220282 a/n widodo)",
                    "Transfer Bank BRI" to "Transfer Bank BRI (6042-01-032699-53-0)"
                )
                val channelAccent = when {
                    isCashChannel -> GoldAccent
                    isDanaChannel -> DanaBlue
                    else -> EmeraldPrimary
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        Surface(
                            onClick = { isChannelDropdownOpen = true },
                            shape = RoundedCornerShape(10.dp),
                            color = when {
                                isCashChannel -> GoldContainer.copy(alpha = 0.25f)
                                isDanaChannel -> DanaBlueContainer.copy(alpha = 0.35f)
                                else -> EmeraldContainer.copy(alpha = 0.35f)
                            },
                            border = androidx.compose.foundation.BorderStroke(1.dp, channelAccent.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("manual_channel_dropdown_trigger")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Metode Setoran", fontSize = 9.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = channelOptions.find { it.first == manualDepositChannel }?.second ?: manualDepositChannel,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = channelAccent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = if (isChannelDropdownOpen) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                                    contentDescription = "Pilih Metode Setoran",
                                    tint = channelAccent
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = isChannelDropdownOpen,
                            onDismissRequest = { isChannelDropdownOpen = false }
                        ) {
                            channelOptions.forEach { (value, label) ->
                                DropdownMenuItem(
                                    text = { Text(label, fontSize = 11.5.sp, fontWeight = if (value == manualDepositChannel) FontWeight.Bold else FontWeight.Normal) },
                                    trailingIcon = if (value == manualDepositChannel) {
                                        { Icon(Icons.Default.Check, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    onClick = {
                                        onManualDepositChannelChange(value)
                                        isChannelDropdownOpen = false
                                    }
                                )
                            }
                        }
                    }

                    if (isDanaChannel && targetSt != null) {
                        Button(
                            onClick = {
                                DanaIndonesiaIntegrationHelper.openDanaIndonesiaAppForPayment(
                                    context = context,
                                    amount = parsedManualAmt.coerceAtLeast(20_000L),
                                    purpose = "Setoran Uang Saku Santri",
                                    studentName = targetSt.fullName,
                                    studentNis = targetSt.nis
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = DanaBlue),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("manual_open_dana_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Buka DANA", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onOpenStudentPicker,
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (targetSt != null) EmeraldPrimary.copy(alpha = 0.65f) else StatusWarning.copy(alpha = 0.7f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 6.dp)
                        .height(56.dp)
                        .testTag("manual_student_dropdown_trigger")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = "Santri terpilih",
                                tint = if (targetSt?.gender == Gender.PUTRI) GenZPink else EmeraldPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = targetSt?.fullName ?: "Pilih Santri...",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when {
                                        targetSt == null -> "Ketuk untuk cari santri"
                                        targetStDebt > 0L -> "Saldo: ${SimpRepository.formatRupiah(targetStBalance)} • ⚠️ ${SimpRepository.formatRupiah(targetStDebt)}"
                                        else -> "Saldo: ${SimpRepository.formatRupiah(targetStBalance)}"
                                    },
                                    fontSize = 9.sp,
                                    color = when {
                                        targetSt != null && targetStDebt > 0L -> StatusError
                                        targetSt != null && targetStBalance > 0L -> EmeraldPrimary
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Icon(
                            imageVector = if (isManualStudentDropdownOpen) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                            contentDescription = "Pilih Santri",
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    OutlinedTextField(
                        value = manualAmountText,
                        onValueChange = { raw -> onManualAmountChange(raw.filter { ch -> ch.isDigit() }.trimStart('0').take(9)) },
                        label = { Text("Nominal (Rp)", fontSize = 11.sp) },
                        placeholder = { Text("Ketik / pilih", fontSize = 11.sp) },
                        textStyle = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        visualTransformation = CurrencyVisualTransformation(),
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (manualAmountText.isNotEmpty()) {
                                    IconButton(onClick = { onManualAmountChange("") }, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.Default.Close, contentDescription = "Hapus nominal", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                                    }
                                }
                                IconButton(
                                    onClick = { isManualAmountDropdownOpen = !isManualAmountDropdownOpen },
                                    modifier = Modifier.testTag("manual_amount_dropdown_trigger")
                                ) {
                                    Icon(
                                        imageVector = if (isManualAmountDropdownOpen) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                                        contentDescription = "Pilih nominal cepat",
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        isError = isManualOutExceeding,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manual_pocket_money_amount_input")
                    )

                    DropdownMenu(
                        expanded = isManualAmountDropdownOpen,
                        onDismissRequest = { isManualAmountDropdownOpen = false },
                        modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                    ) {
                        val nominalColor = if (isManualInputMode) EmeraldPrimary else StatusError
                        if (!isManualInputMode && targetSt != null && targetStBalance > 0L) {
                            DropdownMenuItem(
                                text = { Text("Pas Saldo (${SimpRepository.formatRupiah(targetStBalance)})", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = GoldAccent) },
                                leadingIcon = { Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(16.dp)) },
                                onClick = {
                                    onManualAmountChange(targetStBalance.toString())
                                    isManualAmountDropdownOpen = false
                                },
                                modifier = Modifier.testTag("quick_chip_exact_balance")
                            )
                            HorizontalDivider()
                        }
                        activeNominalPresets.forEach { amt ->
                            val isCurrentAmt = parsedManualAmt == amt
                            DropdownMenuItem(
                                text = { Text(SimpRepository.formatRupiah(amt), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = nominalColor) },
                                onClick = {
                                    onManualAmountChange(amt.toString())
                                    isManualAmountDropdownOpen = false
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isCurrentAmt) Icons.Default.CheckCircle else if (isManualInputMode) Icons.Default.Payments else Icons.Default.RemoveCircleOutline,
                                        contentDescription = null,
                                        tint = nominalColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("quick_nominal_chip_$amt")
                            )
                        }
                    }
                }
            }

            if (isManualInputMode && !isRestrictedRole) {
                OutlinedTextField(
                    value = manualPayerText,
                    onValueChange = onManualPayerChange,
                    label = { Text("Dari Siapa (Wali Santri / Penyetor)", fontSize = 11.sp) },
                    placeholder = {
                        Text(
                            text = targetSt?.guardianName?.takeIf { it.isNotBlank() }?.let { "Mis. $it (Wali Santri)" } ?: "Nama wali santri / penyetor...",
                            fontSize = 11.sp
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = "Penyetor dari Wali Santri",
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    trailingIcon = {
                        if (manualPayerText.isNotEmpty()) {
                            IconButton(onClick = { onManualPayerChange("") }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Hapus nama penyetor", modifier = Modifier.size(14.dp))
                            }
                        }
                    },
                    textStyle = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_pocket_money_payer_input")
                )
            }

            if (!isManualInputMode) {
                SpendingCategorySelectorRow(
                    selectedCategory = selectedManualSpendingCategory,
                    onSelectCategory = onSelectSpendingCategory
                )
                if (targetSt != null) {
                    StudentGuardrailBanner(
                        evaluation = manualGuardrailEval,
                        selectedCategory = selectedManualSpendingCategory,
                        hasUksApprovalNote = manualHasUksApprovalNote,
                        onToggleUksApprovalNote = onToggleUksApprovalNote,
                        policyConfig = controlPolicy,
                        spentThisWeekOut = targetStSpentThisWeekOut
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1.3f)) {
                    OutlinedTextField(
                        value = manualNoteText,
                        onValueChange = onManualNoteChange,
                        label = {
                            Text(
                                text = if (targetSt != null) "Keperluan a.n ${targetSt.nickName.ifBlank { targetSt.fullName.substringBefore(" ") }}" else "Keperluan Santri",
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        placeholder = {
                            Text(
                                text = if (isManualInputMode && !isRestrictedRole) "Keperluan (Uang Saku, Pondok, dll)..."
                                else if (isManualInputMode) "Catatan / pengirim..."
                                else "Pilih atau ketik keperluan...",
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        textStyle = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                        trailingIcon = {
                            IconButton(
                                onClick = { isManualPurposeDropdownOpen = !isManualPurposeDropdownOpen },
                                modifier = Modifier.testTag("manual_purpose_dropdown_trigger")
                            ) {
                                Icon(
                                    imageVector = if (isManualPurposeDropdownOpen) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                                    contentDescription = "Pilih Keperluan",
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manual_pocket_money_note_input")
                    )

                    DropdownMenu(
                        expanded = isManualPurposeDropdownOpen,
                        onDismissRequest = { isManualPurposeDropdownOpen = false },
                        modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                    ) {
                        pocketMoneyPurposePresets.forEach { preset ->
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(preset, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                        when (preset) {
                                            "Potongan Mingguan Rp 2.000" -> Text("Rp 2.000", fontSize = 10.sp, color = GoldAccent, fontWeight = FontWeight.Bold)
                                            "Potongan Senin Rp 20.000", "Jatah Malam Senin" -> Text("Rp 20.000", fontSize = 10.sp, color = DanaBlue, fontWeight = FontWeight.Bold)
                                            "Potongan Jumat Rp 15.000", "Jatah Malam Jumat" -> Text("Rp 15.000", fontSize = 10.sp, color = EmeraldPrimary, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                },
                                onClick = {
                                    onManualNoteChange(preset)
                                    when (preset) {
                                        "Potongan Mingguan Rp 2.000" -> onManualAmountChange(controlPolicy.weeklyDeductionAmount.toString())
                                        "Potongan Senin Rp 20.000", "Jatah Malam Senin" -> onManualAmountChange(controlPolicy.mondayDeductionAmount.toString())
                                        "Potongan Jumat Rp 15.000", "Jatah Malam Jumat" -> onManualAmountChange(controlPolicy.fridayDeductionAmount.toString())
                                    }
                                    isManualPurposeDropdownOpen = false
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = when (preset) {
                                            "Uang Saku" -> Icons.Default.Savings
                                            "Uang Sekolah", "SPP Sekolah", "Perlengkapan Sekolah" -> Icons.Default.School
                                            "Uang Pondok" -> Icons.Default.AccountBalance
                                            "Jatah Malam Senin" -> Icons.Default.Nightlight
                                            "Jatah Malam Jumat" -> Icons.Default.Brightness2
                                            "Potong Rambut", "Potong" -> Icons.Default.ContentCut
                                            "Personal Care" -> Icons.Default.CleanHands
                                            "Laundry / Cuci" -> Icons.Default.LocalLaundryService
                                            "Beli Kitab / ATK" -> Icons.AutoMirrored.Filled.MenuBook
                                            "Obat / Kesehatan" -> Icons.Default.MedicalServices
                                            "Jajan / Kebutuhan Harian" -> Icons.Default.ShoppingBag
                                            else -> Icons.Default.Payments
                                        },
                                        contentDescription = null,
                                        tint = if (preset == "Uang Pondok") GoldAccent else EmeraldPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                    }
                }

                Button(
                    onClick = onSubmitClick,
                    enabled = isManualValid,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isManualInputMode) EmeraldPrimary else StatusError,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(0.85f)
                        .padding(top = 6.dp)
                        .height(56.dp)
                        .testTag("submit_manual_pocket_money_button")
                ) {
                    Icon(if (isManualInputMode) Icons.Default.AddCircle else Icons.Default.RemoveCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Simpan", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }

            if (targetSt != null && parsedManualAmt > 0L && isManualValid) {
                val shortfallAmt = (parsedManualAmt - targetStBalance.coerceAtLeast(0L)).coerceAtLeast(0L)
                val debtRepaidOnDeposit = if (isManualInputMode) minOf(targetStDebt, parsedManualAmt) else 0L
                val afterBal = if (isManualInputMode) {
                    targetStBalance + (parsedManualAmt - debtRepaidOnDeposit).coerceAtLeast(0L)
                } else {
                    (targetStBalance - parsedManualAmt).coerceAtLeast(0L)
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isManualOutExceeding) StatusErrorContainer else EmeraldContainer.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when {
                                isManualOutExceeding -> "⚠️ Melebihi saldo • Hutang: ${SimpRepository.formatRupiah(shortfallAmt)}"
                                isManualInputMode && debtRepaidOnDeposit > 0L -> "Lunasi hutang: ${SimpRepository.formatRupiah(debtRepaidOnDeposit)}"
                                isManualInputMode -> "+${SimpRepository.formatRupiah(parsedManualAmt)} • ${targetSt.nickName.ifBlank { targetSt.fullName.substringBefore(" ") }}"
                                else -> "-${SimpRepository.formatRupiah(parsedManualAmt)} • ${targetSt.nickName.ifBlank { targetSt.fullName.substringBefore(" ") }}"
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isManualOutExceeding) StatusError else EmeraldPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (isManualOutExceeding) "Saldo: ${SimpRepository.formatRupiah(targetStBalance)}" else "Akhir: ${SimpRepository.formatRupiah(afterBal)}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isManualOutExceeding) StatusError else EmeraldPrimary
                        )
                    }
                }
            }
        }
    }
}
