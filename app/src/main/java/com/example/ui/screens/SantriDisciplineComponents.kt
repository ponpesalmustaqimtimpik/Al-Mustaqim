package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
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
import androidx.compose.ui.window.Dialog
import com.example.data.model.ActivityAbsenceCountItem
import com.example.data.model.DisciplineAchievementItem
import com.example.data.model.DisciplineViolationItem
import com.example.data.model.StudentDisciplineActivityRecap
import com.example.data.model.StudentDisciplineSummary
import com.example.data.model.TakziranSanctionStatus
import com.example.data.model.ViolationSeverity
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldDark
import com.example.ui.theme.OnEmeraldContainer
import com.example.ui.theme.OnGoldContainer
import com.example.ui.theme.StatusDeductedGreen
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningContainer
import com.example.ui.theme.TextPrimary

@Composable
fun SantriDisciplineOverviewCard(
    summary: StudentDisciplineSummary,
    onOpenDisciplineTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentPts = summary.currentViolationPoints
    val maxPts = summary.maxAllowedPoints
    val safePoints = (maxPts - currentPts).coerceAtLeast(0)
    val progress = (currentPts.toFloat() / maxPts.toFloat()).coerceIn(0f, 1f)

    val (badgeText, badgeBg, badgeTextColor) = when {
        currentPts >= 100 -> Triple("SP 3 (Peringatan Keras)", StatusErrorContainer, StatusError)
        currentPts >= 60 -> Triple("SP 2 (Panggilan Wali)", StatusErrorContainer, StatusError)
        currentPts >= 30 -> Triple("SP 1 (Peringatan Tertulis)", StatusWarningContainer, StatusWarning)
        currentPts > 0 -> Triple("Pembinaan Ringan", StatusWarningContainer, StatusWarning)
        else -> Triple("Tertib & Bersih (0 Poin)", StatusSuccessContainer, StatusSuccess)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("santri_discipline_overview_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = EmeraldContainer,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.VerifiedUser,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Poin Kedisiplinan Santri",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = TextPrimary
                        )
                        Text(
                            text = "Terhubung Cloud Firestore Real-time",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeBg
                ) {
                    Text(
                        text = badgeText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = badgeTextColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Metrics Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text(
                        text = "Akumulasi Poin Pelanggaran",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "$currentPts",
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (currentPts >= 30) StatusError else TextPrimary
                        )
                        Text(
                            text = " / $maxPts Poin Maksimal",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 3.dp, start = 4.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                ) {
                    Text(
                        text = "$safePoints Poin Tersisa",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (safePoints > 40) EmeraldPrimary else StatusWarning,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = when {
                    progress >= 0.6f -> StatusError
                    progress >= 0.3f -> StatusWarning
                    else -> EmeraldPrimary
                },
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Footer info & Button to detailed tab
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.EmojiEvents,
                        contentDescription = null,
                        tint = GoldAccent,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${summary.totalAchievements} Prestasi & Poin Reward",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                TextButton(
                    onClick = onOpenDisciplineTab,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "Rincian Poin",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun DisciplinePointsDetailHeaderCard(
    summary: StudentDisciplineSummary,
    violationsCount: Int,
    achievementsCount: Int,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentPts = summary.currentViolationPoints
    val maxPts = summary.maxAllowedPoints
    val safePoints = (maxPts - currentPts).coerceAtLeast(0)
    val progress = (currentPts.toFloat() / maxPts.toFloat()).coerceIn(0f, 1f)

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("discipline_detail_header_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = StatusSuccessContainer,
                            modifier = Modifier.size(10.dp)
                        ) {}
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "STATUS KEDISIPLINAN AKTIF",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldPrimary,
                            letterSpacing = 0.5.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Pelacakan Poin Real-time",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = StatusSuccessContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.CloudDone, contentDescription = null, tint = StatusSuccess, modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Firestore Live", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = StatusSuccess)
                        }
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh Poin", tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Main Score Box
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = when {
                    currentPts >= 60 -> StatusErrorContainer.copy(alpha = 0.5f)
                    currentPts >= 30 -> StatusWarningContainer.copy(alpha = 0.5f)
                    else -> EmeraldContainer.copy(alpha = 0.4f)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Akumulasi Poin Pelanggaran Saat Ini",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = "$currentPts",
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.Black,
                                    color = when {
                                        currentPts >= 60 -> StatusError
                                        currentPts >= 30 -> StatusWarning
                                        else -> EmeraldPrimary
                                    }
                                )
                                Text(
                                    text = " / $maxPts Pts",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 5.dp, start = 4.dp)
                                )
                            }
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Sisa Kuota Aman",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "$safePoints Poin",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (safePoints > 40) EmeraldPrimary else StatusWarning
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = when {
                            progress >= 0.6f -> StatusError
                            progress >= 0.3f -> StatusWarning
                            else -> EmeraldPrimary
                        },
                        trackColor = Color.White.copy(alpha = 0.7f)
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Status: ${summary.statusCategory}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                currentPts >= 60 -> StatusError
                                currentPts >= 30 -> StatusWarning
                                else -> EmeraldPrimary
                            }
                        )
                        Text(
                            text = "Batas SP 1: 30 • SP 2: 60 • SP 3: 100",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Stats Triple Tile
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(text = "$violationsCount", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = if (violationsCount > 0) StatusError else TextPrimary)
                        Text(text = "Pelanggaran", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = GoldContainer.copy(alpha = 0.5f),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(text = "$achievementsCount", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = GoldDark)
                        Text(text = "Prestasi Dicapai", fontSize = 10.sp, color = OnGoldContainer)
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = EmeraldContainer.copy(alpha = 0.5f),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(text = "$safePoints", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                        Text(text = "Poin Tersisa", fontSize = 10.sp, color = OnEmeraldContainer)
                    }
                }
            }
        }
    }
}

/**
 * Kartu Rekap Jumlah Ketidakhadiran (Alfa/Ghoib) per Kegiatan untuk layar Pengurus & Wali Santri.
 * Menyembunyikan kegiatan dengan jumlah 0 dan menampilkan sisa tanggungan aktif vs Selesai Pembinaan.
 */
@Composable
fun DisciplineActivityRecapCard(
    recap: StudentDisciplineActivityRecap,
    modifier: Modifier = Modifier,
    showStudentHeader: Boolean = false,
    studentSubtitle: String? = null,
    showActiveOnly: Boolean = false,
    showCompletedOnly: Boolean = false,
    canManage: Boolean = false,
    onMarkActivityCompleted: ((activityLabel: String) -> Unit)? = null,
    onMarkAllCompleted: (() -> Unit)? = null,
    onSendWaGuardian: (() -> Unit)? = null
) {
    val visibleItems: List<ActivityAbsenceCountItem> = when {
        showActiveOnly -> recap.items.filter { it.activeCount > 0 }
        showCompletedOnly -> recap.items.filter { it.completedCount > 0 }
        else -> recap.items.filter { it.totalCount > 0 }
    }

    val hasActive = recap.totalActiveCount > 0
    val borderColor = when {
        showCompletedOnly || (!hasActive && recap.totalCompletedCount > 0) -> StatusDeductedGreen.copy(alpha = 0.45f)
        hasActive -> StatusError.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("discipline_activity_recap_card_${recap.studentId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (hasActive) StatusErrorContainer else StatusDeductedGreen.copy(alpha = 0.16f),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (hasActive) Icons.Default.EventBusy else Icons.Default.VerifiedUser,
                                contentDescription = if (hasActive) "Rekap Ketidakhadiran Takzir" else "Bebas Tanggungan Takzir",
                                tint = if (hasActive) StatusError else StatusDeductedGreen,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (showStudentHeader) recap.studentName else "Rekap Ketidakhadiran per Kegiatan",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (showStudentHeader) Color.White else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = when {
                            !studentSubtitle.isNullOrBlank() -> studentSubtitle
                            showStudentHeader -> listOf(recap.className, recap.roomName)
                                .filter { it.isNotBlank() }
                                .joinToString(" • ")
                                .ifBlank { "Rekap Ketidakhadiran Takzir" }
                            else -> "Otomatis dari presensi Alfa & catatan takzir Cloud"
                        }
                        Text(
                            text = subtitle,
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    if (showCompletedOnly || (!hasActive && recap.totalCompletedCount > 0)) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = StatusDeductedGreen.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "Selesai (${recap.totalCompletedCount}x)",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = StatusDeductedGreen,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    } else if (hasActive) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = StatusErrorContainer
                        ) {
                            Text(
                                text = "Tanggungan ${recap.totalActiveCount}x",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = StatusError,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        if (recap.totalCompletedCount > 0) {
                            Text(
                                text = "${recap.totalCompletedCount}x selesai",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = StatusDeductedGreen
                            )
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = StatusDeductedGreen.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "0 Tanggungan",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = StatusDeductedGreen,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            if (visibleItems.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (showCompletedOnly) {
                            "Belum ada kegiatan takzir dengan status Selesai Pembinaan."
                        } else {
                            "Alhamdulillah, tidak ada kegiatan yang tidak diikuti (Alfa/Ghoib) pada catatan aktif."
                        },
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        visibleItems.forEachIndexed { idx, item ->
                            val displayCount = when {
                                showCompletedOnly -> item.completedCount
                                item.activeCount > 0 -> item.activeCount
                                else -> item.completedCount
                            }
                            val isItemCompletedOnly = showCompletedOnly || item.isFullyCompleted
                            val badgeBg = if (isItemCompletedOnly) {
                                StatusDeductedGreen.copy(alpha = 0.16f)
                            } else {
                                StatusErrorContainer
                            }
                            val badgeTint = if (isItemCompletedOnly) StatusDeductedGreen else StatusError

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("recap_activity_row_${recap.studentId}_${idx}"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = badgeTint,
                                        modifier = Modifier.size(6.dp)
                                    ) {}
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.activityLabel,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (!showCompletedOnly && item.activeCount > 0 && item.completedCount > 0) {
                                            Text(
                                                text = "Selesai pembinaan: ${item.completedCount}x",
                                                fontSize = 9.5.sp,
                                                color = StatusDeductedGreen,
                                                fontWeight = FontWeight.Medium
                                            )
                                        } else if (isItemCompletedOnly && !showCompletedOnly) {
                                            Text(
                                                text = "Selesai Pembinaan",
                                                fontSize = 9.5.sp,
                                                color = StatusDeductedGreen,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = badgeBg
                                    ) {
                                        Text(
                                            text = if (isItemCompletedOnly) "${displayCount}x ✓" else "${displayCount}x",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = badgeTint,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }

                                    if (canManage && !showCompletedOnly && item.pendingViolationIds.isNotEmpty() && onMarkActivityCompleted != null) {
                                        IconButton(
                                            onClick = { onMarkActivityCompleted(item.activityLabel) },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("btn_complete_activity_${recap.studentId}_${idx}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = "Tandai Selesai Pembinaan ${item.activityLabel}",
                                                tint = StatusDeductedGreen,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            if (idx < visibleItems.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                )
                            }
                        }
                    }
                }
            }

            // Action Row (WA Wali & Selesaikan Semua)
            val showMarkAll = canManage && !showCompletedOnly && recap.pendingViolationIds.isNotEmpty() && onMarkAllCompleted != null
            if (onSendWaGuardian != null || showMarkAll) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onSendWaGuardian != null) {
                        OutlinedButton(
                            onClick = onSendWaGuardian,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_send_recap_wa_${recap.studentId}")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Chat,
                                contentDescription = "Kirim Rekap WA Wali",
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Kirim Rekap WA Wali",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (showMarkAll) {
                        Button(
                            onClick = { onMarkAllCompleted?.invoke() },
                            colors = ButtonDefaults.buttonColors(containerColor = StatusDeductedGreen),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_complete_all_recap_${recap.studentId}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Tandai Semua Selesai Pembinaan",
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Selesai Semua",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SantriViolationCard(
    violation: DisciplineViolationItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (severityBg, severityText, severityColor) = when (violation.severity) {
        ViolationSeverity.BERAT -> Triple(StatusErrorContainer, "Pelanggaran Berat", StatusError)
        ViolationSeverity.SEDANG -> Triple(StatusWarningContainer, "Pelanggaran Sedang", StatusWarning)
        ViolationSeverity.RINGAN -> Triple(GoldContainer, "Pelanggaran Ringan", GoldDark)
    }
    val (statusBg, statusColor) = when (violation.sanctionStatus) {
        TakziranSanctionStatus.COMPLETED -> StatusSuccessContainer to StatusSuccess
        TakziranSanctionStatus.IN_PROGRESS -> StatusWarningContainer to StatusWarning
        TakziranSanctionStatus.PENDING -> StatusErrorContainer to StatusError
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("card_violation_${violation.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = severityBg
                    ) {
                        Text(
                            text = severityText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = severityColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = EmeraldContainer
                    ) {
                        Text(
                            text = violation.activityCategory,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = EmeraldPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = StatusErrorContainer
                ) {
                    Text(
                        text = "+${violation.points} Poin",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = StatusError,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = violation.effectiveActivityName,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Lokasi: ${violation.effectiveLocation} • ${violation.effectiveIncidentTime}",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (violation.chronologyNote.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Kronologi: ${violation.chronologyNote}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Takzir / Pembinaan: ${violation.effectiveSanctionDescription}",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = EmeraldPrimary
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        Icons.Default.DateRange,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Pencatat: ${violation.effectiveRecordedBy}",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = statusBg
                ) {
                    Text(
                        text = violation.sanctionStatus.label,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            if (violation.isSanctionCompleted && violation.verifiedBy.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Selesai diverifikasi: ${violation.verifiedBy}${if (violation.completedAt.isNotBlank()) " (${violation.completedAt})" else ""}",
                    fontSize = 10.sp,
                    color = StatusSuccess,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun SantriAchievementCard(
    achievement: DisciplineAchievementItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("card_achievement_${achievement.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = GoldContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.EmojiEvents,
                            contentDescription = null,
                            tint = GoldDark,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = achievement.category,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = OnGoldContainer
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = EmeraldContainer
                ) {
                    Text(
                        text = "+${achievement.rewardPoints} Poin Reward",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = achievement.achievementTitle,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )

            if (achievement.notes.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = achievement.notes,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.DateRange,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = achievement.date,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = "Dianugerahi: ${achievement.awardedBy}",
                    fontSize = 10.sp,
                    color = EmeraldPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun EmptyDisciplineCard(
    message: String,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = CircleShape,
                color = EmeraldContainer,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.VerifiedUser,
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Catatan Kedisiplinan Bersih",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = message,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
internal fun ViolationDetailDialog(
    violation: DisciplineViolationItem,
    onDismiss: () -> Unit
) {
    val statusColor = when (violation.sanctionStatus) {
        TakziranSanctionStatus.COMPLETED -> StatusSuccess
        TakziranSanctionStatus.IN_PROGRESS -> StatusWarning
        TakziranSanctionStatus.PENDING -> StatusError
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth().padding(4.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Detail Catatan Pelanggaran",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = violation.effectiveActivityName,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = StatusError
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(shape = RoundedCornerShape(6.dp), color = StatusErrorContainer) {
                        Text(
                            text = "+${violation.points} Poin Pelanggaran",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = StatusError,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(shape = RoundedCornerShape(6.dp), color = EmeraldContainer) {
                        Text(
                            text = violation.activityCategory,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = EmeraldPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Text(
                            text = violation.severity.label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(text = "Waktu & Lokasi Kejadian:", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text(text = "${violation.effectiveIncidentTime} • ${violation.effectiveLocation}", fontSize = 12.sp, color = TextPrimary)
                        if (violation.chronologyNote.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(text = "Kronologi / Keterangan:", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text(text = violation.chronologyNote, fontSize = 12.sp, color = TextPrimary)
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(text = "Sanksi Takzir Edukatif:", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text(text = violation.effectiveSanctionDescription, fontSize = 12.sp, color = TextPrimary)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(text = "Dicatat Oleh:", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text(text = violation.effectiveRecordedBy, fontSize = 12.sp, color = TextPrimary)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(text = "Status Pembinaan:", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text(text = violation.sanctionStatus.label, fontSize = 12.sp, color = statusColor, fontWeight = FontWeight.Bold)
                        if (violation.isSanctionCompleted && violation.verifiedBy.isNotBlank()) {
                            Text(
                                text = "Diverifikasi oleh ${violation.verifiedBy}${if (violation.completedAt.isNotBlank()) " pada ${violation.completedAt}" else ""}",
                                fontSize = 11.sp,
                                color = StatusSuccess,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("Tutup")
                }
            }
        }
    }
}
