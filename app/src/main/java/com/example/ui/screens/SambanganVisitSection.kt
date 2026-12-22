package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Gender
import com.example.data.model.SambanganVisitTicket
import com.example.data.model.Student
import com.example.ui.theme.DanaBlue
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer

@Composable
internal fun SambanganVisitTabContent(
    headerContent: @Composable () -> Unit,
    sambanganTickets: List<SambanganVisitTicket>,
    canVerifySambangan: Boolean,
    onOpenBookDialog: () -> Unit,
    onVerifyTicket: (SambanganVisitTicket) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            headerContent()
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tiket Antrean Sambangan Wali",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Pemisahan zona kunjungan Putra & Putri",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Button(
                    onClick = onOpenBookDialog,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("book_sambangan_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Daftar Kunjungan", fontSize = 11.sp, fontWeight = FontWeight.Bold, softWrap = false, maxLines = 1)
                }
            }
        }

        items(sambanganTickets, key = { it.ticketCode }) { ticket ->
            SambanganTicketCard(
                ticket = ticket,
                canVerify = canVerifySambangan,
                onVerify = { onVerifyTicket(ticket) }
            )
        }
    }
}

@Composable
private fun SambanganTicketCard(
    ticket: SambanganVisitTicket,
    canVerify: Boolean,
    onVerify: () -> Unit
) {
    val isPutra = ticket.gender == Gender.PUTRA
    val isVerified = ticket.status.contains("TERVERIFIKASI", ignoreCase = true)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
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
                        Icon(
                            imageVector = Icons.Default.QrCodeScanner,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = ticket.ticketCode,
                            fontWeight = FontWeight.Black,
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            color = EmeraldPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${ticket.visitDate} • ${ticket.sessionSlot}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isVerified) StatusSuccessContainer else EmeraldPrimary.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = ticket.status,
                        color = if (isVerified) StatusSuccess else EmeraldPrimary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        softWrap = false,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Santri Dikunjungi:",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${ticket.studentName} (${if (isPutra) "Putra" else "Putri"})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Wali: ${ticket.guardianName} (${ticket.visitorCount} Orang)",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier.widthIn(max = 140.dp)
                ) {
                    Text(
                        text = "Lokasi Pertemuan:",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Text(
                        text = ticket.gazeboZone,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = DanaBlue,
                        textAlign = TextAlign.End,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (canVerify && ticket.status != "TERVERIFIKASI QR GERBANG") {
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onVerify,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .testTag("verify_sambangan_${ticket.ticketCode}"),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Verifikasi QR Gerbang & Panggil Santri", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun BookSambanganDialog(
    students: List<Student>,
    primaryStudent: Student?,
    onDismiss: () -> Unit,
    onCreateTicket: (SambanganVisitTicket) -> Unit
) {
    var selectedStudentId by remember { mutableStateOf(students.firstOrNull()?.id ?: "") }
    val targetStudent = students.find { it.id == selectedStudentId } ?: primaryStudent
    var sessionChoice by remember { mutableStateOf("Sesi Pagi (08:30 - 11:30 WIB)") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Daftar Kunjungan Wali (Sambangan)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Tiket QR Gerbang akan diterbitkan otomatis untuk mempermudah pemanggilan santri dari asrama.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (students.size > 1) {
                    Text("Pilih Santri:", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(students, key = { it.id }) { st ->
                            FilterChip(
                                selected = st.id == targetStudent?.id,
                                onClick = { selectedStudentId = st.id },
                                label = { Text(st.fullName.split(" ").take(2).joinToString(" "), fontSize = 11.sp) }
                            )
                        }
                    }
                }
                if (targetStudent != null) {
                    Text("Santri: ${targetStudent.fullName} (${targetStudent.className})", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text("Wali Santri: ${targetStudent.guardianName}", fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Sesi Pagi (08:30 - 11:30 WIB)", "Sesi Siang (13:00 - 15:30 WIB)").forEach { slot ->
                            FilterChip(
                                selected = sessionChoice == slot,
                                onClick = { sessionChoice = slot },
                                label = { Text(if (slot.contains("Pagi")) "Sesi Pagi" else "Sesi Siang", fontSize = 11.sp) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (targetStudent != null) {
                        val newTicket = SambanganVisitTicket(
                            ticketCode = "SMB-2026-${(100..999).random()}",
                            studentName = targetStudent.fullName,
                            studentNis = targetStudent.nis,
                            gender = targetStudent.gender,
                            guardianName = targetStudent.guardianName,
                            visitDate = "Ahad Pekan Ini",
                            sessionSlot = sessionChoice,
                            visitorCount = 3,
                            gazeboZone = if (targetStudent.gender == Gender.PUTRA) "Gazebo Putra Blok A-05" else "Aula Sambangan Putri B-03",
                            status = "TIKET QR AKTIF"
                        )
                        onCreateTicket(newTicket)
                    }
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
            ) {
                Text("Terbitkan Tiket QR")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
