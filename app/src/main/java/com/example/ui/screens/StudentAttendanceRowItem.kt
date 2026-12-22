package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AttendanceStatus
import com.example.ui.theme.*

@Composable
fun StudentAttendanceRowItem(
    studentName: String,
    nis: String,
    roomName: String,
    currentStatus: AttendanceStatus,
    onStatusChange: (AttendanceStatus) -> Unit,
    isSavedPermanently: Boolean = false,
    isAutoFilledDefault: Boolean = false,
    studentIdTag: String = "",
    enabled: Boolean = true,
    className: String = "",
    onWhatsAppClick: (() -> Unit)? = null
) {
    val initials = remember(studentName) {
        studentName.trim().split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.take(1).uppercase() }
            .ifBlank { "S" }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (studentIdTag.isNotBlank()) Modifier.testTag("jamaah_student_card_$studentIdTag") else Modifier),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            when (currentStatus) {
                AttendanceStatus.HADIR -> EmeraldPrimary.copy(alpha = 0.25f)
                AttendanceStatus.IZIN -> StatusWarning.copy(alpha = 0.45f)
                AttendanceStatus.SAKIT -> StatusInfo.copy(alpha = 0.45f)
                AttendanceStatus.TERLAMBAT -> Color(0xFFE65100).copy(alpha = 0.45f)
                AttendanceStatus.ALPA -> StatusError.copy(alpha = 0.55f)
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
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
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(EmeraldContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = initials,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = EmeraldPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = studentName,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (isAutoFilledDefault) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = StatusWarningContainer.copy(alpha = 0.8f)
                                ) {
                                    Text(
                                        text = "Auto Hadir",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = StatusWarning,
                                        softWrap = false,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            } else if (isSavedPermanently) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = EmeraldContainer
                                ) {
                                    Text(
                                        text = "Diabsen",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = OnEmeraldContainer,
                                        softWrap = false,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        val subtitleText = buildString {
                            append("NIS: $nis")
                            if (className.isNotBlank()) {
                                append(" • $className")
                            }
                            if (roomName.isNotBlank()) {
                                append(" • $roomName")
                            }
                        }
                        Text(
                            text = subtitleText,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (onWhatsAppClick != null) {
                        IconButton(
                            onClick = onWhatsAppClick,
                            modifier = Modifier
                                .size(48.dp)
                                .then(
                                    if (studentIdTag.isNotBlank()) {
                                        Modifier.testTag("wa_student_attendance_$studentIdTag")
                                    } else {
                                        Modifier
                                    }
                                )
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Kirim WA Wali $studentName",
                                tint = Color(0xFF16A34A),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = when (currentStatus) {
                            AttendanceStatus.HADIR -> StatusSuccessContainer
                            AttendanceStatus.IZIN -> StatusWarningContainer
                            AttendanceStatus.SAKIT -> StatusInfoContainer
                            AttendanceStatus.TERLAMBAT -> Color(0xFFFFF3E0)
                            AttendanceStatus.ALPA -> StatusErrorContainer
                        }
                    ) {
                        Text(
                            text = currentStatus.label,
                            color = when (currentStatus) {
                                AttendanceStatus.HADIR -> StatusSuccess
                                AttendanceStatus.IZIN -> StatusWarning
                                AttendanceStatus.SAKIT -> StatusInfo
                                AttendanceStatus.TERLAMBAT -> Color(0xFFE65100)
                                AttendanceStatus.ALPA -> StatusError
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            softWrap = false,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val statuses = listOf(
                    Triple(AttendanceStatus.HADIR, "Hadir", StatusSuccess),
                    Triple(AttendanceStatus.IZIN, "Izin", StatusWarning),
                    Triple(AttendanceStatus.SAKIT, "Sakit", StatusInfo),
                    Triple(AttendanceStatus.ALPA, "Alpa", StatusError)
                )

                statuses.forEach { (status, label, activeColor) ->
                    val isSelected = currentStatus == status
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSelected) activeColor else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .alpha(if (enabled) 1f else 0.5f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = enabled) { onStatusChange(status) }
                            .then(
                                if (studentIdTag.isNotBlank()) {
                                    Modifier.testTag("jamaah_status_${studentIdTag}_${status.code}")
                                } else Modifier
                            )
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                            }
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                softWrap = false,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
