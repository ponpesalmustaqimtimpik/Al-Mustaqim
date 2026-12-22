package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.ui.theme.*
import kotlin.math.roundToInt

@Composable
internal fun EducationMutabaahTab(
    currentUser: UserProfile,
    visibleStudents: List<Student>,
    completedMutabaahIds: Set<String>,
    studentDailyDays: Map<String, Set<Int>>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    statusFilter: String,
    onStatusFilterChange: (String) -> Unit,
    headerContent: @Composable () -> Unit,
    onToggleStudentDay: (studentId: String, dayIdx: Int) -> Unit,
    onOpenJuzMapForStudent: (Student) -> Unit,
    onOpenIstimaDialog: (Student) -> Unit,
    onOpenSetoranForStudent: (Student) -> Unit,
    onOpenMutabaahDetail: (Student) -> Unit
) {
    val visibleStudentIds = remember(visibleStudents) { visibleStudents.map { it.id }.toSet() }
    val achievedVisibleCount = remember(completedMutabaahIds, visibleStudentIds) {
        completedMutabaahIds.intersect(visibleStudentIds).size
    }

    val filteredMutabaahStudents = remember(visibleStudents, searchQuery, statusFilter, completedMutabaahIds) {
        visibleStudents.filter { st ->
            val isAchieved = st.id in completedMutabaahIds
            val matchesQuery = searchQuery.isBlank() ||
                st.fullName.contains(searchQuery, ignoreCase = true) ||
                st.halaqahGroup.contains(searchQuery, ignoreCase = true) ||
                st.roomName.contains(searchQuery, ignoreCase = true)
            val matchesStatus = when (statusFilter) {
                "Tercapai" -> isAchieved
                "Progres" -> !isAchieved
                else -> true
            }
            matchesQuery && matchesStatus
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("mutabaah_weekly_container")
            .testTag("mutabaah_weekly_list"),
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { headerContent() }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("Cari santri, kamar, atau kelompok halaqah...", fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("mutabaah_search_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val statusOptions = listOf("Semua", "Tercapai", "Progres")
                    statusOptions.forEach { status ->
                        val isSelected = statusFilter == status
                        FilterChip(
                            selected = isSelected,
                            onClick = { onStatusFilterChange(status) },
                            label = {
                                Text(
                                    text = when (status) {
                                        "Semua" -> "Semua (${visibleStudents.size})"
                                        "Tercapai" -> "Tercapai ($achievedVisibleCount)"
                                        else -> "Progres (${visibleStudents.size - achievedVisibleCount})"
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldPrimary,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("mutabaah_filter_$status")
                        )
                    }
                }
            }
        }

        if (filteredMutabaahStudents.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Tidak ada santri yang sesuai filter.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
            }
        } else {
            items(filteredMutabaahStudents, key = { it.id }) { st ->
                val isAchieved = st.id in completedMutabaahIds
                val isPutra = st.gender == Gender.PUTRA
                val completedDays = studentDailyDays[st.id] ?: emptySet()
                val daysCount = completedDays.size
                val targetDays = 7
                val progress = (daysCount.toFloat() / targetDays.toFloat()).coerceIn(0f, 1f)
                val dailyPaceTarget = if (isPutra) "0.5 Kaca/Hari (Target 3.5 Kaca/Pekan)" else "0.75 Kaca/Hari (Target 5.25 Kaca/Pekan)"

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        if (isAchieved) EmeraldPrimary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(if (isPutra) EmeraldContainer else GenZPurple.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WorkspacePremium,
                                    contentDescription = null,
                                    tint = if (isPutra) EmeraldPrimary else GenZPurple,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = st.fullName,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 1
                                )
                                Text(
                                    text = "${st.halaqahGroup} • ${st.roomName}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Spacer(modifier = Modifier.width(6.dp))

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isAchieved) StatusSuccessContainer else StatusWarningContainer
                            ) {
                                Text(
                                    text = if (isAchieved) "Tercapai" else "Progres",
                                    color = if (isAchieved) StatusSuccess else StatusWarning,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Pace: $dailyPaceTarget",
                                    fontSize = 10.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "$daysCount/$targetDays Hari (${(progress * 100).toInt()}%)",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isAchieved) EmeraldPrimary else MaterialTheme.colorScheme.primary
                                )
                            }

                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape),
                                color = if (isPutra) EmeraldPrimary else Color(0xFF7E22CE),
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Presensi Setoran & Muraja'ah Harian (Ketuk hari):",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )

                            val dayLabels = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Ahd")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                dayLabels.forEachIndexed { dayIdx, dayLabel ->
                                    val isChecked = dayIdx in completedDays
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isChecked) EmeraldPrimary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                        modifier = Modifier
                                            .size(width = 42.dp, height = 36.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { onToggleStudentDay(st.id, dayIdx) }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(
                                                    text = dayLabel,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isChecked) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Icon(
                                                    imageVector = if (isChecked) Icons.Default.Check else Icons.Default.Remove,
                                                    contentDescription = null,
                                                    tint = if (isChecked) Color.White else MaterialTheme.colorScheme.outlineVariant,
                                                    modifier = Modifier.size(10.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Capaian: ${st.currentJuz} / 30 Juz",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = EmeraldPrimary,
                                modifier = Modifier.clickable { onOpenJuzMapForStudent(st) }
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (!isPutra && currentUser.role.canManageHafalan) {
                                    OutlinedButton(
                                        onClick = { onOpenIstimaDialog(st) },
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        border = BorderStroke(1.dp, GenZPurple),
                                        modifier = Modifier.height(30.dp)
                                    ) {
                                        Icon(Icons.Default.Headphones, contentDescription = null, tint = GenZPurple, modifier = Modifier.size(13.dp))
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("Istima' 45m", fontSize = 10.sp, color = GenZPurple, fontWeight = FontWeight.Bold)
                                    }
                                }

                                if (currentUser.role.canManageHafalan) {
                                    Button(
                                        onClick = { onOpenSetoranForStudent(st) },
                                        shape = RoundedCornerShape(8.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(13.dp))
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("Setor", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                OutlinedButton(
                                    onClick = { onOpenMutabaahDetail(st) },
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("Target", fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun EducationJuzMapTab(
    currentUser: UserProfile,
    visibleStudents: List<Student>,
    visibleRecords: List<HafalanRecord>,
    selectedStudent: Student?,
    onSelectStudent: (Student) -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    inspectedJuzNumber: Int?,
    onInspectJuz: (Int) -> Unit,
    headerContent: @Composable () -> Unit,
    onOpenSetoranForJuz: (student: Student, juzNumber: Int, firstSurahNumber: Int?) -> Unit
) {
    val activeStudent = selectedStudent ?: visibleStudents.firstOrNull()
    val studentRecords = remember(activeStudent, visibleRecords) {
        if (activeStudent == null) emptyList()
        else visibleRecords.filter { it.studentId == activeStudent.id }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("tahfidz_juz_map_container"),
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { headerContent() }

        if (visibleStudents.size > 1) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Pilih Santri untuk Melihat Peta 30 Juz:",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldPrimary
                        )
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            placeholder = { Text("Cari nama santri atau kelas...", fontSize = 11.sp) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                        )
                        val filteredForMap = remember(visibleStudents, searchQuery) {
                            if (searchQuery.isBlank()) visibleStudents
                            else visibleStudents.filter {
                                it.fullName.contains(searchQuery, ignoreCase = true) ||
                                    it.className.contains(searchQuery, ignoreCase = true) ||
                                    it.halaqahGroup.contains(searchQuery, ignoreCase = true)
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            filteredForMap.forEach { st ->
                                val isSelected = activeStudent?.id == st.id
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    border = BorderStroke(1.dp, if (isSelected) GoldAccent else Color.Transparent),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onSelectStudent(st) }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = st.nickName.ifBlank { st.fullName.substringBefore(" ") },
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${st.currentJuz} Juz • ${st.className}",
                                            fontSize = 9.sp,
                                            color = if (isSelected) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (activeStudent != null) {
            item {
                val completedJuzCount = activeStudent.currentJuz.toInt().coerceIn(0, 30)
                val estimatedPages = (activeStudent.currentJuz * 20.0).roundToInt().coerceIn(0, 604)
                val curriculumOrderedJuz = remember {
                    listOf(
                        30, 29, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10,
                        11, 12, 13, 14, 15, 16, 17, 18, 19, 20,
                        21, 22, 23, 24, 25, 26, 27, 28
                    )
                }
                val completedJuzSet = remember(activeStudent.currentJuz, studentRecords) {
                    val fromCurriculum = curriculumOrderedJuz.take(completedJuzCount).toSet()
                    val fromTasmi = studentRecords
                        .filter { it.status == HafalanStatus.APPROVED && it.setoranType.contains("Tasmi", ignoreCase = true) }
                        .map { it.juzNumber }
                        .toSet()
                    fromCurriculum + fromTasmi
                }
                val inProgressJuz = remember(completedJuzSet, studentRecords) {
                    studentRecords.firstOrNull()?.juzNumber
                        ?: curriculumOrderedJuz.firstOrNull { it !in completedJuzSet }
                        ?: 30
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeStudent.fullName,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "NIS ${activeStudent.nis} • ${activeStudent.className} • ${activeStudent.halaqahGroup}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = GoldAccent.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, GoldAccent)
                            ) {
                                Text(
                                    text = "${activeStudent.currentJuz} / 30 Juz",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = GoldAccent,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SetoranMetricMiniCard(
                                label = "Juz Mutqin",
                                value = "${completedJuzSet.size} Juz",
                                sub = "Lulus Tasmi'",
                                accent = EmeraldPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            SetoranMetricMiniCard(
                                label = "Kaca Mushaf",
                                value = "$estimatedPages / 604",
                                sub = "Halaman Pojok",
                                accent = CyberOrangePrimary,
                                modifier = Modifier.weight(1f)
                            )
                            SetoranMetricMiniCard(
                                label = "Juz Aktif",
                                value = "Juz $inProgressJuz",
                                sub = "Sedang Ziyadah",
                                accent = GenZPurple,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        HorizontalDivider()

                        Text(
                            text = "PETA MATRIKS 30 JUZ AL-QUR'AN (Ketuk Juz untuk Rincian / Input Tasmi'):",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = EmeraldPrimary
                        )

                        val juzRows = remember { (1..30).chunked(6) }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            juzRows.forEach { rowJuzList ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    rowJuzList.forEach { juzNum ->
                                        val isCompleted = juzNum in completedJuzSet
                                        val isActiveJuz = juzNum == inProgressJuz && !isCompleted
                                        val isCurriculumPriority = juzNum in listOf(30, 29, 1, 2, 3, 4, 5)
                                        val isInspected = inspectedJuzNumber == juzNum

                                        val boxBg = when {
                                            isCompleted -> EmeraldPrimary.copy(alpha = 0.25f)
                                            isActiveJuz -> CyberOrangePrimary.copy(alpha = 0.28f)
                                            isCurriculumPriority -> GenZPurple.copy(alpha = 0.16f)
                                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                        }
                                        val boxBorder = when {
                                            isInspected -> GoldAccent
                                            isCompleted -> EmeraldPrimary
                                            isActiveJuz -> CyberOrangePrimary
                                            isCurriculumPriority -> GenZPurple.copy(alpha = 0.6f)
                                            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                        }
                                        val textColor = when {
                                            isCompleted -> EmeraldPrimary
                                            isActiveJuz -> CyberOrangePrimary
                                            isCurriculumPriority -> GenZPurple
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }

                                        Surface(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(44.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { onInspectJuz(juzNum) }
                                                .testTag("juz_matrix_cell_$juzNum"),
                                            shape = RoundedCornerShape(10.dp),
                                            color = boxBg,
                                            border = BorderStroke(if (isInspected) 2.dp else 1.dp, boxBorder)
                                        ) {
                                            Column(
                                                modifier = Modifier.fillMaxSize(),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                Text(
                                                    text = "Juz $juzNum",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = textColor
                                                )
                                                Text(
                                                    text = when {
                                                        isCompleted -> "✓ Lulus"
                                                        isActiveJuz -> "● Aktif"
                                                        isCurriculumPriority -> "Target"
                                                        else -> "Belum"
                                                    },
                                                    fontSize = 8.sp,
                                                    color = textColor
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        val targetInspectJuz = inspectedJuzNumber ?: inProgressJuz
                        val recordsInJuz = remember(studentRecords, targetInspectJuz) {
                            studentRecords.filter { it.juzNumber == targetInspectJuz }
                        }
                        val surahsInJuz = remember(targetInspectJuz) {
                            SampleSurahs.filter { it.juz == targetInspectJuz }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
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
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Detail Juz $targetInspectJuz • ${if (targetInspectJuz in completedJuzSet) "Sudah Khatam / Lulus Tasmi'" else "Dalam Progres Hafalan"}",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 12.sp,
                                            color = GoldAccent
                                        )
                                        if (surahsInJuz.isNotEmpty()) {
                                            Text(
                                                text = "Surah di Juz $targetInspectJuz: ${surahsInJuz.joinToString(", ") { it.name }}",
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (currentUser.role.canManageHafalan) {
                                        Button(
                                            onClick = {
                                                onOpenSetoranForJuz(
                                                    activeStudent,
                                                    targetInspectJuz,
                                                    surahsInJuz.firstOrNull()?.number
                                                )
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Setor Juz $targetInspectJuz", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                if (recordsInJuz.isNotEmpty()) {
                                    Text(
                                        text = "Riwayat Setoran Santri di Juz $targetInspectJuz (${recordsInJuz.size} catatan):",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    recordsInJuz.take(3).forEach { rec ->
                                        Text(
                                            text = "• ${rec.surahName} (${rec.ayatStart}-${rec.ayatEnd}) — ${rec.setoranType} • Skor ${rec.weightedScore}/100 (${rec.timestamp.substringBefore(",")})",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "Belum ada log setoran spesifik pada Juz $targetInspectJuz. Ketuk tombol 'Setor Juz $targetInspectJuz' untuk mencatat Ziyadah/Tasmi'.",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
