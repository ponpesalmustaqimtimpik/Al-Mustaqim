package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.local.entity.MonthlyFeeTariffEntity
import com.example.data.model.AuditLog
import com.example.data.model.InstitutionSettings
import com.example.data.model.Invoice
import com.example.data.model.InvoiceStatus
import com.example.data.model.PocketMoneyAuditLog
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.PocketMoneyType
import com.example.data.model.Receipt
import com.example.data.model.Student
import com.example.data.model.TransaksiKeuangan
import com.example.data.model.UserProfile
import com.example.data.repository.SimpRepository
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PocketMoneyPdfReportModel(
    val documentTitle: String,
    val fileName: String,
    val monthLabel: String,
    val scopeSubtitle: String,
    val student: Student?,
    val currentBalance: Long,
    val totalIn: Long,
    val totalOut: Long,
    val totalPendingDebt: Long,
    val dailyLimit: Long?,
    val weeklyLimit: Long?,
    val limitSetterLabel: String? = null,
    val transactions: List<PocketMoneyTransaction>
)

data class PocketMoneyPdfExportResult(
    val file: File,
    val downloadDisplayPath: String?,
    val fileName: String,
    val studentName: String?,
    val transactionCount: Int
)

/**
 * Generator PDF dan dispatcher notifikasi khusus dokumen keuangan:
 * Kwitansi Pembayaran Syahriyah/Iuran, Mutasi Uang Saku, dan Laporan Audit Log.
 */
object FinancePdfGenerator {

    fun generatePaymentReceiptPdf(
        context: Context,
        receipt: Receipt,
        tariff: MonthlyFeeTariffEntity = MonthlyFeeTariffEntity(),
        institution: InstitutionSettings = InstitutionSettings()
    ): File? {
        val invoiceEquivalent = Invoice(
            id = receipt.invoiceNumber,
            invoiceNumber = receipt.invoiceNumber.removePrefix("KW-").removePrefix("KWT-"),
            studentId = receipt.studentNis,
            studentName = receipt.studentName,
            guardianName = receipt.guardianName,
            title = receipt.paymentTitle,
            category = "Iuran Bulanan",
            amount = receipt.amount,
            paidAmount = receipt.amount,
            dueDate = receipt.issuedDate,
            createdAt = receipt.issuedDate,
            status = InvoiceStatus.LUNAS,
            description = "Metode: ${receipt.paymentMethod} - ${receipt.notes}"
        )
        return generatePaymentReceiptPdf(context, invoiceEquivalent, tariff, institution)
    }

    fun generatePaymentReceiptPdf(
        context: Context,
        invoice: Invoice,
        tariff: MonthlyFeeTariffEntity = MonthlyFeeTariffEntity(),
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
            val paintSubHeader = Paint().apply {
                color = Color.rgb(80, 80, 80)
                textSize = 11f
            }
            val paintTitle = Paint().apply {
                color = Color.rgb(194, 65, 12)
                textSize = 14f
                isFakeBoldText = true
            }
            val paintText = Paint().apply {
                color = Color.rgb(30, 30, 30)
                textSize = 11f
            }
            val paintTextBold = Paint().apply {
                color = Color.rgb(30, 30, 30)
                textSize = 11f
                isFakeBoldText = true
            }
            val paintDivider = Paint().apply {
                color = Color.rgb(200, 200, 200)
                strokeWidth = 1.5f
            }
            val paintStamp = Paint().apply {
                color = Color.rgb(234, 88, 12)
                textSize = 10f
                isFakeBoldText = true
            }

            var y = 50f

            // Kop Surat Pesantren
            canvas.drawText(institution.institutionName.uppercase(), 40f, y, paintHeader)
            y += 18f
            canvas.drawText(institution.address, 40f, y, paintSubHeader)
            y += 15f
            canvas.drawText("Email: ${institution.email} • Telp: ${institution.phone}", 40f, y, paintSubHeader)
            y += 15f
            canvas.drawLine(40f, y, 555f, y, paintDivider)
            y += 30f

            // Judul Dokumen & Status
            canvas.drawText("KWITANSI BUKTI PEMBAYARAN RESMI", 40f, y, paintTitle)
            val statusLabel = if (invoice.status == InvoiceStatus.LUNAS) "[ LUNAS TERVERIFIKASI ]" else "[ TUNGGAKAN / BELUM LUNAS ]"
            canvas.drawText(statusLabel, 380f, y, paintTitle)
            y += 20f
            canvas.drawText("No. Kwitansi: KW-${invoice.invoiceNumber}", 40f, y, paintSubHeader)
            canvas.drawText("Tanggal: ${invoice.createdAt}", 380f, y, paintSubHeader)
            y += 20f
            canvas.drawLine(40f, y, 555f, y, paintDivider)
            y += 25f

            // Identitas Pembayar
            canvas.drawText("Nama Santri", 40f, y, paintSubHeader)
            canvas.drawText(": ${invoice.studentName}", 160f, y, paintTextBold)
            y += 18f
            canvas.drawText("Wali Santri", 40f, y, paintSubHeader)
            canvas.drawText(": ${invoice.guardianName}", 160f, y, paintText)
            y += 18f
            canvas.drawText("Kategori Iuran", 40f, y, paintSubHeader)
            canvas.drawText(": ${invoice.title} (${invoice.category})", 160f, y, paintText)
            y += 25f
            canvas.drawLine(40f, y, 555f, y, paintDivider)
            y += 25f

            // Rincian Komponen Iuran Resmi
            canvas.drawText("RINCIAN KOMPONEN IURAN", 40f, y, paintTextBold)
            canvas.drawText("NOMINAL", 420f, y, paintTextBold)
            y += 15f
            canvas.drawLine(40f, y, 555f, y, paintDivider)
            y += 20f

            canvas.drawText("1. Uang Makan Santri", 50f, y, paintText)
            canvas.drawText(SimpRepository.formatRupiah(tariff.uangMakan), 420f, y, paintText)
            y += 20f

            canvas.drawText("2. Infaq Pengembangan Sekolah", 50f, y, paintText)
            canvas.drawText(SimpRepository.formatRupiah(tariff.infaqSekolah), 420f, y, paintText)
            y += 20f

            canvas.drawText("3. Kas Kebersihan & Kamar", 50f, y, paintText)
            canvas.drawText(SimpRepository.formatRupiah(tariff.kasKamar), 420f, y, paintText)
            y += 20f

            canvas.drawLine(40f, y, 555f, y, paintDivider)
            y += 22f

            canvas.drawText("TOTAL DIBAYAR", 50f, y, paintTextBold)
            canvas.drawText(SimpRepository.formatRupiah(invoice.paidAmount.coerceAtLeast(tariff.totalTariff)), 420f, y, paintTextBold)
            y += 30f

            // Info Rekening Bank BRI Pesantren
            canvas.drawText("INFORMASI REKENING RESMI PENERIMA:", 40f, y, paintTextBold)
            y += 16f
            canvas.drawText("• ${tariff.bankAccountInfo}", 50f, y, paintText)
            y += 16f
            canvas.drawText("• Pengelola Keuangan: ${tariff.updatedBy}", 50f, y, paintText)
            y += 30f

            // Stempel & Tanda Tangan
            canvas.drawLine(40f, y, 555f, y, paintDivider)
            y += 25f
            canvas.drawText("STEMPEL RESMI BENDAHARA PONDOK PESANTREN AL-MUSTAQIM", 40f, y, paintStamp)
            y += 16f
            canvas.drawText("Dokumen ini diterbitkan sah secara digital dan dapat diverifikasi oleh wali santri.", 40f, y, paintSubHeader)

            document.finishPage(page)

            val dir = File(context.getExternalFilesDir(null) ?: context.cacheDir, "kwitansi")
            if (!dir.exists()) dir.mkdirs()
            val file = File(
                dir,
                "Kwitansi_${PdfReportGenerator.sanitizeFileName(invoice.invoiceNumber)}_${PdfReportGenerator.sanitizeFileName(invoice.studentName)}.pdf"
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

    @JvmName("generatePocketMoneyReportTransaksi")
    fun generatePocketMoneyReport(
        context: Context,
        transactions: List<TransaksiKeuangan>,
        month: String
    ): File? {
        val sdf = SimpleDateFormat("dd MMM yyyy HH:mm", Locale.getDefault())
        val pocketTrxs = transactions.map {
            PocketMoneyTransaction(
                id = it.id,
                studentId = it.studentId,
                studentName = it.studentName,
                amount = it.amount,
                type = if (it.type == "IN") PocketMoneyType.IN else PocketMoneyType.OUT,
                date = sdf.format(Date(it.timestamp)),
                categoryPurpose = it.description,
                recordedBy = it.recordedBy,
                referenceNo = it.referenceNo
            )
        }
        return generatePocketMoneyReport(context, pocketTrxs, month)
    }

    /**
     * Membangun model laporan uang saku (per santri atau keseluruhan) yang bersih, deterministik,
     * dan bebas kebocoran data lintas santri.
     */
    fun buildPocketMoneyReportModel(
        transactions: List<PocketMoneyTransaction>,
        month: String,
        subtitle: String = "",
        student: Student? = null,
        currentBalanceOverride: Long? = null,
        totalInOverride: Long? = null,
        totalOutOverride: Long? = null,
        pendingDebtOverride: Long? = null,
        dailyLimit: Long? = null,
        weeklyLimit: Long? = null,
        limitSetterLabel: String? = null
    ): PocketMoneyPdfReportModel {
        val safeMonth = month.trim().ifBlank {
            SimpleDateFormat("MMMM yyyy", Locale.forLanguageTag("id-ID")).format(Date())
        }
        val scopedTransactions = if (student != null) {
            transactions.filter { it.studentId == student.id }
        } else {
            transactions
        }
        val rawIn = scopedTransactions.filter { it.type == PocketMoneyType.IN }.sumOf { it.amount }
        val resolvedTotalIn = totalInOverride ?: if (student != null && rawIn == 0L && student.pocketMoney > 0L) {
            student.pocketMoney
        } else {
            rawIn
        }
        val resolvedTotalOut = totalOutOverride ?: scopedTransactions.filter { it.type == PocketMoneyType.OUT }.sumOf { it.amount }
        val resolvedBalance = (currentBalanceOverride ?: (resolvedTotalIn - resolvedTotalOut)).coerceAtLeast(0L)
        val resolvedDebt = (pendingDebtOverride ?: scopedTransactions
            .filter { it.status == PocketMoneyTransaction.STATUS_PENDING_REPAYMENT }
            .sumOf { it.remainingDebt }).coerceAtLeast(0L)

        val safeMonthSlug = PdfReportGenerator.sanitizeFileName(safeMonth).take(24)
        val fileName = if (student != null) {
            val nisSlug = PdfReportGenerator.sanitizeFileName(student.nis).take(16)
            val nameSlug = PdfReportGenerator.sanitizeFileName(student.fullName).take(26)
            "Laporan_Uang_Saku_${nisSlug}_${nameSlug}_${safeMonthSlug}.pdf"
        } else {
            "Laporan_Uang_Saku_${safeMonthSlug}.pdf"
        }

        val resolvedSubtitle = subtitle.trim().ifBlank {
            if (student != null) {
                "Santri: ${student.fullName} (NIS: ${student.nis}) • ${student.className}"
            } else {
                "Rekapitulasi Seluruh Santri"
            }
        }
        val title = if (student != null) {
            "LAPORAN UANG SAKU PER SANTRI — ${safeMonth.uppercase()}"
        } else {
            "LAPORAN MUTASI UANG SAKU SANTRI — ${safeMonth.uppercase()}"
        }

        return PocketMoneyPdfReportModel(
            documentTitle = title,
            fileName = fileName,
            monthLabel = safeMonth,
            scopeSubtitle = resolvedSubtitle,
            student = student,
            currentBalance = resolvedBalance,
            totalIn = resolvedTotalIn,
            totalOut = resolvedTotalOut,
            totalPendingDebt = resolvedDebt,
            dailyLimit = dailyLimit,
            weeklyLimit = weeklyLimit,
            limitSetterLabel = limitSetterLabel,
            transactions = scopedTransactions
        )
    }

    fun generatePocketMoneyReport(
        context: Context,
        transactions: List<PocketMoneyTransaction>,
        month: String,
        institution: InstitutionSettings = InstitutionSettings(),
        subtitle: String = ""
    ): File? = generateAndSavePocketMoneyReportPdf(
        context = context,
        transactions = transactions,
        month = month,
        institution = institution,
        subtitle = subtitle
    )?.file

    fun generateAndSavePocketMoneyReportPdf(
        context: Context,
        transactions: List<PocketMoneyTransaction>,
        month: String,
        institution: InstitutionSettings = InstitutionSettings(),
        subtitle: String = "",
        student: Student? = null,
        currentBalanceOverride: Long? = null,
        totalInOverride: Long? = null,
        totalOutOverride: Long? = null,
        pendingDebtOverride: Long? = null,
        dailyLimit: Long? = null,
        weeklyLimit: Long? = null,
        limitSetterLabel: String? = null
    ): PocketMoneyPdfExportResult? {
        var document: PdfDocument? = null
        return try {
            val model = buildPocketMoneyReportModel(
                transactions = transactions,
                month = month,
                subtitle = subtitle,
                student = student,
                currentBalanceOverride = currentBalanceOverride,
                totalInOverride = totalInOverride,
                totalOutOverride = totalOutOverride,
                pendingDebtOverride = pendingDebtOverride,
                dailyLimit = dailyLimit,
                weeklyLimit = weeklyLimit,
                limitSetterLabel = limitSetterLabel
            )

            document = PdfDocument()
            val pageWidth = 595
            val pageHeight = 842
            var currentPageNumber = 1
            var page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, currentPageNumber).create())
            var canvas = page.canvas

            val pHeader = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(6, 95, 70); textSize = 14f; isFakeBoldText = true }
            val pSub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(90, 95, 105); textSize = 8.5f }
            val pTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(15, 23, 42); textSize = 11.5f; isFakeBoldText = true; textAlign = Paint.Align.CENTER }
            val pHeadBg = Paint().apply { color = Color.rgb(6, 95, 70); style = Paint.Style.FILL }
            val pHeadText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 8f; isFakeBoldText = true }
            val pHeadTextRight = Paint(pHeadText).apply { textAlign = Paint.Align.RIGHT }
            val pBody = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(30, 41, 59); textSize = 8f }
            val pBodyBold = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(15, 23, 42); textSize = 8f; isFakeBoldText = true }
            val pIn = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(22, 163, 74); textSize = 8f; isFakeBoldText = true; textAlign = Paint.Align.RIGHT }
            val pOut = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(220, 38, 38); textSize = 8f; isFakeBoldText = true; textAlign = Paint.Align.RIGHT }
            val pRowAlt = Paint().apply { color = Color.rgb(248, 250, 252); style = Paint.Style.FILL }
            val pStudentBoxBg = Paint().apply { color = Color.rgb(248, 250, 252); style = Paint.Style.FILL }
            val pStudentBoxBorder = Paint().apply { color = Color.rgb(203, 213, 225); style = Paint.Style.STROKE; strokeWidth = 1f }
            val pSummaryBg = Paint().apply { color = Color.rgb(236, 253, 245); style = Paint.Style.FILL }
            val pSummaryBorder = Paint().apply { color = Color.rgb(16, 185, 129); style = Paint.Style.STROKE; strokeWidth = 1f }
            val pLine = Paint().apply { color = Color.rgb(203, 213, 225); strokeWidth = 0.7f }
            val pDivider = Paint().apply { color = Color.rgb(6, 95, 70); strokeWidth = 1.5f }
            val pFooter = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(100, 116, 139); textSize = 7.5f }
            val pFooterRight = Paint(pFooter).apply { textAlign = Paint.Align.RIGHT }

            val printedAt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.forLanguageTag("id-ID")).format(Date())
            val safeInstName = institution.institutionName.ifBlank { "Pondok Pesantren Al-Mustaqim" }
            val safeInstAddress = institution.address.ifBlank { "Dsn. Timpik, Kec. Susukan, Kab. Semarang" }
            val safeInstPhone = institution.phone.ifBlank { "-" }
            val cleanText: (String) -> String = { raw -> raw.replace(Regex("[\\r\\n]+"), " ").trim() }

            fun drawPageFooter(c: Canvas) {
                c.drawLine(35f, 804f, 560f, 804f, pLine)
                val footerLeft = if (model.student != null) {
                    "Laporan Uang Saku • ${cleanText(model.student.fullName)} (${model.student.nis}) • ${model.monthLabel}"
                } else {
                    "Laporan Mutasi Uang Saku • ${safeInstName} • ${model.monthLabel}"
                }
                c.drawText(footerLeft.take(78), 35f, 817f, pFooter)
                c.drawText("Halaman $currentPageNumber", 560f, 817f, pFooterRight)
            }

            fun drawPageHeader(c: Canvas, isFirstPage: Boolean): Float {
                c.drawText(cleanText(safeInstName).uppercase(), 35f, 36f, pHeader)
                c.drawText("${cleanText(safeInstAddress)} • Telp: ${cleanText(safeInstPhone)}".take(92), 35f, 49f, pSub)
                c.drawLine(35f, 56f, 560f, 56f, pDivider)
                c.drawText(cleanText(model.documentTitle).take(66), 297.5f, 73f, pTitle)
                val infoLine = "Dicetak: $printedAt WIB • Hal. $currentPageNumber • ${cleanText(model.scopeSubtitle)}"
                c.drawText(infoLine.take(96), 35f, 87f, pSub)

                var startY = 96f
                if (isFirstPage) {
                    val st = model.student
                    if (st != null) {
                        c.drawRoundRect(35f, startY, 560f, startY + 54f, 6f, 6f, pStudentBoxBg)
                        c.drawRoundRect(35f, startY, 560f, startY + 54f, 6f, 6f, pStudentBoxBorder)
                        c.drawText("Nama Santri : ${cleanText(st.fullName)} (${st.gender.label})".take(54), 46f, startY + 15f, pBodyBold)
                        c.drawText("NIS : ${cleanText(st.nis)}".take(28), 385f, startY + 15f, pBodyBold)
                        c.drawText("Kelas / Kamar : ${cleanText(st.className)} • ${cleanText(st.roomName)}".take(54), 46f, startY + 30f, pBody)
                        c.drawText("Wali : ${cleanText(st.guardianName.ifBlank { "-" })}".take(28), 385f, startY + 30f, pBody)
                        val limitLine = buildString {
                            append("Batas Keluar: ")
                            append(model.dailyLimit?.let { "${SimpRepository.formatRupiah(it)}/hr" } ?: "Sesuai Kebijakan")
                            append(" • ")
                            append(model.weeklyLimit?.let { "${SimpRepository.formatRupiah(it)}/mgg" } ?: "Rp 35.000/mgg")
                            model.limitSetterLabel?.takeIf { it.isNotBlank() }?.let { setter ->
                                append(" ($setter)")
                            }
                        }
                        c.drawText(limitLine.take(94), 46f, startY + 45f, pSub)
                        startY += 62f
                    }

                    c.drawRoundRect(35f, startY, 560f, startY + 44f, 6f, 6f, pSummaryBg)
                    c.drawRoundRect(35f, startY, 560f, startY + 44f, 6f, 6f, pSummaryBorder)
                    c.drawText("Total Setoran Masuk", 46f, startY + 15f, pSub)
                    c.drawText(SimpRepository.formatRupiah(model.totalIn), 46f, startY + 32f, Paint(pBodyBold).apply { color = Color.rgb(22, 163, 74); textSize = 10f })
                    c.drawText("Total Penarikan / Potongan", 176f, startY + 15f, pSub)
                    c.drawText(SimpRepository.formatRupiah(model.totalOut), 176f, startY + 32f, Paint(pBodyBold).apply { color = Color.rgb(220, 38, 38); textSize = 10f })
                    c.drawText(if (model.student != null) "Saldo Tersedia (${model.transactions.size} Trx)" else "Saldo Bersih (${model.transactions.size} Trx)", 328f, startY + 15f, pSub)
                    c.drawText(SimpRepository.formatRupiah(model.currentBalance), 328f, startY + 32f, Paint(pBodyBold).apply { color = Color.rgb(6, 95, 70); textSize = 10f })
                    c.drawText("Tunggakan Aktif", 460f, startY + 15f, pSub)
                    c.drawText(
                        SimpRepository.formatRupiah(model.totalPendingDebt),
                        460f,
                        startY + 32f,
                        Paint(pBodyBold).apply { color = if (model.totalPendingDebt > 0L) Color.rgb(220, 38, 38) else Color.rgb(71, 85, 105); textSize = 10f }
                    )
                    startY += 54f
                }

                c.drawRect(35f, startY, 560f, startY + 18f, pHeadBg)
                c.drawText("TANGGAL", 40f, startY + 12f, pHeadText)
                c.drawText(if (model.student != null) "NO. REF" else "SANTRI", 132f, startY + 12f, pHeadText)
                c.drawText("KEPERLUAN & STATUS", 232f, startY + 12f, pHeadText)
                c.drawText("PETUGAS", 412f, startY + 12f, pHeadText)
                c.drawText("NOMINAL", 554f, startY + 12f, pHeadTextRight)
                return startY + 20f
            }

            var y = drawPageHeader(canvas, isFirstPage = true)
            if (model.transactions.isEmpty()) {
                val emptyText = if (model.student != null) {
                    "Belum ada mutasi transaksi uang saku tercatat untuk ${cleanText(model.student.fullName)} pada filter ini."
                } else {
                    "Tidak ada transaksi uang saku pada periode/filter yang dipilih."
                }
                canvas.drawText(emptyText, 40f, y + 14f, pSub)
            } else {
                model.transactions.forEachIndexed { idx, trx ->
                    if (y > 775f) {
                        drawPageFooter(canvas)
                        document.finishPage(page)
                        currentPageNumber++
                        page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, currentPageNumber).create())
                        canvas = page.canvas
                        y = drawPageHeader(canvas, isFirstPage = false)
                    }
                    if (idx % 2 == 1) {
                        canvas.drawRect(35f, y - 2f, 560f, y + 14f, pRowAlt)
                    }
                    val statusTag = when (trx.status) {
                        PocketMoneyTransaction.STATUS_PENDING_REPAYMENT -> " [Hutang ${SimpRepository.formatRupiah(trx.remainingDebt)}]"
                        PocketMoneyTransaction.STATUS_REPAID -> " [Lunas]"
                        else -> ""
                    }
                    val isDeposit = trx.type == PocketMoneyType.IN
                    canvas.drawText(cleanText(trx.date).take(18), 40f, y + 9f, pBody)
                    val secondCol = if (model.student != null) {
                        cleanText(trx.referenceNo.ifBlank { "-" }).take(18)
                    } else {
                        cleanText(trx.studentName).take(18)
                    }
                    canvas.drawText(secondCol, 132f, y + 9f, pBodyBold)
                    canvas.drawText("${cleanText(trx.categoryPurpose)}$statusTag".take(36), 232f, y + 9f, pBody)
                    canvas.drawText(cleanText(trx.recordedBy).take(14), 412f, y + 9f, pSub)
                    val amtText = (if (isDeposit) "+" else "-") + SimpRepository.formatRupiah(trx.amount)
                    canvas.drawText(amtText, 554f, y + 9f, if (isDeposit) pIn else pOut)
                    y += 16f
                    canvas.drawLine(35f, y - 2f, 560f, y - 2f, pLine)
                }
            }

            drawPageFooter(canvas)
            document.finishPage(page)

            val dir = PdfReportGenerator.resolveWritablePdfDirectory(context, "laporan")
            val file = File(dir, model.fileName)
            FileOutputStream(file).use { outputStream ->
                document.writeTo(outputStream)
                outputStream.flush()
            }

            val downloadedPath = PdfReportGenerator.savePdfToPublicDownloads(
                context = context,
                sourceFile = file,
                displayFileName = model.fileName,
                subFolder = "NISWA_AlMustaqim"
            )

            PocketMoneyPdfExportResult(
                file = file,
                downloadDisplayPath = downloadedPath,
                fileName = model.fileName,
                studentName = model.student?.fullName,
                transactionCount = model.transactions.size
            )
        } catch (t: Throwable) {
            if (com.example.BuildConfig.DEBUG) t.printStackTrace()
            null
        } finally {
            runCatching { document?.close() }
        }
    }

    fun shareReceiptViaWhatsApp(
        context: Context,
        receipt: Receipt,
        pdfFile: File? = null,
        guardianPhone: String = "",
        tariff: MonthlyFeeTariffEntity = MonthlyFeeTariffEntity(),
        institution: InstitutionSettings = InstitutionSettings()
    ) {
        val file = pdfFile ?: generatePaymentReceiptPdf(context, receipt, tariff, institution)

        val message = "Assalamu'alaikum Wr. Wb. Bapak/Ibu ${receipt.guardianName}.\n\n" +
            "Berikut *Kwitansi Bukti Pembayaran Resmi* Pondok Pesantren Al-Mustaqim:\n" +
            "• No. Kwitansi: *${receipt.receiptNumber}*\n" +
            "• Ref. Transaksi: *${receipt.transactionRef}*\n" +
            "• Nama Santri: *${receipt.studentName}* (NIS: ${receipt.studentNis})\n" +
            "• Komponen: *${receipt.paymentTitle}*\n" +
            "• Rincian Iuran: Uang Makan Rp 350.000 + Infaq Rp 100.000 + Kas Rp 2.000\n" +
            "• Total Lunas: *${SimpRepository.formatRupiah(receipt.amount)}*\n" +
            "• Metode Pembayaran: *${receipt.paymentMethod}*\n" +
            "• Waktu Bayar: *${receipt.issuedDate}*\n" +
            "• Rekening Bank BRI: *6042-01-032699-53-0 a.n. Diyah Mitakur Raifah*\n" +
            "• Status: *LUNAS TERVERIFIKASI*\n\n" +
            "Berkas resmi Kwitansi dalam format PDF terlampir pada pesan ini.\n" +
            "Jazakumullah Khairan Katsiran atas amanah dan kerjasamanya."

        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                putExtra(Intent.EXTRA_TEXT, message)
                putExtra(Intent.EXTRA_SUBJECT, "Kwitansi Pembayaran Resmi ${receipt.studentName}")
                if (file != null && file.exists()) {
                    val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } else {
                    type = "text/plain"
                }
            }

            val pm = context.packageManager
            val targetPkg = when {
                PdfReportGenerator.isPackageInstalled("com.whatsapp", pm) -> "com.whatsapp"
                PdfReportGenerator.isPackageInstalled("com.whatsapp.w4b", pm) -> "com.whatsapp.w4b"
                else -> null
            }

            if (targetPkg != null) {
                intent.setPackage(targetPkg)
            }

            if (file != null && file.exists()) {
                val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                val resInfoList = pm.queryIntentActivities(intent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
                for (resolveInfo in resInfoList) {
                    val packageName = resolveInfo.activityInfo.packageName
                    context.grantUriPermission(packageName, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }

            context.startActivity(intent)
        } catch (e: Exception) {
            try {
                val fallbackIntent = Intent(Intent.ACTION_SEND).apply {
                    putExtra(Intent.EXTRA_TEXT, message)
                    putExtra(Intent.EXTRA_SUBJECT, "Kwitansi Pembayaran Resmi ${receipt.studentName}")
                    if (file != null && file.exists()) {
                        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    } else {
                        type = "text/plain"
                    }
                }
                val chooser = Intent.createChooser(fallbackIntent, "Kirim Kwitansi via WhatsApp")
                chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                context.startActivity(chooser)
            } catch (e2: Exception) {
                if (com.example.BuildConfig.DEBUG) e2.printStackTrace()
                android.widget.Toast.makeText(context, "Tidak dapat membuka WhatsApp", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun shareReceiptViaWhatsApp(
        context: Context,
        invoice: Invoice,
        pdfFile: File? = null,
        guardianPhone: String = "",
        tariff: MonthlyFeeTariffEntity = MonthlyFeeTariffEntity(),
        institution: InstitutionSettings = InstitutionSettings()
    ) {
        val receiptEquivalent = Receipt(
            receiptNumber = "KW-${invoice.invoiceNumber}",
            transactionRef = "REF-${invoice.invoiceNumber}",
            invoiceNumber = invoice.invoiceNumber,
            studentName = invoice.studentName,
            studentNis = "2026.01.001",
            guardianName = invoice.guardianName,
            paymentTitle = invoice.title,
            amount = invoice.paidAmount.takeIf { it > 0 } ?: invoice.amount,
            paymentMethod = "Transfer Bank BRI / DANA",
            issuedDate = invoice.createdAt.ifBlank { SimpRepository.currentDateFormatted() }
        )
        val file = pdfFile ?: generatePaymentReceiptPdf(context, invoice, tariff, institution)
        shareReceiptViaWhatsApp(context, receiptEquivalent, file, guardianPhone, tariff, institution)
    }

    fun sendPocketMoneyWithdrawalWhatsApp(
        context: Context,
        student: Student,
        amount: Long,
        remainingBalance: Long,
        purpose: String,
        dateString: String = SimpleDateFormat("EEEE, dd MMMM yyyy HH:mm", Locale.forLanguageTag("id-ID")).format(Date())
    ) {
        val rawGuardian = student.guardianName.trim()
        val greetingTarget = if (rawGuardian.isNotBlank() && !rawGuardian.contains(student.fullName, ignoreCase = true)) {
            "Bapak/Ibu $rawGuardian"
        } else {
            "Bapak/Ibu Wali Santri"
        }

        val cleanedPurpose = purpose
            .replace(Regex("\\[.*?]"), "")
            .replace(Regex("(?i)\\ba\\.?n\\.?\\s*${Regex.escape(student.fullName)}"), "")
            .replace(Regex("(?i)\\b${Regex.escape(student.fullName)}\\b"), "")
            .replace(Regex("(?i)\\b${Regex.escape(student.nickName)}\\b"), "")
            .replace(Regex("(?i)^(pengambilan|penarikan|pemotongan|ambil)\\s+(saldo\\s+)?(uang\\s+saku|uang|tabungan)(\\s+manual)?\\s*[-:•]?\\s*"), "")
            .replace(Regex("(?i)\\b(uang\\s+saku|pemotongan\\s+saldo|pengambilan\\s+uang\\s+saku)\\b"), "")
            .replace(Regex("\\(\\s*\\)"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('-', ':', '•', ',')
            .trim()
            .ifBlank { "Kebutuhan Harian" }

        val message = "Assalamu'alaikum Wr. Wb. $greetingTarget.\n\n" +
            "*Informasi Pengambilan Uang Saku*\n" +
            "• *Santri:* ${student.fullName} (${student.className})\n" +
            "• *NIS:* ${student.nis}\n" +
            "• *Waktu:* $dateString WIB\n" +
            "• *Nominal:* ${SimpRepository.formatRupiah(amount)}\n" +
            "• *Keperluan:* $cleanedPurpose\n" +
            "• *Sisa Saldo:* ${SimpRepository.formatRupiah(remainingBalance)}\n\n" +
            "Wassalamu'alaikum Wr. Wb.\n" +
            "_Bagian Keuangan Pondok Pesantren_"

        WhatsAppIntentDispatcher.sendNotification(
            context = context,
            phoneNumber = student.guardianPhone,
            message = message,
            chooserTitle = "Kirim WA Wali Santri"
        )
    }

    fun sendPocketMoneyDepositWhatsApp(
        context: Context,
        student: Student,
        amount: Long,
        newBalance: Long,
        payerOrNote: String,
        dateString: String = SimpleDateFormat("EEEE, dd MMMM yyyy HH:mm", Locale.forLanguageTag("id-ID")).format(Date())
    ) {
        val rawGuardian = student.guardianName.trim()
        val greetingTarget = if (rawGuardian.isNotBlank() && !rawGuardian.contains(student.fullName, ignoreCase = true)) {
            "Bapak/Ibu $rawGuardian"
        } else {
            "Bapak/Ibu Wali Santri"
        }

        val cleanedNote = payerOrNote
            .replace(Regex("\\[.*?]"), "")
            .replace(Regex("(?i)\\ba\\.?n\\.?\\s*${Regex.escape(student.fullName)}"), "")
            .replace(Regex("(?i)\\b${Regex.escape(student.fullName)}\\b"), "")
            .replace(Regex("(?i)\\b${Regex.escape(student.guardianName)}\\b"), "")
            .replace(Regex("\\(\\s*Setoran Uang Saku\\s*\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('-', ':', '•', ',')
            .trim()
            .ifBlank { "Setor Tunai" }

        val message = "Assalamu'alaikum Wr. Wb. $greetingTarget.\n\n" +
            "*Informasi Setoran Uang Saku*\n" +
            "• *Santri:* ${student.fullName} (${student.className})\n" +
            "• *NIS:* ${student.nis}\n" +
            "• *Waktu:* $dateString WIB\n" +
            "• *Nominal Masuk:* +${SimpRepository.formatRupiah(amount)}\n" +
            "• *Keterangan:* $cleanedNote\n" +
            "• *Total Saldo:* ${SimpRepository.formatRupiah(newBalance)}\n\n" +
            "Wassalamu'alaikum Wr. Wb.\n" +
            "_Bagian Keuangan Pondok Pesantren_"

        WhatsAppIntentDispatcher.sendNotification(
            context = context,
            phoneNumber = student.guardianPhone,
            message = message,
            chooserTitle = "Kirim Notifikasi Setoran Uang Saku"
        )
    }

    fun sendPocketMoneySummaryWhatsApp(
        context: Context,
        student: Student,
        currentBalance: Long,
        pendingDebt: Long,
        totalIn: Long,
        totalOut: Long,
        dateString: String = SimpleDateFormat("EEEE, dd MMMM yyyy HH:mm", Locale.forLanguageTag("id-ID")).format(Date())
    ) {
        val rawGuardian = student.guardianName.trim()
        val greetingTarget = if (rawGuardian.isNotBlank() && !rawGuardian.contains(student.fullName, ignoreCase = true)) {
            "Bapak/Ibu $rawGuardian"
        } else {
            "Bapak/Ibu Wali Santri"
        }
        val debtLine = if (pendingDebt > 0L) {
            "• *Tunggakan / Hutang Aktif:* ${SimpRepository.formatRupiah(pendingDebt)}\n"
        } else {
            ""
        }
        val message = "Assalamu'alaikum Wr. Wb. $greetingTarget.\n\n" +
            "*Ringkasan Saldo Uang Saku Santri*\n" +
            "• *Santri:* ${student.fullName} (${student.className})\n" +
            "• *NIS:* ${student.nis}\n" +
            "• *Per Tanggal:* $dateString WIB\n" +
            "• *Saldo Tersedia:* ${SimpRepository.formatRupiah(currentBalance)}\n" +
            debtLine +
            "• *Total Setoran Periode Aktif:* ${SimpRepository.formatRupiah(totalIn)}\n" +
            "• *Total Pengeluaran Periode Aktif:* ${SimpRepository.formatRupiah(totalOut)}\n\n" +
            "Wassalamu'alaikum Wr. Wb.\n" +
            "_Bagian Keuangan Pondok Pesantren_"

        WhatsAppIntentDispatcher.sendNotification(
            context = context,
            phoneNumber = student.guardianPhone,
            message = message,
            chooserTitle = "Kirim Ringkasan Uang Saku via WA"
        )
    }

    fun generateAuditLogReportPdf(
        context: Context,
        reportTitle: String,
        pocketMoneyAuditLogs: List<PocketMoneyAuditLog>,
        systemAuditLogs: List<AuditLog>,
        adminUser: UserProfile? = null,
        institution: InstitutionSettings = InstitutionSettings()
    ): File? {
        return try {
            val document = PdfDocument()
            val pageWidth = 595
            val pageHeight = 842
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
            var page = document.startPage(pageInfo)
            var canvas = page.canvas
            var currentPageNumber = 1

            val pHeader = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(30, 41, 59); textSize = 13f; isFakeBoldText = true }
            val pSub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.DKGRAY; textSize = 8f }
            val pTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(180, 83, 9); textSize = 11.5f; isFakeBoldText = true; textAlign = Paint.Align.CENTER }
            val pSection = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(154, 52, 18); textSize = 9.5f; isFakeBoldText = true }
            val pHeadBg = Paint().apply { color = Color.rgb(30, 41, 59); style = Paint.Style.FILL }
            val pHeadText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 7.5f; isFakeBoldText = true }
            val pBody = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(30, 41, 59); textSize = 7.5f }
            val pBodyBold = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(15, 23, 42); textSize = 7.5f; isFakeBoldText = true }
            val pRowAlt = Paint().apply { color = Color.rgb(248, 250, 252); style = Paint.Style.FILL }
            val pLine = Paint().apply { color = Color.LTGRAY; strokeWidth = 0.6f }

            fun drawKop(c: Canvas) {
                c.drawText(institution.institutionName.uppercase(), 35f, 34f, pHeader)
                c.drawText("${institution.address} • Telp: ${institution.phone}", 35f, 46f, pSub)
                c.drawLine(35f, 52f, 560f, 52f, Paint().apply { color = Color.BLACK; strokeWidth = 1.5f })
                c.drawText(reportTitle.uppercase(), 297.5f, 68f, pTitle)
                val printedAt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.forLanguageTag("id-ID")).format(Date())
                val actorLabel = adminUser?.let { "${it.name} (${it.role.title})" } ?: "Super Admin / Auditor"
                c.drawText("Dicetak: $printedAt WIB • Petugas: $actorLabel • Hal. $currentPageNumber", 35f, 82f, pSub)
            }

            drawKop(canvas)
            var y = 98f
            val isPocketReport = reportTitle.contains("Uang Saku", ignoreCase = true)

            if (isPocketReport) {
                canvas.drawText("REKAPITULASI AUDIT LOG TRANSAKSI SALDO UANG SAKU (${pocketMoneyAuditLogs.size} Entri)", 35f, y, pSection)
                y += 8f
                canvas.drawRect(35f, y, 560f, y + 16f, pHeadBg)
                canvas.drawText("WAKTU", 40f, y + 11f, pHeadText)
                canvas.drawText("SANTRI & NIS", 125f, y + 11f, pHeadText)
                canvas.drawText("TIPE / KEPERLUAN", 250f, y + 11f, pHeadText)
                canvas.drawText("NOMINAL", 390f, y + 11f, pHeadText)
                canvas.drawText("SALDO AKHIR", 465f, y + 11f, pHeadText)
                y += 18f

                pocketMoneyAuditLogs.forEachIndexed { idx, log ->
                    if (y > 760f) {
                        document.finishPage(page)
                        currentPageNumber++
                        page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, currentPageNumber).create())
                        canvas = page.canvas
                        drawKop(canvas)
                        y = 98f
                    }
                    if (idx % 2 == 1) {
                        canvas.drawRect(35f, y - 2f, 560f, y + 13f, pRowAlt)
                    }
                    canvas.drawText(log.timestamp.take(18), 40f, y + 9f, pBody)
                    val stLabel = "${log.studentName.take(16)} (${log.studentNis.take(8)})"
                    canvas.drawText(stLabel, 125f, y + 9f, pBodyBold)
                    val purposeLabel = "[${log.transactionType.name}] ${log.categoryPurpose.take(22)}"
                    canvas.drawText(purposeLabel, 250f, y + 9f, pBody)
                    canvas.drawText(SimpRepository.formatRupiah(log.amount), 390f, y + 9f, pBodyBold)
                    canvas.drawText(SimpRepository.formatRupiah(log.newBalance), 465f, y + 9f, pBody)
                    y += 15f
                    canvas.drawLine(35f, y - 2f, 560f, y - 2f, pLine)
                }
            } else {
                canvas.drawText("REKAPITULASI AUDIT LOG AKTIVITAS SISTEM (${systemAuditLogs.size} Entri)", 35f, y, pSection)
                y += 8f
                canvas.drawRect(35f, y, 560f, y + 16f, pHeadBg)
                canvas.drawText("WAKTU", 40f, y + 11f, pHeadText)
                canvas.drawText("AKTOR & ROLE", 125f, y + 11f, pHeadText)
                canvas.drawText("AKSI", 245f, y + 11f, pHeadText)
                canvas.drawText("DESKRIPSI AKTIVITAS", 345f, y + 11f, pHeadText)
                y += 18f

                systemAuditLogs.forEachIndexed { idx, log ->
                    if (y > 760f) {
                        document.finishPage(page)
                        currentPageNumber++
                        page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, currentPageNumber).create())
                        canvas = page.canvas
                        drawKop(canvas)
                        y = 98f
                    }
                    if (idx % 2 == 1) {
                        canvas.drawRect(35f, y - 2f, 560f, y + 13f, pRowAlt)
                    }
                    canvas.drawText(log.timestamp.take(18), 40f, y + 9f, pBody)
                    val actorStr = "${log.actorName.take(14)} (${log.actorRole.take(10)})"
                    canvas.drawText(actorStr, 125f, y + 9f, pBodyBold)
                    canvas.drawText(log.actionType.take(18), 245f, y + 9f, pBody)
                    canvas.drawText(log.description.take(42), 345f, y + 9f, pBody)
                    y += 15f
                    canvas.drawLine(35f, y - 2f, 560f, y - 2f, pLine)
                }
            }

            document.finishPage(page)
            val dir = File(context.getExternalFilesDir(null) ?: context.cacheDir, "laporan_audit")
            if (!dir.exists()) dir.mkdirs()
            val safeTitle = PdfReportGenerator.sanitizeFileName(reportTitle)
            val file = File(dir, "${safeTitle}_${System.currentTimeMillis() / 1000}.pdf")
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
}
