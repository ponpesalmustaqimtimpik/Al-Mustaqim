package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Gender
import com.example.data.model.ScheduledDeductionDebtSummary
import com.example.data.model.Student
import com.example.data.repository.SimpRepository
import com.example.ui.components.SantriAvatarImage
import com.example.ui.components.UnifiedPhotoPickerDialog
import com.example.ui.components.rememberUnifiedMediaPicker
import com.example.ui.theme.*

@Composable
internal fun StudentItemCard(
    student: Student,
    isSuperAdmin: Boolean = false,
    scheduledDebt: ScheduledDeductionDebtSummary? = null,
    isUploadingPhoto: Boolean = false,
    isPendingOfflinePhoto: Boolean = false,
    onClick: () -> Unit,
    onCapturePhoto: (String) -> Unit = {}
) {
    val isPutra = student.gender == Gender.PUTRA
    val activeScheduledDebt = scheduledDebt?.takeIf { it.hasDebt }
    val hasScheduledDebt = activeScheduledDebt != null
    val mediaPicker = rememberUnifiedMediaPicker(
        filePrefix = "santri_${student.id}",
        persistToInternalStorage = true,
        onPhotoSelected = { uri -> onCapturePhoto(uri.toString()) }
    )

    if (mediaPicker.isChooserVisible) {
        UnifiedPhotoPickerDialog(
            title = "Foto Profil ${student.nickName.ifBlank { student.fullName }}",
            onDismiss = { mediaPicker.dismissChooser() },
            onPickCamera = { mediaPicker.launchCamera() },
            onPickGallery = { mediaPicker.launchGallery() }
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("student_card_${student.nis}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (hasScheduledDebt) {
                StatusErrorContainer.copy(alpha = 0.14f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (hasScheduledDebt) 1.5.dp else 1.dp,
            color = if (hasScheduledDebt) StatusError.copy(alpha = 0.85f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            if (activeScheduledDebt != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = StatusError,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .testTag("student_scheduled_debt_badge_${student.nis}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = "Indikator Tunggakan Potongan Terjadwal",
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Tunggakan Potongan (${activeScheduledDebt.pendingCount})",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = SimpRepository.formatRupiah(activeScheduledDebt.totalAmount),
                            color = Color.White,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Black,
                            softWrap = false,
                            maxLines = 1
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clickable(enabled = !isUploadingPhoto) { mediaPicker.showSourceChooser() }
                            .testTag("capture_photo_${student.nis}"),
                        contentAlignment = Alignment.BottomEnd
                    ) {
                        SantriAvatarImage(
                            photoUri = student.photoUri,
                            fallbackInitials = student.nickName.take(1).uppercase(),
                            gender = student.gender,
                            size = 44.dp,
                            shape = CircleShape,
                            fontSize = 16.sp,
                            borderColor = if (student.photoUri.isNotBlank()) {
                                if (isPutra) EmeraldPrimary else GenZPink
                            } else null
                        )
                        if (isUploadingPhoto) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .testTag("student_card_photo_spinner_${student.nis}"),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                            }
                        } else {
                            Surface(
                                shape = CircleShape,
                                color = when {
                                    isPendingOfflinePhoto -> Color(0xFFD97706)
                                    isPutra -> EmeraldPrimary
                                    else -> GenZPink
                                },
                                contentColor = Color.White,
                                modifier = Modifier.size(18.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isPendingOfflinePhoto) Icons.Default.CloudOff else Icons.Default.CameraAlt,
                                        contentDescription = "Ubah Foto Profil ${student.fullName}",
                                        modifier = Modifier.size(10.dp)
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = student.fullName,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (student.photoUri.isNotBlank()) {
                                Spacer(modifier = Modifier.width(5.dp))
                                Icon(
                                    imageVector = Icons.Default.PhotoCamera,
                                    contentDescription = "Foto Profil Tersimpan",
                                    tint = if (isPutra) EmeraldPrimary else GenZPink,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                        Text(
                            text = if (student.nisn.isNotBlank()) {
                                "NIS: ${student.nis} · NISN: ${student.nisn}"
                            } else {
                                "NIS: ${student.nis}"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = EmeraldPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${student.className} · ${student.roomName}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isPutra) EmeraldContainer else GenZPinkContainer
                    ) {
                        Text(
                            text = student.gender.label,
                            color = if (isPutra) OnEmeraldContainer else GenZPink,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            softWrap = false,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = StatusSuccessContainer
                    ) {
                        Text(
                            text = if (student.isBoarding) "Mukim" else "Pulang",
                            color = StatusSuccess,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            softWrap = false,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Kamar: ${student.roomName}",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Tahfidz: ${student.currentJuz} / 30 Juz",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = EmeraldPrimary,
                    softWrap = false,
                    maxLines = 1
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { (student.currentJuz / 30.0).toFloat() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape),
                color = EmeraldPrimary,
                trackColor = EmeraldContainer
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "🔑 Santri: ${student.effectiveStudentUsername} • Wali: ${student.effectiveGuardianUsername}",
                fontSize = 10.sp,
                color = if (isSuperAdmin) Color(0xFF6B21A8) else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (isSuperAdmin) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
