package com.example.ui.components

import android.app.Activity
import android.os.Build
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.example.R
import com.example.data.model.AutoSyncState
import com.example.data.model.UserProfile
import com.example.data.repository.UnifiedCloudConfig
import com.example.ui.theme.DanaBlue
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private const val TAG = "FirestoreAccountDialog"

@Composable
fun FirestoreAccountSyncDialog(
    currentUser: UserProfile,
    autoSyncState: AutoSyncState,
    onSaveAccountAndSync: (email: String, label: String, deviceName: String, clusterCode: String) -> Unit,
    onTriggerImmediateSync: () -> Unit,
    onDisconnectAccount: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val defaultDeviceModel = remember {
        val manufacturer = Build.MANUFACTURER?.replaceFirstChar { it.uppercase() } ?: "Android"
        val model = Build.MODEL ?: "HP"
        if (model.startsWith(manufacturer, ignoreCase = true)) model else "$manufacturer $model"
    }

    val accountEmail = UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL
    var accountLabel by remember(autoSyncState.firestoreAccountLabel) {
        mutableStateOf(
            autoSyncState.firestoreAccountLabel.ifBlank { UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_LABEL }
        )
    }
    var deviceName by remember(autoSyncState.currentDeviceName) {
        mutableStateOf(
            if (autoSyncState.currentDeviceName.isNotBlank() && autoSyncState.currentDeviceName != "HP Pengurus") {
                autoSyncState.currentDeviceName
            } else {
                defaultDeviceModel
            }
        )
    }
    val clusterCode = UnifiedCloudConfig.CANONICAL_SYNC_CLUSTER_CODE

    var isSigningInGoogle by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isErrorMessage by remember { mutableStateOf(false) }

    val presetDeviceNames = remember(currentUser.role) {
        listOf(
            defaultDeviceModel,
            "HP Admin",
            "HP Pengurus Putra",
            "HP Pengurus Putri",
            "HP Bendahara",
            "HP Ustaz"
        ).distinct()
    }

    val syncedModuleChips = remember(autoSyncState) {
        listOf(
            "Santri (${autoSyncState.syncedStudentsCount})",
            "Presensi (${autoSyncState.syncedAttendanceCount})",
            "Tahfidz (${autoSyncState.syncedHafalanCount})",
            "Tagihan (${autoSyncState.syncedInvoicesCount})",
            "Piket (${autoSyncState.syncedPiketCount})",
            "Izin (${autoSyncState.syncedLeavesCount})",
            "Tabungan",
            "Disiplin",
            "UKS & Laundry"
        )
    }

    fun launchGoogleFirestoreAuth() {
        if (autoSyncState.isFirebaseAuthConnected ||
            runCatching { FirebaseAuth.getInstance().currentUser != null }.getOrDefault(false)
        ) {
            isErrorMessage = false
            statusMessage = "Akun Cloud ($accountEmail) sudah terkunci permanen & tidak dapat diganti."
            return
        }
        isSigningInGoogle = true
        statusMessage = null
        isErrorMessage = false
        coroutineScope.launch {
            try {
                val activity = context as? Activity
                if (activity == null) {
                    isErrorMessage = true
                    statusMessage = "Layar tidak valid untuk Google Sign-In."
                    return@launch
                }
                val credentialManager = CredentialManager.create(context)
                val serverClientId = context.getString(R.string.default_web_client_id)
                val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(serverClientId = serverClientId).build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(signInWithGoogleOption)
                    .build()

                val result = credentialManager.getCredential(request = request, context = activity)
                val credential = result.credential
                if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                    val selectedEmail = googleIdTokenCredential.id.trim()
                    if (selectedEmail.contains("@") && !UnifiedCloudConfig.isCanonicalCloudAccountEmail(selectedEmail)) {
                        isErrorMessage = true
                        statusMessage = "Gunakan akun Cloud resmi (${UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL}) agar semua role tetap pada satu database yang sama."
                        return@launch
                    }
                    val authCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
                    val authResult = FirebaseAuth.getInstance().signInWithCredential(authCredential).await()
                    val resolvedEmail = authResult.user?.email?.trim() ?: selectedEmail
                    if (!UnifiedCloudConfig.isCanonicalCloudAccountEmail(resolvedEmail)) {
                        runCatching { FirebaseAuth.getInstance().signOut() }
                        isErrorMessage = true
                        statusMessage = "Akun $resolvedEmail tidak sesuai. Harap pilih ${UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL} agar semua role terhubung ke satu database."
                        return@launch
                    }
                    val resolvedName = authResult.user?.displayName
                        ?: googleIdTokenCredential.displayName
                        ?: accountLabel.trim()

                    accountLabel = resolvedName.ifBlank { UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_LABEL }
                    onSaveAccountAndSync(
                        UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL,
                        accountLabel,
                        deviceName.trim().ifBlank { defaultDeviceModel },
                        UnifiedCloudConfig.CANONICAL_SYNC_CLUSTER_CODE
                    )
                    isErrorMessage = false
                    statusMessage = "Akun Cloud tunggal (${UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL}) terhubung & semua role sinkron!"
                } else {
                    isErrorMessage = true
                    statusMessage = "Akun Google belum dipilih."
                }
            } catch (cancelEx: androidx.credentials.exceptions.GetCredentialCancellationException) {
                Log.w(TAG, "Google Firestore sign-in cancelled by user", cancelEx)
                isErrorMessage = true
                statusMessage = "Pemilihan akun Cloud dibatalkan."
            } catch (noCredEx: androidx.credentials.exceptions.NoCredentialException) {
                Log.w(TAG, "No Google credential available on device", noCredEx)
                isErrorMessage = true
                statusMessage = "Tidak ada akun Google yang aktif di perangkat ini."
            } catch (e: Exception) {
                Log.w(TAG, "Google Firestore sign-in exception", e)
                isErrorMessage = true
                statusMessage = "Gagal menghubungkan Akun Cloud (${e.localizedMessage ?: "periksa koneksi & akun ${UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL}"})."
            } finally {
                isSigningInGoogle = false
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 540.dp)
                .testTag("firestore_account_sync_dialog"),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header Simpel
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(EmeraldContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudSync,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Satu Database & Akun Cloud",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = EmeraldPrimary
                            )
                            Text(
                                text = "Sama untuk Semua Role & Semua HP",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup", modifier = Modifier.size(18.dp))
                    }
                }

                // Status Ringkas + Cakupan Semua Data
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (autoSyncState.isFirebaseAuthConnected) {
                        StatusSuccessContainer.copy(alpha = 0.65f)
                    } else {
                        EmeraldContainer.copy(alpha = 0.45f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (autoSyncState.isFirebaseAuthConnected) StatusSuccess.copy(alpha = 0.5f) else EmeraldPrimary.copy(alpha = 0.4f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (autoSyncState.isFirebaseAuthConnected) Icons.Default.CloudDone else Icons.Default.Sync,
                                    contentDescription = null,
                                    tint = if (autoSyncState.isFirebaseAuthConnected) StatusSuccess else EmeraldPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (autoSyncState.isFirebaseAuthConnected) {
                                        "CLOUD AKTIF • SEMUA DATA SINKRON"
                                    } else {
                                        "AKUN SIAP • SYNC SEMUA DATA"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = if (autoSyncState.isFirebaseAuthConnected) StatusSuccess else EmeraldPrimary
                                )
                            }
                            Text(
                                text = "${autoSyncState.totalAllRecordsCount} Data",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary
                            )
                        }

                        // Daftar modul yang disinkronkan (Label pendek)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(syncedModuleChips) { chipText ->
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = Color.White.copy(alpha = 0.85f),
                                    border = BorderStroke(0.5.dp, EmeraldPrimary.copy(alpha = 0.3f))
                                ) {
                                    Text(
                                        text = chipText,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF0F172A),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = "Auto-Simpan & Sync berjalan otomatis pada setiap perubahan sekecil apapun.",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Email Cloud Terkunci Permanen
                OutlinedTextField(
                    value = accountEmail,
                    onValueChange = { },
                    readOnly = true,
                    label = { Text("Email Cloud (Terkunci Permanen)") },
                    leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Akun Cloud terkunci permanen",
                            tint = EmeraldPrimary
                        )
                    },
                    supportingText = {
                        Text(
                            text = "Seluruh role (Super Admin, Admin, Bendahara, Guru, Pengasuh, Pengurus, Wali & Santri) memakai satu akun Cloud dan satu database yang sama.",
                            fontSize = 10.sp
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("firestore_account_email_input"),
                    shape = RoundedCornerShape(10.dp)
                )

                OutlinedTextField(
                    value = accountLabel,
                    onValueChange = { accountLabel = it },
                    label = { Text("Label Akun") },
                    placeholder = { Text("Cloud Al-Mustaqim") },
                    leadingIcon = { Icon(Icons.Default.Badge, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("firestore_account_label_input"),
                    shape = RoundedCornerShape(10.dp)
                )

                // Pilih Cepat Nama HP
                Text(
                    text = "Nama HP:",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(presetDeviceNames) { presetDev ->
                        FilterChip(
                            selected = deviceName == presetDev,
                            onClick = { deviceName = presetDev },
                            label = { Text(presetDev, fontSize = 10.sp) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = deviceName,
                        onValueChange = { deviceName = it },
                        label = { Text("Nama HP") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("firestore_device_name_input"),
                        shape = RoundedCornerShape(10.dp)
                    )
                    OutlinedTextField(
                        value = clusterCode,
                        onValueChange = { },
                        readOnly = true,
                        label = { Text("Kode Sync (Terkunci)") },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "Kode Sync terkunci tunggal",
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("firestore_cluster_code_input"),
                        shape = RoundedCornerShape(10.dp)
                    )
                }

                // Feedback singkat
                statusMessage?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isErrorMessage) MaterialTheme.colorScheme.errorContainer else StatusSuccessContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isErrorMessage) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = if (isErrorMessage) MaterialTheme.colorScheme.onErrorContainer else StatusSuccess,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = msg,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isErrorMessage) MaterialTheme.colorScheme.onErrorContainer else StatusSuccess
                            )
                        }
                    }
                }

                // Daftar HP Terhubung (Ringkas)
                if (autoSyncState.connectedDevices.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = EmeraldContainer.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.3f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "HP Terhubung (${autoSyncState.connectedDevices.size}):",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = EmeraldPrimary
                                )
                                Text(
                                    text = autoSyncState.syncClusterCode,
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = EmeraldPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            autoSyncState.connectedDevices.take(4).forEach { dev ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${dev.deviceName} (${dev.userRole})",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = dev.lastSyncedAt,
                                        fontSize = 9.sp,
                                        color = EmeraldPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                // Tombol Utama 1: Simpan & Sync Semua
                Button(
                    onClick = {
                        val finalEmail = accountEmail.trim().ifBlank { UnifiedCloudConfig.CANONICAL_CLOUD_ACCOUNT_EMAIL }
                        val finalLabel = accountLabel.trim().ifBlank { "Cloud Al-Mustaqim" }
                        val finalDevice = deviceName.trim().ifBlank { defaultDeviceModel }
                        val finalCluster = clusterCode.trim().ifBlank { "NISWA-ALMUSTAQIM-SYNC" }
                        onSaveAccountAndSync(finalEmail, finalLabel, finalDevice, finalCluster)
                        isErrorMessage = false
                        statusMessage = "Semua data disinkronkan ke $finalEmail ($finalDevice)!"
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .testTag("save_firestore_account_button"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Icon(Icons.Default.CloudDone, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Simpan & Sync Semua Data",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }

                // Status Koneksi Google Cloud (Hanya tampil tombol hubungkan pertama kali; tidak ada ganti/putus)
                if (autoSyncState.isFirebaseAuthConnected) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = StatusSuccessContainer.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, StatusSuccess.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cloud_account_permanently_locked_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = "Akun Cloud terkunci permanen",
                                tint = StatusSuccess,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Akun Cloud Terkunci Permanen • Tidak dapat diganti atau keluar",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = StatusSuccess
                            )
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = { launchGoogleFirestoreAuth() },
                        enabled = !isSigningInGoogle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("google_oauth_firestore_button"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, DanaBlue),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = DanaBlue)
                    ) {
                        if (isSigningInGoogle) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp,
                                color = DanaBlue
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Menghubungkan Google...", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Default.AccountCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Hubungkan Akun Cloud Google",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                // Tombol Sync Manual Tambahan (tanpa tombol Putus)
                OutlinedButton(
                    onClick = {
                        onTriggerImmediateSync()
                        isErrorMessage = false
                        statusMessage = "Semua data berhasil disinkronkan antar HP!"
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("dialog_sync_now_button"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sync Semua Sekarang", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
