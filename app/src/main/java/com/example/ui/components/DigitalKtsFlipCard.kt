package com.example.ui.components

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import com.example.R
import com.example.data.model.Gender
import com.example.data.model.InstitutionSettings
import com.example.data.model.Student
import com.example.data.model.StudentRfidCard
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GenZPink
import com.example.ui.theme.GenZPinkContainer
import com.example.ui.theme.GoldAccent
import com.example.util.PdfReportGenerator
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.oned.Code128Writer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val KTS_TEMPLATE_ASPECT_RATIO = 1050f / 745f

private val RubElHizbVertices = listOf(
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

private val RubElHizbPhotoShape: Shape = GenericShape { size, _ ->
    RubElHizbVertices.forEachIndexed { idx, (nx, ny) ->
        val px = size.width * nx
        val py = size.height * ny
        if (idx == 0) moveTo(px, py) else lineTo(px, py)
    }
    close()
}

/**
 * Kartu Tanda Santri (KTS) Digital interaktif 3D flip yang memakai desain grafis resmi,
 * otomatis terisi biodata & foto santri terbaru, mendukung balik depan/belakang,
 * auto-download PDF ke HP, dan cetak langsung melalui PrintManager Android.
 */
@Composable
fun DigitalKtsFlipCard(
    student: Student,
    rfidCard: StudentRfidCard? = null,
    walletBalance: Long = 0L,
    institution: InstitutionSettings = InstitutionSettings(),
    showActionButtons: Boolean = true,
    modifier: Modifier = Modifier
) {
    var isFlipped by remember { mutableStateOf(false) }
    var isProcessingPdf by remember { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        targetValue = if (isFlipped) 180f else 0f,
        animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
        label = "kts_flip_rotation"
    )
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .aspectRatio(KTS_TEMPLATE_ASPECT_RATIO)
                .graphicsLayer {
                    rotationY = rotation
                    cameraDistance = 14f * density
                }
                .clip(RoundedCornerShape(14.dp))
                .clickable { isFlipped = !isFlipped }
                .testTag("digital_kts_flip_card")
        ) {
            if (rotation <= 90f) {
                KtsFrontSideClean(student = student)
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationY = 180f }
                ) {
                    KtsBackSideClean(student = student)
                }
            }
        }

        if (showActionButtons) {
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = EmeraldPrimary.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { isFlipped = !isFlipped }
                        .testTag("flip_kts_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FlipCameraAndroid,
                            contentDescription = "Balik Kartu E-KTS",
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (!isFlipped) "Balik" else "Depan",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = EmeraldPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                // Unduh PDF (otomatis tersimpan ke Download/KTS_AlMustaqim di HP)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = EmeraldPrimary,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = !isProcessingPdf) {
                            isProcessingPdf = true
                            coroutineScope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    PdfReportGenerator.generateAndDownloadKtsPdf(
                                        context = context,
                                        students = listOf(student),
                                        institution = institution
                                    )
                                }
                                isProcessingPdf = false
                                if (result != null) {
                                    val savedInfo = result.downloadDisplayPath ?: "folder KTS"
                                    Toast.makeText(
                                        context,
                                        "KTS ${student.fullName} terunduh di $savedInfo",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    PdfReportGenerator.openPdfFile(
                                        context,
                                        result.file,
                                        "KTS ${student.fullName}"
                                    )
                                } else {
                                    Toast.makeText(
                                        context,
                                        "Gagal mengunduh berkas PDF KTS",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                        .testTag("download_kts_pdf_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Unduh KTS ke HP",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (isProcessingPdf) "Proses..." else "Unduh HP",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }

                // Cetak Langsung via PrintManager (sekaligus auto-download PDF ke HP)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = GoldAccent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, GoldAccent),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = !isProcessingPdf) {
                            isProcessingPdf = true
                            coroutineScope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    PdfReportGenerator.generateAndDownloadKtsPdf(
                                        context = context,
                                        students = listOf(student),
                                        institution = institution
                                    )
                                }
                                isProcessingPdf = false
                                if (result != null) {
                                    val savedInfo = result.downloadDisplayPath
                                    if (!savedInfo.isNullOrBlank()) {
                                        Toast.makeText(
                                            context,
                                            "Tersimpan di $savedInfo • Menyiapkan cetak...",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    PdfReportGenerator.printKtsPdf(
                                        context = context,
                                        pdfFile = result.file,
                                        jobName = "Cetak_KTS_${student.nis}_${student.fullName}"
                                    )
                                } else {
                                    Toast.makeText(
                                        context,
                                        "Gagal menyiapkan cetak PDF KTS",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                        .testTag("print_kts_pdf_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Print,
                            contentDescription = "Cetak PDF KTS",
                            tint = Color(0xFFB45309),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Cetak",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFB45309)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KtsFrontSideClean(student: Student) {
    val context = LocalContext.current
    val qrPayload = remember(student.nis, student.id, student.fullName) {
        "SIMP-KTS|NIS:${student.nis}|ID:${student.id}|NAMA:${student.fullName}"
    }
    val qrMatrix = remember(qrPayload) {
        runCatching {
            val hints = mapOf(
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 0
            )
            QRCodeWriter().encode(qrPayload, BarcodeFormat.QR_CODE, 0, 0, hints)
        }.getOrNull()
    }
    val barcodePayload = remember(student.nis, student.id) {
        student.nis.ifBlank { student.id }.trim()
    }
    val code128Matrix = remember(barcodePayload) {
        runCatching {
            Code128Writer().encode(barcodePayload, BarcodeFormat.CODE_128, 0, 0)
        }.getOrNull()
    }
    val issueYear = remember(student.entryYear) {
        student.entryYear.filter { it.isDigit() }.take(4).ifBlank { "2027" }
    }
    val initials = remember(student.fullName) {
        student.fullName.trim().split(Regex("\\s+"))
            .take(2).joinToString("") { it.take(1).uppercase() }.ifBlank { "S" }
    }
    val isPutra = student.gender == Gender.PUTRA
    val avatarBg = if (isPutra) EmeraldContainer else GenZPinkContainer
    val avatarFg = if (isPutra) EmeraldPrimary else GenZPink

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(14.dp))
    ) {
        val w = maxWidth
        val h = maxHeight
        val scale = (w.value / 335f).coerceIn(0.72f, 1.35f)

        val density = LocalDensity.current
        val targetPxW = remember(w, density) {
            with(density) { w.toPx().toInt().coerceIn(320, 840) }
        }
        val targetPxH = remember(h, density) {
            with(density) { h.toPx().toInt().coerceIn(220, 596) }
        }

        // Base template artwork (downsampled with RGB_565 to prevent OOM)
        AsyncImage(
            model = remember(context, targetPxW, targetPxH) {
                ImageRequest.Builder(context)
                    .data(R.drawable.kts_card_front_bg)
                    .size(targetPxW, targetPxH)
                    .bitmapConfig(Bitmap.Config.RGB_565)
                    .precision(Precision.INEXACT)
                    .allowHardware(false)
                    .crossfade(false)
                    .diskCachePolicy(CachePolicy.DISABLED)
                    .build()
            },
            contentDescription = "Desain Depan Kartu Tanda Santri ${student.fullName}",
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize()
        )

        // 1. Foto Santri di dalam bingkai Rub-el-Hizb emas-zamrud
        Box(
            modifier = Modifier
                .offset(x = w * 0.0943f, y = h * 0.4107f)
                .size(width = w * 0.2267f, height = h * 0.3839f)
                .clip(RubElHizbPhotoShape)
                .background(avatarBg),
            contentAlignment = Alignment.Center
        ) {
            if (student.photoUri.isNotBlank()) {
                val photoTargetPxW = remember(w, density) {
                    with(density) { (w * 0.2267f).toPx().toInt().coerceIn(96, 360) }
                }
                val photoTargetPxH = remember(h, density) {
                    with(density) { (h * 0.3839f).toPx().toInt().coerceIn(96, 360) }
                }
                SubcomposeAsyncImage(
                    model = remember(context, student.photoUri, photoTargetPxW, photoTargetPxH) {
                        ImageRequest.Builder(context)
                            .data(resolvePhotoModelForCoil(student.photoUri))
                            .size(photoTargetPxW, photoTargetPxH)
                            .precision(Precision.INEXACT)
                            .bitmapConfig(Bitmap.Config.RGB_565)
                            .allowHardware(false)
                            .crossfade(true)
                            .build()
                    },
                    contentDescription = "Foto Santri ${student.fullName}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    loading = {
                        CircularProgressIndicator(
                            modifier = Modifier.size((18f * scale).dp),
                            strokeWidth = 2.dp,
                            color = avatarFg
                        )
                    },
                    error = {
                        Text(
                            text = initials,
                            color = avatarFg,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = (18f * scale).sp
                        )
                    }
                )
            } else {
                Text(
                    text = initials,
                    color = avatarFg,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = (18f * scale).sp
                )
            }
        }

        // 2. Biodata Dinamis Santri (NAMA, NIS, TTL, ALAMAT)
        Column(
            modifier = Modifier
                .offset(x = w * 0.413f, y = h * 0.352f)
                .width(w * 0.445f),
            verticalArrangement = Arrangement.spacedBy((4.2f * scale).dp)
        ) {
            KtsBioRow(label = "NAMA", value = student.fullName, scale = scale)
            KtsBioRow(label = "NIS", value = student.nis, scale = scale)
            KtsBioRow(label = "TTL", value = student.birthPlaceDate, scale = scale)
            KtsBioRow(
                label = "ALAMAT",
                value = student.address,
                scale = scale,
                maxLines = 2
            )
        }

        // 3. QR Code Dinamis (kiri segel emas)
        val qrSize = w * 0.112f
        val qrTopY = h * 0.8067f - (qrSize / 2f)
        Surface(
            shape = RoundedCornerShape(3.dp),
            color = Color.White,
            border = BorderStroke(0.5.dp, Color(0xFFE2E8F0)),
            modifier = Modifier
                .offset(x = w * 0.720f, y = qrTopY)
                .size(qrSize)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(2.dp)
            ) {
                if (qrMatrix != null && qrMatrix.width > 0 && qrMatrix.height > 0) {
                    val cellW = size.width / qrMatrix.width.toFloat()
                    val cellH = size.height / qrMatrix.height.toFloat()
                    for (my in 0 until qrMatrix.height) {
                        for (mx in 0 until qrMatrix.width) {
                            if (qrMatrix.get(mx, my)) {
                                drawRect(
                                    color = Color.Black,
                                    topLeft = Offset(mx * cellW, my * cellH),
                                    size = Size(cellW + 0.3f, cellH + 0.3f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Teks Tahun Terbit di tengah segel emas (ISSUE + Tahun Masuk)
        val sealBoxSize = w * 0.084f
        Box(
            modifier = Modifier
                .offset(
                    x = w * 0.9076f - sealBoxSize / 2f,
                    y = h * 0.8067f - sealBoxSize / 2f
                )
                .size(sealBoxSize),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "ISSUE",
                    color = Color(0xFF451A03),
                    fontSize = (5.5f * scale).sp,
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = (6.0f * scale).sp
                )
                Text(
                    text = issueYear,
                    color = Color(0xFF451A03),
                    fontSize = (7.2f * scale).sp,
                    fontWeight = FontWeight.Black,
                    lineHeight = (7.6f * scale).sp
                )
            }
        }

        // 5. Barcode Code-128 & NIS di pojok kanan bawah
        Surface(
            shape = RoundedCornerShape(2.dp),
            color = Color.White.copy(alpha = 0.94f),
            modifier = Modifier
                .offset(x = w * 0.728f, y = h * 0.898f)
                .size(width = w * 0.240f, height = h * 0.078f)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 2.dp, vertical = 1.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    if (code128Matrix != null && code128Matrix.width > 0) {
                        val unitW = size.width / code128Matrix.width.toFloat()
                        for (bx in 0 until code128Matrix.width) {
                            if (code128Matrix.get(bx, 0)) {
                                drawRect(
                                    color = Color.Black,
                                    topLeft = Offset(bx * unitW, 0f),
                                    size = Size(unitW + 0.25f, size.height)
                                )
                            }
                        }
                    }
                }
                Text(
                    text = student.nis.ifBlank { student.id },
                    color = Color.Black,
                    fontSize = (5.6f * scale).sp,
                    lineHeight = (6.0f * scale).sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun KtsBioRow(
    label: String,
    value: String,
    scale: Float,
    maxLines: Int = 1
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = "$label:",
            color = Color(0xFF0F172A),
            fontSize = (8.8f * scale).sp,
            lineHeight = (10.5f * scale).sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.width((44f * scale).dp)
        )
        Text(
            text = value.ifBlank { "-" },
            color = Color(0xFF1E293B),
            fontSize = (8.8f * scale).sp,
            lineHeight = (10.5f * scale).sp,
            fontWeight = FontWeight.Bold,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun KtsBackSideClean(student: Student) {
    val qrPayload = remember(student.nis, student.id, student.fullName) {
        "SIMP-KTS|NIS:${student.nis}|ID:${student.id}|NAMA:${student.fullName}"
    }
    val qrMatrix = remember(qrPayload) {
        runCatching {
            val hints = mapOf(
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 0
            )
            QRCodeWriter().encode(qrPayload, BarcodeFormat.QR_CODE, 0, 0, hints)
        }.getOrNull()
    }
    val barcodePayload = remember(student.nis, student.id) {
        student.nis.ifBlank { student.id }.trim()
    }
    val code128Matrix = remember(barcodePayload) {
        runCatching {
            Code128Writer().encode(barcodePayload, BarcodeFormat.CODE_128, 0, 0)
        }.getOrNull()
    }

    val context = LocalContext.current
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(14.dp))
    ) {
        val w = maxWidth
        val h = maxHeight
        val scale = (w.value / 335f).coerceIn(0.72f, 1.35f)
        val targetPxW = remember(w, density) {
            with(density) { w.toPx().toInt().coerceIn(320, 840) }
        }
        val targetPxH = remember(h, density) {
            with(density) { h.toPx().toInt().coerceIn(220, 596) }
        }

        // Base template artwork (downsampled with RGB_565 to prevent OOM)
        AsyncImage(
            model = remember(context, targetPxW, targetPxH) {
                ImageRequest.Builder(context)
                    .data(R.drawable.kts_card_back_bg)
                    .size(targetPxW, targetPxH)
                    .bitmapConfig(Bitmap.Config.RGB_565)
                    .precision(Precision.INEXACT)
                    .allowHardware(false)
                    .crossfade(false)
                    .diskCachePolicy(CachePolicy.DISABLED)
                    .build()
            },
            contentDescription = "Desain Belakang Kartu Tanda Santri ${student.fullName}",
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize()
        )

        // 1. Kotak putih kiri bawah: Barcode Code-128 & NIS dinamis
        Column(
            modifier = Modifier
                .offset(x = w * 0.044f, y = h * 0.793f)
                .size(width = w * 0.304f, height = h * 0.135f)
                .padding(horizontal = 3.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (code128Matrix != null && code128Matrix.width > 0) {
                    val unitW = size.width / code128Matrix.width.toFloat()
                    for (bx in 0 until code128Matrix.width) {
                        if (code128Matrix.get(bx, 0)) {
                            drawRect(
                                color = Color.Black,
                                topLeft = Offset(bx * unitW, 0f),
                                size = Size(unitW + 0.25f, size.height)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = student.nis.ifBlank { student.id },
                color = Color.Black,
                fontSize = (7.2f * scale).sp,
                lineHeight = (7.8f * scale).sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }

        // 2. Kotak putih kanan bawah: QR Code dinamis
        Box(
            modifier = Modifier
                .offset(x = w * 0.875f, y = h * 0.798f)
                .size(width = w * 0.095f, height = h * 0.134f),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(1.5.dp)
                    .aspectRatio(1f)
            ) {
                if (qrMatrix != null && qrMatrix.width > 0 && qrMatrix.height > 0) {
                    val cellW = size.width / qrMatrix.width.toFloat()
                    val cellH = size.height / qrMatrix.height.toFloat()
                    for (my in 0 until qrMatrix.height) {
                        for (mx in 0 until qrMatrix.width) {
                            if (qrMatrix.get(mx, my)) {
                                drawRect(
                                    color = Color.Black,
                                    topLeft = Offset(mx * cellW, my * cellH),
                                    size = Size(cellW + 0.3f, cellH + 0.3f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
