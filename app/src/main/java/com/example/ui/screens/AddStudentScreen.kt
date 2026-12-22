package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.saveable.rememberSaveable
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.example.data.local.AppDatabase
import com.example.data.local.entity.SantriEntity
import com.example.data.local.repository.SantriLocalRepository
import com.example.data.model.Gender
import com.example.data.model.SchoolInfaqOption
import com.example.data.model.Student
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.SimpRepository
import com.example.ui.components.SchoolInfaqOptionSelector
import com.example.ui.components.UnifiedPhotoPickerCard
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddStudentScreen(
    currentUser: UserProfile? = null,
    onCancel: () -> Unit,
    onSave: (Student) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onCancel)

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val roomRepository = remember(context) {
        SantriLocalRepository(AppDatabase.getDatabase(context).santriDao())
    }

    var fullName by remember { mutableStateOf("") }
    var nickName by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf(Gender.PUTRA) }
    var nis by remember { mutableStateOf("") }
    var registrationDate by remember { mutableStateOf(SimpRepository.currentDateKeyJakarta()) }
    var nisn by remember { mutableStateOf("") }
    var birthPlaceDate by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }

    var className by remember { mutableStateOf("") }
    var roomName by remember { mutableStateOf("") }
    var halaqahGroup by remember { mutableStateOf("") }
    var isBoarding by remember { mutableStateOf(true) }
    var currentJuzText by remember { mutableStateOf("1") }
    var selectedSchoolInfaq by remember { mutableStateOf(SchoolInfaqOption.INFAQ_100K) }

    var guardianName by remember { mutableStateOf("") }
    var guardianRelation by remember { mutableStateOf("Ayah Kandung") }
    var guardianPhone by remember { mutableStateOf("") }
    var photoUri by rememberSaveable { mutableStateOf("") }

    // Kredensial Akun Login Santri & Wali Santri (Otomatis Dibuat Sistem)
    var studentUsername by remember { mutableStateOf("") }
    var studentPassword by remember { mutableStateOf("") }
    var guardianUsername by remember { mutableStateOf("") }
    var guardianPassword by remember { mutableStateOf("") }
    var isManualCredentialEdit by remember { mutableStateOf(false) }
    var showGuardianPassword by remember { mutableStateOf(false) }
    var showStudentPassword by remember { mutableStateOf(false) }

    // Efek otomatis: Membuat User & Password untuk Wali Santri dan Santri secara otomatis saat data diinput
    LaunchedEffect(fullName, nickName, guardianName, nis, isManualCredentialEdit) {
        if (!isManualCredentialEdit) {
            val studentSlug = (nickName.ifBlank { fullName.trim().split(" ").firstOrNull() ?: "" })
                .lowercase()
                .filter { it.isLetterOrDigit() }
                .ifBlank { "santri" }

            studentUsername = "santri.$studentSlug"
            studentPassword = "${studentSlug}123"
            guardianUsername = "wali.$studentSlug"
            guardianPassword = "${studentSlug}123"
        }
    }

    var showNameError by remember { mutableStateOf(false) }
    var showNisError by remember { mutableStateOf(false) }
    var showClassError by remember { mutableStateOf(false) }
    var showRoomError by remember { mutableStateOf(false) }

    val availableClasses = listOf(
        "Kelas 1 Ula A",
        "Kelas 1 Ula B",
        "Kelas 2 Wustho A",
        "Kelas 2 Wustho B",
        "Kelas 3 'Ulya",
        "Kelas 4 Al-Jami'ah"
    )

    val dormRooms by com.example.data.repository.SimpRepository.getInstance().dormRooms.collectAsState()
    // Jangan mengunci filter kamar berdasarkan gender karena atribut/aturan pemisahan kamar belum dikonfirmasi.
    val suggestedRooms = remember(dormRooms) {
        dormRooms.map { it.namaKamar }.distinct()
    }

    val suggestedHalaqah = remember(gender) {
        if (gender == Gender.PUTRA) {
            listOf("Halaqah Ust. widodo", "Halaqah Ust. Sriyanto", "Halaqah Ust. Wisnu")
        } else {
            listOf("Halaqah Ustdzh. Nova", "Halaqah Ustdzh. Hasna", "Halaqah Ustdzh. Rohmah")
        }
    }

    val guardianRelations = listOf("Ayah", "Ibu", "Keluarga")

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("add_student_screen")
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Header Bar (follows scroll)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier.testTag("add_student_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali ke Daftar Santri"
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Santri Baru",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Lengkapi data santri",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (gender == Gender.PUTRA) EmeraldContainer else GenZPinkContainer
                    ) {
                        Text(
                            text = "Santri ${gender.label}",
                            color = if (gender == Gender.PUTRA) OnEmeraldContainer else GenZPink,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // Section 0: Foto Profil Santri via Kamera atau Galeri
            UnifiedPhotoPickerCard(
                photoUri = photoUri,
                studentName = fullName.ifBlank { nickName.ifBlank { "Santri" } },
                gender = gender,
                photoFilePrefix = "santri_${nis.replace(".", "_")}",
                onPhotoUriChanged = { capturedUri ->
                    photoUri = capturedUri
                }
            )

            // Section 1: Jenis Kelamin Santri (Radio Button Selection)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Wc,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Jenis Kelamin Santri",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Pilih kategori santri",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectableGroup()
                            .testTag("gender_selection_group"),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Gender.entries.forEach { option ->
                            val isSelected = gender == option
                            val activeColor = if (option == Gender.PUTRA) EmeraldPrimary else GenZPink
                            val activeContainer = if (option == Gender.PUTRA) EmeraldContainer.copy(alpha = 0.45f) else GenZPinkContainer.copy(alpha = 0.55f)
                            val tag = if (option == Gender.PUTRA) "gender_radio_putra" else "gender_radio_putri"

                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 56.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .selectable(
                                        selected = isSelected,
                                        onClick = {
                                            gender = option
                                            if (option == Gender.PUTRA) {
                                                roomName = "Kamar Abu Bakar"
                                                halaqahGroup = "Halaqah Ust. widodo"
                                            } else {
                                                roomName = "Kamar Khadijah"
                                                halaqahGroup = "Halaqah Ustdzh. Nova"
                                            }
                                        },
                                        role = Role.RadioButton
                                    )
                                    .testTag(tag),
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) activeContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                border = BorderStroke(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) activeColor else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = null,
                                        colors = RadioButtonDefaults.colors(
                                            selectedColor = activeColor,
                                            unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = "Santri ${option.label}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) activeColor else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (option == Gender.PUTRA) "Asrama Putra" else "Asrama Putri",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Section 2: Identitas Pribadi Santri
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Badge,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Biodata Santri",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedTextField(
                        value = fullName,
                        onValueChange = {
                            fullName = it
                            if (it.isNotBlank()) showNameError = false
                        },
                        label = { Text("Nama Lengkap *") },
                        placeholder = {
                            Text(if (gender == Gender.PUTRA) "widodo" else "Nova Zakiyatun Niswa")
                        },
                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                        isError = showNameError,
                        supportingText = if (showNameError) {
                            { Text("wajib diisi") }
                        } else null,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_student_full_name"),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = nickName,
                            onValueChange = { nickName = it },
                            label = { Text("Panggilan") },
                            placeholder = { Text("Panggilan") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("input_student_nick_name"),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = nis,
                            onValueChange = {
                                nis = it
                                if (it.isNotBlank()) showNisError = false
                            },
                            label = { Text("NIS *") },
                            placeholder = { Text("Contoh: 2026.01.001") },
                            isError = showNisError,
                            supportingText = if (showNisError) {
                                { Text("NIS wajib diisi") }
                            } else null,
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("input_student_nis"),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = registrationDate,
                            onValueChange = { registrationDate = it },
                            label = { Text("Tgl Pendaftaran (YYYY-MM-DD)") },
                            placeholder = { Text(SimpRepository.currentDateKeyJakarta()) },
                            leadingIcon = { Icon(Icons.Default.CalendarToday, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("input_student_registration_date"),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = nisn,
                            onValueChange = { nisn = it },
                            label = { Text("NISN") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("input_student_nisn"),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }

                    OutlinedTextField(
                        value = birthPlaceDate,
                        onValueChange = { birthPlaceDate = it },
                        label = { Text("TTL") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_student_birth"),
                        shape = RoundedCornerShape(12.dp)
                    )

                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = { Text("Alamat Lengkap Asal") },
                        placeholder = { Text("Jl. Almustaqim No. 14, Kota Semarang, Jawa Tengah") },
                        leadingIcon = { Icon(Icons.Default.Home, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_student_address"),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }

            // Section 3: Penempatan Kelas, Asrama & Halaqah
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.School,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Akademik, Asrama & Tahfidz",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = "Pilih Kelas Diniyah *:",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (showClassError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(availableClasses) { cls ->
                            FilterChip(
                                selected = className == cls,
                                onClick = {
                                    className = cls
                                    showClassError = false
                                },
                                label = { Text(cls, fontSize = 12.sp) }
                            )
                        }
                    }
                    if (showClassError) {
                        Text(
                            text = "Kelas wajib dipilih.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    OutlinedTextField(
                        value = roomName,
                        onValueChange = {
                            roomName = it
                            if (it.isNotBlank()) showRoomError = false
                        },
                        label = { Text("Kamar Asrama *") },
                        placeholder = { Text("Pilih dari daftar kamar atau isi manual") },
                        leadingIcon = { Icon(Icons.Default.MeetingRoom, contentDescription = null) },
                        isError = showRoomError,
                        supportingText = if (showRoomError) {
                            { Text("Kamar asrama wajib diisi") }
                        } else null,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_student_room"),
                        shape = RoundedCornerShape(12.dp)
                    )

                    if (suggestedRooms.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(suggestedRooms) { room ->
                                SuggestionChip(
                                    onClick = {
                                        roomName = room
                                        showRoomError = false
                                    },
                                    label = { Text(room, fontSize = 11.sp) }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = halaqahGroup,
                        onValueChange = { halaqahGroup = it },
                        label = { Text("Kelompok Halaqah") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_student_halaqah"),
                        shape = RoundedCornerShape(12.dp)
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(suggestedHalaqah) { hlq ->
                            SuggestionChip(
                                onClick = { halaqahGroup = hlq },
                                label = { Text(hlq, fontSize = 11.sp) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Status Mukim",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (isBoarding) "tinggal di pesantren" else "Santri laju",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isBoarding,
                            onCheckedChange = { isBoarding = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = EmeraldPrimary),
                            modifier = Modifier.testTag("switch_student_boarding")
                        )
                    }

                    OutlinedTextField(
                        value = currentJuzText,
                        onValueChange = { currentJuzText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Capaian Hafalan Awal") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_student_juz"),
                        shape = RoundedCornerShape(12.dp)
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_student_school_infaq_section"),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.School,
                                    contentDescription = null,
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Infak Operasional Sekolah",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = EmeraldContainer
                            ) {
                                Text(
                                    text = "${SimpRepository.formatRupiah(selectedSchoolInfaq.amount ?: 100_000L)} / bln",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Text(
                            text = "Pilih nominal infak operasional sekolah bulanan santri (otomatis masuk tagihan Syahriyah):",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SchoolInfaqOptionSelector(
                            selectedOption = selectedSchoolInfaq,
                            onOptionSelected = { selectedSchoolInfaq = it },
                            includeCustomOption = false,
                            accentColor = EmeraldPrimary,
                            tagPrefix = "add_student_school_infaq"
                        )
                    }
                }
            }

            // Section 4: Data Wali Santri
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.FamilyRestroom,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Informasi Wali Santri",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedTextField(
                        value = guardianName,
                        onValueChange = { guardianName = it },
                        label = { Text("Nama Lengkap") },
                        placeholder = { Text("Contoh: H. Alim Rois") },
                        leadingIcon = { Icon(Icons.Default.PersonOutline, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_guardian_name"),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        guardianRelations.forEach { rel ->
                            FilterChip(
                                selected = guardianRelation == rel,
                                onClick = { guardianRelation = rel },
                                label = { Text(rel, fontSize = 12.sp) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = guardianPhone,
                        onValueChange = { guardianPhone = it },
                        label = { Text("No WhatsApp") },
                        placeholder = { Text("0812xxxxxxxx") },
                        leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_guardian_phone"),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }

            // Section 5: Akun Login Otomatis Wali Santri & Santri
            val currentStudentSlug = (nickName.ifBlank { fullName.trim().split(" ").firstOrNull() ?: "" })
                .lowercase()
                .filter { it.isLetterOrDigit() }
                .ifBlank { "santri" }
            val currentGuardianSlug = (guardianName.trim().split(" ").firstOrNull() ?: "")
                .lowercase()
                .filter { it.isLetterOrDigit() }
            val currentNisSuffix = nis.filter { it.isDigit() }.takeLast(3).ifBlank { "001" }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_student_credentials_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, EmeraldPrimary.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header Card
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = EmeraldPrimary.copy(alpha = 0.15f),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.VpnKey,
                                        contentDescription = null,
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Akun Login Otomatis Wali & Santri",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Otomatis dibuat sistem",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = EmeraldContainer,
                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Otomatis Aktif",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = OnEmeraldContainer
                                )
                            }
                        }
                    }

                    // Card 1: Akun Orang Tua / Wali Santri (FOKUS UTAMA)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = EmeraldContainer.copy(alpha = 0.25f),
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("guardian_credential_preview_box")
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
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.FamilyRestroom,
                                        contentDescription = null,
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Akun Wali Santri",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = EmeraldPrimary
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = EmeraldPrimary,
                                    modifier = Modifier.padding(2.dp)
                                ) {
                                    Text(
                                        text = "Role: WALI",
                                        color = Color.White,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            Text(
                                text = "Wali dapat langsung login menggunakan akun ini untuk memantau hafalan, kehadiran, dan pembayaran Syahriah:",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            // Username & Password Wali Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Username Wali Box
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(text = "User Wali", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(
                                                text = guardianUsername.ifBlank { "wali.$currentStudentSlug" },
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                val clip = ClipData.newPlainText("User Wali", guardianUsername.ifBlank { "wali.$currentStudentSlug" })
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                cm?.setPrimaryClip(clip)
                                                Toast.makeText(context, "Username Wali disalin", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = "Salin User Wali", modifier = Modifier.size(15.dp))
                                        }
                                    }
                                }

                                // Password Wali Box
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(text = "Sandi Wali", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(
                                                text = if (showGuardianPassword) guardianPassword.ifBlank { "${currentStudentSlug}123" } else "••••••••",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1
                                            )
                                        }
                                        Row {
                                            IconButton(
                                                onClick = { showGuardianPassword = !showGuardianPassword },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(
                                                    if (showGuardianPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                    contentDescription = if (showGuardianPassword) "Sembunyikan Sandi Wali" else "Lihat Sandi Wali",
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    val clip = ClipData.newPlainText("Sandi Wali", guardianPassword.ifBlank { "${currentStudentSlug}123" })
                                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                    cm?.setPrimaryClip(clip)
                                                    Toast.makeText(context, "Password Wali disalin", Toast.LENGTH_SHORT).show()
                                                },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(Icons.Default.ContentCopy, contentDescription = "Salin Sandi Wali", modifier = Modifier.size(15.dp))
                                            }
                                        }
                                    }
                                }
                            }

                            // Variasi Format Username Wali Cepat
                            Text(text = "Pilihan Format Username Wali Santri:", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = guardianUsername == "wali.$currentStudentSlug",
                                    onClick = {
                                        isManualCredentialEdit = true
                                        guardianUsername = "wali.$currentStudentSlug"
                                    },
                                    label = { Text("wali.$currentStudentSlug", fontSize = 10.sp) },
                                    modifier = Modifier.height(28.dp)
                                )
                                if (currentGuardianSlug.isNotBlank() && currentGuardianSlug != currentStudentSlug) {
                                    FilterChip(
                                        selected = guardianUsername == "wali.$currentGuardianSlug",
                                        onClick = {
                                            isManualCredentialEdit = true
                                            guardianUsername = "wali.$currentGuardianSlug"
                                        },
                                        label = { Text("wali.$currentGuardianSlug", fontSize = 10.sp) },
                                        modifier = Modifier.height(28.dp)
                                    )
                                }
                                FilterChip(
                                    selected = guardianUsername == "wali.$currentStudentSlug.$currentNisSuffix",
                                    onClick = {
                                        isManualCredentialEdit = true
                                        guardianUsername = "wali.$currentStudentSlug.$currentNisSuffix"
                                    },
                                    label = { Text("wali.$currentStudentSlug.$currentNisSuffix", fontSize = 10.sp) },
                                    modifier = Modifier.height(28.dp)
                                )
                            }

                            // Button Salin Info Akun Siap Kirim WhatsApp
                            OutlinedButton(
                                onClick = {
                                    val finalGrdUser = guardianUsername.ifBlank { "wali.$currentStudentSlug" }
                                    val finalGrdPass = guardianPassword.ifBlank { "${currentStudentSlug}123" }
                                    val stName = fullName.ifBlank { "Ananda Santri" }
                                    val waMessage = buildString {
                                        append("Assalamu'alaikum Warahmatullahi Wabarakatuh.\n\n")
                                        append("Yth. Bapak/Ibu Wali Santri dari $stName,\n")
                                        append("Berikut adalah akun resmi masuk ke Aplikasi Al-Mustaqim:\n\n")
                                        append("👤 Username: $finalGrdUser\n")
                                        append("🔑 Password: $finalGrdPass\n")
                                        append("🌐 Peran: Wali Santri\n\n")
                                        append("Akun ini dapat digunakan untuk:\n")
                                        append("• Memantau hafalan Al-Qur'an santri\n")
                                        append("• Mengecek riwayat kehadiran (Jamaah, Madin & Sekolah)\n")
                                        append("• Melihat tagihan & upload bukti transfer Syahriah\n")
                                        append("• Mengajukan perizinan kepulangan\n\n")
                                        append("Wassalamu'alaikum Warahmatullahi Wabarakatuh.\n")
                                        append("— Pengasuh Ponpes Al-Mustaqim")
                                    }
                                    val clip = ClipData.newPlainText("Akun Al-Mustaqim untuk Wali", waMessage)
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(clip)
                                    Toast.makeText(context, "Pesan info akun Wali disalin! Siap kirim via WhatsApp.", Toast.LENGTH_LONG).show()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("copy_guardian_whatsapp_credentials_button"),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Salin Pesan Akun untuk WhatsApp Wali", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                            }
                        }
                    }

                    // Card 2: Akun Santri
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("student_credential_preview_box")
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
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.School,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Akun Login Santri",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(2.dp)
                                ) {
                                    Text(
                                        text = "Role: SANTRI",
                                        color = Color.White,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Username Santri Box
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(text = "User Santri", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(
                                                text = studentUsername.ifBlank { "santri.$currentStudentSlug" },
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                val clip = ClipData.newPlainText("User Santri", studentUsername.ifBlank { "santri.$currentStudentSlug" })
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                cm?.setPrimaryClip(clip)
                                                Toast.makeText(context, "Username Santri disalin", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = "Salin User Santri", modifier = Modifier.size(15.dp))
                                        }
                                    }
                                }

                                // Password Santri Box
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(text = "Sandi Santri", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(
                                                text = if (showStudentPassword) studentPassword.ifBlank { "${currentStudentSlug}123" } else "••••••••",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1
                                            )
                                        }
                                        Row {
                                            IconButton(
                                                onClick = { showStudentPassword = !showStudentPassword },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(
                                                    if (showStudentPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                    contentDescription = if (showStudentPassword) "Sembunyikan Sandi Santri" else "Lihat Sandi Santri",
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    val clip = ClipData.newPlainText("Sandi Santri", studentPassword.ifBlank { "${currentStudentSlug}123" })
                                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                    cm?.setPrimaryClip(clip)
                                                    Toast.makeText(context, "Password Santri disalin", Toast.LENGTH_SHORT).show()
                                                },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(Icons.Default.ContentCopy, contentDescription = "Salin Sandi Santri", modifier = Modifier.size(15.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Kustomisasi Manual (Opsional)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { isManualCredentialEdit = !isManualCredentialEdit },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isManualCredentialEdit) "Sembunyikan Pengeditan Manual" else "⚙️ Kustomisasi User & Password Manual (Opsional)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Icon(
                            imageVector = if (isManualCredentialEdit) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    if (isManualCredentialEdit) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Ubah Username & Password secara kustom jika diperlukan:",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = guardianUsername,
                                    onValueChange = {
                                        guardianUsername = it
                                        isManualCredentialEdit = true
                                    },
                                    label = { Text("Username Wali") },
                                    placeholder = { Text("wali.$currentStudentSlug") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("input_new_guardian_username"),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                OutlinedTextField(
                                    value = guardianPassword,
                                    onValueChange = {
                                        guardianPassword = it
                                        isManualCredentialEdit = true
                                    },
                                    label = { Text("Password Wali") },
                                    placeholder = { Text("${currentStudentSlug}135") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("input_new_guardian_password"),
                                    shape = RoundedCornerShape(10.dp)
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = studentUsername,
                                    onValueChange = {
                                        studentUsername = it
                                        isManualCredentialEdit = true
                                    },
                                    label = { Text("Username Santri") },
                                    placeholder = { Text("santri.$currentStudentSlug") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("input_new_student_username"),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                OutlinedTextField(
                                    value = studentPassword,
                                    onValueChange = {
                                        studentPassword = it
                                        isManualCredentialEdit = true
                                    },
                                    label = { Text("Password Santri") },
                                    placeholder = { Text("${currentStudentSlug}135") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("input_new_student_password"),
                                    shape = RoundedCornerShape(10.dp)
                                )
                            }

                            TextButton(
                                onClick = {
                                    isManualCredentialEdit = false
                                    studentUsername = "santri.$currentStudentSlug"
                                    studentPassword = "${currentStudentSlug}135"
                                    guardianUsername = "wali.$currentStudentSlug"
                                    guardianPassword = "${currentStudentSlug}135"
                                },
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Kembalikan ke Otomatis Sistem", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            // Live Preview KTS Otomatis dari Biodata & Foto yang Diinput
            val previewStudent = remember(
                fullName, nickName, nis, gender, birthPlaceDate, address,
                className, roomName, halaqahGroup, photoUri, registrationDate
            ) {
                Student(
                    id = "preview_new_santri",
                    nis = nis.ifBlank { "2026.01.000" },
                    nisn = nisn,
                    fullName = fullName.ifBlank { "Nama Santri" },
                    nickName = nickName.ifBlank { "Santri" },
                    gender = gender,
                    birthPlaceDate = birthPlaceDate.ifBlank { "-" },
                    address = address.ifBlank { "-" },
                    className = className,
                    roomName = roomName,
                    halaqahGroup = halaqahGroup,
                    guardianId = "",
                    guardianName = guardianName.ifBlank { "-" },
                    guardianPhone = guardianPhone,
                    guardianRelation = guardianRelation,
                    entryYear = registrationDate.trim().take(4).ifBlank { "2026" },
                    photoUri = photoUri
                )
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Badge,
                                contentDescription = null,
                                tint = GoldAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Pratinjau KTS Otomatis",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "Tap kartu untuk balik",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    com.example.ui.components.DigitalKtsFlipCard(
                        student = previewStudent,
                        showActionButtons = false
                    )
                    Text(
                        text = "Saat disimpan, biodata & foto di atas otomatis mengisi KTS dan file PDF langsung terunduh ke folder Download HP.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Action Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("cancel_add_student_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Batal", fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = {
                        val trimmedName = fullName.trim()
                        val trimmedNis = nis.trim()
                        val trimmedClass = className.trim()
                        val trimmedRoom = roomName.trim()

                        showNameError = trimmedName.isEmpty()
                        showNisError = trimmedNis.isEmpty()
                        showClassError = trimmedClass.isEmpty()
                        showRoomError = trimmedRoom.isEmpty()

                        if (trimmedName.isEmpty() || trimmedNis.isEmpty() || trimmedClass.isEmpty() || trimmedRoom.isEmpty()) {
                            Toast.makeText(
                                context,
                                "Lengkapi data wajib: Nama Lengkap, NIS, Kelas, dan Kamar Asrama.",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            val resolvedNick = nickName.trim().ifBlank {
                                trimmedName.split(" ").firstOrNull() ?: trimmedName
                            }
                            val slug = resolvedNick.lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "santri" }
                            val parsedJuz = currentJuzText.toDoubleOrNull()?.coerceIn(0.0, 30.0) ?: 0.0
                            val resolvedRegDate = registrationDate.trim().ifBlank { SimpRepository.currentDateKeyJakarta() }
                            val newStudentId = "san_" + UUID.randomUUID().toString().take(6)
                            val newGuardianId = "usr_guardian_" + UUID.randomUUID().toString().take(6)
                            val resolvedStudentUser = studentUsername.trim().ifBlank { "santri.$slug" }
                            val resolvedStudentPass = studentPassword.trim().ifBlank { "${slug}135" }
                            val resolvedGuardianUser = guardianUsername.trim().ifBlank { "wali.$slug" }
                            val resolvedGuardianPass = guardianPassword.trim().ifBlank { "${slug}135" }
                            val resolvedClassId = com.example.data.repository.SimpRepository.resolveClassIdFromName(trimmedClass)
                            val matchedRoom = dormRooms.firstOrNull { it.namaKamar.equals(trimmedRoom, ignoreCase = true) }
                            val resolvedRoomId = matchedRoom?.id ?: ""
                            val newStudent = Student(
                                id = newStudentId,
                                nis = trimmedNis,
                                nisn = nisn.trim(),
                                fullName = trimmedName,
                                nickName = resolvedNick,
                                gender = gender,
                                birthPlaceDate = birthPlaceDate.trim(),
                                address = address.trim(),
                                className = trimmedClass,
                                classId = resolvedClassId,
                                groupName = trimmedClass,
                                roomName = trimmedRoom,
                                roomId = resolvedRoomId,
                                halaqahGroup = halaqahGroup.trim(),
                                guardianId = newGuardianId,
                                guardianName = guardianName.trim(),
                                guardianPhone = guardianPhone.trim(),
                                guardianRelation = guardianRelation,
                                entryYear = resolvedRegDate.take(4).ifBlank { SimpRepository.currentDateKeyJakarta().take(4) },
                                status = "Aktif",
                                isBoarding = isBoarding,
                                currentJuz = parsedJuz,
                                totalHafalanTarget = 30,
                                photoUri = photoUri,
                                studentUsername = resolvedStudentUser,
                                studentPassword = resolvedStudentPass,
                                guardianUsername = resolvedGuardianUser,
                                guardianPassword = resolvedGuardianPass,
                                credentialsCreatedBy = currentUser?.name?.let { "Dibuat otomatis oleh $it" } ?: "Sistem Otomatis Input Santri",
                                credentialsUpdatedAt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.forLanguageTag("id-ID")).apply {
                                    timeZone = SimpRepository.JAKARTA_TIME_ZONE
                                }.format(Date()),
                                schoolInfaqAmount = selectedSchoolInfaq.amount ?: 100_000L
                            )
                            coroutineScope.launch {
                                roomRepository.insertSantri(
                                    SantriEntity.fromDomain(
                                        student = newStudent,
                                        registrationDate = resolvedRegDate
                                    )
                                )
                            }
                            onSave(newStudent)
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("submit_add_student_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Simpan Santri", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
