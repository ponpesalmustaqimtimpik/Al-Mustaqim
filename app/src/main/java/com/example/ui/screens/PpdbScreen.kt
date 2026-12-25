package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.*
import com.example.data.repository.PpdbRepository
import com.example.data.repository.UnifiedCloudConfig
import com.example.data.repository.SimpRepository
import com.example.ui.components.PesantrenKopSuratHeader
import com.example.ui.theme.*
import com.example.util.WhatsAppIntentDispatcher
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale
import java.util.UUID

private val idLocale = Locale.forLanguageTag("id-ID")
private fun formatRupiah(amount: Long): String {
    return "Rp " + NumberFormat.getNumberInstance(idLocale).format(amount)
}

private fun launchDialer(context: Context, rawPhone: String) {
    try {
        val clean = rawPhone.replace(Regex("[^0-9+]"), "")
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean")).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(context, "Tidak dapat membuka panggilan telepon: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}

private fun launchEmailClient(
    context: Context,
    emailAddress: String,
    subject: String = "Informasi PPDB MTsT Al-Mustaqim 2026/2027"
) {
    try {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$emailAddress")).apply {
            putExtra(Intent.EXTRA_SUBJECT, subject)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(context, "Tidak dapat membuka aplikasi email: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}

/**
 * Layar Penerimaan Peserta Didik Baru (PPDB) Pondok Pesantren MTsT Al-Mustaqim.
 * Menyediakan:
 * 1. Manajemen & Data Pendaftar (Panitia PPDB)
 * 2. Formulir Pendaftaran Santri Baru (Online / Offline)
 * 3. Portal Cek Status Pendaftaran Mandiri
 * 4. Informasi Alur, Syarat & Rincian Biaya Masuk
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PpdbScreen(
    currentUser: UserProfile,
    ppdbRepository: PpdbRepository,
    simpRepository: SimpRepository,
    onNavigateBack: () -> Unit = {},
    initialTabIndex: Int = 0,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val applicants by ppdbRepository.applicants.collectAsState()

    var selectedSubTab by remember { mutableIntStateOf(initialTabIndex.coerceIn(0, 3)) }

    // Dialog states
    var applicantForEvaluation by remember { mutableStateOf<PpdbApplicant?>(null) }
    var applicantForCard by remember { mutableStateOf<PpdbApplicant?>(null) }
    var applicantForAdmission by remember { mutableStateOf<PpdbApplicant?>(null) }
    var applicantToDelete by remember { mutableStateOf<PpdbApplicant?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("ppdb_screen")
    ) {
        // Kop Surat Resmi Pesantren Al-Mustaqim
        PesantrenKopSuratHeader(showBottomDivider = true)

        // Banner Judul PPDB
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "PENERIMAAN PESERTA DIDIK BARU (PPDB)",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = GoldAccent,
                            letterSpacing = 0.5.sp
                        )
                        Text(
                            text = "Tahun Ajaran 2026/2027 • MTsT Al-Mustaqim Susukan",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = EmeraldPrimary.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = "Gelombang I Aktif",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Sub-Tabs Bar
                val subTabs = listOf(
                    "Data Pendaftar",
                    "Formulir Baru",
                    "Cek Status",
                    "Info & Biaya"
                )
                PrimaryTabRow(
                    selectedTabIndex = selectedSubTab,
                    containerColor = Color.Transparent,
                    contentColor = GoldAccent,
                    divider = {}
                ) {
                    subTabs.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedSubTab == index,
                            onClick = { selectedSubTab = index },
                            text = {
                                Text(
                                    text = title,
                                    fontSize = 12.sp,
                                    fontWeight = if (selectedSubTab == index) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            icon = {
                                when (index) {
                                    0 -> Icon(Icons.Default.People, contentDescription = null, modifier = Modifier.size(18.dp))
                                    1 -> Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                    2 -> Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                    else -> Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            },
                            modifier = Modifier.testTag("ppdb_subtab_$index")
                        )
                    }
                }
            }
        }

        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        // Konten Tab
        Box(modifier = Modifier.fillMaxSize()) {
            when (selectedSubTab) {
                0 -> PpdbApplicantsListTab(
                    applicants = applicants,
                    summary = ppdbRepository.getStatisticSummary(),
                    onOpenForm = { selectedSubTab = 1 },
                    onEvaluateClick = { applicantForEvaluation = it },
                    onViewCardClick = { applicantForCard = it },
                    onAdmitClick = { applicantForAdmission = it },
                    onDeleteClick = { applicantToDelete = it },
                    onSendWhatsApp = { applicant, mode ->
                        val text = when (mode) {
                            "receipt" -> ppdbRepository.formatWhatsAppRegistrationReceipt(applicant)
                            "invitation" -> ppdbRepository.formatWhatsAppInvitationTest(applicant)
                            "graduation" -> ppdbRepository.formatWhatsAppGraduationAnnouncement(applicant)
                            else -> ppdbRepository.formatWhatsAppRegistrationReceipt(applicant)
                        }
                        WhatsAppIntentDispatcher.sendNotification(context, applicant.guardianPhone, text)
                    }
                )
                1 -> PpdbRegistrationFormTab(
                    ppdbRepository = ppdbRepository,
                    onRegistrationSuccess = { registered ->
                        Toast.makeText(context, "Pendaftaran berhasil! No. Registrasi: ${registered.registrationNumber}", Toast.LENGTH_LONG).show()
                        applicantForCard = registered
                        selectedSubTab = 0
                    }
                )
                2 -> PpdbStatusTrackingTab(
                    ppdbRepository = ppdbRepository,
                    onSendWhatsAppToPanitia = { applicant ->
                        val text = "Assalamu'alaikum Panitia PPDB Al-Mustaqim, saya wali dari calon santri *${applicant.fullName}* (No. Registrasi: *${applicant.registrationNumber}*). Ingin konfirmasi kelanjutan pendaftaran. Terima kasih."
                        WhatsAppIntentDispatcher.sendNotification(context, "0857-0022-0282", text)
                    }
                )
                3 -> PpdbInformationAndFeesTab(
                    onOpenRegistration = { selectedSubTab = 1 },
                    onContactPanitia = { phone ->
                        val text = "Assalamu'alaikum Panitia PPDB Al-Mustaqim, mohon informasi pendaftaran santri baru T.A. 2026/2027. Terima kasih."
                        WhatsAppIntentDispatcher.sendNotification(context, phone, text)
                    }
                )
            }
        }
    }

    // Modal Dialog Penilaian Seleksi
    applicantForEvaluation?.let { applicant ->
        PpdbEvaluationDialog(
            applicant = applicant,
            onDismiss = { applicantForEvaluation = null },
            onSave = { quran, islamic, interview, notes, schedule, location, status ->
                coroutineScope.launch {
                    ppdbRepository.updateScores(applicant.id, quran, islamic, interview, notes)
                    if (schedule.isNotBlank()) {
                        ppdbRepository.setTestSchedule(applicant.id, schedule, location)
                    }
                    if (status != applicant.status) {
                        ppdbRepository.updateStatus(applicant.id, status, notes)
                    }
                    applicantForEvaluation = null
                    Toast.makeText(context, "Data seleksi berhasil disimpan!", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    // Modal Dialog Kartu Pendaftaran Digital
    applicantForCard?.let { applicant ->
        PpdbRegistrationCardDialog(
            applicant = applicant,
            onDismiss = { applicantForCard = null },
            onShareWhatsApp = {
                val receipt = ppdbRepository.formatWhatsAppRegistrationReceipt(applicant)
                WhatsAppIntentDispatcher.sendNotification(context, applicant.guardianPhone, receipt)
            }
        )
    }

    // Modal Dialog Konfirmasi Penerimaan & Konversi ke Database Santri
    applicantForAdmission?.let { applicant ->
        PpdbDirectAdmissionDialog(
            applicant = applicant,
            onDismiss = { applicantForAdmission = null },
            onConfirmAdmission = {
                coroutineScope.launch {
                    val result = ppdbRepository.convertToActiveStudent(applicant.id, simpRepository)
                    result.fold(
                        onSuccess = { newStudent ->
                            Toast.makeText(
                                context,
                                "Alhamdulillah! ${newStudent.fullName} resmi terdaftar sebagai santri aktif dengan NIS: ${newStudent.nis}",
                                Toast.LENGTH_LONG
                            ).show()
                            applicantForAdmission = null
                        },
                        onFailure = { ex ->
                            Toast.makeText(context, "Gagal memproses santri: ${ex.message}", Toast.LENGTH_LONG).show()
                        }
                    )
                }
            }
        )
    }

    // Dialog Konfirmasi Hapus
    applicantToDelete?.let { applicant ->
        AlertDialog(
            onDismissRequest = { applicantToDelete = null },
            title = { Text("Hapus Calon Santri?") },
            text = { Text("Apakah Anda yakin ingin menghapus data pendaftaran ananda ${applicant.fullName} (${applicant.registrationNumber})?") },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            ppdbRepository.deleteApplicant(applicant.id)
                            applicantToDelete = null
                            Toast.makeText(context, "Data berhasil dihapus.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError)
                ) {
                    Text("Hapus", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { applicantToDelete = null }) {
                    Text("Batal")
                }
            }
        )
    }
}

// =========================================================================
// TAB 0: DAFTAR & MANAJEMEN PENDAFTAR (PANITIA PPDB)
// =========================================================================

@Composable
private fun PpdbApplicantsListTab(
    applicants: List<PpdbApplicant>,
    summary: PpdbStatisticSummary,
    onOpenForm: () -> Unit,
    onEvaluateClick: (PpdbApplicant) -> Unit,
    onViewCardClick: (PpdbApplicant) -> Unit,
    onAdmitClick: (PpdbApplicant) -> Unit,
    onDeleteClick: (PpdbApplicant) -> Unit,
    onSendWhatsApp: (PpdbApplicant, String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedStatusFilter by remember { mutableStateOf<PpdbStatus?>(null) }
    var selectedGenderFilter by remember { mutableStateOf<Gender?>(null) }

    val filteredApplicants = remember(applicants, searchQuery, selectedStatusFilter, selectedGenderFilter) {
        applicants.filter { applicant ->
            val matchesSearch = if (searchQuery.isBlank()) true else {
                val q = searchQuery.trim().lowercase(Locale.ROOT)
                applicant.fullName.lowercase(Locale.ROOT).contains(q) ||
                        applicant.registrationNumber.lowercase(Locale.ROOT).contains(q) ||
                        applicant.schoolOrigin.lowercase(Locale.ROOT).contains(q) ||
                        applicant.guardianName.lowercase(Locale.ROOT).contains(q) ||
                        applicant.guardianPhone.contains(q)
            }
            val matchesStatus = selectedStatusFilter == null || applicant.status == selectedStatusFilter
            val matchesGender = selectedGenderFilter == null || applicant.gender == selectedGenderFilter
            matchesSearch && matchesStatus && matchesGender
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 80.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Quick Statistics Cards
        item(key = "stats") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PpdbStatBadge(
                    label = "Total Pendaftar",
                    count = summary.totalApplicants.toString(),
                    color = GoldAccent,
                    modifier = Modifier.weight(1f)
                )
                PpdbStatBadge(
                    label = "Putra / Putri",
                    count = "${summary.putraCount} / ${summary.putriCount}",
                    color = DanaBlue,
                    modifier = Modifier.weight(1f)
                )
                PpdbStatBadge(
                    label = "Lulus / Diterima",
                    count = summary.passedCount.toString(),
                    color = EmeraldPrimary,
                    modifier = Modifier.weight(1f)
                )
                PpdbStatBadge(
                    label = "Verifikasi",
                    count = summary.pendingVerificationCount.toString(),
                    color = CyberOrangePrimary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Action Bar (+ Pendaftaran & Search)
        item(key = "search_and_actions") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Cari pendaftar, no. reg, wali...", fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = GoldAccent) },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Hapus pencarian", modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ppdb_search_input")
                    )

                    Button(
                        onClick = onOpenForm,
                        colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = PitchBlackBackground),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("ppdb_add_applicant_button")
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Daftar", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    }
                }

                // Filter Status Scrollable Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedStatusFilter == null && selectedGenderFilter == null,
                        onClick = {
                            selectedStatusFilter = null
                            selectedGenderFilter = null
                        },
                        label = { Text("Semua (${applicants.size})", fontSize = 11.sp) },
                        shape = RoundedCornerShape(16.dp)
                    )

                    FilterChip(
                        selected = selectedGenderFilter == Gender.PUTRA,
                        onClick = { selectedGenderFilter = if (selectedGenderFilter == Gender.PUTRA) null else Gender.PUTRA },
                        label = { Text("Santriwan", fontSize = 11.sp) },
                        shape = RoundedCornerShape(16.dp)
                    )

                    FilterChip(
                        selected = selectedGenderFilter == Gender.PUTRI,
                        onClick = { selectedGenderFilter = if (selectedGenderFilter == Gender.PUTRI) null else Gender.PUTRI },
                        label = { Text("Santriwati", fontSize = 11.sp) },
                        shape = RoundedCornerShape(16.dp)
                    )

                    PpdbStatus.entries.forEach { status ->
                        val count = applicants.count { it.status == status }
                        FilterChip(
                            selected = selectedStatusFilter == status,
                            onClick = { selectedStatusFilter = if (selectedStatusFilter == status) null else status },
                            label = { Text("${status.label} ($count)", fontSize = 11.sp) },
                            shape = RoundedCornerShape(16.dp)
                        )
                    }
                }
            }
        }

        // List Calon Santri Cards
        if (filteredApplicants.isEmpty()) {
            item(key = "empty_state") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.SearchOff,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Tidak ada calon santri yang sesuai filter.",
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Gunakan kata kunci lain atau tambahkan pendaftar baru.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredApplicants, key = { it.id }) { applicant ->
                PpdbApplicantCard(
                    applicant = applicant,
                    onEvaluateClick = { onEvaluateClick(applicant) },
                    onViewCardClick = { onViewCardClick(applicant) },
                    onAdmitClick = { onAdmitClick(applicant) },
                    onDeleteClick = { onDeleteClick(applicant) },
                    onSendWhatsApp = { mode -> onSendWhatsApp(applicant, mode) }
                )
            }
        }
    }
}

@Composable
private fun PpdbStatBadge(
    label: String,
    count: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count,
                fontSize = 15.sp,
                fontWeight = FontWeight.Black,
                color = color
            )
            Text(
                text = label,
                fontSize = 9.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PpdbApplicantCard(
    applicant: PpdbApplicant,
    onEvaluateClick: () -> Unit,
    onViewCardClick: () -> Unit,
    onAdmitClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onSendWhatsApp: (String) -> Unit
) {
    val statusColor = when (applicant.status) {
        PpdbStatus.MENUNGGU_VERIFIKASI -> CyberOrangePrimary
        PpdbStatus.TERVERIFIKASI -> DanaBlue
        PpdbStatus.JADWAL_TES -> Color(0xFFC084FC)
        PpdbStatus.LULUS_SELEKSI -> EmeraldPrimary
        PpdbStatus.TIDAK_LULUS -> StatusError
        PpdbStatus.DAFTAR_ULANG -> GoldAccent
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ppdb_card_${applicant.registrationNumber}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header Card: No. Registrasi, Tanggal & Status Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = GoldAccent.copy(alpha = 0.15f),
                        border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.7f))
                    ) {
                        Text(
                            text = applicant.registrationNumber,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = GoldAccent,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "• ${applicant.registeredAt}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = statusColor.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = applicant.status.label,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Nama Calon Santri & Gender Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = applicant.fullName,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (applicant.gender == Gender.PUTRI) Color(0xFFF472B6).copy(alpha = 0.2f) else DanaBlue.copy(alpha = 0.2f)
                ) {
                    Text(
                        text = applicant.gender.label,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (applicant.gender == Gender.PUTRI) Color(0xFFF472B6) else DanaBlue,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Program & Jalur
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = applicant.chosenProgram.title,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = applicant.track.badgeLabel,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Asal Sekolah & Data Wali
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (applicant.schoolOrigin.isNotBlank()) {
                    Text(
                        text = "🏫 Asal Sekolah: ${applicant.schoolOrigin}",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "👤 Wali: ${applicant.guardianName} (${applicant.guardianRelation}) • WA: ${applicant.guardianPhone}",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (applicant.testSchedule.isNotBlank()) {
                    Text(
                        text = "📅 Jadwal Tes: ${applicant.testSchedule}",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFC084FC)
                    )
                }
                if (applicant.scoreQuran > 0.0 || applicant.finalSelectionScore > 0.0) {
                    Text(
                        text = "⭐ Skor Seleksi: ${applicant.finalSelectionScore} (Al-Qur'an: ${applicant.scoreQuran}, Agama: ${applicant.scoreIslamicKnowledge})",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = GoldAccent
                    )
                }
                if (applicant.isTransferredToActiveStudent) {
                    Text(
                        text = "✅ Resmi Terdaftar Sebagai Santri Aktif Pesantren",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary
                    )
                }

                // Status Kelengkapan Berkas Persyaratan
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "📁 Berkas Persyaratan:",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = if (applicant.isAllMandatoryDocumentsUploaded) EmeraldPrimary.copy(alpha = 0.15f) else CyberOrangePrimary.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = if (applicant.isAllMandatoryDocumentsUploaded) "✅ Berkas Wajib Lengkap (5/5)" else "⚠️ ${applicant.uploadedMandatoryCount}/5 Berkas Wajib",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (applicant.isAllMandatoryDocumentsUploaded) EmeraldPrimary else CyberOrangePrimary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Tombol WhatsApp
                    OutlinedButton(
                        onClick = {
                            val mode = when (applicant.status) {
                                PpdbStatus.JADWAL_TES -> "invitation"
                                PpdbStatus.LULUS_SELEKSI, PpdbStatus.DAFTAR_ULANG -> "graduation"
                                else -> "receipt"
                            }
                            onSendWhatsApp(mode)
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("ppdb_wa_button_${applicant.registrationNumber}")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("WhatsApp", fontSize = 11.sp, color = EmeraldPrimary)
                    }

                    // Tombol Kartu
                    OutlinedButton(
                        onClick = onViewCardClick,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.Badge, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Kartu", fontSize = 11.sp)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Tombol Nilai / Verifikasi
                    Button(
                        onClick = onEvaluateClick,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("ppdb_evaluate_button_${applicant.registrationNumber}")
                    ) {
                        Text("Verifikasi & Nilai", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSecondaryContainer, fontWeight = FontWeight.Bold)
                    }

                    // Jika Lulus & Belum ditransfer -> Tombol Terima Jadi Santri
                    if (applicant.status == PpdbStatus.LULUS_SELEKSI && !applicant.isTransferredToActiveStudent) {
                        Button(
                            onClick = onAdmitClick,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = Color.White),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.testTag("ppdb_admit_student_button_${applicant.registrationNumber}")
                        ) {
                            Icon(Icons.Default.School, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Terima Santri", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus", tint = StatusError.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

// =========================================================================
// TAB 1: FORMULIR PENDAFTARAN SANTRI BARU (ONLINE / OFFLINE)
// =========================================================================

@Composable
private fun PpdbRegistrationFormTab(
    ppdbRepository: PpdbRepository,
    onRegistrationSuccess: (PpdbApplicant) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var fullName by remember { mutableStateOf("") }
    var nickName by remember { mutableStateOf("") }
    var selectedGender by remember { mutableStateOf(Gender.PUTRA) }
    var nisn by remember { mutableStateOf("") }
    var nik by remember { mutableStateOf("") }
    var birthPlace by remember { mutableStateOf("Semarang") }
    var birthDate by remember { mutableStateOf("15 Jan 2013") }
    var schoolOrigin by remember { mutableStateOf("") }
    var selectedProgram by remember { mutableStateOf(PpdbProgram.MTST_TAHFIDZ) }
    var selectedTrack by remember { mutableStateOf(PpdbTrack.REGULER) }
    var selectedWave by remember { mutableStateOf(PpdbWave.GELOMBANG_1) }

    var guardianName by remember { mutableStateOf("") }
    var guardianRelation by remember { mutableStateOf("Ayah") }
    var guardianPhone by remember { mutableStateOf("") }
    var guardianJob by remember { mutableStateOf("") }
    var fullAddress by remember { mutableStateOf("") }
    var medicalHistory by remember { mutableStateOf("Sehat wal afiat") }

    // State Berkas Persyaratan (URIs)
    var kkUri by remember { mutableStateOf("") }
    var aktaUri by remember { mutableStateOf("") }
    var photoUri by remember { mutableStateOf("") }
    var ijazahOrSklUri by remember { mutableStateOf("") }
    var suratSehatUri by remember { mutableStateOf("") }
    var sertifikatOrSktmUri by remember { mutableStateOf("") }

    var activePickingDocType by remember { mutableStateOf<PpdbDocumentType?>(null) }
    var previewDocData by remember { mutableStateOf<Pair<String, PpdbDocumentType>?>(null) }
    val tempApplicantId = remember { "temp_" + UUID.randomUUID().toString().take(8) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        val pickedUri = uri ?: return@rememberLauncherForActivityResult
        val docType = activePickingDocType ?: return@rememberLauncherForActivityResult
        coroutineScope.launch {
            val savedPath = ppdbRepository.saveDocumentFile(tempApplicantId, docType, pickedUri)
            when (docType) {
                PpdbDocumentType.KARTU_KELUARGA -> kkUri = savedPath
                PpdbDocumentType.AKTA_KELAHIRAN -> aktaUri = savedPath
                PpdbDocumentType.PAS_FOTO -> photoUri = savedPath
                PpdbDocumentType.IJAZAH_SKL -> ijazahOrSklUri = savedPath
                PpdbDocumentType.SURAT_SEHAT -> suratSehatUri = savedPath
                PpdbDocumentType.SERTIFIKAT_ATAU_SKTM -> sertifikatOrSktmUri = savedPath
            }
            Toast.makeText(context, "Berkas ${docType.title} berhasil diunggah!", Toast.LENGTH_SHORT).show()
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val pickedUri = uri ?: return@rememberLauncherForActivityResult
        val docType = activePickingDocType ?: return@rememberLauncherForActivityResult
        coroutineScope.launch {
            val savedPath = ppdbRepository.saveDocumentFile(tempApplicantId, docType, pickedUri)
            when (docType) {
                PpdbDocumentType.KARTU_KELUARGA -> kkUri = savedPath
                PpdbDocumentType.AKTA_KELAHIRAN -> aktaUri = savedPath
                PpdbDocumentType.PAS_FOTO -> photoUri = savedPath
                PpdbDocumentType.IJAZAH_SKL -> ijazahOrSklUri = savedPath
                PpdbDocumentType.SURAT_SEHAT -> suratSehatUri = savedPath
                PpdbDocumentType.SERTIFIKAT_ATAU_SKTM -> sertifikatOrSktmUri = savedPath
            }
            Toast.makeText(context, "Dokumen ${docType.title} berhasil diunggah!", Toast.LENGTH_SHORT).show()
        }
    }

    fun pickImageFor(type: PpdbDocumentType) {
        activePickingDocType = type
        photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    fun pickDocumentFor(type: PpdbDocumentType) {
        activePickingDocType = type
        filePickerLauncher.launch("*/*")
    }

    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun submitRegistration() {
        focusManager.clearFocus()
        keyboardController?.hide()
        errorMessage = null

        if (fullName.isBlank()) {
            errorMessage = "Harap masukkan Nama Lengkap Calon Santri."
            return
        }
        if (guardianName.isBlank()) {
            errorMessage = "Harap masukkan Nama Lengkap Orang Tua / Wali."
            return
        }
        if (guardianPhone.isBlank() || guardianPhone.length < 9) {
            errorMessage = "Harap masukkan Nomor WhatsApp Wali yang valid (minimal 10 digit)."
            return
        }

        isSubmitting = true
        coroutineScope.launch {
            val applicant = PpdbApplicant(
                registrationNumber = ppdbRepository.generateNextRegistrationNumber(),
                fullName = fullName.trim(),
                nickName = nickName.trim(),
                gender = selectedGender,
                nisn = nisn.trim(),
                nik = nik.trim(),
                birthPlace = birthPlace.trim(),
                birthDate = birthDate.trim(),
                schoolOrigin = schoolOrigin.trim(),
                chosenProgram = selectedProgram,
                track = selectedTrack,
                wave = selectedWave,
                guardianName = guardianName.trim(),
                guardianRelation = guardianRelation.trim(),
                guardianPhone = guardianPhone.trim(),
                guardianJob = guardianJob.trim(),
                fullAddress = fullAddress.trim(),
                medicalHistory = medicalHistory.trim(),
                hasKk = kkUri.isNotBlank(),
                hasAkta = aktaUri.isNotBlank(),
                hasIjazahOrSkl = ijazahOrSklUri.isNotBlank(),
                hasPhoto = photoUri.isNotBlank(),
                hasSuratSehat = suratSehatUri.isNotBlank(),
                kkUri = kkUri,
                aktaUri = aktaUri,
                photoUri = photoUri,
                ijazahOrSklUri = ijazahOrSklUri,
                suratSehatUri = suratSehatUri,
                sertifikatOrSktmUri = sertifikatOrSktmUri,
                status = PpdbStatus.MENUNGGU_VERIFIKASI
            )

            val result = ppdbRepository.registerApplicant(applicant)
            result.fold(
                onSuccess = { registered ->
                    isSubmitting = false
                    onRegistrationSuccess(registered)
                },
                onFailure = { ex ->
                    isSubmitting = false
                    errorMessage = ex.message ?: "Gagal menyimpan pendaftaran."
                }
            )
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("ppdb_form_column"),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Formulir Pendaftaran Santri Baru",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = GoldAccent
            )
            Text(
                text = "Isi data calon santri dan orang tua/wali dengan benar untuk keperluan verifikasi dan ujian seleksi.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        errorMessage?.let { error ->
            item {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = StatusErrorContainer,
                    border = BorderStroke(1.dp, StatusError.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = error,
                        color = TextBoneWhite,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        // Section 1: Data Calon Santri
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "1. Data Calon Santri",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = EmeraldPrimary
                    )

                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text("Nama Lengkap Calon Santri *") },
                        placeholder = { Text("Contoh: Muhammad Al-Fatih") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("ppdb_input_fullname")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = nickName,
                            onValueChange = { nickName = it },
                            label = { Text("Panggilan") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )

                        // Pilihan Gender
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Jenis Kelamin *", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                FilterChip(
                                    selected = selectedGender == Gender.PUTRA,
                                    onClick = { selectedGender = Gender.PUTRA },
                                    label = { Text("Putra", fontSize = 11.sp) }
                                )
                                FilterChip(
                                    selected = selectedGender == Gender.PUTRI,
                                    onClick = { selectedGender = Gender.PUTRI },
                                    label = { Text("Putri", fontSize = 11.sp) }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = nisn,
                            onValueChange = { nisn = it },
                            label = { Text("NISN (10 Digit)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = nik,
                            onValueChange = { nik = it },
                            label = { Text("NIK Santri (16 Digit)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = birthPlace,
                            onValueChange = { birthPlace = it },
                            label = { Text("Tempat Lahir") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = birthDate,
                            onValueChange = { birthDate = it },
                            label = { Text("Tanggal Lahir") },
                            placeholder = { Text("15 Jan 2013") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = schoolOrigin,
                        onValueChange = { schoolOrigin = it },
                        label = { Text("Asal Sekolah (SD / MI)") },
                        placeholder = { Text("Contoh: SDN 1 Susukan / MI Ma'arif") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Program Pilihan
                    Text("Pilihan Program Pendidikan *", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = GoldAccent)
                    PpdbProgram.entries.forEach { prog ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (selectedProgram == prog) GoldAccent.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            border = BorderStroke(1.dp, if (selectedProgram == prog) GoldAccent else Color.Transparent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedProgram = prog }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selectedProgram == prog,
                                    onClick = { selectedProgram = prog },
                                    colors = RadioButtonDefaults.colors(selectedColor = GoldAccent)
                                )
                                Column(modifier = Modifier.padding(start = 6.dp)) {
                                    Text(prog.title, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                    Text(prog.subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    // Jalur Pendaftaran
                    Text("Jalur Pendaftaran *", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = GoldAccent)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PpdbTrack.entries.forEach { trk ->
                            FilterChip(
                                selected = selectedTrack == trk,
                                onClick = { selectedTrack = trk },
                                label = { Text(trk.title, fontSize = 11.sp) }
                            )
                        }
                    }
                }
            }
        }

        // Section 2: Data Orang Tua / Wali
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "2. Data Orang Tua / Wali",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = EmeraldPrimary
                    )

                    OutlinedTextField(
                        value = guardianName,
                        onValueChange = { guardianName = it },
                        label = { Text("Nama Lengkap Orang Tua / Wali *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("ppdb_input_guardian_name")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = guardianRelation,
                            onValueChange = { guardianRelation = it },
                            label = { Text("Hubungan") },
                            placeholder = { Text("Ayah / Ibu") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = guardianPhone,
                            onValueChange = { guardianPhone = it },
                            label = { Text("No. WhatsApp (Aktif) *") },
                            placeholder = { Text("081234567890") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.weight(1.5f).testTag("ppdb_input_guardian_phone")
                        )
                    }

                    OutlinedTextField(
                        value = guardianJob,
                        onValueChange = { guardianJob = it },
                        label = { Text("Pekerjaan Orang Tua / Wali") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = fullAddress,
                        onValueChange = { fullAddress = it },
                        label = { Text("Alamat Lengkap (Desa, RT/RW, Kec, Kab)") },
                        placeholder = { Text("Dsn. Timpik RT 02/01, Kec. Susukan, Kab. Semarang") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = medicalHistory,
                        onValueChange = { medicalHistory = it },
                        label = { Text("Riwayat Alergi / Penyakit (Jika ada)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Section 3: Upload & Kelengkapan Berkas Persyaratan
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val uploadedCount = listOf(kkUri, aktaUri, photoUri, ijazahOrSklUri, suratSehatUri).count { it.isNotBlank() }
                    val progressRatio = uploadedCount / 5f

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "3. Upload Berkas Persyaratan",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = EmeraldPrimary
                            )
                            Text(
                                text = "Berkas Wajib: $uploadedCount dari 5 Terunggah (${(progressRatio * 100).toInt()}%)",
                                fontSize = 11.5.sp,
                                color = if (uploadedCount >= 5) EmeraldPrimary else GoldAccent
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (uploadedCount >= 5) EmeraldPrimary.copy(alpha = 0.2f) else CyberOrangePrimary.copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, if (uploadedCount >= 5) EmeraldPrimary else CyberOrangePrimary)
                        ) {
                            Text(
                                text = if (uploadedCount >= 5) "Lengkap" else "Belum Lengkap",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (uploadedCount >= 5) EmeraldPrimary else CyberOrangePrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    LinearProgressIndicator(
                        progress = { progressRatio },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = if (uploadedCount >= 5) EmeraldPrimary else GoldAccent,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "💡 Upload berkas scan atau foto jelas. Berkas fisik asli/fotokopi legalisir dibawa saat verifikasi dan tes seleksi di pesantren. Ijazah/SKL dapat disusulkan jika belum terbit.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    // 1. Kartu Keluarga (KK)
                    PpdbDocumentUploadItemCard(
                        docType = PpdbDocumentType.KARTU_KELUARGA,
                        currentUri = kkUri,
                        onPickImage = { pickImageFor(PpdbDocumentType.KARTU_KELUARGA) },
                        onPickDocument = { pickDocumentFor(PpdbDocumentType.KARTU_KELUARGA) },
                        onPreview = { if (kkUri.isNotBlank()) previewDocData = kkUri to PpdbDocumentType.KARTU_KELUARGA },
                        onRemove = { kkUri = "" }
                    )

                    // 2. Akta Kelahiran
                    PpdbDocumentUploadItemCard(
                        docType = PpdbDocumentType.AKTA_KELAHIRAN,
                        currentUri = aktaUri,
                        onPickImage = { pickImageFor(PpdbDocumentType.AKTA_KELAHIRAN) },
                        onPickDocument = { pickDocumentFor(PpdbDocumentType.AKTA_KELAHIRAN) },
                        onPreview = { if (aktaUri.isNotBlank()) previewDocData = aktaUri to PpdbDocumentType.AKTA_KELAHIRAN },
                        onRemove = { aktaUri = "" }
                    )

                    // 3. Pas Foto 3x4
                    PpdbDocumentUploadItemCard(
                        docType = PpdbDocumentType.PAS_FOTO,
                        currentUri = photoUri,
                        onPickImage = { pickImageFor(PpdbDocumentType.PAS_FOTO) },
                        onPickDocument = { pickImageFor(PpdbDocumentType.PAS_FOTO) },
                        onPreview = { if (photoUri.isNotBlank()) previewDocData = photoUri to PpdbDocumentType.PAS_FOTO },
                        onRemove = { photoUri = "" }
                    )

                    // 4. Ijazah / SKL SD/MI
                    PpdbDocumentUploadItemCard(
                        docType = PpdbDocumentType.IJAZAH_SKL,
                        currentUri = ijazahOrSklUri,
                        onPickImage = { pickImageFor(PpdbDocumentType.IJAZAH_SKL) },
                        onPickDocument = { pickDocumentFor(PpdbDocumentType.IJAZAH_SKL) },
                        onPreview = { if (ijazahOrSklUri.isNotBlank()) previewDocData = ijazahOrSklUri to PpdbDocumentType.IJAZAH_SKL },
                        onRemove = { ijazahOrSklUri = "" }
                    )

                    // 5. Surat Keterangan Sehat
                    PpdbDocumentUploadItemCard(
                        docType = PpdbDocumentType.SURAT_SEHAT,
                        currentUri = suratSehatUri,
                        onPickImage = { pickImageFor(PpdbDocumentType.SURAT_SEHAT) },
                        onPickDocument = { pickDocumentFor(PpdbDocumentType.SURAT_SEHAT) },
                        onPreview = { if (suratSehatUri.isNotBlank()) previewDocData = suratSehatUri to PpdbDocumentType.SURAT_SEHAT },
                        onRemove = { suratSehatUri = "" }
                    )

                    // 6. Piagam Prestasi / SKTM (Opsional)
                    PpdbDocumentUploadItemCard(
                        docType = PpdbDocumentType.SERTIFIKAT_ATAU_SKTM,
                        currentUri = sertifikatOrSktmUri,
                        onPickImage = { pickImageFor(PpdbDocumentType.SERTIFIKAT_ATAU_SKTM) },
                        onPickDocument = { pickDocumentFor(PpdbDocumentType.SERTIFIKAT_ATAU_SKTM) },
                        onPreview = { if (sertifikatOrSktmUri.isNotBlank()) previewDocData = sertifikatOrSktmUri to PpdbDocumentType.SERTIFIKAT_ATAU_SKTM },
                        onRemove = { sertifikatOrSktmUri = "" }
                    )
                }
            }
        }

        // Tombol Submit
        item {
            Button(
                onClick = { submitRegistration() },
                enabled = !isSubmitting,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = PitchBlackBackground),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("ppdb_submit_registration_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = PitchBlackBackground)
                } else {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Kirim Pendaftaran Santri Baru", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
    }

    // Modal Preview Dokumen
    previewDocData?.let { (uri, type) ->
        PpdbDocumentPreviewDialog(
            docUri = uri,
            docType = type,
            applicantName = fullName.ifBlank { "Calon Santri" },
            onDismiss = { previewDocData = null }
        )
    }
}

@Composable
private fun PpdbCheckRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(checkedColor = GoldAccent)
        )
        Text(title, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}

// =========================================================================
// TAB 2: PORTAL CEK STATUS PENDAFTARAN MANDIRI
// =========================================================================

@Composable
private fun PpdbStatusTrackingTab(
    ppdbRepository: PpdbRepository,
    onSendWhatsAppToPanitia: (PpdbApplicant) -> Unit
) {
    var searchKey by remember { mutableStateOf("") }
    var searchedApplicant by remember { mutableStateOf<PpdbApplicant?>(null) }
    var hasSearched by remember { mutableStateOf(false) }

    fun doSearch() {
        if (searchKey.isBlank()) return
        searchedApplicant = ppdbRepository.findApplicant(searchKey)
        hasSearched = true
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Cek Status Pendaftaran Santri Baru",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = GoldAccent
            )
            Text(
                text = "Masukkan Nomor Registrasi (contoh: PPDB-2026-001) atau Nomor WhatsApp Wali untuk memeriksa status penerimaan.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = searchKey,
                        onValueChange = { searchKey = it },
                        label = { Text("No. Registrasi / No. WhatsApp Wali") },
                        placeholder = { Text("Contoh: PPDB-2026-001 atau 0812...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = GoldAccent) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { doSearch() }),
                        modifier = Modifier.fillMaxWidth().testTag("ppdb_tracking_input")
                    )

                    Button(
                        onClick = { doSearch() },
                        colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = PitchBlackBackground),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().testTag("ppdb_tracking_search_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.FactCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Periksa Status Pendaftaran", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (hasSearched) {
            val applicant = searchedApplicant
            if (applicant == null) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Data pendaftaran tidak ditemukan.",
                                fontWeight = FontWeight.Bold,
                                color = StatusError
                            )
                            Text(
                                text = "Pastikan Nomor Registrasi atau Nomor WhatsApp yang dimasukkan sudah benar sesuai bukti pendaftaran.",
                                fontSize = 11.5.sp,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                item {
                    PpdbDigitalTrackingResultCard(
                        applicant = applicant,
                        ppdbRepository = ppdbRepository,
                        onContactPanitia = { onSendWhatsAppToPanitia(applicant) },
                        onApplicantUpdated = { searchedApplicant = it }
                    )
                }
            }
        }
    }
}

@Composable
private fun PpdbDigitalTrackingResultCard(
    applicant: PpdbApplicant,
    ppdbRepository: PpdbRepository,
    onContactPanitia: () -> Unit,
    onApplicantUpdated: (PpdbApplicant) -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var currentApplicant by remember(applicant) { mutableStateOf(applicant) }
    var activePickingDocType by remember { mutableStateOf<PpdbDocumentType?>(null) }
    var previewDocData by remember { mutableStateOf<Pair<String, PpdbDocumentType>?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        val pickedUri = uri ?: return@rememberLauncherForActivityResult
        val docType = activePickingDocType ?: return@rememberLauncherForActivityResult
        coroutineScope.launch {
            val savedPath = ppdbRepository.saveDocumentFile(currentApplicant.id, docType, pickedUri)
            val res = ppdbRepository.attachDocument(currentApplicant.id, docType, savedPath)
            res.fold(
                onSuccess = { updated ->
                    currentApplicant = updated
                    onApplicantUpdated(updated)
                    Toast.makeText(context, "Berkas ${docType.title} berhasil diunggah!", Toast.LENGTH_SHORT).show()
                },
                onFailure = { ex ->
                    Toast.makeText(context, "Gagal mengunggah berkas: ${ex.message}", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val pickedUri = uri ?: return@rememberLauncherForActivityResult
        val docType = activePickingDocType ?: return@rememberLauncherForActivityResult
        coroutineScope.launch {
            val savedPath = ppdbRepository.saveDocumentFile(currentApplicant.id, docType, pickedUri)
            val res = ppdbRepository.attachDocument(currentApplicant.id, docType, savedPath)
            res.fold(
                onSuccess = { updated ->
                    currentApplicant = updated
                    onApplicantUpdated(updated)
                    Toast.makeText(context, "Dokumen ${docType.title} berhasil diunggah!", Toast.LENGTH_SHORT).show()
                },
                onFailure = { ex ->
                    Toast.makeText(context, "Gagal mengunggah dokumen: ${ex.message}", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }

    val statusColor = when (currentApplicant.status) {
        PpdbStatus.MENUNGGU_VERIFIKASI -> CyberOrangePrimary
        PpdbStatus.TERVERIFIKASI -> DanaBlue
        PpdbStatus.JADWAL_TES -> Color(0xFFC084FC)
        PpdbStatus.LULUS_SELEKSI -> EmeraldPrimary
        PpdbStatus.TIDAK_LULUS -> StatusError
        PpdbStatus.DAFTAR_ULANG -> GoldAccent
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = PitchBlackSurface),
        border = BorderStroke(1.5.dp, GoldAccent.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            // Header Kop Surat Mini
            Text(
                text = "PONDOK PESANTREN MTsT AL-MUSTAQIM",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = GoldAccent,
                letterSpacing = 1.sp
            )
            Text(
                text = "KARTU INFORMASI STATUS SELEKSI PPDB 2026/2027",
                fontSize = 13.sp,
                fontWeight = FontWeight.Black,
                color = TextBoneWhite
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = GoldAccent.copy(alpha = 0.4f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("No. Registrasi:", fontSize = 10.5.sp, color = TextBlueGrey)
                    Text(currentApplicant.registrationNumber, fontSize = 15.sp, fontWeight = FontWeight.Black, color = GoldAccent)
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = statusColor.copy(alpha = 0.25f),
                    border = BorderStroke(1.2.dp, statusColor)
                ) {
                    Text(
                        text = currentApplicant.status.label,
                        fontWeight = FontWeight.ExtraBold,
                        color = statusColor,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PitchBlackVariant, RoundedCornerShape(10.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PpdbDetailRow("Nama Calon Santri", currentApplicant.fullName)
                PpdbDetailRow("Jenis Kelamin", currentApplicant.gender.label)
                PpdbDetailRow("Pilihan Program", currentApplicant.chosenProgram.title)
                PpdbDetailRow("Jalur Masuk", currentApplicant.track.title)
                PpdbDetailRow("Wali Santri", "${currentApplicant.guardianName} (${currentApplicant.guardianPhone})")
                PpdbDetailRow("Asal Sekolah", currentApplicant.schoolOrigin.ifBlank { "-" })
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Rincian Jadwal / Nilai
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (currentApplicant.isSelectionPassed) EmeraldPrimary.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                border = BorderStroke(1.dp, if (currentApplicant.isSelectionPassed) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Keterangan & Petunjuk:", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = GoldAccent)
                    Text(currentApplicant.status.description, fontSize = 12.sp, color = TextBoneWhite)

                    if (currentApplicant.testSchedule.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("📅 Jadwal Tes: ${currentApplicant.testSchedule}", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFFC084FC))
                        Text("📍 Lokasi: ${currentApplicant.testLocation}", fontSize = 11.5.sp, color = TextBoneWhite)
                    }

                    if (currentApplicant.finalSelectionScore > 0.0) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("⭐ Nilai Akhir Seleksi: ${currentApplicant.finalSelectionScore} / 100", fontWeight = FontWeight.Black, fontSize = 13.sp, color = EmeraldPrimary)
                    }

                    if (currentApplicant.examinerNotes.isNotBlank()) {
                        Text("Catatan Penguji: \"${currentApplicant.examinerNotes}\"", fontSize = 11.5.sp, color = TextBlueGrey)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // ==========================================
            // Bagian Upload & Status Berkas Persyaratan
            // ==========================================
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = PitchBlackVariant,
                border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Kelengkapan Berkas Persyaratan",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = GoldAccent
                            )
                            Text(
                                text = "${currentApplicant.uploadedMandatoryCount} dari ${currentApplicant.totalMandatoryDocumentsCount} Berkas Wajib Terunggah",
                                fontSize = 11.sp,
                                color = if (currentApplicant.isAllMandatoryDocumentsUploaded) EmeraldPrimary else CyberOrangePrimary
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (currentApplicant.isAllMandatoryDocumentsUploaded) EmeraldPrimary.copy(alpha = 0.2f) else CyberOrangePrimary.copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, if (currentApplicant.isAllMandatoryDocumentsUploaded) EmeraldPrimary else CyberOrangePrimary)
                        ) {
                            Text(
                                text = if (currentApplicant.isAllMandatoryDocumentsUploaded) "Lengkap" else "Belum Lengkap",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (currentApplicant.isAllMandatoryDocumentsUploaded) EmeraldPrimary else CyberOrangePrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    LinearProgressIndicator(
                        progress = { (currentApplicant.uploadedMandatoryCount.toFloat() / currentApplicant.totalMandatoryDocumentsCount.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = if (currentApplicant.isAllMandatoryDocumentsUploaded) EmeraldPrimary else GoldAccent,
                        trackColor = PitchBlackSurface
                    )

                    Text(
                        text = "Orang tua / wali calon santri dapat langsung mengunggah berkas yang belum ada atau mengganti berkas di bawah ini:",
                        fontSize = 11.sp,
                        color = TextBlueGrey
                    )

                    PpdbDocumentType.entries.forEach { docType ->
                        val uri = currentApplicant.getDocumentUri(docType)
                        PpdbDocumentUploadItemCard(
                            docType = docType,
                            currentUri = uri,
                            onPickImage = {
                                activePickingDocType = docType
                                photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            onPickDocument = {
                                activePickingDocType = docType
                                filePickerLauncher.launch("*/*")
                            },
                            onPreview = {
                                if (uri.isNotBlank()) {
                                    previewDocData = uri to docType
                                }
                            },
                            onRemove = {
                                coroutineScope.launch {
                                    val res = ppdbRepository.removeDocument(currentApplicant.id, docType)
                                    res.onSuccess { updated ->
                                        currentApplicant = updated
                                        onApplicantUpdated(updated)
                                        Toast.makeText(context, "Berkas ${docType.title} dihapus.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onContactPanitia,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("WhatsApp", fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                }

                OutlinedButton(
                    onClick = { launchDialer(context, "0857-0022-0282") },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Telepon", fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                }

                OutlinedButton(
                    onClick = {
                        launchEmailClient(
                            context = context,
                            emailAddress = UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL,
                            subject = "Konfirmasi Status PPDB ${currentApplicant.registrationNumber} - ${currentApplicant.fullName}"
                        )
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Email", fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                }
            }
        }
    }

    // Modal Preview Dokumen
    previewDocData?.let { (uri, type) ->
        PpdbDocumentPreviewDialog(
            docUri = uri,
            docType = type,
            applicantName = currentApplicant.fullName,
            onDismiss = { previewDocData = null }
        )
    }
}

@Composable
private fun PpdbDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 11.5.sp, color = TextBlueGrey)
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextBoneWhite, textAlign = TextAlign.End)
    }
}

// =========================================================================
// TAB 3: INFORMASI ALUR, SYARAT & RINCIAN BIAYA PENDIDIKAN
// =========================================================================

@Composable
private fun PpdbInformationAndFeesTab(
    onOpenRegistration: () -> Unit,
    onContactPanitia: (String) -> Unit
) {
    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Informasi & Rincian Biaya PPDB 2026/2027",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = GoldAccent
            )
            Text(
                text = "Pondok Pesantren MTsT Al-Mustaqim menyelenggarakan pendidikan terpadu Madrasah Tsanawiyah Tahfidz dengan hafalan target 30 Juz dan kitab salaf.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Alur Pendaftaran
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Alur Seleksi Penerimaan Santri Baru", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = EmeraldPrimary)

                    PpdbStepItem(1, "Pendaftaran Online / Datang Langsung", "Mengisi formulir pendaftaran dan menyerahkan berkas persyaratan administrasi.")
                    PpdbStepItem(2, "Tes Seleksi Membaca Al-Qur'an & Wawancara", "Ujian membaca Al-Qur'an (makhraj & tajwid), praktik sholat fardhu, dan wawancara orang tua.")
                    PpdbStepItem(3, "Pengumuman Hasil Kelulusan", "Pengumuman kelulusan resmi via WhatsApp dan portal cek status aplikasi.")
                    PpdbStepItem(4, "Daftar Ulang & Pembagian Kamar Asrama", "Penyelesaian administrasi infaq masuk, pembagian paket seragam, kitab & kamar santri.")
                }
            }
        }

        // Tabel Rincian Biaya Masuk
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Rincian Estimasi Biaya Masuk Pesantren", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = GoldAccent)
                    Text("Biaya transparan satu kali di awal masuk santri baru (dapat diangsur):", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    Spacer(modifier = Modifier.height(10.dp))

                    PpdbRepository.officialFeeItems.forEachIndexed { idx, fee ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${idx + 1}. ${fee.title}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = if (fee.amountPutra == fee.amountPutri) formatRupiah(fee.amountPutra) else "${formatRupiah(fee.amountPutra)} / ${formatRupiah(fee.amountPutri)}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GoldAccent
                                )
                            }
                            Text(
                                text = fee.description,
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (idx < PpdbRepository.officialFeeItems.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 1.5.dp, color = GoldAccent.copy(alpha = 0.5f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Total Biaya Masuk Santriwan (Putra):", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                        Text(formatRupiah(6_000_000L), fontWeight = FontWeight.Black, fontSize = 13.sp, color = GoldAccent)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Total Biaya Masuk Santriwati (Putri):", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                        Text(formatRupiah(6_100_000L), fontWeight = FontWeight.Black, fontSize = 13.sp, color = GoldAccent)
                    }
                }
            }
        }

        // Program Beasiswa
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = EmeraldPrimary.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CardGiftcard, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Program Beasiswa Tahfidz & Yatim Dhuafa", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = EmeraldPrimary)
                    }
                    Text(
                        text = "• Beasiswa Tahfidz: Keringanan uang gedung hingga 100% bagi santri yang telah memiliki hafalan Al-Qur'an minimal 3 Juz bersyahadah.\n• Beasiswa Yatim / Dhuafa: Bebas biaya pendidikan penuh dengan rekomendasi dan SKTM resmi.",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Kontak Pengurus, Panitia & Email PPDB Resmi
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(GoldAccent.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Phone, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(20.dp))
                        }
                        Column {
                            Text("Pusat Layanan Kontak & Narahubung PPDB", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = GoldAccent)
                            Text("Kontak pengurus pesantren, panitia seleksi, email & kantor sekretariat", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                    PpdbRepository.officialContactPersons.forEach { contact ->
                        PpdbContactCard(
                            contact = contact,
                            onWhatsAppClick = {
                                val text = "Assalamu'alaikum Wr. Wb. Yth. *${contact.name}* (${contact.roleOrTitle}), mohon informasi pendaftaran santri baru PPDB MTsT Al-Mustaqim 2026/2027. Terima kasih."
                                onContactPanitia(contact.phone)
                            },
                            onCallClick = { launchDialer(context, contact.phone) },
                            onEmailClick = { launchEmailClient(context, contact.email) }
                        )
                    }
                }
            }
        }

        // Tombol Buka Formulir Pendaftaran
        item {
            Button(
                onClick = onOpenRegistration,
                colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = PitchBlackBackground),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("ppdb_open_registration_from_info_button")
            ) {
                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Buka Formulir Pendaftaran Sekarang", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
            }
        }
    }
}

@Composable
private fun PpdbStepItem(step: Int, title: String, desc: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(GoldAccent),
            contentAlignment = Alignment.Center
        ) {
            Text(step.toString(), fontWeight = FontWeight.Black, color = PitchBlackBackground, fontSize = 12.sp)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
            Text(desc, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PpdbContactCard(
    contact: PpdbContactPerson,
    onWhatsAppClick: () -> Unit,
    onCallClick: () -> Unit,
    onEmailClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val categoryBadgeColor = when (contact.category) {
        PpdbContactCategory.PENGURUS_PESANTREN -> EmeraldPrimary
        PpdbContactCategory.PANITIA_PPDB -> CyberOrangePrimary
        PpdbContactCategory.LAYANAN_EMAIL -> DanaBlue
        PpdbContactCategory.KANTOR_SEKRETARIAT -> GoldAccent
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = categoryBadgeColor.copy(alpha = 0.18f),
                    border = BorderStroke(0.8.dp, categoryBadgeColor.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = contact.category.title,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = categoryBadgeColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                if (contact.phone.isNotBlank()) {
                    Text(
                        text = contact.phone,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (contact.email.isNotBlank()) {
                    Text(
                        text = contact.email,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = DanaBlue
                    )
                }
            }

            Text(
                text = contact.name,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = contact.roleOrTitle,
                fontSize = 11.5.sp,
                color = GoldAccent,
                fontWeight = FontWeight.Medium
            )

            if (contact.description.isNotBlank()) {
                Text(
                    text = contact.description,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Action Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (contact.phone.isNotBlank()) {
                    Button(
                        onClick = onWhatsAppClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldPrimary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("WhatsApp", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = onCallClick,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Telepon", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (contact.email.isNotBlank()) {
                    Button(
                        onClick = onEmailClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DanaBlue,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Kirim Email", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// =========================================================================
// MODAL DIALOGS
// =========================================================================

@Composable
fun PpdbEvaluationDialog(
    applicant: PpdbApplicant,
    onDismiss: () -> Unit,
    onSave: (quran: Double, islamic: Double, interview: Double, notes: String, schedule: String, location: String, status: PpdbStatus) -> Unit
) {
    var scoreQuranStr by remember { mutableStateOf(if (applicant.scoreQuran > 0.0) applicant.scoreQuran.toString() else "85") }
    var scoreIslamicStr by remember { mutableStateOf(if (applicant.scoreIslamicKnowledge > 0.0) applicant.scoreIslamicKnowledge.toString() else "80") }
    var scoreInterviewStr by remember { mutableStateOf(if (applicant.scoreInterview > 0.0) applicant.scoreInterview.toString() else "85") }
    var examinerNotes by remember { mutableStateOf(applicant.examinerNotes) }
    var testSchedule by remember { mutableStateOf(applicant.testSchedule.ifBlank { "Ahad, 15 Maret 2026, 08:30 WIB" }) }
    var testLocation by remember { mutableStateOf(applicant.testLocation) }
    var selectedStatus by remember { mutableStateOf(applicant.status) }
    var previewDocData by remember { mutableStateOf<Pair<String, PpdbDocumentType>?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .padding(vertical = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Penilaian Seleksi: ${applicant.fullName}",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = GoldAccent
                )
                Text(
                    text = "No. Registrasi: ${applicant.registrationNumber} • ${applicant.chosenProgram.title}",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                HorizontalDivider()

                Text("1. Nilai Ujian Seleksi (0 - 100)", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = scoreQuranStr,
                        onValueChange = { scoreQuranStr = it },
                        label = { Text("Al-Qur'an (40%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = scoreIslamicStr,
                        onValueChange = { scoreIslamicStr = it },
                        label = { Text("Agama (30%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = scoreInterviewStr,
                        onValueChange = { scoreInterviewStr = it },
                        label = { Text("Wawancara (30%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = examinerNotes,
                    onValueChange = { examinerNotes = it },
                    label = { Text("Catatan Penguji / Evaluasi") },
                    placeholder = { Text("Komentar makhraj, kelancaran hafalan, dll...") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("2. Jadwal & Lokasi Tes", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                OutlinedTextField(
                    value = testSchedule,
                    onValueChange = { testSchedule = it },
                    label = { Text("Jadwal Ujian") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = testLocation,
                    onValueChange = { testLocation = it },
                    label = { Text("Lokasi Ujian") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("3. Keputusan Status Calon Santri", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                PpdbStatus.entries.forEach { st ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedStatus = st }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selectedStatus == st, onClick = { selectedStatus = st })
                        Text(st.label, fontSize = 12.sp, fontWeight = if (selectedStatus == st) FontWeight.Bold else FontWeight.Normal)
                    }
                }

                // Bagian Verifikasi Berkas Persyaratan
                Text("4. Verifikasi Berkas Calon Santri", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = GoldAccent)
                Text(
                    text = "${applicant.uploadedMandatoryCount} dari ${applicant.totalMandatoryDocumentsCount} Berkas Wajib Terunggah",
                    fontSize = 11.5.sp,
                    color = if (applicant.isAllMandatoryDocumentsUploaded) EmeraldPrimary else CyberOrangePrimary
                )

                PpdbDocumentType.entries.forEach { docType ->
                    val uri = applicant.getDocumentUri(docType)
                    val isUploaded = uri.isNotBlank()
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isUploaded) EmeraldPrimary.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                        border = BorderStroke(1.dp, if (isUploaded) EmeraldPrimary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = if (docType.isMandatory) GoldAccent.copy(alpha = 0.2f) else DanaBlue.copy(alpha = 0.2f),
                                        border = BorderStroke(1.dp, if (docType.isMandatory) GoldAccent else DanaBlue)
                                    ) {
                                        Text(
                                            text = if (docType.isMandatory) "WAJIB" else "OPSIONAL",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (docType.isMandatory) GoldAccent else DanaBlue,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = docType.title,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = if (isUploaded) "✅ Berkas siap diverifikasi panitia" else if (docType.isMandatory) "⚠️ Belum diunggah calon santri" else "Belum diunggah (opsional)",
                                    fontSize = 10.5.sp,
                                    color = if (isUploaded) EmeraldPrimary else if (docType.isMandatory) StatusError else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isUploaded) {
                                OutlinedButton(
                                    onClick = { previewDocData = uri to docType },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Lihat", fontSize = 10.5.sp)
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Batal")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val quran = scoreQuranStr.toDoubleOrNull() ?: 0.0
                            val islamic = scoreIslamicStr.toDoubleOrNull() ?: 0.0
                            val interview = scoreInterviewStr.toDoubleOrNull() ?: 0.0
                            onSave(quran, islamic, interview, examinerNotes, testSchedule, testLocation, selectedStatus)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = PitchBlackBackground)
                    ) {
                        Text("Simpan Penilaian", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // Modal Preview Dokumen dalam dialog penilaian
    previewDocData?.let { (uri, type) ->
        PpdbDocumentPreviewDialog(
            docUri = uri,
            docType = type,
            applicantName = applicant.fullName,
            onDismiss = { previewDocData = null }
        )
    }
}

@Composable
fun PpdbRegistrationCardDialog(
    applicant: PpdbApplicant,
    onDismiss: () -> Unit,
    onShareWhatsApp: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = PitchBlackSurface,
            border = BorderStroke(1.5.dp, GoldAccent),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header Kartu
                Text("KARTU BUKTI PENDAFTARAN PPDB", fontWeight = FontWeight.Black, fontSize = 14.sp, color = GoldAccent)
                Text("PONDOK PESANTREN MTsT AL-MUSTAQIM", fontSize = 11.5.sp, color = TextBoneWhite)
                Text("Timpik, Kec. Susukan, Kab. Semarang, Jawa Tengah", fontSize = 9.5.sp, color = TextBlueGrey)

                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = GoldAccent.copy(alpha = 0.5f))

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = GoldAccent.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, GoldAccent)
                ) {
                    Text(
                        text = applicant.registrationNumber,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp,
                        color = GoldAccent,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PitchBlackVariant, RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PpdbDetailRow("Nama Calon Santri", applicant.fullName)
                    PpdbDetailRow("Jenis Kelamin", applicant.gender.label)
                    PpdbDetailRow("Pilihan Program", applicant.chosenProgram.title)
                    PpdbDetailRow("Jalur Pendaftaran", applicant.track.title)
                    PpdbDetailRow("Nama Orang Tua/Wali", applicant.guardianName)
                    PpdbDetailRow("No. WhatsApp", applicant.guardianPhone)
                    PpdbDetailRow("Asal Sekolah", applicant.schoolOrigin.ifBlank { "-" })
                    PpdbDetailRow("Status Pendaftaran", applicant.status.label)
                }

                Spacer(modifier = Modifier.height(10.dp))

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = PitchBlackVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "Narahubung Resmi & Sekretariat PPDB:",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = GoldAccent
                        )
                        Text(
                            text = "• WhatsApp / Telp: 0857-0022-0282 (Ust. Widodo) / 0881-0368-15670 (Usth. Nova)",
                            fontSize = 9.5.sp,
                            color = TextBoneWhite
                        )
                        Text(
                            text = "• Email: ${UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL}",
                            fontSize = 9.5.sp,
                            color = DanaBlue
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Tutup", color = TextBoneWhite)
                    }

                    Button(
                        onClick = onShareWhatsApp,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = Color.White),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Kirim ke WhatsApp Wali", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun PpdbDirectAdmissionDialog(
    applicant: PpdbApplicant,
    onDismiss: () -> Unit,
    onConfirmAdmission: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.School, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Terima Menjadi Santri Aktif?", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Calon santri ananda ${applicant.fullName} (${applicant.registrationNumber}) telah lulus seleksi.",
                    fontSize = 12.5.sp
                )
                Text(
                    text = "Tindakan ini akan:\n1. Menerbitkan Nomor Induk Santri (NIS) resmi tahun 2026\n2. Memasukkan data ke daftar Siswa & Presensi Pesantren\n3. Menempatkan santri ke asrama dan halaqah tahfidz\n4. Mengubah status PPDB menjadi \"Daftar Ulang Selesai\"",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmAdmission,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = Color.White),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.testTag("ppdb_confirm_admission_button")
            ) {
                Text("Ya, Daftarkan Sebagai Santri Aktif", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

/**
 * Kartu baris interaktif untuk mengunggah berkas persyaratan santri baru.
 */
@Composable
private fun PpdbDocumentUploadItemCard(
    docType: PpdbDocumentType,
    currentUri: String,
    onPickImage: () -> Unit,
    onPickDocument: () -> Unit,
    onPreview: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isUploaded = currentUri.isNotBlank()

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isUploaded) EmeraldPrimary.copy(alpha = 0.08f) else PitchBlackSurface,
        border = BorderStroke(
            1.dp,
            if (isUploaded) EmeraldPrimary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = if (docType.isMandatory) GoldAccent.copy(alpha = 0.2f) else DanaBlue.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, if (docType.isMandatory) GoldAccent.copy(alpha = 0.7f) else DanaBlue.copy(alpha = 0.7f))
                    ) {
                        Text(
                            text = if (docType.isMandatory) "WAJIB" else "OPSIONAL",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (docType.isMandatory) GoldAccent else DanaBlue,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = docType.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isUploaded) EmeraldPrimary.copy(alpha = 0.15f) else StatusError.copy(alpha = 0.12f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = if (isUploaded) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = if (isUploaded) EmeraldPrimary else (if (docType.isMandatory) StatusError else TextBlueGrey),
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = if (isUploaded) "Terunggah" else (if (docType.isMandatory) "Belum Diunggah" else "Belum Ada"),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isUploaded) EmeraldPrimary else (if (docType.isMandatory) StatusError else TextBlueGrey)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${docType.description} • Format: ${docType.acceptedFormat}",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))

            if (isUploaded) {
                // Berkas sudah diunggah -> thumbnail preview & aksi
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(PitchBlackBackground)
                                .border(1.dp, GoldAccent.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                .clickable { onPreview() },
                            contentAlignment = Alignment.Center
                        ) {
                            if (currentUri.endsWith(".pdf", ignoreCase = true) || currentUri.contains("pdf", ignoreCase = true)) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = StatusError, modifier = Modifier.size(24.dp))
                            } else {
                                AsyncImage(
                                    model = currentUri,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentUri.substringAfterLast("/"),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = TextBoneWhite
                            )
                            Text(
                                text = "Ketuk untuk melihat berkas",
                                fontSize = 10.sp,
                                color = TextBlueGrey
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(
                            onClick = onPreview,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Lihat", fontSize = 10.5.sp)
                        }

                        OutlinedButton(
                            onClick = onPickImage,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Ganti", fontSize = 10.5.sp)
                        }

                        IconButton(
                            onClick = onRemove,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus", tint = StatusError.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
                        }
                    }
                }
            } else {
                // Belum diunggah -> tombol pemilihan foto/dokumen
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onPickImage,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (docType.isMandatory) GoldAccent else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (docType.isMandatory) PitchBlackBackground else MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (docType == PpdbDocumentType.PAS_FOTO) "Pilih Pas Foto" else "Upload Foto / Scan",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (docType != PpdbDocumentType.PAS_FOTO) {
                        OutlinedButton(
                            onClick = onPickDocument,
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Pilih PDF / File", fontSize = 11.5.sp)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dialog Pratinjau Dokumen / Foto Berkas Persyaratan Santri Baru.
 */
@Composable
fun PpdbDocumentPreviewDialog(
    docUri: String,
    docType: PpdbDocumentType,
    applicantName: String = "",
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = PitchBlackSurface,
            border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.80f)
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // Header Dialog
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = if (docType.isMandatory) GoldAccent.copy(alpha = 0.2f) else DanaBlue.copy(alpha = 0.2f),
                                border = BorderStroke(1.dp, if (docType.isMandatory) GoldAccent else DanaBlue)
                            ) {
                                Text(
                                    text = if (docType.isMandatory) "WAJIB" else "OPSIONAL",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (docType.isMandatory) GoldAccent else DanaBlue,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = docType.title,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = TextBoneWhite
                            )
                        }
                        if (applicantName.isNotBlank()) {
                            Text(
                                text = "Calon Santri: $applicantName",
                                fontSize = 11.5.sp,
                                color = TextBlueGrey
                            )
                        }
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup", tint = TextBoneWhite)
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = GoldAccent.copy(alpha = 0.3f))

                // Area Pratinjau
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(PitchBlackBackground, RoundedCornerShape(12.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (docUri.endsWith(".pdf", ignoreCase = true) || docUri.contains("pdf", ignoreCase = true)) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                Icons.Default.PictureAsPdf,
                                contentDescription = null,
                                tint = StatusError,
                                modifier = Modifier.size(64.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Dokumen PDF Berkas",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = TextBoneWhite
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = docUri.substringAfterLast("/"),
                                fontSize = 11.sp,
                                color = TextBlueGrey,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Dokumen PDF berhasil diverifikasi & tersimpan aman di sistem.",
                                fontSize = 11.5.sp,
                                color = EmeraldPrimary,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        val context = LocalContext.current
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(docUri)
                                .crossfade(true)
                                .build(),
                            contentDescription = docType.title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Footer
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = docType.description,
                        fontSize = 11.sp,
                        color = TextBlueGrey,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = PitchBlackBackground),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Tutup", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

