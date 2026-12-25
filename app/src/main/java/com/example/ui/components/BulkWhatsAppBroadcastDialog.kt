package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.edit
import com.example.R
import com.example.data.model.Invoice
import com.example.data.model.InvoiceStatus
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.Student
import com.example.data.model.computeEffectiveStudentPocketMoneyBalance
import com.example.data.model.filterActivePocketMoneyCycle
import com.example.ui.theme.*
import com.example.util.PhoneValidationResult
import com.example.util.WhatsAppIntentDispatcher
import com.example.util.WhatsAppInvalidPhoneWarningDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

private const val WA_TAG = "BulkWhatsAppBroadcast"

private fun getSecureWaPrefs(context: Context): android.content.SharedPreferences? {
    return try {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "simp_wa_gateway_secure_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (e: Exception) {
        Log.e(WA_TAG, "Failed to initialize EncryptedSharedPreferences for WA gateway", e)
        null
    }
}

private fun escapeCsvCell(raw: String): String {
    val trimmedLeading = raw.trimStart()
    val neutralized = if (
        trimmedLeading.startsWith("=") ||
        trimmedLeading.startsWith("+") ||
        trimmedLeading.startsWith("-") ||
        trimmedLeading.startsWith("@") ||
        raw.startsWith("\t") ||
        raw.startsWith("\r")
    ) {
        "'$raw"
    } else {
        raw
    }
    return "\"" + neutralized.replace("\"", "\"\"") + "\""
}

enum class WaNotificationCategory(
    val id: String,
    val title: String,
    val shortLabel: String,
    val subtitle: String,
    val icon: ImageVector,
    val accentColor: Color,
    val isRecommendedSuggestion: Boolean = false,
    val defaultScheduleOrTopic: String
) {
    PENGUMUMAN_UMUM(
        id = "UMUM",
        title = "Pengumuman Umum",
        shortLabel = "Umum",
        subtitle = "Info umum pesantren",
        icon = Icons.Default.Campaign,
        accentColor = EmeraldPrimary,
        isRecommendedSuggestion = false,
        defaultScheduleOrTopic = "Ketertiban & Kegiatan Rutin Bulan Ini"
    ),
    SAMBANGAN(
        id = "SAMBANGAN",
        title = "Jadwal Sambangan",
        shortLabel = "Sambangan",
        subtitle = "Kunjungan wali santri",
        icon = Icons.Default.FamilyRestroom,
        accentColor = Color(0xFFF97316),
        isRecommendedSuggestion = false,
        defaultScheduleOrTopic = "Ahad Pekan Ini, Pukul 08.00 - 16.00 WIB"
    ),
    UANG_SAKU(
        id = "UANG_SAKU",
        title = "Info Uang Saku",
        shortLabel = "Uang Saku",
        subtitle = "Saldo uang saku santri",
        icon = Icons.Default.AccountBalanceWallet,
        accentColor = GoldAccent,
        isRecommendedSuggestion = false,
        defaultScheduleOrTopic = "Jatah Serentak Malam Jumat Rp 20.000 & Malam Senin Rp 15.000"
    ),
    SYAHRIYAH(
        id = "SYAHRIYAH",
        title = "Info Syahriyah",
        shortLabel = "Syahriyah",
        subtitle = "Tagihan bulanan",
        icon = Icons.AutoMirrored.Filled.ReceiptLong,
        accentColor = DanaBlue,
        isRecommendedSuggestion = false,
        defaultScheduleOrTopic = "Syahriyah Bulan Berjalan (Sebelum Tanggal 10)"
    ),
    KEGIATAN(
        id = "KEGIATAN",
        title = "Info Kegiatan",
        shortLabel = "Kegiatan",
        subtitle = "Agenda & pengajian",
        icon = Icons.Default.Mosque,
        accentColor = Color(0xFFEA580C),
        isRecommendedSuggestion = false,
        defaultScheduleOrTopic = "Mujahadah Kubro & Pengajian Selapanan Ahad Pon"
    ),
    LIBURAN(
        id = "LIBURAN",
        title = "Jadwal Liburan",
        shortLabel = "Liburan",
        subtitle = "Jadwal pulang & kembali",
        icon = Icons.Default.Luggage,
        accentColor = Color(0xFFF59E0B),
        isRecommendedSuggestion = false,
        defaultScheduleOrTopic = "Libur Akhir Semester & Batas Kembali Tepat Waktu"
    ),
    UJIAN(
        id = "UJIAN",
        title = "Jadwal Ujian",
        shortLabel = "Ujian",
        subtitle = "Ujian & imtihan",
        icon = Icons.AutoMirrored.Filled.MenuBook,
        accentColor = Color(0xFF8B5CF6),
        isRecommendedSuggestion = false,
        defaultScheduleOrTopic = "Senin – Jumat, 7 – 11 Desember 2026"
    ),
    TAHFIDZ_PROGRES(
        id = "TAHFIDZ",
        title = "Progres Tahfidz",
        shortLabel = "Tahfidz",
        subtitle = "Capaian hafalan & ngaji",
        icon = Icons.Default.AutoStories,
        accentColor = Color(0xFF06B6D4),
        isRecommendedSuggestion = true,
        defaultScheduleOrTopic = "Alhamdulillah setoran Ziyadah & Muroja'ah ananda berjalan lancar"
    ),
    KESEHATAN_UKS(
        id = "KESEHATAN",
        title = "Kabar Kesehatan",
        shortLabel = "Kesehatan",
        subtitle = "Info kesehatan UKS",
        icon = Icons.Default.HealthAndSafety,
        accentColor = Color(0xFFEC4899),
        isRecommendedSuggestion = true,
        defaultScheduleOrTopic = "Ananda sudah mendapat pemeriksaan & obat dari Poskestren"
    ),
    APRESIASI_PRESTASI(
        id = "PRESTASI",
        title = "Apresiasi Prestasi",
        shortLabel = "Prestasi",
        subtitle = "Prestasi santri",
        icon = Icons.Default.EmojiEvents,
        accentColor = Color(0xFFEAB308),
        isRecommendedSuggestion = true,
        defaultScheduleOrTopic = "Teladan Ketertiban Jamaah & Keaktifan Belajar di Asrama"
    ),
    PEMBINAAN_ADAB(
        id = "ADAB",
        title = "Pembinaan Adab",
        shortLabel = "Adab",
        subtitle = "Adab & kedisiplinan",
        icon = Icons.Default.VolunteerActivism,
        accentColor = Color(0xFFF97316),
        isRecommendedSuggestion = true,
        defaultScheduleOrTopic = "Sinergi motivasi kedisiplinan waktu jamaah & kegiatan belajar"
    ),
    PERILAKU_MENYIMPANG(
        id = "PERILAKU",
        title = "Evaluasi Perilaku",
        shortLabel = "Evaluasi",
        subtitle = "Laporan tata tertib",
        icon = Icons.Default.Warning,
        accentColor = Color(0xFFDC2626),
        isRecommendedSuggestion = true,
        defaultScheduleOrTopic = "Evaluasi kedisiplinan & pendampingan tata tertib asrama"
    ),
    IZIN_PULANG(
        id = "IZIN_PULANG",
        title = "Izin Pulang",
        shortLabel = "Izin Pulang",
        subtitle = "Konfirmasi izin pulang",
        icon = Icons.Default.VerifiedUser,
        accentColor = Color(0xFF3B82F6),
        isRecommendedSuggestion = true,
        defaultScheduleOrTopic = "Izin Kepulangan Sementara & Jadwal Wajib Kembali ke Asrama"
    ),
    POCKET_MONEY_WEEKLY_SCHEDULE(
        id = "POCKET_MONEY_WEEKLY_SCHEDULE",
        title = "Info Jatah Mingguan & Limit Jajan",
        shortLabel = "Jatah & Limit",
        subtitle = "Jadwal mingguan & batas jajan",
        icon = Icons.Default.Savings,
        accentColor = EmeraldPrimary,
        isRecommendedSuggestion = true,
        defaultScheduleOrTopic = "Malam Senin Rp 20.000 & Hari Jumat Rp 15.000"
    ),
    MAKLUMAT_IMTIHAN_SANTRI(
        id = "MAKLUMAT_IMTIHAN_SANTRI",
        title = "Maklumat Kabar Santri & Info Imtihan",
        shortLabel = "Maklumat Imtihan",
        subtitle = "Kabar santri & evaluasi imtihan",
        icon = Icons.Default.School,
        accentColor = Color(0xFF0D9488),
        isRecommendedSuggestion = true,
        defaultScheduleOrTopic = "Senin – Jumat, 7 – 11 Desember 2026"
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BulkWhatsAppBroadcastDialog(
    invoices: List<Invoice>,
    students: List<Student>,
    pocketMoneyTransactions: List<PocketMoneyTransaction> = emptyList(),
    initialCategory: WaNotificationCategory = WaNotificationCategory.PENGUMUMAN_UMUM,
    onDismiss: () -> Unit,
    onBroadcastCompleted: (Int) -> Unit
) {
    val context = LocalContext.current
    var selectedCategory by remember { mutableStateOf(initialCategory) }
    var customTopicOrSchedule by remember(selectedCategory) {
        mutableStateOf(
            if (selectedCategory == WaNotificationCategory.UJIAN ||
                selectedCategory == WaNotificationCategory.MAKLUMAT_IMTIHAN_SANTRI
            ) {
                WaMessageTemplateStore.getImtihanSchedule(context)
            } else {
                selectedCategory.defaultScheduleOrTopic
            }
        )
    }
    var customStudentUpdate by remember(selectedCategory) { mutableStateOf("") }
    var customAdditionalNote by remember(selectedCategory) { mutableStateOf("") }
    var customImtihanSchedule by remember(selectedCategory) {
        mutableStateOf(WaMessageTemplateStore.getImtihanSchedule(context))
    }
    var customImtihanTime by remember(selectedCategory) {
        mutableStateOf(WaMessageTemplateStore.getImtihanTime(context))
    }
    var customImtihanSubjects by remember(selectedCategory) {
        mutableStateOf(WaMessageTemplateStore.getImtihanSubjects(context))
    }
    var showImtihanDatePicker by remember { mutableStateOf(false) }
    var showQuickFillFields by remember(selectedCategory) {
        mutableStateOf(
            selectedCategory == WaNotificationCategory.MAKLUMAT_IMTIHAN_SANTRI ||
                selectedCategory == WaNotificationCategory.UJIAN
        )
    }
    var invalidPhoneWarning by remember { mutableStateOf<PhoneValidationResult?>(null) }

    val templatesVersion by WaMessageTemplateStore.templatesVersion.collectAsState()
    var customizedCategoryIds by remember(context, templatesVersion) {
        mutableStateOf(WaMessageTemplateStore.getCustomizedCategoryIds(context))
    }
    var savedNamedTemplates by remember(context, templatesVersion) {
        mutableStateOf(WaMessageTemplateStore.getSavedCustomTemplates(context))
    }
    var savedCategoryBaseText by remember(selectedCategory, templatesVersion) {
        mutableStateOf(
            WaMessageTemplateStore.getCategoryTemplate(context, selectedCategory)
                ?: buildDefaultWaTemplate(selectedCategory)
        )
    }
    var editableTemplateText by remember(selectedCategory) {
        mutableStateOf(savedCategoryBaseText)
    }
    LaunchedEffect(templatesVersion, selectedCategory) {
        val latestBase = WaMessageTemplateStore.getCategoryTemplate(context, selectedCategory)
            ?: buildDefaultWaTemplate(selectedCategory)
        if (editableTemplateText.trim() == savedCategoryBaseText.trim()) {
            editableTemplateText = latestBase
        }
        savedCategoryBaseText = latestBase
    }
    val isCategoryCustomized = selectedCategory.id in customizedCategoryIds
    val hasUnsavedTemplateEdits = editableTemplateText.trim() != savedCategoryBaseText.trim()

    val effectiveStudents = remember(students) {
        students.ifEmpty {
            listOf(
                Student(
                    id = "preview_st",
                    nis = "2026.01.001",
                    nisn = "0091827364",
                    fullName = "Ahmad Fauzan Al-Farisi",
                    nickName = "Fauzan",
                    gender = com.example.data.model.Gender.PUTRA,
                    birthPlaceDate = "Semarang, 12 Mei 2010",
                    address = "Timpik, Susukan, Kab. Semarang",
                    className = "Kelas 2 Wustho",
                    roomName = "Asrama Al-Falah Kamar 1",
                    halaqahGroup = "Halaqah Tahfidz Wustho",
                    guardianId = "grd_preview",
                    guardianName = "Bapak/Ibu Wali Santri",
                    guardianPhone = "0812-3456-7890",
                    guardianRelation = "Wali",
                    entryYear = "2026"
                )
            )
        }
    }

    var selectedStudentIds by remember(effectiveStudents) {
        mutableStateOf(effectiveStudents.map { it.id }.toSet())
    }
    var previewStudentId by remember(effectiveStudents) {
        mutableStateOf(effectiveStudents.first().id)
    }

    val previewStudent = remember(previewStudentId, effectiveStudents) {
        effectiveStudents.find { it.id == previewStudentId } ?: effectiveStudents.first()
    }

    val activePocketTxs = remember(pocketMoneyTransactions) {
        pocketMoneyTransactions.filterActivePocketMoneyCycle()
    }

    val getStudentBalance: (String) -> Long = { stId ->
        val stObj = effectiveStudents.find { it.id == stId }
        computeEffectiveStudentPocketMoneyBalance(stObj, activePocketTxs)
    }

    val getStudentUnpaidInvoice: (String) -> Invoice? = { stId ->
        invoices.find { it.studentId == stId && it.status == InvoiceStatus.BELUM_LUNAS }
    }

    val buildMessageForStudent: (Student) -> String = { st ->
        val repo = runCatching { com.example.data.repository.SimpRepository.getInstance() }.getOrNull()
        val bal = getStudentBalance(st.id)
        val effectiveDailyLimit = repo?.getEffectiveDailySpendingLimitForStudent(st.id, bal)
            ?: st.dailyCanteenSpendingLimit.takeIf { it > 0L }
            ?: 15_000L
        val (effectiveWeeklyLimit, weeklyStatusLabel) = repo?.getEffectiveWeeklySpendingLimitForStudent(st.id)
            ?: (
                com.example.data.model.PocketMoneyControlPolicyConfig.DEFAULT_WEEKLY_SPENDING_LIMIT to
                    com.example.data.model.PocketMoneyControlPolicyConfig.STANDARD_WEEKLY_LIMIT_STATUS_LABEL
                )
        val officerName = repo?.currentUser?.value?.name?.takeIf { it.isNotBlank() }
            ?: "Pengurus Keuangan Santri"
        renderWaMessageTemplate(
            template = editableTemplateText,
            category = selectedCategory,
            student = st,
            walletBalance = bal,
            unpaidInvoice = getStudentUnpaidInvoice(st.id),
            topicOrSchedule = customTopicOrSchedule,
            studentUpdate = customStudentUpdate,
            additionalNote = customAdditionalNote,
            dailyLimit = effectiveDailyLimit,
            officerName = officerName,
            weeklyLimit = effectiveWeeklyLimit,
            weeklyLimitStatusLabel = weeklyStatusLabel,
            imtihanSchedule = customImtihanSchedule,
            imtihanSubjects = customImtihanSubjects,
            imtihanTime = customImtihanTime
        )
    }

    val previewMessage = remember(
        editableTemplateText,
        selectedCategory,
        previewStudent,
        customTopicOrSchedule,
        customStudentUpdate,
        customAdditionalNote,
        customImtihanSchedule,
        customImtihanTime,
        customImtihanSubjects,
        invoices,
        activePocketTxs
    ) {
        buildMessageForStudent(previewStudent)
    }

    val scope = rememberCoroutineScope()
    var activeDialogTab by remember { mutableIntStateOf(0) } // 0: Pesan & Kirim, 1: Salin & API

    val prefs = remember(context) {
        context.getSharedPreferences("simp_wa_gateway_prefs", Context.MODE_PRIVATE)
    }
    val securePrefs = remember(context) {
        getSecureWaPrefs(context)
    }
    var webhookUrl by remember {
        mutableStateOf(prefs.getString("webhook_url", "https://api.fonnte.com/send") ?: "https://api.fonnte.com/send")
    }
    var webhookApiKey by remember {
        val legacyKey = prefs.getString("webhook_api_key", "") ?: ""
        val storedSecureKey = securePrefs?.getString("webhook_api_key", "") ?: ""
        val initial = if (storedSecureKey.isNotBlank()) storedSecureKey else legacyKey
        if (legacyKey.isNotBlank() && securePrefs != null) {
            securePrefs.edit { putString("webhook_api_key", legacyKey) }
            prefs.edit { remove("webhook_api_key") }
        }
        mutableStateOf(initial)
    }
    var showWebhookSection by remember { mutableStateOf(false) }
    var isSendingWebhook by remember { mutableStateOf(false) }
    var webhookProgress by remember { mutableStateOf(0 to 0) }
    var webhookStatusMessage by remember { mutableStateOf<String?>(null) }
    var bulkExportFormat by remember { mutableStateOf("TXT") } // TXT, CSV, JSON

    val chosenStudents = remember(effectiveStudents, selectedStudentIds) {
        effectiveStudents.filter { it.id in selectedStudentIds }
    }

    val generateCombinedText: () -> String = {
        chosenStudents.joinToString("\n\n====================\n\n") { st ->
            buildMessageForStudent(st)
        }
    }

    val generateBulkCsv: () -> String = {
        buildString {
            appendLine("No,NIS,Nama Santri,Kelas,Asrama,Nama Wali,No WhatsApp,Saldo Saku,Tagihan Syahriyah,Naskah Pesan")
            chosenStudents.forEachIndexed { idx, st ->
                val bal = getStudentBalance(st.id)
                val inv = getStudentUnpaidInvoice(st.id)?.remainingBalance ?: 0L
                val msg = buildMessageForStudent(st)
                appendLine(
                    listOf(
                        (idx + 1).toString(),
                        escapeCsvCell(st.nis),
                        escapeCsvCell(st.fullName),
                        escapeCsvCell(st.className),
                        escapeCsvCell(st.roomName),
                        escapeCsvCell(st.guardianName),
                        escapeCsvCell(st.guardianPhone),
                        bal.toString(),
                        inv.toString(),
                        escapeCsvCell(msg)
                    ).joinToString(",")
                )
            }
        }
    }

    val generateBulkJson: () -> String = {
        val array = JSONArray()
        chosenStudents.forEach { st ->
            val bal = getStudentBalance(st.id)
            val inv = getStudentUnpaidInvoice(st.id)?.remainingBalance ?: 0L
            val phone = WhatsAppIntentDispatcher.normalizePhoneNumber(st.guardianPhone)
            val msg = buildMessageForStudent(st)
            array.put(
                JSONObject().apply {
                    put("nis", st.nis)
                    put("studentName", st.fullName)
                    put("className", st.className)
                    put("guardianName", st.guardianName)
                    put("phone", phone)
                    put("pocketBalance", bal)
                    put("unpaidInvoice", inv)
                    put("category", selectedCategory.id)
                    put("message", msg)
                }
            )
        }
        array.toString(2)
    }

    val triggerWebhookBroadcast: () -> Unit = {
        val cleanUrl = webhookUrl.trim()
        val parsedUri = runCatching { URI(cleanUrl) }.getOrNull()
        val isHttpsValid = parsedUri?.scheme.equals("https", ignoreCase = true) && !parsedUri?.host.isNullOrBlank()
        if (chosenStudents.isEmpty()) {
            Toast.makeText(context, "Pilih minimal satu penerima", Toast.LENGTH_SHORT).show()
        } else if (cleanUrl.isBlank()) {
            Toast.makeText(context, "Masukkan URL Webhook", Toast.LENGTH_SHORT).show()
        } else if (!isHttpsValid) {
            Toast.makeText(context, "URL Webhook wajib menggunakan HTTPS yang valid", Toast.LENGTH_LONG).show()
        } else {
            prefs.edit {
                putString("webhook_url", cleanUrl)
                remove("webhook_api_key")
            }
            if (securePrefs != null) {
                securePrefs.edit {
                    putString("webhook_api_key", webhookApiKey.trim())
                }
            } else {
                Log.w(WA_TAG, "EncryptedSharedPreferences unavailable; API key kept in memory only.")
            }

            isSendingWebhook = true
            webhookProgress = 0 to chosenStudents.size
            webhookStatusMessage = "Mengirim..."

            scope.launch(Dispatchers.IO) {
                var successCount = 0
                var failCount = 0

                chosenStudents.forEachIndexed { index, st ->
                    val phone = WhatsAppIntentDispatcher.normalizePhoneNumber(st.guardianPhone)
                    val msg = buildMessageForStudent(st)

                    withContext(Dispatchers.Main) {
                        webhookProgress = (index + 1) to chosenStudents.size
                        webhookStatusMessage = "${index + 1}/${chosenStudents.size}: ${st.fullName}"
                    }

                    val ok = sendSingleWebhookMessage(webhookUrl, webhookApiKey, phone, msg)
                    if (ok) successCount++ else failCount++
                    delay(200)
                }

                withContext(Dispatchers.Main) {
                    isSendingWebhook = false
                    val finalSummary = "Selesai • Sukses: $successCount, Gagal: $failCount"
                    webhookStatusMessage = finalSummary
                    Toast.makeText(context, finalSummary, Toast.LENGTH_LONG).show()
                    if (successCount > 0) {
                        onBroadcastCompleted(successCount)
                    }
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.94f)
                .testTag("bulk_whatsapp_broadcast_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // Header ringkas tanpa subjudul panjang
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Kirim WA Wali",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_bulk_broadcast_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup")
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // 2 Tab sederhana: Pesan & Kirim | Salin & API
                PrimaryTabRow(
                    selectedTabIndex = activeDialogTab,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    contentColor = EmeraldPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                ) {
                    Tab(
                        selected = activeDialogTab == 0,
                        onClick = { activeDialogTab = 0 },
                        text = {
                            Text(
                                text = "Pesan & Kirim",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    )
                    Tab(
                        selected = activeDialogTab == 1,
                        onClick = { activeDialogTab = 1 },
                        text = {
                            Text(
                                text = "Salin & API",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                when (activeDialogTab) {
                    0 -> {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // 1. Satu baris chip kategori (ringkas tanpa 2 baris terpisah)
                            item {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(WaNotificationCategory.entries, key = { it.id }) { cat ->
                                        val isSel = selectedCategory == cat
                                        val isCustom = cat.id in customizedCategoryIds
                                        FilterChip(
                                            selected = isSel,
                                            onClick = { selectedCategory = cat },
                                            leadingIcon = if (cat == WaNotificationCategory.MAKLUMAT_IMTIHAN_SANTRI) {
                                                {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(20.dp)
                                                            .clip(CircleShape)
                                                            .background(Color.White)
                                                            .padding(2.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Image(
                                                            painter = painterResource(id = R.drawable.logo_imtihan),
                                                            contentDescription = "Logo Imtihan Almustaqim",
                                                            contentScale = ContentScale.Fit,
                                                            modifier = Modifier.fillMaxSize()
                                                        )
                                                    }
                                                }
                                            } else null,
                                            label = {
                                                Text(
                                                    text = if (isCustom) "${cat.shortLabel} *" else cat.shortLabel,
                                                    fontSize = 12.sp,
                                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                                )
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = cat.accentColor,
                                                selectedLabelColor = Color.White
                                            ),
                                            modifier = Modifier.testTag("wa_category_${cat.id}")
                                        )
                                    }
                                }
                            }

                            // 2. Editor & Pratinjau Pesan (langsung terlihat utama)
                            item {
                                WaMessageTemplateEditorCard(
                                    selectedCategory = selectedCategory,
                                    editableTemplateText = editableTemplateText,
                                    renderedPreviewMessage = previewMessage,
                                    isCategoryCustomized = isCategoryCustomized,
                                    hasUnsavedEdits = hasUnsavedTemplateEdits,
                                    savedNamedTemplates = savedNamedTemplates,
                                    onTemplateTextChange = { editableTemplateText = it },
                                    onSaveToCategory = {
                                        WaMessageTemplateStore.saveCategoryTemplate(
                                            context = context,
                                            category = selectedCategory,
                                            template = editableTemplateText
                                        )
                                        savedCategoryBaseText = editableTemplateText
                                        customizedCategoryIds = WaMessageTemplateStore.getCustomizedCategoryIds(context)
                                        Toast.makeText(
                                            context,
                                            "Template ${selectedCategory.shortLabel} disimpan",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    onResetToDefault = {
                                        WaMessageTemplateStore.resetCategoryTemplate(context, selectedCategory)
                                        if (selectedCategory == WaNotificationCategory.MAKLUMAT_IMTIHAN_SANTRI ||
                                            selectedCategory == WaNotificationCategory.UJIAN
                                        ) {
                                            WaMessageTemplateStore.resetImtihanDetails(context)
                                            customImtihanSchedule = WaMessageTemplateStore.DEFAULT_IMTIHAN_SCHEDULE
                                            customImtihanTime = WaMessageTemplateStore.DEFAULT_IMTIHAN_TIME
                                            customImtihanSubjects = WaMessageTemplateStore.DEFAULT_IMTIHAN_SUBJECTS
                                            customTopicOrSchedule = WaMessageTemplateStore.DEFAULT_IMTIHAN_SCHEDULE
                                        }
                                        val defaultTpl = buildDefaultWaTemplate(selectedCategory)
                                        savedCategoryBaseText = defaultTpl
                                        editableTemplateText = defaultTpl
                                        customizedCategoryIds = WaMessageTemplateStore.getCustomizedCategoryIds(context)
                                        Toast.makeText(
                                            context,
                                            "Template dikembalikan ke bawaan",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    onSaveNamedTemplate = { name ->
                                        savedNamedTemplates = WaMessageTemplateStore.saveNamedTemplate(
                                            context = context,
                                            name = name,
                                            content = editableTemplateText
                                        )
                                        Toast.makeText(
                                            context,
                                            "Template \"$name\" disimpan",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    onApplyNamedTemplate = { tpl ->
                                        editableTemplateText = tpl.content
                                    },
                                    onDeleteNamedTemplate = { tplId ->
                                        savedNamedTemplates = WaMessageTemplateStore.deleteNamedTemplate(context, tplId)
                                        Toast.makeText(context, "Template dihapus", Toast.LENGTH_SHORT).show()
                                    },
                                    onCopyRenderedPreview = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        clipboard?.setPrimaryClip(
                                            ClipData.newPlainText("Pesan_WA_Wali_Santri", previewMessage)
                                        )
                                        Toast.makeText(context, "Pesan disalin", Toast.LENGTH_SHORT).show()
                                    },
                                    onSendTestToWa = {
                                        WhatsAppIntentDispatcher.sendNotification(
                                            context = context,
                                            phoneNumber = previewStudent.guardianPhone,
                                            message = previewMessage,
                                            chooserTitle = "Kirim Tes ke WhatsApp",
                                            onInvalidPhone = { invalidPhoneWarning = it }
                                        )
                                    }
                                )
                            }

                            // 3. Isi Cepat Opsional (terlipat secara default agar tampilan bersih)
                            item {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .clickable { showQuickFillFields = !showQuickFillFields }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = if (selectedCategory == WaNotificationCategory.MAKLUMAT_IMTIHAN_SANTRI ||
                                                    selectedCategory == WaNotificationCategory.UJIAN
                                                ) {
                                                    "Sesuaikan Tanggal & Detail Imtihan"
                                                } else {
                                                    "Detail Cepat (Opsional)"
                                                },
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Icon(
                                                imageVector = if (showQuickFillFields) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                                contentDescription = if (showQuickFillFields) "Tutup Detail Cepat" else "Buka Detail Cepat",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        AnimatedVisibility(visible = showQuickFillFields) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                val showsImtihanFields =
                                                    selectedCategory == WaNotificationCategory.MAKLUMAT_IMTIHAN_SANTRI ||
                                                        selectedCategory == WaNotificationCategory.UJIAN ||
                                                        editableTemplateText.contains("[JADWAL_IMTIHAN]") ||
                                                        editableTemplateText.contains("[WAKTU_IMTIHAN]") ||
                                                        editableTemplateText.contains("[MATERI_UJIAN]")
                                                if (showsImtihanFields) {
                                                    OutlinedTextField(
                                                        value = customImtihanSchedule,
                                                        onValueChange = { newVal ->
                                                            customImtihanSchedule = newVal
                                                            if (selectedCategory == WaNotificationCategory.UJIAN) {
                                                                customTopicOrSchedule = newVal
                                                            }
                                                            WaMessageTemplateStore.saveImtihanDetails(
                                                                context = context,
                                                                schedule = newVal,
                                                                time = customImtihanTime,
                                                                subjects = customImtihanSubjects
                                                            )
                                                        },
                                                        label = { Text("Hari / Tanggal Pelaksanaan", fontSize = 11.sp) },
                                                        placeholder = { Text(WaMessageTemplateStore.DEFAULT_IMTIHAN_SCHEDULE, fontSize = 11.sp) },
                                                        trailingIcon = {
                                                            IconButton(
                                                                onClick = { showImtihanDatePicker = true },
                                                                modifier = Modifier
                                                                    .size(48.dp)
                                                                    .testTag("wa_pick_imtihan_date_button")
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Default.DateRange,
                                                                    contentDescription = "Pilih tanggal pelaksanaan dari kalender",
                                                                    tint = EmeraldPrimary
                                                                )
                                                            }
                                                        },
                                                        singleLine = true,
                                                        shape = RoundedCornerShape(10.dp),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .testTag("wa_custom_imtihan_schedule_input")
                                                    )
                                                    OutlinedTextField(
                                                        value = customImtihanTime,
                                                        onValueChange = { newVal ->
                                                            customImtihanTime = newVal
                                                            WaMessageTemplateStore.saveImtihanDetails(
                                                                context = context,
                                                                schedule = customImtihanSchedule,
                                                                time = newVal,
                                                                subjects = customImtihanSubjects
                                                            )
                                                        },
                                                        label = { Text("Waktu Pelaksanaan", fontSize = 11.sp) },
                                                        placeholder = { Text(WaMessageTemplateStore.DEFAULT_IMTIHAN_TIME, fontSize = 11.sp) },
                                                        singleLine = true,
                                                        shape = RoundedCornerShape(10.dp),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .testTag("wa_custom_imtihan_time_input")
                                                    )
                                                    OutlinedTextField(
                                                        value = customImtihanSubjects,
                                                        onValueChange = { newVal ->
                                                            customImtihanSubjects = newVal
                                                            WaMessageTemplateStore.saveImtihanDetails(
                                                                context = context,
                                                                schedule = customImtihanSchedule,
                                                                time = customImtihanTime,
                                                                subjects = newVal
                                                            )
                                                        },
                                                        label = { Text("Materi Ujian", fontSize = 11.sp) },
                                                        placeholder = { Text(WaMessageTemplateStore.DEFAULT_IMTIHAN_SUBJECTS, fontSize = 11.sp) },
                                                        singleLine = true,
                                                        shape = RoundedCornerShape(10.dp),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .testTag("wa_custom_imtihan_subjects_input")
                                                    )
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.End
                                                    ) {
                                                        TextButton(
                                                            onClick = {
                                                                WaMessageTemplateStore.resetImtihanDetails(context)
                                                                customImtihanSchedule = WaMessageTemplateStore.DEFAULT_IMTIHAN_SCHEDULE
                                                                customImtihanTime = WaMessageTemplateStore.DEFAULT_IMTIHAN_TIME
                                                                customImtihanSubjects = WaMessageTemplateStore.DEFAULT_IMTIHAN_SUBJECTS
                                                                if (selectedCategory == WaNotificationCategory.UJIAN) {
                                                                    customTopicOrSchedule = WaMessageTemplateStore.DEFAULT_IMTIHAN_SCHEDULE
                                                                }
                                                                Toast.makeText(
                                                                    context,
                                                                    "Jadwal Imtihan dikembalikan ke default",
                                                                    Toast.LENGTH_SHORT
                                                                ).show()
                                                            },
                                                            modifier = Modifier
                                                                .heightIn(min = 48.dp)
                                                                .testTag("wa_reset_imtihan_details_button")
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.Refresh,
                                                                contentDescription = null,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                            Spacer(modifier = Modifier.width(6.dp))
                                                            Text(
                                                                text = "Reset Jadwal Default",
                                                                fontSize = 12.sp,
                                                                fontWeight = FontWeight.SemiBold
                                                            )
                                                        }
                                                    }
                                                }
                                                if (selectedCategory != WaNotificationCategory.MAKLUMAT_IMTIHAN_SANTRI &&
                                                    selectedCategory != WaNotificationCategory.UJIAN
                                                ) {
                                                    OutlinedTextField(
                                                        value = customTopicOrSchedule,
                                                        onValueChange = { customTopicOrSchedule = it },
                                                        label = { Text("Topik / Jadwal", fontSize = 11.sp) },
                                                        singleLine = true,
                                                        shape = RoundedCornerShape(10.dp),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .testTag("wa_custom_topic_input")
                                                    )
                                                }
                                                if (editableTemplateText.contains("{kabar}")) {
                                                    OutlinedTextField(
                                                        value = customStudentUpdate,
                                                        onValueChange = { customStudentUpdate = it },
                                                        label = { Text("Kabar Ananda", fontSize = 11.sp) },
                                                        singleLine = true,
                                                        shape = RoundedCornerShape(10.dp),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .testTag("wa_custom_student_update_input")
                                                    )
                                                }
                                                if (editableTemplateText.contains("{catatan}")) {
                                                    OutlinedTextField(
                                                        value = customAdditionalNote,
                                                        onValueChange = { customAdditionalNote = it },
                                                        label = { Text("Catatan", fontSize = 11.sp) },
                                                        singleLine = true,
                                                        shape = RoundedCornerShape(10.dp),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .testTag("wa_custom_note_input")
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // 4. Daftar Penerima (ringkas)
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Penerima (${selectedStudentIds.size}/${effectiveStudents.size})",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = {
                                            selectedStudentIds = if (selectedStudentIds.size == effectiveStudents.size) {
                                                emptySet()
                                            } else {
                                                effectiveStudents.map { it.id }.toSet()
                                            }
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text(
                                            text = if (selectedStudentIds.size == effectiveStudents.size) "Batal" else "Pilih Semua",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = EmeraldPrimary
                                        )
                                    }
                                }
                            }

                            items(effectiveStudents, key = { it.id }) { st ->
                                val isSelected = st.id in selectedStudentIds
                                val displayPhone = st.guardianPhone.ifBlank { "Belum ada nomor HP" }
                                val personalizedMsg = buildMessageForStudent(st)

                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            previewStudentId = st.id
                                            selectedStudentIds = if (isSelected) selectedStudentIds - st.id else selectedStudentIds + st.id
                                        },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isSelected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                                    ),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) selectedCategory.accentColor.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 6.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = isSelected,
                                            onCheckedChange = { checked ->
                                                previewStudentId = st.id
                                                selectedStudentIds = if (checked) selectedStudentIds + st.id else selectedStudentIds - st.id
                                            }
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = st.fullName,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${st.guardianName.ifBlank { "Wali" }} • $displayPhone",
                                                fontSize = 11.sp,
                                                color = if (st.guardianPhone.isBlank()) StatusError else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                WhatsAppIntentDispatcher.sendNotification(
                                                    context = context,
                                                    phoneNumber = st.guardianPhone,
                                                    message = personalizedMsg,
                                                    chooserTitle = "Kirim WA ke ${st.fullName}",
                                                    onInvalidPhone = { invalidPhoneWarning = it }
                                                )
                                            },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("send_wa_direct_${st.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Send,
                                                contentDescription = "Kirim WA ke ${st.fullName}",
                                                tint = selectedCategory.accentColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        // TAB 1: SALIN MASSAL & WEBHOOK API (ringkas & terstruktur)
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                val formatOptions = listOf("TXT" to "Teks", "CSV" to "CSV", "JSON" to "JSON")
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    formatOptions.forEach { (formatKey, label) ->
                                        val isSelected = bulkExportFormat == formatKey
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = { bulkExportFormat = formatKey },
                                            label = {
                                                Text(
                                                    text = label,
                                                    fontSize = 12.sp,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                    maxLines = 1
                                                )
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = EmeraldPrimary,
                                                selectedLabelColor = Color.White
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("bulk_export_format_${formatKey.lowercase()}")
                                        )
                                    }
                                }
                            }

                            item {
                                val currentExportContent = remember(
                                    bulkExportFormat,
                                    chosenStudents,
                                    selectedCategory,
                                    editableTemplateText,
                                    customTopicOrSchedule,
                                    customStudentUpdate,
                                    customAdditionalNote,
                                    customImtihanSchedule,
                                    customImtihanTime,
                                    customImtihanSubjects
                                ) {
                                    when (bulkExportFormat) {
                                        "CSV" -> generateBulkCsv()
                                        "JSON" -> generateBulkJson()
                                        else -> generateCombinedText()
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = currentExportContent.take(1200) +
                                            if (currentExportContent.length > 1200) "\n..." else "",
                                        fontSize = 11.sp,
                                        lineHeight = 16.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            // Webhook API terlipat secara default
                            item {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .clickable { showWebhookSection = !showWebhookSection }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Webhook API (Opsional)",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Icon(
                                                imageVector = if (showWebhookSection) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                                contentDescription = "Pengaturan Webhook",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        AnimatedVisibility(visible = showWebhookSection) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                OutlinedTextField(
                                                    value = webhookUrl,
                                                    onValueChange = { webhookUrl = it },
                                                    label = { Text("URL Webhook", fontSize = 11.sp) },
                                                    singleLine = true,
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                                OutlinedTextField(
                                                    value = webhookApiKey,
                                                    onValueChange = { webhookApiKey = it },
                                                    label = { Text("API Token", fontSize = 11.sp) },
                                                    singleLine = true,
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                )

                                                if (isSendingWebhook || webhookStatusMessage != null) {
                                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                        if (isSendingWebhook) {
                                                            LinearProgressIndicator(
                                                                progress = {
                                                                    if (webhookProgress.second > 0) {
                                                                        webhookProgress.first.toFloat() / webhookProgress.second.toFloat()
                                                                    } else 0f
                                                                },
                                                                modifier = Modifier.fillMaxWidth()
                                                            )
                                                        }
                                                        Text(
                                                            text = webhookStatusMessage.orEmpty(),
                                                            fontSize = 11.sp,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }

                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    OutlinedButton(
                                                        onClick = {
                                                            prefs.edit {
                                                                putString("webhook_url", webhookUrl)
                                                                putString("webhook_api_key", webhookApiKey)
                                                            }
                                                            Toast.makeText(context, "Setelan disimpan", Toast.LENGTH_SHORT).show()
                                                        },
                                                        shape = RoundedCornerShape(10.dp),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .heightIn(min = 48.dp)
                                                    ) {
                                                        Text("Simpan", fontSize = 12.sp)
                                                    }
                                                    Button(
                                                        onClick = triggerWebhookBroadcast,
                                                        enabled = !isSendingWebhook && chosenStudents.isNotEmpty() && webhookUrl.isNotBlank(),
                                                        colors = ButtonDefaults.buttonColors(containerColor = DanaBlue),
                                                        shape = RoundedCornerShape(10.dp),
                                                        modifier = Modifier
                                                            .weight(1.3f)
                                                            .heightIn(min = 48.dp)
                                                    ) {
                                                        Text(
                                                            text = if (isSendingWebhook) "Mengirim..." else "Kirim (${chosenStudents.size})",
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Bottom Action Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val combinedMessages = generateCombinedText()
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(ClipData.newPlainText("Broadcast_WA_SIMP", combinedMessages))
                            Toast.makeText(
                                context,
                                "${chosenStudents.size} pesan disalin",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        enabled = selectedStudentIds.isNotEmpty(),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Salin",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    if (activeDialogTab == 1) {
                        Button(
                            onClick = {
                                val content = when (bulkExportFormat) {
                                    "CSV" -> generateBulkCsv()
                                    "JSON" -> generateBulkJson()
                                    else -> generateCombinedText()
                                }
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("Broadcast_$bulkExportFormat", content))
                                Toast.makeText(
                                    context,
                                    "Format $bulkExportFormat disalin",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            enabled = selectedStudentIds.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Salin $bulkExportFormat",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        }
                    } else {
                        Button(
                            onClick = {
                                if (chosenStudents.isNotEmpty()) {
                                    val firstSt = chosenStudents.first()
                                    val msg = buildMessageForStudent(firstSt)
                                    val sent = WhatsAppIntentDispatcher.sendNotification(
                                        context = context,
                                        phoneNumber = firstSt.guardianPhone,
                                        message = msg,
                                        chooserTitle = "Kirim WA Wali (${firstSt.fullName})",
                                        onInvalidPhone = { invalidPhoneWarning = it }
                                    )
                                    if (sent) {
                                        onBroadcastCompleted(chosenStudents.size)
                                    }
                                }
                            },
                            enabled = selectedStudentIds.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .heightIn(min = 48.dp)
                                .testTag("confirm_bulk_broadcast_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Kirim WA (${selectedStudentIds.size})",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }

    if (showImtihanDatePicker) {
        val dateRangePickerState = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { showImtihanDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val startMillis = dateRangePickerState.selectedStartDateMillis
                        if (startMillis != null) {
                            val formatted = WaMessageTemplateStore.formatIndonesianImtihanDateRange(
                                startUtcMillis = startMillis,
                                endUtcMillis = dateRangePickerState.selectedEndDateMillis
                            )
                            customImtihanSchedule = formatted
                            if (selectedCategory == WaNotificationCategory.UJIAN) {
                                customTopicOrSchedule = formatted
                            }
                            WaMessageTemplateStore.saveImtihanDetails(
                                context = context,
                                schedule = formatted,
                                time = customImtihanTime,
                                subjects = customImtihanSubjects
                            )
                        }
                        showImtihanDatePicker = false
                    },
                    enabled = dateRangePickerState.selectedStartDateMillis != null,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Terapkan")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showImtihanDatePicker = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Batal")
                }
            }
        ) {
            DateRangePicker(
                state = dateRangePickerState,
                title = {
                    Text(
                        text = "Pilih Tanggal Pelaksanaan Imtihan",
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                    )
                },
                showModeToggle = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
            )
        }
    }

    invalidPhoneWarning?.let { warning ->
        WhatsAppInvalidPhoneWarningDialog(
            warning = warning,
            onDismiss = { invalidPhoneWarning = null }
        )
    }
}

fun buildPolitePesantrenWhatsAppMessage(
    category: WaNotificationCategory,
    student: Student,
    walletBalance: Long,
    unpaidInvoice: Invoice?,
    topicOrSchedule: String,
    studentUpdate: String = "",
    additionalNote: String = "",
    imtihanSchedule: String? = null,
    imtihanSubjects: String? = null,
    imtihanTime: String? = null
): String {
    return renderWaMessageTemplate(
        template = buildDefaultWaTemplate(category),
        category = category,
        student = student,
        walletBalance = walletBalance,
        unpaidInvoice = unpaidInvoice,
        topicOrSchedule = topicOrSchedule,
        studentUpdate = studentUpdate,
        additionalNote = additionalNote,
        imtihanSchedule = imtihanSchedule,
        imtihanSubjects = imtihanSubjects,
        imtihanTime = imtihanTime
    )
}

private fun sendSingleWebhookMessage(
    endpointUrl: String,
    apiKey: String,
    targetPhone: String,
    message: String
): Boolean {
    var conn: HttpURLConnection? = null
    return try {
        val parsedUri = URI(endpointUrl.trim())
        if (!parsedUri.scheme.equals("https", ignoreCase = true) || parsedUri.host.isNullOrBlank()) {
            Log.w(WA_TAG, "Blocked non-HTTPS or invalid webhook URL")
            return false
        }
        val url = URL(endpointUrl.trim())
        conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
            val trimmedKey = apiKey.trim()
            if (trimmedKey.isNotEmpty()) {
                setRequestProperty("Authorization", "Bearer $trimmedKey")
            }
            doOutput = true
            instanceFollowRedirects = false
            connectTimeout = 10000
            readTimeout = 10000
        }

        val jsonBody = JSONObject().apply {
            put("target", targetPhone)
            put("phone", targetPhone)
            put("number", targetPhone)
            put("receiver", targetPhone)
            put("message", message)
            put("text", message)
        }.toString()

        conn.outputStream.use { os ->
            os.write(jsonBody.toByteArray(Charsets.UTF_8))
        }

        val code = conn.responseCode
        val ok = code in 200..299
        if (!ok) {
            Log.w(WA_TAG, "Webhook broadcast failed with HTTP $code")
        }
        ok
    } catch (e: Exception) {
        Log.w(WA_TAG, "Webhook broadcast request error", e)
        false
    } finally {
        conn?.disconnect()
    }
}
