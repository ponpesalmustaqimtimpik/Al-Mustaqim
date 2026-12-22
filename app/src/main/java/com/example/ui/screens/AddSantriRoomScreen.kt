package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.entity.SantriEntity
import com.example.data.model.Student
import com.example.ui.SantriLocalViewModel
import com.example.ui.SantriRoomFormUiState
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Stateful Composable screen connected to [SantriLocalViewModel] for adding new Santri
 * records to the local Room database with fields for Name, Student ID (NIS), and Registration Date.
 */
@Composable
fun AddSantriRoomScreen(
    viewModel: SantriLocalViewModel,
    onNavigateBack: () -> Unit,
    onSantriSyncedToDomain: (Student) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val formState by viewModel.formState.collectAsStateWithLifecycle()
    val santriList by viewModel.allSantri.collectAsStateWithLifecycle()
    val santriCount by viewModel.santriCount.collectAsStateWithLifecycle()

    AddSantriRoomContent(
        formState = formState,
        santriList = santriList,
        santriCount = santriCount,
        onNameChange = viewModel::onNameChange,
        onStudentIdChange = viewModel::onStudentIdChange,
        onRegistrationDateChange = viewModel::onRegistrationDateChange,
        onGenderChange = viewModel::onGenderChange,
        onClassNameChange = viewModel::onClassNameChange,
        onRoomNameChange = viewModel::onRoomNameChange,
        onGuardianNameChange = viewModel::onGuardianNameChange,
        onGenerateStudentId = viewModel::generateNewStudentId,
        onSaveSantri = {
            viewModel.saveNewSantri { savedEntity ->
                onSantriSyncedToDomain(savedEntity.toDomainStudent())
            }
        },
        onDeleteSantri = viewModel::deleteSantri,
        onNavigateBack = onNavigateBack,
        modifier = modifier
    )
}

/**
 * Stateless Composable content for adding and viewing Room database Santri records.
 * Easily testable in Robolectric / Compose UI tests.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSantriRoomContent(
    formState: SantriRoomFormUiState,
    santriList: List<SantriEntity>,
    santriCount: Int,
    onNameChange: (String) -> Unit,
    onStudentIdChange: (String) -> Unit,
    onRegistrationDateChange: (String) -> Unit,
    onGenderChange: (String) -> Unit = {},
    onClassNameChange: (String) -> Unit = {},
    onRoomNameChange: (String) -> Unit = {},
    onGuardianNameChange: (String) -> Unit = {},
    onGenerateStudentId: () -> Unit = {},
    onSaveSantri: () -> Unit,
    onDeleteSantri: (SantriEntity) -> Unit = {},
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateBack)

    var showDatePickerDialog by remember { mutableStateOf(false) }
    var showOptionalDetails by remember { mutableStateOf(false) }

    val quickDates = listOf(
        "Hari Ini" to "2026-10-30",
        "Awal Tahun Ajaran" to "2026-07-15",
        "Semester Genap" to "2026-01-12"
    )

    val classOptions = listOf("Kelas 1 Ula A", "Kelas 1 Ula B", "Kelas 2 Wustho A", "Kelas 2 Wustho B", "Kelas 3 'Ulya", "Kelas 4 Al-Jami'ah")

    if (showDatePickerDialog) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePickerDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                                timeZone = TimeZone.getTimeZone("UTC")
                            }
                            onRegistrationDateChange(formatter.format(Date(millis)))
                        }
                        showDatePickerDialog = false
                    },
                    modifier = Modifier.testTag("room_date_picker_confirm_button")
                ) {
                    Text("Pilih Tanggal", fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePickerDialog = false }) {
                    Text("Batal")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("add_santri_room_screen")
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Header Bar (follows scroll)
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("room_santri_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Kembali ke Daftar Santri",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Input Santri (Room DB)",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "SQLite Lokal • Nama, NIS & Tgl Daftar",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = EmeraldPrimary.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Storage,
                                    contentDescription = null,
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "$santriCount Data",
                                    color = EmeraldPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    softWrap = false,
                                    maxLines = 1,
                                    modifier = Modifier.testTag("room_santri_total_badge")
                                )
                            }
                        }
                    }
                }
            }

            // Status Banner after saving
            formState.statusMessage?.let { message ->
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("room_santri_status_banner"),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = EmeraldPrimary.copy(alpha = 0.14f)
                        ),
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = message,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Main Form Card: Name, Student ID, Registration Date
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("room_santri_form_card"),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(EmeraldPrimary.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PersonAddAlt1,
                                        contentDescription = null,
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Data Pendaftaran Santri",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "Tabel Room: santri (name, student_id, registration_date)",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        // 1. Field: Name (Nama Lengkap Santri)
                        OutlinedTextField(
                            value = formState.name,
                            onValueChange = onNameChange,
                            label = { Text("Nama Lengkap*") },
                            placeholder = { Text("Contoh: Ahmad widodo") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = "Nama Santri",
                                    tint = EmeraldPrimary
                                )
                            },
                            isError = formState.nameError != null,
                            supportingText = formState.nameError?.let { err ->
                                { Text(err) }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Next
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("room_santri_name_input")
                        )

                        // 2. Field: Student ID (Nomor Induk Santri / NIS)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = formState.studentId,
                                    onValueChange = onStudentIdChange,
                                    label = { Text("Nomor Induk Santri*") },
                                    placeholder = { Text("Contoh: 2026.01.108") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Badge,
                                            contentDescription = "Student ID",
                                            tint = EmeraldPrimary
                                        )
                                    },
                                    isError = formState.studentIdError != null,
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("room_santri_student_id_input")
                                )

                                FilledTonalIconButton(
                                    onClick = onGenerateStudentId,
                                    modifier = Modifier
                                        .size(52.dp)
                                        .testTag("room_santri_generate_id_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = EmeraldPrimary.copy(alpha = 0.14f),
                                        contentColor = EmeraldPrimary
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Autorenew,
                                        contentDescription = "Generate Nomor Induk Otomatis"
                                    )
                                }
                            }
                            if (formState.studentIdError != null) {
                                Text(
                                    text = formState.studentIdError,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(start = 12.dp)
                                )
                            }
                        }

                        // 3. Field: Registration Date (Tanggal Pendaftaran)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = formState.registrationDate,
                                    onValueChange = onRegistrationDateChange,
                                    label = { Text("Tanggal Pendaftaran (YYYY-MM-DD) *") },
                                    placeholder = { Text("2026-10-30") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.CalendarToday,
                                            contentDescription = "Tanggal Pendaftaran",
                                            tint = EmeraldPrimary
                                        )
                                    },
                                    isError = formState.registrationDateError != null,
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("room_santri_registration_date_input")
                                )

                                FilledTonalIconButton(
                                    onClick = { showDatePickerDialog = true },
                                    modifier = Modifier
                                        .size(52.dp)
                                        .testTag("room_santri_date_picker_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = EmeraldPrimary.copy(alpha = 0.14f),
                                        contentColor = EmeraldPrimary
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.EditCalendar,
                                        contentDescription = "Pilih Tanggal dari Kalender"
                                    )
                                }
                            }
                            if (formState.registrationDateError != null) {
                                Text(
                                    text = formState.registrationDateError,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(start = 12.dp)
                                )
                            }

                            // Quick Date Chips
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(quickDates) { (label, dateValue) ->
                                    val selected = formState.registrationDate == dateValue
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onRegistrationDateChange(dateValue) },
                                        label = {
                                            Text(
                                                text = "$label ($dateValue)",
                                                fontSize = 11.sp
                                            )
                                        },
                                        leadingIcon = if (selected) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        } else null
                                    )
                                }
                            }
                        }

                        // Expandable Optional Placement Details (Gender, Kelas, Kamar)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showOptionalDetails = !showOptionalDetails }
                                .testTag("room_santri_toggle_optional_button"),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Atribut Tambahan (Gender: ${formState.gender} • ${formState.className})",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Icon(
                                    imageVector = if (showOptionalDetails) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = "Detail Tambahan",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        if (showOptionalDetails) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("Putra", "Putri").forEach { g ->
                                        FilterChip(
                                            selected = formState.gender == g,
                                            onClick = { onGenderChange(g) },
                                            label = { Text("Santri $g", fontSize = 12.sp) }
                                        )
                                    }
                                }

                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(classOptions) { cls ->
                                        FilterChip(
                                            selected = formState.className == cls,
                                            onClick = { onClassNameChange(cls) },
                                            label = { Text(cls, fontSize = 11.sp) }
                                        )
                                    }
                                }

                                val dormRooms by com.example.data.repository.SimpRepository.getInstance().dormRooms.collectAsStateWithLifecycle()
                                val suggestedRooms = remember(formState.gender, dormRooms) {
                                    val isPutri = formState.gender.equals("Putri", ignoreCase = true)
                                    val fromRepo = dormRooms.filter {
                                        if (isPutri) it.gender == com.example.data.model.Gender.PUTRI else it.gender == com.example.data.model.Gender.PUTRA
                                    }.map { it.namaKamar }
                                    if (fromRepo.isNotEmpty()) {
                                        fromRepo
                                    } else if (isPutri) {
                                        listOf("Kamar Sayyidah Khadijah", "Kamar Sayyidah Aisyah", "Kamar Hafshah binti Umar", "Kamar Ummu Salamah")
                                    } else {
                                        listOf("Kamar Abu Bakar", "Kamar Umar bin Khattab", "Kamar Utsman bin Affan", "Kamar Ali bin Abi Thalib")
                                    }
                                }

                                OutlinedTextField(
                                    value = formState.roomName,
                                    onValueChange = onRoomNameChange,
                                    label = { Text("Kamar Asrama") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("room_santri_room_input")
                                )

                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(suggestedRooms) { rmName ->
                                        SuggestionChip(
                                            onClick = { onRoomNameChange(rmName) },
                                            label = { Text(rmName, fontSize = 11.sp) }
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = formState.guardianName,
                                    onValueChange = onGuardianNameChange,
                                    label = { Text("Nama Wali Santri (Opsional)") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("room_santri_guardian_input")
                                )
                            }
                        }

                        // Submit Button
                        Button(
                            onClick = onSaveSantri,
                            enabled = !formState.isSaving,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("room_santri_save_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Save,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (formState.isSaving) "Menyimpan..." else "Simpan Santri ke Room Database",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }

            // Section Header: Daftar Santri Tersimpan di Room Database
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Dataset,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Data Santri Room ($santriCount)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Tgl Terbaru",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        softWrap = false,
                        maxLines = 1
                    )
                }
            }

            if (santriList.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("room_santri_empty_state"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.Inbox,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Belum ada data santri di tabel Room",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = "Isi (NIS), dan Tanggal Pendaftaran di atas lalu tekan Simpan.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(santriList, key = { it.id }) { santri ->
                    RoomSantriItemCard(
                        santri = santri,
                        onDelete = { onDeleteSantri(santri) }
                    )
                }
            }
        }
    }
}

@Composable
private fun RoomSantriItemCard(
    santri: SantriEntity,
    onDelete: () -> Unit
) {
    val isPutri = santri.gender.equals("Putri", ignoreCase = true)
    val accentColor = if (isPutri) GenZPink else EmeraldPrimary

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("room_santri_item_${santri.studentId}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = santri.name.take(1).uppercase(),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        color = accentColor
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = santri.name,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = accentColor.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "NIS: ${santri.studentId}",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = accentColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Event,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "Tgl Daftar: ${santri.registrationDate}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = "${santri.className} • ${santri.roomName} (${santri.gender})",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("room_santri_delete_${santri.studentId}")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Hapus ${santri.name}",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
