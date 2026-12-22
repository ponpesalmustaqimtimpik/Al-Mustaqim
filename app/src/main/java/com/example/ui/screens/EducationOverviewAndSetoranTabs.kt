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
import com.example.ui.components.TahfidzProgressRechartsBarChart
import com.example.ui.theme.*
import kotlin.math.roundToInt

@Composable
internal fun EducationProgressChartTab(
    students: List<Student>,
    visibleStudents: List<Student>,
    visibleRecords: List<HafalanRecord>,
    headerContent: @Composable () -> Unit,
    canCreateRapor: Boolean = false,
    onAddSetoranClick: () -> Unit,
    onViewRaportClick: (Student) -> Unit,
    onOpenJuzMap: (Student?) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("tahfidz_recharts_tab_container"),
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { headerContent() }
        item {
            TahfidzProgressRechartsBarChart(
                students = visibleStudents,
                hafalanRecords = visibleRecords,
                canCreateRapor = canCreateRapor,
                onAddSetoranClick = onAddSetoranClick,
                onViewRaportClick = onViewRaportClick
            )
        }

        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tahfidz_curriculum_standard_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.45f))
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
                                imageVector = Icons.Default.Verified,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "STANDAR KURIKULUM & RUBRIK TAHFIDZ PONDOK",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = EmeraldPrimary
                            )
                        }
                        TextButton(
                            onClick = { onOpenJuzMap(null) },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.height(26.dp)
                        ) {
                            Text("Peta 30 Juz →", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = GoldAccent)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            color = EmeraldContainer.copy(alpha = 0.45f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Target Pace Harian", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                                Text("• Putra: 0.5 Kaca / hari", fontSize = 10.sp)
                                Text("• Putri: 0.75 Kaca / hari", fontSize = 10.sp)
                                Text("• Udzur/Haidh: Istima' 45m", fontSize = 10.sp, color = GoldAccent)
                            }
                        }
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Bobot Nilai & Tahapan", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = GoldAccent)
                                Text("• Kelancaran 40% | Makhraj 30%", fontSize = 10.sp)
                                Text("• Tajwid 30% | Lulus ≥ 75", fontSize = 10.sp)
                                Text("• Thn 1: Juz 30 & 29 • Thn 2: 1 & 2", fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }

        item {
            val bestPutra = remember(students) {
                students.filter { it.gender == Gender.PUTRA }.maxByOrNull { it.currentJuz }
            }
            val bestPutri = remember(students) {
                students.filter { it.gender == Gender.PUTRI }.maxByOrNull { it.currentJuz }
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("santri_teladan_pekan_ini_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, GoldAccent)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.EmojiEvents,
                            contentDescription = null,
                            tint = GoldAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "LENCANA SANTRI TELADAN TAHFIDZ PEKAN INI",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = GoldAccent
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (bestPutra != null) {
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onOpenJuzMap(bestPutra) },
                                shape = RoundedCornerShape(10.dp),
                                color = EmeraldContainer.copy(alpha = 0.7f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("Teladan Putra (0.5 Kaca/hr)", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                                    Text(bestPutra.fullName, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                                    Text("${bestPutra.currentJuz} Juz • Mumtaz", fontSize = 10.sp, color = EmeraldPrimary)
                                }
                            }
                        }
                        if (bestPutri != null) {
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onOpenJuzMap(bestPutri) },
                                shape = RoundedCornerShape(10.dp),
                                color = GenZPurple.copy(alpha = 0.2f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("Teladan Putri (0.75 Kaca/hr)", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = GenZPurple)
                                    Text(bestPutri.fullName, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                                    Text("${bestPutri.currentJuz} Juz • Mumtaz", fontSize = 10.sp, color = GenZPurple)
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
internal fun EducationSetoranHistoryTab(
    currentUser: UserProfile,
    students: List<Student>,
    visibleRecords: List<HafalanRecord>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    typeFilter: String,
    onTypeFilterChange: (String) -> Unit,
    statusFilter: String,
    onStatusFilterChange: (String) -> Unit,
    headerContent: @Composable () -> Unit,
    onOpenAddHafalan: () -> Unit,
    onApproveHafalan: (String, HafalanStatus) -> Unit,
    onShareWhatsApp: (HafalanRecord) -> Unit,
    onContinueSetoran: (HafalanRecord, Student?) -> Unit
) {
    val studentById = remember(students) { students.associateBy { it.id } }

    val filteredRecords = remember(visibleRecords, searchQuery, typeFilter, statusFilter) {
        visibleRecords.filter { rec ->
            val matchesSearch = searchQuery.isBlank() ||
                rec.studentName.contains(searchQuery, ignoreCase = true) ||
                rec.surahName.contains(searchQuery, ignoreCase = true) ||
                rec.teacherName.contains(searchQuery, ignoreCase = true) ||
                rec.notes.contains(searchQuery, ignoreCase = true)
            val matchesType = when (typeFilter) {
                "Ziyadah" -> rec.setoranType.contains("Ziyadah", ignoreCase = true) || rec.setoranType.contains("Baru", ignoreCase = true)
                "Muraja'ah" -> rec.setoranType.contains("Muraja", ignoreCase = true)
                "Tasmi'" -> rec.setoranType.contains("Tasmi", ignoreCase = true) || rec.setoranType.contains("Ujian", ignoreCase = true) || rec.setoranType.contains("Munaqasyah", ignoreCase = true)
                "Istima'" -> rec.setoranType.contains("Istima", ignoreCase = true)
                else -> true
            }
            val matchesStatus = when (statusFilter) {
                "Disetujui" -> rec.status == HafalanStatus.APPROVED
                "Menunggu" -> rec.status == HafalanStatus.PENDING
                "Perlu Ulangi" -> rec.status == HafalanStatus.NEEDS_REVISION
                else -> true
            }
            matchesSearch && matchesType && matchesStatus
        }
    }

    val totalZiyadahCount = remember(visibleRecords) {
        visibleRecords.count { it.setoranType.contains("Ziyadah", ignoreCase = true) || it.setoranType.contains("Baru", ignoreCase = true) }
    }
    val totalMurajaahCount = remember(visibleRecords) {
        visibleRecords.count { it.setoranType.contains("Muraja", ignoreCase = true) || it.setoranType.contains("Tasmi", ignoreCase = true) }
    }
    val pendingCount = remember(visibleRecords) {
        visibleRecords.count { it.status == HafalanStatus.PENDING }
    }
    val avgScore = remember(visibleRecords) {
        if (visibleRecords.isNotEmpty()) visibleRecords.map { it.weightedScore }.average().roundToInt() else 92
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { headerContent() }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SetoranMetricMiniCard(
                    label = "Total Setoran",
                    value = "${visibleRecords.size}",
                    sub = "Riwayat",
                    accent = EmeraldPrimary,
                    modifier = Modifier.weight(1f)
                )
                SetoranMetricMiniCard(
                    label = "Ziyadah",
                    value = "$totalZiyadahCount",
                    sub = "Hafalan Baru",
                    accent = CyberOrangePrimary,
                    modifier = Modifier.weight(1f)
                )
                SetoranMetricMiniCard(
                    label = "Muraja'ah",
                    value = "$totalMurajaahCount",
                    sub = "& Tasmi'",
                    accent = GenZPurple,
                    modifier = Modifier.weight(1f)
                )
                SetoranMetricMiniCard(
                    label = "Rata Nilai",
                    value = "$avgScore/100",
                    sub = if (pendingCount > 0) "$pendingCount antre" else "Mutqin",
                    accent = GoldAccent,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("Cari nama santri, surah, atau ustaz penyimak...", fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Default.Clear, contentDescription = "Bersihkan", modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("setoran_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("Semua", "Ziyadah", "Muraja'ah", "Tasmi'", "Istima'").forEach { typeOpt ->
                        val selected = typeFilter == typeOpt
                        FilterChip(
                            selected = selected,
                            onClick = { onTypeFilterChange(typeOpt) },
                            label = { Text(typeOpt, fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldPrimary,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                    VerticalDivider(modifier = Modifier.height(22.dp))
                    listOf("Semua", "Disetujui", "Menunggu", "Perlu Ulangi").forEach { statusOpt ->
                        val selected = statusFilter == statusOpt
                        FilterChip(
                            selected = selected,
                            onClick = { onStatusFilterChange(statusOpt) },
                            label = { Text(statusOpt, fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = GoldAccent.copy(alpha = 0.25f),
                                selectedLabelColor = GoldAccent
                            )
                        )
                    }
                }
            }
        }

        if (filteredRecords.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = "Belum ada riwayat setoran hafalan pada filter ini.",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (currentUser.role.canManageHafalan) {
                            Button(
                                onClick = onOpenAddHafalan,
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Catat Setoran Pertama")
                            }
                        }
                    }
                }
            }
        } else {
            items(filteredRecords, key = { it.id }) { record ->
                val studentObj = studentById[record.studentId]
                HafalanRecordCard(
                    record = record,
                    student = studentObj,
                    canApprove = currentUser.role.canManageHafalan,
                    onApprove = { newStatus -> onApproveHafalan(record.id, newStatus) },
                    onShareWhatsApp = { onShareWhatsApp(record) },
                    onContinueSetoran = { onContinueSetoran(record, studentObj) }
                )
            }
        }
    }
}

@Composable
internal fun SetoranMetricMiniCard(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(text = label, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = accent, maxLines = 1)
            Text(text = value, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Text(text = sub, fontSize = 8.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
internal fun HafalanRecordCard(
    record: HafalanRecord,
    student: Student? = null,
    canApprove: Boolean,
    onApprove: (HafalanStatus) -> Unit,
    onShareWhatsApp: () -> Unit = {},
    onContinueSetoran: () -> Unit = {}
) {
    val typeAccent = when {
        record.setoranType.contains("Tasmi", ignoreCase = true) || record.setoranType.contains("Ujian", ignoreCase = true) -> GoldAccent
        record.setoranType.contains("Muraja", ignoreCase = true) -> CyberOrangePrimary
        record.setoranType.contains("Istima", ignoreCase = true) -> GenZPurple
        else -> EmeraldPrimary
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(typeAccent.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = typeAccent, modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = record.studentName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = buildString {
                                if (student != null) append("${student.className} • ")
                                append("${record.timestamp} • Ust. ${record.teacherName}")
                            },
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                val statusBg = when (record.status) {
                    HafalanStatus.APPROVED -> StatusSuccessContainer
                    HafalanStatus.PENDING -> StatusWarningContainer
                    HafalanStatus.NEEDS_REVISION -> StatusErrorContainer
                }
                val statusColor = when (record.status) {
                    HafalanStatus.APPROVED -> StatusSuccess
                    HafalanStatus.PENDING -> StatusWarning
                    HafalanStatus.NEEDS_REVISION -> StatusError
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = statusBg
                ) {
                    Text(
                        text = record.status.title,
                        color = statusColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = typeAccent.copy(alpha = 0.2f)
                            ) {
                                Text(
                                    text = record.setoranType,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = typeAccent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = "Juz ${record.juzNumber} • ${record.pageCount} Kaca",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "QS. ${record.surahName} : Ayat ${record.ayatStart} – ${record.ayatEnd}",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            color = EmeraldPrimary
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = GoldAccent.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.6f))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("NILAI AKHIR", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = GoldAccent)
                            Text("${record.weightedScore}/100", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = GoldAccent)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ScoreBadge("Kelancaran (40%)", record.kelancaran.substringBefore(" "), Modifier.weight(1.4f))
                ScoreBadge("Makhraj (30%)", record.makhrajScore, Modifier.weight(1f))
                ScoreBadge("Tajwid (30%)", record.tajwidScore, Modifier.weight(1f))
                ScoreBadge("Tanbih", "${record.mistakeCount}x", Modifier.weight(0.9f))
            }

            if (record.notes.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Catatan Ustaz: \"${record.notes}\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onShareWhatsApp,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("WA Wali", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                }

                if (canApprove) {
                    OutlinedButton(
                        onClick = onContinueSetoran,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1.1f)
                            .height(32.dp)
                    ) {
                        Icon(Icons.Default.AddTask, contentDescription = null, tint = CyberOrangePrimary, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Lanjut Ayat", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = CyberOrangePrimary)
                    }
                }

                if (canApprove && record.status == HafalanStatus.PENDING) {
                    OutlinedButton(
                        onClick = { onApprove(HafalanStatus.NEEDS_REVISION) },
                        modifier = Modifier
                            .weight(0.9f)
                            .height(32.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Ulangi", fontSize = 10.5.sp, color = StatusError, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { onApprove(HafalanStatus.APPROVED) },
                        modifier = Modifier
                            .weight(0.9f)
                            .height(32.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Setujui", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ScoreBadge(label: String, score: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = label, fontSize = 8.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(text = score, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}
