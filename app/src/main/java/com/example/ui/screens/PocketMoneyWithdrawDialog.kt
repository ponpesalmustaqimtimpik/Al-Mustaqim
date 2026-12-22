package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.PocketMoneyControlPolicyConfig
import com.example.data.model.PocketMoneySpendingCategory
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.PocketMoneyWallet
import com.example.data.model.ScheduledDeductionScheme
import com.example.data.model.Student
import com.example.data.model.StudentRfidCard
import com.example.data.model.UserProfile
import com.example.data.model.computeThisWeekOutgoingSpending
import com.example.data.model.computeTodayFreeSpending
import com.example.data.model.evaluatePocketMoneySpendingGuardrail
import com.example.data.model.isKamisMalamJumatScheduleDay
import com.example.data.model.isMingguMalamSeninScheduleDay
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.example.data.repository.SimpRepository
import com.example.ui.components.CurrencyVisualTransformation
import com.example.ui.components.SpendingCategorySelectorRow
import com.example.ui.components.StudentGuardrailBanner
import com.example.ui.theme.DanaBlue
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.util.PdfReportGenerator

@Composable
internal fun WithdrawPocketMoneyDialog(
    currentUser: UserProfile,
    students: List<Student>,
    initialSelectedStudent: Student,
    studentWallets: Map<String, PocketMoneyWallet>,
    studentPendingDebtMap: Map<String, Long> = emptyMap(),
    transactions: List<PocketMoneyTransaction> = emptyList(),
    rfidCards: Map<String, StudentRfidCard> = emptyMap(),
    controlPolicy: PocketMoneyControlPolicyConfig = PocketMoneyControlPolicyConfig(),
    studentControlPolicies: Map<String, PocketMoneyControlPolicyConfig> = emptyMap(),
    onDismiss: () -> Unit,
    onSave: (String, Long, String, String) -> Unit,
    onExecuteScheduled: (String, ScheduledDeductionScheme, String, Boolean) -> Unit = { _, _, _, _ -> }
) {
    val context = LocalContext.current
    var selectedStudent by remember(initialSelectedStudent.id) { mutableStateOf(initialSelectedStudent) }
    var autoSendWhatsAppNotification by remember { mutableStateOf(true) }

    val isKamisMalamJumatToday = remember { isKamisMalamJumatScheduleDay() }
    val isMingguMalamSeninToday = remember { isMingguMalamSeninScheduleDay() }
    val defaultSchedulePreset = remember(isKamisMalamJumatToday, isMingguMalamSeninToday) {
        when {
            isMingguMalamSeninToday -> "MINGGU"
            isKamisMalamJumatToday -> "KAMIS"
            else -> "CUSTOM"
        }
    }

    var selectedPreset by remember { mutableStateOf(defaultSchedulePreset) }
    var selectedSpendingCategory by remember {
        mutableStateOf(
            if (defaultSchedulePreset == "KAMIS" || defaultSchedulePreset == "MINGGU") {
                PocketMoneySpendingCategory.POTONGAN_TERJADWAL
            } else {
                PocketMoneySpendingCategory.KONSUMSI_JAJAN
            }
        )
    }
    var hasUksApprovalNote by remember { mutableStateOf(false) }

    val effectiveControlPolicy = studentControlPolicies[selectedStudent.id] ?: controlPolicy

    val initialAmount = remember(selectedPreset, effectiveControlPolicy) {
        when (selectedPreset) {
            "MINGGU" -> effectiveControlPolicy.mondayDeductionAmount.toString()
            "KAMIS" -> effectiveControlPolicy.fridayDeductionAmount.toString()
            else -> "10000"
        }
    }
    var amountText by remember { mutableStateOf(initialAmount) }

    val withdrawMethods = listOf("Cash / Tunai", "Kartu RFID (Loket)", "Transfer / DANA")
    var selectedWithdrawMethod by remember { mutableStateOf("Cash / Tunai") }

    val categories = remember(selectedSpendingCategory, isKamisMalamJumatToday, isMingguMalamSeninToday) {
        buildList {
            addAll(selectedSpendingCategory.presetItems)
            if (selectedSpendingCategory == PocketMoneySpendingCategory.POTONGAN_TERJADWAL) {
                if (isMingguMalamSeninToday) add("Jatah Malam Senin")
                if (isKamisMalamJumatToday) add("Jatah Malam Jumat")
            }
        }.distinct()
    }

    val initialCategory = remember(selectedPreset) {
        when (selectedPreset) {
            "MINGGU" -> "Potongan Senin Rp 20.000"
            "KAMIS" -> "Potongan Jumat Rp 15.000"
            else -> PocketMoneySpendingCategory.KONSUMSI_JAJAN.presetItems.first()
        }
    }
    var selectedCategory by remember { mutableStateOf(initialCategory) }
    var customPurposeText by remember { mutableStateOf("") }
    val recordedBy = remember { currentUser.name }

    val availableBalance = studentWallets[selectedStudent.id]?.currentBalance ?: 0L
    val pendingDebt = studentPendingDebtMap[selectedStudent.id] ?: 0L
    val spentTodayFree = remember(selectedStudent.id, transactions) {
        computeTodayFreeSpending(selectedStudent.id, transactions)
    }
    val spentThisWeekOut = remember(selectedStudent.id, transactions) {
        computeThisWeekOutgoingSpending(selectedStudent.id, transactions)
    }
    val parsedNominal = amountText.filter { it.isDigit() }.take(9).toLongOrNull() ?: 0L
    val totalDeducted = parsedNominal
    val guardrailEval = remember(
        selectedStudent.id,
        availableBalance,
        pendingDebt,
        spentTodayFree,
        totalDeducted,
        selectedSpendingCategory,
        hasUksApprovalNote,
        effectiveControlPolicy,
        rfidCards[selectedStudent.id]?.dailySpendingLimit
    ) {
        evaluatePocketMoneySpendingGuardrail(
            currentBalance = availableBalance,
            pendingDebt = pendingDebt,
            spentTodayFree = spentTodayFree,
            requestedAmount = totalDeducted,
            category = selectedSpendingCategory,
            hasUksOrMusyrifApprovalNote = hasUksApprovalNote,
            config = effectiveControlPolicy,
            customCardDailyLimit = rfidCards[selectedStudent.id]?.dailySpendingLimit
        )
    }
    val isScheduledCategory = selectedSpendingCategory == PocketMoneySpendingCategory.POTONGAN_TERJADWAL
    val exceedsBalance = totalDeducted > availableBalance && !isScheduledCategory
    val isValidWithdrawal = parsedNominal > 0L && guardrailEval.isAllowed &&
        (!exceedsBalance || selectedSpendingCategory == PocketMoneySpendingCategory.KESEHATAN_KEBERSIHAN)

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(2.dp),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(StatusErrorContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Payments, contentDescription = null, tint = StatusError, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("Ambil Uang Saku Santri", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                            Text("Saldo otomatis terpotong", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup", modifier = Modifier.size(20.dp))
                    }
                }

                WithdrawStudentSelectorHeaderCard(
                    selectedStudent = selectedStudent,
                    availableBalance = availableBalance,
                    pendingDebt = pendingDebt,
                    students = students,
                    studentWallets = studentWallets,
                    onSelectStudent = { selectedStudent = it }
                )

                var isWithdrawMethodDropdownOpen by remember { mutableStateOf(false) }
                Box(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        onClick = { isWithdrawMethodDropdownOpen = true },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("withdraw_method_dropdown_trigger")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    imageVector = when {
                                        selectedWithdrawMethod.contains("Cash") -> Icons.Default.Payments
                                        selectedWithdrawMethod.contains("RFID") -> Icons.Default.CreditCard
                                        else -> Icons.Default.AccountBalanceWallet
                                    },
                                    contentDescription = null,
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Metode: $selectedWithdrawMethod",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = if (isWithdrawMethodDropdownOpen) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                                contentDescription = "Pilih Metode Pengambilan",
                                tint = EmeraldPrimary
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = isWithdrawMethodDropdownOpen,
                        onDismissRequest = { isWithdrawMethodDropdownOpen = false }
                    ) {
                        withdrawMethods.forEach { method ->
                            val isSelected = selectedWithdrawMethod == method
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = method,
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = when {
                                            method.contains("Cash") -> Icons.Default.Payments
                                            method.contains("RFID") -> Icons.Default.CreditCard
                                            else -> Icons.Default.AccountBalanceWallet
                                        },
                                        contentDescription = null,
                                        tint = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                trailingIcon = {
                                    if (isSelected) Icon(Icons.Default.Check, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                                },
                                onClick = {
                                    selectedWithdrawMethod = method
                                    isWithdrawMethodDropdownOpen = false
                                },
                                modifier = Modifier.testTag("withdraw_method_${method.lowercase().replace(" ", "_")}")
                            )
                        }
                    }
                }

                SpendingCategorySelectorRow(
                    selectedCategory = selectedSpendingCategory,
                    onSelectCategory = { cat ->
                        selectedSpendingCategory = cat
                        hasUksApprovalNote = false
                        val firstPreset = cat.presetItems.firstOrNull().orEmpty()
                        selectedCategory = firstPreset
                        customPurposeText = firstPreset
                        if (cat == PocketMoneySpendingCategory.POTONGAN_TERJADWAL) {
                            amountText = effectiveControlPolicy.weeklyDeductionAmount.toString()
                        }
                    }
                )
                StudentGuardrailBanner(
                    evaluation = guardrailEval,
                    selectedCategory = selectedSpendingCategory,
                    hasUksApprovalNote = hasUksApprovalNote,
                    onToggleUksApprovalNote = { hasUksApprovalNote = it },
                    policyConfig = effectiveControlPolicy,
                    spentThisWeekOut = spentThisWeekOut
                )

                val quickAmounts = remember { listOf(10_000L, 15_000L, 20_000L, 22_000L, 25_000L, 50_000L, 100_000L) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    var isWithdrawAmountDropdownOpen by remember { mutableStateOf(false) }
                    Box(modifier = Modifier.weight(0.95f)) {
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it.filter { c -> c.isDigit() }.trimStart('0').take(9) },
                            label = { Text("Nominal (Rp)", fontSize = 11.sp) },
                            isError = (exceedsBalance && selectedSpendingCategory != PocketMoneySpendingCategory.KESEHATAN_KEBERSIHAN) || parsedNominal <= 0L,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            visualTransformation = CurrencyVisualTransformation(),
                            trailingIcon = {
                                IconButton(
                                    onClick = { isWithdrawAmountDropdownOpen = !isWithdrawAmountDropdownOpen },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("withdraw_amount_dropdown_trigger")
                                ) {
                                    Icon(
                                        imageVector = if (isWithdrawAmountDropdownOpen) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                                        contentDescription = "Pilih Nominal Cepat",
                                        tint = EmeraldPrimary
                                    )
                                }
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("withdraw_amount_input"),
                            shape = RoundedCornerShape(12.dp)
                        )
                        DropdownMenu(
                            expanded = isWithdrawAmountDropdownOpen,
                            onDismissRequest = { isWithdrawAmountDropdownOpen = false }
                        ) {
                            if (isKamisMalamJumatToday) {
                                val jumatAmt = effectiveControlPolicy.fridayDeductionAmount
                                DropdownMenuItem(
                                    text = {
                                        Text("🌙 Malam Jumat (${SimpRepository.formatRupiah(jumatAmt)})", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                                    },
                                    onClick = {
                                        selectedPreset = "KAMIS"
                                        selectedSpendingCategory = PocketMoneySpendingCategory.POTONGAN_TERJADWAL
                                        amountText = jumatAmt.toString()
                                        selectedCategory = "Potongan Jumat Rp 15.000"
                                        customPurposeText = "Potongan Jumat Rp 15.000"
                                        isWithdrawAmountDropdownOpen = false
                                    }
                                )
                            }
                            if (isMingguMalamSeninToday) {
                                val seninAmt = effectiveControlPolicy.mondayDeductionAmount
                                DropdownMenuItem(
                                    text = {
                                        Text("⭐ Malam Senin (${SimpRepository.formatRupiah(seninAmt)})", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = DanaBlue)
                                    },
                                    onClick = {
                                        selectedPreset = "MINGGU"
                                        selectedSpendingCategory = PocketMoneySpendingCategory.POTONGAN_TERJADWAL
                                        amountText = seninAmt.toString()
                                        selectedCategory = "Potongan Senin Rp 20.000"
                                        customPurposeText = "Potongan Senin Rp 20.000"
                                        isWithdrawAmountDropdownOpen = false
                                    }
                                )
                            }
                            if (isKamisMalamJumatToday || isMingguMalamSeninToday) {
                                HorizontalDivider()
                            }
                            quickAmounts.forEach { amt ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = SimpRepository.formatRupiah(amt),
                                            fontSize = 12.sp,
                                            fontWeight = if (parsedNominal == amt) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    trailingIcon = {
                                        if (parsedNominal == amt) Icon(Icons.Default.Check, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                                    },
                                    onClick = {
                                        selectedPreset = "CUSTOM"
                                        amountText = amt.toString()
                                        isWithdrawAmountDropdownOpen = false
                                    }
                                )
                            }
                        }
                    }

                    var isWithdrawCategoryDropdownOpen by remember { mutableStateOf(false) }
                    Box(modifier = Modifier.weight(1.25f)) {
                        OutlinedTextField(
                            value = if (customPurposeText.isNotBlank()) customPurposeText else selectedCategory,
                            onValueChange = {
                                customPurposeText = it
                                selectedCategory = it
                            },
                            label = { Text("Keperluan a.n ${selectedStudent.fullName}", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            placeholder = { Text("Pilih Keperluan", fontSize = 10.sp) },
                            trailingIcon = {
                                IconButton(onClick = { isWithdrawCategoryDropdownOpen = !isWithdrawCategoryDropdownOpen }) {
                                    Icon(
                                        imageVector = if (isWithdrawCategoryDropdownOpen) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                                        contentDescription = "Pilih Keperluan Drop Down",
                                        tint = EmeraldPrimary
                                    )
                                }
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("withdraw_custom_purpose_input"),
                            shape = RoundedCornerShape(12.dp)
                        )

                        DropdownMenu(
                            expanded = isWithdrawCategoryDropdownOpen,
                            onDismissRequest = { isWithdrawCategoryDropdownOpen = false }
                        ) {
                            categories.forEach { cat ->
                                val catWithName = "$cat a.n ${selectedStudent.fullName}"
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(catWithName, fontSize = 11.sp)
                                            when (cat) {
                                                "Potongan Mingguan Rp 2.000" -> Text("Rp 2.000", fontSize = 10.sp, color = GoldAccent, fontWeight = FontWeight.Bold)
                                                "Potongan Senin Rp 20.000", "Jatah Malam Senin" -> Text("Rp 20.000", fontSize = 10.sp, color = DanaBlue, fontWeight = FontWeight.Bold)
                                                "Potongan Jumat Rp 15.000", "Jatah Malam Jumat" -> Text("Rp 15.000", fontSize = 10.sp, color = EmeraldPrimary, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    },
                                    onClick = {
                                        selectedCategory = catWithName
                                        customPurposeText = catWithName
                                        when (cat) {
                                            "Potongan Mingguan Rp 2.000" -> amountText = effectiveControlPolicy.weeklyDeductionAmount.toString()
                                            "Potongan Senin Rp 20.000", "Jatah Malam Senin" -> amountText = effectiveControlPolicy.mondayDeductionAmount.toString()
                                            "Potongan Jumat Rp 15.000", "Jatah Malam Jumat" -> amountText = effectiveControlPolicy.fridayDeductionAmount.toString()
                                        }
                                        isWithdrawCategoryDropdownOpen = false
                                    }
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, if (exceedsBalance) StatusError else EmeraldPrimary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Saldo Awal ${selectedStudent.nickName.ifBlank { selectedStudent.fullName }}:", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(SimpRepository.formatRupiah(availableBalance), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Uang Saku ($selectedWithdrawMethod):", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(SimpRepository.formatRupiah(parsedNominal), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Total Dipotong dari Saldo:", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text(SimpRepository.formatRupiah(totalDeducted), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = StatusError)
                        }
                        if (exceedsBalance && selectedSpendingCategory == PocketMoneySpendingCategory.KESEHATAN_KEBERSIHAN) {
                            val projectedDebt = (totalDeducted - availableBalance.coerceAtLeast(0L)).coerceAtLeast(0L)
                            Text(
                                text = "Darurat Kesehatan: kekurangan ${SimpRepository.formatRupiah(projectedDebt)} tercatat sebagai hutang santri",
                                color = StatusError,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        } else if (exceedsBalance) {
                            Text("Saldo kurang (${SimpRepository.formatRupiah(availableBalance)})", color = StatusError, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        } else if (parsedNominal > 0L) {
                            Text(
                                text = "Sisa Saldo: ${SimpRepository.formatRupiah((availableBalance - totalDeducted).coerceAtLeast(0L))}",
                                fontSize = 12.sp,
                                color = EmeraldPrimary,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = EmeraldContainer.copy(alpha = 0.35f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { autoSendWhatsAppNotification = !autoSendWhatsAppNotification }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Share, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text("Kirim Pesan ke Wali", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                                Text("Otomatis buka WA wali: ${selectedStudent.guardianPhone.ifBlank { "Nomor belum diisi" }}", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Checkbox(
                            checked = autoSendWhatsAppNotification,
                            onCheckedChange = { autoSendWhatsAppNotification = it },
                            modifier = Modifier.testTag("auto_send_whatsapp_checkbox")
                        )
                    }
                }

                Button(
                    onClick = {
                        if (isValidWithdrawal) {
                            val rawPurpose = customPurposeText.trim().ifBlank { selectedCategory }
                            val matchedScheme = if (selectedSpendingCategory == PocketMoneySpendingCategory.POTONGAN_TERJADWAL) {
                                when {
                                    rawPurpose.contains("Mingguan", ignoreCase = true) || parsedNominal == effectiveControlPolicy.weeklyDeductionAmount ->
                                        ScheduledDeductionScheme.MINGGUAN_2RB
                                    rawPurpose.contains("Senin", ignoreCase = true) || parsedNominal == effectiveControlPolicy.mondayDeductionAmount ->
                                        ScheduledDeductionScheme.SENIN_20RB
                                    rawPurpose.contains("Jumat", ignoreCase = true) || parsedNominal == effectiveControlPolicy.fridayDeductionAmount ->
                                        ScheduledDeductionScheme.JUMAT_15RB
                                    else -> null
                                }
                            } else null

                            if (matchedScheme != null) {
                                onExecuteScheduled(selectedStudent.id, matchedScheme, recordedBy, autoSendWhatsAppNotification)
                            } else {
                                val uksTag = if (selectedSpendingCategory == PocketMoneySpendingCategory.KESEHATAN_KEBERSIHAN && hasUksApprovalNote) {
                                    " (Catatan UKS/Musyrif)"
                                } else ""
                                val methodSuffix = if (selectedWithdrawMethod != "Cash / Tunai") " • $selectedWithdrawMethod" else ""
                                val finalPurpose = if (rawPurpose.startsWith("[")) {
                                    "$rawPurpose$uksTag$methodSuffix"
                                } else {
                                    "[${selectedSpendingCategory.shortLabel}] $rawPurpose$uksTag$methodSuffix"
                                }
                                onSave(selectedStudent.id, totalDeducted, finalPurpose, recordedBy)
                                if (autoSendWhatsAppNotification) {
                                    PdfReportGenerator.sendPocketMoneyWithdrawalWhatsApp(
                                        context = context,
                                        student = selectedStudent,
                                        amount = parsedNominal,
                                        remainingBalance = (availableBalance - totalDeducted).coerceAtLeast(0L),
                                        purpose = finalPurpose
                                    )
                                }
                            }
                        }
                    },
                    enabled = isValidWithdrawal,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("confirm_withdraw_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when {
                            !guardrailEval.isAllowed -> "Terkunci oleh Guardrail"
                            isValidWithdrawal -> "Ambil ${selectedSpendingCategory.shortLabel} ${SimpRepository.formatRupiah(parsedNominal)}"
                            else -> "Masukkan Nominal Valid"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun WithdrawStudentSelectorHeaderCard(
    selectedStudent: Student,
    availableBalance: Long,
    pendingDebt: Long = 0L,
    students: List<Student>,
    studentWallets: Map<String, PocketMoneyWallet>,
    onSelectStudent: (Student) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = EmeraldContainer.copy(alpha = 0.35f),
        border = androidx.compose.foundation.BorderStroke(1.2.dp, EmeraldPrimary.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(selectedStudent.fullName, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("NIS: ${selectedStudent.nis} • Kelas: ${selectedStudent.className}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("SALDO UANG SAKU", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                    Text(
                        text = SimpRepository.formatRupiah(availableBalance),
                        fontWeight = FontWeight.Black,
                        fontSize = 17.sp,
                        color = if (availableBalance > 0L) EmeraldPrimary else StatusError
                    )
                    if (pendingDebt > 0L) {
                        Text(
                            text = "Hutang: -${SimpRepository.formatRupiah(pendingDebt)}",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = StatusError
                        )
                    }
                }
            }

            if (students.size > 1) {
                var isDropdownOpen by remember { mutableStateOf(false) }
                Spacer(modifier = Modifier.height(6.dp))
                Box(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        onClick = { isDropdownOpen = true },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("withdraw_student_dropdown_trigger")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.Person, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Pilih Santri: ${selectedStudent.fullName} (${selectedStudent.className})",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = if (isDropdownOpen) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                                contentDescription = "Pilih Santri Drop Down",
                                tint = EmeraldPrimary
                            )
                        }
                    }

                    DropdownMenu(expanded = isDropdownOpen, onDismissRequest = { isDropdownOpen = false }) {
                        students.forEach { st ->
                            val stBal = studentWallets[st.id]?.currentBalance ?: 0L
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("${st.fullName} (${st.className})", fontSize = 11.sp)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(SimpRepository.formatRupiah(stBal), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                                    }
                                },
                                onClick = {
                                    onSelectStudent(st)
                                    isDropdownOpen = false
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
