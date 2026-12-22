package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DisciplineRecord
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.WeeklyAttendanceArchive
import com.example.ui.components.LazyListLoadMoreTrigger
import com.example.ui.components.LazyLoadMoreFooter
import com.example.ui.components.rememberLazyPaginationState
import com.example.ui.theme.CyberOrangePrimary
import com.example.ui.theme.EmeraldPrimary

@Composable
internal fun DisciplineSection(
    disciplineRecords: List<DisciplineRecord>,
    headerContent: (@Composable () -> Unit)? = null
) {
    val groupedRecaps = remember(disciplineRecords) {
        com.example.data.model.DisciplineActivityRecapAggregator
            .aggregateByStudentFromDisciplineRecords(disciplineRecords)
    }
    val totalActiveObligations = remember(groupedRecaps) {
        groupedRecaps.sumOf { it.totalActiveCount }
    }
    val listState = rememberLazyListState()
    val pagination = rememberLazyPaginationState(
        totalCount = groupedRecaps.size,
        initialPageSize = 20,
        pageStep = 20
    )
    val pagedRecaps = remember(groupedRecaps, pagination.visibleCount) {
        if (groupedRecaps.size <= pagination.visibleCount) {
            groupedRecaps
        } else {
            groupedRecaps.subList(0, pagination.visibleCount)
        }
    }
    LazyListLoadMoreTrigger(
        listState = listState,
        hasMore = pagination.hasMore,
        onLoadMore = { pagination.loadMore() }
    )

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .testTag("attendance_discipline_recap_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        if (headerContent != null) {
            item(key = "discipline_header", contentType = "header") {
                headerContent()
            }
        }
        item(key = "discipline_title", contentType = "title") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Rekap Ketidakhadiran & Takziran (${groupedRecaps.size} Santri)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Ringkasan jumlah per kegiatan tidak diikuti • Tanggungan aktif: ${totalActiveObligations}x",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }

        if (groupedRecaps.isEmpty()) {
            item(key = "discipline_empty", contentType = "empty_state") {
                EmptyDisciplineCard(
                    message = "Alhamdulillah! Belum ada santri dengan ketidakhadiran Alfa atau tanggungan takzir."
                )
            }
        } else {
            items(
                items = pagedRecaps,
                key = { "disc_recap_${it.studentId}" },
                contentType = { "discipline_recap_card" }
            ) { recap ->
                DisciplineActivityRecapCard(
                    recap = recap,
                    showStudentHeader = true,
                    canManage = false
                )
            }
        }

        if (pagination.hasMore) {
            item(key = "discipline_load_more", contentType = "load_more") {
                LazyLoadMoreFooter(
                    shownCount = pagedRecaps.size,
                    totalCount = groupedRecaps.size,
                    itemLabel = "santri",
                    onLoadMore = { pagination.loadMore() },
                    testTag = "discipline_load_more_footer"
                )
            }
        }
    }
}

@Composable
fun SundayResetAndArchiveSection(
    currentUser: UserProfile,
    activeDailyCount: Int,
    activeMadinCount: Int,
    activeSchoolCount: Int,
    archives: List<WeeklyAttendanceArchive>,
    onProcessSundayReset: () -> Unit,
    headerContent: (@Composable () -> Unit)? = null
) {
    var showConfirmDialog by remember { mutableStateOf(false) }
    val totalActive = activeDailyCount + activeMadinCount + activeSchoolCount

    val listState = rememberLazyListState()
    val pagination = rememberLazyPaginationState(
        totalCount = archives.size,
        initialPageSize = 15,
        pageStep = 15
    )
    val pagedArchives = remember(archives, pagination.visibleCount) {
        if (archives.size <= pagination.visibleCount) {
            archives
        } else {
            archives.subList(0, pagination.visibleCount)
        }
    }
    LazyListLoadMoreTrigger(
        listState = listState,
        hasMore = pagination.hasMore,
        onLoadMore = { pagination.loadMore() }
    )

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .testTag("sunday_reset_archive_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        if (headerContent != null) {
            item(key = "archive_header", contentType = "header") {
                headerContent()
            }
        }

        item(key = "sunday_reset_banner", contentType = "banner") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = CyberOrangePrimary.copy(alpha = 0.2f),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.RestartAlt,
                                    contentDescription = null,
                                    tint = CyberOrangePrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Evaluasi & Reset Presensi Hari Minggu",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Arsip mingguan, kalkulasi skor & takziran.",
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
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                        ) {
                            Text(
                                text = "Data Aktif Minggu Ini: $totalActive Record",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }

                        if (currentUser.role.canManageAttendance || currentUser.role == UserRole.SUPER_ADMIN) {
                            Button(
                                onClick = { showConfirmDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = CyberOrangePrimary),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("btn_trigger_sunday_reset")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = Color.White
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Jalankan Reset Hari Minggu",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "archive_title", contentType = "title") {
            Text(
                text = "Riwayat Arsip Presensi Mingguan (${archives.size})",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        if (archives.isEmpty()) {
            item(key = "archive_empty", contentType = "empty_state") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(12.dp)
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
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Belum Ada Arsip Presensi Mingguan",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Klik 'Reset Hari Minggu' untuk mengarsipkan data minggu ini.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            maxLines = 2
                        )
                    }
                }
            }
        } else {
            items(
                items = pagedArchives,
                key = { it.id },
                contentType = { "weekly_archive_card" }
            ) { archive ->
                WeeklyArchiveCard(archive = archive)
            }

            if (pagination.hasMore) {
                item(key = "archive_load_more", contentType = "load_more") {
                    LazyLoadMoreFooter(
                        shownCount = pagedArchives.size,
                        totalCount = archives.size,
                        itemLabel = "arsip",
                        onLoadMore = { pagination.loadMore() },
                        testTag = "weekly_archive_load_more_footer"
                    )
                }
            }
        }
    }

    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = CyberOrangePrimary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Arsip Evaluasi Mingguan", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Apakah Anda yakin ingin membuat arsip evaluasi presensi mingguan sekarang?",
                        fontSize = 12.sp
                    )
                    Text(
                        text = "• $totalActive data presensi akan dirangkum & disimpan ke Arsip Firestore.\n" +
                            "• Poin & Takziran akan dihitung otomatis bagi santri yang Alpa.\n" +
                            "• Status & riwayat presensi permanen santri TIDAK dihapus dan tetap tersimpan selamanya.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDialog = false
                        onProcessSundayReset()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberOrangePrimary)
                ) {
                    Text("Ya, Buat Arsip", color = Color.White, fontSize = 12.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text("Batal", fontSize = 12.sp)
                }
            }
        )
    }
}

@Composable
fun WeeklyArchiveCard(archive: WeeklyAttendanceArchive) {
    var expanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = archive.weekPeriodLabel,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Reset Tanggal: ${archive.sundayResetDate} • ${archive.totalRecordsArchived} Data Presensi",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (archive.totalTakziranIssued > 0) Color(0xFFDC2626).copy(alpha = 0.15f) else EmeraldPrimary.copy(alpha = 0.15f)
                ) {
                    Text(
                        text = "${archive.totalTakziranIssued} Takziran",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (archive.totalTakziranIssued > 0) Color(0xFFDC2626) else EmeraldPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (expanded) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f))
                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Ringkasan Evaluasi Santri (${archive.studentSummaries.size} Santri):",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))

                archive.studentSummaries.forEach { s ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${s.studentName} (${s.className})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Hadir: ${s.hadirCount} | Izin: ${s.izinCount} | Sakit: ${s.sakitCount} | Terlambat: ${s.terlambatCount} | Alpa: ${s.alpaCount}",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (s.takziranGenerated) {
                                Text(
                                    text = "⚠️ ${s.takziranDescription}",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFDC2626)
                                )
                            }
                        }

                        Text(
                            text = "Skor: ${s.finalWeeklyScore.toInt()}",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp,
                            color = if (s.finalWeeklyScore >= 75) EmeraldPrimary else Color(0xFFDC2626)
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.1f))
                }
            }
        }
    }
}
