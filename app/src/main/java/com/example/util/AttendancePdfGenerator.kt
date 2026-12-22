package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.DormPiketAssignment
import com.example.data.model.InstitutionSettings
import com.example.data.model.MadinAttendanceRecord
import com.example.data.model.PiketAreaCategory
import com.example.data.model.Student
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generator PDF khusus laporan presensi bulanan santri/jamaah serta jadwal piket kebersihan & ro'an.
 */
object AttendancePdfGenerator {

    fun generateMonthlyAttendanceReportPdf(
        context: Context,
        monthLabel: String,
        students: List<Student>,
        attendanceRecords: List<AttendanceRecord>,
        madinAttendanceRecords: List<MadinAttendanceRecord> = emptyList(),
        institution: InstitutionSettings = InstitutionSettings(),
        officerName: String = "Pengurus Keamanan & Presensi"
    ): File? {
        return try {
            val document = PdfDocument()
            val pageWidth = 595
            val pageHeight = 842
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()

            var currentPageNumber = 1
            var page = document.startPage(pageInfo)
            var canvas: Canvas = page.canvas

            val paintPrimaryHeader = Paint().apply {
                color = Color.rgb(154, 52, 18)
                textSize = 15f
                isFakeBoldText = true
            }
            val paintEmeraldAccent = Paint().apply {
                color = Color.rgb(234, 88, 12)
                textSize = 10f
                isFakeBoldText = true
            }
            val paintSubHeader = Paint().apply {
                color = Color.rgb(100, 116, 139)
                textSize = 9f
            }
            val paintSectionTitle = Paint().apply {
                color = Color.rgb(154, 52, 18)
                textSize = 11f
                isFakeBoldText = true
            }
            val paintCardValue = Paint().apply {
                color = Color.rgb(15, 23, 42)
                textSize = 12f
                isFakeBoldText = true
            }
            val paintTextBold = Paint().apply {
                color = Color.rgb(15, 23, 42)
                textSize = 8.5f
                isFakeBoldText = true
            }
            val paintTextRegular = Paint().apply {
                color = Color.rgb(51, 65, 85)
                textSize = 8.5f
            }
            val paintTextSmall = Paint().apply {
                color = Color.rgb(100, 116, 139)
                textSize = 7.5f
            }
            val paintDivider = Paint().apply {
                color = Color.rgb(203, 213, 225)
                strokeWidth = 1f
            }
            val paintTableHeaderBg = Paint().apply {
                color = Color.rgb(255, 237, 213)
            }
            val paintRowEvenBg = Paint().apply {
                color = Color.rgb(248, 250, 252)
            }
            val paintSantriCardBg = Paint().apply {
                color = Color.rgb(255, 247, 237)
            }
            val paintJamaahCardBg = Paint().apply {
                color = Color.rgb(239, 246, 255)
            }

            val jamaahRecords = attendanceRecords.filter { rec ->
                rec.sessionName.contains("Shalat", ignoreCase = true) ||
                    rec.sessionName.contains("Jamaah", ignoreCase = true)
            }
            val kegiatanRecords = attendanceRecords.filterNot { rec ->
                rec.sessionName.contains("Shalat", ignoreCase = true) ||
                    rec.sessionName.contains("Jamaah", ignoreCase = true)
            }
            val madinConverted = madinAttendanceRecords.map { m ->
                AttendanceRecord(
                    id = m.id,
                    studentId = m.studentId,
                    studentName = m.studentName,
                    sessionName = "Madin: ${m.sessionName}",
                    status = m.status,
                    date = m.date,
                    notes = m.notes
                )
            }
            val santriAllRecords = kegiatanRecords + madinConverted

            val santriHadir = santriAllRecords.count { it.status == AttendanceStatus.HADIR || it.status == AttendanceStatus.TERLAMBAT }
            val santriSakit = santriAllRecords.count { it.status == AttendanceStatus.SAKIT }
            val santriIzin = santriAllRecords.count { it.status == AttendanceStatus.IZIN }
            val santriAlpa = santriAllRecords.count { it.status == AttendanceStatus.ALPA }
            val santriAbsen = santriSakit + santriIzin + santriAlpa
            val santriTotal = (santriHadir + santriAbsen).coerceAtLeast(1)
            val santriPct = (santriHadir * 100) / santriTotal

            val jamaahHadir = jamaahRecords.count { it.status == AttendanceStatus.HADIR || it.status == AttendanceStatus.TERLAMBAT }
            val jamaahSakit = jamaahRecords.count { it.status == AttendanceStatus.SAKIT }
            val jamaahIzin = jamaahRecords.count { it.status == AttendanceStatus.IZIN }
            val jamaahAlpa = jamaahRecords.count { it.status == AttendanceStatus.ALPA }
            val jamaahAbsen = jamaahSakit + jamaahIzin + jamaahAlpa
            val jamaahTotal = (jamaahHadir + jamaahAbsen).coerceAtLeast(1)
            val jamaahPct = (jamaahHadir * 100) / jamaahTotal

            val timeStamp = SimpleDateFormat("dd MMMM yyyy HH:mm", Locale.forLanguageTag("id-ID")).format(Date())

            fun drawHeader(c: Canvas, isFirstPage: Boolean) {
                val topBarPaint = Paint().apply { color = Color.rgb(154, 52, 18) }
                c.drawRect(0f, 0f, pageWidth.toFloat(), 8f, topBarPaint)

                if (isFirstPage) {
                    c.drawText(institution.institutionName.uppercase(), 35f, 30f, paintPrimaryHeader)
                    c.drawText("LAPORAN PRESENSI BULANAN SANTRI & SHALAT JAMAAH", 35f, 44f, paintEmeraldAccent)
                    c.drawText("Periode: $monthLabel • ${institution.address} • Dicetak: $timeStamp", 35f, 56f, paintSubHeader)
                    c.drawLine(35f, 64f, 560f, 64f, Paint().apply {
                        color = Color.rgb(234, 88, 12)
                        strokeWidth = 1.5f
                    })
                } else {
                    c.drawText("${institution.institutionName} — LAPORAN PRESENSI BULANAN ($monthLabel) • Hal. $currentPageNumber", 35f, 26f, paintSubHeader)
                    c.drawLine(35f, 32f, 560f, 32f, paintDivider)
                }
            }

            fun drawFooter(c: Canvas) {
                val footY = 820f
                c.drawLine(35f, footY - 8f, 560f, footY - 8f, paintDivider)
                c.drawText("Arsip Resmi Presensi Bulanan NISWA • Petugas: $officerName • Dicetak: $timeStamp", 35f, footY, paintTextSmall)
                c.drawText("Halaman $currentPageNumber", 515f, footY, paintTextSmall)
            }

            drawHeader(canvas, true)

            val boxY = 74f
            canvas.drawRoundRect(35f, boxY, 292f, boxY + 54f, 6f, 6f, paintSantriCardBg)
            canvas.drawText("STATISTIK PRESENSI SANTRI (MADIN & KEGIATAN)", 43f, boxY + 14f, paintSectionTitle)
            canvas.drawText("Hadir: $santriHadir Sesi ($santriPct%)   |   Total Absen: $santriAbsen Sesi", 43f, boxY + 30f, paintCardValue)
            canvas.drawText("Rincian Absen: Sakit $santriSakit • Izin $santriIzin • Alpa $santriAlpa (Total ${students.size} Santri)", 43f, boxY + 45f, paintSubHeader)

            canvas.drawRoundRect(303f, boxY, 560f, boxY + 54f, 6f, 6f, paintJamaahCardBg)
            canvas.drawText("STATISTIK PRESENSI JAMAAH (SHALAT 5 WAKTU)", 311f, boxY + 14f, paintSectionTitle)
            canvas.drawText("Hadir: $jamaahHadir Sesi ($jamaahPct%)   |   Total Absen: $jamaahAbsen Sesi", 311f, boxY + 30f, paintCardValue)
            canvas.drawText("Rincian Absen: Sakit $jamaahSakit • Izin $jamaahIzin • Alpa $jamaahAlpa (5 Waktu Harian)", 311f, boxY + 45f, paintSubHeader)

            var currentY = 142f

            canvas.drawText("I. REKAPITULASI PRESENSI PER KATEGORI SHALAT JAMAAH & KEGIATAN SANTRI", 35f, currentY, paintSectionTitle)
            currentY += 8f
            canvas.drawRoundRect(35f, currentY, 560f, currentY + 18f, 4f, 4f, paintTableHeaderBg)
            canvas.drawText("KATEGORI / SESI PRESENSI", 42f, currentY + 12f, paintTextBold)
            canvas.drawText("JENIS", 230f, currentY + 12f, paintTextBold)
            canvas.drawText("HADIR", 310f, currentY + 12f, paintTextBold)
            canvas.drawText("SAKIT", 365f, currentY + 12f, paintTextBold)
            canvas.drawText("IZIN", 415f, currentY + 12f, paintTextBold)
            canvas.drawText("ALPA", 460f, currentY + 12f, paintTextBold)
            canvas.drawText("PERSENTASE", 500f, currentY + 12f, paintTextBold)
            currentY += 20f

            data class SessionSummaryRow(
                val label: String,
                val typeLabel: String,
                val records: List<AttendanceRecord>
            )

            val categoryRows = listOf(
                SessionSummaryRow("Shalat Subuh Berjamaah", "Jamaah", jamaahRecords.filter { it.sessionName.contains("Subuh", ignoreCase = true) }),
                SessionSummaryRow("Shalat Dzuhur Berjamaah", "Jamaah", jamaahRecords.filter { it.sessionName.contains("Dzuhur", ignoreCase = true) }),
                SessionSummaryRow("Shalat Ashar Berjamaah", "Jamaah", jamaahRecords.filter { it.sessionName.contains("Ashar", ignoreCase = true) }),
                SessionSummaryRow("Shalat Maghrib Berjamaah", "Jamaah", jamaahRecords.filter { it.sessionName.contains("Maghrib", ignoreCase = true) }),
                SessionSummaryRow("Shalat Isya' Berjamaah", "Jamaah", jamaahRecords.filter { it.sessionName.contains("Isya", ignoreCase = true) }),
                SessionSummaryRow("Madrasah Diniyah (4 Waktu)", "Santri", madinConverted),
                SessionSummaryRow("Halaqah & Kegiatan Asrama", "Santri", kegiatanRecords)
            )

            categoryRows.forEachIndexed { idx, row ->
                if (idx % 2 == 1) {
                    canvas.drawRect(35f, currentY - 2f, 560f, currentY + 15f, paintRowEvenBg)
                }
                val h = row.records.count { it.status == AttendanceStatus.HADIR || it.status == AttendanceStatus.TERLAMBAT }
                val s = row.records.count { it.status == AttendanceStatus.SAKIT }
                val i = row.records.count { it.status == AttendanceStatus.IZIN }
                val a = row.records.count { it.status == AttendanceStatus.ALPA }
                val tot = (h + s + i + a).coerceAtLeast(1)
                val pct = if (row.records.isNotEmpty()) (h * 100) / tot else 100

                canvas.drawText(row.label, 42f, currentY + 10f, paintTextBold)
                canvas.drawText(row.typeLabel, 230f, currentY + 10f, paintTextRegular)
                canvas.drawText("$h", 315f, currentY + 10f, paintTextBold)
                canvas.drawText("$s", 370f, currentY + 10f, paintTextRegular)
                canvas.drawText("$i", 420f, currentY + 10f, paintTextRegular)
                canvas.drawText("$a", 465f, currentY + 10f, paintTextRegular)
                canvas.drawText("$pct%", 510f, currentY + 10f, paintTextBold)
                currentY += 16f
                canvas.drawLine(35f, currentY - 2f, 560f, currentY - 2f, paintDivider)
            }

            currentY += 16f

            fun drawStudentTableHeader(c: Canvas, startY: Float): Float {
                c.drawText("II. DAFTAR REKAPITULASI PRESENSI BULANAN PER SANTRI & JAMAAH ($monthLabel)", 35f, startY, paintSectionTitle)
                val y = startY + 8f
                c.drawRoundRect(35f, y, 560f, y + 18f, 4f, 4f, paintTableHeaderBg)
                c.drawText("NO", 40f, y + 12f, paintTextBold)
                c.drawText("NIS", 60f, y + 12f, paintTextBold)
                c.drawText("NAMA SANTRI", 112f, y + 12f, paintTextBold)
                c.drawText("KELAS / KAMAR", 225f, y + 12f, paintTextBold)
                c.drawText("SANTRI (H/A)", 320f, y + 12f, paintTextBold)
                c.drawText("JAMAAH (H/A)", 395f, y + 12f, paintTextBold)
                c.drawText("RINCIAN (S/I/A)", 465f, y + 12f, paintTextBold)
                c.drawText("% TOTAL", 522f, y + 12f, paintTextBold)
                return y + 20f
            }

            currentY = drawStudentTableHeader(canvas, currentY)
            val maxY = 770f

            students.forEachIndexed { index, st ->
                if (currentY + 20f > maxY) {
                    drawFooter(canvas)
                    document.finishPage(page)

                    currentPageNumber++
                    page = document.startPage(pageInfo)
                    canvas = page.canvas
                    drawHeader(canvas, false)
                    currentY = 46f
                    currentY = drawStudentTableHeader(canvas, currentY)
                }

                if (index % 2 == 1) {
                    canvas.drawRect(35f, currentY - 2f, 560f, currentY + 15f, paintRowEvenBg)
                }

                val stSantriRecs = santriAllRecords.filter { it.studentId == st.id || it.studentName.equals(st.fullName, ignoreCase = true) }
                val stJamaahRecs = jamaahRecords.filter { it.studentId == st.id || it.studentName.equals(st.fullName, ignoreCase = true) }

                val sHadir = stSantriRecs.count { it.status == AttendanceStatus.HADIR || it.status == AttendanceStatus.TERLAMBAT }
                val sAbsen = stSantriRecs.count { it.status != AttendanceStatus.HADIR && it.status != AttendanceStatus.TERLAMBAT }

                val jHadir = stJamaahRecs.count { it.status == AttendanceStatus.HADIR || it.status == AttendanceStatus.TERLAMBAT }
                val jAbsen = stJamaahRecs.count { it.status != AttendanceStatus.HADIR && it.status != AttendanceStatus.TERLAMBAT }

                val combined = stSantriRecs + stJamaahRecs
                val totSakit = combined.count { it.status == AttendanceStatus.SAKIT }
                val totIzin = combined.count { it.status == AttendanceStatus.IZIN }
                val totAlpa = combined.count { it.status == AttendanceStatus.ALPA }
                val totalSessions = (sHadir + sAbsen + jHadir + jAbsen).coerceAtLeast(1)
                val totalPct = if (combined.isNotEmpty()) ((sHadir + jHadir) * 100) / totalSessions else 100

                canvas.drawText("${index + 1}", 40f, currentY + 10f, paintTextRegular)
                canvas.drawText(st.nis.take(10), 60f, currentY + 10f, paintTextRegular)
                val truncName = if (st.fullName.length > 20) st.fullName.take(18) + ".." else st.fullName
                canvas.drawText(truncName, 112f, currentY + 10f, paintTextBold)
                val classRoom = "${st.className} • ${st.roomName}".let { if (it.length > 18) it.take(16) + ".." else it }
                canvas.drawText(classRoom, 225f, currentY + 10f, paintTextRegular)
                canvas.drawText("$sHadir H / $sAbsen A", 320f, currentY + 10f, paintTextRegular)
                canvas.drawText("$jHadir H / $jAbsen A", 395f, currentY + 10f, paintTextRegular)
                canvas.drawText("${totSakit}S/${totIzin}I/${totAlpa}A", 470f, currentY + 10f, paintTextRegular)
                canvas.drawText("$totalPct%", 528f, currentY + 10f, paintTextBold)

                currentY += 16f
                canvas.drawLine(35f, currentY - 2f, 560f, currentY - 2f, paintDivider)
            }

            if (currentY + 85f > maxY) {
                drawFooter(canvas)
                document.finishPage(page)
                currentPageNumber++
                page = document.startPage(
                    PdfDocument.PageInfo.Builder(pageInfo.pageWidth, pageInfo.pageHeight, currentPageNumber).create()
                )
                canvas = page.canvas
                drawHeader(canvas, false)
                currentY = 55f
            } else {
                currentY += 18f
            }

            canvas.drawText("PENGESAHAN ARSIP LAPORAN PRESENSI BULANAN", 35f, currentY, paintSectionTitle)
            val sigLeftX = 55f
            val sigRightX = 370f
            val namesY = currentY + 52f

            canvas.drawText("Koordinator Keamanan & Presensi,", sigLeftX, currentY + 15f, paintSubHeader)
            canvas.drawText("Pengasuh Utama Pondok Pesantren,", sigRightX, currentY + 15f, paintSubHeader)

            canvas.drawText("($officerName)", sigLeftX, namesY, paintTextBold)
            canvas.drawText("(${institution.leaderName})", sigRightX, namesY, paintTextBold)

            canvas.drawText("Pengurus Presensi Santri & Jamaah", sigLeftX, namesY + 12f, paintTextSmall)
            canvas.drawText("Pengasuh ${institution.institutionName}", sigRightX, namesY + 12f, paintTextSmall)

            drawFooter(canvas)
            document.finishPage(page)

            val dir = File(context.getExternalFilesDir(null) ?: context.cacheDir, "laporan_presensi")
            if (!dir.exists()) dir.mkdirs()
            val sanitizedMonth = PdfReportGenerator.sanitizeFileName(monthLabel)
            val pdfFile = File(dir, "Laporan_Presensi_Bulanan_${sanitizedMonth}.pdf")
            val outputStream = FileOutputStream(pdfFile)
            document.writeTo(outputStream)
            document.close()
            outputStream.close()
            pdfFile
        } catch (e: Exception) {
            if (com.example.BuildConfig.DEBUG) e.printStackTrace()
            null
        }
    }

    fun shareMonthlyAttendancePdf(
        context: Context,
        pdfFile: File,
        monthLabel: String,
        institution: InstitutionSettings = InstitutionSettings()
    ) {
        try {
            val uri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                pdfFile
            )
            val shareMessage = "Assalamu'alaikum Wr. Wb.\n\n" +
                "Berikut terlampir *Arsip Laporan Presensi Bulanan Santri & Shalat Jamaah* " +
                "${institution.institutionName} untuk periode *$monthLabel* dalam format PDF resmi.\n\n" +
                "Dokumen ini mencakup statistik kehadiran harian santri (Madin & Kegiatan Asrama) serta presensi Shalat Jamaah 5 Waktu."

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Laporan Presensi Bulanan - $monthLabel (${institution.institutionName})")
                putExtra(Intent.EXTRA_TEXT, shareMessage)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Bagikan Laporan Presensi Bulanan ($monthLabel)")
            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(chooser)
        } catch (e: Exception) {
            if (com.example.BuildConfig.DEBUG) e.printStackTrace()
            android.widget.Toast.makeText(
                context,
                "File PDF tersimpan di: ${pdfFile.absolutePath}",
                android.widget.Toast.LENGTH_LONG
            ).show()
        }
    }

    fun openMonthlyAttendancePdf(
        context: Context,
        pdfFile: File
    ) {
        try {
            val uri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                pdfFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Buka Laporan PDF"))
        } catch (e: Exception) {
            if (com.example.BuildConfig.DEBUG) e.printStackTrace()
            android.widget.Toast.makeText(
                context,
                "Tidak ditemukan aplikasi pembuka PDF. File tersimpan di: ${pdfFile.name}",
                android.widget.Toast.LENGTH_LONG
            ).show()
        }
    }

    fun generatePiketSchedulePdf(
        context: Context,
        schedules: List<DormPiketAssignment>,
        filterDayLabel: String = "Semua Hari & Minggu Ro'an",
        dormCount: Int = 2,
        totalStudentsCount: Int = 0,
        institution: InstitutionSettings = InstitutionSettings(),
        officerName: String = "Admin Pesantren & Pengurus Kebersihan"
    ): File? {
        return try {
            val document = PdfDocument()
            val pageWidth = 595
            val pageHeight = 842
            var currentPageNumber = 1

            val paintHeaderTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(154, 52, 18)
                textSize = 13.5f
                isFakeBoldText = true
            }
            val paintSubHeader = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(75, 85, 99)
                textSize = 9f
            }
            val paintSectionTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(154, 52, 18)
                textSize = 10.5f
                isFakeBoldText = true
            }
            val paintTableHeaderBg = Paint().apply {
                color = Color.rgb(154, 52, 18)
                style = Paint.Style.FILL
            }
            val paintRoanHeaderBg = Paint().apply {
                color = Color.rgb(180, 83, 9)
                style = Paint.Style.FILL
            }
            val paintTableHeaderText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 8f
                isFakeBoldText = true
            }
            val paintRowEvenBg = Paint().apply {
                color = Color.rgb(243, 244, 246)
                style = Paint.Style.FILL
            }
            val paintRowRoanBg = Paint().apply {
                color = Color.rgb(254, 243, 199)
                style = Paint.Style.FILL
            }
            val paintCardBg = Paint().apply {
                color = Color.rgb(255, 247, 237)
                style = Paint.Style.FILL
            }
            val paintCardBorder = Paint().apply {
                color = Color.rgb(249, 115, 22)
                style = Paint.Style.STROKE
                strokeWidth = 1f
            }
            val paintTextBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(17, 24, 39)
                textSize = 8f
                isFakeBoldText = true
            }
            val paintTextRegular = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(31, 41, 55)
                textSize = 7.8f
            }
            val paintTextSmall = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(107, 114, 128)
                textSize = 7.2f
            }
            val paintDivider = Paint().apply {
                color = Color.rgb(209, 213, 219)
                strokeWidth = 0.8f
            }

            val dateStr = SimpleDateFormat("dd MMMM yyyy, HH:mm", Locale.forLanguageTag("id-ID")).format(Date())

            fun drawPageHeader(canvas: Canvas, isFirstPage: Boolean): Float {
                var y = 36f
                if (isFirstPage) {
                    canvas.drawText(institution.institutionName.uppercase(), 35f, y, paintHeaderTitle)
                    y += 13f
                    canvas.drawText(institution.address, 35f, y, paintSubHeader)
                    y += 12f
                    canvas.drawText("JADWAL PIKET KEBERSIHAN LINGKUNGAN PESANTREN & RO'AN MINGGU (2 TINGKAT)", 35f, y, paintSectionTitle)
                    y += 10f
                    canvas.drawLine(35f, y, 560f, y, paintDivider)
                    y += 14f

                    canvas.drawRect(35f, y, 560f, y + 48f, paintCardBg)
                    canvas.drawRect(35f, y, 560f, y + 48f, paintCardBorder)

                    val asramaCount = schedules.count { it.areaCategory == PiketAreaCategory.ASRAMA }
                    val terasCount = schedules.count { it.areaCategory == PiketAreaCategory.TERAS }
                    val halamanCount = schedules.count { it.areaCategory == PiketAreaCategory.HALAMAN }
                    val roanCount = schedules.count { it.isSundayRoan }

                    canvas.drawText("Cakupan Jadwal: $filterDayLabel  •  Dicetak: $dateStr WIB", 43f, y + 13f, paintTextBold)
                    canvas.drawText(
                        "Struktur Gedung: 2 Tingkat (Lantai 1 & Lantai 2)  •  Jumlah Asrama: $dormCount Asrama (Masing-masing 3 Kamar = ${dormCount * 3} Kamar)",
                        43f,
                        y + 26f,
                        paintTextRegular
                    )
                    canvas.drawText(
                        "Total Titik Tugas: ${schedules.size} Lokasi (Asrama: $asramaCount | Teras: $terasCount | Halaman: $halamanCount | Minggu Ro'an: $roanCount)  •  Santri: $totalStudentsCount",
                        43f,
                        y + 39f,
                        paintTextRegular
                    )
                    y += 60f
                } else {
                    canvas.drawText(
                        "JADWAL PIKET KEBERSIHAN & RO'AN MINGGU - ${institution.institutionName.uppercase()} (Hal. $currentPageNumber)",
                        35f,
                        y,
                        paintSubHeader
                    )
                    y += 8f
                    canvas.drawLine(35f, y, 560f, y, paintDivider)
                    y += 14f
                }
                return y
            }

            fun drawTableHeader(canvas: Canvas, topY: Float, isRoanSection: Boolean = false): Float {
                canvas.drawRect(
                    35f,
                    topY,
                    560f,
                    topY + 18f,
                    if (isRoanSection) paintRoanHeaderBg else paintTableHeaderBg
                )
                canvas.drawText("NO", 39f, topY + 12f, paintTableHeaderText)
                canvas.drawText("HARI", 58f, topY + 12f, paintTableHeaderText)
                canvas.drawText("TINGKAT & AREA", 112f, topY + 12f, paintTableHeaderText)
                canvas.drawText("LOKASI ASRAMA (3 KAMAR) / TERAS / HALAMAN", 198f, topY + 12f, paintTableHeaderText)
                canvas.drawText("NAMA SANTRI PETUGAS", 375f, topY + 12f, paintTableHeaderText)
                canvas.drawText("STATUS", 515f, topY + 12f, paintTableHeaderText)
                return topY + 22f
            }

            fun drawFooter(canvas: Canvas) {
                canvas.drawLine(35f, 804f, 560f, 804f, paintDivider)
                canvas.drawText(
                    "Dokumen Resmi NISWA (${institution.institutionName}) • Khusus Admin Pesantren & Pengurus • Hal. $currentPageNumber",
                    35f,
                    818f,
                    paintTextSmall
                )
            }

            var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, currentPageNumber).create()
            var page = document.startPage(pageInfo)
            var canvas = page.canvas
            var currentY = drawPageHeader(canvas, true)
            currentY = drawTableHeader(canvas, currentY, false)
            val maxY = 740f

            schedules.forEachIndexed { idx, item ->
                if (currentY + 26f > maxY) {
                    drawFooter(canvas)
                    document.finishPage(page)
                    currentPageNumber++
                    pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, currentPageNumber).create()
                    page = document.startPage(pageInfo)
                    canvas = page.canvas
                    currentY = drawPageHeader(canvas, false)
                    currentY = drawTableHeader(canvas, currentY, item.isSundayRoan)
                }

                if (item.isSundayRoan) {
                    canvas.drawRect(35f, currentY - 3f, 560f, currentY + 21f, paintRowRoanBg)
                } else if (idx % 2 == 1) {
                    canvas.drawRect(35f, currentY - 3f, 560f, currentY + 21f, paintRowEvenBg)
                }

                val dayText = if (item.isSundayRoan) "MINGGU (RO'AN)" else item.dayName
                val floorAndArea = "${item.floorLevel.shortLabel} • ${item.areaCategory.name}"
                val locTitle = item.roomName.let { if (it.length > 32) it.take(30) + ".." else it }
                val subTask = item.areaTask.let { if (it.length > 38) it.take(36) + ".." else it }

                val studentsJoined = item.assignedStudents.joinToString(", ")
                val studentsLine1 = if (studentsJoined.length > 28) studentsJoined.take(28) else studentsJoined
                val studentsLine2 = if (studentsJoined.length > 28) {
                    studentsJoined.drop(28).let { if (it.length > 28) it.take(26) + ".." else it }
                } else {
                    ""
                }

                canvas.drawText("${idx + 1}", 39f, currentY + 7f, paintTextRegular)
                canvas.drawText(dayText.take(12), 58f, currentY + 7f, paintTextBold)
                canvas.drawText(floorAndArea, 112f, currentY + 7f, paintTextBold)
                canvas.drawText(item.roomNumberLabel.take(18), 112f, currentY + 16f, paintTextSmall)

                canvas.drawText(locTitle, 198f, currentY + 7f, paintTextBold)
                canvas.drawText(subTask, 198f, currentY + 16f, paintTextSmall)

                canvas.drawText(studentsLine1, 375f, currentY + 7f, paintTextRegular)
                if (studentsLine2.isNotEmpty()) {
                    canvas.drawText(studentsLine2, 375f, currentY + 16f, paintTextSmall)
                } else {
                    canvas.drawText("${item.assignedStudents.size} Santri", 375f, currentY + 16f, paintTextSmall)
                }

                val statusLabel = if (item.isCompleted) "Selesai" else "Terjadwal"
                canvas.drawText(statusLabel, 515f, currentY + 11f, paintTextBold)

                currentY += 24f
                canvas.drawLine(35f, currentY - 3f, 560f, currentY - 3f, paintDivider)
            }

            if (currentY + 75f > maxY) {
                drawFooter(canvas)
                document.finishPage(page)
                currentPageNumber++
                pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, currentPageNumber).create()
                page = document.startPage(pageInfo)
                canvas = page.canvas
                currentY = drawPageHeader(canvas, false)
            } else {
                currentY += 16f
            }

            canvas.drawText("PENGESAHAN JADWAL PIKET KEBERSIHAN & RO'AN PESANTREN", 35f, currentY, paintSectionTitle)
            val sigLeftX = 50f
            val sigRightX = 365f
            val namesY = currentY + 46f

            canvas.drawText("Admin Pesantren / Pengurus Kebersihan,", sigLeftX, currentY + 14f, paintSubHeader)
            canvas.drawText("Mengetahui, Pengasuh Pondok Pesantren,", sigRightX, currentY + 14f, paintSubHeader)

            canvas.drawText("($officerName)", sigLeftX, namesY, paintTextBold)
            canvas.drawText("(${institution.leaderName})", sigRightX, namesY, paintTextBold)

            canvas.drawText("Koordinator Piket Asrama, Teras & Halaman", sigLeftX, namesY + 11f, paintTextSmall)
            canvas.drawText("Pimpinan ${institution.institutionName}", sigRightX, namesY + 11f, paintTextSmall)

            drawFooter(canvas)
            document.finishPage(page)

            val dir = File(context.getExternalFilesDir(null) ?: context.cacheDir, "jadwal_piket")
            if (!dir.exists()) dir.mkdirs()
            val sanitizedDay = PdfReportGenerator.sanitizeFileName(filterDayLabel).take(25)
            val pdfFile = File(dir, "Jadwal_Piket_Dan_Roan_${sanitizedDay}.pdf")
            val outputStream = FileOutputStream(pdfFile)
            document.writeTo(outputStream)
            document.close()
            outputStream.close()
            pdfFile
        } catch (e: Exception) {
            if (com.example.BuildConfig.DEBUG) e.printStackTrace()
            null
        }
    }

    fun printPiketSchedulePdf(
        context: Context,
        pdfFile: File,
        jobName: String = "Jadwal_Piket_Kebersihan_Pesantren"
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
                val attributes = PrintAttributes.Builder()
                    .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                    .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                    .build()
                printManager.print(jobName, printAdapter, attributes)
            } else {
                openMonthlyAttendancePdf(context, pdfFile)
            }
        } catch (e: Exception) {
            if (com.example.BuildConfig.DEBUG) e.printStackTrace()
            openMonthlyAttendancePdf(context, pdfFile)
        }
    }

    fun sharePiketSchedulePdf(
        context: Context,
        pdfFile: File,
        filterLabel: String,
        institution: InstitutionSettings = InstitutionSettings()
    ) {
        try {
            val uri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                pdfFile
            )
            val shareMessage = "Assalamu'alaikum Wr. Wb.\n\n" +
                "Berikut terlampir *Jadwal Piket Kebersihan Lingkungan Pesantren & Ro'an Hari Minggu* " +
                "(${institution.institutionName}) cakupan *$filterLabel* (Gedung 2 Tingkat: Asrama 3 Kamar/Asrama, Teras & Halaman)."

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Jadwal Piket & Ro'an Pesantren - $filterLabel")
                putExtra(Intent.EXTRA_TEXT, shareMessage)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Bagikan / Cetak PDF Jadwal Piket")
            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(chooser)
        } catch (e: Exception) {
            if (com.example.BuildConfig.DEBUG) e.printStackTrace()
            android.widget.Toast.makeText(
                context,
                "File PDF Jadwal Piket tersimpan di: ${pdfFile.absolutePath}",
                android.widget.Toast.LENGTH_LONG
            ).show()
        }
    }
}
