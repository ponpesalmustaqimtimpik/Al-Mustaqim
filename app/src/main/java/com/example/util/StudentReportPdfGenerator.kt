package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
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
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.ConsulateRegion
import com.example.data.model.DisciplineActivityRecapAggregator
import com.example.data.model.DisciplineViolationItem
import com.example.data.model.Gender
import com.example.data.model.HafalanRecord
import com.example.data.model.HafalanStatus
import com.example.data.model.InstitutionSettings
import com.example.data.model.MadinAttendanceRecord
import com.example.data.model.MadinScoreRecord
import com.example.data.model.MudikBoardingStatus
import com.example.data.model.MudikFleet
import com.example.data.model.MudikPassenger
import com.example.data.model.MudikPaymentStatus
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.PocketMoneyType
import com.example.data.model.Student
import com.example.data.model.StudentActivityScore
import com.example.data.model.StudentDisciplineSummary
import com.example.data.model.TakziranSanctionStatus
import com.example.data.model.UserProfile
import com.example.data.model.computeStudentScheduledDeductionDebt
import com.example.data.repository.SimpRepository
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Generator PDF khusus dokumen santri:
 * E-Rapor Akademik & Lengkap, Raport Tahfidz 30 Juz, Buku Induk Santri, KTS PVC ID-1, dan Manifest Mudik.
 */
object StudentReportPdfGenerator {

    fun generateStudentAcademicReportPdf(
        context: Context,
        student: Student,
        hafalanList: List<HafalanRecord>,
        attendanceList: List<AttendanceRecord>,
        activityScore: StudentActivityScore,
        institution: InstitutionSettings = InstitutionSettings()
    ): File? {
        return try {
            val document = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = document.startPage(pageInfo)
            val canvas: Canvas = page.canvas

            val paintHeader = Paint().apply {
                color = Color.rgb(194, 65, 12)
                textSize = 16f
                isFakeBoldText = true
            }
            val paintSub = Paint().apply {
                color = Color.rgb(80, 80, 80)
                textSize = 11f
            }
            val paintBody = Paint().apply {
                color = Color.rgb(30, 30, 30)
                textSize = 11f
            }
            val paintBold = Paint().apply {
                color = Color.rgb(194, 65, 12)
                textSize = 12f
                isFakeBoldText = true
            }
            val paintDivider = Paint().apply {
                color = Color.rgb(200, 200, 200)
                strokeWidth = 1.5f
            }

            var y = 50f
            canvas.drawText(institution.institutionName.uppercase(), 40f, y, paintHeader)
            y += 18f
            canvas.drawText(institution.address, 40f, y, paintSub)
            y += 15f
            canvas.drawLine(40f, y, 555f, y, paintDivider)
            y += 25f

            canvas.drawText("E-RAPOR EVALUASI SANTRI & CAPAIAN ACADEMIK", 40f, y, paintBold)
            y += 16f
            canvas.drawText("Tahun Ajaran ${institution.academicYear}", 40f, y, paintSub)
            y += 25f

            canvas.drawText("Nama Santri: ${student.fullName} (${student.gender.label})", 45f, y, paintBody)
            y += 18f
            canvas.drawText("NIS: ${student.nis} • Kelas: ${student.className} • Kamar: ${student.roomName}", 45f, y, paintBody)
            y += 18f
            canvas.drawText("Nama Wali: ${student.guardianName} (${student.guardianPhone})", 45f, y, paintBody)
            y += 25f
            canvas.drawLine(40f, y, 555f, y, paintDivider)
            y += 25f

            canvas.drawText("1. CAPAIAN TAHFIDZ AL-QUR'AN", 45f, y, paintBold)
            y += 18f
            canvas.drawText("• Capaian Terakhir: ${student.currentJuz} Juz / Target ${student.totalHafalanTarget} Juz", 55f, y, paintBody)
            y += 18f
            val totalSetoran = hafalanList.count { it.studentId == student.id }
            canvas.drawText("• Total Setoran Diverifikasi: $totalSetoran Catatan", 55f, y, paintBody)
            y += 25f

            canvas.drawText("2. KEDISIPLINAN PRESENSI SHALAT & MADIN", 45f, y, paintBold)
            y += 18f
            val stAttendance = attendanceList.filter { it.studentId == student.id }
            val totalHadir = stAttendance.count { it.status == AttendanceStatus.HADIR }
            val attPercent = if (stAttendance.isNotEmpty()) (totalHadir * 100 / stAttendance.size) else 100
            canvas.drawText("• Tingkat Kehadiran: $attPercent% ($totalHadir dari ${stAttendance.size} Sesi)", 55f, y, paintBody)
            y += 25f

            canvas.drawText("3. EVALUASI AKHLAK & SKOR KEGIATAN", 45f, y, paintBold)
            y += 18f
            canvas.drawText("• Total Skor Kegiatan: ${activityScore.totalScore} Poin", 55f, y, paintBody)
            y += 18f
            val takzirText = if (activityScore.isTakziranRequired) "Perlu Pembinaan Takzir (<75 Poin)" else "Tertib & Memenuhi Standar"
            canvas.drawText("• Status Evaluasi: $takzirText", 55f, y, paintBody)
            y += 35f

            canvas.drawLine(40f, y, 555f, y, paintDivider)
            y += 25f
            canvas.drawText("STEMPEL DIGITAL RESMI: ${institution.leaderName}", 40f, y, paintBold)
            y += 16f
            canvas.drawText("Diterbitkan sah melalui Sistem Informasi SIMP Al-Mustaqim.", 40f, y, paintSub)

            document.finishPage(page)

            val dir = File(context.getExternalFilesDir(null) ?: context.cacheDir, "raport")
            if (!dir.exists()) dir.mkdirs()
            val file = File(
                dir,
                "Raport_${PdfReportGenerator.sanitizeFileName(student.nis)}_${PdfReportGenerator.sanitizeFileName(student.fullName)}.pdf"
            )
            val outputStream = FileOutputStream(file)
            document.writeTo(outputStream)
            document.close()
            outputStream.close()
            file
        } catch (e: Exception) {
            if (com.example.BuildConfig.DEBUG) e.printStackTrace()
            null
        }
    }

    fun generateTahfidzReportPdf(
        context: Context,
        student: Student,
        hafalanList: List<HafalanRecord>,
        institution: InstitutionSettings = InstitutionSettings()
    ): File? {
        return try {
            val document = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = document.startPage(pageInfo)
            val canvas: Canvas = page.canvas

            val paintHeader = Paint().apply {
                color = Color.rgb(194, 65, 12)
                textSize = 15f
                isFakeBoldText = true
            }
            val paintSubHeader = Paint().apply {
                color = Color.rgb(80, 80, 80)
                textSize = 10f
            }
            val paintTitle = Paint().apply {
                color = Color.rgb(194, 65, 12)
                textSize = 13f
                isFakeBoldText = true
            }
            val paintBody = Paint().apply {
                color = Color.rgb(30, 30, 30)
                textSize = 10f
            }
            val paintBold = Paint().apply {
                color = Color.rgb(30, 30, 30)
                textSize = 10f
                isFakeBoldText = true
            }
            val paintDivider = Paint().apply {
                color = Color.rgb(200, 200, 200)
                strokeWidth = 1.2f
            }
            val paintBoxFillMutaqn = Paint().apply {
                color = Color.rgb(255, 237, 213)
                style = Paint.Style.FILL
            }
            val paintBoxBorderMutaqn = Paint().apply {
                color = Color.rgb(234, 88, 12)
                style = Paint.Style.STROKE
                strokeWidth = 1f
            }
            val paintBoxFillProgres = Paint().apply {
                color = Color.rgb(254, 243, 199)
                style = Paint.Style.FILL
            }
            val paintBoxBorderProgres = Paint().apply {
                color = Color.rgb(217, 119, 6)
                style = Paint.Style.STROKE
                strokeWidth = 1f
            }
            val paintBoxFillBelum = Paint().apply {
                color = Color.rgb(243, 244, 246)
                style = Paint.Style.FILL
            }
            val paintBoxBorderBelum = Paint().apply {
                color = Color.rgb(209, 213, 219)
                style = Paint.Style.STROKE
                strokeWidth = 1f
            }
            val paintGridText = Paint().apply {
                color = Color.rgb(20, 20, 20)
                textSize = 8.5f
                isFakeBoldText = true
            }
            val paintGridSub = Paint().apply {
                color = Color.rgb(100, 100, 100)
                textSize = 7f
            }

            var y = 45f

            canvas.drawText(institution.institutionName.uppercase(), 40f, y, paintHeader)
            y += 16f
            canvas.drawText(institution.address, 40f, y, paintSubHeader)
            y += 14f
            canvas.drawText("Madrasah Tahfidz Al-Qur'an 30 Juz • Telp: ${institution.phone}", 40f, y, paintSubHeader)
            y += 12f
            canvas.drawLine(40f, y, 555f, y, paintDivider)
            y += 22f

            canvas.drawText("RAPORT MUTABA'AH TAHFIDZ AL-QUR'AN 30 JUZ", 40f, y, paintTitle)
            val docNo = "DOC/TAHFIDZ/${student.nis}/${System.currentTimeMillis().toString().takeLast(4)}"
            canvas.drawText("No. Dokumen: $docNo", 380f, y, paintSubHeader)
            y += 16f
            canvas.drawText("Tahun Ajaran ${institution.academicYear} • Cetak Resmi", 40f, y, paintSubHeader)
            val sdf = SimpleDateFormat("dd MMMM yyyy", Locale.forLanguageTag("id-ID"))
            canvas.drawText("Tanggal: ${sdf.format(Date())}", 380f, y, paintSubHeader)
            y += 16f
            canvas.drawLine(40f, y, 555f, y, paintDivider)
            y += 20f

            canvas.drawText("IDENTITAS SANTRI TAHFIDZ", 40f, y, paintBold)
            y += 16f
            canvas.drawText("Nama Santri", 45f, y, paintSubHeader)
            canvas.drawText(": ${student.fullName} (${student.gender.label})", 150f, y, paintBold)
            canvas.drawText("Total Target", 370f, y, paintSubHeader)
            canvas.drawText(": 30 Juz Al-Qur'an", 440f, y, paintBold)
            y += 15f

            canvas.drawText("NIS / NISN", 45f, y, paintSubHeader)
            canvas.drawText(": ${student.nis} / ${student.nisn.ifBlank { "-" }}", 150f, y, paintBody)
            canvas.drawText("Capaian Aktif", 370f, y, paintSubHeader)
            val percent = (student.currentJuz * 100 / 30).toInt().coerceIn(0, 100)
            canvas.drawText(": ${student.currentJuz} Juz ($percent%)", 440f, y, paintBold)
            y += 15f

            canvas.drawText("Kelas & Asrama", 45f, y, paintSubHeader)
            canvas.drawText(": ${student.className} • ${student.roomName}", 150f, y, paintBody)
            canvas.drawText("Halaqah", 370f, y, paintSubHeader)
            canvas.drawText(": ${student.halaqahGroup.ifBlank { "Halaqah Tahfidz" }}", 440f, y, paintBody)
            y += 15f

            val stRecords = hafalanList.filter { it.studentId == student.id && it.status == HafalanStatus.APPROVED }
            canvas.drawText("Wali Santri", 45f, y, paintSubHeader)
            canvas.drawText(": ${student.guardianName} (${student.guardianPhone})", 150f, y, paintBody)
            canvas.drawText("Setoran Lunas", 370f, y, paintSubHeader)
            canvas.drawText(": ${stRecords.size} Catatan Verified", 440f, y, paintBody)
            y += 20f

            canvas.drawLine(40f, y, 555f, y, paintDivider)
            y += 20f

            canvas.drawText("MATRIKS CAPAIAN HAFALAN 30 JUZ", 40f, y, paintBold)
            y += 14f

            val startX = 40f
            val boxWidth = 82f
            val boxHeight = 32f
            val cols = 6
            val currentJuzNum = student.currentJuz.toInt()

            for (i in 1..30) {
                val col = (i - 1) % cols
                val row = (i - 1) / cols
                val x = startX + col * (boxWidth + 3.5f)
                val curY = y + row * (boxHeight + 4f)

                val (fillPaint, borderPaint, statusTag) = when {
                    i <= currentJuzNum -> Triple(paintBoxFillMutaqn, paintBoxBorderMutaqn, "MUTAQN")
                    i == currentJuzNum + 1 && student.currentJuz > currentJuzNum -> Triple(paintBoxFillProgres, paintBoxBorderProgres, "PROGRES")
                    else -> Triple(paintBoxFillBelum, paintBoxBorderBelum, "BELUM")
                }

                canvas.drawRoundRect(x, curY, x + boxWidth, curY + boxHeight, 4f, 4f, fillPaint)
                canvas.drawRoundRect(x, curY, x + boxWidth, curY + boxHeight, 4f, 4f, borderPaint)

                canvas.drawText("JUZ $i", x + 8f, curY + 14f, paintGridText)
                canvas.drawText("[$statusTag]", x + 8f, curY + 25f, paintGridSub)
            }

            y += (5 * (boxHeight + 4f)) + 15f
            canvas.drawLine(40f, y, 555f, y, paintDivider)
            y += 20f

            canvas.drawText("CATATAN SETORAN & EVALUASI MUNAQASYAH TERBARU", 40f, y, paintBold)
            y += 15f

            canvas.drawRect(40f, y, 555f, y + 20f, paintBoxFillBelum)
            canvas.drawText("TANGGAL", 45f, y + 14f, paintBold)
            canvas.drawText("SURAH / AYAT", 140f, y + 14f, paintBold)
            canvas.drawText("JUZ", 300f, y + 14f, paintBold)
            canvas.drawText("KELANCARAN", 345f, y + 14f, paintBold)
            canvas.drawText("USTAZ PEMBIMBING", 440f, y + 14f, paintBold)
            y += 20f

            val recentSetoran = hafalanList.filter { it.studentId == student.id }.take(5)
            if (recentSetoran.isEmpty()) {
                canvas.drawText("Belum ada catatan setoran terverifikasi.", 45f, y + 16f, paintSubHeader)
                y += 22f
            } else {
                recentSetoran.forEach { rec ->
                    canvas.drawText(rec.timestamp.take(11), 45f, y + 14f, paintBody)
                    val surahTxt = "QS. ${rec.surahName} (${rec.ayatStart}-${rec.ayatEnd})"
                    canvas.drawText(if (surahTxt.length > 25) surahTxt.take(23) + ".." else surahTxt, 140f, y + 14f, paintBody)
                    canvas.drawText("Juz ${rec.juzNumber}", 300f, y + 14f, paintBody)
                    canvas.drawText(rec.kelancaran, 345f, y + 14f, paintBody)
                    canvas.drawText(if (rec.teacherName.length > 16) rec.teacherName.take(14) + ".." else rec.teacherName, 440f, y + 14f, paintBody)
                    y += 18f
                    canvas.drawLine(40f, y, 555f, y, paintDivider)
                }
            }

            y += 25f

            canvas.drawText("PENGESAHAN DOKUMEN TAHFIDZ", 40f, y, paintBold)
            y += 16f

            val sigLeftX = 60f
            val sigRightX = 380f

            canvas.drawText("Ustaz Pembimbing Halaqah,", sigLeftX, y, paintSubHeader)
            canvas.drawText("Pengasuh Tahfidz Pesantren,", sigRightX, y, paintSubHeader)
            y += 45f

            val teacherName = recentSetoran.firstOrNull()?.teacherName ?: "Ustaz Ahmad Al-Hafidz"
            canvas.drawText("($teacherName)", sigLeftX, y, paintBold)
            canvas.drawText("(${institution.leaderName})", sigRightX, y, paintBold)
            y += 14f
            canvas.drawText("Pembimbing Halaqah", sigLeftX, y, paintSubHeader)
            canvas.drawText("Musyrif Utama Tahfidz", sigRightX, y, paintSubHeader)

            document.finishPage(page)

            val dir = File(context.getExternalFilesDir(null) ?: context.cacheDir, "raport_tahfidz")
            if (!dir.exists()) dir.mkdirs()
            val file = File(
                dir,
                "Raport_Tahfidz_30Juz_${PdfReportGenerator.sanitizeFileName(student.nis)}_${PdfReportGenerator.sanitizeFileName(student.fullName)}.pdf"
            )
            val outputStream = FileOutputStream(file)
            document.writeTo(outputStream)
            document.close()
            outputStream.close()
            file
        } catch (e: Exception) {
            if (com.example.BuildConfig.DEBUG) e.printStackTrace()
            null
        }
    }

    fun shareTahfidzReportViaWhatsApp(
        context: Context,
        student: Student,
        pdfFile: File? = null,
        institution: InstitutionSettings = InstitutionSettings()
    ) {
        val message = "Assalamu'alaikum Wr. Wb. Bapak/Ibu ${student.guardianName}.\n\n" +
            "Berikut *Raport Mutaba'ah Tahfidz Al-Qur'an 30 Juz* ananda:\n" +
            "• Nama Santri: *${student.fullName}* (${student.className})\n" +
            "• Capaian Tahfidz: *${student.currentJuz} dari 30 Juz* (${(student.currentJuz * 100 / 30).toInt()}%)\n" +
            "• Asrama / Kamar: *${student.roomName}*\n" +
            "• Halaqah: *${student.halaqahGroup.ifBlank { "Halaqah Tahfidz" }}*\n\n" +
            "Semoga ananda senantiasa istiqamah menjaga hafalan Al-Qur'an. Aamiin.\n\n" +
            "Tertanda: *${institution.leaderName}* (${institution.institutionName})"

        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
                setPackage("com.whatsapp")
            }
            if (pdfFile != null && pdfFile.exists()) {
                val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
                intent.type = "application/pdf"
                intent.putExtra(Intent.EXTRA_STREAM, uri)
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            val chooserIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
            }
            context.startActivity(Intent.createChooser(chooserIntent, "Bagikan Raport Tahfidz via WhatsApp"))
        }
    }

    fun generateAllStudentsDirectoryPdf(
        context: Context,
        students: List<Student>,
        institution: InstitutionSettings = InstitutionSettings(),
        adminUser: UserProfile? = null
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
                color = Color.rgb(30, 27, 75)
                textSize = 15f
                isFakeBoldText = true
            }
            val paintIndigoAccent = Paint().apply {
                color = Color.rgb(79, 70, 229)
                textSize = 10f
                isFakeBoldText = true
            }
            val paintSubHeader = Paint().apply {
                color = Color.rgb(100, 116, 139)
                textSize = 9f
            }
            val paintTitle = Paint().apply {
                color = Color.rgb(30, 27, 75)
                textSize = 12f
                isFakeBoldText = true
            }
            val paintTextBold = Paint().apply {
                color = Color.rgb(15, 23, 42)
                textSize = 9f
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
                color = Color.rgb(226, 232, 240)
                strokeWidth = 1f
            }
            val paintTableHeaderBg = Paint().apply {
                color = Color.rgb(238, 242, 255)
            }
            val paintRowEvenBg = Paint().apply {
                color = Color.rgb(248, 250, 252)
            }
            val paintCardBg = Paint().apply {
                color = Color.rgb(241, 245, 249)
            }

            val timeStamp = SimpleDateFormat("dd MMMM yyyy HH:mm", Locale.forLanguageTag("id-ID")).format(Date())

            fun drawRunningHeader(c: Canvas, isFirstPage: Boolean) {
                val bannerPaint = Paint().apply { color = Color.rgb(79, 70, 229) }
                c.drawRect(0f, 0f, pageWidth.toFloat(), 8f, bannerPaint)

                if (isFirstPage) {
                    c.drawText(institution.institutionName.uppercase(), 35f, 32f, paintPrimaryHeader)
                    c.drawText("BUKU INDUK BUKTI ADMINISTRASI & BIODATA SANTRI MUKIM", 35f, 46f, paintIndigoAccent)
                    c.drawText("${institution.address} · T.A. ${institution.academicYear}", 35f, 58f, paintSubHeader)
                    c.drawLine(35f, 66f, 560f, 66f, Paint().apply {
                        color = Color.rgb(79, 70, 229)
                        strokeWidth = 1.5f
                    })

                    val cardY = 74f
                    val totalCount = students.size
                    val putraCount = students.count { it.gender == Gender.PUTRA }
                    val putriCount = students.count { it.gender == Gender.PUTRI }
                    val mukimCount = students.count { it.isBoarding }

                    c.drawRoundRect(35f, cardY, 155f, cardY + 36f, 6f, 6f, paintCardBg)
                    c.drawText("TOTAL SANTRI", 42f, cardY + 12f, paintSubHeader)
                    c.drawText("$totalCount Santri", 42f, cardY + 28f, paintTitle)

                    c.drawRoundRect(165f, cardY, 295f, cardY + 36f, 6f, 6f, paintCardBg)
                    c.drawText("GENDER", 172f, cardY + 12f, paintSubHeader)
                    c.drawText("$putraCount Pa / $putriCount Pi", 172f, cardY + 28f, paintTitle)

                    c.drawRoundRect(305f, cardY, 435f, cardY + 36f, 6f, 6f, paintCardBg)
                    c.drawText("STATUS MUKIM", 312f, cardY + 12f, paintSubHeader)
                    c.drawText("$mukimCount Santri Mukim", 312f, cardY + 28f, paintTitle)

                    c.drawRoundRect(445f, cardY, 560f, cardY + 36f, 6f, 6f, paintCardBg)
                    c.drawText("TANGGAL CETAK", 452f, cardY + 12f, paintSubHeader)
                    c.drawText(SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date()), 452f, cardY + 28f, paintTitle)
                } else {
                    c.drawText("${institution.institutionName} — BUKU INDUK SANTRI (Halaman $currentPageNumber)", 35f, 25f, paintSubHeader)
                    c.drawLine(35f, 30f, 560f, 30f, paintDivider)
                }
            }

            fun drawTableHeader(c: Canvas, startY: Float): Float {
                val y = startY
                c.drawRoundRect(35f, y, 560f, y + 20f, 4f, 4f, paintTableHeaderBg)
                c.drawText("NO", 40f, y + 14f, paintTextBold)
                c.drawText("NIS / NISN", 62f, y + 14f, paintTextBold)
                c.drawText("NAMA LENGKAP SANTRI", 130f, y + 14f, paintTextBold)
                c.drawText("L/P", 260f, y + 14f, paintTextBold)
                c.drawText("KELAS & ASRAMA", 285f, y + 14f, paintTextBold)
                c.drawText("HALAQAH / TAHFIDZ", 380f, y + 14f, paintTextBold)
                c.drawText("WALI SANTRI & HP", 470f, y + 14f, paintTextBold)
                return y + 22f
            }

            fun drawPageFooter(c: Canvas) {
                val footY = 820f
                c.drawLine(35f, footY - 8f, 560f, footY - 8f, paintDivider)
                val adminName = adminUser?.name ?: "Super Admin Pesantren"
                c.drawText("Buku Induk Administrasi Santri SIMP Al-Mustaqim · Petugas: $adminName ($timeStamp)", 35f, footY, paintTextSmall)
                c.drawText("Halaman $currentPageNumber", 515f, footY, paintTextSmall)
            }

            drawRunningHeader(canvas, true)
            var currentY = 120f
            currentY = drawTableHeader(canvas, currentY)

            val maxY = 780f

            students.forEachIndexed { index, st ->
                if (currentY + 22f > maxY) {
                    drawPageFooter(canvas)
                    document.finishPage(page)

                    currentPageNumber++
                    page = document.startPage(pageInfo)
                    canvas = page.canvas

                    drawRunningHeader(canvas, false)
                    currentY = 40f
                    currentY = drawTableHeader(canvas, currentY)
                }

                if (index % 2 == 1) {
                    canvas.drawRect(35f, currentY - 2f, 560f, currentY + 18f, paintRowEvenBg)
                }

                canvas.drawText("${index + 1}", 40f, currentY + 12f, paintTextRegular)
                canvas.drawText("${st.nis} / ${st.nisn}", 62f, currentY + 12f, paintTextBold)

                val nameDisplay = if (st.fullName.length > 22) st.fullName.take(20) + ".." else st.fullName
                canvas.drawText(nameDisplay, 130f, currentY + 12f, paintTextBold)

                val genderLabel = if (st.gender == Gender.PUTRA) "L" else "P"
                canvas.drawText(genderLabel, 262f, currentY + 12f, paintTextRegular)

                val classRoom = "${st.className} · ${st.roomName}"
                val classRoomTrunc = if (classRoom.length > 18) classRoom.take(16) + ".." else classRoom
                canvas.drawText(classRoomTrunc, 285f, currentY + 12f, paintTextRegular)

                val halaqahTxt = "${st.currentJuz} Juz (${st.halaqahGroup.take(10)})"
                canvas.drawText(halaqahTxt, 380f, currentY + 12f, paintTextRegular)

                val waliTxt = "${st.guardianName} (${st.guardianPhone})"
                val waliTrunc = if (waliTxt.length > 20) waliTxt.take(18) + ".." else waliTxt
                canvas.drawText(waliTrunc, 470f, currentY + 12f, paintTextRegular)

                currentY += 20f
                canvas.drawLine(35f, currentY - 2f, 560f, currentY - 2f, paintDivider)
            }

            if (currentY + 80f > maxY) {
                drawPageFooter(canvas)
                document.finishPage(page)

                currentPageNumber++
                page = document.startPage(
                    PdfDocument.PageInfo.Builder(pageInfo.pageWidth, pageInfo.pageHeight, currentPageNumber).create()
                )
                canvas = page.canvas

                drawRunningHeader(canvas, false)
                currentY = 50f
            } else {
                currentY += 15f
            }

            val sigY = currentY
            canvas.drawText("PENGESAHAN DOKUMEN BUKU INDUK SANTRI", 35f, sigY, paintTitle)

            val sigLeftX = 60f
            val sigRightX = 380f
            val namesY = sigY + 55f

            canvas.drawText("Sekretaris & Kepala Administrasi,", sigLeftX, sigY + 16f, paintSubHeader)
            canvas.drawText("Pengasuh Utama Pondok Pesantren,", sigRightX, sigY + 16f, paintSubHeader)

            val adminTitle = adminUser?.name ?: "Ust. H. Rahmat Hidayat, S.Kom."
            canvas.drawText("($adminTitle)", sigLeftX, namesY, paintTextBold)
            canvas.drawText("(${institution.leaderName})", sigRightX, namesY, paintTextBold)

            canvas.drawText("Super Admin Administrasi SIMP", sigLeftX, namesY + 12f, paintTextSmall)
            canvas.drawText("Pengasuh Pondok Pesantren", sigRightX, namesY + 12f, paintTextSmall)

            val stampPaint = Paint().apply {
                color = Color.rgb(79, 70, 229)
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
            }
            canvas.drawCircle(440f, sigY + 38f, 26f, stampPaint)
            val stampTextPaint = Paint().apply {
                color = Color.rgb(79, 70, 229)
                textSize = 6.5f
                isFakeBoldText = true
            }
            canvas.drawText("STEMPEL RESMI", 418f, sigY + 36f, stampTextPaint)
            canvas.drawText("SIMP AL-MUSTAQIM", 413f, sigY + 44f, stampTextPaint)

            drawPageFooter(canvas)
            document.finishPage(page)

            val dir = File(context.getExternalFilesDir(null) ?: context.cacheDir, "buku_induk_santri")
            if (!dir.exists()) dir.mkdirs()
            val pdfFile = File(dir, "Buku_Induk_Santri_AlMustaqim_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())}.pdf")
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

    fun printKtsPdf(
        context: Context,
        pdfFile: File,
        jobName: String = "Cetak_KTS_PP_AlMustaqim"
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
                PdfReportGenerator.openPdfFile(context, pdfFile, "Cetak KTS PVC")
            }
        } catch (e: Exception) {
            if (com.example.BuildConfig.DEBUG) e.printStackTrace()
            PdfReportGenerator.openPdfFile(context, pdfFile, "Cetak KTS PVC")
        }
    }

    private fun loadStudentPhotoBitmap(context: Context, photoUri: String): Bitmap? {
        if (photoUri.isBlank()) return null
        return runCatching {
            val rawBytes: ByteArray? = when {
                photoUri.startsWith("data:image", ignoreCase = true) -> {
                    val b64 = photoUri.substringAfter("base64,", "")
                    if (b64.isNotBlank()) Base64.decode(b64, Base64.DEFAULT) else null
                }
                photoUri.startsWith("http://", ignoreCase = true) || photoUri.startsWith("https://", ignoreCase = true) -> {
                    val conn = (URL(photoUri).openConnection() as? HttpURLConnection)?.apply {
                        connectTimeout = 3500
                        readTimeout = 4500
                        instanceFollowRedirects = true
                    }
                    try {
                        conn?.inputStream?.use { it.readBytes() }
                    } finally {
                        conn?.disconnect()
                    }
                }
                else -> {
                    val parsed = Uri.parse(photoUri)
                    context.contentResolver.openInputStream(parsed)?.use { it.readBytes() }
                        ?: run {
                            val cleanPath = parsed.path ?: photoUri
                            val directFile = File(cleanPath)
                            if (directFile.exists()) {
                                directFile.readBytes()
                            } else {
                                val fileName = parsed.lastPathSegment?.substringAfterLast('/') ?: ""
                                val internalFile = File(File(context.filesDir, "santri_photos"), fileName)
                                if (internalFile.exists()) internalFile.readBytes() else null
                            }
                        }
                }
            }

            if (rawBytes == null || rawBytes.isEmpty()) return null

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

            var sampleSize = 1
            val targetMaxDim = 320
            while ((boundsOpts.outWidth / sampleSize) > targetMaxDim * 2 || (boundsOpts.outHeight / sampleSize) > targetMaxDim * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
        }.getOrNull()
    }

    private fun decodeSampledDrawableBitmap(
        context: Context,
        resId: Int,
        reqWidth: Int,
        reqHeight: Int
    ): Bitmap? {
        return runCatching {
            val boundsOpts = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeResource(context.resources, resId, boundsOpts)
            var sampleSize = 1
            val rawW = boundsOpts.outWidth
            val rawH = boundsOpts.outHeight
            if (rawW > reqWidth || rawH > reqHeight) {
                val halfW = rawW / 2
                val halfH = rawH / 2
                while (halfW / sampleSize >= reqWidth && halfH / sampleSize >= reqHeight) {
                    sampleSize *= 2
                }
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize.coerceAtLeast(1)
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeResource(context.resources, resId, decodeOpts)
        }.getOrNull()
    }

    fun generateAndDownloadKtsPdf(
        context: Context,
        students: List<Student>,
        institution: InstitutionSettings = InstitutionSettings()
    ): KtsPdfExportResult? {
        if (students.isEmpty()) return null
        val frontBgBitmap = decodeSampledDrawableBitmap(
            context = context,
            resId = R.drawable.kts_card_front_bg,
            reqWidth = 720,
            reqHeight = 460
        )
        val backBgBitmap = decodeSampledDrawableBitmap(
            context = context,
            resId = R.drawable.kts_card_back_bg,
            reqWidth = 720,
            reqHeight = 460
        )
        return try {
            val document = PdfDocument()
            val cardWidth = 242.6f
            val cardHeight = 153.1f
            val leftMargin = 40f
            val cardGap = 30f
            val rowHeight = cardHeight + 40f
            val startY = 80f
            val cardsPerPage = 4

            val totalPages = ((students.size + cardsPerPage - 1) / cardsPerPage).coerceAtLeast(1)

            for (pageIdx in 0 until totalPages) {
                val pageInfo = PdfDocument.PageInfo.Builder(595, 842, pageIdx + 1).create()
                val page = document.startPage(pageInfo)
                val canvas = page.canvas

                val pTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(15, 23, 42)
                    textSize = 12.5f
                    isFakeBoldText = true
                }
                val pSubtitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(100, 116, 139)
                    textSize = 8f
                }
                canvas.drawText("LEMBAR CETAK KARTU TANDA SANTRI (KTS) STANDAR PVC ID-1", 40f, 38f, pTitle)
                canvas.drawText(
                    "${institution.institutionName} • Ukuran 85.6 x 54.0 mm • Total ${students.size} Santri • Potong garis putus-putus",
                    40f,
                    52f,
                    pSubtitle
                )

                val pCutLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(160, 174, 192)
                    style = Paint.Style.STROKE
                    strokeWidth = 0.8f
                    pathEffect = android.graphics.DashPathEffect(floatArrayOf(4f, 4f), 0f)
                }
                val pScissor = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(100, 116, 139)
                    textSize = 7.2f
                }

                val fromIndex = pageIdx * cardsPerPage
                val toIndex = minOf(fromIndex + cardsPerPage, students.size)

                for (i in fromIndex until toIndex) {
                    val rowIdx = i - fromIndex
                    val topY = startY + (rowIdx * rowHeight)
                    val student = students[i]

                    canvas.drawRect(leftMargin - 2f, topY - 2f, leftMargin + cardWidth + 2f, topY + cardHeight + 2f, pCutLine)
                    canvas.drawRect(
                        leftMargin + cardWidth + cardGap - 2f,
                        topY - 2f,
                        leftMargin + cardWidth + cardGap + cardWidth + 2f,
                        topY + cardHeight + 2f,
                        pCutLine
                    )
                    canvas.drawText("Potong Depan (${i + 1})", leftMargin, topY - 4f, pScissor)
                    canvas.drawText("Potong Belakang (${i + 1})", leftMargin + cardWidth + cardGap, topY - 4f, pScissor)

                    val photoBitmap = loadStudentPhotoBitmap(context, student.photoUri)
                    try {
                        drawKtsFrontCard(
                            canvas = canvas,
                            x = leftMargin,
                            y = topY,
                            w = cardWidth,
                            h = cardHeight,
                            student = student,
                            photoBitmap = photoBitmap,
                            frontBgBitmap = frontBgBitmap
                        )
                    } finally {
                        runCatching { photoBitmap?.recycle() }
                    }
                    drawKtsBackCard(
                        canvas = canvas,
                        x = leftMargin + cardWidth + cardGap,
                        y = topY,
                        w = cardWidth,
                        h = cardHeight,
                        student = student,
                        backBgBitmap = backBgBitmap
                    )
                }

                document.finishPage(page)
            }

            val dir = File(context.getExternalFilesDir(null) ?: context.cacheDir, "kts")
            if (!dir.exists()) dir.mkdirs()
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = if (students.size == 1) {
                val s = students.first()
                "KTS_${PdfReportGenerator.sanitizeFileName(s.nis)}_${PdfReportGenerator.sanitizeFileName(s.fullName.take(22))}_$stamp.pdf"
            } else {
                "KTS_Semua_Santri_${students.size}_$stamp.pdf"
            }
            val file = File(dir, fileName)
            FileOutputStream(file).use { outputStream ->
                document.writeTo(outputStream)
            }
            document.close()

            val downloadedPath = PdfReportGenerator.savePdfToPublicDownloads(context, file, fileName)
            KtsPdfExportResult(file = file, downloadDisplayPath = downloadedPath)
        } catch (e: Exception) {
            if (com.example.BuildConfig.DEBUG) e.printStackTrace()
            null
        } finally {
            runCatching { frontBgBitmap?.recycle() }
            runCatching { backBgBitmap?.recycle() }
        }
    }

    fun generateKtsPrintableSheetPdf(
        context: Context,
        students: List<Student>,
        institution: InstitutionSettings = InstitutionSettings()
    ): File? = generateAndDownloadKtsPdf(context, students, institution)?.file

    const val BULK_KTS_CARDS_PER_A4_SHEET = 8

    fun calculateBulkKts8PerSheetPageCount(studentCount: Int): Int {
        if (studentCount <= 0) return 0
        return (studentCount + BULK_KTS_CARDS_PER_A4_SHEET - 1) / BULK_KTS_CARDS_PER_A4_SHEET
    }

    /**
     * Cetak Massal KTS Digital: 8 Kartu per Lembar A4 (Grid 2 Kolom x 4 Baris)
     * dengan garis potong putus-putus standar PVC ID-1 (85.6 x 54.0 mm).
     */
    fun generateBulkKts8PerSheetPdf(
        context: Context,
        students: List<Student>,
        institution: InstitutionSettings = InstitutionSettings()
    ): KtsPdfExportResult? {
        if (students.isEmpty()) return null
        val frontBgBitmap = decodeSampledDrawableBitmap(
            context = context,
            resId = R.drawable.kts_card_front_bg,
            reqWidth = 720,
            reqHeight = 460
        )
        return try {
            val document = PdfDocument()
            val cardWidth = 242.6f
            val cardHeight = 153.1f
            val leftMargin = 40f
            val cardGap = 30f
            val rowHeight = cardHeight + 34f
            val startY = 76f
            val cardsPerPage = BULK_KTS_CARDS_PER_A4_SHEET

            val totalPages = calculateBulkKts8PerSheetPageCount(students.size).coerceAtLeast(1)

            val pTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 23, 42)
                textSize = 12f
                isFakeBoldText = true
            }
            val pSubtitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(100, 116, 139)
                textSize = 8f
            }
            val pCutLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(160, 174, 192)
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
                pathEffect = android.graphics.DashPathEffect(floatArrayOf(4f, 4f), 0f)
            }
            val pScissor = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(100, 116, 139)
                textSize = 7.2f
            }

            for (pageIdx in 0 until totalPages) {
                val pageInfo = PdfDocument.PageInfo.Builder(595, 842, pageIdx + 1).create()
                val page = document.startPage(pageInfo)
                val canvas = page.canvas

                canvas.drawText("CETAK MASSAL KTS DIGITAL — 8 KARTU PER LEMBAR A4", 40f, 36f, pTitle)
                canvas.drawText(
                    "${institution.institutionName} • Grid 2x4 PVC ID-1 • Total ${students.size} Santri • Halaman ${pageIdx + 1}/$totalPages",
                    40f,
                    50f,
                    pSubtitle
                )

                val fromIndex = pageIdx * cardsPerPage
                val toIndex = minOf(fromIndex + cardsPerPage, students.size)

                for (i in fromIndex until toIndex) {
                    val slotIdx = i - fromIndex
                    val colIdx = slotIdx % 2
                    val rowIdx = slotIdx / 2
                    val x = leftMargin + colIdx * (cardWidth + cardGap)
                    val topY = startY + rowIdx * rowHeight
                    val student = students[i]

                    canvas.drawRect(x - 2f, topY - 2f, x + cardWidth + 2f, topY + cardHeight + 2f, pCutLine)
                    canvas.drawText("Potong KTS #${i + 1} • ${student.nis}", x, topY - 4f, pScissor)

                    val photoBitmap = loadStudentPhotoBitmap(context, student.photoUri)
                    try {
                        drawKtsFrontCard(
                            canvas = canvas,
                            x = x,
                            y = topY,
                            w = cardWidth,
                            h = cardHeight,
                            student = student,
                            photoBitmap = photoBitmap,
                            frontBgBitmap = frontBgBitmap
                        )
                    } finally {
                        runCatching { photoBitmap?.recycle() }
                    }
                }

                document.finishPage(page)
            }

            val dir = File(context.getExternalFilesDir(null) ?: context.cacheDir, "kts")
            if (!dir.exists()) dir.mkdirs()
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "KTS_Massal_8perA4_${students.size}_$stamp.pdf"
            val file = File(dir, fileName)
            FileOutputStream(file).use { outputStream ->
                document.writeTo(outputStream)
            }
            document.close()

            val downloadedPath = PdfReportGenerator.savePdfToPublicDownloads(context, file, fileName)
            KtsPdfExportResult(file = file, downloadDisplayPath = downloadedPath)
        } catch (e: Exception) {
            if (com.example.BuildConfig.DEBUG) e.printStackTrace()
            null
        } finally {
            runCatching { frontBgBitmap?.recycle() }
        }
    }

    private fun buildRubElHizbStarPath(left: Float, top: Float, width: Float, height: Float): Path {
        val vertices = arrayOf(
            0.500f to 0.004f,
            0.610f to 0.112f,
            0.862f to 0.112f,
            0.862f to 0.365f,
            0.992f to 0.500f,
            0.862f to 0.635f,
            0.862f to 0.888f,
            0.610f to 0.888f,
            0.500f to 0.996f,
            0.390f to 0.888f,
            0.138f to 0.888f,
            0.138f to 0.635f,
            0.008f to 0.500f,
            0.138f to 0.365f,
            0.138f to 0.112f,
            0.390f to 0.112f
        )
        return Path().apply {
            vertices.forEachIndexed { idx, (nx, ny) ->
                val px = left + width * nx
                val py = top + height * ny
                if (idx == 0) moveTo(px, py) else lineTo(px, py)
            }
            close()
        }
    }

    private fun drawKtsFrontCard(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        student: Student,
        photoBitmap: Bitmap?,
        frontBgBitmap: Bitmap?
    ) {
        val cardRect = RectF(x, y, x + w, y + h)
        val clipPath = Path().apply {
            addRoundRect(cardRect, 9f, 9f, Path.Direction.CW)
        }

        canvas.save()
        canvas.clipPath(clipPath)

        if (frontBgBitmap != null && !frontBgBitmap.isRecycled) {
            val pBmp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(frontBgBitmap, null, cardRect, pBmp)
        } else {
            val pBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(245, 245, 245)
                style = Paint.Style.FILL
            }
            canvas.drawRect(cardRect, pBg)
        }

        val frameLeft = x + w * 0.0943f
        val frameTop = y + h * 0.4107f
        val frameWidth = w * 0.2267f
        val frameHeight = h * 0.3839f
        val photoInnerClip = buildRubElHizbStarPath(frameLeft, frameTop, frameWidth, frameHeight)
        val isPutra = student.gender == Gender.PUTRA
        val pInnerBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isPutra) Color.rgb(209, 250, 229) else Color.rgb(252, 231, 243)
            style = Paint.Style.FILL
        }

        canvas.save()
        canvas.clipPath(photoInnerClip)
        canvas.drawPath(photoInnerClip, pInnerBg)

        if (photoBitmap != null && !photoBitmap.isRecycled) {
            val destBox = RectF(frameLeft, frameTop, frameLeft + frameWidth, frameTop + frameHeight)
            val bw = photoBitmap.width.toFloat()
            val bh = photoBitmap.height.toFloat()
            val dw = destBox.width()
            val dh = destBox.height()
            val srcRect = if (bw / bh > dw / dh) {
                val cropW = bh * (dw / dh)
                val left = ((bw - cropW) / 2f).toInt().coerceAtLeast(0)
                android.graphics.Rect(left, 0, (left + cropW.toInt()).coerceAtMost(photoBitmap.width), photoBitmap.height)
            } else {
                val cropH = bw * (dh / dw)
                val top = ((bh - cropH) / 2f).toInt().coerceAtLeast(0)
                android.graphics.Rect(0, top, photoBitmap.width, (top + cropH.toInt()).coerceAtMost(photoBitmap.height))
            }
            val pPhoto = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(photoBitmap, srcRect, destBox, pPhoto)
        } else {
            val pInitials = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isPutra) Color.rgb(6, 95, 70) else Color.rgb(190, 24, 93)
                textSize = 13f
                isFakeBoldText = true
                textAlign = Paint.Align.CENTER
            }
            val initials = student.fullName.trim().split(Regex("\\s+"))
                .take(2).joinToString("") { it.take(1).uppercase() }.ifBlank { "S" }
            canvas.drawText(initials, frameLeft + frameWidth / 2f, frameTop + frameHeight / 2f + 4.5f, pInitials)
        }
        canvas.restore()

        val bioX = x + w * 0.413f
        val valX = bioX + 31f
        var bioY = y + h * 0.395f
        val rowStep = 11.5f

        val pBioLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            textSize = 6.5f
            isFakeBoldText = true
        }
        val pBioValue = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 41, 59)
            textSize = 6.5f
            isFakeBoldText = true
        }

        val nameText = student.fullName.trim().ifBlank { "-" }.take(22)
        canvas.drawText("NAMA:", bioX, bioY, pBioLabel)
        canvas.drawText(nameText, valX, bioY, pBioValue)
        bioY += rowStep

        val nisText = student.nis.trim().ifBlank { "-" }.take(22)
        canvas.drawText("NIS:", bioX, bioY, pBioLabel)
        canvas.drawText(nisText, valX, bioY, pBioValue)
        bioY += rowStep

        val ttlText = student.birthPlaceDate.trim().ifBlank { "-" }.take(24)
        canvas.drawText("TTL:", bioX, bioY, pBioLabel)
        canvas.drawText(ttlText, valX, bioY, pBioValue)
        bioY += rowStep

        canvas.drawText("ALAMAT:", bioX, bioY, pBioLabel)
        val addrRaw = student.address.trim().ifBlank { "-" }
        val line1 = addrRaw.take(23)
        val line2 = if (addrRaw.length > 23) addrRaw.substring(23).trim().take(23) else ""
        canvas.drawText(line1, valX, bioY, pBioValue)
        if (line2.isNotBlank()) {
            canvas.drawText(line2, valX, bioY + 8.2f, pBioValue)
        }

        val pWhiteFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val pBlackDot = Paint().apply {
            color = Color.BLACK
            style = Paint.Style.FILL
        }
        val qrSize = minOf(w * 0.112f, h * 0.158f)
        val qrX = x + w * 0.720f
        val qrY = y + h * 0.8067f - (qrSize / 2f)
        canvas.drawRoundRect(RectF(qrX - 1.5f, qrY - 1.5f, qrX + qrSize + 1.5f, qrY + qrSize + 1.5f), 2f, 2f, pWhiteFill)

        val qrPayload = "SIMP-KTS|NIS:${student.nis}|ID:${student.id}|NAMA:${student.fullName}"
        val qrMatrix = runCatching {
            val hints = mapOf(
                com.google.zxing.EncodeHintType.CHARACTER_SET to "UTF-8",
                com.google.zxing.EncodeHintType.ERROR_CORRECTION to com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M,
                com.google.zxing.EncodeHintType.MARGIN to 0
            )
            com.google.zxing.qrcode.QRCodeWriter().encode(qrPayload, com.google.zxing.BarcodeFormat.QR_CODE, 0, 0, hints)
        }.getOrNull()
        if (qrMatrix != null && qrMatrix.width > 0 && qrMatrix.height > 0) {
            val cw = qrSize / qrMatrix.width.toFloat()
            val ch = qrSize / qrMatrix.height.toFloat()
            for (my in 0 until qrMatrix.height) {
                for (mx in 0 until qrMatrix.width) {
                    if (qrMatrix.get(mx, my)) {
                        canvas.drawRect(qrX + mx * cw, qrY + my * ch, qrX + (mx + 1) * cw + 0.1f, qrY + (my + 1) * ch + 0.1f, pBlackDot)
                    }
                }
            }
        }

        val sealCx = x + w * 0.9076f
        val sealCy = y + h * 0.8067f
        val issueYear = student.entryYear.filter { it.isDigit() }.take(4).ifBlank { "2027" }
        val pSealLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(69, 26, 3)
            textSize = 4.2f
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }
        val pSealYear = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(69, 26, 3)
            textSize = 5.4f
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("ISSUE", sealCx, sealCy - 0.8f, pSealLabel)
        canvas.drawText(issueYear, sealCx, sealCy + 4.8f, pSealYear)

        val fBarX = x + w * 0.728f
        val fBarY = y + h * 0.898f
        val fBarW = w * 0.240f
        val fBarH = h * 0.048f
        canvas.drawRoundRect(
            RectF(fBarX - 1f, fBarY - 0.5f, fBarX + fBarW + 1f, fBarY + h * 0.078f),
            1.5f,
            1.5f,
            pWhiteFill
        )
        val barcodePayload = student.nis.ifBlank { student.id }.trim()
        val code128 = runCatching {
            com.google.zxing.oned.Code128Writer().encode(barcodePayload, com.google.zxing.BarcodeFormat.CODE_128, 0, 0)
        }.getOrNull()
        if (code128 != null && code128.width > 0) {
            val uW = (fBarW - 3f) / code128.width.toFloat()
            for (bx in 0 until code128.width) {
                if (code128.get(bx, 0)) {
                    canvas.drawRect(fBarX + 1.5f + bx * uW, fBarY, fBarX + 1.5f + (bx + 1) * uW + 0.08f, fBarY + fBarH, pBlackDot)
                }
            }
        }
        val pBarNum = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 4.1f
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(student.nis.ifBlank { student.id }, fBarX + fBarW / 2f, fBarY + fBarH + 4.2f, pBarNum)

        canvas.restore()

        val pCardBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(203, 213, 225)
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        canvas.drawRoundRect(cardRect, 9f, 9f, pCardBorder)
    }

    private fun drawKtsBackCard(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        student: Student,
        backBgBitmap: Bitmap?
    ) {
        val cardRect = RectF(x, y, x + w, y + h)
        val clipPath = Path().apply {
            addRoundRect(cardRect, 9f, 9f, Path.Direction.CW)
        }

        canvas.save()
        canvas.clipPath(clipPath)

        if (backBgBitmap != null && !backBgBitmap.isRecycled) {
            val pBmp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(backBgBitmap, null, cardRect, pBmp)
        } else {
            val pWhiteBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            canvas.drawRect(cardRect, pWhiteBg)
        }

        val pBlack = Paint().apply {
            color = Color.BLACK
            style = Paint.Style.FILL
        }

        val barBox = RectF(
            x + w * 0.044f,
            y + h * 0.793f,
            x + w * (0.044f + 0.304f),
            y + h * (0.793f + 0.135f)
        )
        val barcodePayload = student.nis.ifBlank { student.id }.trim()
        val code128Matrix = runCatching {
            com.google.zxing.oned.Code128Writer().encode(barcodePayload, com.google.zxing.BarcodeFormat.CODE_128, 0, 0)
        }.getOrNull()
        if (code128Matrix != null && code128Matrix.width > 0) {
            val innerW = barBox.width() - 4f
            val unitW = innerW / code128Matrix.width.toFloat()
            for (bx in 0 until code128Matrix.width) {
                if (code128Matrix.get(bx, 0)) {
                    canvas.drawRect(
                        barBox.left + 2f + bx * unitW,
                        barBox.top + 1.5f,
                        barBox.left + 2f + (bx + 1) * unitW + 0.08f,
                        barBox.bottom - 6.8f,
                        pBlack
                    )
                }
            }
        }
        val pBarText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 5.2f
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(student.nis.ifBlank { student.id }, barBox.centerX(), barBox.bottom - 1.2f, pBarText)

        val qrBoxLeft = x + w * 0.875f
        val qrBoxTop = y + h * 0.798f
        val qrBoxW = w * 0.095f
        val qrBoxH = h * 0.134f
        val bQrSize = minOf(qrBoxW, qrBoxH) - 1.5f
        val bQrX = qrBoxLeft + (qrBoxW - bQrSize) / 2f
        val bQrY = qrBoxTop + (qrBoxH - bQrSize) / 2f

        val qrPayload = "SIMP-KTS|NIS:${student.nis}|ID:${student.id}|NAMA:${student.fullName}"
        val qrMatrix = runCatching {
            val hints = mapOf(
                com.google.zxing.EncodeHintType.CHARACTER_SET to "UTF-8",
                com.google.zxing.EncodeHintType.ERROR_CORRECTION to com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M,
                com.google.zxing.EncodeHintType.MARGIN to 0
            )
            com.google.zxing.qrcode.QRCodeWriter().encode(qrPayload, com.google.zxing.BarcodeFormat.QR_CODE, 0, 0, hints)
        }.getOrNull()
        if (qrMatrix != null && qrMatrix.width > 0 && qrMatrix.height > 0) {
            val cw = bQrSize / qrMatrix.width.toFloat()
            val ch = bQrSize / qrMatrix.height.toFloat()
            for (my in 0 until qrMatrix.height) {
                for (mx in 0 until qrMatrix.width) {
                    if (qrMatrix.get(mx, my)) {
                        canvas.drawRect(bQrX + mx * cw, bQrY + my * ch, bQrX + (mx + 1) * cw + 0.1f, bQrY + (my + 1) * ch + 0.1f, pBlack)
                    }
                }
            }
        }

        canvas.restore()

        val pCardBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(203, 213, 225)
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        canvas.drawRoundRect(cardRect, 9f, 9f, pCardBorder)
    }

    fun generateMudikBusManifestPdf(
        context: Context,
        fleet: MudikFleet,
        consulate: ConsulateRegion?,
        passengers: List<MudikPassenger>,
        institution: InstitutionSettings = InstitutionSettings()
    ): File? {
        return try {
            val document = PdfDocument()
            val pageWidth = 595
            val pageHeight = 842
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas

            val pHeader = Paint().apply { color = Color.rgb(20, 30, 50); textSize = 13f; isFakeBoldText = true; isAntiAlias = true }
            val pSub = Paint().apply { color = Color.DKGRAY; textSize = 7.5f; isAntiAlias = true }
            val pTitle = Paint().apply { color = Color.rgb(180, 83, 9); textSize = 11.5f; isFakeBoldText = true; textAlign = Paint.Align.CENTER; isAntiAlias = true }
            val pDocMeta = Paint().apply { color = Color.DKGRAY; textSize = 8f; textAlign = Paint.Align.CENTER; isAntiAlias = true }
            val pSectionTitle = Paint().apply { color = Color.rgb(30, 41, 59); textSize = 9f; isFakeBoldText = true; isAntiAlias = true }
            val pBody = Paint().apply { color = Color.rgb(30, 41, 59); textSize = 7.5f; isAntiAlias = true }
            val pBodyBold = Paint().apply { color = Color.rgb(30, 41, 59); textSize = 7.5f; isFakeBoldText = true; isAntiAlias = true }
            val pCenter = Paint().apply { color = Color.rgb(30, 41, 59); textSize = 7.5f; textAlign = Paint.Align.CENTER; isAntiAlias = true }

            val pDoubleLine = Paint().apply { color = Color.BLACK; strokeWidth = 1.8f; isAntiAlias = true }
            val pThinLine = Paint().apply { color = Color.LTGRAY; strokeWidth = 0.5f; isAntiAlias = true }
            val pBoxBg = Paint().apply { color = Color.rgb(248, 250, 252); style = Paint.Style.FILL }
            val pBoxBorder = Paint().apply { color = Color.rgb(203, 213, 225); style = Paint.Style.STROKE; strokeWidth = 1f }
            val pTableHeadBg = Paint().apply { color = Color.rgb(30, 41, 59); style = Paint.Style.FILL }
            val pTableHeadText = Paint().apply { color = Color.WHITE; textSize = 7.5f; isFakeBoldText = true; isAntiAlias = true }
            val pTableHeadCenter = Paint().apply { color = Color.WHITE; textSize = 7.5f; isFakeBoldText = true; textAlign = Paint.Align.CENTER; isAntiAlias = true }
            val pRowAltBg = Paint().apply { color = Color.rgb(241, 245, 249); style = Paint.Style.FILL }
            val pBadgeLunas = Paint().apply { color = Color.rgb(249, 115, 22); textSize = 7f; isFakeBoldText = true; textAlign = Paint.Align.CENTER; isAntiAlias = true }
            val pBadgeBelum = Paint().apply { color = Color.rgb(239, 68, 68); textSize = 7f; isFakeBoldText = true; textAlign = Paint.Align.CENTER; isAntiAlias = true }

            var y = 40f

            canvas.drawText(institution.institutionName.uppercase(), 40f, y, pHeader)
            y += 12f
            canvas.drawText(institution.address, 40f, y, pSub)
            y += 10f
            canvas.drawText("Telp / WhatsApp: ${institution.phone} | Email: ${institution.email}", 40f, y, pSub)
            y += 14f

            canvas.drawLine(40f, y, 555f, y, pDoubleLine)
            canvas.drawLine(40f, y + 2.5f, 555f, y + 2.5f, pThinLine)
            y += 16f

            canvas.drawText("MANIFEST RESMI ROMBONGAN MUDIK SANTRI", 297.5f, y, pTitle)
            y += 12f
            val consulateName = consulate?.namaKonsulat ?: "Konsulat Santri Pesantren"
            canvas.drawText("$consulateName • Wilayah: ${consulate?.wilayahCakupan ?: "Jalur Mudik Bersama"}", 297.5f, y, pDocMeta)
            y += 10f
            val pDocNo = Paint().apply { color = Color.DKGRAY; textSize = 7f; textAlign = Paint.Align.CENTER; isAntiAlias = true }
            canvas.drawText("Nomor Dokumen: MANIFEST-MDK/${SimpleDateFormat("yyyyMM", Locale.getDefault()).format(Date())}/${fleet.id.uppercase()}", 297.5f, y, pDocNo)
            y += 14f

            val boxTop = y
            val fleetBox = RectF(40f, boxTop, 555f, boxTop + 54f)
            canvas.drawRoundRect(fleetBox, 4f, 4f, pBoxBg)
            canvas.drawRoundRect(fleetBox, 4f, 4f, pBoxBorder)

            val occupancyPercent = (fleet.calculateOccupancyPercentage(passengers.size) * 100).toInt()
            val fY = boxTop + 13f
            canvas.drawText("• Nama Bus : ${fleet.namaArmada}", 50f, fY, pBodyBold)
            canvas.drawText("• No. Polisi : ${fleet.nomorPolisi}", 50f, fY + 12f, pBody)
            canvas.drawText("• Pengemudi : ${fleet.namaSopir} (${fleet.kontakSopir})", 50f, fY + 24f, pBody)
            canvas.drawText("• Biaya Tiket: ${SimpRepository.formatRupiah(fleet.estimasiBiayaPerSantri)} / Santri", 50f, fY + 36f, pBody)

            canvas.drawText("• Titik Kumpul : ${fleet.titikKumpulKeberangkatan}", 310f, fY, pBody)
            canvas.drawText("• Tujuan Akhir : ${fleet.titikTurunAkhir}", 310f, fY + 12f, pBody)
            canvas.drawText("• Keberangkatan : ${fleet.tanggalKeberangkatan}", 310f, fY + 24f, pBody)
            canvas.drawText("• Keterisian Kursi: ${passengers.size} dari ${fleet.kapasitasKursi} Kursi ($occupancyPercent%)", 310f, fY + 36f, pBodyBold)

            y = boxTop + 68f

            canvas.drawText("DAFTAR PENUMPANG SANTRI TERDAFTAR", 40f, y, pSectionTitle)
            y += 8f

            val headHeight = 16f
            canvas.drawRect(40f, y, 555f, y + headHeight, pTableHeadBg)
            val headTextY = y + 11f
            canvas.drawText("No", 48f, headTextY, pTableHeadCenter)
            canvas.drawText("Nama Santri", 68f, headTextY, pTableHeadText)
            canvas.drawText("Kelas & Kamar", 205f, headTextY, pTableHeadText)
            canvas.drawText("No HP Wali", 305f, headTextY, pTableHeadText)
            canvas.drawText("Titik Turun", 390f, headTextY, pTableHeadText)
            canvas.drawText("Kursi", 475f, headTextY, pTableHeadCenter)
            canvas.drawText("Bayar", 502f, headTextY, pTableHeadCenter)
            canvas.drawText("Boarding", 535f, headTextY, pTableHeadCenter)
            y += headHeight

            val rowHeight = 15f
            val maxRowsOnPage = 26
            val displayList = passengers.take(maxRowsOnPage)

            displayList.forEachIndexed { idx, psg ->
                val rowRect = RectF(40f, y, 555f, y + rowHeight)
                if (idx % 2 == 1) {
                    canvas.drawRect(rowRect, pRowAltBg)
                }
                canvas.drawLine(40f, y + rowHeight, 555f, y + rowHeight, pThinLine)

                val rY = y + 10.5f
                canvas.drawText("${idx + 1}", 48f, rY, pCenter)

                val nameTrunc = if (psg.studentName.length > 24) psg.studentName.take(22) + ".." else psg.studentName
                canvas.drawText(nameTrunc, 68f, rY, pBodyBold)

                val classDorm = "${psg.studentClass} • ${psg.dormRoom}"
                val classDormTrunc = if (classDorm.length > 18) classDorm.take(16) + ".." else classDorm
                canvas.drawText(classDormTrunc, 205f, rY, pBody)

                val phoneTrunc = if (psg.guardianPhone.length > 14) psg.guardianPhone.take(13) else psg.guardianPhone
                canvas.drawText(phoneTrunc, 305f, rY, pBody)

                val dropTrunc = if (psg.titikTurunPilihan.length > 18) psg.titikTurunPilihan.take(16) + ".." else psg.titikTurunPilihan
                canvas.drawText(dropTrunc, 390f, rY, pBody)

                canvas.drawText(psg.nomorKursi.ifBlank { "-" }, 475f, rY, pCenter)

                if (psg.statusPembayaran == MudikPaymentStatus.LUNAS) {
                    canvas.drawText("Lunas", 502f, rY, pBadgeLunas)
                } else {
                    canvas.drawText("Belum", 502f, rY, pBadgeBelum)
                }

                if (psg.statusBoarding == MudikBoardingStatus.SUDAH_NAIK_BUS) {
                    canvas.drawText("Naik", 535f, rY, pBadgeLunas)
                } else {
                    canvas.drawText("Belum", 535f, rY, pBadgeBelum)
                }

                y += rowHeight
            }

            canvas.drawRect(40f, boxTop + 76f, 555f, y, pBoxBorder)
            y += 12f

            val totalBoarded = passengers.count { it.statusBoarding == MudikBoardingStatus.SUDAH_NAIK_BUS }
            val totalUnboarded = passengers.size - totalBoarded
            val totalPaid = passengers.count { it.statusPembayaran == MudikPaymentStatus.LUNAS }

            val recapBox = RectF(40f, y, 555f, y + 22f)
            canvas.drawRoundRect(recapBox, 3f, 3f, pBoxBg)
            canvas.drawRoundRect(recapBox, 3f, 3f, pBoxBorder)
            val recapY = y + 14f
            canvas.drawText(
                "Rekapitulasi: Total ${passengers.size} Santri | Sudah Naik Bus: $totalBoarded Santri | Belum Naik: $totalUnboarded Santri | Pembayaran Lunas: $totalPaid Santri",
                48f,
                recapY,
                pBodyBold
            )
            y += 34f

            val signY = y
            val pSignTitle = Paint().apply { color = Color.DKGRAY; textSize = 7.5f; textAlign = Paint.Align.CENTER; isAntiAlias = true }
            val pSignName = Paint().apply { color = Color.BLACK; textSize = 8f; isFakeBoldText = true; textAlign = Paint.Align.CENTER; isAntiAlias = true }

            canvas.drawText("Koordinator / Ketua Konsulat,", 110f, signY, pSignTitle)
            canvas.drawText(consulateName, 110f, signY + 10f, pSignTitle)
            val coordName = consulate?.ketuaKonsulatSantri ?: "Koordinator Santri"
            canvas.drawText("($coordName)", 110f, signY + 45f, pSignName)

            canvas.drawText("Pengemudi / Driver Bus,", 297.5f, signY, pSignTitle)
            canvas.drawText(fleet.namaArmada, 297.5f, signY + 10f, pSignTitle)
            canvas.drawText("(${fleet.namaSopir})", 297.5f, signY + 45f, pSignName)

            canvas.drawText("Timpik, ${SimpleDateFormat("dd MMMM yyyy", Locale.forLanguageTag("id-ID")).format(Date())}", 480f, signY, pSignTitle)
            canvas.drawText("Kepala Seksi Kesantrian / Mudir,", 480f, signY + 10f, pSignTitle)
            canvas.drawText("(${institution.leaderName})", 480f, signY + 45f, pSignName)

            document.finishPage(page)

            val dir = File(context.getExternalFilesDir(null) ?: context.cacheDir, "mudik_manifest")
            if (!dir.exists()) dir.mkdirs()
            val safeFleetName = PdfReportGenerator.sanitizeFileName(fleet.namaArmada)
            val file = File(dir, "Manifest_Mudik_${safeFleetName}.pdf")
            val outputStream = FileOutputStream(file)
            document.writeTo(outputStream)
            document.close()
            outputStream.close()
            file
        } catch (e: Exception) {
            if (com.example.BuildConfig.DEBUG) e.printStackTrace()
            null
        }
    }

    internal fun matchesTargetMonth(
        rawDate: String,
        targetCalendar: Calendar
    ): Boolean {
        val cleaned = rawDate.trim()
        if (cleaned.isBlank()) return false
        val targetYear = targetCalendar.get(Calendar.YEAR)
        val targetMonth = targetCalendar.get(Calendar.MONTH)

        val lower = cleaned.lowercase(Locale.forLanguageTag("id-ID"))
        if (lower.startsWith("hari ini") || lower.startsWith("today")) {
            val now = Calendar.getInstance()
            return now.get(Calendar.YEAR) == targetYear && now.get(Calendar.MONTH) == targetMonth
        }

        val idLocale = Locale.forLanguageTag("id-ID")
        val candidateText = cleaned
            .substringAfter(", ", cleaned)
            .replace("WIB", "", ignoreCase = true)
            .trim()
        val formats = listOf(
            SimpleDateFormat("dd MMM yyyy, HH:mm", idLocale),
            SimpleDateFormat("dd MMM yyyy HH:mm", idLocale),
            SimpleDateFormat("dd MMMM yyyy, HH:mm", idLocale),
            SimpleDateFormat("dd MMMM yyyy", idLocale),
            SimpleDateFormat("dd MMM yyyy", idLocale),
            SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH),
            SimpleDateFormat("dd MMMM yyyy", Locale.ENGLISH),
            SimpleDateFormat("dd/MM/yyyy", Locale.US),
            SimpleDateFormat("yyyy-MM-dd", Locale.US)
        )
        for (fmt in formats) {
            fmt.isLenient = false
            val parsed = runCatching { fmt.parse(candidateText) ?: fmt.parse(cleaned) }.getOrNull()
            if (parsed != null) {
                val cal = Calendar.getInstance().apply { time = parsed }
                return cal.get(Calendar.YEAR) == targetYear && cal.get(Calendar.MONTH) == targetMonth
            }
        }

        // Fallback: token match e.g. "28 Okt 2026" or "14 Nov 2026"
        val yearMatch = Regex("""\b(20\d{2})\b""").find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (yearMatch != null && yearMatch != targetYear) return false

        val monthAliases = mapOf(
            Calendar.JANUARY to listOf("januari", "jan"),
            Calendar.FEBRUARY to listOf("februari", "feb", "pebruari"),
            Calendar.MARCH to listOf("maret", "mar"),
            Calendar.APRIL to listOf("april", "apr"),
            Calendar.MAY to listOf("mei", "may"),
            Calendar.JUNE to listOf("juni", "jun"),
            Calendar.JULY to listOf("juli", "jul"),
            Calendar.AUGUST to listOf("agustus", "agu", "agt", "aug"),
            Calendar.SEPTEMBER to listOf("september", "sep"),
            Calendar.OCTOBER to listOf("oktober", "okt", "oct"),
            Calendar.NOVEMBER to listOf("november", "nov", "nop"),
            Calendar.DECEMBER to listOf("desember", "des", "dec")
        )
        val tokens = lower.split(Regex("""[\s,/\-]+""")).filter { it.isNotBlank() }
        val expectedTokens = monthAliases[targetMonth].orEmpty()
        return tokens.any { it in expectedTokens } && (yearMatch == null || yearMatch == targetYear)
    }

    /**
     * Laporan PDF Terpadu Wali Santri (Bulan Berjalan):
     * Menggabungkan 5 bagian lengkap dalam 1 dokumen siap cetak & kirim via WhatsApp:
     * 1. Nilai Madrasah Diniyah (Madin)
     * 2. Capaian Tahfidz Al-Qur'an
     * 3. Rekap Presensi Bulan Berjalan (Jamaah/Asrama & Madin)
     * 4. Riwayat Takziran & Pembinaan Kedisiplinan
     * 5. Ringkasan & Mutasi Uang Saku
     */
    fun generateUnifiedGuardianReportPdf(
        context: Context,
        student: Student,
        attendanceList: List<AttendanceRecord>,
        madinAttendanceList: List<MadinAttendanceRecord> = emptyList(),
        hafalanList: List<HafalanRecord>,
        pocketMoneyTransactions: List<PocketMoneyTransaction>,
        currentBalance: Long,
        currentDebt: Long = 0L,
        institution: InstitutionSettings = InstitutionSettings(),
        targetCalendar: Calendar = Calendar.getInstance(),
        madinScores: List<MadinScoreRecord> = emptyList(),
        disciplineViolations: List<DisciplineViolationItem> = emptyList()
    ): File? {
        return try {
            val idLocale = Locale.forLanguageTag("id-ID")
            val monthLabel = SimpleDateFormat("MMMM yyyy", idLocale).format(targetCalendar.time)
            val monthSlug = SimpleDateFormat("yyyyMM", Locale.US).format(targetCalendar.time)
            val generatedAtLabel = SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", idLocale).format(Date())

            val document = PdfDocument()
            val pageWidth = 595
            val pageHeight = 842
            val marginLeft = 40f
            val marginRight = 555f
            val bottomLimit = 788f

            var pageNumber = 1
            var page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            var canvas = page.canvas
            var y = 44f

            val paintHeader = Paint().apply {
                color = Color.rgb(6, 78, 59)
                textSize = 15f
                isFakeBoldText = true
                isAntiAlias = true
            }
            val paintSubHeader = Paint().apply {
                color = Color.rgb(71, 85, 105)
                textSize = 9.5f
                isAntiAlias = true
            }
            val paintDocTitle = Paint().apply {
                color = Color.rgb(180, 83, 9)
                textSize = 12.5f
                isFakeBoldText = true
                isAntiAlias = true
            }
            val paintSectionTitle = Paint().apply {
                color = Color.rgb(6, 78, 59)
                textSize = 11f
                isFakeBoldText = true
                isAntiAlias = true
            }
            val paintBody = Paint().apply {
                color = Color.rgb(30, 41, 59)
                textSize = 9.5f
                isAntiAlias = true
            }
            val paintBodyBold = Paint().apply {
                color = Color.rgb(15, 23, 42)
                textSize = 9.5f
                isFakeBoldText = true
                isAntiAlias = true
            }
            val paintMuted = Paint().apply {
                color = Color.rgb(100, 116, 139)
                textSize = 8.5f
                isAntiAlias = true
            }
            val paintAmountIn = Paint().apply {
                color = Color.rgb(5, 150, 105)
                textSize = 9f
                isFakeBoldText = true
                textAlign = Paint.Align.RIGHT
                isAntiAlias = true
            }
            val paintAmountOut = Paint().apply {
                color = Color.rgb(220, 38, 38)
                textSize = 9f
                isFakeBoldText = true
                textAlign = Paint.Align.RIGHT
                isAntiAlias = true
            }
            val paintDivider = Paint().apply {
                color = Color.rgb(203, 213, 225)
                strokeWidth = 1f
            }
            val paintBoxBg = Paint().apply {
                color = Color.rgb(248, 250, 252)
                style = Paint.Style.FILL
            }
            val paintBoxBorder = Paint().apply {
                color = Color.rgb(203, 213, 225)
                style = Paint.Style.STROKE
                strokeWidth = 1f
            }
            val paintTableHeaderBg = Paint().apply {
                color = Color.rgb(6, 78, 59)
                style = Paint.Style.FILL
            }
            val paintTableHeaderText = Paint().apply {
                color = Color.WHITE
                textSize = 8.5f
                isFakeBoldText = true
                isAntiAlias = true
            }
            val paintRowAlt = Paint().apply {
                color = Color.rgb(241, 245, 249)
                style = Paint.Style.FILL
            }

            fun drawPageFooter() {
                canvas.drawLine(marginLeft, 804f, marginRight, 804f, paintDivider)
                canvas.drawText(
                    "Laporan Terpadu Wali Santri • ${student.fullName} (${student.nis}) • $monthLabel",
                    marginLeft,
                    818f,
                    paintMuted
                )
                val pPage = Paint(paintMuted).apply { textAlign = Paint.Align.RIGHT }
                canvas.drawText("Halaman $pageNumber", marginRight, 818f, pPage)
            }

            fun ensureSpace(neededHeight: Float) {
                if (y + neededHeight > bottomLimit) {
                    drawPageFooter()
                    document.finishPage(page)
                    pageNumber += 1
                    page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                    canvas = page.canvas
                    y = 42f
                    canvas.drawText(
                        "${institution.institutionName.uppercase()} — Lanjutan Laporan Wali Santri (${student.fullName})",
                        marginLeft,
                        y,
                        paintMuted
                    )
                    y += 10f
                    canvas.drawLine(marginLeft, y, marginRight, y, paintDivider)
                    y += 18f
                }
            }

            // === KOP & IDENTITAS SANTRI ===
            canvas.drawText(institution.institutionName.uppercase(), marginLeft, y, paintHeader)
            y += 15f
            canvas.drawText(institution.address, marginLeft, y, paintSubHeader)
            y += 10f
            canvas.drawLine(marginLeft, y, marginRight, y, paintDivider)
            y += 20f

            canvas.drawText("LAPORAN TERPADU WALI SANTRI — PERIODE ${monthLabel.uppercase()}", marginLeft, y, paintDocTitle)
            y += 13f
            canvas.drawText("Tahun Ajaran ${institution.academicYear} • Dicetak: $generatedAtLabel", marginLeft, y, paintMuted)
            y += 12f

            val infoRect = RectF(marginLeft, y, marginRight, y + 54f)
            canvas.drawRoundRect(infoRect, 6f, 6f, paintBoxBg)
            canvas.drawRoundRect(infoRect, 6f, 6f, paintBoxBorder)
            canvas.drawText("Nama Santri : ${student.fullName} (${student.gender.label})", marginLeft + 10f, y + 15f, paintBodyBold)
            canvas.drawText("NIS / Kelas : ${student.nis} • ${student.className}", marginLeft + 10f, y + 30f, paintBody)
            canvas.drawText("Kamar / Halaqah : ${student.roomName} • ${student.halaqahGroup.ifBlank { "Tahfidz Reguler" }}", marginLeft + 10f, y + 45f, paintBody)
            canvas.drawText("Wali Santri : ${student.guardianName}", 340f, y + 15f, paintBodyBold)
            canvas.drawText("Kontak Wali : ${student.guardianPhone.ifBlank { "-" }}", 340f, y + 30f, paintBody)
            y += 68f

            // === BAGIAN 1: NILAI MADRASAH DINIYAH (MADIN) ===
            val studentMadinScores = madinScores.filter { it.studentId == student.id }
            val avgMadinScore = if (studentMadinScores.isNotEmpty()) {
                studentMadinScores.map { it.finalScore }.average().toInt()
            } else 0

            ensureSpace(100f)
            canvas.drawText("1. NILAI MADRASAH DINIYAH (MADIN)", marginLeft, y, paintSectionTitle)
            y += 8f

            val madinBox = RectF(marginLeft, y, marginRight, y + 34f)
            canvas.drawRoundRect(madinBox, 5f, 5f, paintBoxBg)
            canvas.drawRoundRect(madinBox, 5f, 5f, paintBoxBorder)
            val madinHeadline = if (studentMadinScores.isNotEmpty()) {
                "Total Mata Pelajaran Kitab: ${studentMadinScores.size} Kitab   •   Rata-rata Nilai Akhir: $avgMadinScore"
            } else {
                "Belum ada nilai ujian Madrasah Diniyah yang dipublikasikan pada periode ini."
            }
            canvas.drawText(madinHeadline, marginLeft + 10f, y + 15f, paintBodyBold)
            canvas.drawText(
                "Kelas Madin: ${student.className}   •   Evaluasi: Presensi 30% + Ujian Lisan/Tulis & Akhlak",
                marginLeft + 10f,
                y + 28f,
                paintMuted
            )
            y += 42f

            if (studentMadinScores.isNotEmpty()) {
                ensureSpace(34f)
                canvas.drawRect(marginLeft, y, marginRight, y + 18f, paintTableHeaderBg)
                canvas.drawText("BIDANG / KITAB", marginLeft + 8f, y + 12f, paintTableHeaderText)
                canvas.drawText("SEMESTER", 285f, y + 12f, paintTableHeaderText)
                canvas.drawText("NILAI AKHIR", 390f, y + 12f, paintTableHeaderText)
                canvas.drawText("PREDIKAT", 465f, y + 12f, paintTableHeaderText)
                y += 18f

                studentMadinScores.take(10).forEachIndexed { idx, rec ->
                    ensureSpace(18f)
                    if (idx % 2 == 1) {
                        canvas.drawRect(marginLeft, y, marginRight, y + 16f, paintRowAlt)
                    }
                    val kitabLabel = "${rec.kitabCategory} — ${rec.kitabTitle}"
                    canvas.drawText(if (kitabLabel.length > 38) kitabLabel.take(36) + ".." else kitabLabel, marginLeft + 8f, y + 11.5f, paintBody)
                    canvas.drawText(rec.semester.take(18), 285f, y + 11.5f, paintBody)
                    canvas.drawText("${rec.finalScore}", 408f, y + 11.5f, paintBodyBold)
                    canvas.drawText(rec.predikat.substringBefore(" (").take(16), 465f, y + 11.5f, paintBodyBold)
                    y += 16f
                    canvas.drawLine(marginLeft, y, marginRight, y, paintDivider)
                }
                y += 12f
            } else {
                y += 4f
            }

            // === BAGIAN 2: CAPAIAN TAHFIDZ AL-QUR'AN ===
            val studentHafalanAll = hafalanList.filter { it.studentId == student.id }
            val monthHafalan = studentHafalanAll.filter { matchesTargetMonth(it.timestamp, targetCalendar) }
            val approvedCount = studentHafalanAll.count { it.status == HafalanStatus.APPROVED }
            val targetJuz = student.totalHafalanTarget.coerceAtLeast(1)
            val hafalanPct = ((student.currentJuz / targetJuz.toDouble()) * 100.0).toInt().coerceIn(0, 100)
            val avgScore = if (studentHafalanAll.isNotEmpty()) {
                studentHafalanAll.map { it.weightedScore }.average().toInt()
            } else 90

            ensureSpace(110f)
            canvas.drawText("2. CAPAIAN TAHFIDZ AL-QUR'AN", marginLeft, y, paintSectionTitle)
            y += 8f

            val tahfidzBox = RectF(marginLeft, y, marginRight, y + 36f)
            canvas.drawRoundRect(tahfidzBox, 5f, 5f, paintBoxBg)
            canvas.drawRoundRect(tahfidzBox, 5f, 5f, paintBoxBorder)
            canvas.drawText(
                "Capaian Hafalan: ${student.currentJuz} dari $targetJuz Juz ($hafalanPct%)   •   Rata-rata Nilai: $avgScore",
                marginLeft + 10f,
                y + 15f,
                paintBodyBold
            )
            canvas.drawText(
                "Setoran Bulan Ini: ${monthHafalan.size} kali   •   Total Setoran Disetujui: $approvedCount catatan   •   Kelas: ${student.className}",
                marginLeft + 10f,
                y + 29f,
                paintMuted
            )
            y += 44f

            val displayHafalan = (if (monthHafalan.isNotEmpty()) monthHafalan else studentHafalanAll).take(7)
            if (displayHafalan.isEmpty()) {
                canvas.drawText("Belum ada riwayat setoran tahfidz tercatat.", marginLeft + 4f, y + 10f, paintMuted)
                y += 20f
            } else {
                ensureSpace(34f)
                canvas.drawRect(marginLeft, y, marginRight, y + 18f, paintTableHeaderBg)
                canvas.drawText("TANGGAL", marginLeft + 8f, y + 12f, paintTableHeaderText)
                canvas.drawText("SURAH & AYAT", marginLeft + 105f, y + 12f, paintTableHeaderText)
                canvas.drawText("JUZ", 310f, y + 12f, paintTableHeaderText)
                canvas.drawText("NILAI / KELANCARAN", 350f, y + 12f, paintTableHeaderText)
                canvas.drawText("MUSYRIF", 470f, y + 12f, paintTableHeaderText)
                y += 18f

                displayHafalan.forEachIndexed { idx, rec ->
                    ensureSpace(18f)
                    if (idx % 2 == 1) {
                        canvas.drawRect(marginLeft, y, marginRight, y + 16f, paintRowAlt)
                    }
                    canvas.drawText(rec.timestamp.substringBefore(",").take(14), marginLeft + 8f, y + 11.5f, paintBody)
                    val surahLabel = "QS. ${rec.surahName} (${rec.ayatStart}-${rec.ayatEnd})"
                    canvas.drawText(if (surahLabel.length > 32) surahLabel.take(30) + ".." else surahLabel, marginLeft + 105f, y + 11.5f, paintBody)
                    canvas.drawText("${rec.juzNumber}", 310f, y + 11.5f, paintBody)
                    val gradeLabel = "${rec.weightedScore} (${rec.kelancaran.substringBefore(" ")})"
                    canvas.drawText(if (gradeLabel.length > 20) gradeLabel.take(18) + ".." else gradeLabel, 350f, y + 11.5f, paintBodyBold)
                    canvas.drawText(if (rec.teacherName.length > 14) rec.teacherName.take(12) + ".." else rec.teacherName, 470f, y + 11.5f, paintBody)
                    y += 16f
                    canvas.drawLine(marginLeft, y, marginRight, y, paintDivider)
                }
                y += 12f
            }

            // === BAGIAN 3: REKAP PRESENSI BULAN BERJALAN ===
            val studentAttendanceAll = attendanceList.filter { it.studentId == student.id }
            val studentMadinAll = madinAttendanceList.filter { it.studentId == student.id }
            val monthAttendance = studentAttendanceAll.filter { matchesTargetMonth(it.date, targetCalendar) }
            val monthMadin = studentMadinAll.filter { matchesTargetMonth(it.date, targetCalendar) }

            val combinedMonthStatuses = monthAttendance.map { it.status } + monthMadin.map { it.status }
            val presentCount = combinedMonthStatuses.count { it == AttendanceStatus.HADIR }
            val lateCount = combinedMonthStatuses.count { it == AttendanceStatus.TERLAMBAT }
            val sickCount = combinedMonthStatuses.count { it == AttendanceStatus.SAKIT }
            val permitCount = combinedMonthStatuses.count { it == AttendanceStatus.IZIN }
            val alphaCount = combinedMonthStatuses.count { it == AttendanceStatus.ALPA }
            val totalMonthSessions = combinedMonthStatuses.size
            val attendancePercent = if (totalMonthSessions > 0) {
                (((presentCount + lateCount) * 100f) / totalMonthSessions).toInt().coerceIn(0, 100)
            } else {
                val fallbackAll = studentAttendanceAll.map { it.status } + studentMadinAll.map { it.status }
                if (fallbackAll.isEmpty()) 100 else {
                    (((fallbackAll.count { it == AttendanceStatus.HADIR || it == AttendanceStatus.TERLAMBAT }) * 100f) / fallbackAll.size)
                        .toInt().coerceIn(0, 100)
                }
            }

            ensureSpace(120f)
            canvas.drawText("3. REKAP PRESENSI BULAN BERJALAN ($monthLabel)", marginLeft, y, paintSectionTitle)
            y += 8f

            val attSummaryRect = RectF(marginLeft, y, marginRight, y + 36f)
            canvas.drawRoundRect(attSummaryRect, 5f, 5f, paintBoxBg)
            canvas.drawRoundRect(attSummaryRect, 5f, 5f, paintBoxBorder)
            canvas.drawText(
                "Hadir: $presentCount   •   Terlambat: $lateCount   •   Sakit: $sickCount   •   Izin: $permitCount   •   Alpa: $alphaCount",
                marginLeft + 10f,
                y + 15f,
                paintBodyBold
            )
            canvas.drawText(
                "Total Sesi Bulan Ini: $totalMonthSessions sesi (Jamaah/Asrama: ${monthAttendance.size}, Madin: ${monthMadin.size})   •   Persentase Kehadiran: $attendancePercent%",
                marginLeft + 10f,
                y + 29f,
                paintMuted
            )
            y += 44f

            val recentAttendanceRows = (monthAttendance.map {
                Triple(it.date, it.sessionName, it.status.label)
            } + monthMadin.map {
                Triple(it.date, "Madin: ${it.sessionName}", it.status.label)
            }).take(8)

            if (recentAttendanceRows.isEmpty()) {
                canvas.drawText("Belum ada log presensi tercatat pada periode $monthLabel.", marginLeft + 4f, y + 10f, paintMuted)
                y += 20f
            } else {
                ensureSpace(34f)
                canvas.drawRect(marginLeft, y, marginRight, y + 18f, paintTableHeaderBg)
                canvas.drawText("TANGGAL", marginLeft + 8f, y + 12f, paintTableHeaderText)
                canvas.drawText("KEGIATAN / SESI", marginLeft + 115f, y + 12f, paintTableHeaderText)
                canvas.drawText("STATUS", 470f, y + 12f, paintTableHeaderText)
                y += 18f

                recentAttendanceRows.forEachIndexed { idx, (dateStr, sessionStr, statusLabel) ->
                    ensureSpace(18f)
                    if (idx % 2 == 1) {
                        canvas.drawRect(marginLeft, y, marginRight, y + 16f, paintRowAlt)
                    }
                    canvas.drawText(dateStr.take(18), marginLeft + 8f, y + 11.5f, paintBody)
                    val sessClip = if (sessionStr.length > 46) sessionStr.take(44) + ".." else sessionStr
                    canvas.drawText(sessClip, marginLeft + 115f, y + 11.5f, paintBody)
                    canvas.drawText(statusLabel, 470f, y + 11.5f, paintBodyBold)
                    y += 16f
                    canvas.drawLine(marginLeft, y, marginRight, y, paintDivider)
                }
                y += 12f
            }

            // === BAGIAN 4: REKAP KETIDAKHADIRAN TAKZIR & KEDISIPLINAN PER KEGIATAN ===
            val studentViolations = disciplineViolations.filter { it.studentId == student.id }
            val disciplineRecap = DisciplineActivityRecapAggregator.aggregateForStudent(
                studentId = student.id,
                studentName = student.fullName,
                className = student.className,
                roomName = student.roomName,
                violations = studentViolations,
                attendanceRecords = studentAttendanceAll,
                madinAttendanceRecords = studentMadinAll
            )
            val completedTakziran = disciplineRecap.totalCompletedCount
            val pendingTakziran = disciplineRecap.totalActiveCount
            val totalViolationPoints = disciplineRecap.totalActivePoints
            val compactRecapLine = DisciplineActivityRecapAggregator.formatCompactRecapSummary(
                recap = disciplineRecap,
                activeOnly = true
            )

            ensureSpace(120f)
            canvas.drawText("4. REKAP KETIDAKHADIRAN TAKZIR & KEDISIPLINAN PER KEGIATAN", marginLeft, y, paintSectionTitle)
            y += 8f

            val discBox = RectF(marginLeft, y, marginRight, y + 40f)
            canvas.drawRoundRect(discBox, 5f, 5f, paintBoxBg)
            canvas.drawRoundRect(discBox, 5f, 5f, paintBoxBorder)
            canvas.drawText(
                "Tanggungan Aktif: ${pendingTakziran}x   •   Selesai Pembinaan: ${completedTakziran}x   •   Total Catatan: ${disciplineRecap.totalCount}x   •   Poin Aktif: $totalViolationPoints",
                marginLeft + 10f,
                y + 15f,
                paintBodyBold
            )
            val clippedCompactRecap = if (compactRecapLine.length > 96) compactRecapLine.take(94) + ".." else compactRecapLine
            canvas.drawText(clippedCompactRecap, marginLeft + 10f, y + 31f, paintMuted)
            y += 48f

            if (disciplineRecap.items.isNotEmpty()) {
                ensureSpace(34f)
                canvas.drawRect(marginLeft, y, marginRight, y + 18f, paintTableHeaderBg)
                canvas.drawText("KEGIATAN TIDAK DIIKUTI (ALFA/TAKZIR)", marginLeft + 8f, y + 12f, paintTableHeaderText)
                canvas.drawText("TANGGUNGAN AKTIF", 335f, y + 12f, paintTableHeaderText)
                canvas.drawText("SELESAI PEMBINAAN", 448f, y + 12f, paintTableHeaderText)
                y += 18f

                disciplineRecap.items.forEachIndexed { idx, item ->
                    ensureSpace(18f)
                    if (idx % 2 == 1) {
                        canvas.drawRect(marginLeft, y, marginRight, y + 16f, paintRowAlt)
                    }
                    val actLabel = if (item.activityLabel.length > 44) item.activityLabel.take(42) + ".." else item.activityLabel
                    canvas.drawText("• $actLabel", marginLeft + 8f, y + 11.5f, paintBody)
                    val activeText = if (item.activeCount > 0) "${item.activeCount}x" else "0x (Lunas)"
                    canvas.drawText(activeText, 335f, y + 11.5f, paintBodyBold)
                    val doneText = if (item.completedCount > 0) "${item.completedCount}x Selesai" else "-"
                    canvas.drawText(doneText, 448f, y + 11.5f, paintBody)
                    y += 16f
                    canvas.drawLine(marginLeft, y, marginRight, y, paintDivider)
                }
                y += 12f
            } else {
                y += 4f
            }

            // === BAGIAN 5: RINGKASAN & MUTASI UANG SAKU BULAN BERJALAN ===
            val studentPocketAll = pocketMoneyTransactions.filter { it.studentId == student.id }
            val monthPocket = studentPocketAll.filter { matchesTargetMonth(it.date, targetCalendar) }
            val monthTotalIn = monthPocket.filter { it.type == PocketMoneyType.IN }.sumOf { it.amount }
            val monthTotalOut = monthPocket.filter { it.type == PocketMoneyType.OUT }.sumOf { it.amount }
            val resolvedDebt = if (currentDebt > 0L) {
                currentDebt
            } else {
                computeStudentScheduledDeductionDebt(student.id, studentPocketAll).totalAmount
            }

            ensureSpace(110f)
            canvas.drawText("5. RINGKASAN & MUTASI UANG SAKU ($monthLabel)", marginLeft, y, paintSectionTitle)
            y += 8f

            val pocketBox = RectF(marginLeft, y, marginRight, y + 40f)
            canvas.drawRoundRect(pocketBox, 5f, 5f, paintBoxBg)
            canvas.drawRoundRect(pocketBox, 5f, 5f, paintBoxBorder)
            canvas.drawText(
                "Saldo Aktif Saat Ini: ${SimpRepository.formatRupiah(currentBalance)}   •   Tunggakan Terjadwal: ${SimpRepository.formatRupiah(resolvedDebt)}",
                marginLeft + 10f,
                y + 16f,
                paintBodyBold
            )
            canvas.drawText(
                "Total Masuk Bulan Ini: ${SimpRepository.formatRupiah(monthTotalIn)}   •   Total Keluar Bulan Ini: ${SimpRepository.formatRupiah(monthTotalOut)}   •   Mutasi: ${monthPocket.size} transaksi",
                marginLeft + 10f,
                y + 31f,
                paintMuted
            )
            y += 48f

            val displayMutations = monthPocket.take(16)
            if (displayMutations.isEmpty()) {
                canvas.drawText("Belum ada mutasi uang saku pada periode $monthLabel.", marginLeft + 4f, y + 10f, paintMuted)
                y += 22f
            } else {
                ensureSpace(34f)
                canvas.drawRect(marginLeft, y, marginRight, y + 18f, paintTableHeaderBg)
                canvas.drawText("TANGGAL", marginLeft + 8f, y + 12f, paintTableHeaderText)
                canvas.drawText("KEPERLUAN / KETERANGAN", marginLeft + 105f, y + 12f, paintTableHeaderText)
                canvas.drawText("PETUGAS", 370f, y + 12f, paintTableHeaderText)
                val pHeaderRight = Paint(paintTableHeaderText).apply { textAlign = Paint.Align.RIGHT }
                canvas.drawText("NOMINAL", marginRight - 8f, y + 12f, pHeaderRight)
                y += 18f

                displayMutations.forEachIndexed { idx, trx ->
                    ensureSpace(18f)
                    if (idx % 2 == 1) {
                        canvas.drawRect(marginLeft, y, marginRight, y + 16f, paintRowAlt)
                    }
                    canvas.drawText(trx.date.substringBefore(",").take(14), marginLeft + 8f, y + 11.5f, paintBody)
                    val purpose = trx.categoryPurpose.ifBlank { trx.notes.ifBlank { trx.type.label } }
                    canvas.drawText(if (purpose.length > 42) purpose.take(40) + ".." else purpose, marginLeft + 105f, y + 11.5f, paintBody)
                    canvas.drawText(if (trx.recordedBy.length > 15) trx.recordedBy.take(13) + ".." else trx.recordedBy, 370f, y + 11.5f, paintBody)
                    val sign = if (trx.type == PocketMoneyType.IN) "+" else "-"
                    val amtPaint = if (trx.type == PocketMoneyType.IN) paintAmountIn else paintAmountOut
                    canvas.drawText("$sign${SimpRepository.formatRupiah(trx.amount)}", marginRight - 8f, y + 11.5f, amtPaint)
                    y += 16f
                    canvas.drawLine(marginLeft, y, marginRight, y, paintDivider)
                }
                y += 14f
            }

            // === PENGESAHAN DIGITAL ===
            ensureSpace(70f)
            canvas.drawLine(marginLeft, y, marginRight, y, paintDivider)
            y += 16f
            canvas.drawText("STEMPEL DIGITAL RESMI: ${institution.leaderName}", marginLeft, y, paintBodyBold)
            y += 13f
            canvas.drawText(
                "Dokumen ini diterbitkan sah oleh ${institution.institutionName} untuk laporan berkala Wali Santri.",
                marginLeft,
                y,
                paintMuted
            )

            drawPageFooter()
            document.finishPage(page)

            val dir = File(context.getExternalFilesDir(null) ?: context.cacheDir, "laporan_wali")
            if (!dir.exists()) dir.mkdirs()
            val file = File(
                dir,
                "Laporan_Terpadu_Wali_${PdfReportGenerator.sanitizeFileName(student.nis)}_${monthSlug}.pdf"
            )
            FileOutputStream(file).use { out ->
                document.writeTo(out)
            }
            document.close()
            file
        } catch (e: Exception) {
            if (com.example.BuildConfig.DEBUG) e.printStackTrace()
            null
        }
    }

    fun shareUnifiedGuardianReportViaWhatsApp(
        context: Context,
        student: Student,
        pdfFile: File?,
        attendancePercent: Int,
        currentBalance: Long,
        institution: InstitutionSettings = InstitutionSettings(),
        targetCalendar: Calendar = Calendar.getInstance()
    ) {
        val monthLabel = SimpleDateFormat("MMMM yyyy", Locale.forLanguageTag("id-ID")).format(targetCalendar.time)
        val message = "Assalamu'alaikum Wr. Wb. Bapak/Ibu ${student.guardianName}.\n\n" +
            "Berikut *Laporan Terpadu Wali Santri ($monthLabel)* ananda *${student.fullName}* (${student.className} • ${student.roomName}):\n" +
            "• Kehadiran Jamaah & Madin: *$attendancePercent%*\n" +
            "• Capaian Tahfidz Al-Qur'an: *${student.currentJuz} dari ${student.totalHafalanTarget} Juz*\n" +
            "• Saldo Uang Saku Aktif: *${SimpRepository.formatRupiah(currentBalance)}*\n\n" +
            "Rincian mutasi dan catatan lengkap terlampir pada berkas PDF.\n" +
            "Hormat kami, *${institution.leaderName}* (${institution.institutionName})."

        val pm = context.packageManager
        val targetWaPackage = when {
            PdfReportGenerator.isPackageInstalled("com.whatsapp", pm) -> "com.whatsapp"
            PdfReportGenerator.isPackageInstalled("com.whatsapp.w4b", pm) -> "com.whatsapp.w4b"
            else -> null
        }

        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                if (pdfFile != null && pdfFile.exists()) {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } else {
                    type = "text/plain"
                }
                putExtra(Intent.EXTRA_TEXT, message)
                if (targetWaPackage != null) {
                    setPackage(targetWaPackage)
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (targetWaPackage != null) {
                context.startActivity(intent)
            } else {
                context.startActivity(Intent.createChooser(intent, "Bagikan Laporan Wali PDF via WhatsApp"))
            }
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                if (pdfFile != null && pdfFile.exists()) {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } else {
                    type = "text/plain"
                }
                putExtra(Intent.EXTRA_TEXT, message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(fallback, "Bagikan Laporan Wali PDF"))
        }
    }
}
