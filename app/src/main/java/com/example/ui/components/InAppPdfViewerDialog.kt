package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.EmeraldPrimary
import com.example.util.PdfReportGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private data class RenderedPdfPageState(
    val bitmap: Bitmap? = null,
    val pageCount: Int = 0,
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)

/**
 * Penampil PDF bawaan aplikasi menggunakan [PdfRenderer] Android.
 * Membaca berkas PDF secara langsung tanpa bergantung pada aplikasi pembaca PDF eksternal
 * sehingga pengguna dapat langsung memeriksa laporan tanpa keluar dari aplikasi.
 */
@Composable
fun InAppPdfViewerDialog(
    file: File,
    title: String,
    subtitle: String? = null,
    shareExtraText: String = "",
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var currentPageIndex by remember(file.absolutePath) { mutableIntStateOf(0) }
    var zoomLevel by remember(file.absolutePath) { mutableFloatStateOf(1f) }
    var renderState by remember(file.absolutePath) { mutableStateOf(RenderedPdfPageState()) }

    DisposableEffect(file.absolutePath, currentPageIndex) {
        onDispose {
            // Bitmap recycling ditangani dengan aman setelah tidak lagi dirender oleh UI
        }
    }

    LaunchedEffect(file.absolutePath, currentPageIndex) {
        val previousBitmap = renderState.bitmap
        renderState = renderState.copy(isLoading = true, errorMessage = null)
        val result = withContext(Dispatchers.IO) {
            renderPdfPageSafely(file = file, pageIndex = currentPageIndex)
        }
        renderState = result
        if (previousBitmap != null && previousBitmap !== result.bitmap && !previousBitmap.isRecycled) {
            runCatching { previousBitmap.recycle() }
        }
    }

    DisposableEffect(file.absolutePath) {
        onDispose {
            val bmp = renderState.bitmap
            if (bmp != null && !bmp.isRecycled) {
                runCatching { bmp.recycle() }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("in_app_pdf_viewer_dialog"),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header Bar
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PictureAsPdf,
                            contentDescription = "Ikon PDF",
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val pageInfo = if (renderState.pageCount > 0) {
                                "Halaman ${currentPageIndex + 1} dari ${renderState.pageCount}"
                            } else {
                                subtitle ?: file.name
                            }
                            Text(
                                text = pageInfo,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { zoomLevel = (zoomLevel - 0.5f).coerceAtLeast(1f) },
                            enabled = zoomLevel > 1f,
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("in_app_pdf_zoom_out_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ZoomOut,
                                contentDescription = "Perkecil tampilan PDF"
                            )
                        }
                        IconButton(
                            onClick = { zoomLevel = (zoomLevel + 0.5f).coerceAtMost(2.5f) },
                            enabled = zoomLevel < 2.5f,
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("in_app_pdf_zoom_in_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ZoomIn,
                                contentDescription = "Perbesar tampilan PDF"
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("in_app_pdf_close_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Tutup pratinjau PDF"
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                // Page Canvas Area
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    val baseWidth = (maxWidth - 24.dp).coerceAtLeast(240.dp)
                    val targetWidth = baseWidth * zoomLevel

                    when {
                        renderState.isLoading && renderState.bitmap == null -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(24.dp)
                            ) {
                                CircularProgressIndicator(color = EmeraldPrimary)
                                Text(
                                    text = "Memuat halaman PDF...",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        renderState.errorMessage != null -> {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PictureAsPdf,
                                        contentDescription = "PDF tersimpan",
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Text(
                                        text = renderState.errorMessage ?: "Pratinjau halaman tidak tersedia.",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Gunakan tombol Cetak atau WhatsApp di bawah untuk membuka/mengirim berkas ${file.name}.",
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        renderState.bitmap != null -> {
                            val bmp = renderState.bitmap!!
                            val vScroll = rememberScrollState()
                            val hScroll = rememberScrollState()
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(vScroll)
                                    .horizontalScroll(hScroll)
                                    .padding(12.dp),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color.White,
                                    shadowElevation = 4.dp,
                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                                ) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Halaman ${currentPageIndex + 1} dari $title",
                                        contentScale = ContentScale.FillWidth,
                                        modifier = Modifier
                                            .width(targetWidth)
                                            .testTag("in_app_pdf_page_image")
                                    )
                                }
                            }
                        }
                    }
                }

                // Pagination Bar (if multi-page)
                if (renderState.pageCount > 1) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (currentPageIndex > 0) currentPageIndex -= 1
                                },
                                enabled = currentPageIndex > 0,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("in_app_pdf_prev_page_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = "Halaman sebelumnya"
                                )
                                Text("Sebelumnya", fontSize = 12.sp)
                            }
                            Text(
                                text = "${currentPageIndex + 1} / ${renderState.pageCount}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            OutlinedButton(
                                onClick = {
                                    if (currentPageIndex < renderState.pageCount - 1) currentPageIndex += 1
                                },
                                enabled = currentPageIndex < renderState.pageCount - 1,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("in_app_pdf_next_page_btn")
                            ) {
                                Text("Berikutnya", fontSize = 12.sp)
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Halaman berikutnya"
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                // Bottom Action Bar
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 3.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    PdfReportGenerator.printPdfFile(context, file, title)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("in_app_pdf_print_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Print,
                                    contentDescription = "Cetak PDF",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Cetak", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = {
                                    PdfReportGenerator.sharePdfToWhatsApp(
                                        context = context,
                                        file = file,
                                        title = title,
                                        extraText = shareExtraText.ifBlank { "Terlampir $title (${file.name})." }
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF15803D)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("in_app_pdf_whatsapp_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Kirim via WhatsApp",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("WhatsApp", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    PdfReportGenerator.sharePdfFile(
                                        context = context,
                                        file = file,
                                        title = "Bagikan $title",
                                        extraText = shareExtraText.ifBlank { "Terlampir $title (${file.name})." }
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("in_app_pdf_share_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = "Bagikan ke aplikasi lain",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Bagikan", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = {
                                    PdfReportGenerator.openPdfFile(context, file, title)
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("in_app_pdf_external_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "Buka di aplikasi pembaca PDF lain",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("App Lain", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun renderPdfPageSafely(file: File, pageIndex: Int): RenderedPdfPageState {
    if (!file.exists() || !file.isFile || file.length() <= 0L) {
        return RenderedPdfPageState(
            bitmap = null,
            pageCount = 0,
            isLoading = false,
            errorMessage = "Berkas PDF tidak ditemukan atau kosong."
        )
    }
    var pfd: ParcelFileDescriptor? = null
    var renderer: PdfRenderer? = null
    return try {
        pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        renderer = PdfRenderer(pfd)
        val totalPages = renderer.pageCount
        if (totalPages <= 0) {
            return RenderedPdfPageState(
                bitmap = null,
                pageCount = 0,
                isLoading = false,
                errorMessage = "Dokumen PDF tidak memiliki halaman."
            )
        }
        val safeIndex = pageIndex.coerceIn(0, totalPages - 1)
        renderer.openPage(safeIndex).use { page ->
            val maxRenderWidth = 1240
            val scale = (maxRenderWidth.toFloat() / page.width.coerceAtLeast(1).toFloat())
                .coerceIn(1.2f, 2.2f)
            val widthPx = (page.width * scale).toInt().coerceIn(300, 1440)
            val heightPx = (page.height * scale).toInt().coerceIn(400, 2200)
            val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(AndroidColor.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            RenderedPdfPageState(
                bitmap = bitmap,
                pageCount = totalPages,
                isLoading = false,
                errorMessage = null
            )
        }
    } catch (t: Throwable) {
        RenderedPdfPageState(
            bitmap = null,
            pageCount = 0,
            isLoading = false,
            errorMessage = "Pratinjau langsung tidak didukung perangkat ini."
        )
    } finally {
        runCatching { renderer?.close() }
        runCatching { pfd?.close() }
    }
}
