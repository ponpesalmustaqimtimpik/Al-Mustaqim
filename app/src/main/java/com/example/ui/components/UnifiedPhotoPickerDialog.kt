package com.example.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.data.model.Gender
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GenZPink
import com.example.ui.theme.GenZPinkContainer
import com.example.ui.theme.OnEmeraldContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

private const val UNIFIED_PHOTO_TAG = "UnifiedPhotoPicker"

fun createAppPhotoUri(context: Context, prefix: String = "foto"): Uri {
    val subDir = if (prefix.startsWith("santri")) "santri_photos" else "app_photos"
    val photoDir = File(context.filesDir, subDir).apply {
        if (!exists()) mkdirs()
    }
    val cleanPrefix = prefix.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "foto" }
    val photoFile = File(photoDir, "${cleanPrefix}_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        photoFile
    )
}

fun persistSantriImage(context: Context, sourceUri: Uri, prefix: String = "santri"): Uri {
    return try {
        val uriStr = sourceUri.toString()
        val pathStr = sourceUri.path ?: ""
        if (uriStr.startsWith("data:image") || uriStr.startsWith("http://") || uriStr.startsWith("https://")) {
            return sourceUri
        }
        if (uriStr.contains("santri_photos") || pathStr.contains("santri_photos")) {
            return sourceUri
        }
        val photoDir = File(context.filesDir, "santri_photos").apply {
            if (!exists()) mkdirs()
        }
        val cleanPrefix = prefix.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "santri" }
        val targetFile = File(photoDir, "${cleanPrefix}_${System.currentTimeMillis()}.jpg")

        context.contentResolver.openInputStream(sourceUri)?.use { input: InputStream ->
            FileOutputStream(targetFile).use { output: FileOutputStream ->
                input.copyTo(output)
            }
        }

        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            targetFile
        )
    } catch (e: Exception) {
        Log.e(UNIFIED_PHOTO_TAG, "Error persisting santri image to internal storage", e)
        sourceUri
    }
}

fun compressImageUriToJpegBytes(
    context: Context,
    uriString: String,
    maxDimension: Int = 960,
    quality: Int = 80
): ByteArray? {
    if (uriString.isBlank() ||
        uriString.startsWith("http://") ||
        uriString.startsWith("https://") ||
        uriString.startsWith("data:image")
    ) {
        return null
    }
    return try {
        val uri = Uri.parse(uriString)
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: run {
                val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: ""
                val internalCandidate = File(File(context.filesDir, "santri_photos"), fileName)
                if (internalCandidate.exists()) internalCandidate.readBytes() else null
            } ?: return null

        val boundsOpts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
        var sampleSize = 1
        while (boundsOpts.outWidth / sampleSize > maxDimension * 2 || boundsOpts.outHeight / sampleSize > maxDimension * 2) {
            sampleSize *= 2
        }
        val decodeOpts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = android.graphics.BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            ?: return null

        val w = decoded.width.coerceAtLeast(1)
        val h = decoded.height.coerceAtLeast(1)
        val scale = (maxDimension.toFloat() / maxOf(w, h).toFloat()).coerceAtMost(1f)
        val targetW = (w * scale).toInt().coerceAtLeast(1)
        val targetH = (h * scale).toInt().coerceAtLeast(1)
        val scaled = if (targetW != w || targetH != h) {
            android.graphics.Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
        } else {
            decoded
        }
        val baos = java.io.ByteArrayOutputStream()
        scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, quality, baos)
        if (scaled !== decoded) decoded.recycle()
        scaled.recycle()
        baos.toByteArray()
    } catch (e: Exception) {
        Log.e(UNIFIED_PHOTO_TAG, "Failed to compress image URI", e)
        null
    }
}

fun resolvePhotoModelForCoil(photoUri: String): Any {
    if (photoUri.startsWith("data:image")) {
        val base64Part = photoUri.substringAfter("base64,", "")
        if (base64Part.isNotBlank()) {
            return runCatching {
                android.util.Base64.decode(base64Part, android.util.Base64.DEFAULT)
            }.getOrElse { Uri.parse(photoUri) }
        }
    }
    return Uri.parse(photoUri)
}

class UnifiedMediaPickerState(
    val launchCamera: () -> Unit,
    val launchGallery: () -> Unit,
    val showSourceChooser: () -> Unit,
    val openChooser: () -> Unit,
    val isChooserVisible: Boolean,
    val dismissChooser: () -> Unit,
    val permissionDenied: Boolean,
    val clearPermissionError: () -> Unit
)

@Composable
fun rememberUnifiedMediaPicker(
    filePrefix: String = "foto",
    persistToInternalStorage: Boolean = false,
    onPhotoSelected: (Uri) -> Unit,
    onPermissionDenied: () -> Unit = {}
): UnifiedMediaPickerState {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var isChooserOpen by rememberSaveable { mutableStateOf(false) }
    var pendingCameraUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var hasPermissionDenied by rememberSaveable { mutableStateOf(false) }

    fun handleSelected(sourceUri: Uri) {
        if (persistToInternalStorage) {
            coroutineScope.launch {
                val persistentUri = withContext(Dispatchers.IO) {
                    persistSantriImage(context, sourceUri, filePrefix)
                }
                onPhotoSelected(persistentUri)
            }
        } else {
            onPhotoSelected(sourceUri)
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            handleSelected(uri)
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uriStr = pendingCameraUriString
        if (success && !uriStr.isNullOrBlank()) {
            handleSelected(Uri.parse(uriStr))
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            hasPermissionDenied = false
            runCatching {
                val uri = createAppPhotoUri(context, filePrefix)
                pendingCameraUriString = uri.toString()
                cameraLauncher.launch(uri)
            }
        } else {
            hasPermissionDenied = true
            onPermissionDenied()
        }
    }

    val executeCamera = remember(context, filePrefix) {
        {
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED

            if (hasPermission) {
                hasPermissionDenied = false
                runCatching {
                    val uri = createAppPhotoUri(context, filePrefix)
                    pendingCameraUriString = uri.toString()
                    cameraLauncher.launch(uri)
                }
            } else {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }
    }

    val executeGallery = remember {
        {
            galleryLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }
    }

    return remember(isChooserOpen, hasPermissionDenied, executeCamera, executeGallery) {
        UnifiedMediaPickerState(
            launchCamera = {
                isChooserOpen = false
                executeCamera()
            },
            launchGallery = {
                isChooserOpen = false
                executeGallery()
            },
            showSourceChooser = { isChooserOpen = true },
            openChooser = { isChooserOpen = true },
            isChooserVisible = isChooserOpen,
            dismissChooser = { isChooserOpen = false },
            permissionDenied = hasPermissionDenied,
            clearPermissionError = { hasPermissionDenied = false }
        )
    }
}

@Composable
fun UnifiedPhotoPickerDialog(
    title: String = "Pilih Sumber Foto",
    subtitle: String = "Ambil foto langsung dengan Kamera atau pilih dari Galeri HP Anda.",
    onDismiss: () -> Unit,
    onPickCamera: () -> Unit,
    onPickGallery: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .testTag("photo_source_picker_dialog"),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                onDismiss()
                                onPickCamera()
                            }
                            .testTag("picker_option_camera"),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = EmeraldContainer.copy(alpha = 0.5f)),
                        border = BorderStroke(1.2.dp, EmeraldPrimary)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldPrimary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CameraAlt,
                                    contentDescription = "Kamera",
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Kamera HP",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Ambil foto langsung",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                onDismiss()
                                onPickGallery()
                            }
                            .testTag("picker_option_gallery"),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)),
                        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.secondary)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.secondary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PhotoLibrary,
                                    contentDescription = "Galeri",
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Galeri Foto",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Pilih dari memori HP",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }
}

@Composable
fun SantriAvatarImage(
    photoUri: String,
    fallbackInitials: String,
    gender: Gender,
    size: Dp = 46.dp,
    shape: Shape = CircleShape,
    fontSize: TextUnit = 18.sp,
    borderColor: Color? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isPutra = gender == Gender.PUTRA
    val bgColor = if (isPutra) EmeraldContainer else GenZPinkContainer
    val textColor = if (isPutra) EmeraldPrimary else GenZPink
    val borderMod = if (borderColor != null) {
        Modifier.border(1.5.dp, borderColor, shape)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(bgColor)
            .then(borderMod),
        contentAlignment = Alignment.Center
    ) {
        if (photoUri.isNotBlank()) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(resolvePhotoModelForCoil(photoUri))
                    .crossfade(true)
                    .build(),
                contentDescription = "Foto Profil Santri",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = {
                    CircularProgressIndicator(
                        modifier = Modifier.size(size * 0.45f),
                        strokeWidth = 2.dp,
                        color = textColor
                    )
                },
                error = {
                    Text(
                        text = fallbackInitials.ifBlank { "S" }.take(2).uppercase(),
                        color = textColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = fontSize
                    )
                }
            )
        } else {
            Text(
                text = fallbackInitials.ifBlank { "S" }.take(2).uppercase(),
                color = textColor,
                fontWeight = FontWeight.Bold,
                fontSize = fontSize
            )
        }
    }
}

@Composable
fun UnifiedPhotoPickerCard(
    photoUri: String,
    studentName: String,
    gender: Gender = Gender.PUTRA,
    onPhotoUriChanged: (String) -> Unit,
    modifier: Modifier = Modifier,
    photoFilePrefix: String = "santri",
    title: String = "Foto Profil Santri",
    subtitle: String = "Kamera atau Galeri",
    isUploadingPhoto: Boolean = false,
    isPendingOfflineSync: Boolean = false,
    showCardContainer: Boolean = true
) {
    val context = LocalContext.current
    val isPutra = gender == Gender.PUTRA
    val accentColor = if (isPutra) EmeraldPrimary else GenZPink
    val containerColor = if (isPutra) EmeraldContainer else GenZPinkContainer

    val pickerState = rememberUnifiedMediaPicker(
        filePrefix = photoFilePrefix,
        persistToInternalStorage = true,
        onPhotoSelected = { newUri -> onPhotoUriChanged(newUri.toString()) }
    )

    if (pickerState.isChooserVisible) {
        UnifiedPhotoPickerDialog(
            title = "Pilih Foto Profil Santri",
            subtitle = "Pilih cara untuk menambahkan foto profil santri:",
            onDismiss = { pickerState.dismissChooser() },
            onPickCamera = { pickerState.launchCamera() },
            onPickGallery = { pickerState.launchGallery() }
        )
    }

    val content = @Composable {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (showCardContainer) 16.dp else 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.PhotoCamera,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp
                        )
                    }
                }

                if (isUploadingPhoto) {
                    Surface(shape = RoundedCornerShape(8.dp), color = containerColor) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(12.dp), color = accentColor, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Mengunggah...", color = accentColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                } else if (photoUri.isNotBlank()) {
                    val isRemoteSynced = photoUri.startsWith("https://", ignoreCase = true) ||
                        photoUri.startsWith("http://", ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isPendingOfflineSync) Color(0xFFFFF3E0) else EmeraldContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = when {
                                    isPendingOfflineSync -> Icons.Default.CloudOff
                                    isRemoteSynced -> Icons.Default.CloudDone
                                    else -> Icons.Default.CheckCircle
                                },
                                contentDescription = null,
                                tint = if (isPendingOfflineSync) Color(0xFFB45309) else OnEmeraldContainer,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = when {
                                    isPendingOfflineSync -> "Simpan Lokal (Offline)"
                                    isRemoteSynced -> "Tersinkron Cloud"
                                    else -> "Foto Aktif"
                                },
                                color = if (isPendingOfflineSync) Color(0xFFB45309) else OnEmeraldContainer,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(86.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(enabled = !isUploadingPhoto) { pickerState.openChooser() }
                        .border(1.5.dp, accentColor, RoundedCornerShape(18.dp))
                        .testTag("santri_photo_avatar_preview"),
                    contentAlignment = Alignment.BottomEnd
                ) {
                    if (photoUri.isNotBlank()) {
                        SubcomposeAsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(resolvePhotoModelForCoil(photoUri))
                                .crossfade(true)
                                .build(),
                            contentDescription = "Foto Profil ${studentName.ifBlank { "Santri" }}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                            loading = {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.dp, color = accentColor)
                                }
                            },
                            error = {
                                Box(
                                    modifier = Modifier.fillMaxSize().background(containerColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = studentName.ifBlank { "S" }.take(2).uppercase(),
                                        color = accentColor,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 24.sp
                                    )
                                }
                            }
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize().background(containerColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = studentName.ifBlank { "S" }.take(2).uppercase(),
                                color = accentColor,
                                fontWeight = FontWeight.Bold,
                                fontSize = 24.sp
                            )
                        }
                    }

                    if (isUploadingPhoto) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.55f))
                                .testTag("santri_photo_upload_spinner"),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp), color = Color.White, strokeWidth = 2.5.dp)
                        }
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = accentColor,
                            contentColor = Color.White,
                            shadowElevation = 3.dp,
                            modifier = Modifier.padding(4.dp).size(24.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.CameraAlt, contentDescription = "Pilih Sumber Foto", modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { pickerState.launchCamera() },
                            enabled = !isUploadingPhoto,
                            colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("santri_photo_picker_camera_button")
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Kamera", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        OutlinedButton(
                            onClick = { pickerState.launchGallery() },
                            enabled = !isUploadingPhoto,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("santri_photo_picker_gallery_button")
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(15.dp), tint = accentColor)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Galeri", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }

                    if (photoUri.isNotBlank()) {
                        OutlinedButton(
                            onClick = { onPhotoUriChanged("") },
                            enabled = !isUploadingPhoto,
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.fillMaxWidth().height(36.dp).testTag("santri_photo_picker_remove_button")
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Hapus Foto", fontSize = 11.sp)
                        }
                    }
                }
            }

            if (isUploadingPhoto || photoUri.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isPendingOfflineSync) Color(0xFFFFF3E0) else containerColor.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth().testTag("santri_photo_uri_tag")
                ) {
                    Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = when {
                                isUploadingPhoto -> Icons.Default.CloudUpload
                                isPendingOfflineSync -> Icons.Default.CloudOff
                                else -> Icons.Default.CheckCircle
                            },
                            contentDescription = null,
                            tint = if (isPendingOfflineSync) Color(0xFFB45309) else accentColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    isUploadingPhoto -> "Mengompresi & mengunggah foto..."
                                    isPendingOfflineSync -> "Foto disimpan lokal • Sinkronisasi Cloud tertunda (Offline)"
                                    photoUri.startsWith("https://", ignoreCase = true) ||
                                        photoUri.startsWith("http://", ignoreCase = true) -> "Tersinkron ke Cloud Storage"
                                    else -> "Sumber Foto:"
                                },
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isPendingOfflineSync) Color(0xFFB45309) else accentColor
                            )
                            if (photoUri.isNotBlank() && !isUploadingPhoto) {
                                Text(
                                    text = photoUri,
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = pickerState.permissionDenied) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Izin kamera tidak diizinkan. Silakan aktifkan izin kamera atau gunakan tombol 'Galeri' untuk memilih foto.",
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontSize = 11.sp,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { pickerState.clearPermissionError() }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Tutup", modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }
    }

    if (showCardContainer) {
        Card(
            modifier = modifier.fillMaxWidth().testTag("santri_photo_picker_card"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            content()
        }
    } else {
        Box(modifier = modifier) { content() }
    }
}
