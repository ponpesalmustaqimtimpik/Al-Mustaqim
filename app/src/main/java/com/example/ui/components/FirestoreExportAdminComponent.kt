package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.UserProfile
import com.example.data.repository.FirestoreDatabaseExporter
import com.example.ui.LastFirestoreExportSummary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldDark
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Komponen antarmuka admin terisolasi untuk mengambil seluruh data live Cloud Firestore
 * menjadi berkas JSON, memeriksa pratinjau & integritas SHA-256, serta mengunduh atau
 * membagikan cadangan sebelum admin menjalankan reset database terpisah.
 */
@Composable
fun FirestoreExportAdminCard(
    currentUser: UserProfile,
    isFirebaseAuthConnected: Boolean,
    isExportingFirestoreJson: Boolean,
    isBusyWithReset: Boolean = false,
    lastFirestoreExportSummary: LastFirestoreExportSummary? = null,
    exportedFiles: List<File> = emptyList(),
    onTriggerExportFirestoreJson: (redactSensitiveCredentials: Boolean) -> Unit,
    onSaveExportToUri: (sourceFile: File, destinationUri: Uri) -> Unit,
    onShareExportFile: (file: File) -> Unit,
    onDeleteExportFile: (file: File) -> Unit,
    onRequestConnectCloud: () -> Unit = {},
    onRefreshArchives: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hasAdminAuthority = remember(currentUser.id, currentUser.role) {
        FirestoreDatabaseExporter.canExportDatabase(currentUser)
    }

    if (!hasAdminAuthority) {
        Card(
            modifier = modifier
                .fillMaxWidth()
                .testTag("firestore_export_restricted_banner"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f))
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Akses Ekspor Terkunci",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(26.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Ekspor Database Firestore Terkunci",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = "Akses ditolak untuk peran ${currentUser.role.title}. Hanya Super Admin atau Admin Pesantren yang diizinkan mengambil seluruh data Firestore.",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        return
    }

    var redactSensitiveCredentials by remember { mutableStateOf(true) }
    var showArchiveList by remember { mutableStateOf(false) }
    var pendingDownloadFile by remember { mutableStateOf<File?>(null) }
    var previewFileAndText by remember { mutableStateOf<Pair<File, String>?>(null) }
    var fileToDelete by remember { mutableStateOf<File?>(null) }

    val dateFormatter = remember {
        SimpleDateFormat("dd MMM yyyy, HH:mm:ss", Locale.forLanguageTag("id-ID"))
    }

    val createJsonDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { destinationUri: Uri? ->
        val source = pendingDownloadFile
        pendingDownloadFile = null
        if (destinationUri != null && source != null) {
            onSaveExportToUri(source, destinationUri)
        }
    }

    val launchDownloadPicker: (File) -> Unit = { file ->
        pendingDownloadFile = file
        createJsonDocumentLauncher.launch(file.name)
    }

    val totalCoveredCollections = remember {
        FirestoreDatabaseExporter.ALL_ROOT_COLLECTIONS.size +
            FirestoreDatabaseExporter.ALL_PESANTREN_SUBCOLLECTIONS.size
    }

    val latestFile = remember(lastFirestoreExportSummary, exportedFiles) {
        lastFirestoreExportSummary?.let { File(it.filePath) }?.takeIf { it.exists() }
            ?: exportedFiles.firstOrNull()
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("firestore_export_admin_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.25.dp, EmeraldPrimary.copy(alpha = 0.5f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Admin Terverifikasi
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = EmeraldContainer.copy(alpha = 0.7f),
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.CloudDownload,
                            contentDescription = "Ekspor Firestore JSON",
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Ekspor Database Firestore (JSON)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Ambil seluruh snapshot live Firestore sebelum reset database terpisah.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Security & Scope Status Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusBadgeChip(
                    icon = Icons.Default.VerifiedUser,
                    label = currentUser.role.title,
                    containerColor = EmeraldContainer.copy(alpha = 0.6f),
                    contentColor = EmeraldPrimary
                )
                StatusBadgeChip(
                    icon = Icons.Default.Shield,
                    label = "$totalCoveredCollections Koleksi",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
                StatusBadgeChip(
                    icon = if (isFirebaseAuthConnected) Icons.Default.CheckCircle else Icons.Default.CloudOff,
                    label = if (isFirebaseAuthConnected) "Cloud Terhubung" else "Cloud Offline",
                    containerColor = if (isFirebaseAuthConnected) {
                        EmeraldContainer.copy(alpha = 0.6f)
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    },
                    contentColor = if (isFirebaseAuthConnected) {
                        EmeraldPrimary
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )
            }

            // Toggle penyamaran kredensial sensitif
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { redactSensitiveCredentials = !redactSensitiveCredentials }
                    .minimumInteractiveComponentSize()
                    .padding(horizontal = 4.dp)
                    .testTag("redact_credentials_checkbox"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = redactSensitiveCredentials,
                    onCheckedChange = { redactSensitiveCredentials = it }
                )
                Spacer(modifier = Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Samarkan password, PIN & token sensitif (Disarankan)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Field password, pinHash, dan token diganti menjadi [REDACTED] pada hasil JSON.",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Tombol utama pengambilan seluruh data Firestore
            Button(
                onClick = { onTriggerExportFirestoreJson(redactSensitiveCredentials) },
                enabled = isFirebaseAuthConnected && !isExportingFirestoreJson && !isBusyWithReset,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("export_firestore_full_json_button"),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                shape = RoundedCornerShape(12.dp)
            ) {
                if (isExportingFirestoreJson) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Mengambil Seluruh Data Firestore...", fontWeight = FontWeight.Bold)
                } else {
                    Icon(
                        imageVector = Icons.Default.CloudDownload,
                        contentDescription = "Ambil Semua Data Firestore ke JSON",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Ambil & Ekspor Semua Firestore (JSON)", fontWeight = FontWeight.Bold)
                }
            }

            if (!isFirebaseAuthConnected) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Masuk ke Akun Google Cloud agar seluruh koleksi dapat dibaca.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onRequestConnectCloud,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("connect_cloud_before_export_button")
                        ) {
                            Text("Hubungkan", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Status & Aksi Unduh / Bagikan / Pratinjau untuk Ekspor Terbaru
            if (latestFile != null) {
                val isSessionVerified = lastFirestoreExportSummary != null &&
                    lastFirestoreExportSummary.fileName == latestFile.name
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("latest_firestore_export_summary"),
                    shape = RoundedCornerShape(12.dp),
                    color = EmeraldContainer.copy(alpha = 0.42f),
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Ekspor Tersedia",
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isSessionVerified) {
                                    "Siap Sebelum Reset • ${latestFile.name}"
                                } else {
                                    "Arsip Terakhir • ${latestFile.name}"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        val summaryForLatest = lastFirestoreExportSummary?.takeIf { it.fileName == latestFile.name }
                        val detailText = if (summaryForLatest != null) {
                            val modeNote = if (summaryForLatest.credentialsRedacted) {
                                "Kredensial disamarkan"
                            } else {
                                "Kredensial disertakan"
                            }
                            "${summaryForLatest.documentCount} dokumen (${summaryForLatest.collectionCount} koleksi) • $modeNote\nSHA-256: ${summaryForLatest.sha256Short}..."
                        } else {
                            "Ukuran ${(latestFile.length() / 1024).coerceAtLeast(1)} KB • Diperbarui ${dateFormatter.format(Date(latestFile.lastModified()))}"
                        }
                        Text(
                            text = detailText,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { launchDownloadPicker(latestFile) },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("download_firestore_json_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = "Unduh JSON ke Perangkat",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Unduh", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = { onShareExportFile(latestFile) },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("share_firestore_export_button"),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = "Bagikan JSON",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Bagikan", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            }

                            OutlinedButton(
                                onClick = {
                                    val preview = FirestoreDatabaseExporter.readExportPreview(context, latestFile)
                                        ?: "Berkas tidak dapat dibaca atau berada di luar direktori aman."
                                    previewFileAndText = latestFile to preview
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("preview_firestore_json_button"),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Visibility,
                                    contentDescription = "Pratinjau JSON",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Daftar arsip ekspor Firestore internal yang dapat diunduh/dikelola ulang
            if (exportedFiles.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showArchiveList = !showArchiveList }
                        .minimumInteractiveComponentSize()
                        .padding(horizontal = 4.dp)
                        .testTag("toggle_firestore_archives_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Arsip Ekspor Firestore Lokal (${exportedFiles.size})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = GoldDark
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onRefreshArchives,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Segarkan Arsip Ekspor",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Icon(
                            imageVector = if (showArchiveList) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (showArchiveList) "Tutup Arsip" else "Buka Arsip"
                        )
                    }
                }

                AnimatedVisibility(visible = showArchiveList) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        exportedFiles.forEach { file ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("firestore_archive_item_${file.name}"),
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = file.name,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${dateFormatter.format(Date(file.lastModified()))} • ${(file.length() / 1024).coerceAtLeast(1)} KB",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { launchDownloadPicker(file) },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Download,
                                                contentDescription = "Unduh ${file.name}",
                                                tint = EmeraldPrimary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { onShareExportFile(file) },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Share,
                                                contentDescription = "Bagikan ${file.name}",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { fileToDelete = file },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = "Hapus ${file.name}",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Dialog Pratinjau JSON Terbatas
    previewFileAndText?.let { (file, previewContent) ->
        AlertDialog(
            onDismissRequest = { previewFileAndText = null },
            title = {
                Text(
                    text = "Pratinjau Ekspor JSON",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${file.name} (${(file.length() / 1024).coerceAtLeast(1)} KB)",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EmeraldPrimary
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp, max = 340.dp)
                    ) {
                        Text(
                            text = previewContent,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            lineHeight = 14.sp,
                            modifier = Modifier
                                .padding(10.dp)
                                .verticalScroll(rememberScrollState())
                                .horizontalScroll(rememberScrollState())
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        previewFileAndText = null
                        launchDownloadPicker(file)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("Unduh (.json)", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { previewFileAndText = null },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("Tutup")
                }
            }
        )
    }

    // Dialog Konfirmasi Hapus Arsip Ekspor Lokal
    fileToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { fileToDelete = null },
            title = {
                Text(
                    text = "Hapus Arsip Ekspor JSON?",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Berkas ${target.name} akan dihapus dari penyimpanan internal aplikasi. Tindakan ini tidak memengaruhi data di Cloud Firestore.",
                    fontSize = 12.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        fileToDelete = null
                        onDeleteExportFile(target)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("Hapus Berkas", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { fileToDelete = null },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun StatusBadgeChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = contentColor
            )
        }
    }
}
