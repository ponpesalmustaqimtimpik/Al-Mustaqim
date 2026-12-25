package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.StudentActivityScore
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import java.util.Locale

enum class ScoreDistributionTier(
    val label: String,
    val rangeDescription: String,
    val color: Color,
    val isTakziran: Boolean
) {
    BELOW_75_TAKZIRAN("Dapat Takziran", "< 75 Poin", Color(0xFFDC2626), true),
    WARNING_75_84("Peringatan / Waspada", "75 - 84.9 Poin", Color(0xFFEA580C), false),
    EXCELLENT_85_100("Tertib & Baik", "85 - 100 Poin", Color(0xFF06B6D4), false)
}

/**
 * Komponen Visualisasi Data Recharts-Style dalam Jetpack Compose Canvas
 * Menampilkan distribusi skor seluruh kegiatan santri dan menyorot jumlah santri < 75 poin (Dapat Takziran).
 */
@Composable
fun ActivityScoreDistributionChartCard(
    activityScores: List<StudentActivityScore>,
    onSelectTierFilter: (ScoreDistributionTier?) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var activeTierFilter by remember { mutableStateOf<ScoreDistributionTier?>(null) }

    val totalSantri = activityScores.size.coerceAtLeast(1)
    val takziranList = remember(activityScores) { activityScores.filter { it.totalScore < 75.0 } }
    val warningList = remember(activityScores) { activityScores.filter { it.totalScore in 75.0..84.9 } }
    val excellentList = remember(activityScores) { activityScores.filter { it.totalScore >= 85.0 } }

    val takziranCount = takziranList.size
    val warningCount = warningList.size
    val excellentCount = excellentList.size

    val takziranPercent = ((takziranCount.toFloat() / totalSantri.toFloat()) * 100f)
    val warningPercent = ((warningCount.toFloat() / totalSantri.toFloat()) * 100f)
    val excellentPercent = ((excellentCount.toFloat() / totalSantri.toFloat()) * 100f)

    val averageScore = remember(activityScores) {
        if (activityScores.isEmpty()) 0.0 else activityScores.map { it.totalScore }.average()
    }

    // Histograms by bracket
    val bracketUnder60 = activityScores.count { it.totalScore < 60.0 }
    val bracket60to74 = activityScores.count { it.totalScore in 60.0..74.9 }
    val bracket75to84 = activityScores.count { it.totalScore in 75.0..84.9 }
    val bracket85to94 = activityScores.count { it.totalScore in 85.0..94.9 }
    val bracket95to100 = activityScores.count { it.totalScore >= 95.0 }

    val maxBracketCount = maxOf(bracketUnder60, bracket60to74, bracket75to84, bracket85to94, bracket95to100, 1)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("score_distribution_chart_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header Baris Visualisasi
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (takziranCount > 0) Color(0xFFFEE2E2) else EmeraldContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (takziranCount > 0) Icons.Default.Gavel else Icons.Default.Analytics,
                            contentDescription = null,
                            tint = if (takziranCount > 0) Color(0xFFDC2626) else EmeraldPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Distribusi Skor Kegiatan Santri",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Visualisasi Ambang Batas Takziran (< 75 Poin)",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (takziranCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFDC2626),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFB91C1C))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "$takziranCount Takziran",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Summary Metrics Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Total Santri", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("$totalSantri Santri", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Box(modifier = Modifier.width(1.dp).height(24.dp).background(MaterialTheme.colorScheme.outlineVariant))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Dapat Takzir (< 75)", fontSize = 10.sp, color = Color(0xFF991B1B), fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "$takziranCount (${String.format(java.util.Locale.US, "%.1f", takziranPercent)}%)",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFFDC2626)
                    )
                }
                Box(modifier = Modifier.width(1.dp).height(24.dp).background(MaterialTheme.colorScheme.outlineVariant))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Rata-rata Skor", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = String.format(java.util.Locale.US, "%.1f", averageScore),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary
                    )
                }
            }

            // Graphic Donut Chart & Stacked Proportional Bar (Canvas)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Proporsi Distribusi Status Kegiatan:",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Multi-Segment Stacked Bar Chart
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                        .clip(RoundedCornerShape(9.dp))
                ) {
                    val width = size.width
                    val height = size.height

                    var currentX = 0f
                    val takziranWidth = (takziranPercent / 100f) * width
                    val warningWidth = (warningPercent / 100f) * width
                    val excellentWidth = (excellentPercent / 100f) * width

                    // Segment 1: Takziran (<75)
                    if (takziranWidth > 0) {
                        drawRect(
                            color = Color(0xFFDC2626),
                            topLeft = Offset(currentX, 0f),
                            size = Size(takziranWidth, height)
                        )
                        currentX += takziranWidth
                    }

                    // Segment 2: Warning (75-84)
                    if (warningWidth > 0) {
                        drawRect(
                            color = Color(0xFFEA580C),
                            topLeft = Offset(currentX, 0f),
                            size = Size(warningWidth, height)
                        )
                        currentX += warningWidth
                    }

                    // Segment 3: Excellent (>=85)
                    if (excellentWidth > 0) {
                        drawRect(
                            color = Color(0xFF06B6D4),
                            topLeft = Offset(currentX, 0f),
                            size = Size(excellentWidth, height)
                        )
                    }
                }
            }

            // Interactive Tier Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScoreDistributionTier.entries.forEach { tier ->
                    val isSelected = activeTierFilter == tier
                    val count = when (tier) {
                        ScoreDistributionTier.BELOW_75_TAKZIRAN -> takziranCount
                        ScoreDistributionTier.WARNING_75_84 -> warningCount
                        ScoreDistributionTier.EXCELLENT_85_100 -> excellentCount
                    }
                    val pct = when (tier) {
                        ScoreDistributionTier.BELOW_75_TAKZIRAN -> takziranPercent
                        ScoreDistributionTier.WARNING_75_84 -> warningPercent
                        ScoreDistributionTier.EXCELLENT_85_100 -> excellentPercent
                    }

                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                activeTierFilter = if (isSelected) null else tier
                                onSelectTierFilter(activeTierFilter)
                            },
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) tier.color.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface
                        ),
                        border = androidx.compose.foundation.BorderStroke(
                            if (isSelected) 2.dp else 1.dp,
                            if (isSelected) tier.color else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(tier.color)
                                )
                                Text(
                                    text = "${String.format(Locale.US, "%.0f", pct)}%",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tier.color
                                )
                            }
                            Text(
                                text = tier.label,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Text(
                                text = "$count Santri (${tier.rangeDescription})",
                                fontSize = 9.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Column Histogram (Skor Rentang Detail)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Histogram Rentang Skor Kegiatan Santri:",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val brackets = listOf(
                    HistogramBracket("< 60", bracketUnder60, Color(0xFFB91C1C), true),
                    HistogramBracket("60-74", bracket60to74, Color(0xFFDC2626), true),
                    HistogramBracket("75-84", bracket75to84, Color(0xFFEA580C), false),
                    HistogramBracket("85-94", bracket85to94, Color(0xFF06B6D4), false),
                    HistogramBracket("95-100", bracket95to100, Color(0xFF0284C7), false)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Bottom
                ) {
                    brackets.forEach { bracket ->
                        val barHeightFraction = (bracket.count.toFloat() / maxBracketCount.toFloat()).coerceIn(0.1f, 1f)

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "${bracket.count}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = bracket.color
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Box(
                                modifier = Modifier
                                    .width(22.dp)
                                    .fillMaxHeight(barHeightFraction * 0.75f)
                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    .background(bracket.color)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = bracket.label,
                                fontSize = 9.sp,
                                color = if (bracket.isTakziran) Color(0xFF991B1B) else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (bracket.isTakziran) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class HistogramBracket(
    val label: String,
    val count: Int,
    val color: Color,
    val isTakziran: Boolean
)
