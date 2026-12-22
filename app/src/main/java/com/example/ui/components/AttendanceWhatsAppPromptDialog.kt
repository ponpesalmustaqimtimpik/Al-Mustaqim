package com.example.ui.components

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.ui.window.Dialog
import com.example.data.model.AttendanceStatus
import com.example.data.model.Student
import com.example.service.toNotificationDisplayStatus
import com.example.ui.theme.*
import com.example.util.AttendanceTimeWindowHelper
import com.example.util.WhatsAppIntentDispatcher

data class SavedAttendanceWaCandidate(
    val student: Student,
    val sessionName: String,
    val status: AttendanceStatus,
    val date: String,
    val time: String = AttendanceTimeWindowHelper.formatCurrentWibTime(),
    val recordedBy: String
)

fun dispatchStudentAttendanceWhatsApp(
    context: Context,
    student: Student,
    sessionName: String,
    status: AttendanceStatus,
    date: String,
    recordedBy: String,
    time: String = AttendanceTimeWindowHelper.formatCurrentWibTime()
) {
    val message = WaMessageTemplateStore.formatStudentAttendanceWhatsAppMessage(
        studentName = student.fullName,
        nis = student.nis,
        sessionName = sessionName,
        statusLabel = status.toNotificationDisplayStatus(),
        date = date,
        time = time,
        recordedBy = recordedBy,
        context = context
    )
    val sent = WhatsAppIntentDispatcher.sendNotification(
        context = context,
        phoneNumber = student.guardianPhone,
        message = message,
        chooserTitle = "Kirim Notifikasi WA (${student.fullName})"
    )
    if (!sent) {
        Toast.makeText(
            context,
            "Nomor WhatsApp Wali Santri belum tersedia atau WhatsApp tidak terpasang.",
            Toast.LENGTH_SHORT
        ).show()
    }
}

@Composable
fun PostSaveAttendanceWhatsAppBanner(
    sessionName: String,
    totalSaved: Int,
    urgentCount: Int,
    onOpenWhatsAppDispatcher: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("post_save_wa_prompt_banner"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFECFDF5)),
        border = BorderStroke(1.dp, Color(0xFF16A34A).copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF16A34A)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Absen $sessionName Tersimpan ($totalSaved santri)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF166534),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (urgentCount > 0) {
                            "$urgentCount santri Alpa/Sakit/Izin siap dikabarkan ke Wali."
                        } else {
                            "Kirim informasi kehadiran langsung ke WhatsApp Wali."
                        },
                        fontSize = 10.5.sp,
                        color = Color(0xFF15803D)
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))
            Button(
                onClick = onOpenWhatsAppDispatcher,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("post_save_send_wa_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Kirim Notifikasi WA ke Wali",
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Kirim WA Wali", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Tutup prompt WA",
                    tint = Color(0xFF15803D),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun AttendanceWhatsAppBatchDialog(
    context: Context,
    candidates: List<SavedAttendanceWaCandidate>,
    onDismiss: () -> Unit
) {
    var filterOnlyNonHadir by remember {
        mutableStateOf(candidates.any { it.status != AttendanceStatus.HADIR })
    }

    val displayed = remember(candidates, filterOnlyNonHadir) {
        val sorted = candidates.sortedBy {
            when (it.status) {
                AttendanceStatus.ALPA -> 0
                AttendanceStatus.SAKIT -> 1
                AttendanceStatus.IZIN -> 2
                AttendanceStatus.TERLAMBAT -> 3
                AttendanceStatus.HADIR -> 4
            }
        }
        if (filterOnlyNonHadir) {
            val nonHadir = sorted.filter { it.status != AttendanceStatus.HADIR }
            if (nonHadir.isNotEmpty()) nonHadir else sorted
        } else {
            sorted
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .testTag("attendance_wa_batch_dialog"),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Kirim Notifikasi WA ke Wali",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = EmeraldPrimary
                        )
                        Text(
                            text = "${displayed.size} santri • ${candidates.firstOrNull()?.sessionName ?: "Presensi"}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = filterOnlyNonHadir,
                        onClick = { filterOnlyNonHadir = true },
                        label = { Text("Prioritas Alpa/Sakit/Izin", fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = !filterOnlyNonHadir,
                        onClick = { filterOnlyNonHadir = false },
                        label = { Text("Semua (${candidates.size})", fontSize = 11.sp) }
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(displayed, key = { it.student.id }) { item ->
                        val badgeColor = when (item.status) {
                            AttendanceStatus.HADIR -> StatusSuccess
                            AttendanceStatus.IZIN -> DanaBlue
                            AttendanceStatus.SAKIT -> Color(0xFFD97706)
                            AttendanceStatus.TERLAMBAT -> Color(0xFFE65100)
                            AttendanceStatus.ALPA -> StatusError
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = item.student.fullName,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = badgeColor.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                text = item.status.toNotificationDisplayStatus(),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = badgeColor,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Wali: ${item.student.guardianName.ifBlank { "-" }} (${item.student.guardianPhone.ifBlank { "No. WA kosong" }})",
                                        fontSize = 10.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Spacer(modifier = Modifier.width(6.dp))
                                Button(
                                    onClick = {
                                        dispatchStudentAttendanceWhatsApp(
                                            context = context,
                                            student = item.student,
                                            sessionName = item.sessionName,
                                            status = item.status,
                                            date = item.date,
                                            recordedBy = item.recordedBy,
                                            time = item.time
                                        )
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("dialog_send_wa_${item.student.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Kirim WA ${item.student.fullName}",
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("WA", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
