package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminMasterDataScreen(
    currentUser: UserProfile,
    masterTeachers: List<MasterTeacher>,
    masterKitabs: List<MasterKitab>,
    madinClassConfigs: List<MadinClassConfig>,
    onSaveTeacher: (MasterTeacher) -> Unit,
    onDeleteTeacher: (String) -> Unit,
    onSaveKitab: (MasterKitab) -> Unit,
    onDeleteKitab: (String) -> Unit,
    onSaveClassConfig: (MadinClassConfig) -> Unit,
    onNavigateBack: () -> Unit = {}
) {
    val isAdmin = currentUser.role.canManageMadinCurriculum ||
            currentUser.role == UserRole.ADMIN ||
            currentUser.role == UserRole.SUPER_ADMIN ||
            currentUser.role == UserRole.TEACHER

    // Default to Tab 2 (Jadwal Madin) or keep 3 tabs: 0 = Jadwal Madin, 1 = Guru, 2 = Kitab
    var selectedTab by remember { mutableStateOf(0) } // 0: Jadwal Madin, 1: Guru, 2: Kitab

    // Search and Filters
    var teacherSearchQuery by remember { mutableStateOf("") }
    var kitabSearchQuery by remember { mutableStateOf("") }
    var selectedKitabCategory by remember { mutableStateOf("Semua") }
    var selectedClassFilter by remember { mutableStateOf("Semua Kelas") }

    // Dialog states
    var showTeacherDialog by remember { mutableStateOf(false) }
    var teacherToEdit by remember { mutableStateOf<MasterTeacher?>(null) }

    var showKitabDialog by remember { mutableStateOf(false) }
    var kitabToEdit by remember { mutableStateOf<MasterKitab?>(null) }

    var showConfigDialog by remember { mutableStateOf(false) }
    var configToEdit by remember { mutableStateOf<MadinClassConfig?>(null) }

    // Direct Day Slot Editing State
    var daySlotEditContext by remember { mutableStateOf<Pair<MadinClassConfig, MadinWeeklyDaySlot>?>(null) }

    var teacherToDeleteId by remember { mutableStateOf<String?>(null) }
    var kitabToDeleteId by remember { mutableStateOf<String?>(null) }

    val categories = listOf(
        "Semua",
        "Fiqih",
        "Akhlaq",
        "Tauhid",
        "Nahwu",
        "Shorof",
        "Tarikh",
        "Hadits",
        "Tajwid",
        "Lughot",
        "Usul Fiqh",
        "Aswaja"
    )

    val filteredTeachers = remember(masterTeachers, teacherSearchQuery) {
        if (teacherSearchQuery.isBlank()) masterTeachers
        else masterTeachers.filter {
            it.name.contains(teacherSearchQuery, ignoreCase = true) ||
                    it.nip.contains(teacherSearchQuery, ignoreCase = true) ||
                    it.specialization.contains(teacherSearchQuery, ignoreCase = true) ||
                    it.assignedClass.contains(teacherSearchQuery, ignoreCase = true) ||
                    it.notes.contains(teacherSearchQuery, ignoreCase = true)
        }
    }

    val filteredKitabs = remember(masterKitabs, kitabSearchQuery, selectedKitabCategory) {
        masterKitabs.filter { kitab ->
            val matchesQuery = kitabSearchQuery.isBlank() ||
                    kitab.title.contains(kitabSearchQuery, ignoreCase = true) ||
                    kitab.author.contains(kitabSearchQuery, ignoreCase = true) ||
                    kitab.targetClass.contains(kitabSearchQuery, ignoreCase = true) ||
                    kitab.description.contains(kitabSearchQuery, ignoreCase = true)
            val matchesCategory = selectedKitabCategory == "Semua" ||
                    kitab.category.contains(selectedKitabCategory, ignoreCase = true)
            matchesQuery && matchesCategory
        }
    }

    val visibleClassConfigs = remember(madinClassConfigs, selectedClassFilter) {
        if (selectedClassFilter == "Semua Kelas") madinClassConfigs
        else madinClassConfigs.filter { it.className.equals(selectedClassFilter, ignoreCase = true) }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_master_data_screen"),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            if (isAdmin && selectedTab != 0) {
                ExtendedFloatingActionButton(
                    onClick = {
                        if (selectedTab == 1) {
                            teacherToEdit = null
                            showTeacherDialog = true
                        } else if (selectedTab == 2) {
                            kitabToEdit = null
                            showKitabDialog = true
                        }
                    },
                    icon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    text = {
                        Text(
                            if (selectedTab == 1) "+ Tambah Guru" else "+ Tambah Kitab",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    },
                    containerColor = EmeraldPrimary,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(14.dp)
                )
            }
        }
    ) { paddingValues ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(MaterialTheme.colorScheme.background)
        ) {
            val isWide = maxWidth >= 600.dp

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 10.dp,
                    end = 10.dp,
                    top = 8.dp,
                    bottom = if (isAdmin && selectedTab != 0) 116.dp else 32.dp
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 1. Header Banner: JADWAL PELAJARAN KELAS DINIYAH PONPES AL MUSTAQIM
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = EmeraldPrimary)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(GoldAccent.copy(alpha = 0.22f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CalendarMonth,
                                            contentDescription = null,
                                            tint = GoldAccent,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "JADWAL PELAJARAN KELAS DINIYAH",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "PONPES AL MUSTAQIM • TAHUN ${madinClassConfigs.firstOrNull()?.academicYear ?: "2026/2027"}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = GoldAccent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isAdmin) GoldAccent else Color.White.copy(alpha = 0.2f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (isAdmin) Icons.Default.EditCalendar else Icons.Default.Lock,
                                            contentDescription = null,
                                            tint = if (isAdmin) Color(0xFF0E7490) else Color.White,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (isAdmin) "Bisa Diedit" else "Baca Saja",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isAdmin) Color(0xFF0E7490) else Color.White,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. 3-Tab Pill Selector: Jadwal Madin, Guru, Kitab
                item {
                    val tabItems = listOf(
                        Triple(0, "Jadwal Madin", Icons.Default.TableChart),
                        Triple(1, "Guru (${masterTeachers.size})", Icons.Default.People),
                        Triple(2, "Kitab (${masterKitabs.size})", Icons.AutoMirrored.Filled.MenuBook)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .horizontalScroll(rememberScrollState())
                            .padding(3.dp)
                            .testTag("master_data_tabs_scroll_row"),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        tabItems.forEach { (idx, title, icon) ->
                            val selected = selectedTab == idx
                            Surface(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable { selectedTab = idx }
                                    .testTag("master_data_tab_$idx"),
                                shape = RoundedCornerShape(9.dp),
                                color = if (selected) EmeraldPrimary else Color.Transparent
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = title,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Tab Content
                when (selectedTab) {
                    // TAB 0: JADWAL PELAJARAN KELAS DINIYAH (KELAS 1 - 4) + TABEL KITAB PER KELAS
                    0 -> {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    contentPadding = PaddingValues(end = 12.dp, top = 2.dp, bottom = 2.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("master_data_class_filter_row")
                                ) {
                                    val classTabs = listOf("Semua Kelas") + madinClassConfigs.map { it.className }
                                    items(classTabs) { clsLabel ->
                                        FilterChip(
                                            selected = selectedClassFilter == clsLabel,
                                            onClick = { selectedClassFilter = clsLabel },
                                            label = { Text(clsLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = EmeraldPrimary,
                                                selectedLabelColor = Color.White
                                            )
                                        )
                                    }
                                }
                            }
                        }

                        if (isAdmin) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = EmeraldContainer.copy(alpha = 0.55f),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.TouchApp, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Ketuk kolom hari pada tabel atau tombol 'Edit Jadwal' di setiap kelas untuk mengubah mapel, guru, kitab, atau tahun ajaran.",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        items(visibleClassConfigs, key = { it.id }) { config ->
                            MadinWeeklyScheduleTableCard(
                                config = config,
                                isAdmin = isAdmin,
                                onEditFullClass = {
                                    configToEdit = config
                                    showConfigDialog = true
                                },
                                onEditDaySlot = { slot ->
                                    daySlotEditContext = config to slot
                                }
                            )
                        }

                        // Tabel Daftar Kitab per Kelas (Sesuai Tabel Bawah Gambar)
                        item {
                            MadinKitabMatrixCard(
                                masterKitabs = masterKitabs,
                                madinClassConfigs = madinClassConfigs,
                                isAdmin = isAdmin,
                                onEditKitab = { ktb ->
                                    kitabToEdit = ktb
                                    showKitabDialog = true
                                },
                                onAddKitab = {
                                    kitabToEdit = null
                                    showKitabDialog = true
                                }
                            )
                        }
                    }

                    // TAB 1: DATA GURU / USTAZ
                    1 -> {
                        item {
                            OutlinedTextField(
                                value = teacherSearchQuery,
                                onValueChange = { teacherSearchQuery = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("search_teacher_input"),
                                placeholder = { Text("Cari nama guru/ustaz, mapel, atau kelas...", fontSize = 12.sp, maxLines = 1) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp)) },
                                trailingIcon = {
                                    if (teacherSearchQuery.isNotEmpty()) {
                                        IconButton(onClick = { teacherSearchQuery = "" }) {
                                            Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp)
                            )
                        }

                        if (filteredTeachers.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Data guru tidak ditemukan.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        } else if (isWide) {
                            items(filteredTeachers.chunked(2)) { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    pair.forEach { teacher ->
                                        Box(modifier = Modifier.weight(1f)) {
                                            TeacherCardItem(
                                                teacher = teacher,
                                                isAdmin = isAdmin,
                                                onEdit = {
                                                    teacherToEdit = teacher
                                                    showTeacherDialog = true
                                                },
                                                onDelete = { teacherToDeleteId = teacher.id }
                                            )
                                        }
                                    }
                                    if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        } else {
                            items(filteredTeachers, key = { it.id }) { teacher ->
                                TeacherCardItem(
                                    teacher = teacher,
                                    isAdmin = isAdmin,
                                    onEdit = {
                                        teacherToEdit = teacher
                                        showTeacherDialog = true
                                    },
                                    onDelete = { teacherToDeleteId = teacher.id }
                                )
                            }
                        }
                    }

                    // TAB 2: DAFTAR KITAB DINIYAH
                    2 -> {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = kitabSearchQuery,
                                    onValueChange = { kitabSearchQuery = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("search_kitab_input"),
                                    placeholder = { Text("Cari nama kitab, mapel, atau kelas...", fontSize = 12.sp, maxLines = 1) },
                                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp)) },
                                    trailingIcon = {
                                        if (kitabSearchQuery.isNotEmpty()) {
                                            IconButton(onClick = { kitabSearchQuery = "" }) {
                                                Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp)
                                )

                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    contentPadding = PaddingValues(end = 12.dp, top = 2.dp, bottom = 2.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("master_data_category_filter_row")
                                ) {
                                    items(categories) { category ->
                                        FilterChip(
                                            selected = selectedKitabCategory == category,
                                            onClick = { selectedKitabCategory = category },
                                            label = { Text(category, fontSize = 11.sp) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = EmeraldPrimary,
                                                selectedLabelColor = Color.White
                                            )
                                        )
                                    }
                                }
                            }
                        }

                        if (filteredKitabs.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Data kitab tidak ditemukan.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        } else if (isWide) {
                            items(filteredKitabs.chunked(2)) { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    pair.forEach { kitab ->
                                        Box(modifier = Modifier.weight(1f)) {
                                            KitabCardItem(
                                                kitab = kitab,
                                                isAdmin = isAdmin,
                                                onEdit = {
                                                    kitabToEdit = kitab
                                                    showKitabDialog = true
                                                },
                                                onDelete = { kitabToDeleteId = kitab.id }
                                            )
                                        }
                                    }
                                    if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        } else {
                            items(filteredKitabs, key = { it.id }) { kitab ->
                                KitabCardItem(
                                    kitab = kitab,
                                    isAdmin = isAdmin,
                                    onEdit = {
                                        kitabToEdit = kitab
                                        showKitabDialog = true
                                    },
                                    onDelete = { kitabToDeleteId = kitab.id }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // DIALOG ADD/EDIT TEACHER
    if (showTeacherDialog) {
        AddEditTeacherDialog(
            teacher = teacherToEdit,
            onDismiss = { showTeacherDialog = false },
            onSave = { teacher ->
                onSaveTeacher(teacher)
                showTeacherDialog = false
            }
        )
    }

    // DIALOG ADD/EDIT KITAB
    if (showKitabDialog) {
        AddEditKitabDialog(
            kitab = kitabToEdit,
            onDismiss = { showKitabDialog = false },
            onSave = { kitab ->
                onSaveKitab(kitab)
                showKitabDialog = false
            }
        )
    }

    // DIALOG EDIT FULL MADIN CLASS & WEEKLY SCHEDULE
    if (showConfigDialog && configToEdit != null) {
        EditMadinClassConfigDialog(
            config = configToEdit!!,
            availableTeachers = masterTeachers,
            availableKitabs = masterKitabs,
            onDismiss = { showConfigDialog = false },
            onSave = { updatedConfig ->
                onSaveClassConfig(updatedConfig)
                showConfigDialog = false
            }
        )
    }

    // DIALOG EDIT SINGLE DAY SCHEDULE SLOT (SENIN - AHAD)
    if (daySlotEditContext != null) {
        val (targetClassConfig, targetDaySlot) = daySlotEditContext!!
        EditMadinWeeklyDaySlotDialog(
            className = targetClassConfig.className,
            daySlot = targetDaySlot,
            availableTeachers = masterTeachers,
            availableKitabs = masterKitabs,
            onDismiss = { daySlotEditContext = null },
            onSaveSlot = { updatedSlot ->
                val updatedWeekly = targetClassConfig.weeklySchedule.map {
                    if (it.dayName.equals(updatedSlot.dayName, ignoreCase = true)) updatedSlot else it
                }
                val updatedAsharSummary = updatedWeekly.take(3).joinToString(" • ") { "${it.asharSubject} (${it.asharKitab})" }
                val updatedAsharTeachers = updatedWeekly.map { it.asharTeacher }.filter { it.isNotBlank() }.distinct().joinToString(" / ")
                val updatedIsyaSummary = updatedWeekly.take(3).joinToString(" • ") {
                    if (it.isyaKitab.isNotBlank() && it.isyaKitab != it.isyaSubject) "${it.isyaSubject} (${it.isyaKitab})" else it.isyaSubject
                }
                val updatedIsyaTeachers = updatedWeekly.map { it.isyaTeacher }.filter { it.isNotBlank() }.distinct().joinToString(" / ")

                val updatedConfig = targetClassConfig.copy(
                    session1Kitab = updatedAsharSummary.ifBlank { targetClassConfig.session1Kitab },
                    session1Teacher = updatedAsharTeachers.ifBlank { targetClassConfig.session1Teacher },
                    session3Kitab = updatedIsyaSummary.ifBlank { targetClassConfig.session3Kitab },
                    session3Teacher = updatedIsyaTeachers.ifBlank { targetClassConfig.session3Teacher },
                    weeklySchedule = updatedWeekly
                )
                onSaveClassConfig(updatedConfig)
                daySlotEditContext = null
            }
        )
    }

    // CONFIRMATION DIALOG DELETE TEACHER
    if (teacherToDeleteId != null) {
        AlertDialog(
            onDismissRequest = { teacherToDeleteId = null },
            title = { Text("Hapus Data Guru?") },
            text = { Text("Hapus data guru ini dari daftar?") },
            confirmButton = {
                Button(
                    onClick = {
                        teacherToDeleteId?.let { onDeleteTeacher(it) }
                        teacherToDeleteId = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { teacherToDeleteId = null }) {
                    Text("Batal")
                }
            }
        )
    }

    // CONFIRMATION DIALOG DELETE KITAB
    if (kitabToDeleteId != null) {
        AlertDialog(
            onDismissRequest = { kitabToDeleteId = null },
            title = { Text("Hapus Data Kitab?") },
            text = { Text("Hapus kitab ini dari daftar?") },
            confirmButton = {
                Button(
                    onClick = {
                        kitabToDeleteId?.let { onDeleteKitab(it) }
                        kitabToDeleteId = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { kitabToDeleteId = null }) {
                    Text("Batal")
                }
            }
        )
    }
}

