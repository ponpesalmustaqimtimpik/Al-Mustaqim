package com.example.util

import android.app.Activity
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.local.entity.MonthlyFeeTariffEntity
import com.example.data.model.AttendanceRecord
import com.example.data.model.AuditLog
import com.example.data.model.ConsulateRegion
import com.example.data.model.DisciplineViolationItem
import com.example.data.model.DormPiketAssignment
import com.example.data.model.HafalanRecord
import com.example.data.model.InstitutionSettings
import com.example.data.model.Invoice
import com.example.data.model.MadinAttendanceRecord
import com.example.data.model.MadinScoreRecord
import com.example.data.model.MudikFleet
import com.example.data.model.MudikPassenger
import com.example.data.model.PiketPosterPaperSize
import com.example.data.model.PocketMoneyAuditLog
import com.example.data.model.PocketMoneyTransaction
import com.example.data.model.Receipt
import com.example.data.model.Student
import com.example.data.model.StudentActivityScore
import com.example.data.model.StudentDisciplineSummary
import com.example.data.model.TransaksiKeuangan
import com.example.data.model.UserProfile
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class KtsPdfExportResult(
    val file: File,
    val downloadDisplayPath: String?
)

/**
 * Facade & utilitas inti PDF yang mendelegasikan pembuatan dokumen ke generator domain spesifik:
 * [FinancePdfGenerator], [AttendancePdfGenerator], dan [StudentReportPdfGenerator].
 */
object PdfReportGenerator {

    internal fun sanitizeFileName(raw: String): String =
        raw.trim()
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .ifBlank { "dokumen" }

    internal fun safeExportFileName(raw: String, requiredExtension: String): String {
        val ext = requiredExtension.trim().trimStart('.').lowercase().ifBlank { "pdf" }
        val base = raw.trim()
            .removeSuffix(".$ext")
            .removeSuffix(".${ext.uppercase()}")
        val sanitized = sanitizeFileName(base).take(96)
        return "$sanitized.$ext"
    }

    internal fun safePdfFileName(raw: String): String = safeExportFileName(raw, "pdf")

    internal fun stageGenericFileForSharing(
        sourceFile: File,
        cacheDir: File,
        requiredExtension: String = sourceFile.extension.ifBlank { "pdf" }
    ): File? {
        if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() <= 0L) return null
        return try {
            val sharedDir = File(cacheDir, "shared_pdfs").apply {
                if (!exists()) mkdirs()
            }
            if (!sharedDir.exists() || !sharedDir.isDirectory) return null

            val targetFile = File(sharedDir, safeExportFileName(sourceFile.name, requiredExtension))
            val sameCanonical = runCatching {
                sourceFile.canonicalFile == targetFile.canonicalFile
            }.getOrDefault(false)
            if (!sameCanonical) {
                FileInputStream(sourceFile).use { input ->
                    FileOutputStream(targetFile).use { output ->
                        input.copyTo(output)
                        output.flush()
                    }
                }
            }

            // Jaga ukuran folder cache agar tetap ringan (maksimal 20 berkas terbaru)
            runCatching {
                val files = sharedDir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() }.orEmpty()
                if (files.size > 20) {
                    files.drop(20).forEach { stale ->
                        if (stale.name != targetFile.name) {
                            runCatching { stale.delete() }
                        }
                    }
                }
            }

            if (targetFile.exists() && targetFile.length() > 0L) targetFile else null
        } catch (t: Throwable) {
            if (com.example.BuildConfig.DEBUG) t.printStackTrace()
            null
        }
    }

    internal fun stageFileForSharing(sourceFile: File, cacheDir: File): File? =
        stageGenericFileForSharing(sourceFile = sourceFile, cacheDir = cacheDir, requiredExtension = "pdf")

    internal fun prepareShareablePdfFile(context: Context, sourceFile: File): File? {
        val appContext = context.applicationContext ?: context
        return stageFileForSharing(sourceFile, appContext.cacheDir)
            ?: sourceFile.takeIf { it.exists() && it.isFile && it.length() > 0L }
    }

    internal fun getSafeExportContentUri(
        context: Context,
        file: File,
        requiredExtension: String = file.extension.ifBlank { "pdf" }
    ): Uri? {
        val appContext = context.applicationContext ?: context
        val authority = "${appContext.packageName}.fileprovider"
        val stagedFile = stageGenericFileForSharing(file, appContext.cacheDir, requiredExtension)
            ?: file.takeIf { it.exists() && it.isFile && it.length() > 0L }
            ?: return null
        return runCatching {
            FileProvider.getUriForFile(appContext, authority, stagedFile)
        }.getOrElse { firstError ->
            if (com.example.BuildConfig.DEBUG) firstError.printStackTrace()
            runCatching {
                FileProvider.getUriForFile(appContext, authority, file)
            }.getOrNull()
        }
    }

    internal fun getSafePdfContentUri(context: Context, file: File): Uri? =
        getSafeExportContentUri(context, file, "pdf")

    internal fun launchIntentSafely(context: Context, intent: Intent): Boolean {
        val hostActivity = context.findActivity()
        return if (hostActivity != null && !hostActivity.isFinishing && !hostActivity.isDestroyed) {
            runCatching {
                hostActivity.startActivity(intent)
                true
            }.getOrElse { err ->
                if (com.example.BuildConfig.DEBUG) err.printStackTrace()
                runCatching {
                    val appContext = context.applicationContext ?: context
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    appContext.startActivity(intent)
                    true
                }.getOrDefault(false)
            }
        } else {
            runCatching {
                val appContext = context.applicationContext ?: context
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                appContext.startActivity(intent)
                true
            }.getOrDefault(false)
        }
    }

    internal tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    internal fun resolveWritablePdfDirectory(context: Context, subDir: String): File {
        val candidates = listOfNotNull(
            context.getExternalFilesDir(null)?.let { File(it, subDir) },
            File(context.filesDir, subDir),
            File(context.cacheDir, subDir)
        )
        for (dir in candidates) {
            val ok = runCatching {
                (dir.exists() || dir.mkdirs()) && dir.isDirectory && dir.canWrite()
            }.getOrDefault(false)
            if (ok) return dir
        }
        return File(context.cacheDir, subDir).apply { runCatching { mkdirs() } }
    }

    internal fun isPackageInstalled(packageName: String, packageManager: PackageManager): Boolean {
        return try {
            packageManager.getPackageInfo(packageName, 0)
            true
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Membuka pratinjau cetak / Simpan sebagai PDF bawaan Android (PrintManager).
     * Bekerja di seluruh perangkat Android tanpa memerlukan aplikasi pembaca PDF pihak ketiga.
     */
    fun printPdfFile(
        context: Context,
        pdfFile: File,
        jobName: String = "Dokumen_PDF_NISWA"
    ): Boolean {
        if (!pdfFile.exists() || pdfFile.length() <= 0L) return false
        return try {
            val activity = context.findActivity() ?: return false
            val printManager = activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return false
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
                    } catch (e: Throwable) {
                        callback?.onWriteFailed(e.message ?: "Gagal menulis berkas PDF")
                    }
                }
            }
            val attributes = PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                .build()
            printManager.print(sanitizeFileName(jobName), adapter, attributes)
            true
        } catch (t: Throwable) {
            if (com.example.BuildConfig.DEBUG) t.printStackTrace()
            false
        }
    }

    /**
     * Membagikan berkas PDF langsung ke WhatsApp (atau WhatsApp Business) dengan URI FileProvider aman
     * dari cache internal aplikasi. Jika WhatsApp tidak terpasang atau gagal, otomatis beralih ke
     * dialog berbagi sistem Android ([sharePdfFile]).
     */
    fun sharePdfToWhatsApp(
        context: Context,
        file: File,
        title: String = "Bagikan Berkas PDF",
        extraText: String = ""
    ): Boolean {
        if (!file.exists() || file.length() <= 0L) {
            android.widget.Toast.makeText(context, "Berkas PDF tidak ditemukan.", android.widget.Toast.LENGTH_SHORT).show()
            return false
        }
        return try {
            val appContext = context.applicationContext ?: context
            val uri = getSafePdfContentUri(appContext, file)
            if (uri == null) {
                android.widget.Toast.makeText(context, "Gagal menyiapkan berkas PDF untuk dibagikan.", android.widget.Toast.LENGTH_SHORT).show()
                return false
            }
            val pm = appContext.packageManager
            val targetPkg = when {
                isPackageInstalled("com.whatsapp", pm) -> "com.whatsapp"
                isPackageInstalled("com.whatsapp.w4b", pm) -> "com.whatsapp.w4b"
                else -> null
            }
            if (targetPkg != null) {
                val waIntent = Intent(Intent.ACTION_SEND).apply {
                    setPackage(targetPkg)
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, title)
                    if (extraText.isNotBlank()) putExtra(Intent.EXTRA_TEXT, extraText)
                    clipData = ClipData.newUri(appContext.contentResolver, title, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val canHandle = pm.queryIntentActivities(waIntent, PackageManager.MATCH_DEFAULT_ONLY).isNotEmpty()
                if (canHandle) {
                    runCatching {
                        appContext.grantUriPermission(targetPkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    if (launchIntentSafely(context, waIntent)) {
                        return true
                    }
                }
            }
            sharePdfFile(context, file, title, extraText)
        } catch (t: Throwable) {
            if (com.example.BuildConfig.DEBUG) t.printStackTrace()
            sharePdfFile(context, file, title, extraText)
        }
    }

    /**
     * Membagikan berkas PDF secara aman menggunakan salinan terverifikasi di cache FileProvider +
     * ClipData.newUri (MIME application/pdf) tanpa menimpa ClipData milik ACTION_CHOOSER.
     */
    fun sharePdfFile(
        context: Context,
        file: File,
        title: String = "Bagikan Berkas PDF",
        extraText: String = ""
    ): Boolean {
        if (!file.exists() || file.length() <= 0L) {
            android.widget.Toast.makeText(context, "Berkas PDF tidak ditemukan.", android.widget.Toast.LENGTH_SHORT).show()
            return false
        }
        return try {
            val appContext = context.applicationContext ?: context
            val uri = getSafePdfContentUri(appContext, file)
            if (uri == null) {
                android.widget.Toast.makeText(
                    context,
                    "Berkas PDF tersimpan: ${file.name}",
                    android.widget.Toast.LENGTH_LONG
                ).show()
                return false
            }
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                if (extraText.isNotBlank()) putExtra(Intent.EXTRA_TEXT, extraText)
                clipData = ClipData.newUri(appContext.contentResolver, title, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, title)
            val launched = launchIntentSafely(context, chooser)
            if (!launched) {
                android.widget.Toast.makeText(
                    context,
                    "Tidak ada aplikasi berbagi PDF tersedia. Berkas tersimpan: ${file.name}",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
            launched
        } catch (t: Throwable) {
            if (com.example.BuildConfig.DEBUG) t.printStackTrace()
            android.widget.Toast.makeText(
                context,
                "Berkas PDF tersimpan: ${file.name}",
                android.widget.Toast.LENGTH_LONG
            ).show()
            false
        }
    }

    /**
     * Membuka berkas PDF menggunakan aplikasi pembaca PDF yang tersedia secara aman.
     * Jika tidak ada pembaca PDF terpasang di HP, otomatis beralih ke pratinjau cetak bawaan Android (PrintManager)
     * atau dialog berbagi PDF agar aplikasi tidak pernah force-close.
     */
    fun openPdfFile(context: Context, file: File, title: String = "Buka Berkas PDF") {
        if (!file.exists() || file.length() <= 0L) {
            android.widget.Toast.makeText(context, "Berkas PDF belum tersedia atau kosong.", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val appContext = context.applicationContext ?: context
            val uri = getSafePdfContentUri(appContext, file)
            if (uri == null) {
                if (!printPdfFile(context, file, title)) {
                    android.widget.Toast.makeText(context, "Berkas PDF tersimpan: ${file.name}", android.widget.Toast.LENGTH_LONG).show()
                }
                return
            }
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                clipData = ClipData.newUri(appContext.contentResolver, title, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val resolvedViewers = appContext.packageManager.queryIntentActivities(
                viewIntent,
                PackageManager.MATCH_DEFAULT_ONLY
            )
            if (resolvedViewers.size == 1) {
                val viewerPkg = resolvedViewers.first().activityInfo?.packageName
                if (!viewerPkg.isNullOrBlank()) {
                    runCatching {
                        appContext.grantUriPermission(viewerPkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                }
                if (launchIntentSafely(context, viewIntent)) {
                    return
                }
            } else if (resolvedViewers.size > 1) {
                val chooser = Intent.createChooser(viewIntent, title)
                if (launchIntentSafely(context, chooser)) {
                    return
                }
            }

            // Tidak ada PDF viewer terpasang atau gagal meluncur: gunakan pratinjau cetak bawaan Android (PrintManager)
            if (printPdfFile(context, file, title)) {
                return
            }

            // Fallback terakhir: bagikan PDF
            sharePdfFile(context, file, "Bagikan Berkas PDF")
        } catch (t: Throwable) {
            if (com.example.BuildConfig.DEBUG) t.printStackTrace()
            if (!printPdfFile(context, file, title)) {
                sharePdfFile(context, file, "Bagikan Berkas PDF")
            }
        }
    }

    /**
     * Membagikan berkas laporan (CSV, PDF, dll.) langsung ke WhatsApp / WhatsApp Business
     * atau fallback ke dialog berbagi sistem jika WhatsApp tidak tersedia.
     */
    fun shareFileToWhatsApp(
        context: Context,
        file: File,
        mimeType: String,
        title: String = "Bagikan Berkas",
        extraText: String = ""
    ): Boolean {
        if (!file.exists() || file.length() <= 0L) {
            android.widget.Toast.makeText(context, "Berkas tidak ditemukan.", android.widget.Toast.LENGTH_SHORT).show()
            return false
        }
        return try {
            val appContext = context.applicationContext ?: context
            val ext = file.extension.ifBlank { if (mimeType.contains("csv", true)) "csv" else "pdf" }
            val uri = getSafeExportContentUri(appContext, file, ext)
            if (uri == null) {
                android.widget.Toast.makeText(context, "Gagal menyiapkan berkas untuk dibagikan.", android.widget.Toast.LENGTH_SHORT).show()
                return false
            }
            val pm = appContext.packageManager
            val targetPkg = when {
                isPackageInstalled("com.whatsapp", pm) -> "com.whatsapp"
                isPackageInstalled("com.whatsapp.w4b", pm) -> "com.whatsapp.w4b"
                else -> null
            }
            if (targetPkg != null) {
                val waIntent = Intent(Intent.ACTION_SEND).apply {
                    setPackage(targetPkg)
                    type = mimeType
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, title)
                    if (extraText.isNotBlank()) putExtra(Intent.EXTRA_TEXT, extraText)
                    clipData = ClipData.newUri(appContext.contentResolver, title, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val canHandle = pm.queryIntentActivities(waIntent, PackageManager.MATCH_DEFAULT_ONLY).isNotEmpty()
                if (canHandle) {
                    runCatching {
                        appContext.grantUriPermission(targetPkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    if (launchIntentSafely(context, waIntent)) {
                        return true
                    }
                }
            }
            shareFileViaSystem(context, file, mimeType, title, extraText)
        } catch (t: Throwable) {
            if (com.example.BuildConfig.DEBUG) t.printStackTrace()
            shareFileViaSystem(context, file, mimeType, title, extraText)
        }
    }

    /**
     * Membagikan berkas (CSV, PDF, dll.) secara aman via ACTION_CHOOSER + FileProvider.
     */
    fun shareFileViaSystem(
        context: Context,
        file: File,
        mimeType: String,
        title: String = "Bagikan Berkas",
        extraText: String = ""
    ): Boolean {
        if (!file.exists() || file.length() <= 0L) {
            android.widget.Toast.makeText(context, "Berkas tidak ditemukan.", android.widget.Toast.LENGTH_SHORT).show()
            return false
        }
        return try {
            val appContext = context.applicationContext ?: context
            val ext = file.extension.ifBlank { if (mimeType.contains("csv", true)) "csv" else "pdf" }
            val uri = getSafeExportContentUri(appContext, file, ext) ?: return false
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                if (extraText.isNotBlank()) putExtra(Intent.EXTRA_TEXT, extraText)
                clipData = ClipData.newUri(appContext.contentResolver, title, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, title)
            val launched = launchIntentSafely(context, chooser)
            if (!launched) {
                android.widget.Toast.makeText(
                    context,
                    "Tidak ada aplikasi berbagi tersedia. Berkas tersimpan: ${file.name}",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
            launched
        } catch (t: Throwable) {
            if (com.example.BuildConfig.DEBUG) t.printStackTrace()
            false
        }
    }

    /**
     * Membuka berkas dengan MIME type spesifik (misalnya text/csv di Excel/Sheets) via FileProvider,
     * dan otomatis beralih ke dialog berbagi jika tidak ada aplikasi pembuka yang terpasang.
     */
    fun openFileWithMimeType(
        context: Context,
        file: File,
        mimeType: String,
        title: String = "Buka Berkas"
    ): Boolean {
        if (!file.exists() || file.length() <= 0L) {
            android.widget.Toast.makeText(context, "Berkas belum tersedia.", android.widget.Toast.LENGTH_SHORT).show()
            return false
        }
        return try {
            val appContext = context.applicationContext ?: context
            val ext = file.extension.ifBlank { if (mimeType.contains("csv", true)) "csv" else "pdf" }
            val uri = getSafeExportContentUri(appContext, file, ext) ?: return false
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                clipData = ClipData.newUri(appContext.contentResolver, title, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val resolved = appContext.packageManager.queryIntentActivities(
                viewIntent,
                PackageManager.MATCH_DEFAULT_ONLY
            )
            if (resolved.size == 1) {
                val pkg = resolved.first().activityInfo?.packageName
                if (!pkg.isNullOrBlank()) {
                    runCatching {
                        appContext.grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                }
                if (launchIntentSafely(context, viewIntent)) return true
            } else if (resolved.size > 1) {
                val chooser = Intent.createChooser(viewIntent, title)
                if (launchIntentSafely(context, chooser)) return true
            }
            shareFileViaSystem(context, file, mimeType, title)
        } catch (t: Throwable) {
            if (com.example.BuildConfig.DEBUG) t.printStackTrace()
            shareFileViaSystem(context, file, mimeType, title)
        }
    }

    /**
     * Menyimpan file ekspor (PDF, CSV, dll.) ke folder Download publik HP (`Download/<subFolder>`)
     * menggunakan MediaStore.Downloads pada Android 10+ (tanpa izin penyimpanan berbahaya).
     */
    fun saveFileToPublicDownloads(
        context: Context,
        sourceFile: File,
        displayFileName: String,
        mimeType: String,
        subFolder: String = "NISWA_AlMustaqim"
    ): String? {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) return null
        val safeSubFolder = sanitizeFileName(subFolder)
        val requiredExt = sourceFile.extension.ifBlank {
            if (mimeType.contains("csv", ignoreCase = true)) "csv" else "pdf"
        }
        val safeDisplayName = safeExportFileName(displayFileName, requiredExt)
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeDisplayName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$safeSubFolder")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    try {
                        val outStream = resolver.openOutputStream(uri)
                        if (outStream == null) {
                            runCatching { resolver.delete(uri, null, null) }
                            return null
                        }
                        outStream.use { out ->
                            FileInputStream(sourceFile).use { input ->
                                input.copyTo(out)
                            }
                        }
                        values.clear()
                        values.put(MediaStore.Downloads.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                        "Download/$safeSubFolder/$safeDisplayName"
                    } catch (copyErr: Throwable) {
                        runCatching { resolver.delete(uri, null, null) }
                        if (com.example.BuildConfig.DEBUG) copyErr.printStackTrace()
                        null
                    }
                } else {
                    null
                }
            } else {
                @Suppress("DEPRECATION")
                val publicDownloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val targetDir = File(publicDownloads, safeSubFolder)
                val canWritePublic = runCatching {
                    (targetDir.exists() || targetDir.mkdirs()) && targetDir.canWrite()
                }.getOrDefault(false)
                val resolvedDir = if (canWritePublic) {
                    targetDir
                } else {
                    File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir, safeSubFolder).apply {
                        runCatching { if (!exists()) mkdirs() }
                    }
                }
                val destFile = File(resolvedDir, safeDisplayName)
                FileInputStream(sourceFile).use { input ->
                    FileOutputStream(destFile).use { out ->
                        input.copyTo(out)
                    }
                }
                if (canWritePublic) "Download/$safeSubFolder/$safeDisplayName" else destFile.name
            }
        } catch (t: Throwable) {
            if (com.example.BuildConfig.DEBUG) t.printStackTrace()
            null
        }
    }

    /**
     * Menyimpan file PDF ke folder Download publik HP (`Download/<subFolder>`)
     * menggunakan MediaStore.Downloads pada Android 10+ (tanpa izin penyimpanan berbahaya).
     */
    fun savePdfToPublicDownloads(
        context: Context,
        sourceFile: File,
        displayFileName: String,
        subFolder: String = "KTS_AlMustaqim"
    ): String? = saveFileToPublicDownloads(
        context = context,
        sourceFile = sourceFile,
        displayFileName = displayFileName,
        mimeType = "application/pdf",
        subFolder = subFolder
    )

    // === Delegation to FinancePdfGenerator ===

    fun generatePaymentReceiptPdf(
        context: Context,
        receipt: Receipt,
        tariff: MonthlyFeeTariffEntity = MonthlyFeeTariffEntity(),
        institution: InstitutionSettings = InstitutionSettings()
    ): File? = FinancePdfGenerator.generatePaymentReceiptPdf(context, receipt, tariff, institution)

    fun generatePaymentReceiptPdf(
        context: Context,
        invoice: Invoice,
        tariff: MonthlyFeeTariffEntity = MonthlyFeeTariffEntity(),
        institution: InstitutionSettings = InstitutionSettings()
    ): File? = FinancePdfGenerator.generatePaymentReceiptPdf(context, invoice, tariff, institution)

    @JvmName("generatePocketMoneyReportTransaksi")
    fun generatePocketMoneyReport(
        context: Context,
        transactions: List<TransaksiKeuangan>,
        month: String
    ): File? = FinancePdfGenerator.generatePocketMoneyReport(context, transactions, month)

    fun generatePocketMoneyReport(
        context: Context,
        transactions: List<PocketMoneyTransaction>,
        month: String,
        institution: InstitutionSettings = InstitutionSettings(),
        subtitle: String = ""
    ): File? = FinancePdfGenerator.generatePocketMoneyReport(context, transactions, month, institution, subtitle)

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
    ): PocketMoneyPdfExportResult? = FinancePdfGenerator.generateAndSavePocketMoneyReportPdf(
        context = context,
        transactions = transactions,
        month = month,
        institution = institution,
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

    fun shareReceiptViaWhatsApp(
        context: Context,
        receipt: Receipt,
        pdfFile: File? = null,
        guardianPhone: String = "",
        tariff: MonthlyFeeTariffEntity = MonthlyFeeTariffEntity(),
        institution: InstitutionSettings = InstitutionSettings()
    ) = FinancePdfGenerator.shareReceiptViaWhatsApp(context, receipt, pdfFile, guardianPhone, tariff, institution)

    fun shareReceiptViaWhatsApp(
        context: Context,
        invoice: Invoice,
        pdfFile: File? = null,
        guardianPhone: String = "",
        tariff: MonthlyFeeTariffEntity = MonthlyFeeTariffEntity(),
        institution: InstitutionSettings = InstitutionSettings()
    ) = FinancePdfGenerator.shareReceiptViaWhatsApp(context, invoice, pdfFile, guardianPhone, tariff, institution)

    fun sendPocketMoneyWithdrawalWhatsApp(
        context: Context,
        student: Student,
        amount: Long,
        remainingBalance: Long,
        purpose: String,
        dateString: String = SimpleDateFormat("EEEE, dd MMMM yyyy HH:mm", Locale.forLanguageTag("id-ID")).format(Date())
    ) = FinancePdfGenerator.sendPocketMoneyWithdrawalWhatsApp(context, student, amount, remainingBalance, purpose, dateString)

    fun sendPocketMoneyDepositWhatsApp(
        context: Context,
        student: Student,
        amount: Long,
        newBalance: Long,
        payerOrNote: String,
        dateString: String = SimpleDateFormat("EEEE, dd MMMM yyyy HH:mm", Locale.forLanguageTag("id-ID")).format(Date())
    ) = FinancePdfGenerator.sendPocketMoneyDepositWhatsApp(context, student, amount, newBalance, payerOrNote, dateString)

    fun sendPocketMoneySummaryWhatsApp(
        context: Context,
        student: Student,
        currentBalance: Long,
        pendingDebt: Long,
        totalIn: Long,
        totalOut: Long,
        dateString: String = SimpleDateFormat("EEEE, dd MMMM yyyy HH:mm", Locale.forLanguageTag("id-ID")).format(Date())
    ) = FinancePdfGenerator.sendPocketMoneySummaryWhatsApp(context, student, currentBalance, pendingDebt, totalIn, totalOut, dateString)

    fun generateAuditLogReportPdf(
        context: Context,
        reportTitle: String,
        pocketMoneyAuditLogs: List<PocketMoneyAuditLog>,
        systemAuditLogs: List<AuditLog>,
        adminUser: UserProfile? = null,
        institution: InstitutionSettings = InstitutionSettings()
    ): File? = FinancePdfGenerator.generateAuditLogReportPdf(
        context,
        reportTitle,
        pocketMoneyAuditLogs,
        systemAuditLogs,
        adminUser,
        institution
    )

    // === Delegation to AttendancePdfGenerator ===

    fun generateMonthlyAttendanceReportPdf(
        context: Context,
        monthLabel: String,
        students: List<Student>,
        attendanceRecords: List<AttendanceRecord>,
        madinAttendanceRecords: List<MadinAttendanceRecord> = emptyList(),
        institution: InstitutionSettings = InstitutionSettings(),
        officerName: String = "Pengurus Keamanan & Presensi"
    ): File? = AttendancePdfGenerator.generateMonthlyAttendanceReportPdf(
        context,
        monthLabel,
        students,
        attendanceRecords,
        madinAttendanceRecords,
        institution,
        officerName
    )

    fun shareMonthlyAttendancePdf(
        context: Context,
        pdfFile: File,
        monthLabel: String,
        institution: InstitutionSettings = InstitutionSettings()
    ) = AttendancePdfGenerator.shareMonthlyAttendancePdf(context, pdfFile, monthLabel, institution)

    fun openMonthlyAttendancePdf(
        context: Context,
        pdfFile: File
    ) = AttendancePdfGenerator.openMonthlyAttendancePdf(context, pdfFile)

    fun generatePiketSchedulePdf(
        context: Context,
        schedules: List<DormPiketAssignment>,
        filterDayLabel: String = "Semua Hari & Minggu Ro'an",
        dormCount: Int = 2,
        totalStudentsCount: Int = 0,
        institution: InstitutionSettings = InstitutionSettings(),
        officerName: String = "Admin Pesantren & Pengurus Kebersihan"
    ): File? = AttendancePdfGenerator.generatePiketSchedulePdf(
        context,
        schedules,
        filterDayLabel,
        dormCount,
        totalStudentsCount,
        institution,
        officerName
    )

    fun printPiketSchedulePdf(
        context: Context,
        pdfFile: File,
        jobName: String = "Jadwal_Piket_Kebersihan_Pesantren"
    ) = AttendancePdfGenerator.printPiketSchedulePdf(context, pdfFile, jobName)

    fun sharePiketSchedulePdf(
        context: Context,
        pdfFile: File,
        filterLabel: String,
        institution: InstitutionSettings = InstitutionSettings()
    ) = AttendancePdfGenerator.sharePiketSchedulePdf(context, pdfFile, filterLabel, institution)

    /**
     * Membuat poster PDF siap tempel dinding asrama ukuran A4 atau F4/Folio lengkap dengan
     * Kop Resmi Pondok Pesantren Al-Mustaqim Timpik, Tabel Piket Harian (Senin - Sabtu),
     * Tabel Roan Akbar Mingguan (Ahad Pagi 07.00 - 08.30 WIB), Tata Tertib & Sanksi Edukatif,
     * serta Blok Tanda Tangan Resmi.
     */
    fun generatePiketAndRoanWallPosterPdf(
        context: Context,
        schedules: List<DormPiketAssignment>,
        activeStudentsCount: Int,
        paperSize: PiketPosterPaperSize = PiketPosterPaperSize.A4,
        periodLabel: String = PiketPosterPdfGenerator.defaultPeriodLabel(),
        institution: InstitutionSettings = InstitutionSettings(),
        officerName: String = "Pengurus Kebersihan & Keamanan Asrama"
    ): File? = PiketPosterPdfGenerator.generatePiketAndRoanWallPosterPdf(
        context = context,
        schedules = schedules,
        activeStudentsCount = activeStudentsCount,
        paperSize = paperSize,
        periodLabel = periodLabel,
        institution = institution,
        officerName = officerName
    )

    fun printPiketPosterPdf(
        context: Context,
        pdfFile: File,
        paperSize: PiketPosterPaperSize = PiketPosterPaperSize.A4,
        jobName: String = "Poster_Jadwal_Piket_Roan_${paperSize.shortLabel}"
    ) = PiketPosterPdfGenerator.printPiketPosterPdf(context, pdfFile, paperSize, jobName)

    // === Delegation to StudentReportPdfGenerator ===

    fun generateStudentAcademicReportPdf(
        context: Context,
        student: Student,
        hafalanList: List<HafalanRecord>,
        attendanceList: List<AttendanceRecord>,
        activityScore: StudentActivityScore,
        institution: InstitutionSettings = InstitutionSettings()
    ): File? = StudentReportPdfGenerator.generateStudentAcademicReportPdf(
        context,
        student,
        hafalanList,
        attendanceList,
        activityScore,
        institution
    )

    fun generateTahfidzReportPdf(
        context: Context,
        student: Student,
        hafalanList: List<HafalanRecord>,
        institution: InstitutionSettings = InstitutionSettings()
    ): File? = StudentReportPdfGenerator.generateTahfidzReportPdf(context, student, hafalanList, institution)

    fun shareTahfidzReportViaWhatsApp(
        context: Context,
        student: Student,
        pdfFile: File? = null,
        institution: InstitutionSettings = InstitutionSettings()
    ) = StudentReportPdfGenerator.shareTahfidzReportViaWhatsApp(context, student, pdfFile, institution)

    fun generateAllStudentsDirectoryPdf(
        context: Context,
        students: List<Student>,
        institution: InstitutionSettings = InstitutionSettings(),
        adminUser: UserProfile? = null
    ): File? = StudentReportPdfGenerator.generateAllStudentsDirectoryPdf(context, students, institution, adminUser)

    fun printKtsPdf(
        context: Context,
        pdfFile: File,
        jobName: String = "Cetak_KTS_PP_AlMustaqim"
    ) = StudentReportPdfGenerator.printKtsPdf(context, pdfFile, jobName)

    fun generateAndDownloadKtsPdf(
        context: Context,
        students: List<Student>,
        institution: InstitutionSettings = InstitutionSettings()
    ): KtsPdfExportResult? = StudentReportPdfGenerator.generateAndDownloadKtsPdf(context, students, institution)

    fun generateKtsPrintableSheetPdf(
        context: Context,
        students: List<Student>,
        institution: InstitutionSettings = InstitutionSettings()
    ): File? = StudentReportPdfGenerator.generateKtsPrintableSheetPdf(context, students, institution)

    fun generateBulkKts8PerSheetPdf(
        context: Context,
        students: List<Student>,
        institution: InstitutionSettings = InstitutionSettings()
    ): KtsPdfExportResult? = StudentReportPdfGenerator.generateBulkKts8PerSheetPdf(context, students, institution)

    fun generateMudikBusManifestPdf(
        context: Context,
        fleet: MudikFleet,
        consulate: ConsulateRegion?,
        passengers: List<MudikPassenger>,
        institution: InstitutionSettings = InstitutionSettings()
    ): File? = StudentReportPdfGenerator.generateMudikBusManifestPdf(context, fleet, consulate, passengers, institution)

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
    ): File? = StudentReportPdfGenerator.generateUnifiedGuardianReportPdf(
        context = context,
        student = student,
        attendanceList = attendanceList,
        madinAttendanceList = madinAttendanceList,
        hafalanList = hafalanList,
        pocketMoneyTransactions = pocketMoneyTransactions,
        currentBalance = currentBalance,
        currentDebt = currentDebt,
        institution = institution,
        targetCalendar = targetCalendar,
        madinScores = madinScores,
        disciplineViolations = disciplineViolations
    )

    fun shareUnifiedGuardianReportViaWhatsApp(
        context: Context,
        student: Student,
        pdfFile: File?,
        attendancePercent: Int,
        currentBalance: Long,
        institution: InstitutionSettings = InstitutionSettings(),
        targetCalendar: Calendar = Calendar.getInstance()
    ) = StudentReportPdfGenerator.shareUnifiedGuardianReportViaWhatsApp(
        context = context,
        student = student,
        pdfFile = pdfFile,
        attendancePercent = attendancePercent,
        currentBalance = currentBalance,
        institution = institution,
        targetCalendar = targetCalendar
    )

    fun generateStudentImtihanReportPdf(
        context: Context,
        student: Student,
        allStudents: List<Student>,
        allMadinScores: List<MadinScoreRecord>,
        masterKitabs: List<com.example.data.model.MasterKitab> = emptyList(),
        madinClassConfigs: List<com.example.data.model.MadinClassConfig> = emptyList(),
        attendanceRecords: List<AttendanceRecord> = emptyList(),
        madinAttendanceRecords: List<MadinAttendanceRecord> = emptyList(),
        disciplineViolations: List<DisciplineViolationItem> = emptyList(),
        institution: InstitutionSettings = InstitutionSettings(),
        semesterOverride: String? = null,
        academicYearOverride: String? = null,
        manualOverride: ImtihanManualOverride? = null
    ): File? = ImtihanReportPdfGenerator.generateStudentImtihanReportPdf(
        context = context,
        student = student,
        allStudents = allStudents,
        allMadinScores = allMadinScores,
        masterKitabs = masterKitabs,
        madinClassConfigs = madinClassConfigs,
        attendanceRecords = attendanceRecords,
        madinAttendanceRecords = madinAttendanceRecords,
        disciplineViolations = disciplineViolations,
        institution = institution,
        semesterOverride = semesterOverride,
        academicYearOverride = academicYearOverride,
        manualOverride = manualOverride
    )

    fun generateClassImtihanReportsPdf(
        context: Context,
        className: String,
        classStudents: List<Student>,
        allMadinScores: List<MadinScoreRecord>,
        masterKitabs: List<com.example.data.model.MasterKitab> = emptyList(),
        madinClassConfigs: List<com.example.data.model.MadinClassConfig> = emptyList(),
        attendanceRecords: List<AttendanceRecord> = emptyList(),
        madinAttendanceRecords: List<MadinAttendanceRecord> = emptyList(),
        disciplineViolations: List<DisciplineViolationItem> = emptyList(),
        institution: InstitutionSettings = InstitutionSettings(),
        semesterOverride: String? = null,
        academicYearOverride: String? = null
    ): File? = ImtihanReportPdfGenerator.generateClassImtihanReportsPdf(
        context = context,
        className = className,
        classStudents = classStudents,
        allMadinScores = allMadinScores,
        masterKitabs = masterKitabs,
        madinClassConfigs = madinClassConfigs,
        attendanceRecords = attendanceRecords,
        madinAttendanceRecords = madinAttendanceRecords,
        disciplineViolations = disciplineViolations,
        institution = institution,
        semesterOverride = semesterOverride,
        academicYearOverride = academicYearOverride
    )

    fun shareImtihanReportViaWhatsApp(
        context: Context,
        summary: ImtihanStudentSummary,
        pdfFile: File,
        institution: InstitutionSettings = InstitutionSettings()
    ): Boolean = ImtihanReportPdfGenerator.shareImtihanReportViaWhatsApp(
        context = context,
        summary = summary,
        pdfFile = pdfFile,
        institution = institution
    )
}
