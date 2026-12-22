package com.example.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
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
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.data.model.DapurIngredientCategory
import com.example.data.model.DapurSantriUiState
import com.example.data.model.formatQuantityDapur
import com.example.data.model.formatRupiahDapur
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DapurPdfCategorySection(
    val category: DapurIngredientCategory,
    val title: String,
    val subtotalTitle: String,
    val entries: List<com.example.data.model.DapurShoppingEntry>,
    val subtotalEstimated: Long,
    val subtotalActual: Long,
    val hasAnyActual: Boolean
)

/**
 * Generator PDF, pencetak (PrintManager), dan pengirim WhatsApp khusus Daftar Belanja DapurSantri.
 */
object DapurSantriPdfGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_LEFT = 36f
    private const val MARGIN_RIGHT = 559f
    private const val CONTENT_WIDTH = MARGIN_RIGHT - MARGIN_LEFT
    private const val FOOTER_LIMIT_Y = 786f

    private const val COL_NO_X = 40f
    private const val COL_STATUS_X = 64f
    private const val COL_NAME_X = 102f
    private const val COL_QTY_X = 304f
    private const val COL_EST_RIGHT_X = 468f
    private const val COL_ACT_RIGHT_X = 553f

    fun buildCategorySections(state: DapurSantriUiState): List<DapurPdfCategorySection> {
        return DapurIngredientCategory.entries.mapNotNull { cat ->
            val entries = state.shoppingList.filter { it.category == cat }
            if (entries.isEmpty()) {
                null
            } else {
                val cycleShort = state.budgetCycle.shortLabel
                val cycleUpper = cycleShort.uppercase(Locale.forLanguageTag("id-ID"))
                val (title, subTitle) = when (cat) {
                    DapurIngredientCategory.SAYURAN ->
                        "1. SAYUR, HEWANI & NABATI (${entries.size} item)" to "Subtotal Sayur, Hewani & Nabati"
                    DapurIngredientCategory.BUMBU ->
                        "2. BUMBU DAPUR - STOK $cycleUpper (${entries.size} item)" to "Subtotal Bumbu Dapur ($cycleShort)"
                    DapurIngredientCategory.GAS_LPG ->
                        "3. KEBUTUHAN GAS LPG - $cycleUpper (${entries.size} item)" to "Subtotal Gas LPG ($cycleShort)"
                }
                DapurPdfCategorySection(
                    category = cat,
                    title = title,
                    subtotalTitle = subTitle,
                    entries = entries,
                    subtotalEstimated = entries.sumOf { it.estimatedCost },
                    subtotalActual = entries.sumOf { it.actualCost ?: 0L },
                    hasAnyActual = entries.any { it.actualCost != null }
                )
            }
        }
    }

    fun resolveShoppingListPdfFile(context: Context, jumlahSantri: Int): File {
        val outputDir = File(context.cacheDir, "dapur_santri").apply {
            if (!exists()) mkdirs()
        }
        val dateSlug = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return File(outputDir, "Daftar_Belanja_DapurSantri_${jumlahSantri}Santri_$dateSlug.pdf")
    }

    fun generateShoppingListPdf(
        context: Context,
        state: DapurSantriUiState,
        institutionName: String = "Pondok Pesantren Al Mustaqim"
    ): File? {
        var document: PdfDocument? = null
        return try {
            document = PdfDocument()
            val timestamp = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.forLanguageTag("id-ID")).format(Date())
            val scaleLabel = String.format(Locale.forLanguageTag("id-ID"), "%.2f", state.scaleFactor)

            val paintBrand = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(180, 83, 9) // Deep Amber / Gold cetak jelas
                textSize = 11f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val paintTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(17, 24, 39)
                textSize = 17f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val paintSubtitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(75, 85, 99)
                textSize = 9.5f
            }
            val paintSectionTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(17, 24, 39)
                textSize = 11f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val paintTableHeader = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 9f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val paintTableHeaderRight = Paint(paintTableHeader).apply {
                textAlign = Paint.Align.RIGHT
            }
            val paintCell = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(31, 41, 55)
                textSize = 9.5f
            }
            val paintCellBold = Paint(paintCell).apply {
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val paintCellRight = Paint(paintCell).apply {
                textAlign = Paint.Align.RIGHT
            }
            val paintCellBoldRight = Paint(paintCellBold).apply {
                textAlign = Paint.Align.RIGHT
            }
            val paintMuted = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(107, 114, 128)
                textSize = 8.5f
            }
            val paintGreen = Paint(paintCellBold).apply {
                color = Color.rgb(21, 128, 61)
            }
            val paintAmber = Paint(paintCellBold).apply {
                color = Color.rgb(180, 83, 9)
            }
            val paintSummaryLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(75, 85, 99)
                textSize = 8.5f
            }
            val paintSummaryValue = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(17, 24, 39)
                textSize = 11.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val paintAccentLine = Paint().apply {
                color = Color.rgb(217, 119, 6)
                strokeWidth = 2f
            }
            val paintDivider = Paint().apply {
                color = Color.rgb(209, 213, 219)
                strokeWidth = 0.8f
            }
            val paintHeaderBg = Paint().apply {
                color = Color.rgb(31, 41, 55)
                style = Paint.Style.FILL
            }
            val paintSummaryBoxBg = Paint().apply {
                color = Color.rgb(249, 250, 251)
                style = Paint.Style.FILL
            }
            val paintSummaryBoxStroke = Paint().apply {
                color = Color.rgb(209, 213, 219)
                style = Paint.Style.STROKE
                strokeWidth = 1f
            }
            val paintZebraBg = Paint().apply {
                color = Color.rgb(249, 250, 251)
                style = Paint.Style.FILL
            }
            val paintSectionBg = Paint().apply {
                color = Color.rgb(254, 243, 199)
                style = Paint.Style.FILL
            }
            val paintSubtotalBg = Paint().apply {
                color = Color.rgb(243, 244, 246)
                style = Paint.Style.FILL
            }

            var pageNumber = 1
            var currentPage = document.startPage(
                PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            )
            var canvas: Canvas = currentPage.canvas
            var y = 38f

            fun drawFooter(c: Canvas, pageNum: Int) {
                c.drawLine(MARGIN_LEFT, 804f, MARGIN_RIGHT, 804f, paintDivider)
                c.drawText(
                    "DapurSantri • ${state.budgetCycle.label} • ${state.jumlahSantri} Santri",
                    MARGIN_LEFT,
                    818f,
                    paintMuted
                )
                val pageRight = Paint(paintMuted).apply { textAlign = Paint.Align.RIGHT }
                c.drawText("Halaman $pageNum", MARGIN_RIGHT, 818f, pageRight)
            }

            fun drawTableColumnHeader(c: Canvas, topY: Float): Float {
                val rect = RectF(MARGIN_LEFT, topY, MARGIN_RIGHT, topY + 22f)
                c.drawRect(rect, paintHeaderBg)
                val baseline = topY + 14.5f
                c.drawText("No", COL_NO_X, baseline, paintTableHeader)
                c.drawText("Beli", COL_STATUS_X, baseline, paintTableHeader)
                c.drawText("Nama Bahan", COL_NAME_X, baseline, paintTableHeader)
                c.drawText("Takaran", COL_QTY_X, baseline, paintTableHeader)
                c.drawText("Estimasi (Rp)", COL_EST_RIGHT_X, baseline, paintTableHeaderRight)
                c.drawText("Aktual (Rp)", COL_ACT_RIGHT_X, baseline, paintTableHeaderRight)
                return topY + 24f
            }

            fun startNewPage(withTableHeader: Boolean) {
                drawFooter(canvas, pageNumber)
                document.finishPage(currentPage)
                pageNumber++
                currentPage = document.startPage(
                    PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                )
                canvas = currentPage.canvas
                y = 36f
                canvas.drawText(
                    "DAFTAR BELANJA DAPUR SANTRI (${state.jumlahSantri} Santri) - Lanjutan",
                    MARGIN_LEFT,
                    y,
                    paintSectionTitle
                )
                y += 10f
                canvas.drawLine(MARGIN_LEFT, y, MARGIN_RIGHT, y, paintAccentLine)
                y += 12f
                if (withTableHeader) {
                    y = drawTableColumnHeader(canvas, y)
                }
            }

            // Kop Halaman 1
            canvas.drawText(institutionName.uppercase(Locale.forLanguageTag("id-ID")), MARGIN_LEFT, y, paintBrand)
            y += 19f
            canvas.drawText("DAFTAR BELANJA DAPUR SANTRI", MARGIN_LEFT, y, paintTitle)
            y += 15f
            canvas.drawText(
                "Sasaran: ${state.jumlahSantri} Santri (Skala ${scaleLabel}x)  •  Siklus: ${state.budgetCycle.label}  •  Dicetak: $timestamp",
                MARGIN_LEFT,
                y,
                paintSubtitle
            )
            y += 12f
            canvas.drawText(
                "Catatan: Anggaran khusus sayur, lauk hewani, nabati, bumbu (${state.budgetCycle.shortLabel}) & gas LPG.",
                MARGIN_LEFT,
                y,
                paintMuted
            )
            y += 10f
            canvas.drawLine(MARGIN_LEFT, y, MARGIN_RIGHT, y, paintAccentLine)
            y += 12f

            // Kotak Ringkasan Anggaran
            val summaryBoxRect = RectF(MARGIN_LEFT, y, MARGIN_RIGHT, y + 66f)
            canvas.drawRoundRect(summaryBoxRect, 6f, 6f, paintSummaryBoxBg)
            canvas.drawRoundRect(summaryBoxRect, 6f, 6f, paintSummaryBoxStroke)

            val colWidth = CONTENT_WIDTH / 4f
            val labels = listOf(
                "Anggaran Aktif" to formatRupiahDapur(state.anggaran),
                "Total Estimasi" to formatRupiahDapur(state.totalEstimasiBelanja),
                "Sisa (${state.budgetStatus.label})" to formatRupiahDapur(state.sisaAnggaran),
                "Realisasi (${state.totalItemTercentang}/${state.shoppingList.size})" to formatRupiahDapur(state.totalRealisasiAktual)
            )
            labels.forEachIndexed { idx, (lbl, valStr) ->
                val xStart = MARGIN_LEFT + 10f + idx * colWidth
                if (idx > 0) {
                    val divX = MARGIN_LEFT + idx * colWidth
                    canvas.drawLine(divX, y + 8f, divX, y + 58f, paintDivider)
                }
                canvas.drawText(truncateText(lbl, paintSummaryLabel, colWidth - 16f), xStart, y + 22f, paintSummaryLabel)
                canvas.drawText(truncateText(valStr, paintSummaryValue, colWidth - 16f), xStart, y + 44f, paintSummaryValue)
            }
            y += 78f

            // Pengelompokan per Kategori
            val sections = buildCategorySections(state)

            if (sections.isEmpty()) {
                canvas.drawText("Daftar belanja kosong.", MARGIN_LEFT, y + 20f, paintCell)
            } else {
                var globalIndex = 1
                sections.forEach { section ->
                    // Pastikan header kategori + header tabel + minimal 1 baris muat di halaman ini
                    if (y + 72f > FOOTER_LIMIT_Y) {
                        startNewPage(withTableHeader = false)
                    }

                    val sectionRect = RectF(MARGIN_LEFT, y, MARGIN_RIGHT, y + 20f)
                    canvas.drawRect(sectionRect, paintSectionBg)
                    canvas.drawText(section.title, MARGIN_LEFT + 8f, y + 13.5f, paintSectionTitle)
                    y += 22f

                    y = drawTableColumnHeader(canvas, y)

                    section.entries.forEachIndexed { idxInCat, entry ->
                        val rowHeight = 20f
                        if (y + rowHeight > FOOTER_LIMIT_Y) {
                            startNewPage(withTableHeader = true)
                        }

                        if (idxInCat % 2 == 1) {
                            canvas.drawRect(RectF(MARGIN_LEFT, y, MARGIN_RIGHT, y + rowHeight), paintZebraBg)
                        }

                        val baseline = y + 13.5f
                        canvas.drawText(globalIndex.toString(), COL_NO_X, baseline, paintCell)
                        canvas.drawText(
                            if (entry.isPurchased) "[v]" else "[ ]",
                            COL_STATUS_X,
                            baseline,
                            if (entry.isPurchased) paintGreen else paintCell
                        )

                        val displayName = if (entry.isWeeklyBulk && entry.category == DapurIngredientCategory.BUMBU) {
                            "${entry.name} (1 mgg)"
                        } else {
                            entry.name
                        }
                        canvas.drawText(
                            truncateText(displayName, paintCellBold, COL_QTY_X - COL_NAME_X - 8f),
                            COL_NAME_X,
                            baseline,
                            paintCellBold
                        )

                        val qtyStr = formatQuantityDapur(entry.scaledQuantity, entry.unit)
                        canvas.drawText(
                            truncateText(qtyStr, paintCell, 80f),
                            COL_QTY_X,
                            baseline,
                            paintCell
                        )

                        canvas.drawText(
                            formatRupiahDapur(entry.estimatedCost),
                            COL_EST_RIGHT_X,
                            baseline,
                            paintCellRight
                        )

                        val actualStr = entry.actualCost?.let { formatRupiahDapur(it) } ?: "___________"
                        val actualPaint = if (entry.actualCost != null) paintCellBoldRight else paintCellRight
                        canvas.drawText(actualStr, COL_ACT_RIGHT_X, baseline, actualPaint)

                        y += rowHeight
                        canvas.drawLine(MARGIN_LEFT, y, MARGIN_RIGHT, y, paintDivider)
                        globalIndex++
                    }

                    // Baris Subtotal Kategori
                    if (y + 22f > FOOTER_LIMIT_Y) {
                        startNewPage(withTableHeader = false)
                    }
                    canvas.drawRect(RectF(MARGIN_LEFT, y, MARGIN_RIGHT, y + 21f), paintSubtotalBg)
                    canvas.drawText(section.subtotalTitle, COL_NAME_X, y + 14f, paintAmber)
                    canvas.drawText(formatRupiahDapur(section.subtotalEstimated), COL_EST_RIGHT_X, y + 14f, paintCellBoldRight)
                    canvas.drawText(
                        if (section.hasAnyActual) formatRupiahDapur(section.subtotalActual) else "-",
                        COL_ACT_RIGHT_X,
                        y + 14f,
                        paintCellBoldRight
                    )
                    y += 28f
                }

                // Ringkasan Total Akhir & Kolom Tanda Tangan
                if (y + 92f > FOOTER_LIMIT_Y) {
                    startNewPage(withTableHeader = false)
                }
                canvas.drawRect(RectF(MARGIN_LEFT, y, MARGIN_RIGHT, y + 26f), paintHeaderBg)
                canvas.drawText("TOTAL KESELURUHAN BELANJA", MARGIN_LEFT + 10f, y + 16.5f, paintTableHeader)
                canvas.drawText(
                    formatRupiahDapur(state.totalEstimasiBelanja),
                    COL_EST_RIGHT_X,
                    y + 16.5f,
                    paintTableHeaderRight
                )
                canvas.drawText(
                    if (state.totalRealisasiAktual > 0L) formatRupiahDapur(state.totalRealisasiAktual) else "-",
                    COL_ACT_RIGHT_X,
                    y + 16.5f,
                    paintTableHeaderRight
                )
                y += 42f

                canvas.drawText("Petugas Belanja / Dapur", MARGIN_LEFT + 16f, y, paintSummaryLabel)
                canvas.drawText("Bendahara / Pengurus Pondok", 370f, y, paintSummaryLabel)
                y += 38f
                canvas.drawText("( ________________________ )", MARGIN_LEFT + 8f, y, paintMuted)
                canvas.drawText("( ________________________ )", 362f, y, paintMuted)
            }

            drawFooter(canvas, pageNumber)
            document.finishPage(currentPage)

            val pdfFile = resolveShoppingListPdfFile(context, state.jumlahSantri)
            FileOutputStream(pdfFile).use { out ->
                document.writeTo(out)
            }
            pdfFile
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) e.printStackTrace()
            null
        } finally {
            runCatching { document?.close() }
        }
    }

    fun printShoppingListPdf(
        context: Context,
        pdfFile: File,
        jobName: String = "Daftar_Belanja_DapurSantri"
    ) {
        try {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            if (printManager != null) {
                val adapter = object : PrintDocumentAdapter() {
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
                                    var read: Int
                                    while (input.read(buffer).also { read = it } >= 0) {
                                        if (cancellationSignal?.isCanceled == true) {
                                            callback?.onWriteCancelled()
                                            return
                                        }
                                        output.write(buffer, 0, read)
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
                printManager.print(jobName, adapter, attributes)
            } else {
                PdfReportGenerator.openPdfFile(context, pdfFile, "Cetak / Buka PDF Daftar Belanja")
            }
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) e.printStackTrace()
            PdfReportGenerator.openPdfFile(context, pdfFile, "Cetak / Buka PDF Daftar Belanja")
        }
    }

    fun buildWhatsAppSummaryText(state: DapurSantriUiState): String {
        val sayuranCount = state.shoppingList.count { it.category == DapurIngredientCategory.SAYURAN }
        val bumbuCount = state.shoppingList.count { it.category == DapurIngredientCategory.BUMBU }
        val gasCount = state.shoppingList.count { it.category == DapurIngredientCategory.GAS_LPG }

        return buildString {
            appendLine("*DAFTAR BELANJA DAPUR SANTRI*")
            appendLine("Pondok Pesantren Al Mustaqim")
            appendLine("• Siklus Anggaran: *${state.budgetCycle.label}*")
            appendLine("• Jumlah Santri: *${state.jumlahSantri} Anak*")
            appendLine("• Anggaran Aktif: *${formatRupiahDapur(state.anggaran)}*")
            appendLine("• Total Estimasi Belanja: *${formatRupiahDapur(state.totalEstimasiBelanja)}*")
            appendLine("• Sisa Anggaran: *${formatRupiahDapur(state.sisaAnggaran)}* (${state.budgetStatus.label})")
            appendLine("• Progres Belanja: *${state.totalItemTercentang}/${state.shoppingList.size} item* • Realisasi: *${formatRupiahDapur(state.totalRealisasiAktual)}*")
            appendLine()
            appendLine("*Rincian Kategori:*")
            appendLine("- Sayuran & Pelengkap ($sayuranCount item): ${formatRupiahDapur(state.totalSayuranCost)}")
            appendLine("- Bumbu Dapur ${state.budgetCycle.shortLabel} ($bumbuCount item): ${formatRupiahDapur(state.totalBumbuCost)}")
            appendLine("- Gas LPG ${state.budgetCycle.shortLabel} ($gasCount item): ${formatRupiahDapur(state.scaledBiayaGas)}")
            appendLine()
            append("Daftar belanja lengkap terlampir dalam dokumen PDF.")
        }
    }

    fun shareShoppingListViaWhatsApp(
        context: Context,
        pdfFile: File,
        state: DapurSantriUiState
    ) {
        val message = buildWhatsAppSummaryText(state)
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
        val pm = context.packageManager

        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Daftar Belanja DapurSantri (${state.jumlahSantri} Santri)")
                putExtra(Intent.EXTRA_TEXT, message)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }

            val targetPkg = when {
                PdfReportGenerator.isPackageInstalled("com.whatsapp", pm) -> "com.whatsapp"
                PdfReportGenerator.isPackageInstalled("com.whatsapp.w4b", pm) -> "com.whatsapp.w4b"
                else -> null
            }
            if (targetPkg != null) {
                intent.setPackage(targetPkg)
            }

            val resolvedActivities = pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            resolvedActivities.forEach { info ->
                context.grantUriPermission(
                    info.activityInfo.packageName,
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }

            if (targetPkg != null && resolvedActivities.isNotEmpty()) {
                context.startActivity(intent)
            } else {
                val chooserIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "Daftar Belanja DapurSantri (${state.jumlahSantri} Santri)")
                    putExtra(Intent.EXTRA_TEXT, message)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(chooserIntent, "Bagikan Daftar Belanja PDF ke WhatsApp")
                chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is android.app.Activity) {
                    chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
            }
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) e.printStackTrace()
            try {
                val fallback = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, message)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(fallback, "Bagikan PDF Daftar Belanja")
                chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is android.app.Activity) {
                    chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
            } catch (e2: Exception) {
                Toast.makeText(
                    context,
                    "Tidak dapat membuka WhatsApp. PDF tersimpan: ${pdfFile.name}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun truncateText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = "..."
        val ellipsisWidth = paint.measureText(ellipsis)
        if (maxWidth <= ellipsisWidth) return ellipsis
        var end = text.length
        while (end > 0 && paint.measureText(text, 0, end) + ellipsisWidth > maxWidth) {
            end--
        }
        return text.substring(0, end) + ellipsis
    }
}
