package com.example.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.example.data.model.DormPiketAssignment
import com.example.data.model.InstitutionSettings
import com.example.data.model.PiketAutoGenerator
import com.example.data.model.PiketPosterPaperSize
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generator PDF Poster Tempel Papan Pengumuman Asrama (Ukuran A4 & F4/Folio)
 * untuk Jadwal Piket Harian (Senin - Sabtu) dan Roan Akbar Mingguan (Ahad Pagi).
 */
internal data class PiketPosterDocumentModel(
    val institutionTitle: String,
    val institutionAddress: String,
    val leaderName: String,
    val officerName: String,
    val periodLabel: String,
    val paperSize: PiketPosterPaperSize,
    val activeStudentsCount: Int,
    val dailySchedules: List<DormPiketAssignment>,
    val roanSchedules: List<DormPiketAssignment>,
    val rulesLines: List<String>
)

internal object PiketPosterPdfGenerator {

    private const val OFFICIAL_INSTITUTION_TITLE = "PONDOK PESANTREN AL-MUSTAQIM TIMPIK"
    private const val OFFICIAL_INSTITUTION_ADDRESS = "Dsn. Timpik, Kec. Susukan, Kab. Semarang, Jawa Tengah"

    fun buildPosterDocumentModel(
        schedules: List<DormPiketAssignment>,
        activeStudentsCount: Int,
        paperSize: PiketPosterPaperSize = PiketPosterPaperSize.A4,
        periodLabel: String = defaultPeriodLabel(),
        institution: InstitutionSettings = InstitutionSettings(),
        officerName: String = "Pengurus Kebersihan & Keamanan Asrama"
    ): PiketPosterDocumentModel {
        val idLocale = Locale.forLanguageTag("id-ID")
        val resolvedInstitutionName = institution.institutionName
            .trim()
            .takeIf { it.isNotBlank() && it.contains("Mustaqim", ignoreCase = true) }
            ?.uppercase(idLocale)
            ?: OFFICIAL_INSTITUTION_TITLE

        val resolvedAddress = institution.address
            .trim()
            .takeIf { it.contains("Timpik", ignoreCase = true) }
            ?: OFFICIAL_INSTITUTION_ADDRESS

        val resolvedLeaderName = institution.leaderName
            .trim()
            .ifBlank { "Pengasuh Pondok Pesantren Al-Mustaqim" }

        val dailyOrder = PiketAutoGenerator.DAILY_DAYS
        val dailySchedules = schedules
            .filterNot { it.isSundayRoan }
            .sortedWith(
                compareBy<DormPiketAssignment> { item ->
                    val idx = dailyOrder.indexOfFirst { it.equals(item.dayName, ignoreCase = true) }
                    if (idx >= 0) idx else 99
                }.thenBy { item ->
                    val areaIdx = PiketAutoGenerator.CORE_DAILY_AREAS.indexOf(item.areaCategory)
                    if (areaIdx >= 0) areaIdx else 99
                }.thenBy { it.roomName }
            )

        val roanSchedules = schedules
            .filter { it.isSundayRoan }
            .sortedWith(
                compareBy<DormPiketAssignment> { item ->
                    val areaIdx = PiketAutoGenerator.CORE_DAILY_AREAS.indexOf(item.areaCategory)
                    if (areaIdx >= 0) areaIdx else 99
                }.thenBy { it.roanGroupName }.thenBy { it.roomName }
            )

        val rulesLines = listOf(
            "1. Pengecekan Kebersihan Harian dilaksanakan Pagi pukul 06.00 WIB (sebelum kegiatan Madin/Sekolah) dan Sore pukul 17.00 WIB (sebelum Jamaah Maghrib).",
            "2. Roan Akbar Mingguan wajib diikuti seluruh santri mukim setiap Hari Ahad Pagi pukul 07.00 – 08.30 WIB di bawah arahan Koordinator Kelompok.",
            "3. Santri yang berhalangan (sakit / izin resmi pengurus) wajib melapor dan mengajukan tukar piket terlebih dahulu kepada Pengurus Kebersihan.",
            "4. Sanksi Edukatif (Takzir): Santri yang lalai/alpa piket wajib membersihkan ulang area tugas dan menjalani pembinaan edukatif (membaca/setoran QS. Al-Mulk atau menulis 50x Istighfar) yang tercatat di Buku Takziran."
        )

        return PiketPosterDocumentModel(
            institutionTitle = resolvedInstitutionName,
            institutionAddress = resolvedAddress,
            leaderName = resolvedLeaderName,
            officerName = officerName,
            periodLabel = periodLabel,
            paperSize = paperSize,
            activeStudentsCount = activeStudentsCount,
            dailySchedules = dailySchedules,
            roanSchedules = roanSchedules,
            rulesLines = rulesLines
        )
    }

    fun generatePiketAndRoanWallPosterPdf(
        context: Context,
        schedules: List<DormPiketAssignment>,
        activeStudentsCount: Int,
        paperSize: PiketPosterPaperSize = PiketPosterPaperSize.A4,
        periodLabel: String = defaultPeriodLabel(),
        institution: InstitutionSettings = InstitutionSettings(),
        officerName: String = "Pengurus Kebersihan & Keamanan Asrama"
    ): File? {
        return try {
            val model = buildPosterDocumentModel(
                schedules = schedules,
                activeStudentsCount = activeStudentsCount,
                paperSize = paperSize,
                periodLabel = periodLabel,
                institution = institution,
                officerName = officerName
            )
            val document = PdfDocument()
            val pageWidth = paperSize.widthPt
            val pageHeight = paperSize.heightPt
            val marginX = 28f
            val contentWidth = pageWidth - (marginX * 2f)
            val footerLimitY = pageHeight - 36f
            var currentPageNumber = 1

            // Palette kontras tinggi ramah cetak hitam-putih maupun warna
            val deepEmerald = Color.rgb(6, 78, 59)
            val headerGold = Color.rgb(146, 64, 14)
            val darkInk = Color.rgb(15, 23, 42)
            val mutedInk = Color.rgb(51, 65, 85)
            val gridStrokeColor = Color.rgb(30, 41, 59)
            val lightRowStripe = Color.rgb(241, 245, 249)
            val dayCellBg = Color.rgb(236, 253, 245)
            val roanCellBg = Color.rgb(254, 243, 199)
            val rulesBoxBg = Color.rgb(255, 251, 235)

            val paintOuterBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = deepEmerald
                style = Paint.Style.STROKE
                strokeWidth = 1.8f
            }
            val paintInnerBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = gridStrokeColor
                style = Paint.Style.STROKE
                strokeWidth = 0.85f
            }
            val paintHeavyDivider = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = darkInk
                style = Paint.Style.STROKE
                strokeWidth = 1.4f
            }

            val paintKopTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = deepEmerald
                textSize = if (paperSize == PiketPosterPaperSize.F4) 16.5f else 15.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val paintKopAddress = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = mutedInk
                textSize = 9.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                textAlign = Paint.Align.CENTER
            }
            val paintBannerBg = Paint().apply {
                color = deepEmerald
                style = Paint.Style.FILL
            }
            val paintBannerText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 12f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val paintMetaStripBg = Paint().apply {
                color = dayCellBg
                style = Paint.Style.FILL
            }
            val paintMetaStripText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = darkInk
                textSize = 8.8f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val paintSectionBannerDaily = Paint().apply {
                color = deepEmerald
                style = Paint.Style.FILL
            }
            val paintSectionBannerRoan = Paint().apply {
                color = headerGold
                style = Paint.Style.FILL
            }
            val paintTableHeaderText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 9f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val paintDayBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = deepEmerald
                textSize = 9.2f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val paintRoanGroupBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = headerGold
                textSize = 8.8f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val paintCellBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = darkInk
                textSize = 8.6f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val paintCellBody = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = darkInk
                textSize = 8.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            }
            val paintCellSmall = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = mutedInk
                textSize = 7.6f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            }
            val paintStripeBg = Paint().apply {
                color = lightRowStripe
                style = Paint.Style.FILL
            }
            val paintDayCellFill = Paint().apply {
                color = dayCellBg
                style = Paint.Style.FILL
            }
            val paintRoanCellFill = Paint().apply {
                color = roanCellBg
                style = Paint.Style.FILL
            }
            val paintRulesBg = Paint().apply {
                color = rulesBoxBg
                style = Paint.Style.FILL
            }
            val paintRulesBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = headerGold
                style = Paint.Style.STROKE
                strokeWidth = 1.2f
            }
            val paintSigCenter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = darkInk
                textSize = 8.8f
                textAlign = Paint.Align.CENTER
            }
            val paintSigBoldCenter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = darkInk
                textSize = 9.2f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val paintFooter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = mutedInk
                textSize = 7.5f
            }

            val idLocale = Locale.forLanguageTag("id-ID")
            val printDateFull = SimpleDateFormat("dd MMMM yyyy", idLocale).format(Date())
            val printDateStamp = SimpleDateFormat("dd MMM yyyy, HH:mm", idLocale).format(Date())

            val resolvedInstitutionName = model.institutionTitle
            val resolvedAddress = model.institutionAddress
            val resolvedLeaderName = model.leaderName
            val dailySchedules = model.dailySchedules
            val roanSchedules = model.roanSchedules

            fun drawPageFrameAndFooter(canvas: Canvas) {
                // Bingkai luar poster agar rapi saat ditempel di papan pengumuman
                canvas.drawRect(
                    16f,
                    16f,
                    pageWidth - 16f,
                    pageHeight - 16f,
                    paintOuterBorder
                )
                canvas.drawLine(marginX, pageHeight - 32f, pageWidth - marginX, pageHeight - 32f, paintInnerBorder)
                canvas.drawText(
                    "Poster Resmi Kebersihan Asrama • $resolvedInstitutionName • Dicetak: $printDateStamp WIB",
                    marginX,
                    pageHeight - 21f,
                    paintFooter
                )
                val pageLabel = "Hal. $currentPageNumber (${paperSize.shortLabel})"
                canvas.drawText(
                    pageLabel,
                    pageWidth - marginX - paintFooter.measureText(pageLabel),
                    pageHeight - 21f,
                    paintFooter
                )
            }

            fun drawKopHeader(canvas: Canvas, isFirstPage: Boolean): Float {
                val centerX = pageWidth / 2f
                var y = 38f
                if (isFirstPage) {
                    canvas.drawText(resolvedInstitutionName, centerX, y, paintKopTitle)
                    y += 13f
                    canvas.drawText(resolvedAddress, centerX, y, paintKopAddress)
                    y += 8f

                    // Garis kop ganda resmi
                    canvas.drawLine(marginX, y, pageWidth - marginX, y, paintHeavyDivider)
                    canvas.drawLine(marginX, y + 2.5f, pageWidth - marginX, y + 2.5f, paintInnerBorder)
                    y += 9f

                    // Banner judul poster besar
                    val bannerRect = RectF(marginX, y, pageWidth - marginX, y + 22f)
                    canvas.drawRect(bannerRect, paintBannerBg)
                    canvas.drawText(
                        "JADWAL PIKET HARIAN & ROAN AKBAR MINGGUAN ASRAMA",
                        centerX,
                        y + 15f,
                        paintBannerText
                    )
                    y += 22f

                    // Strip periode & statistik santri aktif
                    val metaRect = RectF(marginX, y, pageWidth - marginX, y + 17f)
                    canvas.drawRect(metaRect, paintMetaStripBg)
                    canvas.drawRect(metaRect, paintInnerBorder)
                    canvas.drawText(
                        "Periode Berlaku: $periodLabel  •  Santri Aktif: $activeStudentsCount Orang  •  Kertas: ${paperSize.label} (${paperSize.dimensionsMm})",
                        centerX,
                        y + 11.5f,
                        paintMetaStripText
                    )
                    y += 25f
                } else {
                    canvas.drawText(
                        "$resolvedInstitutionName — JADWAL PIKET & ROAN MINGGUAN (LANJUTAN)",
                        centerX,
                        y,
                        paintKopAddress.apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
                    )
                    paintKopAddress.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                    y += 8f
                    canvas.drawLine(marginX, y, pageWidth - marginX, y, paintHeavyDivider)
                    y += 10f
                }
                return y
            }

            // Lebar kolom Tabel 1 (Piket Harian Senin - Sabtu)
            val col1DayW = 72f
            val col1AreaW = 148f
            val col1StudentsW = contentWidth - col1DayW - col1AreaW
            val x1Day = marginX
            val x1Area = x1Day + col1DayW
            val x1Students = x1Area + col1AreaW
            val x1End = marginX + contentWidth

            fun drawDailyTableHeader(canvas: Canvas, startY: Float): Float {
                var y = startY
                canvas.drawText(
                    "I. JADWAL PIKET HARIAN (SENIN – SABTU) • Pengecekan Pagi 06.00 & Sore 17.00 WIB",
                    marginX,
                    y,
                    paintDayBold
                )
                y += 6f

                val headerH = 20f
                canvas.drawRect(x1Day, y, x1End, y + headerH, paintSectionBannerDaily)
                canvas.drawRect(x1Day, y, x1End, y + headerH, paintInnerBorder)
                canvas.drawLine(x1Area, y, x1Area, y + headerH, paintInnerBorder)
                canvas.drawLine(x1Students, y, x1Students, y + headerH, paintInnerBorder)

                canvas.drawText("HARI", x1Day + 8f, y + 13.5f, paintTableHeaderText)
                canvas.drawText("AREA TUGAS", x1Area + 8f, y + 13.5f, paintTableHeaderText)
                canvas.drawText("DAFTAR NAMA SANTRI PETUGAS", x1Students + 8f, y + 13.5f, paintTableHeaderText)
                return y + headerH
            }

            // Lebar kolom Tabel 2 (Roan Akbar Mingguan)
            val col2GroupW = 76f
            val col2AreaW = 148f
            val col2CoordW = 128f
            val col2MembersW = contentWidth - col2GroupW - col2AreaW - col2CoordW
            val x2Group = marginX
            val x2Area = x2Group + col2GroupW
            val x2Coord = x2Area + col2AreaW
            val x2Members = x2Coord + col2CoordW
            val x2End = marginX + contentWidth

            fun drawRoanTableHeader(canvas: Canvas, startY: Float): Float {
                var y = startY
                canvas.drawText(
                    "II. JADWAL ROAN AKBAR MINGGUAN (AHAD PAGI • 07.00 – 08.30 WIB)",
                    marginX,
                    y,
                    paintRoanGroupBold
                )
                y += 6f

                val headerH = 20f
                canvas.drawRect(x2Group, y, x2End, y + headerH, paintSectionBannerRoan)
                canvas.drawRect(x2Group, y, x2End, y + headerH, paintInnerBorder)
                canvas.drawLine(x2Area, y, x2Area, y + headerH, paintInnerBorder)
                canvas.drawLine(x2Coord, y, x2Coord, y + headerH, paintInnerBorder)
                canvas.drawLine(x2Members, y, x2Members, y + headerH, paintInnerBorder)

                canvas.drawText("KELOMPOK", x2Group + 6f, y + 13.5f, paintTableHeaderText)
                canvas.drawText("AREA FOKUS KERJA BAKTI", x2Area + 6f, y + 13.5f, paintTableHeaderText)
                canvas.drawText("KOORDINATOR & PJ", x2Coord + 6f, y + 13.5f, paintTableHeaderText)
                canvas.drawText("ANGGOTA SANTRI", x2Members + 6f, y + 13.5f, paintTableHeaderText)
                return y + headerH
            }

            var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, currentPageNumber).create()
            var page = document.startPage(pageInfo)
            var canvas = page.canvas
            var currentY = drawKopHeader(canvas, isFirstPage = true)

            fun startNextPage(): Float {
                drawPageFrameAndFooter(canvas)
                document.finishPage(page)
                currentPageNumber++
                pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, currentPageNumber).create()
                page = document.startPage(pageInfo)
                canvas = page.canvas
                return drawKopHeader(canvas, isFirstPage = false)
            }

            // =========================================================================
            // TABEL 1: PIKET HARIAN (SENIN – SABTU)
            // =========================================================================
            currentY = drawDailyTableHeader(canvas, currentY)

            if (dailySchedules.isEmpty()) {
                val emptyH = 24f
                canvas.drawRect(x1Day, currentY, x1End, currentY + emptyH, paintInnerBorder)
                canvas.drawText(
                    "Belum ada jadwal piket harian. Tekan 'Bagi Jadwal Otomatis' di aplikasi NISWA.",
                    x1Day + 10f,
                    currentY + 15f,
                    paintCellSmall
                )
                currentY += emptyH
            } else {
                var lastDayName = ""
                dailySchedules.forEachIndexed { idx, item ->
                    val areaLines = wrapText(item.roomName.ifBlank { item.areaCategory.label }, paintCellBold, col1AreaW - 12f)
                    val studentsText = if (item.assignedStudents.isNotEmpty()) {
                        item.assignedStudents.joinToString(", ")
                    } else {
                        "- (Belum ada petugas)"
                    }
                    val studentLines = wrapText(studentsText, paintCellBody, col1StudentsW - 14f)
                    val lineCount = maxOf(areaLines.size, studentLines.size, 1)
                    val rowH = (lineCount * 11f + 9f).coerceAtLeast(19f)

                    if (currentY + rowH > footerLimitY - 12f) {
                        currentY = startNextPage()
                        currentY = drawDailyTableHeader(canvas, currentY)
                        lastDayName = ""
                    }

                    val isNewDay = !item.dayName.equals(lastDayName, ignoreCase = true)
                    if (isNewDay && idx > 0 && lastDayName.isNotEmpty()) {
                        canvas.drawLine(x1Day, currentY, x1End, currentY, paintHeavyDivider)
                    }

                    // Zebra row untuk kolom Area & Santri
                    if (idx % 2 == 1) {
                        canvas.drawRect(x1Area, currentY, x1End, currentY + rowH, paintStripeBg)
                    }
                    // Latar lembut kolom HARI
                    canvas.drawRect(x1Day, currentY, x1Area, currentY + rowH, paintDayCellFill)

                    // Grid sel tegas
                    canvas.drawRect(x1Day, currentY, x1End, currentY + rowH, paintInnerBorder)
                    canvas.drawLine(x1Area, currentY, x1Area, currentY + rowH, paintInnerBorder)
                    canvas.drawLine(x1Students, currentY, x1Students, currentY + rowH, paintInnerBorder)

                    if (isNewDay) {
                        canvas.drawText(item.dayName.uppercase(idLocale), x1Day + 7f, currentY + 13f, paintDayBold)
                        lastDayName = item.dayName
                    }

                    areaLines.forEachIndexed { lIdx, line ->
                        canvas.drawText(line, x1Area + 6f, currentY + 12f + (lIdx * 11f), paintCellBold)
                    }
                    studentLines.forEachIndexed { lIdx, line ->
                        canvas.drawText(line, x1Students + 7f, currentY + 12f + (lIdx * 11f), paintCellBody)
                    }

                    currentY += rowH
                }
            }

            currentY += 14f

            // =========================================================================
            // TABEL 2: JADWAL ROAN AKBAR MINGGUAN (AHAD PAGI • 07.00 – 08.30 WIB)
            // =========================================================================
            if (currentY + 56f > footerLimitY) {
                currentY = startNextPage()
            }
            currentY = drawRoanTableHeader(canvas, currentY)

            if (roanSchedules.isEmpty()) {
                val emptyH = 24f
                canvas.drawRect(x2Group, currentY, x2End, currentY + emptyH, paintInnerBorder)
                canvas.drawText(
                    "Belum ada pembagian kelompok Roan Akbar Mingguan.",
                    x2Group + 10f,
                    currentY + 15f,
                    paintCellSmall
                )
                currentY += emptyH
            } else {
                roanSchedules.forEachIndexed { idx, item ->
                    val groupName = item.roanGroupName.ifBlank { "Kelompok ${idx + 1}" }
                    val areaLines = wrapText(item.roomName, paintCellBold, col2AreaW - 10f)
                    val coordinatorText = buildString {
                        val coord = item.coordinatorName.ifBlank { item.assignedStudents.firstOrNull() ?: "-" }
                        append("Koord: $coord")
                        if (item.supervisorName.isNotBlank()) {
                            append(" • PJ: ${item.supervisorName}")
                        }
                    }
                    val coordLines = wrapText(coordinatorText, paintCellSmall, col2CoordW - 10f)
                    val membersText = if (item.assignedStudents.isNotEmpty()) {
                        item.assignedStudents.joinToString(", ")
                    } else {
                        "-"
                    }
                    val memberLines = wrapText(membersText, paintCellBody, col2MembersW - 12f)
                    val maxLines = maxOf(areaLines.size, coordLines.size, memberLines.size, 2)
                    val rowH = (maxLines * 10.8f + 10f).coerceAtLeast(24f)

                    if (currentY + rowH > footerLimitY - 12f) {
                        currentY = startNextPage()
                        currentY = drawRoanTableHeader(canvas, currentY)
                    }

                    canvas.drawRect(x2Group, currentY, x2Area, currentY + rowH, paintRoanCellFill)
                    if (idx % 2 == 1) {
                        canvas.drawRect(x2Area, currentY, x2End, currentY + rowH, paintStripeBg)
                    }

                    canvas.drawRect(x2Group, currentY, x2End, currentY + rowH, paintInnerBorder)
                    canvas.drawLine(x2Area, currentY, x2Area, currentY + rowH, paintInnerBorder)
                    canvas.drawLine(x2Coord, currentY, x2Coord, currentY + rowH, paintInnerBorder)
                    canvas.drawLine(x2Members, currentY, x2Members, currentY + rowH, paintInnerBorder)

                    canvas.drawText(groupName, x2Group + 6f, currentY + 13f, paintRoanGroupBold)
                    canvas.drawText("07.00–08.30", x2Group + 6f, currentY + 23f, paintCellSmall)

                    areaLines.forEachIndexed { lIdx, line ->
                        canvas.drawText(line, x2Area + 5f, currentY + 12f + (lIdx * 10.8f), paintCellBold)
                    }
                    coordLines.forEachIndexed { lIdx, line ->
                        canvas.drawText(line, x2Coord + 5f, currentY + 12f + (lIdx * 10.5f), paintCellSmall)
                    }
                    memberLines.forEachIndexed { lIdx, line ->
                        canvas.drawText(line, x2Members + 6f, currentY + 12f + (lIdx * 10.8f), paintCellBody)
                    }

                    currentY += rowH
                }
            }

            currentY += 12f

            // =========================================================================
            // KOTAK TATA TERTIB & SANKSI EDUKATIF + BLOK TANDA TANGAN RESMI
            // =========================================================================
            val rulesAndSignNeededH = 185f
            if (currentY + rulesAndSignNeededH > footerLimitY) {
                currentY = startNextPage()
            }

            val wrappedRules = model.rulesLines.flatMap { wrapText(it, paintCellSmall, contentWidth - 18f) }
            val rulesBoxH = 22f + (wrappedRules.size * 10.2f) + 8f

            val rulesRect = RectF(marginX, currentY, pageWidth - marginX, currentY + rulesBoxH)
            canvas.drawRect(rulesRect, paintRulesBg)
            canvas.drawRect(rulesRect, paintRulesBorder)
            canvas.drawText(
                "TATA TERTIB PELAKSANAAN PIKET & SANKSI EDUKATIF (TAKZIR)",
                marginX + 8f,
                currentY + 14f,
                paintRoanGroupBold
            )
            var ruleY = currentY + 26f
            wrappedRules.forEach { line ->
                canvas.drawText(line, marginX + 8f, ruleY, paintCellSmall)
                ruleY += 10.2f
            }

            currentY += rulesBoxH + 16f

            // Blok Tanda Tangan Resmi (Kiri: Pengurus Kebersihan/Keamanan, Kanan: Pengasuh/Kepala Asrama)
            val leftCenterX = marginX + (contentWidth * 0.25f)
            val rightCenterX = marginX + (contentWidth * 0.75f)

            canvas.drawText("Timpik, $printDateFull", rightCenterX, currentY, paintSigCenter)
            currentY += 13f

            canvas.drawText("Pengurus Kebersihan / Keamanan Asrama,", leftCenterX, currentY, paintSigCenter)
            canvas.drawText("Mengetahui, Pengasuh / Kepala Asrama,", rightCenterX, currentY, paintSigCenter)

            val sigLineY = currentY + 46f
            canvas.drawLine(leftCenterX - 85f, sigLineY, leftCenterX + 85f, sigLineY, paintInnerBorder)
            canvas.drawLine(rightCenterX - 85f, sigLineY, rightCenterX + 85f, sigLineY, paintInnerBorder)

            canvas.drawText(officerName, leftCenterX, sigLineY + 13f, paintSigBoldCenter)
            canvas.drawText(resolvedLeaderName, rightCenterX, sigLineY + 13f, paintSigBoldCenter)

            drawPageFrameAndFooter(canvas)
            document.finishPage(page)

            val dir = File(context.getExternalFilesDir(null) ?: context.cacheDir, "jadwal_piket")
            if (!dir.exists()) dir.mkdirs()
            val sanitizedPeriod = PdfReportGenerator.sanitizeFileName(periodLabel).take(24)
            val pdfFile = File(dir, "Poster_Piket_Roan_${paperSize.shortLabel}_${sanitizedPeriod}.pdf")
            FileOutputStream(pdfFile).use { outputStream ->
                document.writeTo(outputStream)
            }
            document.close()
            pdfFile
        } catch (e: Exception) {
            if (com.example.BuildConfig.DEBUG) e.printStackTrace()
            null
        }
    }

    fun printPiketPosterPdf(
        context: Context,
        pdfFile: File,
        paperSize: PiketPosterPaperSize = PiketPosterPaperSize.A4,
        jobName: String = "Poster_Jadwal_Piket_Roan_${paperSize.shortLabel}"
    ) {
        try {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            if (printManager != null) {
                val printAdapter = object : PrintDocumentAdapter() {
                    override fun onLayout(
                        oldAttributes: PrintAttributes?,
                        newAttributes: PrintAttributes?,
                        cancellationSignal: CancellationSignal?,
                        callback: LayoutResultCallback?,
                        extras: Bundle?
                    ) {
                        if (cancellationSignal?.isCanceled == true) {
                            callback?.onLayoutCancelled()
                            return
                        }
                        val info = PrintDocumentInfo.Builder(pdfFile.name)
                            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                            .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                            .build()
                        callback?.onLayoutFinished(info, true)
                    }

                    override fun onWrite(
                        pages: Array<out PageRange>?,
                        destination: ParcelFileDescriptor?,
                        cancellationSignal: CancellationSignal?,
                        callback: WriteResultCallback?
                    ) {
                        if (destination == null) {
                            callback?.onWriteFailed("Tujuan cetak tidak tersedia")
                            return
                        }
                        try {
                            FileInputStream(pdfFile).use { input ->
                                FileOutputStream(destination.fileDescriptor).use { output ->
                                    val buffer = ByteArray(8192)
                                    var bytesRead: Int
                                    while (input.read(buffer).also { bytesRead = it } >= 0) {
                                        if (cancellationSignal?.isCanceled == true) {
                                            callback?.onWriteCancelled()
                                            return
                                        }
                                        output.write(buffer, 0, bytesRead)
                                    }
                                }
                            }
                            callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                        } catch (e: Exception) {
                            callback?.onWriteFailed(e.message)
                        }
                    }
                }
                val mediaSize = when (paperSize) {
                    PiketPosterPaperSize.A4 -> PrintAttributes.MediaSize.ISO_A4
                    // F4 / Folio Indonesia: 215 mm x 330 mm (8465 x 12992 mils)
                    PiketPosterPaperSize.F4 -> PrintAttributes.MediaSize(
                        "INDONESIA_F4",
                        "F4 / Folio (215x330mm)",
                        8465,
                        12992
                    )
                }
                val attributes = PrintAttributes.Builder()
                    .setMediaSize(mediaSize)
                    .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                    .build()
                printManager.print(jobName, printAdapter, attributes)
            } else {
                PdfReportGenerator.openPdfFile(context, pdfFile, "Cetak Poster Jadwal Piket")
            }
        } catch (e: Exception) {
            if (com.example.BuildConfig.DEBUG) e.printStackTrace()
            PdfReportGenerator.openPdfFile(context, pdfFile, "Buka Poster Jadwal Piket")
        }
    }

    fun defaultPeriodLabel(): String =
        SimpleDateFormat("MMMM yyyy", Locale.forLanguageTag("id-ID")).format(Date())

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return listOf("-")
        val words = cleaned.split(Regex("\\s+"))
        val lines = mutableListOf<String>()
        var currentLine = StringBuilder()

        for (word in words) {
            val candidate = if (currentLine.isEmpty()) word else "$currentLine $word"
            if (paint.measureText(candidate) <= maxWidth) {
                if (currentLine.isNotEmpty()) currentLine.append(' ')
                currentLine.append(word)
            } else {
                if (currentLine.isNotEmpty()) {
                    lines.add(currentLine.toString())
                    currentLine = StringBuilder(word)
                } else {
                    // Kata tunggal lebih panjang dari kolom
                    var remaining = word
                    while (remaining.isNotEmpty()) {
                        val breakCount = paint.breakText(remaining, true, maxWidth, null).coerceAtLeast(1)
                        lines.add(remaining.substring(0, breakCount))
                        remaining = remaining.substring(breakCount)
                    }
                }
            }
        }
        if (currentLine.isNotEmpty()) {
            lines.add(currentLine.toString())
        }
        return lines.ifEmpty { listOf("-") }
    }
}
