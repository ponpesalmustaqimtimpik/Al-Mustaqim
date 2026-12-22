package com.example.service

import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.Invoice
import com.example.data.model.InvoiceStatus
import com.example.data.model.MadinAttendanceRecord
import com.example.data.model.OperationalExpense
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.PocketMoneyType
import com.example.data.model.SchoolAttendanceRecord
import com.example.data.model.Student
import com.example.data.model.WeeklyAttendanceArchive
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.Locale

enum class PredictiveInsightFocus(val label: String, val subtitle: String) {
    COMBINED("Gabungan", "Presensi & Belanja"),
    ATTENDANCE_TREND("Tren Kehadiran", "Proyeksi Absensi"),
    SPENDING_FORECAST("Kebutuhan Belanja", "Proyeksi Uang Saku")
}

data class HistoricalDailyAttendancePoint(
    val dateLabel: String,
    val totalRecords: Int,
    val presentCount: Int,
    val absentOrLateCount: Int,
    val attendanceRatePercent: Double
)

data class HistoricalSpendingCategoryMetric(
    val categoryLabel: String,
    val totalAmount: Long,
    val transactionCount: Int,
    val sharePercent: Double
)

data class HistoricalAttendanceAndFinanceSummary(
    val scopeLabel: String,
    val studentCount: Int,
    // Data Historis Presensi (Jamaah, Halaqah, Madin, Sekolah, Arsip Mingguan)
    val totalAttendanceRecords: Int,
    val presentCount: Int,
    val sickCount: Int,
    val permitCount: Int,
    val lateCount: Int,
    val alphaCount: Int,
    val overallAttendanceRatePercent: Double,
    val dailyTrendPoints: List<HistoricalDailyAttendancePoint>,
    val highAbsenceSessionsOrClasses: List<String>,
    val weeklyArchivesSummary: List<String>,
    // Data Historis Keuangan & Belanja Santri
    val totalTopUpIn: Long,
    val totalSpendingOut: Long,
    val netPocketMoneyBalance: Long,
    val spendingTransactionCount: Int,
    val distinctSpendingDays: Int,
    val averageDailyOutflow: Long,
    val projectedWeeklyNeedPerStudent: Long,
    val projectedMonthlyNeedTotal: Long,
    val spendingByCategory: List<HistoricalSpendingCategoryMetric>,
    val lowBalanceStudentCount: Int,
    val pendingDebtTotal: Long,
    val unpaidInvoicesCount: Int,
    val unpaidInvoicesAmount: Long,
    val operationalExpenseTotal: Long
) {
    val hasAttendanceHistory: Boolean get() = totalAttendanceRecords > 0 || weeklyArchivesSummary.isNotEmpty()
    val hasFinanceHistory: Boolean get() = spendingTransactionCount > 0 || totalTopUpIn > 0L || unpaidInvoicesCount > 0
}

data class PredictiveAiInsight(
    val focus: PredictiveInsightFocus,
    val generatedAtLabel: String,
    val headlineStatus: String,
    val executiveSummary: String,
    val projectedAttendanceRateNextWeek: Double,
    val attendanceTrendDirection: String,
    val attendancePeakRiskWindow: String,
    val attendancePredictionDetail: String,
    val projectedWeeklySpendingTotal: Long,
    val projectedMonthlySpendingTotal: Long,
    val recommendedWeeklyAllowancePerStudent: Long,
    val topPredictedSpendingNeed: String,
    val spendingPredictionDetail: String,
    val priorityRecommendations: List<String>,
    val historicalSummary: HistoricalAttendanceAndFinanceSummary
)

sealed interface PredictiveInsightUiState {
    data object Idle : PredictiveInsightUiState
    data object Loading : PredictiveInsightUiState
    data class Success(val insight: PredictiveAiInsight) : PredictiveInsightUiState
    data class Error(val message: String) : PredictiveInsightUiState
}

object HistoricalInsightAggregator {

    private data class NormalizedAttendanceRow(
        val studentId: String,
        val date: String,
        val sourceAndSession: String,
        val status: AttendanceStatus
    )

    fun aggregate(
        scopeLabel: String,
        students: List<Student>,
        attendanceRecords: List<AttendanceRecord>,
        madinAttendanceRecords: List<MadinAttendanceRecord>,
        schoolAttendanceRecords: List<SchoolAttendanceRecord>,
        weeklyAttendanceArchives: List<WeeklyAttendanceArchive>,
        pocketMoneyTransactions: List<PocketMoneyTransaction>,
        invoices: List<Invoice>,
        operationalExpenses: List<OperationalExpense>
    ): HistoricalAttendanceAndFinanceSummary {
        val scopedStudentIds = students.map { it.id }.toSet()
        val filterByStudentScope = scopedStudentIds.isNotEmpty()

        val normalizedAttendance = buildList {
            attendanceRecords
                .filter { !filterByStudentScope || it.studentId in scopedStudentIds }
                .forEach { rec ->
                    add(
                        NormalizedAttendanceRow(
                            studentId = rec.studentId,
                            date = rec.date.trim().ifBlank { "Tanpa Tanggal" },
                            sourceAndSession = rec.sessionName.trim().ifBlank { "Kegiatan Harian" },
                            status = rec.status
                        )
                    )
                }
            madinAttendanceRecords
                .filter { !filterByStudentScope || it.studentId in scopedStudentIds }
                .forEach { rec ->
                    add(
                        NormalizedAttendanceRow(
                            studentId = rec.studentId,
                            date = rec.date.trim().ifBlank { "Tanpa Tanggal" },
                            sourceAndSession = "Madin: ${rec.className.ifBlank { rec.sessionName }}",
                            status = rec.status
                        )
                    )
                }
            schoolAttendanceRecords
                .filter { !filterByStudentScope || it.studentId in scopedStudentIds }
                .forEach { rec ->
                    add(
                        NormalizedAttendanceRow(
                            studentId = rec.studentId,
                            date = rec.date.trim().ifBlank { "Tanpa Tanggal" },
                            sourceAndSession = "Sekolah: ${rec.className.ifBlank { rec.subjectName }}",
                            status = rec.status
                        )
                    )
                }
        }

        val totalAtt = normalizedAttendance.size
        val presentCount = normalizedAttendance.count { it.status == AttendanceStatus.HADIR }
        val sickCount = normalizedAttendance.count { it.status == AttendanceStatus.SAKIT }
        val permitCount = normalizedAttendance.count { it.status == AttendanceStatus.IZIN }
        val lateCount = normalizedAttendance.count { it.status == AttendanceStatus.TERLAMBAT }
        val alphaCount = normalizedAttendance.count { it.status == AttendanceStatus.ALPA }

        val overallAttRate = if (totalAtt > 0) {
            (presentCount.toDouble() / totalAtt.toDouble()) * 100.0
        } else 0.0

        val dailyTrendPoints = normalizedAttendance
            .groupBy { it.date }
            .entries
            .take(7)
            .map { (dateLabel, rows) ->
                val p = rows.count { it.status == AttendanceStatus.HADIR }
                val nonHadir = rows.size - p
                val rate = if (rows.isNotEmpty()) (p.toDouble() / rows.size.toDouble()) * 100.0 else 0.0
                HistoricalDailyAttendancePoint(
                    dateLabel = dateLabel,
                    totalRecords = rows.size,
                    presentCount = p,
                    absentOrLateCount = nonHadir,
                    attendanceRatePercent = rate
                )
            }

        val highAbsenceSessions = normalizedAttendance
            .groupBy { it.sourceAndSession }
            .mapNotNull { (session, rows) ->
                val nonHadir = rows.count { it.status != AttendanceStatus.HADIR }
                if (nonHadir == 0) null
                else {
                    val alpha = rows.count { it.status == AttendanceStatus.ALPA }
                    val rate = (rows.count { it.status == AttendanceStatus.HADIR }.toDouble() / rows.size) * 100.0
                    Triple(
                        nonHadir,
                        rate,
                        "$session: $nonHadir tidak hadir ($alpha Alpa) dari ${rows.size} catatan (${String.format(Locale.US, "%.1f", rate)}% hadir)"
                    )
                }
            }
            .sortedWith(compareByDescending<Triple<Int, Double, String>> { it.first }.thenBy { it.second })
            .take(4)
            .map { it.third }

        val weeklySummaries = weeklyAttendanceArchives
            .take(4)
            .map { archive ->
                val relevant = if (filterByStudentScope) {
                    archive.studentSummaries.filter { it.studentId in scopedStudentIds }
                } else {
                    archive.studentSummaries
                }
                val avgScore = if (relevant.isNotEmpty()) relevant.map { it.finalWeeklyScore }.average() else 100.0
                val totalAlpa = relevant.sumOf { it.alpaCount }
                "${archive.weekPeriodLabel}: ${archive.totalRecordsArchived} catatan, rata-rata skor disiplin ${String.format(Locale.US, "%.1f", avgScore)}, $totalAlpa Alpa, ${archive.totalTakziranIssued} takzir"
            }

        // Keuangan & Belanja Santri
        val scopedTxs = pocketMoneyTransactions.filter {
            !filterByStudentScope || it.studentId in scopedStudentIds
        }
        val inTxs = scopedTxs.filter { it.type == PocketMoneyType.IN }
        val outTxs = scopedTxs.filter { it.type == PocketMoneyType.OUT }

        val totalTopUpIn = inTxs.sumOf { it.amount }
        val totalSpendingOut = outTxs.sumOf { it.amount }
        val netBalance = (totalTopUpIn - totalSpendingOut).coerceAtLeast(0L)

        val distinctOutDates = outTxs
            .map { it.date.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .size
        val effectiveDays = distinctOutDates.coerceAtLeast(1)
        val avgDailyOut = if (outTxs.isNotEmpty()) totalSpendingOut / effectiveDays else 0L
        val studentDivisor = students.size.coerceAtLeast(1)
        val projectedWeeklyPerStudent = if (outTxs.isNotEmpty()) (avgDailyOut * 7L) / studentDivisor else 0L
        val projectedMonthlyTotal = if (outTxs.isNotEmpty()) avgDailyOut * 30L else 0L

        val categoryBuckets = outTxs
            .groupBy { classifySpendingCategory(it.categoryPurpose, it.notes) }
            .map { (catLabel, txs) ->
                val sum = txs.sumOf { it.amount }
                val share = if (totalSpendingOut > 0L) (sum.toDouble() / totalSpendingOut.toDouble()) * 100.0 else 0.0
                HistoricalSpendingCategoryMetric(
                    categoryLabel = catLabel,
                    totalAmount = sum,
                    transactionCount = txs.size,
                    sharePercent = share
                )
            }
            .sortedByDescending { it.totalAmount }

        val walletBalancesByStudent = scopedTxs
            .groupBy { it.studentId }
            .mapValues { (_, txs) ->
                val sIn = txs.filter { it.type == PocketMoneyType.IN }.sumOf { it.amount }
                val sOut = txs.filter { it.type == PocketMoneyType.OUT }.sumOf { it.amount }
                (sIn - sOut).coerceAtLeast(0L)
            }

        val lowBalanceCount = students.count { st ->
            val bal = walletBalancesByStudent[st.id] ?: st.pocketMoney
            bal < 25_000L
        }

        val pendingDebt = (students.sumOf { it.debtAmount } + scopedTxs.sumOf { it.remainingDebt })
            .coerceAtLeast(0L)

        val scopedInvoices = invoices.filter { !filterByStudentScope || it.studentId in scopedStudentIds }
        val unpaidInvoices = scopedInvoices.filter { it.status == InvoiceStatus.BELUM_LUNAS || it.status == InvoiceStatus.SEBAGIAN }
        val unpaidAmount = unpaidInvoices.sumOf { it.remainingBalance }
        val opExpenseTotal = operationalExpenses.sumOf { it.amount }

        return HistoricalAttendanceAndFinanceSummary(
            scopeLabel = scopeLabel,
            studentCount = students.size,
            totalAttendanceRecords = totalAtt,
            presentCount = presentCount,
            sickCount = sickCount,
            permitCount = permitCount,
            lateCount = lateCount,
            alphaCount = alphaCount,
            overallAttendanceRatePercent = overallAttRate,
            dailyTrendPoints = dailyTrendPoints,
            highAbsenceSessionsOrClasses = highAbsenceSessions,
            weeklyArchivesSummary = weeklySummaries,
            totalTopUpIn = totalTopUpIn,
            totalSpendingOut = totalSpendingOut,
            netPocketMoneyBalance = netBalance,
            spendingTransactionCount = outTxs.size,
            distinctSpendingDays = distinctOutDates,
            averageDailyOutflow = avgDailyOut,
            projectedWeeklyNeedPerStudent = projectedWeeklyPerStudent,
            projectedMonthlyNeedTotal = projectedMonthlyTotal,
            spendingByCategory = categoryBuckets,
            lowBalanceStudentCount = lowBalanceCount,
            pendingDebtTotal = pendingDebt,
            unpaidInvoicesCount = unpaidInvoices.size,
            unpaidInvoicesAmount = unpaidAmount,
            operationalExpenseTotal = opExpenseTotal
        )
    }

    fun classifySpendingCategory(purpose: String, notes: String): String {
        val text = "$purpose $notes".lowercase(Locale.ROOT)
        return when {
            text.contains("kantin") || text.contains("jajan") || text.contains("makan") || text.contains("minum") || text.contains("snack") ->
                "Kantin & Konsumsi"
            text.contains("laundry") || text.contains("cuci") || text.contains("sabun") || text.contains("kebersihan") ->
                "Laundry & Kebersihan"
            text.contains("kitab") || text.contains("buku") || text.contains("alat tulis") || text.contains("atk") || text.contains("koperasi") ->
                "Kitab & Alat Tulis"
            text.contains("tunai") || text.contains("cash") || text.contains("tarik") ->
                "Penarikan Tunai"
            text.contains("obat") || text.contains("uks") || text.contains("berobat") || text.contains("kesehatan") ->
                "Kesehatan & UKS"
            else -> "Kebutuhan Lainnya"
        }
    }

    private data class PredictiveInsightJsonPayload(
        val headlineStatus: String? = null,
        val executiveSummary: String? = null,
        val projectedAttendanceRateNextWeek: Double? = null,
        val attendanceTrendDirection: String? = null,
        val attendancePeakRiskWindow: String? = null,
        val attendancePredictionDetail: String? = null,
        val projectedWeeklySpendingTotal: Long? = null,
        val projectedMonthlySpendingTotal: Long? = null,
        val recommendedWeeklyAllowancePerStudent: Long? = null,
        val topPredictedSpendingNeed: String? = null,
        val spendingPredictionDetail: String? = null,
        val priorityRecommendations: List<String>? = null
    )

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val insightAdapter by lazy {
        moshi.adapter(PredictiveInsightJsonPayload::class.java)
    }

    fun parsePredictiveInsightJson(
        jsonString: String,
        summary: HistoricalAttendanceAndFinanceSummary,
        focus: PredictiveInsightFocus,
        generatedAtLabel: String
    ): PredictiveAiInsight {
        val payload = insightAdapter.fromJson(jsonString)
            ?: throw IllegalStateException("Respons JSON prediksi AI Insight tidak dapat dibaca.")
        val headlineStatus = payload.headlineStatus?.trim().orEmpty().ifBlank { "Perlu Antisipasi" }
        val executiveSummary = payload.executiveSummary?.trim().orEmpty().ifBlank {
            "Analisis prediktif selesai disusun berdasarkan data historis presensi dan keuangan pesantren."
        }
        val projectedRate = (payload.projectedAttendanceRateNextWeek ?: summary.overallAttendanceRatePercent)
            .coerceIn(0.0, 100.0)
        val trendDirection = payload.attendanceTrendDirection?.trim().orEmpty().ifBlank { "Stabil" }
        val peakRiskWindow = payload.attendancePeakRiskWindow?.trim().orEmpty()
            .ifBlank { "Belum terdeteksi risiko khusus" }
        val attDetail = payload.attendancePredictionDetail?.trim().orEmpty().ifBlank {
            "Belum tersedia detail proyeksi kehadiran."
        }
        val weeklySpend = (payload.projectedWeeklySpendingTotal ?: (summary.averageDailyOutflow * 7L))
            .coerceAtLeast(0L)
        val monthlySpend = (payload.projectedMonthlySpendingTotal ?: summary.projectedMonthlyNeedTotal)
            .coerceAtLeast(0L)
        val weeklyPerStudent = (payload.recommendedWeeklyAllowancePerStudent ?: summary.projectedWeeklyNeedPerStudent)
            .coerceAtLeast(0L)
        val topNeed = payload.topPredictedSpendingNeed?.trim().orEmpty()
            .ifBlank { summary.spendingByCategory.firstOrNull()?.categoryLabel ?: "Kantin & Konsumsi" }
        val spendDetail = payload.spendingPredictionDetail?.trim().orEmpty().ifBlank {
            "Belum tersedia detail proyeksi kebutuhan belanja santri."
        }
        val recs = payload.priorityRecommendations
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?: emptyList()

        return PredictiveAiInsight(
            focus = focus,
            generatedAtLabel = generatedAtLabel,
            headlineStatus = headlineStatus,
            executiveSummary = executiveSummary,
            projectedAttendanceRateNextWeek = projectedRate,
            attendanceTrendDirection = trendDirection,
            attendancePeakRiskWindow = peakRiskWindow,
            attendancePredictionDetail = attDetail,
            projectedWeeklySpendingTotal = weeklySpend,
            projectedMonthlySpendingTotal = monthlySpend,
            recommendedWeeklyAllowancePerStudent = weeklyPerStudent,
            topPredictedSpendingNeed = topNeed,
            spendingPredictionDetail = spendDetail,
            priorityRecommendations = recs,
            historicalSummary = summary
        )
    }
}
