package com.example.ui.components

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingFlat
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.UserProfile
import com.example.data.repository.SimpRepository
import com.example.service.*
import com.example.ui.theme.*
import java.util.Locale

private enum class UnifiedAiTab(val label: String) {
    COMMAND_QA("Analisis & Tanya AI"),
    PREDICTIVE_FORECAST("Prediksi Tren")
}

/**
 * Modul Ringkasan AI Terpadu (Menggabungkan AiInsightsCard, AiCommandCenterCard, dan AiPredictiveInsightCard).
 * Menyediakan satu kartu ringkas dengan 2 tab: Analisis/Tanya AI Real-Time dan Prediksi Tren Kehadiran & Belanja.
 */
@Composable
fun UnifiedAiSummaryCard(
    currentUser: UserProfile,
    snapshot: PesantrenAiSnapshot,
    geminiUiState: GeminiAiUiState,
    activeAnalysisType: AiDashboardAnalysisType,
    onRunAnalysis: (AiDashboardAnalysisType, String) -> Unit,
    onClearAiState: () -> Unit,
    historicalSummary: HistoricalAttendanceAndFinanceSummary? = null,
    predictiveState: PredictiveInsightUiState = PredictiveInsightUiState.Idle,
    activePredictiveFocus: PredictiveInsightFocus = PredictiveInsightFocus.COMBINED,
    onSelectPredictiveFocus: (PredictiveInsightFocus) -> Unit = {},
    onGeneratePredictiveInsight: (PredictiveInsightFocus) -> Unit = {},
    onClearPredictiveInsight: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var selectedTab by remember { mutableStateOf(UnifiedAiTab.COMMAND_QA) }
    var customQuestion by remember { mutableStateOf("") }

    val collectionRatePercent = remember(snapshot.totalPaidAmount, snapshot.totalUnpaidAmount) {
        val total = snapshot.totalPaidAmount + snapshot.totalUnpaidAmount
        if (total > 0L) ((snapshot.totalPaidAmount.toDouble() / total) * 100.0).toInt() else 100
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("unified_ai_summary_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Hero Header Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                EmeraldPrimaryVariant,
                                EmeraldPrimary,
                                Color(0xFF0F3D3E)
                            )
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = "NISWA AI Terpadu",
                                tint = GoldAccent,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "NISWA AI Assistant",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Ringkasan & Prediksi ${currentUser.role.title} • Gemini AI",
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = GoldAccent
                    ) {
                        Text(
                            text = if (selectedTab == UnifiedAiTab.COMMAND_QA) "LIVE AI" else "FORECAST",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFF3F2305),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Tab Switcher (Only if predictive summary is wired, otherwise concise mode)
            if (historicalSummary != null) {
                TabRow(
                    selectedTabIndex = selectedTab.ordinal,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    contentColor = EmeraldPrimary
                ) {
                    UnifiedAiTab.entries.forEach { tab ->
                        Tab(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .testTag("unified_ai_tab_${tab.name.lowercase()}"),
                            text = {
                                Text(
                                    text = tab.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (selectedTab == tab) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (selectedTab == UnifiedAiTab.COMMAND_QA || historicalSummary == null) {
                    // Live Telemetry Strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        UnifiedAiMetricPill(
                            label = "Santri",
                            value = "${snapshot.totalStudents}",
                            accent = EmeraldPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        UnifiedAiMetricPill(
                            label = "Kolektibilitas",
                            value = "$collectionRatePercent%",
                            accent = if (collectionRatePercent >= 75) EmeraldPrimary else CyberOrangePrimary,
                            modifier = Modifier.weight(1f)
                        )
                        UnifiedAiMetricPill(
                            label = "Setoran",
                            value = "${snapshot.totalHafalanRecords}",
                            accent = DanaBlue,
                            modifier = Modifier.weight(1f)
                        )
                        UnifiedAiMetricPill(
                            label = "Bus GPS",
                            value = "${snapshot.liveMudikFleetsCount} Live",
                            accent = if (snapshot.liveMudikFleetsCount > 0) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Quick Analysis Mode Chips
                    val analysisModes = remember {
                        listOf(
                            Triple(AiDashboardAnalysisType.EXECUTIVE_BRIEFING, "Briefing", Icons.Default.Insights),
                            Triple(AiDashboardAnalysisType.FINANCE_ANOMALY, "Audit Keuangan", Icons.Default.AccountBalanceWallet),
                            Triple(AiDashboardAnalysisType.TAHFIDZ_FORECAST, "Prediksi Tahfidz", Icons.AutoMirrored.Filled.MenuBook),
                            Triple(AiDashboardAnalysisType.ATTENDANCE_COUNSELING, "Anomali Presensi", Icons.AutoMirrored.Filled.FactCheck)
                        )
                    }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(analysisModes, key = { it.first.name }) { (type, shortTitle, icon) ->
                            val isSelected = activeAnalysisType == type && geminiUiState !is GeminiAiUiState.Idle
                            FilterChip(
                                selected = isSelected,
                                onClick = { onRunAnalysis(type, "") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = shortTitle,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = shortTitle,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                modifier = Modifier.testTag("ai_mode_${type.name.lowercase()}")
                            )
                        }
                    }

                    // Ask AI Bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = customQuestion,
                            onValueChange = { customQuestion = it },
                            placeholder = {
                                Text(
                                    text = "Tanya AI tentang tunggakan, tahfidz, atau jadwal...",
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ai_custom_question_input"),
                            shape = RoundedCornerShape(12.dp)
                        )
                        FilledIconButton(
                            onClick = {
                                if (customQuestion.isNotBlank()) {
                                    onRunAnalysis(AiDashboardAnalysisType.CUSTOM_QA, customQuestion)
                                } else {
                                    onRunAnalysis(AiDashboardAnalysisType.EXECUTIVE_BRIEFING, "")
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("ai_send_question_button"),
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = EmeraldPrimary)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Kirim ke AI",
                                tint = Color.White
                            )
                        }
                    }

                    // Response Area
                    when (geminiUiState) {
                        is GeminiAiUiState.Idle -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = EmeraldContainer.copy(alpha = 0.35f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onRunAnalysis(AiDashboardAnalysisType.EXECUTIVE_BRIEFING, "") }
                                    .testTag("ai_quick_briefing_button")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Ringkasan AI Siap",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = EmeraldPrimary
                                        )
                                        Text(
                                            text = "Ketuk untuk briefing harian otomatis.",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.Bolt,
                                        contentDescription = "Jalankan Briefing AI",
                                        tint = EmeraldPrimary
                                    )
                                }
                            }
                        }

                        is GeminiAiUiState.Loading -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.5.dp,
                                        color = EmeraldPrimary
                                    )
                                    Column {
                                        Text(
                                            text = "Menyusun ${activeAnalysisType.title}...",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Mengolah ${snapshot.totalStudents} santri, ${SimpRepository.formatRupiah(snapshot.totalUnpaidAmount)} piutang & ${snapshot.totalHafalanRecords} setoran",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        is GeminiAiUiState.Streaming -> {
                            UnifiedAiOutputContainer(
                                title = "${activeAnalysisType.title} (Streaming...)",
                                text = geminiUiState.partialText,
                                isStreaming = true,
                                onCopy = {
                                    clipboard.setText(AnnotatedString(geminiUiState.partialText))
                                    Toast.makeText(context, "Hasil AI disalin ke Clipboard!", Toast.LENGTH_SHORT).show()
                                },
                                onShareWa = { shareAiTextIntent(context, geminiUiState.partialText) },
                                onClear = onClearAiState
                            )
                        }

                        is GeminiAiUiState.Success -> {
                            UnifiedAiOutputContainer(
                                title = activeAnalysisType.title,
                                text = geminiUiState.responseText,
                                isStreaming = false,
                                onCopy = {
                                    clipboard.setText(AnnotatedString(geminiUiState.responseText))
                                    Toast.makeText(context, "Hasil AI disalin ke Clipboard!", Toast.LENGTH_SHORT).show()
                                },
                                onShareWa = { shareAiTextIntent(context, geminiUiState.responseText) },
                                onClear = onClearAiState
                            )
                        }

                        is GeminiAiUiState.Error -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = StatusErrorContainer,
                                border = BorderStroke(1.dp, StatusError.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.ErrorOutline,
                                            contentDescription = "Error AI",
                                            tint = StatusError,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Gagal Menjalankan Analisis AI",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = StatusError
                                        )
                                    }
                                    Text(
                                        text = geminiUiState.errorMessage,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { onRunAnalysis(activeAnalysisType, customQuestion) },
                                            colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text("Coba Lagi", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                        TextButton(
                                            onClick = onClearAiState,
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text("Tutup", fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Tab 2: Prediksi Tren Kehadiran & Belanja
                    PredictiveForecastTabContent(
                        historicalSummary = historicalSummary,
                        predictiveState = predictiveState,
                        activeFocus = activePredictiveFocus,
                        onSelectFocus = onSelectPredictiveFocus,
                        onGeneratePredictiveInsight = onGeneratePredictiveInsight,
                        onClearPredictiveInsight = onClearPredictiveInsight,
                        onCopy = { formatted ->
                            clipboard.setText(AnnotatedString(formatted))
                            Toast.makeText(context, "Prediksi AI Insight disalin ke clipboard.", Toast.LENGTH_SHORT).show()
                        },
                        onShare = { formatted -> shareAiTextIntent(context, formatted) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PredictiveForecastTabContent(
    historicalSummary: HistoricalAttendanceAndFinanceSummary,
    predictiveState: PredictiveInsightUiState,
    activeFocus: PredictiveInsightFocus,
    onSelectFocus: (PredictiveInsightFocus) -> Unit,
    onGeneratePredictiveInsight: (PredictiveInsightFocus) -> Unit,
    onClearPredictiveInsight: () -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(PredictiveInsightFocus.entries, key = { it.name }) { focus ->
                val isSelected = activeFocus == focus
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectFocus(focus) },
                    label = {
                        Text(
                            text = focus.label,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = when (focus) {
                                PredictiveInsightFocus.COMBINED -> Icons.Default.AutoAwesome
                                PredictiveInsightFocus.ATTENDANCE_TREND -> Icons.Default.EventAvailable
                                PredictiveInsightFocus.SPENDING_FORECAST -> Icons.Default.ShoppingBag
                            },
                            contentDescription = focus.label,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    modifier = Modifier.testTag("ai_insight_focus_${focus.name.lowercase()}")
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HistoricalAttendanceMiniPanel(summary = historicalSummary, modifier = Modifier.weight(1f))
            HistoricalSpendingMiniPanel(summary = historicalSummary, modifier = Modifier.weight(1f))
        }

        Button(
            onClick = { onGeneratePredictiveInsight(activeFocus) },
            enabled = predictiveState !is PredictiveInsightUiState.Loading,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = Color.White),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("ai_insight_generate_button")
        ) {
            Icon(
                imageVector = if (predictiveState is PredictiveInsightUiState.Success) Icons.Default.Refresh else Icons.Default.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = when (predictiveState) {
                    is PredictiveInsightUiState.Loading -> "Menganalisis Histori Data..."
                    is PredictiveInsightUiState.Success -> "Perbarui Prediksi ${activeFocus.label}"
                    else -> "Analisis Prediksi AI (${activeFocus.label})"
                },
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        }

        AnimatedVisibility(visible = predictiveState !is PredictiveInsightUiState.Idle) {
            when (predictiveState) {
                is PredictiveInsightUiState.Idle -> {}
                is PredictiveInsightUiState.Loading -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth().testTag("ai_insight_loading_box")
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = GoldAccent)
                                Text(
                                    text = "Memproyeksikan tren kehadiran & belanja santri...",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                                color = GoldAccent
                            )
                        }
                    }
                }

                is PredictiveInsightUiState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = StatusErrorContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, StatusError.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth().testTag("ai_insight_error_box")
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(text = "Analisis AI Insight Gagal", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = StatusError)
                            Text(text = predictiveState.message, fontSize = 11.sp, lineHeight = 16.sp)
                            OutlinedButton(
                                onClick = { onGeneratePredictiveInsight(activeFocus) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("ai_insight_retry_button")
                            ) {
                                Text("Coba Lagi", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                is PredictiveInsightUiState.Success -> {
                    PredictiveResultSection(
                        insight = predictiveState.insight,
                        activeFocus = activeFocus,
                        onCopy = onCopy,
                        onShare = onShare,
                        onClear = onClearPredictiveInsight
                    )
                }
            }
        }
    }
}

@Composable
private fun UnifiedAiMetricPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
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
private fun UnifiedAiOutputContainer(
    title: String,
    text: String,
    isStreaming: Boolean,
    onCopy: () -> Unit,
    onShareWa: () -> Unit,
    onClear: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = title,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isStreaming) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = EmeraldPrimary)
                } else {
                    IconButton(onClick = onClear, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup Hasil AI", modifier = Modifier.size(16.dp))
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Text(text = text, fontSize = 12.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurface)

            AnimatedVisibility(visible = !isStreaming) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    OutlinedButton(
                        onClick = onCopy,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 36.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Salin", fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onShareWa,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 36.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Bagikan", fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoricalAttendanceMiniPanel(
    summary: HistoricalAttendanceAndFinanceSummary,
    modifier: Modifier = Modifier
) {
    val lineColor = EmeraldPrimary
    val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Histori Presensi", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = if (summary.totalAttendanceRecords > 0) "${String.format(Locale.US, "%.1f", summary.overallAttendanceRatePercent)}%" else "0%",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (summary.overallAttendanceRatePercent >= 85.0 || summary.totalAttendanceRecords == 0) EmeraldPrimary else CyberOrangePrimary
                )
            }
            Canvas(modifier = Modifier.fillMaxWidth().height(30.dp)) {
                val points = summary.dailyTrendPoints
                if (points.isEmpty()) {
                    drawLine(trackColor, Offset(0f, size.height * 0.65f), Offset(size.width, size.height * 0.65f), 3f, StrokeCap.Round)
                    return@Canvas
                }
                val count = points.size
                val stepX = if (count > 1) size.width / (count - 1).toFloat() else size.width
                val path = Path()
                points.forEachIndexed { idx, pt ->
                    val x = if (count == 1) size.width / 2f else idx * stepX
                    val y = (size.height * 0.15f) + (1f - (pt.attendanceRatePercent.toFloat().coerceIn(0f, 100f) / 100f)) * (size.height * 0.7f)
                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                if (count > 1) drawPath(path = path, color = lineColor, style = Stroke(width = 4f, cap = StrokeCap.Round))
            }
            Text(
                text = if (summary.totalAttendanceRecords > 0) "${summary.totalAttendanceRecords} catatan • ${summary.alphaCount} Alpa" else "Belum ada presensi",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HistoricalSpendingMiniPanel(
    summary: HistoricalAttendanceAndFinanceSummary,
    modifier: Modifier = Modifier
) {
    val palette = remember { listOf(GoldAccent, CyberOrangePrimary, DanaBlue, EmeraldPrimary, GenZPurple) }
    val emptyTrack = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Histori Belanja", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = SimpRepository.formatRupiah(summary.totalSpendingOut),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = GoldAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(modifier = Modifier.fillMaxWidth().height(30.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxWidth().height(10.dp)) {
                    val cats = summary.spendingByCategory
                    if (cats.isEmpty()) {
                        drawRoundRect(emptyTrack, Offset.Zero, size, CornerRadius(12f, 12f))
                        return@Canvas
                    }
                    val total = cats.sumOf { it.totalAmount }.coerceAtLeast(1L).toFloat()
                    var startX = 0f
                    cats.take(5).forEachIndexed { idx, cat ->
                        val width = (cat.totalAmount.toFloat() / total) * size.width
                        if (width > 1f) {
                            drawRect(palette[idx % palette.size], Offset(startX, 0f), Size(width, size.height))
                            startX += width
                        }
                    }
                }
            }
            val topCat = summary.spendingByCategory.firstOrNull()?.categoryLabel ?: "Belum ada belanja"
            Text(
                text = if (summary.spendingTransactionCount > 0) "${summary.spendingTransactionCount}x • $topCat" else "Belum ada mutasi",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PredictiveResultSection(
    insight: PredictiveAiInsight,
    activeFocus: PredictiveInsightFocus,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onClear: () -> Unit
) {
    val statusColor = when (insight.headlineStatus) {
        "Kondisi Stabil" -> StatusSuccess
        "Risiko Tinggi" -> StatusError
        "Perlu Antisipasi" -> GoldAccent
        else -> DanaBlue
    }
    val trendIcon = when (insight.attendanceTrendDirection) {
        "Meningkat" -> Icons.AutoMirrored.Filled.TrendingUp
        "Menurun" -> Icons.AutoMirrored.Filled.TrendingDown
        else -> Icons.AutoMirrored.Filled.TrendingFlat
    }
    val shareableText = remember(insight) {
        buildString {
            appendLine("📊 AI INSIGHT PREDIKTIF — SIMP AL-MUSTAQIM")
            appendLine("Status: ${insight.headlineStatus}")
            appendLine(insight.executiveSummary)
            appendLine("Proyeksi Kehadiran: ${String.format(Locale.US, "%.1f", insight.projectedAttendanceRateNextWeek)}% (${insight.attendanceTrendDirection})")
            appendLine("Estimasi Belanja 7 Hari: ${SimpRepository.formatRupiah(insight.projectedWeeklySpendingTotal)}")
            insight.priorityRecommendations.forEachIndexed { idx, rec -> appendLine("${idx + 1}. $rec") }
        }.trim()
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth().testTag("ai_insight_result_box")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(8.dp), color = statusColor.copy(alpha = 0.18f)) {
                    Text(
                        text = insight.headlineStatus,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(text = insight.generatedAtLabel, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(text = insight.executiveSummary, fontSize = 12.sp, lineHeight = 17.sp)

            if (activeFocus != PredictiveInsightFocus.SPENDING_FORECAST) {
                Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surface) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(trendIcon, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Tren Kehadiran: ${String.format(Locale.US, "%.1f", insight.projectedAttendanceRateNextWeek)}% • ${insight.attendanceTrendDirection}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                        }
                        Text(text = insight.attendancePredictionDetail, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (activeFocus != PredictiveInsightFocus.ATTENDANCE_TREND) {
                Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surface) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Estimasi Belanja: 7 Hr ${SimpRepository.formatRupiah(insight.projectedWeeklySpendingTotal)} • 30 Hr ${SimpRepository.formatRupiah(insight.projectedMonthlySpendingTotal)}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = GoldAccent
                        )
                        Text(text = insight.spendingPredictionDetail, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onCopy(shareableText) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("ai_insight_copy_button")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Salin", modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Salin", fontSize = 11.sp)
                }
                OutlinedButton(
                    onClick = { onShare(shareableText) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("ai_insight_share_button")
                ) {
                    Icon(Icons.Default.Share, contentDescription = "Bagikan", modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Bagikan", fontSize = 11.sp)
                }
                TextButton(onClick = onClear, modifier = Modifier.heightIn(min = 48.dp).testTag("ai_insight_reset_button")) {
                    Text("Tutup", fontSize = 11.sp)
                }
            }
        }
    }
}

private fun shareAiTextIntent(context: android.content.Context, content: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Analisis AI SIMP Al-Mustaqim")
        putExtra(Intent.EXTRA_TEXT, content)
    }
    runCatching {
        context.startActivity(
            Intent.createChooser(intent, "Bagikan Wawasan AI").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }
}
