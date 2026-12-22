package com.example.ui.components

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.MonthlyFeeConfig
import com.example.data.model.SchoolInfaqOption
import com.example.data.model.Student
import com.example.data.repository.SimpRepository
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.StatusSuccess

private val BriBlueDark = Color(0xFF002F6C)
private val BriBluePrimary = Color(0xFF00529C)
private val BriOrangeAccent = Color(0xFFFF6F00)

/**
 * Banner resmi rekening Bank BRI Bendahara beserta rincian komponen iuran bulanan & panduan transfer.
 * Menggantikan duplikasi pada `BriPaymentInformationCard` dan kartu BRI collapsible di `SyahriyahSection`.
 */
@Composable
fun BriOfficialPaymentBanner(
    monthlyFeeConfig: MonthlyFeeConfig,
    modifier: Modifier = Modifier,
    showBreakdown: Boolean = true
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    var showTransferGuide by remember { mutableStateOf(false) }
    var isCopied by remember { mutableStateOf(false) }

    val accountNumber = "6042-01-032699-53-0"
    val rawAccountNumber = "604201032699530"
    val accountHolder = "Diyah Mitakur Raifah"
    val totalIuran = monthlyFeeConfig.uangMakan + monthlyFeeConfig.infaqSekolah + monthlyFeeConfig.kasKamar

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("bri_payment_info_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, BriBluePrimary.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(BriBlueDark, BriBluePrimary)))
                    .padding(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "REKENING BANK BRI RESMI",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                            Text(
                                text = accountNumber,
                                fontSize = 18.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Black,
                                color = Color.White
                            )
                            Text(
                                text = "a.n. $accountHolder (Bendahara)",
                                fontSize = 11.sp,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                        }
                        Button(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(rawAccountNumber))
                                isCopied = true
                                Toast.makeText(context, "Nomor Rekening BRI disalin!", Toast.LENGTH_SHORT).show()
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isCopied) StatusSuccess else Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.heightIn(min = 38.dp).testTag("copy_bri_account_button")
                        ) {
                            Icon(
                                imageVector = if (isCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                                contentDescription = "Salin Rekening BRI",
                                tint = if (isCopied) Color.White else BriBlueDark,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isCopied) "Tersalin" else "Salin No",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isCopied) Color.White else BriBlueDark
                            )
                        }
                    }
                }
            }

            if (showBreakdown) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Uang Makan Santri", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(SimpRepository.formatRupiah(monthlyFeeConfig.uangMakan), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Infak Operasional Sekolah", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(SimpRepository.formatRupiah(monthlyFeeConfig.infaqSekolah), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Kas Kamar / Minggu", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "Rp: ${SimpRepository.formatRupiah(monthlyFeeConfig.kasKamar).removePrefix("Rp ").trim()} / Minggu",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("syahriyah_kas_kamar_weekly_text")
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total Iuran Bulanan (${monthlyFeeConfig.monthYearLabel})", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = EmeraldPrimary)
                        Text(
                            text = SimpRepository.formatRupiah(totalIuran),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            color = EmeraldPrimary,
                            modifier = Modifier.testTag("syahriyah_total_monthly_fee_text")
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showTransferGuide = !showTransferGuide }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, tint = BriBluePrimary, modifier = Modifier.size(15.dp))
                            Text("Panduan Transfer BRImo / Bank Lain", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = BriBluePrimary)
                        }
                        Icon(
                            imageVector = if (showTransferGuide) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = BriBluePrimary
                        )
                    }

                    AnimatedVisibility(visible = showTransferGuide) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("1. BRImo: Transfer > BRI > $rawAccountNumber a.n. $accountHolder", fontSize = 10.sp)
                                Text("2. Antar Bank: Kode 002 + $rawAccountNumber", fontSize = 10.sp)
                                Text("3. Berita: [NIS / Nama Santri] - [Bulan]", fontSize = 10.sp, color = BriOrangeAccent, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Panel konfigurasi tarif bulanan & penerbitan tagihan massal terpadu.
 * Digunakan bersama di Tab "Tarif & BRI" (`SyahriyahSection`), `UnifiedTariffDialog`, dan `UnifiedTariffAdminScreen`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnifiedTariffAndBatchBillingContent(
    initialConfig: MonthlyFeeConfig,
    activeStudents: List<Student>,
    treasurerName: String,
    primarySaveLabel: String = "Simpan Tarif",
    onSaveConfig: (MonthlyFeeConfig) -> Unit,
    onGenerateBatchInvoices: (MonthlyFeeConfig, String) -> Unit
) {
    val context = LocalContext.current

    var targetMonth by remember(initialConfig) { mutableStateOf(initialConfig.targetMonth) }
    var targetYearText by remember(initialConfig) { mutableStateOf(initialConfig.targetYear.toString()) }
    var uangMakanText by remember(initialConfig) { mutableStateOf(initialConfig.uangMakan.toString()) }
    var infaqSekolahText by remember(initialConfig) { mutableStateOf(initialConfig.infaqSekolah.toString()) }
    var selectedSchoolInfaqOption by remember(initialConfig) {
        mutableStateOf(SchoolInfaqOption.fromAmount(initialConfig.infaqSekolah))
    }
    var kasKamarText by remember(initialConfig) { mutableStateOf(initialConfig.kasKamar.toString()) }
    var dueDateText by remember(initialConfig) { mutableStateOf(initialConfig.dueDate) }
    var targetClass by remember(initialConfig) { mutableStateOf(initialConfig.targetClass) }
    var notesText by remember(initialConfig) {
        mutableStateOf("Syahriah bulanan resmi Pesantren Al-Mustaqim")
    }

    val uangMakan = uangMakanText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val infaqSekolah = infaqSekolahText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val kasKamar = kasKamarText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val totalMonthlyFee = uangMakan + infaqSekolah + kasKamar

    val monthOptions = remember {
        listOf("Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember")
    }
    val targetClassOptions = remember {
        listOf("Semua Jenjang", "Jenjang Ula", "Jenjang Wustho", "Jenjang Ulya", "Jenjang Jami'ah")
    }

    val eligibleStudentCount = remember(activeStudents, targetClass) {
        val active = activeStudents.filter { it.status.equals("Aktif", ignoreCase = true) }
        if (targetClass == "Semua Jenjang") active.size
        else {
            active.count { st ->
                when (targetClass) {
                    "Jenjang Ula" -> st.className.contains("Ula", true) || st.className.contains("SMP", true) || st.className.contains("MTs", true) || st.className.contains("1")
                    "Jenjang Wustho" -> st.className.contains("Wustho", true) || st.className.contains("SMA", true) || st.className.contains("MA", true) || st.className.contains("2")
                    "Jenjang Ulya" -> st.className.contains("Ulya", true) || st.className.contains("3")
                    "Jenjang Jami'ah" -> st.className.contains("Jami'ah", true) || st.className.contains("4")
                    else -> true
                }
            }
        }
    }

    val liveConfig = MonthlyFeeConfig(
        id = initialConfig.id,
        targetMonth = targetMonth,
        targetYear = targetYearText.toIntOrNull() ?: 2026,
        uangMakan = uangMakan,
        infaqSekolah = infaqSekolah,
        kasKamar = kasKamar,
        cateringAsrama = uangMakan,
        madinKitab = infaqSekolah,
        healthCleanliness = kasKamar,
        dueDate = dueDateText,
        notes = notesText,
        targetClass = targetClass
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().testTag("tariff_inputs_card")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Komponen Tarif Bulanan", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("Otoritas: $treasurerName (Bendahara)", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(
                        onClick = {
                            uangMakanText = "350000"
                            infaqSekolahText = "100000"
                            selectedSchoolInfaqOption = SchoolInfaqOption.INFAQ_100K
                            kasKamarText = "2000"
                            Toast.makeText(context, "Tarif direset ke standar (350rb / 100rb / 2rb)", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.testTag("reset_standard_tariff_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Reset Standar", fontSize = 10.sp)
                    }
                }

                // Periode
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    var monthExpanded by remember { mutableStateOf(false) }
                    ExposedDropdownMenuBox(
                        expanded = monthExpanded,
                        onExpandedChange = { monthExpanded = !monthExpanded },
                        modifier = Modifier.weight(1.2f)
                    ) {
                        OutlinedTextField(
                            value = targetMonth,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Bulan") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = monthExpanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true).testTag("select_month_input"),
                            shape = RoundedCornerShape(10.dp)
                        )
                        ExposedDropdownMenu(expanded = monthExpanded, onDismissRequest = { monthExpanded = false }) {
                            monthOptions.forEach { m ->
                                DropdownMenuItem(
                                    text = { Text(m, fontSize = 12.sp) },
                                    onClick = {
                                        targetMonth = m
                                        dueDateText = "10 $m ${targetYearText.ifBlank { "2026" }}"
                                        monthExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = targetYearText,
                        onValueChange = {
                            targetYearText = it.filter { c -> c.isDigit() }
                            dueDateText = "10 $targetMonth ${targetYearText.ifBlank { "2026" }}"
                        },
                        label = { Text("Tahun") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(0.8f).testTag("select_year_input"),
                        shape = RoundedCornerShape(10.dp),
                        singleLine = true
                    )
                }

                OutlinedTextField(
                    value = uangMakanText,
                    onValueChange = { uangMakanText = it.filter { c -> c.isDigit() } },
                    label = { Text("Uang Makan (Rp)") },
                    leadingIcon = { Icon(Icons.Default.Restaurant, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("fee_uang_makan_input"),
                    shape = RoundedCornerShape(10.dp),
                    singleLine = true
                )

                Text("Infak Operasional Sekolah (Default / Per Santri):", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                SchoolInfaqOptionSelector(
                    selectedOption = selectedSchoolInfaqOption,
                    onOptionSelected = { opt ->
                        selectedSchoolInfaqOption = opt
                        opt.amount?.let { infaqSekolahText = it.toString() }
                    },
                    includeCustomOption = false,
                    accentColor = EmeraldPrimary,
                    tagPrefix = "config_school_infaq"
                )
                OutlinedTextField(
                    value = infaqSekolahText,
                    onValueChange = { raw ->
                        val digits = raw.filter { c -> c.isDigit() }
                        infaqSekolahText = digits
                        selectedSchoolInfaqOption = SchoolInfaqOption.fromAmount(digits.toLongOrNull() ?: 0L)
                    },
                    label = { Text("Infak Operasional Sekolah (Rp)") },
                    supportingText = {
                        Text(
                            text = "Pilihan 25k, 50k, 75k, 100k, 125k, 150k ditentukan saat menambahkan santri dan otomatis dipakai pada tagihan masing-masing santri.",
                            fontSize = 10.sp
                        )
                    },
                    leadingIcon = { Icon(Icons.Default.School, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("fee_infaq_sekolah_input"),
                    shape = RoundedCornerShape(10.dp),
                    singleLine = true
                )

                OutlinedTextField(
                    value = kasKamarText,
                    onValueChange = { kasKamarText = it.filter { c -> c.isDigit() } },
                    label = { Text("Kas Kamar / Asrama (Rp / Minggu)") },
                    leadingIcon = { Icon(Icons.Default.MeetingRoom, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("fee_kas_kamar_input"),
                    shape = RoundedCornerShape(10.dp),
                    singleLine = true
                )

                // Jenjang & Jatuh Tempo
                var classExpanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(expanded = classExpanded, onExpandedChange = { classExpanded = !classExpanded }) {
                    OutlinedTextField(
                        value = targetClass,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Target Jenjang Santri ($eligibleStudentCount aktif)") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = classExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true).testTag("select_target_class_input"),
                        shape = RoundedCornerShape(10.dp)
                    )
                    ExposedDropdownMenu(expanded = classExpanded, onDismissRequest = { classExpanded = false }) {
                        targetClassOptions.forEach { opt ->
                            DropdownMenuItem(
                                text = { Text(opt, fontSize = 12.sp) },
                                onClick = {
                                    targetClass = opt
                                    classExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = dueDateText,
                    onValueChange = { dueDateText = it },
                    label = { Text("Batas Jatuh Tempo") },
                    leadingIcon = { Icon(Icons.Default.Event, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.fillMaxWidth().testTag("due_date_input"),
                    shape = RoundedCornerShape(10.dp),
                    singleLine = true
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = EmeraldContainer,
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Total Iuran per Santri:", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(SimpRepository.formatRupiah(totalMonthlyFee), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = EmeraldPrimary)
                        }
                        Text(
                            text = "$targetMonth ${targetYearText.ifBlank { "2026" }}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldPrimary
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onSaveConfig(liveConfig) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("save_config_only_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(primarySaveLabel, fontSize = 11.sp)
                    }

                    Button(
                        onClick = { onGenerateBatchInvoices(liveConfig, targetClass) },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        modifier = Modifier.weight(1.4f).heightIn(min = 48.dp).testTag("generate_batch_invoices_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Terbitkan ke $eligibleStudentCount Santri", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}
