package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.SimpRepository
import com.example.ui.analytics.AttendanceAndPaymentDashboardStats
import com.example.ui.analytics.ClassAttendanceStat
import com.example.ui.analytics.DailyAttendanceChartPoint
import com.example.ui.analytics.PaymentBucketChartPoint
import com.example.ui.analytics.PocketMoneyFlowPoint
import com.example.ui.theme.*
import java.util.Locale
import kotlin.math.max

@Composable
fun AttendanceRechartsBarAndTrendCard(
    stats: AttendanceAndPaymentDashboardStats,
    modifier: Modifier = Modifier
) {
    var selectedMode by remember { mutableIntStateOf(0) } // 0: Tren Harian, 1: Per Kelas
    var selectedDayIndex by remember(stats.dailyAttendanceSeries) {
        mutableIntStateOf(stats.dailyAttendanceSeries.lastIndex.coerceAtLeast(-1))
    }
    var selectedClassIndex by remember(stats.classAttendanceStats) {
        mutableIntStateOf(if (stats.classAttendanceStats.isNotEmpty()) 0 else -1)
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("attendance_recharts_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(listOf(StatusDeductedGreen, GenZCyan))
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                            contentDescription = "Grafik Statistik Presensi",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Statistik Presensi Santri",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            RechartsBadge(label = "Recharts Bar", accentColor = StatusDeductedGreen)
                        }
                        Text(
                            text = "${stats.totalAttendanceRecords} catatan • ${String.format(Locale.US, "%.1f%%", stats.attendanceRatePercent)} hadir",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Status Breakdown Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MiniBreakdownPill("Hadir", stats.hadirCount, StatusDeductedGreen, Modifier.weight(1f))
                MiniBreakdownPill("Telat", stats.terlambatCount, CyberOrangePrimary, Modifier.weight(1f))
                MiniBreakdownPill("Izin/Sakit", stats.izinCount + stats.sakitCount, GoldAccent, Modifier.weight(1f))
                MiniBreakdownPill("Alpa", stats.alpaCount, StatusError, Modifier.weight(1f))
            }

            // Mode Switcher (48dp touch target)
            RechartsSegmentedModeRow(
                options = listOf("Tren Harian & Garis", "Perbandingan Kelas"),
                selectedIndex = selectedMode,
                accentColor = StatusDeductedGreen,
                onSelect = { selectedMode = it },
                tagPrefix = "attendance_chart_mode"
            )

            if (!stats.hasAttendanceData) {
                RechartsEmptyState(
                    icon = Icons.Default.EventBusy,
                    title = "Belum Ada Data Presensi",
                    subtitle = "Data absensi Jamaah, Madin, atau Sekolah pada filter ini masih kosong."
                )
            } else if (selectedMode == 0) {
                RechartsDailyAttendanceComboCanvas(
                    points = stats.dailyAttendanceSeries,
                    selectedIndex = selectedDayIndex,
                    onSelectIndex = { selectedDayIndex = it }
                )

                val activePoint = stats.dailyAttendanceSeries.getOrNull(selectedDayIndex)
                AnimatedVisibility(visible = activePoint != null) {
                    activePoint?.let { point ->
                        AttendanceDayTooltipInspector(point = point)
                    }
                }
            } else {
                RechartsClassAttendanceBarCanvas(
                    classes = stats.classAttendanceStats,
                    selectedIndex = selectedClassIndex,
                    onSelectIndex = { selectedClassIndex = it }
                )

                val activeClass = stats.classAttendanceStats.getOrNull(selectedClassIndex)
                AnimatedVisibility(visible = activeClass != null) {
                    activeClass?.let { cls ->
                        AttendanceClassTooltipInspector(stat = cls)
                    }
                }
            }

            // Legend
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                RechartsLegendDot(label = "Hadir", color = StatusDeductedGreen)
                RechartsLegendDot(label = "Izin/Sakit/Telat", color = GoldAccent)
                RechartsLegendDot(label = "Alpa", color = StatusError)
                if (selectedMode == 0) {
                    RechartsLegendDot(label = "% Tren", color = GenZCyan)
                }
            }
        }
    }
}

@Composable
private fun RechartsDailyAttendanceComboCanvas(
    points: List<DailyAttendanceChartPoint>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit
) {
    if (points.isEmpty()) return

    val maxTotal = remember(points) {
        max(1, points.maxOf { it.totalCount })
    }
    val colWidthDp = 50.dp
    val colSpacingDp = 12.dp
    val scrollState = rememberScrollState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(215.dp)
    ) {
        // Fixed Y-Axis (Count / %)
        Column(
            modifier = Modifier
                .width(36.dp)
                .fillMaxHeight()
                .padding(bottom = 34.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End
        ) {
            val mid = (maxTotal / 2).coerceAtLeast(1)
            listOf("$maxTotal", "$mid", "0").forEachIndexed { idx, label ->
                Text(
                    text = label,
                    fontSize = 9.sp,
                    fontWeight = if (idx == 0) FontWeight.Bold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .horizontalScroll(scrollState)
        ) {
            val totalWidthDp = ((colWidthDp + colSpacingDp) * points.size).coerceAtLeast(240.dp) + 16.dp
            val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

            Canvas(
                modifier = Modifier
                    .width(totalWidthDp)
                    .fillMaxHeight()
                    .testTag("attendance_daily_recharts_canvas")
                    .pointerInput(points) {
                        detectTapGestures { offset ->
                            val stepPx = (colWidthDp + colSpacingDp).toPx()
                            val idx = (offset.x / stepPx).toInt().coerceIn(0, points.lastIndex)
                            onSelectIndex(idx)
                        }
                    }
            ) {
                val chartHeight = size.height - 34.dp.toPx()
                val totalWidth = size.width

                // Cartesian Grid (5 horizontal dashed lines)
                for (i in 0..4) {
                    val y = chartHeight * (i / 4f)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(totalWidth, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    )
                }

                val barW = 24.dp.toPx()
                val stepPx = (colWidthDp + colSpacingDp).toPx()
                val trendCenters = mutableListOf<Offset>()

                points.forEachIndexed { index, pt ->
                    val centerX = index * stepPx + (colWidthDp.toPx() / 2f)
                    val barLeft = centerX - (barW / 2f)
                    val totalH = ((pt.totalCount.toFloat() / maxTotal.toFloat()) * chartHeight).coerceAtLeast(4.dp.toPx())
                    val isSelected = index == selectedIndex

                    if (isSelected) {
                        drawRoundRect(
                            color = StatusDeductedGreen.copy(alpha = 0.16f),
                            topLeft = Offset(barLeft - 5.dp.toPx(), 0f),
                            size = Size(barW + 10.dp.toPx(), chartHeight),
                            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                        )
                    }

                    // Stacked segments: Hadir (bottom), Izin/Sakit/Telat (middle), Alpa (top)
                    val hadirH = if (pt.totalCount > 0) (pt.hadirCount.toFloat() / pt.totalCount) * totalH else 0f
                    val warnCount = pt.izinSakitCount + pt.terlambatCount
                    val warnH = if (pt.totalCount > 0) (warnCount.toFloat() / pt.totalCount) * totalH else 0f
                    val alpaH = (totalH - hadirH - warnH).coerceAtLeast(0f)

                    var currentTop = chartHeight - hadirH
                    if (hadirH > 0f) {
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                listOf(StatusDeductedGreen, StatusDeductedGreen.copy(alpha = 0.78f))
                            ),
                            topLeft = Offset(barLeft, currentTop),
                            size = Size(barW, hadirH),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                    }
                    if (warnH > 0f) {
                        currentTop -= warnH
                        drawRect(
                            color = GoldAccent,
                            topLeft = Offset(barLeft, currentTop),
                            size = Size(barW, warnH)
                        )
                    }
                    if (alpaH > 0f) {
                        currentTop -= alpaH
                        drawRoundRect(
                            color = StatusError,
                            topLeft = Offset(barLeft, currentTop),
                            size = Size(barW, alpaH),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                    }

                    if (isSelected) {
                        drawRoundRect(
                            color = Color.White,
                            topLeft = Offset(barLeft, chartHeight - totalH),
                            size = Size(barW, totalH),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                    }

                    val rateY = chartHeight - ((pt.attendanceRatePercent / 100f).coerceIn(0f, 1f) * chartHeight)
                    trendCenters.add(Offset(centerX, rateY))
                }

                // Overlay Recharts Line Trend (% Attendance Rate)
                if (trendCenters.size >= 2) {
                    val path = Path().apply {
                        moveTo(trendCenters.first().x, trendCenters.first().y)
                        for (i in 1 until trendCenters.size) {
                            lineTo(trendCenters[i].x, trendCenters[i].y)
                        }
                    }
                    drawPath(
                        path = path,
                        color = GenZCyan,
                        style = Stroke(
                            width = 2.2.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }

                trendCenters.forEachIndexed { idx, offset ->
                    val selected = idx == selectedIndex
                    drawCircle(
                        color = Color(0xFF090D16),
                        radius = if (selected) 5.dp.toPx() else 3.5.dp.toPx(),
                        center = offset
                    )
                    drawCircle(
                        color = if (selected) GoldAccent else GenZCyan,
                        radius = if (selected) 3.5.dp.toPx() else 2.2.dp.toPx(),
                        center = offset
                    )
                }
            }

            // X-Axis Labels
            Row(
                modifier = Modifier
                    .width(totalWidthDp)
                    .fillMaxHeight(),
                verticalAlignment = Alignment.Bottom
            ) {
                points.forEachIndexed { idx, pt ->
                    val isSelected = idx == selectedIndex
                    val shortLabel = pt.dateLabel.let { raw ->
                        val parts = raw.split(" ")
                        if (parts.size >= 2) "${parts[0]} ${parts[1].take(3)}" else raw.take(6)
                    }
                    Box(
                        modifier = Modifier
                            .width(colWidthDp)
                            .height(32.dp)
                            .clickable { onSelectIndex(idx) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = shortLabel,
                            fontSize = 9.sp,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                            color = if (isSelected) StatusDeductedGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                    Spacer(modifier = Modifier.width(colSpacingDp))
                }
            }
        }
    }
}

@Composable
private fun RechartsClassAttendanceBarCanvas(
    classes: List<ClassAttendanceStat>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit
) {
    if (classes.isEmpty()) return
    val colWidthDp = 64.dp
    val colSpacingDp = 12.dp
    val scrollState = rememberScrollState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(215.dp)
    ) {
        Column(
            modifier = Modifier
                .width(38.dp)
                .fillMaxHeight()
                .padding(bottom = 34.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End
        ) {
            listOf("100%", "75%", "50%", "25%", "0%").forEach { tick ->
                Text(
                    text = tick,
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .horizontalScroll(scrollState)
        ) {
            val totalWidthDp = ((colWidthDp + colSpacingDp) * classes.size).coerceAtLeast(240.dp) + 16.dp
            val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

            Canvas(
                modifier = Modifier
                    .width(totalWidthDp)
                    .fillMaxHeight()
                    .testTag("attendance_class_recharts_canvas")
                    .pointerInput(classes) {
                        detectTapGestures { offset ->
                            val stepPx = (colWidthDp + colSpacingDp).toPx()
                            val idx = (offset.x / stepPx).toInt().coerceIn(0, classes.lastIndex)
                            onSelectIndex(idx)
                        }
                    }
            ) {
                val chartHeight = size.height - 34.dp.toPx()
                val totalWidth = size.width

                for (i in 0..4) {
                    val y = chartHeight * (i / 4f)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(totalWidth, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    )
                }

                val barW = 30.dp.toPx()
                val stepPx = (colWidthDp + colSpacingDp).toPx()

                classes.forEachIndexed { idx, cls ->
                    val centerX = idx * stepPx + (colWidthDp.toPx() / 2f)
                    val barLeft = centerX - (barW / 2f)
                    val rateRatio = (cls.attendanceRatePercent / 100f).coerceIn(0.05f, 1f)
                    val barH = rateRatio * chartHeight
                    val topY = chartHeight - barH
                    val isSelected = idx == selectedIndex
                    val barColor = when {
                        cls.attendanceRatePercent >= 90f -> StatusDeductedGreen
                        cls.attendanceRatePercent >= 75f -> GoldAccent
                        else -> StatusError
                    }

                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(barColor, barColor.copy(alpha = 0.72f))),
                        topLeft = Offset(barLeft, topY),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                    if (isSelected) {
                        drawRoundRect(
                            color = Color.White,
                            topLeft = Offset(barLeft, topY),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .width(totalWidthDp)
                    .fillMaxHeight(),
                verticalAlignment = Alignment.Bottom
            ) {
                classes.forEachIndexed { idx, cls ->
                    val isSelected = idx == selectedIndex
                    Column(
                        modifier = Modifier
                            .width(colWidthDp)
                            .fillMaxHeight()
                            .clickable { onSelectIndex(idx) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = String.format(Locale.US, "%.0f%%", cls.attendanceRatePercent),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) StatusDeductedGreen else MaterialTheme.colorScheme.onSurface
                        )
                        Box(
                            modifier = Modifier.height(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = cls.className,
                                fontSize = 9.sp,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (isSelected) StatusDeductedGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(colSpacingDp))
                }
            }
        }
    }
}

@Composable
private fun AttendanceDayTooltipInspector(point: DailyAttendanceChartPoint) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("attendance_day_tooltip_card"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, StatusDeductedGreen.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Detail Tanggal: ${point.dateLabel}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = StatusDeductedGreen
                )
                Surface(shape = RoundedCornerShape(8.dp), color = StatusDeductedGreenContainer) {
                    Text(
                        text = String.format(Locale.US, "%.1f%% Hadir", point.attendanceRatePercent),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = StatusDeductedGreen,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                text = "Hadir: ${point.hadirCount} • Telat: ${point.terlambatCount} • Izin/Sakit: ${point.izinSakitCount} • Alpa: ${point.alpaCount} (Total ${point.totalCount})",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AttendanceClassTooltipInspector(stat: ClassAttendanceStat) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("attendance_class_tooltip_card"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, StatusDeductedGreen.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stat.className,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = StatusDeductedGreen
                )
                Text(
                    text = String.format(Locale.US, "%.1f%% Kehadiran", stat.attendanceRatePercent),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (stat.attendanceRatePercent >= 85f) StatusDeductedGreen else GoldAccent
                )
            }
            Text(
                text = "${stat.studentCount} Santri • Hadir: ${stat.hadirCount} • Tidak Hadir/Telat: ${stat.nonHadirCount} • Total ${stat.totalRecords} log",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun PaymentRechartsComboAndDonutCard(
    stats: AttendanceAndPaymentDashboardStats,
    modifier: Modifier = Modifier
) {
    var selectedMode by remember { mutableIntStateOf(0) } // 0: Syahriyah & Tagihan, 1: Arus Uang Saku
    var selectedPeriodIndex by remember(stats.paymentTimelineSeries) {
        mutableIntStateOf(stats.paymentTimelineSeries.lastIndex.coerceAtLeast(-1))
    }
    var selectedPocketIndex by remember(stats.pocketMoneyFlowSeries) {
        mutableIntStateOf(stats.pocketMoneyFlowSeries.lastIndex.coerceAtLeast(-1))
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("payment_recharts_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Brush.linearGradient(listOf(DanaBlue, GenZPurple))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Payments,
                            contentDescription = "Grafik Statistik Pembayaran",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Statistik Pembayaran & Kas",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            RechartsBadge(label = "Recharts Pie/Bar", accentColor = DanaBlue)
                        }
                        Text(
                            text = "${stats.totalInvoicesCount} tagihan • ${String.format(Locale.US, "%.1f%%", stats.collectionRatePercent)} terkumpul",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            RechartsSegmentedModeRow(
                options = listOf("Syahriyah & Tagihan", "Arus Uang Saku"),
                selectedIndex = selectedMode,
                accentColor = DanaBlue,
                onSelect = { selectedMode = it },
                tagPrefix = "payment_chart_mode"
            )

            if (selectedMode == 0) {
                if (stats.totalInvoicesCount == 0) {
                    RechartsEmptyState(
                        icon = Icons.AutoMirrored.Filled.ReceiptLong,
                        title = "Belum Ada Tagihan Pembayaran",
                        subtitle = "Tagihan Syahriah dan bukti bayar dari Firestore akan tampil di sini."
                    )
                } else {
                    PaymentCollectionDonutSection(stats = stats)

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    Text(
                        text = "Perbandingan Terbayar vs Piutang per Periode",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    RechartsPaymentGroupedBarCanvas(
                        series = stats.paymentTimelineSeries,
                        selectedIndex = selectedPeriodIndex,
                        onSelectIndex = { selectedPeriodIndex = it }
                    )

                    val activeBucket = stats.paymentTimelineSeries.getOrNull(selectedPeriodIndex)
                    AnimatedVisibility(visible = activeBucket != null) {
                        activeBucket?.let { bucket ->
                            PaymentPeriodTooltipInspector(bucket = bucket)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        RechartsLegendDot(label = "Terbayar", color = StatusDeductedGreen)
                        RechartsLegendDot(label = "Belum Lunas", color = GoldAccent)
                        RechartsLegendDot(label = "Jatuh Tempo", color = StatusError)
                    }
                }
            } else {
                if (stats.pocketMoneyFlowSeries.isEmpty()) {
                    RechartsEmptyState(
                        icon = Icons.Default.AccountBalanceWallet,
                        title = "Belum Ada Transaksi Uang Saku",
                        subtitle = "Top up dan pengeluaran kantin/harian santri pada filter ini masih kosong."
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            color = DanaBlueContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, DanaBlue.copy(alpha = 0.35f))
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("Total Uang Masuk", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = SimpRepository.formatRupiah(stats.pocketMoneyInTotal),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = DanaBlue
                                )
                            }
                        }
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            color = CyberOrangeContainer.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, CyberOrangePrimary.copy(alpha = 0.35f))
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("Total Uang Keluar", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = SimpRepository.formatRupiah(stats.pocketMoneyOutTotal),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = CyberOrangePrimary
                                )
                            }
                        }
                    }

                    RechartsPocketMoneyBarCanvas(
                        series = stats.pocketMoneyFlowSeries,
                        selectedIndex = selectedPocketIndex,
                        onSelectIndex = { selectedPocketIndex = it }
                    )

                    val activePocket = stats.pocketMoneyFlowSeries.getOrNull(selectedPocketIndex)
                    AnimatedVisibility(visible = activePocket != null) {
                        activePocket?.let { pt ->
                            PocketMoneyTooltipInspector(point = pt)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        RechartsLegendDot(label = "Uang Masuk (Top Up)", color = DanaBlue)
                        RechartsLegendDot(label = "Uang Keluar (Belanja)", color = CyberOrangePrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun PaymentCollectionDonutSection(
    stats: AttendanceAndPaymentDashboardStats
) {
    val total = stats.totalBilledAmount.coerceAtLeast(1L).toFloat()
    val paidSweepTarget = (stats.totalPaidAmount.toFloat() / total).coerceIn(0f, 1f) * 360f
    val overdueAmount = stats.totalOverdueAmount.coerceAtMost(stats.totalUnpaidAmount)
    val normalUnpaid = (stats.totalUnpaidAmount - overdueAmount).coerceAtLeast(0L)
    val normalUnpaidSweepTarget = (normalUnpaid.toFloat() / total).coerceIn(0f, 1f) * 360f
    val overdueSweepTarget = (overdueAmount.toFloat() / total).coerceIn(0f, 1f) * 360f

    val animProgress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "payment_donut_sweep"
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(116.dp)
                .testTag("payment_recharts_donut"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(102.dp)) {
                val stroke = 14.dp.toPx()
                drawArc(
                    color = Color(0xFF1E293B),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Butt)
                )
                var angle = -90f
                if (paidSweepTarget > 0f) {
                    val sweep = paidSweepTarget * animProgress
                    drawArc(
                        color = StatusDeductedGreen,
                        startAngle = angle,
                        sweepAngle = sweep,
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Butt)
                    )
                    angle += sweep
                }
                if (normalUnpaidSweepTarget > 0f) {
                    val sweep = normalUnpaidSweepTarget * animProgress
                    drawArc(
                        color = GoldAccent,
                        startAngle = angle,
                        sweepAngle = sweep,
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Butt)
                    )
                    angle += sweep
                }
                if (overdueSweepTarget > 0f) {
                    val sweep = overdueSweepTarget * animProgress
                    drawArc(
                        color = StatusError,
                        startAngle = angle,
                        sweepAngle = sweep,
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Butt)
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "${stats.collectionRatePercent.toInt()}%",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = StatusDeductedGreen
                )
                Text(
                    text = "Terkumpul",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PaymentDonutRow(
                label = "Terbayar (${stats.paidInvoicesCount} Lunas)",
                amount = SimpRepository.formatRupiah(stats.totalPaidAmount),
                color = StatusDeductedGreen
            )
            PaymentDonutRow(
                label = "Belum Lunas (${stats.unpaidInvoicesCount} Tagihan)",
                amount = SimpRepository.formatRupiah(stats.totalUnpaidAmount),
                color = GoldAccent
            )
            PaymentDonutRow(
                label = "Jatuh Tempo (${stats.overdueInvoicesCount} Kritis)",
                amount = SimpRepository.formatRupiah(overdueAmount),
                color = StatusError
            )
            Text(
                text = "Bukti bayar: ${stats.pendingProofsCount} pending • ${stats.verifiedProofsCount} diterima",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PaymentDonutRow(label: String, amount: String, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = amount,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

@Composable
private fun RechartsPaymentGroupedBarCanvas(
    series: List<PaymentBucketChartPoint>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit
) {
    if (series.isEmpty()) return
    val maxAmount = remember(series) {
        max(1L, series.maxOf { max(it.paidAmount, it.unpaidAmount) })
    }
    val colWidthDp = 64.dp
    val colSpacingDp = 12.dp
    val scrollState = rememberScrollState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(205.dp)
    ) {
        Column(
            modifier = Modifier
                .width(42.dp)
                .fillMaxHeight()
                .padding(bottom = 34.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End
        ) {
            listOf(
                formatCompactRupiah(maxAmount),
                formatCompactRupiah(maxAmount / 2L),
                "Rp0"
            ).forEach { tick ->
                Text(
                    text = tick,
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .horizontalScroll(scrollState)
        ) {
            val totalWidthDp = ((colWidthDp + colSpacingDp) * series.size).coerceAtLeast(220.dp) + 16.dp
            val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

            Canvas(
                modifier = Modifier
                    .width(totalWidthDp)
                    .fillMaxHeight()
                    .testTag("payment_grouped_recharts_canvas")
                    .pointerInput(series) {
                        detectTapGestures { offset ->
                            val stepPx = (colWidthDp + colSpacingDp).toPx()
                            val idx = (offset.x / stepPx).toInt().coerceIn(0, series.lastIndex)
                            onSelectIndex(idx)
                        }
                    }
            ) {
                val chartHeight = size.height - 34.dp.toPx()
                val totalWidth = size.width

                for (i in 0..4) {
                    val y = chartHeight * (i / 4f)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(totalWidth, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    )
                }

                val singleBarW = 16.dp.toPx()
                val innerGap = 4.dp.toPx()
                val stepPx = (colWidthDp + colSpacingDp).toPx()

                series.forEachIndexed { idx, bucket ->
                    val centerX = idx * stepPx + (colWidthDp.toPx() / 2f)
                    val leftPaid = centerX - singleBarW - (innerGap / 2f)
                    val leftUnpaid = centerX + (innerGap / 2f)
                    val isSelected = idx == selectedIndex

                    if (isSelected) {
                        drawRoundRect(
                            color = DanaBlue.copy(alpha = 0.14f),
                            topLeft = Offset(leftPaid - 4.dp.toPx(), 0f),
                            size = Size((singleBarW * 2f) + innerGap + 8.dp.toPx(), chartHeight),
                            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                        )
                    }

                    val paidH = if (bucket.paidAmount > 0L) {
                        ((bucket.paidAmount.toFloat() / maxAmount.toFloat()) * chartHeight).coerceAtLeast(4.dp.toPx())
                    } else 0f
                    if (paidH > 0f) {
                        drawRoundRect(
                            color = StatusDeductedGreen,
                            topLeft = Offset(leftPaid, chartHeight - paidH),
                            size = Size(singleBarW, paidH),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                    }

                    val unpaidH = if (bucket.unpaidAmount > 0L) {
                        ((bucket.unpaidAmount.toFloat() / maxAmount.toFloat()) * chartHeight).coerceAtLeast(4.dp.toPx())
                    } else 0f
                    if (unpaidH > 0f) {
                        val unpaidColor = if (bucket.overdueAmount > 0L) StatusError else GoldAccent
                        drawRoundRect(
                            color = unpaidColor,
                            topLeft = Offset(leftUnpaid, chartHeight - unpaidH),
                            size = Size(singleBarW, unpaidH),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .width(totalWidthDp)
                    .fillMaxHeight(),
                verticalAlignment = Alignment.Bottom
            ) {
                series.forEachIndexed { idx, bucket ->
                    val isSelected = idx == selectedIndex
                    Box(
                        modifier = Modifier
                            .width(colWidthDp)
                            .height(32.dp)
                            .clickable { onSelectIndex(idx) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = bucket.periodLabel,
                            fontSize = 9.sp,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                            color = if (isSelected) DanaBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                    Spacer(modifier = Modifier.width(colSpacingDp))
                }
            }
        }
    }
}

@Composable
private fun RechartsPocketMoneyBarCanvas(
    series: List<PocketMoneyFlowPoint>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit
) {
    if (series.isEmpty()) return
    val maxAmount = remember(series) {
        max(1L, series.maxOf { max(it.inAmount, it.outAmount) })
    }
    val colWidthDp = 56.dp
    val colSpacingDp = 12.dp
    val scrollState = rememberScrollState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp)
    ) {
        Column(
            modifier = Modifier
                .width(42.dp)
                .fillMaxHeight()
                .padding(bottom = 34.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End
        ) {
            listOf(
                formatCompactRupiah(maxAmount),
                formatCompactRupiah(maxAmount / 2L),
                "Rp0"
            ).forEach { tick ->
                Text(text = tick, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .horizontalScroll(scrollState)
        ) {
            val totalWidthDp = ((colWidthDp + colSpacingDp) * series.size).coerceAtLeast(220.dp) + 16.dp
            val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

            Canvas(
                modifier = Modifier
                    .width(totalWidthDp)
                    .fillMaxHeight()
                    .testTag("pocket_money_recharts_canvas")
                    .pointerInput(series) {
                        detectTapGestures { offset ->
                            val stepPx = (colWidthDp + colSpacingDp).toPx()
                            val idx = (offset.x / stepPx).toInt().coerceIn(0, series.lastIndex)
                            onSelectIndex(idx)
                        }
                    }
            ) {
                val chartHeight = size.height - 34.dp.toPx()
                val totalWidth = size.width

                for (i in 0..4) {
                    val y = chartHeight * (i / 4f)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(totalWidth, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    )
                }

                val singleBarW = 14.dp.toPx()
                val innerGap = 4.dp.toPx()
                val stepPx = (colWidthDp + colSpacingDp).toPx()

                series.forEachIndexed { idx, pt ->
                    val centerX = idx * stepPx + (colWidthDp.toPx() / 2f)
                    val leftIn = centerX - singleBarW - (innerGap / 2f)
                    val leftOut = centerX + (innerGap / 2f)

                    if (idx == selectedIndex) {
                        drawRoundRect(
                            color = DanaBlue.copy(alpha = 0.14f),
                            topLeft = Offset(leftIn - 4.dp.toPx(), 0f),
                            size = Size((singleBarW * 2f) + innerGap + 8.dp.toPx(), chartHeight),
                            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                        )
                    }

                    val inH = if (pt.inAmount > 0L) {
                        ((pt.inAmount.toFloat() / maxAmount.toFloat()) * chartHeight).coerceAtLeast(4.dp.toPx())
                    } else 0f
                    if (inH > 0f) {
                        drawRoundRect(
                            color = DanaBlue,
                            topLeft = Offset(leftIn, chartHeight - inH),
                            size = Size(singleBarW, inH),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                    }

                    val outH = if (pt.outAmount > 0L) {
                        ((pt.outAmount.toFloat() / maxAmount.toFloat()) * chartHeight).coerceAtLeast(4.dp.toPx())
                    } else 0f
                    if (outH > 0f) {
                        drawRoundRect(
                            color = CyberOrangePrimary,
                            topLeft = Offset(leftOut, chartHeight - outH),
                            size = Size(singleBarW, outH),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .width(totalWidthDp)
                    .fillMaxHeight(),
                verticalAlignment = Alignment.Bottom
            ) {
                series.forEachIndexed { idx, pt ->
                    val isSelected = idx == selectedIndex
                    val shortLabel = pt.dateLabel.let { raw ->
                        val parts = raw.split(" ")
                        if (parts.size >= 2) "${parts[0]} ${parts[1].take(3)}" else raw.take(6)
                    }
                    Box(
                        modifier = Modifier
                            .width(colWidthDp)
                            .height(32.dp)
                            .clickable { onSelectIndex(idx) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = shortLabel,
                            fontSize = 9.sp,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                            color = if (isSelected) DanaBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                    Spacer(modifier = Modifier.width(colSpacingDp))
                }
            }
        }
    }
}

@Composable
private fun PaymentPeriodTooltipInspector(bucket: PaymentBucketChartPoint) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("payment_period_tooltip_card"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, DanaBlue.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Periode: ${bucket.periodLabel} (${bucket.invoiceCount} Tagihan)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = DanaBlue
                )
                Text(
                    text = String.format(Locale.US, "%.1f%% Lunas", bucket.collectionRatePercent),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = StatusDeductedGreen
                )
            }
            Text(
                text = "Terbayar: ${SimpRepository.formatRupiah(bucket.paidAmount)} • Piutang: ${SimpRepository.formatRupiah(bucket.unpaidAmount)}" +
                    if (bucket.overdueAmount > 0L) " • Jatuh Tempo: ${SimpRepository.formatRupiah(bucket.overdueAmount)}" else "",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PocketMoneyTooltipInspector(point: PocketMoneyFlowPoint) {
    val net = point.inAmount - point.outAmount
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pocket_money_tooltip_card"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, DanaBlue.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Arus Kas Tanggal: ${point.dateLabel}",
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = DanaBlue
            )
            Text(
                text = "Masuk: ${SimpRepository.formatRupiah(point.inAmount)} • Keluar: ${SimpRepository.formatRupiah(point.outAmount)} • Selisih: ${SimpRepository.formatRupiah(net)}",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RechartsBadge(label: String, accentColor: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = accentColor.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f))
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = accentColor,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun MiniBreakdownPill(
    label: String,
    count: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = color.copy(alpha = 0.13f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "$count",
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                color = color
            )
            Text(
                text = label,
                fontSize = 9.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RechartsSegmentedModeRow(
    options: List<String>,
    selectedIndex: Int,
    accentColor: Color,
    onSelect: (Int) -> Unit,
    tagPrefix: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .clickable { onSelect(idx) }
                    .testTag("${tagPrefix}_$idx"),
                color = if (selected) accentColor else Color.Transparent,
                shape = RoundedCornerShape(9.dp)
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun RechartsLegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun RechartsEmptyState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(30.dp)
            )
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

private fun formatCompactRupiah(amount: Long): String {
    return when {
        amount >= 1_000_000L -> String.format(Locale.US, "%.1fjt", amount / 1_000_000.0)
        amount >= 1_000L -> "${amount / 1_000L}rb"
        else -> "Rp$amount"
    }
}
