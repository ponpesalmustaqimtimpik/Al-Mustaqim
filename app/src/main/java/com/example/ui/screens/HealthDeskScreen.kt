package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.*
import com.example.service.GeminiAiUiState
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HealthDeskScreen(
    healthRecords: List<HealthRecord>,
    students: List<Student>,
    currentUser: UserProfile,
    geminiUiState: GeminiAiUiState,
    onAddHealthRecord: (HealthRecord) -> Unit,
    onUpdateHealthStatus: (recordId: String, newStatus: HealthStatus, notes: String) -> Unit,
    onConsultGemini: (studentName: String, className: String, complaint: String, temperature: Double, diagnosis: String) -> Unit,
    onClearGeminiState: () -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var selectedRecordForAi by remember { mutableStateOf<HealthRecord?>(null) }
    var selectedFilterStatus by remember { mutableStateOf<HealthStatus?>(null) }

    val baseHealthRecords = remember(healthRecords, currentUser) {
        if (currentUser.role.isPersonalScopeOnly && !currentUser.linkedStudentId.isNullOrBlank()) {
            healthRecords.filter { it.studentId == currentUser.linkedStudentId }
        } else {
            healthRecords
        }
    }

    val filteredRecords = remember(baseHealthRecords, selectedFilterStatus) {
        if (selectedFilterStatus == null) baseHealthRecords else baseHealthRecords.filter { it.status == selectedFilterStatus }
    }

    val canManageUks = currentUser.role.canManageHealthUks

    Scaffold(
        floatingActionButton = {
            if (canManageUks) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    containerColor = EmeraldPrimary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("add_health_record_fab")
                ) {
                    Row(modifier = Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Add, contentDescription = "Tambah Rekam Medis")
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("+ Pasien UKS", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                // Header Banner
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = EmeraldContainer),
                    elevation = CardDefaults.cardElevation(2.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(EmeraldPrimary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.MedicalServices, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "UKS & Poskestren",
                                fontWeight = FontWeight.Black,
                                fontSize = 16.sp,
                                color = EmeraldPrimary
                            )
                            Text(
                                text = "Dirawat: ${baseHealthRecords.count { it.status == HealthStatus.RAWAT_INAP || it.status == HealthStatus.ISTIRAHAT }} Santri • Total: ${baseHealthRecords.size} Rekam",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                // Quick Status Chips (Horizontal Scrollable LazyRow)
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = selectedFilterStatus == null,
                            onClick = { selectedFilterStatus = null },
                            label = { Text("Semua (${baseHealthRecords.size})", fontSize = 12.sp) }
                        )
                    }
                    items(HealthStatus.values().toList()) { st ->
                        FilterChip(
                            selected = selectedFilterStatus == st,
                            onClick = { selectedFilterStatus = st },
                            label = { Text(st.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Color(st.colorHex))
                                )
                            }
                        )
                    }
                }
            }

            // List Kartu Santri Dirawat
            if (filteredRecords.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.HealthAndSafety, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(48.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Tidak ada santri dalam daftar perawatan saat ini.", fontSize = 13.sp, color = Color.Gray)
                        }
                    }
                }
            } else {
                items(filteredRecords, key = { it.id }) { record ->
                    HealthRecordCard(
                        record = record,
                        canManageUks = canManageUks,
                        onUpdateStatus = { newStatus -> onUpdateHealthStatus(record.id, newStatus, "") },
                        onConsultAi = {
                            selectedRecordForAi = record
                            onConsultGemini(
                                record.studentName,
                                record.className,
                                record.complaint,
                                record.temperature,
                                record.diagnosis
                            )
                        }
                    )
                }
            }
        }
    }

    // Modal Form Tambah Rekam Medis Baru
    if (showAddDialog) {
        AddHealthRecordDialog(
            students = students,
            onDismiss = { showAddDialog = false },
            onSubmit = { newRecord ->
                onAddHealthRecord(newRecord)
                showAddDialog = false
            }
        )
    }

    // Modal Konsultasi AI Gemini Medis
    selectedRecordForAi?.let { record ->
        AlertDialog(
            onDismissRequest = {
                selectedRecordForAi = null
                onClearGeminiState()
            },
            icon = {
                Icon(Icons.Default.Psychology, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(32.dp))
            },
            title = {
                Text("Rekomendasi Medis AI (Gemini 3.8)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Santri: ${record.studentName} (${record.className})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = EmeraldPrimary
                    )
                    Text(
                        text = "Keluhan: ${record.complaint} (Suhu ${record.temperature}°C)",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider()

                    when (geminiUiState) {
                        is GeminiAiUiState.Loading -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Text("Menganalisis indikasi klinis & obat...", fontSize = 12.sp)
                            }
                        }
                        is GeminiAiUiState.Success -> {
                            Text(
                                text = geminiUiState.responseText,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        is GeminiAiUiState.Error -> {
                            Text(
                                text = "Gagal memuat AI: ${geminiUiState.errorMessage}",
                                fontSize = 12.sp,
                                color = StatusError
                            )
                        }
                        else -> {}
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        selectedRecordForAi = null
                        onClearGeminiState()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Text("Tutup Analisis")
                }
            }
        )
    }
}

@Composable
private fun HealthRecordCard(
    record: HealthRecord,
    canManageUks: Boolean = true,
    onUpdateStatus: (HealthStatus) -> Unit,
    onConsultAi: () -> Unit
) {
    val statusColor = Color(record.status.colorHex)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("health_card_${record.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, statusColor.copy(alpha = 0.5f)),
        elevation = CardDefaults.cardElevation(3.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = record.status.label,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = statusColor
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = record.bedNumber,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = record.studentName,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "${record.className} • ${record.roomName}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (record.temperature > 37.5) Color(0xFFFFEBEE) else Color(0xFFFFEDD5)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Thermostat,
                            contentDescription = null,
                            tint = if (record.temperature > 37.5) Color(0xFFD32F2F) else Color(0xFFEA580C),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${record.temperature}°C",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (record.temperature > 37.5) Color(0xFFD32F2F) else Color(0xFFEA580C)
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Keluhan Utama:",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary
                    )
                    Text(
                        text = record.complaint,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Diagnosis / Obat: ${record.diagnosis} (${record.treatment})",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { onConsultAi() },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Default.Psychology, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Analisis AI Gemini", fontSize = 11.sp, color = EmeraldPrimary, fontWeight = FontWeight.Bold)
                }

                // Ubah Status Dropdown Mini (Hanya Petugas UKS / Pengurus / Ustaz / Admin)
                if (canManageUks) {
                    var showStatusMenu by remember { mutableStateOf(false) }
                    Box {
                        Button(
                            onClick = { showStatusMenu = true },
                            colors = ButtonDefaults.buttonColors(containerColor = statusColor),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("Ubah Status ▾", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        DropdownMenu(
                            expanded = showStatusMenu,
                            onDismissRequest = { showStatusMenu = false }
                        ) {
                            HealthStatus.values().forEach { st ->
                                DropdownMenuItem(
                                    text = { Text(st.label, fontSize = 12.sp) },
                                    onClick = {
                                        onUpdateStatus(st)
                                        showStatusMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddHealthRecordDialog(
    students: List<Student>,
    onDismiss: () -> Unit,
    onSubmit: (HealthRecord) -> Unit
) {
    var selectedStudentId by remember { mutableStateOf(students.firstOrNull()?.id ?: "") }
    var complaintState by remember { mutableStateOf("") }
    var temperatureState by remember { mutableStateOf("37.2") }
    var diagnosisState by remember { mutableStateOf("") }
    var treatmentState by remember { mutableStateOf("") }
    var bedNumberState by remember { mutableStateOf("Bed UKS #01") }
    var statusState by remember { mutableStateOf(HealthStatus.RAWAT_INAP) }

    val selectedStudent = students.find { it.id == selectedStudentId } ?: students.firstOrNull()

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Pencatatan Rawat UKS Baru", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = EmeraldPrimary)

                // Pilih Santri
                Text("Pilih Santri Pasien:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                var expandedStudentMenu by remember { mutableStateOf(false) }
                Box {
                    OutlinedButton(
                        onClick = { expandedStudentMenu = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(selectedStudent?.fullName ?: "Pilih Santri", fontSize = 13.sp)
                    }
                    DropdownMenu(expanded = expandedStudentMenu, onDismissRequest = { expandedStudentMenu = false }) {
                        students.forEach { st ->
                            DropdownMenuItem(
                                text = { Text("${st.fullName} (${st.className})") },
                                onClick = {
                                    selectedStudentId = st.id
                                    expandedStudentMenu = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = complaintState,
                    onValueChange = { complaintState = it },
                    label = { Text("Keluhan Utama Santri") },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = temperatureState,
                        onValueChange = { temperatureState = it },
                        label = { Text("Suhu (°C)") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = bedNumberState,
                        onValueChange = { bedNumberState = it },
                        label = { Text("Nomor Bed") },
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = diagnosisState,
                    onValueChange = { diagnosisState = it },
                    label = { Text("Dugaan Diagnosis UKS") },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = treatmentState,
                    onValueChange = { treatmentState = it },
                    label = { Text("Tindakan & Obat Diberikan") },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Batal") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (selectedStudent != null && complaintState.isNotBlank()) {
                                val temp = temperatureState.toDoubleOrNull() ?: 36.8
                                val record = HealthRecord(
                                    id = "hlth_${System.currentTimeMillis().toString().takeLast(6)}",
                                    studentId = selectedStudent.id,
                                    studentName = selectedStudent.fullName,
                                    studentNis = selectedStudent.nis,
                                    className = selectedStudent.className,
                                    roomName = selectedStudent.roomName,
                                    complaint = complaintState,
                                    temperature = temp,
                                    diagnosis = diagnosisState.ifBlank { "Observasi UKS" },
                                    treatment = treatmentState.ifBlank { "Istirahat & Minum Air Warm" },
                                    bedNumber = bedNumberState,
                                    admissionDate = "${com.example.data.repository.SimpRepository.currentDateFormatted()}, ${com.example.util.AttendanceTimeWindowHelper.formatCurrentWibTime()}",
                                    status = statusState
                                )
                                onSubmit(record)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                    ) {
                        Text("Simpan Rekam Medis")
                    }
                }
            }
        }
    }
}
