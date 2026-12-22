package com.example.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.InstitutionSettings
import com.example.data.model.MadinAttendanceRecord
import com.example.data.model.MadinClass
import com.example.data.model.SchoolAttendanceRecord
import com.example.data.model.Student
import com.example.ui.screens.AttendanceClassGrouping
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ClassMonthlyAttendanceSummaryRow(
    val className: String,
    val totalStudents: Int,
    val week1Rate: Float,
    val week2Rate: Float,
    val week3Rate: Float,
    val week4Rate: Float,
    val hadirCount: Int,
    val izinCount: Int,
    val sakitCount: Int,
    val alpaCount: Int
) {
    val averageRate: Float get() = (week1Rate + week2Rate + week3Rate + week4Rate) / 4f
    val totalRecords: Int get() = hadirCount + izinCount + sakitCount + alpaCount
}

data class StudentMonthlyAttendanceRecapRow(
    val className: String,
    val nis: String,
    val fullName: String,
    val roomName: String,
    val jamaahHadir: Int,
    val jamaahAbsen: Int,
    val madinKegiatanHadir: Int,
    val madinKegiatanAbsen: Int,
    val sakitCount: Int,
    val izinCount: Int,
    val alpaCount: Int,
    val attendancePercent: Int
)

data class MonthlyClassAttendanceReportSnapshot(
    val monthLabel: String,
    val selectedClassScope: String,
    val totalStudents: Int,
    val overallAverageRate: Float,
    val classSummaries: List<ClassMonthlyAttendanceSummaryRow>,
    val studentRows: List<StudentMonthlyAttendanceRecapRow>
)

data class AttendanceRecapExportResult(
    val file: File,
    val downloadDisplayPath: String?,
    val fileName: String,
    val mimeType: String,
    val snapshot: MonthlyClassAttendanceReportSnapshot
)

/**
 * Aggregator serta generator laporan Rekapitulasi Absensi Bulanan Per Kelas
 * ke format PDF resmi dan CSV (kompatibel Excel & Google Sheets).
 */
object AttendanceClassRecapExporter {

    private const val DOWNLOAD_SUBFOLDER = "NISWA_AlMustaqim"
    private val isoDateDayRegex = Regex("""^\d{4}-\d{1,2}-(\d{1,2})\b""")
    private val monthWordDayRegex = Regex("""\b(\d{1,2})\s+[A-Za-z]{3,}""")

    fun defaultMonthLabel(date: Date = Date()): String =
        SimpleDateFormat("MMMM yyyy", Locale.forLanguageTag("id-ID")).format(date)

    internal fun extractDayOfMonth(dateStr: String): Int {
        val trimmed = dateStr.trim()
        isoDateDayRegex.find(trimmed)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { day ->
            if (day in 1..31) return day
        }
        val leadingDigits = trimmed.takeWhile { it.isDigit() }
        if (leadingDigits.length in 1..2) {
            val day = leadingDigits.toIntOrNull()
            if (day != null && day in 1..31) return day
        }
        monthWordDayRegex.find(trimmed)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { day ->
            if (day in 1..31) return day
        }
        return 1
    }

    private fun isPresent(status: AttendanceStatus): Boolean =
        status == AttendanceStatus.HADIR || status == AttendanceStatus.TERLAMBAT

    private fun isJamaahSession(sessionName: String): Boolean =
        sessionName.contains("Shalat", ignoreCase = true) ||
            sessionName.contains("Jamaah", ignoreCase = true)

    fun computeClassSummaries(
        students: List<Student>,
        madinClasses: List<MadinClass>,
        madinAttendanceRecords: List<MadinAttendanceRecord>,
        schoolAttendanceRecords: List<SchoolAttendanceRecord>,
        attendanceRecords: List<AttendanceRecord>,
        selectedClassFilter: String = "Semua Kelas"
    ): List<ClassMonthlyAttendanceSummaryRow> {
        val availableClasses = AttendanceClassGrouping.resolveAvailableClasses(madinClasses, students)
        val scopedClasses = resolveTargetClasses(availableClasses, selectedClassFilter)

        return scopedClasses.map { cls ->
            val classStudents = students.filter { AttendanceClassGrouping.matchesStudentClass(it, cls) }
            val classStudentIds = classStudents.map { it.id }.toSet()

            val clsMadinRecs = madinAttendanceRecords.filter { rec ->
                if (classStudentIds.isNotEmpty() && rec.studentId.isNotBlank()) {
                    rec.studentId in classStudentIds
                } else {
                    rec.className.equals(cls.name, ignoreCase = true) ||
                        rec.className.startsWith(cls.name, ignoreCase = true)
                }
            }
            val clsDailyRecs = attendanceRecords.filter { rec ->
                if (classStudentIds.isNotEmpty() && rec.studentId.isNotBlank()) {
                    rec.studentId in classStudentIds
                } else {
                    false
                }
            }
            val clsSchoolRecs = schoolAttendanceRecords.filter { rec ->
                if (classStudentIds.isNotEmpty() && rec.studentId.isNotBlank()) {
                    rec.studentId in classStudentIds
                } else {
                    rec.className.equals(cls.name, ignoreCase = true) ||
                        rec.className.startsWith(cls.name, ignoreCase = true)
                }
            }

            val combinedStatusDates: List<Pair<AttendanceStatus, String>> =
                clsMadinRecs.map { it.status to it.date } +
                    clsDailyRecs.map { it.status to it.date } +
                    clsSchoolRecs.map { it.status to it.date }

            val totalRecs = combinedStatusDates.size
            val hadirCount = combinedStatusDates.count { isPresent(it.first) }
            val izinCount = combinedStatusDates.count { it.first == AttendanceStatus.IZIN }
            val sakitCount = combinedStatusDates.count { it.first == AttendanceStatus.SAKIT }
            val alpaCount = combinedStatusDates.count { it.first == AttendanceStatus.ALPA }

            fun computeWeekRate(weekNumber: Int, fallbackRate: Float): Float {
                val weekRecs = combinedStatusDates.filter { (_, dateStr) ->
                    val dom = extractDayOfMonth(dateStr)
                    when (weekNumber) {
                        1 -> dom in 1..7
                        2 -> dom in 8..14
                        3 -> dom in 15..21
                        else -> dom >= 22
                    }
                }
                return if (weekRecs.isNotEmpty()) {
                    (weekRecs.count { isPresent(it.first) }.toFloat() / weekRecs.size) * 100f
                } else {
                    fallbackRate
                }
            }

            val overallRate = if (totalRecs > 0) (hadirCount.toFloat() / totalRecs) * 100f else 0f
            ClassMonthlyAttendanceSummaryRow(
                className = cls.name,
                totalStudents = classStudents.size,
                week1Rate = if (totalRecs > 0) computeWeekRate(1, overallRate) else 0f,
                week2Rate = if (totalRecs > 0) computeWeekRate(2, overallRate) else 0f,
                week3Rate = if (totalRecs > 0) computeWeekRate(3, overallRate) else 0f,
                week4Rate = if (totalRecs > 0) computeWeekRate(4, overallRate) else 0f,
                hadirCount = hadirCount,
                izinCount = izinCount,
                sakitCount = sakitCount,
                alpaCount = alpaCount
            )
        }
    }

    fun buildSnapshot(
        monthLabel: String,
        students: List<Student>,
        madinClasses: List<MadinClass> = emptyList(),
        attendanceRecords: List<AttendanceRecord> = emptyList(),
        madinAttendanceRecords: List<MadinAttendanceRecord> = emptyList(),
        schoolAttendanceRecords: List<SchoolAttendanceRecord> = emptyList(),
        selectedClassFilter: String = "Semua Kelas"
    ): MonthlyClassAttendanceReportSnapshot {
        val availableClasses = AttendanceClassGrouping.resolveAvailableClasses(madinClasses, students)
        val scopedClasses = resolveTargetClasses(availableClasses, selectedClassFilter)
        val normalizedScope = if (selectedClassFilter.isBlank() || selectedClassFilter.equals("Semua Kelas", ignoreCase = true)) {
            "Semua Kelas"
        } else {
            scopedClasses.firstOrNull()?.name ?: selectedClassFilter
        }

        val summaries = computeClassSummaries(
            students = students,
            madinClasses = madinClasses,
            madinAttendanceRecords = madinAttendanceRecords,
            schoolAttendanceRecords = schoolAttendanceRecords,
            attendanceRecords = attendanceRecords,
            selectedClassFilter = normalizedScope
        )

        val jamaahRecords = attendanceRecords.filter { isJamaahSession(it.sessionName) }
        val kegiatanRecords = attendanceRecords.filterNot { isJamaahSession(it.sessionName) }

        val studentRows = mutableListOf<StudentMonthlyAttendanceRecapRow>()
        val seenStudentIds = mutableSetOf<String>()

        scopedClasses.forEach { cls ->
            val classStudents = students
                .filter { AttendanceClassGrouping.matchesStudentClass(it, cls) }
                .sortedBy { it.fullName.lowercase() }

            classStudents.forEach { st ->
                if (!seenStudentIds.add(st.id)) return@forEach

                val stJamaah = jamaahRecords.filter { matchesStudentRecord(it.studentId, it.studentName, st) }
                val stKegiatan = kegiatanRecords.filter { matchesStudentRecord(it.studentId, it.studentName, st) }
                val stMadin = madinAttendanceRecords.filter { matchesStudentRecord(it.studentId, it.studentName, st) }
                val stSchool = schoolAttendanceRecords.filter { matchesStudentRecord(it.studentId, it.studentName, st) }

                val jHadir = stJamaah.count { isPresent(it.status) }
                val jAbsen = stJamaah.count { !isPresent(it.status) }

                val mkStatuses = stKegiatan.map { it.status } + stMadin.map { it.status } + stSchool.map { it.status }
                val mkHadir = mkStatuses.count { isPresent(it) }
                val mkAbsen = mkStatuses.count { !isPresent(it) }

                val allStatuses = stJamaah.map { it.status } + mkStatuses
                val sakit = allStatuses.count { it == AttendanceStatus.SAKIT }
                val izin = allStatuses.count { it == AttendanceStatus.IZIN }
                val alpa = allStatuses.count { it == AttendanceStatus.ALPA }

                val totalSessions = allStatuses.size
                val totalPresent = jHadir + mkHadir
                val pct = if (totalSessions > 0) ((totalPresent * 100f) / totalSessions).toInt().coerceIn(0, 100) else 0

                studentRows.add(
                    StudentMonthlyAttendanceRecapRow(
                        className = cls.name,
                        nis = st.nis,
                        fullName = st.fullName,
                        roomName = st.roomName,
                        jamaahHadir = jHadir,
                        jamaahAbsen = jAbsen,
                        madinKegiatanHadir = mkHadir,
                        madinKegiatanAbsen = mkAbsen,
                        sakitCount = sakit,
                        izinCount = izin,
                        alpaCount = alpa,
                        attendancePercent = pct
                    )
                )
            }
        }

        val summariesWithRecords = summaries.filter { it.totalRecords > 0 }
        val overallAvg = if (summariesWithRecords.isNotEmpty()) {
            summariesWithRecords.map { it.averageRate }.average().toFloat()
        } else {
            0f
        }

        return MonthlyClassAttendanceReportSnapshot(
            monthLabel = monthLabel,
            selectedClassScope = normalizedScope,
            totalStudents = studentRows.size,
            overallAverageRate = overallAvg,
            classSummaries = summaries,
            studentRows = studentRows
        )
    }

    private fun resolveTargetClasses(
        availableClasses: List<MadinClass>,
        selectedClassFilter: String
    ): List<MadinClass> {
        if (selectedClassFilter.isBlank() || selectedClassFilter.equals("Semua Kelas", ignoreCase = true)) {
            return availableClasses
        }
        val matched = availableClasses.filter { it.name.equals(selectedClassFilter.trim(), ignoreCase = true) }
        if (matched.isNotEmpty()) return matched
        val slug = selectedClassFilter.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
        return listOf(
            MadinClass(
                id = "cls_filter_$slug",
                name = selectedClassFilter.trim(),
                room = "",
                totalStudents = 0
            )
        )
    }

    private fun matchesStudentRecord(recordStudentId: String, recordStudentName: String, student: Student): Boolean {
        if (recordStudentId.isNotBlank() && student.id.isNotBlank()) {
            return recordStudentId == student.id
        }
        return recordStudentName.equals(student.fullName, ignoreCase = true)
    }

    internal fun escapeCsvField(raw: String): String {
        val normalized = raw.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ')
        val needsQuotes = normalized.contains(',') || normalized.contains('"') ||
            normalized.startsWith(' ') || normalized.endsWith(' ')
        return if (needsQuotes) {
            "\"${normalized.replace("\"", "\"\"")}\""
        } else {
            normalized
        }
    }

    private fun csvRow(vararg columns: Any?): String =
        columns.joinToString(",") { escapeCsvField(it?.toString().orEmpty()) }

    private fun formatCsvPercent(value: Float): String =
        String.format(Locale.US, "%.1f", value)

    fun buildMonthlyClassAttendanceCsvContent(
        snapshot: MonthlyClassAttendanceReportSnapshot,
        institution: InstitutionSettings = InstitutionSettings(),
        officerName: String = "Pengurus Keamanan & Presensi",
        printedAtLabel: String = SimpleDateFormat("dd MMM yyyy HH:mm", Locale.forLanguageTag("id-ID")).format(Date())
    ): String {
        val sb = StringBuilder()
        // UTF-8 BOM agar Excel / Google Sheets membaca karakter Indonesia secara akurat
        sb.append('\uFEFF')

        sb.appendLine(csvRow("REKAPITULASI ABSENSI BULANAN PER KELAS", institution.institutionName))
        sb.appendLine(csvRow("Periode", snapshot.monthLabel))
        sb.appendLine(csvRow("Cakupan Kelas", snapshot.selectedClassScope))
        sb.appendLine(csvRow("Total Santri", snapshot.totalStudents))
        sb.appendLine(csvRow("Rata-Rata Kehadiran (%)", formatCsvPercent(snapshot.overallAverageRate)))
        sb.appendLine(csvRow("Dicetak Pada", printedAtLabel))
        sb.appendLine()

        sb.appendLine(csvRow("BAGIAN I: REKAPITULASI PRESENSI PER KELAS"))
        sb.appendLine(
            csvRow(
                "No",
                "Kelas",
                "Jumlah Santri",
                "Minggu 1 (%)",
                "Minggu 2 (%)",
                "Minggu 3 (%)",
                "Minggu 4 (%)",
                "Rata-Rata (%)",
                "Total Hadir",
                "Total Izin",
                "Total Sakit",
                "Total Alpa"
            )
        )

        snapshot.classSummaries.forEachIndexed { idx, row ->
            sb.appendLine(
                csvRow(
                    idx + 1,
                    row.className,
                    row.totalStudents,
                    formatCsvPercent(row.week1Rate),
                    formatCsvPercent(row.week2Rate),
                    formatCsvPercent(row.week3Rate),
                    formatCsvPercent(row.week4Rate),
                    formatCsvPercent(row.averageRate),
                    row.hadirCount,
                    row.izinCount,
                    row.sakitCount,
                    row.alpaCount
                )
            )
        }

        sb.appendLine(
            csvRow(
                "",
                "TOTAL / RATA-RATA KESELURUHAN",
                snapshot.classSummaries.sumOf { it.totalStudents },
                formatCsvPercent(snapshot.classSummaries.filter { it.totalRecords > 0 }.map { it.week1Rate }.average().takeIf { !it.isNaN() }?.toFloat() ?: 0f),
                formatCsvPercent(snapshot.classSummaries.filter { it.totalRecords > 0 }.map { it.week2Rate }.average().takeIf { !it.isNaN() }?.toFloat() ?: 0f),
                formatCsvPercent(snapshot.classSummaries.filter { it.totalRecords > 0 }.map { it.week3Rate }.average().takeIf { !it.isNaN() }?.toFloat() ?: 0f),
                formatCsvPercent(snapshot.classSummaries.filter { it.totalRecords > 0 }.map { it.week4Rate }.average().takeIf { !it.isNaN() }?.toFloat() ?: 0f),
                formatCsvPercent(snapshot.overallAverageRate),
                snapshot.classSummaries.sumOf { it.hadirCount },
                snapshot.classSummaries.sumOf { it.izinCount },
                snapshot.classSummaries.sumOf { it.sakitCount },
                snapshot.classSummaries.sumOf { it.alpaCount }
            )
        )

        sb.appendLine()
        sb.appendLine(csvRow("BAGIAN II: RINCIAN KEHADIRAN SANTRI PER KELAS"))
        sb.appendLine(
            csvRow(
                "No",
                "Kelas",
                "NIS",
                "Nama Santri",
                "Kamar",
                "Jamaah Hadir",
                "Jamaah Absen",
                "Madin/Kegiatan Hadir",
                "Madin/Kegiatan Absen",
                "Sakit",
                "Izin",
                "Alpa",
                "Kehadiran (%)"
            )
        )

        snapshot.studentRows.forEachIndexed { idx, row ->
            sb.appendLine(
                csvRow(
                    idx + 1,
                    row.className,
                    row.nis,
                    row.fullName,
                    row.roomName,
                    row.jamaahHadir,
                    row.jamaahAbsen,
                    row.madinKegiatanHadir,
                    row.madinKegiatanAbsen,
                    row.sakitCount,
                    row.izinCount,
                    row.alpaCount,
                    row.attendancePercent
                )
            )
        }

        sb.appendLine()
        sb.appendLine(csvRow("Petugas Presensi", officerName))
        sb.appendLine(csvRow("Pengasuh Pondok", institution.leaderName))

        return sb.toString()
    }

    internal fun writeCsvContentToFile(
        targetDir: File,
        fileName: String,
        csvContent: String
    ): File? {
        return try {
            if (!targetDir.exists()) targetDir.mkdirs()
            val safeName = PdfReportGenerator.safeExportFileName(fileName, "csv")
            val csvFile = File(targetDir, safeName)
            FileOutputStream(csvFile).use { out ->
                out.write(csvContent.toByteArray(StandardCharsets.UTF_8))
                out.flush()
            }
            if (csvFile.exists() && csvFile.length() > 0L) csvFile else null
        } catch (t: Throwable) {
            if (com.example.BuildConfig.DEBUG) t.printStackTrace()
            null
        }
    }

    fun exportMonthlyClassAttendanceCsv(
        context: Context,
        monthLabel: String,
        students: List<Student>,
        madinClasses: List<MadinClass> = emptyList(),
        attendanceRecords: List<AttendanceRecord> = emptyList(),
        madinAttendanceRecords: List<MadinAttendanceRecord> = emptyList(),
        schoolAttendanceRecords: List<SchoolAttendanceRecord> = emptyList(),
        selectedClassFilter: String = "Semua Kelas",
        institution: InstitutionSettings = InstitutionSettings(),
        officerName: String = "Pengurus Keamanan & Presensi"
    ): AttendanceRecapExportResult? {
        val snapshot = buildSnapshot(
            monthLabel = monthLabel,
            students = students,
            madinClasses = madinClasses,
            attendanceRecords = attendanceRecords,
            madinAttendanceRecords = madinAttendanceRecords,
            schoolAttendanceRecords = schoolAttendanceRecords,
            selectedClassFilter = selectedClassFilter
        )
        val csvContent = buildMonthlyClassAttendanceCsvContent(
            snapshot = snapshot,
            institution = institution,
            officerName = officerName
        )
        val rawBaseName = "Rekap_Absensi_${snapshot.selectedClassScope}_${snapshot.monthLabel}"
        val fileName = PdfReportGenerator.safeExportFileName(rawBaseName, "csv")
        val targetDir = PdfReportGenerator.resolveWritablePdfDirectory(context, "laporan_presensi_kelas")
        val file = writeCsvContentToFile(targetDir, fileName, csvContent) ?: return null
        val downloadPath = PdfReportGenerator.saveFileToPublicDownloads(
            context = context,
            sourceFile = file,
            displayFileName = fileName,
            mimeType = "text/csv",
            subFolder = DOWNLOAD_SUBFOLDER
        )
        return AttendanceRecapExportResult(
            file = file,
            downloadDisplayPath = downloadPath,
            fileName = fileName,
            mimeType = "text/csv",
            snapshot = snapshot
        )
    }

    fun exportMonthlyClassAttendancePdf(
        context: Context,
        monthLabel: String,
        students: List<Student>,
        madinClasses: List<MadinClass> = emptyList(),
        attendanceRecords: List<AttendanceRecord> = emptyList(),
        madinAttendanceRecords: List<MadinAttendanceRecord> = emptyList(),
        schoolAttendanceRecords: List<SchoolAttendanceRecord> = emptyList(),
        selectedClassFilter: String = "Semua Kelas",
        institution: InstitutionSettings = InstitutionSettings(),
        officerName: String = "Pengurus Keamanan & Presensi"
    ): AttendanceRecapExportResult? {
        val snapshot = buildSnapshot(
            monthLabel = monthLabel,
            students = students,
            madinClasses = madinClasses,
            attendanceRecords = attendanceRecords,
            madinAttendanceRecords = madinAttendanceRecords,
            schoolAttendanceRecords = schoolAttendanceRecords,
            selectedClassFilter = selectedClassFilter
        )

        return try {
            val document = PdfDocument()
            val pageWidth = 595
            val pageHeight = 842
            var currentPageNumber = 1
            var page = document.startPage(
                PdfDocument.PageInfo.Builder(pageWidth, pageHeight, currentPageNumber).create()
            )
            var canvas = page.canvas

            val paintTopBanner = Paint().apply { color = Color.rgb(6, 95, 70) }
            val paintHeaderTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(6, 95, 70)
                textSize = 14f
                isFakeBoldText = true
            }
            val paintAccentSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(180, 83, 9)
                textSize = 10f
                isFakeBoldText = true
            }
            val paintSubHeader = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(71, 85, 105)
                textSize = 8.5f
            }
            val paintSectionTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(6, 95, 70)
                textSize = 10.5f
                isFakeBoldText = true
            }
            val paintCardBg = Paint().apply { color = Color.rgb(236, 253, 245) }
            val paintCardGoldBg = Paint().apply { color = Color.rgb(255, 251, 235) }
            val paintTableHeaderBg = Paint().apply { color = Color.rgb(6, 95, 70) }
            val paintClassBannerBg = Paint().apply { color = Color.rgb(209, 250, 229) }
            val paintRowEvenBg = Paint().apply { color = Color.rgb(248, 250, 252) }
            val paintDivider = Paint().apply {
                color = Color.rgb(203, 213, 225)
                strokeWidth = 0.8f
            }
            val paintHeaderCell = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 7.8f
                isFakeBoldText = true
            }
            val paintTextBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 23, 42)
                textSize = 8.2f
                isFakeBoldText = true
            }
            val paintTextRegular = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(51, 65, 85)
                textSize = 8f
            }
            val paintTextSmall = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(100, 116, 139)
                textSize = 7.2f
            }

            val printedStamp = SimpleDateFormat("dd MMMM yyyy, HH:mm", Locale.forLanguageTag("id-ID")).format(Date())

            fun drawPageHeader(c: Canvas, isFirstPage: Boolean): Float {
                c.drawRect(0f, 0f, pageWidth.toFloat(), 7f, paintTopBanner)
                return if (isFirstPage) {
                    c.drawText(institution.institutionName.uppercase(), 32f, 28f, paintHeaderTitle)
                    c.drawText(
                        "REKAPITULASI ABSENSI BULANAN PER KELAS (${snapshot.selectedClassScope.uppercase()})",
                        32f,
                        42f,
                        paintAccentSub
                    )
                    c.drawText(
                        "Periode: ${snapshot.monthLabel} • ${institution.address} • Dicetak: $printedStamp",
                        32f,
                        54f,
                        paintSubHeader
                    )
                    c.drawLine(32f, 62f, 563f, 62f, paintDivider)
                    72f
                } else {
                    c.drawText(
                        "${institution.institutionName} — Rekap Absensi Per Kelas (${snapshot.selectedClassScope} • ${snapshot.monthLabel}) • Hal. $currentPageNumber",
                        32f,
                        24f,
                        paintSubHeader
                    )
                    c.drawLine(32f, 30f, 563f, 30f, paintDivider)
                    42f
                }
            }

            fun drawFooter(c: Canvas) {
                val footY = 822f
                c.drawLine(32f, footY - 8f, 563f, footY - 8f, paintDivider)
                c.drawText(
                    "Laporan Resmi NISWA • Petugas: $officerName • Dicetak: $printedStamp",
                    32f,
                    footY,
                    paintTextSmall
                )
                c.drawText("Hal. $currentPageNumber", 525f, footY, paintTextSmall)
            }

            fun nextPage(): Float {
                drawFooter(canvas)
                document.finishPage(page)
                currentPageNumber++
                page = document.startPage(
                    PdfDocument.PageInfo.Builder(pageWidth, pageHeight, currentPageNumber).create()
                )
                canvas = page.canvas
                return drawPageHeader(canvas, false)
            }

            val maxY = 776f
            var y = drawPageHeader(canvas, true)

            val totH = snapshot.classSummaries.sumOf { it.hadirCount }
            val totI = snapshot.classSummaries.sumOf { it.izinCount }
            val totS = snapshot.classSummaries.sumOf { it.sakitCount }
            val totA = snapshot.classSummaries.sumOf { it.alpaCount }

            // Summary KPI boxes
            canvas.drawRoundRect(32f, y, 290f, y + 48f, 6f, 6f, paintCardBg)
            canvas.drawText("CAKUPAN LAPORAN KELAS", 40f, y + 14f, paintSectionTitle)
            canvas.drawText(
                "${snapshot.selectedClassScope} • ${snapshot.totalStudents} Santri (${snapshot.classSummaries.size} Kelas)",
                40f,
                y + 28f,
                paintTextBold
            )
            canvas.drawText(
                "Rata-rata Kehadiran Bulanan: ${formatCsvPercent(snapshot.overallAverageRate)}%",
                40f,
                y + 41f,
                paintSubHeader
            )

            canvas.drawRoundRect(300f, y, 563f, y + 48f, 6f, 6f, paintCardGoldBg)
            canvas.drawText("TOTAL LOG KEHADIRAN BULAN INI", 308f, y + 14f, paintAccentSub)
            canvas.drawText("Hadir: $totH sesi", 308f, y + 28f, paintTextBold)
            canvas.drawText(
                "Izin: $totI  •  Sakit: $totS  •  Alpa: $totA",
                308f,
                y + 41f,
                paintSubHeader
            )
            y += 62f

            // Section I: Class Summaries Table
            canvas.drawText("I. RINGKASAN PERSENTASE KEHADIRAN PER KELAS (MINGGU 1 - MINGGU 4)", 32f, y, paintSectionTitle)
            y += 8f
            canvas.drawRoundRect(32f, y, 563f, y + 18f, 3f, 3f, paintTableHeaderBg)
            canvas.drawText("NO", 38f, y + 12f, paintHeaderCell)
            canvas.drawText("KELAS", 60f, y + 12f, paintHeaderCell)
            canvas.drawText("SANTRI", 190f, y + 12f, paintHeaderCell)
            canvas.drawText("M1", 238f, y + 12f, paintHeaderCell)
            canvas.drawText("M2", 276f, y + 12f, paintHeaderCell)
            canvas.drawText("M3", 314f, y + 12f, paintHeaderCell)
            canvas.drawText("M4", 352f, y + 12f, paintHeaderCell)
            canvas.drawText("RATA2", 392f, y + 12f, paintHeaderCell)
            canvas.drawText("HADIR", 442f, y + 12f, paintHeaderCell)
            canvas.drawText("I / S / A", 495f, y + 12f, paintHeaderCell)
            y += 20f

            snapshot.classSummaries.forEachIndexed { idx, row ->
                if (y + 18f > maxY) {
                    y = nextPage()
                }
                if (idx % 2 == 1) {
                    canvas.drawRect(32f, y - 2f, 563f, y + 14f, paintRowEvenBg)
                }
                val clsLabel = if (row.className.length > 23) row.className.take(21) + ".." else row.className
                canvas.drawText("${idx + 1}", 38f, y + 10f, paintTextRegular)
                canvas.drawText(clsLabel, 60f, y + 10f, paintTextBold)
                canvas.drawText("${row.totalStudents}", 196f, y + 10f, paintTextRegular)
                canvas.drawText("${formatCsvPercent(row.week1Rate)}%", 234f, y + 10f, paintTextRegular)
                canvas.drawText("${formatCsvPercent(row.week2Rate)}%", 272f, y + 10f, paintTextRegular)
                canvas.drawText("${formatCsvPercent(row.week3Rate)}%", 310f, y + 10f, paintTextRegular)
                canvas.drawText("${formatCsvPercent(row.week4Rate)}%", 348f, y + 10f, paintTextRegular)
                canvas.drawText("${formatCsvPercent(row.averageRate)}%", 390f, y + 10f, paintTextBold)
                canvas.drawText("${row.hadirCount}", 446f, y + 10f, paintTextBold)
                canvas.drawText("${row.izinCount}/${row.sakitCount}/${row.alpaCount}", 495f, y + 10f, paintTextRegular)
                y += 16f
                canvas.drawLine(32f, y - 2f, 563f, y - 2f, paintDivider)
            }

            y += 16f

            fun drawStudentTableColumnsHeader(c: Canvas, topY: Float): Float {
                c.drawRoundRect(32f, topY, 563f, topY + 18f, 3f, 3f, paintTableHeaderBg)
                c.drawText("NO", 38f, topY + 12f, paintHeaderCell)
                c.drawText("NIS", 60f, topY + 12f, paintHeaderCell)
                c.drawText("NAMA SANTRI", 118f, topY + 12f, paintHeaderCell)
                c.drawText("KAMAR", 252f, topY + 12f, paintHeaderCell)
                c.drawText("JAMAAH (H/A)", 328f, topY + 12f, paintHeaderCell)
                c.drawText("MADIN/KEG (H/A)", 402f, topY + 12f, paintHeaderCell)
                c.drawText("S / I / A", 482f, topY + 12f, paintHeaderCell)
                c.drawText("% HADIR", 525f, topY + 12f, paintHeaderCell)
                return topY + 20f
            }

            if (y + 52f > maxY) {
                y = nextPage()
            }
            canvas.drawText("II. RINCIAN PRESENSI BULANAN SANTRI PER KELAS", 32f, y, paintSectionTitle)
            y += 8f
            y = drawStudentTableColumnsHeader(canvas, y)

            val groupedStudents = snapshot.studentRows.groupBy { it.className }
            if (groupedStudents.isEmpty()) {
                canvas.drawText("Belum ada data santri pada kelas yang dipilih.", 40f, y + 14f, paintSubHeader)
                y += 24f
            } else {
                var globalIndex = 0
                groupedStudents.forEach { (className, rows) ->
                    if (y + 36f > maxY) {
                        y = nextPage()
                        y = drawStudentTableColumnsHeader(canvas, y)
                    }
                    val classSummary = snapshot.classSummaries.find { it.className == className }
                    val classRateStr = formatCsvPercent(classSummary?.averageRate ?: 0f)
                    canvas.drawRect(32f, y - 1f, 563f, y + 15f, paintClassBannerBg)
                    canvas.drawText(
                        "${className.uppercase()}  •  ${rows.size} Santri  •  Rata-Rata Kelas: $classRateStr%",
                        38f,
                        y + 10f,
                        paintTextBold
                    )
                    y += 17f

                    rows.forEachIndexed { localIdx, stRow ->
                        if (y + 18f > maxY) {
                            y = nextPage()
                            y = drawStudentTableColumnsHeader(canvas, y)
                        }
                        globalIndex++
                        if (localIdx % 2 == 1) {
                            canvas.drawRect(32f, y - 2f, 563f, y + 14f, paintRowEvenBg)
                        }
                        val truncName = if (stRow.fullName.length > 23) stRow.fullName.take(21) + ".." else stRow.fullName
                        val truncRoom = if (stRow.roomName.length > 13) stRow.roomName.take(11) + ".." else stRow.roomName
                        canvas.drawText("$globalIndex", 38f, y + 10f, paintTextRegular)
                        canvas.drawText(stRow.nis.take(10), 60f, y + 10f, paintTextRegular)
                        canvas.drawText(truncName, 118f, y + 10f, paintTextBold)
                        canvas.drawText(truncRoom, 252f, y + 10f, paintTextRegular)
                        canvas.drawText("${stRow.jamaahHadir}H / ${stRow.jamaahAbsen}A", 332f, y + 10f, paintTextRegular)
                        canvas.drawText("${stRow.madinKegiatanHadir}H / ${stRow.madinKegiatanAbsen}A", 412f, y + 10f, paintTextRegular)
                        canvas.drawText("${stRow.sakitCount}/${stRow.izinCount}/${stRow.alpaCount}", 486f, y + 10f, paintTextRegular)
                        canvas.drawText("${stRow.attendancePercent}%", 530f, y + 10f, paintTextBold)
                        y += 16f
                        canvas.drawLine(32f, y - 2f, 563f, y - 2f, paintDivider)
                    }
                    y += 4f
                }
            }

            if (y + 80f > maxY) {
                y = nextPage()
            } else {
                y += 14f
            }

            canvas.drawText("PENGESAHAN LAPORAN REKAPITULASI ABSENSI BULANAN", 32f, y, paintSectionTitle)
            val sigLeftX = 48f
            val sigRightX = 365f
            val namesY = y + 48f

            canvas.drawText("Koordinator Keamanan & Presensi,", sigLeftX, y + 15f, paintSubHeader)
            canvas.drawText("Mengetahui, Pengasuh Pesantren,", sigRightX, y + 15f, paintSubHeader)
            canvas.drawText("($officerName)", sigLeftX, namesY, paintTextBold)
            canvas.drawText("(${institution.leaderName})", sigRightX, namesY, paintTextBold)
            canvas.drawText("Pengurus Presensi ${institution.institutionName}", sigLeftX, namesY + 11f, paintTextSmall)
            canvas.drawText("Pimpinan ${institution.institutionName}", sigRightX, namesY + 11f, paintTextSmall)

            drawFooter(canvas)
            document.finishPage(page)

            val rawBaseName = "Rekap_Absensi_${snapshot.selectedClassScope}_${snapshot.monthLabel}"
            val fileName = PdfReportGenerator.safeExportFileName(rawBaseName, "pdf")
            val targetDir = PdfReportGenerator.resolveWritablePdfDirectory(context, "laporan_presensi_kelas")
            val pdfFile = File(targetDir, fileName)
            FileOutputStream(pdfFile).use { out ->
                document.writeTo(out)
                out.flush()
            }
            document.close()

            val downloadPath = PdfReportGenerator.saveFileToPublicDownloads(
                context = context,
                sourceFile = pdfFile,
                displayFileName = fileName,
                mimeType = "application/pdf",
                subFolder = DOWNLOAD_SUBFOLDER
            )

            AttendanceRecapExportResult(
                file = pdfFile,
                downloadDisplayPath = downloadPath,
                fileName = fileName,
                mimeType = "application/pdf",
                snapshot = snapshot
            )
        } catch (t: Throwable) {
            if (com.example.BuildConfig.DEBUG) t.printStackTrace()
            null
        }
    }
}
