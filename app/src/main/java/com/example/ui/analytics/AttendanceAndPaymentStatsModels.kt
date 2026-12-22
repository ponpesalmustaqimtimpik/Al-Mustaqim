package com.example.ui.analytics

import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.Gender
import com.example.data.model.Invoice
import com.example.data.model.InvoiceStatus
import com.example.data.model.MadinAttendanceRecord
import com.example.data.model.PaymentProofStatus
import com.example.data.model.PaymentProofSubmission
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.PocketMoneyType
import com.example.data.model.SchoolAttendanceRecord
import com.example.data.model.Student
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class AnalyticsTimeRange(val label: String, val maxDays: Int?) {
    DAYS_7("7 Hari", 7),
    DAYS_30("30 Hari", 30),
    ALL("Semua", null)
}

enum class AnalyticsGenderFilter(val label: String) {
    ALL("Semua"),
    PUTRA("Putra"),
    PUTRI("Putri")
}

enum class AttendanceSourceChannel(val label: String) {
    ALL("Semua Sesi"),
    JAMAAH_KEGIATAN("Jamaah & Asrama"),
    MADIN("Madin"),
    SEKOLAH("Sekolah")
}

data class DailyAttendanceChartPoint(
    val dateLabel: String,
    val sortKey: Long,
    val hadirCount: Int,
    val terlambatCount: Int,
    val izinSakitCount: Int,
    val alpaCount: Int
) {
    val totalCount: Int
        get() = hadirCount + terlambatCount + izinSakitCount + alpaCount

    val nonHadirCount: Int
        get() = terlambatCount + izinSakitCount + alpaCount

    val attendanceRatePercent: Float
        get() = if (totalCount > 0) (hadirCount.toFloat() / totalCount.toFloat()) * 100f else 0f
}

data class ClassAttendanceStat(
    val className: String,
    val studentCount: Int,
    val hadirCount: Int,
    val nonHadirCount: Int,
    val totalRecords: Int
) {
    val attendanceRatePercent: Float
        get() = if (totalRecords > 0) (hadirCount.toFloat() / totalRecords.toFloat()) * 100f else 0f
}

data class PaymentBucketChartPoint(
    val periodLabel: String,
    val sortKey: Long,
    val paidAmount: Long,
    val unpaidAmount: Long,
    val overdueAmount: Long,
    val invoiceCount: Int
) {
    val totalAmount: Long
        get() = paidAmount + unpaidAmount

    val collectionRatePercent: Float
        get() = if (totalAmount > 0L) (paidAmount.toFloat() / totalAmount.toFloat()) * 100f else 0f
}

data class PocketMoneyFlowPoint(
    val dateLabel: String,
    val sortKey: Long,
    val inAmount: Long,
    val outAmount: Long
)

data class StudentAttentionItem(
    val studentId: String,
    val studentName: String,
    val className: String,
    val absencesCount: Int,
    val totalAttendanceCount: Int,
    val attendanceRatePercent: Float,
    val unpaidAmount: Long,
    val overdueCount: Int,
    val pendingProofCount: Int
)

data class AttendanceAndPaymentDashboardStats(
    val scopeLabel: String,
    val isPersonalScope: Boolean,
    val filteredStudentCount: Int,
    val totalAttendanceRecords: Int,
    val hadirCount: Int,
    val terlambatCount: Int,
    val izinCount: Int,
    val sakitCount: Int,
    val alpaCount: Int,
    val attendanceRatePercent: Float,
    val dailyAttendanceSeries: List<DailyAttendanceChartPoint>,
    val classAttendanceStats: List<ClassAttendanceStat>,
    val totalInvoicesCount: Int,
    val paidInvoicesCount: Int,
    val partialInvoicesCount: Int,
    val unpaidInvoicesCount: Int,
    val overdueInvoicesCount: Int,
    val totalBilledAmount: Long,
    val totalPaidAmount: Long,
    val totalUnpaidAmount: Long,
    val totalOverdueAmount: Long,
    val collectionRatePercent: Float,
    val pendingProofsCount: Int,
    val pendingProofsAmount: Long,
    val verifiedProofsCount: Int,
    val rejectedProofsCount: Int,
    val paymentTimelineSeries: List<PaymentBucketChartPoint>,
    val pocketMoneyInTotal: Long,
    val pocketMoneyOutTotal: Long,
    val pocketMoneyFlowSeries: List<PocketMoneyFlowPoint>,
    val studentsNeedingAttention: List<StudentAttentionItem>
) {
    val hasAttendanceData: Boolean get() = totalAttendanceRecords > 0
    val hasPaymentData: Boolean get() = totalInvoicesCount > 0 || pocketMoneyInTotal > 0L || pocketMoneyOutTotal > 0L
}

object AttendanceAndPaymentStatsAggregator {

    private data class NormalizedAttendanceEntry(
        val studentId: String,
        val studentName: String,
        val className: String,
        val status: AttendanceStatus,
        val rawDate: String,
        val channel: AttendanceSourceChannel
    )

    private val ID_LOCALE = Locale.forLanguageTag("id-ID")
    private val monthReplacements = listOf(
        Regex("(?i)\\bJanuari\\b") to "Jan",
        Regex("(?i)\\bFebruari\\b|\\bPebruari\\b|\\bPeb\\b") to "Feb",
        Regex("(?i)\\bMaret\\b") to "Mar",
        Regex("(?i)\\bApril\\b") to "Apr",
        Regex("(?i)\\bMei\\b") to "May",
        Regex("(?i)\\bJuni\\b") to "Jun",
        Regex("(?i)\\bJuli\\b") to "Jul",
        Regex("(?i)\\bAgustus\\b|\\bAgu\\b|\\bAgs\\b|\\bAgt\\b") to "Aug",
        Regex("(?i)\\bSeptember\\b|\\bSept\\b") to "Sep",
        Regex("(?i)\\bOktober\\b|\\bOkt\\b") to "Oct",
        Regex("(?i)\\bNovember\\b|\\bNopember\\b|\\bNop\\b") to "Nov",
        Regex("(?i)\\bDesember\\b|\\bDes\\b") to "Dec"
    )

    private val idDateFormats = ThreadLocal.withInitial {
        listOf(
            "dd MMM yyyy, HH:mm",
            "dd MMM yyyy",
            "dd MMMM yyyy",
            "yyyy-MM-dd",
            "dd/MM/yyyy",
            "dd-MM-yyyy"
        ).map { pattern ->
            SimpleDateFormat(pattern, ID_LOCALE).apply { isLenient = true }
        }
    }

    private val enDateFormats = ThreadLocal.withInitial {
        listOf(
            "dd MMM yyyy, HH:mm",
            "dd MMM yyyy",
            "dd MMMM yyyy",
            "MMM yyyy",
            "MMMM yyyy"
        ).map { pattern ->
            SimpleDateFormat(pattern, Locale.ENGLISH).apply { isLenient = true }
        }
    }

    fun parseDateMillis(raw: String): Long? {
        val cleaned = raw.trim()
            .replace(" WIB", "", ignoreCase = true)
            .replace(" WITA", "", ignoreCase = true)
            .replace(" WIT", "", ignoreCase = true)
            .trim()
        if (cleaned.isEmpty()) return null

        val localId = idDateFormats.get().orEmpty()
        for (fmt in localId) {
            val parsed = runCatching { fmt.parse(cleaned)?.time }.getOrNull()
            if (parsed != null) return parsed
        }

        var normalized = cleaned
        for ((regex, rep) in monthReplacements) {
            normalized = normalized.replace(regex, rep)
        }
        val localEn = enDateFormats.get().orEmpty()
        for (fmt in localEn) {
            val parsed = runCatching { fmt.parse(normalized)?.time }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun normalizeDayLabel(rawDate: String): String {
        val trimmed = rawDate.trim()
        if (trimmed.isBlank()) return "Tanpa Tanggal"
        val withoutTime = trimmed.substringBefore(",").trim()
        return withoutTime.ifBlank { trimmed }
    }

    private fun extractMonthBucket(rawDate: String, fallbackLabel: String = "Periode Lain"): Pair<String, Long> {
        val millis = parseDateMillis(rawDate)
        if (millis != null) {
            val cal = Calendar.getInstance().apply {
                timeInMillis = millis
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val fmt = SimpleDateFormat("MMM yyyy", ID_LOCALE)
            return fmt.format(Date(cal.timeInMillis)) to cal.timeInMillis
        }
        val cleaned = normalizeDayLabel(rawDate)
        return if (cleaned == "Tanpa Tanggal") fallbackLabel to 0L else cleaned to 0L
    }

    private fun isWithinTimeRange(
        rawDate: String,
        timeRange: AnalyticsTimeRange,
        referenceTimeMillis: Long
    ): Boolean {
        val maxDays = timeRange.maxDays ?: return true
        val parsed = parseDateMillis(rawDate) ?: return true
        val minMillis = referenceTimeMillis - (maxDays.toLong() * 24L * 60L * 60L * 1000L)
        return parsed >= minMillis
    }

    fun aggregate(
        scopeLabel: String,
        isPersonalScope: Boolean,
        students: List<Student>,
        attendanceRecords: List<AttendanceRecord>,
        madinAttendanceRecords: List<MadinAttendanceRecord>,
        schoolAttendanceRecords: List<SchoolAttendanceRecord>,
        invoices: List<Invoice>,
        paymentProofs: List<PaymentProofSubmission>,
        pocketMoneyTransactions: List<PocketMoneyTransaction>,
        timeRange: AnalyticsTimeRange = AnalyticsTimeRange.ALL,
        genderFilter: AnalyticsGenderFilter = AnalyticsGenderFilter.ALL,
        attendanceChannel: AttendanceSourceChannel = AttendanceSourceChannel.ALL,
        referenceTimeMillis: Long = System.currentTimeMillis()
    ): AttendanceAndPaymentDashboardStats {
        val filteredStudents = when (genderFilter) {
            AnalyticsGenderFilter.ALL -> students
            AnalyticsGenderFilter.PUTRA -> students.filter { it.gender == Gender.PUTRA }
            AnalyticsGenderFilter.PUTRI -> students.filter { it.gender == Gender.PUTRI }
        }
        val studentById = filteredStudents.associateBy { it.id }
        val allowedStudentIds = studentById.keys
        val enforceStudentFilter = isPersonalScope || genderFilter != AnalyticsGenderFilter.ALL || filteredStudents.isNotEmpty()

        // 1. Normalize Attendance Records
        val allAttendance = buildList {
            if (attendanceChannel == AttendanceSourceChannel.ALL || attendanceChannel == AttendanceSourceChannel.JAMAAH_KEGIATAN) {
                attendanceRecords.forEach { rec ->
                    if (!enforceStudentFilter || rec.studentId in allowedStudentIds) {
                        if (isWithinTimeRange(rec.date, timeRange, referenceTimeMillis)) {
                            add(
                                NormalizedAttendanceEntry(
                                    studentId = rec.studentId,
                                    studentName = rec.studentName.ifBlank { studentById[rec.studentId]?.fullName ?: "Santri" },
                                    className = studentById[rec.studentId]?.className ?: "Umum",
                                    status = rec.status,
                                    rawDate = rec.date,
                                    channel = AttendanceSourceChannel.JAMAAH_KEGIATAN
                                )
                            )
                        }
                    }
                }
            }
            if (attendanceChannel == AttendanceSourceChannel.ALL || attendanceChannel == AttendanceSourceChannel.MADIN) {
                madinAttendanceRecords.forEach { rec ->
                    if (!enforceStudentFilter || rec.studentId in allowedStudentIds) {
                        if (isWithinTimeRange(rec.date, timeRange, referenceTimeMillis)) {
                            add(
                                NormalizedAttendanceEntry(
                                    studentId = rec.studentId,
                                    studentName = rec.studentName.ifBlank { studentById[rec.studentId]?.fullName ?: "Santri" },
                                    className = rec.className.ifBlank { studentById[rec.studentId]?.className ?: "Madin" },
                                    status = rec.status,
                                    rawDate = rec.date,
                                    channel = AttendanceSourceChannel.MADIN
                                )
                            )
                        }
                    }
                }
            }
            if (attendanceChannel == AttendanceSourceChannel.ALL || attendanceChannel == AttendanceSourceChannel.SEKOLAH) {
                schoolAttendanceRecords.forEach { rec ->
                    if (!enforceStudentFilter || rec.studentId in allowedStudentIds) {
                        if (isWithinTimeRange(rec.date, timeRange, referenceTimeMillis)) {
                            add(
                                NormalizedAttendanceEntry(
                                    studentId = rec.studentId,
                                    studentName = rec.studentName.ifBlank { studentById[rec.studentId]?.fullName ?: "Santri" },
                                    className = rec.className.ifBlank { studentById[rec.studentId]?.className ?: "Sekolah" },
                                    status = rec.status,
                                    rawDate = rec.date,
                                    channel = AttendanceSourceChannel.SEKOLAH
                                )
                            )
                        }
                    }
                }
            }
        }

        val totalAtt = allAttendance.size
        val hadirCount = allAttendance.count { it.status == AttendanceStatus.HADIR }
        val terlambatCount = allAttendance.count { it.status == AttendanceStatus.TERLAMBAT }
        val izinCount = allAttendance.count { it.status == AttendanceStatus.IZIN }
        val sakitCount = allAttendance.count { it.status == AttendanceStatus.SAKIT }
        val alpaCount = allAttendance.count { it.status == AttendanceStatus.ALPA }
        val attRate = if (totalAtt > 0) (hadirCount.toFloat() / totalAtt.toFloat()) * 100f else 0f

        val dailyAttendanceSeries = allAttendance
            .groupBy { normalizeDayLabel(it.rawDate) }
            .map { (dayLabel, entries) ->
                val sortKey = entries.firstNotNullOfOrNull { parseDateMillis(it.rawDate) } ?: 0L
                DailyAttendanceChartPoint(
                    dateLabel = dayLabel,
                    sortKey = sortKey,
                    hadirCount = entries.count { it.status == AttendanceStatus.HADIR },
                    terlambatCount = entries.count { it.status == AttendanceStatus.TERLAMBAT },
                    izinSakitCount = entries.count { it.status == AttendanceStatus.IZIN || it.status == AttendanceStatus.SAKIT },
                    alpaCount = entries.count { it.status == AttendanceStatus.ALPA }
                )
            }
            .sortedWith(compareBy<DailyAttendanceChartPoint> { it.sortKey }.thenBy { it.dateLabel })
            .takeLast(14)

        val classAttendanceStats = allAttendance
            .groupBy { it.className.ifBlank { "Lainnya" } }
            .map { (cls, entries) ->
                val hadir = entries.count { it.status == AttendanceStatus.HADIR }
                val total = entries.size
                val stCount = filteredStudents.count { it.className.equals(cls, ignoreCase = true) }
                    .takeIf { it > 0 } ?: entries.map { it.studentId }.distinct().size
                ClassAttendanceStat(
                    className = cls,
                    studentCount = stCount,
                    hadirCount = hadir,
                    nonHadirCount = total - hadir,
                    totalRecords = total
                )
            }
            .sortedByDescending { it.totalRecords }

        // 2. Payment & Invoice Statistics
        val scopedInvoices = invoices.filter { inv ->
            (!enforceStudentFilter || inv.studentId in allowedStudentIds) &&
                isWithinTimeRange(inv.createdAt.ifBlank { inv.dueDate }, timeRange, referenceTimeMillis)
        }

        var paidInvoicesCount = 0
        var partialInvoicesCount = 0
        var unpaidInvoicesCount = 0
        var overdueInvoicesCount = 0
        var totalBilledAmount = 0L
        var totalPaidAmount = 0L
        var totalUnpaidAmount = 0L
        var totalOverdueAmount = 0L

        fun isInvoiceOverdue(inv: Invoice): Boolean {
            if (inv.status == InvoiceStatus.LUNAS) return false
            if (inv.status == InvoiceStatus.KEDALUWARSA) return true
            val dueMillis = parseDateMillis(inv.dueDate)
            return if (dueMillis != null) dueMillis < referenceTimeMillis else inv.isApproachingDueDate
        }

        scopedInvoices.forEach { inv ->
            val effectivePaid = when {
                inv.status == InvoiceStatus.LUNAS && inv.paidAmount <= 0L -> inv.amount
                else -> inv.paidAmount.coerceAtLeast(0L).coerceAtMost(inv.amount)
            }
            val effectiveRemaining = when {
                inv.status == InvoiceStatus.LUNAS -> 0L
                else -> (inv.amount - effectivePaid).coerceAtLeast(0L)
            }

            totalBilledAmount += inv.amount
            totalPaidAmount += effectivePaid
            totalUnpaidAmount += effectiveRemaining

            when (inv.status) {
                InvoiceStatus.LUNAS -> paidInvoicesCount++
                InvoiceStatus.SEBAGIAN -> {
                    partialInvoicesCount++
                    unpaidInvoicesCount++
                }
                InvoiceStatus.BELUM_LUNAS, InvoiceStatus.KEDALUWARSA -> unpaidInvoicesCount++
            }
            if (effectiveRemaining > 0L && isInvoiceOverdue(inv)) {
                overdueInvoicesCount++
                totalOverdueAmount += effectiveRemaining
            }
        }

        val collectionRate = if (totalBilledAmount > 0L) {
            (totalPaidAmount.toFloat() / totalBilledAmount.toFloat()) * 100f
        } else 0f

        val scopedProofs = paymentProofs.filter { proof ->
            (!enforceStudentFilter || proof.studentId in allowedStudentIds) &&
                isWithinTimeRange(proof.submittedAt, timeRange, referenceTimeMillis)
        }
        val pendingProofs = scopedProofs.filter { it.status == PaymentProofStatus.MENUNGGU_VERIFIKASI }
        val verifiedProofsCount = scopedProofs.count { it.status == PaymentProofStatus.DITERIMA }
        val rejectedProofsCount = scopedProofs.count { it.status == PaymentProofStatus.DITOLAK }

        val paymentTimelineSeries = scopedInvoices
            .groupBy { inv ->
                val refDate = inv.dueDate.ifBlank { inv.createdAt }
                extractMonthBucket(refDate)
            }
            .map { (bucket, invList) ->
                var paidSum = 0L
                var unpaidSum = 0L
                var overdueSum = 0L
                invList.forEach { inv ->
                    val paid = if (inv.status == InvoiceStatus.LUNAS && inv.paidAmount <= 0L) inv.amount else inv.paidAmount
                    val rem = if (inv.status == InvoiceStatus.LUNAS) 0L else (inv.amount - paid).coerceAtLeast(0L)
                    paidSum += paid
                    unpaidSum += rem
                    if (rem > 0L && isInvoiceOverdue(inv)) {
                        overdueSum += rem
                    }
                }
                PaymentBucketChartPoint(
                    periodLabel = bucket.first,
                    sortKey = bucket.second,
                    paidAmount = paidSum,
                    unpaidAmount = unpaidSum,
                    overdueAmount = overdueSum,
                    invoiceCount = invList.size
                )
            }
            .sortedWith(compareBy<PaymentBucketChartPoint> { it.sortKey }.thenBy { it.periodLabel })
            .takeLast(8)

        // 3. Pocket Money Cashflow
        val scopedPocketTxs = pocketMoneyTransactions.filter { tx ->
            (!enforceStudentFilter || tx.studentId in allowedStudentIds) &&
                isWithinTimeRange(tx.date, timeRange, referenceTimeMillis)
        }
        val pocketInTotal = scopedPocketTxs.filter { it.type == PocketMoneyType.IN }.sumOf { it.amount }
        val pocketOutTotal = scopedPocketTxs.filter { it.type == PocketMoneyType.OUT }.sumOf { it.amount }

        val pocketMoneyFlowSeries = scopedPocketTxs
            .groupBy { normalizeDayLabel(it.date) }
            .map { (dayLabel, txs) ->
                val sortKey = txs.firstNotNullOfOrNull { parseDateMillis(it.date) } ?: 0L
                PocketMoneyFlowPoint(
                    dateLabel = dayLabel,
                    sortKey = sortKey,
                    inAmount = txs.filter { it.type == PocketMoneyType.IN }.sumOf { it.amount },
                    outAmount = txs.filter { it.type == PocketMoneyType.OUT }.sumOf { it.amount }
                )
            }
            .sortedWith(compareBy<PocketMoneyFlowPoint> { it.sortKey }.thenBy { it.dateLabel })
            .takeLast(10)

        // 4. Students Needing Attention (high absences or unpaid/overdue bills)
        val attendanceByStudent = allAttendance.groupBy { it.studentId }
        val invoicesByStudent = scopedInvoices.groupBy { it.studentId }
        val proofsByStudent = pendingProofs.groupBy { it.studentId }

        val attentionIds = (filteredStudents.map { it.id } + attendanceByStudent.keys + invoicesByStudent.keys).distinct()
        val attentionList = attentionIds.mapNotNull { stId ->
            val st = studentById[stId]
            val stAtt = attendanceByStudent[stId].orEmpty()
            val stInv = invoicesByStudent[stId].orEmpty()
            val stProofs = proofsByStudent[stId].orEmpty()
            val absences = stAtt.count { it.status == AttendanceStatus.ALPA || it.status == AttendanceStatus.TERLAMBAT || it.status == AttendanceStatus.SAKIT || it.status == AttendanceStatus.IZIN }
            val alphaOrLate = stAtt.count { it.status == AttendanceStatus.ALPA || it.status == AttendanceStatus.TERLAMBAT }
            val hadir = stAtt.count { it.status == AttendanceStatus.HADIR }
            val unpaid = stInv.filter { it.status != InvoiceStatus.LUNAS }.sumOf {
                if (it.status == InvoiceStatus.LUNAS) 0L else (it.amount - it.paidAmount).coerceAtLeast(0L)
            }
            val overdue = stInv.count { it.status != InvoiceStatus.LUNAS && isInvoiceOverdue(it) }

            if (alphaOrLate == 0 && unpaid == 0L && stProofs.isEmpty() && absences == 0) {
                null
            } else {
                val stName = st?.fullName
                    ?: stAtt.firstOrNull()?.studentName
                    ?: stInv.firstOrNull()?.studentName
                    ?: "Santri"
                val stClass = st?.className
                    ?: stAtt.firstOrNull()?.className
                    ?: "Asrama"
                val rate = if (stAtt.isNotEmpty()) (hadir.toFloat() / stAtt.size.toFloat()) * 100f else 100f
                StudentAttentionItem(
                    studentId = stId,
                    studentName = stName,
                    className = stClass,
                    absencesCount = absences,
                    totalAttendanceCount = stAtt.size,
                    attendanceRatePercent = rate,
                    unpaidAmount = unpaid,
                    overdueCount = overdue,
                    pendingProofCount = stProofs.size
                )
            }
        }.sortedWith(
            compareByDescending<StudentAttentionItem> { it.overdueCount }
                .thenByDescending { it.unpaidAmount }
                .thenByDescending { it.absencesCount }
        ).take(8)

        return AttendanceAndPaymentDashboardStats(
            scopeLabel = scopeLabel,
            isPersonalScope = isPersonalScope,
            filteredStudentCount = filteredStudents.size,
            totalAttendanceRecords = totalAtt,
            hadirCount = hadirCount,
            terlambatCount = terlambatCount,
            izinCount = izinCount,
            sakitCount = sakitCount,
            alpaCount = alpaCount,
            attendanceRatePercent = attRate,
            dailyAttendanceSeries = dailyAttendanceSeries,
            classAttendanceStats = classAttendanceStats,
            totalInvoicesCount = scopedInvoices.size,
            paidInvoicesCount = paidInvoicesCount,
            partialInvoicesCount = partialInvoicesCount,
            unpaidInvoicesCount = unpaidInvoicesCount,
            overdueInvoicesCount = overdueInvoicesCount,
            totalBilledAmount = totalBilledAmount,
            totalPaidAmount = totalPaidAmount,
            totalUnpaidAmount = totalUnpaidAmount,
            totalOverdueAmount = totalOverdueAmount,
            collectionRatePercent = collectionRate,
            pendingProofsCount = pendingProofs.size,
            pendingProofsAmount = pendingProofs.sumOf { it.amount },
            verifiedProofsCount = verifiedProofsCount,
            rejectedProofsCount = rejectedProofsCount,
            paymentTimelineSeries = paymentTimelineSeries,
            pocketMoneyInTotal = pocketInTotal,
            pocketMoneyOutTotal = pocketOutTotal,
            pocketMoneyFlowSeries = pocketMoneyFlowSeries,
            studentsNeedingAttention = attentionList
        )
    }
}
