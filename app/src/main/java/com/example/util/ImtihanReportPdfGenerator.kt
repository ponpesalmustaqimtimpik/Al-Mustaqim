package com.example.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.DisciplineActivityRecapAggregator
import com.example.data.model.DisciplineViolationItem
import com.example.data.model.InstitutionSettings
import com.example.data.model.MadinAttendanceRecord
import com.example.data.model.MadinClassConfig
import com.example.data.model.MadinScoreRecord
import com.example.data.model.MasterKitab
import com.example.data.model.Student
import com.example.ui.components.WaMessageTemplateStore
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Satu baris mata pelajaran / kitab kuning pada Rapor Hasil Imtihan Madrasah Diniyah.
 * Nilai bernilai null apabila belum diinput oleh pengampu (tidak pernah mengisi angka palsu).
 */
data class ImtihanSubjectRow(
    val no: Int,
    val fan: String,
    val kitabTitle: String,
    val teacherName: String,
    val dailyScore: Int?,
    val examScore: Int?,
    val finalScore: Int?,
    val predikat: String,
    val notes: String,
    val kitabId: String = ""
)

data class ImtihanAttendanceBreakdown(
    val hadir: Int = 0,
    val sakit: Int = 0,
    val izin: Int = 0,
    val alpa: Int = 0
) {
    val total: Int get() = hadir + sakit + izin + alpa
    val presentPercent: Int
        get() = if (total == 0) 100 else ((hadir * 100f) / total).roundToInt().coerceIn(0, 100)
}

data class ImtihanAttendanceSummary(
    val jamaah: ImtihanAttendanceBreakdown,
    val madin: ImtihanAttendanceBreakdown,
    val activeTakziranCount: Int,
    val completedTakziranCount: Int,
    val totalActivePoints: Int = 0
)

data class ImtihanManualOverride(
    val semester: String? = null,
    val academicYear: String? = null,
    val waliKelas: String? = null,
    val teacherNote: String? = null,
    val decisionLabel: String? = null,
    val manualRankInClass: Int? = null,
    val customRows: List<ImtihanSubjectRow>? = null,
    val jamaahAttendance: ImtihanAttendanceBreakdown? = null,
    val madinAttendance: ImtihanAttendanceBreakdown? = null
)

data class ImtihanStudentSummary(
    val student: Student,
    val className: String,
    val waliKelas: String,
    val semester: String,
    val academicYear: String,
    val imtihanSchedule: String,
    val rows: List<ImtihanSubjectRow>,
    val scoredSubjectCount: Int,
    val totalScore: Int,
    val averageScore: Double,
    val overallPredikat: String,
    val rankInClass: Int,
    val totalStudentsInClass: Int,
    val attendance: ImtihanAttendanceSummary,
    val teacherNote: String,
    val decisionLabel: String
)

/**
 * Generator PDF tunggal Rapor Hasil Imtihan Madrasah Diniyah (perorangan & satu kelas + leger).
 */
object ImtihanReportPdfGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 34f

    fun calculateFinalScore(dailyScore: Int, examScore: Int): Int =
        (dailyScore.coerceIn(0, 100) * 0.40f + examScore.coerceIn(0, 100) * 0.60f).roundToInt()

    fun resolveImtihanPredicate(score: Int): String = when {
        score >= 90 -> "Mumtaz (A)"
        score >= 80 -> "Jayyid Jiddan (B+)"
        score >= 70 -> "Jayyid (B)"
        score >= 60 -> "Maqbul (C)"
        else -> "Rasib (D)"
    }

    private fun normalizeClassName(raw: String): String =
        raw.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

    fun matchesStudentClass(student: Student, classConfig: MadinClassConfig): Boolean {
        val cfgName = normalizeClassName(classConfig.className)
        val stName = normalizeClassName(student.className)
        return student.classId.equals(classConfig.id, ignoreCase = true) ||
            (cfgName.isNotBlank() && (
                stName == cfgName ||
                    stName.startsWith(cfgName) ||
                    cfgName.startsWith(stName)
                ))
    }

    fun resolveClassConfigForStudent(
        student: Student,
        madinClassConfigs: List<MadinClassConfig>
    ): MadinClassConfig? {
        return madinClassConfigs.firstOrNull { matchesStudentClass(student, it) }
    }

    fun resolveClassKitabs(
        className: String,
        masterKitabs: List<MasterKitab>
    ): List<MasterKitab> {
        val targetNorm = normalizeClassName(className)
        if (targetNorm.isBlank()) return emptyList()
        return masterKitabs.filter { kitab ->
            val kClass = normalizeClassName(kitab.targetClass)
            kClass == targetNorm ||
                kClass == "semua kelas" ||
                (kClass.isNotBlank() && (targetNorm.startsWith(kClass) || kClass.startsWith(targetNorm)))
        }
    }

    private fun computeBreakdown(statuses: List<AttendanceStatus>): ImtihanAttendanceBreakdown {
        return ImtihanAttendanceBreakdown(
            hadir = statuses.count { it == AttendanceStatus.HADIR || it == AttendanceStatus.TERLAMBAT },
            sakit = statuses.count { it == AttendanceStatus.SAKIT },
            izin = statuses.count { it == AttendanceStatus.IZIN },
            alpa = statuses.count { it == AttendanceStatus.ALPA }
        )
    }

    /**
     * Menghitung nilai, rata-rata, predikat, peringkat kelas, absensi Jamaah & Madin, serta takziran per santri.
     */
    fun computeClassImtihanRankings(
        classStudents: List<Student>,
        allMadinScores: List<MadinScoreRecord>,
        masterKitabs: List<MasterKitab> = emptyList(),
        madinClassConfigs: List<MadinClassConfig> = emptyList(),
        attendanceRecords: List<AttendanceRecord> = emptyList(),
        madinAttendanceRecords: List<MadinAttendanceRecord> = emptyList(),
        disciplineViolations: List<DisciplineViolationItem> = emptyList(),
        imtihanSchedule: String = WaMessageTemplateStore.DEFAULT_IMTIHAN_SCHEDULE,
        semesterOverride: String? = null,
        academicYearOverride: String? = null
    ): List<ImtihanStudentSummary> {
        if (classStudents.isEmpty()) return emptyList()

        val rawSummaries = classStudents.map { student ->
            val classCfg = resolveClassConfigForStudent(student, madinClassConfigs)
            val resolvedClassName = classCfg?.className?.takeIf { it.isNotBlank() }
                ?: student.className.ifBlank { "Madrasah Diniyah" }
            val waliKelas = classCfg?.waliKelasName?.takeIf { it.isNotBlank() }
                ?: classCfg?.session1Teacher?.takeIf { it.isNotBlank() }
                ?: "Wali Kelas Madin"

            val studentScores = allMadinScores
                .filter { it.studentId == student.id }
                .sortedByDescending { it.updatedAt }
                .distinctBy { it.kitabId.ifBlank { it.kitabTitle.lowercase(Locale.ROOT) } }

            val semester = semesterOverride?.takeIf { it.isNotBlank() }
                ?: studentScores.firstOrNull()?.semester?.takeIf { it.isNotBlank() }
                ?: "Semester 1"
            val academicYear = academicYearOverride?.takeIf { it.isNotBlank() }
                ?: studentScores.firstOrNull()?.academicYear?.takeIf { it.isNotBlank() }
                ?: "2026/2027"

            val scoreByKitabId = studentScores.associateBy { it.kitabId }
            val scoreByTitle = studentScores.associateBy { it.kitabTitle.trim().lowercase(Locale.ROOT) }
            val usedScoreIds = mutableSetOf<String>()

            val rows = mutableListOf<ImtihanSubjectRow>()
            val classKitabs = resolveClassKitabs(resolvedClassName, masterKitabs)

            classKitabs.forEach { kitab ->
                val matched = scoreByKitabId[kitab.id]
                    ?: scoreByTitle[kitab.title.trim().lowercase(Locale.ROOT)]
                if (matched != null) {
                    usedScoreIds.add(matched.id)
                    rows.add(
                        ImtihanSubjectRow(
                            no = rows.size + 1,
                            fan = matched.kitabCategory.ifBlank { kitab.category },
                            kitabTitle = matched.kitabTitle.ifBlank { kitab.title },
                            teacherName = matched.teacherName.ifBlank { waliKelas },
                            dailyScore = matched.dailyScore,
                            examScore = matched.examScore,
                            finalScore = matched.finalScore,
                            predikat = resolveImtihanPredicate(matched.finalScore),
                            notes = matched.notes,
                            kitabId = matched.kitabId.ifBlank { kitab.id }
                        )
                    )
                } else {
                    rows.add(
                        ImtihanSubjectRow(
                            no = rows.size + 1,
                            fan = kitab.category.ifBlank { "Diniyah" },
                            kitabTitle = kitab.title,
                            teacherName = classCfg?.session1Teacher?.ifBlank { waliKelas } ?: waliKelas,
                            dailyScore = null,
                            examScore = null,
                            finalScore = null,
                            predikat = "Belum Dinilai",
                            notes = "-",
                            kitabId = kitab.id
                        )
                    )
                }
            }

            studentScores.filter { it.id !in usedScoreIds }.forEach { extra ->
                rows.add(
                    ImtihanSubjectRow(
                        no = rows.size + 1,
                        fan = extra.kitabCategory.ifBlank { "Diniyah" },
                        kitabTitle = extra.kitabTitle,
                        teacherName = extra.teacherName.ifBlank { waliKelas },
                        dailyScore = extra.dailyScore,
                        examScore = extra.examScore,
                        finalScore = extra.finalScore,
                        predikat = resolveImtihanPredicate(extra.finalScore),
                        notes = extra.notes,
                        kitabId = extra.kitabId
                    )
                )
            }

            val scoredRows = rows.mapNotNull { it.finalScore }
            val totalScore = scoredRows.sum()
            val averageScore = if (scoredRows.isNotEmpty()) {
                totalScore.toDouble() / scoredRows.size
            } else {
                0.0
            }
            val overallPredikat = if (scoredRows.isNotEmpty()) {
                resolveImtihanPredicate(averageScore.roundToInt())
            } else {
                "Belum Dinilai"
            }

            // Rekap otomatis per santri: Absensi Jamaah & Absensi Madin terpisah
            val stGeneralAtt = attendanceRecords.filter { it.studentId == student.id }
            val stMadinAtt = madinAttendanceRecords.filter { it.studentId == student.id }
            val jamaahBreakdown = computeBreakdown(stGeneralAtt.map { it.status })
            val madinBreakdown = computeBreakdown(stMadinAtt.map { it.status })

            val discRecap = DisciplineActivityRecapAggregator.aggregateForStudent(
                studentId = student.id,
                studentName = student.fullName,
                className = resolvedClassName,
                roomName = student.roomName,
                violations = disciplineViolations,
                attendanceRecords = stGeneralAtt,
                madinAttendanceRecords = stMadinAtt
            )

            val attendanceSummary = ImtihanAttendanceSummary(
                jamaah = jamaahBreakdown,
                madin = madinBreakdown,
                activeTakziranCount = discRecap.totalActiveCount,
                completedTakziranCount = discRecap.totalCompletedCount,
                totalActivePoints = discRecap.totalActivePoints
            )

            val latestTeacherNote = studentScores
                .firstOrNull { it.notes.isNotBlank() }?.notes
                ?: when {
                    scoredRows.isEmpty() -> "Nilai imtihan dalam proses rekap wali kelas."
                    averageScore >= 90.0 -> "Capaian sangat baik (Mumtaz). Pertahankan muthola'ah dan adab."
                    averageScore >= 80.0 -> "Capaian baik. Tingkatkan ketekunan musyawarah kitab kuning."
                    averageScore >= 70.0 -> "Tuntas. Perkuat muroja'ah hafalan matan dan kaidah."
                    averageScore >= 60.0 -> "Tuntas. Perlu pendampingan belajar lebih intensif."
                    else -> "Perlu bimbingan tambahan dan pengulangan materi (remidi)."
                }

            val decisionLabel = when {
                scoredRows.isEmpty() -> "PROSES PENILAIAN"
                averageScore >= 60.0 -> "LULUS / TUNTAS"
                else -> "PERLU BIMBINGAN"
            }

            ImtihanStudentSummary(
                student = student,
                className = resolvedClassName,
                waliKelas = waliKelas,
                semester = semester,
                academicYear = academicYear,
                imtihanSchedule = imtihanSchedule.ifBlank { WaMessageTemplateStore.DEFAULT_IMTIHAN_SCHEDULE },
                rows = rows,
                scoredSubjectCount = scoredRows.size,
                totalScore = totalScore,
                averageScore = averageScore,
                overallPredikat = overallPredikat,
                rankInClass = 0,
                totalStudentsInClass = classStudents.size,
                attendance = attendanceSummary,
                teacherNote = latestTeacherNote,
                decisionLabel = decisionLabel
            )
        }

        val sorted = rawSummaries.sortedWith(
            compareByDescending<ImtihanStudentSummary> { it.scoredSubjectCount > 0 }
                .thenByDescending { (it.averageScore * 100).roundToInt() }
                .thenByDescending { it.totalScore }
                .thenBy { it.student.fullName.lowercase(Locale.ROOT) }
        )

        var lastScoreKey: Pair<Int, Int>? = null
        var currentRank = 0
        return sorted.mapIndexed { idx, summary ->
            if (summary.scoredSubjectCount == 0) {
                summary.copy(rankInClass = 0)
            } else {
                val key = (summary.averageScore * 100).roundToInt() to summary.totalScore
                if (key != lastScoreKey) {
                    currentRank = idx + 1
                    lastScoreKey = key
                }
                summary.copy(rankInClass = currentRank)
            }
        }
    }

    fun buildStudentImtihanSummary(
        student: Student,
        allStudents: List<Student>,
        allMadinScores: List<MadinScoreRecord>,
        masterKitabs: List<MasterKitab> = emptyList(),
        madinClassConfigs: List<MadinClassConfig> = emptyList(),
        attendanceRecords: List<AttendanceRecord> = emptyList(),
        madinAttendanceRecords: List<MadinAttendanceRecord> = emptyList(),
        disciplineViolations: List<DisciplineViolationItem> = emptyList(),
        imtihanSchedule: String = WaMessageTemplateStore.DEFAULT_IMTIHAN_SCHEDULE,
        semesterOverride: String? = null,
        academicYearOverride: String? = null,
        manualOverride: ImtihanManualOverride? = null
    ): ImtihanStudentSummary {
        val classCfg = resolveClassConfigForStudent(student, madinClassConfigs)
        val peers = allStudents.filter { candidate ->
            if (classCfg != null) {
                matchesStudentClass(candidate, classCfg)
            } else {
                normalizeClassName(candidate.className) == normalizeClassName(student.className)
            }
        }.let { list ->
            if (list.any { it.id == student.id }) list else list + student
        }

        val rankedPeers = computeClassImtihanRankings(
            classStudents = peers,
            allMadinScores = allMadinScores,
            masterKitabs = masterKitabs,
            madinClassConfigs = madinClassConfigs,
            attendanceRecords = attendanceRecords,
            madinAttendanceRecords = madinAttendanceRecords,
            disciplineViolations = disciplineViolations,
            imtihanSchedule = imtihanSchedule,
            semesterOverride = manualOverride?.semester?.takeIf { it.isNotBlank() } ?: semesterOverride,
            academicYearOverride = manualOverride?.academicYear?.takeIf { it.isNotBlank() } ?: academicYearOverride
        )
        val base = rankedPeers.first { it.student.id == student.id }
        if (manualOverride == null) return base

        val normalizedRows = manualOverride.customRows?.mapIndexed { idx, row ->
            val d = row.dailyScore?.coerceIn(0, 100)
            val e = row.examScore?.coerceIn(0, 100)
            val f = when {
                d != null && e != null -> calculateFinalScore(d, e)
                row.finalScore != null -> row.finalScore.coerceIn(0, 100)
                else -> null
            }
            row.copy(
                no = idx + 1,
                dailyScore = d,
                examScore = e,
                finalScore = f,
                predikat = f?.let { resolveImtihanPredicate(it) } ?: "Belum Dinilai"
            )
        } ?: base.rows

        val scoredRows = normalizedRows.mapNotNull { it.finalScore }
        val totalScore = scoredRows.sum()
        val averageScore = if (scoredRows.isNotEmpty()) totalScore.toDouble() / scoredRows.size else 0.0
        val overallPredikat = if (scoredRows.isNotEmpty()) {
            resolveImtihanPredicate(averageScore.roundToInt())
        } else {
            "Belum Dinilai"
        }

        val updatedDecision = manualOverride.decisionLabel?.takeIf { it.isNotBlank() } ?: when {
            scoredRows.isEmpty() -> "PROSES PENILAIAN"
            averageScore >= 60.0 -> "LULUS / TUNTAS"
            else -> "PERLU BIMBINGAN"
        }

        val resolvedRank = when {
            manualOverride.manualRankInClass != null && manualOverride.manualRankInClass > 0 ->
                manualOverride.manualRankInClass
            scoredRows.isEmpty() -> 0
            manualOverride.customRows != null -> {
                val otherPeers = rankedPeers.filter { it.student.id != student.id }
                val candidateKey = (averageScore * 100).roundToInt() to totalScore
                val betterPeersCount = otherPeers.count { peer ->
                    peer.scoredSubjectCount > 0 && (
                        (peer.averageScore * 100).roundToInt() > candidateKey.first ||
                            ((peer.averageScore * 100).roundToInt() == candidateKey.first && peer.totalScore > candidateKey.second)
                        )
                }
                betterPeersCount + 1
            }
            else -> base.rankInClass
        }

        val updatedAttendance = base.attendance.copy(
            jamaah = manualOverride.jamaahAttendance ?: base.attendance.jamaah,
            madin = manualOverride.madinAttendance ?: base.attendance.madin
        )

        return base.copy(
            waliKelas = manualOverride.waliKelas?.takeIf { it.isNotBlank() } ?: base.waliKelas,
            semester = manualOverride.semester?.takeIf { it.isNotBlank() } ?: base.semester,
            academicYear = manualOverride.academicYear?.takeIf { it.isNotBlank() } ?: base.academicYear,
            rows = normalizedRows,
            scoredSubjectCount = scoredRows.size,
            totalScore = totalScore,
            averageScore = averageScore,
            overallPredikat = overallPredikat,
            rankInClass = resolvedRank,
            attendance = updatedAttendance,
            teacherNote = manualOverride.teacherNote?.takeIf { it.isNotBlank() } ?: base.teacherNote,
            decisionLabel = updatedDecision
        )
    }

    // =========================================================================
    // PEMBUATAN DOKUMEN PDF RAPOR IMTIHAN (PERORANGAN & SATU KELAS + LEGER)
    // =========================================================================

    fun generateStudentImtihanReportPdf(
        context: Context,
        student: Student,
        allStudents: List<Student>,
        allMadinScores: List<MadinScoreRecord>,
        masterKitabs: List<MasterKitab> = emptyList(),
        madinClassConfigs: List<MadinClassConfig> = emptyList(),
        attendanceRecords: List<AttendanceRecord> = emptyList(),
        madinAttendanceRecords: List<MadinAttendanceRecord> = emptyList(),
        disciplineViolations: List<DisciplineViolationItem> = emptyList(),
        institution: InstitutionSettings = InstitutionSettings(),
        semesterOverride: String? = null,
        academicYearOverride: String? = null,
        manualOverride: ImtihanManualOverride? = null
    ): File? {
        return try {
            val schedule = WaMessageTemplateStore.getImtihanSchedule(context)
            val summary = buildStudentImtihanSummary(
                student = student,
                allStudents = allStudents,
                allMadinScores = allMadinScores,
                masterKitabs = masterKitabs,
                madinClassConfigs = madinClassConfigs,
                attendanceRecords = attendanceRecords,
                madinAttendanceRecords = madinAttendanceRecords,
                disciplineViolations = disciplineViolations,
                imtihanSchedule = schedule,
                semesterOverride = semesterOverride,
                academicYearOverride = academicYearOverride,
                manualOverride = manualOverride
            )

            val document = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
            val page = document.startPage(pageInfo)
            drawStudentImtihanPage(page.canvas, summary, institution)
            document.finishPage(page)

            val fileName = PdfReportGenerator.safePdfFileName(
                "Rapor_Imtihan_${student.nis.ifBlank { student.id }}_${student.fullName}"
            )
            savePdfDocument(context, document, fileName)
        } catch (t: Throwable) {
            if (com.example.BuildConfig.DEBUG) t.printStackTrace()
            null
        }
    }

    fun generateClassImtihanReportsPdf(
        context: Context,
        className: String,
        classStudents: List<Student>,
        allMadinScores: List<MadinScoreRecord>,
        masterKitabs: List<MasterKitab> = emptyList(),
        madinClassConfigs: List<MadinClassConfig> = emptyList(),
        attendanceRecords: List<AttendanceRecord> = emptyList(),
        madinAttendanceRecords: List<MadinAttendanceRecord> = emptyList(),
        disciplineViolations: List<DisciplineViolationItem> = emptyList(),
        institution: InstitutionSettings = InstitutionSettings(),
        semesterOverride: String? = null,
        academicYearOverride: String? = null
    ): File? {
        if (classStudents.isEmpty()) return null
        return try {
            val schedule = WaMessageTemplateStore.getImtihanSchedule(context)
            val rankedList = computeClassImtihanRankings(
                classStudents = classStudents,
                allMadinScores = allMadinScores,
                masterKitabs = masterKitabs,
                madinClassConfigs = madinClassConfigs,
                attendanceRecords = attendanceRecords,
                madinAttendanceRecords = madinAttendanceRecords,
                disciplineViolations = disciplineViolations,
                imtihanSchedule = schedule,
                semesterOverride = semesterOverride,
                academicYearOverride = academicYearOverride
            )

            val document = PdfDocument()
            var pageNo = 1

            // Halaman 1: Leger Rekap Nilai Imtihan Kelas
            val legerPageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNo++).create()
            val legerPage = document.startPage(legerPageInfo)
            drawClassLegerPage(legerPage.canvas, className, schedule, rankedList, institution)
            document.finishPage(legerPage)

            // Halaman 2..N: Rapor Imtihan per santri
            rankedList.forEach { summary ->
                val pInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNo++).create()
                val p = document.startPage(pInfo)
                drawStudentImtihanPage(p.canvas, summary, institution)
                document.finishPage(p)
            }

            val fileName = PdfReportGenerator.safePdfFileName("Rapor_Imtihan_Kelas_$className")
            savePdfDocument(context, document, fileName)
        } catch (t: Throwable) {
            if (com.example.BuildConfig.DEBUG) t.printStackTrace()
            null
        }
    }

    fun shareImtihanReportViaWhatsApp(
        context: Context,
        summary: ImtihanStudentSummary,
        pdfFile: File,
        institution: InstitutionSettings = InstitutionSettings()
    ): Boolean {
        val avgText = if (summary.scoredSubjectCount > 0) {
            String.format(Locale.US, "%.1f", summary.averageScore)
        } else {
            "-"
        }
        val rankText = if (summary.rankInClass > 0) {
            "Peringkat ${summary.rankInClass} dari ${summary.totalStudentsInClass}"
        } else {
            "-"
        }
        val caption = buildString {
            appendLine("*RAPOR HASIL IMTIHAN MADRASAH DINIYAH*")
            appendLine(institution.institutionName.ifBlank { "Pondok Pesantren Al-Mustaqim Timpik" })
            appendLine("────────────────────────")
            appendLine("Assalamu'alaikum Wr. Wb.")
            appendLine("Berikut Rapor Imtihan ananda *${summary.student.fullName}* (${summary.className}):")
            appendLine("• Rata-Rata: *$avgText* (${summary.overallPredikat})")
            appendLine("• Peringkat: *$rankText*")
            appendLine("• Jamaah: Hadir ${summary.attendance.jamaah.hadir} (${summary.attendance.jamaah.presentPercent}%)")
            appendLine("• Madin: Hadir ${summary.attendance.madin.hadir} (${summary.attendance.madin.presentPercent}%)")
            appendLine("• Takziran Aktif: ${summary.attendance.activeTakziranCount}")
            append("Jazakumullahu Khairan Katsiran. Wassalamu'alaikum Wr. Wb.")
        }
        return PdfReportGenerator.sharePdfToWhatsApp(
            context = context,
            file = pdfFile,
            title = "Rapor Imtihan ${summary.student.fullName}",
            extraText = caption
        )
    }

    private fun savePdfDocument(context: Context, document: PdfDocument, fileName: String): File? {
        val dir = PdfReportGenerator.resolveWritablePdfDirectory(context, "rapor_imtihan")
        val outFile = File(dir, fileName)
        return try {
            FileOutputStream(outFile).use { fos ->
                document.writeTo(fos)
                fos.flush()
            }
            if (outFile.exists() && outFile.length() > 0L) outFile else null
        } finally {
            runCatching { document.close() }
        }
    }

    // =========================================================================
    // RENDERING CANVAS A4: RAPOR IMTIHAN PERORANGAN
    // =========================================================================

    private fun drawStudentImtihanPage(
        canvas: Canvas,
        summary: ImtihanStudentSummary,
        institution: InstitutionSettings
    ) {
        val emeraldDark = Color.rgb(6, 78, 59)
        val emeraldMid = Color.rgb(16, 128, 92)
        val goldAccent = Color.rgb(198, 146, 20)
        val inkPrimary = Color.rgb(24, 34, 48)
        val inkSecondary = Color.rgb(86, 100, 118)
        val borderSoft = Color.rgb(208, 218, 224)
        val tintBg = Color.rgb(244, 249, 246)
        val zebraBg = Color.rgb(249, 251, 250)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
            color = borderSoft
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkPrimary
            textSize = 9.2f
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkPrimary
            textSize = 9.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkSecondary
            textSize = 8f
        }

        val contentWidth = PAGE_WIDTH - (MARGIN_X * 2)

        // 1. KOP PESANTREN
        bgPaint.color = emeraldDark
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 72f, bgPaint)
        bgPaint.color = goldAccent
        canvas.drawRect(0f, 72f, PAGE_WIDTH.toFloat(), 76f, bgPaint)

        val kopTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val kopSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(218, 244, 232)
            textSize = 8.6f
            textAlign = Paint.Align.CENTER
        }
        val kopBadge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(253, 230, 138)
            textSize = 8.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        val centerX = PAGE_WIDTH / 2f
        canvas.drawText("MADRASAH DINIYAH TAKMILIYAH", centerX, 22f, kopBadge)
        canvas.drawText(
            institution.institutionName.ifBlank { "PONDOK PESANTREN AL-MUSTAQIM TIMPIK" }.uppercase(Locale.ROOT),
            centerX,
            40f,
            kopTitle
        )
        canvas.drawText(
            "${institution.address.ifBlank { "Timpik, Kec. Susukan, Kab. Semarang" }} • Telp: ${institution.phone.ifBlank { "-" }}",
            centerX,
            56f,
            kopSub
        )

        // 2. JUDUL RAPOR & JADWAL
        var y = 96f
        val docTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = emeraldDark
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("RAPOR HASIL IMTIHAN MADRASAH DINIYAH", centerX, y, docTitlePaint)
        y += 13f
        val docSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkSecondary
            textSize = 8.3f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            "${summary.semester} • TA ${summary.academicYear} • ${summary.imtihanSchedule}",
            centerX,
            y,
            docSubPaint
        )

        // 3. IDENTITAS SANTRI
        y += 10f
        val bioHeight = 60f
        val bioRect = RectF(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + bioHeight)
        bgPaint.color = tintBg
        canvas.drawRoundRect(bioRect, 6f, 6f, bgPaint)
        borderPaint.color = emeraldMid
        canvas.drawRoundRect(bioRect, 6f, 6f, borderPaint)
        borderPaint.color = borderSoft

        val leftX = MARGIN_X + 10f
        val leftValX = MARGIN_X + 82f
        val rightX = PAGE_WIDTH / 2f + 10f
        val rightValX = PAGE_WIDTH / 2f + 84f

        fun drawBioRow(rowY: Float, lLabel: String, lVal: String, rLabel: String, rVal: String) {
            canvas.drawText(lLabel, leftX, rowY, mutedPaint)
            canvas.drawText(": ${truncateText(lVal, 28)}", leftValX, rowY, boldPaint)
            canvas.drawText(rLabel, rightX, rowY, mutedPaint)
            canvas.drawText(": ${truncateText(rVal, 26)}", rightValX, rowY, boldPaint)
        }

        drawBioRow(y + 17f, "Nama Santri", summary.student.fullName, "Kelas Madin", summary.className)
        drawBioRow(y + 34f, "NIS", summary.student.nis.ifBlank { "-" }, "Kamar / Asrama", summary.student.roomName.ifBlank { "-" })
        drawBioRow(y + 51f, "Wali Santri", summary.student.guardianName.ifBlank { "-" }, "Wali Kelas", summary.waliKelas)

        y += bioHeight + 14f

        // 4. BAGIAN A: TABEL NILAI KITAB
        boldPaint.color = emeraldDark
        boldPaint.textSize = 9.8f
        canvas.drawText("A. CAPAIAN NILAI IMTIHAN", MARGIN_X, y, boldPaint)
        boldPaint.color = inkPrimary
        boldPaint.textSize = 8.8f
        y += 7f

        val colNo = MARGIN_X
        val colFan = MARGIN_X + 24f
        val colKitab = MARGIN_X + 102f
        val colDaily = MARGIN_X + 278f
        val colExam = MARGIN_X + 336f
        val colFinal = MARGIN_X + 394f
        val colPred = MARGIN_X + 444f
        val tableRight = MARGIN_X + contentWidth

        val headerHeight = 22f
        bgPaint.color = emeraldDark
        canvas.drawRect(MARGIN_X, y, tableRight, y + headerHeight, bgPaint)

        val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val thCenter = Paint(thPaint).apply { textAlign = Paint.Align.CENTER }

        canvas.drawText("No", colNo + 11f, y + 14f, thCenter)
        canvas.drawText("Fan", colFan + 4f, y + 14f, thPaint)
        canvas.drawText("Nama Kitab", colKitab + 4f, y + 14f, thPaint)
        canvas.drawText("Harian 40%", (colDaily + colExam) / 2f, y + 14f, thCenter)
        canvas.drawText("Imtihan 60%", (colExam + colFinal) / 2f, y + 14f, thCenter)
        canvas.drawText("Akhir", (colFinal + colPred) / 2f, y + 14f, thCenter)
        canvas.drawText("Predikat", colPred + 6f, y + 14f, thPaint)

        y += headerHeight
        val tableBodyTop = y
        val maxRows = 12
        val displayRows = summary.rows.take(maxRows)
        val rowHeight = if (displayRows.size > 9) 17f else 19f

        val cellCenter = Paint(textPaint).apply {
            textSize = 8.3f
            textAlign = Paint.Align.CENTER
        }
        val cellCenterBold = Paint(boldPaint).apply {
            textSize = 8.6f
            textAlign = Paint.Align.CENTER
        }

        if (displayRows.isEmpty()) {
            bgPaint.color = zebraBg
            canvas.drawRect(MARGIN_X, y, tableRight, y + 24f, bgPaint)
            canvas.drawRect(MARGIN_X, y, tableRight, y + 24f, borderPaint)
            mutedPaint.textAlign = Paint.Align.CENTER
            canvas.drawText("Belum ada nilai imtihan tercatat.", centerX, y + 15f, mutedPaint)
            mutedPaint.textAlign = Paint.Align.LEFT
            y += 24f
        } else {
            displayRows.forEachIndexed { idx, row ->
                if (idx % 2 == 1) {
                    bgPaint.color = zebraBg
                    canvas.drawRect(MARGIN_X, y, tableRight, y + rowHeight, bgPaint)
                }
                canvas.drawLine(MARGIN_X, y + rowHeight, tableRight, y + rowHeight, borderPaint)

                val textY = y + rowHeight * 0.68f
                canvas.drawText("${row.no}", colNo + 11f, textY, cellCenter)
                textPaint.textSize = 8.1f
                canvas.drawText(truncateText(row.fan, 14), colFan + 4f, textY, textPaint)
                canvas.drawText(truncateText(row.kitabTitle, 32), colKitab + 4f, textY, textPaint)
                canvas.drawText(row.dailyScore?.toString() ?: "-", (colDaily + colExam) / 2f, textY, cellCenter)
                canvas.drawText(row.examScore?.toString() ?: "-", (colExam + colFinal) / 2f, textY, cellCenter)

                cellCenterBold.color = when {
                    row.finalScore == null -> inkSecondary
                    row.finalScore >= 80 -> emeraldDark
                    row.finalScore >= 60 -> inkPrimary
                    else -> Color.rgb(185, 28, 28)
                }
                canvas.drawText(row.finalScore?.toString() ?: "-", (colFinal + colPred) / 2f, textY, cellCenterBold)

                textPaint.color = if (row.finalScore == null) inkSecondary else inkPrimary
                textPaint.textSize = 7.7f
                canvas.drawText(truncateText(row.predikat, 17), colPred + 5f, textY, textPaint)
                textPaint.color = inkPrimary
                y += rowHeight
            }
        }

        val verticals = listOf(MARGIN_X, colFan, colKitab, colDaily, colExam, colFinal, colPred, tableRight)
        verticals.forEach { vx ->
            canvas.drawLine(vx, tableBodyTop - headerHeight, vx, y, borderPaint)
        }

        val summaryHeight = 38f
        bgPaint.color = tintBg
        canvas.drawRect(MARGIN_X, y, tableRight, y + summaryHeight, bgPaint)
        canvas.drawRect(MARGIN_X, y, tableRight, y + summaryHeight, borderPaint)
        canvas.drawLine(MARGIN_X, y + 19f, tableRight, y + 19f, borderPaint)

        val avgDisplay = if (summary.scoredSubjectCount > 0) {
            String.format(Locale.US, "%.2f", summary.averageScore)
        } else {
            "-"
        }
        val totalDisplay = if (summary.scoredSubjectCount > 0) "${summary.totalScore}" else "-"
        val rankDisplay = if (summary.rankInClass > 0) {
            "Peringkat ${summary.rankInClass} / ${summary.totalStudentsInClass}"
        } else {
            "Belum Terperingkat"
        }

        boldPaint.textSize = 8.4f
        canvas.drawText("Jumlah (${summary.scoredSubjectCount} Kitab)", MARGIN_X + 8f, y + 13f, boldPaint)
        canvas.drawText(totalDisplay, (colFinal + colPred) / 2f, y + 13f, cellCenterBold.apply { color = emeraldDark })
        canvas.drawText(truncateText(summary.decisionLabel, 18), colPred + 5f, y + 13f, boldPaint.apply { textSize = 7.5f; color = emeraldDark })

        boldPaint.textSize = 8.4f
        boldPaint.color = inkPrimary
        canvas.drawText("Rata-Rata & Peringkat (${summary.overallPredikat})", MARGIN_X + 8f, y + 32f, boldPaint)
        canvas.drawText(avgDisplay, (colFinal + colPred) / 2f, y + 32f, cellCenterBold.apply { color = emeraldDark })
        canvas.drawText(truncateText(rankDisplay, 22), colPred + 5f, y + 32f, boldPaint.apply { textSize = 7.5f; color = inkPrimary })

        y += summaryHeight + 13f

        // 5. BAGIAN B: ABSENSI JAMAAH, ABSENSI MADIN & TAKZIRAN (3 KARTU SEJAJAR)
        boldPaint.color = emeraldDark
        boldPaint.textSize = 9.8f
        canvas.drawText("B. ABSENSI JAMAAH, MADIN & TAKZIRAN", MARGIN_X, y, boldPaint)
        boldPaint.color = inkPrimary
        y += 7f

        val colGap = 8f
        val cardW = (contentWidth - (colGap * 2)) / 3f
        val boxH = 58f

        fun drawAttendanceCard(left: Float, title: String, data: ImtihanAttendanceBreakdown) {
            val rect = RectF(left, y, left + cardW, y + boxH)
            bgPaint.color = Color.WHITE
            canvas.drawRoundRect(rect, 5f, 5f, bgPaint)
            canvas.drawRoundRect(rect, 5f, 5f, borderPaint)
            boldPaint.textSize = 8.1f
            boldPaint.color = emeraldDark
            canvas.drawText(title, left + 8f, y + 14f, boldPaint)
            textPaint.textSize = 7.9f
            textPaint.color = inkPrimary
            canvas.drawText("Hadir: ${data.hadir}", left + 8f, y + 29f, textPaint)
            canvas.drawText("Sakit: ${data.sakit}", left + 88f, y + 29f, textPaint)
            canvas.drawText("Izin : ${data.izin}", left + 8f, y + 41f, textPaint)
            canvas.drawText("Alpa : ${data.alpa}", left + 88f, y + 41f, textPaint)
            boldPaint.textSize = 7.8f
            boldPaint.color = inkPrimary
            canvas.drawText("Kehadiran: ${data.presentPercent}%", left + 8f, y + 53f, boldPaint)
        }

        drawAttendanceCard(MARGIN_X, "Absensi Jamaah", summary.attendance.jamaah)
        drawAttendanceCard(MARGIN_X + cardW + colGap, "Absensi Madin", summary.attendance.madin)

        val discLeft = MARGIN_X + (cardW + colGap) * 2
        val discRect = RectF(discLeft, y, tableRight, y + boxH)
        bgPaint.color = Color.WHITE
        canvas.drawRoundRect(discRect, 5f, 5f, bgPaint)
        canvas.drawRoundRect(discRect, 5f, 5f, borderPaint)
        boldPaint.textSize = 8.1f
        boldPaint.color = emeraldDark
        canvas.drawText("Takziran & Pembinaan", discLeft + 8f, y + 14f, boldPaint)
        textPaint.textSize = 7.9f
        textPaint.color = inkPrimary
        val statusDisiplin = if (summary.attendance.activeTakziranCount == 0) "Tertib" else "${summary.attendance.activeTakziranCount} Aktif"
        canvas.drawText("Status : $statusDisiplin", discLeft + 8f, y + 29f, textPaint)
        canvas.drawText("Tuntas : ${summary.attendance.completedTakziranCount} catatan", discLeft + 8f, y + 41f, textPaint)
        canvas.drawText("Poin   : ${summary.attendance.totalActivePoints} poin aktif", discLeft + 8f, y + 53f, textPaint)

        y += boxH + 13f

        // 6. BAGIAN C: CATATAN WALI KELAS
        boldPaint.color = emeraldDark
        boldPaint.textSize = 9.8f
        canvas.drawText("C. CATATAN WALI KELAS", MARGIN_X, y, boldPaint)
        boldPaint.color = inkPrimary
        y += 7f

        val noteH = 44f
        val noteRect = RectF(MARGIN_X, y, tableRight, y + noteH)
        bgPaint.color = tintBg
        canvas.drawRoundRect(noteRect, 5f, 5f, bgPaint)
        canvas.drawRoundRect(noteRect, 5f, 5f, borderPaint)

        val wrappedLines = wrapText(summary.teacherNote, 90).take(3)
        textPaint.textSize = 8.3f
        wrappedLines.forEachIndexed { lineIdx, line ->
            canvas.drawText(line, MARGIN_X + 10f, y + 15f + (lineIdx * 13f), textPaint)
        }

        // 7. BAGIAN D: TANDA TANGAN 3 KOLOM
        val sigTop = maxOf(y + noteH + 18f, 692f)
        val todayStr = SimpleDateFormat("dd MMMM yyyy", Locale.forLanguageTag("id-ID")).format(Date())
        mutedPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("Timpik, $todayStr", tableRight, sigTop - 6f, mutedPaint)
        mutedPaint.textAlign = Paint.Align.LEFT

        val colW = contentWidth / 3f
        val c1 = MARGIN_X + colW * 0.5f
        val c2 = MARGIN_X + colW * 1.5f
        val c3 = MARGIN_X + colW * 2.5f

        val sigLabel = Paint(mutedPaint).apply { textAlign = Paint.Align.CENTER; textSize = 8f }
        val sigName = Paint(boldPaint).apply { textAlign = Paint.Align.CENTER; textSize = 8.3f }

        canvas.drawText("Mengetahui,", c1, sigTop + 8f, sigLabel)
        canvas.drawText("Wali Santri", c1, sigTop + 19f, sigLabel)
        canvas.drawText(truncateText(summary.student.guardianName.ifBlank { "( ........................ )" }, 24), c1, sigTop + 66f, sigName)
        canvas.drawLine(c1 - 60f, sigTop + 70f, c1 + 60f, sigTop + 70f, borderPaint)

        canvas.drawText("Wali Kelas Madin,", c2, sigTop + 8f, sigLabel)
        canvas.drawText(truncateText(summary.className, 24), c2, sigTop + 19f, sigLabel)
        canvas.drawText(truncateText(summary.waliKelas, 24), c2, sigTop + 66f, sigName)
        canvas.drawLine(c2 - 60f, sigTop + 70f, c2 + 60f, sigTop + 70f, borderPaint)

        canvas.drawText("Mengetahui,", c3, sigTop + 8f, sigLabel)
        canvas.drawText("Pengasuh Pondok Pesantren", c3, sigTop + 19f, sigLabel)
        canvas.drawText(truncateText(institution.leaderName.ifBlank { "Pengasuh Pondok" }, 26), c3, sigTop + 66f, sigName)
        canvas.drawLine(c3 - 64f, sigTop + 70f, c3 + 64f, sigTop + 70f, borderPaint)

        // Footer
        val footerY = PAGE_HEIGHT - 18f
        canvas.drawLine(MARGIN_X, footerY - 10f, tableRight, footerY - 10f, borderPaint)
        mutedPaint.textSize = 7.2f
        canvas.drawText(
            "Rapor Imtihan Resmi • ${institution.institutionName.ifBlank { "PP. Al-Mustaqim Timpik" }} • Dicetak $todayStr",
            MARGIN_X,
            footerY,
            mutedPaint
        )
    }

    // =========================================================================
    // RENDERING CANVAS A4: LEGER NILAI IMTIHAN 1 KELAS (HALAMAN 1 BATCH PDF)
    // =========================================================================

    private fun drawClassLegerPage(
        canvas: Canvas,
        className: String,
        schedule: String,
        rankedList: List<ImtihanStudentSummary>,
        institution: InstitutionSettings
    ) {
        val emeraldDark = Color.rgb(6, 78, 59)
        val goldAccent = Color.rgb(198, 146, 20)
        val inkPrimary = Color.rgb(24, 34, 48)
        val inkSecondary = Color.rgb(86, 100, 118)
        val borderSoft = Color.rgb(208, 218, 224)
        val zebraBg = Color.rgb(248, 250, 249)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
            color = borderSoft
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = inkPrimary; textSize = 8.2f }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkPrimary
            textSize = 8.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val centerPaint = Paint(textPaint).apply { textAlign = Paint.Align.CENTER }
        val centerBold = Paint(boldPaint).apply { textAlign = Paint.Align.CENTER }

        bgPaint.color = emeraldDark
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 66f, bgPaint)
        bgPaint.color = goldAccent
        canvas.drawRect(0f, 66f, PAGE_WIDTH.toFloat(), 70f, bgPaint)

        val centerX = PAGE_WIDTH / 2f
        val titleP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val subP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(218, 244, 232)
            textSize = 8.5f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("LEGER REKAP NILAI IMTIHAN — ${className.uppercase(Locale.ROOT)}", centerX, 30f, titleP)
        canvas.drawText(
            "${institution.institutionName.ifBlank { "PP. Al-Mustaqim Timpik" }} • $schedule",
            centerX,
            49f,
            subP
        )

        var y = 90f
        val contentWidth = PAGE_WIDTH - (MARGIN_X * 2)
        val tableRight = MARGIN_X + contentWidth

        val cRank = MARGIN_X
        val cNis = MARGIN_X + 32f
        val cName = MARGIN_X + 94f
        val cMapel = MARGIN_X + 244f
        val cTotal = MARGIN_X + 288f
        val cAvg = MARGIN_X + 334f
        val cAbs = MARGIN_X + 382f
        val cPred = MARGIN_X + 448f

        bgPaint.color = emeraldDark
        canvas.drawRect(MARGIN_X, y, tableRight, y + 22f, bgPaint)
        val thP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 7.9f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val thC = Paint(thP).apply { textAlign = Paint.Align.CENTER }
        canvas.drawText("Rank", (cRank + cNis) / 2f, y + 14f, thC)
        canvas.drawText("NIS", cNis + 4f, y + 14f, thP)
        canvas.drawText("Nama Santri", cName + 4f, y + 14f, thP)
        canvas.drawText("Kitab", (cMapel + cTotal) / 2f, y + 14f, thC)
        canvas.drawText("Jml", (cTotal + cAvg) / 2f, y + 14f, thC)
        canvas.drawText("Rata2", (cAvg + cAbs) / 2f, y + 14f, thC)
        canvas.drawText("Jmh / Mdn", (cAbs + cPred) / 2f, y + 14f, thC)
        canvas.drawText("Predikat", cPred + 5f, y + 14f, thP)

        val tableTop = y
        y += 22f
        val rowH = 19f
        rankedList.take(34).forEachIndexed { idx, item ->
            if (idx % 2 == 1) {
                bgPaint.color = zebraBg
                canvas.drawRect(MARGIN_X, y, tableRight, y + rowH, bgPaint)
            }
            canvas.drawLine(MARGIN_X, y + rowH, tableRight, y + rowH, borderPaint)
            val ty = y + 13f
            canvas.drawText(if (item.rankInClass > 0) "#${item.rankInClass}" else "-", (cRank + cNis) / 2f, ty, centerBold)
            canvas.drawText(truncateText(item.student.nis.ifBlank { "-" }, 10), cNis + 4f, ty, textPaint)
            canvas.drawText(truncateText(item.student.fullName, 25), cName + 4f, ty, textPaint)
            canvas.drawText("${item.scoredSubjectCount}/${item.rows.size}", (cMapel + cTotal) / 2f, ty, centerPaint)
            canvas.drawText(if (item.scoredSubjectCount > 0) "${item.totalScore}" else "-", (cTotal + cAvg) / 2f, ty, centerPaint)
            val avgTxt = if (item.scoredSubjectCount > 0) String.format(Locale.US, "%.1f", item.averageScore) else "-"
            canvas.drawText(avgTxt, (cAvg + cAbs) / 2f, ty, centerBold)
            val absTxt = "${item.attendance.jamaah.presentPercent}%/${item.attendance.madin.presentPercent}%"
            canvas.drawText(absTxt, (cAbs + cPred) / 2f, ty, centerPaint)
            canvas.drawText(truncateText(item.overallPredikat, 14), cPred + 4f, ty, textPaint.apply { textSize = 7.5f })
            textPaint.textSize = 8.2f
            y += rowH
        }

        listOf(cRank, cNis, cName, cMapel, cTotal, cAvg, cAbs, cPred, tableRight).forEach { vx ->
            canvas.drawLine(vx, tableTop, vx, y, borderPaint)
        }

        val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = inkSecondary; textSize = 7.8f }
        canvas.drawText(
            "Total: ${rankedList.size} santri • Jmh/Mdn: Persentase hadir Jamaah & Madin • Halaman berikutnya: rapor per santri.",
            MARGIN_X,
            minOf(y + 18f, PAGE_HEIGHT - 22f),
            notePaint
        )
    }

    private fun truncateText(raw: String, maxChars: Int): String {
        val clean = raw.trim().replace("\n", " ")
        return if (clean.length <= maxChars) clean else clean.take(maxChars - 1) + "…"
    }

    private fun wrapText(text: String, maxCharsPerLine: Int): List<String> {
        val words = text.trim().replace("\n", " ").split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return listOf("-")
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        for (word in words) {
            if (current.isEmpty()) {
                current.append(word)
            } else if (current.length + 1 + word.length <= maxCharsPerLine) {
                current.append(' ').append(word)
            } else {
                lines.add(current.toString())
                current = StringBuilder(word)
            }
        }
        if (current.isNotEmpty()) lines.add(current.toString())
        return lines
    }
}
