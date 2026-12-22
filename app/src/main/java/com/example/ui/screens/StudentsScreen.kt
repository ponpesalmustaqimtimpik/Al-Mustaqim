package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.*
import com.example.ui.SantriLocalViewModel
import com.example.ui.components.LazyGridLoadMoreTrigger
import com.example.ui.components.LazyLoadMoreFooter
import com.example.ui.components.StudentProfileDialog
import com.example.ui.components.rememberLazyPaginationState
import com.example.ui.theme.*
import com.example.util.PdfReportGenerator
import com.example.util.rememberHapticFeedback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentsScreen(
    currentUser: UserProfile,
    institution: InstitutionSettings = InstitutionSettings(),
    students: List<Student>,
    hafalanRecords: List<HafalanRecord> = emptyList(),
    attendanceRecords: List<AttendanceRecord> = emptyList(),
    madinAttendanceRecords: List<MadinAttendanceRecord> = emptyList(),
    healthRecords: List<HealthRecord> = emptyList(),
    laundryItems: List<LaundryItem> = emptyList(),
    pocketMoneyTransactions: List<PocketMoneyTransaction> = emptyList(),
    uploadingPhotoStudentIds: Set<String> = emptySet(),
    pendingOfflinePhotoStudentIds: Set<String> = emptySet(),
    searchQuery: String,
    selectedClassFilter: String,
    showAddStudentDialog: Boolean,
    selectedStudentDetail: Student?,
    onSearchChange: (String) -> Unit,
    onClassFilterChange: (String) -> Unit,
    onOpenAddStudent: (Boolean) -> Unit,
    onAddStudent: (Student) -> Unit,
    onSelectStudent: (Student?) -> Unit,
    onUpdateStudentPhoto: (String, String) -> Unit = { _, _ -> },
    onUpdateCredentials: (
        studentId: String,
        studentUsername: String,
        studentPassword: String,
        guardianUsername: String,
        guardianPassword: String
    ) -> Unit = { _, _, _, _, _ -> },
    onUpdateStudent: (Student) -> Unit = {},
    onTakeScheduledDebtAction: (Student) -> Unit = {},
    onOpenCredentialManager: () -> Unit = {}
) {
    val context = LocalContext.current
    val santriLocalViewModel: SantriLocalViewModel = viewModel(
        factory = SantriLocalViewModel.Factory(context)
    )
    var showRoomSantriScreen by remember { mutableStateOf(false) }

    if (showRoomSantriScreen && currentUser.role.canAddNewStudent) {
        AddSantriRoomScreen(
            viewModel = santriLocalViewModel,
            onNavigateBack = { showRoomSantriScreen = false },
            onSantriSyncedToDomain = { newDomainStudent ->
                onAddStudent(newDomainStudent)
            }
        )
        return
    }

    if (showAddStudentDialog && currentUser.role.canAddNewStudent) {
        AddStudentScreen(
            currentUser = currentUser,
            onCancel = { onOpenAddStudent(false) },
            onSave = onAddStudent
        )
        return
    }

    val focusManager = LocalFocusManager.current
    val haptic = rememberHapticFeedback()
    val coroutineScope = rememberCoroutineScope()
    var isGeneratingBatchKts by remember { mutableStateOf(false) }
    val classes = remember {
        listOf("Semua", "Kelas 1 Ula A", "Kelas 1 Ula B", "Kelas 2 Wustho", "Kelas 2 Wustho B", "Kelas 3 'Ulya", "Kelas 4 Al-Jami'ah")
    }
    var selectedGenderFilter by remember { mutableStateOf<Gender?>(null) }
    var showOnlyScheduledDebt by remember { mutableStateOf(false) }

    val canManageScheduledDebtAlert = currentUser.role.canManageFinance
    val scheduledDebtByStudent = remember(pocketMoneyTransactions, canManageScheduledDebtAlert) {
        if (canManageScheduledDebtAlert) {
            computeStudentScheduledDeductionDebtMap(pocketMoneyTransactions)
        } else {
            emptyMap()
        }
    }
    val scheduledDebtStudentCount = remember(students, scheduledDebtByStudent, canManageScheduledDebtAlert) {
        if (canManageScheduledDebtAlert) {
            students.count { scheduledDebtByStudent[it.id]?.hasDebt == true }
        } else {
            0
        }
    }

    val filteredStudents = remember(
        students,
        searchQuery,
        selectedClassFilter,
        selectedGenderFilter,
        showOnlyScheduledDebt,
        scheduledDebtByStudent,
        canManageScheduledDebtAlert
    ) {
        val trimmedQuery = searchQuery.trim()
        students.filter { student ->
            val matchQuery = trimmedQuery.isEmpty() ||
                student.fullName.contains(trimmedQuery, ignoreCase = true) ||
                student.nickName.contains(trimmedQuery, ignoreCase = true) ||
                student.nis.contains(trimmedQuery, ignoreCase = true) ||
                student.nisn.contains(trimmedQuery, ignoreCase = true) ||
                student.roomName.contains(trimmedQuery, ignoreCase = true)
            val matchClass = if (selectedClassFilter == "Semua") true else student.className.startsWith(selectedClassFilter)
            val matchGender = selectedGenderFilter == null || student.gender == selectedGenderFilter
            val matchScheduledDebt = !showOnlyScheduledDebt || !canManageScheduledDebtAlert ||
                (scheduledDebtByStudent[student.id]?.hasDebt == true)
            matchQuery && matchClass && matchGender && matchScheduledDebt
        }
    }

    val studentGridState = rememberLazyGridState()
    val studentPagination = rememberLazyPaginationState(
        totalCount = filteredStudents.size,
        initialPageSize = 20,
        pageStep = 20,
        resetKey = listOf(searchQuery.trim(), selectedClassFilter, selectedGenderFilter, showOnlyScheduledDebt)
    )
    val pagedStudents = remember(filteredStudents, studentPagination.visibleCount) {
        if (filteredStudents.size <= studentPagination.visibleCount) {
            filteredStudents
        } else {
            filteredStudents.subList(0, studentPagination.visibleCount)
        }
    }
    LazyGridLoadMoreTrigger(
        gridState = studentGridState,
        hasMore = studentPagination.hasMore,
        onLoadMore = { studentPagination.loadMore() }
    )

    val isFilterActive = searchQuery.isNotBlank() ||
        selectedGenderFilter != null ||
        selectedClassFilter != "Semua" ||
        showOnlyScheduledDebt

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("students_screen")
    ) {
        LazyVerticalGrid(
            state = studentGridState,
            columns = GridCells.Adaptive(minSize = 310.dp),
            modifier = Modifier
                .fillMaxSize()
                .testTag("student_list_column"),
            contentPadding = PaddingValues(bottom = if (currentUser.role == UserRole.TREASURER) 88.dp else 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(
                key = "students_header_controls",
                span = { GridItemSpan(maxLineSpan) },
                contentType = { "header_controls" }
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("student_search_bar_container"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchChange,
                            placeholder = { Text(text = "Cari nama santri", fontSize = 12.sp, maxLines = 1) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = "Cari Santri",
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { onSearchChange("") },
                                        modifier = Modifier.testTag("clear_student_search_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Bersihkan pencarian",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = EmeraldPrimary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("student_search_input"),
                            shape = RoundedCornerShape(12.dp)
                        )

                        if (currentUser.role.canAddNewStudent && currentUser.role != UserRole.TREASURER) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = { onOpenAddStudent(true) },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("add_student_button")
                            ) {
                                Icon(Icons.Default.PersonAdd, contentDescription = "Tambah Santri", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("+ Santri", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }

                    if (currentUser.role.canAddNewStudent || currentUser.role.canManageUserCredentials) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (currentUser.role.canAddNewStudent) {
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { showRoomSantriScreen = true }
                                        .testTag("open_room_santri_screen_button"),
                                    shape = RoundedCornerShape(10.dp),
                                    color = EmeraldPrimary.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.45f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Storage,
                                                contentDescription = null,
                                                tint = EmeraldPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Data Lokal (Room)",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Default.ChevronRight,
                                            contentDescription = "Buka Layar Input Room Database",
                                            tint = EmeraldPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            if (currentUser.role.canManageUserCredentials) {
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onOpenCredentialManager() }
                                        .testTag("students_open_superadmin_credentials_banner"),
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFF6B21A8).copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, Color(0xFF6B21A8).copy(alpha = 0.4f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AdminPanelSettings,
                                                contentDescription = null,
                                                tint = Color(0xFF6B21A8),
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Akun Santri & Wali",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Default.ChevronRight,
                                            contentDescription = "Buka Manajemen Akun",
                                            tint = Color(0xFF6B21A8),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (currentUser.role.canEditStudentBiodata || currentUser.role.canManageUserCredentials || currentUser.role.canViewReports) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        haptic()
                                        coroutineScope.launch {
                                            val pdfFile = withContext(Dispatchers.IO) {
                                                PdfReportGenerator.generateAllStudentsDirectoryPdf(
                                                    context = context,
                                                    students = students,
                                                    adminUser = currentUser
                                                )
                                            }
                                            if (pdfFile != null && pdfFile.exists()) {
                                                PdfReportGenerator.openPdfFile(context, pdfFile, "Buku Induk Santri")
                                                Toast.makeText(context, "📄 Buku Induk PDF (${students.size} Santri) Berhasil Diekspor", Toast.LENGTH_SHORT).show()
                                            } else {
                                                Toast.makeText(context, "Gagal Meng-generate PDF Buku Induk Santri", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                    .testTag("students_screen_export_all_pdf_banner"),
                                shape = RoundedCornerShape(10.dp),
                                color = EmeraldPrimary.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PictureAsPdf,
                                        contentDescription = null,
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Buku Induk (${students.size})",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = !isGeneratingBatchKts) {
                                        haptic()
                                        val ktsStudents = if (filteredStudents.isNotEmpty()) filteredStudents else students
                                        if (ktsStudents.isEmpty()) {
                                            Toast.makeText(context, "Belum ada data santri untuk dicetak", Toast.LENGTH_SHORT).show()
                                            return@clickable
                                        }
                                        isGeneratingBatchKts = true
                                        coroutineScope.launch {
                                            val result = withContext(Dispatchers.IO) {
                                                PdfReportGenerator.generateAndDownloadKtsPdf(
                                                    context = context,
                                                    students = ktsStudents
                                                )
                                            }
                                            isGeneratingBatchKts = false
                                            if (result != null && result.file.exists()) {
                                                val savedPath = result.downloadDisplayPath ?: "folder Download/KTS_AlMustaqim"
                                                Toast.makeText(
                                                    context,
                                                    "KTS ${ktsStudents.size} santri terunduh di $savedPath • Menyiapkan cetak...",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                                PdfReportGenerator.printKtsPdf(
                                                    context = context,
                                                    pdfFile = result.file,
                                                    jobName = "Cetak_KTS_${ktsStudents.size}_Santri"
                                                )
                                            } else {
                                                Toast.makeText(context, "Gagal membuat berkas PDF KTS", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                    .testTag("students_screen_print_kts_grid_button"),
                                shape = RoundedCornerShape(10.dp),
                                color = GoldAccent.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Print,
                                        contentDescription = "Cetak dan Unduh Semua KTS",
                                        tint = GoldAccent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isGeneratingBatchKts) {
                                            "Membuat PDF..."
                                        } else {
                                            val targetCount = if (filteredStudents.isNotEmpty()) filteredStudents.size else students.size
                                            "Cetak KTS ($targetCount)"
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item(key = "gender_all") {
                            FilterChip(
                                selected = selectedGenderFilter == null,
                                onClick = { selectedGenderFilter = null },
                                label = { Text("Semua (${students.size})", fontSize = 11.sp) }
                            )
                        }
                        item(key = "gender_putra") {
                            FilterChip(
                                selected = selectedGenderFilter == Gender.PUTRA,
                                onClick = {
                                    selectedGenderFilter = if (selectedGenderFilter == Gender.PUTRA) null else Gender.PUTRA
                                },
                                label = { Text("Putra", fontSize = 11.sp) }
                            )
                        }
                        item(key = "gender_putri") {
                            FilterChip(
                                selected = selectedGenderFilter == Gender.PUTRI,
                                onClick = {
                                    selectedGenderFilter = if (selectedGenderFilter == Gender.PUTRI) null else Gender.PUTRI
                                },
                                label = { Text("Putri", fontSize = 11.sp) }
                            )
                        }
                        if (canManageScheduledDebtAlert && scheduledDebtStudentCount > 0) {
                            item(key = "debt_filter") {
                                FilterChip(
                                    selected = showOnlyScheduledDebt,
                                    onClick = { showOnlyScheduledDebt = !showOnlyScheduledDebt },
                                    label = {
                                        Text(
                                            text = "Tunggakan Potongan ($scheduledDebtStudentCount)",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.WarningAmber,
                                            contentDescription = "Filter Santri Tunggakan Potongan Terjadwal",
                                            tint = if (showOnlyScheduledDebt) Color.White else StatusError,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = StatusError,
                                        selectedLabelColor = Color.White,
                                        containerColor = StatusErrorContainer.copy(alpha = 0.35f),
                                        labelColor = StatusError
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = showOnlyScheduledDebt,
                                        borderColor = StatusError.copy(alpha = 0.6f),
                                        selectedBorderColor = StatusError
                                    ),
                                    modifier = Modifier.testTag("filter_students_scheduled_debt_chip")
                                )
                            }
                        }
                        items(classes.filter { it != "Semua" }, key = { it }) { cls ->
                            FilterChip(
                                selected = selectedClassFilter == cls,
                                onClick = {
                                    onClassFilterChange(if (selectedClassFilter == cls) "Semua" else cls)
                                },
                                label = { Text(cls, fontSize = 11.sp) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (searchQuery.isNotBlank()) {
                                "\"${searchQuery.trim()}\": ${filteredStudents.size}/${students.size} santri"
                            } else {
                                "${filteredStudents.size} dari ${students.size} santri"
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("student_search_result_count")
                        )

                        if (isFilterActive) {
                            TextButton(
                                onClick = {
                                    onSearchChange("")
                                    selectedGenderFilter = null
                                    showOnlyScheduledDebt = false
                                    onClassFilterChange("Semua")
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("reset_student_search_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Reset Pencarian",
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Reset Filter",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldPrimary
                                )
                            }
                        }
                    }
                }
            }

            if (filteredStudents.isEmpty()) {
                item(
                    key = "students_empty_state",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = { "empty_state" }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp)
                            .testTag("empty_student_search_state"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.SearchOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (searchQuery.isNotBlank()) {
                                    "Tidak ada santri dengan nama \"${searchQuery.trim()}\""
                                } else {
                                    "Tidak ada santri yang cocok"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (isFilterActive) {
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        onSearchChange("")
                                        selectedGenderFilter = null
                                        showOnlyScheduledDebt = false
                                        onClassFilterChange("Semua")
                                    },
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ClearAll,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Tampilkan Semua Santri", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            } else {
                items(
                    items = pagedStudents,
                    key = { it.id },
                    contentType = { "student_card" }
                ) { student ->
                    val studentScheduledDebt = if (canManageScheduledDebtAlert) {
                        scheduledDebtByStudent[student.id]
                    } else null
                    StudentItemCard(
                        student = student,
                        isSuperAdmin = currentUser.role.canManageUserCredentials,
                        scheduledDebt = studentScheduledDebt,
                        isUploadingPhoto = student.id in uploadingPhotoStudentIds,
                        isPendingOfflinePhoto = student.id in pendingOfflinePhotoStudentIds,
                        onClick = { onSelectStudent(student) },
                        onCapturePhoto = { capturedUri ->
                            onUpdateStudentPhoto(student.id, capturedUri)
                        }
                    )
                }
                if (studentPagination.hasMore) {
                    item(
                        key = "students_load_more_footer",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = { "load_more_footer" }
                    ) {
                        LazyLoadMoreFooter(
                            shownCount = pagedStudents.size,
                            totalCount = filteredStudents.size,
                            itemLabel = "santri",
                            onLoadMore = { studentPagination.loadMore() },
                            testTag = "students_load_more_footer"
                        )
                    }
                }
            }
        }
    }

    selectedStudentDetail?.let { student ->
        StudentProfileDialog(
            student = student,
            currentUser = currentUser,
            institution = institution,
            hafalanRecords = hafalanRecords,
            attendanceRecords = attendanceRecords,
            madinAttendanceRecords = madinAttendanceRecords,
            healthRecords = healthRecords,
            laundryItems = laundryItems,
            pocketMoneyTransactions = pocketMoneyTransactions,
            isUploadingPhoto = student.id in uploadingPhotoStudentIds,
            isPendingOfflinePhoto = student.id in pendingOfflinePhotoStudentIds,
            onUpdatePhoto = { newUri ->
                onUpdateStudentPhoto(student.id, newUri)
            },
            onUpdateCredentials = { stUser, stPass, grdUser, grdPass ->
                onUpdateCredentials(student.id, stUser, stPass, grdUser, grdPass)
            },
            onUpdateStudent = onUpdateStudent,
            onTakeScheduledDebtAction = if (currentUser.role.canManageFinance) {
                { targetStudent -> onTakeScheduledDebtAction(targetStudent) }
            } else null,
            onDismiss = { onSelectStudent(null) }
        )
    }
}
