package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.UserRole
import com.example.ui.theme.*
import com.example.util.ActivityTimeRange
import com.example.util.AttendanceTimeWindowHelper
import com.example.util.AttendanceWindowEvaluation
import com.example.util.AttendanceWindowPhase
import com.example.util.AttendanceWindowSettings
import kotlin.math.roundToInt

/**
 * Item jadwal kegiatan harian untuk strip ringkasan tanggal & jam kegiatan hari ini.
 */
data class TodayActivityScheduleItem(
    val id: String,
    val title: String,
    val shortLabel: String,
    val categoryLabel: String,
    val schedule: ActivityTimeRange,
    val targetSubTab: Int,
    val targetSessionIndex: Int,
    val isRecordedByOfficer: Boolean,
    val officerRecordedCount: Int,
    val totalStudents: Int,
    val isSelectedNow: Boolean = false
)

/**
 * Kartu ringkasan jadwal kegiatan hari ini yang menampilkan tanggal, jam WIB aktif,
 * serta seluruh kegiatan harian beserta jam absensi dan status (Otomatis Hadir vs Diabsen Pengurus).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodayActivitiesOverviewCard(
    todayDateFull: String,
    todayDateShort: String,
    currentWibTime: String,
    nowMinutes: Int,
    activities: List<TodayActivityScheduleItem>,
    attendanceWindowSettings: AttendanceWindowSettings,
    userRole: UserRole,
    onSelectActivity: (TodayActivityScheduleItem) -> Unit,
    modifier: Modifier = Modifier,
    sectionSubtitlePrefix: String = "Jadwal Hari Ini"
) {
    val officerDoneCount = activities.count { it.isRecordedByOfficer }
    val autoHadirPendingCount = (activities.size - officerDoneCount).coerceAtLeast(0)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("today_activities_overview_card"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = "Tanggal Absensi Hari Ini",
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = todayDateFull,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "$sectionSubtitlePrefix • $officerDoneCount/${activities.size} Diabsen • $autoHadirPendingCount Auto Hadir",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = EmeraldContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccessTime,
                            contentDescription = "Waktu WIB Saat Ini",
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = currentWibTime,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = EmeraldPrimary,
                            softWrap = false,
                            maxLines = 1
                        )
                    }
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(activities, key = { it.id }) { item ->
                    val eval = AttendanceTimeWindowHelper.evaluate(
                        activityName = item.title,
                        schedule = item.schedule,
                        settings = attendanceWindowSettings,
                        userRole = userRole,
                        nowMinutes = nowMinutes,
                        dayOffsetFromToday = 0
                    )
                    val (phaseLabel, phaseColor, phaseBg) = when (eval.phase) {
                        AttendanceWindowPhase.OPEN_IN_PROGRESS -> Triple("Berlangsung", StatusSuccess, StatusSuccessContainer)
                        AttendanceWindowPhase.OPEN_GRACE_PERIOD -> Triple("Tenggang", StatusWarning, StatusWarningContainer)
                        AttendanceWindowPhase.NOT_STARTED -> Triple("Belum Mulai", DanaBlue, DanaBlueContainer)
                        AttendanceWindowPhase.ADMIN_OVERRIDE -> Triple("Bisa Absen", GenZSecondary, GenZSecondaryContainer)
                        AttendanceWindowPhase.DISABLED -> Triple("Dibuka", StatusSuccess, StatusSuccessContainer)
                        AttendanceWindowPhase.EXPIRED -> Triple("Ditutup", StatusError, StatusErrorContainer)
                    }

                    Surface(
                        shape = RoundedCornerShape(11.dp),
                        color = if (item.isSelectedNow) {
                            EmeraldPrimary.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                        },
                        border = BorderStroke(
                            width = if (item.isSelectedNow) 1.5.dp else 1.dp,
                            color = if (item.isSelectedNow) EmeraldPrimary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .widthIn(min = 166.dp, max = 220.dp)
                            .heightIn(min = 84.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .clickable { onSelectActivity(item) }
                            .testTag("today_activity_card_${item.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = phaseBg
                                ) {
                                    Text(
                                        text = phaseLabel,
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = phaseColor,
                                        softWrap = false,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = if (item.isRecordedByOfficer) StatusSuccessContainer else StatusWarningContainer.copy(alpha = 0.75f)
                                ) {
                                    Text(
                                        text = if (item.isRecordedByOfficer) "Diabsen" else "Auto Hadir",
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (item.isRecordedByOfficer) StatusSuccess else StatusWarning,
                                        softWrap = false,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            Text(
                                text = item.shortLabel,
                                fontSize = 11.sp,
                                fontWeight = if (item.isSelectedNow) FontWeight.ExtraBold else FontWeight.Bold,
                                color = if (item.isSelectedNow) EmeraldPrimary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Text(
                                text = "$todayDateShort • ${item.schedule.formatScheduleLabel()}",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Text(
                                text = "${item.categoryLabel} • Batas ${eval.deadlineLabel}",
                                fontSize = 8.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Banner status jendela waktu pengisian presensi yang tampil pada tab Kegiatan/Jamaah, Absen Malam, dan Madin 4 Sesi.
 * Menampilkan tanggal, waktu kegiatan yang sedang diabsen, jam WIB saat ini, serta status Otomatis Hadir vs Diabsen Pengurus.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AttendanceTimeWindowBanner(
    evaluation: AttendanceWindowEvaluation,
    modifier: Modifier = Modifier,
    activityName: String = "",
    dateLabel: String = "",
    currentTimeLabel: String = "",
    isAutoFilledPendingOfficer: Boolean = false,
    officerRecordedCount: Int = 0,
    totalStudents: Int = 0
) {
    val (containerColor, accentColor, icon) = when (evaluation.phase) {
        AttendanceWindowPhase.OPEN_IN_PROGRESS -> Triple(
            StatusSuccessContainer.copy(alpha = 0.55f),
            StatusSuccess,
            Icons.Default.Schedule
        )
        AttendanceWindowPhase.OPEN_GRACE_PERIOD -> Triple(
            StatusWarningContainer.copy(alpha = 0.65f),
            StatusWarning,
            Icons.Default.Timer
        )
        AttendanceWindowPhase.NOT_STARTED -> Triple(
            DanaBlueContainer.copy(alpha = 0.55f),
            DanaBlue,
            Icons.Default.HourglassTop
        )
        AttendanceWindowPhase.EXPIRED -> Triple(
            StatusErrorContainer.copy(alpha = 0.65f),
            StatusError,
            Icons.Default.LockClock
        )
        AttendanceWindowPhase.ADMIN_OVERRIDE -> Triple(
            GenZSecondaryContainer.copy(alpha = 0.6f),
            GenZSecondary,
            Icons.Default.AdminPanelSettings
        )
        AttendanceWindowPhase.DISABLED -> Triple(
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Default.TimerOff
        )
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("attendance_time_window_banner"),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = evaluation.statusTitle,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = evaluation.statusTitle,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = accentColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = accentColor.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = if (evaluation.canRecord) "DIBUKA" else "TERKUNCI",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = accentColor,
                                softWrap = false,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Text(
                        text = evaluation.statusMessage,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 14.sp
                    )
                }
            }

            // Tanggal & Waktu kegiatan yang akan diabsen
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (activityName.isNotBlank() || dateLabel.isNotBlank()) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = buildString {
                                    if (activityName.isNotBlank()) append(activityName)
                                    if (activityName.isNotBlank() && dateLabel.isNotBlank()) append(" • ")
                                    if (dateLabel.isNotBlank()) append(dateLabel)
                                },
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (currentTimeLabel.isNotBlank()) {
                                Text(
                                    text = "Skng: $currentTimeLabel",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = EmeraldPrimary,
                                    softWrap = false,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Text(
                        text = "Waktu Kegiatan: ${evaluation.activityScheduleLabel} • Batas Absen: ${evaluation.deadlineLabel}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (totalStudents > 0) {
                val allOfficerDone = !isAutoFilledPendingOfficer && officerRecordedCount >= totalStudents
                val partialOfficerDone = !isAutoFilledPendingOfficer && officerRecordedCount in 1 until totalStudents
                val badgeBg = when {
                    allOfficerDone -> StatusSuccessContainer
                    partialOfficerDone -> EmeraldContainer
                    else -> StatusWarningContainer.copy(alpha = 0.85f)
                }
                val badgeFg = when {
                    allOfficerDone -> StatusSuccess
                    partialOfficerDone -> EmeraldPrimary
                    else -> StatusWarning
                }
                val badgeText = when {
                    allOfficerDone -> "Sudah Diabsen Pengurus ($officerRecordedCount/$totalStudents santri)"
                    partialOfficerDone -> "Diabsen Pengurus: $officerRecordedCount/$totalStudents • Sisanya Otomatis Hadir"
                    else -> "Otomatis Terisi Hadir ($totalStudents/$totalStudents) • Menunggu Pengurus Mengabsen"
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (allOfficerDone) Icons.Default.Verified else Icons.Default.AutoAwesome,
                            contentDescription = badgeText,
                            tint = badgeFg,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = badgeText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = badgeFg,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Kartu pengaturan durasi waktu mengabsen kegiatan (maksimal 2 jam / 120 menit setelah kegiatan)
 * yang ditempatkan di layar Pengaturan (SettingsScreen).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AttendanceWindowSettingsCard(
    settings: AttendanceWindowSettings,
    canEdit: Boolean,
    onUpdateSettings: (isEnabled: Boolean, durationMinutes: Int, allowAdminOverride: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = com.example.util.rememberHapticFeedback()
    val clampedDuration = settings.clampedDurationMinutes
    val durationText = AttendanceTimeWindowHelper.formatDurationLabel(clampedDuration)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_attendance_window_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (settings.isEnabled) EmeraldPrimary.copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row + Master Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (settings.isEnabled) EmeraldContainer else MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = "Durasi Waktu Mengabsen Kegiatan",
                        tint = if (settings.isEnabled) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Durasi Waktu Mengabsen",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = if (settings.isEnabled) EmeraldPrimary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (settings.isEnabled) EmeraldPrimary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = if (settings.isEnabled) "Maks $durationText" else "Nonaktif",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (settings.isEnabled) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "Batas waktu isi presensi setelah kegiatan selesai (maksimal 2 jam).",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Switch(
                    checked = settings.isEnabled,
                    enabled = canEdit,
                    onCheckedChange = { checked ->
                        haptic()
                        onUpdateSettings(checked, clampedDuration, settings.allowAdminOverride)
                    },
                    modifier = Modifier.testTag("settings_attendance_window_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = EmeraldPrimary
                    )
                )
            }

            if (settings.isEnabled) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Preset Chips: 30 mnt, 1 jam, 1,5 jam, 2 jam (Maks)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Batas Durasi Setelah Kegiatan Selesai:",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "$durationText (${clampedDuration} mnt)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = EmeraldPrimary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AttendanceTimeWindowHelper.PRESET_DURATIONS_MINUTES.forEach { presetMinutes ->
                            val isSelected = clampedDuration == presetMinutes
                            val label = when (presetMinutes) {
                                30 -> "30 Mnt"
                                60 -> "1 Jam"
                                90 -> "1,5 Jam"
                                120 -> "2 Jam"
                                else -> "$presetMinutes m"
                            }
                            FilterChip(
                                selected = isSelected,
                                enabled = canEdit,
                                onClick = {
                                    haptic()
                                    onUpdateSettings(true, presetMinutes, settings.allowAdminOverride)
                                },
                                label = {
                                    Text(
                                        text = label,
                                        fontSize = 10.sp,
                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = EmeraldContainer,
                                    selectedLabelColor = EmeraldPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("attendance_window_preset_$presetMinutes")
                            )
                        }
                    }

                    // Precision Slider (15 - 120 minutes, step 15 minutes)
                    Slider(
                        value = clampedDuration.toFloat(),
                        onValueChange = { raw ->
                            val snapped = ((raw / 15f).roundToInt() * 15)
                                .coerceIn(
                                    AttendanceTimeWindowHelper.MIN_DURATION_MINUTES,
                                    AttendanceTimeWindowHelper.MAX_DURATION_MINUTES
                                )
                            if (snapped != clampedDuration) {
                                onUpdateSettings(true, snapped, settings.allowAdminOverride)
                            }
                        },
                        enabled = canEdit,
                        valueRange = AttendanceTimeWindowHelper.MIN_DURATION_MINUTES.toFloat()..
                            AttendanceTimeWindowHelper.MAX_DURATION_MINUTES.toFloat(),
                        steps = 6,
                        colors = SliderDefaults.colors(
                            thumbColor = EmeraldPrimary,
                            activeTrackColor = EmeraldPrimary,
                            inactiveTrackColor = EmeraldContainer
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_attendance_window_slider")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("15 Mnt", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("1 Jam", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "2 Jam (Maksimal)",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldPrimary
                        )
                    }
                }

                // Admin Override Option
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Izinkan Admin Edit di Luar Jam",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Super Admin & Admin tetap dapat mengoreksi absen yang sudah lewat batas.",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = settings.allowAdminOverride,
                            enabled = canEdit,
                            onCheckedChange = { allow ->
                                haptic()
                                onUpdateSettings(true, clampedDuration, allow)
                            },
                            modifier = Modifier.testTag("settings_attendance_window_admin_override_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = EmeraldPrimary
                            )
                        )
                    }
                }
            }

            // Scope info note
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = EmeraldPrimary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (canEdit) {
                        "Berlaku pada Jamaah 5 Waktu, Absen Malam, Madin 4 Sesi & Pelajaran Harian."
                    } else {
                        "Hanya Pengurus/Admin yang dapat mengubah batas durasi waktu mengabsen."
                    },
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
