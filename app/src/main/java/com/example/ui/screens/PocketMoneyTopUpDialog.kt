package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.PaymentProofSubmission
import com.example.data.model.PocketMoneyWallet
import com.example.data.model.Student
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.SimpRepository
import com.example.ui.components.CurrencyVisualTransformation
import com.example.ui.components.UnifiedPhotoPickerDialog
import com.example.ui.components.rememberUnifiedMediaPicker
import com.example.ui.theme.DanaBlue
import com.example.ui.theme.DanaBlueContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.StatusError
import com.example.util.DanaIndonesiaIntegrationHelper
import com.example.util.PdfReportGenerator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun TopUpPocketMoneyDialog(
    currentUser: UserProfile,
    students: List<Student>,
    initialSelectedStudent: Student,
    studentWallets: Map<String, PocketMoneyWallet>,
    studentPendingDebtMap: Map<String, Long> = emptyMap(),
    onDismiss: () -> Unit,
    onSave: (String, Long, String) -> Unit,
    onSubmitProof: ((PaymentProofSubmission) -> Unit)? = null
) {
    val context = LocalContext.current
    val isGuardianOrStudent = currentUser.role == UserRole.GUARDIAN || currentUser.role == UserRole.STUDENT
    var selectedStudent by remember(initialSelectedStudent.id) { mutableStateOf(initialSelectedStudent) }
    var amountText by remember { mutableStateOf("100000") }
    var depositChannel by remember(isGuardianOrStudent) {
        mutableStateOf(if (isGuardianOrStudent) "Aplikasi DANA Indonesia" else "Tunai (Langsung)")
    }
    var payerName by remember(selectedStudent, currentUser) {
        mutableStateOf(
            if (currentUser.role == UserRole.GUARDIAN) currentUser.name
            else "${selectedStudent.guardianName} (Wali)"
        )
    }
    var topUpProofUri by remember { mutableStateOf<Uri?>(null) }
    var topUpProofFileName by remember { mutableStateOf("") }

    val topUpMediaPicker = rememberUnifiedMediaPicker(
        filePrefix = "topup_dana_${selectedStudent.id}",
        onPhotoSelected = { uri ->
            topUpProofUri = uri
            topUpProofFileName = "struk_topup_dana_${System.currentTimeMillis().toString().takeLast(5)}.jpg"
        }
    )

    if (topUpMediaPicker.isChooserVisible) {
        UnifiedPhotoPickerDialog(
            title = if (currentUser.role == UserRole.TREASURER) "Pilih Bukti Setoran Uang Saku" else "Pilih Bukti Setoran Saldo",
            subtitle = "Ambil foto atau pilih dari Galeri HP",
            onDismiss = { topUpMediaPicker.dismissChooser() },
            onPickCamera = { topUpMediaPicker.launchCamera() },
            onPickGallery = { topUpMediaPicker.launchGallery() }
        )
    }

    val currentStudentBalance = studentWallets[selectedStudent.id]?.currentBalance ?: 0L
    val currentPendingDebt = studentPendingDebtMap[selectedStudent.id] ?: 0L
    val parsedNominal = amountText.filter { it.isDigit() }.take(9).toLongOrNull() ?: 0L
    val debtRepaidPreview = minOf(currentPendingDebt, parsedNominal)
    val remainingDebtAfterTopUp = (currentPendingDebt - debtRepaidPreview).coerceAtLeast(0L)
    val projectedNewBalance = currentStudentBalance + (parsedNominal - debtRepaidPreview).coerceAtLeast(0L)
    val isValidNominal = parsedNominal > 0L
    var customManualNote by remember { mutableStateOf("") }
    var autoSendWhatsAppNotification by remember { mutableStateOf(true) }
    val depositNotePresets = remember {
        listOf(
            "Setoran Uang Saku Bulanan",
            "Setoran Uang Saku Mingguan",
            "SPP Sekolah",
            "Uang Pondok",
            "Pelunasan Hutang Uang Saku"
        )
    }
    val quickAmounts = listOf(20_000L, 50_000L, 100_000L, 150_000L, 200_000L, 500_000L)

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (isGuardianOrStudent) DanaBlue else EmeraldPrimary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isGuardianOrStudent) Icons.Default.Savings else Icons.Default.VerifiedUser,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isGuardianOrStudent) "Setor Uang Saku" else "Input & Verifikasi Uang Saku",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = if (isGuardianOrStudent) DanaBlue else EmeraldPrimary
                        )
                        Text(
                            text = if (isGuardianOrStudent) "Kirim via DANA / BRI & unggah bukti" else "Catat dari wali santri, nominal, & keperluan",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (students.size > 1) {
                    var isTopUpStudentDropdownOpen by remember { mutableStateOf(false) }
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            onClick = { isTopUpStudentDropdownOpen = true },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, DanaBlue.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("topup_student_dropdown_trigger")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.Person, contentDescription = null, tint = DanaBlue, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Santri: ${selectedStudent.fullName} (${selectedStudent.className})",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = if (isTopUpStudentDropdownOpen) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                                    contentDescription = "Pilih Santri Drop Down",
                                    tint = DanaBlue
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = isTopUpStudentDropdownOpen,
                            onDismissRequest = { isTopUpStudentDropdownOpen = false }
                        ) {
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
                                        selectedStudent = st
                                        isTopUpStudentDropdownOpen = false
                                    }
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = EmeraldContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Santri: ${selectedStudent.fullName} (${selectedStudent.className})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Saldo Saat Ini:", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(SimpRepository.formatRupiah(currentStudentBalance), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                        if (currentPendingDebt > 0L) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Tunggakan / Hutang Aktif:", fontSize = 11.sp, color = StatusError, fontWeight = FontWeight.SemiBold)
                                Text("-${SimpRepository.formatRupiah(currentPendingDebt)}", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = StatusError)
                            }
                            if (debtRepaidPreview > 0L) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Pelunasan Hutang Otomatis:", fontSize = 11.sp, color = EmeraldPrimary, fontWeight = FontWeight.SemiBold)
                                    Text(SimpRepository.formatRupiah(debtRepaidPreview), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                                }
                            }
                            if (remainingDebtAfterTopUp > 0L) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Sisa Hutang Setelah Setor:", fontSize = 10.5.sp, color = StatusError)
                                    Text(SimpRepository.formatRupiah(remainingDebtAfterTopUp), fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = StatusError)
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (currentPendingDebt > 0L) "Saldo Bersih Setelah Pelunasan:" else "Otomatis Saldo Baru:",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = EmeraldPrimary
                            )
                            Text(
                                text = SimpRepository.formatRupiah(projectedNewBalance),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = EmeraldPrimary
                            )
                        }
                        if (currentStudentBalance <= 0L && currentPendingDebt <= 0L) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = EmeraldPrimary.copy(alpha = 0.25f))
                            Text(
                                text = "Saldo Rp 0 memulai periode baru (arsip lama dipisah otomatis)",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = EmeraldPrimary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (isGuardianOrStudent) {
                    val availableChannels = remember {
                        listOf("Tunai (Langsung)", "Aplikasi DANA Indonesia", "Transfer Bank BRI")
                    }
                    var isTopUpChannelDropdownOpen by remember { mutableStateOf(false) }
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            onClick = { isTopUpChannelDropdownOpen = true },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, DanaBlue.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("topup_channel_dropdown_trigger")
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
                                        imageVector = when (depositChannel) {
                                            "Tunai (Langsung)" -> Icons.Default.Payments
                                            "Aplikasi DANA Indonesia" -> Icons.Default.AccountBalanceWallet
                                            else -> Icons.Default.AccountBalance
                                        },
                                        contentDescription = null,
                                        tint = DanaBlue,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Metode: $depositChannel",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = if (isTopUpChannelDropdownOpen) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                                    contentDescription = "Pilih Metode Pengiriman",
                                    tint = DanaBlue
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = isTopUpChannelDropdownOpen,
                            onDismissRequest = { isTopUpChannelDropdownOpen = false }
                        ) {
                            availableChannels.forEach { ch ->
                                val chipLabel = when (ch) {
                                    "Tunai (Langsung)" -> "Tunai (Loket Bendahara)"
                                    "Aplikasi DANA Indonesia" -> "Aplikasi DANA Indonesia"
                                    else -> "Transfer Bank BRI"
                                }
                                val chipTag = when (ch) {
                                    "Tunai (Langsung)" -> "topup_channel_cash_chip"
                                    "Aplikasi DANA Indonesia" -> "topup_channel_dana_chip"
                                    else -> "topup_channel_bri_chip"
                                }
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = chipLabel,
                                            fontSize = 12.sp,
                                            fontWeight = if (depositChannel == ch) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    trailingIcon = {
                                        if (depositChannel == ch) Icon(Icons.Default.Check, contentDescription = null, tint = DanaBlue, modifier = Modifier.size(16.dp))
                                    },
                                    onClick = {
                                        depositChannel = ch
                                        isTopUpChannelDropdownOpen = false
                                    },
                                    modifier = Modifier.testTag(chipTag)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    if (depositChannel == "Aplikasi DANA Indonesia") {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = DanaBlueContainer.copy(alpha = 0.45f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, DanaBlue.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "DANA: 085700220282 a/n widodo",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DanaBlue,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        DanaIndonesiaIntegrationHelper.openDanaIndonesiaAppForPayment(
                                            context = context,
                                            amount = parsedNominal.coerceAtLeast(20_000L),
                                            purpose = "Setor Uang Saku Santri",
                                            studentName = selectedStudent.fullName,
                                            studentNis = selectedStudent.nis
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = DanaBlue),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("topup_open_dana_indonesia_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Buka DANA", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, softWrap = false, maxLines = 1)
                                }
                            }
                        }
                    } else if (depositChannel == "Tunai (Langsung)") {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = GoldContainer.copy(alpha = 0.25f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, GoldAccent.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("topup_channel_cash_info_box")
                        ) {
                            Text(
                                text = "Tunai Langsung di Loket Bendahara (diverifikasi langsung)",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = GoldAccent,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = EmeraldContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "BRI Pondok: 6042-01-032699-53-0 a.n. Diyah Mitakur Raifah",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = EmeraldPrimary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                var isTopUpAmountDropdownOpen by remember { mutableStateOf(false) }
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it.filter { c -> c.isDigit() }.trimStart('0').take(9) },
                        label = { Text(if (currentUser.role == UserRole.TREASURER) "Nominal Setoran Diterima (Rp)" else "Nominal Input Uang Saku Manual (Rp)") },
                        supportingText = {
                            if (!isValidNominal) {
                                Text("Nominal harus > Rp 0", color = StatusError, fontSize = 10.sp)
                            } else {
                                Text("Terbaca: ${SimpRepository.formatRupiah(parsedNominal)}", fontSize = 10.sp)
                            }
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { isTopUpAmountDropdownOpen = !isTopUpAmountDropdownOpen },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("topup_amount_dropdown_trigger")
                            ) {
                                Icon(
                                    imageVector = if (isTopUpAmountDropdownOpen) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                                    contentDescription = "Pilih Nominal Cepat",
                                    tint = EmeraldPrimary
                                )
                            }
                        },
                        isError = !isValidNominal,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        visualTransformation = CurrencyVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("top_up_amount_input"),
                        singleLine = true
                    )

                    DropdownMenu(
                        expanded = isTopUpAmountDropdownOpen,
                        onDismissRequest = { isTopUpAmountDropdownOpen = false }
                    ) {
                        quickAmounts.forEach { amt ->
                            val isSelectedAmt = parsedNominal == amt
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = SimpRepository.formatRupiah(amt),
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelectedAmt) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                trailingIcon = {
                                    if (isSelectedAmt) Icon(Icons.Default.Check, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                                },
                                onClick = {
                                    amountText = amt.toString()
                                    isTopUpAmountDropdownOpen = false
                                }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = payerName,
                        onValueChange = { payerName = it },
                        label = { Text(if (isGuardianOrStudent) "Nama Pengirim" else "Dari Siapa (Wali Santri)", fontSize = 11.sp) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("top_up_payer_input"),
                        singleLine = true
                    )

                    var isTopUpNoteDropdownOpen by remember { mutableStateOf(false) }
                    Box(modifier = Modifier.weight(1.3f)) {
                        OutlinedTextField(
                            value = customManualNote,
                            onValueChange = { customManualNote = it },
                            label = { Text("Keperluan a.n ${selectedStudent.fullName}", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            placeholder = { Text("Pilih / ketik...", fontSize = 10.sp) },
                            trailingIcon = {
                                IconButton(onClick = { isTopUpNoteDropdownOpen = !isTopUpNoteDropdownOpen }) {
                                    Icon(
                                        imageVector = if (isTopUpNoteDropdownOpen) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                                        contentDescription = "Pilih Keperluan",
                                        tint = EmeraldPrimary
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("top_up_manual_note_input"),
                            singleLine = true
                        )

                        DropdownMenu(
                            expanded = isTopUpNoteDropdownOpen,
                            onDismissRequest = { isTopUpNoteDropdownOpen = false }
                        ) {
                            depositNotePresets.forEach { preset ->
                                val presetWithName = "$preset a.n ${selectedStudent.fullName}"
                                DropdownMenuItem(
                                    text = { Text(presetWithName, fontSize = 11.sp) },
                                    onClick = {
                                        customManualNote = presetWithName
                                        isTopUpNoteDropdownOpen = false
                                    }
                                )
                            }
                        }
                    }
                }

                if (isGuardianOrStudent && depositChannel != "Tunai (Langsung)") {
                    Spacer(modifier = Modifier.height(8.dp))

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (topUpProofUri != null) EmeraldContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (topUpProofUri != null) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { topUpMediaPicker.showSourceChooser() }
                            .testTag("top_up_pick_proof_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    imageVector = if (topUpProofUri != null) Icons.Default.CheckCircle else Icons.Default.CloudUpload,
                                    contentDescription = null,
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (topUpProofUri != null) "Bukti Struk: $topUpProofFileName" else "Lampirkan Bukti Transfer",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text("via kamera atau galeri", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(onClick = { topUpMediaPicker.launchCamera() }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Default.CameraAlt, contentDescription = "Kamera", tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { topUpMediaPicker.launchGallery() }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Default.PhotoLibrary, contentDescription = "Galeri", tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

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
                                Text("Kirim WA ke Wali", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                                Text(selectedStudent.guardianPhone.ifBlank { "No. WA belum diisi" }, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Checkbox(
                            checked = autoSendWhatsAppNotification,
                            onCheckedChange = { autoSendWhatsAppNotification = it },
                            modifier = Modifier.testTag("topup_auto_send_whatsapp_checkbox")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(0.85f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Batal", softWrap = false, maxLines = 1)
                    }
                    Button(
                        onClick = {
                            if (isValidNominal) {
                                val rawNote = customManualNote.trim()
                                val cleanPayer = payerName.trim().ifBlank { selectedStudent.guardianName.ifBlank { "Wali Santri" } }
                                val finalPayer = if (isGuardianOrStudent) {
                                    val proofNote = if (topUpProofFileName.isNotBlank()) " [Bukti: $topUpProofFileName]" else ""
                                    val noteWithStudent = if (rawNote.isNotBlank()) {
                                        if (rawNote.contains("a.n", ignoreCase = true)) rawNote else "$rawNote a.n ${selectedStudent.fullName}"
                                    } else {
                                        "a.n ${selectedStudent.fullName}"
                                    }
                                    val channelTag = when (depositChannel) {
                                        "Tunai (Langsung)" -> "Tunai Langsung di Loket Bendahara"
                                        "Aplikasi DANA Indonesia" -> "DANA (085700220282)"
                                        else -> "Bank BRI (6042-01-032699-53-0)"
                                    }
                                    "$cleanPayer • $channelTag ($noteWithStudent)$proofNote"
                                } else {
                                    val purposeClean = rawNote.ifBlank { "Uang Saku" }
                                    "$purposeClean • Dari: $cleanPayer (Verifikasi Bendahara)"
                                }

                                if (isGuardianOrStudent && onSubmitProof != null) {
                                    val proof = PaymentProofSubmission(
                                        id = "prf_topup_${System.currentTimeMillis().toString().takeLast(6)}",
                                        invoiceId = "topup_${selectedStudent.id}",
                                        invoiceTitle = "Setoran Uang Saku (${selectedStudent.fullName})",
                                        studentId = selectedStudent.id,
                                        studentName = selectedStudent.fullName,
                                        guardianName = currentUser.name,
                                        amount = parsedNominal,
                                        paymentMethod = depositChannel,
                                        senderAccountName = cleanPayer,
                                        transferDate = SimpRepository.currentDateFormatted(),
                                        notes = customManualNote.ifBlank { "Setoran semi-manual uang saku ($depositChannel)" },
                                        proofFileName = topUpProofFileName.ifBlank { "bukti_setoran_${depositChannel.lowercase().replace(' ', '_')}.jpg" },
                                        proofImageUri = topUpProofUri?.toString() ?: "",
                                        danaReferenceId = "TOPUP-${System.currentTimeMillis().toString().takeLast(6)}",
                                        proofPurposeType = "TOPUP_SALDO",
                                        autoVerifiedBySystem = false,
                                        submittedAt = SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", Locale.getDefault()).format(Date())
                                    )
                                    onSubmitProof(proof)
                                } else {
                                    onSave(selectedStudent.id, parsedNominal, finalPayer)
                                }

                                if (autoSendWhatsAppNotification && !isGuardianOrStudent) {
                                    val waNote = if (debtRepaidPreview > 0L) {
                                        "$finalPayer (Pelunasan hutang ${SimpRepository.formatRupiah(debtRepaidPreview)})"
                                    } else {
                                        finalPayer
                                    }
                                    PdfReportGenerator.sendPocketMoneyDepositWhatsApp(
                                        context = context,
                                        student = selectedStudent,
                                        amount = parsedNominal,
                                        newBalance = projectedNewBalance,
                                        payerOrNote = waNote
                                    )
                                }
                            }
                        },
                        enabled = isValidNominal && payerName.isNotBlank(),
                        modifier = Modifier
                            .weight(1.15f)
                            .testTag("confirm_top_up_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isGuardianOrStudent) DanaBlue else EmeraldPrimary
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = when {
                                isGuardianOrStudent && depositChannel == "Tunai (Langsung)" -> "Konfirmasi Setor Tunai"
                                isGuardianOrStudent -> "Kirim Bukti ke Bendahara"
                                currentUser.role == UserRole.TREASURER -> "Simpan & Verifikasi"
                                else -> "Simpan & Tambah Saldo"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            softWrap = false,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
