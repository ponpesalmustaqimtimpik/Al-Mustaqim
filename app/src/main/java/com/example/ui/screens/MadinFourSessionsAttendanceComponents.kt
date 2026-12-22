package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.MadinClass
import com.example.data.model.MadinSession
import com.example.ui.theme.*

internal val DEFAULT_MADIN_FOUR_SESSIONS: List<MadinSession> = listOf(
    MadinSession(
        id = "ses_01",
        sessionName = "Waktu 1 (Subuh)",
        timeRange = "04:30 - 05:30 WIB",
        kitabTitle = "Kitab Safinatun Naja / Fiqih Dasar",
        teacherName = "Ust. Ahmad Al-Hafidz, Lc.",
        category = "Fiqih & Ibadah"
    ),
    MadinSession(
        id = "ses_02",
        sessionName = "Waktu 2 (Ashar)",
        timeRange = "16:00 - 17:00 WIB",
        kitabTitle = "Kitab Al-Jurumiyyah / Nahwu Shorof",
        teacherName = "Ust. M. Syukron, S.Pd.",
        category = "Gramatika Nahwu & Shorof"
    ),
    MadinSession(
        id = "ses_03",
        sessionName = "Waktu 3 (Bakda Maghrib Sorogan)",
        timeRange = "18:00 - 19:00 WIB",
        kitabTitle = "Sorogan Al-Qur'an & Tajwid (Setiap Hari)",
        teacherName = "Ust. H. Rahmat Hidayat, S.Kom.",
        category = "Sorogan Al-Qur'an Rutin"
    ),
    MadinSession(
        id = "ses_04",
        sessionName = "Waktu 4 (Isya')",
        timeRange = "20:00 - 21:30 WIB",
        kitabTitle = "Kitab Ta'lim Muta'allim / Aqidatul Awam",
        teacherName = "Dr. K.H. Ahmad Mustaqim, M.Pd.I.",
        category = "Akhlak & Tauhid"
    )
)

@Composable
internal fun MadinAttendanceModeSwitcher(
    selectedMode: Int,
    onSelectMode: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MadinModePillButton(
                title = "Madin 4 Sesi",
                subtitle = "Subuh • Ashar • Maghrib • Isya'",
                icon = Icons.Default.Schedule,
                selected = selectedMode == 0,
                onClick = { onSelectMode(0) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("madin_mode_4_sesi")
            )
            MadinModePillButton(
                title = "Pelajaran Per Kelas",
                subtitle = "4 Kelas & Kitab Harian",
                icon = Icons.Default.School,
                selected = selectedMode == 1,
                onClick = { onSelectMode(1) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("madin_mode_per_kelas")
            )
        }
    }
}

@Composable
private fun MadinModePillButton(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (selected) EmeraldPrimary else Color.Transparent,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Column {
                Text(
                    text = title,
                    fontSize = 11.5.sp,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    fontSize = 9.sp,
                    color = if (selected) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

internal data class MadinSessionDayStats(
    val officerRecordedCount: Int = 0,
    val autoFilledCount: Int = 0,
    val hadirCount: Int = 0
)

@Composable
internal fun MadinFourSessionsSelectorCard(
    sessions: List<MadinSession>,
    selectedSessionIndex: Int,
    onSelectSession: (Int) -> Unit,
    sessionStatsById: Map<String, MadinSessionDayStats>,
    totalStudentsInScope: Int,
    officialClasses: List<MadinClass>,
    selectedClassFilterIndex: Int,
    onSelectClassFilter: (Int) -> Unit,
    canEditSession: Boolean,
    onEditActiveSession: () -> Unit,
    selectedDateLabel: String = "",
    onSendWhatsAppSessionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val activeSession = sessions.getOrNull(selectedSessionIndex) ?: sessions.first()
    val completedSessionsCount = sessions.count { (sessionStatsById[it.id]?.officerRecordedCount ?: 0) > 0 }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("madin_4_sessions_selector_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pilih Sesi Madin Harian (${sessions.size} Sesi)",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = buildString {
                            if (selectedDateLabel.isNotBlank()) {
                                append("$selectedDateLabel • ")
                            }
                            append("$completedSessionsCount/${sessions.size} diabsen pengurus")
                        },
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (completedSessionsCount == sessions.size) StatusSuccessContainer else EmeraldContainer
                ) {
                    Text(
                        text = if (completedSessionsCount == sessions.size) "4/4 Lengkap" else "$completedSessionsCount/${sessions.size} Sesi",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (completedSessionsCount == sessions.size) StatusSuccess else EmeraldPrimary,
                        softWrap = false,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 2-column grid of the 4 Madin sessions
            sessions.chunked(2).forEachIndexed { rowIdx, rowSessions ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowSessions.forEachIndexed { colIdx, session ->
                        val globalIdx = rowIdx * 2 + colIdx
                        val isSelected = globalIdx == selectedSessionIndex
                        val stats = sessionStatsById[session.id] ?: MadinSessionDayStats()
                        MadinSessionOptionTile(
                            index = globalIdx,
                            session = session,
                            isSelected = isSelected,
                            stats = stats,
                            totalStudents = totalStudentsInScope,
                            onClick = { onSelectSession(globalIdx) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (rowSessions.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
                if (rowIdx < sessions.chunked(2).lastIndex) {
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Active session detail pill
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = EmeraldContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = activeSession.kitabTitle,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Pengampu: ${activeSession.teacherName} • ${activeSession.category}",
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.AccessTime,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${activeSession.sessionName} (${activeSession.timeRange})",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (onSendWhatsAppSessionClick != null) {
                            IconButton(
                                onClick = onSendWhatsAppSessionClick,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("madin_session_wa_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Kirim Notifikasi WA Sesi ${activeSession.sessionName}",
                                    tint = Color(0xFF16A34A),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (canEditSession) {
                            IconButton(
                                onClick = onEditActiveSession,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("edit_madin_session_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Edit Kitab & Pengampu Sesi",
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Optional class scope filter (single clean row)
            Text(
                text = "Filter Kelas Santri:",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item(key = "filter_all_classes") {
                    FilterChip(
                        selected = selectedClassFilterIndex == 0,
                        onClick = { onSelectClassFilter(0) },
                        label = {
                            Text(
                                text = "Semua Kelas",
                                fontSize = 10.5.sp,
                                fontWeight = if (selectedClassFilterIndex == 0) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        modifier = Modifier.testTag("madin_session_class_filter_0")
                    )
                }
                itemsIndexed(officialClasses, key = { _, cls -> cls.id }) { idx, cls ->
                    val filterIndex = idx + 1
                    val isSelected = selectedClassFilterIndex == filterIndex
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectClassFilter(filterIndex) },
                        label = {
                            Text(
                                text = cls.name,
                                fontSize = 10.5.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        modifier = Modifier.testTag("madin_session_class_filter_$filterIndex")
                    )
                }
            }
        }
    }
}

@Composable
private fun MadinSessionOptionTile(
    index: Int,
    session: MadinSession,
    isSelected: Boolean,
    stats: MadinSessionDayStats,
    totalStudents: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sessionIcon = when {
        session.id == "ses_01" || session.sessionName.contains("Subuh", ignoreCase = true) -> Icons.Default.WbTwilight
        session.id == "ses_02" || session.sessionName.contains("Ashar", ignoreCase = true) || session.sessionName.contains("asar", ignoreCase = true) -> Icons.Default.WbSunny
        session.id == "ses_03" || session.sessionName.contains("Maghrib", ignoreCase = true) || session.sessionName.contains("Sorogan", ignoreCase = true) -> Icons.Default.AutoStories
        else -> Icons.Default.NightsStay
    }
    val hasOfficerRecorded = stats.officerRecordedCount > 0
    val hasAutoFilledOnly = !hasOfficerRecorded && stats.autoFilledCount > 0

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) EmeraldPrimary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .heightIn(min = 82.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("madin_session_tile_$index")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) EmeraldPrimary else EmeraldContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = sessionIcon,
                        contentDescription = null,
                        tint = if (isSelected) Color.White else EmeraldPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (hasOfficerRecorded) StatusSuccessContainer else StatusWarningContainer.copy(alpha = 0.78f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (hasOfficerRecorded) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = StatusSuccess,
                                modifier = Modifier.size(10.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                        }
                        Text(
                            text = when {
                                hasOfficerRecorded -> "${stats.hadirCount}/$totalStudents"
                                hasAutoFilledOnly -> "Auto Hadir"
                                else -> "Auto Hadir"
                            },
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (hasOfficerRecorded) StatusSuccess else StatusWarning,
                            softWrap = false,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = session.sessionName,
                fontSize = 11.sp,
                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold,
                color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = session.timeRange,
                fontSize = 9.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun EditMadinSessionDialog(
    session: MadinSession,
    onDismiss: () -> Unit,
    onSave: (kitabTitle: String, teacherName: String, category: String) -> Unit
) {
    var kitabTitle by remember(session.id) { mutableStateOf(session.kitabTitle) }
    var teacherName by remember(session.id) { mutableStateOf(session.teacherName) }
    var category by remember(session.id) { mutableStateOf(session.category) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Edit ${session.sessionName}",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Jadwal: ${session.timeRange}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = kitabTitle,
                    onValueChange = { kitabTitle = it },
                    label = { Text("Kitab / Materi") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = teacherName,
                    onValueChange = { teacherName = it },
                    label = { Text("Ustaz / Pengampu") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Kategori Fan Ilmu") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        kitabTitle.trim().ifBlank { session.kitabTitle },
                        teacherName.trim().ifBlank { session.teacherName },
                        category.trim().ifBlank { session.category }
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
